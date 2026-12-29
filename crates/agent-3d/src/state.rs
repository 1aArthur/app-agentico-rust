//! Modelo de estado da UI (ponte entre o núcleo e a cena Bevy).
//! Regras inegociáveis vivem aqui como dados verificáveis:
//! - reduzir movimento/acessibilidade vencem o efeito 3D em qualquer modo;
//! - tempos protegidos nunca mudam com o timing visual;
//! - suspensão total em telas sensíveis.

use agent_core::overlay::OverlayState;
use agent_core::spec_generated as g;
use agent_core::{ApprovalLevel, GestureOption, ReasoningLevel, TimingMode};

#[derive(Debug, Clone, bevy::prelude::Resource)]
pub struct UiModel {
    pub overlay_state: OverlayState,
    pub timing: TimingMode,
    pub reasoning: ReasoningLevel,
    pub approval: ApprovalLevel,
    pub gesture: GestureOption,
    pub reduce_motion: bool,
    pub sensitive_screen: bool,
    pub batch_current: u32,
    pub batch_limit: u32,
    pub verified_actions: u32,
    pub requests_used: u32,
}

impl Default for UiModel {
    fn default() -> Self {
        Self {
            overlay_state: OverlayState::Analyzing,
            timing: TimingMode::Medium,
            reasoning: ReasoningLevel::default(),
            approval: ApprovalLevel::default(),
            gesture: GestureOption::default(),
            reduce_motion: false,
            sensitive_screen: false,
            batch_current: 0,
            batch_limit: g::BATCH_DEFAULT,
            verified_actions: 0,
            requests_used: 0,
        }
    }
}

/// Estado efetivo renderizado: sensível suspende tudo (fail-closed).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum UiState3d {
    Active,
    SuspendedSensitive,
    StaticAccessibility,
}

pub fn effective_state(model: &UiModel) -> UiState3d {
    if model.sensitive_screen {
        UiState3d::SuspendedSensitive
    } else if model.reduce_motion {
        UiState3d::StaticAccessibility
    } else {
        UiState3d::Active
    }
}

/// A cena só anima quando ativa E sem reduzir movimento. Com reduzir
/// movimento: relevo estático simples, sem rotação/parallax/pulso amplo.
pub fn animation_enabled(model: &UiModel) -> bool {
    effective_state(model) == UiState3d::Active
}

pub fn accessible_label(model: &UiModel) -> &'static str {
    match effective_state(model) {
        UiState3d::SuspendedSensitive => "Agente suspenso em tela sensível",
        _ => match model.overlay_state {
            OverlayState::Analyzing => "Agente analisando a tela",
            OverlayState::Executing => "Agente executando ação do lote",
            OverlayState::AwaitingConfirmation => "Agente aguardando confirmação",
            OverlayState::Paused => "Agente pausado",
            OverlayState::Cancelled => "Tarefa cancelada",
            OverlayState::Done => "Tarefa concluída",
            OverlayState::Reevaluation => "Agente reavaliando o próximo lote",
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reduce_motion_and_sensitive_screen_win_over_3d_effect() {
        let mut m = UiModel::default();
        assert_eq!(effective_state(&m), UiState3d::Active);
        assert!(animation_enabled(&m));

        m.reduce_motion = true;
        assert_eq!(effective_state(&m), UiState3d::StaticAccessibility);
        assert!(!animation_enabled(&m));

        m.sensitive_screen = true;
        assert_eq!(effective_state(&m), UiState3d::SuspendedSensitive);
        assert!(!animation_enabled(&m));
        assert!(accessible_label(&m).contains("suspenso"));
    }

    #[test]
    fn defaults_match_spec() {
        let m = UiModel::default();
        assert_eq!(m.reasoning, ReasoningLevel::Max);
        assert_eq!(m.approval, ApprovalLevel::Standard);
        assert_eq!(m.gesture, GestureOption::SwipeBoth);
        assert_eq!(m.batch_limit, 30);
    }
}
