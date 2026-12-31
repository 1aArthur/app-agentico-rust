package br.com.cue.agentico

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import br.com.cue.agentico.core.ActionSafetyGate
import br.com.cue.agentico.core.AgentActionType
import br.com.cue.agentico.core.GroundedScreenSnapshot
import br.com.cue.agentico.core.NormalizedBounds
import br.com.cue.agentico.core.ProposedAgentAction
import br.com.cue.agentico.core.UiElementSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.Locale

private val protectedSystemPackages = setOf(
    "com.android.systemui",
    "com.android.settings",
    "com.android.permissioncontroller",
    "com.google.android.permissioncontroller",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
)

sealed class ActionExecutionResult {
    data class Success(val method: String, val detailPt: String) : ActionExecutionResult()
    data class BlockedSensitive(val reasonPt: String) : ActionExecutionResult()
    data class TargetNotFound(val reasonPt: String) : ActionExecutionResult()
    data class Unavailable(val reasonPt: String) : ActionExecutionResult()
}

/**
 * Ponte volátil entre a UI do AnyClick Agent e o AccessibilityService ativo.
 * Toda leitura e ação exige consentimento explícito; nunca executa em segundo plano oculto.
 */
object AgentAccessibilityBridge {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastSnapshot = MutableStateFlow<GroundedScreenSnapshot?>(null)
    val lastSnapshot: StateFlow<GroundedScreenSnapshot?> = _lastSnapshot.asStateFlow()

    @Volatile
    private var activeService: AgentAccessibilityService? = null

    internal fun attach(service: AgentAccessibilityService) {
        activeService = service
        _connected.value = true
    }

    internal fun detach() {
        activeService = null
        _connected.value = false
        _lastSnapshot.value = null
    }

    fun readGroundedSnapshot(allowWithoutSession: Boolean = true): GroundedScreenSnapshot? {
        val service = activeService ?: return null
        val snap = service.readGroundedScreenState(allowWithoutSession = allowWithoutSession)
        _lastSnapshot.value = snap
        return snap
    }

    fun executeApprovedAction(
        action: ProposedAgentAction,
        allowGestureFallback: Boolean = true,
    ): ActionExecutionResult {
        val service = activeService
            ?: return ActionExecutionResult.Unavailable(
                "Ative o Serviço de Acessibilidade do AnyClick nas Configurações do Android para executar ações.",
            )
        return service.executeApprovedAction(action = action, allowGestureFallback = allowGestureFallback)
    }
}

/** Escopo volátil; consentimento nunca sobrevive a tarefa/processo. */
object AgentObservationSession {
    class Scope internal constructor(
        val targetPackage: String,
        val expiresAtElapsedMs: Long,
    )

    enum class State { NONE, ACTIVE, EXPIRED }

    @Volatile
    private var activeScope: Scope? = null

    @Synchronized
    fun begin(
        targetPackage: String,
        userApprovedScreenRead: Boolean,
        durationMs: Long = DEFAULT_SESSION_MS,
    ): Boolean {
        val normalizedPackage = targetPackage.trim()
        if (!userApprovedScreenRead || !PACKAGE_NAME.matches(normalizedPackage)) return false
        if (normalizedPackage in protectedSystemPackages) return false
        if (durationMs !in 1L..MAX_SESSION_MS) return false
        activeScope = Scope(
            targetPackage = normalizedPackage,
            expiresAtElapsedMs = SystemClock.elapsedRealtime() + durationMs,
        )
        return true
    }

    @Synchronized
    fun inspect(): Pair<State, Scope?> {
        val scope = activeScope ?: return State.NONE to null
        if (SystemClock.elapsedRealtime() >= scope.expiresAtElapsedMs) {
            activeScope = null
            return State.EXPIRED to null
        }
        return State.ACTIVE to scope
    }

    @Synchronized
    fun end() {
        activeScope = null
    }

    private val PACKAGE_NAME = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
    private const val DEFAULT_SESSION_MS = 5 * 60 * 1000L
    private const val MAX_SESSION_MS = 15 * 60 * 1000L
}

