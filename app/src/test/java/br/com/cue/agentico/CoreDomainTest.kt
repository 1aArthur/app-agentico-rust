package br.com.cue.agentico

import br.com.cue.agentico.core.ActionRequest
import br.com.cue.agentico.core.ApprovalLevel
import br.com.cue.agentico.core.ApprovalPolicy
import br.com.cue.agentico.core.ApprovalScope
import br.com.cue.agentico.core.AssistantVisualState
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
import br.com.cue.agentico.core.OverlayEvent
import br.com.cue.agentico.core.OverlayMachine
import br.com.cue.agentico.core.OverlayState
import br.com.cue.agentico.core.ProviderPolicy
import br.com.cue.agentico.core.ReasoningLevel
import br.com.cue.agentico.core.ReasoningPolicy
import br.com.cue.agentico.core.SensitivePolicy
import br.com.cue.agentico.core.SensitiveSignal
import br.com.cue.agentico.core.SkillCatalog
import br.com.cue.agentico.core.SpecConstants
import br.com.cue.agentico.core.TestedState
import br.com.cue.agentico.core.TimingMode
import br.com.cue.agentico.core.TimingSpec
import br.com.cue.agentico.core.ToolCatalog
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
        assertEquals(32, skills.size)
        assertEquals(SpecConstants.SKILL_IDS, skills.map { it.id })
        assertEquals(6, skills.map { it.category }.toSet().size)
        skills.forEach { skill ->
            skill.allowedTools.forEach { toolId ->
                assertFalse("Forbidden tool $toolId in ${skill.id}", ToolCatalog.isForbiddenToolId(toolId))
            }
        }
        val redTeamTabletop = skills.first { it.id == "red-team-tabletop" }
        assertTrue(redTeamTabletop.requiresApproval)
        val playwright = skills.first { it.id == "playwright-runner" }
        assertTrue(playwright.requiresApproval)

        val tools = ToolCatalog.catalog()
        assertEquals(16, tools.size)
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
}
