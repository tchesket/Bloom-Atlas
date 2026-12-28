package com.example

import com.example.ui.components.BlossomArmPose
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LegControls
import com.example.ui.components.LyingBack
import com.example.ui.components.PoseFinger
import com.example.ui.components.PoseHandle
import com.example.ui.components.PoseMode
import com.example.ui.components.PosePart
import com.example.ui.components.PoseSettings
import com.example.ui.components.PoseView
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.hipOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Pose mode's touch: what a finger takes hold of, what a drag changes, Undo and Mirror. */
class BlossomPoseModeTest {
    private val w = 1000f
    private val h = 1160f
    private val allFours = APP_DEFAULTS.copy(allFoursMode = true)
    private val onBack = APP_DEFAULTS
    private val rightKnee = PoseHandle(PosePart.KNEE, 1f)
    private val leftKnee = PoseHandle(PosePart.KNEE, -1f)
    private val rightFoot = PoseHandle(PosePart.FOOT, 1f)

    /** The view as the canvas keeps it: her settings, changed by what Pose mode answers, and the camera. */
    private inner class Screen(var state: VulvaDeformationState, val alpha: Boolean = false, val yaw: Float = 35f) {
        val mode = PoseMode().apply { on = true }
        var changes = 0
        val view get() = PoseView(state, VulvaCamera3D(yawDeg = yaw, pitchDeg = 12f, zoom = 0.2f, targetY = if (state.allFoursMode) 0.6f else -0.6f,
            targetZ = -0.3f, allFours = state.allFoursMode,
            ground = FreeLegPose.of(state)?.position?.takeIf { it != FreePosition.ALL_FOURS }?.groundAt(0f)), w, h, reachPx = 80f, slopPx = 16f, alpha = alpha)

        fun apply(p: PoseSettings?) {
            if (p == null) return
            changes++
            state = if (state.allFoursMode) state.copy(
                vulvaRealism = if (p.adjusted) LegControls.adjusting(state.vulvaRealism) else state.vulvaRealism.copy(freePose = false),
                freeLegPose = p.free,
                leftLegSpread = if (p.adjusted) 0f else p.leftApart, rightLegSpread = if (p.adjusted) 0f else p.rightApart)
            else state.copy(leftLegSpread = p.leftApart, rightLegSpread = p.rightApart, leftLegExtend = p.leftStraight, rightLegExtend = p.rightStraight, frogLegs = p.kneesOut,
                leftLegRaise = p.leftRaise, rightLegRaise = p.rightRaise,
                leftBackArm = p.leftArm, rightBackArm = p.rightArm, lyingBack = p.lyingBack,
                leftArmPose = if (p.leftArm != null) BlossomArmPose.REST else p.leftPose ?: state.leftArmPose,
                rightArmPose = if (p.rightArm != null) BlossomArmPose.REST else p.rightPose ?: state.rightArmPose,
                leftArmProgress = if (p.leftArm != null) 0f else 1f, rightArmProgress = if (p.rightArm != null) 0f else 1f)
        }

        fun frames(n: Int) = repeat(n) { apply(mode.step(view, 1f / 60f)) }
        fun dot(handle: PoseHandle) = mode.dots(view).first { it.first == handle }.second.let { it.x * w to it.y * h }

        /** [handle] dragged by [dx], [dy] pixels, taken [offX] beside its middle; the finger stays down. */
        fun hold(handle: PoseHandle, dx: Float, dy: Float, offX: Float = 0f, id: Long = 1L, others: List<PoseFinger> = emptyList()): PoseFinger {
            val (x, y) = dot(handle)
            var f = PoseFinger(id, x + offX, y)
            assertTrue(mode.touch(others + f, view))
            for (i in 1..12) {
                f = PoseFinger(id, x + offX + dx * i / 12f, y + dy * i / 12f)
                assertTrue(mode.touch(others + f, view))
                frames(1)
            }
            frames(30)
            return f
        }

        fun drag(handle: PoseHandle, dx: Float, dy: Float) { hold(handle, dx, dy); mode.release(); frames(30) }
    }

