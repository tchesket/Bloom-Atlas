package com.example

import android.os.Build
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.InteractiveVulva3DCanvas
import com.example.ui.components.PoseHandle
import com.example.ui.components.PoseMode
import com.example.ui.components.PosePart
import com.example.ui.components.PoseView
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Posing her arms on her back on the real screen (all but the drawing itself, which needs a phone): a finger on a dot, and all that takes the arm back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h900dp")
class BlossomPosingScreenTest {
    @get:Rule
    val compose = createComposeRule()
    private val session = BlossomViewportSessionState().apply {
        showExperimentalLegs = true
        hasManualCameraAdjustment = true
        camYaw = 35f; camPitch = 12f; camZoom = 0.2f; camTargetX = 0f; camTargetY = 0.6f; camTargetZ = -0.3f
    }
    private var resets by mutableIntStateOf(0)

    // Under a test's name the app shows a flat drawing instead.
    private val name = Build.FINGERPRINT

    @Before
    fun aRealPhone() = ReflectionHelpers.setStaticField(Build::class.java, "FINGERPRINT", "phone")

    @After
    fun aTestAgain() = ReflectionHelpers.setStaticField(Build::class.java, "FINGERPRINT", name)

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                InteractiveVulva3DCanvas(parts = emptyList(), selectedPartId = "", showLabels = false, hapticsEnabled = false, holdOpen = false,
                    resetTrigger = resets, toneIndex = 0, onSelectPart = {}, sessionState = session, modifier = Modifier.size(400.dp, 800.dp))
            }
        }
        pass(300)
    }

    private fun pass(ms: Long) = compose.mainClock.advanceTimeBy(ms)
    private fun press(tag: String, ms: Long = 1000) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        pass(ms)
    }

    private fun arm(isLeft: Boolean): BackArm? = session.backArm(isLeft)

    /** [part] of her left arm, at rest until now, dragged by [dx], [dy] of the view. */
    private fun drag(part: PosePart, dx: Float, dy: Float, state: VulvaDeformationState = APP_DEFAULTS) {
        val view = compose.onNodeWithTag("interactive_vulva_3d_canvas")
        val size = view.fetchSemanticsNode().size
        val w = size.width.toFloat(); val h = size.height.toFloat()
        val cam = VulvaCamera3D(yawDeg = 35f, pitchDeg = 12f, zoom = 0.2f, targetY = 0.6f, targetZ = -0.3f)
        val at = PoseMode().dots(PoseView(state, cam, w, h, 28f, 6f, alpha = false)).first { it.first == PoseHandle(part, -1f) }.second
        val from = Offset(at.x * w, at.y * h)
        view.performTouchInput { down(from) }
        pass(32)
        for (i in 1..8) {
            view.performTouchInput { moveTo(from + Offset(dx * w * i / 8, dy * h * i / 8)) }
            pass(32)
        }
        pass(600)
        view.performTouchInput { up() }
        pass(100)
    }

    private fun posing() {
        show()
        press("toggle_pose_mode", 100)
        assertTrue(session.poseMode.on)
    }

    @Test
    fun aFingerOnHerHandMovesItAndRestTakesItBack() {
        posing()
        drag(PosePart.HAND, 0.05f, -0.15f)
        assertEquals(1f, arm(true)!!.share, 0f)
        assertNull(arm(false))
        press("toggle_movements_menu")
        val rest = compose.onNodeWithTag("movements_left_rest")
        rest.assertContentDescriptionEquals("Rest movement")
        press("movements_left_rest", 200)
        assertTrue("on its way, not at once: ${arm(true)}", arm(true)!!.share in 0.1f..0.99f)
        pass(800)
        assertNull(arm(true))
        rest.assertContentDescriptionEquals("Rest movement, active")
    }

    @Test
    fun aReadyMadePoseTakesOverAndADragTakesItBack() {
        posing()
        drag(PosePart.ELBOW, -0.05f, -0.1f)
        assertNotNull(arm(true))
        press("toggle_movements_menu")
        press("movements_left_upper_chest", 3000)
        assertNull(arm(true))
        assertEquals(BlossomArmPose.UPPER_CHEST_REST, session.leftArmPose)
        press("movements_close_button")
        drag(PosePart.HAND, -0.1f, -0.1f, APP_DEFAULTS.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f))
        assertEquals(1f, arm(true)!!.share, 0f)
        assertEquals(BlossomArmPose.REST, session.leftArmPose)
        press("pose_undo", 3000)
        assertNull(arm(true))
        assertEquals(BlossomArmPose.UPPER_CHEST_REST, session.leftArmPose)
    }

    @Test
    fun resetRestsHerArmsToo() {
        posing()
        drag(PosePart.HAND, 0.05f, -0.15f)
        val was = arm(true)!!
        press("pose_mirror", 100)
        assertEquals(1f, arm(false)!!.share, 0f)
        press("pose_reset", 1500)
        assertNull(arm(true)); assertNull(arm(false))
        press("pose_undo", 1500)
        assertEquals(was, arm(true))
        assertNotNull(arm(false))
        compose.runOnIdle { resets = 1 }
        pass(1500)
        assertNull(arm(true)); assertNull(arm(false))
    }

    @Test
    fun onAllFoursNothingIsLeftOfIt() {
        posing()
        drag(PosePart.HAND, 0.05f, -0.15f)
        press("toggle_movements_menu")
        press("movements_position_all_fours", 100)
        assertTrue(session.allFoursMode)
        assertNull(arm(true))
        press("movements_position_on_back", 500)
        assertNull(arm(true))
    }

    /** With Pose mode off a dragged arm stays where it was put when her hand is touched. */
    @Test
    fun outOfPoseModeItStaysPut() {
        posing()
        drag(PosePart.HAND, 0.05f, -0.15f)
        val was = arm(true)!!
        press("pose_done", 100)
        drag(PosePart.HAND, 0.1f, 0.1f, APP_DEFAULTS.copy(leftBackArm = was))
        assertEquals(was, arm(true))
        assertEquals(BlossomArmPose.REST, session.leftArmPose)
    }
}
