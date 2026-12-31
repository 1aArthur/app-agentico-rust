package br.com.cue.agentico.ui.model

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.cue.agentico.ActionExecutionResult
import br.com.cue.agentico.AgentAccessibilityBridge
import br.com.cue.agentico.AgentControlBridge
import br.com.cue.agentico.AgentObservationSession
import br.com.cue.agentico.OverlayService
import br.com.cue.agentico.ScreenShareBridge
import br.com.cue.agentico.ScreenShareSnapshot
import br.com.cue.agentico.ScreenShareVisionService
import br.com.cue.agentico.core.ActionPreview
import br.com.cue.agentico.core.ActionRequest
import br.com.cue.agentico.core.ActionRiskLevel
import br.com.cue.agentico.core.AgentActionType
import br.com.cue.agentico.core.AgenticExecutionRecord
import br.com.cue.agentico.core.AgenticPlanParser
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.ApprovalPolicy
import br.com.cue.agentico.core.ApprovalScope
import br.com.cue.agentico.core.AssistantDisplayMode
import br.com.cue.agentico.core.AssistantVisualState
import br.com.cue.agentico.core.GroundedScreenSnapshot
import br.com.cue.agentico.core.ProposedAgentAction
import br.com.cue.agentico.core.UiElementSnapshot
import br.com.cue.agentico.core.BatchEvent
import br.com.cue.agentico.core.BatchSize
import br.com.cue.agentico.core.BatchTracker
import br.com.cue.agentico.core.BatchWindow
import br.com.cue.agentico.core.ChatMessage
import br.com.cue.agentico.core.Decision
import br.com.cue.agentico.core.DiagnosticSummary
import br.com.cue.agentico.core.DiagnosticsPolicy
import br.com.cue.agentico.core.EndpointValidationResult
import br.com.cue.agentico.core.FastPreview
import br.com.cue.agentico.core.FloatingAssistantConfig
import br.com.cue.agentico.core.GestureEvent
import br.com.cue.agentico.core.GestureOutcome
import br.com.cue.agentico.core.GesturePolicy
import br.com.cue.agentico.core.GestureOption
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.ModelPrecisionConfig
import br.com.cue.agentico.core.PrecisionPreset
import br.com.cue.agentico.core.StudioConsoleEntry
import br.com.cue.agentico.core.StudioEntryKind
import br.com.cue.agentico.core.StudioFileItem
import br.com.cue.agentico.core.StudioSystemPromptBuilder
import br.com.cue.agentico.core.StudioToolParser
import br.com.cue.agentico.core.VisionAttachmentPolicy
import br.com.cue.agentico.core.OverlayEvent
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import br.com.cue.agentico.core.ReasoningResolution
import br.com.cue.agentico.core.ScreenAnalysisMode
import br.com.cue.agentico.core.ScreenPromptBuilder
import br.com.cue.agentico.core.ScreenQualityPreset
import br.com.cue.agentico.core.ScreenReadingInsight
import br.com.cue.agentico.core.SensitivePolicy
import br.com.cue.agentico.core.SensitiveSignal
import br.com.cue.agentico.core.SkillCatalog
import br.com.cue.agentico.core.SkillCategory
import br.com.cue.agentico.core.SkillManifest
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.system.AgentStudioRuntime
import br.com.cue.agentico.system.ImageAttachmentEncoder
import br.com.cue.agentico.system.ImageEncodeResult
import br.com.cue.agentico.system.OpenAiCompatibleClient
import br.com.cue.agentico.system.PermissionSnapshot
import br.com.cue.agentico.system.PersistedPreferences
import br.com.cue.agentico.system.PreferencesRepository
import br.com.cue.agentico.system.ProviderCallResult
import br.com.cue.agentico.system.SecureKeyStore
import br.com.cue.agentico.system.ShizukuBridge
import br.com.cue.agentico.system.ShizukuSnapshot
import br.com.cue.agentico.system.SystemDiagnosticsReader
import br.com.cue.agentico.system.VoiceController
import br.com.cue.agentico.system.VoiceUiSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class UiState3d {
    ACTIVE,
    SUSPENDED_SENSITIVE,
    STATIC_ACCESSIBILITY,
}

data class PendingConfirmation(
    val id: String,
    val request: ActionRequest,
    val preview: ActionPreview,
    val decision: Decision,
)

data class AgentUiState(
    val overlayState: OverlayState = OverlayState.ANALYZING,
    val timing: TimingMode = TimingMode.MEDIUM,
    val fastPreviewRemainingSec: Int? = null,
    val previousTimingBeforeFast: TimingMode = TimingMode.MEDIUM,
    val reasoning: ReasoningLevel = ReasoningLevel.DEFAULT,
    val approval: ApprovalLevel = ApprovalLevel.DEFAULT,
    val batchSize: BatchSize = BatchSize.DEFAULT,
    val batchTracker: BatchTracker = BatchTracker(BatchWindow.effective(BatchSize.DEFAULT, ReasoningLevel.DEFAULT)),
    val gesture: GestureOption = GestureOption.DEFAULT,
    val lastGestureOutcome: String? = null,
    val reduceMotion: Boolean = false,
    val sensitiveSignals: Set<SensitiveSignal> = emptySet(),
    val operationalTokenLimit: Long? = ReasoningPolicy.OPERATIONAL_TOKEN_LIMIT_DEFAULT,
    val provider: ProviderKind = ProviderKind.OPEN_ROUTER,
    val apiKeyMasked: String? = null,
    val hasApiKey: Boolean = false,
    val customEndpointInput: String = "",
    val customEndpointStatus: String? = null,
    val customEndpointValid: Boolean = false,
    val scopes: List<ApprovalScope> = emptyList(),
    val skills: List<SkillManifest> = SkillCatalog.registry(),
    val selectedSkillCategory: SkillCategory? = null,
    val activeSkillForAssistant: SkillManifest? = null,
    val assistantPromptDraft: String = "",
    val pendingConfirmation: PendingConfirmation? = null,
    val overlayServiceRunning: Boolean = false,
    val permissions: PermissionSnapshot = PermissionSnapshot(overlayGranted = false, accessibilityEnabled = false),
    val diagnostics: DiagnosticSummary? = null,
    val statusBanner: String? = null,
    // Estado do Assistente Flutuante & Visão Multimodal
    val assistantConfig: FloatingAssistantConfig = FloatingAssistantConfig(),
    val messages: List<ChatMessage> = emptyList(),
    val pendingAttachments: List<ImageAttachment> = emptyList(),
    val isEncodingImage: Boolean = false,
    val liveVisionAutoEnabled: Boolean = false,
    val liveVisionIntervalSec: Int = 5,
    val liveVisionSpeakReplies: Boolean = false,
    val screenShareSnapshot: ScreenShareSnapshot = ScreenShareSnapshot(),
    val shizukuSnapshot: ShizukuSnapshot = ShizukuSnapshot(),
    val screenShareAutoEnabled: Boolean = false,
    val includeAppContextInScreenRead: Boolean = true,
    val screenAnalysisMode: ScreenAnalysisMode = ScreenAnalysisMode.COPILOT,
    val screenQualityPreset: ScreenQualityPreset = ScreenQualityPreset.SHARP,
    val screenSkipUnchanged: Boolean = true,
    val screenCustomQuestion: String = "",
    val screenReadingHistory: List<String> = emptyList(),
    val latestScreenInsight: ScreenReadingInsight? = null,
    val agenticGoal: String = "",
    val fuseAccessibilityTree: Boolean = true,
    val autoVerifyAfterAction: Boolean = true,
    val accessibilityConnected: Boolean = false,
    val lastGroundedSnapshot: GroundedScreenSnapshot? = null,
    val pendingProposedAction: ProposedAgentAction? = null,
    val actionHistory: List<AgenticExecutionRecord> = emptyList(),
    val latestLiveVisionText: String? = null,
    val voiceSnapshot: VoiceUiSnapshot = VoiceUiSnapshot(),
    val isGenerating: Boolean = false,
    // Mini Studio do Agente (oculto sob demanda — terminal, precisão e ambiente sandboxed)
    val studioOpen: Boolean = false,
    val precisionConfig: ModelPrecisionConfig = ModelPrecisionConfig(),
    val studioConsoleEntries: List<StudioConsoleEntry> = listOf(
        StudioConsoleEntry(
            id = "boot-studio",
            kind = StudioEntryKind.SYSTEM,
            title = "Ambiente sandboxed pronto",
            body = "Ferramentas reais tipadas em filesDir/agent_workspace (sem shell OS livre). Digite 'help' para listar.",
        ),
    ),
    val studioFiles: List<StudioFileItem> = emptyList(),
    val studioScratchpad: Map<String, String> = emptyMap(),
) {
    val sensitiveScreen: Boolean get() = SensitivePolicy.assess(sensitiveSignals.toList()).suspended

    val effectiveUiState3d: UiState3d
        get() = when {
            sensitiveScreen -> UiState3d.SUSPENDED_SENSITIVE
            reduceMotion -> UiState3d.STATIC_ACCESSIBILITY
            else -> UiState3d.ACTIVE
        }

    val animationEnabled: Boolean get() = effectiveUiState3d == UiState3d.ACTIVE

    val reasoningResolution: ReasoningResolution
        get() = ReasoningPolicy.resolve(reasoning, provider.supportedReasoning)

    val accessibleStatusLabel: String
        get() = when (effectiveUiState3d) {
            UiState3d.SUSPENDED_SENSITIVE -> "Agente suspenso em tela sensível"
            else -> overlayState.labelPt
        }
}

class AgentViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private var fastPreviewJob: Job? = null
    private var requestJob: Job? = null
    private var fastPreview: FastPreview? = null
    private var sessionActive: Boolean = false

    private val prefsRepo = PreferencesRepository(application)
    private val providerClient = OpenAiCompatibleClient()
    private val studioRuntime = AgentStudioRuntime(application)
    private val voiceController: VoiceController

    init {
        val saved = prefsRepo.load()
        val endpointValidation = if (saved.customEndpoint.isNotBlank()) {
            ProviderPolicy.validateCustomEndpoint(saved.customEndpoint)
        } else {
            null
        }
        val endpointValid = when {
            saved.provider != ProviderKind.CUSTOM_HTTPS -> true
            endpointValidation is EndpointValidationResult.Valid -> true
            else -> false
        }
        val endpointStatus = when (endpointValidation) {
            is EndpointValidationResult.Valid -> "HTTPS válido (anti-SSRF aprovado)"
            is EndpointValidationResult.Invalid -> endpointValidation.error.messagePt
            null -> null
        }
        val initialWindow = BatchWindow.effective(saved.batchSize, saved.reasoning)
        val initialSkills = SkillCatalog.registry().map { skill ->
            skill.copy(enabled = skill.id !in saved.disabledSkillIds)
        }
        _uiState.update {
            it.copy(
                reasoning = saved.reasoning,
                timing = saved.timing,
                approval = saved.approval,
                batchSize = saved.batchSize,
                batchTracker = BatchTracker(window = initialWindow),
                gesture = saved.gesture,
                reduceMotion = saved.reduceMotion,
                operationalTokenLimit = saved.operationalTokenLimit,
                provider = saved.provider,
                customEndpointInput = saved.customEndpoint,
                customEndpointValid = endpointValid,
                customEndpointStatus = endpointStatus,
                skills = initialSkills,
                precisionConfig = saved.precisionConfig.normalized(),
                assistantConfig = it.assistantConfig.copy(
                    modelId = saved.modelId,
                    borderWidthDp = saved.borderWidthDp,
                    opacity = saved.opacity,
                    scale = saved.scale,
                    ttsVolume = saved.ttsVolume,
                    ttsLanguageTag = saved.ttsLanguageTag,
                ).normalized(),
            )
        }

        voiceController = VoiceController(
            context = application,
            onFinalTranscript = { transcript ->
                _uiState.update {
                    it.copy(
                        assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.TRANSCRIBING),
                        statusBanner = "Fala convertida em texto.",
                    )
                }
                sendAssistantMessage(transcript, speakReply = true)
            },
            onSpeakingChanged = { speaking ->
                _uiState.update {
                    val nextVisual = when {
                        speaking -> AssistantVisualState.SPEAKING
                        it.isGenerating -> AssistantVisualState.THINKING
                        it.assistantConfig.visualState == AssistantVisualState.SPEAKING -> AssistantVisualState.IDLE
                        else -> it.assistantConfig.visualState
                    }
                    it.copy(assistantConfig = it.assistantConfig.copy(visualState = nextVisual))
                }
            },
            onError = { msg ->
                _uiState.update {
                    it.copy(
                        assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.ERROR),
                        statusBanner = msg,
                    )
                }
            },
        )
        voiceController.setLanguage(saved.ttsLanguageTag)
        loadStoredKeyForProvider(_uiState.value.provider)
        refreshSystemState()
        observeControlBridge()
        observeVoiceSnapshot()
        observeScreenShareBridge()
    }

    private fun observeScreenShareBridge() {
        viewModelScope.launch {
            ScreenShareBridge.state.collect { snap ->
                _uiState.update { current ->
                    current.copy(
                        screenShareSnapshot = snap,
                        screenShareAutoEnabled = if (snap.active) current.screenShareAutoEnabled else false,
                    )
                }
            }
        }
        viewModelScope.launch {
            AgentAccessibilityBridge.connected.collect { connected ->
                _uiState.update { it.copy(accessibilityConnected = connected) }
            }
        }
        viewModelScope.launch {
            AgentAccessibilityBridge.lastSnapshot.collect { snap ->
                if (snap != null) {
                    _uiState.update { it.copy(lastGroundedSnapshot = snap) }
                }
            }
        }
        ShizukuBridge.attach(getApplication())
        viewModelScope.launch {
            ShizukuBridge.state.collect { snap ->
                _uiState.update { state ->
                    val updatedPerms = state.permissions.copy(shizukuGranted = snap.isReady)
                    state.copy(
                        shizukuSnapshot = snap,
                        permissions = updatedPerms,
                        statusBanner = snap.lastMessage?.takeIf { state.shizukuSnapshot.lastMessage != it } ?: state.statusBanner,
                    )
                }
            }
        }
        refreshStudioWorkspace()
    }

    // --- Mini Studio do Agente (Terminal, Precisão e Ambiente) ---

    fun setStudioOpen(open: Boolean) {
        if (open) refreshStudioWorkspace()
        _uiState.update { it.copy(studioOpen = open) }
    }

    fun applyPrecisionPreset(preset: PrecisionPreset) {
        _uiState.update {
            it.copy(
                precisionConfig = it.precisionConfig.copy(
                    temperature = preset.temperature,
                    topP = preset.topP,
                ).normalized(),
                statusBanner = "Precisão do modelo: ${preset.labelPt} (temp ${preset.temperature}).",
            )
        }
        persistPreferences()
    }

    fun updatePrecisionConfig(transform: (ModelPrecisionConfig) -> ModelPrecisionConfig) {
        _uiState.update {
            it.copy(precisionConfig = transform(it.precisionConfig).normalized())
        }
        persistPreferences()
    }

    fun refreshStudioWorkspace() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val files = studioRuntime.listWorkspaceFiles()
            val scratch = studioRuntime.listScratchpad()
            _uiState.update { it.copy(studioFiles = files, studioScratchpad = scratch) }
        }
    }

    fun clearStudioConsole() {
        _uiState.update {
            it.copy(
                studioConsoleEntries = listOf(
                    StudioConsoleEntry(
                        id = UUID.randomUUID().toString(),
                        kind = StudioEntryKind.SYSTEM,
                        title = "Console limpo",
                        body = "Ambiente sandboxed ativo. Digite 'help' para comandos.",
                    ),
                ),
            )
        }
    }

    fun executeStudioCommand(rawInput: String) {
        val parsed = StudioToolParser.parseUserInput(rawInput) ?: return
        if (parsed.toolName == "clear") {
            clearStudioConsole()
            return
        }
        appendStudioEntry(
            StudioConsoleEntry(
                id = UUID.randomUUID().toString(),
                kind = StudioEntryKind.COMMAND,
                title = "$ ${parsed.rawLine}",
                body = "",
            ),
        )
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = studioRuntime.execute(parsed.toolName, parsed.argument)
            appendStudioEntry(
                StudioConsoleEntry(
                    id = UUID.randomUUID().toString(),
                    kind = if (res.ok) StudioEntryKind.RESULT else StudioEntryKind.ERROR,
                    title = if (res.ok) "OK · ${res.toolName}" else "ERRO · ${res.toolName}",
                    body = res.output,
                    durationMs = res.durationMs,
                ),
            )
            refreshStudioWorkspace()
        }
    }

    fun createStudioFile(name: String, content: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = studioRuntime.writeWorkspaceFile(name, content)
            res.fold(
                onSuccess = { msg ->
                    appendStudioEntry(
                        StudioConsoleEntry(
                            id = UUID.randomUUID().toString(),
                            kind = StudioEntryKind.RESULT,
                            title = "Workspace atualizado",
                            body = msg,
                        ),
                    )
                    refreshStudioWorkspace()
                },
                onFailure = { err ->
                    appendStudioEntry(
                        StudioConsoleEntry(
                            id = UUID.randomUUID().toString(),
                            kind = StudioEntryKind.ERROR,
                            title = "Falha ao salvar",
                            body = err.message ?: "Erro ao salvar arquivo.",
                        ),
                    )
                },
            )
        }
    }

    fun deleteStudioFile(name: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = studioRuntime.deleteWorkspaceFile(name)
            res.onSuccess { refreshStudioWorkspace() }
            appendStudioEntry(
                StudioConsoleEntry(
                    id = UUID.randomUUID().toString(),
                    kind = if (res.isSuccess) StudioEntryKind.RESULT else StudioEntryKind.ERROR,
                    title = if (res.isSuccess) "Arquivo removido" else "Erro ao remover",
                    body = res.getOrElse { it.message ?: "Falha ao remover." },
                ),
            )
        }
    }

    fun readStudioFileIntoConsole(name: String) {
        executeStudioCommand("ws_read $name")
    }

    private fun appendStudioEntry(entry: StudioConsoleEntry) {
        _uiState.update {
            it.copy(studioConsoleEntries = (it.studioConsoleEntries + entry).takeLast(60))
        }
    }

    private fun persistPreferences() {
        val s = _uiState.value
        val disabledIds = s.skills.filterNot { it.enabled }.map { it.id }.toSet()
        prefsRepo.save(
            PersistedPreferences(
                reasoning = s.reasoning,
                timing = if (s.timing == TimingMode.FAST) s.previousTimingBeforeFast else s.timing,
                approval = s.approval,
                batchSize = s.batchSize,
                gesture = s.gesture,
                reduceMotion = s.reduceMotion,
                operationalTokenLimit = s.operationalTokenLimit,
                provider = s.provider,
                modelId = s.assistantConfig.modelId.ifBlank { "openai/gpt-4o-mini" },
                customEndpoint = s.customEndpointInput,
                borderWidthDp = s.assistantConfig.borderWidthDp,
                opacity = s.assistantConfig.opacity,
                scale = s.assistantConfig.scale,
                ttsVolume = s.assistantConfig.ttsVolume,
                ttsLanguageTag = s.assistantConfig.ttsLanguageTag,
                disabledSkillIds = disabledIds,
                precisionConfig = s.precisionConfig.normalized(),
            ),
        )
    }

    fun notifyBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun observeVoiceSnapshot() {
        viewModelScope.launch {
            voiceController.state.collect { snap ->
                _uiState.update { current ->
                    val nextVisual = when {
                        snap.isListening -> AssistantVisualState.LISTENING
                        snap.isSpeaking -> AssistantVisualState.SPEAKING
                        current.assistantConfig.visualState == AssistantVisualState.SPEAKING && !current.isGenerating ->
                            AssistantVisualState.IDLE
                        else -> current.assistantConfig.visualState
                    }
                    current.copy(
                        voiceSnapshot = snap,
                        assistantConfig = current.assistantConfig.copy(visualState = nextVisual),
                    )
                }
            }
        }
    }

    private fun executeSystemIntentAction(action: ProposedAgentAction): ActionExecutionResult {
        val ctx = getApplication<Application>()
        return when (action.type) {
            AgentActionType.OPEN_WIFI_SETTINGS -> runCatching {
                ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionExecutionResult.Success("ACTION_WIFI_SETTINGS", "Configurações de Wi-Fi abertas.")
            }.getOrElse {
                ActionExecutionResult.Unavailable("Não foi possível abrir as configurações de Wi-Fi.")
            }
            AgentActionType.OPEN_BLUETOOTH_SETTINGS -> runCatching {
                ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionExecutionResult.Success("ACTION_BLUETOOTH_SETTINGS", "Configurações de Bluetooth abertas.")
            }.getOrElse {
                ActionExecutionResult.Unavailable("Não foi possível abrir as configurações de Bluetooth.")
            }
            AgentActionType.OPEN_SETTINGS -> runCatching {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionExecutionResult.Success("ACTION_SETTINGS", "Configurações do Android abertas.")
            }.getOrElse {
                ActionExecutionResult.Unavailable("Não foi possível abrir as Configurações.")
            }
            AgentActionType.OPEN_APP -> {
                val pkg = action.targetPackage?.trim().orEmpty()
                if (pkg.isEmpty()) {
                    ActionExecutionResult.TargetNotFound("Pacote do app não especificado para abertura.")
                } else {
                    val launchIntent = runCatching { ctx.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
                    if (launchIntent == null) {
                        ActionExecutionResult.TargetNotFound("App «$pkg» não encontrado ou sem tela inicial.")
                    } else {
                        runCatching {
                            ctx.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            ActionExecutionResult.Success("launchIntent", "App «$pkg» aberto.")
                        }.getOrElse {
                            ActionExecutionResult.Unavailable("Falha ao abrir o app «$pkg».")
                        }
                    }
                }
            }
            else -> ActionExecutionResult.Unavailable("Ação não suportada via Intent.")
        }
    }

    private fun observeControlBridge() {
        // Drena comandos e prompts pendentes enviados enquanto a Activity estava em segundo plano
        val initialCommands = AgentControlBridge.drainPending()
        initialCommands.forEach { cmd ->
            if (cmd.wireId == OverlayService.ACTION_CANCEL) {
                stopAssistantGeneration()
            }
            applyOverlayEvent(cmd.overlayEvent(), "Controle do overlay: ${cmd.wireId}")
        }
        val initialPrompts = AgentControlBridge.drainPendingPrompts()
        initialPrompts.forEach { prompt ->
            sendAssistantMessage(prompt, speakReply = false)
        }

        viewModelScope.launch {
            AgentControlBridge.events.collect { command ->
                val drained = AgentControlBridge.drainPending()
                val toProcess = if (drained.isEmpty()) listOf(command) else drained
                toProcess.forEach { cmd ->
                    if (cmd.wireId == OverlayService.ACTION_CANCEL) {
                        stopAssistantGeneration()
                    }
                    applyOverlayEvent(cmd.overlayEvent(), "Controle do overlay: ${cmd.wireId}")
                }
            }
        }
        viewModelScope.launch {
            AgentControlBridge.overlayPrompts.collect { prompt ->
                val drained = AgentControlBridge.drainPendingPrompts()
                val toProcess = if (drained.isEmpty()) listOf(prompt) else drained
                toProcess.forEach { item ->
                    sendAssistantMessage(item, speakReply = false)
                }
            }
        }
    }

    private fun loadStoredKeyForProvider(kind: ProviderKind) {
        val stored = SecureKeyStore.loadKey(getApplication(), kind)
        _uiState.update {
            it.copy(
                apiKeyMasked = stored?.let(ProviderPolicy::maskSecret),
                hasApiKey = !stored.isNullOrBlank(),
            )
        }
    }

    fun refreshSystemState() {
        val ctx = getApplication<Application>()
        val shizuku = ShizukuBridge.refresh(ctx)
        val perms = SystemDiagnosticsReader.readPermissions(ctx)
        val diag = SystemDiagnosticsReader.readSummary(ctx)
        _uiState.update {
            it.copy(
                permissions = perms,
                diagnostics = diag,
                shizukuSnapshot = shizuku,
                overlayServiceRunning = it.overlayServiceRunning && perms.overlayGranted,
            )
        }
    }

    fun requestShizukuPermission() {
        val ctx = getApplication<Application>()
        val message = ShizukuBridge.requestPermission(ctx)
        val snap = ShizukuBridge.refresh(ctx, message = message)
        _uiState.update {
            it.copy(
                shizukuSnapshot = snap,
                permissions = it.permissions.copy(shizukuGranted = snap.isReady),
                statusBanner = message,
            )
        }
    }

    fun openShizukuApp() {
        val opened = ShizukuBridge.openManagerApp(getApplication())
        if (!opened) {
            _uiState.update {
                it.copy(statusBanner = "App Shizuku não encontrado neste dispositivo.")
            }
        }
    }

    fun onObservationSuspended(reasonCode: String) {
        stopAssistantGeneration()
        ScreenShareVisionService.stop(getApplication())
        _uiState.update {
            it.copy(
                sensitiveSignals = it.sensitiveSignals + SensitiveSignal.UNCERTAIN,
                overlayServiceRunning = false,
                liveVisionAutoEnabled = false,
                screenShareAutoEnabled = false,
                pendingProposedAction = null,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.PAUSED),
                statusBanner = "Observação suspensa (fail-closed): $reasonCode",
            )
        }
    }

    // --- Assistente Flutuante: Modos, Voz e Mensagens ---

    fun setAssistantDisplayMode(mode: AssistantDisplayMode) {
        _uiState.update {
            it.copy(
                assistantConfig = it.assistantConfig.copy(
                    displayMode = mode,
                    hiddenTemporarily = false,
                ).normalized(),
            )
        }
    }

    fun setAssistantVisualState(visualState: AssistantVisualState) {
        val syncedOverlay = visualState.toOverlayState()
        _uiState.update {
            it.copy(
                overlayState = syncedOverlay,
                assistantConfig = it.assistantConfig.copy(visualState = visualState),
            )
        }
        syncOverlayService(syncedOverlay)
    }

    fun updateAssistantAppearance(
        opacity: Float = _uiState.value.assistantConfig.opacity,
        scale: Float = _uiState.value.assistantConfig.scale,
        borderWidthDp: Int = _uiState.value.assistantConfig.borderWidthDp,
    ) {
        val next = _uiState.value.assistantConfig.copy(
            opacity = opacity,
            scale = scale,
            borderWidthDp = borderWidthDp,
        ).normalized()
        _uiState.update { it.copy(assistantConfig = next) }
        persistPreferences()
        syncOverlayService(_uiState.value.overlayState)
    }

    fun setHiddenTemporarily(hidden: Boolean) {
        _uiState.update {
            it.copy(
                assistantConfig = it.assistantConfig.copy(hiddenTemporarily = hidden),
                statusBanner = if (hidden) "Painel ocultado temporariamente — contexto preservado." else "Painel restaurado.",
            )
        }
    }

    fun updateModelId(modelId: String) {
        _uiState.update {
            it.copy(assistantConfig = it.assistantConfig.copy(modelId = modelId.trim()))
        }
        persistPreferences()
    }

    fun setTtsVolume(volume: Float) {
        _uiState.update {
            it.copy(assistantConfig = it.assistantConfig.copy(ttsVolume = volume.coerceIn(0f, 1f)))
        }
        persistPreferences()
    }

    fun setTtsLanguage(languageTag: String) {
        voiceController.setLanguage(languageTag)
        _uiState.update {
            it.copy(assistantConfig = it.assistantConfig.copy(ttsLanguageTag = languageTag))
        }
        persistPreferences()
    }

    fun setTtsVoice(voiceName: String?) {
        voiceController.setVoice(voiceName)
        _uiState.update {
            it.copy(assistantConfig = it.assistantConfig.copy(ttsVoiceName = voiceName))
        }
    }

    fun startVoiceCapture() {
        if (_uiState.value.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Captura de voz bloqueada em tela sensível.") }
            return
        }
        _uiState.update {
            it.copy(
                assistantConfig = it.assistantConfig.copy(
                    displayMode = AssistantDisplayMode.VOICE,
                    visualState = AssistantVisualState.LISTENING,
                ),
            )
        }
        voiceController.startListening(_uiState.value.assistantConfig.ttsLanguageTag)
    }

    fun stopVoiceCapture() {
        voiceController.stopListening()
        _uiState.update {
            it.copy(assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.IDLE))
        }
    }

    fun speakText(text: String) {
        voiceController.speak(text, _uiState.value.assistantConfig.ttsVolume)
    }

    fun stopSpeaking() {
        voiceController.stopSpeaking()
    }

    fun clearConversation() {
        stopAssistantGeneration()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.IDLE),
                statusBanner = "Histórico da conversa limpo.",
            )
        }
    }

    // --- Visão Multimodal & Leitura em Tempo Real ---

    fun attachImageFromUri(uri: Uri) {
        val current = _uiState.value
        if (current.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Anexo de imagem bloqueado em tela sensível.") }
            return
        }
        if (!VisionAttachmentPolicy.canAttach(current.pendingAttachments.size)) {
            _uiState.update {
                it.copy(statusBanner = "Limite de ${VisionAttachmentPolicy.MAX_IMAGES_PER_MESSAGE} imagens por mensagem atingido.")
            }
            return
        }
        _uiState.update { it.copy(isEncodingImage = true, statusBanner = "Preparando imagem...") }
        viewModelScope.launch {
            val result = ImageAttachmentEncoder.encodeFromUri(
                context = getApplication(),
                uri = uri,
                label = "Imagem ${_uiState.value.pendingAttachments.size + 1}",
            )
            when (result) {
                is ImageEncodeResult.Success -> _uiState.update {
                    val nextList = if (VisionAttachmentPolicy.canAttach(it.pendingAttachments.size)) {
                        it.pendingAttachments + result.attachment
                    } else {
                        it.pendingAttachments
                    }
                    it.copy(
                        pendingAttachments = nextList,
                        isEncodingImage = false,
                        statusBanner = if (it.provider.supportsVision) {
                            "Imagem anexada (${result.attachment.widthPx}×${result.attachment.heightPx} · ${result.attachment.sizeKbLabel()})."
                        } else {
                            "Imagem anexada, mas ${it.provider.label} não lê imagens — troque em Config."
                        },
                    )
                }
                is ImageEncodeResult.Failure -> _uiState.update {
                    it.copy(isEncodingImage = false, statusBanner = result.messagePt)
                }
            }
        }
    }

    fun removePendingAttachment(id: String) {
        _uiState.update {
            it.copy(pendingAttachments = it.pendingAttachments.filterNot { item -> item.id == id })
        }
    }

    fun clearPendingAttachments() {
        _uiState.update { it.copy(pendingAttachments = emptyList()) }
    }

    fun setLiveVisionAutoEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                liveVisionAutoEnabled = enabled && !it.sensitiveScreen && it.provider.supportsVision,
                statusBanner = if (enabled) {
                    "Leitura visual em tempo real ativa (${it.liveVisionIntervalSec}s)."
                } else {
                    "Leitura visual ao vivo pausada."
                },
            )
        }
    }

    fun setLiveVisionIntervalSec(seconds: Int) {
        _uiState.update {
            it.copy(
                liveVisionIntervalSec = seconds.coerceIn(0, 30),
                liveVisionAutoEnabled = if (seconds <= 0) false else it.liveVisionAutoEnabled,
            )
        }
    }

    fun setLiveVisionSpeakReplies(enabled: Boolean) {
        _uiState.update { it.copy(liveVisionSpeakReplies = enabled) }
    }

    fun setScreenShareAutoEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                screenShareAutoEnabled = enabled && it.screenShareSnapshot.active && !it.sensitiveScreen && it.provider.supportsVision,
                statusBanner = if (enabled) {
                    "Leitura contínua da tela compartilhada ativa (${it.liveVisionIntervalSec}s)."
                } else {
                    "Leitura contínua da tela pausada."
                },
            )
        }
    }

    fun setIncludeAppContextInScreenRead(enabled: Boolean) {
        _uiState.update { it.copy(includeAppContextInScreenRead = enabled) }
    }

    fun setScreenAnalysisMode(mode: ScreenAnalysisMode) {
        _uiState.update {
            it.copy(
                screenAnalysisMode = mode,
                statusBanner = "Modo de leitura da tela: ${mode.labelPt} (${mode.shortHintPt}).",
            )
        }
    }

    fun setScreenQualityPreset(preset: ScreenQualityPreset) {
        ScreenShareBridge.setQualityPreset(preset)
        _uiState.update {
            it.copy(
                screenQualityPreset = preset,
                statusBanner = "Nitidez da captura ajustada para ${preset.labelPt}.",
            )
        }
    }

    fun setScreenSkipUnchanged(enabled: Boolean) {
        _uiState.update {
            it.copy(
                screenSkipUnchanged = enabled,
                statusBanner = if (enabled) {
                    "Economia de tokens ativa: telas iguais serão puladas no automático."
                } else {
                    "Análise contínua enviará todos os quadros do intervalo."
                },
            )
        }
    }

    fun updateScreenCustomQuestion(question: String) {
        _uiState.update { it.copy(screenCustomQuestion = question.take(400)) }
    }

    fun stopScreenShare() {
        ScreenShareVisionService.stop(getApplication())
        _uiState.update {
            it.copy(
                screenShareAutoEnabled = false,
                screenReadingHistory = emptyList(),
                statusBanner = "Compartilhamento de tela encerrado.",
            )
        }
    }

    fun updateAgenticGoal(goal: String) {
        _uiState.update { it.copy(agenticGoal = goal.take(240)) }
    }

    fun setFuseAccessibilityTree(enabled: Boolean) {
        _uiState.update { it.copy(fuseAccessibilityTree = enabled) }
    }

    fun setAutoVerifyAfterAction(enabled: Boolean) {
        _uiState.update { it.copy(autoVerifyAfterAction = enabled) }
    }

    fun refreshGroundedElements() {
        val snap = AgentAccessibilityBridge.readGroundedSnapshot(allowWithoutSession = true)
        if (snap == null) {
            _uiState.update {
                it.copy(
                    statusBanner = if (it.accessibilityConnected) {
                        "Janela ativa indisponível no momento."
                    } else {
                        "Ative o Serviço de Acessibilidade para mapear elementos clicáveis."
                    },
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                lastGroundedSnapshot = snap,
                statusBanner = if (snap.sensitiveBlocked) {
                    snap.suspensionReason ?: "Leitura bloqueada em tela sensível."
                } else {
                    "Tela mapeada: ${snap.clickableCount} clicáveis · ${snap.elements.size} elementos seguros."
                },
            )
        }
    }

    fun dismissProposedAction() {
        _uiState.update {
            it.copy(
                pendingProposedAction = null,
                assistantConfig = if (it.assistantConfig.visualState == AssistantVisualState.WAITING_APPROVAL) {
                    it.assistantConfig.copy(visualState = AssistantVisualState.IDLE)
                } else {
                    it.assistantConfig
                },
                statusBanner = "Ação proposta recusada pelo usuário.",
            )
        }
    }

    fun performQuickElementAction(element: UiElementSnapshot) {
        val pkg = _uiState.value.lastGroundedSnapshot?.packageName
        val (risk, reason) = br.com.cue.agentico.core.ActionSafetyGate.classify(
            type = AgentActionType.CLICK_ELEMENT,
            targetLabel = element.label,
            targetPackage = pkg,
            elementBlocked = element.isSensitiveBlocked,
        )
        val proposal = ProposedAgentAction(
            id = UUID.randomUUID().toString(),
            type = AgentActionType.CLICK_ELEMENT,
            targetElementId = element.id,
            targetLabel = element.label,
            normX = element.bounds.centerX,
            normY = element.bounds.centerY,
            rationalePt = "Clique direto solicitado pelo usuário no elemento mapeado.",
            expectedOutcomePt = "Ativar «${element.label}» na tela atual.",
            confidence = 1.0f,
            groundedInTree = true,
            riskLevel = risk,
            riskReasonPt = reason,
            targetPackage = pkg,
        )
        _uiState.update {
            it.copy(
                pendingProposedAction = proposal,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.WAITING_APPROVAL),
                statusBanner = "Pronto para executar «${element.label}» — confirme abaixo.",
            )
        }
    }

    fun approveAndExecuteProposedAction() {
        val action = _uiState.value.pendingProposedAction ?: return
        if (action.riskLevel == ActionRiskLevel.BLOCKED_SENSITIVE) {
            _uiState.update {
                it.copy(
                    statusBanner = action.riskReasonPt ?: "Ação bloqueada por segurança.",
                    pendingProposedAction = null,
                )
            }
            return
        }
        if (_uiState.value.sensitiveScreen) {
            _uiState.update {
                it.copy(
                    statusBanner = "Execução bloqueada em tela sensível (fail-closed).",
                    pendingProposedAction = null,
                )
            }
            return
        }

        val beforePkg = _uiState.value.lastGroundedSnapshot?.packageName
        val beforeCount = _uiState.value.lastGroundedSnapshot?.elements?.size ?: 0
        val beforeLabels = _uiState.value.lastGroundedSnapshot?.elements?.map { it.label }?.toSet().orEmpty()
        val result = if (action.type.isSystemIntentAction) {
            executeSystemIntentAction(action)
        } else {
            AgentAccessibilityBridge.executeApprovedAction(action = action, allowGestureFallback = true)
        }
        val recordId = UUID.randomUUID().toString()
        val stepNo = _uiState.value.actionHistory.size + 1

        val record = when (result) {
            is ActionExecutionResult.Success -> AgenticExecutionRecord(
                id = recordId,
                stepNumber = stepNo,
                actionLabel = action.type.labelPt,
                targetLabel = action.targetLabel,
                method = result.method,
                succeeded = true,
                detailPt = result.detailPt,
            )
            is ActionExecutionResult.BlockedSensitive -> AgenticExecutionRecord(
                id = recordId,
                stepNumber = stepNo,
                actionLabel = action.type.labelPt,
                targetLabel = action.targetLabel,
                method = "bloqueado",
                succeeded = false,
                detailPt = result.reasonPt,
            )
            is ActionExecutionResult.TargetNotFound -> AgenticExecutionRecord(
                id = recordId,
                stepNumber = stepNo,
                actionLabel = action.type.labelPt,
                targetLabel = action.targetLabel,
                method = "não localizado",
                succeeded = false,
                detailPt = result.reasonPt,
            )
            is ActionExecutionResult.Unavailable -> AgenticExecutionRecord(
                id = recordId,
                stepNumber = stepNo,
                actionLabel = action.type.labelPt,
                targetLabel = action.targetLabel,
                method = "indisponível",
                succeeded = false,
                detailPt = result.reasonPt,
            )
        }

        _uiState.update {
            it.copy(
                pendingProposedAction = null,
                actionHistory = (listOf(record) + it.actionHistory).take(12),
                assistantConfig = it.assistantConfig.copy(
                    visualState = if (record.succeeded) AssistantVisualState.EXECUTING else AssistantVisualState.ERROR,
                ),
                statusBanner = record.detailPt,
            )
        }

        if (record.succeeded && _uiState.value.autoVerifyAfterAction &&
            action.type != AgentActionType.DONE && action.type != AgentActionType.WAIT &&
            (!action.type.isSystemIntentAction || _uiState.value.accessibilityConnected)
        ) {
            viewModelScope.launch {
                delay(850L)
                val afterSnap = AgentAccessibilityBridge.readGroundedSnapshot(allowWithoutSession = true)
                val changed = afterSnap != null && (
                    afterSnap.packageName != beforePkg ||
                        afterSnap.elements.size != beforeCount ||
                        afterSnap.elements.map { it.label }.toSet() != beforeLabels
                    )
                _uiState.update { state ->
                    val updatedLog = state.actionHistory.map { item ->
                        if (item.id == recordId) item.copy(verifiedPostStep = changed) else item
                    }
                    state.copy(
                        lastGroundedSnapshot = afterSnap ?: state.lastGroundedSnapshot,
                        actionHistory = updatedLog,
                        assistantConfig = state.assistantConfig.copy(visualState = AssistantVisualState.COMPLETED),
                        statusBanner = if (changed) {
                            "Ação verificada: a tela mudou conforme esperado."
                        } else if (action.type.isSystemIntentAction) {
                            record.detailPt
                        } else {
                            "Ação enviada (sem mudança detectada na árvore — releia a tela)."
                        },
                    )
                }
            }
        }
    }

    fun analyzeScreenFrame(
        frame: ImageAttachment,
        changePercent: Float?,
        speakReply: Boolean,
        customQuestionOverride: String? = null,
    ) {
        val state = _uiState.value
        val activeSkill = state.activeSkillForAssistant
        val effectiveQuestion = customQuestionOverride ?: state.screenCustomQuestion
        val groundedSnap = if (state.fuseAccessibilityTree && state.accessibilityConnected) {
            AgentAccessibilityBridge.readGroundedSnapshot(allowWithoutSession = true)?.also { snap ->
                _uiState.update { it.copy(lastGroundedSnapshot = snap) }
            }
        } else {
            state.lastGroundedSnapshot
        }
        val groundedBlock = if (state.fuseAccessibilityTree) {
            groundedSnap?.toPromptBlock().orEmpty()
        } else {
            ""
        }
        val appContextBlock = if (state.includeAppContextInScreenRead) {
            buildString {
                append("[Estado seguro do AnyClick Agent]\n")
                append("- Estado overlay: ${state.overlayState.labelPt}\n")
                append("- Overlay sobre outros apps: ${if (state.overlayServiceRunning) "ativo" else "inativo"}\n")
                append("- Acessibilidade conectada: ${if (state.accessibilityConnected) "sim" else "não"}\n")
                append("- Raciocínio: ${state.reasoning.labelPt} | Timing: ${state.timing.labelPt} | Aprovação: ${state.approval.labelPt}\n")
                append("- Skills ativas: ${state.skills.count { it.enabled }}/${state.skills.size}\n")
                append("- Provedor: ${state.provider.label} (${state.assistantConfig.modelId})\n")
                append("- Ação aguardando confirmação: ${if (state.pendingConfirmation != null || state.pendingProposedAction != null) "sim" else "não"}")
            }
        } else {
            ""
        }
        val enableProposals = state.screenAnalysisMode == br.com.cue.agentico.core.ScreenAnalysisMode.COPILOT ||
            state.screenAnalysisMode == br.com.cue.agentico.core.ScreenAnalysisMode.UI_DEBUG ||
            state.agenticGoal.isNotBlank()
        val sysPrompt = ScreenPromptBuilder.buildSystemPrompt(
            mode = state.screenAnalysisMode,
            enableAgenticProposals = enableProposals,
        )
        val userPrompt = ScreenPromptBuilder.buildUserPrompt(
            mode = state.screenAnalysisMode,
            customQuestion = effectiveQuestion,
            activeSkillTitle = activeSkill?.titlePt,
            activeSkillTemplate = activeSkill?.promptTemplate,
            frameChangePercent = changePercent,
            previousReadings = state.screenReadingHistory,
            appContextBlock = appContextBlock,
            goalText = state.agenticGoal,
            groundedElementsBlock = groundedBlock,
        )
        sendAssistantMessage(
            rawText = userPrompt,
            speakReply = speakReply,
            overrideAttachments = listOf(frame),
            fromLiveVision = true,
            fromScreenShare = true,
            transientSystemPrompt = sysPrompt,
            screenChangePercent = changePercent,
            groundedSnapshotForProposal = groundedSnap,
        )
    }

    fun analyzeLiveFrame(frame: ImageAttachment, speakReply: Boolean) {
        val activeSkill = _uiState.value.activeSkillForAssistant
        val prompt = activeSkill?.promptTemplate?.takeIf { it.isNotBlank() }
            ?: "Analise objetivamente o que está visível agora neste quadro da câmera (textos importantes, objetos ou alertas)."
        sendAssistantMessage(
            rawText = prompt,
            speakReply = speakReply,
            overrideAttachments = listOf(frame),
            fromLiveVision = true,
        )
    }

    fun applyRecommendedVisionModel() {
        val provider = _uiState.value.provider
        val recommended = provider.recommendedVisionModel ?: return
        _uiState.update {
            it.copy(
                assistantConfig = it.assistantConfig.copy(modelId = recommended),
                statusBanner = "Modelo de visão selecionado: $recommended",
            )
        }
        persistPreferences()
    }

    fun sendAssistantMessage(
        rawText: String,
        speakReply: Boolean = false,
        overrideAttachments: List<ImageAttachment>? = null,
        fromLiveVision: Boolean = false,
        fromScreenShare: Boolean = false,
        transientSystemPrompt: String? = null,
        screenChangePercent: Float? = null,
        groundedSnapshotForProposal: GroundedScreenSnapshot? = null,
    ) {
        val current = _uiState.value
        val attachmentsToSend = overrideAttachments ?: current.pendingAttachments
        val text = VisionAttachmentPolicy.effectivePromptText(rawText, attachmentsToSend.size)
        if (text.isEmpty() && attachmentsToSend.isEmpty()) return
        if (current.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Envio bloqueado em tela sensível.") }
            return
        }
        if (attachmentsToSend.isNotEmpty() && !current.provider.supportsVision) {
            _uiState.update {
                it.copy(
                    liveVisionAutoEnabled = false,
                    screenShareAutoEnabled = false,
                    assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.ERROR),
                    statusBanner = "O provedor ${current.provider.label} não lê imagens. Troque para OpenAI, Gemini API ou OpenRouter.",
                )
            }
            return
        }

        val apiKey = SecureKeyStore.loadKey(getApplication(), current.provider).orEmpty()
        if (apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    liveVisionAutoEnabled = false,
                    screenShareAutoEnabled = false,
                    assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.ERROR),
                    statusBanner = "Configure a chave de API de ${current.provider.label} em Config.",
                )
            }
            return
        }
        if (current.provider == ProviderKind.CUSTOM_HTTPS) {
            val check = ProviderPolicy.validateCustomEndpoint(current.customEndpointInput)
            if (check is EndpointValidationResult.Invalid) {
                _uiState.update {
                    it.copy(
                        liveVisionAutoEnabled = false,
                        screenShareAutoEnabled = false,
                        customEndpointStatus = check.error.messagePt,
                        customEndpointValid = false,
                        assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.ERROR),
                        statusBanner = check.error.messagePt,
                    )
                }
                return
            }
        }

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = MessageRole.USER,
            text = text,
            timestampMs = System.currentTimeMillis(),
            attachments = attachmentsToSend,
        )
        val updatedMessages = current.messages + userMsg
        _uiState.update {
            it.copy(
                messages = updatedMessages,
                pendingAttachments = if (overrideAttachments == null) emptyList() else it.pendingAttachments,
                isGenerating = true,
                overlayState = OverlayState.ANALYZING,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.THINKING),
                statusBanner = when {
                    fromLiveVision -> "Analisando quadro ao vivo com ${it.provider.label}..."
                    attachmentsToSend.isNotEmpty() -> "Enviando ${attachmentsToSend.size} imagem(ns) para ${it.provider.label}..."
                    else -> "Enviando para ${it.provider.label}..."
                },
            )
        }
        syncOverlayService(OverlayState.ANALYZING)

        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            val precision = _uiState.value.precisionConfig.normalized()
            val liveState = _uiState.value
            val effectiveGroundedSnap = groundedSnapshotForProposal ?: if (
                liveState.fuseAccessibilityTree && liveState.accessibilityConnected && !fromLiveVision
            ) {
                AgentAccessibilityBridge.readGroundedSnapshot(allowWithoutSession = true)?.also { snap ->
                    _uiState.update { it.copy(lastGroundedSnapshot = snap) }
                }
            } else {
                liveState.lastGroundedSnapshot
            }
            val mergedSystemPrompt = buildString {
                if (precision.strictGrounding) {
                    appendLine(
                        StudioSystemPromptBuilder.buildPrecisionSystemPrompt(
                            enableToolLoop = precision.autoToolLoop && !fromLiveVision,
                            enableDeviceActions = true,
                        ),
                    )
                } else {
                    appendLine(
                        "Quando o usuário pedir para executar uma ação no celular, responda incluindo uma linha no formato: [EXECUTAR]: <TIPO> | id=<el_X opcional> | pkg=<pacote se OPEN_APP> | alvo=«nome» | motivo=<curto> | esperado=<resultado> | confianca=<0..1>. Tipos permitidos: OPEN_WIFI_SETTINGS, OPEN_BLUETOOTH_SETTINGS, OPEN_SETTINGS, OPEN_APP, CLICK_ELEMENT, SCROLL_FORWARD, SCROLL_BACKWARD, NAVIGATE_BACK, OPEN_HOME, WAIT, DONE.",
                    )
                }
                if (!fromScreenShare && liveState.fuseAccessibilityTree && effectiveGroundedSnap != null) {
                    appendLine()
                    appendLine(effectiveGroundedSnap.toPromptBlock(maxItems = 24))
                }
                transientSystemPrompt?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) appendLine()
                    append(it)
                }
            }.trim().ifBlank { null }

            var workingMessages = updatedMessages
            var hops = 0
            val maxHops = if (precision.autoToolLoop && !fromLiveVision) precision.maxToolHops else 1
            var finalResult: ProviderCallResult? = null

            while (hops < maxHops) {
                hops++
                val callResult = providerClient.sendChatCompletion(
                    provider = current.provider,
                    customBaseUrl = current.customEndpointInput,
                    apiKey = apiKey,
                    modelId = current.assistantConfig.modelId,
                    messages = workingMessages,
                    requestedReasoning = current.reasoning,
                    transientSystemPrompt = mergedSystemPrompt,
                    precisionConfig = precision,
                )
                if (callResult !is ProviderCallResult.Success) {
                    finalResult = callResult
                    break
                }
                val toolCall = if (precision.autoToolLoop && !fromLiveVision && hops < maxHops) {
                    StudioToolParser.extractFirstToolCall(callResult.text)
                } else {
                    null
                }
                if (toolCall == null) {
                    finalResult = callResult
                    break
                }

                // Executa ferramenta segura no ambiente sandboxed e registra no Mini Terminal
                appendStudioEntry(
                    StudioConsoleEntry(
                        id = UUID.randomUUID().toString(),
                        kind = StudioEntryKind.TOOL_CALL,
                        title = "IA chamou ${toolCall.toolName}",
                        body = toolCall.rawLine,
                    ),
                )
                val toolRes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    studioRuntime.execute(toolCall.toolName, toolCall.argument)
                }
                appendStudioEntry(
                    StudioConsoleEntry(
                        id = UUID.randomUUID().toString(),
                        kind = if (toolRes.ok) StudioEntryKind.RESULT else StudioEntryKind.ERROR,
                        title = "Resultado · ${toolRes.toolName}",
                        body = toolRes.output,
                        durationMs = toolRes.durationMs,
                    ),
                )
                refreshStudioWorkspace()

                _uiState.update {
                    it.copy(statusBanner = "Ferramenta executada: ${toolRes.toolName} (${toolRes.durationMs}ms) — refinando resposta...")
                }

                workingMessages = workingMessages +
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        text = callResult.text,
                        timestampMs = System.currentTimeMillis(),
                    ) +
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.USER,
                        text = "[RESULTADO_FERRAMENTA ${toolRes.toolName} ok=${toolRes.ok}]\n${toolRes.output}\n\nCom base nesse resultado real, responda de forma final e objetiva.",
                        timestampMs = System.currentTimeMillis(),
                    )
            }

            val result = finalResult ?: ProviderCallResult.Failure("Nenhuma resposta obtida do provedor.")
            when (result) {
                is ProviderCallResult.Success -> {
                    val nowTs = System.currentTimeMillis()
                    val parsedInsight = if (fromScreenShare) {
                        ScreenPromptBuilder.parseReading(
                            rawText = result.text,
                            changePercent = screenChangePercent,
                            timestampMs = nowTs,
                        )
                    } else {
                        null
                    }
                    val parsedProposal = AgenticPlanParser.parseProposedAction(
                        rawText = result.text,
                        groundedSnapshot = effectiveGroundedSnap ?: _uiState.value.lastGroundedSnapshot,
                        proposalId = UUID.randomUUID().toString(),
                    )
                    val replyMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        text = result.text,
                        timestampMs = nowTs,
                        telemetry = result.telemetry,
                    )
                    _uiState.update {
                        val updatedHistory = if (parsedInsight != null) {
                            (it.screenReadingHistory + parsedInsight.compactSummaryForContinuity()).takeLast(3)
                        } else {
                            it.screenReadingHistory
                        }
                        val nextVisual = if (parsedProposal != null && parsedProposal.type != AgentActionType.DONE) {
                            AssistantVisualState.WAITING_APPROVAL
                        } else {
                            AssistantVisualState.COMPLETED
                        }
                        it.copy(
                            messages = it.messages + replyMsg,
                            latestScreenInsight = parsedInsight ?: it.latestScreenInsight,
                            pendingProposedAction = parsedProposal ?: if (fromScreenShare) null else it.pendingProposedAction,
                            screenReadingHistory = updatedHistory,
                            latestLiveVisionText = if (fromLiveVision) result.text else it.latestLiveVisionText,
                            isGenerating = false,
                            overlayState = if (nextVisual == AssistantVisualState.WAITING_APPROVAL) {
                                OverlayState.AWAITING_CONFIRMATION
                            } else {
                                OverlayState.DONE
                            },
                            assistantConfig = it.assistantConfig.copy(visualState = nextVisual),
                            statusBanner = when {
                                parsedProposal != null -> "Ação sugerida pronta para aprovação: ${parsedProposal.type.labelPt}"
                                fromScreenShare -> "Tela analisada (${it.screenAnalysisMode.labelPt}) por ${result.telemetry.providerLabel}."
                                fromLiveVision -> "Quadro analisado por ${result.telemetry.providerLabel}."
                                else -> "Resposta recebida de ${result.telemetry.providerLabel}."
                            },
                        )
                    }
                    syncOverlayService(_uiState.value.overlayState)
                    if (speakReply) {
                        val speechText = parsedInsight?.toSpeechText() ?: ScreenPromptBuilder.stripForSpeech(result.text)
                        voiceController.speak(speechText, _uiState.value.assistantConfig.ttsVolume)
                    } else {
                        delay(600L)
                        _uiState.update {
                            if (!it.isGenerating && !it.voiceSnapshot.isSpeaking) {
                                it.copy(assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.IDLE))
                            } else {
                                it
                            }
                        }
                    }
                }
                is ProviderCallResult.Failure -> {
                    val sysMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.SYSTEM,
                        text = result.message,
                        timestampMs = System.currentTimeMillis(),
                        isLocalNotice = true,
                    )
                    _uiState.update {
                        it.copy(
                            messages = it.messages + sysMsg,
                            isGenerating = false,
                            liveVisionAutoEnabled = false,
                            screenShareAutoEnabled = false,
                            overlayState = OverlayState.PAUSED,
                            assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.ERROR),
                            statusBanner = result.message,
                        )
                    }
                    syncOverlayService(OverlayState.PAUSED)
                }
            }
        }
    }

    fun stopAssistantGeneration() {
        requestJob?.cancel()
        requestJob = null
        providerClient.cancelActive()
        voiceController.stopListening()
        voiceController.stopSpeaking()
        _uiState.update {
            it.copy(
                isGenerating = false,
                liveVisionAutoEnabled = false,
                screenShareAutoEnabled = false,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.PAUSED),
                statusBanner = "Geração/áudio interrompidos imediatamente.",
            )
        }
    }

    // --- Zona 1: Execução ---

    fun startOrAnalyze() {
        val current = _uiState.value
        if (current.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Suspenso em tela sensível — saia dela antes de iniciar.") }
            return
        }
        sessionActive = true
        val window = BatchWindow.effective(current.batchSize, current.reasoning)
        val nextOverlay = OverlayMachine.transition(current.overlayState, OverlayEvent.START_ANALYZING)
        val executing = OverlayMachine.transition(nextOverlay, OverlayEvent.BEGIN_EXECUTING)
        _uiState.update {
            it.copy(
                overlayState = executing,
                batchTracker = BatchTracker(window = window),
                statusBanner = "Sessão local ativa · lote efetivo: ${window.displayValue()}",
            )
        }
        syncOverlayService(executing)
    }

    fun pauseTask() {
        stopAssistantGeneration()
        applyOverlayEvent(OverlayEvent.PAUSE, "Agente pausado — fila preservada.")
    }

    fun resumeTask() {
        if (_uiState.value.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Não é possível retomar em tela sensível.") }
            return
        }
        val resumed = OverlayMachine.transition(_uiState.value.overlayState, OverlayEvent.RESUME)
        val next = OverlayMachine.transition(resumed, OverlayEvent.BEGIN_EXECUTING)
        _uiState.update {
            it.copy(
                overlayState = next,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.IDLE),
                statusBanner = "Sessão retomada.",
            )
        }
        syncOverlayService(next)
    }

    fun stopCurrentStep() {
        stopAssistantGeneration()
        applyOverlayEvent(OverlayEvent.PAUSE, "Passo atual interrompido. A fila não avança sozinha.")
    }

    fun cancelTask() {
        sessionActive = false
        stopAssistantGeneration()
        AgentObservationSession.end()
        applyOverlayEvent(OverlayEvent.CANCEL, "Tarefa cancelada e fila descartada.")
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun recordVerifiedStep() {
        val current = _uiState.value
        if (current.sensitiveScreen) return
        if (current.overlayState != OverlayState.EXECUTING) {
            _uiState.update { it.copy(statusBanner = "Inicie ou retome a sessão para registrar um passo.") }
            return
        }
        val (updatedTracker, event) = current.batchTracker.recordVerified()
        val nextOverlay = when (event) {
            BatchEvent.REEVALUATION_NEEDED -> OverlayMachine.transition(current.overlayState, OverlayEvent.BATCH_FINISHED)
            BatchEvent.CONTINUE -> current.overlayState
        }
        _uiState.update {
            it.copy(
                batchTracker = updatedTracker,
                overlayState = nextOverlay,
                statusBanner = if (event == BatchEvent.REEVALUATION_NEEDED) {
                    "Limite do lote atingido — reavaliação necessária."
                } else {
                    "Passo verificado (${updatedTracker.verifiedInCurrentBatch}/${updatedTracker.window.displayValue()})."
                },
            )
        }
        syncOverlayService(nextOverlay)
    }

    fun continueNextBatch() {
        val current = _uiState.value
        if (current.sensitiveScreen) return
        val nextTracker = current.batchTracker.startNextBatch(hasRemainingActions = true)
        val nextOverlay = OverlayMachine.transition(current.overlayState, OverlayEvent.BEGIN_EXECUTING)
        _uiState.update {
            it.copy(
                batchTracker = nextTracker,
                overlayState = nextOverlay,
                statusBanner = "Novo lote iniciado (requisição #${nextTracker.requestsUsed}).",
            )
        }
        syncOverlayService(nextOverlay)
    }

    fun requestSampleConfirmation(isPurchase: Boolean = false) {
        val now = System.currentTimeMillis()
        val req = ActionRequest(
            packageName = "br.example.app",
            toolId = "open_screen_by_documented_intent",
            destination = if (isPurchase) "br.example.app/checkout" else "br.example.app/settings",
            dataClass = if (isPurchase) "dados_bancarios_financeiros" else "public_ui_state",
            changesStateOrExternalEffect = true,
            isReadonlyLocalDiagnostic = false,
            isPurchaseOrPayment = isPurchase,
            isLowRiskReversibleOrReadonly = !isPurchase,
            hasVerifiablePostcondition = !isPurchase,
        )
        val matchingScope = _uiState.value.scopes.firstOrNull { it.isValid(now) && it.matches(req) }
        val decision = ApprovalPolicy.decide(_uiState.value.approval, matchingScope, req, now)
        val preview = DiagnosticsPolicy.buildPreview(
            effect = if (isPurchase) "Abrir tela de pagamento (piso inegociável)" else "Abrir tela de configurações via intent documentada",
            destination = req.destination,
            dataCategories = if (isPurchase) listOf("pagamento", "dados_bancarios_financeiros") else listOf("estado_ui_publico"),
        )
        if (decision == Decision.ALLOWED) {
            _uiState.update { it.copy(statusBanner = "Permitido pelo escopo ativo (${it.approval.labelPt}).") }
        } else {
            val nextOverlay = OverlayMachine.transition(_uiState.value.overlayState, OverlayEvent.NEED_CONFIRMATION)
            _uiState.update {
                it.copy(
                    overlayState = nextOverlay,
                    pendingConfirmation = PendingConfirmation(
                        id = "req-$now",
                        request = req,
                        preview = preview,
                        decision = decision,
                    ),
                    statusBanner = "Aguardando confirmação explícita (Zona 3).",
                )
            }
            syncOverlayService(nextOverlay)
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingConfirmation ?: return
        if (pending.decision == Decision.BLOCKED_FORBIDDEN_TOOL) {
            _uiState.update {
                it.copy(
                    pendingConfirmation = null,
                    statusBanner = "Ferramenta proibida bloqueada em todos os níveis.",
                )
            }
            return
        }
        val nextOverlay = OverlayMachine.transition(_uiState.value.overlayState, OverlayEvent.BEGIN_EXECUTING)
        _uiState.update {
            it.copy(
                pendingConfirmation = null,
                overlayState = nextOverlay,
                statusBanner = "Ação confirmada manualmente pelo usuário.",
            )
        }
        syncOverlayService(nextOverlay)
    }

    fun rejectPendingAction() {
        if (_uiState.value.pendingConfirmation == null) return
        val nextOverlay = OverlayMachine.transition(_uiState.value.overlayState, OverlayEvent.PAUSE)
        _uiState.update {
            it.copy(
                pendingConfirmation = null,
                overlayState = nextOverlay,
                statusBanner = "Ação recusada — sessão pausada.",
            )
        }
        syncOverlayService(nextOverlay)
    }

    // --- Zona 2: Configurações ---

    fun setReasoning(level: ReasoningLevel) {
        _uiState.update {
            val newWindow = BatchWindow.effective(it.batchSize, level)
            val banner = if (level == ReasoningLevel.AUTO) {
                "Raciocínio: Auto (dinâmico do modelo) · lote efetivo: ${newWindow.displayValue()}"
            } else {
                "Raciocínio: ${level.labelPt} · lote efetivo: ${newWindow.displayValue()}"
            }
            it.copy(
                reasoning = level,
                batchTracker = it.batchTracker.copy(window = newWindow),
                statusBanner = banner,
            )
        }
        persistPreferences()
    }

    fun setTiming(mode: TimingMode) {
        fastPreviewJob?.cancel()
        if (mode == TimingMode.FAST) {
            val previous = if (_uiState.value.timing == TimingMode.FAST) {
                _uiState.value.previousTimingBeforeFast
            } else {
                _uiState.value.timing
            }
            val started = SystemClock.elapsedRealtime()
            val preview = FastPreview(started)
            fastPreview = preview
            _uiState.update {
                it.copy(
                    timing = TimingMode.FAST,
                    previousTimingBeforeFast = previous,
                    fastPreviewRemainingSec = 10,
                    statusBanner = "Prévia Fast de 10s (~125Hz) ativa — tempos protegidos intactos.",
                )
            }
            fastPreviewJob = viewModelScope.launch {
                while (true) {
                    val remainingMs = preview.remainingMs(SystemClock.elapsedRealtime())
                    if (remainingMs <= 0L) {
                        _uiState.update {
                            it.copy(
                                fastPreviewRemainingSec = null,
                                statusBanner = "Prévia Fast concluída — modo Fast mantido.",
                            )
                        }
                        break
                    }
                    _uiState.update { it.copy(fastPreviewRemainingSec = ((remainingMs + 999L) / 1000L).toInt()) }
                    delay(250L)
                }
            }
        } else {
            fastPreview = null
            _uiState.update {
                it.copy(
                    timing = mode,
                    fastPreviewRemainingSec = null,
                    statusBanner = "Timing: ${mode.labelPt}.",
                )
            }
            persistPreferences()
        }
    }

    fun revertFastPreview(target: TimingMode = _uiState.value.previousTimingBeforeFast) {
        val safeTarget = if (target == TimingMode.FAST) TimingMode.MEDIUM else target
        fastPreviewJob?.cancel()
        fastPreview = null
        _uiState.update {
            it.copy(
                timing = safeTarget,
                fastPreviewRemainingSec = null,
                statusBanner = "Prévia Fast revertida para ${safeTarget.labelPt} sem cancelar a tarefa.",
            )
        }
        persistPreferences()
    }

    fun setBatchSize(size: BatchSize) {
        _uiState.update {
            val window = BatchWindow.effective(size, it.reasoning)
            it.copy(
                batchSize = size,
                batchTracker = it.batchTracker.copy(window = window, verifiedInCurrentBatch = 0),
                statusBanner = "Ações por lote: ${size.labelPt()} (efetivo: ${window.displayValue()}).",
            )
        }
        persistPreferences()
    }

    fun setApprovalLevel(level: ApprovalLevel) {
        _uiState.update {
            it.copy(
                approval = level,
                statusBanner = "Aprovação: ${level.labelPt}.",
            )
        }
        persistPreferences()
    }

    fun grantScopedApproval(
        packageName: String,
        toolId: String,
        destination: String,
        dataClass: String,
        durationMinutes: Int,
    ) {
        val now = System.currentTimeMillis()
        val newScope = ApprovalScope(
            packageName = packageName.trim(),
            toolId = toolId.trim(),
            destination = destination.trim(),
            dataClass = dataClass.trim(),
            taskOrSessionScope = "session-atual",
            expiresAtMs = now + durationMinutes.coerceAtLeast(1) * 60_000L,
            level = _uiState.value.approval,
            createdAtMs = now,
        )
        if (!newScope.isValid(now)) {
            _uiState.update { it.copy(statusBanner = "Escopo inválido: preencha todos os campos e prazo.") }
            return
        }
        _uiState.update {
            it.copy(
                scopes = it.scopes + newScope,
                statusBanner = "Escopo delimitado concedido (${durationMinutes} min).",
            )
        }
    }

    fun revokeScope(scope: ApprovalScope) {
        _uiState.update {
            it.copy(
                scopes = it.scopes.filterNot { s -> s == scope },
                statusBanner = "Escopo revogado imediatamente.",
            )
        }
    }

    fun revokeAllScopes() {
        _uiState.update {
            it.copy(
                scopes = emptyList(),
                statusBanner = "Todos os escopos foram revogados.",
            )
        }
    }

    fun setGestureOption(option: GestureOption) {
        _uiState.update {
            it.copy(
                gesture = option,
                lastGestureOutcome = null,
                statusBanner = "Gesto: ${option.labelPt}.",
            )
        }
        persistPreferences()
    }

    fun testGestureEvent(event: GestureEvent) {
        val outcome = GesturePolicy.evaluate(_uiState.value.gesture, event)
        _uiState.update { it.copy(lastGestureOutcome = outcome.labelPt) }
        when (outcome) {
            GestureOutcome.INTERRUPT_NOW -> stopCurrentStep()
            GestureOutcome.CANCEL_TASK_DISCARD_QUEUE -> cancelTask()
            GestureOutcome.IGNORED -> Unit
        }
    }

    fun setOperationalTokenLimit(limit: Long?) {
        _uiState.update {
            it.copy(
                operationalTokenLimit = limit,
                statusBanner = if (limit == null) "Limite operacional desativado." else "Limite anti-loop: $limit tokens.",
            )
        }
        persistPreferences()
    }

    fun setReduceMotion(enabled: Boolean) {
        _uiState.update {
            it.copy(
                reduceMotion = enabled,
                statusBanner = if (enabled) "Reduzir movimento ativo: relevo estático." else "Animação suave habilitada.",
            )
        }
        persistPreferences()
    }

    fun toggleSensitiveSignal(signal: SensitiveSignal) {
        _uiState.update { state ->
            val updated = if (signal in state.sensitiveSignals) {
                state.sensitiveSignals - signal
            } else {
                state.sensitiveSignals + signal
            }
            state.copy(
                sensitiveSignals = updated,
                pendingProposedAction = if (updated.isNotEmpty()) null else state.pendingProposedAction,
                assistantConfig = if (updated.isNotEmpty()) {
                    state.assistantConfig.copy(visualState = AssistantVisualState.PAUSED)
                } else {
                    state.assistantConfig.copy(visualState = AssistantVisualState.IDLE)
                },
                statusBanner = if (updated.isNotEmpty()) {
                    "Suspensão fail-closed ativa (${updated.size} sinal)."
                } else {
                    "Nenhum sinal sensível ativo."
                },
            )
        }
        if (_uiState.value.sensitiveScreen) {
            stopAssistantGeneration()
            ScreenShareVisionService.stop(getApplication())
            if (_uiState.value.overlayServiceRunning) {
                OverlayService.stopSession(getApplication())
                _uiState.update { it.copy(overlayServiceRunning = false) }
            }
        }
    }

    // --- Provedores & Chaves (Android Keystore AES-256-GCM) ---

    fun selectProvider(kind: ProviderKind) {
        val prev = _uiState.value.provider
        val prevModel = _uiState.value.assistantConfig.modelId
        val shouldSwitchModel = prevModel.isBlank() ||
            prevModel == prev.defaultTextModel ||
            prevModel == prev.recommendedVisionModel
        val nextModel = if (shouldSwitchModel) {
            kind.recommendedVisionModel ?: kind.defaultTextModel
        } else {
            prevModel
        }
        val existingEndpoint = _uiState.value.customEndpointInput
        val endpointCheck = if (kind == ProviderKind.CUSTOM_HTTPS && existingEndpoint.isNotBlank()) {
            ProviderPolicy.validateCustomEndpoint(existingEndpoint)
        } else {
            null
        }
        _uiState.update {
            it.copy(
                provider = kind,
                liveVisionAutoEnabled = if (kind.supportsVision) it.liveVisionAutoEnabled else false,
                screenShareAutoEnabled = if (kind.supportsVision) it.screenShareAutoEnabled else false,
                assistantConfig = it.assistantConfig.copy(modelId = nextModel),
                customEndpointStatus = when (endpointCheck) {
                    is EndpointValidationResult.Valid -> "HTTPS válido (anti-SSRF aprovado)"
                    is EndpointValidationResult.Invalid -> endpointCheck.error.messagePt
                    null -> null
                },
                customEndpointValid = when {
                    kind != ProviderKind.CUSTOM_HTTPS -> true
                    endpointCheck is EndpointValidationResult.Valid -> true
                    else -> false
                },
                statusBanner = if (kind.supportsVision) {
                    "Provedor: ${kind.label} (Visão suportada · $nextModel)."
                } else {
                    "Provedor: ${kind.label} (somente texto)."
                },
            )
        }
        loadStoredKeyForProvider(kind)
        persistPreferences()
    }

    fun setProviderApiKey(rawKey: String) {
        val ctx = getApplication<Application>()
        val provider = _uiState.value.provider
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            SecureKeyStore.clearKey(ctx, provider)
            _uiState.update {
                it.copy(apiKeyMasked = null, hasApiKey = false, statusBanner = "Chave removida do Android Keystore.")
            }
            return
        }
        val saved = SecureKeyStore.saveKey(ctx, provider, trimmed)
        _uiState.update {
            it.copy(
                apiKeyMasked = if (saved) ProviderPolicy.maskSecret(trimmed) else null,
                hasApiKey = saved,
                statusBanner = if (saved) {
                    "Chave salva com criptografia no Android Keystore (${ProviderPolicy.maskSecret(trimmed)})."
                } else {
                    "Falha ao gravar chave no Android Keystore."
                },
            )
        }
    }

    fun updateCustomEndpoint(url: String) {
        when (val result = ProviderPolicy.validateCustomEndpoint(url)) {
            is EndpointValidationResult.Valid -> _uiState.update {
                it.copy(
                    customEndpointInput = url,
                    customEndpointStatus = "HTTPS válido (anti-SSRF aprovado)",
                    customEndpointValid = true,
                )
            }
            is EndpointValidationResult.Invalid -> _uiState.update {
                it.copy(
                    customEndpointInput = url,
                    customEndpointStatus = result.error.messagePt,
                    customEndpointValid = false,
                )
            }
        }
        persistPreferences()
    }

    // --- Skills ---

    fun toggleSkill(skillId: String) {
        _uiState.update { state ->
            val updated = state.skills.map {
                if (it.id == skillId) it.copy(enabled = !it.enabled) else it
            }
            state.copy(skills = updated)
        }
        persistPreferences()
    }

    fun selectSkillCategory(category: SkillCategory?) {
        _uiState.update { it.copy(selectedSkillCategory = category) }
    }

    fun setSkillsEnabledForCategory(category: SkillCategory?, enabled: Boolean) {
        _uiState.update { state ->
            val updated = state.skills.map { skill ->
                if (category == null || skill.category == category) skill.copy(enabled = enabled) else skill
            }
            val label = category?.labelPt ?: "todas as categorias"
            state.copy(
                skills = updated,
                statusBanner = if (enabled) "Skills ativadas em $label." else "Skills desativadas em $label.",
            )
        }
        persistPreferences()
    }

    fun updateAssistantPromptDraft(draft: String) {
        _uiState.update { it.copy(assistantPromptDraft = draft) }
    }

    fun activateSkillInAssistant(skill: SkillManifest) {
        _uiState.update {
            it.copy(
                activeSkillForAssistant = skill,
                assistantPromptDraft = skill.promptTemplate.ifBlank { "Use a skill ${skill.titlePt} para: " },
                assistantConfig = it.assistantConfig.copy(
                    displayMode = AssistantDisplayMode.EXPANDED,
                    hiddenTemporarily = false,
                ),
                statusBanner = "Skill \"${skill.titlePt}\" carregada no Assistente — revise e envie.",
            )
        }
    }

    fun clearActiveSkillForAssistant() {
        _uiState.update {
            it.copy(
                activeSkillForAssistant = null,
                statusBanner = "Contexto de skill removido.",
            )
        }
    }

    // --- Overlay real ---

    fun toggleOverlayService() {
        val ctx = getApplication<Application>()
        refreshSystemState()
        val current = _uiState.value
        if (current.overlayServiceRunning) {
            OverlayService.stopSession(ctx)
            _uiState.update { it.copy(overlayServiceRunning = false, statusBanner = "Overlay encerrado.") }
            return
        }
        if (current.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Overlay suspenso enquanto houver sinal sensível.") }
            return
        }
        if (!current.permissions.overlayGranted) {
            _uiState.update { it.copy(statusBanner = "Conceda a permissão de sobreposição nas Configurações.") }
            SystemDiagnosticsReader.openOverlaySettings(ctx)
            return
        }
        val started = OverlayService.startSession(
            context = ctx,
            state = current.overlayState.wireKey,
            borderDp = current.assistantConfig.borderWidthDp,
            opacity = current.assistantConfig.opacity,
        )
        _uiState.update {
            it.copy(
                overlayServiceRunning = started,
                statusBanner = if (started) "Assistente flutuante ativo sobre outros apps." else "Não foi possível iniciar o overlay.",
            )
        }
    }

    private fun applyOverlayEvent(event: OverlayEvent, message: String) {
        val next = OverlayMachine.transition(_uiState.value.overlayState, event)
        _uiState.update { it.copy(overlayState = next, statusBanner = message) }
        syncOverlayService(next)
    }

    private fun syncOverlayService(state: OverlayState) {
        if (_uiState.value.overlayServiceRunning) {
            OverlayService.updateState(
                context = getApplication(),
                state = state.wireKey,
                borderDp = _uiState.value.assistantConfig.borderWidthDp,
                opacity = _uiState.value.assistantConfig.opacity,
            )
        }
    }

    override fun onCleared() {
        fastPreviewJob?.cancel()
        requestJob?.cancel()
        providerClient.cancelActive()
        ShizukuBridge.detach()
        voiceController.release()
        super.onCleared()
    }
}