    private fun pose(s: VulvaDeformationState) = s.freeLegPose

    @Test
    fun aFingerOnADotMovesThatLegAndNothingElse() {
        val v = Screen(allFours, yaw = 145f)
        val (x, y) = v.dot(rightKnee)
        val start = LegControls.start(allFours.leftLegSpread, allFours.rightLegSpread)
        // Up off the table, seen from behind.
        v.hold(rightKnee, dx = 60f, dy = -90f, offX = 20f)
        val (nx, ny) = v.dot(rightKnee)
        // The dot keeps its place under the finger, less the little way a touch may move before it counts.
        assertTrue("went ${nx - x}, ${ny - y}", hypot(nx - x - 60f, ny - y + 90f) < 30f)
        assertTrue(v.state.vulvaRealism.freePose)
        assertEquals(start.hipOf(-1f), pose(v.state).hipOf(-1f), 0f)
        assertEquals(start.outwardOf(-1f), pose(v.state).outwardOf(-1f), 1e-3f)
        assertEquals(start.kneeOf(1f), pose(v.state).kneeOf(1f), 1e-3f)
        assertEquals(setOf(rightKnee), v.mode.held)
        assertTrue("her ground is never stored with the pose", pose(v.state).groundHeight.isNaN() && pose(v.state).balance == null)
        v.mode.release()
        assertTrue(v.mode.held.isEmpty())
    }

    @Test
    fun aTouchBesideTheDotsIsLeftToTheCamera() {
        val v = Screen(allFours)
        assertFalse(v.mode.touch(listOf(PoseFinger(1, 5f, 5f)), v.view))
        // Still the camera's when another finger comes down on a dot.
        val (x, y) = v.dot(rightKnee)
        assertFalse(v.mode.touch(listOf(PoseFinger(1, 5f, 5f), PoseFinger(2, x, y)), v.view))
        v.frames(3)
        assertEquals(0, v.changes)
        v.mode.release()
        assertTrue(v.mode.touch(listOf(PoseFinger(3, x, y)), v.view))
    }

    @Test
    fun switchedOffItTakesNoTouch() {
        val v = Screen(allFours)
        val (x, y) = v.dot(rightKnee)
        v.mode.on = false
        assertFalse(v.mode.touch(listOf(PoseFinger(1, x, y)), v.view))
    }

    @Test
    fun aTapChangesNothing() {
        val v = Screen(allFours)
        val (x, y) = v.dot(rightKnee)
        v.mode.touch(listOf(PoseFinger(1, x, y)), v.view)
        v.mode.touch(listOf(PoseFinger(1, x + 9f, y + 5f)), v.view)
        v.frames(5)
        v.mode.release()
        v.frames(5)
        assertEquals(0, v.changes)
        assertFalse(v.mode.canUndo)
        assertFalse(v.mode.canMirror)
    }

    @Test
    fun aFingerHeldStillWorksNothingOut() {
        val v = Screen(allFours)
        v.hold(rightKnee, dx = -40f, dy = 60f)
        v.changes = 0
        v.frames(20)
        assertEquals(0, v.changes)
    }

    @Test
    fun twoFingersHoldTwoLegs() {
        val v = Screen(onBack)
        val first = v.hold(leftKnee, dx = -50f, dy = 40f)
        val left = v.state.leftLegSpread to v.state.leftLegExtend
        assertNotEquals(onBack.leftLegSpread, v.state.leftLegSpread)
        v.hold(rightKnee, dx = 60f, dy = 30f, id = 2, others = listOf(first))
        assertEquals(setOf(leftKnee, rightKnee), v.mode.held)
        assertNotEquals(onBack.rightLegSpread, v.state.rightLegSpread)
        assertEquals(left.first, v.state.leftLegSpread, 1e-3f)
        // A finger on the held leg's other dot does not pull it two ways.
        val (x, y) = v.dot(PoseHandle(PosePart.FOOT, -1f))
        v.mode.touch(listOf(first, PoseFinger(3, x, y)), v.view)
        assertEquals(setOf(leftKnee), v.mode.held)
    }

