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

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val text: String,
    val timestampMs: Long,
    val telemetry: ProviderTelemetry? = null,
    val isLocalNotice: Boolean = false,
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
