# File Reference: Android Resources, Assets, MakeHuman Pipeline & Media

Complete per-file reference for all Android resources (`app/src/main/res/`), packaged runtime assets (`app/src/main/assets/`), offline MakeHuman asset tooling (`tools/makehuman/`), and workspace media folders (`public/assets/`).

---

## Android Resources (`app/src/main/res/`)

### Drawables (`res/drawable/`)
| File | Purpose & Key Contents |
| :--- | :--- |
| `ic_launcher_background.xml` | Solid terracotta rectangle (`#8E362D`) adaptive-icon background layer. |
| `ic_launcher_foreground.xml` | 66 dp centered layer-list wrapping `icon_bloom_atlas_1795315100088.jpg` as the adaptive-icon foreground. |
| `icon_bloom_atlas_1795315100088.jpg` | High-resolution botanical emblem artwork used by `ic_launcher_foreground.xml`. |
| `img_hero_atlas_1795315100018.jpg` | Editorial botanical hero banner artwork displayed on educational overview cards. |
| `img_wellness_botanical_1795315100377.jpg` | Botanical moon-phases & menstrual cycle illustration used in Learn/Cycle cards. |
| `img_community_hands_1795315100410.jpg` | Editorial diverse-hands botanical & book illustration used in Learn/Community sections. |

### Fonts (`res/font/`)
| File | Purpose & Key Contents |
| :--- | :--- |
| `fraunces.ttf` | Variable/bundled Fraunces serif display typeface bound to `FrauncesFontFamily` (`ui/theme/Type.kt`). |
| `plus_jakarta_sans.ttf` | Bundled Plus Jakarta Sans sans-serif UI & body typeface bound to `PlusJakartaSansFontFamily`. |

### Launcher Mipmaps (`res/mipmap-*/`)
| Files | Purpose & Key Contents |
| :--- | :--- |
| `mipmap-anydpi-v26/ic_launcher.xml`<br>`mipmap-anydpi-v26/ic_launcher_round.xml` | Adaptive icon definitions (`API 26+`) pairing `ic_launcher_background` and `ic_launcher_foreground` for standard and circular launcher masks. |
| `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` (5 PNGs) | Pre-rendered legacy square/shaped app launcher icons across `1x`–`4x` DPI densities. |
| `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_round.png` (5 PNGs) | Pre-rendered legacy circular app launcher icons across `1x`–`4x` DPI densities. |

### Values (`res/values/`) & Backup XML (`res/xml/`)
| File | Purpose & Key Contents |
| :--- | :--- |
| `res/values/strings.xml` | All user-facing localized UI strings, navigation labels, `contentDescription` accessibility labels, Settings copy, *Talk to Blossom* overlay hints, and Bra toggle copy (`app_name = "Bloom Atlas"`). |
| `res/values/colors.xml` | Base template color XML tokens (`purple_*`, `teal_*`, `black`, `white`). |
| `res/values/themes.xml` | Window splash/base theme `Theme.MyApplication` (`android:Theme.DeviceDefault.NoActionBar`) before Compose `BloomAtlasTheme` takes over. |
| `res/values/firebase_applet_config.xml` | Stores non-secret `recaptcha_site_key` used by `FirebaseAppCheckInitializer` in release builds. |
| `res/xml/backup_rules.xml` | Android Auto Backup rules template referenced by `AndroidManifest.xml` (`android:fullBackupContent`). |
| `res/xml/data_extraction_rules.xml` | Android 12+ cloud-backup / device-transfer rules template referenced by `android:dataExtractionRules`. |

---

## Packaged App Assets (`app/src/main/assets/`)

### 1. MakeHuman Head Assets (`app/src/main/assets/heads/makehuman/`)
Rebuilt offline by `tools/makehuman/build_assets.py` from CC0 MakeHuman base mesh + design weights (`d4.json`) and loaded at runtime by `BlossomMakeHumanHead.kt`:
| File | Purpose & Key Contents |
| :--- | :--- |
| `head.bin` | Little-endian `BAMH` binary v1 mesh (~16.6k vertices, Catmull-Clark subdiv 1, cut above `y = 5.75`) storing positions, normals, face-weighted cylindrical UVs, and triangle indices. |
| `lashes.bin` | Little-endian `BAMH` binary mesh containing MakeHuman upper/lower lash card strips and UVs. |
| `skin.jpg` | `2048x2048` face-weighted cylindrical skin texture re-baked from projected reference renders, applied as relative linear detail over Blossom's chosen skin tone. |
| `lash_alpha.png` | `512x512` procedural alpha-feathered lash card texture sampled in Pass G (`uTexMode = 2.0`). |
| `meta.txt` | Records pinned MakeHuman commit, eyeball sphere-fit centers (`eyeCentreL`, `eyeCentreR`), and median linear texture RGB (`skinMeanRgb`) for runtime alignment and color normalization. |
| `NOTICE.txt` | CC0 1.0 Universal attribution notice for MakeHuman base mesh, targets, and projected textures. |

