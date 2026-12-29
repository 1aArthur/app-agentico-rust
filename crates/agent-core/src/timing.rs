//! Perfis de timing Low/Medium/Fast + tempos protegidos + prévia do Fast.
//! Valores gerados de `timing-profiles.json` por `tools/extract_spec.py` (fonte única).

use crate::spec_generated as g;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TimingMode {
    Low,
    Medium,
    Fast,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TimingProfile {
    pub mode: TimingMode,
    pub hold_budget_ms: u64,
    pub double_tap_gap_ms: u64,
    pub double_tap_limit_ms: u64,
    pub long_press_ms: u64,
    pub handshake_ms: u64,
    pub overlay_announcement_ms: u64,
    pub move_throttle_ms: u64,
    pub press_animation_ms: u64,
    pub scroll_settle_ms: u64,
    pub feedback_fade_ms: u64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ProtectedTimes {
    pub hold_to_confirm_ms: u64,
    pub undo_window_ms: u64,
    pub error_feedback_ms: u64,
    pub confirmation_window_ms: u64,
}

pub fn profile(mode: TimingMode) -> TimingProfile {
    match mode {
        TimingMode::Low => TimingProfile {
            mode,
            hold_budget_ms: g::TIMING_LOW_HOLDBUDGETMS,
            double_tap_gap_ms: g::TIMING_LOW_DOUBLETAPGAPMS,
            double_tap_limit_ms: g::TIMING_LOW_DOUBLETAPLIMITMS,
            long_press_ms: g::TIMING_LOW_LONGPRESSMS,
            handshake_ms: g::TIMING_LOW_HANDSHAKEMS,
            overlay_announcement_ms: g::TIMING_LOW_OVERLAYANNOUNCEMENTMS,
            move_throttle_ms: g::TIMING_LOW_MOVETHROTTLEMS,
            press_animation_ms: g::TIMING_LOW_PRESSANIMATIONMS,
            scroll_settle_ms: g::TIMING_LOW_SCROLLSETTLEMS,
            feedback_fade_ms: g::TIMING_LOW_FEEDBACKFADEMS,
        },
        TimingMode::Medium => TimingProfile {
            mode,
            hold_budget_ms: g::TIMING_MEDIUM_HOLDBUDGETMS,
            double_tap_gap_ms: g::TIMING_MEDIUM_DOUBLETAPGAPMS,
            double_tap_limit_ms: g::TIMING_MEDIUM_DOUBLETAPLIMITMS,
            long_press_ms: g::TIMING_MEDIUM_LONGPRESSMS,
            handshake_ms: g::TIMING_MEDIUM_HANDSHAKEMS,
            overlay_announcement_ms: g::TIMING_MEDIUM_OVERLAYANNOUNCEMENTMS,
            move_throttle_ms: g::TIMING_MEDIUM_MOVETHROTTLEMS,
            press_animation_ms: g::TIMING_MEDIUM_PRESSANIMATIONMS,
            scroll_settle_ms: g::TIMING_MEDIUM_SCROLLSETTLEMS,
            feedback_fade_ms: g::TIMING_MEDIUM_FEEDBACKFADEMS,
        },
        TimingMode::Fast => TimingProfile {
            mode,
            hold_budget_ms: g::TIMING_FAST_HOLDBUDGETMS,
            double_tap_gap_ms: g::TIMING_FAST_DOUBLETAPGAPMS,
            double_tap_limit_ms: g::TIMING_FAST_DOUBLETAPLIMITMS,
            long_press_ms: g::TIMING_FAST_LONGPRESSMS,
            handshake_ms: g::TIMING_FAST_HANDSHAKEMS,
            overlay_announcement_ms: g::TIMING_FAST_OVERLAYANNOUNCEMENTMS,
            move_throttle_ms: g::TIMING_FAST_MOVETHROTTLEMS,
            press_animation_ms: g::TIMING_FAST_PRESSANIMATIONMS,
            scroll_settle_ms: g::TIMING_FAST_SCROLLSETTLEMS,
            feedback_fade_ms: g::TIMING_FAST_FEEDBACKFADEMS,
        },
    }
}

/// Tempos protegidos: Fast NUNCA acelera (iguais ao Medium); Low é maior.
pub fn protected(mode: TimingMode) -> ProtectedTimes {
    match mode {
        TimingMode::Low => ProtectedTimes {
            hold_to_confirm_ms: g::PROTECTED_LOW_HOLDTOCONFIRMMS,
            undo_window_ms: g::PROTECTED_LOW_UNDOWINDOWMS,
            error_feedback_ms: g::PROTECTED_LOW_ERRORFEEDBACKMS,
            confirmation_window_ms: g::PROTECTED_LOW_CONFIRMATIONWINDOWMS,
        },
        TimingMode::Medium => ProtectedTimes {
            hold_to_confirm_ms: g::PROTECTED_MEDIUM_HOLDTOCONFIRMMS,
            undo_window_ms: g::PROTECTED_MEDIUM_UNDOWINDOWMS,
            error_feedback_ms: g::PROTECTED_MEDIUM_ERRORFEEDBACKMS,
            confirmation_window_ms: g::PROTECTED_MEDIUM_CONFIRMATIONWINDOWMS,
        },
        TimingMode::Fast => ProtectedTimes {
            hold_to_confirm_ms: g::PROTECTED_FAST_HOLDTOCONFIRMMS,
            undo_window_ms: g::PROTECTED_FAST_UNDOWINDOWMS,
            error_feedback_ms: g::PROTECTED_FAST_ERRORFEEDBACKMS,
            confirmation_window_ms: g::PROTECTED_FAST_CONFIRMATIONWINDOWMS,
        },
    }
}

/// Pisos de segurança dos perfis (nunca abaixo disto).
pub const FLOOR_HOLD_BUDGET_MS: u64 = 5_000;
pub const FLOOR_DOUBLE_TAP_GAP_MS: u64 = 25;
pub const FLOOR_DOUBLE_TAP_LIMIT_MS: u64 = 150;

/// Prévia de 10s ao entrar no Fast, com volta fácil para Medium/Low.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct FastPreview {
    pub started_at_ms: u64,
}

impl FastPreview {
    pub fn start(now_ms: u64) -> Self {
        Self { started_at_ms: now_ms }
    }
    pub fn remaining_ms(&self, now_ms: u64) -> u64 {
        let deadline = self.started_at_ms.saturating_add(g::FAST_PREVIEW_SECONDS * 1_000);
        deadline.saturating_sub(now_ms)
    }
    pub fn is_expired(&self, now_ms: u64) -> bool {
        self.remaining_ms(now_ms) == 0
    }
    /// Voltar para Medium/Low durante a prévia: cancela a prévia, não a tarefa.
    pub fn revert_to(&self, mode: TimingMode) -> TimingMode {
        debug_assert!(mode != TimingMode::Fast);
        mode
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fast_protected_equals_medium_never_accelerates() {
        assert_eq!(protected(TimingMode::Fast), protected(TimingMode::Medium));
        assert_eq!(protected(TimingMode::Fast).hold_to_confirm_ms, 1200);
        assert_eq!(protected(TimingMode::Fast).undo_window_ms, 5000);
        assert_eq!(protected(TimingMode::Fast).error_feedback_ms, 4000);
        assert_eq!(protected(TimingMode::Fast).confirmation_window_ms, 10_000);
    }

    #[test]
    fn low_protected_is_longer_than_medium() {
        let low = protected(TimingMode::Low);
        let med = protected(TimingMode::Medium);
        assert!(low.hold_to_confirm_ms > med.hold_to_confirm_ms);
        assert!(low.undo_window_ms > med.undo_window_ms);
        assert!(low.error_feedback_ms > med.error_feedback_ms);
        assert!(low.confirmation_window_ms > med.confirmation_window_ms);
    }

    #[test]
    fn fast_is_visually_faster_but_respects_floors() {
        let f = profile(TimingMode::Fast);
        let m = profile(TimingMode::Medium);
        assert!(f.press_animation_ms < m.press_animation_ms);
        assert!(f.move_throttle_ms < m.move_throttle_ms);
        for mode in [TimingMode::Low, TimingMode::Medium, TimingMode::Fast] {
            let p = profile(mode);
            assert!(p.hold_budget_ms >= FLOOR_HOLD_BUDGET_MS);
            assert!(p.double_tap_gap_ms >= FLOOR_DOUBLE_TAP_GAP_MS);
            assert!(p.double_tap_limit_ms >= FLOOR_DOUBLE_TAP_LIMIT_MS);
        }
    }

    #[test]
    fn fast_preview_last_ten_seconds_then_expires() {
        let preview = FastPreview::start(1_000);
        assert_eq!(preview.remaining_ms(1_000), 10_000);
        assert_eq!(preview.remaining_ms(10_999), 1);
        assert!(preview.is_expired(11_000));
        assert_eq!(preview.revert_to(TimingMode::Medium), TimingMode::Medium);
    }
}
