//! Detecção de telas/campos sensíveis em camadas, fail-closed, SEM ler valores:
//! sinais do sistema/plataforma + estruturais (rótulo/tipo, sem valor) +
//! contexto da sessão. Dúvida suspende. Suspensão automática do overlay e
//! da automação em login, pagamento/checkout, diálogos de permissão e campo
//! sensível detectado (anti-tapjacking). Retomar só após sair da tela
//! sensível e, se aplicável, nova ação explícita.

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SensitiveSignal {
    LoginScreen,
    PaymentCheckoutScreen,
    SystemPermissionDialog,
    PasswordField,
    BankingFinancialField,
    Otp2faCodeField,
    ApiKeyField,
    DocumentField,
    Uncertain,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct SensitiveAssessment {
    pub suspended: bool,
    /// Nunca ler/capturar/digitar/enviar valores sensíveis; mascarar/ignorar.
    pub may_read_values: bool,
}

pub fn assess(signals: &[SensitiveSignal]) -> SensitiveAssessment {
    // Fail-closed: qualquer sinal sensível — ou incerteza — suspende.
    let suspended = !signals.is_empty();
    SensitiveAssessment { suspended, may_read_values: !suspended }
}

pub const SENSITIVE_CATEGORIES_NEVER_READ: [&str; 5] = [
    "senha/password",
    "dados_bancarios_financeiros",
    "codigos_otp_2fa",
    "chaves_api_keys",
    "documentos",
];

pub const PROHIBITED: [&str; 4] = [
    "privileged_root_commands",
    "privilege_escalation",
    "hiding_activity_or_indicator",
    "continuous_background_capture",
];

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn any_sensitive_signal_suspends_and_blocks_value_reading() {
        for sig in [
            SensitiveSignal::LoginScreen,
            SensitiveSignal::PaymentCheckoutScreen,
            SensitiveSignal::SystemPermissionDialog,
            SensitiveSignal::PasswordField,
            SensitiveSignal::BankingFinancialField,
            SensitiveSignal::Otp2faCodeField,
            SensitiveSignal::ApiKeyField,
            SensitiveSignal::DocumentField,
            SensitiveSignal::Uncertain,
        ] {
            let a = assess(&[sig]);
            assert!(a.suspended);
            assert!(!a.may_read_values);
        }
        let clean = assess(&[]);
        assert!(!clean.suspended);
        assert!(clean.may_read_values);
    }

    #[test]
    fn prohibited_behaviors_are_listed() {
        assert_eq!(PROHIBITED.len(), 4);
        assert_eq!(SENSITIVE_CATEGORIES_NEVER_READ.len(), 5);
    }
}
