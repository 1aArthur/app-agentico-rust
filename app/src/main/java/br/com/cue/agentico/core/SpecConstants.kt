package br.com.cue.agentico.core

/**
 * Port 1:1 de `crates/agent-core/src/spec_generated.rs`.
 * Fonte única dos valores da especificação aprovada.
 */
object SpecConstants {
    // Timing LOW
    const val TIMING_LOW_HOLD_BUDGET_MS: Long = 18_000L
    const val TIMING_LOW_DOUBLE_TAP_GAP_MS: Long = 120L
    const val TIMING_LOW_DOUBLE_TAP_LIMIT_MS: Long = 380L
    const val TIMING_LOW_LONG_PRESS_MS: Long = 650L
    const val TIMING_LOW_HANDSHAKE_MS: Long = 20_000L
    const val TIMING_LOW_OVERLAY_ANNOUNCEMENT_MS: Long = 9_000L
    const val TIMING_LOW_MOVE_THROTTLE_MS: Long = 32L
    const val TIMING_LOW_PRESS_ANIMATION_MS: Long = 180L
    const val TIMING_LOW_SCROLL_SETTLE_MS: Long = 320L
    const val TIMING_LOW_FEEDBACK_FADE_MS: Long = 450L
    const val PROTECTED_LOW_HOLD_TO_CONFIRM_MS: Long = 2_000L
    const val PROTECTED_LOW_UNDO_WINDOW_MS: Long = 8_000L
    const val PROTECTED_LOW_ERROR_FEEDBACK_MS: Long = 6_000L
    const val PROTECTED_LOW_CONFIRMATION_WINDOW_MS: Long = 15_000L

    // Timing MEDIUM
    const val TIMING_MEDIUM_HOLD_BUDGET_MS: Long = 10_000L
    const val TIMING_MEDIUM_DOUBLE_TAP_GAP_MS: Long = 60L
    const val TIMING_MEDIUM_DOUBLE_TAP_LIMIT_MS: Long = 220L
    const val TIMING_MEDIUM_LONG_PRESS_MS: Long = 400L
    const val TIMING_MEDIUM_HANDSHAKE_MS: Long = 15_000L
    const val TIMING_MEDIUM_OVERLAY_ANNOUNCEMENT_MS: Long = 6_500L
    const val TIMING_MEDIUM_MOVE_THROTTLE_MS: Long = 16L
    const val TIMING_MEDIUM_PRESS_ANIMATION_MS: Long = 120L
    const val TIMING_MEDIUM_SCROLL_SETTLE_MS: Long = 180L
    const val TIMING_MEDIUM_FEEDBACK_FADE_MS: Long = 300L
    const val PROTECTED_MEDIUM_HOLD_TO_CONFIRM_MS: Long = 1_200L
    const val PROTECTED_MEDIUM_UNDO_WINDOW_MS: Long = 5_000L
    const val PROTECTED_MEDIUM_ERROR_FEEDBACK_MS: Long = 4_000L
    const val PROTECTED_MEDIUM_CONFIRMATION_WINDOW_MS: Long = 10_000L

    // Timing FAST
    const val TIMING_FAST_HOLD_BUDGET_MS: Long = 6_000L
    const val TIMING_FAST_DOUBLE_TAP_GAP_MS: Long = 30L
    const val TIMING_FAST_DOUBLE_TAP_LIMIT_MS: Long = 160L
    const val TIMING_FAST_LONG_PRESS_MS: Long = 220L
    const val TIMING_FAST_HANDSHAKE_MS: Long = 8_000L
    const val TIMING_FAST_OVERLAY_ANNOUNCEMENT_MS: Long = 1_800L
    const val TIMING_FAST_MOVE_THROTTLE_MS: Long = 8L
    const val TIMING_FAST_PRESS_ANIMATION_MS: Long = 60L
    const val TIMING_FAST_SCROLL_SETTLE_MS: Long = 80L
    const val TIMING_FAST_FEEDBACK_FADE_MS: Long = 120L
    const val PROTECTED_FAST_HOLD_TO_CONFIRM_MS: Long = 1_200L
    const val PROTECTED_FAST_UNDO_WINDOW_MS: Long = 5_000L
    const val PROTECTED_FAST_ERROR_FEEDBACK_MS: Long = 4_000L
    const val PROTECTED_FAST_CONFIRMATION_WINDOW_MS: Long = 10_000L

