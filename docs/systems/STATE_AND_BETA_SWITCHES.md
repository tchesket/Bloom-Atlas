# Bloom Atlas — Technical Systems: Session State, Defaults & Beta Switches

This guide documents how Bloom Atlas separates **persisted app preferences**, **scroll-safe viewport state**, **geometry build state**, and **independent feature switches**. Understanding this split prevents subtle regressions where Compose recomposition resets animations or unit tests accidentally mutate production defaults.

---

## 1. Three-Layer State Architecture

1. **App Preferences (`PreferencesRepository.kt` -> `AtlasViewModel.uiState`)**
   - Stored in Android DataStore (`bloom_atlas_prefs`).
   - Persists across app kills: article bookmarks, diversity study bookmarks, mastered myth IDs, `audienceMode`, `showExtraBetaOptions`, `talkToBlossomAlphaEnabled`, `talkToBlossomVoiceEnabled`, and `talkLlmProvider`.
   - OpenAI API keys are **never** stored in DataStore; `AndroidKeystoreOpenAiKeyStore` writes AES-GCM ciphertext into `context.noBackupFilesDir`.

2. **Session Viewport State (`BlossomViewportSessionState.kt`, held inside `AtlasViewModel`)**
   - `@Stable` holder hoisted *above* `AnatomyScreen`'s `LazyColumn`.
   - Survives scrolling the 3D viewport off-screen and switching bottom-bar / navigation-rail tabs.
   - Holds live snapshots of ~22 pose/morph channels (`leftOuterSpread`, `headTurn`, `eyeBlink`, etc.), ~20 Life/Life+ micro-behavior channels, arm pose machine (`leftArmPose`, `rightArmPose`, transitions), `eventGestureController`, 136 BPM peak episode timers/targets, `heartRateBpm`, `arousalWetness`, `clitoralEngorgement`, planted-heel flags, accessory toggles (`showButtPlug`, `showSpeculum`, `speculumLight`, `showBra`), camera preset/orbit values, and all Beta Lab switches & sliders.
   - Includes **effect re-entry guards** (`lastHandledResetTrigger`, `lastObservedHoldOpen`, `lastHandledPosturalSettleTrigger`, `lastHandledTalkActionToken`) so returning to the screen never replays old triggers.

3. **Immutable Per-Frame Render Input (`VulvaDeformationState` in `VulvaGeometryBuilder.kt`)**
   - Plain Kotlin `data class` constructed each sync frame inside `BlossomGlViewportSync` (`InteractiveVulva3DCanvas.kt`) and consumed by `VulvaAnatomySceneMesh.update(state)` and `VulvaGlRenderer`.
   - Acts as the boundary between Compose/UI state and pure-Kotlin geometry builders + GLES2 renderer.

---

## 2. Why `VulvaDeformationState()` Defaults Differ from `BlossomViewportSessionState()` Defaults

| Layer | Purpose | Flag Defaults | Why |
| :--- | :--- | :--- | :--- |
| **`VulvaDeformationState()`** | Pure geometry/test baseline | Beta/Realism/Astra flags mostly **`false`** (`VulvaRealism()`, `AstraOptions()`) | Keeps unit tests (v12..v112+) deterministic and lets tests enable one flag at a time for **bit-identical A/B proofs**. |
| **`BlossomViewportSessionState()`** | Live app UX defaults | Promoted realism flags **`true`**, `vulvaRealism = VulvaRealism.DEFAULT`, `astra = AstraOptions.ALL`, `headVariant = V84_REFINED` | Launches the app with Blossom's curated `v120.0` visual & anatomical quality while still letting Beta Lab / tests flip switches off. |

> **Important:** When `Settings -> Show Extra Beta Options` is OFF (`false`), users see a compact drawer (Heart Rate HUD toggle + Heads picker), but **all promoted defaults in `BlossomViewportSessionState` stay active under the hood**.

---

## 3. Beta Lab Tabs (`betaMenuTab` in `BlossomViewportSessionState.kt`)

