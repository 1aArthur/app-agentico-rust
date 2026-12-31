package br.com.cue.agentico

import br.com.cue.agentico.core.ActionRequest
import br.com.cue.agentico.core.ActionRiskLevel
import br.com.cue.agentico.core.ActionSafetyGate
import br.com.cue.agentico.core.AgentActionType
import br.com.cue.agentico.core.AgenticPlanParser
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.ApprovalPolicy
import br.com.cue.agentico.core.ApprovalScope
import br.com.cue.agentico.core.AssistantVisualState
import br.com.cue.agentico.core.GroundedScreenSnapshot
import br.com.cue.agentico.core.NormalizedBounds
import br.com.cue.agentico.core.UiElementSnapshot
import br.com.cue.agentico.core.BatchEvent
import br.com.cue.agentico.core.BatchSize
import br.com.cue.agentico.core.BatchTracker
import br.com.cue.agentico.core.BatchWindow
import br.com.cue.agentico.core.ChatMessage
import br.com.cue.agentico.core.Decision
import br.com.cue.agentico.core.DiagnosticsPolicy
import br.com.cue.agentico.core.EndpointError
import br.com.cue.agentico.core.EndpointValidationResult
import br.com.cue.agentico.core.MessageRole
import br.com.cue.agentico.core.FastPreview
import br.com.cue.agentico.core.GestureEvent
import br.com.cue.agentico.core.GestureKind
import br.com.cue.agentico.core.GestureOption
import br.com.cue.agentico.core.GestureOutcome
import br.com.cue.agentico.core.GesturePolicy
import br.com.cue.agentico.core.ImageAttachment
import br.com.cue.agentico.core.OverlayEvent
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.ProviderKind
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ModelPrecisionConfig
import br.com.cue.agentico.core.PrecisionPreset
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import br.com.cue.agentico.core.SafeMathEvaluator
import br.com.cue.agentico.core.ScreenAnalysisMode
import br.com.cue.agentico.core.ScreenFrameSignature
import br.com.cue.agentico.core.ScreenPromptBuilder
import br.com.cue.agentico.core.ScreenQualityPreset
import br.com.cue.agentico.core.SensitivePolicy
import br.com.cue.agentico.core.SensitiveSignal
import br.com.cue.agentico.core.SkillCatalog
import br.com.cue.agentico.core.SpecConstants
import br.com.cue.agentico.core.StudioToolParser
import br.com.cue.agentico.core.StudioWorkspacePolicy
import br.com.cue.agentico.core.TestedState
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.core.TimingSpec
import br.com.cue.agentico.core.ToolCatalog
import br.com.cue.agentico.core.VisionAttachmentPolicy
import br.com.cue.agentico.ui.model.Buttons3dCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreDomainTest {
    @Test
    fun fastProtectedTimesEqualMediumAndPreviewIsTenSeconds() {
        assertEquals(TimingSpec.protectedTimes(TimingMode.FAST), TimingSpec.protectedTimes(TimingMode.MEDIUM))
        val preview = FastPreview(1_000L)
        assertEquals(10_000L, preview.remainingMs(1_000L))
        assertTrue(preview.isExpired(11_000L))
        assertEquals(TimingMode.MEDIUM, preview.revertTo(TimingMode.MEDIUM))
    }

    @Test
    fun reasoningDefaultsMaxAndHonestFallbackNeverFakes() {
        assertEquals(ReasoningLevel.MAX, ReasoningLevel.DEFAULT)
        val partial = ReasoningPolicy.resolve(
            ReasoningLevel.MAX,
            listOf(ReasoningLevel.LOW, ReasoningLevel.MEDIUM, ReasoningLevel.HIGH),
        )
        assertEquals(ReasoningLevel.HIGH, partial.effective)
        val none = ReasoningPolicy.resolve(ReasoningLevel.MAX, emptyList())
        assertNull(none.effective)
        assertFalse(ReasoningPolicy.MAY_DOWNGRADE_OR_BLOCK_BY_COST)
    }

    @Test
    fun approvalEnforcesFloorExpiryAndShellBlocking() {
        val baseReq = ActionRequest(
            packageName = "br.example.app",
            toolId = "open_screen_by_documented_intent",
            destination = "br.example.app/settings",
            dataClass = "public_ui_state",
            changesStateOrExternalEffect = true,
            isReadonlyLocalDiagnostic = false,
        )
        val scope = ApprovalScope(
            packageName = "br.example.app",
            toolId = "open_screen_by_documented_intent",
            destination = "br.example.app/settings",
            dataClass = "public_ui_state",
            taskOrSessionScope = "t1",
            expiresAtMs = 1_000L,
            level = ApprovalLevel.FULL_ACCESS,
            createdAtMs = 0L,
        )
        assertEquals(Decision.ALLOWED, ApprovalPolicy.decide(ApprovalLevel.FULL_ACCESS, scope, baseReq, 100L))
        assertEquals(Decision.NEEDS_PREVIEW_CONFIRMATION, ApprovalPolicy.decide(ApprovalLevel.MEDIUM, scope, baseReq, 2_000L))
        assertEquals(
            Decision.NEEDS_PREVIEW_CONFIRMATION,
            ApprovalPolicy.decide(ApprovalLevel.FULL_ACCESS, scope, baseReq.copy(isPurchaseOrPayment = true), 100L),
        )
        assertEquals(
            Decision.BLOCKED_FORBIDDEN_TOOL,
            ApprovalPolicy.decide(ApprovalLevel.FULL_ACCESS, scope, baseReq.copy(toolId = "sh -c rm -rf /"), 100L),
        )
    }

    @Test
    fun batchTrackerCapsEffectiveWindowAndTriggersReevaluation() {
        assertEquals(BatchWindow.Finite(3), BatchWindow.effective(BatchSize.Finite(30), ReasoningLevel.LOW))
        var tracker = BatchTracker(BatchWindow.Finite(2))
        val (t1, e1) = tracker.recordVerified()
        assertEquals(BatchEvent.CONTINUE, e1)
        val (t2, e2) = t1.recordVerified()
        assertEquals(BatchEvent.REEVALUATION_NEEDED, e2)
        tracker = t2.startNextBatch(true)
        assertEquals(0, tracker.verifiedInCurrentBatch)
        assertEquals(2, tracker.verifiedTotal)
        assertEquals(2, tracker.requestsUsed)
    }

    @Test
    fun gestureFailClosedOnSyntheticOrSensitive() {
        val swipe = GestureEvent(
            kind = GestureKind.SWIPE_LEFT,
            displacementDp = 120f,
            durationMs = 200L,
            predominantlyHorizontal = true,
            isRealPhysicalTouch = true,
            isSyntheticFromAgent = false,
            sessionActive = true,
            onSensitiveScreen = false,
        )
        assertEquals(GestureOutcome.CANCEL_TASK_DISCARD_QUEUE, GesturePolicy.evaluate(GestureOption.SWIPE_BOTH, swipe))
        assertEquals(GestureOutcome.IGNORED, GesturePolicy.evaluate(GestureOption.SWIPE_BOTH, swipe.copy(onSensitiveScreen = true)))
        assertEquals(GestureOutcome.IGNORED, GesturePolicy.evaluate(GestureOption.SWIPE_BOTH, swipe.copy(isSyntheticFromAgent = true)))
    }

    @Test
    fun overlayBorderDoubleAndElevenAssistantStatesMatchSpec() {
        val awaiting = OverlayMachine.visualFor(OverlayState.AWAITING_CONFIRMATION, reduceMotion = false, configuredBorderDp = 6)
        assertEquals(8, awaiting.borderDp)
        assertTrue(awaiting.doubleBorder)
        assertEquals(1.5f, awaiting.brightnessScale)

        val executing = OverlayMachine.visualFor(OverlayState.EXECUTING, reduceMotion = false, configuredBorderDp = 10)
        assertEquals(10, executing.borderDp)
        assertFalse(executing.doubleBorder)

        val paused = OverlayMachine.visualFor(OverlayState.PAUSED, reduceMotion = false, configuredBorderDp = 10)
        assertEquals(4, paused.borderDp)
        assertFalse(paused.animated)

        val expectedKeys = listOf(
            "idle", "listening", "transcribing", "thinking", "executing",
            "waiting_approval", "speaking", "paused", "cancelled", "completed", "error",
        )
        assertEquals(expectedKeys, AssistantVisualState.entries.map { it.wireKey })
    }

    @Test
    fun hardenedAntiSsrfAndSecretRedaction() {
        assertTrue(ProviderPolicy.validateCustomEndpoint("https://api.example.com/v1") is EndpointValidationResult.Valid)
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://127.0.0.1/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://0.0.0.0/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://100.64.0.1/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://[::1]/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.INVALID_PORT),
            ProviderPolicy.validateCustomEndpoint("https://api.example.com:8443/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.KEY_IN_QUERY_STRING),
            ProviderPolicy.validateCustomEndpoint("https://api.example.com/v1?api_key=secret"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.MALFORMED_URL),
            ProviderPolicy.validateCustomEndpoint("https://bad host/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.MALFORMED_URL),
            ProviderPolicy.validateCustomEndpoint("   "),
        )
        val redacted = ProviderPolicy.redactSecrets("Authorization: Bearer abc123 api_key=xyz sk-secret9999")
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("xyz"))
        assertFalse(redacted.contains("secret9999"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun skillsToolsAndBoundedControlBridgeQueue() {
        val skills = SkillCatalog.registry()
        assertEquals(40, skills.size)
        assertEquals(SpecConstants.SKILL_IDS, skills.map { it.id })
        assertEquals(7, skills.map { it.category }.toSet().size)
        skills.forEach { skill ->
            skill.allowedTools.forEach { toolId ->
                assertFalse("Forbidden tool $toolId in ${skill.id}", ToolCatalog.isForbiddenToolId(toolId))
            }
        }
        val redTeamTabletop = skills.first { it.id == "red-team-tabletop" }
        assertTrue(redTeamTabletop.requiresApproval)
        val playwright = skills.first { it.id == "playwright-runner" }
        assertTrue(playwright.requiresApproval)
        val liveCam = skills.first { it.id == "realtime-camera-reader" }
        assertTrue(liveCam.minimumPermissions.contains("camera"))
        val screenReader = skills.first { it.id == "screen-share-reader" }
        assertTrue(screenReader.requiresApproval)
        val screenCopilot = skills.first { it.id == "agentic-screen-copilot" }
        assertTrue(screenCopilot.requiresApproval)

        val tools = ToolCatalog.catalog()
        assertEquals(19, tools.size)
        tools.filter { it.tested != TestedState.TESTED }.forEach {
            assertFalse(it.mayRetryAfterVerification())
            assertFalse(it.mayUndo())
        }
        assertEquals(20, Buttons3dCatalog.zone1Buttons().size + Buttons3dCatalog.zone2Buttons().size)

        // Drain any leftovers, then test allowlist & bounded cap of 32
        AgentControlBridge.drainPending()
        assertFalse(AgentControlBridge.dispatch("task.unknown"))
        repeat(AgentControlBridge.MAX_PENDING_CONTROLS) {
            assertTrue(AgentControlBridge.dispatch(OverlayService.ACTION_PAUSE))
        }
        assertFalse(AgentControlBridge.dispatch(OverlayService.ACTION_CANCEL))
        assertEquals(AgentControlBridge.MAX_PENDING_CONTROLS, AgentControlBridge.drainPending().size)

        // Drain any leftovers, then test bounded overlay prompt queue cap of 16
        AgentControlBridge.drainPendingPrompts()
        assertFalse(AgentControlBridge.submitOverlayPrompt("   "))
        repeat(AgentControlBridge.MAX_PENDING_PROMPTS) { idx ->
            assertTrue(AgentControlBridge.submitOverlayPrompt("prompt-$idx"))
        }
        assertFalse(AgentControlBridge.submitOverlayPrompt("overflow"))
        assertEquals(AgentControlBridge.MAX_PENDING_PROMPTS, AgentControlBridge.drainPendingPrompts().size)

        val defaultMsg = ChatMessage(id = "1", role = MessageRole.USER, text = "oi", timestampMs = 1L)
        assertFalse(defaultMsg.isLocalNotice)
        val noticeMsg = ChatMessage(id = "2", role = MessageRole.SYSTEM, text = "erro local", timestampMs = 2L, isLocalNotice = true)
        assertTrue(noticeMsg.isLocalNotice)

        assertTrue(SensitivePolicy.assess(listOf(SensitiveSignal.PASSWORD_FIELD)).suspended)
        assertFalse(DiagnosticsPolicy.previewIsSafeToShow(DiagnosticsPolicy.buildPreview("x", "y", listOf("Bearer abc"))))
    }

    @Test
    fun multimodalVisionProvidersAndAttachmentPolicy() {
        assertTrue(ProviderKind.OPENAI.supportsVision)
        assertTrue(ProviderKind.GEMINI.supportsVision)
        assertFalse(ProviderKind.DEEP_SEEK.supportsVision)
        ProviderKind.entries.forEach { kind ->
            val baseUrl = kind.defaultBaseUrl
            if (baseUrl != null) {
                assertTrue(
                    "Invalid defaultBaseUrl for ${kind.name}: $baseUrl",
                    ProviderPolicy.validateCustomEndpoint(baseUrl) is EndpointValidationResult.Valid,
                )
            }
        }

        val att = ImageAttachment(
            id = "img-1",
            label = "frame.jpg",
            mimeType = "image/jpeg",
            base64Data = "AAAA",
            widthPx = 640,
            heightPx = 480,
            byteSize = 2048,
        )
        assertEquals("data:image/jpeg;base64,AAAA", att.toDataUrl())
        assertEquals("2 KB", att.sizeKbLabel())
        assertNull(VisionAttachmentPolicy.validateAttachment(att.mimeType, att.byteSize, att.base64Data))
        assertTrue(VisionAttachmentPolicy.validateAttachment("image/gif", att.byteSize, att.base64Data) != null)
        assertTrue(
            VisionAttachmentPolicy.validateAttachment(
                att.mimeType,
                VisionAttachmentPolicy.MAX_IMAGE_BYTES + 1,
                att.base64Data,
            ) != null,
        )

        assertTrue(VisionAttachmentPolicy.canAttach(0))
        assertTrue(VisionAttachmentPolicy.canAttach(VisionAttachmentPolicy.MAX_IMAGES_PER_MESSAGE - 1))
        assertFalse(VisionAttachmentPolicy.canAttach(VisionAttachmentPolicy.MAX_IMAGES_PER_MESSAGE))

        assertTrue(VisionAttachmentPolicy.shouldIncludeImagesForIndex(index = 9, totalMessages = 10))
        assertFalse(VisionAttachmentPolicy.shouldIncludeImagesForIndex(index = 2, totalMessages = 10))

        assertEquals(2, VisionAttachmentPolicy.computeSampleSize(2500, 1500, 1024))
        val (sw, sh) = VisionAttachmentPolicy.computeScaledDimensions(2048, 1024, 1024)
        assertEquals(1024, sw)
        assertEquals(512, sh)

        assertEquals(
            VisionAttachmentPolicy.DEFAULT_IMAGE_PROMPT,
            VisionAttachmentPolicy.effectivePromptText("   ", attachmentCount = 1),
        )
        assertEquals("descreva", VisionAttachmentPolicy.effectivePromptText(" descreva ", attachmentCount = 1))
    }

    @Test
    fun screenFrameIntelligenceDiffParsingAndPrompts() {
        val black = ScreenFrameSignature.fromGrid(IntArray(256) { 0 })
        assertTrue(black.isLikelyBlank())

        val frameA = ScreenFrameSignature.fromGrid(IntArray(256) { if (it < 128) 30 else 210 })
        val frameASame = ScreenFrameSignature.fromGrid(IntArray(256) { if (it < 128) 32 else 208 })
        val frameB = ScreenFrameSignature.fromGrid(IntArray(256) { if (it < 128) 220 else 20 })
        assertFalse(frameA.isLikelyBlank())

        val lowDiff = frameA.differencePercent(frameASame)
        val highDiff = frameA.differencePercent(frameB)
        assertTrue("Expected low diff, got $lowDiff", lowDiff < ScreenFrameSignature.AUTO_SKIP_CHANGE_THRESHOLD_PCT)
        assertTrue("Expected high diff, got $highDiff", highDiff > 50f)

        assertTrue(
            ScreenFrameSignature.shouldSkipAutoAnalysis(
                skipUnchangedEnabled = true,
                manualTrigger = false,
                hasPreviousAnalyzedFrame = true,
                changePercent = lowDiff,
            ),
        )
        assertFalse(
            ScreenFrameSignature.shouldSkipAutoAnalysis(
                skipUnchangedEnabled = true,
                manualTrigger = true,
                hasPreviousAnalyzedFrame = true,
                changePercent = lowDiff,
            ),
        )

        assertEquals("high", ScreenQualityPreset.SHARP.imageDetail)
        assertEquals("high", ScreenQualityPreset.ULTRA_OCR.imageDetail)
        assertTrue(ScreenQualityPreset.ULTRA_OCR.maxEdgePx > ScreenQualityPreset.SHARP.maxEdgePx)

        val sys = ScreenPromptBuilder.buildSystemPrompt(ScreenAnalysisMode.COPILOT)
        assertTrue(sys.contains("[TELA]"))
        val user = ScreenPromptBuilder.buildUserPrompt(
            mode = ScreenAnalysisMode.UI_DEBUG,
            customQuestion = "Tem algum botão quebrado?",
            activeSkillTitle = null,
            activeSkillTemplate = null,
            frameChangePercent = 34.2f,
            previousReadings = listOf("Tela: Início | Ação sugerida: Abrir Config"),
            appContextBlock = "[Estado seguro do AnyClick Agent]\n- Estado overlay: Executando",
        )
        assertTrue(user.contains("Tem algum botão quebrado?"))
        assertTrue(user.contains("34%"))
        assertTrue(user.contains("Início"))
        assertTrue(user.contains("Estado overlay: Executando"))

        val raw = """
            [TELA]: Configurações de rede
            [MUDANÇA]: Menu Wi-Fi aberto
            [AÇÃO]: Toque em «Conectar»
            [ALERTA]: nenhum
        """.trimIndent()
        val insight = ScreenPromptBuilder.parseReading(raw, changePercent = 28f, timestampMs = 100L)
        assertTrue(insight.hasStructuredSections)
        assertEquals("Configurações de rede", insight.screenLabel)
        assertEquals("Menu Wi-Fi aberto", insight.changeSummary)
        assertEquals("Toque em «Conectar»", insight.nextAction)
        assertNull(insight.alertWarning)
        assertFalse(insight.toSpeechText().contains("«"))

        val cleaned = ScreenPromptBuilder.stripForSpeech("**Olá** veja `erro` em https://example.com ```val x = 1```")
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("bloco de código omitido"))
    }

    @Test
    fun agenticActionGroundingAndSafetyGate() {
        val snap = GroundedScreenSnapshot(
            packageName = "com.example.demo",
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            elements = listOf(
                UiElementSnapshot(
                    id = "el_1",
                    label = "Continuar",
                    role = "Botão",
                    bounds = NormalizedBounds(0.1f, 0.8f, 0.9f, 0.9f, 108, 1920, 972, 2160),
                    clickable = true,
                    scrollable = false,
                    checkable = false,
                ),
                UiElementSnapshot(
                    id = "el_2",
                    label = "Confirmar pagamento PIX",
                    role = "Botão",
                    bounds = NormalizedBounds(0.1f, 0.6f, 0.9f, 0.7f, 108, 1440, 972, 1680),
                    clickable = true,
                    scrollable = false,
                    checkable = false,
                ),
                UiElementSnapshot(
                    id = "el_3",
                    label = "Campo senha",
                    role = "Campo",
                    bounds = NormalizedBounds(0.1f, 0.3f, 0.9f, 0.4f, 108, 720, 972, 960),
                    clickable = true,
                    scrollable = false,
                    checkable = false,
                    isSensitiveBlocked = true,
                ),
            ),
        )
        val promptBlock = snap.toPromptBlock()
        assertTrue(promptBlock.contains("[el_1]"))
        assertTrue(promptBlock.contains("Continuar"))

        val aiResponse = """
            [TELA]: Boas-vindas
            [MUDANÇA]: primeira leitura
            [AÇÃO]: Toque em «Continuar»
            [EXECUTAR]: CLICK_ELEMENT | id=el_1 | alvo=«Continuar» | motivo=Avançar fluxo | esperado=Abrir etapa 2 | confianca=0.94
            [ALERTA]: nenhum
        """.trimIndent()
        val parsed = AgenticPlanParser.parseProposedAction(aiResponse, snap, "p-1")
        assertTrue(parsed != null)
        assertEquals(AgentActionType.CLICK_ELEMENT, parsed!!.type)
        assertEquals("el_1", parsed.targetElementId)
        assertTrue(parsed.groundedInTree)
        assertEquals(ActionRiskLevel.LOW, parsed.riskLevel)
        assertEquals(0.5f, parsed.normX!!, 0.01f)
        assertEquals(0.85f, parsed.normY!!, 0.01f)

        val riskyResponse = "[EXECUTAR]: CLICK_ELEMENT | id=el_2 | alvo=«Confirmar pagamento PIX» | motivo=Pagar | esperado=Pago | confianca=0.88"
        val risky = AgenticPlanParser.parseProposedAction(riskyResponse, snap, "p-2")!!
        assertEquals(ActionRiskLevel.REQUIRES_CONFIRMATION, risky.riskLevel)

        val blockedResponse = "[EXECUTAR]: CLICK_ELEMENT | id=el_3 | alvo=«Campo senha» | motivo=Digitar | esperado=Ok | confianca=0.5"
        val blocked = AgenticPlanParser.parseProposedAction(blockedResponse, snap, "p-3")!!
        assertEquals(ActionRiskLevel.BLOCKED_SENSITIVE, blocked.riskLevel)

        val (sysRisk, _) = ActionSafetyGate.classify(
            type = AgentActionType.CLICK_ELEMENT,
            targetLabel = "Abrir",
            targetPackage = "com.android.settings",
        )
        assertEquals(ActionRiskLevel.BLOCKED_SENSITIVE, sysRisk)
    }

    @Test
    fun agentStudioCoreMathParserAndWorkspacePolicy() {
        assertEquals(14.0, SafeMathEvaluator.evaluate("2 + 3 * 4").getOrThrow(), 0.0001)
        assertEquals(20.0, SafeMathEvaluator.evaluate("(2 + 3) * 4").getOrThrow(), 0.0001)
        assertEquals(256.0, SafeMathEvaluator.evaluate("2^8").getOrThrow(), 0.0001)
        assertEquals(9.0, SafeMathEvaluator.evaluate("sqrt(81)").getOrThrow(), 0.0001)
        assertEquals(5.0, SafeMathEvaluator.evaluate("min(12;5)").getOrThrow(), 0.0001)
        assertTrue(SafeMathEvaluator.evaluate("10 / 0").isFailure)

        val parsedCall = StudioToolParser.extractFirstToolCall(
            "Vou calcular com exatidão:\n[FERRAMENTA]: calc | (120 * 1.18) + 45",
        )
        assertTrue(parsedCall != null)
        assertEquals("calc", parsedCall!!.toolName)
        assertEquals("(120 * 1.18) + 45", parsedCall.argument)

        val userCmd = StudioToolParser.parseUserInput("$ ws_write notas.md::olá mundo")!!
        assertEquals("ws_write", userCmd.toolName)
        assertEquals("notas.md::olá mundo", userCmd.argument)

        assertNull(StudioWorkspacePolicy.validateFileName("notas.md"))
        assertNull(StudioWorkspacePolicy.validateFileName("log-2026.json"))
        assertTrue(StudioWorkspacePolicy.validateFileName("../secret.txt") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("payload.dex") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("script.sh") != null)

        val clamped = ModelPrecisionConfig(temperature = 9f, topP = 0f, maxTokens = 10, maxToolHops = 99).normalized()
        assertEquals(1.5f, clamped.temperature, 0.001f)
        assertEquals(0.1f, clamped.topP, 0.001f)
        assertEquals(256, clamped.maxTokens)
        assertEquals(5, clamped.maxToolHops)
        assertEquals("Preciso", ModelPrecisionConfig(temperature = PrecisionPreset.PRECISE.temperature, topP = PrecisionPreset.PRECISE.topP).activePresetLabel())
    }

    @Test
    fun safeMathEvaluatorHandlesCommaArgsDecimalsAndEdgeCases() {
        assertEquals(5.0, SafeMathEvaluator.evaluate("min(12, 5)").getOrThrow(), 0.0001)
        assertEquals(9.0, SafeMathEvaluator.evaluate("max(3, 9)").getOrThrow(), 0.0001)
        assertEquals(1.5, SafeMathEvaluator.evaluate("min(1,5; 2,3)").getOrThrow(), 0.0001)
        assertEquals(25.0, SafeMathEvaluator.evaluate("12,5 * 2").getOrThrow(), 0.0001)
        assertEquals(-2.0, SafeMathEvaluator.evaluate("-5 + 3").getOrThrow(), 0.0001)
        assertEquals(7.0, SafeMathEvaluator.evaluate("abs(-7)").getOrThrow(), 0.0001)
        assertEquals(4.0, SafeMathEvaluator.evaluate("round(3.6)").getOrThrow(), 0.0001)
        assertEquals(0.0, SafeMathEvaluator.evaluate("-0").getOrThrow(), 0.0)
        assertEquals(12.0, SafeMathEvaluator.evaluate("24 ÷ 2").getOrThrow(), 0.0001)
        assertEquals(15.0, SafeMathEvaluator.evaluate("3 × 5").getOrThrow(), 0.0001)
        assertEquals(1.0, SafeMathEvaluator.evaluate("10 % 3").getOrThrow(), 0.0001)
        assertTrue(SafeMathEvaluator.evaluate("10 % 0").isFailure)
        assertTrue(SafeMathEvaluator.evaluate("sqrt(-9)").isFailure)
        assertTrue(SafeMathEvaluator.evaluate("").isFailure)
        assertTrue(SafeMathEvaluator.evaluate("1+".repeat(90)).isFailure)
        assertTrue(SafeMathEvaluator.evaluate("(2 + 3").isFailure)
    }

    @Test
    fun studioParserIgnoresCodeFencesAndWorkspaceRejectsStemlessFiles() {
        val modelReplyWithFence = """
            Use este formato quando precisar:
            ```
            [FERRAMENTA]: calc | 99 * 99
            ```
            Agora o resultado real está pronto.
        """.trimIndent()
        assertNull(StudioToolParser.extractFirstToolCall(modelReplyWithFence))

        val backtickWrapped = "`[FERRAMENTA]: hash_sha256 | anyclick`"
        val parsedBacktick = StudioToolParser.extractFirstToolCall(backtickWrapped)
        assertTrue(parsedBacktick != null)
        assertEquals("hash_sha256", parsedBacktick!!.toolName)
        assertEquals("anyclick", parsedBacktick.argument)

        val bulletCall = "- **[FERRAMENTA]**: time_now"
        val parsedBullet = StudioToolParser.extractFirstToolCall(bulletCall)
        assertTrue(parsedBullet != null)
        assertEquals("time_now", parsedBullet!!.toolName)
        assertEquals("", parsedBullet.argument)

        assertTrue(StudioWorkspacePolicy.validateFileName(".txt") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("nota.") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("dir/nota.txt") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("dir\\nota.txt") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("a..b.txt") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("app.apk") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("native.so") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("tool.jar") != null)
        assertTrue(StudioWorkspacePolicy.validateFileName("a".repeat(49) + ".txt") != null)
        assertNull(StudioWorkspacePolicy.validateFileName("relatorio_v1.csv"))
    }

    @Test
    fun agenticParserCoordinatesOverlayLifecycleAndProviderHardening() {
        val coordAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: CLICK_ELEMENT | alvo=«Avançar» | x=50 | y=80 | confianca=0,85",
            groundedSnapshot = null,
            proposalId = "coord-1",
        )!!
        assertFalse(coordAction.groundedInTree)
        assertEquals(0.5f, coordAction.normX!!, 0.001f)
        assertEquals(0.8f, coordAction.normY!!, 0.001f)
        assertEquals(0.85f, coordAction.confidence, 0.001f)

        val scrollAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: SCROLL_FORWARD | motivo=Ver mais itens | esperado=Lista rolada",
            groundedSnapshot = null,
            proposalId = "scr-1",
        )!!
        assertEquals(AgentActionType.SCROLL_FORWARD, scrollAction.type)
        assertEquals(ActionRiskLevel.LOW, scrollAction.riskLevel)

        val backAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: NAVIGATE_BACK | motivo=Fechar diálogo",
            groundedSnapshot = null,
            proposalId = "back-1",
        )!!
        assertEquals(AgentActionType.NAVIGATE_BACK, backAction.type)

        assertEquals(
            ActionRiskLevel.BLOCKED_SENSITIVE,
            ActionSafetyGate.classify(AgentActionType.CLICK_ELEMENT, "Inserir código OTP", "com.example.app").first,
        )
        assertEquals(
            ActionRiskLevel.BLOCKED_SENSITIVE,
            ActionSafetyGate.classify(AgentActionType.CLICK_ELEMENT, "Copiar API Key", "com.example.app").first,
        )
        assertEquals(
            ActionRiskLevel.REQUIRES_CONFIRMATION,
            ActionSafetyGate.classify(AgentActionType.CLICK_ELEMENT, "Excluir conta", "com.example.app").first,
        )

        val started = OverlayMachine.transition(OverlayState.PAUSED, OverlayEvent.RESUME)
        assertEquals(OverlayState.ANALYZING, started)
        val exec = OverlayMachine.transition(started, OverlayEvent.BEGIN_EXECUTING)
        assertEquals(OverlayState.EXECUTING, exec)
        val confirm = OverlayMachine.transition(exec, OverlayEvent.NEED_CONFIRMATION)
        assertEquals(OverlayState.AWAITING_CONFIRMATION, confirm)
        val cancelled = OverlayMachine.transition(confirm, OverlayEvent.CANCEL)
        assertEquals(OverlayState.CANCELLED, cancelled)

        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.NOT_HTTPS),
            ProviderPolicy.validateCustomEndpoint("http://api.example.com/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.CONTAINS_CREDENTIALS),
            ProviderPolicy.validateCustomEndpoint("https://user:pass@api.example.com/v1"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://169.254.169.254/latest/meta-data"),
        )
        assertEquals(
            EndpointValidationResult.Invalid(EndpointError.PRIVATE_OR_METADATA_HOST),
            ProviderPolicy.validateCustomEndpoint("https://192.168.1.10/v1"),
        )
        val redactedPwd = ProviderPolicy.redactSecrets("password=minhasenha123 token:xyz987")
        assertFalse(redactedPwd.contains("minhasenha123"))
        assertFalse(redactedPwd.contains("xyz987"))

        val insight = ScreenPromptBuilder.parseReading(
            rawText = "[TELA]: Editor\n[ALERTA]: nenhuma",
            changePercent = 12f,
            timestampMs = 5L,
        )
        assertEquals("Editor", insight.screenLabel)
        assertNull(insight.alertWarning)
    }

    @Test
    fun autoReasoningAndSystemIntentActions() {
        val autoRes = ReasoningPolicy.resolve(
            requested = ReasoningLevel.AUTO,
            providerSupported = listOf(ReasoningLevel.LOW, ReasoningLevel.HIGH),
        )
        assertEquals(ReasoningLevel.AUTO, autoRes.effective)
        assertNull(autoRes.effortParamToSend)
        assertTrue(autoRes.uiLabel.contains("Auto"))

        val autoWindow = BatchWindow.effective(BatchSize.Finite(10), ReasoningLevel.AUTO)
        assertEquals(BatchWindow.Finite(10), autoWindow)

        val wifiAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: OPEN_WIFI_SETTINGS | motivo=Abrir Wi-Fi | esperado=Tela Wi-Fi aberta",
            groundedSnapshot = null,
            proposalId = "wifi-1",
        )!!
        assertEquals(AgentActionType.OPEN_WIFI_SETTINGS, wifiAction.type)
        assertTrue(wifiAction.type.isSystemIntentAction)
        assertEquals(ActionRiskLevel.LOW, wifiAction.riskLevel)

        val btAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: OPEN_BLUETOOTH_SETTINGS | motivo=Abrir Bluetooth",
            groundedSnapshot = null,
            proposalId = "bt-1",
        )!!
        assertEquals(AgentActionType.OPEN_BLUETOOTH_SETTINGS, btAction.type)
        assertTrue(btAction.type.isSystemIntentAction)
        assertEquals(ActionRiskLevel.LOW, btAction.riskLevel)

        val settingsAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: OPEN_SETTINGS | motivo=Abrir ajustes",
            groundedSnapshot = null,
            proposalId = "set-1",
        )!!
        assertEquals(AgentActionType.OPEN_SETTINGS, settingsAction.type)
        assertEquals(ActionRiskLevel.LOW, settingsAction.riskLevel)

        val appAction = AgenticPlanParser.parseProposedAction(
            rawText = "[EXECUTAR]: OPEN_APP | pkg=com.android.chrome | alvo=«Chrome» | motivo=Abrir navegador",
            groundedSnapshot = null,
            proposalId = "app-1",
        )!!
        assertEquals(AgentActionType.OPEN_APP, appAction.type)
        assertEquals("com.android.chrome", appAction.targetPackage)
        assertTrue(appAction.type.isSystemIntentAction)
        assertEquals(ActionRiskLevel.LOW, appAction.riskLevel)

        val shizukuMissing = br.com.cue.agentico.system.ShizukuSnapshot()
        assertFalse(shizukuMissing.isReady)
        assertEquals("Shizuku não instalado", shizukuMissing.privilegeModeLabelPt)
        val shizukuAdb = br.com.cue.agentico.system.ShizukuSnapshot(
            installed = true,
            binderAlive = true,
            permissionGranted = true,
            uid = 2000,
        )
        assertTrue(shizukuAdb.isReady)
        assertEquals("Conectado · ADB (shell)", shizukuAdb.privilegeModeLabelPt)
    }
}
