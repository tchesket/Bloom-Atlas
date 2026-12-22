# MakeHuman Head (Stage 2) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make "MakeHuman (new)" a working choice in the Beta Heads tab: the spike's d4 head, textured, joined to Blossom's neck, wearing the Refined v84 hair. It is static (no blink, gaze or mouth-open yet).

**Architecture:** An offline Python pipeline (ported from the spike) writes a binary head mesh, lash cards, a skin texture and a small meta file into `app/src/main/assets/heads/makehuman/`. At scene build, the app loads them and fits the head to the v84 eye centres. It snaps the neck onto the body ring that v84's body stitch already produces, and wraps the result as a `HeadV84Result`, so the existing v84 head-turn rig moves it. The existing fragment shader gains one UV attribute and one texture. The texture is applied as a relative detail layer over the body's procedural skin, so tone and lighting match at the neck.

**Tech Stack:** Kotlin, the existing GLES2 renderer (`VulvaGlRenderer.kt`), Python 3 + numpy + Pillow (offline pipeline only), JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-11-beta-heads-picker-design.md` (Stage 2 section)

## Global Constraints

- Kotlin, Compose and the existing GLES2 renderer. No new rendering engine.
- Assets: MakeHuman base mesh and targets (CC0), from `makehumancommunity/makehuman` at commit `a8bc2d54ff0ac92e78ff71431b1023eda42bf482`. The skin texture derives from the owner's own reference renders. No MakeHuman code runs in the app.
- Young-adult proportions only: MakeHuman macro targets `caucasian-female-young` and `universal-female-young-averagemuscle-averageweight`, with the age and fat head targets locked. Never blend toward younger presets.
- Design weights are exactly `designs/d4.json` from the spike (copied into the pipeline).
- The Refined v84, Original v84, v83 and Legacy heads must render exactly as today. Every new branch is gated on the MakeHuman flag.
- Development happens on branch `claude`. CI (`gradle :app:testDebugUnitTest :app:assembleDebug`) runs on push and is the test runner; there is no local Android SDK.
- Stage 2 is static. Blink, gaze and mouth-open are stage 3, and mouth-open is disabled while MakeHuman is selected.

## Review Focus

1. **Assets missing or corrupt** (opener not set on some entry path, truncated `head.bin`): selecting MakeHuman must fall back to the Refined v84 head, without crashing or showing a blank head. Pinned in Task 1 (`parseRejectsTruncatedMesh`) and Task 3 (`makeHumanWithoutAssetsFallsBackToRefined`).
2. **Switching heads back and forth**, including while the head is turned or the mouth is open: no stale body stitch, hair, lashes or eyelid meshes. Pinned in Task 3 (`switchingRefinedMakeHumanRefinedRestoresRefinedExactly`, `makeHumanStaysAttachedWhenTurnedAndTalking`).
3. **Skin-tone setting changes:** the MakeHuman face follows the body's tone, because the texture is relative detail and not an absolute colour. Pinned in Task 5's harness check, which renders two tones.
4. **Eye colour and eyes in the sockets:** the reused v84 eyes keep the eye-colour setting and sit inside the MakeHuman lids. Pinned in Task 3 (`fittedEyeCentresMatchV84Eyes`) and Task 5's harness check.
5. **Blink and talk input while MakeHuman is selected:** the face stays still and does not tear (no lid or lip deformation). Pinned in Task 3 (`makeHumanIgnoresBlinkAndMouthOpen`).

---

## File Structure

| File | Responsibility |
|---|---|
| `tools/makehuman/` (create) | Offline pipeline: the spike scripts plus `build_assets.py`, `README.md` and `d4.json` |
| `app/src/main/assets/heads/makehuman/` (create) | `head.bin`, `lashes.bin`, `skin.jpg`, `lash_alpha.png`, `meta.txt`, `NOTICE.txt` |
| `app/src/main/java/com/example/ui/components/BlossomMakeHumanHead.kt` (create) | Asset parsing and cache, eye fit, neck snap, building the head and lashes meshes, hair fit |
| `app/src/test/java/com/example/BlossomMakeHumanHeadTest.kt` (create) | Asset, fit, neck, rig and hair tests |
| `BlossomHeadVariant.kt`, `BlossomViewportSessionState.kt` (modify) | `makeHuman` flag in `HeadFlags` and session state |
| `VulvaGeometryBuilder.kt` (modify) | `DynamicGlMesh.uvData`, `VulvaDeformationState.betaMakeHumanHead`, and the MakeHuman branch of the v84 scene path |
| `InteractiveVulva3DCanvas.kt` (modify) | Passes the flag into the deform state (same pattern as `betaV84Original`) |
| `VulvaGlRenderer.kt` (modify) | `aUv`, `uHeadTex`, `uTexMode` and `uTexSkinMean`; texture loading; per-draw binding |
| `MainActivity.kt` (modify) | Sets `MakeHumanHeadAssets.opener` from `assets` in `onCreate` |

---

### Task 1: Asset pipeline, committed assets and Kotlin loader

**Files:**
- Create: `tools/makehuman/{mhload.py,fitlib.py,subdiv.py,raster.py,lashes.py,proj2.py,segment.py,lm_refs.py,lm_img.py,build_assets.py,d4.json,README.md}`
- Create: `app/src/main/assets/heads/makehuman/{head.bin,lashes.bin,skin.jpg,lash_alpha.png,meta.txt,NOTICE.txt}`
- Create: `app/src/main/java/com/example/ui/components/BlossomMakeHumanHead.kt`
- Test: `app/src/test/java/com/example/BlossomMakeHumanHeadTest.kt`

**Interfaces:**
- Produces:
  - `internal class MakeHumanMesh(val positions: FloatArray, val normals: FloatArray, val uvs: FloatArray, val indices: IntArray) { val vertexCount: Int }`
  - `internal class MakeHumanMeta(val eyeCentreL: FloatArray, val eyeCentreR: FloatArray, val skinMeanRgb: FloatArray)`, where the eye centres are MakeHuman units and `skinMeanRgb` is linear 0..1.
  - `internal object MakeHumanHeadAssets` with:
    - `@Volatile var opener: ((String) -> java.io.InputStream)?`
    - `fun head(): MakeHumanMesh?`, `fun lashes(): MakeHumanMesh?`, `fun meta(): MakeHumanMeta?` (each cached after the first successful load; null when the opener is unset or the asset is missing or invalid)
    - `fun available(): Boolean`
    - `fun resetForTest()`
    - `internal fun parseMesh(bytes: ByteArray): MakeHumanMesh` (throws `IllegalArgumentException`)
    - `internal fun parseMeta(text: String): MakeHumanMeta`
  - `internal fun sphereFitCentre(xyz: FloatArray): FloatArray`: algebraic least-squares sphere fit, solving `x²+y²+z² = 2ax + 2by + 2cz + d` for `(a, b, c)`.

**Asset formats** (all little-endian):
- `head.bin` and `lashes.bin`: ASCII magic `BAMH`, then `int32 version = 1`, `int32 vertexCount`, `int32 indexCount`, then `float32 positions[3V]`, `float32 normals[3V]`, `float32 uvs[2V]`, `int32 indices[indexCount]`. Triangles only.
- `meta.txt`: one `key v1 v2 v3` per line. Keys: `eyeCentreL`, `eyeCentreR` (a sphere fit of each MakeHuman eyeball, in MakeHuman units) and `skinMeanRgb` (the per-channel median of the linearised skin texture, sampled at every head vertex's UV). Lines starting with `#` are comments; the first comment records the source commit and the design name.

