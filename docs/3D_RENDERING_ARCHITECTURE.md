# 3D Rendering & Anatomy Architecture Guide (v120.0)

> **Work in progress.** The engine changes often, and the head, vulva realism, and Astra anatomical passes continue to evolve. Sections 1–7 provide the structural map; Section 8 covers the newer heads, Beta switches, shader splits, and interactions. For exhaustive shader/attribute specs and gotchas, also see [`docs/LLM_FAQ.md`](LLM_FAQ.md), [`docs/systems/SHADER_AND_MESH_CONTRACTS.md`](systems/SHADER_AND_MESH_CONTRACTS.md), and [`docs/systems/STATE_AND_BETA_SWITCHES.md`](systems/STATE_AND_BETA_SWITCHES.md).

This document is a plain-English map of **what draws what**, **which variables control which colors and shapes**, **how the performance caches stay bit-exact**, and **the subtle OpenGL gotchas** inside Bloom Atlas's procedural 3D engine.

If you want to tweak a curve, adjust a skin/mucosa tone, or debug a seam without reading thousands of lines of Kotlin and GLSL first, start here.

---

## 1. World Coordinate System

All meshes share a single right-handed world space (model matrix is identity):

| Axis | Direction | Reference Landmarks |
| :--- | :--- | :--- |
| **`+X` / `-X`** | Viewer's right / left | `x = 0` is the sagittal midline; `±0.64` is the vulva patch horizontal radius |
| **`+Y` / `-Y`** | Superior (head) / Inferior (feet) | Vulva center `y ≈ -0.06`, anus `y ≈ -0.78` (Beta v1) / `-0.86` (Legacy), breasts `y ≈ 3.45`, neck `y ≈ 5.15–5.75`, head `y ≈ 6.35` |
| **`+Z` / `-Z`** | Anterior (toward camera) / Posterior (toward exam cushion) | Anterior pelvic surface sits near `z ≈ 0.0–0.45`; exam cushion sits behind negative `Z` |

---

## 2. How the Scene Is Layered (Draw Order)

The full body is **not** one single mesh. Several procedural meshes overlap intentionally in depth, and knowing **which mesh owns which pixels** is essential:

