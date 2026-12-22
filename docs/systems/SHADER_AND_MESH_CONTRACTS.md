# Bloom Atlas — Technical Systems: Shader Chunks, Mesh Contracts & Render Passes

This document specifies the low-level GLES 2.0 vertex layout, auxiliary vertex attributes, GLSL source chunking, and draw passes in `VulvaGeometryBuilder.kt` and `VulvaGlRenderer.kt`.

---

## 1. Interleaved `DynamicGlMesh` Vertex Format

Every procedural and imported mesh in `VulvaAnatomySceneMesh` is stored in a `DynamicGlMesh` with `FLOATS_PER_VERTEX = 10` (`STRIDE_BYTES = 40`):

| Float Index | Shader Attribute | Type | Usage |
| :---: | :--- | :--- | :--- |
| `0..2` | `aPos` | `vec3` | Posed world-space vertex position (identity `uModel`; breathing displacement is added in `VERTEX_SHADER`). |
| `3..5` | `aNormal` | `vec3` | Outward unit normal (`Nx, Ny, Nz`). Must align with CCW triangle winding! |
| `6` | `aMat.x` | `float` | Pass A: `mucosa` (`0..1`). Pass B: cushion lift cap (`0..1`). Pass F/G/H/I/J/K: local U (`tLen`, `lashT`, `mU`, `cU`, `bU`, blade wrap `mu`). |
| `7` | `aMat.y` | `float` | Pass A: `wetness` (`0..1`). Pass B: cushion falloff/AO. Pass F/G/H/I/J/K: local V (`uCross`, `lashU`, `mV`, `cV`, `bV`, length ratio `mv` for speculum light piping). |
| `8` | `aMat.z` | `float` | Baked ambient occlusion (`ao`, typically `0.06..1.0`). |
| `9` | `aMat.w` | `float` | Pass A: melanin/pigment (`0..1`) or anatomical region weight. Pass F: lock vs flyaway (`>= 0.99` lock, fractional seed flyaway). Pass G: `isUpper` (`0`/`1`). Pass H/I/J/K: sub-part ID (`mPart`, `cZone`, `bPart`, `ZONE_CLEAR = 10.0`, `ZONE_LIGHT = 11.0`). |

- **16-bit vs. 32-bit indices:** `DynamicGlMesh` allocates a `ShortBuffer` by default and upgrades automatically to `IntBuffer` (`usesIntIndices = true`) when `vertexCount > 65535`.
- **Dirty tracking & AABB culling:** `commitVertices()` recomputes tight `[minX..maxX, minY..maxY, minZ..maxZ]` bounds for conservative frustum culling and increments `vertexVersion` so `VulvaGlTextureView` only re-uploads dirty VBOs.

---

## 2. Auxiliary Per-Vertex Attributes

Three extra GPU buffer streams bind alongside the 40-byte primary VBO:

1. **`aArchAlpha` (`float`)**
   - Bound to `labiaHoodArchAlphaBuffer` during `labiaHoodArchMesh` draws (Pass 1 & Pass 2 of Seam E).
   - Default constant vertex attrib `(1.0f)` for all other meshes.
   - Feathers the outer ~20% skirt of the inner labia / clitoral hood from `1.0` down to `0.0`.

2. **`aBodyBindHole` (`vec4`)**
   - **Overloaded by `w` range** across two meshes:
     - **Body (`blossomBodyMesh`):** `(bindX / 0.64, (bindY + 0.06) / 1.02, bindZ, bindNz)` where `w` (`bindNz`) is in `[-1.0, +1.0]`. Anchors Seam D's pelvic oval cutout (`ovalR`), unposed bind coordinates (`uAllowBreathing = 1.25`), torso/forearm breathing follow, and `pelvicBindZGuard` so squeezed thighs never get pelvic shading or cutouts.
     - **Head/Neck (`blossomHeadMesh`):** `(restPos.x, restPos.y, restPos.z, 2.0 + cervicalWeight)` (`w > 1.5`). Because `VERTEX_SHADER` checks `if (aBodyBindHole.w > 1.5)`, neck vertices blending with the torso bypass `uInvHeadMatrix` and recover exact rest-space torso coordinates for seamless neck-to-chest shading (`cervical = clamp(3.0 - aBodyBindHole.w, 0.0, 1.0)`).

