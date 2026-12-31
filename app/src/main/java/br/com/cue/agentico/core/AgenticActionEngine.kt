package br.com.cue.agentico.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Coordenadas normalizadas (0f..1f) + pixels reais de um elemento interativo da tela.
 * Permite fundir leitura de Acessibilidade com a imagem enviada ao provedor multimodal.
 */
data class NormalizedBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val leftPx: Int,
    val topPx: Int,
    val rightPx: Int,
    val bottomPx: Int,
) {
    val centerX: Float get() = ((left + right) / 2f).coerceIn(0f, 1f)
    val centerY: Float get() = ((top + bottom) / 2f).coerceIn(0f, 1f)
    val centerXPx: Int get() = (leftPx + rightPx) / 2
    val centerYPx: Int get() = (topPx + bottomPx) / 2
    val widthPx: Int get() = (rightPx - leftPx).coerceAtLeast(0)
    val heightPx: Int get() = (bottomPx - topPx).coerceAtLeast(0)
}

/**
 * Elemento UI seguro extraído da árvore de Acessibilidade (sem senhas ou dados pessoais).
 */
data class UiElementSnapshot(
    val id: String,
    val label: String,
    val role: String,
    val bounds: NormalizedBounds,
    val clickable: Boolean,
    val scrollable: Boolean,
    val checkable: Boolean,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    val viewIdHint: String? = null,
    val isSensitiveBlocked: Boolean = false,
) {
    fun toPromptLine(): String {
        val cx = (bounds.centerX * 100).roundToInt()
        val cy = (bounds.centerY * 100).roundToInt()
        val flags = buildList {
            if (clickable) add("clicável")
            if (scrollable) add("rolável")
            if (checkable) add(if (checked) "marcado" else "desmarcado")
            if (!enabled) add("desabilitado")
            if (isSensitiveBlocked) add("SENSÍVEL")
        }.joinToString(",")
        return "[$id] $role «$label» @($cx%,$cy%) [$flags]"
    }
}

data class GroundedScreenSnapshot(
    val packageName: String,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val elements: List<UiElementSnapshot>,
    val sensitiveBlocked: Boolean = false,
    val suspensionReason: String? = null,
    val capturedAtMs: Long = System.currentTimeMillis(),
) {
    val clickableCount: Int get() = elements.count { it.clickable && !it.isSensitiveBlocked }
    val scrollableCount: Int get() = elements.count { it.scrollable }

    fun toPromptBlock(maxItems: Int = 36): String {
        if (sensitiveBlocked) {
            return "[Árvore de Acessibilidade bloqueada por segurança: ${suspensionReason ?: "tela sensível"}]"
        }
        if (elements.isEmpty()) {
            return "[Árvore de Acessibilidade vazia ou sem rótulos seguros]"
        }
        val selected = elements
            .filter { it.clickable || it.scrollable || it.checkable || it.label.length >= 3 }
            .take(maxItems)
        return buildString {
            appendLine("[Elementos interativos reais da tela (${selected.size}/${elements.size}) — pkg: $packageName]")
            selected.forEach { appendLine(it.toPromptLine()) }
        }.trim()
    }
}

enum class AgentActionType(val wireKey: String, val labelPt: String) {
    CLICK_ELEMENT("CLICK_ELEMENT", "Tocar elemento"),
    SCROLL_FORWARD("SCROLL_FORWARD", "Rolar para baixo"),
    SCROLL_BACKWARD("SCROLL_BACKWARD", "Rolar para cima"),
    NAVIGATE_BACK("NAVIGATE_BACK", "Voltar"),
    OPEN_HOME("OPEN_HOME", "Tela inicial"),
    OPEN_WIFI_SETTINGS("OPEN_WIFI_SETTINGS", "Abrir Wi-Fi"),
    OPEN_BLUETOOTH_SETTINGS("OPEN_BLUETOOTH_SETTINGS", "Abrir Bluetooth"),
    OPEN_SETTINGS("OPEN_SETTINGS", "Abrir Configurações"),
    OPEN_APP("OPEN_APP", "Abrir aplicativo"),
    WAIT("WAIT", "Aguardar transição"),
    DONE("DONE", "Meta concluída");

    val isSystemIntentAction: Boolean
        get() = this == OPEN_WIFI_SETTINGS ||
            this == OPEN_BLUETOOTH_SETTINGS ||
            this == OPEN_SETTINGS ||
            this == OPEN_APP
}

