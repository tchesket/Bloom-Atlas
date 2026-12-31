package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnatomyPart
import com.example.data.model.AnatomyViewType
import com.example.data.model.ArticleCategory
import com.example.data.model.AtlasTab
import com.example.data.model.AudienceMode
import com.example.data.model.DiversityTrait
import com.example.data.model.GuideArticle
import com.example.data.model.MedicalPlateAsset
import com.example.data.model.VulvaStudy
import com.example.data.model.WikimediaPhotoCategory
import com.example.data.model.WikimediaPhotoItem
import com.example.data.repository.AnatomyContentData
import com.example.data.repository.ArticlesAndResourcesData
import com.example.data.repository.DiversityStudyGenerator
import com.example.data.repository.PreferencesRepository
import com.example.data.ai.AndroidKeystoreOpenAiKeyStore
import com.example.data.ai.BlossomChatTurn
import com.example.data.ai.BlossomLlmProvider
import com.example.data.ai.BlossomTalkActionBatch
import com.example.data.ai.BlossomTalkEngine
import com.example.data.ai.BlossomTalkErrorCategory
import com.example.data.ai.BlossomTalkException
import com.example.data.ai.BlossomTalkStatus
import com.example.data.ai.BlossomTalkUiState
import com.example.data.ai.OpenAiApiKeyStore
import com.example.data.ai.OpenAiKeyStatus
import com.example.data.repository.WikimediaMediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AtlasOverlay {
    data object None : AtlasOverlay
    data class ArticleDetail(val article: GuideArticle) : AtlasOverlay
    data object Glossary : AtlasOverlay
    data object MythQuiz : AtlasOverlay
    data object CycleExplorer : AtlasOverlay
    data object SpectrumLab : AtlasOverlay
    data class StudyDetail(val study: VulvaStudy) : AtlasOverlay
    data class PhotoLightbox(val photo: WikimediaPhotoItem) : AtlasOverlay
}

data class SpectrumLabState(
    val leftProjection: Float = 0.55f,
    val rightProjection: Float = 0.42f,
    val outerFullness: Float = 0.60f,
    val hoodCoverage: Float = 0.52f,
    val ruffleFactor: Float = 0.48f,
    val paletteIndex: Int = 1
)

enum class DiversityViewMode(val label: String) {
    PHOTO_ARCHIVES("Real Photo Feed"),
    ILLUSTRATED_FEED("Illustrated & Lab")
}

enum class VulvaDisplayMode(val label: String) {
    STUDIO_3D("3D Studio"),
    PAINTED_2D("2D Painted"),
    PHOTO_REFERENCE("Photo Ref")
}

sealed interface OpenAiConnectionTestState {
    data object Idle : OpenAiConnectionTestState
    data object Testing : OpenAiConnectionTestState
    data class Success(
        val message: String,
        val elapsedMs: Long,
        val requestId: String? = null
    ) : OpenAiConnectionTestState

    data class Failure(
        val message: String,
        val httpStatus: Int? = null,
        val requestId: String? = null
    ) : OpenAiConnectionTestState
}