- [ ] **Step 1: Port the pipeline.** Copy the listed spike scripts from the session scratchpad `mh/scripts/` into `tools/makehuman/`.
  - Replace hard-coded paths with the CLI args `--mh-data <makehuman/data dir>`, `--refs <reference renders dir>` and `--out <assets dir>`.
  - `build_assets.py` runs, in order:
    1. `adult_female` plus the d4 weights.
    2. Head cut: faces in group `body` with min y > `5.60` (MakeHuman units).
    3. Catmull-Clark subdivision, 1 level (ruling: about 16.6k vertices, chosen over 66k for the per-frame CPU head-turn cost).
    4. Triangulation, vertex normals.
    5. The `proj2` detail-transfer skin texture, downsampled to 2048² and saved as JPEG q90.
    6. `lashes.py` cards, with `lash_tex` downsampled to 256² RGBA PNG.
    7. Eye sphere fits and `skinMeanRgb`.
  - `README.md` gives the exact command, the pinned MakeHuman commit, and states that the reference renders are not in the repo.
- [ ] **Step 2: Run the pipeline and commit the assets.**
  - Run: `python3 tools/makehuman/build_assets.py --mh-data <clone>/makehuman/data --refs <refs> --out app/src/main/assets/heads/makehuman`
  - Expected: it prints `head V≈16.6k`, `lashes V=250` and `meta ok`, and the asset folder is under 2.5 MB.
  - `NOTICE.txt` states that the base mesh and targets come from the MakeHuman project (CC0 1.0), with the repo URL and commit, and that the texture is derived from the owner's renders.
