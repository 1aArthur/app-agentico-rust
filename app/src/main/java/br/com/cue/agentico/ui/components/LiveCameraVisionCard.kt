package br.com.cue.agentico.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.VisionAttachmentPolicy
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonGlow
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Leitor visual Camera2 em tempo real (somente com câmera visível e consentimento explícito).
 * Fecha imediatamente em ON_PAUSE / ON_STOP / tela sensível / saída do modo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCameraVisionCard(
    hasCameraPermission: Boolean,
    providerSupportsVision: Boolean,
    providerLabel: String,
    sensitiveScreen: Boolean,
    isGenerating: Boolean,
    autoReadingEnabled: Boolean,
    intervalSeconds: Int,
    speakLiveReplies: Boolean,
    latestReadingText: String?,
    reduceMotion: Boolean,
    onRequestCameraPermission: () -> Unit,
    onToggleAutoReading: (Boolean) -> Unit,
    onSelectInterval: (Int) -> Unit,
    onToggleSpeakReplies: (Boolean) -> Unit,
    onAnalyzeFrame: (ImageAttachment, Boolean) -> Unit,
    onStatusError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var useFrontCamera by remember { mutableStateOf(false) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCapturingFrame by remember { mutableStateOf(false) }
    var countdownSec by remember { mutableIntStateOf(intervalSeconds) }
    var lifecycleResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            lifecycleResumed = event != Lifecycle.Event.ON_PAUSE &&
                event != Lifecycle.Event.ON_STOP &&
                event != Lifecycle.Event.ON_DESTROY
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val shouldOpenCamera = hasCameraPermission && lifecycleResumed && !sensitiveScreen
    var activeDevice by remember { mutableStateOf<CameraDevice?>(null) }
    var activeSession by remember { mutableStateOf<CameraCaptureSession?>(null) }
    var bgThread by remember { mutableStateOf<HandlerThread?>(null) }

    fun closeCamera() {
        runCatching { activeSession?.close() }
        activeSession = null
        runCatching { activeDevice?.close() }
        activeDevice = null
        cameraReady = false
        bgThread?.quitSafely()
        bgThread = null
    }

    @SuppressLint("MissingPermission")
    fun openCamera(view: TextureView) {
        if (!shouldOpenCamera || !view.isAvailable) return
        closeCamera()
        cameraError = null
        val thread = HandlerThread("AnyClickLiveVision").apply { start() }
        bgThread = thread
        val handler = Handler(thread.looper)
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (manager == null) {
            cameraError = "CameraManager indisponível neste dispositivo."
            return
        }
        val targetFacing = if (useFrontCamera) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val cameraId = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == targetFacing
            } ?: manager.cameraIdList.firstOrNull()
        }.getOrNull()

        if (cameraId == null) {
            cameraError = "Nenhuma câmera encontrada neste dispositivo."
            return
        }

        val texture = view.surfaceTexture ?: return
        texture.setDefaultBufferSize(1280, 720)
        val previewSurface = Surface(texture)

        runCatching {
            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        activeDevice = camera
                        val request = runCatching {
                            camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(previewSurface)
                                set(
                                    CaptureRequest.CONTROL_AF_MODE,
                                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                )
                            }
                        }.getOrNull() ?: return
                        runCatching {
                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(
                                listOf(previewSurface),
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigured(session: CameraCaptureSession) {
                                        activeSession = session
                                        runCatching {
                                            session.setRepeatingRequest(request.build(), null, handler)
                                            cameraReady = true
                                        }.onFailure {
                                            cameraError = "Falha ao iniciar prévia da câmera."
                                        }
                                    }

                                    override fun onConfigureFailed(session: CameraCaptureSession) {
                                        cameraError = "Não foi possível configurar a sessão da câmera."
                                    }
                                },
                                handler,
                            )
                        }.onFailure {
                            cameraError = "Falha ao criar sessão da câmera."
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        cameraReady = false
                        runCatching { camera.close() }
                        if (activeDevice === camera) activeDevice = null
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        cameraReady = false
                        cameraError = "Erro na câmera (código $error)."
                        runCatching { camera.close() }
                        if (activeDevice === camera) activeDevice = null
                    }
                },
                handler,
            )
        }.onFailure {
            cameraError = "Não foi possível abrir a câmera agora."
            onStatusError("Não foi possível abrir a câmera.")
        }
    }

    LaunchedEffect(shouldOpenCamera, useFrontCamera, textureViewRef) {
        val view = textureViewRef
        if (shouldOpenCamera && view != null && view.isAvailable) {
            openCamera(view)
        } else {
            closeCamera()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onToggleAutoReading(false)
            closeCamera()
        }
    }

    suspend fun captureAndSendFrame() {
        val view = textureViewRef ?: return
        if (!cameraReady || isCapturingFrame || isGenerating || sensitiveScreen) return
        if (!providerSupportsVision) {
            onStatusError("O provedor $providerLabel não suporta leitura visual.")
            return
        }
        isCapturingFrame = true
        try {
            val rawBmp = withContext(Dispatchers.Main) { view.bitmap } ?: return
            val attachment = withContext(Dispatchers.IO) {
                encodeFrameBitmap(rawBmp)
            }
            if (attachment != null) {
                onAnalyzeFrame(attachment, speakLiveReplies)
            }
        } finally {
            isCapturingFrame = false
        }
    }

    // Loop de leitura em tempo real controlado pelo usuário (intervalo explícito)
    LaunchedEffect(autoReadingEnabled, intervalSeconds, cameraReady, shouldOpenCamera, isGenerating) {
        if (!autoReadingEnabled || intervalSeconds <= 0 || !cameraReady || !shouldOpenCamera) {
            countdownSec = intervalSeconds
            return@LaunchedEffect
        }
        var remaining = intervalSeconds
        while (autoReadingEnabled && cameraReady && shouldOpenCamera) {
            countdownSec = remaining
            delay(1_000L)
            remaining -= 1
            if (remaining <= 0) {
                if (!isGenerating && !isCapturingFrame) {
                    captureAndSendFrame()
                }
                remaining = intervalSeconds
            }
        }
    }

    var manualCaptureTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(manualCaptureTrigger) {
        if (manualCaptureTrigger > 0) {
            captureAndSendFrame()
        }
    }

    val infinite = rememberInfiniteTransition(label = "live_scan_line")
    val scanY by if (!reduceMotion && cameraReady && (autoReadingEnabled || isGenerating)) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "scan_y",
        )
    } else {
        remember { mutableStateOf(-1f) }
    }

    SculptedPanel(
        modifier = modifier,
        highlightBorder = if (autoReadingEnabled && cameraReady) CrimsonBright else CrimsonPrimary.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (cameraReady) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                    contentDescription = null,
                    tint = if (cameraReady) CrimsonBright else MutedSteel,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Leitura Visual em Tempo Real",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LuminousWhite,
                    )
                    Text(
                        text = if (providerSupportsVision) {
                            "$providerLabel · Visão ativa"
                        } else {
                            "$providerLabel · Somente texto (troque em Config)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (providerSupportsVision) IceSilver else WarningAmber,
                    )
                }
            }
            if (hasCameraPermission && cameraReady) {
                IconButton(
                    onClick = { useFrontCamera = !useFrontCamera },
                    modifier = Modifier.testTag("live_vision_switch_camera"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Alternar câmera",
                        tint = IceSilver,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!hasCameraPermission) {
            InsetWell3d(borderColor = WarningAmber.copy(alpha = 0.55f)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Permissão de câmera solicitada apenas ao tocar abaixo. Nenhuma gravação é feita em segundo plano.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IceSilver,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ReliefButton3d(
                        label = "Ativar câmera ao vivo",
                        icon = Icons.Rounded.Videocam,
                        kind = ButtonKind.CONFIRM,
                        onClick = onRequestCameraPermission,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "live_vision_grant_camera_button",
                    )
                }
            }
        } else if (sensitiveScreen) {
            InsetWell3d(borderColor = WarningAmber.copy(alpha = 0.7f)) {
                Text(
                    text = "Câmera suspensa automaticamente em tela sensível (fail-closed).",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber,
                )
            }
        } else {
            val viewShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(viewShape)
                    .background(Color(0xFF0A0204))
                    .border(
                        width = 1.4.dp,
                        color = if (autoReadingEnabled && cameraReady) CrimsonBright else CrimsonPrimary.copy(alpha = 0.55f),
                        shape = viewShape,
                    )
                    .drawWithContent {
                        drawContent()
                        // Mira 3D nos cantos
                        val corner = 22.dp.toPx()
                        val stroke = 2.6.dp.toPx()
                        val c = CrimsonBright.copy(alpha = if (cameraReady) 0.85f else 0.35f)
                        drawLine(c, Offset(12f, 12f), Offset(12f + corner, 12f), stroke)
                        drawLine(c, Offset(12f, 12f), Offset(12f, 12f + corner), stroke)
                        drawLine(c, Offset(size.width - 12f, 12f), Offset(size.width - 12f - corner, 12f), stroke)
                        drawLine(c, Offset(size.width - 12f, 12f), Offset(size.width - 12f, 12f + corner), stroke)
                        drawLine(c, Offset(12f, size.height - 12f), Offset(12f + corner, size.height - 12f), stroke)
                        drawLine(c, Offset(12f, size.height - 12f), Offset(12f, size.height - 12f - corner), stroke)
                        drawLine(c, Offset(size.width - 12f, size.height - 12f), Offset(size.width - 12f - corner, size.height - 12f), stroke)
                        drawLine(c, Offset(size.width - 12f, size.height - 12f), Offset(size.width - 12f, size.height - 12f - corner), stroke)
                        // Varredura laser carmesim quando analisando em tempo real
                        if (scanY in 0f..1f) {
                            val y = size.height * scanY
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, CrimsonGlow.copy(alpha = 0.36f), Color.Transparent),
                                    startY = y - 24f,
                                    endY = y + 24f,
                                ),
                            )
                            drawLine(CrimsonBright.copy(alpha = 0.9f), Offset(0f, y), Offset(size.width, y), 2.2f)
                        }
                    },
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                    textureViewRef = this@apply
                                    if (shouldOpenCamera) openCamera(this@apply)
                                }

                                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                    closeCamera()
                                    if (textureViewRef === this@apply) textureViewRef = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                            }
                            textureViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Surface(
                    color = Color(0xD8140307),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (autoReadingEnabled) CrimsonBright else MutedSteel.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = when {
                            cameraError != null -> cameraError.orEmpty()
                            isGenerating || isCapturingFrame -> "Analisando quadro..."
                            autoReadingEnabled && intervalSeconds > 0 -> "AO VIVO · próximo em ${countdownSec}s"
                            cameraReady -> "Pronta · modo manual"
                            else -> "Iniciando câmera..."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (cameraError != null) DestructiveEdge else LuminousWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReliefButton3d(
                    label = if (autoReadingEnabled) "Pausar ao vivo" else "Iniciar ao vivo",
                    icon = if (autoReadingEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    kind = if (autoReadingEnabled) ButtonKind.DESTRUCTIVE else ButtonKind.CONFIRM,
                    onClick = { onToggleAutoReading(!autoReadingEnabled) },
                    enabled = cameraReady && providerSupportsVision && intervalSeconds > 0,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.weight(1f),
                    testTag = "live_vision_toggle_button",
                )
                ActionButton3dCompact(
                    label = "Ler agora",
                    icon = Icons.Rounded.Videocam,
                    tint = CrimsonBright,
                    enabled = cameraReady && providerSupportsVision && !isGenerating && !isCapturingFrame,
                    reduceMotion = reduceMotion,
                    onClick = { manualCaptureTrigger++ },
                    modifier = Modifier.width(124.dp),
                    testTag = "live_vision_capture_now_button",
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(0 to "Manual", 3 to "3s", 5 to "5s", 8 to "8s").forEach { (sec, label) ->
                    FilterChip(
                        selected = intervalSeconds == sec,
                        onClick = { onSelectInterval(sec) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonPrimary.copy(alpha = 0.28f),
                            selectedLabelColor = LuminousWhite,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Ler resposta em voz alta (TTS)",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceSilver,
                )
                Switch(
                    checked = speakLiveReplies,
                    onCheckedChange = onToggleSpeakReplies,
                )
            }

            if (!latestReadingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                InsetWell3d(borderColor = CrimsonBright.copy(alpha = 0.45f)) {
                    Column {
                        Text(
                            text = "ÚLTIMA LEITURA",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = CrimsonBright,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = latestReadingText,
                            style = MaterialTheme.typography.bodySmall,
                            color = LuminousWhite,
                        )
                    }
                }
            }
        }
    }
}

private fun encodeFrameBitmap(source: Bitmap): ImageAttachment? {
    val (dstW, dstH) = VisionAttachmentPolicy.computeScaledDimensions(
        srcWidth = source.width,
        srcHeight = source.height,
        maxEdge = 896,
    )
    val scaled = if (dstW != source.width || dstH != source.height) {
        Bitmap.createScaledBitmap(source, dstW, dstH, true).also {
            if (it !== source) source.recycle()
        }
    } else {
        source
    }
    return try {
        val out = ByteArrayOutputStream()
        for (q in intArrayOf(78, 64, 50, 36)) {
            out.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= VisionAttachmentPolicy.MAX_IMAGE_BYTES) {
                val bytes = out.toByteArray()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                return ImageAttachment(
                    id = UUID.randomUUID().toString(),
                    label = "Quadro ao vivo",
                    mimeType = "image/jpeg",
                    base64Data = b64,
                    widthPx = dstW,
                    heightPx = dstH,
                    byteSize = bytes.size,
                )
            }
        }
        null
    } finally {
        scaled.recycle()
    }
}
