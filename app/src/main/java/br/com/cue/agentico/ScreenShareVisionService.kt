package br.com.cue.agentico

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Base64
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.ScreenFrameSignature
import br.com.cue.agentico.core.ScreenQualityPreset
import br.com.cue.agentico.core.VisionAttachmentPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.util.UUID

sealed class ScreenCaptureOutcome {
    data class Ready(
        val attachment: ImageAttachment,
        val changePercent: Float,
    ) : ScreenCaptureOutcome()

    data class Unchanged(val changePercent: Float) : ScreenCaptureOutcome()
    data object BlankScreen : ScreenCaptureOutcome()
    data object NoFrameYet : ScreenCaptureOutcome()
}

data class ScreenShareSnapshot(
    val active: Boolean = false,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val qualityPreset: ScreenQualityPreset = ScreenQualityPreset.SHARP,
    val captureCount: Int = 0,
    val skippedStaticCount: Int = 0,
    val lastChangePercent: Float? = null,
    val lastFrameBytes: Int = 0,
    val lastCapturedAtMs: Long = 0L,
    val lastFramePreviewB64: String? = null,
    val lastError: String? = null,
)

/**
 * Ponte volátil em memória para o serviço oficial MediaProjection.
 * Mantém apenas o último quadro comprimido + assinatura 16x16 em RAM, sem gravar em disco.
 */
object ScreenShareBridge {
    private val _state = MutableStateFlow(ScreenShareSnapshot())
    val state: StateFlow<ScreenShareSnapshot> = _state.asStateFlow()

    @Volatile
    private var activeService: ScreenShareVisionService? = null

    @Volatile
    private var preferredQuality: ScreenQualityPreset = ScreenQualityPreset.SHARP

    internal fun attach(
        service: ScreenShareVisionService,
        width: Int,
        height: Int,
        preset: ScreenQualityPreset,
    ) {
        activeService = service
        _state.update {
            it.copy(
                active = true,
                widthPx = width,
                heightPx = height,
                qualityPreset = preset,
                lastError = null,
            )
        }
    }

    internal fun updatePreview(
        previewB64: String,
        changePercent: Float?,
        width: Int,
        height: Int,
    ) {
        _state.update {
            it.copy(
                lastFramePreviewB64 = previewB64,
                lastChangePercent = changePercent,
                widthPx = width,
                heightPx = height,
            )
        }
    }

    internal fun updateDimensions(width: Int, height: Int, preset: ScreenQualityPreset) {
        _state.update {
            it.copy(widthPx = width, heightPx = height, qualityPreset = preset)
        }
    }

    internal fun detach(error: String? = null) {
        activeService = null
        _state.update {
            ScreenShareSnapshot(
                active = false,
                qualityPreset = preferredQuality,
                lastError = error,
            )
        }
    }

    fun setQualityPreset(preset: ScreenQualityPreset) {
        preferredQuality = preset
        _state.update { it.copy(qualityPreset = preset) }
        activeService?.applyQualityPreset(preset)
    }

    fun resetDiffBaseline() {
        activeService?.resetDiffBaseline()
    }

    fun captureForAnalysis(
        manualTrigger: Boolean,
        skipUnchanged: Boolean,
    ): ScreenCaptureOutcome {
        val service = activeService ?: return ScreenCaptureOutcome.NoFrameYet
        val outcome = service.captureForAnalysis(
            manualTrigger = manualTrigger,
            skipUnchanged = skipUnchanged,
        )
        when (outcome) {
            is ScreenCaptureOutcome.Ready -> {
                _state.update {
                    it.copy(
                        captureCount = it.captureCount + 1,
                        lastChangePercent = outcome.changePercent,
                        lastFrameBytes = outcome.attachment.byteSize,
                        lastCapturedAtMs = System.currentTimeMillis(),
                        lastError = null,
                    )
                }
            }
            is ScreenCaptureOutcome.Unchanged -> {
                _state.update {
                    it.copy(
                        skippedStaticCount = it.skippedStaticCount + 1,
                        lastChangePercent = outcome.changePercent,
                    )
                }
            }
            else -> Unit
        }
        return outcome
    }