| Draw Order | Mesh Field (`VulvaAnatomySceneMesh`) | Built / Updated In | Material Pass | What It Renders |
| :---: | :--- | :--- | :---: | :--- |
| 1 | `blossomDrapeMeshes` | `BlossomBodyBuilder.kt` | **Pass B** (`1.0`) | Matte charcoal-plum clinical exam cushion with pose-aware contact shadows & linen weave |
| 2 | `blossomBodyMesh` | `BlossomSdfBodyBuilder.kt` + `BlossomLegIkRig.kt` + `BlossomArmIkRig.kt` + `AstraShoulders.kt` + `AstraFootContours.kt` | **Pass A** (`0.0`) | Marching Cubes SDF torso, hips, buttocks, thighs, calves, feet & neck (with oval pelvic cutout `Seam D`), driven by length-preserving 2-bone leg IK (`1.10` femur-to-shin ratio, cushion-grounded heels, inner-thigh soft-tissue compression), glute elasticity, upper-arm IK, and Astra shoulder/foot refinements |
| 3 | `blossomVulvaPatchMesh` + `vaginalCanalMesh` | `BlossomSdfBodyBuilder.kt` + `VulvaGeometryBuilder.kt` + `VulvaRealism.kt` | **Pass A** (`0.0`) | High-res `92 × 116` parametric grid projected directly onto the SDF body surface across the oval `rx = 0.64, ry = 1.02` centered at `y = -0.06` (mons pubis, labia majora, vestibule floor, introitus, perineum, raphe, anus), seamlessly cut via `uVaginalCanal` into `vaginalCanalMesh` (collapsed rugose canal + cervix vault). |
| 4 | `glansMesh` | `VulvaGeometryBuilder.kt` (`updateClitoralGlans`) | **Pass A** (`0.0`) | 3D rounded clitoral glans tucked under the clitoral hood (deepened & contoured when `VulvaRealism.hoodedClitoris` / `naturalHood` is ON); swells smoothly with physiological `arousalWetness` / `clitoralEngorgement` and decays over ~30s |
| 5 | `labiaHoodArchMesh` | `VulvaGeometryBuilder.kt` (`updateContinuousLabiaHoodArch`) | **Pass A** (`0.0`) | **Separate sculpted 3D mesh** sitting over the inner vulva oval! Renders the continuous horseshoe clitoral hood, frenulum folds, and both inner labia (labia minora) folds + 2D local finger-pull warps (`VulvaTissuePhysics`) |
| 6 | `blossomBreastsMesh` | `BlossomSdfBodyBuilder.kt` | **Pass A** (`0.0`) | Elastic breasts + areola/nipple pigmentation (sized by `breastSize` + `betaBreastSizeBoost` + `AstraOptions.asymmetry` / `chestBlend`) |
| 7 | `blossomHeadMesh` + `blossomPalmsMesh` + `blossomHandsMesh` + `blossomToesMesh` | `BlossomUpperBodyBuilder.kt` + `BlossomArmIkRig.kt` + `BlossomLegIkRig.kt` + `BlossomNasalSurface.kt` | **Pass A** (`0.0`) | Sculpted head/face/lips/eyelids/mouth-open morph (peak + interactive chin drag)/3D anatomical ears + articulated palms (`AstraOptions.hands`), fingers (relaxed held hands when resting), and curling/scrunching toes (`AstraOptions.feet`) |
| 8 | `blossomNailsMesh` | `BlossomUpperBodyBuilder.kt` + `BlossomLegIkRig.kt` | **Pass E** (`4.0`) | Translucent pink keratin fingernails & toenails (drawn with `glPolygonOffset(-2, -2)`) |
| 9 | `blossomEyesMesh` | `BlossomUpperBodyBuilder.kt` | **Pass C** (`2.0`) | Sclera, slate-blue iris, pupil, refracted iris caustics, wet tear-line meniscus & corneal catchlight |
| 10 | `blossomEyelashesMesh` | `BlossomUpperBodyBuilder.kt` (`buildBlossomEyelashesMesh`) | **Pass G** (`6.0`) | Alpha-feathered, blink-, soft-resting-eyelid-, & head-turn-synchronized 3D upper & lower eyelash fans (`GL_BLEND`, `glDepthMask(false)`, toggled by `betaRealismEyesAndLashes`) |
| 11 | `blossomHairMesh` | `BlossomUpperBodyBuilder.kt` | **Pass D** (`3.0`) | Layered bob hairstyle with arched parted hairline, cohesive curved bob curtain, scalp part line, macro lock clump valleys & soft warm Kajiya-Kay sheen |
| 12 | `blossomHairWispsMesh` | `BlossomUpperBodyBuilder.kt` (`buildBlossomHairWispsMesh`) | **Pass F** (`5.0`) | 62 head-locked multi-tier volumetric lock cards & flyaway strands (`6,944` verts, jagged needle tips, soft warm Kajiya-Kay sheen, `GL_BLEND`, `glDepthMask(false)`, toggled by `betaRealismLayeredHair`) |
| 13 | `blossomSpeculumMeshes` | `BlossomSpeculumBuilder.kt` | **Pass K** (`10.0`) | Optional clear polycarbonate duckbill speculum + warm-white LED light module blended over opaque anatomy (`GL_BLEND`, `glDepthMask(false)`) |

> **Key insight:** If you look head-on at the vulva, the outer mons, labia majora, central vestibule floor, introitus, and perineum come from **`blossomVulvaPatchMesh`**, whereas the raised inner labia folds and clitoral hood arch come from **`labiaHoodArchMesh`**. Editing `evaluateVulvaDetail()` changes the patch; editing `updateContinuousLabiaHoodArch()` changes the inner labia & hood!

---

## 3. Vertex Buffer Layout

Every `DynamicGlMesh` uses an interleaved **10-float (40-byte)** stride (`DynamicGlMesh.FLOATS_PER_VERTEX = 10`):

| Offset | GLSL Attribute | Components | Meaning in Pass A (Skin & Mucosa) |
| :---: | :--- | :--- | :--- |
| `0..2` | `aPos` | `x, y, z` | World-space rest position (breathing offset is applied in the vertex shader to `vWorldPos`, while procedural textures sample undisplaced `vRestPos` so pores & pubic hair never swim) |
| `3..5` | `aNormal` | `nx, ny, nz` | Outward unit surface normal |
| `6` | `aMat.x` | `mucosa` (`0..1`) | `0` = outer skin, `1` = pink/vascular mucosal tissue (also used for facial lips & open-mouth interior) |
| `7` | `aMat.y` | `wetness` (`0..1`) | Controls broad specular exponent & crisp secondary wet mucosal highlight |
| `8` | `aMat.z` | `ao` (`0.06..1.0`) | Baked ambient occlusion (crevices, cleft, under-hood, under-chin, ears, open mouth, anus) |
| `9` | `aMat.w` | `pigment` (`0..1`) | Multi-purpose melanin/pigmentation mask: labial rim & majora warmth in pelvis, areola/nipple on chest (`y ≈ 2.65..5.4`), eyebrows/eyelashes on head (`y > 5.4`) |

