# Bloom Atlas (Version 38.0)

**Bloom Atlas** is an educational Android application built with Kotlin, Jetpack Compose, Material 3, and a custom real-time OpenGL ES 2.0 procedural 3D anatomy engine.

---

## Features

- **Interactive 3D Anatomy Explorer (`Blossom v38.0`)**
  - Procedural full-body reclining anatomical model rendered in real time via a custom `TextureView` + EGL14 / OpenGL ES 2.0 pipeline (no external 3D asset files required), including sculpted bilateral 3D anatomical ears, cohesive bob hair + wisps, relaxed articulated hands/palms/nails, natural 1.10 femur-to-shin leg proportions with smooth posterior buttock-to-upper-thigh contouring, anatomical plantarflexion toe scrunching, and a length-preserving 2-bone IK leg rig with planted-heel contact and opposite-leg soft-tissue yield.
  - **Touch Tissue mode**: multi-touch elastic deformation of outer/inner labia (default 57% elastic resistance, adjustable up to 60%), clitoral hood retraction, breasts, glutes, positional leg spread, head turn/nod/lean-back, press-and-hold lower mouth/chin drag to open & close her mouth, and an elasticity-aligned animated IK self-spread pose (*"Ask Blossom to Spread"*).
  - **Orbit 3D mode**: drag to orbit, pinch to zoom from full-body to macro close-up, and two-finger pan head-to-toe, plus quick camera angle presets.
  - **Real-time appearance, Visual Realism & Beta Lab controls**: compact, translucent, scroll-locked floating **Beta Lab** showing the *Show heart rate (BPM)* toggle by default while keeping all realism & lifelike defaults active underneath; enabling **Settings → Show Extra Beta Options** unlocks the full 3-tab Beta Lab (`Vulva`, `Life`, `Life+`) with Vulva Options #1–#9, three independent 0–100% Vulva Beta sliders (*Inner tissue sheen* default `30%`, *Rounder vaginal opening* default `53%`, *Peak wetness intensity* default `37%`), elastic resistance (`57%`) and breast size boost (`45%`), and 9 head-, hand-, and leg-locked photorealistic realism toggles (*Layered hair & Kajiya-Kay*, *3D lashes & iris depth*, *Cushion contact shadows*, *Dynamic creases & landmarks*, *Lip, brow & freckle detail*, *Areola, nail & dermal detail*, *Hip-anchored thigh swing* 2-bone IK, *Relaxed held hands*, *Soft resting eyelids*), plus skin tone presets, hair color swatches, breast size slider, pubic hair density slider, studio Exam Light vs. raking Side Light, and sensory haptics.
  - **Dedicated Settings screen**: DataStore-persisted *"Show Extra Beta Options"* toggle (gating all Vulva, Life, and Life+ tuning controls behind Settings while keeping all active defaults enabled and leaving the Heart Rate toggle directly in the menu), tactile haptics, reading lens, and app version info.
  - **Scroll-persistent physiological animations**: chest/abdomen ribcage breathing, micro-saccades, asymmetric (8–19ms) and double blinking, gaze anticipation, subtle swallowing, postural settling, living warmth, 3× slower sympathetic cardio-respiratory heart-rate dynamics, and a coordinated 136 BPM 3-phase peak sequence (8s restless pre-event with surging soaking wetness, +27% clitoral glans swelling, and late pre-event toe scrunching -> 16s asymmetric peak choreography with planted-heel 2-bone IK leg pulses, viscous mucosal clear-coat & 4 slow staggered lubricant trails scaled by *Peak wetness intensity*, eye-closure-cadence independent toe scrunching, 4s initial eye closure followed by 60%-calmer blinking with 500–1500 ms long blinks, and deeper 1/3-frequency max-amplitude haptics -> 3–4 deep, slow recovery sighs with soft shoulder heave & parted-lip exhale while HR drops and both wetness and clitoral swelling gradually return to baseline over ~30s) — all preserved across scrolling and tab switches via `BlossomViewportSessionState`.
  - **Legacy compatibility option**: the pre-Beta v1 look (original vulva, seam, neck, and hair rendering) is preserved behind a collapsed-by-default **Advanced rendering → Legacy vulva** switch at the bottom of the 3D explorer panel.
