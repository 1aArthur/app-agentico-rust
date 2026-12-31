package br.com.cue.agentico.core

/**
 * Interrupção por gesto escolhível pelo usuário.
 * Fail-closed: sem sessão ativa, em tela sensível, toque não físico ou
 * sintético do agente -> nunca interrompe.
 */
enum class GestureOption(val labelPt: String, val descriptionPt: String) {
    NONE("Nenhum", "Apenas botões de tela"),
    TAP("Toque", "Toque para parar o passo atual"),
    SWIPE_LEFT("Deslizar ←", "Cancelar tarefa ao deslizar para a esquerda"),
    SWIPE_RIGHT("Deslizar →", "Cancelar tarefa ao deslizar para a direita"),
    SWIPE_BOTH("Ambos os lados", "Padrão seguro: deslize ← ou → cancela"),
    TAP_AND_SWIPE("Toque + deslize", "Toque para parar · deslize para cancelar");

    companion object {
        val DEFAULT: GestureOption = SWIPE_BOTH
    }
}

enum class GestureKind {
    TAP,
    SWIPE_LEFT,
    SWIPE_RIGHT,
}

data class GestureEvent(
    val kind: GestureKind,
    val displacementDp: Float,
    val durationMs: Long,
    val predominantlyHorizontal: Boolean,
    val isRealPhysicalTouch: Boolean,
    val isSyntheticFromAgent: Boolean,
    val sessionActive: Boolean,
    val onSensitiveScreen: Boolean,
)

enum class GestureOutcome(val labelPt: String) {
    IGNORED("Ignorado"),
    INTERRUPT_NOW("Parar passo agora"),
    CANCEL_TASK_DISCARD_QUEUE("Cancelar tarefa e descartar fila"),
}

object GesturePolicy {
    const val SWIPE_MIN_DP: Float = 64f
    const val SWIPE_MAX_MS: Long = 400L

    private fun validSwipe(e: GestureEvent): Boolean =
        e.displacementDp >= SWIPE_MIN_DP &&
            e.durationMs <= SWIPE_MAX_MS &&
            e.predominantlyHorizontal

    fun evaluate(option: GestureOption, e: GestureEvent): GestureOutcome {
        if (!e.sessionActive || e.onSensitiveScreen || !e.isRealPhysicalTouch || e.isSyntheticFromAgent) {
            return GestureOutcome.IGNORED
        }
        return when {
            option == GestureOption.NONE -> GestureOutcome.IGNORED
            (option == GestureOption.TAP || option == GestureOption.TAP_AND_SWIPE) &&
                e.kind == GestureKind.TAP -> GestureOutcome.INTERRUPT_NOW
            (option == GestureOption.SWIPE_LEFT || option == GestureOption.SWIPE_BOTH || option == GestureOption.TAP_AND_SWIPE) &&
                e.kind == GestureKind.SWIPE_LEFT && validSwipe(e) -> GestureOutcome.CANCEL_TASK_DISCARD_QUEUE
            (option == GestureOption.SWIPE_RIGHT || option == GestureOption.SWIPE_BOTH || option == GestureOption.TAP_AND_SWIPE) &&
                e.kind == GestureKind.SWIPE_RIGHT && validSwipe(e) -> GestureOutcome.CANCEL_TASK_DISCARD_QUEUE
            else -> GestureOutcome.IGNORED
        }
    }

    fun consumedByAgentControl(outcome: GestureOutcome): Boolean = outcome != GestureOutcome.IGNORED
    fun propagatesToUnderlyingApp(@Suppress("UNUSED_PARAMETER") outcome: GestureOutcome): Boolean = false
}
