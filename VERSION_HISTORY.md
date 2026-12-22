# Bloom Atlas — Version History

> Bloom Atlas is very much a work in progress: every version below is a snapshot of ongoing work, not a finished release.

## Unreleased

- **Refined v84 hair (`BlossomCraniofacialV84HairBuilder.kt`, `VulvaGlRenderer.kt`)**
  - An under-fringe closes the V-shaped gaps above the brows, and short locks close the dark opening between fringe and temple. New locks are added last because each lock's jitter is keyed on its position in the list.
  - Crown: the whorl's ends thin out strand by strand and slip under the hair around them; the highlight direction runs outward from the whorl instead of flipping near the top. Upper locks share one rounded shading form, so crossing locks no longer step in brightness.
  - Lock roots start at uneven heights instead of in a straight edge. Warmer pigment: Honey Blonde no longer turns olive.
- **Refined v84 face (`VulvaGlRenderer.kt`)**
  - Softer, pinker blush, lighter nose-side and under-eye shading, less sheen on the nose, a neutral shadow under the fringe, brows with a soft arch and a shorter tail, fuller upper lashes, lip colour that fades sooner at the corners, and a single crease on the closed lid.
  - The Refined baseline and Original v84 heads keep their look.
- **Face proportions (`BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Slimmer nose and a shorter, rounder chin, applied with the Astra face option. The nose base stays low and the lips, eyes and neck join do not move: a longer upper lip over a short chin read as a muzzle. The nostril shading follows the shape.
- **Lower legs and back (`BlossomSdfBodyBuilder.kt`)**
  - Calf with separate inner and outer heads behind a straighter shin, narrowing earlier to the ankle; the bump where the Achilles tendon began is gone.
  - Shoulder blades and a softer spine line; the muscles beside the spine run down the small of the back and end above the pelvis.
  - On all fours the back is shaded in its free shape (`BlossomMattressContact.kt`). Points the table barely touched kept their flattened normals, which hid the shoulder blades and spine and left a pucker in the small of the back.
- **Hands (`BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`), with the Astra hands option**
  - The little finger joins the hand: the palm used to stop level with that finger's open first ring, which left a notch and a visible gap. The palm's two outer edges run straight into the index and little fingers.
  - Knuckles are gentle swellings instead of pinched rings. Fingernails are longer than wide, with a curved cuticle and a rounded free edge that follow the finger. Nail ridges are fainter on every variant.
- **Feet (`AstraFootContours.kt`, `BlossomSdfBodyBuilder.kt`, `BlossomUpperBodyBuilder.kt`)**
  - With the Astra feet option: the forefoot narrows to the sides of the big and little toes, so all five toes show; the hole beside the little toe is closed; the coarse facets around the ball of the foot are averaged out.
  - On all fours the ball of the foot rounds into the toes. Releasing the table contact used to overwrite the shaped soles there, and again after lying back down (`BlossomMattressContact.kt`, `VulvaGeometryBuilder.kt`); the shaping now goes back on after each swap.
  - On every variant: toe roots take the foot's own tone, so no darker rings remain where they join, and toenails are narrower with a curved cuticle.
- **Arms (`BlossomSdfBodyBuilder.kt`)**
  - Separate deltoid, biceps and triceps forms, a softer elbow, and a forearm that is fullest below the elbow and tapers evenly to the wrist.

---

## Version 112.0 (`versionCode = 112`)
**Date:** 2026-12-12

- **Heads picker (`BlossomHeadVariant.kt`, `BlossomHeadVariantPicker.kt`)**
  - New Beta Lab **Heads** tab with five heads: **Refined v84** (default), **Original v84** (frozen copy of v84 before the face work, `BlossomCraniofacialV84Original*.kt`), **v83**, **Legacy** (what *All off* gives) and **MakeHuman (new)**. All Original-head shading is gated so the two v84 heads render independently.
  - Orbit icon moved onto the viewport; the old spread chip was dropped.
- **MakeHuman head (`BlossomMakeHumanHead.kt`, `assets/heads/makehuman/`, `tools/makehuman/`)**
  - A realistic head built from the CC0 MakeHuman young-adult female base mesh, sized to Blossom's eyes, with a projected skin texture applied as relative detail over her skin tone, soft textured lashes and a neck joined at its base. Static for now (no blink or mouth yet). The Refined bob is fitted to it.
- **Refined v84 face, rounds 1–5 (`BlossomCraniofacialV84Builder.kt`, `...FeaturesBuilder.kt`, `VulvaGlRenderer.kt`)**
  - **Nose:** nasion and projecting nose, a bridge that blends into the cheeks, defined tip, alae and articulated nostrils, alar crease and build-time cavity occlusion. Round 5 traced the dark patches round the nostrils to SDF detail finer than the mesh can resolve, band-limited it, and narrowed the alar base (~31 → ~28.5 mm).
  - **Eyes:** lids seated on the eyes, varied lashes, converging gaze, crisper lid-contact shadow, tear meniscus and a deeper socket; the relaxed upper lid now covers ~2 mm of the iris (less staring). Blinks keep the outer-corner tissue in front of the eyeball.
  - **Midface:** cheekbone and malar eminence, lid-cheek junction, mild asymmetry, a rounder cheek apple and a shallower buccal hollow with no pinch in the outline.
  - **Lips and mouth:** real vermilion forms, commissures and modiolus, a curved mentolabial fold; round 5 made the lips look naturally unmade-up (about 18% less saturated, softer border, subtle uneven pigment, fine vertical texture, small localized moisture highlights) and the skin above the lip matte and smooth.
  - **Jaw and chin:** softer jaw outline, jaw-to-neck roll, and (round 5) a lower face that tapers to a smaller chin for a more feminine shape.
  - **Skin:** localized pigment, T-zone sheen map, pore density, thin-tissue translucency; the face shading now fades out under the jaw and the neck shares the face's skin lighting, removing the shading line at the mandible.
  - **Ears:** the pinna is seated on the real head surface with a forward-low concha.
  - **6.3 Astra pass:** jaw blended into a recessed chin, one resting lip curve shared by mesh and animation, refined eyelid contact, iris reflections, brows, skin and fringe under both lights.
- **Refined bob (`BlossomCraniofacialV84HairBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Sleek jaw-length bob with a straight, wispy fringe; uneven choppy hem, clumped ends, deeper layering, fine flyaways and a crown whorl. Round 5: card seams hidden (shading from a smooth spatial field instead of a per-card seed), the crown locks spiral and taper, and hair layers no longer collapse into each other over the ears.
- **Clit Rub (`BlossomClitoralRubTempo.kt`, `VulvaGeometryBuilder.kt`)**
  - Slow-to-fast tempo with fingertip pads that press and push the skin; the clitoral hood and labia tops now travel with the fingers, uncovering the glans at stroke extremes.
- **Butt plug (`BlossomButtPlugBuilder.kt`, `BlossomButtPlugDrag.kt`)**
  - Press and hold the base to drag it out and in, with draw-out travel, ring dilation round the bulb, and heart-rate and moan responses.
- **Spread:** one-hand V and two-hand spreads re-grip directly instead of returning to rest first.
- **Shader:** fragment shader part 3A split so each part fits the JVM string limit.

---

## Version 110.0 (`versionCode = 110`)
**Date:** 2026-12-10

- **v84 Face Realism & Adult Proportions (`BlossomCraniofacialV84Builder.kt`, `BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Reshaped the v84 craniofacial SDF to clearly adult proportions: smaller cranium relative to the face, longer midface and lower face, defined zygomatic arches, a mandible (ramus + body) and mentalis, subtle buccal hollows, and a cleaner submental line.
  - Adult nasal profile (longer dorsum, more tip projection, reshaped alae, repositioned nostril cavities), wider mouth (`LIP_HALF_W` 0.150 → 0.178) set forward on a maxillary arch, fuller vermilion, and a slightly lower upper lid with deeper crease and hooding.
  - Longer, more curled v84 lashes, with the open-mouth oval following the new lip width.
  - Shader: warmer, less bright sclera with stronger lid shadow and corner AO, a deeper supratarsal crease and lash-line shading, a more natural lip tone, and a head-only satin/specular sheen layer on v84 skin.
- **Softer Feminine Face (`BlossomCraniofacialV84Builder.kt`)**
  - Slimmer mandible with a rounded, non-flared jaw angle blended into the chin; gentle V taper along the jawline; narrower, shorter, rounder chin; fuller youthful cheeks (much subtler buccal hollow) and softer cheekbones.
  - Softer nose: slimmer bridge and root, smaller slightly upturned tip, compact alae, smoother tip/columella/alar blends; nostril cavities re-seated under the alae.
- **Hair Realism (`VulvaGlRenderer.kt`, `BlossomCraniofacialV84HairBuilder.kt`, v84 path only)**
  - Mid-scale strand clumps with soft shadowed valleys, lower-contrast (less aliased) fine strands, per-lock tone variation and lighter tips.
  - Stronger, tighter primary highlight band, broader hair-coloured secondary highlight, and subtle backlit tip translucency (locks and crown cap).
  - Piecey, staggered bang ends instead of a blunt hem; crown pole pinhole closed and the radial starburst at the crown faded out.
- **Oval Face, Rounder Nose, Softer Brows (`BlossomCraniofacialV84Builder.kt`, `VulvaGlRenderer.kt`)**
  - Lower face reshaped from a straight V taper to a soft oval: fuller lower cheeks, gentler facial-ovoid taper and a rounder submental/chin curve (front silhouette half-width now 0.456 / 0.418 / 0.368 / 0.328 / 0.270 at ly -0.40 / -0.45 / -0.50 / -0.55 / -0.60).
  - Rounder nose front-on: softer, slightly wider bridge, fuller round tip and alae with smoother blends.
  - Softer, gently arched brows (inner head ~0.02 below the arch instead of a steep rise) and slightly fuller brow hairs.
  - Eye spacing measured (intercanthal 1.13x eye width, inside the normal adult range) and left unchanged: the eye-socket topology is built around the current eye position.
- **Crown Wedge Fix (`BlossomCraniofacialV84HairBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Lock roots are now seated on the scalp via the same skull raycast as the crown cap (they were at a fixed crown height and floated above the lowered cranium, sticking up as a dark fin/wedge).
  - Every layer shares the same crown brightness near the roots (inner under-layers no longer show through as dark patches); inner-layer depth darkening is gentler.
  - Removed the airy overlay bang wisps whose noise-cut edges read as torn patches; strand texture and highlight are calmed near the roots.
- **Reference-Matched Face, Round 2 (`BlossomCraniofacialV84Builder.kt`, `BlossomCraniofacialV84FeaturesBuilder.kt`, `BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Profile depth matched to the reference renders: the orbits (eyeballs, lids and under-eye cheek together) sit further back and the lower face sits further forward, so the nose tip, lips and chin project ahead of the eyes (tip ~0.24, upper lip ~0.15, chin ~0.10 head-local ahead of the cornea). Implemented as smooth domain shifts of the head SDF; the projection cage, mouth interior and shader masks follow the same shifts.
  - Eyes: narrower adult aperture (upper lid over the top of the iris, lower lid touching it), lid-contact shadow, smaller pupil, muted iris, darker lash line and irregular natural lashes; the closed blink pose keeps the lower-lid margin outside the eyeball.
  - Nose: broader, softer bridge flowing out of the glabella; larger, rounder, more projected tip with blended alae.
  - Jaw and chin: soft oval jaw with a higher, tucked gonial angle (no square/flared angle); the mandible runs as one arc into a rounded chin with a mentolabial fold and a rounded underside, with fills so no groove isolates the chin.
  - Fuller, darker brows; rosier lips with a vermilion-border highlight; warmer, larger freckles.
  - Tests updated for the reference profile: nose tip window 0.880..0.940, upper lip 0.795..0.850, closed-lid cover sampled above the closing seam, neck-tilt slices kept below the longer chin, eye-loop centroid tolerance 0.045.
- **Face Shape From a 3D Reconstruction of the References (`BlossomFaceShapeField.kt`, `BlossomCraniofacialV84Builder.kt`, `BlossomCraniofacialV84FeaturesBuilder.kt`, `VulvaGlRenderer.kt`)**
  - A 3D head was reconstructed from the front and profile reference renders (Hunyuan3D-2mv), aligned to the v84 head by the reference landmarks (eyes, nose tip, nose base, lips, chin) and compared with the sculpt along horizontal rays from a vertical axis.
  - The smoothed difference is stored as a compact field (`BlossomFaceShapeField`) and applied as a horizontal domain warp of the head SDF, with the projection cage and mouth interior following it. Heights never change, so lid curves, the lip part and brow lines stay put.
  - Effect: broader, flatter-topped nose bridge and a wider, rounder tip; fuller cheeks beside the nose; a flatter, broader mouth front; a slightly narrower chin front. The midline profile, eyes, hairline, ears and neck join are kept as sculpted (the field fades to zero there).
  - Shader: the lip depth remap follows the lips' small forward move.
- **Recorded Voice Clips (`BlossomVoiceClips.kt`, `BlossomPeakAudioEngine.kt`, `assets/blossom_voice*/`)**
  - Blossom's hums, moans, climax and sighs now play real recorded clips instead of the synthesizer, sequenced on the same timeline (hums over 100 BPM, building moans through the 8 s pre-event, a full climax sequence at the leg-slam followed by cries and moans, then a come-down and sighs).
  - Default "Studio" set: 76 wordless clips by voice actress Jackie Calistahhh (CC BY 4.0, credited on the voice chip and in `assets/blossom_voice/CREDITS.txt`). Optional "Alt" set: 33 clips from CC0 recordings (`assets/blossom_voice_alt/`).
  - New voice-set chip next to "Voice: On" cycles Studio ("Voice by Jackie Calistahhh") -> Alt ("Voice: Alt (CC0)") -> Mix (Alt voice for hums, build-up and sighs; Studio voice for the climax); the synthesizer remains as a fallback if a set's assets are missing.
  - The engine now fades out over ~60 ms when stopping or changing phase instead of cutting, and lets a finished clip play out before releasing the track.
- **Tests (`BlossomVoiceClipsTest.kt`)**
  - Both sets load and decode fully, every phase has clips (with fallbacks for the Alt set), clips are clean and unclipped, the Studio set ships its credits, and the leg-slam opens on a multi-second climax sequence.
- **Defaults (`BlossomViewportSessionState.kt`)**
  - The v84 head (`betaV84CraniofacialSdf`) is now ON by default; v83 remains the fallback when toggled OFF.
- **Tests (`BlossomV84CraniofacialGeometryTest.kt`)**
  - Session-default assertion updated for v84 ON by default.
  - Widened the nose-tip projection window (0.845..0.895) and the upper-lip Z window (0.740..0.785) for the adult profile. All other v84 geometry, blink, sclera and topology checks pass unchanged.

---

## Versions 39.0 – 84.0
**Dates:** 2026-11-28 – 2026-12-09 (summarised from the commit history; these versions had no individual changelog entries)

- **Talk to Blossom (alpha) (`data/ai/`, `BlossomTalkOverlay.kt`):** in-character chat that drives emotions and physical actions on the live rig, with touch persistence and per-turn context filtering. Moved from Firebase GenAI to OpenAI (user-entered key, encrypted with an Android Keystore key), then added Gemini through Firebase AI Logic with App Check.
- **Rig and body:** expressive arm poses, leg extension and chest-rest animations, an upper-thigh hip pivot, proximal medial thigh volume and kinematics, clean SDF thigh-pelvis ownership, pelvic-thigh seam and inferomedial gluteal coupling, a distributed gluteal rig (v66), and gluteal and knee SDF refinements (v61–v68). Many of these changes carry dedicated audit tests (`BlossomV51…V71*AuditTest.kt`).
- **Face and hair (v71–v84):** overhauled face and hair models, then the v84 craniofacial-cervical SDF system with a tapered almond eyelid aperture, Milestone 2 facial features and improved blink mechanics.
- **Clit Rub, Butt plug and voice audio:** isolated vocal audio, the first clitoral rub and butt plug interactions, HR-scaled climax exclamations, and removal of the heavy-breathing SFX.
- **Bra:** fitted 3D lingerie bra accessory (`BlossomBraBuilder.kt`).
- **CI:** GitHub Actions workflow that tests and builds the APK (Java 21 for Robolectric SDK 36).

---

## Version 38.0 (`versionCode = 38`)
**Date:** 2026-11-28

- **Removed "Smooth Buttock Underside" Option (`BlossomSdfBodyBuilder.kt`, `VulvaGeometryBuilder.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Disabled and completely removed the `betaV36SmoothButtockUnderside` (*"Smooth buttock underside"*) Beta toggle and its SDF/material branches, keeping the cleaner v35.0 posterior pelvic-basin rounding as the baseline buttock contour.
- **Tuned Realism Defaults (`InteractiveVulva3DCanvas.kt`, `BlossomViewportSessionState.kt`, `VulvaGeometryBuilder.kt`)**
  - Raised default **Vulva elastic resistance** (`VULVA_ELASTIC_DEFAULT_RESISTANCE`) from `50%` to **`57%`** (`0.43` max spread).
  - Set default **Peak wetness intensity** (`betaV3PeakWetnessIntensityState`) from `100%` to **`37%`** (`0.37f`).
  - Increased **Clitoral glans arousal swelling** during pre-event & climax from `+20%` to **`+27%`** (`1.0x -> 1.27x`, gradually returning to baseline over ~30s afterward).
- **Consolidated Beta Lab Behind Settings (`InteractiveVulva3DCanvas.kt`, `strings.xml`)**
  - Moved all Vulva, Life, and Life+ Beta toggles and sliders (except **Show heart rate (BPM)**) behind **Settings → Show Extra Beta Options**, while preserving all active default values (`ON`, `30%` sheen, `53%` rounder vaginal opening, `37%` peak wetness intensity, `57%` elastic resistance, etc.). When *Show Extra Beta Options* is OFF, opening the Beta Lab menu displays only the Heart Rate counter toggle cleanly without empty tabs or an accidental *All off* reset button.

---

## Version 37.0 (`versionCode = 37`)
**Date:** 2026-11-28

- **Fixed Compounding Thigh/Body Deformation When Toggling Pelvis/Buttock Beta Options While Posed (`BlossomSdfBodyBuilder.kt`, `BlossomUpperBodyBuilder.kt`, `BlossomGeometryUnitTest.kt`)**
  - Fixed a severe skin-cache corruption bug in `applyPelvisBetaRefinements()` where toggling **Smooth buttock underside** (or any pelvis/buttock/seam Beta option) while Blossom's legs or glutes were spread/posed copied live posed thigh vertices (`y > -1.50f`) back into `legCache.bodyBasePosNorm` and `gluteCache.bodyRestPosNorm`, causing her upper thighs to compound-stretch outward on every toggle with a sharp slice at `y = -1.50f`.
  - Restricted `applyPelvisBetaRefinements()` cache syncing strictly to vertices actually owned by `pelvisCache.bodyVertIndices` (freshly written in exact unposed rest state), ensured Seam A 1-ring boundary smoothing always reads immutable unposed rest positions for any neighbor outside `pelvisCache`, and added the matching defensive ownership guard to `applyNeckSeamBeta()` for `headRigCache.neckRestPosNorm`.
  - Added regression test `v37TogglePelvisAndNeckBetaWhilePosedMustNeverCompoundDeform` verifying 10× repeated ON/OFF toggles across both 2-bone IK and legacy leg rigs while legs, glutes, and head are posed produce zero drift or compounding deformation.

---

## Version 36.0 (`versionCode = 36`)
**Date:** 2026-11-28

- **Updated Default Vulva Beta Sliders (`BlossomViewportSessionState.kt`)**
  - Set default **Inner tissue sheen** (`betaV3InnerTissueSheenStrengthState`) to **`30%`** (`0.30f`) and default **Rounder vaginal opening** (`betaV3IntroitusRoundnessState`) to **`53%`** (`0.53f`), preserving `0f` reset on *All off* and `0f` default on `VulvaDeformationState`.
- **Dramatically Ramped-Up Soaking & Dripping Peak Wetness (~3× Stronger) (`InteractiveVulva3DCanvas.kt`, `VulvaGlRenderer.kt`)**
  - Upgraded `computeArousalWetness()` with a dramatic concave pre-event surge (`~53%` by 2s, `~83%` by 4s, `100%` by 8s), holding at maximum throughout the 16s main event and returning smoothly over ~30s afterward.
  - Upgraded the Pass A arousal wetness shader to ~3× stronger soaking/dripping realism: deeper optical wet darkening of fluid-saturated mucosa, multi-scale dielectric liquid clear-coat (broad slick glaze + mid viscous gloss + razor-sharp mirror wet glints + bright grazing Fresnel), lush posterior-fourchette pooling meniscus, natural wet midline runoff onto the upper perineum, and 4 staggered slow gravity-driven cohesive lubricant trails, strictly scaled by the *Peak wetness intensity* slider with zero dry-skin spill.
- **Clitoral Glans Physiological Swelling (+20%) (`VulvaGeometryBuilder.kt`)**
  - Swells `glansMesh` smoothly by **~20%** (`1.0x -> 1.20x`) during the 8s pre-event, holds swollen through the 16s main event, and returns gradually over ~30s afterward (driven by physiological `arousalWetness`, anchored cleanly on the vestibule with subtle engorgement sheen/color and lightweight glans-only mesh refresh).
- **Pre-Event & Main-Event Anatomical Toe Scrunching (`BlossomSdfBodyBuilder.kt`, `BlossomLegIkRig.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added shared anatomical MTP/IP plantarflexion toe scrunching (`applyToeScrunchOrWiggle`) across both 2-bone IK and legacy leg paths: arches PIP knuckles upward while curling distal toe tips strongly backward/downward with matching normal tilt, mattress floor clearance, and 100% flush synced toenails.
  - Added `computePreEventToeScrunchTargets()` and `buildPeakToeScrunchEvents()` driving a deep pre-climax toe curl right before the main event and eye-closure-cadence sustained & spaced scrunches (initial ~2.6–4.1s hold + spaced 650–1570ms curls with slight L/R stagger, independent of `eyeBlink`) during the 16s peak event.
- **Three New Beta-Gated Anatomical Refinements (`BlossomSdfBodyBuilder.kt`, `BlossomArmIkRig.kt`, `BlossomUpperBodyBuilder.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - **Smooth buttock underside (`betaV36SmoothButtockUnderside`, Tab 0 `Vulva`, ON by default)**: Releases the mattress-plane blend beneath the lower cheek apex, shapes each cheek's exposed underside into a smooth convex arc turning gradually into the upper hamstring, curves the gluteal-to-thigh bridge, and moves the soft infragluteal crease slightly lower/anterior while preserving the central cleft, stable cushion contact, anterior vulva patch, Seam A/B/D, and v34 1.10 leg proportions. Foot-end Z-buffer flat-run measurements (`Yaw = 0°, Pitch = -60°, Zoom = 0.36`, Spread pose): L **`36.8% (25px) -> 7.2% (5px)`**, R **`42.6% (29px) -> 5.6% (4px)`** (with similar reductions at `Pitch = -72°/-48°/-36°`, wide-spread, relaxed, and mirrored oblique `Yaw = ±28°`).
  - **Relaxed held hands (`betaRealismRelaxedHands`, Tab 2 `Life+`, ON by default)**: Keeps working contact fingertips (thumb, index, middle) identically anchored during *"Ask Blossom to Spread"* while giving free fingers (ring, pinky) a gentler progressive cascade curl and softening the straight palm outline near the knuckle row, with attached roots, stable nails, and positive inter-finger clearance across rest, entry, hold, and release.
  - **Soft resting eyelids (`betaRealismSoftRestingEyes`, Tab 2 `Life+`, ON by default)**: Adds subtle neutral upper-lid overlap over the top of the iris composed cleanly into `effBlinkL/R` so the upper lid margin, 3D upper eyelashes (`blossomEyelashesMesh`), and visible eye aperture stay locked together across neutral, look-up, look-down, and full blink.

---

## Version 35.0 (`versionCode = 35`)
**Date:** 2026-11-27

- **Rounder Vaginal Opening Enabled by Default at 54% (`BlossomViewportSessionState.kt`)**
  - Set `betaV3IntroitusRoundnessState` (*"Rounder vaginal opening"*) to default ON at **`54%`** (`0.54f`) in `BlossomViewportSessionState`, while preserving `0f` reset behavior in `disableAllBetaToggles()` and `0f` default on `VulvaDeformationState` for isolated baseline geometry comparisons.
- **Noticeably Wetter Viscous Peak Lubrication, Subtle Slow Vestibule Trickle & "Peak Wetness Intensity" Beta Slider (`VulvaGlRenderer.kt`, `VulvaGeometryBuilder.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added an independent **`Peak wetness intensity`** slider (`0–100%`, default **`100%`**, reset to `0%` on *All off*) in Beta Lab Tab 0 (`Vulva`) that scales the automatic peak wetness lifecycle (8s pre-event ramp -> 16s peak max -> ~30s post-event decay).
  - Upgraded the Pass A mucosal wetness shader with a dedicated high-IOR dielectric clear-coat liquid layer (`viscousClearCoat` + neutral colorless grazing `viscousFresnel`) that rises cleanly above the `90%` *Inner tissue sheen* baseline without washing out folds, paired with warm optical wet darkening of hydrated mucosa, cohesive fluid-film thickness ripples, lower-vestibule/fossa-navicularis pooling, and two delicate, slow gravity-driven cohesive lubricant trails drifting gently from the lower introitus toward the posterior fourchette at elevated wetness (`arousalWet > 0.24`), driven by a continuous render-thread `arousalTricklePhase` clock (`uBetaV3SheenWetness.z`) with zero dry-skin spill and zero mesh rebuild overhead.
- **Eliminated Stepped Two-Shelf Buttock Underside Silhouette (`BlossomSdfBodyBuilder.kt`, `BlossomGeometryUnitTest.kt`)**
  - Diagnosed the exact resting and spread-pose final posed mesh via off-axis software Z-buffer projection (`yaw = 86°/96°/104°/-96°, pitch = -22°..-28°`) with left (`-X`) vs. right (`+X`) attribution, identifying the flat lower-posterior cap of `dTorso` sliced against `matPlane` as the source of the squared near/far double-shelf corner (`maxCorner = 4..7px`).
  - Added 3D posterior-only pelvic-basin rounding (`outsidePatchRim` protecting the anterior vulva patch & Seam A/B rim 100%, curving the lower-posterior and lateral underside smoothly off `matPlane`), refined `dGlute` and `dGluteBridge`, and preserved a soft natural infragluteal fold fading smoothly toward the outer thigh while keeping v34.0 hip/knee/ankle/heel positions, `1.10` femur-to-shin proportions, and peak squeeze timing untouched.
  - Verified via JVM Z-buffer projection (`maxCorner` reduced from `4..7px` -> `1..2px` across `yaw = 86°/96°/104°`, exact mirror symmetry at `yaw = -96°`, rest and spread poses, and `betaSoftButtockTable` ON/OFF) alongside full Seam A/B, Beta 2, and 2-bone IK regression tests.

---

## Version 34.0 (`versionCode = 34`)
**Date:** 2026-11-27

- **Inner Tissue Sheen Enabled by Default at 90% (`BlossomViewportSessionState.kt`)**
  - Set `betaV3InnerTissueSheenStrengthState` to default ON at **`90%`** (`0.90f`) in `BlossomViewportSessionState`, while preserving `0f` reset behavior in `disableAllBetaToggles()` and `0f` default on `VulvaDeformationState` for isolated baseline geometry comparisons.
- **Replaced Vaginal Opening Rim Slider with "Rounder Vaginal Opening" Beta Slider (0–100%, Default 0%) (`VulvaGeometryBuilder.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Replaced `betaV3IntroitusRimProminence` with `betaV3IntroitusRoundness` (*"Rounder vaginal opening"*, 0–100%, default `0%`) in Beta Lab Tab 0 (`Vulva`).
  - Bit-identical to baseline at `0%`; smoothly widens horizontally and shortens vertically toward a natural circular orifice inside the exposed vestibule (`Spread` aspect ratio `2.09 -> 1.40 -> 0.97`, `Relaxed` `4.88 -> 3.00 -> 1.75` from `0% -> 50% -> 100%`), clamped safely to `vestHalfW * 0.78f` with a smooth upper-Y fade below the clitoral glans so the glans, body, upper arch, and vaginal canal depth (`dCanal = 0.000000`) remain unaffected and non-inverting.
- **Revised 1.10 Femur-to-Shin Leg Proportions, Shared Bind-Leg Joints & Smooth Buttock-to-Upper-Thigh Transition (`BlossomSdfBodyBuilder.kt`, `BlossomLegIkRig.kt`, `VulvaGlRenderer.kt`, `BlossomTouchHitResolver.kt`)**
  - Fixed hip socket `H = (1.12000, 0.26000, -0.22000)`, resting ankle `A = (1.68000, -4.24000, -0.94000)`, heel `(1.68000, -4.06000, -1.14000)`, total limb length `6.55247`, and the original `+Z` knee bend plane while updating femur-to-shin ratio to **`1.10`** (`L1 = 3.43225`, `L2 = 3.12022`, mirrored +X bind knee `K = (1.88425, -2.51391, 1.65127)`).
  - Unified all bind-leg consumers (`BlossomSdfBodyBuilder`, `BlossomLegIkRig`, Pass A dynamic kneecap shader in `VulvaGlRenderer`, and `BlossomTouchHitResolver`) onto a single shared bind-joint definition (`HIP_PIVOT_*`, `KNEE_BIND_*`, `ANKLE_BIND_*`, `HEEL_BIND_*`), repositioning the patella, patellar tendon, calf belly perpendicular vector, Achilles tendon, and popliteal/knee material accents onto the new knee.
  - Resculpted the posterior buttock-to-upper-thigh transition in the femur's orthonormal local frame, removing the projecting lower-buttock shelf while retaining a soft infragluteal fold and adding upper-third hamstring and outer-thigh fullness without widening the knee (`kneeWidth = 0.993`) or shifting inner contact surfaces (`V34_SIDE_PROFILE` smooth slope across `y = -0.80..-1.95`).
  - Refined posterior upper-thigh weighting (`postThighDz` outside `collarDist3d <= 1.05f`), calibrated 5-station opposite-leg contact radii (`0.72..0.50`), and added a thigh mattress-floor clamp (`mattressSurfaceZ(y) + 0.005`), keeping upper-thigh motion fluid from the hip (`Back_u25 = 23.6%`, `Outer_u25 = 19.2%`, `Back_u40 = 42.3%`, `Outer_u40 = 37.5%` of knee travel) with `±0.0000` bone length error, `0.0000/0.0000` heel drift, `+0.0456` positive `meshSep` at max squeeze, `0/0` inner-thigh foldover, `0/4077` inverted outer-thigh triangles, `0.000000` Seam D collar drift, and `0` shared arm/leg vertices.

---

## Version 33.0 (`versionCode = 33`)
**Date:** 2026-11-27

- **All Established Beta Toggles Enabled by Default (Except Heart Rate HUD) (`BlossomViewportSessionState.kt`)**
  - Enabled all existing v27–v32 Beta Lab realism, physiological, and vulva blend toggles by default in `BlossomViewportSessionState`, keeping `betaLife2ShowHeartRate` (`Heart rate`) OFF by default and initializing the two new v33.0 Vulva Beta sliders at `0%`.
- **Post-Climax Deep Heavy Recovery Sighs (`VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Extended post-peak recovery into 3–4 slow, heavy sighs (`~0.135–0.175 Hz`) while Blossom's heart rate drops from `152 BPM` toward baseline, with deeper ribcage expansion/release synchronized with soft shoulder heave/drop and gentle parted-lip exhales.
- **Dynamic Arousal Wetness Across the Peak Event (`BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`, `VulvaGlRenderer.kt`)**
  - Added `computeArousalWetness()` driving localized mucosal hydration steadily from baseline to maximum (`1.0`) during the 8s pre-event, holding maximum throughout the 16s main event, and smoothly decaying back to baseline over **~30 seconds** (`30_000 ms`) afterward.
  - Strictly localized to moist vulvar mucosa (`blossomVulvaPatchMesh` vestibule/introitus/labia minora and inward-facing `labiaHoodArchMesh`), leaving surrounding pubic/thigh skin, outer labia majora, and the hood–mons blend untouched.
- **Two New Independent Vulva Beta Sliders (0–100%, Default 0%) (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - **Inner tissue sheen (`betaV3InnerTissueSheenStrength`)**: Bit-identical at `0%`; above `0%`, lifts and broadens soft moist specular reflection strictly on vestibule mucosa (`blossomVulvaPatchMesh`) and inward-facing `labiaHoodArchMesh` with fold-height/AO modulation and highlight-shoulder compression, excluding `glansMesh`, outer skin, and the hood–mons blend.
  - **Vaginal opening rim prominence (`betaV3IntroitusRimProminence`)**: Bit-identical at `0%`; builds gently asymmetric fleshy caruncle lobes along the lower and lower-lateral introitus margin (`coronaRing`), strictly below the urethral meatus (`dMeatus = 0.000000`) and outside the recessed vaginal canal (`dCanal = 0.000000`), stable across relaxed and spread poses.
- **Length-Preserving 2-Bone IK Leg Rig, Planted-Heel Contact & Opposite-Leg Soft-Tissue Contact (`BlossomLegIkRig.kt`, `BlossomSdfBodyBuilder.kt`, `VulvaGeometryBuilder.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Upgraded *"Hip-anchored thigh swing"* (`betaRealismHipThighSwing`) to an analytical 2-bone IK leg solver preserving exact authored femur (`2.9662`) and shin (`3.5863`) lengths (`±0.0000` error across all poses), Rodrigues minimal-twist femur transport, stable `+Z` knee bend plane, and unified C1-smooth hip-socket weighting preserving Seam D (`0.000000` pelvic collar drift, `0/0` inner-thigh foldover, `0/4288` inverted outer-thigh triangles).
  - Added stateful `PlantedHeelTracker` locking cushion-space heels and feet cleanly during planted pulses (`0.0003` surface heel drift / `0.000000` analytical anchor drift under tremor vs `0.0929 / 0.0819` legacy OFF) with zero-snap handoff (`releaseSnap = 0.00000`) into whole-leg sweeps, and fixed `includeToesAndNails = legsChanged` so toes and toenails stay in exact lockstep with the solved foot frame.
  - Added 5-station tapered opposite-leg contact proxies along posed femurs with smooth approach deceleration, asymmetric lead/trail sharing, tremor routed into knee targets before contact constraints, and localized inner-thigh soft-tissue compression (`+0.0544` proxy / `+0.0185` mesh separation at max squeeze `-0.84 / -1.12`).

---

## Version 32.0 (`versionCode = 32`)
**Date:** 2026-11-27

- **Sculpted Bilateral 3D Anatomical Ears (`BlossomUpperBodyBuilder.kt`)**
  - Added bilateral 3D sculpted anatomical ears (`EAR_COLS = 28, EAR_ROWS = 24`, 672 vertices/ear, 100% verified outward CCW winding & exact mirror symmetry) directly inside `blossomHeadMesh` (`14,304` total vertices), modeling curled helix rim, scapha trench, antihelix ridge, recessed concha bowl, anterior tragus, rounded earlobe, and soft warm fold AO.
  - Ears rigidly follow head turn, pitch, and roll (`applyHeadTurn`), reconstruct cleanly under `uInvHeadMatrix` for head-locked facial shading, and remain fully compatible with `applyNeckSeamBeta`.
- **Eliminated Side-Profile Post-Auricular Hair Ridge & Scalp Sliver (`BlossomUpperBodyBuilder.kt`)**
  - Eliminated stacked azimuthal derivatives in `buildBlossomHairMesh()` Part A behind the ear (`rearNapeMask = smoothStep(0.48, 1.00, -cosP)`, `trueNapeMask = smoothStep(0.62, 1.00, -cosP)`, gentle over-ear arch relief, confined rear-nape `pillowFan`, and subtle `sideHemTuck`), cutting side-profile radial step (`0.0315`) and vertical hem drop (`0.1177`) while preserving zero under-jaw shell intrusions.
  - Tucked mid-ear bob side locks softly behind the sculpted ear helix and broadened post-auricular nape locks to seal the back-of-ear contour.
- **Calmer Post-Hold Peak Blink Cadence with Expressive Long Blinks (`InteractiveVulva3DCanvas.kt`)**
  - Preserved the initial 4-second sustained eye closure (`PEAK_EYELID_CLOSE_DURATION_MS = 4_000L`) and idle blinking unchanged.
  - Added `buildPostHoldPeakBlinkEvents()` cutting post-hold peak blink frequency by ~60% (averaging `5.9` calm, unhurried blinks over the remaining ~11.6s instead of rapid double/triple flutter bursts) and scheduling 2–3 well-spaced **"long blinks"** holding eyes shut for **500–1500 ms** before reopening.
- **Press-and-Hold Lower Mouth / Chin Jaw Drag (`BlossomTouchHitResolver.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added `evaluateLowerMouthChinHit()` projecting Blossom's posed lower mouth/chin via `transformHeadPoint()` and wired a 280 ms stationary press-and-hold gesture in Touch Tissue mode (`!isOrbitMode`).
  - Holding on Blossom's lower mouth/chin triggers a tactile confirmation pulse and lets you pull down to open her mouth (staying open when released, persisted in `BlossomViewportSessionState.manualMouthOpen`, and resetting on *"Release Pose"*) or hold and pull up to shut it — while immediate touch-and-drag head turning/pitching remains completely unaffected.
- **Rigging Fix #1 — Finger Roots Stay Locked to Moving Palms (`BlossomUpperBodyBuilder.kt`)**
  - Fixed `updateArticulatedPalmsMesh()` skipping palm updates whenever `poseProgress <= 0.0001f` even though `isActivePose` was true during resting-arm micro-shifts and finger micro-curls (which moved fingers away from frozen palms at 152 BPM).
  - Added gentle proximal root-cap tuck (`rootCapTuck`) in `fingerRadiusProfile()` so all 5 fingers' buried `r = 0` root rings stay cleanly inside the palm shell (`rootMinAx = 2.148` vs `palmMinAx = 2.081`) while keeping full knuckle-web emergence, nail tracking, and self-spread hand contact.
- **Rigging Fix #2 — Eliminated Sharp Outer Upper-Thigh Corner During Hard Inward Squeeze (`BlossomSdfBodyBuilder.kt`, `BlossomArmIkRig.kt`)**
  - Replaced the oversized `y > -0.72 && ax > 1.82 && z < -0.35` arm exclusion box in `buildLegSkinCache()` (which inadvertently excluded 72 outer upper-thigh vertices and caused a sharp frozen outward corner beside the resting hand whenever `betaRealismHipThighSwing` was ON during hard inward slams) with a shared, tighter resting forearm/wrist/palm envelope (`isRestingHandOrDistalForearm`: `y in -0.50..0.44 && ax > 2.04 && z < -0.66`) mirrored identically in `evaluateArmVsTorsoWeight()` and `BlossomArmIkRig.buildArmSkinCache()`.
  - Verified 0 shared arm/leg vertices, 0 resting arm/wrist movement during leg slams, smooth outer upper-thigh contour (`maxSecondDiff = 0.0239` ON / `0.0368` OFF), 0 inverted outer- or inner-thigh triangles, rigid 3D pelvic collar / Seam D pinning, and grounded feet.

---

## Version 30.0 (`versionCode = 30`)
**Date:** 2026-11-26

- **Eliminated Under-Jaw Hair Cap Shell Flaps (`BlossomUpperBodyBuilder.kt`)**
  - Fixed `buildBlossomHairMesh()` Part A (base hair cap) where lateral `maxTheta` wrapped past the head equator (`0.75–0.85 * PI`), causing `sin(theta)` to shrink inward underneath Blossom's jawline and create two concave shell flaps beside her neck.
  - Restricted deep downward cap wrap strictly to the rear occiput/nape (`rearNapeMask = smoothStep(0.50, 0.90, -cosP)`), trimmed lateral sides cleanly behind the ears (`lateralJawTrim`), added an outward rear-nape pillow drape profile (`drapeSinX`) with mattress floor clamping, and preserved both the arched parted forehead hairline and outward CCW winding.
- **Restored Visible Head-Locked Freckles & Balanced Lip Micro-Detail (`VulvaGlRenderer.kt`)**
  - Tuned `betaRealismFacialMicro` (*Lip, brow & freckle detail*) in Pass A so head-locked freckles across the nose bridge and upper cheeks are clearly visible and natural (~68% of v28 strength) rather than washed out, and moderately boosted organic non-periodic lip texture, crease AO, center rose warmth, and hydrated lower-lip satin sheen without reintroducing barcode stripes.
- **New Beta Toggle — Hip-Anchored Thigh Swing (`BlossomSdfBodyBuilder.kt`, `VulvaGeometryBuilder.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added an OFF-by-default *"Hip-anchored thigh swing"* (`betaRealismHipThighSwing`) toggle in Tab 2 (`Life+`) under *Visual realism (v27–v30 Beta)*, backed by dual zero-rebuild weight arrays in `LegSkinCache` so toggling ON/OFF switches live at 60 FPS and reverts bit-identically when OFF.
  - Distributes both hip-socket spread rotation and planted-knee lateral displacement linearly along the femur about the authored hip pivot (`HIP_PIVOT_AX = 1.12, HIP_PIVOT_Y = 0.26, HIP_PIVOT_Z = -0.22`) with a soft pelvic attachment and bounded medial-to-femur transition (`lateralFemurFactor = smoothStep(0.76, 1.44, ax)`), raising quarter-thigh travel across wide-to-first-squeeze from `3.3%` → `20.9%` on the femur centerline (`5.6%` → `26.0%` outer thigh, `7.2%` → `22.1%` anterior thigh) and mid-thigh from `45.6%` → `49.9%` while preserving exact knee travel (`1.9849` → `1.9849`), planted feet, v29 3D pelvic collar pinning, Seam D, and zero upper-inner-thigh foldover across hard squeezes, asymmetric returns, and manual spreads.

---

## Version 29.0 (`versionCode = 29`)
**Date:** 2026-11-26

- **Head-Locked Facial & Hair Procedural Textures (`BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Added `BlossomUpperBodyBuilder.computeInverseHeadMatrix()` computing the exact column-major 4×4 inverse of `applyHeadTurn`'s rigid head transform (`T(pivot) * Rz * Ry * Rx * T(-pivot)`), uploaded per-draw as `uInvHeadMatrix` for head, hair, hair-wisps, eye, and eyelash meshes.
  - Evaluates `vRestPos = (uModel * (uInvHeadMatrix * vec4(aPos, 1.0))).xyz` in `VERTEX_SHADER` (and switched legacy Pass D hair and Pass C iris noise from `vWorldPos` to `vRestPos`), completely eliminating world-space texture swimming on freckles, eyebrows, lip detail, hairline shadows, iris fibers, and hair strands whenever Blossom's head turns or nods.
- **Improved Base Hair Silhouette, Reduced Hair Reflectivity & Refined Base + Beta Facial Detail (`BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - **Base Hair Geometry**: Replaced the ruler-straight horizontal forehead bangs edge in `buildBlossomHairMesh()` with a softly arched right-of-center parted hairline, and reshaped the 20 side and nape locks into a wider, overlapping curved bob curtain with gentler hem taper so the bob no longer breaks into spiky triangular wedges beside her chin. Tightened `blossomHairWispsMesh` Tiers 3–5 to hug the cohesive bob silhouette.
  - **Restrained Hair Sheen**: Significantly dialed back Pass D & Pass F specular and rim-halo reflectivity and replaced white-tinted specular highlights with warm hair-toned sheen so hair looks natural and silky rather than metallic/silvery.
  - **Natural Base Lips & Refined `betaRealismFacialMicro`**: Enriched base lips (both `faceMucosa` in `buildBlossomHeadMesh` and `facialLipTone` in Pass A) from pale beige to soft, healthy muted rose. Replaced periodic vertical barcode lip stripes with ultra-subtle organic non-periodic micro-texture, dialed freckles back ~65% into soft organic clusters, and softened eyebrow hair strokes.
- **Removed Retired Visual Realism Toggles (`VulvaGeometryBuilder.kt`, `BlossomViewportSessionState.kt`, `VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Completely removed `betaRealismSkinDetail` (*Skin micro-detail & SSS*) and `betaRealismStudioLighting` (*Studio rim & cushion bounce*) from state, Beta Lab UI, renderer uniforms, shaders, and tests.
- **New Vulva Beta Option #9 — Upper Hood–Mons Color Blend (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added an independent **OFF-by-default** toggle + 0–100% strength slider (`betaV3HoodMonsUpperBlend` / `betaV3HoodMonsUpperStrength`, `75%` default, always visible in Tab 0 `Vulva` right below Option #8).
  - Targets the triangular rose-brown patch (center + both lateral shoulders) immediately above the exposed glans and below the pubic hair, anchored to hood/anterior commissure landmarks so it tracks `hoodRetract`. Smoothly blends base albedo across both `blossomVulvaPatchMesh` and dorsal `labiaHoodArchMesh` toward surrounding mons skin across all skin tones without suppressing high-mucosa upper patch vertices, while strictly excluding `glansMesh`, the inner preputial rim, and the lower vestibular floor, and preserving micro-relief, fold AO, and wetness.
- **Fixed Bilateral Upper-Inner-Thigh Fold & Bind-Pose Pelvic Shading Guard During Peak Leg Animation (`BlossomSdfBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Replaced the 2D `(x, y)` `ovalR` exclusion and `patchGuard` in `BlossomSdfBodyBuilder.buildLegSkinCache()` with a 3D anterior pelvic collar distance (`collarSurfaceZ = 0.56`, `collarDzNorm = max(0, z - collarSurfaceZ) / 0.30`, `collarDist3d = sqrt(ovalR^2 + collarDzNorm^2)`), pinning actual pelvic collar vertices (`collarDist3d <= 1.05`) and feathering smoothly across the groin crease (`1.05..1.68`, with gentler proximal femur ramps `femRamp 0.10..0.54` and `thighRamp 0.18..0.94`) while freeing forward inner-thigh vertices (e.g. `(±0.808, -0.410, 0.959)`) consistently for both spread (`w`) and planted-knee (`kw`) weights — eliminating bilateral upper-inner-thigh mesh foldover/inversion during hard inward squeezes with zero Seam D bridge leakage.
  - Updated Pass A `pelvicSkinZone`, `pelvicRegionMask`, and `pelvicFinishMask` to evaluate in unposed bind-pose coordinates (`pelvicCoord`) with a bind-depth guard (`pelvicBindZGuard = 1.0 - smoothstep(0.42, 0.68, bindPos.z)` on `blossomBodyMesh`), preventing squeezed forward thighs from triggering pelvic-region shading transitions or `hipCreaseZone` attenuation bands.

---

## Version 28.0 (`versionCode = 28`)
**Date:** 2026-11-26

- **Fixed Leg-Locked Dynamic Thigh/Hip Creases & Kneecaps (`VulvaGlRenderer.kt`)**
  - Fixed a confirmed coordinate-space issue in `betaRealismDynamicCreases`: because `BlossomSdfBodyBuilder.applyLegSpread()` writes already-posed thigh coordinates into `blossomBodyMesh`, evaluating inguinal/hip-flexion creases and patella landmarks in `vRestPos` left them stationary in world space while Blossom's legs swept and squeezed during the HR peak animation.
  - Bound `bodyBindHoleVboId` (`aBodyBindHole`) unconditionally for `blossomBodyMesh` (while keeping Seam D pelvic hole discard strictly gated by `uBetaSmoothBodyHole`) and reconstructed true unposed bind-pose coordinates `bindPos` in Pass A so hip-flexion creases, kneecap (patella) contours (centered at true rest knee `(1.80, -1.86, 1.78)`), and leg skin undertones now track 100% locked to her moving thighs and knees.
- **New Vulva Beta Option #8 — Clitoral Hood–Mons Skin Blend (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `BlossomViewportSessionState.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added an independent **OFF-by-default** toggle + strength slider (`betaV3HoodMonsBlend` / `betaV3HoodMonsStrength`, remembers `75%` default) directly visible in Tab 0 (`Vulva`) even when *"Show Extra Beta Options"* is unchecked.
  - Smoothly harmonizes dorsal/outer clitoral hood pigmentation, mucosal tint, and Seam F shade darkening into surrounding natural mons pubis skin across all skin-tone presets, while guarding the glistening inner preputial edge, lower inner labia, and clitoral glans.
- **Significantly Upgraded Subsurface Scattering (`betaRealismSkinDetail`) & Spectacular Layered Hair (`betaRealismLayeredHair`)**
  - **Subsurface Scattering (`VulvaGlRenderer.kt`)**: Replaced the overly subtle v27.0 SSS nudge with visibly stronger red-channel RGB wrap, skin-adaptive coral-hemoglobin shadow-terminator scattering, backlit + grazing thin-tissue translucency (ears, nose tip, hands/fingers, curved body rims), warmer cavity AO bounce exponents, and subtle pore specular breakup — strictly masked outside the vulva via `bodyRealismMask`.
  - **Spectacular Layered Hair (`BlossomUpperBodyBuilder.kt`, `VulvaGlRenderer.kt`)**: Expanded `blossomHairWispsMesh` from 26 sparse ribbons to **62 sculpted, S-waved multi-tier volumetric lock cards & backlit flyaway strands** (`6,944` verts across crown root-lift, curtain bangs/baby hairs, staggered cheekbone/jaw face-framing locks, pillow-fanned nape locks, and airy sunlit flyaway halos; verified outward CCW winding & mattress floor clamp), added a natural right-of-center **scalp part line** with root shadow and deep macro lock-clump valleys on `blossomHairMesh`, and upgraded both Pass D and Pass F to **Kajiya-Kay dual-lobe anisotropic specular (`sin(T, H)`)** with a sharp root-shifted neutral-gold primary R-lobe, a glowing pigment-tinted tip-shifted TRT secondary lobe, and staggered needle-tapered strand tips.
- **3 New Photorealistic Visual Realism Beta Toggles in `Life+` (All OFF by Default, Packed in `uBetaRealismFlags3`)**
  1. **Lip, Brow & Freckle Detail (`betaRealismFacialMicro`)** — Fine vertical lip micro-creases with hydrated lower-lip pillow sheen, feathered directional arched eyebrow hairs, and delicate nose-bridge/cheekbone sun-kissed freckles & cheek bloom.
  2. **Studio Rim & Cushion Bounce Lighting (`betaRealismStudioLighting`)** — Warm linen mattress-to-skin upward bounce illumination on shadowed undersides, cool overhead studio softbox fill/sheen, sculpting warm rim kicker on skin and hair, and gentle filmic vibrancy lift.
  3. **Areola, Nail & Subtle Dermal Detail (`betaRealismSurfaceMicro`)** — Soft areolar Montgomery-tubercle relief bumps, whisper-soft sub-dermal cool-teal vein hints on temples/upper chest/inner forearms, and Pass E longitudinal keratin nail micro-ridges with brighter lunula and crisp hydrated crown sheen.
- **Unit Tests & Architecture Docs (`BlossomGeometryUnitTest.kt`, `README.md`, `docs/3D_RENDERING_ARCHITECTURE.md`)**
  - Added 3 unit tests covering the 62-lock upgraded hair wisps mesh (6,944 verts, volumetric/airy encoding, outward CCW winding, floor clamp, head-turn tracking), Option #8 dorsal hood–mons blending (preserving glans and lower inner labia + bit-identical revert), and v28.0 OFF-by-default toggle & slider memory invariants.

---

## Version 27.0 (`versionCode = 27`)
**Date:** 2026-11-26

- **5 New Photorealistic Visual Realism Upgrades (All Behind Independent Beta Toggles in `Life+`, OFF by Default)**
  - All 5 new upgrades default **OFF** in both `BlossomViewportSessionState` and `VulvaDeformationState()` (preserving v26.0 visuals until opted in) and appear directly in the `Life+` Beta Lab tab (above *"Show heart rate (BPM)"*, even when *"Show Extra Beta Options"* is unchecked) so each can be enabled and A/B tested independently:
  1. **Layered Hair Wisps & Flyaway Strands (`betaRealismLayeredHair`)** — Added `blossomHairWispsMesh` (`BlossomUpperBodyBuilder.buildBlossomHairWispsMesh`, 26 curved alpha-feathered ribbons covering forehead/temple baby hairs, cheekbone/jawline face-framing wisps, crown backlit flyaway halo arches, and pillow-fanned nape tips) rendered in **Pass F** (`uMaterialType = 5.0`), paired with Marschner-inspired secondary transmittance sheen on `blossomHairMesh` and a soft warm forehead/temple hairline contact shadow on skin. Synchronized with cervical head turn/pitch and clamped cleanly above `mattressSurfaceZ`.
  2. **Regional Skin Micro-Texture & Subsurface Depth (`betaRealismSkinDetail`)** — Added distance-faded close-up dermal micro-grain (velvety facial pores vs. fine body micro-lines), subtle regional capillary undertones over bony/vascular prominences (nose tip, ear rims, shoulders, elbows, kneecaps) plus cool-olive inner-thigh complexity, and enhanced thin-tissue ear/nose/hand rim SSS + velvet peach-fuzz graze. Strictly masked out of vulvar mucosa and pelvic interior (`bodyRealismMask`) so the perfected vulva appearance remains untouched.
  3. **3D Curved Eyelashes, Wet Tear Line & Deep Iris Caustics (`betaRealismEyesAndLashes`)** — Added `blossomEyelashesMesh` (`BlossomUpperBodyBuilder.buildBlossomEyelashesMesh`, 4 upper/lower lash fans anchored flush to `blossomHeadMesh`'s sculpted eyelid margins and rendered in **Pass G** `uMaterialType = 6.0`), precomputed open/closed blink targets in `HeadRigCache` (tracking asymmetric blinking, upward-gaze lid lift, and head rotation without eyeball penetration), plus collarette ring, radial crypt contrast, opposite-side refracted corneal iris caustics, inner-canthus caruncle warmth, and a crisp lower-lid wet tear-line meniscus in **Pass C**.
  4. **Soft Contact Shadows & Cushion Weight Grounding (`betaRealismContactShadows`)** — Added pose-aware soft grounding shadows across **Pass B** (`examCushionMesh`) beneath the head, hair, shoulders, back, glutes, resting arms (fading smoothly as `selfSpreadPose` lifts Blossom's hands), and moving calves/heels (tracking `leftLegSpread`/`rightLegSpread`), plus subtle radial weight-tension linen micro-creases and warm posterior body-to-mattress clearance AO (`mattressZFrag`) on downward-facing skin.
  5. **Dynamic Skin Creasing & Anatomical Landmarks (`betaRealismDynamicCreases`)** — Added live contralateral sternocleidomastoid (SCM) neck tendon tension driven by `headTurn`, dynamic inguinal/hip-flexion compression creases driven by `leftLegSpread`/`rightLegSpread` and `leftKneeShift`/`rightKneeShift`, and delicate suprasternal notch, clavicle hollow, abdominal linea alba, kneecap (patella) contour rim, and inner-elbow crease shading.
- **Shader & Test Hardening (`VulvaGlRenderer.kt`, `BlossomGeometryUnitTest.kt`, `README.md`, `docs/3D_RENDERING_ARCHITECTURE.md`)**
  - Packed all v27.0 shader flags and pose scalars into 3 compact `vec4` uniforms (`uBetaRealismFlags1`, `uBetaRealismFlags2`, `uBetaRealismPose`) and used a GLSL ES 1.00–safe `sq()` helper across all Gaussian terms to avoid negative-base `pow()` UB on mobile GPUs.
  - Added 3 unit tests covering layered hair wisp & 3D eyelash mesh validity, outward CCW winding, mattress floor clamping, blink/head-turn synchronization without eyeball penetration, and toggle defaults.

---

## Version 26.0 (`versionCode = 26`)
**Date:** 2026-11-26

- **New Settings Page & "Show Extra Beta Options" Preference (`SettingsScreen.kt`, `PreferencesRepository.kt`, `AtlasViewModel.kt`, `MainActivity.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added a dedicated **Settings** tab (`AtlasTab.SETTINGS`) with a DataStore-persisted **"Show Extra Beta Options"** checkbox (default OFF), plus Tactile Haptics, Reading Lens, and version info controls.
  - Preserved the 3D viewport's hamburger menu and its three tabs (`Vulva`, `Life`, `Life+`), keeping all active realism defaults enabled under the hood while hiding extra Beta Lab toggles/sliders (and `"All off"`) when unchecked, and always keeping **"Show heart rate (BPM)"** visible in the `Life+` tab.
- **Deeper, Lower-Frequency Climax Vibration Pattern (`InteractiveVulva3DCanvas.kt`)**
  - Refactored the 16-second peak episode vibration generator into `buildPeakVibrationChunk(...)`, slowing pulse frequency to ~1/3 the previous rapid cadence (~3× period: `84–159ms` ON pulses and `44–264ms` irregular gaps) and driving every pulse at peak hardware amplitude (`248–255/255`) so phone vibration motors reach full mechanical spin-up on each beat.
- **Fixed Blue Irises Visible When Eyes Should Be Closed (`BlossomUpperBodyBuilder.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Fixed a confirmed eyelid-closure geometry bug in `buildHeadRigCache()`: previously, recessed inner-aperture head rows (`ly < upperLidY`) compressed downward without wrapping forward over the eyeball sphere (`targetLz` remained recessed `-0.122` behind the eyeball), causing the bridging strip from the upper eyelid to slice through the eyeball and expose the lower half of the blue irises during full closure (`eyeBlink = 1.0f`).
  - Updated closed-eyelid targets to wrap all upper-lid and inner-aperture rows monotonically onto a smooth `eyeRadius + 0.024f` cover shell across the full aperture width, and guarded the idle blink `LaunchedEffect` on `peakEpisodeActive` so in-flight idle blinks can never reopen her eyes mid-peak.

---

## Version 25.0 (`versionCode = 25`)
**Date:** 2026-11-26

- **Fixed Inner-Thigh Seam D Cutout During Strong Inward Squeezes (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`)**
  - Isolated root cause in **Seam D** (`uBetaSmoothBodyHole`): `BlossomSdfBodyBuilder.applyLegSpread()` writes posed thigh coordinates into `blossomBodyMesh`, so `vRestPos = (uModel * vec4(aPos, 1.0)).xyz` evaluated the pelvic oval discard (`holeOvalR < 0.93 && z > -0.92 && nz > 0.04`) against already-posed inner-thigh vertices as they swung across the pelvis, punching a sharply bounded oval window through the thigh.
  - Added a dedicated static per-vertex bind-pose attribute (`aBodyBindHole` / `vBodyBindHole` = `vec4(bindX / 0.64, (bindY + 0.06) / 1.02, bindZ, bindNz)`) backed by a dedicated GPU VBO on `VulvaGlTextureView`, initialized from unposed bind-pose body geometry and synced strictly for anterior pelvic collar vertices on pelvis beta toggles (never mutated by leg, arm, head, or glute posing).
  - Preserved the exact smooth Seam D pelvic opening and vulvar patch edge at rest and in the active "Ask Blossom to Spread" pose (front and oblique angles), as well as the full v24.0 asymmetric leg choreography, squeeze amplitude, timing, and camera range.

---

## Version 24.0 (`versionCode = 24`)
**Date:** 2026-11-26

- **Refined Post-Squeeze Peak Leg Pulses (`InteractiveVulva3DCanvas.kt`)**
  - Preserved the dramatic initial thigh-squeeze slam (`-0.84f` spread / `-1.12f` knee squeeze, `260ms` clinch hold) and its timing against Blossom's head dip and side tilt while refining only the subsequent leg pulses during the 16-second peak episode.
  - Replaced the uniform symmetric post-squeeze leg drift loops with a curated asymmetric pulse sequence (`buildLaterPeakLegPulses`) featuring smaller partial reopenings, unequal left/right travel distances, staggered return timing (`120–395ms` lead/lag between knees), and two distinct strong later surges (breaking any predictable even fade).
  - Added a dedicated final easing phase (`PEAK_LEG_FINAL_EASE_MS = 2400ms`) that fades out leg tremor and smoothly eases both legs and knees directly into the resting pose (`0f`) with a subtle trailing-knee stagger right as the episode finishes, remaining 100% compatible with the active "Ask Blossom to Spread" (`selfSpreadPose = 1f`) arm/hand IK pose.

---

## Version 23.0 (`versionCode = 23`)
**Date:** 2026-11-26

- **Beta Option #7 Promoted to Default ON (`BlossomViewportSessionState.kt`)**
  - Enabled **Vestibule-Labial Patch Alignment** (`betaV3MedialRootContinuity`) by default at 75% strength while keeping it independently toggleable in Beta Lab.
- **Heart Rate HUD Test Trigger Button (`InteractiveVulva3DCanvas.kt`)**
  - Added a compact **"Trigger 136"** button directly underneath the optional top-left Heart Rate HUD pill that immediately sets heart rate to `136 BPM` and clears refractory/cooldown timers so the full peak sequence can be tested on demand.
- **Refined 8s Pre-Event & 16s Peak Sequence Choreography (`InteractiveVulva3DCanvas.kt`, `BlossomSdfBodyBuilder.kt`, `BlossomUpperBodyBuilder.kt`, `BlossomArmIkRig.kt`, `VulvaGeometryBuilder.kt`)**
  - **Extended Timings & Natural Pacing:** Extended the pre-event build-up to **8 seconds** (autonomous `136 -> 152 BPM` climb + ramping continuous vibration) and the main peak event to **16 seconds**, while slowing peak head movements by **60%** (`2.5×` durations) and leg movements by **40%** (`1.67×` durations).
  - **Desynchronized, Restless Pre-Event Legs:** Replaced the synchronized back-and-forth sway with independently phased, higher-frequency restless leg and knee movements that draw closer together early and trend progressively wider into the wide stance at `t = 8s`.
  - **Tighter Thigh-Squeeze Slam & Planted-Foot Knee Shifting:** Added a dedicated thigh/knee lateral rig with a C1 soft-tissue midline barrier (feet remain 100% planted while knees and upper legs shift) so the initial slam genuinely squeezes her thighs and knees flush together without interpenetration, and the 16-second event naturally mixes planted-foot knee shifting with whole-leg sweeps and shaking.
  - **Mouth Opening & Subtle Extremity Realism:** Added a precomputed anatomical mouth-opening morph (lips parting, mandible drop, recessed darkened oral cavity) that opens right at the start of the 16-second event with organic breath modulation, alongside subtle independent toe wiggling (with synced toenails), subtle finger curling (with synced fingernails), and gentle length-preserving 2-bone arm shifting.

---

## Version 22.0 (`versionCode = 22`)
**Date:** 2026-11-26

- **Replaced Beta Option #7 — Vestibule-Labial Patch Alignment (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Root-cause audit confirmed the persistent pale, body-skin-colored bands at the inner labia–vestibule junction were literally the exposed underlying `blossomVulvaPatchMesh` showing cutaneous skin coloration (`mucosa = 0.14–0.42`) because `vestEllipse` was narrower and out of phase with `labiaHoodArchMesh`'s actual attachment centerline (including spread, asymmetry, and organic meander) while deep `innerTuck` and `innerRootAlpha` exposed it (and v21.0's `rootRimBand` mask was mathematically subsumed by `vestibuleColorMask`, producing `0.0` change on the patch).
  - Replaced Option #7 (still OFF by default, `75%` slider default with toggle memory) to align the underlying vulva-patch mucosal/wetness/AO/pigment footprint directly to `labiaHoodArchMesh`'s exact attachment centerline (feathering cleanly under the opaque arch core with zero bleed onto outer labia majora, mons, or perineum), sync `labiaHoodArchMesh` ground height to the active beta anterior surface LUT, tighten medial `innerTuck`, and smoothly fade arch-only outer-skirt shading so both medial and outer boundaries merge seamlessly.
- **Redesigned 136 BPM 3-Phase Peak Exertion Sequence (`InteractiveVulva3DCanvas.kt`, `AnatomyHapticsEngine.kt`, `BlossomSdfBodyBuilder.kt`, `VulvaGlRenderer.kt`)**
  - **136 BPM Trigger & 7-Second Pre-Event Delay:** Triggers at **136 BPM** (down from 140 BPM) with a 7-second build-up before the main event: the Heart Rate HUD pill turns **emerald green and slowly pulsates** (when visible), heart rate autonomously climbs steadily from **136 -> 152 BPM** regardless of user touch, continuous phone vibration ramps smoothly from low to high intensity, and her legs sway slowly side-to-side with growing amplitude (animating closer together than the manual `-0.30f` limit even from max placement) before opening into a wide stance at `t = 7s`.
  - **12-Second Dramatic Peak Event:** Extended from 10s to **12 seconds** with much more dramatic irregular movements across legs, head, breathing, and blinking: legs slam tightly shut (`-0.94f`, verified zero midline interpenetration) -> slowly part open to default (`0f`) over ~1 second -> shake independently AND sweep side-to-side asymmetrically; eyelids close for **4 full seconds** before opening into rapid irregular peak blinking; head throws deeply back with wider erratic turns/rolls and heavy irregular breathing; and vibration switches to high-intensity, high-frequency, slightly irregular pulsing for the full 12 seconds (with safe cancellation on exit/pause/dispose).
  - **125 BPM Post-Peak Cooldown Floor:** At the end of the 12 seconds, triggers 2–3 powerful recovery sighs and fast heart-rate recovery that slows down **only until reaching 125 BPM** (holding cleanly at 125 BPM rather than plunging straight back to rest).

---

## Version 21.0 (`versionCode = 21`)
**Date:** 2026-11-26

- **Beta Option #7 — Medial Labial Root Color Continuity (`VulvaGeometryBuilder.kt`, `VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Added an independent, OFF-by-default Beta toggle with an adjustable strength slider (`75%` default when enabled) strictly targeting the pale cutaneous tone band at the labia minora–vestibule root junction (`u -> 0`).
  - Maintains warm mucosal continuity in `targetMucosa`/`targetWetness`, prevents `innerRootAlpha` from exposing lighter underlying patch skin, preserves mucosal patch coloration along the immediate attachment rim, and unlocks `vestBaseMask` at lower mucosal weights without modifying geometry, normals, lighting, or free-edge pigmentation.
- **Peak 140 BPM Exertion Sequence & Post-Peak Recovery (`InteractiveVulva3DCanvas.kt`, `VulvaGlRenderer.kt`, `BlossomUpperBodyBuilder.kt`)**
  - Automatically triggers a coordinated ~10-second peak exertion sequence when heart rate reaches **140 BPM**: very fast, heavy, irregular breathing; rapid blinking (mostly double blinks) with two randomly placed 1–2s sustained eye closures; legs quickly closing shut then trembling erratically and independently; and head looking straight down (~1.1s) before leaning all the way back (`headPitch = -1.0f`) with quick, small erratic side-to-side movements.
  - Followed immediately by **2–3 powerful, slow recovery sighs**, **2× heart-rate cooldown speed for 6 seconds** returning smoothly to normal recovery rate afterward, and seamless return of head, legs, and blinking to resting behavior.
- **Refined Asymmetric Blinking, Default Elasticity & Beta Lab Ergonomics (`InteractiveVulva3DCanvas.kt`)**
  - Tightened left/right asymmetric blink offset by 50% (`8–19ms`, down from `16–38ms`).
  - Raised default vulva elastic resistance to **50%** (`0.50f`, max `60%`).
  - Scaled Beta Lab overlay text ~20% smaller and added nested scroll/fling isolation so scrolling to the end of the Beta Lab menu stops cleanly and never scrolls the parent page.

---

## Version 19.0 (`versionCode = 19`, ★ Significant Pre-Graduation Milestone)
**Date:** 2026-11-26

> **Milestone Status:** Candidate pre-graduation configuration prior to baking Beta Lab options into the permanent production baseline. All options remain independently toggleable in Beta Lab while launching with tuned production-candidate defaults.

- **Promoted Beta Lab Defaults (Vulva, Life, and Life+)**
  - **Vulva Tab (all 8 options enabled by default, preserving last slider values on toggle OFF/ON):**
    - Option 1 (*Organic tissue continuity*): **ON @ 50%** (3× scaled)
    - Option 2 (*Soft spatial pigmentation*): **ON @ 50%** (3× scaled)
    - Option 3 (*Subtle anatomical asymmetry*): **ON @ 85%** (3× scaled)
    - Option 4 (*Regional curvature & material*): **ON @ 36%** (3× scaled)
    - Option 5 (*Labial-vestibule color blend*): **ON @ 75%**
    - Option 6 (*Intricate labial folds & border*): **ON @ 65%**
    - *Vulva elastic resistance*: **ON @ 40%** (expanded maximum range to **60%**)
    - *Breast size boost*: **ON @ 45%** (range 0–50%, most petite setting unchanged)
  - **Life Tab:** All 6 subtle micro-behaviors enabled by default.
  - **Life+ Tab:** All 7 next-gen realism behaviors (*Eyelid tracking*, *Asymmetric blinking*, *Gaze anticipation*, *Subtle swallowing*, *Postural settling*, *Breath-linked face softness*, *Subtle capillary warmth*) enabled by default; *Show heart rate (BPM)* HUD overlay remains **OFF** by default.
- **Elasticity-Aligned Self-Spread IK (`BlossomArmIkRig.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Calibrated Blossom's *"Ask Blossom to Spread"* animation (`SELF_SPREAD_OUTER_TARGET = 0.56f`, `SELF_SPREAD_INNER_TARGET = 0.60f`) and lateral hand glide (`0.114f`) to respect the default **40% elastic resistance** spread limit (`maxSpread = 0.60f`), and dynamically cap to tighter limits if elasticity is raised up to 60%.
- **3× Slower Physiological Heart-Rate Rise (`VulvaGlRenderer.kt`, `InteractiveVulva3DCanvas.kt`)**
  - Introduced `HEART_RATE_RISE_RATE_DIVISOR = 3.0f` across both continuous sympathetic climb (`stepHeartRateBpm`) and tap impulse bumps (`registerPhysiologicalStimulus`), preserving resting BPM (66), sensitivity-weighted ceilings (up to 142 BPM), and smooth parasympathetic recovery.
- **Scroll- & Tab-Persistent 3D Viewport State (`BlossomViewportSessionState.kt`, `AtlasViewModel.kt`, `AnatomyScreen.kt`)**
  - Hoisted viewport session state into `AtlasViewModel` so scrolling the 3D viewport out of view in `LazyColumn` (or switching tabs) never resets Blossom's pose, spreading animation, camera angle, breathing cycle phase, heart rate, or Beta Lab settings.
- **Toggle Slider Value Memory & Compact Translucent Beta Lab Overlay (`InteractiveVulva3DCanvas.kt`)**
  - Every Beta Lab slider option now retains its last configured value when toggled OFF and restores that exact value when toggled back ON (including after *All off*).
  - Resized the floating Beta Lab panel to **60% height (`200.dp`)** and **~30% narrower width (`222.dp`)** with increased surface translucency (`alpha = 0.72f`) so Blossom remains clearly visible while adjusting controls live.

---

## Versions 14.0 – 18.0 (`versionCode = 14..18`, Beta v2 → Beta v3 & Lifelike Evolution)
**Date:** 2026-11-25

- Baked Vulva Beta v2 geometry/concavity corrections into the live baseline (with optimal 30% vestibular concavity).
- Introduced the always-on-top 3-tab floating **Beta Lab** (`Vulva`, `Life`, `Life+`), physiological cardio-respiratory heart-rate coupling, Beta v3 anatomical realism options 1–6 (with 3× scaling on options 1–4, labial-vestibule color blending, and intricate wavy folds), proportional 0–50% breast size boost, and vulva soft-tissue elastic resistance.

---

## Version 13.0 (`versionCode = 13`, Beta v1.1 — Golden Baseline Checkpoint)
**Date:** 2026-11-25

- **Supine Breast Profile Refinement (`BlossomUpperBodyBuilder.kt`)**
  - Replaced the flat-topped/steep-walled perimeter profile in `updateBlossomBreastsMesh` with a continuous organic `cos^p` supine teardrop curve (graceful concave-to-convex upper pectoral sweep, natural soft lower-pole teardrop roll, and refined lateral/lower fullness), eliminating the cylindrical side-profile silhouette while preserving front aesthetics, cleavage, areolae/nipples, seam convergence, and size scaling.
- **Realistic Thoracic Ribcage Breathing (`VulvaGlRenderer.kt`)**
  - Replaced the world-Z / per-vertex `nrm.z` thoracic breathing mask in `VERTEX_SHADER` with a cushion-relative ribcage depth mask (`zAboveMat = pos.z - mattressZ(pos.y)`) that saturates at the anterior chest wall beneath the breasts.
  - Enabled cohesive ribcage expansion (anterior `+Z`, subtle pump-handle `+Y`, and bucket-handle lateral `±X`) synchronized in lockstep with the existing abdominal breathing so breasts ride naturally on the expanding chest wall with zero Z-telescoping.
- **Rounded Finger & Toe Tips (`BlossomUpperBodyBuilder.kt`, `BlossomSdfBodyBuilder.kt`)**
  - Replaced the linear-`s` ogive tip taper on all 10 fingers and 10 toes with true 5-ring hemispherical rounded tip domes (`fingerRadiusProfile` / `toeRadiusProfile`) while keeping fingernails and toenails flush and preserving mesh vertex counts and outward CCW winding.
- **Verification**
  - Added automated invariants in `BlossomGeometryUnitTest.kt` covering rounded digit dome curvature, non-cylindrical supine breast side-profile ratios, and zero-telescoping ribcage breathing (`gradle :app:testDebugUnitTest` green).

---

## Version 12.0 (`versionCode = 12`, Beta v1)
**Date:** 2026-11-25

- **Promoted Beta Vulva & Seam Refinements to Standard Defaults**
  - Made all 12 calibrated anatomical/rendering refinements (Seam A–F, inner labia tone/blotch refinement, neck/hair polish, perineum/buttock table softness) standard by default (`legacyVulvaMode = false`), removed temporary beta/diagnostic toggles, and preserved the original look behind a collapsed-by-default **Advanced rendering → Legacy vulva** toggle.
- **OpenGL Rendering Stability & Performance (`VulvaGlRenderer.kt`)**
  - Resolved `E/HWUI : EglManager::fenceWait` timeouts by adding GPU VBO/IBO caching, conservative clip-space AABB frustum culling, split Pass-1/Pass-2 arch index buffers, background render-thread priority, `glFinish()` before `eglSwapBuffers`, and frustum-aware breathing/blinking cadence.
- **Documentation**
  - Added `README.md` and `docs/3D_RENDERING_ARCHITECTURE.md` documenting meshes, shader channels, seams, and extension points.
<!-- AI Studio sync refresh 2026-12-22 -->
