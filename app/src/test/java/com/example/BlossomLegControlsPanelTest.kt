package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.PreferencesRepository
import com.example.ui.components.AlphaPositionPicker
import com.example.ui.components.BackAndArmsControls
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LegControls
import com.example.ui.components.LegControlsPanel
import com.example.ui.components.LyingBack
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

    /** Her on her back: the left arm rests, the right is in a ready-made pose. */
    private val body = object : BackAndArmsControls {
        override var back by mutableStateOf(LyingBack())
        val arms = mutableStateMapOf<Float, FreeArm>()
        val rests = mutableStateMapOf(-1f to true, 1f to false)
        override fun arm(side: Float) = arms[side]
        override fun setArm(side: Float, to: FreeArm) { arms[side] = to }
        override fun resting(side: Float) = arms[side] == null && rests[side] == true
        override fun free(side: Float) { arms[side] = FreeArm(12f, 34f, 56f, 20f, 5f); rests[side] = false }
        override fun rest(side: Float) { arms.remove(side); rests[side] = true }
        val raises = mutableStateMapOf(-1f to 0f, 1f to 0f)
        override fun raise(side: Float) = raises[side] ?: 0f
        override fun setRaise(side: Float, to: Float) { raises[side] = to }
    }

    private fun show() = compose.setContent {
        MaterialTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LegControlsPanel(
                    allFoursMode = allFours, alpha = alpha, pose = pose, onBackLegs = { onBack },
                    onPose = { pose = it }, onOnBackLegs = { onBack = it }, onReset = { resets++ }, onBackBody = body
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
    fun onHerBackTheAlphaRaisesEachLegOffTheBed() {
        show()
        assertAbsent("legs_left_raise")
        assertAbsent("legs_right_raise")
        alpha = true
        compose.waitForIdle()
        // Beside her legs' own sliders, not folded away with her back and arms.
        slide("legs_left_raise", 45f)
        val left = LegControls.side(left = true, allFours = false)
        assertEquals(45f, body.raise(left), 0.01f)
        assertEquals("the other leg stays on the bed", 0f, body.raise(-left), 0f)
        slide("legs_right_raise", 90f)
        assertEquals(90f, body.raise(-left), 0.01f)
        assertEquals(OnBackLegs(0f, 0f, 0f, 0f), onBack)
    }

    @Test
    fun onAllFoursNoLegIsRaised() {
        allFours = true
        alpha = true
        show()
        assertAbsent("legs_left_raise")
        assertAbsent("legs_right_raise")
    }

    @Test
    fun resetAsksForAReset() {
        show()
        compose.onNodeWithTag("legs_reset").performClick()
        assertEquals(1, resets)
    }

    @Test
    fun offHerBackTheAlphaSetsHerBackAndArms() {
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
        assertEquals("her back on her back is its own", LyingBack(), body.back)
        assertTrue(body.arms.isEmpty())
    }

    /** On her back too, once the alpha is on: her back bends and each arm has the same angles. */
    @Test
    fun onHerBackTheAlphaSetsHerBackAndArmsToo() {
        show()
        assertAbsent("legs_back_and_arms")
        alpha = true
        compose.waitForIdle()
        assertAbsent("slider_free_back_arch")
        compose.onNodeWithTag("legs_back_and_arms").performScrollTo().performClick()
        slide("slider_free_back_arch", -25f)
        slide("slider_free_back_lean", 10f)
        slide("slider_free_back_twist", -5f)
        assertEquals(LyingBack(-25f, 10f, -5f), body.back)
        assertAbsent("slider_free_left_arm_elbow")
        compose.onNodeWithTag("chip_free_left_arm_table").performScrollTo().assertIsSelected()
        for (chip in listOf("table", "free")) compose.onNodeWithTag("chip_free_right_arm_$chip").performScrollTo().assertIsNotSelected()
        compose.onNodeWithTag("chip_free_left_arm_free").performScrollTo().performClick()
        assertEquals("from where it is, not from the start", FreeArm(12f, 34f, 56f, 20f, 5f), body.arm(-1f))
        slide("slider_free_left_arm_raise", 80f)
        slide("slider_free_left_arm_out", 40f)
        // Her arm on her back bends and turns further than off it.
        slide("slider_free_left_arm_elbow", 130f)
        slide("slider_free_left_arm_turn", 100f)
        slide("slider_free_left_arm_palm", -20f)
        assertEquals(FreeArm(80f, 40f, 130f, 100f, -20f), body.arm(-1f))
        assertEquals("only the arm on the left of the screen", setOf(-1f), body.arms.keys.toSet())
        compose.onNodeWithTag("chip_free_left_arm_table").performScrollTo().performClick()
        assertEquals(null, body.arm(-1f))
        compose.waitForIdle()
        assertAbsent("slider_free_left_arm_elbow")
        assertEquals("her all-fours pose is left alone", FreeLegPose(), pose)
        assertEquals(OnBackLegs(0f, 0f, 0f, 0f), onBack)
        alpha = false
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