- **Guided Learning & Tools**
  - Illustrated anatomy guides, sensitivity & structure breakdowns, cycle wheel explorer, diversity studies, Settings, and curated educational resources.

---

## Project Layout

```text
app/src/main/java/com/example/
├── MainActivity.kt                          # App entry point, edge-to-edge setup
├── data/                                    # Anatomy models, repository & educational content
└── ui/
    ├── screens/
    │   ├── AnatomyScreen.kt                 # Primary 3D/2D anatomy explorer host
    │   ├── LearnScreen.kt                   # Educational modules
    │   ├── InteractiveExplorersScreens.kt   # Cycle & interactive learning tools
    │   ├── DiversityFeedScreen.kt           # Anatomical diversity gallery
    │   ├── ArticleAndToolsScreens.kt        # Articles & reference tools
    │   ├── SettingsScreen.kt                # App settings, Extra Beta Options & haptics preferences
    │   └── ResourcesScreen.kt               # Curated external links
    └── components/
        ├── InteractiveVulva3DCanvas.kt      # Compose UI wrapper, touch/orbit gestures, sliders & floating Beta Lab
        ├── BlossomViewportSessionState.kt   # Scroll- & tab-persistent animation, pose, camera & Beta Lab state
        ├── VulvaGlRenderer.kt               # EGL14 render thread, GLES 2.0 draw loop, heart-rate model & GLSL shaders
        ├── VulvaGeometryBuilder.kt          # VulvaDeformationState, VulvaAnatomySceneMesh, glans & labiaHoodArchMesh
        ├── BlossomSdfBodyBuilder.kt         # Marching Cubes SDF torso/legs/pelvis + ultra-HD vulva patch projection
        ├── BlossomUpperBodyBuilder.kt       # Head, eyes, 3D eyelashes, bob hair + wisps, posed arms/hands & 3D nails
        ├── BlossomBodyBuilder.kt            # Mattress surface curve, clinical drape cushion & milestone tag
        ├── BlossomArmIkRig.kt               # Analytical arm/hand IK solver for resting & self-spread poses
        ├── BlossomLegIkRig.kt               # Length-preserving 2-bone leg IK, planted-heel & thigh contact solver
        ├── BlossomTouchHitResolver.kt       # 3D screen-space ray/projection hit-testing across body zones
        └── AnatomyHapticsEngine.kt          # Tiered tactile feedback engine

docs/
└── 3D_RENDERING_ARCHITECTURE.md             # Deep-dive map of meshes, shader channels, seams & "where to edit X"
```

---

## Building & Testing

This project uses standard Android Gradle (Kotlin DSL).

```bash
# Build debug APK
gradle :app:assembleDebug

# Run all JVM & Robolectric unit tests (geometry, winding, seam, IK, hit-testing)
gradle :app:testDebugUnitTest
```

> **Note for contributors:** All 3D geometry invariants (finite coordinates, unit normals, outward CCW triangle winding, flush vulva-to-body seam alignment, Beta v1 default & Legacy Vulva round-trip restoration) are verified in `app/src/test/java/com/example/BlossomGeometryUnitTest.kt`. Always run `:app:testDebugUnitTest` after editing mesh builders or deformation math.

---

## Deep-Dive Documentation

If you are modifying the 3D anatomy, tweaking colors/shading, or trying to figure out which mesh draws which pixel, start here:

👉 **[`docs/3D_RENDERING_ARCHITECTURE.md`](docs/3D_RENDERING_ARCHITECTURE.md)**

---

## Version Checkpoints

- **Version 35.0 (2026-11-27)**
  - **Rounder Vaginal Opening Default 54%**: Enabled *Rounder vaginal opening* by default at `54%` in `BlossomViewportSessionState` (resetting cleanly to `0%` on *All off*).
  - **Glossy Viscous Peak Lubrication, Subtle Slow Vestibule Trickle & Peak Wetness Intensity Slider**: Added an independent *Peak wetness intensity* slider (`0–100%`, default `100%`) in Beta Lab `Vulva`, and upgraded Pass A arousal wetness with a dedicated neutral dielectric clear-coat specular + grazing Fresnel layer (clearly visible over the `90%` *Inner tissue sheen* baseline), warm optical wet darkening, fluid-film ripples, lower-vestibule pooling, and two slow cohesive vestibule lubricant trails drifting gently toward the posterior fourchette at elevated arousal while keeping outer skin completely dry.
  - **Eliminated Stepped Two-Shelf Buttock Underside**: Rounded the lower-posterior pelvic basin smoothly off the mattress plane outside the 3D anterior vulva patch rim, removing the squared near/far underside shelves (`maxCorner` `4..7px -> 1..2px` across low oblique and mirrored views) while preserving a soft natural infragluteal fold, v34.0 `1.10` leg proportions, exact Seam A/B alignment, and peak squeeze timing.

