# Bloom Atlas (Version 120.0)

> 🚧 **Very much a work in progress.** Bloom Atlas changes almost daily. Features are unfinished, the 3D character is still being reworked (especially her face and hair), and anything below can change or break between builds.

> 🔞 **Adults only (18+).** Bloom Atlas is an anatomy and intimacy app with nudity and sexual content, including an interactive 3D adult character and simulated arousal. The pictures in this README are deliberately limited to her head and hair.

**Bloom Atlas** is an Android app built with Kotlin, Jetpack Compose and Material 3. At its centre is **Blossom**, a fully procedural 3D adult woman rendered in real time by a custom OpenGL ES 2.0 engine. There are no 3D asset files: her body, face and hair are generated in code, except for the optional MakeHuman head.

---

## Pictures

**The default Refined v84 head**, in the app's neutral studio light and its raking side light:

![Blossom's Refined v84 head from the front, three-quarter and profile, and under side light](docs/images/blossom-refined-face.jpg)

**The Heads picker.** Beta Lab lets you switch between the head versions:

![The four selectable heads: Refined v84, Original v84, v83 and MakeHuman](docs/images/blossom-heads.jpg)

**Hair:** a sleek jaw-length bob with a choppy fringe, built from layered strand cards:

![Blossom's bob and fringe, and the crown from above](docs/images/blossom-hair.jpg)

*Rendered from the app's own meshes and shaders with an offline preview harness, so the lighting matches the app but isn't a device screenshot.*

---

## Features

### Blossom, the interactive 3D character
- **Procedural body.** The torso, hips, legs and neck are a marching-cubes signed-distance-field (SDF) body. On top sit a high-resolution vulva patch, separate inner labia and clitoral hood mesh, clitoral glans, breasts, articulated hands with nails, and scrunching toes.
- **Rigging.** Length-preserving two-bone leg IK with planted heels and soft inner-thigh contact, analytical arm and hand IK, a distributed gluteal rig, and head turn, nod and lean-back.
- **Heads** (Beta Lab → **Heads**):
  - **Refined v84 (current)** (default): a sculpted SDF craniofacial head under active development, enhanced with localized nasal surface bisection/sculpting (`BlossomNasalSurface`) and soft **Astra** facial shaping. It has clearly adult proportions, a sculpted nose with alar creases and nostrils, eyelids seated on the eyes, natural unmade-up lips with vermilion forms and a moist sheen, a tapered feminine jaw, ears, and textured skin (pigment, pores, T-zone sheen, translucency).
  - **Refined v84 (baseline)**: a preserved pre-refinement snapshot of Refined v84 for A/B comparison.
  - **Original v84**: the v84 head as it was before the recent face work, kept as a frozen copy.
  - **v83**: the earlier anatomical portrait face sculpt.
  - **Legacy**: the head from before v83 (what *All off* gives).
  - **MakeHuman (new)**: a realistic textured head built from the CC0 MakeHuman base mesh. It is static for now.
- **Astra anatomical polish** (Beta Lab → **Astra**, all 6 ON by default): soft palm-to-finger blending, dorsal forefoot/toe contours, slight natural breast asymmetry, soft cheek/jaw contours, shoulder girdle relaxation, and arm-pressure-responsive chest blending.
- **Vulva realism switches** (`VulvaRealism`, 18 of 19 ON by default in `VulvaRealism.DEFAULT`): independent switches for hooded clitoris, natural hood, lifelike tissue, tissue texture, anatomy-preserving spread, release follow-through & arousal swelling, inward press-together, 2D pull under the finger, ruffled inner-labia edges & frenulum folds, vaginal opening detail, closed-slit vaginal opening, fuller outer labia, leg-coupled labia parting, closer resting labia, anus detail, shallower vestibule, seamless inner labia, and folded vaginal canal with cervix (plus optional *Smoother inner labia*).
- **Eyes and face life.** Converging gaze and gaze tracking, microsaccades, asymmetric and double blinks with a blink controller, 3D lashes, a tear meniscus, breath-linked face softness, and an openable mouth with teeth, gums and tongue (press and hold the chin and drag).
- **Hair.** A layered bob with Kajiya-Kay strand highlights. The refined bob has a choppy fringe, clumped ends and a spiralling crown whorl.

### Touch, gestures and poses
- **Touch Tissue mode.** Multi-touch elastic deformation of the outer and inner labia (adjustable elastic resistance, default 57%), clitoral hood retraction, breasts and glutes. Also leg spread, and head and mouth control by drag.
- **Clit Rub.** Fingertip pads press into and drag the skin, building from slow to fast. The clitoral hood and the tops of the labia travel with the fingers.
- **Butt plug.** Press and hold the base to drag it in and out. The ring dilates around the bulb, with heart-rate and voice responses.
- **Clear speculum.** Toggle an exam speculum inside the vaginal canal (plus its built-in exam light); press and hold the handle end to slide it in and out, parting the canal vault down to the cervix.
- **Spreads.** The *V-Spread* (one hand) and *2-Hand Spread* chips run IK self-spreads matched to the elastic limit, with direct re-grips between them.
- **Quick poses and movements.** Grab breast, hand over mouth, hand on upper chest, bend or extend legs, relax all, plus orbit camera presets.
- **Event gestures** (opt-in). Automatic arm routines (*Cover & Release*, *Cover & Settle*, *Quiet*) during the peak sequence. You can preview them in Beta Lab's Gesture Preview panel.
- **Bra.** An optional fitted lingerie bra that conforms to her breast size.

### Physiology, arousal and voice
- **Living animation.** Ribcage and abdominal breathing, subtle swallowing, postural settling and living warmth. A sympathetic heart-rate model rises with touch, with an optional on-screen BPM.
- **136 BPM peak sequence.** An 8 s restless build-up with rising wetness and clitoral swelling, a 16 s peak with IK leg pulses, toe scrunching, eye closure and haptics, then a 30 s recovery with deep sighs while heart rate, wetness and swelling return to baseline. All of it persists across scrolling and tab switches.
- **Recorded voice.** Hums, moans, climax and sighs play real recorded clips on the same timeline. The voice chip cycles three sets: **Studio** (default, voice by Jackie Calistahhh, CC BY 4.0), **Alt** (CC0 recordings) and **Mix**. A synthesizer is the fallback.

### Talk to Blossom (alpha)
- An optional chat overlay, enabled in **Settings**. Blossom answers in character, with an emotion and physical actions on the live rig, such as head nods and turns, opening her mouth or eyes, leg and arm poses, spreads, breast holds and sighs.
- Choose **OpenAI** (your own API key, encrypted on the device with an Android Keystore AES-GCM key and never backed up) or **Gemini** (through Firebase AI Logic with App Check). Includes a built-in connection test.

### Controls, settings and learning tools
- **Beta Lab:** a compact floating panel. By default it shows only the heart-rate toggle. **Settings → Show Extra Beta Options** unlocks the full tabs: Vulva options and sliders (inner tissue sheen, rounder vaginal opening, peak wetness intensity), Life and Life+ behaviours, realism toggles, and the Heads picker.
- **Appearance:** skin tone presets, hair and eye colour, breast size and boost, pubic hair density, studio vs. side light, field of view and responsive framing, and tiered haptics.
- **Legacy vulva:** the original pre-Beta vulva look stays available under **Advanced rendering → Legacy vulva**.
- **Learning tools:** illustrated anatomy guides, sensitivity and structure breakdowns, a cycle wheel explorer, diversity studies and curated resources.

---

## Project Layout

```text
app/src/main/java/com/example/
├── MainActivity.kt                               # App entry point
├── data/
│   ├── ai/                                       # Talk to Blossom: OpenAI/Gemini backends, encrypted key store, App Check
│   ├── model/ & repository/                      # Anatomy models and educational content
└── ui/
    ├── screens/                                  # Anatomy, Learn, Explorers, Diversity, Articles, Resources, Settings
    └── components/
        ├── InteractiveVulva3DCanvas.kt           # 3D viewport UI: gestures, chips, sliders, floating 5-tab Beta Lab
        ├── BlossomViewportSessionState.kt        # Scroll- and tab-persistent pose, camera, physiology and Beta Lab state
        ├── VulvaGlRenderer.kt                    # EGL render thread, draw loop, heart-rate model, GLSL shaders (9 frag chunks)
        ├── VulvaGeometryBuilder.kt               # Scene mesh, vulva patch, canal/cervix, labia/hood arch, glans, AstraOptions
        ├── VulvaRealism.kt / VulvaTissuePhysics.kt # 19 vulva realism switches + release overshoot, 2D pull, closer rest & leg coupling
        ├── BlossomSdfBodyBuilder.kt              # Marching-cubes SDF body and vulva patch projection
        ├── BlossomUpperBodyBuilder.kt            # Head rig, eyes, lashes, hands, nails, Astra face, head-variant dispatch
        ├── BlossomCraniofacialV84Builder.kt      # Refined v84 head SDF (+ FeaturesBuilder, HairBuilder, BlossomNasalSurface)
        ├── BlossomCraniofacialV84Original*.kt    # Frozen Original v84 head, features and hair
        ├── BlossomFaceShapeField.kt              # Face-shape warp fitted from a 3D reconstruction of the references
        ├── BlossomMakeHumanHead.kt               # Loader and fit for the MakeHuman head assets
        ├── BlossomHeadVariant.kt / ...Picker.kt  # Heads picker (6 variants) and head flags
        ├── AstraFootContours.kt / AstraShoulders.kt # Foot contour sculpt and shoulder girdle normal relaxation
        ├── BlossomBlinkController.kt             # Blink timing and lid motion
        ├── BlossomArmIkRig.kt / BlossomLegIkRig.kt  # Arm/hand and two-bone leg IK
        ├── BlossomFullBodyFraming.kt             # Analytical view-plane framing for wide/3-quarter camera presets
        ├── BlossomClitoralRubTempo.kt            # Clit rub tempo ramp
        ├── BlossomButtPlugBuilder.kt / ...Drag.kt   # Butt plug mesh and drag controller
        ├── BlossomSpeculumBuilder.kt             # Clear duckbill speculum mesh, blade lumen, handle grip & beam light
        ├── BlossomBraBuilder.kt                  # Fitted bra mesh
        ├── BlossomEventGestureController.kt      # Automatic arm routines during the peak sequence
        ├── BlossomPeakFacialChoreography.kt      # Multi-wave mouth, brow, warmth & eye mood schedules for peak sequence
        ├── BlossomParallelWorkers.kt             # Daemon worker pool for bit-identical parallel SDF/mesh updates
        ├── BlossomVoiceClips.kt / BlossomPeakAudioEngine.kt  # Recorded voice sets and audio engine
        ├── BlossomTalkOverlay.kt                 # Talk to Blossom chat overlay
        ├── BlossomTouchHitResolver.kt            # Screen-space hit testing across body zones
        └── AnatomyHapticsEngine.kt               # Tiered haptics

app/src/main/assets/
├── blossom_voice/        # Studio voice clips + CREDITS.txt (CC BY 4.0)
├── blossom_voice_alt/    # Alt voice clips + CREDITS.txt (CC0)
└── heads/makehuman/      # MakeHuman head mesh, lashes, skin texture + NOTICE.txt

tools/makehuman/          # Pipeline that rebuilds the MakeHuman head assets (see its README)
docs/                     # Architecture guide, images, design specs and plans
```

---

## Building & Testing

Standard Android Gradle project (Kotlin DSL), using JDK 21.

```bash
# Build a debug APK
gradle :app:assembleDebug

# Run the JVM and Robolectric unit tests (geometry, winding, seams, IK, heads, gestures, voice, talk)
gradle :app:testDebugUnitTest
```

- **CI:** `.github/workflows/build-apk.yml` runs the unit tests and builds the debug APK on pushes to `main` and `claude`, and on manual dispatch.
- **Geometry tests:** finite coordinates, unit normals, outward CCW winding, flush seams, head variants, ear and hair clearance, and face-shape metrics. Run `:app:testDebugUnitTest` after editing any mesh builder or deformation math.
- **Shader size:** each fragment-shader `const` string is limited to 65,535 bytes. `PART_1B` (~63.4 KB) is closest to the limit (`PART_1A` was split into `PART_1A` + `PART_1A2`); add new facial/late shading to `PART_3B` (~26.3 KB) or `PART_3D` (~35.4 KB).

---

## Documentation

- **[`docs/README.md`](docs/README.md)**: master documentation portal, folder structure, and reading guides.
- **[`docs/LLM_FAQ.md`](docs/LLM_FAQ.md)**: developer & AI-assistant FAQ covering shader byte budgets, winding rules, rest caches, state hoisting, and build gotchas.
- 👉 **[`docs/3D_RENDERING_ARCHITECTURE.md`](docs/3D_RENDERING_ARCHITECTURE.md)**: which mesh draws which pixel, shader passes, heads, performance invariants and a "where do I edit X?" table.
- **[`docs/systems/STATE_AND_BETA_SWITCHES.md`](docs/systems/STATE_AND_BETA_SWITCHES.md)** & **[`docs/systems/SHADER_AND_MESH_CONTRACTS.md`](docs/systems/SHADER_AND_MESH_CONTRACTS.md)**: deep specs for session state, `VulvaRealism`, `AstraOptions`, `DynamicGlMesh`, and GLSL chunks/passes.
- **[`docs/reference/`](docs/reference/FILES_ROOT_BUILD_AND_CONFIG.md)**: exhaustive per-file reference covering every source, test, asset, resource, and script in the repository.
- **[`VERSION_HISTORY.md`](VERSION_HISTORY.md)**: the full changelog (v12–v112).
- **[`tools/makehuman/README.md`](tools/makehuman/README.md)**: rebuilding the MakeHuman head assets.
- `docs/superpowers/`: design specs and implementation plans for larger features (Heads picker, MakeHuman head, Refined v84 face work, Experimental Vulva & switches).

---

## Credits & Licences

- **Studio voice set:** Jackie Calistahhh ([jackiecalistahhh.com](https://jackiecalistahhh.com)), "Free Voice Pack" on Freesound, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The clips were trimmed and loudness-matched. See `app/src/main/assets/blossom_voice/CREDITS.txt`.
- **Alt voice set:** CC0 recordings. See `app/src/main/assets/blossom_voice_alt/CREDITS.txt`.
- **MakeHuman head:** derived from the [MakeHuman](https://github.com/makehumancommunity/makehuman) base mesh and targets, CC0 1.0. See `app/src/main/assets/heads/makehuman/NOTICE.txt`.

---

## Recent Versions

- **112.0 (2026-12-12):** Refined v84 face rounds 4–5 (nose, midface, eyes, lips, softer jaw, head-to-neck continuity), refined bob, Clit Rub, Butt plug drag, Spread re-grips.
- **110.0 (2026-12-10):** v84 head on by default, recorded voice clips (Studio, Alt, Mix), Heads picker with the Original v84, v83, Legacy and MakeHuman heads.
- **39.0–84.0 (2026-11-28 – 2026-12-09):** Talk to Blossom (OpenAI and Gemini), gluteal and thigh-pelvis rig rework, the v84 craniofacial system, Clit Rub, Butt plug and voice audio.

See [`VERSION_HISTORY.md`](VERSION_HISTORY.md) for every version back to Beta v1.
<!-- AI Studio sync refresh 2026-12-22 -->
