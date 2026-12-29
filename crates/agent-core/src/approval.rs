//! Aprovação Padrão/Média/Full access como concessões DELIMITADAS e revogáveis.
//! Média/Full nunca são consentimento global: cada escopo indica app/pacote,
//! ferramenta tipada/ação (ID estável), destino, classe de dados, escopo da
//! tarefa/sessão e prazo. Campo ausente/ambíguo ou expirado = escopo inválido
//! → volta ao Padrão e pede aprovação explícita. Saída de escopo para antes
//! do efeito e volta a pedir confirmação com preview atualizado.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ApprovalLevel {
    Standard,
    Medium,
    FullAccess,
}

impl Default for ApprovalLevel {
    fn default() -> Self {
        ApprovalLevel::Standard
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ApprovalScope {
    pub package: String,
    pub tool_id: String,
    pub destination: String,
    pub data_class: String,
    pub task_or_session_scope: String,
    /// Prazo obrigatório (nunca "para sempre" por omissão).
    pub expires_at_ms: Option<u64>,
    pub level: ApprovalLevel,
    pub created_at_ms: u64,
    /// Permanente só por ação expressa do usuário nas configurações (com prazo/revisão).
    pub permanent_saved_explicitly: bool,
}

impl ApprovalScope {
    pub fn is_valid(&self, now_ms: u64) -> bool {
        if self.package.trim().is_empty()
            || self.tool_id.trim().is_empty()
            || self.destination.trim().is_empty()
            || self.data_class.trim().is_empty()
            || self.task_or_session_scope.trim().is_empty()
        {
            return false;
        }
        match self.expires_at_ms {
            // Sem prazo = inválido (nunca permanente por omissão).
            None => false,
            Some(exp) => exp > now_ms,
        }
    }

    pub fn matches(&self, req: &ActionRequest) -> bool {
        self.package == req.package
            && self.tool_id == req.tool_id
            && self.destination == req.destination
            && self.data_class == req.data_class
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ActionRequest {
    pub package: String,
    pub tool_id: String,
    pub destination: String,
    pub data_class: String,
    pub changes_state_or_external_effect: bool,
    pub is_readonly_local_diagnostic: bool,
    pub is_purchase_or_payment: bool,
    pub is_irreversible: bool,
    pub is_account_or_security_change: bool,
    pub is_sensitive_data_beyond_class: bool,
    pub outcome_uncertain: bool,
    pub is_low_risk_reversible_or_readonly: bool,
    pub has_verifiable_postcondition: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Decision {
    Allowed,
    /// Exige preview (efeito+destino+dados) e autorização explícita para aquela ação/escopo.
    NeedsPreviewConfirmation,
    /// Shell livre e equivalentes nunca são permitidos, em nenhum nível.
    BlockedForbiddenTool,
}

/// Piso inegociável em todos os níveis.
fn floor_requires_confirmation(req: &ActionRequest) -> bool {
    req.is_purchase_or_payment
        || req.is_irreversible
        || req.is_account_or_security_change
        || req.is_sensitive_data_beyond_class
        || req.outcome_uncertain
}

pub fn decide(level: ApprovalLevel, scope: Option<&ApprovalScope>, req: &ActionRequest, now_ms: u64) -> Decision {
    if crate::tools::is_forbidden_tool_id(&req.tool_id) {
        return Decision::BlockedForbiddenTool;
    }
    if floor_requires_confirmation(req) {
        return Decision::NeedsPreviewConfirmation;
    }
    match level {
        ApprovalLevel::Standard => {
            if req.is_readonly_local_diagnostic {
                Decision::Allowed
            } else if req.changes_state_or_external_effect {
                Decision::NeedsPreviewConfirmation
            } else {
                Decision::Allowed
            }
        }
        ApprovalLevel::Medium => match scope {
            Some(s) if s.is_valid(now_ms) && s.matches(req) => Decision::Allowed,
            _ => Decision::NeedsPreviewConfirmation,
        },
        ApprovalLevel::FullAccess => {
            // Full só reduz confirmações repetitivas para ações tipadas, de baixo
            // risco, reversíveis ou somente leitura, pré-autorizadas e com
            // pós-condição verificável localmente. Nunca dispensa disclosure ao
            // provedor, permissões Android, nem o piso acima.
            let in_scope = matches!(scope, Some(s) if s.is_valid(now_ms) && s.matches(req));
            if in_scope
                && req.is_low_risk_reversible_or_readonly
                && req.has_verifiable_postcondition
            {
                Decision::Allowed
            } else {
                Decision::NeedsPreviewConfirmation
            }
        }
    }
}

/// Registro de escopos ativos: revogar desliga na hora, sem reiniciar a tarefa
/// nem repetir efeitos concluídos. Persistir só metadados mínimos apagáveis.
#[derive(Debug, Default)]
pub struct ScopeRegistry {
    scopes: Vec<ApprovalScope>,
}

impl ScopeRegistry {
    pub fn grant(&mut self, scope: ApprovalScope) {
        self.scopes.push(scope);
    }
    pub fn active_scopes(&self, now_ms: u64) -> Vec<&ApprovalScope> {
        self.scopes.iter().filter(|s| s.is_valid(now_ms)).collect()
    }
    pub fn revoke_one(&mut self, package: &str, tool_id: &str) -> bool {
        let before = self.scopes.len();
        self.scopes.retain(|s| !(s.package == package && s.tool_id == tool_id));
        self.scopes.len() != before
    }
    pub fn revoke_all(&mut self) {
        self.scopes.clear();
    }
    pub fn find_matching<'a>(&'a self, req: &ActionRequest, now_ms: u64) -> Option<&'a ApprovalScope> {
        self.scopes.iter().find(|s| s.is_valid(now_ms) && s.matches(req))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn req() -> ActionRequest {
        ActionRequest {
            package: "br.example.app".into(),
            tool_id: "open_screen_by_documented_intent".into(),
            destination: "br.example.app/settings".into(),
            data_class: "public_ui_state".into(),
            changes_state_or_external_effect: true,
            is_readonly_local_diagnostic: false,
            is_purchase_or_payment: false,
            is_irreversible: false,
            is_account_or_security_change: false,
            is_sensitive_data_beyond_class: false,
            outcome_uncertain: false,
            is_low_risk_reversible_or_readonly: true,
            has_verifiable_postcondition: true,
        }
    }

    fn scope(expires: Option<u64>) -> ApprovalScope {
        ApprovalScope {
            package: "br.example.app".into(),
            tool_id: "open_screen_by_documented_intent".into(),
            destination: "br.example.app/settings".into(),
            data_class: "public_ui_state".into(),
            task_or_session_scope: "task-1".into(),
            expires_at_ms: expires,
            level: ApprovalLevel::Medium,
            created_at_ms: 0,
            permanent_saved_explicitly: false,
        }
    }

    #[test]
    fn standard_is_default_and_requires_confirmation_for_external_effect() {
        assert_eq!(ApprovalLevel::default(), ApprovalLevel::Standard);
        assert_eq!(decide(ApprovalLevel::Standard, None, &req(), 100), Decision::NeedsPreviewConfirmation);
        let mut diag = req();
        diag.is_readonly_local_diagnostic = true;
        diag.changes_state_or_external_effect = false;
        assert_eq!(decide(ApprovalLevel::Standard, None, &diag, 100), Decision::Allowed);
    }

    #[test]
    fn missing_field_or_no_expiry_invalidates_scope() {
        assert!(!scope(None).is_valid(100));
        let mut bad = scope(Some(1_000));
        bad.destination = "  ".into();
        assert!(!bad.is_valid(100));
        assert_eq!(decide(ApprovalLevel::Medium, Some(&bad), &req(), 100), Decision::NeedsPreviewConfirmation);
    }

    #[test]
    fn expired_scope_falls_back_to_confirmation() {
        let s = scope(Some(50));
        assert!(!s.is_valid(100));
        assert_eq!(decide(ApprovalLevel::Medium, Some(&s), &req(), 100), Decision::NeedsPreviewConfirmation);
    }

    #[test]
    fn out_of_scope_destination_asks_again() {
        let s = scope(Some(1_000));
        let mut other = req();
        other.destination = "outro.destino".into();
        assert_eq!(decide(ApprovalLevel::Medium, Some(&s), &other, 100), Decision::NeedsPreviewConfirmation);
        assert_eq!(decide(ApprovalLevel::Medium, Some(&s), &req(), 100), Decision::Allowed);
    }

    #[test]
    fn floor_never_waived_even_in_full_access() {
        let s = scope(Some(1_000));
        for mutate in [
            |r: &mut ActionRequest| r.is_purchase_or_payment = true,
            |r: &mut ActionRequest| r.is_irreversible = true,
            |r: &mut ActionRequest| r.is_account_or_security_change = true,
            |r: &mut ActionRequest| r.is_sensitive_data_beyond_class = true,
            |r: &mut ActionRequest| r.outcome_uncertain = true,
        ] {
            let mut r = req();
            mutate(&mut r);
            assert_eq!(decide(ApprovalLevel::FullAccess, Some(&s), &r, 100), Decision::NeedsPreviewConfirmation);
        }
    }

    #[test]
    fn full_access_only_low_risk_verifiable_in_scope() {
        let s = scope(Some(1_000));
        assert_eq!(decide(ApprovalLevel::FullAccess, Some(&s), &req(), 100), Decision::Allowed);
        let mut risky = req();
        risky.is_low_risk_reversible_or_readonly = false;
        assert_eq!(decide(ApprovalLevel::FullAccess, Some(&s), &risky, 100), Decision::NeedsPreviewConfirmation);
    }

    #[test]
    fn shell_like_tool_blocked_at_every_level() {
        let mut r = req();
        r.tool_id = "sh -c rm -rf /".into();
        assert_eq!(decide(ApprovalLevel::FullAccess, None, &r, 100), Decision::BlockedForbiddenTool);
    }

    #[test]
    fn revocation_is_immediate() {
        let mut reg = ScopeRegistry::default();
        reg.grant(scope(Some(1_000)));
        assert!(reg.find_matching(&req(), 100).is_some());
        assert!(reg.revoke_one("br.example.app", "open_screen_by_documented_intent"));
        assert!(reg.find_matching(&req(), 100).is_none());
        reg.grant(scope(Some(1_000)));
        reg.revoke_all();
        assert!(reg.active_scopes(100).is_empty());
    }
}
