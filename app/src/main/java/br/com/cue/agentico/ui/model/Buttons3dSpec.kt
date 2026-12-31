package br.com.cue.agentico.ui.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterFrames
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.graphics.vector.ImageVector
import br.com.cue.agentico.core.SpecConstants

/**
 * Port de `crates/agent-3d/src/buttons3d.rs` e `icons3d.rs`.
 * Todos os 20 botões das Zonas 1 e 2 + os 40 ícones das Skills.
 */
enum class ButtonKind {
    ROUTINE,
    DESTRUCTIVE,
    CONFIRM,
}

enum class ButtonVisualState {
    IDLE,
    PRESSED,
    DISABLED,
    AWAITING_CONFIRMATION,
}

data class Button3dSpec(
    val id: String,
    val labelPt: String,
    val kind: ButtonKind,
    val targetDp: Int,
    val iconId: String,
)

object Buttons3dCatalog {
    fun reliefDepth(state: ButtonVisualState, reduceMotion: Boolean): Float = when (state) {
        ButtonVisualState.IDLE -> 0.35f
        ButtonVisualState.PRESSED -> 0.12f
        ButtonVisualState.DISABLED -> 0.08f
        ButtonVisualState.AWAITING_CONFIRMATION -> if (reduceMotion) 0.35f else 0.45f
    }

    private fun spec(id: String, labelPt: String, kind: ButtonKind, iconId: String): Button3dSpec {
        val targetDp = when (kind) {
            ButtonKind.ROUTINE, ButtonKind.CONFIRM -> SpecConstants.CONTROL_PREFERRED_DP
            ButtonKind.DESTRUCTIVE -> SpecConstants.CONTROL_MIN_DP
        }
        return Button3dSpec(id = id, labelPt = labelPt, kind = kind, targetDp = targetDp, iconId = iconId)
    }

    fun zone1Buttons(): List<Button3dSpec> = listOf(
        spec("task.start", "Iniciar", ButtonKind.ROUTINE, "play"),
        spec("task.pause", "Pausar", ButtonKind.ROUTINE, "pause"),
        spec("task.resume", "Retomar", ButtonKind.ROUTINE, "resume"),
        spec("task.stop_tap", "Parar", ButtonKind.ROUTINE, "stop"),
        spec("task.cancel", "Cancelar", ButtonKind.DESTRUCTIVE, "cancel"),
        spec("task.confirm_action", "Confirmar ação", ButtonKind.CONFIRM, "confirm"),
        spec("task.reject_action", "Recusar ação", ButtonKind.ROUTINE, "reject"),
        spec("task.continue_batch", "Próximo lote", ButtonKind.ROUTINE, "next_batch"),
    )

    fun zone2Buttons(): List<Button3dSpec> = listOf(
        spec("settings.effort", "Esforço", ButtonKind.ROUTINE, "effort"),
        spec("settings.timing", "Timing", ButtonKind.ROUTINE, "timing"),
        spec("settings.batch", "Ações por tarefa", ButtonKind.ROUTINE, "batch"),
        spec("settings.approval", "Aprovação", ButtonKind.ROUTINE, "approval"),
        spec("settings.approval_scopes", "Escopos aprovados", ButtonKind.ROUTINE, "scopes"),
        spec("settings.approval_revoke_one", "Revogar escopo", ButtonKind.DESTRUCTIVE, "revoke_one"),
        spec("settings.approval_revoke_all", "Revogar tudo", ButtonKind.DESTRUCTIVE, "revoke_all"),
        spec("settings.gesture", "Gesto de interrupção", ButtonKind.ROUTINE, "gesture"),
        spec("settings.operational_limit", "Limite operacional", ButtonKind.ROUTINE, "limit"),
        spec("settings.provider", "Provedor e chave", ButtonKind.ROUTINE, "provider"),
        spec("settings.skills", "Skills", ButtonKind.ROUTINE, "skills"),
        spec("settings.permissions", "Permissões", ButtonKind.ROUTINE, "permissions"),
    )

