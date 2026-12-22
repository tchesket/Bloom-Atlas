# File Reference: UI Components & 3D Engine (`ui/components/`)

Complete per-file reference for all **48 files** inside `app/src/main/java/com/example/ui/components/`.

---

## Core Viewport, State, Renderer & Scene Meshes

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `InteractiveVulva3DCanvas.kt` | 10,586 | Top-level Compose 3D viewport (`InteractiveVulva3DCanvas`), gesture recognizers (touch tissue, 2D pull, Clit Rub, butt plug & speculum hold-drag, chin/mouth drag, orbit pan/zoom), preset/appearance/speculum chips, floating 5-tab **Beta Lab** overlay (`AstraBetaPanel`, 19-switch `VulvaRealismSection`, `BetaLabGesturePreviewSection`), `BlossomGlViewportSync` (60 FPS scoped animatable sync), 136 BPM 3-phase climax choreography, and `BlossomHeartRateHudColumn`. |
| `BlossomViewportSessionState.kt` | 810 | `@Stable` scroll- and tab-persistent state holder hoisted in `AtlasViewModel`. Stores pose snapshots, arm/leg IK channels, 136 BPM peak timers, physiology (`heartRateBpm`, `arousalWetness`, `clitoralEngorgement`), accessory flags (`showButtPlug`, `showSpeculum`, `speculumLight`, `showBra`), camera presets, `VulvaRealism`, `AstraOptions`, all Beta toggles + slider memory, `disableAllBetaToggles()`, effect re-entry guards, and `captureBodyContextSnapshot()` for *Talk to Blossom*. |
| `VulvaGlRenderer.kt` | 7,278 | Dedicated OpenGL ES 2.0 `TextureView` + background `HandlerThread` render loop (`VulvaGlTextureView`), camera projection (`VulvaCamera3D`), hair/eye palette styles (`BlossomHairStyle`, `BlossomEyeColor`), physiological heart-rate model, GPU VBO/IBO/texture upload cache, conservative AABB frustum culling, adaptive idle frame pacing, `VERTEX_SHADER`, and 9 concatenated fragment shader parts (`FRAGMENT_SHADER_PART_1A`..`3D`) implementing Passes A–K + `uVaginalCanal`/`uSpecLight` uniforms. |
| `VulvaGeometryBuilder.kt` | 5,939 | Defines `VulvaDeformationState`, `AstraOptions`, `DynamicGlMesh` (`FLOATS_PER_VERTEX = 10`, AABB tracking, dirty versions), and `VulvaAnatomySceneMesh`. Builds/updates the parametric `blossomVulvaPatchMesh`, collapsed rugose `vaginalCanalMesh` + cervix vault (`updateVaginalCanal`), `blossomSpeculumMesh` + exam spread (`updateSpeculum`, `withSpeculumSpread`), clitoral glans (`updateClitoralGlans`), continuous inner labia & clitoral hood arch (`updateContinuousLabiaHoodArch`), shallow vestibule, seamless inner labia, closed slit, rub fingertip skin drag, and orchestrates single-commit dirty updates across all scene meshes. |

---

