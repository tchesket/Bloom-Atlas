# Bloom Atlas Documentation Index (`v120.0`)

Welcome to the documentation tree for **Bloom Atlas** (`com.aistudio.bloomatlas.vrmqtx`, `versionCode = 120`, `versionName = "120.0"`).  
Everything under `docs/` documents the real codebase on disk—its procedural 3D character (**Blossom**), OpenGL ES 2.0 engine, interactive physiology & audio systems, Talk to Blossom (Alpha), educational screens, unit/Robolectric audits, assets, and offline MakeHuman tooling.

---

## Folder Map

```text
docs/
├── README.md                              # This master index & reading guide
├── 3D_RENDERING_ARCHITECTURE.md           # High-level 3D world coordinates, meshes, passes & "Where do I edit X?"
├── LLM_FAQ.md                             # Critical gotchas, invariants & lessons learned for AI assistants & engineers
├── systems/
│   ├── STATE_AND_BETA_SWITCHES.md         # Session state hoisting, VulvaRealism (19), Astra (6), Heads (6), "All off" rules
│   └── SHADER_AND_MESH_CONTRACTS.md       # 10-float vertex stride, secondary attributes, 9 fragment chunks & Passes A–K
├── reference/
│   ├── FILES_ROOT_BUILD_AND_CONFIG.md     # Root files, Gradle/wrapper, CI, Firebase/secrets, existing docs & specs/plans
│   ├── FILES_APP_DATA_SCREENS_AND_THEME.md# Manifest, MainActivity, data/ai, data/model, data/repository, screens, theme
│   ├── FILES_UI_COMPONENTS_AND_3D_ENGINE.md# All 48 files in app/src/main/java/com/example/ui/components/
│   ├── FILES_TESTS_AND_AUDITS.md          # All 45 test & forensic audit files in app/src/test/java/com/example/
│   └── FILES_ASSETS_RESOURCES_AND_TOOLS.md# All res/, assets/ (voice WAVs & MakeHuman bins), tools/makehuman/, public assets
├── images/                                # Pre-rendered offline reference previews used by README.md
└── superpowers/
    ├── specs/                             # Approved design specs (Heads picker, Profile/Nose, Experimental Vulva, Switches)
    └── plans/                             # Step-by-step implementation plans matching each spec
```

---

## Recommended Reading Order

### For an LLM or New Contributor Onboarding Quickly
1. **[`LLM_FAQ.md`](LLM_FAQ.md)** — Read this *before* editing any 3D mesh, rig, shader, or session toggle. It explains the JVM 65 KB shader string limit, bit-identical fallback vs. live default states, immutable rest caches, `aBodyBindHole` attribute overloading, and Compose `LazyColumn` state hoisting.
2. **[`3D_RENDERING_ARCHITECTURE.md`](3D_RENDERING_ARCHITECTURE.md)** — World coordinate frame, draw order, seam fixes, and the **"Where do I edit X?"** cheat sheet.
3. **[`systems/STATE_AND_BETA_SWITCHES.md`](systems/STATE_AND_BETA_SWITCHES.md)** & **[`systems/SHADER_AND_MESH_CONTRACTS.md`](systems/SHADER_AND_MESH_CONTRACTS.md)** — Exact flag wiring and GLSL/mesh contracts.

### Looking Up Any Specific File in the Repository
Use the five complete inventories under `docs/reference/`:
- **Root, Gradle, CI, Firebase & Docs:** [`reference/FILES_ROOT_BUILD_AND_CONFIG.md`](reference/FILES_ROOT_BUILD_AND_CONFIG.md)
- **App Shell, Data, AI Chat, ViewModel, Screens & Theme:** [`reference/FILES_APP_DATA_SCREENS_AND_THEME.md`](reference/FILES_APP_DATA_SCREENS_AND_THEME.md)
- **3D Engine, Rigs, Audio, Touch, Canvases (`ui/components/`):** [`reference/FILES_UI_COMPONENTS_AND_3D_ENGINE.md`](reference/FILES_UI_COMPONENTS_AND_3D_ENGINE.md)
- **Unit & Robolectric Regression Suites (`src/test/`):** [`reference/FILES_TESTS_AND_AUDITS.md`](reference/FILES_TESTS_AND_AUDITS.md)
- **Android Resources, Voice Clips, MakeHuman Binary Assets & Scripts:** [`reference/FILES_ASSETS_RESOURCES_AND_TOOLS.md`](reference/FILES_ASSETS_RESOURCES_AND_TOOLS.md)
<!-- AI Studio sync refresh 2026-12-22 -->
