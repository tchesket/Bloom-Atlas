# Experimental Vulva Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Behind a new Beta Lab switch, make Blossom's vulva look and move more realistically.

**Architecture:** One new flag (`betaVulvaExperimental`) flows from `BlossomViewportSessionState` into `VulvaDeformationState` (geometry) and a new shader uniform (shading). Each realism step branches on it, so with the flag off the output is unchanged.

**Tech Stack:** Kotlin, GLES2 GLSL in `VulvaGlRenderer.kt`, JUnit/Robolectric, offline render harness.

**Spec:** `docs/superpowers/specs/2026-12-14-experimental-vulva-design.md`

## Global Constraints
- Flag off ⇒ the current vulva is unchanged (geometry identical; shader branch inactive).
- Each shader part ≤ 65,535 bytes; parts 1B (64,298) and 3B (65,420) are full, so new shading goes in a new part `FRAGMENT_SHADER_PART_3C`, appended last.
- Every step is judged on matched renders (rest + spread; above, front, 3/4, side light) from the harness; regressions are dropped.
- Commits end with the session's Co-Authored-By/Claude-Session trailer; push to `claude`.

## Review Focus
1. Flag off: the vulva patch, arch and glans vertex data are identical to main.
2. Clit Rub and hood retraction with the flag on: the glans is still reachable and visible when retracted.
3. Spread at the elastic limit with the flag on: no mesh inversion or holes at the patch seams.
4. Peak sequence with the flag on: glans swelling and wetness still read.
5. Shader compiles with the new part (CI shader-string tests).

---

### Task E0: Experimental vulva switch
**Files:** `BlossomViewportSessionState.kt`, `VulvaGeometryBuilder.kt` (`VulvaDeformationState`), `InteractiveVulva3DCanvas.kt` (Beta Lab Vulva tab + state mapping), `VulvaGlRenderer.kt` (uniform + part 3C), test `BlossomExperimentalVulvaTest.kt`.
- [ ] Test: the session default is `false`; with the flag off, the patch, arch and glans vertex data equal a default state's; with the flag on, the glans data differs (after E1).
- [ ] Add `betaVulvaExperimental` (default false) end to end, plus a "Experimental vulva" toggle in the Beta Lab Vulva tab, and a `uVulvaExperimental` float uniform and an empty `FRAGMENT_SHADER_PART_3C` hook.
- [ ] Harness: env `EXPV=1` sets the flag.

### Task E1: Clitoris tucked under the hood
**Files:** `VulvaGeometryBuilder.kt` (`updateClitoralGlans`, `updateContinuousLabiaHoodArch`).
- [ ] Test: with the flag on at hoodRetract 0, the glans' front-most point sits behind the hood crest over at least the upper half of the glans; at hoodRetract 1 the glans apex is in front of the hood.
- [ ] Recess and slightly shrink the glans, and let the hood fold cover it at rest and slide off as it retracts. Find and remove the spike at the top of the cleft.
- [ ] Renders: the glans shows only its tip at rest and is revealed when retracted.

### Task E2: Tissue materials
**Files:** `VulvaGlRenderer.kt` (part 3C).
- [ ] Inner labia: darker, slightly pigmented free edge and lighter base; moisture strongest in the vestibule and inner faces, with less sheen on the outer faces. Slit-like urethral opening; soft rim at the vaginal opening.
- [ ] Renders under both lights; no new seams.

### Task E3: Spread keeps the anatomy
**Files:** `VulvaGeometryBuilder.kt` (`evaluateVulvaDetail*`, arch).
- [ ] Test: with the flag on at full spread, the outer labia's crest stays raised (height above the floor ≥ a set fraction of rest), and the inner labia's free edge stays distinct from the vestibule.
- [ ] Renders: spread shows the outer labia rolled outward and the inner labia unfolded.

### Task E4: Physics and behaviour
**Files:** `InteractiveVulva3DCanvas.kt` (tissue springs), `VulvaGeometryBuilder.kt` (arousal swelling).
- [ ] Test: with the flag on, arousal engorgement thickens the labia (crest height rises with engorgement); the release spring is less damped (overshoot > 0).
- [ ] Follow-through on release; labia swell and darken with arousal.

### Final
- [ ] Whole-branch self-review; matched before/after render set sent to the owner.
<!-- AI Studio sync refresh 2026-12-22 -->
