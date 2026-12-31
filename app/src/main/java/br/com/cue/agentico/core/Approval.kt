package br.com.cue.agentico.core

/**
 * Aprovação Padrão/Média/Full access como concessões DELIMITADAS e revogáveis.
 * Nunca consentimento global: cada escopo exige pacote, ferramenta, destino,
 * classe de dados, escopo da tarefa/sessão e prazo explícito.
 */
enum class ApprovalLevel(val labelPt: String, val summaryPt: String) {
    STANDARD("Padrão", "Confirma toda ação com efeito externo ou mudança de estado"),
    MEDIUM("Média", "Permite dentro do escopo delimitado e válido"),
    FULL_ACCESS("Full access", "Reduz repetições só p/ baixo risco reversível com pós-condição");

    companion object {
        val DEFAULT: ApprovalLevel = STANDARD
    }
}

data class ApprovalScope(
    val packageName: String,
    val toolId: String,
    val destination: String,
    val dataClass: String,
    val taskOrSessionScope: String,
    val expiresAtMs: Long?,
    val level: ApprovalLevel,
    val createdAtMs: Long,
    val permanentSavedExplicitly: Boolean = false,
) {
    fun isValid(nowMs: Long): Boolean {
        if (packageName.isBlank() ||
            toolId.isBlank() ||
            destination.isBlank() ||
            dataClass.isBlank() ||
            taskOrSessionScope.isBlank()
        ) {
            return false
        }
        return expiresAtMs != null && expiresAtMs > nowMs
    }

    fun matches(req: ActionRequest): Boolean =
        packageName == req.packageName &&
            toolId == req.toolId &&
            destination == req.destination &&
            dataClass == req.dataClass
}

data class ActionRequest(
    val packageName: String,
    val toolId: String,
    val destination: String,
    val dataClass: String,
    val changesStateOrExternalEffect: Boolean,
    val isReadonlyLocalDiagnostic: Boolean,
    val isPurchaseOrPayment: Boolean = false,
    val isIrreversible: Boolean = false,
    val isAccountOrSecurityChange: Boolean = false,
    val isSensitiveDataBeyondClass: Boolean = false,
    val outcomeUncertain: Boolean = false,
    val isLowRiskReversibleOrReadonly: Boolean = true,
    val hasVerifiablePostcondition: Boolean = true,
)

enum class Decision {
    ALLOWED,
    NEEDS_PREVIEW_CONFIRMATION,
    BLOCKED_FORBIDDEN_TOOL,
}

object ApprovalPolicy {
    private fun floorRequiresConfirmation(req: ActionRequest): Boolean =
        req.isPurchaseOrPayment ||
            req.isIrreversible ||
            req.isAccountOrSecurityChange ||
            req.isSensitiveDataBeyondClass ||
            req.outcomeUncertain

    fun decide(
        level: ApprovalLevel,
        scope: ApprovalScope?,
        req: ActionRequest,
        nowMs: Long,
    ): Decision {
        if (ToolCatalog.isForbiddenToolId(req.toolId)) {
            return Decision.BLOCKED_FORBIDDEN_TOOL
        }
        if (floorRequiresConfirmation(req)) {
            return Decision.NEEDS_PREVIEW_CONFIRMATION
        }
        return when (level) {
            ApprovalLevel.STANDARD -> when {
                req.isReadonlyLocalDiagnostic -> Decision.ALLOWED
                req.changesStateOrExternalEffect -> Decision.NEEDS_PREVIEW_CONFIRMATION
                else -> Decision.ALLOWED
            }
            ApprovalLevel.MEDIUM -> {
                if (scope != null && scope.isValid(nowMs) && scope.matches(req)) {
                    Decision.ALLOWED
                } else {
                    Decision.NEEDS_PREVIEW_CONFIRMATION
                }
            }
            ApprovalLevel.FULL_ACCESS -> {
                val inScope = scope != null && scope.isValid(nowMs) && scope.matches(req)
                if (inScope && req.isLowRiskReversibleOrReadonly && req.hasVerifiablePostcondition) {
                    Decision.ALLOWED
                } else {
                    Decision.NEEDS_PREVIEW_CONFIRMATION
                }
            }
        }
    }
}