data class AtlasUiState(
    val activeTab: AtlasTab = AtlasTab.ANATOMY,
    val overlay: AtlasOverlay = AtlasOverlay.None,
    val audienceMode: AudienceMode = AudienceMode.EVERYONE,

    // Interactive Anatomy, Deformable Vulva & Haptics state
    val selectedView: AnatomyViewType = AnatomyViewType.EXTERNAL_VULVA,
    val selectedPartId: String = "ext_hood",
    val showDiagramLabels: Boolean = false,
    val vulvaDisplayMode: VulvaDisplayMode = VulvaDisplayMode.STUDIO_3D,
    val holdVulvaOpen: Boolean = false,
    val vulvaResetTrigger: Int = 0,
    val vulvaToneIndex: Int = 1,
    val useMedicalPlates: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val touchExploreMode: Boolean = false,
    val medicalPlates: Map<AnatomyViewType, MedicalPlateAsset> = emptyMap(),

    // Diversity Tab — Native Wikimedia Commons Real Photo Feed + Illustrated Feed
    val diversityViewMode: DiversityViewMode = DiversityViewMode.PHOTO_ARCHIVES,
    val hasConfirmedAdultEducationalGate: Boolean = false,
    val selectedPhotoCategory: WikimediaPhotoCategory = WikimediaPhotoCategory.ALL_VULVAS,
    val wikimediaPhotos: List<WikimediaPhotoItem> = emptyList(),
    val photoContinueToken: String? = null,
    val hasMorePhotos: Boolean = true,
    val isLoadingPhotos: Boolean = false,
    val photoFeedError: String? = null,
    val privacyBlurEnabled: Boolean = false,
    val unblurredPhotoIds: Set<Long> = emptySet(),

    // Illustrated Diversity Feed & Spectrum Lab
    val selectedTrait: DiversityTrait = DiversityTrait.ALL,
    val diversityFeed: List<VulvaStudy> = emptyList(),
    val nextStudyNumber: Int = 1,
    val spectrumLab: SpectrumLabState = SpectrumLabState(),

    // Learn state
    val searchQuery: String = "",
    val selectedArticleCategory: ArticleCategory = ArticleCategory.ALL,
    val selectedCyclePhaseId: String = "follicular",

    // Persisted preferences
    val bookmarkedArticleIds: Set<String> = emptySet(),
    val bookmarkedStudyNumbers: Set<Int> = emptySet(),
    val masteredMythIds: Set<String> = emptySet(),
    val showExtraBetaOptions: Boolean = false,
    val showAdvancedRenderingOptions: Boolean = false,
    val talkToBlossomAlphaEnabled: Boolean = false,
    val freeMovementAlphaEnabled: Boolean = false,
    val poseByDraggingEnabled: Boolean = true,
    val naturalMovementEnabled: Boolean = false,
    val firmMusclesEnabled: Boolean = false,
    val talkToBlossomVoiceEnabled: Boolean = true,
    val talkLlmProvider: BlossomLlmProvider = BlossomLlmProvider.OPENAI,
    val openAiKeyStatus: OpenAiKeyStatus = OpenAiKeyStatus.NOT_SET,
    val openAiKeyFeedback: String? = null,
    val openAiConnectionTestState: OpenAiConnectionTestState = OpenAiConnectionTestState.Idle,
    val talkState: BlossomTalkUiState = BlossomTalkUiState()
) {
    val currentViewParts: List<AnatomyPart>
        get() = AnatomyContentData.anatomyParts.filter { it.viewType == selectedView }

    val selectedPart: AnatomyPart?
        get() = currentViewParts.firstOrNull { it.id == selectedPartId } ?: currentViewParts.firstOrNull()

    val currentMedicalPlate: MedicalPlateAsset?
        get() = medicalPlates[selectedView]

    val filteredArticles: List<GuideArticle>
        get() = ArticlesAndResourcesData.articles.filter { article ->
            val matchesCategory = selectedArticleCategory == ArticleCategory.ALL ||
                article.category == selectedArticleCategory
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                article.title.lowercase().contains(q) ||
                article.subtitle.lowercase().contains(q) ||
                article.summary.lowercase().contains(q) ||
                article.sections.any {
                    it.heading.lowercase().contains(q) || it.body.lowercase().contains(q)
                }
            matchesCategory && matchesQuery
        }
}

