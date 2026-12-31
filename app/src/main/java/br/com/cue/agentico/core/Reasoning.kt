package br.com.cue.agentico.core

/**
 * Níveis de raciocínio Auto/Baixo/Médio/Alto/Máximo (ortogonais ao timing).
 * Padrão efetivo: Máximo (ou Auto quando escolhido pelo usuário). Custo nunca é fator de decisão.
 */
enum class ReasoningLevel(
    val labelPt: String,
    val effortParam: String,
    val thinkingBudgetTokens: Long,
    val maxPlanSteps: Int,
    val selfChecks: Int,
    val maxRetriesTotal: Int,
) {
    AUTO(
        labelPt = "Auto",
        effortParam = "auto",
        thinkingBudgetTokens = SpecConstants.REASONING_HIGH_THINKING_BUDGET_TOKENS,
        maxPlanSteps = SpecConstants.REASONING_HIGH_MAX_PLAN_STEPS,
        selfChecks = SpecConstants.REASONING_MEDIUM_SELF_CHECKS,
        maxRetriesTotal = SpecConstants.REASONING_HIGH_MAX_RETRIES_TOTAL,
    ),
    LOW(
        labelPt = "Baixo",
        effortParam = "low",
        thinkingBudgetTokens = SpecConstants.REASONING_LOW_THINKING_BUDGET_TOKENS,
        maxPlanSteps = SpecConstants.REASONING_LOW_MAX_PLAN_STEPS,
        selfChecks = SpecConstants.REASONING_LOW_SELF_CHECKS,
        maxRetriesTotal = SpecConstants.REASONING_LOW_MAX_RETRIES_TOTAL,
    ),
    MEDIUM(
        labelPt = "Médio",
        effortParam = "medium",
        thinkingBudgetTokens = SpecConstants.REASONING_MEDIUM_THINKING_BUDGET_TOKENS,
        maxPlanSteps = SpecConstants.REASONING_MEDIUM_MAX_PLAN_STEPS,
        selfChecks = SpecConstants.REASONING_MEDIUM_SELF_CHECKS,
        maxRetriesTotal = SpecConstants.REASONING_MEDIUM_MAX_RETRIES_TOTAL,
    ),
    HIGH(
        labelPt = "Alto",
        effortParam = "high",
        thinkingBudgetTokens = SpecConstants.REASONING_HIGH_THINKING_BUDGET_TOKENS,
        maxPlanSteps = SpecConstants.REASONING_HIGH_MAX_PLAN_STEPS,
        selfChecks = SpecConstants.REASONING_HIGH_SELF_CHECKS,
        maxRetriesTotal = SpecConstants.REASONING_HIGH_MAX_RETRIES_TOTAL,
    ),
    MAX(
        labelPt = "Máximo",
        effortParam = "max",
        thinkingBudgetTokens = SpecConstants.REASONING_MAX_THINKING_BUDGET_TOKENS,
        maxPlanSteps = SpecConstants.REASONING_MAX_MAX_PLAN_STEPS,
        selfChecks = SpecConstants.REASONING_MAX_SELF_CHECKS,
        maxRetriesTotal = SpecConstants.REASONING_MAX_MAX_RETRIES_TOTAL,
    );

    companion object {
        val DEFAULT: ReasoningLevel = MAX
    }
}

data class ReasoningResolution(
    val requested: ReasoningLevel,
    val effective: ReasoningLevel?,
    val effortParamToSend: String?,
    val uiLabel: String,
)

object ReasoningPolicy {
    const val COST_NEVER_DECISION_FACTOR: Boolean = false
    const val NO_DEFAULT_FINANCIAL_CEILING: Boolean = true
    const val MAY_DOWNGRADE_OR_BLOCK_BY_COST: Boolean = false
    const val OPERATIONAL_TOKEN_LIMIT_DEFAULT: Long = SpecConstants.TOKEN_BUDGET_DEFAULT

    fun resolve(
        requested: ReasoningLevel,
        providerSupported: List<ReasoningLevel>,
    ): ReasoningResolution = when {
        requested == ReasoningLevel.AUTO -> ReasoningResolution(
            requested = ReasoningLevel.AUTO,
            effective = ReasoningLevel.AUTO,
            effortParamToSend = null,
            uiLabel = "Raciocínio: Auto (dinâmico do modelo)",
        )
        providerSupported.contains(requested) -> ReasoningResolution(
            requested = requested,
            effective = requested,
            effortParamToSend = requested.effortParam,
            uiLabel = "Raciocínio: ${requested.labelPt}",
        )
        providerSupported.isNotEmpty() -> {
            val best = providerSupported.maxOrNull()!!
            ReasoningResolution(
                requested = requested,
                effective = best,
                effortParamToSend = best.effortParam,
                uiLabel = "Pedido: ${requested.labelPt} · Efetivo: ${best.labelPt}",
            )
        }
        else -> ReasoningResolution(
            requested = requested,
            effective = null,
            effortParamToSend = null,
            uiLabel = "Raciocínio: padrão do provedor",
        )
    }

    fun operationalLimitReached(consumedTokens: Long, userConfiguredLimit: Long?): Boolean =
        if (userConfiguredLimit == null) false else consumedTokens >= userConfiguredLimit
}
