package br.com.cue.agentico.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.Decision
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.SkillCategory
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.ui.components.ActionButton3dCompact
import br.com.cue.agentico.ui.components.HeroStage3d
import br.com.cue.agentico.ui.components.InsetWell3d
import br.com.cue.agentico.ui.components.MetricCell
import br.com.cue.agentico.ui.components.ReadinessMeter3d
import br.com.cue.agentico.ui.components.ReliefButton3d
import br.com.cue.agentico.ui.components.SculptedPanel
import br.com.cue.agentico.ui.components.SectionHeader
import br.com.cue.agentico.ui.components.StaggeredEntrance
import java.util.Locale
import br.com.cue.agentico.ui.model.AgentUiState
import br.com.cue.agentico.ui.model.AgentViewModel
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.model.Buttons3dCatalog
import br.com.cue.agentico.ui.theme.AccentCyan
import br.com.cue.agentico.ui.theme.ConfirmEmerald
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.DestructiveCrimson
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.DestructiveSurface
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.PanelEdgeLight
import br.com.cue.agentico.ui.theme.WarningAmber
import br.com.cue.agentico.ui.theme.WarningSurface

@Composable
fun ExecutionZoneScreen(
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
    onOpenSkillCategory: (SkillCategory?) -> Unit = {},
) {
    val visual = OverlayMachine.visualFor(
        state = state.overlayState,
        reduceMotion = state.reduceMotion,
        configuredBorderDp = state.assistantConfig.borderWidthDp,
    )
    val stateDotColor = when {
        state.sensitiveScreen -> WarningAmber
        state.overlayState == OverlayState.EXECUTING -> AccentCyan
        state.overlayState == OverlayState.AWAITING_CONFIRMATION -> WarningAmber
        state.overlayState == OverlayState.REEVALUATION -> WarningAmber
        state.overlayState == OverlayState.CANCELLED -> DestructiveCrimson
        state.overlayState == OverlayState.DONE -> ConfirmEmerald
        state.overlayState == OverlayState.PAUSED -> MutedSteel
        else -> CrimsonBright
    }
    val statusText = if (state.sensitiveScreen) "Suspenso" else when (state.overlayState) {
        OverlayState.ANALYZING -> "Analisando"
        OverlayState.EXECUTING -> "Executando"
        OverlayState.AWAITING_CONFIRMATION -> "Confirmar"
        OverlayState.PAUSED -> "Pausado"
        OverlayState.CANCELLED -> "Cancelado"
        OverlayState.DONE -> "Concluído"
        OverlayState.REEVALUATION -> "Reavaliando"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Palco Hero 3D cinematográfico com cursor flutuante, brasas e varredura carmesim
        item {
            StaggeredEntrance(index = 0, reduceMotion = state.reduceMotion) {
                HeroStage3d(
                    visualState = state.assistantConfig.visualState,
                    reduceMotion = state.reduceMotion,
                    title = "AnyClick Agent",
                    subtitle = "Zona 1 · Borda ${visual.borderDp}dp${if (visual.doubleBorder) " (dupla)" else ""} · Faixa ${visual.touchStripDp}dp · ${String.format(Locale.forLanguageTag("pt-BR"), "%.1f", visual.brightnessScale)}×",
                    statusText = statusText,
                    statusDotColor = stateDotColor,
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = state.accessibleStatusLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = LuminousWhite,
                    )
                    state.statusBanner?.let { banner ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceSilver,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricCell(
                            label = "Lote atual",
                            value = "${state.batchTracker.verifiedInCurrentBatch}/${state.batchTracker.window.displayValue()}",
                            accent = AccentCyan,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Verificadas",
                            value = "${state.batchTracker.verifiedTotal}",
                            accent = ConfirmEmerald,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Requisições",
                            value = "${state.batchTracker.requestsUsed}",
                            accent = LuminousWhite,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricCell(
                            label = "Esforço",
                            value = state.reasoning.labelPt,
                            accent = LuminousWhite,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Timing",
                            value = state.timing.labelPt,
                            accent = if (state.timing == TimingMode.FAST) WarningAmber else AccentCyan,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Aprovação",
                            value = state.approval.labelPt,
                            accent = IceSilver,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val enabledSkills = state.skills.count { it.enabled }
                    val readyChecks = listOf(
                        state.permissions.overlayGranted,
                        state.permissions.accessibilityEnabled,
                        state.hasApiKey,
                        enabledSkills > 0,
                    )
                    val readyCount = readyChecks.count { it }
                    val missingParts = buildList {
                        if (!state.permissions.overlayGranted) add("overlay")
                        if (!state.permissions.accessibilityEnabled) add("acessibilidade")
                        if (!state.hasApiKey) add("chave API")
                        if (enabledSkills == 0) add("skills")
                    }
                    ReadinessMeter3d(
                        label = "Prontidão do sistema ($readyCount/4)",
                        progress = readyCount / 4f,
                        detail = if (missingParts.isEmpty()) {
                            "Operacional · $enabledSkills/${state.skills.size} skills ativas"
                        } else {
                            "Pendente: ${missingParts.joinToString(", ")}"
                        },
                        reduceMotion = state.reduceMotion,
                    )
                }
            }
        }

        // Banner de suspensão fail-closed em tela sensível
        item {
            AnimatedVisibility(
                visible = state.sensitiveScreen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = WarningSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, WarningAmber),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Alerta de tela sensível",
                            tint = WarningAmber,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suspensão fail-closed ativa",
                                style = MaterialTheme.typography.titleSmall,
                                color = WarningAmber,
                            )
                            Text(
                                text = "Sinais: ${state.sensitiveSignals.joinToString { it.labelPt }}. Overlay e leitura bloqueados.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LuminousWhite,
                            )
                        }
                    }
                }
            }
        }

        // Banner de prévia de 10s do modo Fast
        item {
            AnimatedVisibility(
                visible = state.fastPreviewRemainingSec != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = WarningSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.85f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Prévia Fast: ${state.fastPreviewRemainingSec ?: 0}s · protegidos intactos",
                                style = MaterialTheme.typography.labelLarge,
                                color = LuminousWhite,
                            )
                        }
                        ActionButton3dCompact(
                            label = "Voltar",
                            onClick = { viewModel.revertFastPreview() },
                            tint = WarningAmber,
                            fillTop = Color(0xFF4F180D),
                            fillBottom = Color(0xFF240905),
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.width(96.dp),
                            testTag = "revert_fast_preview_button",
                        )
                    }
                }
            }
        }

        // Os 8 botões 3D da Zona 1 (Execução)
        item {
            StaggeredEntrance(index = 1, reduceMotion = state.reduceMotion) {
                SculptedPanel {
                    SectionHeader(
                        title = "Controles da Tarefa",
                        subtitle = "8 comandos com relevo 3D · alvos ≥ 48dp (preferência 56dp)",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ReliefButton3d(
                            label = "Iniciar",
                            icon = Buttons3dCatalog.iconFor("play"),
                            kind = ButtonKind.ROUTINE,
                            onClick = { viewModel.startOrAnalyze() },
                            enabled = !state.sensitiveScreen,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_start_button",
                        )
                        ReliefButton3d(
                            label = "Pausar",
                            icon = Buttons3dCatalog.iconFor("pause"),
                            kind = ButtonKind.ROUTINE,
                            onClick = { viewModel.pauseTask() },
                            enabled = state.overlayState == OverlayState.EXECUTING ||
                                state.overlayState == OverlayState.AWAITING_CONFIRMATION ||
                                state.overlayState == OverlayState.REEVALUATION,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_pause_button",
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ReliefButton3d(
                            label = "Retomar",
                            icon = Buttons3dCatalog.iconFor("resume"),
                            kind = ButtonKind.ROUTINE,
                            onClick = { viewModel.resumeTask() },
                            enabled = state.overlayState == OverlayState.PAUSED && !state.sensitiveScreen,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_resume_button",
                        )
                        ReliefButton3d(
                            label = "Parar",
                            icon = Buttons3dCatalog.iconFor("stop"),
                            kind = ButtonKind.ROUTINE,
                            onClick = { viewModel.stopCurrentStep() },
                            enabled = state.overlayState != OverlayState.CANCELLED && state.overlayState != OverlayState.DONE,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_stop_button",
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ReliefButton3d(
                            label = "Confirmar ação",
                            icon = Buttons3dCatalog.iconFor("confirm"),
                            kind = ButtonKind.CONFIRM,
                            onClick = { viewModel.confirmPendingAction() },
                            enabled = state.pendingConfirmation != null,
                            awaitingConfirmation = state.pendingConfirmation != null,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_confirm_button",
                        )
                        ReliefButton3d(
                            label = "Recusar ação",
                            icon = Buttons3dCatalog.iconFor("reject"),
                            kind = ButtonKind.ROUTINE,
                            onClick = { viewModel.rejectPendingAction() },
                            enabled = state.pendingConfirmation != null,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "task_reject_button",
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ReliefButton3d(
                        label = "Continuar próximo lote",
                        subtitle = "Inicia nova janela após reavaliação",
                        icon = Buttons3dCatalog.iconFor("next_batch"),
                        kind = ButtonKind.ROUTINE,
                        onClick = { viewModel.continueNextBatch() },
                        enabled = state.overlayState == OverlayState.REEVALUATION && !state.sensitiveScreen,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "task_continue_batch_button",
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = PanelEdgeLight.copy(alpha = 0.25f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Ação destrutiva (separada)",
                        style = MaterialTheme.typography.labelSmall,
                        color = DestructiveEdge,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ReliefButton3d(
                        label = "Cancelar tarefa e descartar fila",
                        icon = Buttons3dCatalog.iconFor("cancel"),
                        kind = ButtonKind.DESTRUCTIVE,
                        onClick = { viewModel.cancelTask() },
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "task_cancel_button",
                    )
                }
            }
        }

        // Simulação local da máquina de estados / lotes
        item {
            StaggeredEntrance(index = 2, reduceMotion = state.reduceMotion) {
                SculptedPanel {
                    SectionHeader(
                        title = "Verificação de Lote",
                        subtitle = "Teste honesto da máquina de estados local",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionButton3dCompact(
                            label = "+1 passo",
                            icon = Icons.Rounded.Layers,
                            onClick = { viewModel.recordVerifiedStep() },
                            tint = AccentCyan,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "record_verified_step_button",
                        )
                        ActionButton3dCompact(
                            label = "Preview",
                            icon = Icons.Rounded.Security,
                            onClick = { viewModel.requestSampleConfirmation(isPurchase = false) },
                            tint = IceSilver,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "request_scope_preview_button",
                        )
                        ActionButton3dCompact(
                            label = "Piso",
                            icon = Icons.Rounded.ShoppingCart,
                            onClick = { viewModel.requestSampleConfirmation(isPurchase = true) },
                            tint = WarningAmber,
                            fillTop = Color(0xFF4F180D),
                            fillBottom = Color(0xFF240905),
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "request_purchase_preview_button",
                        )
                    }
                }
            }
        }

        // Atalhos rápidos 3D para as 32 Skills especializadas
        item {
            StaggeredEntrance(index = 3, reduceMotion = state.reduceMotion) {
                SculptedPanel(highlightBorder = CrimsonBright.copy(alpha = 0.55f)) {
                    SectionHeader(
                        title = "Skills Especializadas (${state.skills.size})",
                        subtitle = "Visão ao vivo, Autônomo, Playwright, REA, Cyber, OSINT e Defesa",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ActionButton3dCompact(
                        label = "Visão & Tempo Real",
                        icon = Icons.Rounded.Videocam,
                        onClick = { onOpenSkillCategory(SkillCategory.VISION) },
                        tint = CrimsonBright,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "home_skill_vision",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionButton3dCompact(
                            label = "Autônomo",
                            icon = Icons.Rounded.AutoMode,
                            onClick = { onOpenSkillCategory(SkillCategory.AUTONOMOUS) },
                            tint = CrimsonBright,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_autonomous",
                        )
                        ActionButton3dCompact(
                            label = "Playwright",
                            icon = Icons.Rounded.Language,
                            onClick = { onOpenSkillCategory(SkillCategory.BROWSER) },
                            tint = CrimsonBright,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_browser",
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionButton3dCompact(
                            label = "REA",
                            icon = Icons.Rounded.Code,
                            onClick = { onOpenSkillCategory(SkillCategory.REVERSE_ENG) },
                            tint = WarningAmber,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_rea",
                        )
                        ActionButton3dCompact(
                            label = "Cyber & OSINT",
                            icon = Icons.Rounded.TravelExplore,
                            onClick = { onOpenSkillCategory(SkillCategory.CYBER_OSINT) },
                            tint = WarningAmber,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_osint",
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionButton3dCompact(
                            label = "Blue / Purple",
                            icon = Icons.Rounded.LocalPolice,
                            onClick = { onOpenSkillCategory(SkillCategory.DEFENSE_OPS) },
                            tint = ConfirmEmerald,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_defense",
                        )
                        ActionButton3dCompact(
                            label = "Ver todas (${state.skills.size})",
                            icon = Icons.Rounded.Security,
                            onClick = { onOpenSkillCategory(null) },
                            tint = LuminousWhite,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                            testTag = "home_skill_all",
                        )
                    }
                }
            }
        }

        // Zona 3: Preview e Confirmação explícita
        item {
            StaggeredEntrance(index = 4, reduceMotion = state.reduceMotion) {
                SculptedPanel(
                    highlightBorder = if (state.pendingConfirmation != null) WarningAmber else PanelEdgeLight.copy(alpha = 0.55f),
                ) {
                    SectionHeader(
                        title = "Zona 3 · Preview e Confirmação",
                        subtitle = "Efeitos externos, fora do escopo ou piso inegociável",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val pending = state.pendingConfirmation
                    if (pending == null) {
                        InsetWell3d {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = ConfirmEmerald.copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Nenhuma ação aguardando confirmação. Use \"Preview\" ou \"Piso\" acima para inspecionar a validação de aprovação.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceSilver,
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = if (pending.preview.sensitiveDataPresent) DestructiveSurface.copy(alpha = 0.8f) else WarningSurface.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (pending.preview.sensitiveDataPresent) DestructiveEdge else WarningAmber,
                            ),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = pending.preview.effect,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LuminousWhite,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Destino: ${pending.preview.destination}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceSilver,
                                )
                                Text(
                                    text = "Ferramenta: ${pending.request.toolId}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceSilver,
                                )
                                Text(
                                    text = "Categorias: ${pending.preview.dataCategories.joinToString()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceSilver,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = when (pending.decision) {
                                        Decision.BLOCKED_FORBIDDEN_TOOL -> "BLOQUEADA: ferramenta proibida em todos os níveis."
                                        Decision.NEEDS_PREVIEW_CONFIRMATION ->
                                            if (pending.preview.sensitiveDataPresent) "Atenção: piso inegociável — confirmação manual obrigatória."
                                            else "Fora do escopo aprovado — confirme ou recuse abaixo."
                                        Decision.ALLOWED -> "Permitida"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (pending.preview.sensitiveDataPresent) DestructiveEdge else WarningAmber,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
