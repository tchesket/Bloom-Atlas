# Beta Heads Picker Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a single-choice "Heads" picker under the Beta toggle with three
working heads (Refined v84, Original v84, v83) and MakeHuman shown as "coming
soon" (stage 1). Stages 2–3 are outlined only.

**Architecture:** A `HeadVariant` enum in session state maps onto the existing
head flags (`betaV84CraniofacialSdf`, `betaV83AnatomicalFaceSculpt`) plus one
new flag, `betaV84Original`, carried in `VulvaDeformationState`. Original v84
works like this:
- The three v84 builder files are restored from commit `1d9e4d2` as renamed
  copies.
- The smaller head-related in-place changes made since then (lash lengths, lid
  clearance, renderer shading) are gated by the new flag.
- The refined path stays bit-identical to today.

**Tech Stack:** Kotlin, Jetpack Compose, GLES2 (`VulvaGlRenderer`), JUnit4 unit
tests in `app/src/test/java/com/example/`.

**Spec:** `docs/superpowers/specs/2026-12-11-beta-heads-picker-design.md`

## Global Constraints

- Default head is **Refined v84** (`V84_REFINED`). The refined path renders
  exactly as at commit 43f902a.
- "Original v84" means the head as of commit **1d9e4d2**, including its hair and
  head shading from then.
- The rejected warp round (`wip-face-warp-rejected`) is not a picker option.
- No head option may read younger than a young adult.
- There is no local Android SDK. Unit tests and the build run in CI
  (`gradle :app:testDebugUnitTest :app:assembleDebug`) on every push to
  `claude`. Push, then check the run with
  `gh api repos/tchesket/bloom-atlas/actions/runs?branch=claude&per_page=1`.
- Develop on `claude`. Commit messages end with the session's Co-Authored-By and
  Claude-Session lines. No PR.
- Non-head changes since 1d9e4d2 (bra, audio, voice clips) are untouched.

## Review Focus

1. **Portrait-face override.** The v5 portrait face overrides v84
   (`useV84Head = v84 && !betaV5PortraitFace`). With Original selected, it must
   fall back exactly as Refined does. Test is in Task 4.
2. **"Reset all betas"** (session state, around line 669) must leave the picker
   on a valid selection. Test is in Task 2.
3. **Repeated switching** Refined → Original → Refined must restore identical
   refined geometry, with no stale hair or features from the other variant.
   Test is in Task 4.
4. **Switching with the mouth open** (`mouthOpen = 0.5`) must give finite
   geometry with no NaNs. Test is in Task 4.
5. **An unavailable MakeHuman choice**, if it is ever set, behaves as Refined
   v84. Test is in Task 1.

---

### Task 1: `HeadVariant` enum and flag mapping

**Files:**
- Create: `app/src/main/java/com/example/ui/components/BlossomHeadVariant.kt`
- Test: `app/src/test/java/com/example/BlossomHeadVariantTest.kt`

**Interfaces:**
- Produces:
  - `enum class HeadVariant(val label: String, val subtitle: String, val available: Boolean)`
    with the entries `MAKEHUMAN`, `V84_REFINED`, `V84_ORIGINAL`, `V83`, in that
    order.
  - `data class HeadFlags(val v84: Boolean, val v83: Boolean, val v84Original: Boolean)`
  - `fun HeadVariant.toFlags(): HeadFlags`

- [ ] **Step 1: Write the failing test.**

  ```kotlin
  @Test fun refinedMapsToV84Only() = assertEquals(HeadFlags(true, false, false), HeadVariant.V84_REFINED.toFlags())
  @Test fun originalMapsToV84PlusOriginal() = assertEquals(HeadFlags(true, false, true), HeadVariant.V84_ORIGINAL.toFlags())
  @Test fun v83MapsToV83Only() = assertEquals(HeadFlags(false, true, false), HeadVariant.V83.toFlags())
  @Test fun unavailableMakeHumanFallsBackToRefined() {
      assertFalse(HeadVariant.MAKEHUMAN.available)
      assertEquals(HeadVariant.V84_REFINED.toFlags(), HeadVariant.MAKEHUMAN.toFlags())
  }
  ```

- [ ] **Step 2: Run the test to verify it fails.** Push and confirm that CI
  `testDebugUnitTest` fails on the unresolved `HeadVariant`. Alternatively,
  batch this with Step 4 if CI round-trips are slow.

- [ ] **Step 3: Implement the enum.** Use these labels and subtitles:
  - `MAKEHUMAN`: "MakeHuman (new)" / "Realistic textured head — coming soon".
    `available = false`.
  - `V84_REFINED`: "Refined v84 (current)" / "Today's default head".
  - `V84_ORIGINAL`: "Original v84" / "v84 as it was before the recent face
    work".
  - `V83`: "v83" / "Anatomical portrait face sculpt".

  `toFlags()` maps any variant whose `available` is false to the
  `V84_REFINED` flags.

