# Bloom Atlas — LLM Developer FAQ & Codebase Gotchas (`v120.0`)

This FAQ captures the non-obvious invariants, historical bugs, performance constraints, and architectural rules inside Bloom Atlas so an AI assistant or engineer can modify the app safely without breaking tests, GPU rendering, or subtle UX behaviors.

---

## 1. Shaders & OpenGL ES 2.0 Rendering

### Q1: Why did editing a GLSL string in `VulvaGlRenderer.kt` cause a Kotlin compiler/bytecode error?
**A:** JVM classfiles enforce a **65,535-byte limit** on `CONSTANT_Utf8` entries for `const val` strings.
- `FRAGMENT_SHADER_PART_1B` is currently **64,298 UTF-8 bytes** (only **1,237 bytes** under the ceiling) after `PART_1A` (11,177 B) was split from `PART_1A2` (56,188 B); `PART_3A` is **56,490 B**.
- **Rule:** Never add new GLSL to `PART_1B`. Put new facial or late-pipeline shading in `FRAGMENT_SHADER_PART_3B` (26.3 KB) or `PART_3D` (35.4 KB), or extract a new `FRAGMENT_SHADER_PART_*` and concatenate it in `FRAGMENT_SHADER`. (`FRAGMENT_SHADER_PART_2` avoids the `const` pool limit by using `private val`.)

### Q2: Why did a newly built or edited mesh render dark charcoal/gray under lights?
**A:** Inverted triangle winding! `Pass A` flips normals for back-facing triangles (`if (!gl_FrontFacing) N = -N;`). If a mesh's triangles are wound CW relative to its vertex normals instead of outward CCW, back-face normal flipping makes surfaces point away from key lighting and appear dark gray regardless of albedo tweaks.
- Always test new/edited meshes with outward CCW winding checks (`BlossomGeometryUnitTest` has `assertOutwardWindingMatchesNormals`).
- Remember `labiaHoodArchMesh` swaps to `labiaHoodArchCcwIndexBuffer` whenever `betaWarmTransitionZone` is active.