**Auxiliary per-vertex attributes & transform uniforms:**
- `aArchAlpha` (`labiaHoodArchAlphaBuffer`, 1 float/vertex): Used exclusively by `labiaHoodArchMesh` to feather the outer ~20% skirt alpha from `1.0` (core) down to `0.0` (perimeter).
- `aBodyBindHole` (`blossomBodyBindHoleBuffer`, 4 floats/vertex): Static unposed bind-pose coordinates `(bindX / 0.64, (bindY + 0.06) / 1.02, bindZ, bindNz)` bound unconditionally for `blossomBodyMesh`. Serves three purposes: (1) keeps Seam D's pelvic oval discard strictly anchored to the unposed pelvis during strong inward thigh squeezes, (2) lets Pass A reconstruct `bindPos` so dynamic thigh/hip-flexion creases and kneecaps move 100% locked to the posed thighs (using the shared `BlossomLegIkRig` rest-knee landmark), and (3) depth-guards `pelvicSkinZone`, `pelvicRegionMask`, and `pelvicFinishMask` (`pelvicBindZGuard`) so forward squeezed inner thighs never pick up pelvic-only shading transitions.
- `uInvHeadMatrix` (`mat4`): Exact inverse of `BlossomUpperBodyBuilder.applyHeadTurn`'s rigid head rotation/pivot matrix, uploaded for head, hair, hair-wisps, eye, and eyelash meshes so `vRestPos = (uModel * (uInvHeadMatrix * vec4(aPos, 1.0))).xyz` locks freckles, eyebrows, lip micro-texture, hairline shadows, iris fibers, and hair strands rigidly to Blossom's moving head.

---

## 4. Fragment Shader Overview (`VulvaGlRenderer.kt`)

All rendering goes through one unified GLSL ES 2.0 shader program branched by `uMaterialType`:

- **Pass A (`uMaterialType < 0.5`) — Living Skin & Mucosa**
  - 3-point studio lighting (`Lkey`, `Lfill`, `Lrim`) with toggleable Exam Overhead vs. Raking Side Light (`uLightMode`).
  - **RGB Pre-Integrated Subsurface Scattering (SSS)**: red light wraps deeper across shadow terminators than green/blue (`sssWrapKey`, `sssWrapFill`), plus thin-tissue translucency (`thinTransmit`, `grazingTrans`) on high-mucosa folds.
  - **Multi-scale 3D procedural skin detail** (`skinDetailHeight` in `vRestPos`): pores, fine labial striae, close-up areola creping (`dryPigmentMask`), and close-up pelvic dermal relief (`pelvicSkinZone`).
  - **Colored Hemoglobin AO Bounce** (`coloredAo`): powers AO with `(0.76, 1.00, 1.18)` so crevices warm toward blood-red rather than turning muddy gray.
  - **Procedural eyebrows, eyelashes & pubic hair**: guarded by fast-path branch checks so non-hair fragments skip all 3D noise evaluations.
  - **Packed Realism & Physiology Uniforms**:
    - `uBetaRealismFlags1`: `x` = layered hair, `y` = upper hood–mons blend strength, `z` = 3D lashes & iris depth, `w` = cushion contact shadows.
    - `uBetaRealismFlags3`: `x` = dorsal hood–mons blend strength, `y` = head-locked organic lip texture, feathered brows & delicate freckles, `z` = live `hoodRetract` for upper hood landmark tracking, `w` = areola relief, sub-dermal vein hints, and Pass E longitudinal keratin nail ridges + lunula.
    - `uBetaV3SheenWetness`: `x` = inner tissue sheen (`betaV3InnerTissueSheenStrength`, default `0.30`), `y` = physiological arousal wetness (`arousalWetness`, `0..1`), `z` = peak wetness intensity (`betaV3PeakWetnessIntensity`, default `0.40`), `w` = continuous animation phase (`uBreathPhase`) driving subtle glistening liquid pooling & slow viscous vestibule trickle along the lower cleft/perineal fourchette.
    - `uIsGlansMesh`: explicitly excludes `glansMesh` from Option #9 upper hood–mons blending.
  - **Filmic Reinhard tone mapper**: `lit / (lit + 0.76)` with gentle saturation preservation.
