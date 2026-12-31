package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.UserPreferencesState
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.AtlasUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirmMusclesSettingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theSwitchIsOffAtFirst() {
        assertFalse(UserPreferencesState().firmMusclesEnabled)
        assertFalse(AtlasUiState().firmMusclesEnabled)
        var asked: Boolean? = null
        compose.setContent {
            MaterialTheme {
                SettingsScreen(uiState = AtlasUiState(), onSetShowExtraBetaOptions = {}, onSetFirmMusclesEnabled = { asked = it },
                    onToggleHaptics = {}, onAudienceModeChange = {})
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("settings_toggle_firm_muscles"))
        compose.onNodeWithTag("settings_toggle_firm_muscles").performScrollTo().assertIsDisplayed()
            .assertContentDescriptionContains("disabled", substring = true).performClick()
        assertEquals(true, asked)
    }

    @Test
    fun theSwitchIsRemembered() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesRepository(context)
        assertFalse(prefs.preferencesFlow.first().firmMusclesEnabled)
        prefs.setFirmMusclesEnabled(true)
        assertTrue(PreferencesRepository(context).preferencesFlow.first().firmMusclesEnabled)
        prefs.setFirmMusclesEnabled(false)
        assertFalse(prefs.preferencesFlow.first().firmMusclesEnabled)
    }
}
