package br.com.cue.agentico.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.ScreenCaptureOutcome
import br.com.cue.agentico.ScreenShareBridge
import br.com.cue.agentico.ScreenShareSnapshot
import br.com.cue.agentico.core.AgenticExecutionRecord
import br.com.cue.agentico.core.GroundedScreenSnapshot
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.ProposedAgentAction
import br.com.cue.agentico.core.ScreenAnalysisMode
import br.com.cue.agentico.core.ScreenQualityPreset
import br.com.cue.agentico.core.ScreenReadingInsight
import br.com.cue.agentico.core.UiElementSnapshot
import br.com.cue.agentico.system.ImageAttachmentEncoder
import br.com.cue.agentico.ui.model.ButtonKind
import br.com.cue.agentico.ui.theme.CrimsonBright
import br.com.cue.agentico.ui.theme.CrimsonGlow
import br.com.cue.agentico.ui.theme.CrimsonPrimary
import br.com.cue.agentico.ui.theme.IceSilver
import br.com.cue.agentico.ui.theme.LuminousWhite
import br.com.cue.agentico.ui.theme.MutedSteel
import br.com.cue.agentico.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Estúdio 3D do Copiloto de Tela (MediaProjection oficial + análise inteligente em tempo real).
 * Oferece preview volátil em memória, detecção de mudança visual, 5 modos especializados,
 * 3 níveis de nitidez (960/1280/1440px), pergunta rápida e leitura estruturada.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenShareVisionCard(
    snapshot: ScreenShareSnapshot,
    providerSupportsVision: Boolean,
    providerLabel: String,
    sensitiveScreen: Boolean,
    isGenerating: Boolean,
    autoReadingEnabled: Boolean,
    intervalSeconds: Int,
    includeAppContext: Boolean,
    skipUnchangedFrames: Boolean,
    analysisMode: ScreenAnalysisMode,
    qualityPreset: ScreenQualityPreset,
    customQuestion: String,
    speakReplies: Boolean,
    latestInsight: ScreenReadingInsight?,
    latestReadingText: String?,
    agenticGoal: String,
    accessibilityConnected: Boolean,
    fuseAccessibilityTree: Boolean,
    autoVerifyAfterAction: Boolean,
    groundedSnapshot: GroundedScreenSnapshot?,
    pendingAction: ProposedAgentAction?,
    actionHistory: List<AgenticExecutionRecord>,
    reduceMotion: Boolean,
    onRequestStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onToggleAutoReading: (Boolean) -> Unit,
    onSelectInterval: (Int) -> Unit,
    onToggleIncludeAppContext: (Boolean) -> Unit,
    onToggleSkipUnchanged: (Boolean) -> Unit,
    onSelectAnalysisMode: (ScreenAnalysisMode) -> Unit,
    onSelectQualityPreset: (ScreenQualityPreset) -> Unit,
    onCustomQuestionChange: (String) -> Unit,
    onToggleSpeakReplies: (Boolean) -> Unit,
    onAnalyzeScreenFrame: (ImageAttachment, Float?, Boolean, String?) -> Unit,
    onSpeakInsight: (String) -> Unit,
    onOpenConversation: () -> Unit,
    onAgenticGoalChange: (String) -> Unit,
    onToggleFuseTree: (Boolean) -> Unit,
    onToggleAutoVerify: (Boolean) -> Unit,
    onRefreshElements: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onApproveExecute: () -> Unit,
    onDismissAction: () -> Unit,
    onQuickSelectElement: (UiElementSnapshot) -> Unit,
    onStatusError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var countdownSec by remember { mutableIntStateOf(intervalSeconds) }
    var manualTrigger by remember { mutableIntStateOf(0) }
    var manualQuestionOverride by remember { mutableStateOf<String?>(null) }
    var lastSkipMessage by remember { mutableStateOf<String?>(null) }

    suspend fun captureAndSendScreen(manual: Boolean, questionOverride: String? = null) {
        if (!snapshot.active || isGenerating || sensitiveScreen) return
        if (!providerSupportsVision) {
            onStatusError("O provedor $providerLabel não suporta leitura visual.")
            return
        }
        val outcome = withContext(Dispatchers.IO) {
            ScreenShareBridge.captureForAnalysis(
                manualTrigger = manual,
                skipUnchanged = skipUnchangedFrames,
            )
        }
        when (outcome) {
            is ScreenCaptureOutcome.Ready -> {
                lastSkipMessage = null
                onAnalyzeScreenFrame(
                    outcome.attachment,
                    outcome.changePercent,
                    speakReplies,
                    questionOverride,
                )
            }
            is ScreenCaptureOutcome.Unchanged -> {
                val pct = outcome.changePercent.roundToInt()
                lastSkipMessage = "Tela estável ($pct% mudou) — envio pulado para economizar tokens."
            }
            ScreenCaptureOutcome.BlankScreen -> {
                lastSkipMessage = "Transição em branco/preta detectada — aguardando tela estável."
            }
            ScreenCaptureOutcome.NoFrameYet -> {
                onStatusError("Aguardando primeiro quadro da tela compartilhada — tente novamente.")
            }
        }
    }

    LaunchedEffect(manualTrigger) {
        if (manualTrigger > 0) {
            val q = manualQuestionOverride
            manualQuestionOverride = null
            captureAndSendScreen(manual = true, questionOverride = q)
        }
    }

    val currentIsGenerating by rememberUpdatedState(isGenerating)

    LaunchedEffect(
        autoReadingEnabled,
        intervalSeconds,
        snapshot.active,
        sensitiveScreen,
        skipUnchangedFrames,
    ) {
        if (!autoReadingEnabled || intervalSeconds <= 0 || !snapshot.active || sensitiveScreen) {
            countdownSec = intervalSeconds
            return@LaunchedEffect
        }
        var remaining = intervalSeconds
        while (autoReadingEnabled && snapshot.active && !sensitiveScreen) {
            countdownSec = remaining
            delay(1_000L)
            remaining -= 1
            if (remaining <= 0) {
                if (!currentIsGenerating) {
                    captureAndSendScreen(manual = false)
                }
                remaining = intervalSeconds
            }
        }
    }

    val scanProgress = if (!reduceMotion && snapshot.active && (isGenerating || autoReadingEnabled)) {
        val transition = rememberInfiniteTransition(label = "screen_scan_hud")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isGenerating) 1400 else 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "screen_scan_y",
        ).value
    } else {
        -1f
    }

    SculptedPanel(
        modifier = modifier,
        highlightBorder = if (snapshot.active) CrimsonBright else CrimsonPrimary.copy(alpha = 0.65f),
    ) {
        // Cabeçalho com telemetria ao vivo
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    color = if (snapshot.active) Color(0xFF420A16) else Color(0xFF21070E),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (snapshot.active) CrimsonBright.copy(alpha = 0.8f) else CrimsonPrimary.copy(alpha = 0.35f),
                    ),
                ) {
                    Icon(
                        imageVector = if (snapshot.active) Icons.Rounded.ScreenShare else Icons.Rounded.StopScreenShare,
                        contentDescription = null,
                        tint = if (snapshot.active) CrimsonBright else MutedSteel,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Copiloto de Tela",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LuminousWhite,
                    )
                    Text(
                        text = when {
                            snapshot.active && isGenerating ->
                                "Analisando (${analysisMode.labelPt}) · ${qualityPreset.labelPt}"
                            snapshot.active && autoReadingEnabled && intervalSeconds > 0 ->
                                "AO VIVO · ${snapshot.widthPx}×${snapshot.heightPx} · próximo em ${countdownSec}s"
                            snapshot.active ->
                                "${snapshot.widthPx}×${snapshot.heightPx} · ${snapshot.captureCount} leitura(s) · ${snapshot.skippedStaticCount} pulada(s)"
                            else ->
                                "MediaProjection oficial · leitura com contexto inteligente"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.active) CrimsonBright else IceSilver,
                    )
                }
            }
            StatusPill(
                text = when {
                    isGenerating && snapshot.active -> "Lendo"
                    snapshot.active -> "Ativo"
                    else -> "Parado"
                },
                dotColor = if (snapshot.active) CrimsonBright else MutedSteel,
                animated = !reduceMotion && snapshot.active,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (sensitiveScreen) {
            InsetWell3d(borderColor = WarningAmber.copy(alpha = 0.7f)) {
                Text(
                    text = "Compartilhamento suspenso automaticamente em tela sensível (fail-closed).",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber,
                )
            }
        } else {
            if (!providerSupportsVision) {
                InsetWell3d(borderColor = WarningAmber.copy(alpha = 0.55f)) {
                    Text(
                        text = "O provedor $providerLabel é somente texto. Troque para OpenAI, Gemini API, OpenRouter ou Groq em Config.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmber,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Preview 3D da última tela capturada + medidor de mudança visual
            AnimatedVisibility(visible = snapshot.active) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val previewBitmap = remember(snapshot.lastFramePreviewB64) {
                        snapshot.lastFramePreviewB64?.let {
                            ImageAttachmentEncoder.decodeThumbnail(it, maxEdgePx = 220)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        color = Color(0xFF140307),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.2.dp,
                            if (isGenerating) CrimsonBright else CrimsonPrimary.copy(alpha = 0.65f),
                        ),
                        shadowElevation = 10.dp,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawWithContent {
                                    drawContent()
                                    if (scanProgress >= 0f) {
                                        val y = size.height * scanProgress
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    CrimsonGlow.copy(alpha = 0.28f),
                                                    Color.Transparent,
                                                ),
                                                startY = (y - 26f).coerceAtLeast(0f),
                                                endY = (y + 26f).coerceAtMost(size.height),
                                            ),
                                        )
                                        drawLine(
                                            color = CrimsonBright.copy(alpha = 0.9f),
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = 2.5f,
                                        )
                                    }
                                },
                        ) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap.asImageBitmap(),
                                    contentDescription = "Prévia da tela compartilhada",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color(0x880B0104),
                                                    Color.Transparent,
                                                    Color(0xBB0B0104),
                                                ),
                                            ),
                                        ),
                                )
                                if (pendingAction?.normX != null && pendingAction.normY != null) {
                                    TargetReticleOverlay(
                                        normX = pendingAction.normX,
                                        normY = pendingAction.normY,
                                        label = pendingAction.targetLabel,
                                        reduceMotion = reduceMotion,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = CrimsonBright,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Sincronizando quadro da tela...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IceSilver,
                                    )
                                }
                            }

                            // Badges superiores (nitidez + tamanho)
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TelemetryBadge(
                                    text = qualityPreset.labelPt,
                                    highlight = true,
                                )
                                if (snapshot.lastFrameBytes > 0) {
                                    TelemetryBadge(text = "${(snapshot.lastFrameBytes / 1024).coerceAtLeast(1)} KB")
                                }
                            }

                            // Badge inferior (delta visual)
                            snapshot.lastChangePercent?.let { pct ->
                                TelemetryBadge(
                                    text = "Δ ${pct.roundToInt()}% visual",
                                    highlight = pct >= 3f,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp),
                                )
                            }
                            if (isGenerating) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp)
                                        .background(Color(0xCC21040B), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.8.dp,
                                        color = CrimsonBright,
                                    )
                                    Text(
                                        text = "IA lendo...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LuminousWhite,
                                    )
                                }
                            }
                        }
                    }

                    // Barra de mudança visual
                    val deltaFraction = ((snapshot.lastChangePercent ?: 0f) / 100f).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Alteração desde a última leitura",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteel,
                            )
                            Text(
                                text = snapshot.lastChangePercent?.let { "${it.roundToInt()}%" } ?: "aguardando",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (deltaFraction >= 0.03f) CrimsonBright else IceSilver,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color(0xFF2B0810)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(deltaFraction.coerceAtLeast(0.02f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(CrimsonPrimary, CrimsonBright),
                                        ),
                                    ),
                            )
                        }
                    }

                    lastSkipMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = IceSilver,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }

            // Botão principal iniciar/parar compartilhamento
            ReliefButton3d(
                label = if (snapshot.active) "Parar compartilhamento de tela" else "Compartilhar tela agora",
                subtitle = if (snapshot.active) "Encerra captura e limpa memória imediatamente" else "Diálogo oficial do Android · nitidez ${qualityPreset.labelPt}",
                icon = if (snapshot.active) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                kind = if (snapshot.active) ButtonKind.DESTRUCTIVE else ButtonKind.CONFIRM,
                onClick = {
                    if (snapshot.active) onStopScreenShare() else onRequestStartScreenShare()
                },
                enabled = providerSupportsVision || snapshot.active,
                reduceMotion = reduceMotion,
                modifier = Modifier.fillMaxWidth(),
                testTag = "screen_share_toggle_service_button",
            )

            // Controles ao vivo quando ativo
            if (snapshot.active) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReliefButton3d(
                        label = if (autoReadingEnabled) "Pausar leitura" else "Ler contínuo",
                        icon = if (autoReadingEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        kind = if (autoReadingEnabled) ButtonKind.DESTRUCTIVE else ButtonKind.ROUTINE,
                        onClick = { onToggleAutoReading(!autoReadingEnabled) },
                        enabled = intervalSeconds > 0 && providerSupportsVision,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f),
                        testTag = "screen_share_auto_toggle_button",
                    )
                    ActionButton3dCompact(
                        label = "Ler agora",
                        icon = Icons.Rounded.ScreenShare,
                        tint = CrimsonBright,
                        enabled = !isGenerating && providerSupportsVision,
                        reduceMotion = reduceMotion,
                        onClick = {
                            manualQuestionOverride = null
                            manualTrigger++
                        },
                        modifier = Modifier.width(124.dp),
                        testTag = "screen_share_capture_now_button",
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Intervalo automático",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(0 to "Manual", 3 to "3s", 5 to "5s", 8 to "8s", 12 to "12s").forEach { (sec, label) ->
                        FilterChip(
                            selected = intervalSeconds == sec,
                            onClick = { onSelectInterval(sec) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary.copy(alpha = 0.28f),
                                selectedLabelColor = LuminousWhite,
                            ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Foco da IA (${analysisMode.shortHintPt})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = IceSilver,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ScreenAnalysisMode.entries.forEach { mode ->
                    FilterChip(
                        selected = analysisMode == mode,
                        onClick = { onSelectAnalysisMode(mode) },
                        leadingIcon = {
                            Icon(
                                imageVector = modeIcon(mode),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        label = { Text(mode.labelPt) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonPrimary.copy(alpha = 0.34f),
                            selectedLabelColor = LuminousWhite,
                        ),
                        modifier = Modifier.testTag("screen_mode_${mode.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Nitidez da captura (${qualityPreset.subtitlePt})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = IceSilver,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ScreenQualityPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = qualityPreset == preset,
                        onClick = { onSelectQualityPreset(preset) },
                        label = { Text(preset.labelPt) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonBright.copy(alpha = 0.25f),
                            selectedLabelColor = LuminousWhite,
                        ),
                        modifier = Modifier.testTag("screen_quality_${preset.name.lowercase()}"),
                    )
                }
            }

            // Pergunta rápida sobre a tela
            if (snapshot.active) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = customQuestion,
                        onValueChange = onCustomQuestionChange,
                        placeholder = { Text("Perguntar algo sobre a tela...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("screen_custom_question_input"),
                    )
                    if (customQuestion.isNotBlank()) {
                        IconButton(onClick = { onCustomQuestionChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpar pergunta",
                                tint = IceSilver,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            manualQuestionOverride = customQuestion.takeIf { it.isNotBlank() }
                            manualTrigger++
                        },
                        enabled = !isGenerating && providerSupportsVision,
                        modifier = Modifier.testTag("screen_ask_now_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Analisar com pergunta",
                            tint = if (!isGenerating && providerSupportsVision) CrimsonBright else MutedSteel,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        "Qual botão clico agora?",
                        "Tem algum erro aqui?",
                        "Resuma esta tela em 2 linhas",
                    ).forEach { quick ->
                        Surface(
                            color = Color(0xFF28070F),
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = !isGenerating && providerSupportsVision) {
                                    onCustomQuestionChange(quick)
                                    manualQuestionOverride = quick
                                    manualTrigger++
                                },
                        ) {
                            Text(
                                text = quick,
                                style = MaterialTheme.typography.labelSmall,
                                color = IceSilver,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            snapshot.lastError?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningAmber,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            AgenticActionSection(
                goalText = agenticGoal,
                accessibilityConnected = accessibilityConnected,
                fuseAccessibilityTree = fuseAccessibilityTree,
                autoVerifyAfterAction = autoVerifyAfterAction,
                groundedSnapshot = groundedSnapshot,
                pendingAction = pendingAction,
                actionHistory = actionHistory,
                sensitiveScreen = sensitiveScreen,
                reduceMotion = reduceMotion,
                onGoalChange = onAgenticGoalChange,
                onToggleFuseTree = onToggleFuseTree,
                onToggleAutoVerify = onToggleAutoVerify,
                onRefreshElements = onRefreshElements,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onApproveExecute = onApproveExecute,
                onDismissAction = onDismissAction,
                onQuickSelectElement = onQuickSelectElement,
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Pular telas iguais (economiza tokens)",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceSilver,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = skipUnchangedFrames,
                    onCheckedChange = onToggleSkipUnchanged,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Incluir estado do AnyClick Agent (copiloto)",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceSilver,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = includeAppContext,
                    onCheckedChange = onToggleIncludeAppContext,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Ler resposta em voz alta (TTS limpo)",
                    style = MaterialTheme.typography.labelMedium,
                    color = IceSilver,
                )
                Switch(
                    checked = speakReplies,
                    onCheckedChange = onToggleSpeakReplies,
                )
            }

            // Card estruturado da última leitura do copiloto
            val fallbackText = latestReadingText?.takeIf { it.isNotBlank() }
            if (latestInsight != null || fallbackText != null) {
                Spacer(modifier = Modifier.height(8.dp))
                InsetWell3d(borderColor = CrimsonBright.copy(alpha = 0.55f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "LEITURA DO COPILOTO",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CrimsonBright,
                            )
                            latestInsight?.changePercent?.let { pct ->
                                Text(
                                    text = "Δ ${pct.roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSteel,
                                )
                            }
                        }

                        if (latestInsight != null && latestInsight.hasStructuredSections) {
                            latestInsight.screenLabel?.let {
                                InsightRow(label = "TELA", value = it, accent = LuminousWhite)
                            }
                            latestInsight.changeSummary?.let {
                                InsightRow(label = "MUDANÇA", value = it, accent = IceSilver)
                            }
                            latestInsight.nextAction?.let {
                                InsightRow(label = "PRÓXIMO PASSO", value = it, accent = CrimsonBright)
                            }
                            latestInsight.alertWarning?.let {
                                Surface(
                                    color = Color(0xFF3E1207),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = WarningAmber,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WarningAmber,
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = latestInsight?.rawText ?: fallbackText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = LuminousWhite,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ActionButton3dCompact(
                                label = "Ouvir",
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                tint = CrimsonBright,
                                reduceMotion = reduceMotion,
                                onClick = {
                                    val spoken = latestInsight?.toSpeechText() ?: fallbackText.orEmpty()
                                    if (spoken.isNotBlank()) onSpeakInsight(spoken)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ActionButton3dCompact(
                                label = "Copiar",
                                icon = Icons.Rounded.ContentCopy,
                                tint = IceSilver,
                                reduceMotion = reduceMotion,
                                onClick = {
                                    val raw = latestInsight?.rawText ?: fallbackText.orEmpty()
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Leitura da Tela", raw))
                                    Toast.makeText(context, "Leitura copiada.", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ActionButton3dCompact(
                                label = "Chat",
                                icon = Icons.Rounded.ChatBubbleOutline,
                                tint = IceSilver,
                                reduceMotion = reduceMotion,
                                onClick = onOpenConversation,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightRow(label: String, value: String, accent: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent.copy(alpha = 0.85f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = LuminousWhite,
        )
    }
}

@Composable
private fun TelemetryBadge(
    text: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = if (highlight) Color(0xCC4B0A18) else Color(0xCC1B040A),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            0.8.dp,
            if (highlight) CrimsonBright.copy(alpha = 0.85f) else CrimsonPrimary.copy(alpha = 0.5f),
        ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = LuminousWhite,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

private fun modeIcon(mode: ScreenAnalysisMode) = when (mode) {
    ScreenAnalysisMode.COPILOT -> Icons.Rounded.AutoAwesome
    ScreenAnalysisMode.OCR_TEXT -> Icons.Rounded.DocumentScanner
    ScreenAnalysisMode.UI_DEBUG -> Icons.Rounded.BugReport
    ScreenAnalysisMode.EXPLAIN_SCREEN -> Icons.Rounded.TipsAndUpdates
    ScreenAnalysisMode.SECURITY_CHECK -> Icons.Rounded.Shield
}