- **Pass B (`uMaterialType > 0.5`)** — Matte clinical linen weave (`blossomDrapeMeshes`), plus pose-aware body/arm/leg contact shadows and weight-tension ripples (`uBetaRealismFlags1.w`).
- **Pass C (`uMaterialType > 1.5`)** — Anatomical eyes with head-locked radial iris fibers, limbal ring, corneal bulge specular (`blossomEyesMesh`), collarette ring, refracted opposite-side iris caustic, caruncle warmth, and wet tear-line meniscus (`uBetaRealismFlags1.z`).
- **Pass D (`uMaterialType > 2.5`)** — Anisotropic layered bob hair (`blossomHairMesh`) with head-locked strands, scalp part line, macro clump valleys, and restrained warm Kajiya-Kay sheen (`uBetaRealismFlags1.x`).
- **Pass E (`uMaterialType > 3.5`)** — Translucent rosy-pink keratin fingernails & toenails (`blossomNailsMesh`), enhanced with longitudinal keratin micro-ridges, brighter lunula, and crisp hydrated crown sheen (`uBetaRealismFlags3.w`).
- **Pass F (`uMaterialType > 4.5`)** — 62 head-locked alpha-feathered volumetric lock cards & flyaway ribbons with staggered jagged tips and soft warm Kajiya-Kay sheen (`blossomHairWispsMesh`, gated by `betaRealismLayeredHair`).
- **Pass G (`uMaterialType > 5.5`)** — Alpha-feathered 3D upper & lower eyelash fans synchronized with blinks, soft resting eyelids, and head turns (`blossomEyelashesMesh`, gated by `betaRealismEyesAndLashes`).

---

## 5. Beta Refinements, Session Persistence & Vulva Seam Architecture

- **Persistent Session State (`BlossomViewportSessionState.kt`)**: Hoisted in `AtlasViewModel` above `AnatomyScreen`'s `LazyColumn`, preserving Blossom's pose, camera, physiological heart rate, arousal wetness, breathing phase, and Beta Lab controls across scroll disposal and tab navigation.
- **Beta Lab Visibility**: All Beta Lab toggles and sliders (Vulva, Life, and Life+ tabs) run at their calibrated defaults (inner tissue sheen `30%`, introitus roundness `53%`, peak wetness intensity `40%`, vulva elastic resistance `57%`, breast size boost `45%`, all realism toggles ON) and are consolidated behind **Settings → Extra Beta Options**, leaving only the **Heart Rate HUD (BPM)** toggle surfaced in the Beta drawer when Extra Beta Options is OFF.
- **Beta v1 Core Refinements** (all ON by default; **Advanced rendering → Legacy vulva** turns all 12 OFF at once):
  1. **Shorter Perineum (-20%)** (`betaShortPerineum`): Moves anus & lower gluteal cleft `+0.08` Y toward the fourchette.
  2. **Soft Buttock & Fold** (`betaSoftButtockTable`): Rounds buttock-to-cushion contact with posterior pelvic-basin rounding and natural infragluteal under-fold fading smoothly to the outer thigh.
  3. **Seam A–G (Flush Rim, Wide Rim Fade, Soft Labia Interior Edge, Smooth Body Hole Cutoff `ovalR = 0.93`, 2-Pass Feathered Arch Skirt, Outward CCW Arch Winding & Shade, Inner Labia Tone & Sheen)**: Eliminates marching-cubes cutouts and patch seams across all viewing angles and leg poses.
  4. **Faint Perineal Raphe** (`betaPerinealRaphe`): Delicate midline cutaneous ridge between fourchette and anus.
  5. **Smooth Neck Seam** (`betaSmoothNeckSeam`): Doubled jaw-to-neck AO, normal, and tone transition feathering.
  6. **Strand-Detail Hair** (`betaSoftHair`): Per-strand normal perturbation, lock variation, dual anisotropic sheen, and tapered irregular tips.

---

## 6. Critical OpenGL Gotchas & Performance Invariants

1. **Inverted triangle winding turns a mesh dark/gray in `Pass A`!**
   - The fragment shader flips back-facing normals (`if (!gl_FrontFacing) N = -N;`). Clockwise front faces look dark gray regardless of albedo tweaks.
   - `labiaHoodArchMesh` uses `labiaHoodArchCcwIndexBuffer` (outward CCW) whenever `betaWarmTransitionZone` is active. `BlossomGeometryUnitTest.kt` checks this automatically via `assertOutwardWindingMatchesNormals(...)`.