- **Version 34.0 (2026-11-27)**
  - **Inner Tissue Sheen Default 90% & Rounder Vaginal Opening Slider**: Set *Inner tissue sheen* ON by default at `90%`, and replaced *Vaginal opening rim prominence* with *Rounder vaginal opening* (`0–100%`, default `0%`), smoothly circularizing the vaginal orifice inside the vestibule (`Spread` AR `2.09 -> 0.97`, `Relaxed` `4.88 -> 1.75`) while keeping `0%` bit-identical and leaving glans, body, and canal depth untouched.
  - **1.10 Femur-to-Shin Leg Proportions & Smooth Buttock-to-Upper-Thigh Contour**: Repositioned the shared bind knee to `(±1.88425, -2.51391, 1.65127)` (`L1 = 3.43225`, `L2 = 3.12022`, ratio `1.10`) across SDF body/kneecap/calf, skinning cache, 2-bone IK rig, shader landmarks, and touch hit resolver; eliminated the lower-buttock shelf with local-frame hamstring and outer-thigh fullness; and tuned upper-thigh posterior/outer weighting and 5-station contact radii (`±0.0000` bone length error, `0.0000` heel drift, `+0.0456` max-squeeze `meshSep`, `0/0` foldover, `0/4077` inverted outer-thigh triangles).

- **Version 33.0 (2026-11-27)**
  - **Beta Defaults, Recovery Sighs & Dynamic Peak Wetness**: Enabled all existing Beta toggles ON by default (except *Heart rate*), added 3–4 slow deep post-climax recovery sighs with synchronized shoulder heave and parted-lip exhales while heart rate drops, and wired dynamic localized mucosal wetness ramping during the 8s pre-event, holding max through the 16s peak, and decaying smoothly over ~30s afterward.
  - **Two New Vulva Beta Sliders (0–100%, Default 0%)**: Added independent *Inner tissue sheen* (soft moist vestibule & inward-facing inner-labia reflection excluding glans/outer skin/hood–mons blend) and *Vaginal opening rim prominence* (gently asymmetric lower/lower-lateral fleshy caruncle lobes preserving urethral meatus and deep canal).
  - **2-Bone Analytical Leg IK, Planted Heels & Opposite-Leg Contact**: Upgraded *Hip-anchored thigh swing* to preserve exact femur (`2.9662`) and shin (`3.5863`) lengths, anchor planted heels (`0.0003` surface / `0.0000` analytical drift under tremor) with zero-snap sweep handoff and synchronized toes/toenails, and enforce 5-station opposite-leg contact proxies with localized soft-tissue yield and `0/0` inner-thigh foldover.

- **Version 32.0 (2026-11-27)**
  - **Sculpted Bilateral 3D Ears & Post-Auricular Hair Polish**: Added bilateral 3D sculpted anatomical ears (helix, scapha, antihelix, concha, tragus, earlobe; 100% outward CCW winding & rigid head-rig tracking) to `blossomHeadMesh`, smoothed the behind-the-ear hair cap transition, and tucked side/nape locks cleanly around the ears with zero under-jaw flaps.
  - **Calmer Post-Hold Peak Blinks & Long Blinks**: Cut post-hold peak blink frequency by ~60% (preserving the 4s initial eye closure) and added 2–3 spaced long blinks (500–1500 ms hold).
  - **Press-and-Hold Lower Mouth / Chin Control**: Holding on Blossom's lower mouth/chin in Touch Tissue mode lets you pull down to open her mouth (staying open on release) and hold/pull up to close it, without affecting immediate head turn/pitch drag.
  - **Palm–Finger & Outer Upper-Thigh Rigging Fixes**: Synced `updateArticulatedPalmsMesh` to `isActivePose` (keeping moving palms locked to fingers during 152 BPM rest-arm micro-shifts) with tucked proximal finger roots, and tightened the resting forearm/hand envelope shared by `LegSkinCache` and `ArmSkinCache` to eliminate the sharp outer upper-thigh corner under `betaRealismHipThighSwing` while preserving 0 shared arm/leg vertices and 0 inner-thigh foldover.