3. **`aUv` (`vec2`)**
   - Optional 2-float static buffer (`DynamicGlMesh.uvData`) populated **only** for MakeHuman `head.bin` (`skin.jpg`) and `lashes.bin` (`lash_alpha.png`).
   - Bound when `uTexMode > 0.5`; disabled otherwise.

---

## 3. Unified GLSL Program & Exact String Chunk Budgets

All passes compile into **one** GLES 2.0 shader program in `VulvaGlRenderer.kt` built by concatenating `FRAGMENT_SHADER_PART_1A` .. `3D` (now **9** fragment chunks after extracting `PART_1A2`).  
**Hard constraint:** JVM `CONSTANT_Utf8` limits any Kotlin `const val` string to **65,535 UTF-8 bytes**. Measured sizes at `v120.0`:

| Constant Name | Line | Qualifier | Chars | UTF-8 Bytes | Headroom / Role |
| :--- | :---: | :--- | :---: | :---: | :--- |
| `VERTEX_SHADER` | 3087 | `private const val` | 9,637 | 9,637 | Cushion compression, torso/hand breathing (`uAllowBreathing` `1.0`/`1.25`/`2.0`), `uInvHeadMatrix`, `aBodyBindHole` neck bridge. |
| `FRAGMENT_SHADER_PART_1A` | 3277 | `private const val` | 11,177 | 11,177 | Noise/hash helpers, uniform declarations (`uVaginalCanal`, `uSpecLight`, `uVulvaRealism2`, etc.), lighting vectors (`Lkey`, `Lfill`, `Lrim`). |
| `FRAGMENT_SHADER_PART_1A2` | 3469 | `private const val` | 56,184 | 56,188 | Passes K (`speculum`), J (`bra`), I (`butt plug`), H (`mouth interior`), G (`eyelashes`), and start of Pass F (`hair wisps`). |
| `FRAGMENT_SHADER_PART_1B` | 4151 | `private const val` | 64,298 | 64,298 | **CRITICAL (~1,237 B headroom!)**: rest of Pass F (`hair wisps`), Passes E/D/C/B, and start of Pass A. **Avoid expanding.** |
| `FRAGMENT_SHADER_PART_2` | 4896 | **`private val`** | 61,093 | 61,105 | Pass A Seam D & `uVaginalCanal` cutout, skin pores, pubic hair, genital/perineal color & anal/tissue detail. Uses `private val` (not `const val`). |
| `FRAGMENT_SHADER_PART_3A` | 5656 | `private const val` | 56,476 | 56,490 | Pass A face masks, lips, facial skin shading, brow prep. |
| `FRAGMENT_SHADER_PART_3A_EYES` | 6261 | `private const val` | 20,053 | 20,055 | Split out in v112: eyebrows (`v84`/portrait/legacy), supratarsal eyelid creases, nostril/alar shading. |
| `FRAGMENT_SHADER_PART_3B` | 6459 | `private const val` | 26,302 | 26,302 | Natural freckles, cheek/nose-tip warmth, thin-skin veins, face T-zone/cheekbone specular masks. **Preferred place for new face code.** |
| `FRAGMENT_SHADER_PART_3C` | 6757 | `private const val` | 6,432 | 6,434 | Joint/hand dryness zones, regional Beta v3 material weights, start of arousal wetness setup. |
| `FRAGMENT_SHADER_PART_3D` | 6836 | `private const val` | 35,426 | 35,426 | Split from 3B/3C in v117+: soaking arousal wetness runoff, SSS, dual-lobe specular, `uVaginalCanal` depth reddening, `uSpecLight` beam lighting, diagnostic heatmaps, Reinhard tonemap. |

---

## 4. Material Passes (`uMaterialType`) & Draw Order

