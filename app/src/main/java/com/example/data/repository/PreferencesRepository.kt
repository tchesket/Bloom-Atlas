package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.ai.BlossomLlmProvider
import com.example.data.model.AudienceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bloomDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bloom_atlas_prefs"
)

data class UserPreferencesState(
    val bookmarkedArticleIds: Set<String> = emptySet(),
    val bookmarkedStudyNumbers: Set<Int> = emptySet(),
    val masteredMythIds: Set<String> = emptySet(),
    val audienceMode: AudienceMode = AudienceMode.EVERYONE,
    val showExtraBetaOptions: Boolean = false,
    val showAdvancedRenderingOptions: Boolean = false,
    val talkToBlossomAlphaEnabled: Boolean = false,
    val freeMovementAlphaEnabled: Boolean = false,
    val poseByDraggingEnabled: Boolean = true,
    val naturalMovementEnabled: Boolean = false,
    val firmMusclesEnabled: Boolean = false,
    val talkToBlossomVoiceEnabled: Boolean = true,
    val talkLlmProvider: BlossomLlmProvider = BlossomLlmProvider.OPENAI
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val BOOKMARKED_ARTICLES = stringSetPreferencesKey("bookmarked_articles")
        val BOOKMARKED_STUDIES = stringSetPreferencesKey("bookmarked_studies")
        val MASTERED_MYTHS = stringSetPreferencesKey("mastered_myths")
        val AUDIENCE_MODE = stringPreferencesKey("audience_mode")
        val SHOW_EXTRA_BETA_OPTIONS = booleanPreferencesKey("show_extra_beta_options")
        val SHOW_ADVANCED_RENDERING_OPTIONS = booleanPreferencesKey("show_advanced_rendering_options")
        val TALK_TO_BLOSSOM_ALPHA_ENABLED = booleanPreferencesKey("talk_to_blossom_alpha_enabled")
        val FREE_MOVEMENT_ALPHA_ENABLED = booleanPreferencesKey("free_movement_alpha_enabled")
        val POSE_BY_DRAGGING_ENABLED = booleanPreferencesKey("pose_by_dragging_enabled")
        val NATURAL_MOVEMENT_ENABLED = booleanPreferencesKey("natural_movement_enabled")
        val FIRM_MUSCLES_ENABLED = booleanPreferencesKey("firm_muscles_enabled")
        val TALK_TO_BLOSSOM_VOICE_ENABLED = booleanPreferencesKey("talk_to_blossom_voice_enabled")
        val TALK_LLM_PROVIDER = stringPreferencesKey("talk_to_blossom_llm_provider")
    }

    val preferencesFlow: Flow<UserPreferencesState> = context.bloomDataStore.data.map { prefs ->
        val articleIds = prefs[Keys.BOOKMARKED_ARTICLES] ?: emptySet()
        val studyNumbers = (prefs[Keys.BOOKMARKED_STUDIES] ?: emptySet())
            .mapNotNull { it.toIntOrNull() }
            .toSet()
        val mythIds = prefs[Keys.MASTERED_MYTHS] ?: emptySet()
        val modeName = prefs[Keys.AUDIENCE_MODE] ?: AudienceMode.EVERYONE.name
        val audienceMode = AudienceMode.entries.firstOrNull { it.name == modeName }
            ?: AudienceMode.EVERYONE
        val showExtraBetaOptions = prefs[Keys.SHOW_EXTRA_BETA_OPTIONS] ?: false
        val showAdvancedRenderingOptions = prefs[Keys.SHOW_ADVANCED_RENDERING_OPTIONS] ?: false
        val talkToBlossomAlphaEnabled = prefs[Keys.TALK_TO_BLOSSOM_ALPHA_ENABLED] ?: false
        val freeMovementAlphaEnabled = prefs[Keys.FREE_MOVEMENT_ALPHA_ENABLED] ?: false
        val poseByDraggingEnabled = prefs[Keys.POSE_BY_DRAGGING_ENABLED] ?: true
        val talkToBlossomVoiceEnabled = prefs[Keys.TALK_TO_BLOSSOM_VOICE_ENABLED] ?: true
        val talkLlmProvider = BlossomLlmProvider.fromWireName(prefs[Keys.TALK_LLM_PROVIDER])
        UserPreferencesState(
            bookmarkedArticleIds = articleIds,
            bookmarkedStudyNumbers = studyNumbers,
            masteredMythIds = mythIds,
            audienceMode = audienceMode,
            showExtraBetaOptions = showExtraBetaOptions,
            showAdvancedRenderingOptions = showAdvancedRenderingOptions,
            talkToBlossomAlphaEnabled = talkToBlossomAlphaEnabled,
            freeMovementAlphaEnabled = freeMovementAlphaEnabled,
            poseByDraggingEnabled = poseByDraggingEnabled,
            naturalMovementEnabled = prefs[Keys.NATURAL_MOVEMENT_ENABLED] ?: false,
            firmMusclesEnabled = prefs[Keys.FIRM_MUSCLES_ENABLED] ?: false,
            talkToBlossomVoiceEnabled = talkToBlossomVoiceEnabled,
            talkLlmProvider = talkLlmProvider
        )
    }

    suspend fun toggleArticleBookmark(articleId: String) {
        context.bloomDataStore.edit { prefs ->
            val current = prefs[Keys.BOOKMARKED_ARTICLES] ?: emptySet()
            prefs[Keys.BOOKMARKED_ARTICLES] =
                if (articleId in current) current - articleId else current + articleId
        }
    }

    suspend fun toggleStudyBookmark(studyNumber: Int) {
        val keyStr = studyNumber.toString()
        context.bloomDataStore.edit { prefs ->
            val current = prefs[Keys.BOOKMARKED_STUDIES] ?: emptySet()
            prefs[Keys.BOOKMARKED_STUDIES] =
                if (keyStr in current) current - keyStr else current + keyStr
        }
    }

    suspend fun markMythMastered(mythId: String) {
        context.bloomDataStore.edit { prefs ->
            val current = prefs[Keys.MASTERED_MYTHS] ?: emptySet()
            prefs[Keys.MASTERED_MYTHS] = current + mythId
        }
    }

    suspend fun setAudienceMode(mode: AudienceMode) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.AUDIENCE_MODE] = mode.name
        }
    }

    suspend fun setShowExtraBetaOptions(show: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.SHOW_EXTRA_BETA_OPTIONS] = show
        }
    }

    suspend fun setShowAdvancedRenderingOptions(show: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.SHOW_ADVANCED_RENDERING_OPTIONS] = show
        }
    }

    suspend fun setTalkToBlossomAlphaEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.TALK_TO_BLOSSOM_ALPHA_ENABLED] = enabled
        }
    }

    suspend fun setFreeMovementAlphaEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.FREE_MOVEMENT_ALPHA_ENABLED] = enabled
        }
    }

    suspend fun setPoseByDraggingEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.POSE_BY_DRAGGING_ENABLED] = enabled
        }
    }

    suspend fun setNaturalMovementEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.NATURAL_MOVEMENT_ENABLED] = enabled
        }
    }

    suspend fun setFirmMusclesEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.FIRM_MUSCLES_ENABLED] = enabled
        }
    }

    suspend fun setTalkToBlossomVoiceEnabled(enabled: Boolean) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.TALK_TO_BLOSSOM_VOICE_ENABLED] = enabled
        }
    }

    suspend fun setTalkLlmProvider(provider: BlossomLlmProvider) {
        context.bloomDataStore.edit { prefs ->
            prefs[Keys.TALK_LLM_PROVIDER] = provider.wireName
        }
    }
}
// AI Studio sync refresh 2026-12-22
