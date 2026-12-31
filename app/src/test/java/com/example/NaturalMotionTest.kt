package com.example

import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.NaturalMotion
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/** Settings "Natural movement": the rest of her answers a movement and then settles ([NaturalMotion]). */
class NaturalMotionTest {
    private val still = VulvaDeformationState()
    private val dt = 1f / 60f

    /** Runs [seconds] of frames with [pose] at each time, and gives every frame shown to [see]. */
    private fun NaturalMotion.run(seconds: Float, dt: Float = this@NaturalMotionTest.dt, sway: Boolean = false, pose: (Float) -> VulvaDeformationState, see: (Float, VulvaDeformationState) -> Unit = { _, _ -> }) {
        var t = 0f
        while (t < seconds) { t += dt; see(t, step(pose(t), dt, sway = sway)) }
    }

    /** From 0 to 1 over [seconds], eased at both ends. */
    private fun ease(t: Float, seconds: Float = 0.5f): Float { val u = (t / seconds).coerceIn(0f, 1f); return u * u * (3f - 2f * u) }

    private val moves: Map<String, (Float) -> VulvaDeformationState> = mapOf(
        "head turn" to { t -> still.copy(headTurn = 0.8f * ease(t)) },
        "nod" to { t -> still.copy(headPitch = -0.7f * ease(t)) },
        "sit up" to { t -> still.copy(sitUp = ease(t)) },
        "arm" to { t -> still.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = ease(t)) },
        "dragged arm" to { t -> still.copy(rightBackArm = BackArm(FreeArm(raiseDeg = 60f + 50f * ease(t)))) },
        "leg" to { t -> still.copy(leftLegSpread = 0.8f * ease(t)) },
    )

    @Test
    fun aStillPoseIsLeftAlone() {
        val motion = NaturalMotion()
        motion.run(1f, pose = { still }) { _, shown -> assertSame(still, shown) }
        assertFalse(motion.settling)
    }

    @Test
    fun everyMovementEndsExactlyWhereItDoesWithoutIt() {
        for ((name, move) in moves) {
            val motion = NaturalMotion()
            val end = move(9f)
            var last: VulvaDeformationState? = null
            motion.run(4f, pose = { t -> if (t > 0.5f) end else move(t) }) { _, shown -> last = shown }
            assertSame(name, end, last)
            assertFalse(name, motion.settling)
        }
    }

    @Test
    fun herHeadTrailsATurnThenPassesItALittle() {
        val motion = NaturalMotion()
        var trail = 0f; var past = 0f
        motion.run(2f, pose = moves.getValue("head turn")) { t, shown ->
            val off = shown.headTurn - 0.8f * ease(t)
            if (t < 0.4f) trail = minOf(trail, off) else past = max(past, off)
        }
        assertTrue("trails $trail", trail in -0.12f..-0.03f)
        assertTrue("passes $past", past in 0.002f..0.05f)
    }

    @Test
    fun sittingUpLeavesHerHeadBehindAtFirst() {
        val motion = NaturalMotion()
        var low = 0f
        motion.run(0.5f, pose = moves.getValue("sit up")) { _, shown -> low = minOf(low, shown.headPitch) }
        assertTrue("$low", low < -0.03f)
    }

    @Test
    fun anArmMovesHerShoulderHeadAndOtherHand() {
        val motion = NaturalMotion()
        var shoulder = 0f; var head = 0f; var other = 0f; var fingers = 0f; var same = 0f
        motion.run(1.5f, pose = moves.getValue("arm")) { _, shown ->
            shoulder = max(shoulder, abs(shown.shoulderRelaxL)); head = max(head, abs(shown.headTurn))
            other = max(other, abs(shown.rightArmShift)); fingers = max(fingers, shown.rightFingerCurl); same = max(same, abs(shown.leftArmShift))
        }
        assertTrue("shoulder $shoulder", shoulder > 0.08f)
        assertTrue("head $head", head > 0.008f)
        assertTrue("other arm $other", other > 0.02f)
        assertTrue("fingers $fingers", fingers > 0.02f)
        assertEquals("the arm that is placed keeps its own path", 0f, same, 0f)
    }

    @Test
    fun aLegMovesItsOwnToesMost() {
        val motion = NaturalMotion()
        var left = 0f; var right = 0f
        motion.run(1.5f, pose = moves.getValue("leg")) { _, shown -> left = max(left, shown.leftToeWiggle); right = max(right, shown.rightToeWiggle) }
        assertTrue("$left $right", left > 0.05f && left > 2f * right)
    }

    /** Hands that hold or rest on something, and her hands on the ground on all fours, must not slide. */
    @Test
    fun placedHandsStayPut() {
        for (pose in listOf<(Float) -> VulvaDeformationState>(
            { t -> still.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f, rightArmPose = BlossomArmPose.GRAB_BREAST, rightArmProgress = 1f, sitUp = ease(t)) },
            { t -> still.copy(selfSpreadPose = 1f, sitUp = ease(t)) },
            { t -> still.copy(allFoursMode = true, headTurn = ease(t), leftLegSpread = 0.3f * ease(t)) },
            { t -> still.copy(leftBackArm = BackArm(FreeArm()), rightBackArm = BackArm(FreeArm()), sitUp = ease(t)) },
        )) {
            NaturalMotion().run(1.5f, pose = pose) { t, shown ->
                val raw = pose(t)
                assertEquals(raw.leftArmShift, shown.leftArmShift, 0f); assertEquals(raw.rightArmShift, shown.rightArmShift, 0f)
                assertEquals(raw.leftFingerCurl, shown.leftFingerCurl, 0f); assertEquals(raw.rightFingerCurl, shown.rightFingerCurl, 0f)
            }
        }
    }

    /** Only her head, shoulders, arms and toes ever answer: every other value is passed on as it came. */
    @Test
    fun nothingElseOfHerIsTouched() {
        for ((name, move) in moves) NaturalMotion().run(1.5f, sway = true, pose = move) { t, shown ->
            val raw = move(t)
            assertEquals(name, raw, shown.copy(
                headTurn = raw.headTurn, headPitch = raw.headPitch, headRollOffset = raw.headRollOffset,
                shoulderRelaxL = raw.shoulderRelaxL, shoulderRelaxR = raw.shoulderRelaxR,
                leftArmShift = raw.leftArmShift, rightArmShift = raw.rightArmShift,
                leftFingerCurl = raw.leftFingerCurl, rightFingerCurl = raw.rightFingerCurl,
                leftToeWiggle = raw.leftToeWiggle, rightToeWiggle = raw.rightToeWiggle,
                leftArmPose = raw.leftArmPose, leftArmProgress = raw.leftArmProgress, rightBackArm = raw.rightBackArm,
            ))
        }
    }

    @Test
    fun itStaysSmallAndSmoothHoweverWildTheInput() {
        val rng = kotlin.random.Random(7)
        for (step in listOf(1f / 120f, 1f / 60f, 1f / 15f, 0.4f)) {
            val motion = NaturalMotion()
            var raw = still
            motion.run(20f, dt = step, sway = true, pose = {
                if (rng.nextFloat() < 0.2f) raw = still.copy(headTurn = rng.nextFloat() * 2f - 1f, headPitch = rng.nextFloat() * 2f - 1f,
                    sitUp = rng.nextFloat(), leftLegSpread = rng.nextFloat(), rightLegSpread = rng.nextFloat())
                raw
            }) { _, shown ->
                assertTrue(abs(shown.headTurn) <= 1f && abs(shown.headTurn - raw.headTurn) < 0.13f)
                assertTrue(abs(shown.headPitch) <= 1f && abs(shown.headPitch - raw.headPitch) < 0.13f)
                assertTrue(abs(shown.headRollOffset) < 0.06f)
                assertTrue(shown.shoulderRelaxL in -0.25f..1f && shown.shoulderRelaxR in -0.25f..1f)
                assertTrue(abs(shown.leftArmShift) < 0.2f && shown.leftFingerCurl in 0f..0.2f && shown.leftToeWiggle in 0f..0.35f)
            }
        }
    }

    @Test
    fun itLooksTheSameAtAnyFrameRate() {
        fun peak(dt: Float): Float {
            var low = 0f
            NaturalMotion().run(1f, dt = dt, pose = moves.getValue("head turn")) { t, shown -> low = minOf(low, shown.headTurn - 0.8f * ease(t)) }
            return low
        }
        assertEquals(peak(1f / 120f), peak(1f / 30f), 0.012f)
    }

    @Test
    fun atRestSheSwaysBarelyAndWithoutJumps() {
        val motion = NaturalMotion()
        var most = 0f; var least = 1f; var jump = 0f; var before = 0f
        motion.run(40f, sway = true, pose = { still }) { t, shown ->
            if (t > 3f) { most = max(most, abs(shown.headTurn) + abs(shown.headPitch)); least = minOf(least, shown.shoulderRelaxL) }
            jump = max(jump, abs(shown.headTurn - before)); before = shown.headTurn
        }
        assertTrue("$most", most in 0.006f..0.04f)
        assertTrue("$jump", jump < 0.0015f)
        assertTrue("$least", least >= -0.25f)
        assertFalse(motion.settling)
    }

    @Test
    fun anotherPositionIsNotAMovement() {
        val motion = NaturalMotion()
        motion.run(0.5f, pose = { still.copy(headTurn = 0.5f) })
        val there = still.copy(allFoursMode = true, headTurn = -0.5f, leftLegSpread = 0.4f)
        assertSame(there, motion.step(there, dt, sway = false))
    }

    /** While [calm] nothing new is added; what is under way still settles. */
    @Test
    fun calmAddsNothing() {
        val motion = NaturalMotion()
        var t = 0f
        while (t < 1.5f) { t += dt; val raw = moves.getValue("sit up")(t); assertSame(raw, motion.step(raw, dt, calm = true)) }
    }

    /** Her drawn shape: with every answer at its strongest, nothing between her waist and her knees moves but her arms. */
    @Test
    fun herHipsAndThighsAreDrawnExactlyAsBefore() {
        val scene = VulvaAnatomySceneMesh()
        fun draw(s: VulvaDeformationState): List<FloatArray> {
            scene.update(s, includeLithotomyBody = true)
            return listOf(scene.blossomBodyMesh, scene.blossomVulvaPatchMesh, scene.blossomToesMesh).map { it.vertexData.copyOf() }
        }
        val stride = DynamicGlMesh.FLOATS_PER_VERTEX
        fun move(t: Float) = APP_DEFAULTS.copy(headTurn = 0.8f * ease(t), sitUp = 0.3f * ease(t), leftLegSpread = 0.2f + 0.5f * ease(t))
        val motion = NaturalMotion()
        var raw = move(0f); var shown = raw; var t = 0f
        while (t < 0.3f) { t += dt; raw = move(t); shown = motion.step(raw, dt) }
        assertTrue(shown.leftToeWiggle > 0.02f && shown.headTurn != raw.headTurn && shown.leftArmShift != 0f)
        val armsOnly = draw(raw.copy(leftArmShift = shown.leftArmShift, rightArmShift = shown.rightArmShift,
            leftFingerCurl = shown.leftFingerCurl, rightFingerCurl = shown.rightFingerCurl))
        val plain = draw(raw); val answered = draw(shown)
        assertTrue("her private area", plain[1].contentEquals(answered[1]))
        var moved = 0
        for (v in 0 until plain[0].size / stride) {
            val y = plain[0][v * stride + 1]
            if (y < -2.5f || y > 3f) continue
            for (k in 0 until stride) {
                val a = plain[0][v * stride + k]; val b = answered[0][v * stride + k]; val arm = armsOnly[0][v * stride + k]
                if (a != b && a == arm) moved++
            }
        }
        assertEquals("values changed between waist and knees by anything but her arms", 0, moved)
    }
}