### Q3: Why does hair, skin pores, freckles, or iris texture swim when breathing or turning Blossom's head?
**A:** Procedural detail in the fragment shader MUST sample **`vRestPos`**, NOT `vWorldPos`.
- Vertex-shader breathing displaces `pos` -> `vWorldPos`, while `vRestPos = (uModel * (uInvHeadMatrix * vec4(aPos, 1.0))).xyz` removes both rigid head rotation and breathing displacement.
- For twisting **neck** vertices (which aren't purely rigid with the skull), `VERTEX_SHADER` checks `if (aBodyBindHole.w > 1.5)` and blends `vRestPos` back to `aBodyBindHole.xyz` (the static torso-aligned rest coordinates) using `cervical = clamp(3.0 - aBodyBindHole.w, 0.0, 1.0)`.

### Q4: How does `aBodyBindHole` serve BOTH the body and the head without an extra VBO?
**A:** `aBodyBindHole` (`vec4`) is partitioned by its `w` component:
- On `blossomBodyMesh`, `w = bindNz` stays in `[-1.0, +1.0]`, and `xyz` encodes normalized unposed bind-pose coordinates `(bindX / 0.64, (bindY + 0.06) / 1.02, bindZ)`. This stops squeezed inner thighs from getting Seam D's pelvic oval cutout or pelvic shading/breathing step artifacts.
- On `blossomHeadMesh`, `w = 2.0 + cervicalWeight` (`w > 1.5`), encoding raw unposed neck rest coordinates `(x, y, z)`. Never upload `w > 1.5` for a body vertex!

### Q5: Why are feathered overlays (inner labia arch, bob lock cards) drawn in TWO passes?
**A:** With unsorted single-pass alpha blending (`glDepthMask(false)`), overlapping feathers sort wrongly against themselves and adjacent tissue. `labiaHoodArchMesh` splits indices into `labiaHoodArchCoreIndexBuffer` (opaque core `archAlpha >= 0.995`, depth writes ON, `uArchAlphaPass = 1.0`) and `labiaHoodArchSkirtIndexBuffer` (feathered margin `0.004..0.995`, depth writes OFF, `GL_BLEND` ON, `uArchAlphaPass = 2.0`).

### Q6: Why does `VulvaGlTextureView` call `GLES20.glFinish()` before `eglSwapBuffers`, why is `TextureView` driven by a `HandlerThread`, and how does adaptive `zNear` prevent blink eye poke-through?
**A:**
- Calling `glFinish()` explicitly on the dedicated background GL `HandlerThread` prevents Android's HWUI `EglManager::fenceWait` timeouts during GPU stalls and gives accurate CPU+GPU frame timings so idle frames adaptively throttle (`66..220ms`) when animation channels are stationary.
- On distant/full-body views, keeping `zNear = 0.18f` exhausts 16-bit depth precision around the closed eyelid/eyeball gap (`~0.0069` units). `VulvaGlTextureView.computeNearPlaneForRadius(radius)` scales `zNear` up with camera distance (`>= 1.2f` at full-body radius) so the sclera stays cleanly occluded behind closed lids.

---

## 2. Procedural Geometry, Rigs & State Caches

### Q7: What is the #1 bug pattern when toggling pelvic, neck, or Astra deformation switches mid-pose (and how do parallel workers stay deterministic)?
**A:** **Compounding rest-cache corruption (the v37 bug).**
- Never read or write live posed `mesh.vertexData` back into `ArmSkinCache`, `LegSkinCache`, `GluteCache`, or `HeadRigCache` rest arrays unless strictly bounded to the exact owned rest vertex list and rebuilt from immutable SDF/rest arrays.
- Conversely, look at `AstraShoulders.commit(mesh)`: it mutates the **committed render buffer only**, uploads to GL, and restores `original` inside a `finally` block so the underlying `ArmSkinCache` and `LegSkinCache` remain untouched and bit-exact across poses.
- Check `BlossomArmIkRigTest.armAndLegSkinCachesAreStrictlyDisjoint`: arm and leg vertex ownership sets must remain **100% disjoint**.
- When parallelizing mesh loops with `BlossomParallelWorkers.parallelFor`, operate strictly on disjoint per-vertex/per-chunk index ranges into pre-allocated arrays (avoiding shared mutable scratch buffers across workers); nested calls inside a worker thread automatically run sequentially via `inWorkerThread`.

### Q8: Why do `VulvaDeformationState()` defaults differ from `BlossomViewportSessionState()` defaults?
**A:** **Bit-identical regression gating vs. curated app launch UX.**
- `VulvaDeformationState()` defaults nearly all Beta, `VulvaRealism`, and `AstraOptions` booleans to `false` so every historical audit test (`V51` through `V84`+) can compare `"toggle OFF == previous baseline bit-for-bit"` cleanly.
- `BlossomViewportSessionState()` turns ON all curated `v120.0` features (`betaV84CraniofacialSdf = true`, `astra = AstraOptions.ALL`, `vulvaRealism = VulvaRealism.DEFAULT`, etc.). Note that **`VulvaRealism.DEFAULT` has `smoothInnerLabia = false`** (18 of 19 ON), whereas `VulvaRealism.ALL` has all 19 ON.
- When testing default app appearance in a unit test, construct state from `BlossomViewportSessionState()` or pass `VulvaRealism.DEFAULT` + `AstraOptions.ALL` explicitly rather than `VulvaDeformationState()`.

### Q9: What does "baseline" mean in Heads Picker vs Beta Lab `"All off"`?
**A:** There are three distinct baseline concepts—don't confuse them:
1. **`"All off"` (`BlossomViewportSessionState.disableAllBetaToggles`)**: turns off every Beta, Life, Life+, `VulvaRealism`, and `AstraOptions` toggle and zeroes standalone sliders (`innerTissueSheen`, `introitusRoundness`, `peakWetnessIntensity`), while **preserving** toggle-gated slider numbers (`breastSizeBoost`, `elasticity`, etc.) in memory. This selects **`HeadVariant.LEGACY`**.
2. **`HeadVariant.V84_ORIGINAL` (`BlossomCraniofacialV84Original*Builder.kt`)**: frozen copy of the v84 head from commit `1d9e4d2` + shader gating via `uHeadOriginal`. Editing `BlossomCraniofacialV84Builder.kt` should NEVER affect `V84_ORIGINAL` (guarded by `BlossomHeadV84OriginalTest`).
3. **`HeadVariant.V84_REFINED_BASELINE`**: preserves the pre-refinement Refined v84 snapshot (`v84RefinedBaseline = true`) for A/B comparison against the live **`HeadVariant.V84_REFINED`** (`Refined v84 (current)`).

### Q10: Which coordinate spaces exist for the head, and where are the conversion helpers?
**A:**
- **World space:** Model matrix is identity. Pelvic vulva center is `(0, -0.06, ~0.2)`, feet near `y ≈ -5.25`, neck stitch is `y = 5.27`, head center is near `y = 6.39`.
- **v84 Head-local space:** `1` head-local unit ≈ `124 mm`. World transform applies scale `V84_HEAD_SCALE = 1.254` and pitch rotation (`COS_PITCH` / `SIN_PITCH`) around `(0, V84_HEAD_CENTER_Y, V84_HEAD_CENTER_Z)`. Always use `BlossomUpperBodyBuilder.v84HeadLocalToWorld(...)`, `v84HeadWorldToLocal(...)`, or `transformHeadPoint(...)` rather than duplicating matrices.
- **MakeHuman head assets:** `MakeHumanHeadAssets` parses little-endian `BAMH` binary files (`head.bin`, `lashes.bin`) in MakeHuman space, fits via Procrustes `SimilarityFit` onto Blossom's eyeballs (`meta.txt`), snaps the cut neck ring onto Blossom's body neck ring at `y ≈ 5.27`, and transforms Refined bob hair locks onto it.

### Q11: Why must high-frequency `Animatable` reads NOT happen in the top-level `InteractiveVulva3DCanvas` composable?
**A:** Reading ~47 `Animatable.value` channels at 60 FPS inside the root composable would recompose the entire Beta Lab UI, preset bar, and chip rows every frame. All frame-rate channel syncing happens inside `BlossomGlViewportSync` and `Blossom3DLabelsOverlay`, leaving outer Compose controls cold.

### Q12: How do 3D touch hitboxes work if OpenGL renders on a background `HandlerThread`?
**A:** Pure-Kotlin projection (`BlossomTouchHitResolver.kt`)! `BlossomCameraProjector` mirrors the exact GL camera view-projection matrix, viewport aspect ratio, FOV, and breathing displacement (`evaluateHeartRateBreathingDisplacementInto`) on the main UI thread so hit testing (`VULVA`, breasts, head/mouth/chin, butt plug base, thighs, calves) stays synchronous with pointer events without stalling on GL readbacks.

---

## 3. UI, State Hoisting & AI Features

### Q13: Why are poses and heart-rate timers in `BlossomViewportSessionState` instead of `remember`?
**A:** `AnatomyScreen` embeds `InteractiveVulva3DCanvas` inside a `LazyColumn`. Scrolling down disposes the 3D item! Hoisting `BlossomViewportSessionState` into `AtlasViewModel` keeps the GL scene, 136 BPM peak episode, breathing phase, and arm/leg poses alive across scrolls and tab switches. If you add a new one-shot trigger (like `vulvaResetTrigger`), also add a re-entry guard on `BlossomViewportSessionState` so scrolling back never re-fires it.

### Q14: How does *Talk to Blossom (Alpha)* work offline vs. live, and how are keys protected?
**A:**
- `BlossomTalkEngine` formats Blossom's live `BlossomBodyContextSnapshot` + last `MAX_HISTORY_TURNS` turns and enforces structured JSON output (`reply`, `emotion`, up to N `actions` parsed safely with clamping & unknown-action filtering).
- Two selectable providers (`BlossomLlmProvider`):
  - **OpenAI:** user-supplied key stored encrypted via Android Keystore 256-bit AES-GCM (`AndroidKeystoreOpenAiKeyStore`) into `context.noBackupFilesDir` (never DataStore/prefs/backups). Key invalidation surfaces `OpenAiKeyStatus.NEEDS_REENTRY`.
  - **Gemini:** uses **Firebase AI Logic** (`Firebase.ai.generativeModel("gemini-3.8-flash")`) + **Firebase App Check** (`configureAppCheck` in `MainActivity.onCreate` *before* UI/ViewModels initialize; debug builds use `DebugAppCheckProviderFactory`, release uses ReCAPTCHA).

### Q15: How do `BlossomVoiceClips` and `BlossomPeakAudioEngine` coordinate?
**A:** Recorded 24 kHz mono WAVs in `assets/blossom_voice/` (**Studio** — 76 CC BY 4.0 clips by Jackie Calistahhh) and `assets/blossom_voice_alt/` (**Alt** — 33 CC0 clips) follow `manifest.tsv` categories (`HUM`, `SOFT`, `MEDIUM`, `INTENSE`, `CLIMAX`, `AFTER`). `Mix` uses Alt for build/sighs and Studio for climax. `BlossomPeakAudioEngine` sequences clips along the HR/pre-event/peak/afterglow timeline with ~60 ms fade-outs and falls back to `BlossomVocalSynth` (pure-Kotlin KLGLOTT88 + formant synthesis) if assets fail to load.

---

## 4. Build, Tests & Toolchain Gotchas

### Q16: How do I run the full test suite locally and in CI, and why Java 21?
**A:** Both CI (`.github/workflows/build-apk.yml`) and local Robolectric tests target **Android SDK 36**, which requires **JDK 21** (and `gradle-9.3.1`). Run:
```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
- **Warning:** Do **NOT** delete or edit `debug.keystore`, `debug.keystore.base64`, `signingConfigs`, `buildTypes` signing assignments, or `applicationId` (`com.aistudio.bloomatlas.vrmqtx`) in `app/build.gradle.kts`—AI Studio APK installs depend on them.
- **Warning:** Never add `local.properties` or hardcode secrets; AI Studio injects secrets via `.env` / Secrets Gradle Plugin.
- **Optimization:** When changing mesh code, also run the targeted performance/perf-audit tests (`BlossomLabiaPerfAuditTest`, `BlossomPerfAndBlinkBenchmarkTest`, `BlossomV84CraniofacialGeometryTest`, `BlossomExperimentalVulvaTest`, `BlossomSpeculumTest`)—all 45 test classes in `src/test/` run on JVM + Robolectric with **no emulator/ADB required**.
<!-- AI Studio sync refresh 2026-12-22 -->