enum class ActionRiskLevel(val labelPt: String) {
    LOW("Baixo risco"),
    REQUIRES_CONFIRMATION("Requer confirmação"),
    BLOCKED_SENSITIVE("Bloqueado"),
}

data class ProposedAgentAction(
    val id: String,
    val type: AgentActionType,
    val targetElementId: String? = null,
    val targetLabel: String? = null,
    val normX: Float? = null,
    val normY: Float? = null,
    val rationalePt: String,
    val expectedOutcomePt: String,
    val confidence: Float = 0.7f,
    val groundedInTree: Boolean = false,
    val riskLevel: ActionRiskLevel = ActionRiskLevel.LOW,
    val riskReasonPt: String? = null,
    val targetPackage: String? = null,
)

data class AgenticExecutionRecord(
    val id: String,
    val stepNumber: Int,
    val actionLabel: String,
    val targetLabel: String?,
    val method: String,
    val succeeded: Boolean,
    val detailPt: String,
    val verifiedPostStep: Boolean? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Portão de segurança puro para classificar risco e impedir cliques em alvos sensíveis.
 */
object ActionSafetyGate {
    private val PROTECTED_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
    )

    private val HARD_BLOCK_MARKERS = listOf(
        "senha", "password", "passcode", "pin", "otp", "2fa", "cvv", "cvc",
        "código de verificação", "codigo de verificacao", "token", "api key",
        "chave privada", "seed phrase", "cartão", "cartao", "cpf",
    )

    private val STRICT_CONFIRM_MARKERS = listOf(
        "pagar", "pagamento", "comprar", "finalizar pedido", "transferir", "pix",
        "excluir", "apagar", "deletar", "remover conta", "desinstalar", "formatar",
        "enviar dinheiro", "confirmar transferência", "confirmar pagamento",
        "permitir", "conceder", "autorizar", "checkout", "pay", "delete", "uninstall",
    )

    fun isProtectedPackage(packageName: String?): Boolean =
        packageName != null && packageName in PROTECTED_PACKAGES

    fun isHardBlockedText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val low = text.lowercase()
        return HARD_BLOCK_MARKERS.any(low::contains)
    }

    fun isStrictConfirmText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val low = text.lowercase()
        return STRICT_CONFIRM_MARKERS.any(low::contains)
    }

    fun classify(
        type: AgentActionType,
        targetLabel: String?,
        targetPackage: String?,
        elementBlocked: Boolean = false,
    ): Pair<ActionRiskLevel, String?> {
        if (type == AgentActionType.DONE || type == AgentActionType.WAIT || type.isSystemIntentAction) {
            return ActionRiskLevel.LOW to null
        }
        if (isProtectedPackage(targetPackage) && type == AgentActionType.CLICK_ELEMENT) {
            return ActionRiskLevel.BLOCKED_SENSITIVE to "Interação em tela protegida do sistema exige toque manual."
        }
        if (elementBlocked || isHardBlockedText(targetLabel)) {
            return ActionRiskLevel.BLOCKED_SENSITIVE to "Campo ou rótulo sensível detectado (fail-closed)."
        }
        if (type == AgentActionType.CLICK_ELEMENT && isStrictConfirmText(targetLabel)) {
            return ActionRiskLevel.REQUIRES_CONFIRMATION to "Ação de impacto (pagamento, exclusão ou permissão) exige confirmação explícita."
        }
        return ActionRiskLevel.LOW to null
    }
}

/**
 * Parser e validador anti-alucinação para propostas `[EXECUTAR]:` devolvidas pela IA.
 */
object AgenticPlanParser {
    private val PACKAGE_NAME_REGEX = Regex("^[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+$")
    private val EXEC_LINE_REGEX = Regex(
        """^\[?EXECUTAR]?\s*:\s*(.+)$""",
        setOf(RegexOption.IGNORE_CASE),
    )