    fun captureLatestFrameAsAttachment(): ImageAttachment? =
        (captureForAnalysis(manualTrigger = true, skipUnchanged = false) as? ScreenCaptureOutcome.Ready)
            ?.attachment
}

/**
 * Foreground Service oficial `mediaProjection` com pipeline inteligente:
 * - Listener assíncrono (`OnImageAvailableListener`) para telas estáticas nunca retornarem null;
 * - Redimensionamento dinâmico (`onCapturedContentResize`, API 34+) em rotação/split-screen;
 * - Assinatura perceptual 16x16 para pular telas iguais e detectar quadros pretos;
 * - Qualidade adaptável (960px Eco / 1280px Nítido / 1440px OCR) com `detail: high`;
 * - Encerra e limpa 100% da memória ao parar, revogar ou fechar o app (`stopWithTask = true`).
 */
class ScreenShareVisionService : Service() {
    private data class CachedFrame(
        val jpegBytes: ByteArray,
        val widthPx: Int,
        val heightPx: Int,
        val signature: ScreenFrameSignature,
        val preset: ScreenQualityPreset,
        val capturedAtMs: Long,
    )

    private val frameLock = Any()
    private val readerLock = Any()

    @Volatile
    private var latestCachedFrame: CachedFrame? = null

    @Volatile
    private var lastAnalyzedSignature: ScreenFrameSignature? = null

