package br.com.cue.agentico.core

/**
 * Overlay de luz branca: SOMENTE indicador visual de estado.
 * Nunca captura tela por si só; nunca cobre conteúdo central;
 * borda configurável 4–10dp (padrão 6dp), borda dupla 8dp em Aguardando/Reavaliação.
 * Reduzir movimento vence sempre.
 */
enum class OverlayState(val labelPt: String, val wireKey: String) {
    ANALYZING("AnyClick Agent analisando", "analyzing"),
    EXECUTING("AnyClick Agent executando", "executing"),
    AWAITING_CONFIRMATION("Aguardando sua confirmação", "awaiting_confirmation"),
    PAUSED("AnyClick Agent pausado", "paused"),
    CANCELLED("Tarefa cancelada", "cancelled"),
    DONE("Tarefa concluída", "done"),
    REEVALUATION("Reavaliando próximo lote", "reevaluation"),
}

enum class OverlayEvent {
    START_ANALYZING,
    BEGIN_EXECUTING,
    NEED_CONFIRMATION,
    BATCH_FINISHED,
    PAUSE,
    RESUME,
    CANCEL,
    FINISH,
}

data class OverlayVisual(
    val state: OverlayState,
    val borderDp: Int,
    val doubleBorder: Boolean,
    val brightnessScale: Float,
    val touchStripDp: Int,
    val animated: Boolean,
    val interceptionLimitedToDedicatedStripAndControls: Boolean = true,
    val coversCentralContent: Boolean = false,
    val capturesScreenByItself: Boolean = false,
)

object OverlayMachine {
    const val SCREEN_READ_REQUIRES_EXPLICIT_SESSION_ACTION: Boolean = true
    const val NO_RAPID_FLASH_OR_STROBE: Boolean = true

    fun transition(from: OverlayState, event: OverlayEvent): OverlayState = when (from to event) {
        OverlayState.ANALYZING to OverlayEvent.BEGIN_EXECUTING -> OverlayState.EXECUTING
        OverlayState.ANALYZING to OverlayEvent.CANCEL -> OverlayState.CANCELLED
        OverlayState.ANALYZING to OverlayEvent.PAUSE -> OverlayState.PAUSED
        OverlayState.ANALYZING to OverlayEvent.START_ANALYZING -> OverlayState.ANALYZING
        OverlayState.EXECUTING to OverlayEvent.NEED_CONFIRMATION -> OverlayState.AWAITING_CONFIRMATION
        OverlayState.EXECUTING to OverlayEvent.BATCH_FINISHED -> OverlayState.REEVALUATION
        OverlayState.EXECUTING to OverlayEvent.PAUSE -> OverlayState.PAUSED
        OverlayState.EXECUTING to OverlayEvent.CANCEL -> OverlayState.CANCELLED
        OverlayState.EXECUTING to OverlayEvent.FINISH -> OverlayState.DONE
        OverlayState.AWAITING_CONFIRMATION to OverlayEvent.BEGIN_EXECUTING -> OverlayState.EXECUTING
        OverlayState.AWAITING_CONFIRMATION to OverlayEvent.PAUSE -> OverlayState.PAUSED
        OverlayState.AWAITING_CONFIRMATION to OverlayEvent.CANCEL -> OverlayState.CANCELLED
        OverlayState.PAUSED to OverlayEvent.RESUME -> OverlayState.ANALYZING
        OverlayState.PAUSED to OverlayEvent.CANCEL -> OverlayState.CANCELLED
        OverlayState.REEVALUATION to OverlayEvent.BEGIN_EXECUTING -> OverlayState.EXECUTING
        OverlayState.REEVALUATION to OverlayEvent.PAUSE -> OverlayState.PAUSED
        OverlayState.REEVALUATION to OverlayEvent.CANCEL -> OverlayState.CANCELLED
        OverlayState.REEVALUATION to OverlayEvent.FINISH -> OverlayState.DONE
        OverlayState.CANCELLED to OverlayEvent.START_ANALYZING -> OverlayState.ANALYZING
        OverlayState.DONE to OverlayEvent.START_ANALYZING -> OverlayState.ANALYZING
        else -> from
    }

    fun visualFor(
        state: OverlayState,
        reduceMotion: Boolean,
        configuredBorderDp: Int = SpecConstants.VISUAL_BORDER_DEFAULT_DP,
    ): OverlayVisual {
        val clampedBase = configuredBorderDp.coerceIn(
            SpecConstants.VISUAL_BORDER_MIN_DP,
            SpecConstants.VISUAL_BORDER_MAX_DP,
        )
        val (borderDp, doubleBorder, brightness) = when (state) {
            OverlayState.ANALYZING -> Triple(clampedBase, false, SpecConstants.BRIGHTNESS_ANALYZING)
            OverlayState.EXECUTING -> Triple(clampedBase, false, SpecConstants.BRIGHTNESS_EXECUTING)
            OverlayState.AWAITING_CONFIRMATION -> Triple(8, true, SpecConstants.BRIGHTNESS_AWAITING_CONFIRMATION)
            OverlayState.REEVALUATION -> Triple(8, true, SpecConstants.BRIGHTNESS_AWAITING_CONFIRMATION)
            OverlayState.PAUSED, OverlayState.CANCELLED -> Triple(SpecConstants.VISUAL_BORDER_MIN_DP, false, SpecConstants.BRIGHTNESS_PAUSED_CANCELLED)
            OverlayState.DONE -> Triple(clampedBase, false, SpecConstants.BRIGHTNESS_DONE)
        }
        return OverlayVisual(
            state = state,
            borderDp = borderDp.coerceIn(SpecConstants.VISUAL_BORDER_MIN_DP, SpecConstants.VISUAL_BORDER_MAX_DP),
            doubleBorder = doubleBorder,
            brightnessScale = brightness,
            touchStripDp = SpecConstants.VISUAL_TOUCH_STRIP_DP,
            animated = !reduceMotion && state != OverlayState.PAUSED && state != OverlayState.CANCELLED,
        )
    }
}
