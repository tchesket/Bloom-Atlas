# Vulva Realism Switches Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the single experimental vulva switch with ten switches in the always-visible Beta Lab, make the pull resist like real tissue without folding the skin, and keep the vaginal opening closed when spread.

**Architecture:** A `VulvaRealism` value (ten Booleans) replaces `betaVulvaExperimental` on `VulvaDeformationState` and the session; every experimental branch reads the switch of the pass that added it. Pull physics stay in `VulvaTissuePhysics.kt` as pure, tested functions; the closed opening is one frame parameter (`introGape`) in the geometry builder.

**Tech Stack:** Kotlin, Jetpack Compose, GLES2; JUnit tests run through the scratch harness (`gradle test`).

**Spec:** `docs/superpowers/specs/2026-12-15-vulva-realism-switches-design.md`

## Global Constraints

- Every switch off by default; all off = shipped meshes and behaviour, unchanged.
- Each shader part stays ≤ 65535 bytes; no shader body changes are planned.
- Experimental code commits to `claude` only; no merge to main; commit trailer lines as in the session rules.
- Pull reach before elasticity scaling: outward 0.05, inward 0.015, up/down 0.017 model units; finger gain sideways 0.5, up/down 0.35.
- Closed opening: opening terms follow 0.12 × the spread-driven opening.

## Review Focus

1. Follow-through on with Press off: the release overshoot must not dip below closed. (Task 1: `releaseNeverDipsBelowClosedWithoutPress`.)
2. Spread keeps anatomy on with Hooded clitoris off: the hood and glans must be the shipped ones. (Task 1: `spreadAnatomyAloneLeavesTheHoodAlone`.)
3. All switches on (except the new closed opening) must equal the old single switch: nothing dropped in the split. (Task 1: `allSwitchesMatchTheOldExperimentalVulva`, characterised before the split.)
4. Elasticity off (All off turns it off): the loosest pull must still never fold the skin. (Task 2: the no-fold test runs at resistance 0.)
5. A pull anchored at the very top or bottom of the labia: no fold, no hood shear. (Task 2: anchors 0.22 and −0.44 in the no-fold test.)

---

### Task 1: Ten realism switches

**Files:**
- Create: `app/src/main/java/com/example/ui/components/VulvaRealism.kt`
- Modify: `VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`, `BlossomViewportSessionState.kt`, `VulvaTissuePhysics.kt` (all in `app/src/main/java/com/example/ui/components/`)
- Test: `app/src/test/java/com/example/BlossomExperimentalVulvaTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  internal data class VulvaRealism(
      val hoodedClitoris: Boolean = false, val lifelikeTissue: Boolean = false,
      val spreadKeepsAnatomy: Boolean = false, val followThrough: Boolean = false,
      val pressTogether: Boolean = false, val pullUnderFinger: Boolean = false,
      val smoothInnerLabia: Boolean = false, val ruffledEdges: Boolean = false,
      val openingDetail: Boolean = false, val closedOpening: Boolean = false,
  ) { val enabledCount: Int; companion object { val ALL: VulvaRealism } }
  ```
  `VulvaDeformationState.vulvaRealism: VulvaRealism` (replaces `betaVulvaExperimental`);
  `BlossomViewportSessionState.vulvaRealism` backed by `vulvaRealismState`;
  `vulvaReleaseFloor(pressTogether: Boolean): Float?` in `VulvaTissuePhysics.kt` (null = no floor, else 0f).

