package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.PreferencesRepository
import com.example.ui.components.AlphaPositionPicker
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LegControls
import com.example.ui.components.LegControlsPanel
import com.example.ui.components.OnBackLegs
import com.example.ui.components.hipOf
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

/** The leg sliders in the Movements menu as a finger meets them, and the Settings switch behind the alpha. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlossomLegControlsPanelTest {
    @get:Rule
    val compose = createComposeRule()

    private var allFours by mutableStateOf(false)
    private var alpha by mutableStateOf(false)
    private var pose by mutableStateOf(FreeLegPose())
    private var onBack by mutableStateOf(OnBackLegs(0f, 0f, 0f, 0f))
    private var resets = 0

    private fun show() = compose.setContent {
        MaterialTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LegControlsPanel(
                    allFoursMode = allFours, alpha = alpha, pose = pose, onBackLegs = { onBack },
                    onPose = { pose = it }, onOnBackLegs = { onBack = it }, onReset = { resets++ }
                )
            }
        }
    }

    private fun slide(tag: String, to: Float) {
        compose.onNodeWithTag(tag).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        compose.waitForIdle()
    }

    private fun assertAbsent(tag: String) = compose.onNodeWithTag(tag).assertDoesNotExist()

    @Test
    fun onHerBackTheSlidersSetThatPositionsOwnLegs() {
        show()
        slide("legs_left", 0.6f)
        assertEquals(OnBackLegs(0.6f, 0f, 0f, 0f), onBack)
        slide("legs_right", 1f)
        slide("legs_apart", 0.5f)
        assertEquals(OnBackLegs(0.6f, 1f, 0.5f, 0f), onBack)
        slide("legs_knees_out", 1f)
        assertEquals(OnBackLegs(0f, 0f, 0.5f, 1f), onBack)
        assertEquals("her all-fours legs are left alone", FreeLegPose(), pose)
        assertAbsent("legs_knee_bend")
    }

    @Test
    fun onAllFoursTheSlidersSetHerLegAngles() {
        allFours = true
        show()
        slide("legs_left", 1f)
        assertEquals(FreeLegPose.HIP_MIN, pose.hipOf(LegControls.side(left = true, allFours = true)), 0.01f)
        assertEquals(82f, pose.hipOf(LegControls.side(left = false, allFours = true)), 0f)
        slide("legs_right", 0f)
        assertEquals(FreeLegPose.HIP_MAX, pose.hipOf(LegControls.side(left = false, allFours = true)), 0.01f)
        slide("legs_apart", 30f)
        slide("legs_knee_bend", 20f)
        assertEquals(30f, pose.outwardDeg, 0.01f)
        assertEquals(20f, pose.kneeDeg, 0.01f)
        assertAbsent("legs_knees_out")
        assertEquals(OnBackLegs(0f, 0f, 0f, 0f), onBack)
    }

    @Test
    fun sittingAKneeComesUpWithItsLegSliderSoThereIsNoKneeBend() {
        allFours = true
        alpha = true
        pose = FreePosition.SITTING.start()
        show()
        slide("legs_left", 0f)
        val left = LegControls.side(left = true, allFours = true)
        assertEquals(FreePosition.SITTING.hipMax, pose.hipOf(left), 0.01f)
        assertEquals(FreePosition.SITTING.hipMin, pose.hipOf(-left), 0.01f)
        assertAbsent("legs_knee_bend")
    }

    @Test
    fun resetAsksForAReset() {
        show()
        compose.onNodeWithTag("legs_reset").performClick()
        assertEquals(1, resets)
    }

    @Test
    fun theBackAndArmsShowOnlyWithTheAlphaOnAndOffHerBack() {
        allFours = true
        show()
        assertAbsent("legs_back_and_arms")
        alpha = true
        compose.waitForIdle()
        assertAbsent("slider_free_back_arch")
        compose.onNodeWithTag("legs_back_and_arms").performScrollTo().performClick()
        slide("slider_free_back_arch", 10f)
        assertEquals(10f, pose.archDeg, 0.01f)
        compose.onNodeWithTag("chip_free_left_arm_free").performScrollTo().performClick()
        slide("slider_free_left_arm_elbow", 45f)
        // The arm on the left of the screen, as the legs.
        assertEquals(45f, pose.arm(LegControls.side(left = true, allFours = true))!!.elbowDeg, 0.01f)
        allFours = false
        compose.waitForIdle()
        assertAbsent("legs_back_and_arms")
        assertAbsent("slider_free_back_arch")
    }

    @Test
    fun theAlphaPositionsAreOfferedWithoutLyingOnHerBack() {
        var picked: FreePosition? = null
        compose.setContent { MaterialTheme { Column { AlphaPositionPicker(selected = null, onSelect = { picked = it }) } } }
        for (p in LegControls.ALPHA_POSITIONS) {
            compose.onNodeWithTag("alpha_position_${p.name.lowercase()}").assertIsDisplayed().performClick()
            assertEquals(p, picked)
        }
        assertAbsent("alpha_position_on_back")
        assertAbsent("alpha_position_lying_flat")
        compose.onNodeWithText(FreePosition.STANDING.label).assertIsDisplayed()
    }

    @Test
    fun theAlphaSwitchIsRemembered() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesRepository(context)
        assertFalse(prefs.preferencesFlow.first().freeMovementAlphaEnabled)
        prefs.setFreeMovementAlphaEnabled(true)
        assertTrue(PreferencesRepository(context).preferencesFlow.first().freeMovementAlphaEnabled)
        prefs.setFreeMovementAlphaEnabled(false)
        assertFalse(prefs.preferencesFlow.first().freeMovementAlphaEnabled)
    }
}