2. **Two-pass alpha is required for feathered overlays (`Seam E`)**
   - `VulvaGlRenderer.kt` draws `labiaHoodArchMesh` twice: **Pass 1** (`uArchAlphaPass = 1.0`) draws opaque core pixels (`archAlpha >= 0.995`) with depth writes ON; **Pass 2** (`uArchAlphaPass = 2.0`) draws feathered skirt pixels (`0.004 <= archAlpha < 0.995`) with `GL_BLEND` ON and `glDepthMask(false)`.

3. **Multi-layer dirty tracking & coalesced VBO commits in `VulvaAnatomySceneMesh.update()`**
   - `VulvaAnatomySceneMesh` tracks independent state keys for vulva (`lastVulvaStateKey`), breasts (`lastBreastsStateKey`), glutes, legs, arms, and head (`lastHeadStateKey`).
   - Inside `BlossomUpperBodyBuilder.applyHeadTurn`, `HeadRigCache` further tracks per-submesh dirty flags (`head`, `eyes`, `lashes`, `hair`, `neck`) and reuses pre-allocated scratch arrays (`headWorkScratch`, `neckWorkScratch`, `eyesWorkScratch`, `lashWorkScratch`). Thus an idle blink only updates `blossomHeadMesh` and `blossomEyelashesMesh`—never rebuilding hair/wisps or re-uploading the 720 KB 18k-vertex `blossomBodyMesh` VBO—and an eye microsaccade only updates `blossomEyesMesh`.
   - When multiple rigs mutate `blossomBodyMesh` or `blossomNailsMesh` in the same frame (e.g., legs + glutes + arms + neck during peak climax), individual rig passes take `commitBody = false` / `commitNails = false` and `VulvaAnatomySceneMesh.update()` calls `commitVertices()` **at most once per mesh per frame**.
   - Any beta deformation that mutates rest caches (`applyNeckSeamBeta`, `applyHairBeta`) explicitly invalidates `HeadRigCache` (`invalidateHeadAndNeck()`, `invalidateHair()`).

4. **Zero-allocation hot loops & precomputed trig tables**
   - `BlossomLegIkRig.applyTwoBoneIkLegPose`, `BlossomArmIkRig.applyArmAndHandPose`, `BlossomUpperBodyBuilder.updateArticulatedHandsInternal` / `updateArticulatedPalmsMesh` / `updateArticulatedFingernailsInternal` / `applyHeadTurn`, and `VulvaGlTextureView.drawFrameInternal` precompute per-side/per-frame basis transforms and trigonometric tables once outside vertex loops and write into reusable scratch arrays (`tmp6`, `camPosOut`, `breathDispOut`) instead of allocating per-vertex `Vec3`, `Pair`, or `FloatArray` objects.

5. **Scoped Compose 60 FPS state reads (`InteractiveVulva3DCanvas.kt`)**
   - High-frequency `Animatable.value` reads (~47 channels + touch glow) are isolated inside `BlossomGlViewportSync` (and the 5 camera + 5 vulva channels inside `Blossom3DLabelsOverlay`), keeping idle blinks, breathing, head sway, orbit gestures, and peak sequences from recomposing the outer canvas controls, preset bar, or Beta Lab drawer.

6. **Procedural detail samples `vRestPos`, not `vWorldPos`**
   - Breathing displaces torso/breast vertices in the vertex shader (`evaluateHeartRateBreathingDisplacementInto` on CPU mirrors the exact formula for raycasting). All 3D noise (skin pores, pubic hair, areola detail, neck/head masks) samples undisplaced `vRestPos` so surface details stay pinned to the skin.

7. **Deterministic parallel workers & adaptive distant near plane**
   - `BlossomParallelWorkers.kt` parallelizes startup SDF projection (`BlossomSdfBodyBuilder`, `BlossomCraniofacialV84Builder`), leg/upper-body/vulva updates across daemon worker threads using strictly disjoint array index ranges (with nested worker calls falling back cleanly inline) so multi-core outputs stay bit-identical to single-threaded execution.
   - `VulvaGlTextureView.computeNearPlaneForRadius(radius)` scales `zNear` up automatically on wide/full-body camera presets (from `0.18f` close-up up toward `1.2f..2.5f`) so 16-bit and 24-bit depth buffers preserve closed-eyelid separation over eyeballs without blink poke-through (`BlossomPerfAndBlinkBenchmarkTest`).

---

## 7. Quick Cheat Sheet: "Where Do I Edit X?"