## Body SDF, Rigs & Anatomical Refinements

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `BlossomSdfBodyBuilder.kt` | 6,335 | Builds the unified Marching Cubes / Surface Nets SDF torso, pelvis, hips, buttocks, legs, feet, ankles, and breasts; `AnteriorSurfaceLut`; pelvic Seam A/B/D builders; `LegSkinCache` & `GluteCache` rest ownership caches; parametric breast mesh + asymmetry; toes/toenails; and `applyPelvisBetaRefinements()`. |
| `BlossomUpperBodyBuilder.kt` | 6,741 | Builds classic/v83 head, eyeballs, iris/eyelid blinking (`HeadRigCache`), v4/v5/classic hair & flyaways, palms, articulated 5-ring rounded fingers & fingernails (`blendAstraPalm`), coordinates `applyAstraFace`, `HeadVariant` dispatch, inverse rigid head matrix (`computeInverseHeadMatrix`), `applyHeadTurn()`, and `buildHeadNeckHairBetaCache()`. |
| `BlossomLegIkRig.kt` | 4,388 | Analytical 2-bone length-preserving leg IK (`1.10` femur-to-shin ratio), planted-heel cushion grounding (`PlantedHeelTracker`), 5-station inner-thigh soft-tissue compression, knee/patella anti-compression & joint volume preservation, leg extension, and dynamic heel/calf contact-shadow anchors (`LegShadowContact`). |
| `BlossomArmIkRig.kt` | 2,719 | Analytical 2-bone arm & hand IK (`BlossomArmPose` enum: `REST`, `SPREAD_LABIA_2H`, `SPREAD_LABIA_1H_V`, `RUB_CLITORIS`, `GRAB_BREAST`, `HAND_OVER_MOUTH`, `HAND_ON_CHEST`, etc.) with `ArmSkinCache` strictly disjoint from `LegSkinCache`, direct spread re-grip trajectories, wrist clearance, and forearm/finger breathing coupling. |
| `BlossomBodyBuilder.kt` | 167 | Defines the reclined exam-table mattress profile `mattressZ(y)`, adaptive headrest compression (`uHeadrestCompression`) so occipital hair never sinks behind linen, and generates `blossomDrapeMeshes` (draped cushion + sculpted pillow). |
| `AstraFootContours.kt` | 107 | Implements `AstraOptions.feet`: lowers dorsal metatarsal overhang along the oblique forefoot line while preserving sole contact and arch, rises knuckle contours into the ball of the foot, blends forefoot/toe dorsal normals across mesh seams, and supports exact rest restoration via `restore(cache)`. |
| `AstraShoulders.kt` | 101 | Implements `AstraOptions.softShoulders`: precomputes shoulder girdle vertices (collar/trapezius/deltoid, keeping neck stitch fixed) and applies temporary 2-pass normal-axis relaxation directly to `mesh.vertexData` before upload, restoring `original` in `finally` so rest rig caches never drift. |
| `BlossomFullBodyFraming.kt` | 72 | Analytical view-plane framing (`frameBlossomFullBody`) fitting Wide View and three-quarter presets to resting body landmarks across lens FOVs and viewport aspect ratios without jittering during breathing or gestures. |
| `BlossomParallelWorkers.kt` | 145 | Reusable daemon worker pool (`BlossomGeoWorker-*`) for deterministic, bit-identical parallel SDF projection & per-frame mesh deformation (`parallelFor`, `runPair`, `submit`), running the final chunk on the calling thread and falling back inline on nested worker calls. |
| `VulvaRealism.kt` | 76 | Immutable data class declaring the 19 independent `Vulva realism` Beta Lab switches (`hoodedClitoris`, `lifelikeTissue`, `spreadKeepsAnatomy`, `followThrough`, `pressTogether`, `pullUnderFinger`, `smoothInnerLabia`, `ruffledEdges`, `openingDetail`, `closedOpening`, `fullerOuterLabia`, `legsMoveLabia`, `naturalHood`, `tissueTexture`, `analDetail`, `closerRest`, `vaginalCanal`, `shallowVestibule`, `seamlessInnerLabia`), plus `ALL` and `DEFAULT` (18 of 19 ON except `smoothInnerLabia`). |
| `VulvaTissuePhysics.kt` | 163 | Pure physics & kinematics helpers for `VulvaRealism`: underdamped/critically-damped release overshoot (`vulvaTissueReleaseDampingRatio`, `vulvaReleaseFloor`), inward press-together bounds (`vulvaPressMin`), anisotropic 2D finger-pull reach/resistance curves (`vulvaPullReach`, `vulvaPullDragDelta`, `vulvaPullStep`), leg-spread labia coupling (`legLabiaBias`, `legCoupledSpread`, `legCoupledLabia`), and closer-resting spread curve (`restClosedSpread`, `LABIA_REST_CLOSE`). |

---

