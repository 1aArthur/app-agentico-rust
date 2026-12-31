package br.com.cue.agentico.core

/**
 * Ações executadas por tarefa: 4/12/24/30/infinito (local/reversível).
 * Lote efetivo = min(escolhido, maxPlanSteps do raciocínio).
 */
sealed class BatchSize {
    data class Finite(val limit: Int) : BatchSize()
    data object InfiniteLocalOnly : BatchSize()

    fun labelPt(): String = when (this) {
        is Finite -> "$limit ações"
        InfiniteLocalOnly -> "Infinito (local)"
    }

    companion object {
        val DEFAULT: BatchSize = Finite(SpecConstants.BATCH_DEFAULT)
    }
}

sealed class BatchWindow {
    data class Finite(val limit: Int) : BatchWindow()
    data object InfiniteLocalOnly : BatchWindow()

    val isFinite: Boolean get() = this is Finite

    fun displayValue(): String = when (this) {
        is Finite -> limit.toString()
        InfiniteLocalOnly -> "∞ local"
    }

    companion object {
        fun effective(config: BatchSize, level: ReasoningLevel): BatchWindow = when (config) {
            is BatchSize.Finite -> Finite(minOf(config.limit, level.maxPlanSteps))
            BatchSize.InfiniteLocalOnly -> InfiniteLocalOnly
        }
    }
}

enum class BatchEvent {
    CONTINUE,
    REEVALUATION_NEEDED,
}

data class BatchTracker(
    val window: BatchWindow,
    val verifiedInCurrentBatch: Int = 0,
    val verifiedTotal: Int = 0,
    val requestsUsed: Int = 1,
) {
    fun recordVerified(): Pair<BatchTracker, BatchEvent> {
        val nextInBatch = verifiedInCurrentBatch + 1
        val nextTotal = verifiedTotal + 1
        val event = when (window) {
            is BatchWindow.Finite -> if (nextInBatch >= window.limit) BatchEvent.REEVALUATION_NEEDED else BatchEvent.CONTINUE
            BatchWindow.InfiniteLocalOnly -> BatchEvent.CONTINUE
        }
        return copy(
            verifiedInCurrentBatch = nextInBatch,
            verifiedTotal = nextTotal,
        ) to event
    }

    fun startNextBatch(hasRemainingActions: Boolean): BatchTracker = copy(
        verifiedInCurrentBatch = 0,
        requestsUsed = if (hasRemainingActions) requestsUsed + 1 else requestsUsed,
    )

    fun externalEffectAllowedInWindow(isLocalReversiblePreauthorized: Boolean): Boolean = when (window) {
        is BatchWindow.Finite -> true
        BatchWindow.InfiniteLocalOnly -> isLocalReversiblePreauthorized
    }

    companion object {
        const val INFINITE_STILL_HAS_OPERATIONAL_TOKEN_LIMIT: Boolean = true
    }
}