| I want to change… | File | Symbol / Variable |
| :--- | :--- | :--- |
| Skin tone palette presets | `InteractiveVulvaCanvas.kt` | `VulvaToneStyles` (`skinMid`, `skinShadow`, `mucosaMid`, `vestibuleDeep`) |
| Hair color presets | `VulvaGlRenderer.kt` | `BlossomHairStyles` |
| Outer labia majora / mons / vestibule / introitus roundness / anus / raphe | `VulvaGeometryBuilder.kt` | `VulvaAnatomySceneMesh.evaluateVulvaDetail(...)` |
| Inner labia (labia minora) & clitoral hood 3D folds + outer skirt alpha | `VulvaGeometryBuilder.kt` | `VulvaAnatomySceneMesh.updateContinuousLabiaHoodArch(...)` |
| Clitoral glans size, +27% arousal swelling & sheen | `VulvaGeometryBuilder.kt` | `VulvaAnatomySceneMesh.updateClitoralGlans(...)` |
| Inner labia sheen, soaking peak wetness & vestibule trickle | `VulvaGlRenderer.kt` | `FRAGMENT_SHADER` → `uBetaV3SheenWetness`, `labiaInnerMask`, `broadExp`, `wetKeyExp` |
| Vulva-to-body hole size or seam blending | `BlossomSdfBodyBuilder.kt` & `VulvaGlRenderer.kt` | `PATCH_RX`, `PATCH_RY`, `PATCH_CENTER_Y`, `SEAM_D_HOLE_OVAL_R`, `updateBlossomVulvaPatch(...)` |
| Body proportions, hips, thighs, buttocks, perineum SDF | `BlossomSdfBodyBuilder.kt` | `evaluateBodySdf(...)` & `applyPelvisBetaRefinements(...)` |
| 2-bone leg IK, femur-to-shin ratio (`1.10`), planted heels, toes & inner-thigh contact | `BlossomLegIkRig.kt` | `LEFT_HIP`, `LEFT_KNEE`, `LEFT_ANKLE`, `applyTwoBoneIkLegPose(...)` |
| Pubic hair shape, curl & density | `VulvaGlRenderer.kt` | `FRAGMENT_SHADER` → `monsTopArch`, `cleftArchY`, `hairCoord`, `hairCoverage` |
| Head, face, ears, mouth morph, eyes, blinking, lashes, hair, palms, hands & nails | `BlossomUpperBodyBuilder.kt` | `buildHeadMesh`, `buildHairMesh`, `applyHeadTurn`, `updateArticulatedHandsAndFingernails` |
| Self-spread & relaxed-hand arm IK pose & targets | `BlossomArmIkRig.kt` | `SELF_SPREAD_OUTER_TARGET`, `SELF_SPREAD_INNER_TARGET`, `applyArmAndHandPose` |
| Persistent defaults, Beta Lab state & heart-rate / wetness physiology | `BlossomViewportSessionState.kt` & `InteractiveVulva3DCanvas.kt` | `BlossomViewportSessionState`, `BlossomGlViewportSync`, `BlossomTouchHitResolver` |
| Refined v84 head shape, nose bisection, cheeks, eye sockets, lips, jaw, chin | `BlossomCraniofacialV84Builder.kt`, `BlossomNasalSurface.kt` | `evalHeadLocalSdf(...)`, `BlossomNasalSurface.refine/sculpt`, `LIP_HALF_W` |
| Refined v84 lids, waterline and mouth interior (teeth, gums, tongue) | `BlossomCraniofacialV84FeaturesBuilder.kt` | `buildV84EyelidWaterlineMesh`, `buildV84MouthInteriorMesh` |
| Refined bob, fringe and crown | `BlossomCraniofacialV84HairBuilder.kt` (shape) & `VulvaGlRenderer.kt` (lock shading, `uMaterialType > 4.5`) | `buildV84ReferenceHairLocksMesh`, `buildV84ReferenceHairCapMesh`, `sleek5`, `bangF5` |
| Refined face colour, brows, lids, nostrils & skin shading | `VulvaGlRenderer.kt` | `FRAGMENT_SHADER_PART_3A` / `3A_EYES` (brows, nostrils) and `PART_3B` (face specular, skin); gate Refined-only code on `uBetaV81Flags.w` and `1.0 - uHeadOriginal` |
| Astra anatomical switches (hands, feet, chest, asymmetry, face, shoulders) | `VulvaGeometryBuilder.kt`, `AstraShoulders.kt`, `AstraFootContours.kt`, `BlossomUpperBodyBuilder.kt` | `AstraOptions`, `AstraShoulders`, `AstraFootContours`, `applyAstraFace`, `uSoftShoulders` |
| 19 Vulva realism switches, leg coupling, closer rest & 2D pull physics | `VulvaRealism.kt`, `VulvaTissuePhysics.kt`, `VulvaGeometryBuilder.kt` | `VulvaRealism.DEFAULT`, `vulvaPullDragDelta`, `vulvaPressMin`, `legCoupledLabia`, `restClosedSpread`, `uVulvaExperimental`, `uVulvaRealism2` |
| Vaginal canal, rugae, & cervix | `VulvaGeometryBuilder.kt` & `VulvaGlRenderer.kt` | `updateVaginalCanal(...)`, `vaginalCanalMesh`, `CANAL_*`, `uVaginalCanal` |
| Clear exam speculum & beam light | `BlossomSpeculumBuilder.kt`, `VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt` | `updateSpeculumMesh(...)`, Pass K (`uMaterialType > 9.5`), `uSpecLight`, `resolveSpeculumGripTouch` |
| Peak facial mouth/brow/eye choreography | `BlossomPeakFacialChoreography.kt` | `computePreEventFacialFrame`, `buildMainPeakMouthBeats`, `buildMainPeakExpressionBeats`, `buildMainPeakEyeMoodBeats` |
| Parallel mesh/SDF worker pool | `BlossomParallelWorkers.kt` | `parallelFor(...)`, `runPair(...)`, `submit(...)` |
| Full-body / 3/4 view-plane camera framing | `BlossomFullBodyFraming.kt`, `InteractiveVulva3DCanvas.kt` | `frameBlossomFullBody(...)` |
| Which head is shown / adding a head | `BlossomHeadVariant.kt`, `BlossomHeadVariantPicker.kt`, `BlossomUpperBodyBuilder.kt` | `HeadVariant`, `toFlags()`, `headVariantFor(...)` |
| MakeHuman head assets and fit | `tools/makehuman/`, `BlossomMakeHumanHead.kt` | `build_assets.py`, `assets/heads/makehuman/meta.txt` |
| Clit Rub tempo and skin drag | `BlossomClitoralRubTempo.kt`, `VulvaGeometryBuilder.kt` | `RUB_DRAG_GAIN`, `RUB_DRAG_CENTRE_Y` |
| Butt plug shape, travel and drag | `BlossomButtPlugBuilder.kt`, `BlossomButtPlugDrag.kt` | Pass I (`uMaterialType > 7.5`) for its material |
| Bra fit and material | `BlossomBraBuilder.kt` | Pass J (`uMaterialType > 8.5`) |
| Voice clips and timeline | `BlossomVoiceClips.kt`, `BlossomPeakAudioEngine.kt`, `assets/blossom_voice*/` | Studio / Alt / Mix sets |
| Talk to Blossom actions and emotions | `data/ai/BlossomTalkEngine.kt` | `BlossomActionType`, `BlossomEmotion` |