    @Test
    fun aLimbLetGoFinishesItsSwing() {
        val v = Screen(allFours)
        val (x, y) = v.dot(rightFoot)
        v.mode.touch(listOf(PoseFinger(1, x, y)), v.view)
        v.mode.touch(listOf(PoseFinger(1, x + 20f, y)), v.view)
        v.mode.touch(listOf(PoseFinger(1, x + 20f, y - 260f)), v.view)
        v.frames(1)
        v.mode.release()
        v.frames(40)
        val (nx, ny) = v.dot(rightFoot)
        assertTrue("reached ${nx - x}, ${ny - y}", hypot(nx - x, ny - y + 260f) < 40f)
        v.changes = 0
        v.frames(5)
        assertEquals(0, v.changes)
    }

    @Test
    fun undoGoesBackOneDragAtATime() {
        val v = Screen(allFours)
        v.drag(rightKnee, -50f, 80f)
        val one = pose(v.state)
        v.drag(rightFoot, 0f, -120f)
        assertNotEquals(one, pose(v.state))
        v.apply(v.mode.undo(v.view))
        assertEquals(one, pose(v.state))
        v.apply(v.mode.undo(v.view))
        assertFalse("as she was: not adjusted at all", v.state.vulvaRealism.freePose)
        assertEquals(allFours.leftLegSpread, v.state.leftLegSpread, 0f)
        assertFalse(v.mode.canUndo)
        assertNull(v.mode.undo(v.view))
    }

    @Test
    fun aResetCanBeUndone() {
        val v = Screen(onBack)
        v.drag(rightKnee, 50f, 40f)
        val posed = v.state
        v.mode.remember(v.view)
        v.state = onBack
        v.apply(v.mode.undo(v.view))
        assertEquals(posed.rightLegSpread, v.state.rightLegSpread, 0f)
        assertEquals(posed.rightLegExtend, v.state.rightLegExtend, 0f)
    }

    /** A foot pulled up off the bed (the alpha): Undo lays it down again, Mirror raises the other as much. */
    @Test
    fun aRaisedLegIsUndoneAndMirrored() {
        val v = Screen(onBack, alpha = true, yaw = 90f)
        // Seen from her side, up off the bed is across the screen.
        val z = v.dot(rightFoot).first
        v.drag(rightFoot, if (z < 0.5f * w) 260f else -260f, 0f)
        val up = v.state.rightLegRaise
        assertTrue("raised $up", up > 15f)
        assertEquals(0f, v.state.leftLegRaise, 0f)
        v.apply(v.mode.mirror(v.view))
        assertEquals(up, v.state.leftLegRaise, 1e-3f)
        v.apply(v.mode.undo(v.view))
        assertEquals(0f, v.state.leftLegRaise, 0f)
        assertEquals(up, v.state.rightLegRaise, 1e-3f)
        v.apply(v.mode.undo(v.view))
        assertEquals(0f, v.state.rightLegRaise, 0f)
    }

    /** The dots of a raised leg stay on it as she sits up under it. */
    @Test
    fun theDotsStayOnARaisedLegAsSheSitsUpOrBendsHerBack() {
        val s = onBack.copy(leftLegRaise = 90f, rightLegRaise = 60f, rightLegExtend = 0.5f)
        val flat = Screen(s, alpha = true)
        for (t in listOf(s.copy(sitUp = 1f), s.copy(lyingBack = LyingBack(-30f, 0f, 0f)), s.copy(sitUp = 0.6f, lyingBack = LyingBack(10f, 10f, 0f)))) {
            val v = Screen(t, alpha = true)
            for (handle in listOf(leftKnee, rightKnee, rightFoot, PoseHandle(PosePart.FOOT, -1f))) {
                assertEquals(flat.dot(handle).first, v.dot(handle).first, 0.01f)
                assertEquals(flat.dot(handle).second, v.dot(handle).second, 0.01f)
            }
        }
    }