    @Volatile
    private var currentPreset: ScreenQualityPreset = ScreenQualityPreset.SHARP

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    @Volatile
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    @Volatile
    private var captureWidth: Int = 720
    @Volatile
    private var captureHeight: Int = 1280
    private var captureDensity: Int = DisplayMetrics.DENSITY_HIGH
    @Volatile
    private var lastSourceWidth: Int = 1080
    @Volatile
    private var lastSourceHeight: Int = 2400
    @Volatile
    private var lastIngestAtMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseCapture("Compartilhamento de tela encerrado pelo sistema.")
            stopSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width < 120 || height < 120) return
            lastSourceWidth = width
            lastSourceHeight = height
            reconfigureVirtualDisplay(width, height, currentPreset)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseCapture(null)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = IntentCompat.getParcelableExtra(intent, EXTRA_RESULT_DATA, Intent::class.java)
                val presetName = intent.getStringExtra(EXTRA_QUALITY_PRESET)
                currentPreset = presetName
                    ?.let { name -> runCatching { ScreenQualityPreset.valueOf(name) }.getOrNull() }
                    ?: ScreenQualityPreset.SHARP
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenShareBridge.detach("Permissão de compartilhamento de tela não concedida.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                val fgsResult = runCatching { startForegroundCompat() }
                if (fgsResult.isFailure) {
                    val reason = fgsResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        ?: "erro de serviço em primeiro plano"
                    ScreenShareBridge.detach("Falha ao iniciar captura de tela: $reason")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjection(resultCode, resultData)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        ensureNotificationChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        releaseCapture(error = null, keepForeground = true, notifyDetach = false)
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            ScreenShareBridge.detach("MediaProjectionManager indisponível.")
            stopSelf()
            return
        }

        val metrics = readDisplayMetrics()
        lastSourceWidth = metrics.first
        lastSourceHeight = metrics.second
        captureDensity = metrics.third
        val (scaledW, scaledH) = VisionAttachmentPolicy.computeScaledDimensions(
            srcWidth = lastSourceWidth,
            srcHeight = lastSourceHeight,
            maxEdge = currentPreset.maxEdgePx,
        )
        captureWidth = scaledW.coerceAtLeast(320)
        captureHeight = scaledH.coerceAtLeast(320)

        val thread = HandlerThread("AnyClickScreenShare").apply { start() }
        handlerThread = thread
        val bgHandler = Handler(thread.looper)
        handler = bgHandler

        val projection = runCatching {
            manager.getMediaProjection(resultCode, resultData)
        }.getOrNull()
        if (projection == null) {
            releaseCapture("Não foi possível iniciar o compartilhamento de tela.")
            stopSelf()
            return
        }

        mediaProjection = projection
        // Android 14+: registrar callback ANTES de createVirtualDisplay
        projection.registerCallback(projectionCallback, bgHandler)

        val reader = createConfiguredReader(captureWidth, captureHeight, bgHandler)
        imageReader = reader

        val vd = runCatching {
            projection.createVirtualDisplay(
                "AnyClickScreenVision",
                captureWidth,
                captureHeight,
                captureDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                bgHandler,
            )
        }.getOrNull()

        if (vd == null) {
            releaseCapture("Falha ao criar tela virtual de captura.")
            stopSelf()
            return
        }
        virtualDisplay = vd
        ScreenShareBridge.attach(this, captureWidth, captureHeight, currentPreset)
    }

    internal fun applyQualityPreset(preset: ScreenQualityPreset) {
        if (currentPreset == preset) return
        currentPreset = preset
        val bgHandler = handler ?: return
        bgHandler.post {
            reconfigureVirtualDisplay(lastSourceWidth, lastSourceHeight, preset)
        }
    }

    internal fun resetDiffBaseline() {
        synchronized(frameLock) {
            lastAnalyzedSignature = null
        }
    }

    private fun reconfigureVirtualDisplay(
        sourceWidth: Int,
        sourceHeight: Int,
        preset: ScreenQualityPreset,
    ) {
        val vd = virtualDisplay ?: return
        val bgHandler = handler ?: return
        val (scaledW, scaledH) = VisionAttachmentPolicy.computeScaledDimensions(
            srcWidth = sourceWidth,
            srcHeight = sourceHeight,
            maxEdge = preset.maxEdgePx,
        )
        val newW = scaledW.coerceAtLeast(320)
        val newH = scaledH.coerceAtLeast(320)
        if (newW == captureWidth && newH == captureHeight && imageReader != null) {
            ScreenShareBridge.updateDimensions(newW, newH, preset)
            return
        }

        val newReader = runCatching { createConfiguredReader(newW, newH, bgHandler) }.getOrNull() ?: return
        var oldReader: ImageReader? = null
        runCatching {
            synchronized(readerLock) {
                oldReader = imageReader
                vd.resize(newW, newH, captureDensity)
                vd.setSurface(newReader.surface)
                imageReader = newReader
                captureWidth = newW
                captureHeight = newH
            }
            ScreenShareBridge.updateDimensions(newW, newH, preset)
        }.onSuccess {
            runCatching { oldReader?.close() }
        }.onFailure {
            runCatching { newReader.close() }
        }
    }

    private fun createConfiguredReader(width: Int, height: Int, bgHandler: Handler): ImageReader =
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3).apply {
            setOnImageAvailableListener({ reader ->
                val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                // Limita ingestão passiva (~2 fps) para manter bateria, CPU e RAM super baixos
                if (now - lastIngestAtMs < MIN_PASSIVE_INGEST_MS && latestCachedFrame != null) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                lastIngestAtMs = now
                ingestImage(image, now)
            }, bgHandler)
        }

    private fun ingestImage(image: Image, nowMs: Long) {
        var rawBitmap: Bitmap? = null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        var previewBmp: Bitmap? = null
        try {
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            buffer.rewind()
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + if (pixelStride > 0) rowPadding / pixelStride else 0
            rawBitmap = Bitmap.createBitmap(
                paddedWidth.coerceAtLeast(image.width),
                image.height,
                Bitmap.Config.ARGB_8888,
            )
            rawBitmap.copyPixelsFromBuffer(buffer)
            cropped = if (paddedWidth != image.width) {
                Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
            } else {
                rawBitmap
            }

            val preset = currentPreset
            val (dstW, dstH) = VisionAttachmentPolicy.computeScaledDimensions(
                srcWidth = cropped.width,
                srcHeight = cropped.height,
                maxEdge = preset.maxEdgePx,
            )
            scaled = if (dstW != cropped.width || dstH != cropped.height) {
                Bitmap.createScaledBitmap(cropped, dstW, dstH, true)
            } else {
                cropped
            }

            val signature = computeLuminanceSignature(scaled)
            if (signature.isLikelyBlank()) {
                return
            }

            val jpegBytes = encodeJpegBytes(scaled, preset) ?: return

            // Gera miniatura ultraleve (~180px) em memória para o HUD 3D ao vivo
            val (prevW, prevH) = VisionAttachmentPolicy.computeScaledDimensions(
                srcWidth = scaled.width,
                srcHeight = scaled.height,
                maxEdge = 180,
            )
            previewBmp = Bitmap.createScaledBitmap(scaled, prevW.coerceAtLeast(1), prevH.coerceAtLeast(1), true)
            val prevOut = ByteArrayOutputStream()
            previewBmp.compress(Bitmap.CompressFormat.JPEG, 58, prevOut)
            val previewB64 = Base64.encodeToString(prevOut.toByteArray(), Base64.NO_WRAP)

            val changeFromBaseline: Float?
            synchronized(frameLock) {
                changeFromBaseline = lastAnalyzedSignature?.let { signature.differencePercent(it) }
                latestCachedFrame = CachedFrame(
                    jpegBytes = jpegBytes,
                    widthPx = dstW,
                    heightPx = dstH,
                    signature = signature,
                    preset = preset,
                    capturedAtMs = nowMs,
                )
            }
            ScreenShareBridge.updatePreview(
                previewB64 = previewB64,
                changePercent = changeFromBaseline,
                width = dstW,
                height = dstH,
            )
        } catch (_: Exception) {
            // Falha transitória de frame ignorada com segurança
        } catch (_: OutOfMemoryError) {
            // Evita crash em dispositivos com memória apertada
        } finally {
            image.close()
            if (previewBmp != null && previewBmp !== scaled && previewBmp !== cropped && previewBmp !== rawBitmap) {
                previewBmp.recycle()
            }
            if (scaled != null && scaled !== cropped && scaled !== rawBitmap) {
                scaled.recycle()
            }
            if (cropped != null && cropped !== rawBitmap) {
                cropped.recycle()
            }
            rawBitmap?.recycle()
        }
    }

    internal fun captureForAnalysis(
        manualTrigger: Boolean,
        skipUnchanged: Boolean,
    ): ScreenCaptureOutcome {
        // Caso o buffer passivo ainda esteja vazio, tenta puxar imediatamente do reader
        if (latestCachedFrame == null) {
            val attempts = if (manualTrigger) 4 else 1
            for (attempt in 0 until attempts) {
                val image = synchronized(readerLock) {
                    runCatching { imageReader?.acquireLatestImage() }.getOrNull()
                }
                if (image != null) {
                    ingestImage(image, System.currentTimeMillis())
                    if (latestCachedFrame != null) break
                }
                if (attempt + 1 < attempts) {
                    try {
                        Thread.sleep(150L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
            }
        }

        val snapshot: CachedFrame
        val prevSignature: ScreenFrameSignature?
        synchronized(frameLock) {
            snapshot = latestCachedFrame ?: return ScreenCaptureOutcome.NoFrameYet
            prevSignature = lastAnalyzedSignature
        }

        if (snapshot.signature.isLikelyBlank()) {
            return ScreenCaptureOutcome.BlankScreen
        }

        val changePct = if (prevSignature == null) {
            100f
        } else {
            snapshot.signature.differencePercent(prevSignature)
        }

        if (ScreenFrameSignature.shouldSkipAutoAnalysis(
                skipUnchangedEnabled = skipUnchanged,
                manualTrigger = manualTrigger,
                hasPreviousAnalyzedFrame = prevSignature != null,
                changePercent = changePct,
            )
        ) {
            return ScreenCaptureOutcome.Unchanged(changePct)
        }

        synchronized(frameLock) {
            lastAnalyzedSignature = snapshot.signature
        }

        val b64 = Base64.encodeToString(snapshot.jpegBytes, Base64.NO_WRAP)
        val attachment = ImageAttachment(
            id = UUID.randomUUID().toString(),
            label = "Tela ${snapshot.widthPx}×${snapshot.heightPx}",
            mimeType = "image/jpeg",
            base64Data = b64,
            widthPx = snapshot.widthPx,
            heightPx = snapshot.heightPx,
            byteSize = snapshot.jpegBytes.size,
            imageDetail = snapshot.preset.imageDetail,
        )
        return ScreenCaptureOutcome.Ready(attachment = attachment, changePercent = changePct)
    }

    private fun computeLuminanceSignature(bitmap: Bitmap): ScreenFrameSignature {
        val grid = ScreenFrameSignature.GRID_SIZE
        val tiny = Bitmap.createScaledBitmap(bitmap, grid, grid, true)
        return try {
            val pixels = IntArray(grid * grid)
            tiny.getPixels(pixels, 0, grid, 0, 0, grid, grid)
            val luma = IntArray(pixels.size) { i ->
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                ((r * 299) + (g * 587) + (b * 114)) / 1000
            }
            ScreenFrameSignature.fromGrid(luma)
        } finally {
            if (tiny !== bitmap) tiny.recycle()
        }
    }

    private fun encodeJpegBytes(bitmap: Bitmap, preset: ScreenQualityPreset): ByteArray? {
        val out = ByteArrayOutputStream()
        for (q in preset.jpegQualities) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= preset.maxBytes) {
                return out.toByteArray()
            }
        }
        // Fallback para telas OCR muito densas: reduz 15% e comprime novamente antes de descartar
        val fallbackW = (bitmap.width * 0.85f).toInt().coerceAtLeast(320)
        val fallbackH = (bitmap.height * 0.85f).toInt().coerceAtLeast(320)
        val smaller = runCatching { Bitmap.createScaledBitmap(bitmap, fallbackW, fallbackH, true) }.getOrNull()
        if (smaller != null) {
            return try {
                out.reset()
                smaller.compress(Bitmap.CompressFormat.JPEG, preset.jpegQualities.last(), out)
                if (out.size() <= VisionAttachmentPolicy.MAX_IMAGE_BYTES) out.toByteArray() else null
            } finally {
                if (smaller !== bitmap) smaller.recycle()
            }
        }
        return if (out.size() <= VisionAttachmentPolicy.MAX_IMAGE_BYTES) out.toByteArray() else null
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            val dpi = resources.configuration.densityDpi.coerceAtLeast(160)
            Triple(bounds.width().coerceAtLeast(720), bounds.height().coerceAtLeast(1280), dpi)
        } else {
            val dm = resources.displayMetrics
            Triple(dm.widthPixels.coerceAtLeast(720), dm.heightPixels.coerceAtLeast(1280), dm.densityDpi.coerceAtLeast(160))
        }
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.screen_share_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.screen_share_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, ScreenShareVisionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.screen_share_notif_title))
            .setContentText(getString(R.string.screen_share_notif_text))
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, getString(R.string.screen_share_notif_stop), stopPi)
            .build()
    }

    private fun releaseCapture(
        error: String?,
        keepForeground: Boolean = false,
        notifyDetach: Boolean = true,
    ) {
        synchronized(frameLock) {
            latestCachedFrame = null
            lastAnalyzedSignature = null
        }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        val readerToClose = synchronized(readerLock) {
            val r = imageReader
            imageReader = null
            r
        }
        runCatching { readerToClose?.close() }
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        handler = null
        if (!keepForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        if (notifyDetach) {
            ScreenShareBridge.detach(error)
        }
    }

    override fun onDestroy() {
        releaseCapture(null)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "br.com.cue.agentico.action.SCREEN_SHARE_START"
        const val ACTION_STOP = "br.com.cue.agentico.action.SCREEN_SHARE_STOP"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_QUALITY_PRESET = "extra_quality_preset"
        private const val CHANNEL_ID = "anyclick_screen_share_vision"
        private const val NOTIFICATION_ID = 4207
        private const val MIN_PASSIVE_INGEST_MS = 450L

        fun start(
            context: Context,
            resultCode: Int,
            resultData: Intent,
            qualityPreset: ScreenQualityPreset = ScreenQualityPreset.SHARP,
        ): Boolean = runCatching {
            val intent = Intent(context, ScreenShareVisionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
                putExtra(EXTRA_QUALITY_PRESET, qualityPreset.name)
            }
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, ScreenShareVisionService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }
}