---

## 8. Since v38: Heads, Newer Meshes & Passes

### 8.1 Heads
`HeadVariant` (`BlossomHeadVariant.kt`) maps each Heads-picker choice onto beta flags in `BlossomViewportSessionState`:

| Head | Built by | Notes |
| :--- | :--- | :--- |
| **Refined v84 (current)** (default) | `BlossomCraniofacialV84Builder.kt` (+ `FeaturesBuilder`, `HairBuilder`, `BlossomFaceShapeField.kt`, `BlossomNasalSurface.kt`, `applyAstraFace`) | An SDF head (`evalHeadLocalSdf`) meshed by projecting a Catmull-Clark cage onto the surface plus localized nasal bisection. 1 head-local unit ≈ 124 mm; world = head centre + 1.254 × local. Under active development. |
| **Refined v84 (baseline)** | `BlossomCraniofacialV84Builder.kt` (`v84RefinedBaseline = true`) | Preserved pre-refinement Refined v84 snapshot for side-by-side comparison. |
| **Original v84** | `BlossomCraniofacialV84Original*.kt` | Frozen commit `1d9e4d2` copies, so Refined work never changes it. Its shading is selected by the `uHeadOriginal` uniform. |
| **v83** | `BlossomUpperBodyBuilder.kt` (with `BlossomPortraitHeadV5Builder.kt` / `BlossomFaceHairV5Builder.kt`) | Earlier anatomical portrait sculpt; the fallback when v84 is off. |
| **Legacy** | `BlossomUpperBodyBuilder.kt` | The pre-v83 head (all head betas off). |
| **MakeHuman (new)** | `BlossomMakeHumanHead.kt` + `assets/heads/makehuman/` | CC0 MakeHuman mesh, fitted to Blossom's eyes via `SimilarityFit`, textured skin (`skin.jpg`) and lashes (`lash_alpha.png`); static for now. |

