//! Ações executadas por tarefa: 4/12/24/30/infinito.
//! Definição prevalecente: tamanho máximo do lote antes de o modelo reavaliar
//! (`batchSizeBeforeReevaluation`) — NÃO é limite de verificações. Cada ação
//! continua com verificação local de pré/pós-condições em 3 camadas.
//! `infinite` somente para ações locais, reversíveis e pré-autorizadas.

use crate::reasoning::ReasoningLevel;
use crate::spec_generated as g;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BatchSize {
    Finite(u32),
    InfiniteLocalOnly,
}

impl Default for BatchSize {
    fn default() -> Self {
        BatchSize::Finite(g::BATCH_DEFAULT)
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BatchWindow {
    Finite(u32),
    InfiniteLocalOnly,
}

impl BatchWindow {
    /// Lote efetivo = menor entre o tamanho escolhido e `maxPlanSteps` do nível.
    pub fn effective(config: BatchSize, level: ReasoningLevel) -> BatchWindow {
        match config {
            BatchSize::Finite(n) => BatchWindow::Finite(n.min(level.max_plan_steps())),
            BatchSize::InfiniteLocalOnly => BatchWindow::InfiniteLocalOnly,
        }
    }
    pub fn is_finite(&self) -> bool {
        matches!(self, BatchWindow::Finite(_))
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BatchEvent {
    Continue,
    ReevaluationNeeded,
}

/// Contadores: só ações executadas E verificadas contam como concluídas.
/// Erro/desconhecido/descartado não conta.
#[derive(Debug, Clone)]
pub struct BatchTracker {
    pub window: BatchWindow,
    pub verified_in_current_batch: u32,
    pub verified_total: u32,
    pub requests_used: u32,
}

impl BatchTracker {
    pub fn new(window: BatchWindow) -> Self {
        Self { window, verified_in_current_batch: 0, verified_total: 0, requests_used: 1 }
    }

    pub fn record_verified(&mut self) -> BatchEvent {
        self.verified_in_current_batch += 1;
        self.verified_total += 1;
        match self.window {
            BatchWindow::Finite(limit) if self.verified_in_current_batch >= limit => {
                BatchEvent::ReevaluationNeeded
            }
            _ => BatchEvent::Continue,
        }
    }

    /// Ao fim do lote finito: estado de reavaliação/aguardando decisão.
    /// Nova requisição só com ações restantes (economia operacional, sem
    /// promessa financeira sem dado confiável do provedor).
    pub fn start_next_batch(&mut self, has_remaining_actions: bool) -> BatchEvent {
        self.verified_in_current_batch = 0;
        if has_remaining_actions {
            self.requests_used += 1;
        }
        BatchEvent::Continue
    }

    /// No infinito, efeito externo nunca está coberto: para para reavaliação/confirmação.
    pub fn external_effect_allowed_in_window(&self, is_local_reversible_preauthorized: bool) -> bool {
        match self.window {
            BatchWindow::Finite(_) => true,
            BatchWindow::InfiniteLocalOnly => is_local_reversible_preauthorized,
        }
    }
}

/// Guardrails permanentes do infinito (nunca relaxados pelo tamanho do lote):
/// limite de tempo, teto operacional de tokens, teto total de tentativas,
/// timeout+watchdog, falta de progresso/loop, interrupção imediata,
/// suspensão sensível e resposta tardia obsoleta nunca executa.
pub const INFINITE_STILL_HAS_OPERATIONAL_TOKEN_LIMIT: bool = true;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn default_batch_is_30() {
        assert_eq!(BatchSize::default(), BatchSize::Finite(30));
        assert_eq!(g::BATCH_OPTIONS, [4, 12, 24, 30]);
    }

    #[test]
    fn effective_batch_is_capped_by_max_plan_steps() {
        // Máximo: maxPlanSteps 32 → lote 30 cabe inteiro.
        assert_eq!(
            BatchWindow::effective(BatchSize::Finite(30), ReasoningLevel::Max),
            BatchWindow::Finite(30)
        );
        // Baixo: maxPlanSteps 3 → lote efetivo 3.
        assert_eq!(
            BatchWindow::effective(BatchSize::Finite(30), ReasoningLevel::Low),
            BatchWindow::Finite(3)
        );
        assert_eq!(
            BatchWindow::effective(BatchSize::InfiniteLocalOnly, ReasoningLevel::Max),
            BatchWindow::InfiniteLocalOnly
        );
    }

    #[test]
    fn only_verified_actions_count_and_trigger_reevaluation_at_limit() {
        let mut t = BatchTracker::new(BatchWindow::Finite(4));
        assert_eq!(t.record_verified(), BatchEvent::Continue);
        assert_eq!(t.record_verified(), BatchEvent::Continue);
        assert_eq!(t.record_verified(), BatchEvent::Continue);
        assert_eq!(t.record_verified(), BatchEvent::ReevaluationNeeded);
        assert_eq!(t.verified_total, 4);
        t.start_next_batch(true);
        assert_eq!(t.verified_in_current_batch, 0);
        assert_eq!(t.verified_total, 4);
        assert_eq!(t.requests_used, 2);
    }

    #[test]
    fn infinite_never_covers_external_effects() {
        let t = BatchTracker::new(BatchWindow::InfiniteLocalOnly);
        assert!(!t.external_effect_allowed_in_window(false));
        assert!(t.external_effect_allowed_in_window(true));
        let f = BatchTracker::new(BatchWindow::Finite(12));
        assert!(f.external_effect_allowed_in_window(false));
    }
}
