# Leg Controls Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Leg sliders in the Movements menu for On Back and All Fours, with the rest of the free pose behind a Settings alpha switch.

**Architecture:** `LegControls.kt` holds the rules as pure functions (which leg a slider moves, how the on-back sliders share the leg settings, what is left when the alpha goes off). `LegControlsPanel.kt` holds the Compose panel. `InteractiveVulva3DCanvas.kt` only connects them to its state.

**Tech Stack:** Kotlin, Jetpack Compose, DataStore; JUnit through `gradle :app:testDebugUnitTest`.

**Spec:** `docs/superpowers/specs/2026-12-26-leg-controls-design.md`

## Global Constraints

- The alpha is off by default. No change to her pelvis, hip or thigh shape code.
- Slider limits are the existing ones: hips 12-90, outward 2-45, knees 0-90 degrees; on back spread -0.88..1.
- Labels are 11 sp or larger; each slider has a test tag and a spoken description.

## Review Focus

1. A slider labelled Left must move the leg on the left of the screen in both positions. (Task 1)
2. Knees out and a straight leg asked for together: she must stay on the bed with whole legs, no jump. (Task 1)
3. The alpha switched off while she stands or has a bent back: back to plain all fours. (Task 1)
4. "All off" in the Beta Lab turns the pelvis joint off; the all-fours sliders must still work after it. (Task 1)
5. Going to On Back or All Fours from an alpha position must not keep that position's ground. (Task 3)

### Task 1: The rules

**Files:** Create `app/src/main/java/com/example/ui/components/LegControls.kt`; modify `VulvaRealism.kt`; test `app/src/test/java/com/example/BlossomLegControlsTest.kt`, `BlossomExperimentalVulvaTest.kt`.

**Produces:**
```kotlin
internal object LegControls {
    val ALPHA_POSITIONS: List<FreePosition>              // KNEELING_UP, STANDING, SITTING, ON_SIDE
    fun side(left: Boolean, allFours: Boolean): Float    // -1 or +1 along x
    fun straightness(hipDeg: Float): Float               // 0 bent .. 1 straight
    fun hipDeg(straightness: Float): Float
    fun adjusting(r: VulvaRealism): VulvaRealism         // pelvis joint and free pose on
    fun legsOnly(p: FreeLegPose): FreeLegPose            // no alpha position, back or arms
}
internal data class OnBackLegs(val left: Float, val right: Float, val apart: Float, val kneesOut: Float) {
    fun withLeg(side: Float, straight: Float): OnBackLegs; fun withApart(v: Float): OnBackLegs; fun withKneesOut(v: Float): OnBackLegs
}
fun FreeLegPose.hipOf(side: Float): Float; fun FreeLegPose.withHip(side: Float, deg: Float): FreeLegPose
```
`VulvaRealism.DEFAULT.pelvisJoint == true`; `enabledCount` no longer counts `freePose`.

- [ ] Write the tests, see them fail, implement, run the whole suite, commit.

### Task 2: The Settings switch

**Files:** `PreferencesRepository.kt`, `AtlasViewModel.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `AnatomyScreen.kt`, `strings.xml`; test `BlossomLegControlsTest.kt`.

**Produces:** `UserPreferencesState.freeMovementAlphaEnabled = false`, `AtlasUiState.freeMovementAlphaEnabled = false`, `setFreeMovementAlphaEnabled(Boolean)`, `InteractiveVulva3DCanvas(freeMovementAlpha: Boolean = false)`; test tag `settings_toggle_free_movement_alpha`.

- [ ] Test the default and the stored round trip, see it fail, implement, run, commit.

### Task 3: The Movements menu

**Files:** Create `LegControlsPanel.kt`; modify `InteractiveVulva3DCanvas.kt`; test `BlossomLegControlsPanelTest.kt` (Compose on Robolectric).

- [ ] Test: which sliders show per position and with the alpha on and off; dragging one reports the right leg; Reset reports a reset. See it fail, implement, connect, remove the Beta Lab controls, build the app, run the whole suite, commit.