### 2. Default Voice Set — Studio (`app/src/main/assets/blossom_voice/`)
24 kHz mono WAV recordings by voice actress **Jackie Calistahhh** (CC BY 4.0), trimmed and loudness-matched:
| File(s) | Count | Purpose & Key Contents |
| :--- | :---: | :--- |
| `CREDITS.txt` | 1 | Full CC BY 4.0 attribution and Freesound source ID mapping (`s/711040` .. `s/811791`). |
| `manifest.tsv` | 1 | Tab-separated clip index mapping each filename to arousal category (`HUM`, `SOFT`, `MEDIUM`, `INTENSE`, `CLIMAX`, `AFTER`) and normalized intensity (`0.02..0.98`). |
| **HUM** (`hum_*.wav`) | 3 | `hum_723340_000.wav`, `hum_723344_001.wav`, `hum_723345_002.wav` (Freesound 723340–723345; gentle hums >100 BPM). |
| **SOFT** (`soft_*.wav`) | 20 | `soft_723343_006.wav`, `soft_721207_003.wav`, `soft_714181_009.wav`, `soft_726375_007.wav`, `soft_721400_004.wav`, `soft_720229_008.wav`, `soft_721189_013.wav`, `soft_716663_014.wav`, `soft_811789_022.wav`, `soft_723339_005.wav`, `soft_811789_020.wav`, `soft_811789_019.wav`, `soft_720777_018.wav`, `soft_721402_017.wav`, `soft_722440_011.wav`, `soft_718250_012.wav`, `soft_811789_021.wav`, `soft_723342_015.wav`, `soft_712803_016.wav`, `soft_721394_010.wav`. |
| **MEDIUM** (`medium_*.wav`) | 24 | `medium_723346_039.wav`, `medium_721403_036.wav`, `medium_720775_042.wav`, `medium_714507_033.wav`, `medium_720778_041.wav`, `medium_721191_027.wav`, `medium_721417_044.wav`, `medium_718332_029.wav`, `medium_721175_038.wav`, `medium_712804_026.wav`, `medium_712801_030.wav`, `medium_718330_040.wav`, `medium_713026_024.wav`, `medium_727574_031.wav`, `medium_721192_046.wav`, `medium_722431_032.wav`, `medium_718251_025.wav`, `medium_726374_037.wav`, `medium_716658_043.wav`, `medium_726372_035.wav`, `medium_711040_023.wav`, `medium_718331_034.wav`, `medium_720224_045.wav`, `medium_718254_028.wav`. |
| **INTENSE** (`intense_*.wav`) | 14 | `intense_719818_048.wav`, `intense_734428_054.wav`, `intense_721409_053.wav`, `intense_721415_051.wav`, `intense_721173_055.wav`, `intense_727573_050.wav`, `intense_721416_052.wav`, `intense_718707_059.wav`, `intense_720735_057.wav`, `intense_718711_056.wav`, `intense_722436_058.wav`, `intense_712800_047.wav`, `intense_720776_060.wav`, `intense_727571_049.wav`. |
| **CLIMAX** (`climax_*.wav`) | 9 | `climax_727572_063.wav`, `climax_722439_069.wav`, `climax_722439_068.wav`, `climax_727572_062.wav`, `climax_722437_064.wav`, `climax_722439_067.wav`, `climax_718706_061.wav`, `climax_721412_066.wav`, `climax_721412_065.wav`. |
| **AFTER** (`after_*.wav`) | 6 | `after_721204_075.wav`, `after_722824_071.wav`, `after_811791_070.wav`, `after_722825_072.wav`, `after_722826_073.wav`, `after_718713_074.wav` (post-peak come-down & satisfied sighs). |

### 3. Optional Alt Voice Set (`app/src/main/assets/blossom_voice_alt/`)
24 kHz mono CC0 WAV recordings sourced from Freesound (`Idkyimhere91`, sounds `795910` & `796629`); falls back to Studio or synth for categories not present (`HUM`, `AFTER`):
| File(s) | Count | Purpose & Key Contents |
| :--- | :---: | :--- |
| `CREDITS.txt` | 1 | CC0 public-domain source note for Freesound `s/795910/` and `s/796629/`. |
| `manifest.tsv` | 1 | Category/intensity index (`SOFT`, `MEDIUM`, `INTENSE`, `CLIMAX`) for the 33 Alt WAV files. |
| **SOFT** (`soft_*.wav`) | 9 | `soft_796629_008.wav`, `soft_795910_001.wav`, `soft_795910_005.wav`, `soft_796629_002.wav`, `soft_796629_007.wav`, `soft_795910_004.wav`, `soft_795910_003.wav`, `soft_795910_000.wav`, `soft_795910_006.wav`. |
| **MEDIUM** (`medium_*.wav`) | 12 | `medium_796629_012.wav`, `medium_796629_010.wav`, `medium_796629_016.wav`, `medium_796629_019.wav`, `medium_796629_017.wav`, `medium_796629_020.wav`, `medium_796629_011.wav`, `medium_796629_009.wav`, `medium_796629_015.wav`, `medium_796629_018.wav`, `medium_796629_014.wav`, `medium_796629_013.wav`. |
| **INTENSE** (`intense_*.wav`) | 8 | `intense_796629_022.wav`, `intense_796629_024.wav`, `intense_796629_028.wav`, `intense_796629_023.wav`, `intense_796629_027.wav`, `intense_796629_021.wav`, `intense_796629_025.wav`, `intense_796629_026.wav`. |
| **CLIMAX** (`climax_*.wav`) | 4 | `climax_796629_030.wav`, `climax_796629_031.wav`, `climax_796629_032.wav`, `climax_796629_029.wav`. |