- [ ] **Step 1:** Before touching the switch, add `allSwitchesMatchTheOldExperimentalVulva`: for rest, spread (0.35 all four), pressed (−0.08 outer), pulled (left −0.04, 0.0, anchor 0.05) and engorged (0.5) states with the old switch on, sum arch + patch mesh positions; record the five sums from a run, then assert them (relative 1e-5) against `VulvaRealism.ALL.copy(closedOpening = false)` after the split.
- [ ] **Step 2:** Write `realismSwitchesAreOffByDefaultAndAllOffClearsThem`, `eachRealismSwitchAloneChangesTheVulva` (each switch alone, in a state that shows it, differs from all-off; all-off equals default), `spreadAnatomyAloneLeavesTheHoodAlone` (hood rows arcS in ±0.15 equal to off at retraction 0 and 1), `releaseNeverDipsBelowClosedWithoutPress` (`vulvaReleaseFloor(false) == 0f`, `vulvaReleaseFloor(true) == null`). Run: they fail to compile (no `VulvaRealism`).
- [ ] **Step 3:** Implement. Attribution by the pass that added each branch: E1 08447c5 → hoodedClitoris (plus E3's hood apex travel and hood fill); E2 04aa6e3 → lifelikeTissue; E3 3dcefa1 → spreadKeepsAnatomy; E4 3461a19 → followThrough; b5df465 → pressTogether / pullUnderFinger; e06da98 → smoothInnerLabia; b69cfd2 → ruffledEdges; 1fd7862 → openingDetail. Mixed lines split by term. UI: `VulvaRealismSection` composable shown at the top of the always-visible Toggles list and of the Vulva tab; the old row goes. Turning Press off snaps negative spreads to 0; turning Pull off zeroes pulls; All off resets to `VulvaRealism()`. Migrate the old tests to their own switch.
- [ ] **Step 4:** Run the experimental test class, then the full suite. Expected: all pass, five sums match.
- [ ] **Step 5:** Commit "Vulva realism: one Beta Lab switch per change".

### Task 2: Pull resistance without folding

**Files:** Modify `VulvaTissuePhysics.kt`, `VulvaGeometryBuilder.kt` (reach bound in `labiaPullSource`), `InteractiveVulva3DCanvas.kt` (drag mapping); Test: same test class.

**Interfaces:**
- Produces: `vulvaPullStep(curX: Float, curY: Float, dx: Float, dy: Float, resistance: Float, outwardSign: Float): FloatArray`;
  `vulvaPullReach(resistance: Float): FloatArray` (outward, inward, vertical);
  `vulvaPullDragDelta(dxNorm: Float, dyNorm: Float, pullScale: Float): FloatArray`; constants `VULVA_PULL_OUT_MAX = 0.05f`, `VULVA_PULL_IN_MAX = 0.015f`, `VULVA_PULL_VERT_MAX = 0.017f`, `VULVA_PULL_SIDE_GAIN = 0.5f`, `VULVA_PULL_VERT_GAIN = 0.35f`. `VULVA_LABIA_PULL_MAX` goes.

- [ ] **Step 1:** Write `noAllowedPullFoldsTheSkinOverItself` against the current step: drive 24 directions to the limit, anchors −0.44, −0.15, 0.10, 0.22, both sides; min Jacobian determinant of `labiaPullForwardForTest` over x0 ∈ [−0.5, −0.002], y0 ∈ [−0.56, 0.34] must be ≥ 0.35. Run: FAIL (an upward pull folds the attached band).
- [ ] **Step 2:** Write `upAndDownPullReachesAboutAThirdOfSidewaysAndDragsStiffer` (vertical reach ≤ 0.4 × outward; first vertical drag step ≤ 0.75 × sideways) and `pullStiffensSteadilyAndFollowsElasticity` (equal steps shrink from the first; at 40% reach the step is ≤ 0.75 × the first; resistance 0.57 reaches less than 0). Switch the no-fold test to the new signature at resistance 0. Run: fail to compile.
- [ ] **Step 3:** Implement. Reach scale `(1.2 − 0.4·normR).coerceIn(0.6, 1.2)`, normR = resistance / `VULVA_ELASTIC_CURVE_REF` in [0, 1.5]; work in normalised ellipse coordinates (outward or inward x reach by side, vertical reach); outward moves scale by `(1 − r)^(1 + 0.8·normR)`; never past r = 1.
- [ ] **Step 4:** Run the class and the full suite. Expected: pass.
- [ ] **Step 5:** Commit "Vulva realism: pull resists like tissue and never folds the skin".

### Task 3: Closed vaginal opening

**Files:** Modify `VulvaGeometryBuilder.kt`; Test: same class.

**Interfaces:** Consumes `VulvaRealism.closedOpening`. Produces frame param `introGape` and `CLOSED_OPENING_GAPE = 0.12f`.

- [ ] **Step 1:** Write `aClosedOpeningBarelyOpensWhenSpread` (half-depth width across the opening at y −0.21 grows ≤ 1.40× and depth ≤ 1.25× from rest to full spread with the switch; ≥ 2× width without it) and `aClosedOpeningStillLetsTheLabiaPart` (inner-labia crest x at mid-length within 1e-4 with the switch on and off, full spread). Run: first FAILS.
- [ ] **Step 2:** Implement: `introGape` drives the opening's radii, depth, rim height factor, inner folds and the opening's own darkening; vestibule-wide terms keep `cavityOpen`.
- [ ] **Step 3:** Run the class and the full suite. Expected: pass.
- [ ] **Step 4:** Commit "Vulva realism: the vaginal opening stays a closed space when spread".

### Task 4: Renders and ship

- [ ] Harness: `EXPV=1` = all switches; render the user's up-and-left pull and a full spread, before and after; drop anything that looks worse.
- [ ] Push `claude`; confirm the APK build passes; self-review against Review Focus; ledger; summary with rulings.
<!-- AI Studio sync refresh 2026-12-22 -->
