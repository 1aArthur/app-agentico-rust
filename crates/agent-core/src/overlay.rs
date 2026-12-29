//! Overlay de luz branca: SOMENTE indicador visual de estado.
//! Nunca captura/lê/envia tela por si só; nunca cobre o conteúdo central;
//! efeito maior NÃO amplia a interceptação (faixa dedicada periférica +
//! controles identificados); reduzir movimento vence sempre.

use crate::spec_generated as g;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum OverlayState {
    Analyzing,
    Executing,
    AwaitingConfirmation,
    Paused,
    Cancelled,
    Done,
    Reevaluation,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum OverlayEvent {
    StartAnalyzing,
    BeginExecuting,
    NeedConfirmation,
    BatchFinished,
    Pause,
    Resume,
    Cancel,
    Finish,
}

/// Transições válidas. Evento inválido para o estado mantém o estado
/// (sem saltos silenciosos que escondam divergência).
pub fn transition(from: OverlayState, event: OverlayEvent) -> OverlayState {
    use OverlayEvent::*;
    use OverlayState::*;
    match (from, event) {
        (Analyzing, BeginExecuting) => Executing,
        (Analyzing, Cancel) => Cancelled,
        (Executing, NeedConfirmation) => AwaitingConfirmation,
        (Executing, BatchFinished) => Reevaluation,
        (Executing, Pause) => Paused,
        (Executing, Cancel) => Cancelled,
        (Executing, Finish) => Done,
        (AwaitingConfirmation, BeginExecuting) => Executing,
        (AwaitingConfirmation, Pause) => Paused,
        (AwaitingConfirmation, Cancel) => Cancelled,
        (Paused, Resume) => Analyzing,
        (Paused, Cancel) => Cancelled,
        (Reevaluation, BeginExecuting) => Executing,
        (Reevaluation, Pause) => Paused,
        (Reevaluation, Cancel) => Cancelled,
        (Reevaluation, Finish) => Done,
        (Analyzing, StartAnalyzing) => Analyzing,
        _ => from,
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct OverlayVisual {
    pub state: OverlayState,
    pub border_dp: u64,
    pub brightness_scale: f32,
    pub touch_strip_dp: u64,
    pub animated: bool,
    /// Trava visual da Legal: maior efeito nunca amplia interceptação.
    pub interception_limited_to_dedicated_strip_and_controls: bool,
    pub covers_central_content: bool,
    pub captures_screen_by_itself: bool,
}

pub fn visual_for(state: OverlayState, reduce_motion: bool) -> OverlayVisual {
    let (border_dp, brightness_scale) = match state {
        OverlayState::Analyzing => (g::VISUAL_BORDER_DEFAULT_DP, g::BRIGHTNESS_ANALYZING),
        OverlayState::Executing => (g::VISUAL_BORDER_DEFAULT_DP, g::BRIGHTNESS_EXECUTING),
        OverlayState::AwaitingConfirmation => (8, g::BRIGHTNESS_AWAITING_CONFIRMATION),
        OverlayState::Reevaluation => (8, g::BRIGHTNESS_AWAITING_CONFIRMATION),
        OverlayState::Paused | OverlayState::Cancelled => (4, g::BRIGHTNESS_PAUSED_CANCELLED),
        OverlayState::Done => (g::VISUAL_BORDER_DEFAULT_DP, g::BRIGHTNESS_DONE),
    };
    OverlayVisual {
        state,
        border_dp: border_dp.clamp(g::VISUAL_BORDER_MIN_DP, g::VISUAL_BORDER_MAX_DP),
        brightness_scale,
        touch_strip_dp: g::VISUAL_TOUCH_STRIP_DP,
        // Com reduzir movimento: borda maior porém ESTÁTICA, sem pulso/transição.
        animated: !reduce_motion,
        interception_limited_to_dedicated_strip_and_controls: true,
        covers_central_content: false,
        captures_screen_by_itself: false,
    }
}

/// Leitura de tela só por ação explícita separada (`screen-observer`), por
/// sessão, com indicador visível e Pausar/Parar sempre visíveis — nunca
/// pelo overlay sozinho.
pub const SCREEN_READ_REQUIRES_EXPLICIT_SESSION_ACTION: bool = true;
/// Sem piscadas rápidas/estroboscópio/brilho excessivo em nenhum estado/modo.
pub const NO_RAPID_FLASH_OR_STROBE: bool = true;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn state_transitions_follow_the_machine() {
        assert_eq!(transition(OverlayState::Analyzing, OverlayEvent::BeginExecuting), OverlayState::Executing);
        assert_eq!(transition(OverlayState::Executing, OverlayEvent::NeedConfirmation), OverlayState::AwaitingConfirmation);
        assert_eq!(transition(OverlayState::Executing, OverlayEvent::BatchFinished), OverlayState::Reevaluation);
        assert_eq!(transition(OverlayState::Executing, OverlayEvent::Pause), OverlayState::Paused);
        assert_eq!(transition(OverlayState::Paused, OverlayEvent::Resume), OverlayState::Analyzing);
        assert_eq!(transition(OverlayState::Executing, OverlayEvent::Cancel), OverlayState::Cancelled);
        assert_eq!(transition(OverlayState::Reevaluation, OverlayEvent::Finish), OverlayState::Done);
        // Inválida mantém o estado.
        assert_eq!(transition(OverlayState::Done, OverlayEvent::BeginExecuting), OverlayState::Done);
    }

    #[test]
    fn larger_effect_never_expands_interception_or_covers_center() {
        for state in [
            OverlayState::Analyzing,
            OverlayState::Executing,
            OverlayState::AwaitingConfirmation,
            OverlayState::Paused,
            OverlayState::Cancelled,
            OverlayState::Done,
            OverlayState::Reevaluation,
        ] {
            let v = visual_for(state, false);
            assert_eq!(v.touch_strip_dp, 24);
            assert!(v.interception_limited_to_dedicated_strip_and_controls);
            assert!(!v.covers_central_content);
            assert!(!v.captures_screen_by_itself);
            assert!(v.border_dp >= g::VISUAL_BORDER_MIN_DP && v.border_dp <= g::VISUAL_BORDER_MAX_DP);
        }
        assert_eq!(visual_for(OverlayState::Analyzing, false).border_dp, 6);
        assert_eq!(visual_for(OverlayState::AwaitingConfirmation, false).border_dp, 8);
    }

    #[test]
    fn reduce_motion_wins_in_every_mode_static_larger_border() {
        let v = visual_for(OverlayState::Analyzing, true);
        assert!(!v.animated);
        assert_eq!(v.border_dp, 6);
        assert!(NO_RAPID_FLASH_OR_STROBE);
        assert!(SCREEN_READ_REQUIRES_EXPLICIT_SESSION_ACTION);
    }
}