---

## Offline MakeHuman Asset Pipeline (`tools/makehuman/`)

| File | Lines | Purpose & Key Contents |
| :--- | :---: | :--- |
| `tools/makehuman/README.md` | 43 | Instructions for cloning pinned MakeHuman (`a8bc2d54...`) and running the offline texture-projection & `BAMH` export pipeline. |
| `tools/makehuman/.gitignore` | 1 | Ignores Python `__pycache__/`. |
| `tools/makehuman/d4.json` | 1 | Pinned MakeHuman young-adult female morph weight preset `"d4"` (`head-oval`, nose/lip/brow/cheek target weights, lash toggle). |
| `tools/makehuman/build_assets.py` | 176 | Stage-2 builder script: applies `adult_female` + `d4.json` targets, cuts head above `y = 5.75`, runs Catmull-Clark subdivision, computes face-weighted cylindrical UVs, re-bakes `4096²` projected skin texture to `2048²` `skin.jpg` via `push_pull`, exports `head.bin`/`lashes.bin`/`lash_alpha.png`/`meta.txt`/`NOTICE.txt`. |
| `tools/makehuman/spike/mhload.py` | 54 | Loads MakeHuman `base.obj` vertices, UVs, faces, and vertex groups using `MH_DATA`. |
| `tools/makehuman/spike/fitlib.py` | 53 | MakeHuman target discovery, `adult_female(V)` macro blend (25-year floor), `head_faces` slice, and `.mhclo` attachment solver (`fit_mhclo`). |
| `tools/makehuman/spike/subdiv.py` | 60 | Quad/tri Catmull-Clark subdivision surface implementation with face-varying UV subdivision and smooth `vertex_normals`. |
| `tools/makehuman/spike/raster.py` | 50 | CPU triangle rasterizer (`raster_tris`), bilinear sampler, and mipmap-bleed `push_pull` gap filler used by `proj2.py` and `build_assets.py`. |
| `tools/makehuman/spike/lashes.py` | 32 | Generates MakeHuman lash card strip `.obj` and procedural `lash_tex.png` alpha map from vertices `V.npy`. |
| `tools/makehuman/spike/lm_refs.py` | 19 | Runs MediaPipe FaceLandmarker on reference render images (`MH_REFS`). |
| `tools/makehuman/spike/segment.py` | 14 | Runs MediaPipe multiclass `ImageSegmenter` to extract face/hair/body masks from reference renders. |
| `tools/makehuman/spike/lm_img.py` | 13 | Extracts MediaPipe face landmarks on rendered MakeHuman base-mesh images. |
| `tools/makehuman/spike/mh_corr.py` | 30 | Barycentric mapping of MediaPipe landmarks on base renders back to MakeHuman surface vertices. |
| `tools/makehuman/spike/fit.py` | 60 | Stage-1 least-squares morph target solver (`scipy.optimize.lsq_linear`) fitting MakeHuman shape to landmarks. |
| `tools/makehuman/spike/fit2.py` | 104 | Stage-2 joint shape & camera optimizer fitting front, 3/4, and profile silhouettes + near-side landmarks (`fit_V.npy`, `fit_cams.json`). |
| `tools/makehuman/spike/proj2.py` | 87 | Multi-view reference detail-transfer texture projector outputting `out/skin_tex2.png` (`4096²`). |
| `tools/makehuman/spike/design.py` | 34 | Interactive/batch harness building `.obj` meshes, renders, and contact sheets from `designs/<name>.json`. |
| `tools/makehuman/spike/export_fit.py` | 14 | Subdivides and exports `fit_V.npy` into preview `.obj` geometry. |
| `tools/makehuman/spike/render_fit.py` | 23 | Renders untextured/textured `.obj` preview views using `fit_cams.json` and `web/render.js`. |
| `tools/makehuman/spike/render_tex.py` | 19 | Renders textured validation views via headless Chromium + `web/render.js`. |
| `tools/makehuman/spike/web/render.html` | 49 | Three.js WebGL scene viewer HTML loaded by `render.js` for headless reference preview renders. |
| `tools/makehuman/spike/web/render.js` | 11 | Playwright Chromium runner reading a camera/view JSON config and saving headless `.png` screenshots. |

---

## Workspace Attachment & Screenshot Media (`public/assets/aistudio/`)

| Path | Count | Purpose |
| :--- | :---: | :--- |
| `public/assets/aistudio/*` | 351 | User-uploaded device screenshots, anatomical/portrait reference frames, and debug visual captures stored in the AI Studio workspace (outside `app/` so they are not compiled into the Android APK). |
<!-- AI Studio sync refresh 2026-12-22 -->