In `VulvaGlTextureView.drawFrameInternal`, depth/blend states and `uMaterialType` select each pass cleanly:

| Pass | `uMaterialType` | GLSL Dispatch Condition | Meshes Drawn | Key Notes |
| :---: | :---: | :--- | :--- | :--- |
| **Pass B** | `1.0` | `> 0.5` | `blossomDrapeMeshes` | Clinical charcoal-plum exam cushion + pillow. Vertex shader subtracts `min(aMat.x, aMat.y * uHeadrestCompression)` so headrests don't swallow occipital hair. Tracks dynamic heel/calf/arm contact shadows. |
| **Pass A** | `0.0` | fallback (`< 0.5`) | `blossomBodyMesh`, `blossomVulvaPatchMesh`, `vaginalCanalMesh`, `glansMesh`, `labiaHoodArchMesh` (Pass 1 core, then Pass 2 skirt), `blossomBreastsMesh`, `blossomHeadMesh` (+ MakeHuman `skin.jpg` if `uTexMode = 1.0`), `blossomPalmsMesh`, `blossomHandsMesh`, `blossomToesMesh`, `blossomEyelidRimsMesh` | Living skin & mucosa. `uVaginalCanal.x > 0` discards the introitus ellipse on `blossomVulvaPatchMesh` while `uVaginalCanal.x < 0` attenuates/reddens deep canal walls and `uSpecLight` illuminates the canal & cervix. Uses `uInvHeadMatrix` on head mesh, `aBodyBindHole` on body/head, `uIsGlansMesh` on glans, `uIsLabiaArchMesh` + `uArchAlphaPass` (`1.0`/`2.0`) on `labiaHoodArchMesh`. |
| **Pass E** | `4.0` | `> 3.5` | `blossomNailMeshes` | Fingernails & toenails drawn with `glPolygonOffset(-2f, -2f)` for clean nail-bed depth priority, keratin ridges & lunula. |
| **Pass C** | `2.0` | `> 1.5` | `blossomEyeMeshes` | Eyeballs: sclera, iris fibers/collarette/caustics, limbal ring, corneal highlight, wet tear meniscus & eyelid AO shadow. |
| **Pass G** | `6.0` | `> 5.5` | `blossomEyelashMeshes` | Alpha-blended 3D upper & lower lash fans (`glDepthMask(false)`), or MakeHuman `lash_alpha.png` cards (`uTexMode = 2.0`). |
| **Pass H** | `7.0` | `> 6.5` | `blossomMouthInteriorMeshes` | Oral vault, dental arches (gums + teeth), and moist sculpted tongue (`vMat.w` `0`/`1`/`2`). |
| **Pass D** | `3.0` | `> 2.5` | `blossomHairMeshes` | Crown/scalp hair base cap (`uInvHeadMatrix` head-locked, anisotropic Kajiya-Kay sheen). |
| **Pass F** | `5.0` | `> 4.5` | `blossomHairWispMeshes` | Volumetric bob lock cards & flyaways (2-pass depth-sorted opaque core + alpha-feathered tips). |
| **Pass I** | `8.0` | `> 7.5` | `blossomButtPlugMeshes` | Satin plum-onyx silicone body (`cZone <= 4.5`) + faceted crystal gem base (`cZone > 4.5`). |
| **Pass J** | `9.0` | `> 8.5` | `blossomBraMeshes` | Fitted lingerie bra: cups with underwire & scalloped floral lace (`bPart 0`), center gore & bow (`1`), ribbed wings (`2`), straps with brushed rose-gold rings (`3`). |
| **Pass K** | `10.0` | `> 9.5` | `blossomSpeculumMeshes` | Blended (`GL_SRC_ALPHA`, `GL_ONE_MINUS_SRC_ALPHA`, `glDepthMask(false)`) clear polycarbonate duckbill speculum (`ZONE_CLEAR = 10.0` with Fresnel reflections & LED edge piping) + inner LED light housing (`ZONE_LIGHT = 11.0` glowing warm-white when `uSpecLight.w > 0`). |
<!-- AI Studio sync refresh 2026-12-22 -->