    fun parseProposedAction(
        rawText: String,
        groundedSnapshot: GroundedScreenSnapshot?,
        proposalId: String,
    ): ProposedAgentAction? {
        val execContent = rawText.lineSequence()
            .map { it.trim().removePrefix("-").removePrefix("*").replace("**", "").trim() }
            .mapNotNull { EXEC_LINE_REGEX.matchEntire(it)?.groupValues?.get(1)?.trim() }
            .firstOrNull()
            ?: return null

        val segments = execContent.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null

        val rawType = segments.first().uppercase().replace(" ", "_")
        val actionType = AgentActionType.entries.firstOrNull { it.wireKey == rawType } ?: return null

        val kv = mutableMapOf<String, String>()
        segments.drop(1).forEach { seg ->
            val eqIdx = seg.indexOf('=')
            if (eqIdx > 0) {
                val key = seg.substring(0, eqIdx).trim().lowercase()
                val value = seg.substring(eqIdx + 1).trim()
                kv[key] = value
            }
        }

        val rawId = kv["id"]?.takeIf { it.isNotBlank() && !it.equals("nenhum", ignoreCase = true) }
        val rawLabel = (kv["alvo"] ?: kv["label"] ?: kv["botao"])
            ?.trim('«', '»', '"', '\'', ' ')
            ?.takeIf { it.isNotBlank() && !it.equals("nenhum", ignoreCase = true) }
        val rationale = (kv["motivo"] ?: kv["razao"] ?: "Próximo passo sugerido pela IA.")
        val expected = (kv["esperado"] ?: kv["resultado"] ?: "A tela deve avançar para o estado esperado.")
        val confidence = (kv["confianca"] ?: kv["confidence"])
            ?.replace(',', '.')
            ?.toFloatOrNull()
            ?.coerceIn(0f, 1f)
            ?: 0.72f

        val matchedElement = if (actionType == AgentActionType.CLICK_ELEMENT && groundedSnapshot != null) {
            findBestMatchingElement(groundedSnapshot.elements, rawId, rawLabel)
        } else {
            null
        }

        val parsedX = kv["x"]?.replace(',', '.')?.toFloatOrNull()?.let { if (it > 1f) it / 100f else it }?.coerceIn(0f, 1f)
        val parsedY = kv["y"]?.replace(',', '.')?.toFloatOrNull()?.let { if (it > 1f) it / 100f else it }?.coerceIn(0f, 1f)
        val explicitPkg = (kv["pkg"] ?: kv["pacote"] ?: kv["package"])
            ?.trim()
            ?.takeIf { PACKAGE_NAME_REGEX.matches(it) }

        val resolvedLabel = matchedElement?.label ?: rawLabel
        val resolvedX = matchedElement?.bounds?.centerX ?: parsedX
        val resolvedY = matchedElement?.bounds?.centerY ?: parsedY
        val targetPkg = if (actionType == AgentActionType.OPEN_APP) {
            explicitPkg
        } else {
            groundedSnapshot?.packageName
        }

        val (risk, reason) = ActionSafetyGate.classify(
            type = actionType,
            targetLabel = resolvedLabel,
            targetPackage = targetPkg,
            elementBlocked = matchedElement?.isSensitiveBlocked == true,
        )

        return ProposedAgentAction(
            id = proposalId,
            type = actionType,
            targetElementId = matchedElement?.id ?: rawId,
            targetLabel = resolvedLabel,
            normX = resolvedX,
            normY = resolvedY,
            rationalePt = rationale,
            expectedOutcomePt = expected,
            confidence = confidence,
            groundedInTree = matchedElement != null,
            riskLevel = risk,
            riskReasonPt = reason,
            targetPackage = targetPkg,
        )
    }

    /**
     * Localiza um elemento aterrado na árvore real por ID exato ou similaridade segura do rótulo.
     */
    fun findBestMatchingElement(
        elements: List<UiElementSnapshot>,
        targetId: String?,
        targetLabel: String?,
    ): UiElementSnapshot? {
        if (!targetId.isNullOrBlank()) {
            elements.firstOrNull { it.id.equals(targetId, ignoreCase = true) }?.let { return it }
        }
        val query = targetLabel?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        // Match exato priorizando clicáveis
        elements.firstOrNull { it.clickable && it.label.lowercase() == query }?.let { return it }
        elements.firstOrNull { it.label.lowercase() == query }?.let { return it }
        // Contém substring (evita ambiguidade em rótulos muito curtos)
        if (query.length >= 3) {
            return elements
                .filter { it.label.lowercase().contains(query) || query.contains(it.label.lowercase()) }
                .sortedWith(
                    compareByDescending<UiElementSnapshot> { it.clickable }
                        .thenBy { abs(it.label.length - query.length) },
                )
                .firstOrNull()
        }
        return null
    }
}