- [ ] **Step 3: Write the failing tests** in `BlossomMakeHumanHeadTest.kt`. A test opener reads `File("src/main/assets/heads/makehuman/$name")`; the unit-test working directory is the `app` module.

```kotlin
@Test fun assetsLoadAndAreWellFormed() {
    val h = MakeHumanHeadAssets.head()!!
    assertTrue(h.vertexCount in 12_000..20_000)
    assertEquals(h.vertexCount * 3, h.normals.size); assertEquals(h.vertexCount * 2, h.uvs.size)
    assertTrue(h.indices.all { it in 0 until h.vertexCount }); assertEquals(0, h.indices.size % 3)
    assertTrue(h.uvs.all { it in 0f..1f }); assertTrue(h.positions.all { it.isFinite() })
    assertEquals(250, MakeHumanHeadAssets.lashes()!!.vertexCount)
    assertTrue(MakeHumanHeadAssets.available())
}
@Test fun parseRejectsTruncatedMesh() {
    val bytes = File("src/main/assets/heads/makehuman/head.bin").readBytes()
    assertThrows(IllegalArgumentException::class.java) { MakeHumanHeadAssets.parseMesh(bytes.copyOf(bytes.size - 7)) }
}
@Test fun unsetOpenerMeansUnavailable() { MakeHumanHeadAssets.resetForTest(); MakeHumanHeadAssets.opener = null; assertFalse(MakeHumanHeadAssets.available()) }
@Test fun sphereFitFindsCentre() { /* 200 points on a sphere of r 0.14 around (0.25, 6.2, 0.9): centre within 1e-4 */ }
```

- [ ] **Step 4:** Push, then confirm CI RED: the new symbols don't exist.
- [ ] **Step 5:** Implement the `BlossomMakeHumanHead.kt` loader pieces listed under Interfaces. `parseMesh` validates the magic, the version, that the byte length matches exactly, and the index range. Push and confirm CI GREEN.
- [ ] **Step 6:** Commit: "MakeHuman head assets, pipeline and loader".

### Task 2: MakeHuman flag wiring

**Files:**
- Modify: `BlossomHeadVariant.kt`, `BlossomViewportSessionState.kt`, `VulvaGeometryBuilder.kt` (`VulvaDeformationState`), `InteractiveVulva3DCanvas.kt`
- Test: `app/src/test/java/com/example/BlossomHeadVariantTest.kt`

**Interfaces:**
- Produces:
  - `HeadFlags(v84, v83, v84Original, makeHuman: Boolean = false)`
  - `MAKEHUMAN.available = true`
  - `MAKEHUMAN.toFlags() == HeadFlags(true, true, false, true)`
  - `headVariantFor(v84, v83, v84Original, makeHuman: Boolean = false)`, which returns `MAKEHUMAN` when `v84 && makeHuman`
  - `BlossomViewportSessionState.betaMakeHumanHead` (state `betaMakeHumanHeadState`)
  - `VulvaDeformationState.betaMakeHumanHead: Boolean = false`
  - `disableAllBetaToggles()` clears it.

