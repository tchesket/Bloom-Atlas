# File Reference: Unit & Robolectric Tests (`src/test/`)

Complete per-file reference for all **45 test & forensic audit files** inside `app/src/test/java/com/example/`. All tests run on the JVM (or Robolectric Android SDK 36) without requiring an emulator or ADB.

---

## Feature, UI, Audio & AI Unit Tests

| Test File | Lines | Scope & What It Verifies |
| :--- | :---: | :--- |
| `BlossomArmIkRigTest.kt` | 1,853 | Verifies analytical 2-bone arm IK bone-length invariance across full reach arcs, strict vertex cache disjointness between `ArmSkinCache` and `LegSkinCache`, wrist/hip clearance, opened-labia fingertip alignment, self-spread symmetry, and non-clipping palms/fingers. |
| `BlossomAstraTest.kt` | 95 | Verifies `AstraOptions.ALL` starts ON in session state, participates in `disableAllBetaToggles()` reset, updates chest blend cleanly with arm pose pressure while reusing stationary caches, and each Astra switch restores cleanly. |
| `BlossomBlinkControllerTest.kt` | 339 | Tests `BlossomBlinkController`: repeated & cancelled mid-blinks reopen cleanly to `0f`, session disposal recovers stuck sub-threshold blinks without overriding intentional holds, and v84 slow blink / downward gaze keeps sockets recessed and outer-corner tissue outside eyeballs. |
| `BlossomBodyPresentationTest.kt` | 96 | Tests `BlossomFullBodyFraming`: Wide View & 3/4 presets fit resting landmarks across lens FOVs and aspect ratios, overlay space reservations, off-axis touch projection accuracy, and dynamic elbow shadow anchors. |
| `BlossomBraAndHairTest.kt` | 286 | Verifies v84 bob hair ear/temple/neck/mattress clearances, uneven choppy hem & crown apex lock coverage, cheekbone turn-in, plus fitted 3D bra breast-size adaptation & finite outward-CCW winding. |
| `BlossomButtPlugDragTest.kt` | 105 | Tests `BlossomButtPlugDrag`: axis-projected withdrawal along sphincter path, resistance near bulb, elastic settle-back, ring dilation, and sub-peak sympathetic HR/moan stimulus. |
| `BlossomButtPlugTest.kt` | 106 | Tests `BlossomButtPlugBuilder`: OFF by default, bit-identical scene restoration on removal, radial sphincter dilation, and compatibility across camera presets. |
| `BlossomClitoralRubContactTest.kt` | 113 | Tests `BlossomClitoralRubTempo` and skin drag in `VulvaGeometryBuilder`: tempo ramp plateau, fingertip pad skin depression, and clitoral hood + top labia tangential travel uncovering the glans. |
| `BlossomClitoralRubTest.kt` | 196 | Tests `RUB_CLITORIS` arm IK bone lengths, orthonormal hand frame across circular strokes, valid mesh normals across rub cycles, and continuous stimulus escalating HR to 136 pre-event -> 152 BPM. |
| `BlossomEventGestureControllerTest.kt` | 256 | Tests `BlossomEventGestureController`: weighted non-repeating routine selection (`COVER_AND_RELEASE`, `COVER_AND_SETTLE`, `QUIET`), phase transition timelines, user-command/pre-posed arm ownership yielding, and preview replay isolation from HR. |
| `BlossomExperimentalVulvaTest.kt` | 1,095 | Verifies all 19 `VulvaRealism` switches: default (`VulvaRealism.DEFAULT`, 18 of 19 ON with `smoothInnerLabia = false`), bit-identical equality when all OFF, recorded look fingerprints, leg-labia coupling (`legsMoveLabia`), `closerRest`, vaginal canal/cervix, shallower vestibule, seamless inner labia, individual switch impact, and closed-opening bounds. |
| `BlossomGeometryUnitTest.kt` | 8,689 | Core geometric & anatomical invariant regression suite (`62` tests): finite vertices, unit normals, outward CCW winding (`assertOutwardWindingMatchesNormals`), Seam A–G flush tolerances, classical proportions, rounded digit domes, supine breast profile, pelvic/neck beta toggle non-compounding (`v37`), and arch diagnostics. |
| `BlossomHeadV84OriginalTest.kt` | 171 | Guards frozen `HeadVariant.V84_ORIGINAL` isolation: differs from `Refined v84`, switching back restores Refined bit-identically, `V84_ORIGINAL` remains stable across portrait/mouth-open poses. |
| `BlossomHeadVariantTest.kt` | 88 | Verifies bidirectional `HeadVariant` <-> `HeadFlags` mapping across all 6 variants (`MAKEHUMAN`, `V84_REFINED`, `V84_REFINED_BASELINE`, `V84_ORIGINAL`, `V83`, `LEGACY`). |
| `BlossomLabiaPerfAuditTest.kt` | 233 | Profiles CPU rebuild times for labia spread vs. breast touch operations and verifies updated Beta Lab slider defaults. |
| `BlossomLegPivotRigTest.kt` | 1,640 | Verifies upper-thigh pivot defaults & reversion, full front-thigh mobility (`v47`), hip-joint projection beside upper vulva, squeeze mask clearance, and smooth groin underside silhouettes without horns (`v49`). |
| `BlossomMakeHumanHeadTest.kt` | 354 | Tests `BlossomMakeHumanHead`: `BAMH` binary parsing & truncation guards, Procrustes sphere/eye-fitting math (`solve4`), neck ring alignment, Refined hair re-fit clearances, and fallback behavior when asset opener is unset. |
| `BlossomPeakAudioTest.kt` | 87 | Verifies `peakAudioEnabled` default and checks `BlossomVocalSynth` generates hums, moans, 152 BPM peak vocalizations, and sighs cleanly with heavy breathing removed. |
| `BlossomPeakFacialChoreographyTest.kt` | 173 | Verifies `BlossomPeakFacialChoreography`: continuous pre-event facial progression, dynamic main-peak mouth open-and-close waves without wide-open stalls, rapid non-repeating expression archetypes during initial eye closure & main peak, post-hold eye droop/gaze modulation, and bit-identical v84 face rest restoration. |
| `BlossomPerfAndBlinkBenchmarkTest.kt` | 752 | Benchmarks viewport startup construction, `pullUnderFinger` vulva drag, and v84 head/blink/mouth frame times; verifies adaptive `zNear` depth precision (`computeNearPlaneForRadius`), sparse head fast-path parity, and 1080×2400 software-rasterized distant blink eye visibility diagnostics. |
| `BlossomSpeculumTest.kt` | 312 | Verifies `BlossomSpeculumBuilder`: OFF by default with clean removal, forces `vaginalCanal` visibility, insertion depth (`0..1`) up to vault without poking walls, late blade parting (`OPEN_START = 0.60`), minimum exam labial parting, beam light toggle isolation, cervix exposure, and handle grip drag math. |
| `BlossomSpreadTransitionTest.kt` | 38 | Verifies direct 1-hand V-Spread (`SPREAD_LABIA_1H_V`) to 2-hand Self-Spread (`SPREAD_LABIA_2H`) glides low across the vulva rather than snapping back through rest. |
| `BlossomTalkUnitTest.kt` | 1,549 | Comprehensive *Talk to Blossom* suite (`30` tests): system prompt/state serialization, structured JSON parsing & intensity clamping, unknown-action dropping, error categorization (`MISSING_KEY`, `KEY_NEEDS_REENTRY`, `UNAUTHORIZED`), AES-GCM keystore roundtrip/tamper detection, OpenAI vs. Gemini routing, and `AtlasViewModel` turn cancellation. |
| `BlossomTouchHitResolverTest.kt` | 167 | Tests `BlossomTouchHitResolver`: zone isolation across full-body, exam, chest/face, and 3/4 rotated views with spread legs; ensures off-screen ghost hitboxes never intercept touches. |
| `BlossomVoiceClipsTest.kt` | 112 | Verifies Studio (76 clips + `CREDITS.txt`) and Alt (33 clips + category fallback) WAV decoding, zero clipping, `manifest.tsv` parsing, and climax-timeline clip selection. |
| `ExampleRobolectricTest.kt` | 21 | Baseline Robolectric sanity check reading `app_name` (`"Bloom Atlas"`) from `ApplicationProvider`. |
| `ExampleUnitTest.kt` | 16 | Baseline JUnit sanity check. |

