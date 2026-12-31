package br.com.cue.agentico

import br.com.cue.agentico.core.OverlayEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.ArrayDeque

/**
 * Fila limitada com allowlist estrita para ligar controles e prompts do
 * OverlayService diretamente ao estado Compose sem perdas em background.
 */
enum class AndroidControlCommand(val wireId: String) {
    PAUSE("task.pause"),
    STOP_CURRENT_STEP("task.stop_tap"),
    CANCEL_TASK("task.cancel");

    fun overlayEvent(): OverlayEvent = when (this) {
        PAUSE, STOP_CURRENT_STEP -> OverlayEvent.PAUSE
        CANCEL_TASK -> OverlayEvent.CANCEL
    }

    companion object {
        fun fromWire(action: String): AndroidControlCommand? =
            entries.firstOrNull { it.wireId == action }
    }
}

object AgentControlBridge {
    const val MAX_PENDING_CONTROLS: Int = 32
    const val MAX_PENDING_PROMPTS: Int = 16

    private val lock = Any()
    private val pendingQueue = ArrayDeque<AndroidControlCommand>(MAX_PENDING_CONTROLS)
    private val pendingPrompts = ArrayDeque<String>(MAX_PENDING_PROMPTS)

    private val _events = MutableSharedFlow<AndroidControlCommand>(extraBufferCapacity = MAX_PENDING_CONTROLS)
    val events: SharedFlow<AndroidControlCommand> = _events.asSharedFlow()

    private val _overlayPrompts = MutableSharedFlow<String>(extraBufferCapacity = MAX_PENDING_PROMPTS)
    val overlayPrompts: SharedFlow<String> = _overlayPrompts.asSharedFlow()

    fun submitOverlayPrompt(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val accepted = synchronized(lock) {
            if (pendingPrompts.size >= MAX_PENDING_PROMPTS) {
                false
            } else {
                pendingPrompts.addLast(clean)
                true
            }
        }
        if (accepted) {
            _overlayPrompts.tryEmit(clean)
        }
        return accepted
    }

    fun drainPendingPrompts(): List<String> = synchronized(lock) {
        val items = mutableListOf<String>()
        while (pendingPrompts.isNotEmpty()) {
            items += pendingPrompts.removeFirst()
        }
        items
    }

    fun dispatch(action: String): Boolean {
        val command = AndroidControlCommand.fromWire(action) ?: return false
        val accepted = synchronized(lock) {
            if (pendingQueue.size >= MAX_PENDING_CONTROLS) {
                false
            } else {
                pendingQueue.addLast(command)
                true
            }
        }
        if (accepted) {
            _events.tryEmit(command)
        }
        return accepted
    }

    fun drainPending(): List<AndroidControlCommand> = synchronized(lock) {
        val items = mutableListOf<AndroidControlCommand>()
        while (pendingQueue.isNotEmpty()) {
            items += pendingQueue.removeFirst()
        }
        items
    }
}
