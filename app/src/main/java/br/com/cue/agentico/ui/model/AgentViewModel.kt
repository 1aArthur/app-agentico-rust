package br.com.cue.agentico.ui.model

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.cue.agentico.AgentControlBridge
import br.com.cue.agentico.AgentObservationSession
import br.com.cue.agentico.OverlayService
import br.com.cue.agentico.core.ActionPreview
import br.com.cue.agentico.core.ActionRequest
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.ApprovalPolicy
import br.com.cue.agentico.core.ApprovalScope
import br.com.cue.agentico.core.AssistantDisplayMode
import br.com.cue.agentico.core.AssistantVisualState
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
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.OverlayEvent
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import br.com.cue.agentico.core.ReasoningResolution
import br.com.cue.agentico.core.SensitivePolicy
import br.com.cue.agentico.core.SensitiveSignal
import br.com.cue.agentico.core.SkillCatalog
import br.com.cue.agentico.core.SkillCategory
import br.com.cue.agentico.core.SkillManifest
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.system.OpenAiCompatibleClient
import br.com.cue.agentico.system.PermissionSnapshot
import br.com.cue.agentico.system.PersistedPreferences
import br.com.cue.agentico.system.PreferencesRepository
import br.com.cue.agentico.system.ProviderCallResult
import br.com.cue.agentico.system.SecureKeyStore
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
    // Estado do Assistente Flutuante
    val assistantConfig: FloatingAssistantConfig = FloatingAssistantConfig(),
    val messages: List<ChatMessage> = emptyList(),
    val voiceSnapshot: VoiceUiSnapshot = VoiceUiSnapshot(),
    val isGenerating: Boolean = false,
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
        val perms = SystemDiagnosticsReader.readPermissions(ctx)
        val diag = SystemDiagnosticsReader.readSummary(ctx)
        _uiState.update {
            it.copy(
                permissions = perms,
                diagnostics = diag,
                overlayServiceRunning = it.overlayServiceRunning && perms.overlayGranted,
            )
        }
    }

    fun onObservationSuspended(reasonCode: String) {
        stopAssistantGeneration()
        _uiState.update {
            it.copy(
                sensitiveSignals = it.sensitiveSignals + SensitiveSignal.UNCERTAIN,
                overlayServiceRunning = false,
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

    fun sendAssistantMessage(rawText: String, speakReply: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val current = _uiState.value
        if (current.sensitiveScreen) {
            _uiState.update { it.copy(statusBanner = "Envio bloqueado em tela sensível.") }
            return
        }

        val apiKey = SecureKeyStore.loadKey(getApplication(), current.provider).orEmpty()
        if (apiKey.isBlank()) {
            _uiState.update {
                it.copy(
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
        )
        val updatedMessages = current.messages + userMsg
        _uiState.update {
            it.copy(
                messages = updatedMessages,
                isGenerating = true,
                overlayState = OverlayState.ANALYZING,
                assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.THINKING),
                statusBanner = "Enviando para ${it.provider.label}...",
            )
        }
        syncOverlayService(OverlayState.ANALYZING)

        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            val result = providerClient.sendChatCompletion(
                provider = current.provider,
                customBaseUrl = current.customEndpointInput,
                apiKey = apiKey,
                modelId = current.assistantConfig.modelId,
                messages = updatedMessages,
                requestedReasoning = current.reasoning,
            )
            when (result) {
                is ProviderCallResult.Success -> {
                    val replyMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        text = result.text,
                        timestampMs = System.currentTimeMillis(),
                        telemetry = result.telemetry,
                    )
                    _uiState.update {
                        it.copy(
                            messages = it.messages + replyMsg,
                            isGenerating = false,
                            overlayState = OverlayState.DONE,
                            assistantConfig = it.assistantConfig.copy(visualState = AssistantVisualState.COMPLETED),
                            statusBanner = "Resposta recebida de ${result.telemetry.providerLabel}.",
                        )
                    }
                    syncOverlayService(OverlayState.DONE)
                    if (speakReply) {
                        voiceController.speak(result.text, _uiState.value.assistantConfig.ttsVolume)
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
            it.copy(
                reasoning = level,
                batchTracker = it.batchTracker.copy(window = newWindow),
                statusBanner = "Raciocínio: ${level.labelPt} · lote efetivo: ${newWindow.displayValue()}",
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
            if (_uiState.value.overlayServiceRunning) {
                OverlayService.stopSession(getApplication())
                _uiState.update { it.copy(overlayServiceRunning = false) }
            }
        }
    }

    // --- Provedores & Chaves (Android Keystore AES-256-GCM) ---

    fun selectProvider(kind: ProviderKind) {
        val existingEndpoint = _uiState.value.customEndpointInput
        val endpointCheck = if (kind == ProviderKind.CUSTOM_HTTPS && existingEndpoint.isNotBlank()) {
            ProviderPolicy.validateCustomEndpoint(existingEndpoint)
        } else {
            null
        }
        _uiState.update {
            it.copy(
                provider = kind,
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
                statusBanner = "Provedor: ${kind.label}.",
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
        voiceController.release()
        super.onCleared()
    }
}
