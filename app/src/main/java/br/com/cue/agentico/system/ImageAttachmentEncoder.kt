package br.com.cue.agentico.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.VisionAttachmentPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

sealed class ImageEncodeResult {
    data class Success(val attachment: ImageAttachment) : ImageEncodeResult()
    data class Failure(val messagePt: String) : ImageEncodeResult()
}

/**
 * Codificador seguro de imagens selecionadas via Android Photo Picker (sem permissões de mídia):
 * - Lê somente metadados primeiro (inJustDecodeBounds) para evitar OOM.
 * - Aplica rotação EXIF corretamente.
 * - Redimensiona para no máximo 1024 px no maior lado e comprime para JPEG <= 750 KB em memória.
 * - Nunca grava imagens em disco.
 */
object ImageAttachmentEncoder {
    private const val MIME_JPEG = "image/jpeg"
    private val QUALITY_STEPS = intArrayOf(82, 70, 56, 42, 30)

    suspend fun encodeFromUri(
        context: Context,
        uri: Uri,
        label: String = "Imagem",
    ): ImageEncodeResult = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext ImageEncodeResult.Failure("Não foi possível abrir a imagem selecionada.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext ImageEncodeResult.Failure("O arquivo selecionado não é uma imagem válida.")
            }

            val sampleSize = VisionAttachmentPolicy.computeSampleSize(
                srcWidth = bounds.outWidth,
                srcHeight = bounds.outHeight,
                maxEdge = VisionAttachmentPolicy.MAX_IMAGE_EDGE_PX,
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampled = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext ImageEncodeResult.Failure("Falha ao decodificar a imagem.")

            val orientation = readExifOrientation(resolver, uri)
            val oriented = rotateIfNeeded(sampled, orientation)
            if (oriented !== sampled) sampled.recycle()

            val (dstW, dstH) = VisionAttachmentPolicy.computeScaledDimensions(
                srcWidth = oriented.width,
                srcHeight = oriented.height,
                maxEdge = VisionAttachmentPolicy.MAX_IMAGE_EDGE_PX,
            )
            val finalBitmap = if (dstW != oriented.width || dstH != oriented.height) {
                Bitmap.createScaledBitmap(oriented, dstW, dstH, true).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val compressedBytes = try {
                compressToJpegBudget(finalBitmap)
            } finally {
                finalBitmap.recycle()
            } ?: return@withContext ImageEncodeResult.Failure(
                "Não foi possível reduzir a imagem abaixo de ${VisionAttachmentPolicy.MAX_IMAGE_BYTES / 1024} KB.",
            )

            val base64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
            val validationError = VisionAttachmentPolicy.validateAttachment(
                mimeType = MIME_JPEG,
                byteSize = compressedBytes.size,
                base64Data = base64,
            )
            if (validationError != null) {
                return@withContext ImageEncodeResult.Failure(validationError)
            }

            ImageEncodeResult.Success(
                ImageAttachment(
                    id = UUID.randomUUID().toString(),
                    label = label.ifBlank { "Imagem" },
                    mimeType = MIME_JPEG,
                    base64Data = base64,
                    widthPx = dstW,
                    heightPx = dstH,
                    byteSize = compressedBytes.size,
                ),
            )
        } catch (_: OutOfMemoryError) {
            ImageEncodeResult.Failure("Memória insuficiente para processar a imagem selecionada.")
        } catch (_: SecurityException) {
            ImageEncodeResult.Failure("Sem acesso à imagem selecionada.")
        } catch (_: Exception) {
            ImageEncodeResult.Failure("Falha inesperada ao processar a imagem.")
        }
    }

    fun decodeThumbnail(base64Data: String, maxEdgePx: Int = 256): Bitmap? = try {
        val raw = Base64.decode(base64Data, Base64.NO_WRAP)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = VisionAttachmentPolicy.computeSampleSize(
                    bounds.outWidth,
                    bounds.outHeight,
                    maxEdgePx,
                )
            }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        }
    } catch (_: Exception) {
        null
    }

    private fun readExifOrientation(resolver: android.content.ContentResolver, uri: Uri): Int = try {
        resolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun compressToJpegBudget(bitmap: Bitmap): ByteArray? {
        val out = ByteArrayOutputStream()
        for (quality in QUALITY_STEPS) {
            out.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= VisionAttachmentPolicy.MAX_IMAGE_BYTES) {
                return out.toByteArray()
            }
        }
        return null
    }
}