class AtlasViewModel private constructor(
    application: Application,
    private val apiKeyStore: OpenAiApiKeyStore,
    private val talkEngine: BlossomTalkEngine,
    skipBackgroundPreloads: Boolean
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        apiKeyStore = AndroidKeystoreOpenAiKeyStore(application.applicationContext)
    )

    private constructor(
        application: Application,
        apiKeyStore: OpenAiApiKeyStore
    ) : this(
        application = application,
        apiKeyStore = apiKeyStore,
        talkEngine = BlossomTalkEngine(apiKeyStore = apiKeyStore),
        skipBackgroundPreloads = false
    )

    private val preferencesRepository = PreferencesRepository(application.applicationContext)

    /**
     * Scroll- and tab-persistent session state for Blossom's 3D viewport (v19.0).
     * Prevents `LazyColumn` item disposal or tab navigation from resetting Blossom's animations,
     * self-spread pose, tissue/leg/head positions, camera framing, heart rate, or Beta Lab settings.
     */
    val blossomViewportState = com.example.ui.components.BlossomViewportSessionState()

    private val _uiState = MutableStateFlow(
        AtlasUiState(openAiKeyStatus = apiKeyStore.getStatus())
    )
    val uiState: StateFlow<AtlasUiState> = _uiState.asStateFlow()

    private var photoLoadJob: Job? = null
    private var talkJob: Job? = null
    private var connectionTestJob: Job? = null
    private var activeTalkRequestId: Long = 0L
    private var activeConnectionTestId: Long = 0L
    private var nextTalkActionToken: Int = 0

    init {
        loadInitialDiversityFeed(DiversityTrait.ALL)
        if (!skipBackgroundPreloads) {
            loadMedicalPlates()
            viewModelScope.launch {
                preferencesRepository.preferencesFlow.collect { prefs ->
                    _uiState.update { state ->
                        state.copy(
                            bookmarkedArticleIds = prefs.bookmarkedArticleIds,
                            bookmarkedStudyNumbers = prefs.bookmarkedStudyNumbers,
                            masteredMythIds = prefs.masteredMythIds,
                            audienceMode = prefs.audienceMode,
                            showExtraBetaOptions = prefs.showExtraBetaOptions,
                            showAdvancedRenderingOptions = prefs.showAdvancedRenderingOptions,
                            talkToBlossomAlphaEnabled = prefs.talkToBlossomAlphaEnabled,
                            freeMovementAlphaEnabled = prefs.freeMovementAlphaEnabled,
                            poseByDraggingEnabled = prefs.poseByDraggingEnabled,
                            naturalMovementEnabled = prefs.naturalMovementEnabled,
                            firmMusclesEnabled = prefs.firmMusclesEnabled,
                            talkToBlossomVoiceEnabled = prefs.talkToBlossomVoiceEnabled,
                            talkLlmProvider = prefs.talkLlmProvider
                        )
                    }
                }
            }
        }
    }

    internal companion object {
        fun createForTesting(
            application: Application,
            apiKeyStore: OpenAiApiKeyStore,
            talkEngine: BlossomTalkEngine
        ): AtlasViewModel = AtlasViewModel(
            application = application,
            apiKeyStore = apiKeyStore,
            talkEngine = talkEngine,
            skipBackgroundPreloads = true
        )
    }

    private fun loadMedicalPlates() {
        viewModelScope.launch {
            val plates = WikimediaMediaRepository.fetchMedicalPlates()
            if (plates.isNotEmpty()) {
                _uiState.update { it.copy(medicalPlates = plates) }
            }
        }
    }

    fun selectTab(tab: AtlasTab) {
        _uiState.update { it.copy(activeTab = tab, overlay = AtlasOverlay.None) }
    }

    fun selectAnatomyView(viewType: AnatomyViewType) {
        val defaultPart = AnatomyContentData.anatomyParts.firstOrNull { it.viewType == viewType }
        _uiState.update {
            it.copy(
                selectedView = viewType,
                selectedPartId = defaultPart?.id ?: it.selectedPartId
            )
        }
    }

    fun selectAnatomyPart(partId: String) {
        _uiState.update { it.copy(selectedPartId = partId) }
    }

    fun toggleDiagramLabels() {
        _uiState.update { it.copy(showDiagramLabels = !it.showDiagramLabels) }
    }

    fun selectVulvaDisplayMode(mode: VulvaDisplayMode) {
        _uiState.update { it.copy(vulvaDisplayMode = mode) }
    }

    fun toggleHoldVulvaOpen() {
        _uiState.update { it.copy(holdVulvaOpen = !it.holdVulvaOpen) }
    }

    fun resetVulvaTissue() {
        _uiState.update {
            it.copy(
                holdVulvaOpen = false,
                vulvaResetTrigger = it.vulvaResetTrigger + 1
            )
        }
    }

    fun selectVulvaTone(index: Int) {
        _uiState.update { it.copy(vulvaToneIndex = index) }
    }

    fun toggleUseMedicalPlates() {
        _uiState.update { it.copy(useMedicalPlates = !it.useMedicalPlates) }
    }

    fun toggleHaptics() {
        _uiState.update { it.copy(hapticsEnabled = !it.hapticsEnabled) }
    }

    fun toggleTouchExplore() {
        _uiState.update { it.copy(touchExploreMode = !it.touchExploreMode) }
    }

    fun selectDiversityViewMode(mode: DiversityViewMode) {
        _uiState.update { it.copy(diversityViewMode = mode) }
        if (mode == DiversityViewMode.PHOTO_ARCHIVES &&
            _uiState.value.hasConfirmedAdultEducationalGate &&
            _uiState.value.wikimediaPhotos.isEmpty()
        ) {
            loadMoreRealPhotos()
        }
    }

    fun confirmAdultEducationalGate() {
        _uiState.update { it.copy(hasConfirmedAdultEducationalGate = true) }
        if (_uiState.value.wikimediaPhotos.isEmpty()) {
            loadMoreRealPhotos()
        }
    }

    fun selectPhotoCategory(category: WikimediaPhotoCategory) {
        if (_uiState.value.selectedPhotoCategory == category && _uiState.value.wikimediaPhotos.isNotEmpty()) {
            return
        }
        photoLoadJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPhotoCategory = category,
                wikimediaPhotos = emptyList(),
                photoContinueToken = null,
                hasMorePhotos = true,
                isLoadingPhotos = false,
                photoFeedError = null,
                unblurredPhotoIds = emptySet()
            )
        }
        loadMoreRealPhotos()
    }

    fun retryRealPhotos() {
        _uiState.update { it.copy(photoFeedError = null) }
        loadMoreRealPhotos()
    }

    fun loadMoreRealPhotos() {
        val current = _uiState.value
        if (current.isLoadingPhotos || !current.hasMorePhotos) return

        photoLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPhotos = true, photoFeedError = null) }
            val result = WikimediaMediaRepository.fetchDiversityPhotos(
                category = current.selectedPhotoCategory,
                continueToken = current.photoContinueToken
            )
            result.fold(
                onSuccess = { page ->
                    _uiState.update { state ->
                        val existingIds = state.wikimediaPhotos.map { it.pageId }.toHashSet()
                        val uniqueNew = page.items.filter { it.pageId !in existingIds }
                        state.copy(
                            wikimediaPhotos = state.wikimediaPhotos + uniqueNew,
                            photoContinueToken = page.nextContinueToken,
                            hasMorePhotos = page.nextContinueToken != null,
                            isLoadingPhotos = false,
                            photoFeedError = null
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingPhotos = false,
                            photoFeedError = "Unable to reach Wikimedia Commons right now. Check your connection and tap Retry."
                        )
                    }
                }
            )
        }
    }

    fun togglePrivacyBlur() {
        _uiState.update {
            it.copy(
                privacyBlurEnabled = !it.privacyBlurEnabled,
                unblurredPhotoIds = emptySet()
            )
        }
    }

    fun toggleUnblurPhoto(pageId: Long) {
        _uiState.update { state ->
            val updated = if (pageId in state.unblurredPhotoIds) {
                state.unblurredPhotoIds - pageId
            } else {
                state.unblurredPhotoIds + pageId
            }
            state.copy(unblurredPhotoIds = updated)
        }
    }

    fun openPhotoLightbox(photo: WikimediaPhotoItem) {
        _uiState.update { it.copy(overlay = AtlasOverlay.PhotoLightbox(photo)) }
    }

    fun selectDiversityTrait(trait: DiversityTrait) {
        if (_uiState.value.selectedTrait == trait && _uiState.value.diversityFeed.isNotEmpty()) return
        loadInitialDiversityFeed(trait)
    }

    private fun loadInitialDiversityFeed(trait: DiversityTrait) {
        val batch = DiversityStudyGenerator.generateBatch(startNumber = 1, count = 14, filter = trait)
        val nextNum = (batch.lastOrNull()?.studyNumber ?: 0) + 1
        _uiState.update {
            it.copy(
                selectedTrait = trait,
                diversityFeed = batch,
                nextStudyNumber = nextNum
            )
        }
    }

    fun loadMoreDiversityStudies() {
        val current = _uiState.value
        val nextBatch = DiversityStudyGenerator.generateBatch(
            startNumber = current.nextStudyNumber,
            count = 12,
            filter = current.selectedTrait
        )
        val newNext = (nextBatch.lastOrNull()?.studyNumber ?: current.nextStudyNumber) + 1
        _uiState.update {
            it.copy(
                diversityFeed = it.diversityFeed + nextBatch,
                nextStudyNumber = newNext
            )
        }
    }

    fun updateSpectrumLab(transform: (SpectrumLabState) -> SpectrumLabState) {
        _uiState.update { it.copy(spectrumLab = transform(it.spectrumLab)) }
    }

    fun randomizeSpectrumLab() {
        val randomStudy = DiversityStudyGenerator.generateSingle(
            studyNumber = (100..9999).random()
        )
        _uiState.update {
            it.copy(
                spectrumLab = SpectrumLabState(
                    leftProjection = randomStudy.innerLeftProjection,
                    rightProjection = randomStudy.innerRightProjection,
                    outerFullness = randomStudy.outerFullness,
                    hoodCoverage = randomStudy.hoodCoverage,
                    ruffleFactor = randomStudy.ruffleFactor,
                    paletteIndex = randomStudy.paletteIndex
                )
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectArticleCategory(category: ArticleCategory) {
        _uiState.update { it.copy(selectedArticleCategory = category) }
    }

    fun selectCyclePhase(phaseId: String) {
        _uiState.update { it.copy(selectedCyclePhaseId = phaseId) }
    }

    fun openArticleById(articleId: String) {
        val article = ArticlesAndResourcesData.articles.firstOrNull { it.id == articleId } ?: return
        _uiState.update { it.copy(overlay = AtlasOverlay.ArticleDetail(article)) }
    }

    fun openArticle(article: GuideArticle) {
        _uiState.update { it.copy(overlay = AtlasOverlay.ArticleDetail(article)) }
    }

    fun openStudyDetail(study: VulvaStudy) {
        _uiState.update { it.copy(overlay = AtlasOverlay.StudyDetail(study)) }
    }

    fun openStudyByNumber(studyNumber: Int) {
        val study = DiversityStudyGenerator.generateSingle(studyNumber)
        _uiState.update { it.copy(overlay = AtlasOverlay.StudyDetail(study)) }
    }

    fun openGlossary() {
        _uiState.update { it.copy(overlay = AtlasOverlay.Glossary) }
    }

    fun openMythQuiz() {
        _uiState.update { it.copy(overlay = AtlasOverlay.MythQuiz) }
    }

    fun openCycleExplorer() {
        _uiState.update { it.copy(overlay = AtlasOverlay.CycleExplorer) }
    }

    fun openSpectrumLab() {
        _uiState.update { it.copy(overlay = AtlasOverlay.SpectrumLab) }
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = AtlasOverlay.None) }
    }

    fun setAudienceMode(mode: AudienceMode) {
        viewModelScope.launch {
            preferencesRepository.setAudienceMode(mode)
        }
    }

    fun toggleArticleBookmark(articleId: String) {
        viewModelScope.launch {
            preferencesRepository.toggleArticleBookmark(articleId)
        }
    }

    fun toggleStudyBookmark(studyNumber: Int) {
        viewModelScope.launch {
            preferencesRepository.toggleStudyBookmark(studyNumber)
        }
    }

    fun markMythMastered(mythId: String) {
        viewModelScope.launch {
            preferencesRepository.markMythMastered(mythId)
        }
    }

    fun setShowExtraBetaOptions(show: Boolean) {
        _uiState.update { it.copy(showExtraBetaOptions = show) }
        viewModelScope.launch {
            preferencesRepository.setShowExtraBetaOptions(show)
        }
    }

    fun setShowAdvancedRenderingOptions(show: Boolean) {
        _uiState.update { it.copy(showAdvancedRenderingOptions = show) }
        viewModelScope.launch {
            preferencesRepository.setShowAdvancedRenderingOptions(show)
        }
    }

    fun setTalkToBlossomAlphaEnabled(enabled: Boolean) {
        if (!enabled) {
            cancelInFlightTalkRequest()
        }
        val currentKeyStatus = apiKeyStore.getStatus()
        _uiState.update { state ->
            state.copy(
                talkToBlossomAlphaEnabled = enabled,
                openAiKeyStatus = currentKeyStatus,
                talkState = if (enabled) state.talkState else BlossomTalkUiState()
            )
        }
        viewModelScope.launch {
            preferencesRepository.setTalkToBlossomAlphaEnabled(enabled)
        }
    }

    fun setFreeMovementAlphaEnabled(enabled: Boolean) {
        _uiState.update { it.copy(freeMovementAlphaEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setFreeMovementAlphaEnabled(enabled)
        }
    }

    fun setPoseByDraggingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(poseByDraggingEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setPoseByDraggingEnabled(enabled)
        }
    }

    fun setNaturalMovementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(naturalMovementEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setNaturalMovementEnabled(enabled)
        }
    }

    fun setFirmMusclesEnabled(enabled: Boolean) {
        _uiState.update { it.copy(firmMusclesEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setFirmMusclesEnabled(enabled)
        }
    }

    fun setTalkToBlossomVoiceEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                talkToBlossomVoiceEnabled = enabled,
                talkState = if (enabled) state.talkState else state.talkState.copy(isSpeaking = false)
            )
        }
        viewModelScope.launch {
            preferencesRepository.setTalkToBlossomVoiceEnabled(enabled)
        }
    }

    fun setTalkLlmProvider(provider: BlossomLlmProvider) {
        if (_uiState.value.talkLlmProvider == provider) return
        cancelInFlightTalkRequest()
        cancelInFlightConnectionTest()
        _uiState.update { state ->
            val currentErrCat = (state.talkState.status as? BlossomTalkStatus.Error)?.category
            val clearStaleTalkError = state.talkState.status is BlossomTalkStatus.Thinking ||
                (provider == BlossomLlmProvider.GEMINI && currentErrCat in setOf(
                    BlossomTalkErrorCategory.MISSING_KEY,
                    BlossomTalkErrorCategory.KEY_NEEDS_REENTRY,
                    BlossomTalkErrorCategory.UNAUTHORIZED
                ))
            state.copy(
                talkLlmProvider = provider,
                openAiConnectionTestState = OpenAiConnectionTestState.Idle,
                talkState = if (clearStaleTalkError) {
                    state.talkState.copy(
                        status = BlossomTalkStatus.Idle,
                        isBubbleVisible = false,
                        isSpeaking = false
                    )
                } else {
                    state.talkState
                }
            )
        }
        viewModelScope.launch {
            preferencesRepository.setTalkLlmProvider(provider)
        }
    }

    fun saveOpenAiApiKey(rawKey: String): Boolean {
        cancelInFlightTalkRequest()
        cancelInFlightConnectionTest()
        val saved = apiKeyStore.saveKey(rawKey)
        val status = apiKeyStore.getStatus()
        _uiState.update { state ->
            state.copy(
                openAiKeyStatus = status,
                openAiKeyFeedback = if (saved) {
                    "Key saved"
                } else {
                    "Enter a valid OpenAI API key without spaces or line breaks."
                },
                openAiConnectionTestState = OpenAiConnectionTestState.Idle,
                talkState = if (state.talkState.status is BlossomTalkStatus.Thinking ||
                    (state.talkState.status as? BlossomTalkStatus.Error)?.category in setOf(
                        BlossomTalkErrorCategory.MISSING_KEY,
                        BlossomTalkErrorCategory.KEY_NEEDS_REENTRY,
                        BlossomTalkErrorCategory.UNAUTHORIZED
                    )
                ) {
                    state.talkState.copy(
                        status = BlossomTalkStatus.Idle,
                        isBubbleVisible = false,
                        isSpeaking = false
                    )
                } else {
                    state.talkState
                }
            )
        }
        return saved
    }

    fun removeOpenAiApiKey() {
        cancelInFlightTalkRequest()
        cancelInFlightConnectionTest()
        apiKeyStore.removeKey()
        _uiState.update { state ->
            state.copy(
                openAiKeyStatus = OpenAiKeyStatus.NOT_SET,
                openAiKeyFeedback = "Key removed",
                openAiConnectionTestState = OpenAiConnectionTestState.Idle,
                talkState = state.talkState.copy(
                    status = if (state.talkState.status is BlossomTalkStatus.Thinking) {
                        BlossomTalkStatus.Idle
                    } else {
                        state.talkState.status
                    },
                    isSpeaking = false
                )
            )
        }
    }

    fun testOpenAiConnection() {
        val provider = _uiState.value.talkLlmProvider
        if (provider == BlossomLlmProvider.OPENAI) {
            val status = apiKeyStore.getStatus()
            if (status != OpenAiKeyStatus.SAVED) {
                val message = if (status == OpenAiKeyStatus.NEEDS_REENTRY) {
                    BlossomTalkEngine.KEY_NEEDS_REENTRY_MESSAGE
                } else {
                    BlossomTalkEngine.MISSING_KEY_MESSAGE
                }
                _uiState.update { state ->
                    state.copy(
                        openAiKeyStatus = status,
                        openAiConnectionTestState = OpenAiConnectionTestState.Failure(message = message)
                    )
                }
                return
            }
        }

        cancelInFlightConnectionTest()
        val testId = activeConnectionTestId
        connectionTestJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(openAiConnectionTestState = OpenAiConnectionTestState.Testing)
            }
            val result = try {
                talkEngine.testConnection(provider = provider)
            } catch (e: CancellationException) {
                throw e
            }
            if (testId != activeConnectionTestId) return@launch
            val refreshedStatus = apiKeyStore.getStatus()
            _uiState.update { state ->
                state.copy(
                    openAiKeyStatus = refreshedStatus,
                    openAiConnectionTestState = if (result.success) {
                        OpenAiConnectionTestState.Success(
                            message = result.message,
                            elapsedMs = result.diagnostics.elapsedMs,
                            requestId = result.diagnostics.requestId
                        )
                    } else {
                        OpenAiConnectionTestState.Failure(
                            message = result.message,
                            httpStatus = result.diagnostics.httpStatus,
                            requestId = result.diagnostics.requestId
                        )
                    }
                )
            }
        }
    }

    fun setTalkListeningState(listening: Boolean, partial: String = "") {
        _uiState.update { state ->
            val current = state.talkState
            val nextStatus = when {
                listening -> BlossomTalkStatus.Listening
                current.status is BlossomTalkStatus.Listening -> {
                    if (current.latestReply != null && current.isBubbleVisible) {
                        BlossomTalkStatus.ShowingReply
                    } else {
                        BlossomTalkStatus.Idle
                    }
                }
                else -> current.status
            }
            state.copy(
                talkState = current.copy(
                    status = nextStatus,
                    partialTranscript = if (listening) partial else ""
                )
            )
        }
    }

    fun setTalkVoiceSpeaking(speaking: Boolean) {
        _uiState.update { state ->
            if (state.talkState.isSpeaking == speaking) state
            else state.copy(talkState = state.talkState.copy(isSpeaking = speaking))
        }
    }

    fun dismissTalkBubble() {
        _uiState.update { state ->
            state.copy(
                talkState = state.talkState.copy(
                    isBubbleVisible = false,
                    status = if (state.talkState.status is BlossomTalkStatus.Thinking) {
                        state.talkState.status
                    } else {
                        BlossomTalkStatus.Idle
                    }
                )
            )
        }
    }

    fun showTalkNotice(message: String) {
        _uiState.update { state ->
            state.copy(
                talkState = state.talkState.copy(
                    status = BlossomTalkStatus.Error(
                        message = message,
                        retryable = false,
                        category = BlossomTalkErrorCategory.UNKNOWN
                    ),
                    isBubbleVisible = true
                )
            )
        }
    }

    fun retryLastTalkMessage() {
        val currentTalk = _uiState.value.talkState
        val err = currentTalk.status as? BlossomTalkStatus.Error ?: return
        if (!err.retryable) return
        val last = currentTalk.lastUserMessage ?: return
        sendTalkToBlossomMessage(last)
    }

    fun sendTalkToBlossomMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || !_uiState.value.talkToBlossomAlphaEnabled) return

        val provider = _uiState.value.talkLlmProvider

        // Validate OpenAI key presence BEFORE starting any spinner or network call.
        // Built-in Gemini uses Firebase AI Logic + App Check and needs no API key.
        if (provider == BlossomLlmProvider.OPENAI) {
            val keyStatus = apiKeyStore.getStatus()
            if (keyStatus != OpenAiKeyStatus.SAVED) {
                cancelInFlightTalkRequest()
                val category = if (keyStatus == OpenAiKeyStatus.NEEDS_REENTRY) {
                    BlossomTalkErrorCategory.KEY_NEEDS_REENTRY
                } else {
                    BlossomTalkErrorCategory.MISSING_KEY
                }
                val message = if (keyStatus == OpenAiKeyStatus.NEEDS_REENTRY) {
                    BlossomTalkEngine.KEY_NEEDS_REENTRY_MESSAGE
                } else {
                    BlossomTalkEngine.MISSING_KEY_MESSAGE
                }
                _uiState.update { state ->
                    state.copy(
                        openAiKeyStatus = keyStatus,
                        talkState = state.talkState.copy(
                            status = BlossomTalkStatus.Error(
                                message = message,
                                retryable = false,
                                category = category
                            ),
                            partialTranscript = "",
                            isBubbleVisible = true,
                            isSpeaking = false
                        )
                    )
                }
                return
            }
        }

        val snapshot = blossomViewportState.captureBodyContextSnapshot(
            selectedPartName = _uiState.value.selectedPart?.name
        )
        val priorHistory = _uiState.value.talkState.history

        cancelInFlightTalkRequest()
        val requestId = activeTalkRequestId
        talkJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    openAiKeyStatus = if (provider == BlossomLlmProvider.OPENAI) {
                        OpenAiKeyStatus.SAVED
                    } else {
                        state.openAiKeyStatus
                    },
                    talkState = state.talkState.copy(
                        status = BlossomTalkStatus.Thinking,
                        partialTranscript = "",
                        lastUserMessage = text,
                        isBubbleVisible = true,
                        isSpeaking = false
                    )
                )
            }
            try {
                val result = talkEngine.sendMessage(
                    userMessage = text,
                    snapshot = snapshot,
                    history = priorHistory,
                    provider = provider
                )
                if (requestId != activeTalkRequestId || !_uiState.value.talkToBlossomAlphaEnabled) {
                    return@launch
                }
                val updatedHistory = (
                    priorHistory +
                        BlossomChatTurn("user", text) +
                        BlossomChatTurn("model", result.reply)
                    ).takeLast(BlossomTalkEngine.MAX_HISTORY_TURNS)
                nextTalkActionToken += 1
                val batch = BlossomTalkActionBatch(
                    token = nextTalkActionToken,
                    emotion = result.emotion,
                    actions = result.actions
                )
                _uiState.update { state ->
                    state.copy(
                        talkState = state.talkState.copy(
                            status = BlossomTalkStatus.ShowingReply,
                            latestReply = result.reply,
                            latestEmotion = result.emotion,
                            latestActionsSummary = BlossomTalkEngine.formatActionsSummary(result.actions),
                            history = updatedHistory,
                            isBubbleVisible = true,
                            actionBatch = batch
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: BlossomTalkException) {
                if (requestId != activeTalkRequestId || !_uiState.value.talkToBlossomAlphaEnabled) {
                    return@launch
                }
                val refreshedKeyStatus = apiKeyStore.getStatus()
                _uiState.update { state ->
                    state.copy(
                        openAiKeyStatus = refreshedKeyStatus,
                        talkState = state.talkState.copy(
                            status = BlossomTalkStatus.Error(
                                message = e.userMessage,
                                retryable = e.retryable,
                                category = e.category
                            ),
                            isBubbleVisible = true,
                            isSpeaking = false
                        )
                    )
                }
            } catch (_: Exception) {
                if (requestId != activeTalkRequestId || !_uiState.value.talkToBlossomAlphaEnabled) {
                    return@launch
                }
                _uiState.update { state ->
                    state.copy(
                        talkState = state.talkState.copy(
                            status = BlossomTalkStatus.Error(
                                message = "Couldn’t reach ${provider.displayLabel} right now. Check your connection and tap Retry.",
                                retryable = true,
                                category = BlossomTalkErrorCategory.UNKNOWN
                            ),
                            isBubbleVisible = true,
                            isSpeaking = false
                        )
                    )
                }
            }
        }
    }

    private fun cancelInFlightTalkRequest() {
        activeTalkRequestId += 1L
        talkJob?.cancel()
        talkJob = null
    }

    private fun cancelInFlightConnectionTest() {
        activeConnectionTestId += 1L
        connectionTestJob?.cancel()
        connectionTestJob = null
    }
}
// AI Studio sync refresh 2026-12-22