---

## Progressive Versioned Geometry & Facial Audit Suites (`V51` – `V84`)

| Test File | Lines | Era & What It Audits |
| :--- | :---: | :--- |
| `BlossomV51GeometryAuditTest.kt` | 1,394 | Pelvis & inner-thigh geometry forensic audit across 6 deformation stages and oblique poses (`v51`). |
| `BlossomV53ProximalMedialThighAuditTest.kt` | 574 | Proximal medial thigh volume restoration localization, femoral influence safety, and slider preservation (`v53`). |
| `BlossomV56SuperiorRootDiagnosticTest.kt` | 545 | 3-parameter proximal medial thigh independence, superior concavity fix, and wireframe safety (`v56`). |
| `BlossomV57RootCauseAuditTest.kt` | 477 | 3D SDF thigh-vs-pelvis ownership benchmarks, diagnostic heatmap roundtrips, and bit-identical v56 preservation (`v57`). |
| `BlossomV58OwnershipAuditTest.kt` | 531 | Clean anatomical thigh-pelvis ownership ring audit and spread/squeeze benchmarks (`v58`). |
| `BlossomV60GlutealContinuityAuditTest.kt` | 810 | Gluteal-femoral structural continuity across 9 diagnostic modes, 6 stages, and straddle poses (`v60`). |
| `BlossomV61InferomedialGlutealAuditTest.kt` | 577 | Inferomedial gluteal & perianal vertex traces, multi-pose sweep continuity, and zero popping (`v61`). |
| `BlossomV62StructuralSeamAndPincerAuditTest.kt` | 520 | Foot/ankle continuity, superior-medial contour shift, and inferior pincer elimination (`v62`). |
| `BlossomV63RootCauseAuditTest.kt` | 434 | Inferior gluteal cleft & bridge refill reconciliation and bit-identical v62 preservation (`v63`). |
| `BlossomV64RefinementAuditTest.kt` | 613 | C2 core-mask smoothing, extended-knee anti-compression, joint volume preservation, and bit-identical v63 toggle (`v64`). |
| `BlossomV65RefinementAuditTest.kt` | 638 | Monotonic inferomedial gluteal volume scaling, Seam D watertightness, and v64 baseline parity (`v65`). |
| `BlossomV66DistributedGlutealAuditTest.kt` | 780 | Distributed inferomedial gluteal field, extended-leg inferior silhouette smoothing, and zero leg displacement from chest breathing (`v66`). |
| `BlossomV67QualityRefinementAuditTest.kt` | 390 | C-shaped gluteal overlap cheeks, shield-shaped patella & parapatellar hollows, elbow bend, and clavicle-arm articulation (`v67`). |
| `BlossomV71RealismAuditTest.kt` | 219 | Single-leg midline wall elimination, closed-leg glute smoosh without anterior drift, 1-hand V-pose breast clearance, and finite face/hand/toe checks (`v71`). |
| `BlossomV81RefinementTest.kt` | 495 | FOV distance compensation invariance, FOV labels, foldable/orientation responsive framing, and `BlossomViewportSessionState` reset guards (`v81`). |
| `BlossomV82FacialRefinementTest.kt` | 376 | v82 adult facial sculpt, flush low-wetness eyelid rims, clean open-mouth lower-lip AO & teeth/tongue seating (`v82`). |
| `BlossomV83FacialGeometryTest.kt` | 636 | v83 bangs restoration parity, dorsal bridge hump elimination, recessed nostrils, upper-lip projection over lower lip, and submental lift (`v83`). |
| `BlossomV84CraniofacialGeometryTest.kt` | 1,789 | Flagship v84 test suite (`42` tests): manifold quad-loop eye/mouth/neck topology, bilateral SDF symmetry, Refined profile/nasal landmarks (`BlossomNasalSurface`), bob pillow clearance, neck stitch continuity across head turns, and blink/sclera invariants. |

---

## Instrumented Test Template (`src/androidTest/`)

| Test File | Lines | Scope & Notes |
| :--- | :---: | :--- |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | 23 | Default AndroidJUnit4 device test template asserting `BuildConfig.APPLICATION_ID == appContext.packageName`. Local JVM & Robolectric tests (`src/test/`) are used instead in CI and headless cloud builds. |
<!-- AI Studio sync refresh 2026-12-22 -->