Rule of thumb: any shader change meant for the Refined head must be gated (`uBetaV81Flags.w * (1.0 - uHeadOriginal)`, `uRefinedHead`, `uPortraitDetail`, `refinedLipC`, `refinedNose`, `sleek5`, …) so that the Original, v83, Legacy and MakeHuman heads stay unchanged. `BlossomHeadV84OriginalTest.kt` and `BlossomV84CraniofacialGeometryTest.kt` guard this and the Refined face's shape metrics.

### 8.2 Newer scene meshes
`VulvaAnatomySceneMesh` exposes aggregated mesh lists (`blossomSkinMeshes`, `blossomEyeMeshes`, `blossomEyelidRimMeshes`, `blossomEyelashMeshes`, `blossomHairMeshes`, `blossomHairWispMeshes`, `blossomMouthInteriorMeshes`, `blossomNailMeshes`, `blossomDrapeMeshes`, `blossomButtPlugMeshes`, `blossomBraMeshes`, `blossomSpeculumMeshes`) plus dedicated fields (`blossomBodyMesh`, `blossomVulvaPatchMesh`, `vaginalCanalMesh`, `glansMesh`, `labiaHoodArchMesh`, `blossomBreastsMesh`, `blossomHeadMesh`, `blossomPalmsMesh`, `blossomHandsMesh`, `blossomToesMesh`, `blossomNailsMesh`).

### 8.3 Newer material passes
- **Pass H (`uMaterialType > 6.5`):** mouth interior: upper and lower teeth, gumlines and a moist 3D tongue.
- **Pass I (`uMaterialType > 7.5`):** butt plug (silicone body and faceted gem base).
- **Pass J (`uMaterialType > 8.5`):** fitted bra (satin, floral lace, underbust elastic, and rose-gold strap rings).
- **Pass K (`uMaterialType > 9.5`):** clear polycarbonate duckbill speculum with Fresnel specular/edge piping (`ZONE_CLEAR = 10.0`) and built-in warm-white LED light module (`ZONE_LIGHT = 11.0`, paired with `uSpecLight` / `uSpecLightDir` illuminating the vaginal canal and cervix in Pass A).
- **Pass F** now also shades the Refined bob's lock cards using a smooth spatial noise field so neighbouring cards shade cohesively.

### 8.4 Shader source is split into 9 fragment parts
The fragment shader is assembled from **`FRAGMENT_SHADER_PART_1A`**, **`1A2`**, **`1B`**, **`2`**, **`3A`**, **`3A_EYES`**, **`3B`**, **`3C`**, and **`3D`** in `VulvaGlRenderer.kt` because Kotlin `const` strings cannot exceed JVM's 65,535-byte `CONSTANT_Utf8` limit. `PART_1B` (~64,298 B) has minimal headroom; place new face or late-pipeline shading in **`PART_3B`** (~26.3 KB) or **`PART_3D`** (~35.4 KB). See [`docs/systems/SHADER_AND_MESH_CONTRACTS.md`](systems/SHADER_AND_MESH_CONTRACTS.md).

### 8.5 Interactions
- **Clit Rub:** fingertip pads press the skin. A tangential drag moves the clitoral hood and labia tops with the fingers; the glans itself isn't dragged.
- **Vulva Realism Touch (`VulvaRealism` + `VulvaTissuePhysics`):** 19 independent switches covering hooded/natural glans, lifelike/textured tissue, closed-slit vaginal opening, folded vaginal canal & cervix, shallower vestibule, seamless inner labia, press-together inward drag past closed, closer resting labia, leg-coupled parting/closing, anisotropic 2D pull under the finger, and release follow-through.
- **Clear Speculum (`BlossomSpeculumBuilder`):** press-and-hold the handle grip outside the opening to slide the blades in/out along the canal axis (`OPEN_START = 0.60`), parting the canal walls down to the cervix (`resolveSpeculumGripTouch`).
- **Butt plug:** press-and-hold drag controller with draw-out travel and ring dilation.
- **Spreads:** one-hand V and two-hand self-spreads with direct re-grips (`BlossomArmIkRig.kt`).
- **Event gestures:** `BlossomEventGestureController.kt` drives arm routines during the 136 BPM sequence and in Gesture Preview.
<!-- AI Studio sync refresh 2026-12-22 -->
