package br.com.cue.agentico.core

/**
 * Modelos do Assistente Flutuante sobre outros aplicativos.
 * Suporta 4 modos de exibição e os 11 estados sincronizados com o overlay nativo.
 */
enum class AssistantDisplayMode(val labelPt: String, val descriptionPt: String) {
    COMPACT("Compacto", "Somente ícone flutuante"),
    EXPANDED("Expandido", "Campo rápido e controles de voz"),
    CONVERSATION("Conversação", "Histórico completo e respostas"),
    VOICE("Voz", "Gravação explícita e resposta falada"),
    LIVE_VISION("Tempo Real", "Câmera e tela compartilhada ao vivo"),
}

enum class AssistantVisualState(val wireKey: String, val labelPt: String) {
    IDLE("idle", "Inativo"),
    LISTENING("listening", "Ouvindo"),
    TRANSCRIBING("transcribing", "Convertendo fala"),
    THINKING("thinking", "Pensando"),
    EXECUTING("executing", "Executando"),
    WAITING_APPROVAL("waiting_approval", "Aguardando aprovação"),
    SPEAKING("speaking", "Falando"),
    PAUSED("paused", "Pausado"),
    CANCELLED("cancelled", "Cancelado"),
    COMPLETED("completed", "Concluído"),
    ERROR("error", "Erro");

    fun toOverlayState(): OverlayState = when (this) {
        IDLE, COMPLETED -> OverlayState.DONE
        LISTENING, TRANSCRIBING, THINKING -> OverlayState.ANALYZING
        EXECUTING, SPEAKING -> OverlayState.EXECUTING
        WAITING_APPROVAL -> OverlayState.AWAITING_CONFIRMATION
        PAUSED -> OverlayState.PAUSED
        CANCELLED, ERROR -> OverlayState.CANCELLED
    }
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

data class ProviderTelemetry(
    val providerLabel: String,
    val requestedReasoning: ReasoningLevel,
    val effectiveReasoning: ReasoningLevel?,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val durationMs: Long? = null,
)

data class ImageAttachment(
    val id: String,
    val label: String,
    val mimeType: String,
    val base64Data: String,
    val widthPx: Int,
    val heightPx: Int,
    val byteSize: Int,
    val imageDetail: String = "auto",
) {
    fun toDataUrl(): String = "data:$mimeType;base64,$base64Data"

    fun sizeKbLabel(): String {
        val kb = (byteSize / 1024).coerceAtLeast(1)
        return "$kb KB"
    }
}

object VisionAttachmentPolicy {
    const val MAX_IMAGES_PER_MESSAGE: Int = 4
    const val MAX_IMAGE_EDGE_PX: Int = 1024
    const val MAX_IMAGE_BYTES: Int = 750 * 1024
    const val MAX_HISTORY_IMAGE_MESSAGES: Int = 4
    const val DEFAULT_IMAGE_PROMPT: String = "Descreva e analise esta imagem em detalhes."
    val SUPPORTED_MIME_TYPES: Set<String> = setOf("image/jpeg", "image/png", "image/webp")

    fun canAttach(currentCount: Int): Boolean = currentCount < MAX_IMAGES_PER_MESSAGE

    fun shouldIncludeImagesForIndex(index: Int, totalMessages: Int): Boolean {
        if (totalMessages <= 0 || index < 0 || index >= totalMessages) return false
        return index >= (totalMessages - MAX_HISTORY_IMAGE_MESSAGES).coerceAtLeast(0)
    }

    fun computeSampleSize(srcWidth: Int, srcHeight: Int, maxEdge: Int = MAX_IMAGE_EDGE_PX): Int {
        var sample = 1
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        while (safeW / (sample * 2) >= maxEdge || safeH / (sample * 2) >= maxEdge) {
            sample *= 2
        }
        return sample
    }

    fun computeScaledDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxEdge: Int = MAX_IMAGE_EDGE_PX,
    ): Pair<Int, Int> {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val longest = maxOf(safeW, safeH)
        if (longest <= maxEdge) return safeW to safeH
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val dstW = (safeW * ratio).toInt().coerceAtLeast(1)
        val dstH = (safeH * ratio).toInt().coerceAtLeast(1)
        return dstW to dstH
    }

    fun validateAttachment(mimeType: String, byteSize: Int, base64Data: String): String? = when {
        mimeType.lowercase() !in SUPPORTED_MIME_TYPES -> "Formato de imagem não suportado (use JPEG, PNG ou WEBP)."
        byteSize <= 0 || base64Data.isBlank() -> "Imagem vazia ou ilegível."
        byteSize > MAX_IMAGE_BYTES -> "Imagem acima do limite seguro de ${MAX_IMAGE_BYTES / 1024} KB."
        else -> null
    }

    fun effectivePromptText(rawText: String, attachmentCount: Int): String {
        val trimmed = rawText.trim()
        return if (trimmed.isEmpty() && attachmentCount > 0) DEFAULT_IMAGE_PROMPT else trimmed
    }
}

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestampMs: Long,
    val telemetry: ProviderTelemetry? = null,
    val isLocalNotice: Boolean = false,
    val attachments: List<ImageAttachment> = emptyList(),
)

data class FloatingAssistantConfig(
    val displayMode: AssistantDisplayMode = AssistantDisplayMode.COMPACT,
    val visualState: AssistantVisualState = AssistantVisualState.IDLE,
    val opacity: Float = 0.94f,
    val scale: Float = 1.0f,
    val borderWidthDp: Int = SpecConstants.VISUAL_BORDER_DEFAULT_DP,
    val ttsVolume: Float = 0.9f,
    val ttsLanguageTag: String = "pt-BR",
    val ttsVoiceName: String? = null,
    val modelId: String = "openai/gpt-4o-mini",
    val hiddenTemporarily: Boolean = false,
) {
    fun normalized(): FloatingAssistantConfig = copy(
        opacity = opacity.coerceIn(0.45f, 1.0f),
        scale = scale.coerceIn(0.8f, 1.35f),
        borderWidthDp = borderWidthDp.coerceIn(
            SpecConstants.VISUAL_BORDER_MIN_DP,
            SpecConstants.VISUAL_BORDER_MAX_DP,
        ),
        ttsVolume = ttsVolume.coerceIn(0f, 1f),
    )
}
