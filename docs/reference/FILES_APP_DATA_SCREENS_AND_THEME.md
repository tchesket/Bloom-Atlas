# File Reference: App Shell, Data, AI, ViewModel, Screens & Theme

Complete per-file reference for `AndroidManifest.xml`, `MainActivity.kt`, and all files under `app/src/main/java/com/example/data/`, `ui/viewmodel/`, `ui/screens/`, and `ui/theme/`.

---

## Manifest & Entry Point

| File | Purpose & Key Contents |
| :--- | :--- |
| `app/src/main/AndroidManifest.xml` | Declares `INTERNET`, `VIBRATE`, and runtime `RECORD_AUDIO` permissions; `<queries>` intent for `android.speech.RecognitionService` (voice dictation); application backup rules; launcher icon/label; and exported single-activity `MainActivity`. |
| `app/src/main/java/com/example/MainActivity.kt` | Single-activity Compose entry point (`327` lines). Initializes `MakeHumanHeadAssets.opener` from `applicationContext.assets`, calls `configureAppCheck(this, intent)` before UI/ViewModels, enables edge-to-edge, hosts `BloomAtlasApp`, adapts between bottom `NavigationBar` (`< 600.dp`) and `NavigationRail` (`>= 600.dp`), and dispatches `AtlasTab` screens and full-screen `AtlasOverlay` composables. |

---

## Data & AI (`app/src/main/java/com/example/data/`)

### `data/ai/`
| File | Purpose & Key Contents |
| :--- | :--- |
| `BlossomGeminiBackend.kt` | Defines `BlossomLlmProvider` (`OPENAI`, `GEMINI`), `BlossomGeminiBackend` interface, and `FirebaseAiBlossomGeminiBackend` (`gemini-3.8-flash` via `Firebase.ai.generativeModel` + strict `Schema.obj(...)` structured JSON output, App Check attestation, 60 s timeout, zero API keys). |
| `BlossomTalkEngine.kt` | Core engine (`1,499` lines) for *Talk to Blossom (Alpha)*. Defines `BlossomActionType` (physical 3D rig actions like `SPREAD_LABIA`, `LEG_SPREAD`, `NOD_YES`, `OPEN_MOUTH`, `SIGH`, `BREAST_HOLD`, etc.), `BlossomEmotion`, `BlossomBodyContextSnapshot`, `BLOSSOM_SYSTEM_PROMPT`, OpenAI HTTP client (`OkHttp`), Gemini delegation, connection testing, strict JSON parser/clamping, and conversation history limits (`MAX_HISTORY_TURNS`). |
| `FirebaseAppCheckInitializer.kt` | Configures `FirebaseApp` and Firebase App Check deterministically at startup: injects `FIREBASE_APPCHECK_DEBUG_TOKEN` via synchronous `SharedPreferences.commit()` + `DebugAppCheckProviderFactory` in debug builds, or `RecaptchaAppCheckProviderFactory` using `recaptcha_site_key` in release builds. |
| `OpenAiApiKeyStore.kt` | Encrypts/decrypts the user's optional OpenAI API key using 256-bit AES-GCM (`AndroidKeystoreAesGcmProvider`) with a fresh 12-byte IV per save and writes only to `context.noBackupFilesDir`. Detects Keystore invalidation or tampering via `OpenAiKeyStatus` (`NOT_SET`, `SAVED`, `NEEDS_REENTRY`). |

### `data/model/`
| File | Purpose & Key Contents |
| :--- | :--- |
| `AtlasModels.kt` | Core domain models & enums: `AtlasTab` (`ANATOMY`, `DIVERSITY`, `LEARN`, `RESOURCES`, `SETTINGS`), `AnatomyViewType` (`EXTERNAL_VULVA`, `INTERNAL_CLITORAL`, `PELVIC_FLOOR`), `SensitivityTier`, `AnatomyPart`, `AudienceMode`, `ArticleCategory`, `GuideArticle`, `CyclePhase`, `MythCard`, `GlossaryTerm`, `VulvaStudy`, `DiversityTrait`, `WikimediaPhotoCategory`, `WikimediaPhotoItem`, and `MedicalPlateAsset`. |