    private val chest = onBack.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f)
    private val leftHand = PoseHandle(PosePart.HAND, -1f)

    /** A dragged hand takes over from the ready-made pose, Undo brings that pose back, and an arm dragged before stays through both. */
    @Test
    fun aHandOnHerBackTakesOverFromItsPoseAndUndoGivesItBack() {
        val v = Screen(chest)
        val (x, y) = v.dot(leftHand)
        v.drag(leftHand, -120f, -60f)
        val arm = v.state.leftBackArm!!
        assertEquals(1f, arm.share, 0f)
        val (nx, ny) = v.dot(leftHand)
        assertTrue("went ${nx - x}, ${ny - y}", hypot(nx - x + 120f, ny - y + 60f) < 30f)
        assertNull("her other arm is left alone", v.state.rightBackArm)
        assertEquals(chest.leftLegSpread, v.state.leftLegSpread, 0f)
        v.drag(PoseHandle(PosePart.ELBOW, -1f), -40f, 30f)
        assertNotEquals(arm, v.state.leftBackArm)
        v.apply(v.mode.undo(v.view))
        assertEquals(arm, v.state.leftBackArm)
        v.apply(v.mode.undo(v.view))
        assertNull(v.state.leftBackArm)
        assertEquals(BlossomArmPose.UPPER_CHEST_REST, v.state.leftArmPose)
        assertFalse(v.mode.canUndo)
    }

    /** Her back on her back: its dot follows the finger, nothing else is set, and Undo straightens it again. */
    @Test
    fun aFingerBendsHerBackAsSheLiesOnIt() {
        val v = Screen(onBack, alpha = true, yaw = 0f)
        val back = PoseHandle(PosePart.BACK, 0f)
        val (x, y) = v.dot(back)
        v.drag(back, 90f, 0f)
        val (nx, ny) = v.dot(back)
        assertTrue("went ${nx - x}, ${ny - y}", hypot(nx - x - 90f, ny - y) < 25f)
        val bent = v.state.lyingBack!!
        assertEquals("nothing but her back", onBack.copy(leftArmProgress = 1f, rightArmProgress = 1f, lyingBack = bent), v.state)
        assertFalse("it has no other side", v.mode.canMirror)
        v.drag(rightKnee, 50f, 40f)
        assertEquals("a leg leaves it bent", bent, v.state.lyingBack)
        v.apply(v.mode.undo(v.view))
        assertEquals(bent, v.state.lyingBack)
        v.apply(v.mode.undo(v.view))
        assertNull(v.state.lyingBack)
    }

    /** What a drag answers for the arm it does not hold: as it is, its ready-made pose untouched. */
    @Test
    fun draggingALegSaysNothingAboutHerArms() {
        val v = Screen(chest)
        var last: PoseSettings? = null
        val (x, y) = v.dot(leftKnee)
        v.mode.touch(listOf(PoseFinger(1, x, y)), v.view)
        v.mode.touch(listOf(PoseFinger(1, x - 60f, y + 40f)), v.view)
        v.mode.touch(listOf(PoseFinger(1, x - 120f, y + 80f)), v.view)
        repeat(4) { v.mode.step(v.view, 1f / 60f)?.let { last = it } }
        assertNull(last!!.leftArm); assertNull(last!!.rightArm); assertNull(last!!.leftPose); assertNull(last!!.rightPose)
    }

    /** An arm pose chosen from the menu since then is not Pose mode's to undo. */
    @Test
    fun undoingALegDragLeavesHerArmsAsTheyAreByNow() {
        val v = Screen(chest)
        v.drag(leftKnee, -120f, 80f)
        v.state = v.state.copy(leftArmPose = BlossomArmPose.GRAB_BREAST)
        val undone = v.mode.undo(v.view)!!
        assertNull(undone.leftPose)
        v.apply(undone)
        assertEquals(BlossomArmPose.GRAB_BREAST, v.state.leftArmPose)
        assertEquals(chest.leftLegSpread, v.state.leftLegSpread, 1e-4f)
    }

    @Test
    fun oneArmIsHeldByOneFinger() {
        val v = Screen(onBack)
        val first = v.hold(leftHand, dx = -60f, dy = -80f)
        val (x, y) = v.dot(PoseHandle(PosePart.ELBOW, -1f))
        v.mode.touch(listOf(first, PoseFinger(2, x, y)), v.view)
        assertEquals(setOf(leftHand), v.mode.held)
    }

    @Test
    fun mirrorGivesHerOtherArmTheSamePose() {
        val v = Screen(onBack)
        v.drag(leftHand, -80f, -100f)
        val one = v.state.leftBackArm!!
        v.apply(v.mode.mirror(v.view))
        assertEquals(one, v.state.leftBackArm)
        assertEquals(one.arm.copy(palmDeg = -one.arm.palmDeg), v.state.rightBackArm!!.arm)
        v.apply(v.mode.undo(v.view))
        assertNull(v.state.rightBackArm)
        assertEquals(one, v.state.leftBackArm)
    }

    @Test
    fun anotherPositionStartsAfresh() {
        val v = Screen(allFours)
        v.drag(rightKnee, -50f, 80f)
        assertTrue(v.mode.canUndo && v.mode.canMirror)
        v.mode.startAfresh()
        assertFalse(v.mode.canUndo || v.mode.canMirror)
        assertTrue("still posing", v.mode.on)
    }

    @Test
    fun mirrorGivesTheOtherLegTheSamePose() {
        val v = Screen(allFours)
        v.drag(rightKnee, -50f, 80f)
        val one = pose(v.state)
        assertTrue(v.mode.canMirror)
        v.apply(v.mode.mirror(v.view))
        val p = pose(v.state)
        assertEquals(p.hipOf(1f), p.hipOf(-1f), 1e-3f)
        assertEquals(p.outwardOf(1f), p.outwardOf(-1f), 1e-3f)
        assertEquals(one.hipOf(1f), p.hipOf(1f), 0f)
        v.apply(v.mode.undo(v.view))
        assertEquals(one, pose(v.state))
    }

    /** Pulled to two different places before, on all fours: taking hold of one leg leaves the other where it was. */
    @Test
    fun legsApartUnevenlyStayWhereTheyAre() {
        val v = Screen(allFours.copy(leftLegSpread = 0.7f, rightLegSpread = -0.1f))
        val s = LegControls.start(0.7f, -0.1f)
        assertEquals(LegControls.start(0.7f, 0.7f).outwardOf(-1f), s.outwardOf(-1f), 1e-3f)
        assertEquals(LegControls.start(-0.1f, -0.1f).outwardOf(1f), s.outwardOf(1f), 1e-3f)
        val (x, y) = v.dot(leftKnee)
        v.hold(rightKnee, dx = -40f, dy = 40f)
        val (nx, ny) = v.dot(leftKnee)
        assertTrue("moved ${nx - x}, ${ny - y}", hypot(nx - x, ny - y) < 0.02f * h)
    }

    @Test
    fun handsAndBackAreOnlyThereWithTheAlpha() {
        assertEquals(4, Screen(allFours).run { mode.dots(view).size })
        assertEquals(7, Screen(allFours, alpha = true).run { mode.dots(view).size })
        assertEquals("her arms on her back need no alpha", 8, Screen(onBack).run { mode.dots(view).size })
        assertEquals("and her back with it", 9, Screen(onBack, alpha = true).run { mode.dots(view).size })
    }

    /** Off all fours her ground is measured from her skin: until then there is nothing to show, then it is kept. */
    @Test
    fun offAllFoursTheDotsWaitForHerGround() {
        val standing = allFours.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true),
            freeLegPose = FreePosition.STANDING.start().copy(leanDeg = 3.21f))
        val v = Screen(standing, alpha = true)
        assertTrue(v.mode.dots(v.view).isEmpty())
        VulvaAnatomySceneMesh().update(standing, includeLithotomyBody = true)
        assertEquals(9, v.mode.dots(v.view).size)
        v.drag(rightKnee, 30f, -150f)
        assertEquals(FreePosition.STANDING, pose(v.state).position)
        assertTrue(pose(v.state).hipOf(1f) > pose(v.state).hipOf(-1f) + 5f)
        assertTrue(pose(v.state).groundHeight.isNaN())
    }
}