- [ ] **Step 4: Run the test to verify it passes** (CI green for
  `BlossomHeadVariantTest`).

- [ ] **Step 5: Commit.** Message: `Add HeadVariant enum and flag mapping`.

### Task 2: Session state and deformation state wiring

**Files:**
- Modify:
  - `app/src/main/java/com/example/ui/components/BlossomViewportSessionState.kt`
    (beta flags near lines 555–565; reset near 669)
  - `app/src/main/java/com/example/ui/components/VulvaGeometryBuilder.kt`
    (`VulvaDeformationState`, near line 203)
  - `app/src/main/java/com/example/ui/components/InteractiveVulva3DCanvas.kt`,
    where `VulvaDeformationState(...)` is constructed from session flags
    (grep for `betaV84CraniofacialSdf =`)
- Test: `app/src/test/java/com/example/BlossomHeadVariantTest.kt` (extend it)

**Interfaces:**
- Consumes: `HeadVariant`, `toFlags()` from Task 1.
- Produces:
  - in `BlossomViewportSessionState`: `internal val headVariantState = mutableStateOf(HeadVariant.V84_REFINED)`,
    `var headVariant: HeadVariant`, `var betaV84Original: Boolean` (backed by
    `betaV84OriginalState`), and `fun selectHeadVariant(v: HeadVariant)`. This
    sets `headVariant` and writes all three flags from `v.toFlags()`.
  - in `VulvaDeformationState`: `val betaV84Original: Boolean = false`.

- [ ] **Step 1: Write the failing tests.**

  ```kotlin
  @Test fun selectingOriginalSetsFlags() {
      val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL)
      assertTrue(s.betaV84CraniofacialSdf); assertTrue(s.betaV84Original); assertFalse(s.betaV83AnatomicalFaceSculpt)
  }
  @Test fun selectingV83ClearsV84() {
      val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V84_ORIGINAL); s.selectHeadVariant(HeadVariant.V83)
      assertFalse(s.betaV84CraniofacialSdf); assertFalse(s.betaV84Original); assertTrue(s.betaV83AnatomicalFaceSculpt)
  }
  @Test fun defaultIsRefined() = assertEquals(HeadVariant.V84_REFINED, BlossomViewportSessionState().headVariant)
  @Test fun resetAllBetasLeavesValidHead() {
      val s = BlossomViewportSessionState(); s.selectHeadVariant(HeadVariant.V83); s.<existing reset fn>()
      assertEquals(HeadVariant.V84_REFINED, s.headVariant); assertFalse(s.betaV84Original)
  }
  ```

  Use the real name of the function that contains the reset block at line
  ~669, and the real constructor signature of `BlossomViewportSessionState`.

- [ ] **Step 2: Run the tests to verify they fail** (CI: unresolved
  `selectHeadVariant`).

- [ ] **Step 3: Implement the wiring.**
  - Add the state and `selectHeadVariant` as described above.
  - Change the reset block so it ends with
    `selectHeadVariant(HeadVariant.V84_REFINED)`. It must still clear every
    other flag it clears today. This is a decided behaviour change: reset now
    returns to the default head instead of the legacy no-v84 head.
  - Add `betaV84Original` to `VulvaDeformationState`.
  - Pass `betaV84Original = sessionState.betaV84Original` wherever the canvas
    builds the deform state.

- [ ] **Step 4: Run the tests to verify they pass** (CI green).

- [ ] **Step 5: Commit.** Message: `Wire head variant into session and deformation state`.

### Task 3: Heads picker UI