- **Version 30.0 (2026-11-26)**
  - **Under-Jaw Hair Cap Fix**: Trimmed lateral spherical hair-cap wrap behind the ears and confined deep nape wrap strictly behind the neck with an outward pillow drape, eliminating the inward-curling concave hair shell flaps beside her jaw/neck.
  - **Balanced Head-Locked Freckles & Lip Detail (`betaRealismFacialMicro`)**: Restored clearly visible natural sun-kissed nose/cheek freckles (~68% of v28) and moderately boosted organic non-periodic lip texture and lower-lip satin sheen.
  - **Hip-Anchored Thigh Swing (`betaRealismHipThighSwing`)**: OFF-by-default Beta Lab toggle in `Life+` that distributes upper-thigh spread and planted-knee motion linearly from the authored hip pivot to the knee (raising quarter-thigh travel from `3.3%` → `20.9%` centerline / `5.6%` → `26.0%` outer thigh while preserving exact knee travel, planted feet, Seam D, and zero inner-thigh foldover).

- **Version 29.0 (2026-11-26)**
  - **Head-Locked Facial & Hair Textures (`uInvHeadMatrix`)**: Exact inverse rigid head transform keeps freckles, eyebrows, lip texture, hairline shadow, iris fibers, and hair strands locked to Blossom's head across all head turns/nods.
  - **Refined Base Hair, Lips & Visual Realism**: Softened parted forehead hairline and unified cohesive curved bob silhouette, dialed back hair specular/rim glare, enriched base lips into natural muted rose, refined subtle non-periodic lip texture & softer freckles/brows, and retired *Skin micro-detail & SSS* and *Studio rim & cushion bounce*.
  - **Vulva Beta Option #9 — Upper Hood–Mons Color Blend (`betaV3HoodMonsUpperBlend`)**: OFF-by-default toggle + slider in Tab 0 (`Vulva`) blending the triangular upper hood–mons patch and shoulders seamlessly into mons skin across `blossomVulvaPatchMesh` and `labiaHoodArchMesh` while preserving the glans, inner preputial rim, relief, AO, and wetness.
  - **Bilateral Upper-Inner-Thigh Fold Fix**: Replaced 2D `(x, y)` `ovalR` thigh pinning in `buildLegSkinCache()` with a 3D pelvic collar guard freeing forward inner-thigh tissue during hard peak squeezes, paired with bind-pose depth-guarded pelvic shading masks (`pelvicCoord` + `pelvicBindZGuard`) in Pass A.

- **Version 28.0 (2026-11-26)**
  - **Leg-Locked Dynamic Creases (`betaRealismDynamicCreases`)**: Evaluates thigh/hip-flexion creases and kneecaps in bind-pose `aBodyBindHole` coordinates so they move 100% locked to Blossom's thighs during leg spreads and HR peak squeezes.
  - **Vulva Beta Option #8 — Hood–Mons Skin Blend (`betaV3HoodMonsBlend`)**: OFF-by-default toggle + slider in Tab 0 (`Vulva`) that softly harmonizes dorsal clitoral hood pigmentation into surrounding mons pubis skin while preserving the inner edge and glans.
  - **Upgraded SSS & 62-Lock Kajiya-Kay Hair**: Visibly richer hemoglobin subsurface scattering & backlit rim translucency (`betaRealismSkinDetail`), and 62 sculpted multi-tier volumetric lock cards & backlit flyaways with natural scalp part line and dual-lobe Kajiya-Kay (R + TRT) specular (`betaRealismLayeredHair`).
  - **3 New Visual Realism Toggles (OFF by default in `Life+`)**: *Lip, brow & freckle detail*, *Studio rim & cushion bounce*, and *Areola, nail & dermal detail*.