/**
 * Acessibilidade separada, revogável e fail-closed.
 * - Lê árvore segura com coordenadas normalizadas (`GroundedScreenSnapshot`) para fundir com Visão;
 * - Executa ações explicitamente aprovadas (`ACTION_CLICK`, `ACTION_SCROLL`, `BACK`, `HOME` e
 *   fallback controlado via `dispatchGesture`) sempre verificando superfície sensível antes de agir.
 */
class AgentAccessibilityService : AccessibilityService() {
    private var lastContentScanAtMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        AgentAccessibilityBridge.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AgentAccessibilityBridge.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AgentAccessibilityBridge.detach()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val (state, scope) = AgentObservationSession.inspect()
        if (state == AgentObservationSession.State.EXPIRED) {
            suspendObservation("scope_expired")
            return
        }
        if (state != AgentObservationSession.State.ACTIVE || scope == null || event == null) return

        val eventPackage = event.packageName?.toString().orEmpty()
        if (eventPackage != scope.targetPackage || eventPackage in protectedSystemPackages) {
            suspendObservation("package_scope_changed")
            return
        }

        if (event.eventType !in OBSERVATION_EVENTS) return
        val now = SystemClock.elapsedRealtime()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            now - lastContentScanAtMs < MIN_CONTENT_SCAN_INTERVAL_MS
        ) return
        lastContentScanAtMs = now

        val root = rootInActiveWindow ?: run {
            suspendObservation("active_window_unavailable")
            return
        }
        try {
            if (root.packageName?.toString() != scope.targetPackage) {
                suspendObservation("active_window_scope_changed")
                return
            }
            if (containsSensitiveSurface(root)) suspendObservation("sensitive_surface_detected")
        } catch (_: RuntimeException) {
            suspendObservation("accessibility_tree_unavailable")
        } finally {
            safeRecycle(root)
        }
    }

    override fun onInterrupt() {
        AgentObservationSession.end()
        AgentAccessibilityBridge.detach()
        stopOverlay()
    }

    fun readScreenStateMaskingSensitive(): Map<String, String> {
        val snap = readGroundedScreenState(allowWithoutSession = false) ?: return emptyMap()
        if (snap.sensitiveBlocked) return emptyMap()
        return snap.elements.take(MAX_OUTPUT_FIELDS).mapIndexed { index, el ->
            "node_$index" to el.label
        }.toMap(linkedMapOf())
    }

    /**
     * Lê a janela ativa e devolve elementos seguros com rótulo, função e bounding box normalizado.
     * Sempre suspende (fail-closed) em telas sensíveis ou pacotes protegidos do sistema.
     */
    fun readGroundedScreenState(allowWithoutSession: Boolean = true): GroundedScreenSnapshot? {
        val (state, scope) = AgentObservationSession.inspect()
        if (state == AgentObservationSession.State.EXPIRED && !allowWithoutSession) {
            suspendObservation("scope_expired")
            return null
        }

        val root = rootInActiveWindow ?: return null
        val (screenW, screenH) = readScreenSize()
        return try {
            val activePkg = root.packageName?.toString().orEmpty()
            if (state == AgentObservationSession.State.ACTIVE && scope != null && activePkg != scope.targetPackage) {
                suspendObservation("active_window_scope_changed")
                return GroundedScreenSnapshot(
                    packageName = activePkg,
                    screenWidthPx = screenW,
                    screenHeightPx = screenH,
                    elements = emptyList(),
                    sensitiveBlocked = true,
                    suspensionReason = "Janela fora do escopo autorizado.",
                )
            }
            if (activePkg in protectedSystemPackages) {
                return GroundedScreenSnapshot(
                    packageName = activePkg,
                    screenWidthPx = screenW,
                    screenHeightPx = screenH,
                    elements = emptyList(),
                    sensitiveBlocked = true,
                    suspensionReason = "Pacote protegido do sistema ($activePkg).",
                )
            }
            if (containsSensitiveSurface(root)) {
                return GroundedScreenSnapshot(
                    packageName = activePkg,
                    screenWidthPx = screenW,
                    screenHeightPx = screenH,
                    elements = emptyList(),
                    sensitiveBlocked = true,
                    suspensionReason = "Superfície sensível detectada (senha/pagamento/login).",
                )
            }

            val elements = mutableListOf<UiElementSnapshot>()
            collectGroundedElements(
                root = root,
                out = elements,
                screenW = screenW,
                screenH = screenH,
            )
            GroundedScreenSnapshot(
                packageName = activePkg,
                screenWidthPx = screenW,
                screenHeightPx = screenH,
                elements = elements,
                sensitiveBlocked = false,
            )
        } catch (_: RuntimeException) {
            null
        } finally {
            safeRecycle(root)
        }
    }

    /**
     * Executa uma ação explicitamente aprovada pelo usuário com checagem TOCTOU imediatamente antes.
     */
    fun executeApprovedAction(
        action: ProposedAgentAction,
        allowGestureFallback: Boolean,
    ): ActionExecutionResult {
        when (action.type) {
            AgentActionType.DONE -> return ActionExecutionResult.Success("meta", "Meta marcada como concluída.")
            AgentActionType.WAIT -> return ActionExecutionResult.Success("espera", "Aguardando próxima atualização de tela.")
            AgentActionType.NAVIGATE_BACK -> {
                val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                return if (ok) {
                    ActionExecutionResult.Success("GLOBAL_ACTION_BACK", "Navegação Voltar executada.")
                } else {
                    ActionExecutionResult.TargetNotFound("Não foi possível executar Voltar nesta tela.")
                }
            }
            AgentActionType.OPEN_HOME -> {
                val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                return if (ok) {
                    ActionExecutionResult.Success("GLOBAL_ACTION_HOME", "Tela inicial aberta.")
                } else {
                    ActionExecutionResult.TargetNotFound("Não foi possível abrir a Tela inicial.")
                }
            }
            AgentActionType.OPEN_WIFI_SETTINGS,
            AgentActionType.OPEN_BLUETOOTH_SETTINGS,
            AgentActionType.OPEN_SETTINGS,
            AgentActionType.OPEN_APP,
            -> return ActionExecutionResult.Success(
                method = "Android Intent",
                detailPt = "Ação de sistema (${action.type.labelPt}) gerenciada via Intent oficial.",
            )
            AgentActionType.SCROLL_FORWARD, AgentActionType.SCROLL_BACKWARD -> {
                val root = rootInActiveWindow
                    ?: return ActionExecutionResult.Unavailable("Janela ativa indisponível.")
                return try {
                    val pkg = root.packageName?.toString().orEmpty()
                    if (pkg in protectedSystemPackages || containsSensitiveSurface(root)) {
                        return ActionExecutionResult.BlockedSensitive(
                            "Rolagem bloqueada em tela protegida ou sensível (fail-closed).",
                        )
                    }
                    if (!action.targetPackage.isNullOrBlank() && pkg != action.targetPackage) {
                        return ActionExecutionResult.TargetNotFound(
                            "O app em primeiro plano mudou ($pkg). Releia a tela antes de rolar.",
                        )
                    }
                    val forward = action.type == AgentActionType.SCROLL_FORWARD
                    val scrollAction = if (forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    val scrolled = performScrollOnFirstScrollable(root, scrollAction)
                    if (scrolled) {
                        ActionExecutionResult.Success(
                            if (forward) "ACTION_SCROLL_FORWARD" else "ACTION_SCROLL_BACKWARD",
                            if (forward) "Lista rolada para baixo." else "Lista rolada para cima.",
                        )
                    } else if (allowGestureFallback) {
                        val (sw, sh) = readScreenSize()
                        val startY = if (forward) sh * 0.72f else sh * 0.28f
                        val endY = if (forward) sh * 0.28f else sh * 0.72f
                        val dispatched = dispatchSwipeGesture(sw * 0.5f, startY, sw * 0.5f, endY, 260L)
                        if (dispatched) {
                            ActionExecutionResult.Success(
                                "dispatchGesture(swipe)",
                                if (forward) "Gesto de rolagem para baixo enviado." else "Gesto de rolagem para cima enviado.",
                            )
                        } else {
                            ActionExecutionResult.TargetNotFound("Nenhum container rolável encontrado.")
                        }
                    } else {
                        ActionExecutionResult.TargetNotFound("Nenhum container rolável encontrado.")
                    }
                } finally {
                    safeRecycle(root)
                }
            }
            AgentActionType.CLICK_ELEMENT -> {
                val root = rootInActiveWindow
                    ?: return ActionExecutionResult.Unavailable("Janela ativa indisponível.")
                val (screenW, screenH) = readScreenSize()
                return try {
                    val pkg = root.packageName?.toString().orEmpty()
                    if (pkg in protectedSystemPackages) {
                        return ActionExecutionResult.BlockedSensitive(
                            "Clique bloqueado em pacote protegido do sistema ($pkg).",
                        )
                    }
                    if (containsSensitiveSurface(root)) {
                        return ActionExecutionResult.BlockedSensitive(
                            "Clique bloqueado: campo sensível detectado na tela (fail-closed).",
                        )
                    }
                    if (!action.targetPackage.isNullOrBlank() && pkg != action.targetPackage) {
                        return ActionExecutionResult.TargetNotFound(
                            "O app em primeiro plano mudou ($pkg). Releia a tela antes de clicar.",
                        )
                    }
                    if (ActionSafetyGate.isHardBlockedText(action.targetLabel)) {
                        return ActionExecutionResult.BlockedSensitive(
                            "Alvo sensível bloqueado por política de segurança.",
                        )
                    }

                    // 1) Tenta clique semântico oficial via árvore de Acessibilidade
                    val clickedLabel = tryClickMatchingNode(root, action, screenW, screenH)
                    if (clickedLabel != null) {
                        return ActionExecutionResult.Success(
                            "ACTION_CLICK",
                            "Clique semântico executado em «$clickedLabel».",
                        )
                    }

                    // 2) Fallback explícito por coordenada oficial (`dispatchGesture`)
                    val nx = action.normX
                    val ny = action.normY
                    if (allowGestureFallback && nx != null && ny != null) {
                        val tapX = (nx * screenW).coerceIn(12f, (screenW - 12).toFloat())
                        val tapY = (ny * screenH).coerceIn(12f, (screenH - 12).toFloat())
                        val dispatched = dispatchTapGesture(tapX, tapY)
                        if (dispatched) {
                            val pctX = (nx * 100).toInt()
                            val pctY = (ny * 100).toInt()
                            val label = action.targetLabel ?: "alvo"
                            return ActionExecutionResult.Success(
                                "dispatchGesture(tap)",
                                "Toque visual enviado em «$label» ($pctX%, $pctY%).",
                            )
                        }
                    }

                    ActionExecutionResult.TargetNotFound(
                        "Elemento «${action.targetLabel ?: "alvo"}» não localizado com segurança. Releia a tela.",
                    )
                } finally {
                    safeRecycle(root)
                }
            }
        }
    }

    private fun tryClickMatchingNode(
        root: AccessibilityNodeInfo,
        action: ProposedAgentAction,
        screenW: Int,
        screenH: Int,
    ): String? {
        val targetLabel = action.targetLabel?.trim()?.lowercase().orEmpty()
        val hasCoords = action.normX != null && action.normY != null
        val targetPxX = if (hasCoords) (action.normX!! * screenW).toInt() else -1
        val targetPxY = if (hasCoords) (action.normY!! * screenH).toInt() else -1

        val candidates = mutableListOf<Pair<AccessibilityNodeInfo, Int>>() // node to score
        val allocated = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 0)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < MAX_NODES) {
                val (node, depth) = queue.removeFirst()
                visited++
                if (depth > MAX_DEPTH) continue

                if (!node.isPassword && !node.isEditable && node.isEnabled && node.isVisibleToUser) {
                    val label = safeNodeLabel(node)
                    val labelLow = label?.lowercase().orEmpty()
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    var score = 0
                    if (targetLabel.isNotEmpty() && labelLow.isNotEmpty()) {
                        if (labelLow == targetLabel) score += 100
                        else if (labelLow.contains(targetLabel) || targetLabel.contains(labelLow)) score += 60
                    }
                    if (hasCoords && rect.contains(targetPxX, targetPxY)) {
                        score += 45
                    }
                    if (score > 0 && node.isClickable) score += 20
                    if (score >= 45) {
                        candidates.add(node to score)
                    }
                }
                for (i in 0 until node.childCount) {
                    if (visited + queue.size >= MAX_NODES) break
                    val child = node.getChild(i) ?: continue
                    allocated.add(child)
                    queue.addLast(child to (depth + 1))
                }
            }

            val best = candidates.maxByOrNull { it.second }?.first ?: return null
            val chosenLabel = safeNodeLabel(best) ?: action.targetLabel ?: "elemento"
            if (ActionSafetyGate.isHardBlockedText(chosenLabel)) return null
            if (best.isClickable && best.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return chosenLabel
            }
            // Sobe para o ancestral clicável mais próximo (padrão comum em Jetpack Compose)
            var parent = best.parent
            var hops = 0
            while (parent != null && hops < 4) {
                if (parent.isClickable && parent.isEnabled && !parent.isPassword) {
                    val ok = parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (parent !== root) safeRecycle(parent)
                    if (ok) return chosenLabel
                    return null
                }
                val next = parent.parent
                if (parent !== root) safeRecycle(parent)
                parent = next
                hops++
            }
            if (parent != null && parent !== root) safeRecycle(parent)
            return null
        } finally {
            allocated.forEach { if (it !== root) safeRecycle(it) }
        }
    }

    private fun performScrollOnFirstScrollable(root: AccessibilityNodeInfo, scrollAction: Int): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < MAX_NODES) {
                val node = queue.removeFirst()
                val isRoot = node === root
                visited++
                try {
                    if (node.isScrollable && node.isVisibleToUser && node.performAction(scrollAction)) {
                        return true
                    }
                    for (i in 0 until node.childCount) {
                        if (visited + queue.size >= MAX_NODES) break
                        val child = node.getChild(i) ?: continue
                        queue.addLast(child)
                    }
                } finally {
                    if (!isRoot) safeRecycle(node)
                }
            }
            return false
        } finally {
            while (queue.isNotEmpty()) {
                val node = queue.removeLast()
                if (node !== root) safeRecycle(node)
            }
        }
    }

    private fun dispatchTapGesture(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun dispatchSwipeGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long,
    ): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun collectGroundedElements(
        root: AccessibilityNodeInfo,
        out: MutableList<UiElementSnapshot>,
        screenW: Int,
        screenH: Int,
    ) {
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.addLast(root to 0)
        var visited = 0
        val seenKeys = mutableSetOf<String>()
        try {
            while (queue.isNotEmpty() && visited < MAX_NODES && out.size < MAX_OUTPUT_FIELDS) {
                val (node, depth) = queue.removeFirst()
                val isRoot = node === root
                visited++
                try {
                    if (depth > MAX_DEPTH || !node.isVisibleToUser) continue
                    val id = node.viewIdResourceName.orEmpty()
                    val label = safeNodeLabel(node)
                    val interactive = node.isClickable || node.isScrollable || node.isCheckable
                    if (!node.isPassword && !node.isEditable && (interactive || !label.isNullOrBlank())) {
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (rect.width() >= 12 && rect.height() >= 12 && !containsSensitiveMarker(id)) {
                            val displayLabel = when {
                                !label.isNullOrBlank() && !looksLikePersonalValue(label) -> label
                                node.isScrollable -> "Área rolável"
                                else -> null
                            }
                            if (displayLabel != null) {
                                val dedupeKey = "${displayLabel.lowercase()}|${rect.centerX() / 24}|${rect.centerY() / 24}"
                                if (seenKeys.add(dedupeKey)) {
                                    val wF = screenW.coerceAtLeast(1).toFloat()
                                    val hF = screenH.coerceAtLeast(1).toFloat()
                                    val bounds = NormalizedBounds(
                                        left = (rect.left / wF).coerceIn(0f, 1f),
                                        top = (rect.top / hF).coerceIn(0f, 1f),
                                        right = (rect.right / wF).coerceIn(0f, 1f),
                                        bottom = (rect.bottom / hF).coerceIn(0f, 1f),
                                        leftPx = rect.left,
                                        topPx = rect.top,
                                        rightPx = rect.right,
                                        bottomPx = rect.bottom,
                                    )
                                    val sensitive = containsSensitiveMarker(displayLabel) ||
                                        ActionSafetyGate.isHardBlockedText(displayLabel)
                                    out.add(
                                        UiElementSnapshot(
                                            id = "el_${out.size + 1}",
                                            label = displayLabel.take(MAX_LABEL_LENGTH),
                                            role = classifyRole(node),
                                            bounds = bounds,
                                            clickable = node.isClickable,
                                            scrollable = node.isScrollable,
                                            checkable = node.isCheckable,
                                            checked = node.isChecked,
                                            enabled = node.isEnabled,
                                            viewIdHint = id.substringAfterLast('/').takeIf { it.isNotBlank() },
                                            isSensitiveBlocked = sensitive,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    for (index in 0 until node.childCount) {
                        if (visited + queue.size >= MAX_NODES) break
                        val child = node.getChild(index) ?: continue
                        queue.addLast(child to (depth + 1))
                    }
                } finally {
                    if (!isRoot) safeRecycle(node)
                }
            }
        } finally {
            while (queue.isNotEmpty()) {
                val (node, _) = queue.removeLast()
                if (node !== root) safeRecycle(node)
            }
        }
    }

    private fun safeNodeLabel(node: AccessibilityNodeInfo): String? =
        sequenceOf(node.contentDescription?.toString(), node.text?.toString())
            .filterNotNull()
            .map(String::trim)
            .firstOrNull(String::isNotEmpty)

    private fun classifyRole(node: AccessibilityNodeInfo): String {
        val cls = node.className?.toString().orEmpty().lowercase(Locale.ROOT)
        return when {
            node.isCheckable || cls.contains("switch") || cls.contains("checkbox") -> "Switch"
            cls.contains("tab") -> "Aba"
            cls.contains("button") -> "Botão"
            cls.contains("edittext") -> "Campo"
            cls.contains("recyclerview") || cls.contains("scrollview") || cls.contains("listview") -> "Lista"
            cls.contains("imageview") || cls.contains("image") -> "Ícone"
            node.isClickable -> "Clicável"
            else -> "Texto"
        }
    }

    private fun readScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(320) to bounds.height().coerceAtLeast(480)
        } else {
            val dm: DisplayMetrics = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(480)
        }
    }

    private fun safeRecycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            node.recycle()
        }
    }

    private fun containsSensitiveSurface(root: AccessibilityNodeInfo): Boolean {
        val pending = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        pending.addLast(root to 0)
        var visited = 0
        try {
            while (pending.isNotEmpty() && visited < MAX_NODES) {
                val (node, depth) = pending.removeFirst()
                val isRoot = node === root
                visited++
                try {
                    if (depth > MAX_DEPTH) return true
                    if (node.isPassword || isSensitiveInputType(readInputType(node))) return true

                    val viewId = node.viewIdResourceName.orEmpty()
                    val hint = node.hintText?.toString().orEmpty()
                    val desc = node.contentDescription?.toString().orEmpty()
                    val text = node.text?.toString().orEmpty()

                    if (node.isEditable) {
                        val editableSignals = sequenceOf(viewId, hint, desc, text)
                        if (editableSignals.any(::containsStrictSecretMarker)) return true
                    } else {
                        if (viewId.isNotBlank() && containsSensitiveMarker(viewId)) return true
                        val shortDesc = desc.trim()
                        if (shortDesc.length in 1..40 && containsStrictSecretMarker(shortDesc)) return true
                        val shortText = text.trim()
                        if (shortText.length in 1..40 && containsStrictSecretMarker(shortText)) return true
                    }

                    for (index in 0 until node.childCount) {
                        if (visited + pending.size >= MAX_NODES) return true
                        val child = node.getChild(index) ?: continue
                        pending.addLast(child to (depth + 1))
                    }
                } finally {
                    if (!isRoot) safeRecycle(node)
                }
            }
            return pending.isNotEmpty()
        } catch (_: RuntimeException) {
            return true
        } finally {
            while (pending.isNotEmpty()) {
                val (node, _) = pending.removeLast()
                if (node !== root) safeRecycle(node)
            }
        }
    }

    private fun readInputType(node: AccessibilityNodeInfo): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) node.inputType else 0

    private fun isSensitiveInputType(inputType: Int): Boolean {
        if (inputType == 0) return false
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return (inputClass == InputType.TYPE_CLASS_TEXT && variation in TEXT_SECRET_VARIATIONS) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
    }

    private fun containsSensitiveMarker(value: String): Boolean {
        val normalized = value.lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return SENSITIVE_MARKERS.any(normalized::contains)
    }

    private fun containsStrictSecretMarker(value: String): Boolean {
        val normalized = value.lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return STRICT_SECRET_MARKERS.any(normalized::contains)
    }

    private fun looksLikePersonalValue(value: String): Boolean =
        EMAIL_PATTERN.containsMatchIn(value) ||
            LONG_NUMBER_PATTERN.containsMatchIn(value) ||
            PHONE_PATTERN.containsMatchIn(value)

    private fun suspendObservation(reason: String) {
        AgentObservationSession.end()
        sendBroadcast(
            Intent(ACTION_OBSERVATION_SUSPENDED)
                .setPackage(packageName)
                .putExtra(EXTRA_SUSPENSION_REASON, reason),
        )
        stopOverlay()
    }

    private fun stopOverlay() {
        stopService(Intent(this, OverlayService::class.java))
    }

    companion object {
        const val ACTION_OBSERVATION_SUSPENDED = "br.com.cue.agentico.OBSERVATION_SUSPENDED"
        const val EXTRA_SUSPENSION_REASON = "reason_code"

        private const val MAX_DEPTH = 24
        private const val MAX_NODES = 256
        private const val MAX_OUTPUT_FIELDS = 60
        private const val MAX_LABEL_LENGTH = 120
        private const val MIN_CONTENT_SCAN_INTERVAL_MS = 300L

        private val OBSERVATION_EVENTS = setOf(
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
        )
        private val TEXT_SECRET_VARIATIONS = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        )
        private val EMAIL_PATTERN = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
        private val LONG_NUMBER_PATTERN = Regex("(?<!\\d)(?:\\d[ -]?){7,}(?!\\d)")
        private val PHONE_PATTERN = Regex("(?:\\+?\\d[\\d ().-]{7,}\\d)")
        private val STRICT_SECRET_MARKERS = listOf(
            "password", "passcode", "one time", "otp", "2fa", "verification code",
            "security code", "recovery code", "api key", "access token", "secret key",
            "credit card", "debit card", "card number", "cvv", "cvc",
            "senha", "senhas", "codigo de acesso", "código de acesso",
            "codigo de verificacao", "código de verificação",
            "cartão", "cartao", "pix", "cpf", "cnpj", "chave de acesso",
        )
        private val SENSITIVE_MARKERS = listOf(
            "password", "passcode", "one time", "otp", "2fa", "verification code",
            "security code", "recovery code", "api key", "access token", "secret key",
            "credit card", "debit card", "card number", "cvv", "cvc", "checkout",
            "payment", "bank", "transfer", "account number", "balance", "login",
            "sign in", "sign-in", "senha", "senhas", "código de acesso", "codigo de acesso",
            "código de verificação", "codigo de verificacao", "autenticação", "autenticacao",
            "segurança", "seguranca", "cartão", "cartao", "pagamento", "pagamentos",
            "banco", "transferência", "transferencia", "saldo", "conta bancária",
            "conta bancaria", "pix", "token", "chave de acesso", "cpf", "cnpj",
            "passaporte", "documento", "entrar na conta", "faça login", "faca login",
        )
    }
}
