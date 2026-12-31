package br.com.cue.agentico.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.ActionRiskLevel
import br.com.cue.agentico.core.AgentActionType
import br.com.cue.agentico.core.AgenticExecutionRecord
import br.com.cue.agentico.core.GroundedScreenSnapshot
import br.com.cue.agentico.core.ProposedAgentAction
import br.com.cue.agentico.core.UiElementSnapshot
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.WarningAmber
import kotlin.math.roundToInt

/**
 * Mira pulsante carmesim desenhada sobre a prévia da tela indicando o ponto exato
 * onde a IA propõe clicar ou tocar.
 */
@Composable
fun TargetReticleOverlay(
    normX: Float,
    normY: Float,
    label: String?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val pulse = if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "reticle_pulse")
        transition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "reticle_scale",
        ).value
    } else {
        1.0f
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * normX.coerceIn(0.03f, 0.97f)
            val cy = size.height * normY.coerceIn(0.05f, 0.95f)
            drawCircle(
                color = CrimsonBright.copy(alpha = 0.30f),
                radius = 22f * pulse,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = CrimsonBright,
                radius = 12f,
                center = Offset(cx, cy),
                style = Stroke(width = 3f),
            )
            drawCircle(
                color = LuminousWhite,
                radius = 3.5f,
                center = Offset(cx, cy),
            )
            drawLine(CrimsonBright, Offset(cx - 20f, cy), Offset(cx - 8f, cy), strokeWidth = 2f)
            drawLine(CrimsonBright, Offset(cx + 8f, cy), Offset(cx + 20f, cy), strokeWidth = 2f)
            drawLine(CrimsonBright, Offset(cx, cy - 20f), Offset(cx, cy - 8f), strokeWidth = 2f)
            drawLine(CrimsonBright, Offset(cx, cy + 8f), Offset(cx, cy + 20f), strokeWidth = 2f)
        }
        if (!label.isNullOrBlank()) {
            Surface(
                color = Color(0xDD320610),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = "Alvo: ${label.take(22)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LuminousWhite,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/**
 * Painel agêntico de fusão (Acessibilidade + Visão), meta da tarefa, aprovação explícita de ações
 * e trilha transparente de verificação pós-passo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgenticActionSection(
    goalText: String,
    accessibilityConnected: Boolean,
    fuseAccessibilityTree: Boolean,
    autoVerifyAfterAction: Boolean,
    groundedSnapshot: GroundedScreenSnapshot?,
    pendingAction: ProposedAgentAction?,
    actionHistory: List<AgenticExecutionRecord>,
    sensitiveScreen: Boolean,
    reduceMotion: Boolean,
    onGoalChange: (String) -> Unit,
    onToggleFuseTree: (Boolean) -> Unit,
    onToggleAutoVerify: (Boolean) -> Unit,
    onRefreshElements: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onApproveExecute: () -> Unit,
    onDismissAction: () -> Unit,
    onQuickSelectElement: (UiElementSnapshot) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Meta agêntica
        OutlinedTextField(
            value = goalText,
            onValueChange = onGoalChange,
            label = { Text("Meta agêntica (opcional)") },
            placeholder = { Text("Ex.: Abrir configurações de Wi-Fi") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("agentic_goal_input"),
        )

        // Barra de status da Acessibilidade + Mapeamento
        InsetWell3d(
            borderColor = if (accessibilityConnected) CrimsonBright.copy(alpha = 0.55f) else WarningAmber.copy(alpha = 0.5f),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (accessibilityConnected) CrimsonBright else WarningAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (accessibilityConnected) "Motor de clique ativo" else "Acessibilidade desconectada",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = LuminousWhite,
                            )
                            Text(
                                text = when {
                                    groundedSnapshot?.sensitiveBlocked == true ->
                                        groundedSnapshot.suspensionReason ?: "Bloqueado em tela sensível"
                                    groundedSnapshot != null ->
                                        "${groundedSnapshot.clickableCount} clicáveis · ${groundedSnapshot.elements.size} mapeados"
                                    accessibilityConnected -> "Toque em Mapear para ler a árvore UI segura"
                                    else -> "Necessária para cliques reais (ACTION_CLICK) e fusão UI"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (groundedSnapshot?.sensitiveBlocked == true) WarningAmber else MutedSteel,
                            )
                        }
                    }
                    ActionButton3dCompact(
                        label = if (accessibilityConnected) "Mapear" else "Ativar",
                        icon = if (accessibilityConnected) Icons.Rounded.Radar else Icons.Rounded.AccessibilityNew,
                        tint = if (accessibilityConnected) CrimsonBright else WarningAmber,
                        reduceMotion = reduceMotion,
                        onClick = {
                            if (accessibilityConnected) onRefreshElements() else onOpenAccessibilitySettings()
                        },
                        modifier = Modifier.width(114.dp),
                        testTag = "agentic_map_or_enable_button",
                    )
                }

                // Toggles de fusão e pós-verificação
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Fundir árvore UI + imagem (precisão)",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceSilver,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = fuseAccessibilityTree, onCheckedChange = onToggleFuseTree)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Verificar tela após executar ação",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceSilver,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = autoVerifyAfterAction, onCheckedChange = onToggleAutoVerify)
                }
            }
        }

        // Cartão de aprovação explícita da ação proposta pela IA
        pendingAction?.let { action ->
            val border = when (action.riskLevel) {
                ActionRiskLevel.BLOCKED_SENSITIVE -> DestructiveEdge
                ActionRiskLevel.REQUIRES_CONFIRMATION -> WarningAmber
                ActionRiskLevel.LOW -> CrimsonBright
            }
            Surface(
                color = Color(0xFF2B0610),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.4.dp, border.copy(alpha = 0.85f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("agentic_pending_action_card"),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = actionIcon(action.type),
                                contentDescription = null,
                                tint = border,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = buildString {
                                        append(action.type.labelPt)
                                        if (!action.targetLabel.isNullOrBlank()) append(": «${action.targetLabel}»")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LuminousWhite,
                                )
                                Text(
                                    text = buildString {
                                        append(
                                            when {
                                                action.type.isSystemIntentAction -> "Intent oficial Android"
                                                action.groundedInTree -> "Aterrado na árvore (${action.targetElementId})"
                                                else -> "Coordenada visual"
                                            },
                                        )
                                        append(" · ${(action.confidence * 100).roundToInt()}%")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IceSilver,
                                )
                            }
                        }
                        StatusPill(
                            text = action.riskLevel.labelPt,
                            dotColor = border,
                            animated = !reduceMotion && action.riskLevel != ActionRiskLevel.BLOCKED_SENSITIVE,
                        )
                    }

                    Text(
                        text = "Motivo: ${action.rationalePt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LuminousWhite,
                    )
                    Text(
                        text = "Esperado: ${action.expectedOutcomePt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )

                    action.riskReasonPt?.let { warn ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF3E1207), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                            Text(warn, style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReliefButton3d(
                            label = if (action.riskLevel == ActionRiskLevel.BLOCKED_SENSITIVE) "Bloqueado" else "Aprovar e Executar",
                            icon = if (action.riskLevel == ActionRiskLevel.BLOCKED_SENSITIVE) Icons.Rounded.ErrorOutline else Icons.Rounded.TouchApp,
                            kind = if (action.riskLevel == ActionRiskLevel.REQUIRES_CONFIRMATION) ButtonKind.ROUTINE else ButtonKind.CONFIRM,
                            onClick = onApproveExecute,
                            enabled = !sensitiveScreen &&
                                action.riskLevel != ActionRiskLevel.BLOCKED_SENSITIVE &&
                                (accessibilityConnected || action.type.isSystemIntentAction || action.type == AgentActionType.DONE || action.type == AgentActionType.WAIT),
                            reduceMotion = reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "agentic_approve_execute_button",
                        )
                        ActionButton3dCompact(
                            label = "Recusar",
                            icon = Icons.Rounded.Close,
                            tint = DestructiveEdge,
                            reduceMotion = reduceMotion,
                            onClick = onDismissAction,
                            modifier = Modifier.width(108.dp),
                            testTag = "agentic_dismiss_action_button",
                        )
                    }
                }
            }
        }

        // Elementos clicáveis mapeados (atalho seguro para testar clique aterrado)
        val clickableItems = groundedSnapshot
            ?.takeIf { !it.sensitiveBlocked }
            ?.elements
            ?.filter { it.clickable && !it.isSensitiveBlocked }
            ?.take(8)
            .orEmpty()
        if (clickableItems.isNotEmpty()) {
            Text(
                text = "Elementos clicáveis mapeados (toque para preparar clique):",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                clickableItems.forEach { el ->
                    Surface(
                        color = Color(0xFF26070F),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onQuickSelectElement(el) },
                    ) {
                        Text(
                            text = "${el.id}: ${el.label.take(20)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IceSilver,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Trilha transparente dos últimos passos executados
        if (actionHistory.isNotEmpty()) {
            InsetWell3d(borderColor = CrimsonPrimary.copy(alpha = 0.35f)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "TRILHA DE EXECUÇÃO (${actionHistory.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonBright,
                    )
                    actionHistory.take(4).forEach { rec ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = when {
                                    rec.verifiedPostStep == true -> Icons.Rounded.Verified
                                    rec.succeeded -> Icons.Rounded.CheckCircle
                                    else -> Icons.Rounded.ErrorOutline
                                },
                                contentDescription = null,
                                tint = when {
                                    rec.verifiedPostStep == true -> CrimsonBright
                                    rec.succeeded -> IceSilver
                                    else -> WarningAmber
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "#${rec.stepNumber} ${rec.actionLabel}${rec.targetLabel?.let { " «${it.take(16)}»" }.orEmpty()} · ${rec.method}" +
                                    when (rec.verifiedPostStep) {
                                        true -> " · verificada"
                                        false -> " · sem mudança"
                                        null -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rec.succeeded) LuminousWhite else WarningAmber,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun actionIcon(type: AgentActionType) = when (type) {
    AgentActionType.CLICK_ELEMENT -> Icons.Rounded.TouchApp
    AgentActionType.SCROLL_FORWARD -> Icons.Rounded.SwipeDown
    AgentActionType.SCROLL_BACKWARD -> Icons.Rounded.SwipeUp
    AgentActionType.NAVIGATE_BACK -> Icons.AutoMirrored.Rounded.ArrowBack
    AgentActionType.OPEN_HOME -> Icons.Rounded.Home
    AgentActionType.OPEN_WIFI_SETTINGS -> Icons.Rounded.Wifi
    AgentActionType.OPEN_BLUETOOTH_SETTINGS -> Icons.Rounded.Bluetooth
    AgentActionType.OPEN_SETTINGS -> Icons.Rounded.Settings
    AgentActionType.OPEN_APP -> Icons.AutoMirrored.Rounded.OpenInNew
    AgentActionType.WAIT -> Icons.Rounded.Radar
    AgentActionType.DONE -> Icons.Rounded.CheckCircle
}