## Heads, Facial Sculpting & Hair Builders

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `BlossomCraniofacialV84Builder.kt` | 2,864 | Current **Refined v84** craniofacial-cervical SDF (`evalHeadLocalSdf`) projected onto a Catmull-Clark quad-loop cage (dedicated concentric eye, mouth, and neck stitch loops at `y = 5.27`), recessed eye orbits (`ORBIT_RECESS = 0.024f`), lip curves (`LIP_HALF_W`), jaw/chin taper, and ear pinna placement. |
| `BlossomCraniofacialV84FeaturesBuilder.kt` | 682 | Builds Refined v84 eye waterline/caruncle rim mesh (`buildV84EyelidWaterlineMesh`), closed-pose rim target (`buildV84EyelidWaterlineClosedPose`), and 3D `blossomMouthInteriorMesh` (oral vault, upper/lower teeth & gums, moist 3D tongue). |
| `BlossomCraniofacialV84HairBuilder.kt` | 948 | Builds the Refined v84 sleek layered bob hair cap and 198-lock choppy-fringe/whorl card mesh (`buildV84ReferenceHairLocksMesh`, `buildV84ReferenceHairCapMesh`) seated onto skull raycasts with SDF ear/cheek clearance. |
| `BlossomCraniofacialV84OriginalBuilder.kt` | 2,324 | Frozen commit `1d9e4d2` snapshot of the v84 craniofacial SDF/cage builder powering **`HeadVariant.V84_ORIGINAL`** so Refined edits never alter Original v84. |
| `BlossomCraniofacialV84OriginalFeaturesBuilder.kt` | 665 | Frozen commit `1d9e4d2` snapshot of the v84 eyelid waterline & mouth interior builder for **`HeadVariant.V84_ORIGINAL`**. |
| `BlossomCraniofacialV84OriginalHairBuilder.kt` | 759 | Frozen commit `1d9e4d2` snapshot of the v84 hair builder for **`HeadVariant.V84_ORIGINAL`**. |
| `BlossomNasalSurface.kt` | 156 | Refined v84 helper adding a 2-pass edge-bisection localized mesh refinement (`refine`) over the nasal bridge end, alar folds, and nostril rims, followed by SDF surface sculpting (`sculpt`) with fixed existing eye/mouth/neck vertex IDs. |
| `BlossomFaceShapeField.kt` | 269 | Stores a quantized cylindrical delta field derived from a Hunyuan3D-2mv 3D reconstruction of the reference renders plus `jawSlim` weighting, applying horizontal domain warps to the v84 SDF while preserving lid/lip heights and neck continuity. |
| `BlossomMakeHumanHead.kt` | 518 | Loads binary `BAMH` meshes (`head.bin`, `lashes.bin`), `meta.txt`, `skin.jpg`, and `lash_alpha.png` (`MakeHumanHeadAssets`), solves a 3D `SimilarityFit` (`solve4`) onto Blossom's eyeball centers, snaps the neck base ring to Blossom's neck stitch, and re-fits Refined bob hair locks onto the MakeHuman scalp. |
| `BlossomHeadVariant.kt` | 52 | Defines the 6 `HeadVariant` enum entries (`MAKEHUMAN`, `V84_REFINED`, `V84_REFINED_BASELINE`, `V84_ORIGINAL`, `V83`, `LEGACY`), `HeadFlags`, `toFlags()`, and `headVariantFor(...)` bidirectional flag mapper. |
| `BlossomHeadVariantPicker.kt` | 59 | Compose single-choice radio picker UI (`HeadVariantPicker`) rendered in the Beta Lab **Heads** tab (`testTag = "beta_head_variant_picker"`). |
| `BlossomPortraitHeadV5Builder.kt` | 684 | Generates the v78 V5 / v83 anatomical portrait head mesh geometry used as the underlying portrait sculpt when `v83` is active without `v84`. |
| `BlossomFaceHairV4Builder.kt` | 1,336 | v75 V4 facial/eyelid/mouth refinement math, shared TMJ mandible hinge constants, and layered V4 hair builders. |
| `BlossomFaceHairV5Builder.kt` | 1,170 | v78 V5 layered bob hair, waterline, and mouth interior builders. |
| `BlossomBlinkController.kt` | 199 | Coordinates natural idle single/double blinks, intentional eye-closure holds, and peak-sequence blink overrides; guarantees mid-blink cancellation always reopens to `0f` cleanly and recovers stuck sub-threshold states across Compose disposal. |

---

