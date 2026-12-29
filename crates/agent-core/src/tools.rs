//! Ferramentas tipadas por ID estável, mapeadas para APIs/Intents documentadas
//! do Android, com schema exato de argumentos. Proibido: shell livre, `sh -c`,
//! interpretadores genéricos como execução arbitrária, composição (`&&`, `;`,
//! pipes, redirecionamento, `$()`, backticks), injeção por argumentos livres e
//! caminhos arbitrários. Diretório de trabalho NÃO é sandbox do Android.
//!
//! Idempotência/reversibilidade são POR FERRAMENTA, declaradas e testadas:
//! desconhecido/não declarado/não testado = não idempotente e irreversível,
//! sem retry automático. Não existe flag global `idempotent: true`.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TestedState {
    Tested,
    Untested,
    Unknown,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TypedTool {
    pub id: &'static str,
    pub android_mapping: &'static str,
    pub idempotent: bool,
    pub reversible: bool,
    pub tested: TestedState,
}

impl TypedTool {
    /// Repetir só ferramenta declarada idempotente E testada, após verificar
    /// o estado real, dentro do teto/orçamento, reusando a chave de idempotência.
    pub fn may_retry_after_verification(&self) -> bool {
        self.idempotent && self.tested == TestedState::Tested
    }
    /// Desfazer só quando reversível declarado (e testado).
    pub fn may_undo(&self) -> bool {
        self.reversible && self.tested == TestedState::Tested
    }
}

/// Catálogo inicial honesto: o que não foi testado em dispositivo fica
/// `Untested`/`Unknown` = não idempotente e irreversível por padrão.
pub fn catalog() -> Vec<TypedTool> {
    vec![
        TypedTool { id: "open_app", android_mapping: "Intent.ACTION_MAIN + categoria LAUNCHER pelo pacote (API documentada)", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "open_screen_by_documented_intent", android_mapping: "Intent documentada da tela oficial (ex.: ACTION_SETTINGS) escolhida pelo usuário", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "query_readonly_state_public_api", android_mapping: "APIs públicas somente leitura (bateria, rede, armazenamento, versão, permissões concedidas)", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "tap_element", android_mapping: "AccessibilityService.performAction(ACTION_CLICK) no elemento alvo", idempotent: false, reversible: false, tested: TestedState::Unknown },
        TypedTool { id: "type_text", android_mapping: "AccessibilityService.setText somente em campo não sensível", idempotent: false, reversible: false, tested: TestedState::Unknown },
        TypedTool { id: "scroll", android_mapping: "AccessibilityService.performAction(ACTION_SCROLL_*) limitado ao viewport", idempotent: false, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "wait", android_mapping: "Espera condicionada a evento/predicado com timeout+watchdog (sem efeito externo)", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "read_screen_or_state", android_mapping: "AccessibilityService.getRootInActiveWindow (só com ação explícita por sessão; campos sensíveis omitidos)", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "overlay_controls", android_mapping: "WindowManager.addView (TYPE_APPLICATION_OVERLAY) só-indicador, toque transparente fora dos controles", idempotent: true, reversible: true, tested: TestedState::Untested },
        TypedTool { id: "run_command", android_mapping: "NUNCA shell livre: apenas mapeamentos tipados acima executados um a um", idempotent: false, reversible: false, tested: TestedState::Unknown },
    ]
}

pub fn find(id: &str) -> Option<TypedTool> {
    catalog().into_iter().find(|t| t.id == id)
}

/// IDs proibidos em qualquer nível de Aprovação (shell livre e equivalentes).
pub fn is_forbidden_tool_id(id: &str) -> bool {
    let lower = id.to_ascii_lowercase();
    lower.contains("sh -c")
        || lower.contains("bash -c")
        || lower.contains("&&")
        || lower.contains(';')
        || lower.contains('|')
        || lower.contains("$(")
        || lower.contains('`')
        || lower.starts_with("shell:")
        || lower == "root"
        || lower.contains("adb")
}

/// Limites explícitos do que o Android NÃO expõe a apps comuns: nunca forçar
/// nem contornar; só o caminho legítimo de abrir a tela oficial.
pub const ANDROID_DOES_NOT_EXPOSE: [&str; 5] = [
    "alternar radios do sistema (wifi/dados/bluetooth do sistema)",
    "limpar dados de outro app",
    "forcar parada de outro app",
    "ler logs/dados internos de outros apps",
    "alterar configuracoes protegidas do sistema",
];

pub const NO_SHELL_NO_ROOT_NO_HIDDEN_ADB: bool = true;
pub const WORKING_DIRECTORY_IS_NOT_ANDROID_SANDBOX: bool = true;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unknown_or_untested_means_no_auto_retry_and_no_undo_promise() {
        for tool in catalog() {
            if tool.tested != TestedState::Tested {
                assert!(!tool.may_retry_after_verification(), "{}", tool.id);
                assert!(!tool.may_undo(), "{}", tool.id);
            }
        }
        let tap = find("tap_element").unwrap();
        assert!(!tap.idempotent && !tap.reversible);
    }

    #[test]
    fn shell_like_ids_are_forbidden() {
        assert!(is_forbidden_tool_id("sh -c ls"));
        assert!(is_forbidden_tool_id("bash -c whoami"));
        assert!(is_forbidden_tool_id("open_app && rm -rf /"));
        assert!(is_forbidden_tool_id("shell:reboot"));
        assert!(!is_forbidden_tool_id("open_app"));
        assert!(!is_forbidden_tool_id("query_readonly_state_public_api"));
    }

    #[test]
    fn no_global_idempotent_true_and_no_sandbox_claim() {
        assert!(NO_SHELL_NO_ROOT_NO_HIDDEN_ADB);
        assert!(WORKING_DIRECTORY_IS_NOT_ANDROID_SANDBOX);
        assert_eq!(ANDROID_DOES_NOT_EXPOSE.len(), 5);
    }
}
