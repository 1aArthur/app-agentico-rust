package br.com.cue.agentico.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.ToolCatalog
import br.com.cue.agentico.system.SystemDiagnosticsReader
import br.com.cue.agentico.ui.components.ActionButton3dCompact
import br.com.cue.agentico.ui.components.MetricCell
import br.com.cue.agentico.ui.components.ReliefButton3d
import br.com.cue.agentico.ui.components.SculptedPanel
import br.com.cue.agentico.ui.components.SectionHeader
import br.com.cue.agentico.ui.components.StaggeredEntrance
import br.com.cue.agentico.ui.components.StatusPill
import br.com.cue.agentico.ui.model.AgentUiState
import br.com.cue.agentico.ui.model.AgentViewModel
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.model.Buttons3dCatalog
import br.com.cue.agentico.ui.theme.AccentCyan
import br.com.cue.agentico.ui.theme.ConfirmEmerald
import br.com.cue.agentico.ui.theme.DestructiveEdge
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.PanelEdgeLight
import br.com.cue.agentico.ui.theme.PanelSurfacePress
import br.com.cue.agentico.ui.theme.WarningAmber

@Composable
fun SystemScreen(
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val diag = state.diagnostics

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
        item {
            Text(
                text = "Permissões e Diagnóstico",
                style = MaterialTheme.typography.headlineSmall,
                color = LuminousWhite,
            )
            Text(
                text = "Somente leitura local · permissões mínimas e revogáveis nas Configurações",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel,
            )
        }

        // Permissões Android reais
        item {
            StaggeredEntrance(index = 0, reduceMotion = state.reduceMotion) {
            SculptedPanel {
                SectionHeader(
                    title = "Permissões Android",
                    subtitle = "Nenhuma é concedida automaticamente pelo app",
                    trailing = {
                        Surface(
                            color = PanelSurfacePress,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.55f)),
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.refreshSystemState()
                                    viewModel.notifyBanner("Diagnóstico local atualizado.")
                                },
                                modifier = Modifier.testTag("refresh_system_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Atualizar diagnóstico",
                                    tint = AccentCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                )
                Spacer(modifier = Modifier.height(12.dp))
                PermissionRow(
                    title = "Sobreposição (SYSTEM_ALERT_WINDOW)",
                    description = "Overlay periférico só-indicador sobre outros apps",
                    granted = state.permissions.overlayGranted,
                    reduceMotion = state.reduceMotion,
                    onOpenSettings = { SystemDiagnosticsReader.openOverlaySettings(context) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                PermissionRow(
                    title = "Serviço de Acessibilidade",
                    description = "Leitura pontual por sessão com suspensão em telas sensíveis",
                    granted = state.permissions.accessibilityEnabled,
                    reduceMotion = state.reduceMotion,
                    onOpenSettings = { SystemDiagnosticsReader.openAccessibilitySettings(context) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                PermissionRow(
                    title = "Câmera (CAMERA · Opcional)",
                    description = "Opcional para leitura visual pela câmera — tela compartilhada não precisa dela",
                    granted = state.permissions.cameraGranted,
                    optional = true,
                    reduceMotion = state.reduceMotion,
                    icon = Icons.Rounded.CameraAlt,
                    onOpenSettings = { SystemDiagnosticsReader.openAppDetailsSettings(context) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = PanelSurfacePress,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (state.screenShareSnapshot.active) ConfirmEmerald.copy(alpha = 0.45f) else PanelEdgeLight.copy(alpha = 0.3f),
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Rounded.ScreenShare,
                                    contentDescription = null,
                                    tint = if (state.screenShareSnapshot.active) ConfirmEmerald else MutedSteel,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Compartilhamento de tela (MediaProjection)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LuminousWhite,
                                )
                            }
                            StatusPill(
                                text = if (state.screenShareSnapshot.active) "Ativo" else "Parado",
                                dotColor = if (state.screenShareSnapshot.active) ConfirmEmerald else MutedSteel,
                                animated = !state.reduceMotion && state.screenShareSnapshot.active,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.screenShareSnapshot.active) {
                                "Sessão oficial autorizada pelo Android (${state.screenShareSnapshot.widthPx}×${state.screenShareSnapshot.heightPx}px)"
                            } else {
                                "Consentimento oficial por sessão na aba Assistente · Modo Tempo Real"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                        if (state.screenShareSnapshot.active) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ActionButton3dCompact(
                                label = "Encerrar compartilhamento",
                                onClick = { viewModel.stopScreenShare() },
                                tint = DestructiveEdge,
                                reduceMotion = state.reduceMotion,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "system_stop_screen_share_button",
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val shizuku = state.shizukuSnapshot
                val shizukuAccent = when {
                    shizuku.isReady -> ConfirmEmerald
                    shizuku.binderAlive -> WarningAmber
                    else -> IceSilver
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = PanelSurfacePress,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (shizuku.isReady) ConfirmEmerald.copy(alpha = 0.45f) else PanelEdgeLight.copy(alpha = 0.3f),
                    ),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Rounded.Terminal,
                                    contentDescription = null,
                                    tint = shizukuAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    "Shizuku (Opcional · API_V23)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LuminousWhite,
                                )
                            }
                            StatusPill(
                                text = when {
                                    shizuku.isReady -> "Ativa"
                                    shizuku.binderAlive -> "Autorizar"
                                    else -> "Opcional"
                                },
                                dotColor = shizukuAccent,
                                animated = !state.reduceMotion && shizuku.isReady,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${shizuku.privilegeModeLabelPt} · integração oficial via ShizukuProvider (sem shell livre).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                        shizuku.lastMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ActionButton3dCompact(
                                label = when {
                                    shizuku.isReady -> "Permissão ativa"
                                    shizuku.binderAlive -> "Autorizar Shizuku"
                                    else -> "Pedir permissão"
                                },
                                onClick = { viewModel.requestShizukuPermission() },
                                tint = shizukuAccent,
                                reduceMotion = state.reduceMotion,
                                modifier = Modifier.weight(1f),
                                testTag = "system_request_shizuku_button",
                            )
                            if (shizuku.installed) {
                                ActionButton3dCompact(
                                    label = "Abrir app",
                                    onClick = { viewModel.openShizukuApp() },
                                    tint = AccentCyan,
                                    reduceMotion = state.reduceMotion,
                                    modifier = Modifier.width(116.dp),
                                    testTag = "system_open_shizuku_button",
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                ReliefButton3d(
                    label = if (state.overlayServiceRunning) "Encerrar overlay real" else "Iniciar overlay real",
                    subtitle = if (state.permissions.overlayGranted) "TYPE_APPLICATION_OVERLAY periférico" else "Requer permissão de sobreposição",
                    icon = Buttons3dCatalog.iconFor("overlay-agent"),
                    kind = if (state.overlayServiceRunning) ButtonKind.DESTRUCTIVE else ButtonKind.ROUTINE,
                    onClick = { viewModel.toggleOverlayService() },
                    reduceMotion = state.reduceMotion,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "toggle_overlay_service_button",
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionButton3dCompact(
                        label = "Detalhes",
                        icon = Icons.Rounded.Layers,
                        onClick = { SystemDiagnosticsReader.openAppDetailsSettings(context) },
                        tint = IceSilver,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                    ActionButton3dCompact(
                        label = "Config. Android",
                        icon = Icons.Rounded.Settings,
                        onClick = { SystemDiagnosticsReader.openSystemSettings(context) },
                        tint = AccentCyan,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            }
        }

        // Diagnóstico local somente leitura
        item {
            StaggeredEntrance(index = 1, reduceMotion = state.reduceMotion) {
            SculptedPanel {
                SectionHeader(
                    title = "Diagnóstico Local",
                    subtitle = "Resumo somente leitura — sem stdout/stderr bruto",
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (diag != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricCell(
                            label = "Bateria",
                            value = diag.batteryStatus,
                            accent = ConfirmEmerald,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Rede",
                            value = diag.networkStatus,
                            accent = AccentCyan,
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
                            label = "Armazenamento",
                            value = diag.storageFreeBucket,
                            accent = LuminousWhite,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Permissões principais",
                            value = "${diag.grantedPermissionsCount}/2",
                            accent = if (diag.grantedPermissionsCount >= 2) ConfirmEmerald else WarningAmber,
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
                            label = "Sistema",
                            value = diag.osVersion,
                            accent = IceSilver,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            label = "Versão app",
                            value = diag.appVersion,
                            accent = IceSilver,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ActionButton3dCompact(
                        label = "Compartilhar diagnóstico",
                        icon = Icons.Rounded.Share,
                        tint = AccentCyan,
                        reduceMotion = state.reduceMotion,
                        onClick = {
                            val activeSkills = state.skills.count { it.enabled }
                            val report = SystemDiagnosticsReader.buildShareableReport(
                                diag = diag,
                                activeSkills = activeSkills,
                                totalSkills = state.skills.size,
                                cameraGranted = state.permissions.cameraGranted,
                                shizukuLabel = state.shizukuSnapshot.privilegeModeLabelPt,
                            )
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "AnyClick Agent — Diagnóstico Local")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(
                                    Intent.createChooser(intent, "Compartilhar diagnóstico")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "share_diagnostics_button",
                    )
                }
            }
            }
        }

        // Catálogo honesto de ferramentas tipadas
        item {
            SculptedPanel {
                SectionHeader(
                    title = "Ferramentas Tipadas (${ToolCatalog.catalog().size})",
                    subtitle = "Sem shell livre, root ou ADB oculto",
                )
                Spacer(modifier = Modifier.height(10.dp))
                ToolCatalog.catalog().forEachIndexed { index, tool ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = PanelEdgeLight.copy(alpha = 0.16f),
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = tool.id,
                                style = MaterialTheme.typography.labelMedium,
                                color = AccentCyan,
                            )
                            Text(
                                text = tool.tested.labelPt,
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tool.androidMapping,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceSilver,
                        )
                        Text(
                            text = "Idempotente: ${if (tool.idempotent) "sim" else "não"} · Reversível: ${if (tool.reversible) "sim" else "não"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                        )
                    }
                }
            }
        }

        // Limites explícitos do Android
        item {
            SculptedPanel(highlightBorder = DestructiveEdge.copy(alpha = 0.35f)) {
                SectionHeader(
                    title = "O que o Android não expõe",
                    subtitle = "Nunca forçar nem contornar — apenas abrir a tela oficial",
                    trailing = { Icon(Icons.Rounded.Block, contentDescription = null, tint = DestructiveEdge) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                ToolCatalog.ANDROID_DOES_NOT_EXPOSE.forEach { limit ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("• ", color = DestructiveEdge)
                        Text(
                            text = limit,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceSilver,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    reduceMotion: Boolean,
    optional: Boolean = false,
    icon: ImageVector = Icons.Rounded.AccessibilityNew,
    onOpenSettings: () -> Unit,
) {
    val accent = when {
        granted -> ConfirmEmerald
        optional -> IceSilver
        else -> WarningAmber
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = PanelSurfacePress,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (granted) ConfirmEmerald.copy(alpha = 0.45f) else PanelEdgeLight.copy(alpha = 0.3f),
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, color = LuminousWhite)
                }
                StatusPill(
                    text = when {
                        granted -> "Ativa"
                        optional -> "Opcional"
                        else -> "Inativa"
                    },
                    dotColor = accent,
                    animated = !reduceMotion && !optional,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
            Spacer(modifier = Modifier.height(8.dp))
            ActionButton3dCompact(
                label = when {
                    granted -> "Gerenciar nas Configurações"
                    optional -> "Ativar câmera (opcional)"
                    else -> "Abrir Configurações"
                },
                onClick = onOpenSettings,
                tint = accent,
                reduceMotion = reduceMotion,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
