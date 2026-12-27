package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.UserPreferencesState
import com.example.ui.components.PoseMode
import com.example.ui.components.PoseModeOverlay
import com.example.ui.components.PoseSettings
import com.example.ui.components.PoseView
import com.example.ui.components.VulvaCamera3D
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

/** The Pose button and its bar as a finger meets them, and the Settings switch behind them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlossomPoseOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    private val mode = PoseMode()
    private var place: Any by mutableStateOf("on back")
    private val applied = ArrayList<PoseSettings>()
    private var resets = 0

    private fun view(leftApart: Float = 0f) = PoseView(APP_DEFAULTS.copy(leftLegSpread = leftApart), VulvaCamera3D(), 400f, 500f, 40f, 8f, alpha = false)

    private fun show() = compose.setContent {
        MaterialTheme {
            PoseModeOverlay(mode = mode, place = place, view = { _, _ -> view() }, onApply = { applied.add(it) }, onReset = { resets++ },
                onTap = {}, bottomInset = 8.dp)
        }
    }

    private fun assertAbsent(tag: String) = compose.onNodeWithTag(tag).assertDoesNotExist()

    @Test
    fun thePoseButtonStartsPosingAndDoneEndsIt() {
        show()
        assertAbsent("pose_done")
        compose.onNodeWithTag("toggle_pose_mode").assertIsDisplayed().performClick()
        assertTrue(mode.on)
        compose.onNodeWithTag("pose_done").assertIsDisplayed().performClick()
        assertFalse(mode.on)
        assertAbsent("pose_done")
        // The button itself switches it off again too.
        compose.onNodeWithTag("toggle_pose_mode").performClick()
        compose.onNodeWithTag("toggle_pose_mode").performClick()
        assertFalse(mode.on)
    }

    @Test
    fun undoWaitsForSomethingToUndo() {
        show()
        compose.onNodeWithTag("toggle_pose_mode").performClick()
        compose.onNodeWithTag("pose_undo").assertIsNotEnabled()
        compose.onNodeWithTag("pose_mirror").assertIsNotEnabled()
        compose.runOnIdle { mode.remember(view(leftApart = 0.4f)) }
        compose.onNodeWithTag("pose_undo").assertIsEnabled().performClick()
        assertEquals(0.4f, applied.single().leftApart, 0f)
        compose.onNodeWithTag("pose_undo").assertIsNotEnabled()
    }

    @Test
    fun resetCanBeUndone() {
        show()
        compose.onNodeWithTag("toggle_pose_mode").performClick()
        compose.onNodeWithTag("pose_reset").performClick()
        assertEquals(1, resets)
        compose.onNodeWithTag("pose_undo").assertIsEnabled()
    }

    @Test
    fun anotherPositionStartsAfresh() {
        show()
        compose.onNodeWithTag("toggle_pose_mode").performClick()
        compose.runOnIdle { mode.remember(view()); place = "all fours" }
        compose.waitForIdle()
        compose.onNodeWithTag("pose_undo").assertIsNotEnabled()
        assertTrue(mode.on)
    }

    @Test
    fun theSettingsSwitchIsOnAtFirst() {
        assertTrue(UserPreferencesState().poseByDraggingEnabled)
        assertTrue(AtlasUiState().poseByDraggingEnabled)
        var asked: Boolean? = null
        compose.setContent {
            MaterialTheme {
                SettingsScreen(uiState = AtlasUiState(), onSetShowExtraBetaOptions = {}, onSetPoseByDraggingEnabled = { asked = it },
                    onToggleHaptics = {}, onAudienceModeChange = {})
            }
        }
        compose.onNodeWithTag("settings_toggle_pose_by_dragging").performScrollTo().assertIsDisplayed()
            .assertContentDescriptionContains("enabled", substring = true).performClick()
        assertEquals(false, asked)
    }

    @Test
    fun theSettingsSwitchIsRemembered() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesRepository(context)
        assertTrue(prefs.preferencesFlow.first().poseByDraggingEnabled)
        prefs.setPoseByDraggingEnabled(false)
        assertFalse(PreferencesRepository(context).preferencesFlow.first().poseByDraggingEnabled)
        prefs.setPoseByDraggingEnabled(true)
        assertTrue(prefs.preferencesFlow.first().poseByDraggingEnabled)
    }
}