**Files:**
- Create: `app/src/main/java/com/example/ui/components/BlossomHeadVariantPicker.kt`
- Modify: `app/src/main/java/com/example/ui/components/InteractiveVulva3DCanvas.kt`.
  Replace the two `VulvaBetaToggleRow`s, tags
  `beta_v84_craniofacial_sdf_switch` (or that row's actual tag) and
  `beta_v83_anatomical_face_sculpt_switch`, near line 4780–4810.

**Interfaces:**
- Consumes: `HeadVariant`, and `selectHeadVariant` from Task 2.
- Produces:
  `@Composable fun HeadVariantPicker(selected: HeadVariant, onSelect: (HeadVariant) -> Unit, modifier: Modifier = Modifier)`

- [ ] **Step 1: Implement `HeadVariantPicker`.**
  - Use a "Heads" header row, then one `RadioButton` row per
    `HeadVariant.entries`, showing `label` and `subtitle`.
  - Rows with `available == false` are disabled and get a "coming soon" suffix.
  - Each row has the test tag `beta_head_variant_${variant.name.lowercase()}`.
  - Match the existing compact Beta row styling (`VulvaBetaToggleRow` padding
    and typography).
- [ ] **Step 2: Wire the picker into the panel.** Put it in place of the two
  rows. `onSelect` calls `sessionState.selectHeadVariant(it)` and fires the same
  `hapticsEngine.triggerTap(SensitivityTier.MODERATE)` as the old rows. The
  canvas reads `selected` from `sessionState.headVariantState`.
- [ ] **Step 3: Check that the active-beta counts still compile and behave.**
  The counts near line 4379 still read the v83 and v84 flags, so they need no
  change. Push and confirm CI `assembleDebug` is green.
- [ ] **Step 4: Commit.** Message: `Add Beta Heads picker`.

### Task 4: Original v84 builders restored side by side

**Files:**
- Create, each from `git show 1d9e4d2:<same path>` with the top-level object
  renamed:
  - `app/src/main/java/com/example/ui/components/BlossomCraniofacialV84OriginalBuilder.kt`
  - `app/src/main/java/com/example/ui/components/BlossomCraniofacialV84OriginalFeaturesBuilder.kt`
  - `app/src/main/java/com/example/ui/components/BlossomCraniofacialV84OriginalHairBuilder.kt`
- Modify: `app/src/main/java/com/example/ui/components/VulvaGeometryBuilder.kt`.
  This is the v84 head build and change detection near lines 1099–1226, plus
  the features and hair build call sites (grep for
  `BlossomCraniofacialV84Builder.`, `V84FeaturesBuilder.` and
  `V84HairBuilder.`).
- Test: `app/src/test/java/com/example/BlossomHeadV84OriginalTest.kt`

**Interfaces:**
- Consumes: `VulvaDeformationState.betaV84Original` from Task 2.
- Produces: objects `BlossomCraniofacialV84OriginalBuilder`,
  `BlossomCraniofacialV84OriginalFeaturesBuilder` and
  `BlossomCraniofacialV84OriginalHairBuilder`. Their public API is identical to
  the refined objects' API as it was at 1d9e4d2.

- [ ] **Step 1: Write the failing tests.** Drive `VulvaGeometryBuilder` the
  same way `BlossomBlinkControllerTest` builds a scene. Compare the head mesh
  vertex arrays.

  ```kotlin
  @Test fun originalHeadDiffersFromRefined()           // positions differ (max |Δ| > 1e-4)
  @Test fun switchingBackRestoresRefinedExactly()       // Refined→Original→Refined→Original→Refined: each Refined build == first Refined build (exact float equality), hair mesh too
  @Test fun portraitFaceOverridesOriginalLikeRefined()  // betaV5PortraitFace=true: head positions equal for betaV84Original true/false
  @Test fun originalWithMouthOpenIsFinite()             // mouthOpen=0.5, betaV84Original=true: no NaN/Inf in head, features, hair meshes
  ```

- [ ] **Step 2: Run the tests to verify they fail** (CI: the original head
  equals the refined head).

- [ ] **Step 3: Restore the three files.**
  - Rename each top-level `object`.
  - Rename any non-private top-level declarations that would clash with the
    refined files (add an `Original` suffix).
  - Change internal cross-references between the three restored files so they
    point at each other, not at the refined objects.
  - They must not reference `BlossomFaceShapeField`, which did not exist at
    1d9e4d2.
- [ ] **Step 4: Branch in `VulvaGeometryBuilder`.**
  - Choose the Original or Refined object for head, features and hair from
    `state.betaV84Original`.
  - Add `lastBetaV84Original` to the head, features and hair change detection,
    so a switch triggers a rebuild.
  - Constants both versions share, such as `NECK_STITCH_Y`, stay read from the
    refined builder, unless the 1d9e4d2 value differed. In that case use the
    original object's copy.
- [ ] **Step 5: Run the tests to verify they pass** (CI green).
- [ ] **Step 6: Commit.** Message: `Restore original v84 head builders behind HeadVariant`.

### Task 5: Original v84 in-place differences (lashes, lids, shading)

**Files:**
- Modify:
  - `app/src/main/java/com/example/ui/components/BlossomUpperBodyBuilder.kt`
    (lash lengths, lash curl and lower-lid clearance hunks from
    `git diff 1d9e4d2 43f902a`)
  - `app/src/main/java/com/example/ui/components/VulvaGlRenderer.kt` (the
    head, face, eye and hair shading hunks of the same diff)
  - `InteractiveVulva3DCanvas.kt` and `BlossomViewportSessionState.kt`: only
    their head-related hunks, if any affect rendering. The bra hunks are left
    alone.
- Test: `app/src/test/java/com/example/BlossomHeadV84OriginalTest.kt` (extend
  it)

**Interfaces:**
- Consumes: `betaV84Original`.
- Produces:
  - `internal fun v84UpperLashLength(edgeEnv: Float, outerFlare: Float, original: Boolean): Float`
    and
    `internal fun v84LowerLashLength(edgeEnv: Float, uRise: Float, original: Boolean): Float`
    in `BlossomUpperBodyBuilder`. Here `uRise` is the existing
    `smoothStep(-0.15f, 0.50f, clampedU)` value.
  - The renderer uniform `uHeadOriginal` (float 0 or 1).

- [ ] **Step 1: Write the failing tests.** The values come from the 1d9e4d2 and
  43f902a constants.

  ```kotlin
  @Test fun upperLashLengths() {
      assertEquals(0.0320f, v84UpperLashLength(1f, 1f, original = true), 1e-6f)   // 0.0095 + 0.0225
      assertEquals(0.0620f, v84UpperLashLength(1f, 1f, original = false), 1e-6f)  // 0.0180 + 0.0440
  }
  @Test fun lowerLashLengths() {
      assertEquals(0.0050f, v84LowerLashLength(1f, 1f, original = true), 1e-6f)   // 0.0018 + 0.0032
      assertEquals(0.0150f, v84LowerLashLength(1f, 1f, original = false), 1e-6f)  // 0.0040 + 0.0110
  }
  ```

- [ ] **Step 2: Run the tests to verify they fail** (CI: unresolved
  functions).
- [ ] **Step 3: Extract and gate the lash code in `BlossomUpperBodyBuilder`.**
  - Extract the two functions and gate the lash curl (`projZ`/`curlY`, v84
    branch) on `original`.
  - The lower-lid clearance block, `if (useV84Face) { … clearR … }`, runs only
    when `!original`. The `uOval` change follows the same rule.
  - Thread `original` in from `VulvaDeformationState.betaV84Original`.
- [ ] **Step 4: Gate the renderer shading on `uHeadOriginal`.**
  - For each head-related shader hunk in the 1d9e4d2..43f902a diff, keep the
    current code as the `uHeadOriginal == 0` branch and the 1d9e4d2 code as the
    other branch (use `mix(new, old, uHeadOriginal)` for constants, `if` for
    structural changes).
  - Set the uniform from `currentDeform.betaV84Original` wherever the head
    program's uniforms are set.
  - Kotlin-side renderer hunks get the same treatment, gated with a plain `if`.
- [ ] **Step 5: Run the tests to verify they pass, and check the build.** CI
  must be green, and the refined-path tests from Task 4 must still pass
  unchanged.
- [ ] **Step 6: Commit.** Message: `Gate v84 lash, lid and shading changes for Original head`.

### Task 6: Device check and hand-off

- [ ] **Step 1:** Push and confirm the CI run is green. The
  `Bloom-Atlas-claude-APK` artifact is produced.
- [ ] **Step 2:** The owner installs the APK and checks each head from front,
  3/4 and profile, plus blink and mouth open:
  - Refined, which should look as before.
  - Original, which should match the app at 1d9e4d2.
  - v83.
  - MakeHuman, which should be disabled.
- [ ] **Step 3:** Record any discrepancies the owner reports as follow-up tasks
  before starting stage 2.

---

## Stage 2 outline (plan in detail when reached)

- **Offline pipeline:** port the spike scripts (MakeHuman sliders, design d4
  weights, Catmull-Clark subdivision, detail-transfer skin texture, eye texture,
  lash cards) into `tools/makehuman/`. Output goes to
  `app/src/main/assets/heads/makehuman/`, together with the CC0 attribution.
- **Renderer:** a textured-head program (UV attribute, `sampler2D`, alpha-test
  lashes) that shares the existing lighting.
- **Placement:** a world-space fit from eye height and the neck ring, and a
  neck join at `NECK_STITCH_Y` with normal and tone blending.
- **Hair:** temporarily refit the Refined v84 hair. A full rework is expected
  and will be designed separately.
- **Enable:** flip `HeadVariant.MAKEHUMAN.available` to true.

## Stage 3 outline

- **Blink:** procedural lid rotation driven by `BlinkController`. Lashes follow
  the lids.
- **Gaze:** eye-mesh rotation from the existing gaze signal.
- **Mouth open:** MakeHuman teeth and tongue helpers. Until then, mouth-open is
  disabled while MakeHuman is selected.
<!-- AI Studio sync refresh 2026-12-22 -->