## Accessories, Gestures, Interactions, Audio & Talk UI

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `BlossomBraBuilder.kt` | 786 | Builds the optional 4-part fitted 3D lingerie bra mesh (`blossomBraMesh`: cups with underwire & scalloped floral lace, center gore & bow, ribbed underbust band/wings, and shoulder straps with rose-gold rings) adapting live to breast size, boost, asymmetry, and breathing. |
| `BlossomButtPlugBuilder.kt` | 243 | Builds the optional contoured silicone + faceted jewel crystal butt plug mesh (`blossomButtPlugMesh`) and computes sphincter dilation radius and withdrawal travel (`ZONE_PLUG_SILICONE`, `ZONE_PLUG_JEWEL`). |
| `BlossomButtPlugDrag.kt` | 74 | Pure state controller for `280ms` press-and-hold butt plug drag (`BlossomButtPlugDrag`), computing axis-projected withdrawal (`0..1`), smooth elastic settle-back, ring stretch, and sympathetic HR/moan stimulus. |
| `BlossomSpeculumBuilder.kt` | 368 | Builds the optional clear polycarbonate duckbill speculum + inner LED light module (`ZONE_CLEAR = 10.0`, `ZONE_LIGHT = 11.0`) along the vaginal canal frame (`SpeculumFrame`), exposes canal-lumen spreading (`sectionAt`, `wallHold`), publishes handle grip hit-test bounds (`SpeculumAnchor`), emits `writeLight(...)`, and maps handle drag deltas (`dragToInsertDelta`, `applyDrag`). |
| `BlossomClitoralRubTempo.kt` | 33 | Pure tempo curve calculator mapping active Clit Rub elapsed duration (`0..26 s`) to smooth circular stroke frequency ramp and stimulation intensity. |
| `BlossomEventGestureController.kt` | 515 | Pure state machine driving automatic peak-episode arm routines (`COVER_AND_RELEASE`, `COVER_AND_SETTLE`, `QUIET`) and Beta Lab Gesture Preview playback, enforcing arm ownership rules (respects pre-posed/user-commanded arms). |
| `BlossomPeakFacialChoreography.kt` | 427 | Multi-wave facial choreography generator for Blossom's peak sequence: continuous 8 s pre-event harmonic buildup (`computePreEventFacialFrame`) plus 16 s main-peak beat schedules (`buildMainPeakMouthBeats`, non-repeating 5-archetype `buildMainPeakExpressionBeats`, and dreamy `buildMainPeakEyeMoodBeats`). |
| `BlossomTouchHitResolver.kt` | 775 | Pure-Kotlin screen-space hit-testing engine (`BlossomCameraProjector`, `BlossomTouchHitResolver`) projecting 3D body landmarks & breathing offsets on the UI thread to classify touches (`VULVA`, `LEFT_BREAST`, `RIGHT_BREAST`, `HEAD`, `LEFT_THIGH`, `RIGHT_THIGH`, etc.) plus butt plug base (`resolveButtPlugBaseTouch`) and speculum grip (`resolveSpeculumGripTouch`) accurately across presets and FOVs. |
| `BlossomPeakAudioEngine.kt` | 871 | Real-time audio engine driving `AudioTrack` output along the arousal/136 BPM/afterglow/butt-plug timeline. Plays decoded WAVs via `BlossomVoiceClipPerformer` with ~60 ms crossfades and falls back cleanly to the pure-Kotlin `BlossomVocalSynth` (KLGLOTT88 glottal source + formant filter cascade). |
| `BlossomVoiceClips.kt` | 261 | Loads Studio/Alt/Mix WAV sets (`BlossomVoiceClipSet`, `BlossomVoiceClipLibrary`) from `assets/blossom_voice*/manifest.tsv` and sequences intensity-matched clips (`BlossomVoiceClipPerformer`) across arousal phases. |
| `AnatomyHapticsEngine.kt` | 180 | Translates anatomical region nerve density and active arousal stage into calibrated `VibrationEffect` waveforms (`clitoral glans`, `labia`, `vestibule`, plus 136 BPM peak pulse bursts). |
| `BlossomTalkOverlay.kt` | 639 | Floating chat overlay (`BlossomTalkOverlay`, `BlossomSpeechBubble`) positioned over the 3D viewport when *Talk to Blossom (Alpha)* is enabled: translucent speech bubble, collapsible history, mute toggle, mic dictation trigger, and text input bar. |
| `BlossomVoiceBridge.kt` | 202 | Lifecycle-safe wrapper around Android `SpeechRecognizer` (voice dictation) and `TextToSpeech` (spoken Blossom replies) for *Talk to Blossom (Alpha)*. |

---

## 2D Anatomical Illustrations & Utility UI Canvases

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `InteractiveAnatomyCanvas.kt` | 1,268 | Zoomable/pannable 2D anatomical diagram canvas (`InteractiveAnatomyCanvas`) rendering either fetched Wikimedia medical plates or rich bespoke vector fallback illustrations (`FallbackVectorPlateCanvas`) with numbered clickable markers. |
| `InteractiveVulvaCanvas.kt` | 1,301 | Legacy/2D Painted interactive vulva canvas (`InteractiveVulvaCanvas`) supporting multi-touch tissue stretching, skin-tone palette presets (`VulvaToneStyles`, shared across the app!), and tactile ripples (`SensoryRipple`). |
| `DiversityStudyCanvas.kt` | 249 | Editorial anatomical illustration renderer (`DiversityStudyCanvas`) used by both the Illustrated Diversity Feed and the Spectrum Lab to draw natural contour/palette variations. |
| `CycleWheelCanvas.kt` | 127 | Interactive circular menstrual cycle phase wheel (`CycleWheelCanvas`) drawn via Compose `Canvas` with hit-tested phase arcs. |
| `LinkOpener.kt` | 23 | Safe Android `Intent.ACTION_VIEW` URL launcher helper (`openExternalUrl`) used by Resources and attributions. |
<!-- AI Studio sync refresh 2026-12-22 -->