- **Version 27.0 (2026-11-26)** *(User-marked Good Version)*
  - **5 Photorealistic Visual Realism Upgrades (all independently toggleable in `Life+` Beta Lab, OFF by default):**
    - *Layered hair wisps*: 26 alpha-feathered baby-hair, face-framing, crown-flyaway & pillow-fanned ribbons (**Pass F**), Marschner secondary hair sheen, and forehead/temple hairline contact shadow.
    - *Skin micro-detail & SSS*: close-up facial/body micro-grain, regional capillary undertones (nose tip, ears, shoulders, elbows, knees), and thin-tissue rim SSS (strictly outside vulvar mucosa).
    - *3D lashes & iris depth*: blink- and head-turn-synchronized 3D upper/lower eyelash fans (**Pass G**), refracted opposite-side iris caustics, collarette stroma detail, and wet lower-lid tear-line meniscus.
    - *Cushion contact shadows*: pose-aware soft grounding shadows beneath head, back, glutes, arms (`selfSpreadPose`), and moving calves/heels (`leftLegSpread`/`rightLegSpread`), plus linen weight ripples and posterior skin contact AO.
    - *Dynamic creases & landmarks*: `headTurn`-linked contralateral neck SCM tendon tension, leg-spread/knee-squeeze hip-flexion creases, clavicles, linea alba, kneecaps, and inner-elbow creases.

- **Version 26.0 (2026-11-26)** *(User-marked Good Version)*
  - Added dedicated **Settings** screen with persistent *"Show Extra Beta Options"* toggle, lowered climax vibration cadence to ~1/3 frequency at peak hardware amplitude (`248–255`), and fixed closed-eyelid blue-iris bleed-through by wrapping recessed aperture vertices cleanly over the eyeball sphere.

- **Version 22.0 – 25.0 (2026-11-26)**
  - Promoted Vestibule-Labial Patch Alignment (Option #7), added the 136 BPM 3-phase peak choreography (8s restless pre-event -> 16s asymmetric peak with planted-foot knee shifting & mouth opening -> 125 BPM cooldown), and fixed the Seam D inner-thigh cutout via static bind-pose `aBodyBindHole` coordinates.

- **★ Version 19.0 — Significant Pre-Graduation Milestone (2026-11-26)** *(Pre-baking candidate)*
  - **Promoted Beta Lab defaults**: Vulva options 1–6 (50% / 50% / 85% / 36% / 75% / 65%), vulva elastic resistance at 40% (new 60% max), breast size boost at 45%, all 6 Life behaviors, and all 7 Life+ realism behaviors ON by default (Heart Rate HUD stays OFF by default).
  - **Elasticity-synced self-spread IK**: Blossom's *"Ask Blossom to Spread"* animation caps at the 40% elastic limit (`0.60` inner / `0.56` outer) with matched fingertip glide.
  - **3× slower heart-rate rise**: Gradual sympathetic cardiac climb across continuous touch and tap impulses while preserving resting BPM, ceilings, and recovery.
  - **Scroll-persistent viewport & toggle memory**: Viewport animations, poses, breathing phase, and heart rate persist when scrolling away/back; toggling any Beta option OFF and back ON restores its last slider value.
  - **Compact translucent Beta Lab**: 60% height (`200dp`), ~30% narrower (`222dp`), higher translucency (`0.72` alpha).
  - See [`VERSION_HISTORY.md`](VERSION_HISTORY.md) for the complete changelog.

- **Beta v1.1 — Golden Baseline Checkpoint (2026-11-25)** *(Safe reversion point)*
  - **Rounded finger & toe tips**: true 5-ring hemispherical rounded pads on all 10 fingers and 10 toes with flush fingernails/toenails.
  - **Refined supine breast profile**: continuous teardrop curvature from upper chest wall through soft lower fold, eliminating cylindrical side walls while preserving front look, cleavage, areolae/nipples, and size scaling.
  - **Realistic thoracic ribcage breathing**: full ribcage expansion (anterior, subtle pump-handle superior, and bucket-handle lateral) synchronized with abdominal breathing so breasts ride coherently on the expanding chest wall with zero Z-telescoping.
  - **Includes all Beta v1 features & fixes**: promoted vulva/seam/neck/hair refinements (with buried *Advanced rendering → Legacy vulva* toggle) and GPU VBO/IBO caching + frustum culling to prevent HWUI fence timeouts.

