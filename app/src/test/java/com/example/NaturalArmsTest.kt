package com.example

import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.FreeArm
import com.example.ui.components.HandTrail
import com.example.ui.components.NaturalMotion
import com.example.ui.components.SitUpBend
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Settings "Natural movement": the weight of her arms and what follows what ([NaturalMotion]). */
class NaturalArmsTest {
    private val still = VulvaDeformationState()
    private val dt = 1f / 60f
    private fun ease(t: Float, seconds: Float = 0.5f): Float { val u = (t / seconds).coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
    private fun lifted(k: Float) = still.copy(leftBackArm = BackArm(FreeArm(raiseDeg = 20f + 60f * k, outDeg = 20f, elbowDeg = 20f + 60f * k)))
    private fun placing(k: Float, pose: BlossomArmPose = BlossomArmPose.UPPER_CHEST_REST) =
        if (k > 0f) still.copy(leftArmPose = pose, leftArmProgress = k) else still

    /** Frames of [seconds] with [pose], under a finger while [held] says so; [see] gets the time, the pose given and the one shown. */
    private fun frames(seconds: Float, held: (Float) -> Boolean = { false }, wrist: ((Float) -> BlossomArmIkRig.Vec3)? = null, motion: NaturalMotion = NaturalMotion(),
                       pose: (Float) -> VulvaDeformationState, see: (Float, VulvaDeformationState, VulvaDeformationState) -> Unit) {
        var t = 0f
        while (t < seconds) {
            val raw = pose(t)
            see(t, raw, motion.step(raw, dt, sway = false, leftHeld = held(t)))
            wrist?.let { motion.wristAt(-1f, it(t)) }
            t += dt
        }
    }

    @Test
    fun underAFingerAnArmIsExactlyWhereItIsPutIt() {
        frames(1f, held = { true }, pose = { lifted(ease(it)) }) { _, raw, shown -> assertEquals(raw.leftBackArm, shown.leftBackArm) }
    }

    @Test
    fun letGoMidSwingItDriftsOnALittleAndComesBack() {
        val stop = 0.25f
        var further = 0f; var end: VulvaDeformationState? = null
        frames(3f, held = { it < stop }, pose = { lifted(ease(minOf(it, stop))) }) { t, raw, shown ->
            if (t >= stop) further = max(further, shown.leftBackArm!!.arm.raiseDeg - raw.leftBackArm!!.arm.raiseDeg)
            end = shown
        }
        assertTrue("$further", further in 1f..8f)
        assertEquals(lifted(ease(stop)), end)
    }

    @Test
    fun movedByItselfTheElbowTrailsMoreThanTheShoulder() {
        var shoulder = 0f; var elbow = 0f; var end: VulvaDeformationState? = null
        frames(3f, pose = { lifted(ease(it)) }) { t, raw, shown ->
            if (t < 0.3f) {
                shoulder = max(shoulder, raw.leftBackArm!!.arm.raiseDeg - shown.leftBackArm!!.arm.raiseDeg)
                elbow = max(elbow, raw.leftBackArm!!.arm.elbowDeg - shown.leftBackArm!!.arm.elbowDeg)
            }
            end = shown
        }
        assertTrue("$shoulder $elbow", shoulder > 1f && elbow > 1.6f * shoulder && elbow < 14f)
        assertEquals(lifted(1f), end)
    }

    /** Into a ready-made pose, her shoulder and head start and her hand follows. */
    @Test
    fun aHandStartsAfterHerShoulderAndArrives() {
        var behind = 0f; var shoulderAt = -1f; var handAt = -1f; var before = 0f; var end: VulvaDeformationState? = null
        frames(3f, pose = { placing(ease(it, 0.8f)) }) { t, raw, shown ->
            behind = max(behind, raw.leftArmProgress - shown.leftArmProgress)
            assertTrue("never past the pose", shown.leftArmProgress <= raw.leftArmProgress + 1e-6f)
            assertTrue("never back", shown.leftArmProgress >= before - 1e-6f)
            before = shown.leftArmProgress
            if (shoulderAt < 0f && shown.shoulderRelaxL < -0.03f) shoulderAt = t
            if (handAt < 0f && shown.leftArmProgress > 0.05f) handAt = t
            end = shown
        }
        assertTrue("$behind", behind in 0.05f..0.25f)
        assertTrue("$shoulderAt before $handAt", shoulderAt in 0f..handAt)
        assertEquals(placing(1f), end)
    }

    /** The pose it came from last, long over, does not count. */
    @Test
    fun anEarlierPoseDoesNotStopItsTiming() {
        var behind = 0f
        frames(1f, pose = { placing(ease(it, 0.8f)).copy(leftArmFromPose = BlossomArmPose.HOLD_TOY) }) { _, raw, shown -> behind = max(behind, raw.leftArmProgress - shown.leftArmProgress) }
        assertTrue("$behind", behind > 0.05f)
    }

    @Test
    fun goingBackToRestItDoesNotJump() {
        var before = 1f; var jump = 0f; var end: VulvaDeformationState? = null
        frames(3f, pose = { placing(1f - ease(it, 0.6f)) }) { _, _, shown ->
            val at = if (shown.leftArmPose == BlossomArmPose.REST) 0f else shown.leftArmProgress
            jump = max(jump, abs(at - before)); before = at; end = shown
        }
        assertTrue("$jump", jump < 0.06f)
        assertSame(still, end)
    }

    /** Only resting, chest and mouth poses are timed; every other hand is passed on as it came. */
    @Test
    fun otherReadyMadePosesKeepTheirOwnTiming() {
        val timed = setOf(BlossomArmPose.REST, BlossomArmPose.UPPER_CHEST_REST, BlossomArmPose.HAND_OVER_MOUTH)
        for (pose in BlossomArmPose.values().filter { it !in timed }) {
            frames(1.5f, wrist = { BlossomArmIkRig.Vec3(-1f, 3f, 5f * it) }, pose = { placing(ease(it), pose) }) { _, raw, shown ->
                assertEquals(raw.leftArmPose, shown.leftArmPose); assertEquals(raw.leftArmProgress, shown.leftArmProgress, 0f)
                assertNull("$pose", shown.leftHandTrail)
            }
        }
    }

    /** From a dragged pose into one of those, its hand is right where that pose has it. */
    @Test
    fun aDraggedHandGoesOverIntoThemWithoutItsTrail() {
        val pose = { t: Float -> still.copy(rightArmPose = BlossomArmPose.HOLD_TOY, leftArmPose = BlossomArmPose.HOLD_TOY, leftArmProgress = 1f,
            leftBackArm = BackArm(FreeArm(), share = 1f - ease(t, 0.7f)).takeIf { t < 0.7f }) }
        frames(1.2f, wrist = { BlossomArmIkRig.Vec3(-1f, 3f, 5f * it) }, pose = pose) { t, _, shown -> assertNull("$t", shown.leftHandTrail) }
    }

    @Test
    fun aHandTrailsItsWristThenPassesItAndSettles() {
        val high = { t: Float -> BlossomArmIkRig.Vec3(-1.8f, 3f, 3f * ease(t)) }
        var trail = 0f; var past = 0f; var end: VulvaDeformationState? = null
        frames(3f, held = { true }, wrist = high, pose = { lifted(ease(it)) }) { _, _, shown ->
            val z = shown.leftHandTrail?.z ?: 0f
            trail = minOf(trail, z); past = max(past, z); end = shown
        }
        assertTrue("$trail", trail in -0.30f..-0.06f)
        assertTrue("$past", past in 0.004f..0.1f)
        assertNull(end!!.leftHandTrail)
    }

    @Test
    fun aRestingHandNeverTrails() {
        frames(1f, wrist = { BlossomArmIkRig.Vec3(-2f, 1f, 4f * it) }, pose = { still.copy(sitUp = ease(it)) }) { _, _, shown -> assertNull(shown.leftHandTrail) }
    }

    /** The hand turns about its wrist only: her arm and the hand's shape stay, and it is not pressed into the bed. */
    @Test
    fun theHandTurnsAtTheWristAndStaysOffTheBed() {
        fun dot(a: BlossomArmIkRig.Vec3, b: BlossomArmIkRig.Vec3) = a.dot(b)
        for (raise in listOf(0f, 5f, 30f, 90f)) for (sit in listOf(0f, 1f)) for (dir in listOf(HandTrail(0f, 0f, -0.25f), HandTrail(0.2f, 0f, 0.1f), HandTrail(0f, -0.2f, -0.1f))) {
            val s = still.copy(sitUp = sit, leftBackArm = BackArm(FreeArm(raiseDeg = raise, outDeg = 40f, elbowDeg = 20f)))
            val angle = SitUpBend.angle(s)
            val sol = BlossomArmIkRig.liveBackArm(-1f, s)
            val out = BlossomArmIkRig.withHandTrail(sol, dir, angle, null)
            assertEquals(sol.wrist, out.wrist); assertEquals(sol.poseForearm, out.poseForearm); assertEquals(sol.poseHand.origin, out.poseHand.origin)
            val h = out.poseHand
            assertEquals(1f, sqrt(dot(h.axisX, h.axisX)), 1e-3f); assertEquals(1f, sqrt(dot(h.axisY, h.axisY)), 1e-3f)
            assertEquals(0f, dot(h.axisX, h.axisY), 1e-3f); assertEquals(0f, dot(h.axisY, h.axisZ), 1e-3f)
            assertTrue(dot(sol.poseHand.axisY, h.axisY) > 0.95f)
            val bed = com.example.ui.components.BackBed(angle)
            fun low(f: BlossomArmIkRig.OrthoFrame) = (1..5).minOf { bed.clear(sol.wrist + f.axisY * (0.3f * it)) }
            assertTrue("raise $raise sit $sit: ${low(h)} was ${low(sol.poseHand)}", low(h) >= minOf(low(sol.poseHand), com.example.ui.components.BackBed.HAND) - 0.02f)
        }
    }

    @Test
    fun theDrawnHandFollowsTheTrailAndNothingElseDoes() {
        val scene = VulvaAnatomySceneMesh()
        val s = APP_DEFAULTS.copy(leftBackArm = BackArm(FreeArm(raiseDeg = 80f, outDeg = 20f, elbowDeg = 30f)))
        fun draw(d: VulvaDeformationState): List<FloatArray> { scene.update(d, includeLithotomyBody = true); return listOf(scene.blossomHandsMesh, scene.blossomVulvaPatchMesh, scene.blossomToesMesh).map { it.vertexData.copyOf() } }
        val plain = draw(s); val trailing = draw(s.copy(leftHandTrail = HandTrail(0.2f, 0f, 0f))); val again = draw(s)
        assertTrue(!plain[0].contentEquals(trailing[0]))
        assertTrue(plain[1].contentEquals(trailing[1]) && plain[2].contentEquals(trailing[2]))
        assertTrue(plain[0].contentEquals(again[0]))
    }

    /** What the answers make of a dragged arm still goes through the solver that keeps it off the bed and her body. */
    @Test
    fun wildSwingsKeepHerArmOffTheBed() {
        val rng = kotlin.random.Random(3)
        val motion = NaturalMotion()
        var arm = FreeArm(); var worst = 1f
        repeat(400) { n ->
            if (n % 12 == 0) arm = FreeArm(rng.nextFloat() * 180f - 40f, rng.nextFloat() * 85f, rng.nextFloat() * 130f, rng.nextFloat() * 100f - 30f, rng.nextFloat() * 100f - 50f)
            val shown = motion.step(still.copy(leftBackArm = BackArm(arm)), dt, sway = false, leftHeld = n % 24 < 6)
            val sol = BlossomArmIkRig.liveBackArm(-1f, shown)
            motion.wristAt(-1f, sol.wrist)
            worst = minOf(worst, com.example.ui.components.BackBed(0f).clear(sol.wrist))
        }
        assertTrue("$worst", worst >= com.example.ui.components.BackBed.HAND - 0.02f)
    }
}
