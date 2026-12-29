//! Interrupção por gesto escolhível pelo usuário.
//! Toque = interromper/parar agora o passo atual (a fila NÃO roda sozinha;
//! só retoma com ação explícita). Deslize escolhido = cancelar a tarefa
//! inteira, descartar a fila e encerrar a sessão. Todo gesto válido é
//! consumido pelo controle do agente: nunca repassa ao app subjacente,
//! nunca dispara gesto sintético, só em sessão ativa e só toque físico real.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum GestureOption {
    None,
    Tap,
    SwipeLeft,
    SwipeRight,
    SwipeBoth,
    TapAndSwipe,
}

impl Default for GestureOption {
    fn default() -> Self {
        GestureOption::SwipeBoth
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum GestureKind {
    Tap,
    SwipeLeft,
    SwipeRight,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GestureEvent {
    pub kind: GestureKind,
    pub displacement_dp: f32,
    pub duration_ms: u64,
    pub predominantly_horizontal: bool,
    pub is_real_physical_touch: bool,
    pub is_synthetic_from_agent: bool,
    pub session_active: bool,
    pub on_sensitive_screen: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum GestureOutcome {
    Ignored,
    InterruptNow,
    CancelTaskDiscardQueue,
}

pub const SWIPE_MIN_DP: f32 = 64.0;
pub const SWIPE_MAX_MS: u64 = 400;

fn valid_swipe(e: &GestureEvent) -> bool {
    e.displacement_dp >= SWIPE_MIN_DP && e.duration_ms <= SWIPE_MAX_MS && e.predominantly_horizontal
}

pub fn evaluate(option: GestureOption, e: &GestureEvent) -> GestureOutcome {
    // Fail-closed: sem sessão ativa, em tela sensível, sem origem física
    // confiável ou vindo do próprio agente → não interrompe nada.
    if !e.session_active || e.on_sensitive_screen || !e.is_real_physical_touch || e.is_synthetic_from_agent {
        return GestureOutcome::Ignored;
    }
    match (option, e.kind) {
        (GestureOption::None, _) => GestureOutcome::Ignored,
        (GestureOption::Tap, GestureKind::Tap) => GestureOutcome::InterruptNow,
        (GestureOption::TapAndSwipe, GestureKind::Tap) => GestureOutcome::InterruptNow,
        (GestureOption::SwipeLeft, GestureKind::SwipeLeft) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        (GestureOption::SwipeRight, GestureKind::SwipeRight) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        (GestureOption::SwipeBoth, GestureKind::SwipeLeft) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        (GestureOption::SwipeBoth, GestureKind::SwipeRight) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        (GestureOption::TapAndSwipe, GestureKind::SwipeLeft) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        (GestureOption::TapAndSwipe, GestureKind::SwipeRight) if valid_swipe(e) => GestureOutcome::CancelTaskDiscardQueue,
        _ => GestureOutcome::Ignored,
    }
}

/// Gesto consumido pelo controle do agente; nunca propaga ao app de baixo.
pub fn consumed_by_agent_control(outcome: GestureOutcome) -> bool {
    outcome != GestureOutcome::Ignored
}
pub fn propagates_to_underlying_app(_outcome: GestureOutcome) -> bool {
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ev(kind: GestureKind) -> GestureEvent {
        GestureEvent {
            kind,
            displacement_dp: 120.0,
            duration_ms: 200,
            predominantly_horizontal: true,
            is_real_physical_touch: true,
            is_synthetic_from_agent: false,
            session_active: true,
            on_sensitive_screen: false,
        }
    }

    #[test]
    fn default_is_swipe_both_safe() {
        assert_eq!(GestureOption::default(), GestureOption::SwipeBoth);
        assert_eq!(evaluate(GestureOption::SwipeBoth, &ev(GestureKind::SwipeLeft)), GestureOutcome::CancelTaskDiscardQueue);
        assert_eq!(evaluate(GestureOption::SwipeBoth, &ev(GestureKind::SwipeRight)), GestureOutcome::CancelTaskDiscardQueue);
        // Toque não cancela no padrão seguro (só por botão Parar).
        assert_eq!(evaluate(GestureOption::SwipeBoth, &ev(GestureKind::Tap)), GestureOutcome::Ignored);
    }

    #[test]
    fn tap_means_interrupt_now_swipe_means_cancel() {
        assert_eq!(evaluate(GestureOption::Tap, &ev(GestureKind::Tap)), GestureOutcome::InterruptNow);
        assert_eq!(evaluate(GestureOption::TapAndSwipe, &ev(GestureKind::Tap)), GestureOutcome::InterruptNow);
        assert_eq!(evaluate(GestureOption::TapAndSwipe, &ev(GestureKind::SwipeRight)), GestureOutcome::CancelTaskDiscardQueue);
        assert_eq!(evaluate(GestureOption::None, &ev(GestureKind::SwipeLeft)), GestureOutcome::Ignored);
    }

    #[test]
    fn synthetic_inactive_or_sensitive_never_interrupts() {
        let mut synth = ev(GestureKind::SwipeLeft);
        synth.is_synthetic_from_agent = true;
        assert_eq!(evaluate(GestureOption::SwipeBoth, &synth), GestureOutcome::Ignored);

        let mut inactive = ev(GestureKind::Tap);
        inactive.session_active = false;
        assert_eq!(evaluate(GestureOption::Tap, &inactive), GestureOutcome::Ignored);

        let mut sensitive = ev(GestureKind::SwipeRight);
        sensitive.on_sensitive_screen = true;
        assert_eq!(evaluate(GestureOption::SwipeBoth, &sensitive), GestureOutcome::Ignored);
    }

    #[test]
    fn short_or_slow_swipe_is_not_valid() {
        let mut short = ev(GestureKind::SwipeLeft);
        short.displacement_dp = 30.0;
        assert_eq!(evaluate(GestureOption::SwipeBoth, &short), GestureOutcome::Ignored);
        let mut slow = ev(GestureKind::SwipeLeft);
        slow.duration_ms = 900;
        assert_eq!(evaluate(GestureOption::SwipeBoth, &slow), GestureOutcome::Ignored);
    }

    #[test]
    fn consumed_never_propagates_to_underlying_app() {
        let out = evaluate(GestureOption::SwipeBoth, &ev(GestureKind::SwipeLeft));
        assert!(consumed_by_agent_control(out));
        assert!(!propagates_to_underlying_app(out));
    }
}