| Tab Index | UI Name | Key Controls & Defaults |
| :---: | :--- | :--- |
| `0` | **Vulva** | **Vulva realism** (`VulvaRealism`, 19 switches — always visible in menu even before Extra Beta Options is expanded per spec), Legacy Options #1–#9 (continuities, pigment, asymmetry, detail, blends), **Inner tissue sheen** (`30%`), **Rounder vaginal opening** (`53%`), **Peak wetness intensity** (`40%`), **Mucosal pinkness** (`ON @ 69%`), **Vulva elastic resistance** (`ON @ 57%`, max `60%`), **Breast size boost** (`ON @ 45%`, max `50%`). |
| `1` | **Life** | 6 subtle idle behaviors (all ON by default): `betaLifeEyeMicrosaccades`, `betaLifeDoubleBlinking`, `betaLifeHeadRepositioning`, `betaLifeDeepBreathsSighs`, `betaLifeShoulderRelaxation`, `betaLifeFacialExpressions`. |
| `2` | **Life+** | Always-visible **Show heart rate (BPM)** (default **OFF**), 7 gaze/swallow/settle/breath/warmth toggles, visual realism toggles (`LayeredHair`, `EyesAndLashes`, `ContactShadows`, `DynamicCreases @ 65%`, `FacialMicro`, `SurfaceMicro`, `RelaxedHands`, `SoftRestingEyes`), leg/hip/glute/knee pipeline toggles (`v45`..`v66`), `betaEventGesturesEnabled` + **Gesture Preview** (`COVER_AND_RELEASE`, `COVER_AND_SETTLE`, `QUIET`), legacy face generation toggles (`v4`, `v5`, `Classic`, `v81`, `v82`, `v83`, `v84`), and 12 diagnostic heatmap/wireframe/deform-stage modes (OFF). |
| `3` (`BETA_TAB_HEADS`) | **Heads** | Single-choice `HeadVariantPicker` across 6 variants (see Section 6). |
| `4` (`BETA_TAB_ASTRA`) | **Astra** | 6 anatomical polish switches (`AstraBetaPanel`, all ON by default via `AstraOptions.ALL`). |

---

## 4. `VulvaRealism` — 19 Independent Vulva Switches (`VulvaRealism.kt`)

`VulvaRealism()` (all `false`) reproduces the pre-experimental shipped vulva bit-identically. The live app starts on **`VulvaRealism.DEFAULT`**, which enables **18 of 19** switches (`ALL.copy(smoothInnerLabia = false)`):

| # | Field | Default (`DEFAULT`) | Effect |
| :---: | :--- | :---: | :--- |
| 1 | `hoodedClitoris` | `true` | Smaller, rounder glans set deeper under a rounded hood cowl that stays bunched above when retracted. |
| 2 | `lifelikeTissue` | `true` | Darker pigmented inner-labia edges, satin outer faces, small urethral papilla with slit, fuller introital rim; drives shader `uVulvaExperimental`. |
| 3 | `spreadKeepsAnatomy` | `true` | Outer labia bunch/roll outward when spread instead of flattening; inner labia stand up with a deeper interlabial groove. |
| 4 | `followThrough` | `true` | Release overshoot/damping in `VulvaTissuePhysics` + arousal labia swelling & darkening. |
| 5 | `pressTogether` | `true` | Allows inward drag past closed (`vulvaPressMin`) so outer labia bulge together and inner labia tuck. |
| 6 | `pullUnderFinger` | `true` | 2D local finger pull on patch + arch with stiffer superior/inferior resistance (`VulvaTissuePhysics`). |
| 7 | `smoothInnerLabia` | **`false`** | Inner labia rise smoothly from vestibule without left-side cliff; intentionally left **OFF** by default for owner tuning. |
| 8 | `ruffledEdges` | `true` | Irregular crinkled inner-labia edges and small frenulum folds beneath the clitoris. |
| 9 | `openingDetail` | `true` | Uneven tissue tags around vaginal opening, inner folds, fourchette hollow. |
| 10 | `closedOpening` | `true` | Opening stays a closed slit (`~0.12x` spread coupling, potential space rather than dark hole) even when labia spread wide. |
| 11 | `fullerOuterLabia` | `true` | Plumper, rounder outer labia rolling into the groove beside inner labia, darker outer tone, no ripple bands. |
| 12 | `legsMoveLabia` | `true` | Elastic coupling (`legCoupledLabia`) where wide leg spread gently parts the labia (`+0.20` outer / `0.4x` inner share) and closed legs gently press them together. |
| 13 | `naturalHood` | `true` | Broader, rounder clitoral hood with a rolled free edge and a less glossy, darker glans sitting in deeper shadow (`uVulvaRealism2.w`). |
| 14 | `tissueTexture` | `true` | Textured satin tissue (`uVulvaRealism2.z`): fine grain, soft folds, scattered glints & mottling on vestibule/inner labia; pores & fine crinkle on outer labia/mons. |
| 15 | `analDetail` | `true` | Uneven radial folds and puckered anal center with gradual pigment ring (`uVulvaRealism2.x/.y`, suppressed while `showButtPlug` is ON). |
| 16 | `closerRest` | `true` | At rest (`0f`), labia sit slightly closer together (`LABIA_REST_CLOSE = 0.075f`) while full spread (`1f`) and press-together limits stay unchanged (`restClosedSpread`). |
| 17 | `vaginalCanal` | `true` | Collapsed, rugose folded vaginal canal (`vaginalCanalMesh`) ending at the vault & cervix, seamlessly cut into `blossomVulvaPatchMesh` (`uVaginalCanal`). Automatically forced visible when `showSpeculum` is ON. |
| 18 | `shallowVestibule` | `true` | Shallower vestibule (`SHALLOW_DEPTH = 0.62f`) whose floor rounds gently into the inner labia rather than a deep steep-walled trench. |
| 19 | `seamlessInnerLabia` | `true` | Inner labia rise smoothly out of the vestibule floor (`SEAMLESS_ROOT_U`) without a see-through band or seam line at their base. |

