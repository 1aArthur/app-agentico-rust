package br.com.cue.agentico.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.BatchSize
import br.com.cue.agentico.core.GestureEvent
import br.com.cue.agentico.core.GestureKind
import br.com.cue.agentico.core.GestureOption
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.SensitiveSignal
import br.com.cue.agentico.core.SpecConstants
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.core.TimingSpec
import br.com.cue.agentico.ui.components.ActionButton3dCompact
import br.com.cue.agentico.ui.components.InsetWell3d
import br.com.cue.agentico.ui.components.ReliefButton3d
import br.com.cue.agentico.ui.components.SculptedPanel
import br.com.cue.agentico.ui.components.SectionHeader
import br.com.cue.agentico.ui.components.StaggeredEntrance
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsZoneScreen(
    state: AgentUiState,
    viewModel: AgentViewModel,
    contentPadding: PaddingValues,
) {
    var apiKeyDraft by remember { mutableStateOf("") }
    var scopePackage by remember { mutableStateOf("br.example.app") }
    var scopeTool by remember { mutableStateOf("open_screen_by_documented_intent") }
    var scopeDestination by remember { mutableStateOf("br.example.app/settings") }
    val density = LocalDensity.current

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
                text = "Zona 2 · Configurações",
                style = MaterialTheme.typography.headlineSmall,
                color = LuminousWhite,
            )
            Text(
                text = "Ajustes antes da tarefa — todos com fonte única na especificação",
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel,
            )
        }

        // Esforço / Raciocínio
        item {
            val res = state.reasoningResolution
            StaggeredEntrance(index = 0, reduceMotion = state.reduceMotion) {
            SculptedPanel {
                SectionHeader(
                    title = "Esforço de raciocínio",
                    subtitle = "Auto (dinâmico), Baixo, Médio, Alto ou Máximo · custo nunca reduz ou bloqueia",
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ReasoningLevel.entries.forEach { level ->
                        FilterChip(
                            selected = state.reasoning == level,
                            onClick = { viewModel.setReasoning(level) },
                            label = { Text(level.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = AccentCyan,
                            ),
                            modifier = Modifier.testTag("reasoning_${level.effortParam}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (state.reasoning == ReasoningLevel.AUTO) {
                        "${res.uiLabel} · o modelo decide dinamicamente a profundidade (sem parâmetro fixo)"
                    } else {
                        "${res.uiLabel} · budget ${state.reasoning.thinkingBudgetTokens} tok · até ${state.reasoning.maxPlanSteps} passos · ${state.reasoning.selfChecks} autoverificações · ${state.reasoning.maxRetriesTotal} tentativas totais"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = IceSilver,
                )
            }
            }
        }

        // Timing + Reduzir Movimento + Tela Sensível
        item {
            val protected = TimingSpec.protectedTimes(state.timing)
            val profile = TimingSpec.profile(state.timing)
            SculptedPanel {
                SectionHeader(
                    title = "Timing visual e acessibilidade",
                    subtitle = "Fast nunca acelera tempos protegidos; prévia de 10s com retorno fácil",
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.timing == mode,
                            onClick = { viewModel.setTiming(mode) },
                            label = { Text(mode.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (mode == TimingMode.FAST) WarningAmber.copy(alpha = 0.22f) else AccentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = if (mode == TimingMode.FAST) WarningAmber else AccentCyan,
                            ),
                            modifier = Modifier.testTag("timing_${mode.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Animação de toque: ${profile.pressAnimationMs}ms · Hold protegido: ${protected.holdToConfirmMs}ms · Undo: ${protected.undoWindowMs}ms · Confirmação: ${protected.confirmationWindowMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = IceSilver,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reduzir movimento",
                            style = MaterialTheme.typography.titleSmall,
                            color = LuminousWhite,
                        )
                        Text(
                            text = "Mantém relevo 3D estático — vence qualquer animação",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                    Switch(
                        checked = state.reduceMotion,
                        onCheckedChange = { viewModel.setReduceMotion(it) },
                        modifier = Modifier.testTag("reduce_motion_switch"),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = PanelEdgeLight.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Testar suspensão fail-closed (sinais sensíveis):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        SensitiveSignal.LOGIN_SCREEN,
                        SensitiveSignal.PAYMENT_CHECKOUT_SCREEN,
                        SensitiveSignal.PASSWORD_FIELD,
                        SensitiveSignal.OTP_2FA_CODE_FIELD,
                    ).forEach { signal ->
                        FilterChip(
                            selected = signal in state.sensitiveSignals,
                            onClick = { viewModel.toggleSensitiveSignal(signal) },
                            label = { Text(signal.labelPt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WarningAmber.copy(alpha = 0.25f),
                                selectedLabelColor = WarningAmber,
                            ),
                        )
                    }
                }
            }
        }

        // Ações por tarefa (lote) + Limite operacional
        item {
            SculptedPanel {
                SectionHeader(
                    title = "Ações por tarefa (lote)",
                    subtitle = "Lote efetivo limitado por maxPlanSteps (${state.reasoning.maxPlanSteps})",
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpecConstants.BATCH_OPTIONS.forEach { n ->
                        FilterChip(
                            selected = state.batchSize == BatchSize.Finite(n),
                            onClick = { viewModel.setBatchSize(BatchSize.Finite(n)) },
                            label = { Text("$n") },
                            modifier = Modifier.testTag("batch_$n"),
                        )
                    }
                    FilterChip(
                        selected = state.batchSize == BatchSize.InfiniteLocalOnly,
                        onClick = { viewModel.setBatchSize(BatchSize.InfiniteLocalOnly) },
                        label = { Text("∞ local") },
                        modifier = Modifier.testTag("batch_infinite"),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Limite operacional anti-loop (não financeiro):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(262_144L to "256k", 524_288L to "512k", 1_048_576L to "1M", null to "Sem limite").forEach { (limit, lbl) ->
                        FilterChip(
                            selected = state.operationalTokenLimit == limit,
                            onClick = { viewModel.setOperationalTokenLimit(limit) },
                            label = { Text(lbl) },
                        )
                    }
                }
            }
        }

        // Aprovação e Escopos delimitados
        item {
            SculptedPanel {
                SectionHeader(
                    title = "Aprovação e escopos",
                    subtitle = "Média e Full nunca são consentimento global",
                    trailing = {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = AccentCyan)
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApprovalLevel.entries.forEach { level ->
                        FilterChip(
                            selected = state.approval == level,
                            onClick = { viewModel.setApprovalLevel(level) },
                            label = { Text(level.labelPt) },
                            modifier = Modifier.testTag("approval_${level.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.approval.summaryPt,
                    style = MaterialTheme.typography.bodySmall,
                    color = IceSilver,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = scopePackage,
                    onValueChange = { scopePackage = it },
                    label = { Text("Pacote") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = scopeDestination,
                    onValueChange = { scopeDestination = it },
                    label = { Text("Destino") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = scopeTool,
                    onValueChange = { scopeTool = it },
                    label = { Text("Ferramenta tipada") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                ActionButton3dCompact(
                    label = "Conceder escopo por 15 min",
                    onClick = {
                        viewModel.grantScopedApproval(
                            packageName = scopePackage,
                            toolId = scopeTool,
                            destination = scopeDestination,
                            dataClass = "public_ui_state",
                            durationMinutes = 15,
                        )
                    },
                    tint = AccentCyan,
                    reduceMotion = state.reduceMotion,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "grant_scope_button",
                )

                if (state.scopes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    state.scopes.forEach { scope ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            color = PanelSurfacePress,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PanelEdgeLight.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scope.packageName, style = MaterialTheme.typography.labelMedium, color = LuminousWhite)
                                    Text("${scope.toolId} → ${scope.destination}", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.revokeScope(scope) },
                                    border = BorderStroke(1.dp, DestructiveEdge.copy(alpha = 0.6f)),
                                ) {
                                    Text("Revogar", color = DestructiveEdge)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ReliefButton3d(
                        label = "Revogar todos os escopos",
                        icon = Buttons3dCatalog.iconFor("revoke_all"),
                        kind = ButtonKind.DESTRUCTIVE,
                        onClick = { viewModel.revokeAllScopes() },
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "revoke_all_scopes_button",
                    )
                }
            }
        }

        // Gesto de interrupção
        item {
            var dragDistancePx by remember { mutableFloatStateOf(0f) }
            var dragStartMs by remember { mutableLongStateOf(0L) }
            SculptedPanel {
                SectionHeader(
                    title = "Gesto de interrupção",
                    subtitle = state.gesture.descriptionPt,
                    trailing = { Icon(Icons.Rounded.Gesture, contentDescription = null, tint = AccentCyan) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    GestureOption.entries.forEach { opt ->
                        FilterChip(
                            selected = state.gesture == opt,
                            onClick = { viewModel.setGestureOption(opt) },
                            label = { Text(opt.labelPt) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                InsetWell3d(
                    modifier = Modifier
                        .height(74.dp)
                        .pointerInput(state.overlayState, state.sensitiveScreen, state.gesture) {
                            detectTapGestures {
                                viewModel.testGestureEvent(
                                    GestureEvent(
                                        kind = GestureKind.TAP,
                                        displacementDp = 0f,
                                        durationMs = 80L,
                                        predominantlyHorizontal = false,
                                        isRealPhysicalTouch = true,
                                        isSyntheticFromAgent = false,
                                        sessionActive = state.overlayState == OverlayState.EXECUTING,
                                        onSensitiveScreen = state.sensitiveScreen,
                                    ),
                                )
                            }
                        }
                        .pointerInput(state.overlayState, state.sensitiveScreen, state.gesture) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragDistancePx = 0f
                                    dragStartMs = System.currentTimeMillis()
                                },
                                onHorizontalDrag = { _, delta -> dragDistancePx += delta },
                                onDragEnd = {
                                    val dpMove = with(density) { kotlin.math.abs(dragDistancePx).toDp().value }
                                    val dur = System.currentTimeMillis() - dragStartMs
                                    val kind = if (dragDistancePx < 0) GestureKind.SWIPE_LEFT else GestureKind.SWIPE_RIGHT
                                    viewModel.testGestureEvent(
                                        GestureEvent(
                                            kind = kind,
                                            displacementDp = dpMove,
                                            durationMs = dur,
                                            predominantlyHorizontal = true,
                                            isRealPhysicalTouch = true,
                                            isSyntheticFromAgent = false,
                                            sessionActive = state.overlayState == OverlayState.EXECUTING,
                                            onSensitiveScreen = state.sensitiveScreen,
                                        ),
                                    )
                                },
                            )
                        },
                    borderColor = AccentCyan.copy(alpha = 0.45f),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.lastGestureOutcome?.let { "Resultado: $it" }
                                ?: "Área 3D de teste: toque ou deslize (ativo durante execução)",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceSilver,
                        )
                    }
                }
            }
        }

        // Provedor e chave (sem IA local / Android Keystore AES-256-GCM)
        item {
            SculptedPanel {
                SectionHeader(
                    title = "Provedor e chave de API",
                    subtitle = "Sem IA local/GGUF · criptografada no Android Keystore",
                    trailing = { Icon(Icons.Rounded.Key, contentDescription = null, tint = AccentCyan) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ProviderKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.provider == kind,
                            onClick = { viewModel.selectProvider(kind) },
                            leadingIcon = if (kind.supportsVision) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.ImageSearch,
                                        contentDescription = "Suporta imagens",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            label = { Text(kind.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.22f),
                                selectedLabelColor = LuminousWhite,
                                selectedLeadingIconColor = AccentCyan,
                            ),
                            modifier = Modifier.testTag("provider_${kind.name.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (state.provider.supportsVision) {
                        "Visão multimodal: suporta imagens (Photo Picker) e câmera em tempo real."
                    } else {
                        "Somente texto — para ler imagens ou câmera ao vivo, selecione OpenAI, Gemini API, OpenRouter ou Groq."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.provider.supportsVision) ConfirmEmerald else WarningAmber,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.assistantConfig.modelId,
                    onValueChange = { viewModel.updateModelId(it) },
                    label = { Text("Modelo (OpenAI-compatible)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val recommendedVision = state.provider.recommendedVisionModel
                if (recommendedVision != null && state.assistantConfig.modelId != recommendedVision) {
                    Spacer(modifier = Modifier.height(6.dp))
                    ActionButton3dCompact(
                        label = "Usar modelo de visão: $recommendedVision",
                        icon = Icons.Rounded.ImageSearch,
                        tint = AccentCyan,
                        reduceMotion = state.reduceMotion,
                        onClick = { viewModel.applyRecommendedVisionModel() },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "apply_vision_model_button",
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Variável de ambiente: ${state.provider.apiKeyEnvVar}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel,
                )
                state.provider.defaultBaseUrl?.let { url ->
                    Text(text = url, style = MaterialTheme.typography.labelSmall, color = IceSilver)
                }
                if (state.provider == ProviderKind.CUSTOM_HTTPS) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.customEndpointInput,
                        onValueChange = { viewModel.updateCustomEndpoint(it) },
                        label = { Text("Endpoint HTTPS customizado") },
                        placeholder = { Text("https://api.example.com/v1") },
                        singleLine = true,
                        isError = state.customEndpointStatus != null && !state.customEndpointValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_endpoint_input"),
                    )
                    state.customEndpointStatus?.let { status ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.customEndpointValid) ConfirmEmerald else DestructiveEdge,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text(if (state.hasApiKey) "Chave salva (${state.apiKeyMasked})" else "Inserir API key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton3dCompact(
                        label = "Mascarar",
                        icon = Icons.Rounded.Visibility,
                        onClick = {
                            viewModel.setProviderApiKey(apiKeyDraft)
                            apiKeyDraft = ""
                        },
                        tint = AccentCyan,
                        reduceMotion = state.reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.hasApiKey) {
                        ActionButton3dCompact(
                            label = "Limpar",
                            onClick = { viewModel.setProviderApiKey("") },
                            tint = DestructiveEdge,
                            reduceMotion = state.reduceMotion,
                            modifier = Modifier.width(104.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = PanelSurfacePress,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = ProviderPolicy.PROVIDER_PROCESSING_NOTICE,
                        style = MaterialTheme.typography.bodySmall,
                        color = IceSilver,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}