- [ ] **Step 1: Update the tests.** `unavailableMakeHumanFallsBackToRefined` and `selectingMakeHumanWhileUnavailableGivesRefined` become `makeHumanMapsToV84PlusMakeHuman` and `selectingMakeHumanSetsFlag`. Add `selectingRefinedClearsMakeHuman` and `resetAllBetasClearsMakeHuman` (expects `LEGACY`).
- [ ] **Step 2:** Push, then confirm CI RED.
- [ ] **Step 3: Implement.**
  - The canvas mirrors `betaV84Original`: a delegated `var` near ~line 1320, the deform-state field near ~line 9724, and the picker `selected` gets the fourth argument.
  - `selectHeadVariant` sets all four flags.
  - The picker subtitle for MAKEHUMAN becomes "Realistic textured head (static for now)".
- [ ] **Step 4:** Push, then confirm CI GREEN. Commit: "Wire the MakeHuman head flag".

### Task 3: MakeHuman head in the scene (fit, neck join, static rig, lashes)

**Files:**
- Modify: `BlossomMakeHumanHead.kt`, `VulvaGeometryBuilder.kt` (`DynamicGlMesh` + the v84 head branch ~lines 1170–1300 + `buildHeadRigCache` call ~1476)
- Test: `BlossomMakeHumanHeadTest.kt`

**Interfaces:**
- Consumes: Task 1's loader; Task 2's `betaMakeHumanHead`; `BlossomCraniofacialV84Builder.BodyNeckStitchCache.orderedLoopPosNormMat` (10 floats per ordered body-ring vertex) and `HeadV84Result`.
- Produces:
  - `DynamicGlMesh.uvData: FloatArray?` (null by default, 2 floats per vertex, static)
  - `internal class SimilarityFit(val scale: Float, val tx: Float, val ty: Float, val tz: Float)`
  - `internal fun fitMakeHumanToEyes(meta: MakeHumanMeta, worldEyeL: FloatArray, worldEyeR: FloatArray): SimilarityFit`: the scale is the ratio of the inter-eye distances; the translation maps the eye midpoints together; no rotation.
  - `internal fun snapNeckToBodyRing(pos: FloatArray, nrm: FloatArray, indices: IntArray, ring: FloatArray, band: Float = 0.20f): IntArray`, which returns the indices of the head's bottom boundary loop.
  - `internal fun buildMakeHumanHead(asset: MakeHumanMesh, meta: MakeHumanMeta, fit: SimilarityFit, stitch: BlossomCraniofacialV84Builder.BodyNeckStitchCache): BlossomCraniofacialV84Builder.HeadV84Result`
  - `internal fun buildMakeHumanLashes(asset: MakeHumanMesh, fit: SimilarityFit): DynamicGlMesh`

**Neck snap algorithm:**
1. The boundary loops are the edges used by exactly one triangle. Take the loop with the lowest mean y; the eye openings are the other loops.
2. The neck axis is the body ring's xz centroid. Each vertex's angle is `θ = atan2(x - ax, z - az)`.
3. Each bottom-loop vertex moves to the point on the body-ring polyline at its θ, and takes the ring's interpolated normal.
4. Each other vertex with `y < ringMeanY + band` moves by `w·Δ(θ)`, where `w = 1 - smoothstep(ringMeanY, ringMeanY + band, y)` and `Δ(θ)` is the bottom-loop displacement interpolated by angle. Its normal is `normalize(mix(n, ringNormal(θ), w))`.

**World eye centres:** `sphereFitCentre` over the v84 eyes mesh vertices with x > 0 and x < 0 respectively.

**Head-result details:**
- `vertexTags`: the neck-stitch tag on the bottom loop, the v84 skin tag elsewhere.
- `cervicalRotWeights`: the same formula v84 uses (search `cervicalRotWeights` in `BlossomCraniofacialV84Builder.kt`), evaluated on the fitted y.
- `neckStitchIndices` = the bottom loop.
- The eye-margin, lip-fissure and oral arrays are empty, which keeps it static.
- The mesh's `attrs4` copy the v84 head's plain-skin vertex attributes; lashes copy the v84 lash mesh's attributes.