---

## 5. `AstraOptions` — 6 Anatomical Refinement Switches (`VulvaGeometryBuilder.kt`)

All 6 start **ON** via `AstraOptions.ALL` in `BlossomViewportSessionState`:
1. `hands` — `blendAstraPalm` softens finger-base and thumb-to-palm transitions (`BlossomUpperBodyBuilder.kt`).
2. `feet` — `AstraFootContours` lowers dorsal metatarsal overhang, sculpts knuckle rise into the ball, and blends dorsal foot/toe normals (`AstraFootContours.kt`).
3. `asymmetry` — Natural left/right differences in breast fullness, height, and areola shape (`BlossomSdfBodyBuilder.kt`).
4. `face` — `applyAstraFace` adds subtle cheek fullness and jawline softening on the Refined v84 head (`BlossomUpperBodyBuilder.kt`), and toggles `FRAGMENT_SHADER_PART_3C`/shader branch checks.
5. `softShoulders` — `AstraShoulders` runs a temporary 2-pass normal relaxation over the shoulder girdle right at vertex commit time without mutating rest caches (`AstraShoulders.kt`) + sets `uSoftShoulders`.
6. `chestBlend` — Smooths breast-to-chest/underarm transition (`BlossomUpperBodyBuilder` / `BlossomSdfBodyBuilder`) responsive to arm pose pressure.

---

## 6. `HeadVariant` — 6 Selectable Heads (`BlossomHeadVariant.kt`)

`HeadVariant` maps UI choices to boolean flags via `toFlags()` and reverses via `headVariantFor(...)`:

| Enum Entry | Label in Picker | Backing Flags | Engine Builder |
| :--- | :--- | :--- | :--- |
| `MAKEHUMAN` | MakeHuman (new) | `v84=true, v83=true, makeHuman=true` | `BlossomMakeHumanHead` + `assets/heads/makehuman/*` |
| `V84_REFINED` | Refined v84 (current) | `v84=true, v83=true` | `BlossomCraniofacialV84Builder` (+ `Features`, `Hair`, `BlossomFaceShapeField`, `BlossomNasalSurface`) |
| `V84_REFINED_BASELINE` | Refined v84 (baseline) | `v84=true, v83=true, v84RefinedBaseline=true` | Pre-refinement Refined v84 snapshot path |
| `V84_ORIGINAL` | Original v84 | `v84=true, v83=true, v84Original=true` | Frozen `BlossomCraniofacialV84Original*Builder` (`1d9e4d2` copy) |
| `V83` | v83 | `v84=false, v83=true` | `BlossomPortraitHeadV5Builder` / `BlossomUpperBodyBuilder` |
| `LEGACY` | Legacy | All head flags `false` | Pre-v83 classic `BlossomUpperBodyBuilder` head (matches `"All off"`) |

---

## 7. Slider Memory & `"All off"` Behavior

- **Toggle-gated sliders** (`betaV3ContinuityStrength`, `betaV3PigmentStrength`, `betaVulvaElasticity`, `betaBreastSizeBoost`, `betaV3MucosalPinkness`, `betaRealismDynamicCreasesStrength`, etc.) retain their last configured float value when their boolean toggle is switched OFF or when `disableAllBetaToggles()` runs. Re-enabling the toggle restores the user's exact slider value.
- **Standalone sliders** (`betaV3InnerTissueSheenStrength`, `betaV3IntroitusRoundness`, `betaV3PeakWetnessIntensity`) are reset to `0f` by `disableAllBetaToggles()`.
- **UI reset safety:** `"All off"` sets `astra = AstraOptions()`, `vulvaRealism = VulvaRealism()`, and all Beta toggles to `false` (turning the head into `LEGACY`), verified by `BlossomExperimentalVulvaTest` and `BlossomAstraTest`.
<!-- AI Studio sync refresh 2026-12-22 -->