    // Reasoning budgets
    const val REASONING_LOW_THINKING_BUDGET_TOKENS: Long = 512L
    const val REASONING_LOW_MAX_PLAN_STEPS: Int = 3
    const val REASONING_LOW_SELF_CHECKS: Int = 0
    const val REASONING_LOW_MAX_RETRIES_TOTAL: Int = 1

    const val REASONING_MEDIUM_THINKING_BUDGET_TOKENS: Long = 2_048L
    const val REASONING_MEDIUM_MAX_PLAN_STEPS: Int = 8
    const val REASONING_MEDIUM_SELF_CHECKS: Int = 1
    const val REASONING_MEDIUM_MAX_RETRIES_TOTAL: Int = 2

    const val REASONING_HIGH_THINKING_BUDGET_TOKENS: Long = 8_192L
    const val REASONING_HIGH_MAX_PLAN_STEPS: Int = 20
    const val REASONING_HIGH_SELF_CHECKS: Int = 2
    const val REASONING_HIGH_MAX_RETRIES_TOTAL: Int = 3

    const val REASONING_MAX_THINKING_BUDGET_TOKENS: Long = 16_384L
    const val REASONING_MAX_MAX_PLAN_STEPS: Int = 32
    const val REASONING_MAX_SELF_CHECKS: Int = 3
    const val REASONING_MAX_MAX_RETRIES_TOTAL: Int = 4

    // Visual & accessibility constraints
    const val VISUAL_BORDER_DEFAULT_DP: Int = 6
    const val VISUAL_BORDER_MIN_DP: Int = 4
    const val VISUAL_BORDER_MAX_DP: Int = 10
    const val VISUAL_TOUCH_STRIP_DP: Int = 24
    const val CONTROL_MIN_DP: Int = 48
    const val CONTROL_PREFERRED_DP: Int = 56
    const val LABEL_MIN_SP: Int = 14

    const val BRIGHTNESS_ANALYZING: Float = 1.3f
    const val BRIGHTNESS_EXECUTING: Float = 1.4f
    const val BRIGHTNESS_AWAITING_CONFIRMATION: Float = 1.5f
    const val BRIGHTNESS_PAUSED_CANCELLED: Float = 0.5f
    const val BRIGHTNESS_DONE: Float = 1.2f

    // Batch & operational defaults
    val BATCH_OPTIONS: List<Int> = listOf(4, 12, 24, 30)
    const val BATCH_DEFAULT: Int = 30
    const val TOKEN_BUDGET_DEFAULT: Long = 1_048_576L
    const val GESTURE_DEFAULT: String = "swipe_both"
    const val FAST_PREVIEW_SECONDS: Long = 10L

    val SKILL_IDS: List<String> = listOf(
        // Core (14)
        "plan-and-verify",
        "screen-observer",
        "ui-automator",
        "app-launcher",
        "text-input",
        "scroll-and-navigate",
        "command-runner",
        "context-manager",
        "memory-manager",
        "provider-router",
        "reasoning-controller",
        "timing-controller",
        "overlay-agent",
        "device-diagnostics",
        // Autonomous & Orchestration (5)
        "autonomous-workflow",
        "multi-agent-delegator",
        "research-synthesizer",
        "api-connector",
        "task-scheduler",
        // Browser & Playwright (3)
        "playwright-runner",
        "browser-inspector",
        "web-form-verifier",
        // Reverse Engineering & Static Analysis (2)
        "rea-static-analysis",
        "binary-metadata-triage",
        // Cybersecurity & OSINT (3)
        "cyber-posture-audit",
        "osint-public-intel",
        "threat-intel-correlator",
        // Blue Team & Authorized Defensive Ops (5)
        "blue-team-siem",
        "incident-response",
        "hardening-advisor",
        "red-team-tabletop",
        "supply-chain-guard",
        // Vision & Real-Time Multimodal (6)
        "vision-image-analyzer",
        "realtime-camera-reader",
        "realtime-ocr-extractor",
        "ui-screenshot-auditor",
        "chart-diagram-reader",
        "document-visual-summary",
        "screen-share-reader",
        "agentic-screen-copilot",
    )
}
