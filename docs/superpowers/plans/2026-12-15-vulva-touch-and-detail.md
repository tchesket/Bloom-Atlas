# Experimental vulva touch and detail — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** press-together, local angled pull, and richer inner labia/vestibule, all behind the experimental switch.
**Architecture:** new pull fields on `VulvaDeformationState`; canvas maps drags to them; geometry warps the patch
sampling and offsets the arch vertices with one shared falloff; detail is added in the patch height/material
functions and the arch cross-section, all gated on `betaVulvaExperimental`.
**Tech Stack:** Kotlin, Compose, GLES2. Tests run in the scratch harness (`gradle test`), renders via `vv.sh`.
**Spec:** `docs/superpowers/specs/2026-12-15-vulva-touch-and-detail-design.md`

## Global Constraints
- Switch off ⇒ meshes identical (existing `flagOffMeshesMatchDefaultAndToggleBackRestoresThem` keeps passing; new
  fields default to 0 and are ignored when off).
- Shader parts ≤ 65535 bytes each. Commits end with the session trailer. Push to `claude` only.

## Review Focus
1. Pull + spread + press combined at extremes: no crossing through the midline, no NaN.
2. Pull while Blossom's own hand-spread pose is held: release returns to her pose, pull to 0.
3. Anchor near the clitoris or perineum: pull fades, hood/glans don't tear away.
4. Switch flipped mid-pull: values clamp back into the switch-off range.
5. Zoomed/rotated camera: drag direction maps through the projected frame as today.

### Task T1: Press together
**Files:** `InteractiveVulva3DCanvas.kt`, `VulvaGeometryBuilder.kt`, test `BlossomExperimentalVulvaTest.kt`.
- `vulvaElasticStep(current, delta, maxLimit, resistance, minLimit = 0f)`; canvas passes
  `VULVA_PRESS_MIN = -0.25f` when the switch is on (outer and inner); switching off clamps values ≥ 0.
- Geometry with negative spread: outer labia bulge (crest height rises with press), arch width floored so the
  two sides never cross.
- Tests: step clamps at −0.25 with min, at 0 without; at spread −0.25 (switch on) the outer labia are taller
  than at rest and no arch vertex crosses x = 0 on the wrong side.

### Task T2: Local pull
**Files:** `VulvaGeometryBuilder.kt` (state fields `leftPullX/Y`, `rightPullX/Y`, `leftPullAnchorY`,
`rightPullAnchorY`; `labiaPullWeight(side, x, y, s)`), `InteractiveVulva3DCanvas.kt` (animatables, drag mapping,
spring back, both state-building sites), test.
- Tests: with a down pull anchored at mid-labium, arch vertices near the anchor move down more than those near
  the apex and fourchette; the patch's majora crest near the anchor moves down; zero pull ⇒ identical meshes.

### Task T3: Inner labia detail — test: free-edge height varies more along the edge with the switch on
(ruffle), and differs between the two sides.
### Task T4: Vestibule detail — test: introitus rim height varies irregularly (not one 6-lobe sine), and a hollow
exists between the introitus and the fourchette.

### Final
Whole-branch self-review; matched before/after renders sent to the owner.
<!-- AI Studio sync refresh 2026-12-22 -->