    fun iconFor(iconId: String): ImageVector = when (iconId) {
        "play" -> Icons.Rounded.PlayArrow
        "pause" -> Icons.Rounded.Pause
        "resume" -> Icons.AutoMirrored.Rounded.ArrowForward
        "stop" -> Icons.Rounded.Stop
        "cancel" -> Icons.Rounded.Cancel
        "confirm" -> Icons.Rounded.CheckCircle
        "reject" -> Icons.Rounded.Close
        "next_batch" -> Icons.Rounded.SkipNext
        "effort" -> Icons.Rounded.Psychology
        "timing" -> Icons.Rounded.Schedule
        "batch" -> Icons.Rounded.Layers
        "approval" -> Icons.Rounded.Shield
        "scopes" -> Icons.Rounded.AddTask
        "revoke_one" -> Icons.Rounded.RemoveCircleOutline
        "revoke_all" -> Icons.Rounded.DeleteForever
        "gesture" -> Icons.Rounded.Gesture
        "limit" -> Icons.Rounded.Speed
        "provider" -> Icons.Rounded.Cloud
        "skills" -> Icons.Rounded.Extension
        "permissions" -> Icons.Rounded.Lock
        "plan-and-verify" -> Icons.Rounded.AccountTree
        "screen-observer" -> Icons.Rounded.Visibility
        "ui-automator" -> Icons.Rounded.TouchApp
        "app-launcher" -> Icons.Rounded.RocketLaunch
        "text-input" -> Icons.Rounded.Keyboard
        "scroll-and-navigate" -> Icons.Rounded.SwapVert
        "command-runner" -> Icons.Rounded.Terminal
        "context-manager" -> Icons.Rounded.Layers
        "memory-manager" -> Icons.Rounded.Memory
        "provider-router" -> Icons.Rounded.Router
        "reasoning-controller" -> Icons.Rounded.Psychology
        "timing-controller" -> Icons.Rounded.Bolt
        "overlay-agent" -> Icons.Rounded.FilterFrames
        "device-diagnostics" -> Icons.Rounded.MonitorHeart
        "autonomous-workflow" -> Icons.Rounded.AutoMode
        "multi-agent-delegator" -> Icons.Rounded.Hub
        "research-synthesizer" -> Icons.Rounded.ManageSearch
        "api-connector" -> Icons.Rounded.Cloud
        "task-scheduler" -> Icons.Rounded.CalendarMonth
        "playwright-runner" -> Icons.Rounded.Language
        "browser-inspector" -> Icons.Rounded.Web
        "web-form-verifier" -> Icons.Rounded.FactCheck
        "rea-static-analysis" -> Icons.Rounded.Code
        "binary-metadata-triage" -> Icons.Rounded.Biotech
        "cyber-posture-audit" -> Icons.Rounded.Security
        "osint-public-intel" -> Icons.Rounded.TravelExplore
        "threat-intel-correlator" -> Icons.Rounded.Radar
        "blue-team-siem" -> Icons.Rounded.LocalPolice
        "incident-response" -> Icons.Rounded.Checklist
        "hardening-advisor" -> Icons.Rounded.GppGood
        "red-team-tabletop" -> Icons.Rounded.BugReport
        "supply-chain-guard" -> Icons.Rounded.VerifiedUser
        "vision-image-analyzer" -> Icons.Rounded.ImageSearch
        "realtime-camera-reader" -> Icons.Rounded.Videocam
        "realtime-ocr-extractor" -> Icons.Rounded.DocumentScanner
        "ui-screenshot-auditor" -> Icons.Rounded.Screenshot
        "chart-diagram-reader" -> Icons.Rounded.BarChart
        "document-visual-summary" -> Icons.Rounded.Description
        "screen-share-reader" -> Icons.Rounded.ScreenShare
        "agentic-screen-copilot" -> Icons.Rounded.SmartToy
        else -> Icons.Rounded.Inventory2
    }
}
