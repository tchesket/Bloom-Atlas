# Beta "Heads" picker and MakeHuman head — design

Date: 2026-12-11 · Status: approved by owner 2026-12-11

## Intent

Blossom's face has gone through several hand-built versions (v83, v84, and a
refined v84). None of them reads as a believable real woman. A throwaway spike
showed that a CC0 MakeHuman adult base mesh, shaped by hand and given a skin
texture built from the reference renders, gets much closer to a realistic,
believable young woman (mid-twenties).

The owner wants to compare heads side by side in the app before anything
replaces the current one, so this work adds a **Heads** picker under the Beta
toggle and brings the MakeHuman head in behind it, in stages.

## Goals

- A single-choice **Heads** section under the Beta toggle with these options:
  1. **MakeHuman (new)**: the spike head, once stage 2 lands.
  2. **Refined v84 (current)**: today's default head, as of commit 43f902a.
  3. **Original v84**: the head exactly as it was at commit 1d9e4d2, before any
     of the recent face work, with its hair and shading from then.
  4. **v83**: the anatomical face sculpt head.
- Switching heads works live in the viewport, the choice persists like other
  Beta settings, and the default stays **Refined v84** until the owner decides
  otherwise.
- The MakeHuman head looks like the spike's final renders, or better, on device.

## Non-goals

- Replacing the default head. That is a later decision, made after the
  side-by-side.
- The rejected "feature warp" round (local branch `wip-face-warp-rejected`).
  It is left out unless the owner asks for it.
- Matching the reference renders exactly. They are a loose guide only.
- Changes to the body, the vulva or the non-head Beta features.

## Anti-goals (failure even if it "works")

- Any head option that reads as younger than a young adult. MakeHuman's
  "young" preset (25 years old) is the floor, and nothing blends toward its
  younger presets.
- Visible seams at the neck join, texture seams or blotches on the face, or
  hair visibly clipping through the new head.
- Switching heads breaks blinking, gaze or other Beta features for the heads
  that support them today.
- A large frame-time regression on mid-range phones.

## Current state (relevant facts)

- Heads are currently selected by independent Beta switches,
  `betaV84CraniofacialSdf` (default on) and `betaV83AnatomicalFaceSculpt`. They
  live in `BlossomViewportSessionState.kt` and are shown as rows in
  `InteractiveVulva3DCanvas.kt` (around line 4790). These flags also gate eyes,
  mouth-open and hair paths in `VulvaGlRenderer.kt`.
- The v84 head is coupled across about 8 files: the V84 builder, the features
  builder (eyelid waterline, mouth interior), the hair builder,
  `BlossomUpperBodyBuilder`, `VulvaGlRenderer`, `VulvaGeometryBuilder`,
  `BlinkController` and the canvas/session state. It joins the body at
  `NECK_STITCH_Y` = 5.27.
- Diff between 1d9e4d2 and 43f902a, by file (lines changed):

  | File | Lines |
  |---|---|
  | V84 builder | ~360 |
  | Hair builder | ~200 |
  | Renderer | ~290 |
  | New `BlossomFaceShapeField.kt` | 250 |
  | Canvas | 71 |
  | Geometry builder | 36 |
  | Upper body | 25 |
  | Session state | 15 |
  | Features builder | 9 |

- The GLES2 renderer has **no texture support at all**. Every colour is
  procedural in shaders. The vertex format is `[pos3, normal3, attrs4]`.
- The spike pipeline (Python plus a three.js preview) lives outside the repo:
  MakeHuman sliders, then 2× Catmull-Clark subdivision, then a texture projected
  from the reference images using detail transfer, plus eye texture and lash
  cards.

## Approaches considered

1. **MakeHuman base mesh plus a projected skin texture (chosen).** It gives
   real anatomy and real skin detail, and the assets are CC0. The cost is
   texture support in the renderer, a new neck join, and porting blink/gaze.
   The spike showed it clearly beats the hand-built heads on realism.
2. **Keep refining the hand-built SDF head.** It needs no new renderer work,
   but several rounds have plateaued and the last round was judged worse.
3. **A deliberately stylized head.** This is the fallback if option 1 can't
   reach a believable look. It isn't needed, given the spike result.

The owner picked 1, with 3 as a backup, and asked for a staged switch-over
behind Beta.

## Design

### Stage 1: Heads picker for the existing heads (no new rendering)

