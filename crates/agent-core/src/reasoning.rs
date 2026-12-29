//! Níveis de raciocínio Baixo/Médio/Alto/Máximo (ortogonais ao timing).
//! Padrão efetivo das tarefas: Máximo. Custo nunca é fator de decisão:
//! sem downgrade/bloqueio por estimativa de custo e sem teto financeiro padrão.

use crate::spec_generated as g;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub enum ReasoningLevel {
    Low,
    Medium,
    High,
    Max,
}

impl Default for ReasoningLevel {
    fn default() -> Self {
        ReasoningLevel::Max
    }
}

impl ReasoningLevel {
    pub fn label_pt(&self) -> &'static str {
        match self {
            ReasoningLevel::Low => "Baixo",
            ReasoningLevel::Medium => "Médio",
            ReasoningLevel::High => "Alto",
            ReasoningLevel::Max => "Máximo",
        }
    }
    /// Valor do parâmetro `reasoning_effort` — só deve ser enviado se o provedor suportar.
    pub fn effort_param(&self) -> &'static str {
        match self {
            ReasoningLevel::Low => "low",
            ReasoningLevel::Medium => "medium",
            ReasoningLevel::High => "high",
            ReasoningLevel::Max => "max",
        }
    }
    pub fn thinking_budget_tokens(&self) -> u64 {
        match self {
            ReasoningLevel::Low => g::REASONING_LOW_THINKING_BUDGET_TOKENS,
            ReasoningLevel::Medium => g::REASONING_MEDIUM_THINKING_BUDGET_TOKENS,
            ReasoningLevel::High => g::REASONING_HIGH_THINKING_BUDGET_TOKENS,
            ReasoningLevel::Max => g::REASONING_MAX_THINKING_BUDGET_TOKENS,
        }
    }
    pub fn max_plan_steps(&self) -> u32 {
        match self {
            ReasoningLevel::Low => g::REASONING_LOW_MAX_PLAN_STEPS,
            ReasoningLevel::Medium => g::REASONING_MEDIUM_MAX_PLAN_STEPS,
            ReasoningLevel::High => g::REASONING_HIGH_MAX_PLAN_STEPS,
            ReasoningLevel::Max => g::REASONING_MAX_MAX_PLAN_STEPS,
        }
    }
    pub fn self_checks(&self) -> u32 {
        match self {
            ReasoningLevel::Low => g::REASONING_LOW_SELF_CHECKS,
            ReasoningLevel::Medium => g::REASONING_MEDIUM_SELF_CHECKS,
            ReasoningLevel::High => g::REASONING_HIGH_SELF_CHECKS,
            ReasoningLevel::Max => g::REASONING_MAX_SELF_CHECKS,
        }
    }
    /// Teto TOTAL de tentativas incluindo a inicial (nunca repetição automática).
    pub fn max_retries_total(&self) -> u32 {
        match self {
            ReasoningLevel::Low => g::REASONING_LOW_MAX_RETRIES_TOTAL,
            ReasoningLevel::Medium => g::REASONING_MEDIUM_MAX_RETRIES_TOTAL,
            ReasoningLevel::High => g::REASONING_HIGH_MAX_RETRIES_TOTAL,
            ReasoningLevel::Max => g::REASONING_MAX_MAX_RETRIES_TOTAL,
        }
    }
}

/// Resolução honesta pedido vs. efetivo. Nunca fingir suporte que não existe.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ReasoningResolution {
    pub requested: ReasoningLevel,
    /// `None` = provedor sem parâmetro de esforço: vale o padrão dele (selo honesto).
    pub effective: Option<ReasoningLevel>,
    /// Parâmetro a enviar, somente quando o provedor realmente suporta.
    pub effort_param_to_send: Option<&'static str>,
    pub ui_label: String,
}