**Scene branch:**
- `useMakeHuman = useV84Face && state.betaMakeHumanHead && MakeHumanHeadAssets.available()`.
- The branch uses the **Refined** v84 body stitch cache.
- It sets `blossomEyelidRimsMesh` and `blossomMouthInteriorMesh` to `DynamicGlMesh(0, 0)`. Add `if (glMesh.indexCount == 0) skip` in the renderer's draw loop if absent.
- It keeps the Refined v84 eyes mesh (ruling: the fitted eyeball radius is 0.155 × 0.875 ≈ 0.136, against v84's `EYE_RADIUS` 0.138, and this keeps the eye-colour setting).
- It replaces `blossomEyelashesMesh` with `buildMakeHumanLashes`.
- `buildHeadRigCache` receives the MakeHuman result.
- `mouthOpen` and `eyeBlink` reach the head rig as 0.
- Caches follow the `v84Orig*` pattern: `mhHeadResult`, `mhHeadRestVertexData`, `mhLashesMesh` and `lastBetaMakeHumanHead` change detection.

- [ ] **Step 1: Write the failing tests.**
  - `fittedEyeCentresMatchV84Eyes`: the fitted meta eye centres are within 1e-3 of the v84 eyes-mesh sphere fits, and `scale` is in 0.80..0.95.
  - `neckRingLiesOnBodyRing`: every bottom-loop vertex is within 1e-4 of the body-ring polyline; no head vertex is below `NECK_STITCH_Y - 0.01`; all normals are unit length within 1e-3.
  - `makeHumanStaysAttachedWhenTurnedAndTalking`: with `headTurn 0.6`, `headPitch 0.5` and `mouthOpen 1`, the bottom loop stays within 1e-3 of the body ring and all head positions are finite.
  - `makeHumanIgnoresBlinkAndMouthOpen`: head vertex data at `eyeBlink 1, mouthOpen 1` equals `eyeBlink 0, mouthOpen 0`.
  - `switchingRefinedMakeHumanRefinedRestoresRefinedExactly`: body vertices and indices, head, hair and lashes equal a fresh Refined scene.
  - `makeHumanWithoutAssetsFallsBackToRefined`: with the opener null, the MAKEHUMAN scene's head equals the Refined head.
- [ ] **Step 2:** Push, then confirm CI RED.
- [ ] **Step 3:** Implement the functions and the scene branch above.
- [ ] **Step 4:** Push, then confirm CI GREEN. Commit: "Build the MakeHuman head into the v84 scene".

### Task 4: Hair fit

**Files:** Modify `BlossomMakeHumanHead.kt`, `VulvaGeometryBuilder.kt` (hair build when `useMakeHuman`). Test: `BlossomMakeHumanHeadTest.kt`.

**Interfaces:**
- Produces: `internal fun fitHairToHead(hair: DynamicGlMesh, refinedHead: DynamicGlMesh, mhPos: FloatArray, mhNrm: FloatArray, eyeMidY: Float, clearance: Float = 0.012f): DynamicGlMesh` (a new mesh; the input is untouched).

**Method:**
1. Map the Refined cranium bounding box (vertices with `y > eyeMidY`) onto the MakeHuman cranium bounding box, per axis, about its centre.
2. Push each hair vertex outward along the normal of its nearest MakeHuman vertex until it is at least `clearance` outside, using a uniform-grid nearest-vertex lookup with a cell size of 0.05.
3. Apply the same transform to `blossomHairWispsMesh`.

- [ ] **Step 1: Write the failing test** `hairDoesNotClipMakeHumanHead`: at most 1% of hair vertices have a signed distance below 0.004, measured as the nearest MakeHuman vertex plus its normal.
- [ ] **Step 2:** Push, then confirm CI RED.
- [ ] **Step 3:** Implement and wire it in, so MakeHuman builds the Refined hair and then fits it.
- [ ] **Step 4:** Push, then confirm CI GREEN. Commit: "Fit the Refined hair to the MakeHuman head".

### Task 5: Renderer: UVs, textures, textured skin and lashes

**Files:** Modify `VulvaGlRenderer.kt` and `MainActivity.kt`. Test: `BlossomMakeHumanHeadTest.kt`, plus the preview harness (scratchpad).

**Interfaces:**
- Produces: `internal fun makeHumanTexMode(isHeadMesh: Boolean, isLashMesh: Boolean, deform: VulvaDeformationState, legsMode: Boolean): Float`. It returns 1 for the MakeHuman head and 2 for the MakeHuman lashes, but only when `legsMode && deform.betaMakeHumanHead && deform.betaV84CraniofacialSdf && !deform.betaV5PortraitFace`; otherwise it returns 0.

**Shader changes:**
- Vertex shader: `attribute vec2 aUv; varying vec2 vUv;`
- Fragment shader: `uniform sampler2D uHeadTex; uniform float uTexMode; uniform vec3 uTexSkinMean;`
- Skin path, right after `vec3 albedo = mix(faceHarmonizedSkin, mucosaRimmed, mucosaColor);`: when `uTexMode` is in (0.5, 1.5), multiply albedo by `mix(vec3(1.0), tex/uTexSkinMean, smoothstep(5.29, 5.47, vRestPos.y))`.
  - `tex` is the sRGB texel converted to the same space the shader's albedo uses. Check whether the output applies gamma; if it does, use `pow(t, vec3(2.2))`.
  - The smoothstep values are `NECK_STITCH_Y + 0.02` and `+ 0.20`, so the neck band is the body's own skin.
- Lash path (~line 3280): when `uTexMode > 1.5`, alpha comes from the texture alpha, and `discard` below 0.35.

**Renderer changes:**
- Per draw:
  - When `mesh.uvData != null`: bind its static UV VBO to `aUv`, bind the texture to unit 0, and set `uTexMode` and `uTexSkinMean` (from the meta).
  - Otherwise: `glDisableVertexAttribArray(aUv)`, `glVertexAttrib2f(aUv, 0, 0)`, `uTexMode = 0`.
- The MakeHuman head draws with `isHeadMesh = false` in `resolveMeshSurfaceFlags`, so no procedural face paint lands on it.
- Textures (`skin.jpg`, `lash_alpha.png`) load lazily on the GL thread the first time a MakeHuman mesh is drawn: `BitmapFactory` plus `GLUtils.texImage2D`, mipmaps, `GL_LINEAR_MIPMAP_LINEAR`, and clamp-to-edge wrapping.
- `MainActivity.onCreate` sets `MakeHumanHeadAssets.opener = { assets.open("heads/makehuman/$it") }` before any scene is built.

- [ ] **Step 1: Write the failing test** `texModeOnlyForShownMakeHumanMeshes`: 1 and 2 only in the case listed under Interfaces; 0 with portrait face, with v84 off, outside `legsMode`, and for non-MakeHuman meshes.
- [ ] **Step 2:** Push, then confirm CI RED.
- [ ] **Step 3:** Implement the shader and renderer changes above.
- [ ] **Step 4: Harness check.**
  - Teach the scratchpad harness to bind `aUv` and the two textures.
  - Render MakeHuman at front, 3/4 and profile, plus a 3/4 view at a second skin tone. Expected: no visible seam at the neck, the face tone follows the body in both tones, the lashes are dark with no grey card edges, the eyes sit inside the lids, and the hair doesn't clip at the fringe, temples or nape.
  - Compare with the spike's `makehuman_round2b_closeup.png`.
- [ ] **Step 5:** Push, then confirm CI GREEN (tests plus `assembleDebug`). Commit: "Render the MakeHuman head with its skin and lash textures".

### Task 6: Owner check

- [ ] Send the harness renders. Ask the owner to install the CI APK and check MakeHuman in the Heads tab: the look, the neck join while turning the head, and frame rate.
<!-- AI Studio sync refresh 2026-12-22 -->