- Add a `HeadVariant` enum to the session state: `MAKEHUMAN`, `V84_REFINED`,
  `V84_ORIGINAL`, `V83`. Default is `V84_REFINED`. Persist it like the other
  Beta flags.
- Show a **Heads** section (single choice) under the Beta toggle. It replaces
  the head role of the v84/v83 rows: selecting a variant sets the existing
  flags (v84 variants set `betaV84CraniofacialSdf`; v83 sets
  `betaV83AnatomicalFaceSculpt` and clears v84). Existing render paths
  therefore keep working unchanged. `MAKEHUMAN` is shown disabled
  ("coming soon") until stage 2.
- **Original v84:** restore the 1d9e4d2 versions of the head-specific code side
  by side with the current code, not instead of it. Builders become
  `*V84OriginalBuilder` copies. Shader differences become a uniform or
  `#define` branch selected by the variant. Hair uses the restored 1d9e4d2 hair
  builder. Builder's call: copy whole files versus branch inside them, file by
  file, guided by the diff sizes above. The rule is that the refined path must
  render exactly as it does today.

### Stage 2: MakeHuman head, static

- **Offline asset pipeline**, committed under `tools/makehuman/`. Port the spike
  scripts with pinned slider weights (design "d4"), subdivision, and texture and
  lash generation. The outputs go in `app/src/main/assets/heads/makehuman/`:
  - a binary mesh: positions, normals, UVs and indices. Subdivision level is the
    builder's call, about 16k–66k vertices, chosen by on-device frame time;
  - the skin texture (2048², compressed);
  - the eye mesh and texture;
  - lash cards and a lash alpha texture.

  Also include MakeHuman's CC0 attribution and licence note. No MakeHuman code
  runs in the app.
- **Renderer:** add a textured-head shader program with a UV attribute,
  `sampler2D` for the base colour, and alpha-test for the lashes. Reuse the
  existing lighting model so the head sits in the same light as the body.
  Other meshes keep their current format and shaders.
- **Placement and neck join:** fit the MakeHuman head into Blossom's world space
  with a scale and translation computed once from the eye height and the neck
  ring. Join to the body at `NECK_STITCH_Y` by pulling the head's neck-boundary
  ring onto the body's neck ring and blending normals and skin tone across a
  short band. The builder chooses the exact method. Whatever it is must meet
  the "no visible seam" anti-goal from front, 3/4 and profile views.
- **Hair:** reuse the Refined v84 hair. Fit it with a per-variant transform,
  plus a small inflation where it would clip. Check it at fringe, temples and
  nape.
- The skin texture's base tone should be matched to the body's procedural skin
  tone at the neck.

### Stage 3: MakeHuman head, alive

- **Blink:** procedural upper and lower lid closure. Rotate lid vertices about
  the eye centre with a falloff, driven by the existing `BlinkController`
  signal. The lash cards follow the lids.
- **Gaze:** rotate the eye meshes using the existing gaze signal.
- **Mouth open:** MakeHuman provides teeth and tongue helpers. This can follow
  in a later pass. Until it lands, the MakeHuman head keeps its mouth closed,
  and mouth-open features are disabled while it's selected. *(Builder's call;
  flagged for the owner below.)*

## Constraints

- Kotlin, Compose and the existing GLES2 renderer. No new rendering engine.
- Assets: MakeHuman base mesh and targets (CC0). The skin texture derives from
  the owner's own reference renders.
- Development happens on branch `claude`. CI builds on push. No PR unless
  asked.

## Left to the builder

- Copy versus branch for Original v84, file by file.
- Mesh density and texture compression format, based on frame time.
- The neck-join technique, within the seam requirement.
- The hair fit method.
- How the test coverage splits between unit tests (enum mapping, flag
  wiring, asset loading) and screenshot checks.

## Calls I made (owner, please check)

1. The default head stays **Refined v84** until you choose otherwise.
2. The rejected warp round is **not** in the picker.
3. In stage 2 the MakeHuman head is **static**. Blink and gaze come in stage 3,
   and mouth-open comes after that. Mouth-open is disabled while it's selected.
4. The MakeHuman head **reuses the current hair**, refitted, for now. The owner
   expects the hair will need reworking for this head. That is a separate piece
   of work, to be designed when stage 2 is reached.
5. Stage 1 ships on its own first, so you can compare the three existing heads
   right away.
<!-- AI Studio sync refresh 2026-12-22 -->