pub fn resolve(requested: ReasoningLevel, provider_supported: &[ReasoningLevel]) -> ReasoningResolution {
    if provider_supported.contains(&requested) {
        ReasoningResolution {
            requested,
            effective: Some(requested),
            effort_param_to_send: Some(requested.effort_param()),
            ui_label: format!("Raciocínio: {}", requested.label_pt()),
        }
    } else if let Some(best) = provider_supported.iter().max().copied() {
        ReasoningResolution {
            requested,
            effective: Some(best),
            effort_param_to_send: Some(best.effort_param()),
            ui_label: format!(
                "Raciocínio pedido: {} · efetivo: {}",
                requested.label_pt(),
                best.label_pt()
            ),
        }
    } else {
        ReasoningResolution {
            requested,
            effective: None,
            effort_param_to_send: None,
            ui_label: "Raciocínio: padrão do provedor".to_string(),
        }
    }
}

/// Custo jamais reduz esforço, bloqueia aumento ou impõe teto financeiro padrão.
pub const COST_NEVER_DECISION_FACTOR: bool = false;
pub const NO_DEFAULT_FINANCIAL_CEILING: bool = true;
pub const MAY_DOWNGRADE_OR_BLOCK_BY_COST: bool = false;

/// Teto operacional anti-loop (não é limite financeiro), configurável pelo usuário.
pub const OPERATIONAL_TOKEN_LIMIT_DEFAULT: u64 = g::TOKEN_BUDGET_DEFAULT;

pub fn operational_limit_reached(consumed_tokens: u64, user_configured_limit: Option<u64>) -> bool {
    match user_configured_limit {
        // Sem teto explícito do usuário, tarefa saudável progredindo não é interrompida.
        None => false,
        Some(limit) => consumed_tokens >= limit,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn default_is_max() {
        assert_eq!(ReasoningLevel::default(), ReasoningLevel::Max);
        assert_eq!(ReasoningLevel::Max.thinking_budget_tokens(), 16_384);
        assert_eq!(ReasoningLevel::Max.max_plan_steps(), 32);
        assert_eq!(ReasoningLevel::Max.self_checks(), 3);
        // Teto total incluindo a inicial: 4 = 1 inicial + até 3 repetições verificadas.
        assert_eq!(ReasoningLevel::Max.max_retries_total(), 4);
        assert_eq!(ReasoningLevel::Low.max_retries_total(), 1);
    }

    #[test]
    fn levels_are_ordered_and_monotonic() {
        assert!(ReasoningLevel::Low < ReasoningLevel::Medium);
        assert!(ReasoningLevel::Medium < ReasoningLevel::High);
        assert!(ReasoningLevel::High < ReasoningLevel::Max);
        assert!(ReasoningLevel::Max.thinking_budget_tokens() > ReasoningLevel::High.thinking_budget_tokens());
    }

    #[test]
    fn honest_fallback_never_fakes_max_support() {
        let r = resolve(ReasoningLevel::Max, &[ReasoningLevel::Low, ReasoningLevel::Medium, ReasoningLevel::High]);
        assert_eq!(r.effective, Some(ReasoningLevel::High));
        assert_eq!(r.effort_param_to_send, Some("high"));
        assert!(r.ui_label.contains("efetivo"));

        let none = resolve(ReasoningLevel::Max, &[]);
        assert_eq!(none.effective, None);
        assert_eq!(none.effort_param_to_send, None);
        assert!(none.ui_label.contains("padrão do provedor"));

        let exact = resolve(ReasoningLevel::Max, &[ReasoningLevel::Max]);
        assert_eq!(exact.effort_param_to_send, Some("max"));
    }

    #[test]
    fn cost_never_blocks_or_downgrades() {
        assert!(!MAY_DOWNGRADE_OR_BLOCK_BY_COST);
        assert!(NO_DEFAULT_FINANCIAL_CEILING);
        assert!(!operational_limit_reached(u64::MAX / 2, None));
        assert!(operational_limit_reached(100, Some(100)));
    }
}