### `data/repository/`
| File | Purpose & Key Contents |
| :--- | :--- |
| `AnatomyContentData.kt` | Curated static anatomical atlas dataset: numbered structures across External Vulva, Internal Clitoral & Vestibular Network, and Pelvic Floor Views, including function, arousal/pleasure notes, myth-vs-fact cards, partner/educator notes, normalized diagram coordinates, and linked deep-dive article IDs. |
| `ArticlesAndResourcesData.kt` | Rich educational library content: multi-section `GuideArticle` entries, menstrual `CyclePhase` data, interactive `MythCard` decks, `GlossaryTerm` A–Z entries, and vetted external sexual health & diversity archive URLs. |
| `DiversityStudyGenerator.kt` | Procedural generator creating diverse schematic `VulvaStudy` cards (`NaturalTonePalette`, inner/outer symmetry variations, hood coverage, edge ruffling) for both the Illustrated Diversity Feed and the Spectrum Lab. |
| `PreferencesRepository.kt` | Android DataStore (`bloom_atlas_prefs`) persistence repository storing article/study bookmarks, mastered myth IDs, `audienceMode`, `showExtraBetaOptions`, `talkToBlossomAlphaEnabled`, `talkToBlossomVoiceEnabled`, and `talkLlmProvider`. |
| `WikimediaMediaRepository.kt` | Network repository querying Wikimedia Commons MediaWiki API (`commons.wikimedia.org/w/api.php`) for educational anatomy plates (`MedicalPlateAsset`) and paginated real photography (`WikimediaPhotoPage`) filtered by `WikimediaPhotoCategory`. |

---

## ViewModel (`app/src/main/java/com/example/ui/viewmodel/`)

| File | Purpose & Key Contents |
| :--- | :--- |
| `AtlasViewModel.kt` | Application `AndroidViewModel` (`937` lines) owning `AtlasUiState` (`StateFlow`), `blossomViewportState: BlossomViewportSessionState` (hoisted above Compose `LazyColumn`), coroutine jobs for Wikimedia loading, DataStore synchronization, Talk to Blossom turns, and OpenAI/Gemini connection tests. Exposes `createForTesting(...)` factory for unit tests. |

---

## Screens (`app/src/main/java/com/example/ui/screens/`)

| File | Purpose & Key Contents |
| :--- | :--- |
| `AnatomyScreen.kt` | Primary Atlas tab: view selector (External Vulva, Internal Clitoral, Pelvic Floor), 3D/2D/Photo display switcher (`VulvaDisplayMode`), hosts `InteractiveVulva3DCanvas` / `InteractiveVulvaCanvas` / `InteractiveAnatomyCanvas` + `BlossomTalkOverlay`, tone palette selector, Hold Open / Reset / Haptics controls, and `StructureInspectorCard`. |
| `ArticleAndToolsScreens.kt` | Full-screen overlay destinations (`AtlasOverlay`) with `BackHandler`: `ArticleDetailScreen` (reading-lens framing + bookmarks), `StudyDetailScreen`, `SpectrumLabScreen` (interactive multi-slider morphological explorer), and `PhotoLightboxScreen`. |
| `DiversityFeedScreen.kt` | Diversity tab toggling between Wikimedia Commons `RealPhotoFeedSection` (with educational adult gate, category filters, optional privacy blur, per-card unblur, lightbox) and `IllustratedDiversityFeedSection` (trait filters, infinite study cards, Spectrum Lab launcher). |
| `InteractiveExplorersScreens.kt` | Full-screen learning mini-tools (`BackHandler`): `CycleExplorerScreen` (interactive 28-day phase wheel & hormone/symptom details), `MythQuizScreen` (flip/answer cards with mastery tracking), and `GlossaryScreen` (searchable A–Z terminology). |
| `LearnScreen.kt` | Knowledge Library tab: keyword search bar, `AudienceMode` reading-lens chips, interactive mini-tool launch cards (Cycle Wheel, Myth Buster, A–Z Glossary), category filter pills, and bookmarked article cards. |
| `ResourcesScreen.kt` | Links & Library tab: saved bookmarked articles & diversity studies plus curated external educational resources (`ExternalResourceCard`) launched via `LinkOpener`. |
| `SettingsScreen.kt` | Settings tab: `Show Extra Beta Options` toggle, Tactile Haptics toggle, default Reading Lens selector, **Alpha Lab** configuration for *Talk to Blossom* (`Enable`, LLM provider switcher OpenAI vs. Gemini, AES-GCM encrypted OpenAI API key input/save/remove/status, live connection tester), and app version footer. |

---

## Material 3 Theme (`app/src/main/java/com/example/ui/theme/`)

| File | Purpose & Key Contents |
| :--- | :--- |
| `Color.kt` | Editorial botanical & anatomical Material 3 color palette tokens (`TerracottaPrimary`, `SageSecondary`, warm blush/cream surface containers, light & dark schemes). |
| `Theme.kt` | `BloomAtlasTheme` configuring Material 3 `LightColorScheme` / `DarkColorScheme` (dynamic color disabled to preserve curated clinical warmth), `BloomTypography`, and status bar appearance. |
| `Type.kt` | Defines `FrauncesFontFamily` (serif display headings from `res/font/fraunces.ttf`), `PlusJakartaSansFontFamily` (clean UI/body from `res/font/plus_jakarta_sans.ttf`), and the full Material 3 `BloomTypography` scale. |
<!-- AI Studio sync refresh 2026-12-22 -->
