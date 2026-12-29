//! Ícones 3D originais, mesma linguagem de material/luz/profundidade dos
//! botões, um por função das zonas e das Skills/controles. Ícone nunca é o
//! único meio de entendimento para ações críticas: sempre acompanhado do
//! rótulo em texto. Nenhum asset copiado de APKs analisados — geometria
//! procedural simples (primitivas) renderizada pela cena.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum IconShape {
    PlayTriangle,
    PauseBars,
    StopSquare,
    CancelX,
    ConfirmCheck,
    RejectCross,
    NextBatchStack,
    ResumeArrow,
    EffortGauge,
    TimingClock,
    BatchLayers,
    ApprovalShield,
    ScopesList,
    RevokeOneKey,
    RevokeAllKeys,
    GestureSwipe,
    LimitGauge,
    ProviderCloudKey,
    SkillsGrid,
    PermissionsLock,
    SkillPlanVerify,
    SkillScreenEye,
    SkillUiTap,
    SkillLauncherRocket,
    SkillTextType,
    SkillScroll,
    SkillCommandTerminal,
    SkillContextLayers,
    SkillMemoryBox,
    SkillRouterSwitch,
    SkillReasoningBrain,
    SkillTimingPulse,
    SkillOverlayFrame,
    SkillDiagnosticsPulseLine,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IconSpec {
    pub id: &'static str,
    pub shape: IconShape,
    pub accessible_label_pt: &'static str,
    /// Tamanho mínimo legível dentro do botão (dp), sem reduzir contraste.
    pub min_size_dp: u64,
}

fn icon(id: &'static str, shape: IconShape, label: &'static str) -> IconSpec {
    IconSpec { id, shape, accessible_label_pt: label, min_size_dp: 24 }
}

/// Ícones dos 20 botões/funções (zona 1 + zona 2).
pub fn button_icons() -> Vec<IconSpec> {
    vec![
        icon("play", IconShape::PlayTriangle, "Iniciar"),
        icon("pause", IconShape::PauseBars, "Pausar"),
        icon("resume", IconShape::ResumeArrow, "Retomar"),
        icon("stop", IconShape::StopSquare, "Parar agora"),
        icon("cancel", IconShape::CancelX, "Cancelar e descartar fila"),
        icon("confirm", IconShape::ConfirmCheck, "Confirmar ação"),
        icon("reject", IconShape::RejectCross, "Recusar ação"),
        icon("next_batch", IconShape::NextBatchStack, "Continuar próximo lote"),
        icon("effort", IconShape::EffortGauge, "Esforço do modelo"),
        icon("timing", IconShape::TimingClock, "Modo de timing"),
        icon("batch", IconShape::BatchLayers, "Ações por tarefa"),
        icon("approval", IconShape::ApprovalShield, "Nível de aprovação"),
        icon("scopes", IconShape::ScopesList, "Escopos aprovados"),
        icon("revoke_one", IconShape::RevokeOneKey, "Revogar um escopo"),
        icon("revoke_all", IconShape::RevokeAllKeys, "Revogar todos os escopos"),
        icon("gesture", IconShape::GestureSwipe, "Gesto de interrupção"),
        icon("limit", IconShape::LimitGauge, "Limite operacional"),
        icon("provider", IconShape::ProviderCloudKey, "Provedor e chave de API"),
        icon("skills", IconShape::SkillsGrid, "Skills do agente"),
        icon("permissions", IconShape::PermissionsLock, "Permissões"),
    ]
}

/// Ícones das 14 Skills (mesma linguagem visual, um por skill).
pub fn skill_icons() -> Vec<IconSpec> {
    vec![
        icon("skill:plan-and-verify", IconShape::SkillPlanVerify, "Planejar e verificar"),
        icon("skill:screen-observer", IconShape::SkillScreenEye, "Observar tela"),
        icon("skill:ui-automator", IconShape::SkillUiTap, "Automatizar interface"),
        icon("skill:app-launcher", IconShape::SkillLauncherRocket, "Abrir aplicativos"),
        icon("skill:text-input", IconShape::SkillTextType, "Digitar texto"),
        icon("skill:scroll-and-navigate", IconShape::SkillScroll, "Rolar e navegar"),
        icon("skill:command-runner", IconShape::SkillCommandTerminal, "Executar comando permitido"),
        icon("skill:context-manager", IconShape::SkillContextLayers, "Gerenciar contexto"),
        icon("skill:memory-manager", IconShape::SkillMemoryBox, "Memória local"),
        icon("skill:provider-router", IconShape::SkillRouterSwitch, "Roteador de provedores"),
        icon("skill:reasoning-controller", IconShape::SkillReasoningBrain, "Controlador de raciocínio"),
        icon("skill:timing-controller", IconShape::SkillTimingPulse, "Controlador de timing"),
        icon("skill:overlay-agent", IconShape::SkillOverlayFrame, "Agente sobre outros aplicativos"),
        icon("skill:device-diagnostics", IconShape::SkillDiagnosticsPulseLine, "Diagnóstico do dispositivo"),
    ]
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::buttons3d;

    #[test]
    fn every_button_has_a_matching_3d_icon_with_label() {
        let icons = button_icons();
        let all: Vec<_> = buttons3d::zone1_buttons().into_iter().chain(buttons3d::zone2_buttons()).collect();
        for b in &all {
            let found = icons.iter().find(|i| i.id == b.icon_id).unwrap_or_else(|| panic!("icone ausente: {}", b.icon_id));
            assert!(found.min_size_dp >= 24);
            assert!(!found.accessible_label_pt.is_empty());
        }
        assert_eq!(icons.len(), 20);
    }

    #[test]
    fn skill_icons_cover_all_14_skills() {
        let icons = skill_icons();
        assert_eq!(icons.len(), 14);
        for id in agent_core::spec_generated::SKILL_IDS {
            assert!(icons.iter().any(|i| i.id == format!("skill:{}", id).as_str()) || icons.iter().any(|i| i.id.ends_with(id)), "{}", id);
        }
    }
}
