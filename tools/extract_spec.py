#!/usr/bin/env python3
"""Gera crates/agent-core/src/spec_generated.rs a partir de /workspace/timing-profiles.json (fonte unica).
Uso: python3 tools/extract_spec.py [/caminho/timing-profiles.json] [/caminho/saida.rs]
"""
import json, sys
src = sys.argv[1] if len(sys.argv) > 1 else "/workspace/timing-profiles.json"
dst = sys.argv[2] if len(sys.argv) > 2 else "/workspace/app-agentico-rust/crates/agent-core/src/spec_generated.rs"
d = json.load(open(src, encoding="utf-8"))
p = d["profiles"]
def prof(m): return p[m]
def prot(m): return p[m]["protected"]
rl = d["reasoningLevels"]["levels"]
vp = d.get("visualPresence", {})
border = vp.get("border", {}); ct = vp.get("controlTargets", {}); ps = vp.get("perStatePresence", {})
def st(k, sub, default): 
    v = ps.get(k, {}).get(sub, default); return v
apt = d.get("actionsPerTask", {})
tb = d.get("tokenBudgetPerTask", {})
gi = d.get("gestureInterrupt", {})
skills = [s["id"] for s in d["skills"]["skills"]]
lines = []
lines.append("// GERADO por tools/extract_spec.py a partir de timing-profiles.json — NAO editar a mao.")
lines.append("// Fonte unica de valores: /workspace/timing-profiles.json (spec aprovada).")
lines.append("")
for m in ["low","medium","fast"]:
    pr = prof(m); pt = prot(m); U = m.upper()
    for field in ["holdBudgetMs","doubleTapGapMs","doubleTapLimitMs","longPressMs","handshakeMs","overlayAnnouncementMs","moveThrottleMs","pressAnimationMs","scrollSettleMs","feedbackFadeMs"]:
        lines.append(f"pub const TIMING_{U}_{field.upper()}: u64 = {pr[field]};")
    for field in ["holdToConfirmMs","undoWindowMs","errorFeedbackMs","confirmationWindowMs"]:
        lines.append(f"pub const PROTECTED_{U}_{field.upper()}: u64 = {pt[field]};")
    lines.append("")
for lvl in ["low","medium","high","max"]:
    L = rl[lvl]; U = lvl.upper()
    lines.append(f"pub const REASONING_{U}_THINKING_BUDGET_TOKENS: u64 = {L['thinkingBudgetTokens']};")
    lines.append(f"pub const REASONING_{U}_MAX_PLAN_STEPS: u32 = {L['maxPlanSteps']};")
    lines.append(f"pub const REASONING_{U}_SELF_CHECKS: u32 = {L['selfChecks']};")
    lines.append(f"pub const REASONING_{U}_MAX_RETRIES_TOTAL: u32 = {L['maxRetries']};")
lines.append("")
lines.append(f"pub const VISUAL_BORDER_DEFAULT_DP: u64 = {border.get('defaultThicknessDp',6)};")
rng = border.get('thicknessRangeDp',[4,10])
lines.append(f"pub const VISUAL_BORDER_MIN_DP: u64 = {rng[0]};")
lines.append(f"pub const VISUAL_BORDER_MAX_DP: u64 = {rng[1]};")
lines.append(f"pub const VISUAL_TOUCH_STRIP_DP: u64 = {border.get('touchStripDp',24)};")
lines.append(f"pub const CONTROL_MIN_DP: u64 = {ct.get('minimumDp',48)};")
lines.append(f"pub const CONTROL_PREFERRED_DP: u64 = {ct.get('executionControlsPreferredDp',56)};")
lines.append(f"pub const LABEL_MIN_SP: u64 = {vp.get('labelsCounters',{}).get('stateLabelMinSp',14) if isinstance(vp.get('labelsCounters'),dict) else 14};")
for k,defb in [("analyzing",1.3),("executing",1.4),("awaiting_confirmation",1.5),("paused_cancelled",0.5),("done",1.2)]:
    lines.append(f"pub const BRIGHTNESS_{k.upper()}: f32 = {st(k,'brightnessScale',defb)};")
lines.append("")
lines.append("pub const BATCH_OPTIONS: [u32; 4] = [4, 12, 24, 30];")
lines.append(f"pub const BATCH_DEFAULT: u32 = {apt.get('defaultOption',30)};")
lines.append(f"pub const TOKEN_BUDGET_DEFAULT: u64 = {tb.get('defaultTokens',1048576)};")
lines.append(f"pub const GESTURE_DEFAULT: &str = \"{gi.get('defaultOption','swipe_both')}\";")
lines.append("pub const FAST_PREVIEW_SECONDS: u64 = 10;")
lines.append("pub const SKILL_IDS: [&str; %d] = [%s];" % (len(skills), ", ".join(f'"{s}"' for s in skills)))
lines.append("")
open(dst,"w",encoding="utf-8").write("\n".join(lines))
print(f"gerado {dst} com {len(lines)} linhas; skills={len(skills)}")
