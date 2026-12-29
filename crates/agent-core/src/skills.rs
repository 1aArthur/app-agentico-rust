//! Registro das 14 Skills modulares com manifesto completo.
//! Skill desativada: invisível para o modelo e incallável. Ferramentas
//! efetivas = interseção (allowlist da skill × tarefa × permissões concedidas).

use crate::spec_generated::SKILL_IDS;
use std::collections::HashSet;

pub const MANIFEST_REQUIRED_FIELDS: [&str; 12] = [
    "id", "purpose", "triggers", "allowedTools", "minimumPermissions", "inputSchema",
    "outputSchema", "steps", "postStepVerification", "failureHandling", "logs", "activation",
];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SkillManifest {
    pub id: &'static str,
    pub purpose: &'static str,
    pub allowed_tools: Vec<&'static str>,
    pub minimum_permissions: Vec<&'static str>,
    pub enabled: bool,
}

fn manifest(id: &'static str, purpose: &'static str, tools: Vec<&'static str>, perms: Vec<&'static str>) -> SkillManifest {
    SkillManifest { id, purpose, allowed_tools: tools, minimum_permissions: perms, enabled: true }
}

/// As 14 Skills da spec (ordem de `SKILL_IDS` gerado do JSON).
pub fn registry() -> Vec<SkillManifest> {
    vec![
        manifest("plan-and-verify", "Planejar, executar passo a passo e verificar em 3 camadas; parar em divergência", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("screen-observer", "Ler estado da tela só por ação explícita do usuário, por sessão, com indicador visível", vec!["read_screen_or_state"], vec!["accessibility_service"]),
        manifest("ui-automator", "Tocar/esperar em elementos via acessibilidade, com verificação pós-passo", vec!["tap_element", "wait"], vec!["accessibility_service"]),
        manifest("app-launcher", "Abrir app/tela por intent documentada; tela oficial de configurações para o usuário decidir", vec!["open_app", "open_screen_by_documented_intent"], vec![]),
        manifest("text-input", "Digitar texto em campo não sensível, só com confirmação quando houver envio", vec!["type_text"], vec!["accessibility_service"]),
        manifest("scroll-and-navigate", "Rolar/navegar dentro do viewport com espera condicionada e watchdog", vec!["scroll", "wait"], vec!["accessibility_service"]),
        manifest("command-runner", "Executar somente ferramentas tipadas allowlisted (nunca shell livre), com preview e timeout", vec!["run_command"], vec![]),
        manifest("context-manager", "Resumo estruturado do contexto antes do envio; aviso do que vai ao provedor", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("memory-manager", "Memória local controlável/apagável; nunca persistir segredos nem conteúdo sensível por padrão", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("provider-router", "Roteamento só com modelos/esforço da API key do usuário; fallback honesto de raciocínio", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("reasoning-controller", "Controla o nível de raciocínio (padrão Máximo efetivo) sem custo como fator", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("timing-controller", "Aplica Low/Medium/Fast só ao visual; tempos protegidos intactos; prévia de 10s do Fast", vec!["coordinate_other_skills_tools"], vec![]),
        manifest("overlay-agent", "Luz branca periférica só-indicador sobre outros apps; nunca captura tela por si só", vec!["overlay_controls"], vec!["system_alert_window"]),
        manifest("device-diagnostics", "Diagnóstico somente leitura processado localmente, sem stdout/stderr bruto", vec!["query_readonly_state_public_api", "open_official_settings_screen_by_intent"], vec![]),
    ]
}

pub fn effective_tools(
    skill: &SkillManifest,
    task_allowlist: &HashSet<String>,
    granted_permissions: &HashSet<String>,
) -> Vec<String> {
    if !skill.enabled {
        return Vec::new();
    }
    // Permissão mínima não concedida → skill incallável.
    if skill.minimum_permissions.iter().any(|p| !granted_permissions.contains(*p)) {
        return Vec::new();
    }
    skill
        .allowed_tools
        .iter()
        .filter(|t| task_allowlist.contains(**t))
        .map(|t| t.to_string())
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn registry_has_all_14_skills_matching_spec() {
        let reg = registry();
        assert_eq!(reg.len(), 14);
        assert_eq!(SKILL_IDS.len(), 14);
        let ids: Vec<&str> = reg.iter().map(|s| s.id).collect();
        assert_eq!(ids, SKILL_IDS.to_vec());
        assert_eq!(MANIFEST_REQUIRED_FIELDS.len(), 12);
    }

    #[test]
    fn disabled_or_unpermitted_skill_is_uncallable() {
        let reg = registry();
        let overlay = reg.iter().find(|s| s.id == "overlay-agent").unwrap();
        let allow: HashSet<String> = ["overlay_controls".to_string()].into_iter().collect();
        let no_perm: HashSet<String> = HashSet::new();
        assert!(effective_tools(overlay, &allow, &no_perm).is_empty());

        let with_perm: HashSet<String> = ["system_alert_window".to_string()].into_iter().collect();
        assert_eq!(effective_tools(overlay, &allow, &with_perm), vec!["overlay_controls".to_string()]);

        let mut disabled = overlay.clone();
        disabled.enabled = false;
        assert!(effective_tools(&disabled, &allow, &with_perm).is_empty());
    }

    #[test]
    fn task_allowlist_is_intersected() {
        let reg = registry();
        let launcher = reg.iter().find(|s| s.id == "app-launcher").unwrap();
        let allow: HashSet<String> = ["open_app".to_string()].into_iter().collect();
        let perms: HashSet<String> = HashSet::new();
        assert_eq!(effective_tools(launcher, &allow, &perms), vec!["open_app".to_string()]);
    }
}
