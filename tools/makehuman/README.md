# MakeHuman head assets

Builds `app/src/main/assets/heads/makehuman/` for the Beta Heads "MakeHuman (new)" option.

## Rebuild the app assets

```bash
git clone https://github.com/makehumancommunity/makehuman <clone>
git -C <clone> checkout a8bc2d54ff0ac92e78ff71431b1023eda42bf482
pip install numpy pillow scipy
python3 tools/makehuman/build_assets.py --mh-data <clone>/makehuman/data \
    --skin-tex <projected skin texture, 4096², MakeHuman UV layout> \
    --out app/src/main/assets/heads/makehuman
```

It writes `head.bin` and `lashes.bin` (format: `BAMH`, version, counts, positions, normals, UVs, indices,
little-endian), `skin.jpg`, `lash_alpha.png`, `meta.txt` and `NOTICE.txt`.

- Shape: MakeHuman's young adult female macro targets (25 years; never the younger presets), with
  head age and fat locked, plus the weights in `d4.json`.
- Head cut at y > 5.75 (MakeHuman units), Catmull-Clark subdivision ×1 (~17k vertices).
- New face-weighted cylindrical UVs (front ±60° gets 70% of the width; the seam is at the back, under
  the hair). The skin texture is re-baked into them at 2048².
- `meta.txt` holds the eyeball centres (a sphere fit, MakeHuman units), which the app uses to fit the
  head onto Blossom's eyes, and the skin's median linear colour, which the app uses to apply the texture
  as relative detail over Blossom's own skin tone.

## The projected skin texture

`--skin-tex` comes from the spike scripts in `spike/`, which project the owner's reference renders
onto the head. The reference renders are not in the repo. The chain (run from a work dir that has `out/`
and `models/` holding MediaPipe's `face_landmarker.task` and `selfie_multiclass.tflite`, with
`MH_DATA` and `MH_REFS` set):

1. `lm_refs.py`: landmarks on the reference renders.
2. `segment.py`: face, hair and body masks.
3. `lm_img.py` and `mh_corr.py`: landmarks on base-mesh renders, mapped to MakeHuman vertices.
4. `fit.py` and `fit2.py`: fit the head shape and cameras to the references (`fit_V.npy`, `fit_cams.json`).
5. `proj2.py 4096`: the detail-transfer projection, written as `out/skin_tex2.png`.

`design.py`, `export_fit.py`, `render_fit.py` and `render_tex.py` are the spike's design and preview
tools (they use `web/render.js`, a headless three.js renderer).
<!-- AI Studio sync refresh 2026-12-22 -->
