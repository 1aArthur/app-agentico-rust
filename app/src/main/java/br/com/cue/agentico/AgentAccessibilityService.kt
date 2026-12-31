package br.com.cue.agentico

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
 * Acessibilidade separada, revogável e sem captura contínua. Só examina a
 * árvore da janela-alvo durante escopo aprovado, sem guardar valores de eventos.
 */
class AgentAccessibilityService : AccessibilityService() {
    private var lastContentScanAtMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                root.recycle()
            }
        }
    }

    override fun onInterrupt() {
        AgentObservationSession.end()
        stopOverlay()
    }

    fun readScreenStateMaskingSensitive(): Map<String, String> {
        val (state, scope) = AgentObservationSession.inspect()
        if (state == AgentObservationSession.State.EXPIRED) {
            suspendObservation("scope_expired")
            return emptyMap()
        }
        if (state != AgentObservationSession.State.ACTIVE || scope == null) return emptyMap()

        val root = rootInActiveWindow ?: run {
            suspendObservation("active_window_unavailable")
            return emptyMap()
        }
        return try {
            if (root.packageName?.toString() != scope.targetPackage) {
                suspendObservation("active_window_scope_changed")
                emptyMap()
            } else if (containsSensitiveSurface(root)) {
                suspendObservation("sensitive_surface_detected")
                emptyMap()
            } else {
                val out = linkedMapOf<String, String>()
                collectSafeLabels(root, out, depth = 0, visited = intArrayOf(0))
                out
            }
        } catch (_: RuntimeException) {
            suspendObservation("accessibility_tree_unavailable")
            emptyMap()
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                root.recycle()
            }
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
                    if (node.isPassword || isSensitiveInputType(readInputType(node)) || node.isEditable) return true

                    val structuralHints = sequenceOf(
                        node.viewIdResourceName,
                        node.className?.toString(),
                        node.hintText?.toString(),
                        node.contentDescription?.toString(),
                        node.text?.toString(),
                    )
                    if (structuralHints.filterNotNull().any(::containsSensitiveMarker)) return true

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

    private fun collectSafeLabels(
        node: AccessibilityNodeInfo,
        out: MutableMap<String, String>,
        depth: Int,
        visited: IntArray,
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_OUTPUT_FIELDS || visited[0] >= MAX_NODES) return
        visited[0]++
        val id = node.viewIdResourceName.orEmpty()
        if (node.isPassword || node.isEditable || containsSensitiveMarker(id)) return

        val label = sequenceOf(node.contentDescription?.toString(), node.text?.toString())
            .filterNotNull()
            .map(String::trim)
            .firstOrNull(String::isNotEmpty)
        if (!label.isNullOrEmpty() && !containsSensitiveMarker(label) && !looksLikePersonalValue(label)) {
            out["node_${out.size}"] = label.take(MAX_LABEL_LENGTH)
        }

        for (index in 0 until node.childCount) {
            if (out.size >= MAX_OUTPUT_FIELDS) break
            val child = node.getChild(index) ?: continue
            try {
                collectSafeLabels(child, out, depth + 1, visited)
            } finally {
                safeRecycle(child)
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
        private const val MAX_OUTPUT_FIELDS = 80
        private const val MAX_LABEL_LENGTH = 160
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
