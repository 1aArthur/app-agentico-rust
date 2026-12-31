package br.com.cue.agentico.core

/**
 * Perfis de timing Low/Medium/Fast + tempos protegidos + prévia de 10s do Fast.
 * Fast NUNCA acelera tempos protegidos (iguais ao Medium); Low é maior.
 */
enum class TimingMode(val labelPt: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    FAST("Fast"),
}

data class TimingProfile(
    val mode: TimingMode,
    val holdBudgetMs: Long,
    val doubleTapGapMs: Long,
    val doubleTapLimitMs: Long,
    val longPressMs: Long,
    val handshakeMs: Long,
    val overlayAnnouncementMs: Long,
    val moveThrottleMs: Long,
    val pressAnimationMs: Long,
    val scrollSettleMs: Long,
    val feedbackFadeMs: Long,
)

data class ProtectedTimes(
    val holdToConfirmMs: Long,
    val undoWindowMs: Long,
    val errorFeedbackMs: Long,
    val confirmationWindowMs: Long,
)

object TimingSpec {
    const val FLOOR_HOLD_BUDGET_MS: Long = 5_000L
    const val FLOOR_DOUBLE_TAP_GAP_MS: Long = 25L
    const val FLOOR_DOUBLE_TAP_LIMIT_MS: Long = 150L

    fun profile(mode: TimingMode): TimingProfile = when (mode) {
        TimingMode.LOW -> TimingProfile(
            mode = mode,
            holdBudgetMs = SpecConstants.TIMING_LOW_HOLD_BUDGET_MS,
            doubleTapGapMs = SpecConstants.TIMING_LOW_DOUBLE_TAP_GAP_MS,
            doubleTapLimitMs = SpecConstants.TIMING_LOW_DOUBLE_TAP_LIMIT_MS,
            longPressMs = SpecConstants.TIMING_LOW_LONG_PRESS_MS,
            handshakeMs = SpecConstants.TIMING_LOW_HANDSHAKE_MS,
            overlayAnnouncementMs = SpecConstants.TIMING_LOW_OVERLAY_ANNOUNCEMENT_MS,
            moveThrottleMs = SpecConstants.TIMING_LOW_MOVE_THROTTLE_MS,
            pressAnimationMs = SpecConstants.TIMING_LOW_PRESS_ANIMATION_MS,
            scrollSettleMs = SpecConstants.TIMING_LOW_SCROLL_SETTLE_MS,
            feedbackFadeMs = SpecConstants.TIMING_LOW_FEEDBACK_FADE_MS,
        )
        TimingMode.MEDIUM -> TimingProfile(
            mode = mode,
            holdBudgetMs = SpecConstants.TIMING_MEDIUM_HOLD_BUDGET_MS,
            doubleTapGapMs = SpecConstants.TIMING_MEDIUM_DOUBLE_TAP_GAP_MS,
            doubleTapLimitMs = SpecConstants.TIMING_MEDIUM_DOUBLE_TAP_LIMIT_MS,
            longPressMs = SpecConstants.TIMING_MEDIUM_LONG_PRESS_MS,
            handshakeMs = SpecConstants.TIMING_MEDIUM_HANDSHAKE_MS,
            overlayAnnouncementMs = SpecConstants.TIMING_MEDIUM_OVERLAY_ANNOUNCEMENT_MS,
            moveThrottleMs = SpecConstants.TIMING_MEDIUM_MOVE_THROTTLE_MS,
            pressAnimationMs = SpecConstants.TIMING_MEDIUM_PRESS_ANIMATION_MS,
            scrollSettleMs = SpecConstants.TIMING_MEDIUM_SCROLL_SETTLE_MS,
            feedbackFadeMs = SpecConstants.TIMING_MEDIUM_FEEDBACK_FADE_MS,
        )
        TimingMode.FAST -> TimingProfile(
            mode = mode,
            holdBudgetMs = SpecConstants.TIMING_FAST_HOLD_BUDGET_MS,
            doubleTapGapMs = SpecConstants.TIMING_FAST_DOUBLE_TAP_GAP_MS,
            doubleTapLimitMs = SpecConstants.TIMING_FAST_DOUBLE_TAP_LIMIT_MS,
            longPressMs = SpecConstants.TIMING_FAST_LONG_PRESS_MS,
            handshakeMs = SpecConstants.TIMING_FAST_HANDSHAKE_MS,
            overlayAnnouncementMs = SpecConstants.TIMING_FAST_OVERLAY_ANNOUNCEMENT_MS,
            moveThrottleMs = SpecConstants.TIMING_FAST_MOVE_THROTTLE_MS,
            pressAnimationMs = SpecConstants.TIMING_FAST_PRESS_ANIMATION_MS,
            scrollSettleMs = SpecConstants.TIMING_FAST_SCROLL_SETTLE_MS,
            feedbackFadeMs = SpecConstants.TIMING_FAST_FEEDBACK_FADE_MS,
        )
    }

    fun protectedTimes(mode: TimingMode): ProtectedTimes = when (mode) {
        TimingMode.LOW -> ProtectedTimes(
            holdToConfirmMs = SpecConstants.PROTECTED_LOW_HOLD_TO_CONFIRM_MS,
            undoWindowMs = SpecConstants.PROTECTED_LOW_UNDO_WINDOW_MS,
            errorFeedbackMs = SpecConstants.PROTECTED_LOW_ERROR_FEEDBACK_MS,
            confirmationWindowMs = SpecConstants.PROTECTED_LOW_CONFIRMATION_WINDOW_MS,
        )
        TimingMode.MEDIUM -> ProtectedTimes(
            holdToConfirmMs = SpecConstants.PROTECTED_MEDIUM_HOLD_TO_CONFIRM_MS,
            undoWindowMs = SpecConstants.PROTECTED_MEDIUM_UNDO_WINDOW_MS,
            errorFeedbackMs = SpecConstants.PROTECTED_MEDIUM_ERROR_FEEDBACK_MS,
            confirmationWindowMs = SpecConstants.PROTECTED_MEDIUM_CONFIRMATION_WINDOW_MS,
        )
        TimingMode.FAST -> ProtectedTimes(
            holdToConfirmMs = SpecConstants.PROTECTED_FAST_HOLD_TO_CONFIRM_MS,
            undoWindowMs = SpecConstants.PROTECTED_FAST_UNDO_WINDOW_MS,
            errorFeedbackMs = SpecConstants.PROTECTED_FAST_ERROR_FEEDBACK_MS,
            confirmationWindowMs = SpecConstants.PROTECTED_FAST_CONFIRMATION_WINDOW_MS,
        )
    }
}

/** Prévia de 10s ao entrar no Fast, com volta fácil para Medium/Low sem cancelar a tarefa. */
data class FastPreview(val startedAtMs: Long) {
    fun remainingMs(nowMs: Long): Long {
        val deadline = startedAtMs + SpecConstants.FAST_PREVIEW_SECONDS * 1_000L
        return (deadline - nowMs).coerceAtLeast(0L)
    }

    fun isExpired(nowMs: Long): Boolean = remainingMs(nowMs) == 0L

    fun revertTo(mode: TimingMode): TimingMode {
        require(mode != TimingMode.FAST) { "Prévia deve voltar para Medium ou Low" }
        return mode
    }
}
