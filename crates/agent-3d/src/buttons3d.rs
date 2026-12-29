//! Botões com presença 3D realista: relevo/profundidade, luz e sombra
//! coerentes, estados idle/pressionado/desabilitado/aguardando confirmação
//! legíveis por forma/posição/rótulo (nunca só por cor). Destrutivos são
//! separados dos rotineiros por posição, rótulo, ícone e padrão.

use agent_core::spec_generated as g;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ButtonKind {
    Routine,
    Destructive,
    Confirm,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ButtonVisualState {
    Idle,
    Pressed,
    Disabled,
    AwaitingConfirmation,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Button3dSpec {
    pub id: &'static str,
    pub label_pt: &'static str,
    pub kind: ButtonKind,
    /// Alvo mínimo da spec: ≥48dp; controles principais preferem 56dp.
    pub target_dp: u64,
    pub icon_id: &'static str,
}

pub fn spec(id: &'static str, label_pt: &'static str, kind: ButtonKind, icon_id: &'static str) -> Button3dSpec {
    let target_dp = match kind {
        ButtonKind::Routine | ButtonKind::Confirm => g::CONTROL_PREFERRED_DP,
        ButtonKind::Destructive => g::CONTROL_MIN_DP,
    };
    debug_assert!(target_dp >= g::CONTROL_MIN_DP);
    Button3dSpec { id, label_pt, kind, target_dp, icon_id }
}

/// Profundidade do relevo (unidades de cena) por estado visual.
/// Com reduzir movimento: apenas relevo estático simples (sem flutuação/pulso).
pub fn relief_depth(state: ButtonVisualState, reduce_motion: bool) -> f32 {
    match state {
        ButtonVisualState::Idle => 0.35,
        ButtonVisualState::Pressed => 0.12,
        ButtonVisualState::Disabled => 0.08,
        ButtonVisualState::AwaitingConfirmation => if reduce_motion { 0.35 } else { 0.45 },
    }
}

/// Os 20 botões/funções da spec (8 de execução + 12 de configurações),
/// cada um com ícone 3D correspondente (ver `icons3d`).
pub fn zone1_buttons() -> Vec<Button3dSpec> {
    vec![
        spec("task.start", "Iniciar", ButtonKind::Routine, "play"),
        spec("task.pause", "Pausar", ButtonKind::Routine, "pause"),
        spec("task.resume", "Retomar", ButtonKind::Routine, "resume"),
        spec("task.stop_tap", "Parar", ButtonKind::Routine, "stop"),
        spec("task.cancel", "Cancelar", ButtonKind::Destructive, "cancel"),
        spec("task.confirm_action", "Confirmar ação", ButtonKind::Confirm, "confirm"),
        spec("task.reject_action", "Recusar ação", ButtonKind::Routine, "reject"),
        spec("task.continue_batch", "Continuar próximo lote", ButtonKind::Routine, "next_batch"),
    ]
}

pub fn zone2_buttons() -> Vec<Button3dSpec> {
    vec![
        spec("settings.effort", "Esforço", ButtonKind::Routine, "effort"),
        spec("settings.timing", "Timing", ButtonKind::Routine, "timing"),
        spec("settings.batch", "Ações por tarefa", ButtonKind::Routine, "batch"),
        spec("settings.approval", "Aprovação", ButtonKind::Routine, "approval"),
        spec("settings.approval_scopes", "Escopos aprovados", ButtonKind::Routine, "scopes"),
        spec("settings.approval_revoke_one", "Revogar escopo", ButtonKind::Destructive, "revoke_one"),
        spec("settings.approval_revoke_all", "Revogar tudo", ButtonKind::Destructive, "revoke_all"),
        spec("settings.gesture", "Gesto de interrupção", ButtonKind::Routine, "gesture"),
        spec("settings.operational_limit", "Limite operacional", ButtonKind::Routine, "limit"),
        spec("settings.provider", "Provedor e chave", ButtonKind::Routine, "provider"),
        spec("settings.skills", "Skills", ButtonKind::Routine, "skills"),
        spec("settings.permissions", "Permissões", ButtonKind::Routine, "permissions"),
    ]
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn twenty_buttons_with_targets_at_or_above_48dp() {
        let all: Vec<_> = zone1_buttons().into_iter().chain(zone2_buttons()).collect();
        assert_eq!(all.len(), 20);
        for b in &all {
            assert!(b.target_dp >= 48, "{}", b.id);
            assert!(!b.label_pt.is_empty());
            assert!(!b.icon_id.is_empty());
        }
        // Controles principais de execução preferem 56dp.
        let pause = all.iter().find(|b| b.id == "task.pause").unwrap();
        assert_eq!(pause.target_dp, 56);
    }

    #[test]
    fn destructive_are_separated_from_routine_by_kind_and_position_rule() {
        let z1 = zone1_buttons();
        let cancel = z1.iter().find(|b| b.id == "task.cancel").unwrap();
        assert_eq!(cancel.kind, ButtonKind::Destructive);
        let pause = z1.iter().find(|b| b.id == "task.pause").unwrap();
        assert_eq!(pause.kind, ButtonKind::Routine);
    }

    #[test]
    fn pressed_feedback_is_immediate_and_reduce_motion_keeps_static_relief() {
        assert!(relief_depth(ButtonVisualState::Pressed, false) < relief_depth(ButtonVisualState::Idle, false));
        // Sem reduzir movimento x com: nenhum pulso/flutuação ampla — só relevo fixo.
        assert_eq!(relief_depth(ButtonVisualState::Idle, true), 0.35);
        assert_eq!(relief_depth(ButtonVisualState::AwaitingConfirmation, true), 0.35);
    }
}
