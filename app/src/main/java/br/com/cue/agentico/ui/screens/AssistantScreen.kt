package br.com.cue.agentico.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import br.com.cue.agentico.ScreenShareVisionService
import br.com.cue.agentico.core.ActionRiskLevel
import br.com.cue.agentico.core.AssistantDisplayMode
import br.com.cue.agentico.core.AssistantVisualState
import br.com.cue.agentico.core.ChatMessage
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.ProposedAgentAction
import br.com.cue.agentico.core.SpecConstants
import br.com.cue.agentico.core.VisionAttachmentPolicy
import br.com.cue.agentico.system.ImageAttachmentEncoder
import br.com.cue.agentico.system.SystemDiagnosticsReader
import br.com.cue.agentico.ui.components.ActionButton3dCompact
import br.com.cue.agentico.ui.components.CursorAgentLogo
import br.com.cue.agentico.ui.components.InsetWell3d
import br.com.cue.agentico.ui.components.LiveCameraVisionCard
import br.com.cue.agentico.ui.components.MiniStudioSheet
import br.com.cue.agentico.ui.components.ReliefButton3d
import br.com.cue.agentico.ui.components.ScreenShareVisionCard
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CrimsonAccent = Color(0xFFDC143C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val promptDraft = state.assistantPromptDraft
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var liveSourceIsScreen by rememberSaveable { mutableStateOf(true) }
    val cfg = state.assistantConfig

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture()
        } else {
            viewModel.setAssistantVisualState(AssistantVisualState.ERROR)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshSystemState()
        if (granted) {
            viewModel.notifyBanner("Câmera liberada para leitura em tempo real.")
        } else {
            viewModel.notifyBanner("Permissão de câmera negada.")
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val started = ScreenShareVisionService.start(
                context = context,
                resultCode = result.resultCode,
                resultData = data,
                qualityPreset = state.screenQualityPreset,
            )
            if (started) {
                viewModel.notifyBanner("Compartilhamento de tela ativo.")
            } else {
                viewModel.notifyBanner("Não foi possível iniciar o compartilhamento de tela.")
            }
        } else {
            viewModel.notifyBanner("Compartilhamento de tela cancelado pelo usuário.")
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mgr != null) {
            runCatching { mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent()) }
                .onFailure { viewModel.notifyBanner("Captura de tela indisponível neste dispositivo.") }
        }
    }

    val requestStartScreenShare = {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mgr == null) {
            viewModel.notifyBanner("MediaProjection indisponível neste dispositivo.")
        } else if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching { mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent()) }
                .onFailure { viewModel.notifyBanner("Captura de tela indisponível neste dispositivo.") }
        }
    }

    val triggerMic = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (state.voiceSnapshot.isListening) {
            viewModel.stopVoiceCapture()
        } else if (hasPerm) {
            viewModel.startVoiceCapture()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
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
        // Cabeçalho com Logo 3D Cursor Preto/Carmesim e Estado
        item {
            StaggeredEntrance(index = 0, reduceMotion = state.reduceMotion) {
                SculptedPanel(highlightBorder = CrimsonAccent.copy(alpha = 0.72f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CursorAgentLogo(
                        visualState = cfg.visualState,
                        reduceMotion = state.reduceMotion,
                        size = 64.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assistente Flutuante",
                            style = MaterialTheme.typography.headlineSmall,
                            color = LuminousWhite,
                        )
                        Text(
                            text = "${state.provider.label} · ${if (state.hasApiKey) state.apiKeyMasked else "Sem chave"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val modelInUse = state.isGenerating || cfg.visualState in setOf(
                                AssistantVisualState.LISTENING,
                                AssistantVisualState.TRANSCRIBING,
                                AssistantVisualState.THINKING,
                                AssistantVisualState.EXECUTING,
                                AssistantVisualState.WAITING_APPROVAL,
                                AssistantVisualState.SPEAKING,
                            )
                            AnimatedVisibility(visible = modelInUse) {
                                StatusPill(
                                    text = cfg.visualState.labelPt,
                                    dotColor = visualStateColor(cfg.visualState),
                                    animated = !state.reduceMotion,
                                )
                            }
                            if (state.provider.supportsVision) {
                                StatusPill(
                                    text = "Visão",
                                    dotColor = CrimsonAccent,
                                    animated = false,
                                )
                            }
                            Surface(
                                color = Color(0xFF330A14),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .clickable { viewModel.setStudioOpen(true) }
                                    .testTag("open_mini_studio_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Terminal,
                                        contentDescription = "Abrir Mini Studio",
                                        tint = CrimsonAccent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Studio",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LuminousWhite,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                // Modos de exibição (Compacto, Expandido, Conversação, Voz)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AssistantDisplayMode.entries.forEach { mode ->
                        FilterChip(
                            selected = cfg.displayMode == mode,
                            onClick = { viewModel.setAssistantDisplayMode(mode) },
                            label = { Text(mode.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonAccent.copy(alpha = 0.25f),
                                selectedLabelColor = LuminousWhite,
                            ),
                            modifier = Modifier.testTag("assistant_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                ReliefButton3d(
                    label = if (state.overlayServiceRunning) "Encerrar overlay sobre outros apps" else "Abrir sobre outros apps",
                    subtitle = if (state.permissions.overlayGranted) "TYPE_APPLICATION_OVERLAY pronto" else "Solicitar permissão nas Configurações",
                    icon = Buttons3dCatalog.iconFor("overlay-agent"),
                    kind = if (state.overlayServiceRunning) ButtonKind.DESTRUCTIVE else ButtonKind.CONFIRM,
                    onClick = { viewModel.toggleOverlayService() },
                    reduceMotion = state.reduceMotion,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "launch_floating_overlay_button",
                )
            }
            }
        }

        // Painel interativo conforme o modo selecionado (ocultável sem perder contexto)
        item {
            StaggeredEntrance(index = 1, reduceMotion = state.reduceMotion) {
            if (cfg.hiddenTemporarily) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setHiddenTemporarily(false) },
                    color = PanelSurfacePress,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CursorAgentLogo(
                            visualState = cfg.visualState,
                            reduceMotion = state.reduceMotion,
                            size = 36.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Assistente ocultado — toque para restaurar (${state.messages.size} msgs)",
                            style = MaterialTheme.typography.labelLarge,
                            color = LuminousWhite,
                        )
                    }
                }
            } else {
                when (cfg.displayMode) {
                    AssistantDisplayMode.COMPACT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(PanelSurfacePress)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = "Modo Compacto · arraste o cursor 3D ou toque para expandir",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                                modifier = Modifier.align(Alignment.TopStart),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                    .scale(cfg.scale)
                                    .alpha(cfg.opacity)
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            dragOffsetX = (dragOffsetX + dragAmount.x).coerceIn(-220f, 220f)
                                            dragOffsetY = (dragOffsetY + dragAmount.y).coerceIn(-80f, 80f)
                                        }
                                    }
                                    .clickable { viewModel.setAssistantDisplayMode(AssistantDisplayMode.EXPANDED) }
                                    .testTag("compact_cursor_bubble"),
                            ) {
                                CursorAgentLogo(
                                    visualState = cfg.visualState,
                                    reduceMotion = state.reduceMotion,
                                    size = 76.dp,
                                )
                            }
                        }
                    }

                    AssistantDisplayMode.EXPANDED, AssistantDisplayMode.CONVERSATION -> {
                        SculptedPanel(
                            modifier = Modifier.alpha(cfg.opacity),
                            highlightBorder = CrimsonAccent.copy(alpha = 0.5f),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (cfg.displayMode == AssistantDisplayMode.CONVERSATION) "Conversação" else "Painel Rápido",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LuminousWhite,
                                )
                                Row {
                                    IconButton(
                                        onClick = {
                                            viewModel.setAssistantDisplayMode(
                                                if (cfg.displayMode == AssistantDisplayMode.EXPANDED) {
                                                    AssistantDisplayMode.CONVERSATION
                                                } else {
                                                    AssistantDisplayMode.COMPACT
                                                },
                                            )
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (cfg.displayMode == AssistantDisplayMode.EXPANDED) Icons.Rounded.OpenInFull else Icons.Rounded.Remove,
                                            contentDescription = "Expandir ou minimizar",
                                            tint = IceSilver,
                                        )
                                    }
                                    if (state.messages.isNotEmpty()) {
                                        IconButton(
                                            onClick = { shareTranscript(context, state.messages) },
                                            modifier = Modifier.testTag("assistant_share_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = "Exportar conversa",
                                                tint = IceSilver,
                                            )
                                        }
                                    }
                                    IconButton(onClick = { viewModel.setHiddenTemporarily(true) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.VisibilityOff,
                                            contentDescription = "Ocultar temporariamente",
                                            tint = IceSilver,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.clearConversation() }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteSweep,
                                            contentDescription = "Limpar conversa",
                                            tint = DestructiveEdge,
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = state.isGenerating) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = CrimsonAccent,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Analisando / gerando resposta...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IceSilver,
                                        )
                                    }
                                    ActionButton3dCompact(
                                        label = "Parar",
                                        icon = Icons.Rounded.Stop,
                                        tint = DestructiveEdge,
                                        fillTop = Color(0xFF5A0A16),
                                        fillBottom = Color(0xFF280309),
                                        onClick = { viewModel.stopAssistantGeneration() },
                                        reduceMotion = state.reduceMotion,
                                        modifier = Modifier.width(102.dp),
                                    )
                                }
                            }

                            val visibleMessages = if (cfg.displayMode == AssistantDisplayMode.CONVERSATION) {
                                state.messages
                            } else {
                                state.messages.takeLast(2)
                            }
                            if (visibleMessages.isEmpty()) {
                                InsetWell3d {
                                    Text(
                                        text = "Digite uma pergunta ou toque no microfone para falar. As chaves são protegidas no Android Keystore.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSteel,
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (cfg.displayMode == AssistantDisplayMode.EXPANDED && state.messages.size > 2) {
                                        Surface(
                                            color = Color(0xFF2B0912),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.setAssistantDisplayMode(AssistantDisplayMode.CONVERSATION) }
                                                .testTag("assistant_show_full_history"),
                                        ) {
                                            Text(
                                                text = "Ver histórico completo (${state.messages.size} msgs)",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = IceSilver,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            )
                                        }
                                    }
                                    visibleMessages.forEach { msg ->
                                        ChatBubble(
                                            message = msg,
                                            onCopy = {
                                                copyToClipboard(context, msg.text)
                                                viewModel.notifyBanner("Resposta copiada.")
                                            },
                                            onSpeak = { viewModel.speakText(msg.text) },
                                        )
                                    }
                                }
                            }

                            state.pendingProposedAction?.let { action ->
                                Spacer(modifier = Modifier.height(10.dp))
                                InlinePendingActionCard(
                                    action = action,
                                    accessibilityConnected = state.accessibilityConnected,
                                    sensitiveScreen = state.sensitiveScreen,
                                    reduceMotion = state.reduceMotion,
                                    onApproveExecute = { viewModel.approveAndExecuteProposedAction() },
                                    onDismiss = { viewModel.dismissProposedAction() },
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            state.activeSkillForAssistant?.let { activeSkill ->
                                Surface(
                                    color = Color(0xFF330A14),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Buttons3dCatalog.iconFor(activeSkill.id),
                                                contentDescription = null,
                                                tint = CrimsonAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    text = "Skill ativa: ${activeSkill.titlePt}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = LuminousWhite,
                                                )
                                                Text(
                                                    text = "${activeSkill.category.labelPt} · ${activeSkill.runtimeNote}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedSteel,
                                                )
                                            }
                                        }
                                        IconButton(onClick = { viewModel.clearActiveSkillForAssistant() }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remover skill", tint = IceSilver, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            if (state.isEncodingImage || state.pendingAttachments.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (state.isEncodingImage) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = CrimsonAccent,
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Preparando imagem em memória...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IceSilver,
                                            )
                                        }
                                    }
                                    if (state.pendingAttachments.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(state.pendingAttachments, key = { it.id }) { att ->
                                                PendingAttachmentChip(
                                                    attachment = att,
                                                    onRemove = { viewModel.removePendingAttachment(att.id) },
                                                )
                                            }
                                        }
                                        if (!state.provider.supportsVision) {
                                            Surface(
                                                color = Color(0xFF421208),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ImageSearch,
                                                        contentDescription = null,
                                                        tint = WarningAmber,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = "O provedor ${state.provider.label} não aceita imagens. Troque para OpenAI, Gemini, OpenRouter ou outro provedor de visão em Configurações.",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = WarningAmber,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                OutlinedTextField(
                                    value = promptDraft,
                                    onValueChange = { viewModel.updateAssistantPromptDraft(it) },
                                    placeholder = {
                                        Text(
                                            if (state.pendingAttachments.isNotEmpty()) {
                                                "Pergunte sobre a imagem..."
                                            } else {
                                                "Pergunte ao assistente..."
                                            },
                                        )
                                    },
                                    singleLine = false,
                                    maxLines = 3,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("assistant_prompt_input"),
                                )
                                IconButton(
                                    onClick = {
                                        if (VisionAttachmentPolicy.canAttach(state.pendingAttachments.size)) {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        } else {
                                            viewModel.notifyBanner("Limite de ${VisionAttachmentPolicy.MAX_IMAGES_PER_MESSAGE} imagens por mensagem.")
                                        }
                                    },
                                    enabled = !state.isEncodingImage && !state.isGenerating,
                                    modifier = Modifier.testTag("assistant_attach_image_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = "Anexar imagem",
                                        tint = if (state.pendingAttachments.isNotEmpty()) CrimsonAccent else IceSilver,
                                    )
                                }
                                IconButton(
                                    onClick = { triggerMic() },
                                    modifier = Modifier.testTag("assistant_mic_button"),
                                ) {
                                    Icon(
                                        imageVector = if (state.voiceSnapshot.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        contentDescription = "Gravar voz",
                                        tint = if (state.voiceSnapshot.isListening) CrimsonAccent else AccentCyan,
                                    )
                                }
                                val canSend = (promptDraft.isNotBlank() || state.pendingAttachments.isNotEmpty()) &&
                                    !state.isGenerating &&
                                    !state.isEncodingImage
                                IconButton(
                                    onClick = {
                                        val skillPrefix = state.activeSkillForAssistant?.let { sk ->
                                            "[Skill: ${sk.titlePt} (${sk.id}) | Modo defensivo/aprovado]\n"
                                        }.orEmpty()
                                        val body = if (promptDraft.isNotBlank()) skillPrefix + promptDraft else skillPrefix
                                        viewModel.sendAssistantMessage(body)
                                        viewModel.updateAssistantPromptDraft("")
                                    },
                                    enabled = canSend,
                                    modifier = Modifier.testTag("assistant_send_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Enviar mensagem",
                                        tint = if (canSend) ConfirmEmerald else MutedSteel,
                                    )
                                }
                            }
                        }
                    }

                    AssistantDisplayMode.VOICE -> {
                        SculptedPanel(
                            modifier = Modifier.alpha(cfg.opacity),
                            highlightBorder = if (state.voiceSnapshot.isListening) CrimsonAccent else AccentCyan.copy(alpha = 0.5f),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CursorAgentLogo(
                                    visualState = cfg.visualState,
                                    reduceMotion = state.reduceMotion,
                                    size = 96.dp,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        state.voiceSnapshot.isListening -> "Ouvindo fala..."
                                        state.voiceSnapshot.isSpeaking -> "Reproduzindo resposta..."
                                        else -> "Toque no microfone para falar"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LuminousWhite,
                                )
                                if (state.voiceSnapshot.partialTranscript.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "\"${state.voiceSnapshot.partialTranscript}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AccentCyan,
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    ReliefButton3d(
                                        label = if (state.voiceSnapshot.isListening) "Parar áudio" else "Falar agora",
                                        icon = if (state.voiceSnapshot.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        kind = if (state.voiceSnapshot.isListening) ButtonKind.DESTRUCTIVE else ButtonKind.CONFIRM,
                                        onClick = { triggerMic() },
                                        reduceMotion = state.reduceMotion,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voice_capture_button",
                                    )
                                    ReliefButton3d(
                                        label = "Silenciar",
                                        icon = Icons.Rounded.Close,
                                        kind = ButtonKind.ROUTINE,
                                        onClick = { viewModel.stopSpeaking() },
                                        reduceMotion = state.reduceMotion,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Volume TTS: ${(cfg.ttsVolume * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IceSilver,
                                )
                                Slider(
                                    value = cfg.ttsVolume,
                                    onValueChange = { viewModel.setTtsVolume(it) },
                                    valueRange = 0f..1f,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("pt-BR" to "Português", "en-US" to "English", "es-ES" to "Español", "fr-FR" to "Français").forEach { (tag, label) ->
                                        FilterChip(
                                            selected = cfg.ttsLanguageTag == tag,
                                            onClick = { viewModel.setTtsLanguage(tag) },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                                if (state.voiceSnapshot.availableVoices.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Vozes detectadas: ${state.voiceSnapshot.availableVoices.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSteel,
                                    )
                                }
                            }
                        }
                    }

                    AssistantDisplayMode.LIVE_VISION -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                FilterChip(
                                    selected = !liveSourceIsScreen,
                                    onClick = { liveSourceIsScreen = false },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Câmera (opcional)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = LuminousWhite,
                                    ),
                                    modifier = Modifier.testTag("live_source_camera_chip"),
                                )
                                FilterChip(
                                    selected = liveSourceIsScreen,
                                    onClick = { liveSourceIsScreen = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ScreenShare,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                    label = { Text("Compartilhar tela") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = LuminousWhite,
                                    ),
                                    modifier = Modifier.testTag("live_source_screen_chip"),
                                )
                            }
                            if (!liveSourceIsScreen) {
                                LiveCameraVisionCard(
                                    hasCameraPermission = state.permissions.cameraGranted,
                                    providerSupportsVision = state.provider.supportsVision,
                                    providerLabel = state.provider.label,
                                    sensitiveScreen = state.sensitiveScreen,
                                    isGenerating = state.isGenerating,
                                    autoReadingEnabled = state.liveVisionAutoEnabled,
                                    intervalSeconds = state.liveVisionIntervalSec,
                                    speakLiveReplies = state.liveVisionSpeakReplies,
                                    latestReadingText = state.latestLiveVisionText,
                                    reduceMotion = state.reduceMotion,
                                    onRequestCameraPermission = {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    onToggleAutoReading = { viewModel.setLiveVisionAutoEnabled(it) },
                                    onSelectInterval = { viewModel.setLiveVisionIntervalSec(it) },
                                    onToggleSpeakReplies = { viewModel.setLiveVisionSpeakReplies(it) },
                                    onAnalyzeFrame = { frame, speak -> viewModel.analyzeLiveFrame(frame, speak) },
                                    onStatusError = { viewModel.notifyBanner(it) },
                                )
                            } else {
                                ScreenShareVisionCard(
                                    snapshot = state.screenShareSnapshot,
                                    providerSupportsVision = state.provider.supportsVision,
                                    providerLabel = state.provider.label,
                                    sensitiveScreen = state.sensitiveScreen,
                                    isGenerating = state.isGenerating,
                                    autoReadingEnabled = state.screenShareAutoEnabled,
                                    intervalSeconds = state.liveVisionIntervalSec,
                                    includeAppContext = state.includeAppContextInScreenRead,
                                    skipUnchangedFrames = state.screenSkipUnchanged,
                                    analysisMode = state.screenAnalysisMode,
                                    qualityPreset = state.screenQualityPreset,
                                    customQuestion = state.screenCustomQuestion,
                                    speakReplies = state.liveVisionSpeakReplies,
                                    latestInsight = state.latestScreenInsight,
                                    latestReadingText = state.latestLiveVisionText,
                                    agenticGoal = state.agenticGoal,
                                    accessibilityConnected = state.accessibilityConnected,
                                    fuseAccessibilityTree = state.fuseAccessibilityTree,
                                    autoVerifyAfterAction = state.autoVerifyAfterAction,
                                    groundedSnapshot = state.lastGroundedSnapshot,
                                    pendingAction = state.pendingProposedAction,
                                    actionHistory = state.actionHistory,
                                    reduceMotion = state.reduceMotion,
                                    onRequestStartScreenShare = { requestStartScreenShare() },
                                    onStopScreenShare = { viewModel.stopScreenShare() },
                                    onToggleAutoReading = { viewModel.setScreenShareAutoEnabled(it) },
                                    onSelectInterval = { viewModel.setLiveVisionIntervalSec(it) },
                                    onToggleIncludeAppContext = { viewModel.setIncludeAppContextInScreenRead(it) },
                                    onToggleSkipUnchanged = { viewModel.setScreenSkipUnchanged(it) },
                                    onSelectAnalysisMode = { viewModel.setScreenAnalysisMode(it) },
                                    onSelectQualityPreset = { viewModel.setScreenQualityPreset(it) },
                                    onCustomQuestionChange = { viewModel.updateScreenCustomQuestion(it) },
                                    onToggleSpeakReplies = { viewModel.setLiveVisionSpeakReplies(it) },
                                    onAnalyzeScreenFrame = { frame, changePct, speak, qOverride ->
                                        viewModel.analyzeScreenFrame(
                                            frame = frame,
                                            changePercent = changePct,
                                            speakReply = speak,
                                            customQuestionOverride = qOverride,
                                        )
                                    },
                                    onSpeakInsight = { spoken -> viewModel.speakText(spoken) },
                                    onOpenConversation = {
                                        viewModel.setAssistantDisplayMode(AssistantDisplayMode.CONVERSATION)
                                    },
                                    onAgenticGoalChange = { viewModel.updateAgenticGoal(it) },
                                    onToggleFuseTree = { viewModel.setFuseAccessibilityTree(it) },
                                    onToggleAutoVerify = { viewModel.setAutoVerifyAfterAction(it) },
                                    onRefreshElements = { viewModel.refreshGroundedElements() },
                                    onOpenAccessibilitySettings = {
                                        SystemDiagnosticsReader.openAccessibilitySettings(context)
                                    },
                                    onApproveExecute = { viewModel.approveAndExecuteProposedAction() },
                                    onDismissAction = { viewModel.dismissProposedAction() },
                                    onQuickSelectElement = { el -> viewModel.performQuickElementAction(el) },
                                    onStatusError = { viewModel.notifyBanner(it) },
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        // Controles de aparência do Overlay (borda 4–10dp, transparência, tamanho)
        item {
            StaggeredEntrance(index = 2, reduceMotion = state.reduceMotion) {
            SculptedPanel {
                SectionHeader(
                    title = "Aparência (Overlay)",
                    subtitle = "Borda branca periférica ${cfg.borderWidthDp}dp (4–10dp) · faixa 24dp",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Borda periférica: ${cfg.borderWidthDp}dp", style = MaterialTheme.typography.labelSmall, color = IceSilver)
                Slider(
                    value = cfg.borderWidthDp.toFloat(),
                    onValueChange = { viewModel.updateAssistantAppearance(borderWidthDp = it.roundToInt()) },
                    valueRange = SpecConstants.VISUAL_BORDER_MIN_DP.toFloat()..SpecConstants.VISUAL_BORDER_MAX_DP.toFloat(),
                    steps = 5,
                )
                Text("Transparência: ${(cfg.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = IceSilver)
                Slider(
                    value = cfg.opacity,
                    onValueChange = { viewModel.updateAssistantAppearance(opacity = it) },
                    valueRange = 0.45f..1.0f,
                )
                Text("Escala do cursor: ${(cfg.scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = IceSilver)
                Slider(
                    value = cfg.scale,
                    onValueChange = { viewModel.updateAssistantAppearance(scale = it) },
                    valueRange = 0.8f..1.35f,
                )
            }
            }
        }
    }

    if (state.studioOpen) {
        MiniStudioSheet(
            precisionConfig = state.precisionConfig,
            selectedReasoning = state.reasoning,
            consoleEntries = state.studioConsoleEntries,
            workspaceFiles = state.studioFiles,
            scratchpad = state.studioScratchpad,
            reduceMotion = state.reduceMotion,
            onDismiss = { viewModel.setStudioOpen(false) },
            onApplyPreset = { preset -> viewModel.applyPrecisionPreset(preset) },
            onSelectReasoning = { level -> viewModel.setReasoning(level) },
            onUpdatePrecision = { transform -> viewModel.updatePrecisionConfig(transform) },
            onExecuteCommand = { cmd -> viewModel.executeStudioCommand(cmd) },
            onClearConsole = { viewModel.clearStudioConsole() },
            onCreateFile = { name, body -> viewModel.createStudioFile(name, body) },
            onReadFile = { name -> viewModel.readStudioFileIntoConsole(name) },
            onDeleteFile = { name -> viewModel.deleteStudioFile(name) },
        )
    }
}

@Composable
private fun InlinePendingActionCard(
    action: ProposedAgentAction,
    accessibilityConnected: Boolean,
    sensitiveScreen: Boolean,
    reduceMotion: Boolean,
    onApproveExecute: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = when (action.riskLevel) {
        ActionRiskLevel.BLOCKED_SENSITIVE -> DestructiveEdge
        ActionRiskLevel.REQUIRES_CONFIRMATION -> WarningAmber
        ActionRiskLevel.LOW -> CrimsonAccent
    }
    val canRun = !sensitiveScreen &&
        action.riskLevel != ActionRiskLevel.BLOCKED_SENSITIVE &&
        (accessibilityConnected || action.type.isSystemIntentAction || action.type == br.com.cue.agentico.core.AgentActionType.DONE || action.type == br.com.cue.agentico.core.AgentActionType.WAIT)

    Surface(
        color = Color(0xFF2B0610),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.85f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_pending_action_card"),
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
                Text(
                    text = buildString {
                        append("Ação sugerida: ${action.type.labelPt}")
                        if (!action.targetLabel.isNullOrBlank()) append(" · «${action.targetLabel}»")
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LuminousWhite,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(
                    text = action.riskLevel.labelPt,
                    dotColor = accent,
                    animated = false,
                )
            }
            Text(
                text = action.rationalePt,
                style = MaterialTheme.typography.bodySmall,
                color = IceSilver,
            )
            action.riskReasonPt?.let { warn ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(15.dp))
                    Text(warn, style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                }
            }
            if (!canRun && action.riskLevel != ActionRiskLevel.BLOCKED_SENSITIVE && !accessibilityConnected && !action.type.isSystemIntentAction) {
                Text(
                    text = "Ative a Acessibilidade em Sistema para executar toques e rolagem na tela.",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningAmber,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReliefButton3d(
                    label = if (action.riskLevel == ActionRiskLevel.BLOCKED_SENSITIVE) "Bloqueado" else "Executar",
                    icon = Icons.Rounded.TouchApp,
                    kind = if (action.riskLevel == ActionRiskLevel.REQUIRES_CONFIRMATION) ButtonKind.ROUTINE else ButtonKind.CONFIRM,
                    onClick = onApproveExecute,
                    enabled = canRun,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.weight(1f),
                    testTag = "chat_approve_execute_button",
                )
                ActionButton3dCompact(
                    label = "Recusar",
                    icon = Icons.Rounded.Close,
                    tint = DestructiveEdge,
                    reduceMotion = reduceMotion,
                    onClick = onDismiss,
                    modifier = Modifier.width(108.dp),
                    testTag = "chat_dismiss_action_button",
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
) {
    val bgColor = when (message.role) {
        MessageRole.USER -> Color(0xFF330C16)
        MessageRole.ASSISTANT -> Color(0xFF21070E)
        MessageRole.SYSTEM -> Color(0xFF450E15)
    }
    val label = when (message.role) {
        MessageRole.USER -> "Você"
        MessageRole.ASSISTANT -> "Assistente"
        MessageRole.SYSTEM -> "Aviso"
    }
    val timeLabel = remember(message.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(message.timestampMs))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = bgColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (message.isLocalNotice) WarningAmber.copy(alpha = 0.55f) else CrimsonAccent.copy(alpha = 0.38f),
        ),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (message.isLocalNotice) WarningAmber else AccentCyan,
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel,
                    )
                    if (message.isLocalNotice) {
                        Surface(
                            color = Color(0xFF421208),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.8.dp, WarningAmber.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = "Aviso local",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Row {
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar resposta", modifier = Modifier.size(16.dp), tint = IceSilver)
                    }
                    if (message.role == MessageRole.ASSISTANT) {
                        IconButton(onClick = onSpeak) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Ouvir resposta", modifier = Modifier.size(16.dp), tint = ConfirmEmerald)
                        }
                    }
                }
            }
            if (message.attachments.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 6.dp),
                ) {
                    items(message.attachments, key = { it.id }) { att ->
                        val thumb = remember(att.id) {
                            ImageAttachmentEncoder.decodeThumbnail(att.base64Data, maxEdgePx = 220)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.55f)),
                            color = Color(0xFF1A050A),
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = att.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 88.dp, height = 66.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(width = 88.dp, height = 66.dp)
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = att.sizeKbLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSteel,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(message.text, style = MaterialTheme.typography.bodySmall, color = LuminousWhite)
            message.telemetry?.let { tel ->
                Spacer(modifier = Modifier.height(4.dp))
                val tokInfo = if (tel.promptTokens != null || tel.completionTokens != null) {
                    " · ${tel.promptTokens ?: "?"}+${tel.completionTokens ?: "?"} tok"
                } else {
                    ""
                }
                val durInfo = tel.durationMs?.let { " · ${it}ms" }.orEmpty()
                val effInfo = tel.effectiveReasoning?.labelPt ?: "padrão"
                Text(
                    text = "${tel.providerLabel} · pedido: ${tel.requestedReasoning.labelPt} / efetivo: $effInfo$tokInfo$durInfo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
            }
        }
    }
}

private fun visualStateColor(state: AssistantVisualState): Color = when (state) {
    AssistantVisualState.IDLE -> CrimsonAccent
    AssistantVisualState.LISTENING -> Color(0xFFFF385C)
    AssistantVisualState.TRANSCRIBING -> WarningAmber
    AssistantVisualState.THINKING -> AccentCyan
    AssistantVisualState.EXECUTING -> ConfirmEmerald
    AssistantVisualState.WAITING_APPROVAL -> WarningAmber
    AssistantVisualState.SPEAKING -> CrimsonAccent
    AssistantVisualState.PAUSED -> MutedSteel
    AssistantVisualState.CANCELLED -> Color(0xFF7D636C)
    AssistantVisualState.COMPLETED -> ConfirmEmerald
    AssistantVisualState.ERROR -> DestructiveEdge
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Resposta do Assistente", text))
}

private fun shareTranscript(context: Context, messages: List<ChatMessage>) {
    val formatter = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
    val transcript = buildString {
        appendLine("AnyClick Agent — Transcrição da Conversa")
        appendLine()
        messages.forEach { msg ->
            val who = when (msg.role) {
                MessageRole.USER -> "Você"
                MessageRole.ASSISTANT -> "AnyClick Agent"
                MessageRole.SYSTEM -> "Aviso local"
            }
            appendLine("[${formatter.format(Date(msg.timestampMs))}] $who:")
            if (msg.attachments.isNotEmpty()) {
                appendLine("Imagens: ${msg.attachments.size}")
            }
            appendLine(msg.text)
            appendLine()
        }
    }
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "AnyClick Agent — Conversa")
            putExtra(Intent.EXTRA_TEXT, transcript)
        }
        context.startActivity(
            Intent.createChooser(intent, "Exportar conversa").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: ImageAttachment,
    onRemove: () -> Unit,
) {
    val thumb = remember(attachment.id) {
        ImageAttachmentEncoder.decodeThumbnail(attachment.base64Data, maxEdgePx = 160)
    }
    Surface(
        color = Color(0xFF28070F),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.6f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = attachment.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF3E0A16)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = attachment.label,
                        tint = CrimsonAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = "${attachment.widthPx}×${attachment.heightPx}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LuminousWhite,
                )
                Text(
                    text = attachment.sizeKbLabel(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_attachment_${attachment.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remover imagem",
                    tint = IceSilver,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

