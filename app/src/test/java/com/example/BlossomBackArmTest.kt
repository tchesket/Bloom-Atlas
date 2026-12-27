package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.EventGestureRoutine
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeRoll
import com.example.ui.components.PoseHandles
import com.example.ui.components.SitUpBend
import com.example.ui.components.TouchTargetZone
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaGlTextureView
import com.example.ui.components.withBackArm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/** Her arms on her back as posed by dragging ([BackArm]): on the bed and on her, never through them, and no hop on taking hold. */
class BlossomBackArmTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val sides = listOf(-1f, 1f)
    private val STEPS = 42
    private val sitUps = listOf(0f, 0.5f, 1f)
    private val upper = BlossomArmIkRig.UPPER_ARM_LEN
    private val fore = BlossomArmIkRig.FOREARM_LEN

    private fun angle(sitUp: Float) = SitUpBend.ANGLE * sitUp

    /** How far above the bed (square to it) a point of her arm is drawn, [p] in her upper body's frame. */
    private fun aboveBed(p: BlossomArmIkRig.Vec3, sitUp: Float): Float {
        val q = FloatArray(3)
        SitUpBend.upper(p.x, p.y, p.z, angle(sitUp), q)
        SitUpBend.unbend(q[0], q[1], q[2], angle(sitUp), q)
        return q[2] - BlossomBodyBuilder.mattressSurfaceZ(q[1])
    }

    private fun everyArm(each: (FreeArm) -> Unit) {
        for (raise in -40..140 step 30) for (out in listOf(0f, 30f, 60f, 85f)) for (elbow in listOf(0f, 50f, 100f)) for (turn in listOf(-60f, 0f, 80f))
            each(FreeArm(raise.toFloat(), out, elbow, turn))
    }

    @Test
    fun whateverTheAnglesHerArmStaysOnTopOfTheBed() {
        val report = StringBuilder()
        var bad = 0
        for (sitUp in sitUps) for (side in sides) everyArm { a ->
            val s = BlossomArmIkRig.solveBackArm(side, a, null, angle(sitUp))
            assertEquals("$a upper arm", upper, (s.elbow - s.shoulder).len(), 1e-3f)
            assertEquals("$a forearm", fore, (s.wrist - s.elbow).len(), 1e-3f)
            var low = aboveBed(s.elbow, sitUp) - 0.35f
            for (i in 0..5) low = minOf(low, aboveBed(s.wrist + s.poseHand.axisY * (1.5f * i / 5f), sitUp) - 0.18f)
            if (low < 0f) { bad++; if (bad < 12) report.append("sitting up $sitUp side $side $a: %.2f too low\n".format(-low)) }
        }
        assertEquals(report.toString(), 0, bad)
    }

    @Test
    fun theAnglesPoseHerArm() {
        // Straight up, straight out, and bent across her: where the angles say, away from the bed.
        for (side in sides) {
            val up = BlossomArmIkRig.solveBackArm(side, FreeArm(90f, 0f, 0f), null)
            assertTrue("up: ${up.wrist}", up.wrist.z - up.shoulder.z > 0.98f * (upper + fore))
            val out = BlossomArmIkRig.solveBackArm(side, FreeArm(0f, 85f, 0f), null)
            assertTrue("out: ${out.wrist}", (out.wrist.x - out.shoulder.x) * side > 0.95f * (upper + fore))
            val over = BlossomArmIkRig.solveBackArm(side, FreeArm(140f, 10f, 40f), null)
            assertTrue("overhead: ${over.wrist}", over.wrist.y > over.shoulder.y + 2.5f)
        }
    }

    /** Out to the side and let down, the whole arm lies on the bed: it does not float. */
    @Test
    fun anArmOutToTheSideLiesOnTheBed() {
        for (sitUp in sitUps) for (side in sides) {
            val s = BlossomArmIkRig.solveBackArm(side, FreeArm(0f, 85f, 0f), null, angle(sitUp))
            assertTrue("elbow ${aboveBed(s.elbow, sitUp)}", aboveBed(s.elbow, sitUp) < 0.40f)
            assertTrue("wrist ${aboveBed(s.wrist, sitUp)}", aboveBed(s.wrist, sitUp) < 0.27f)
        }
    }

    /** Turned inward as far as it goes the forearm comes to rest on her: not inside her chest, belly or head. */
    @Test
    fun itStopsAtHerBodyAndHead() {
        val report = StringBuilder()
        var bad = 0
        for (side in sides) everyArm { a ->
            if (a.turnDeg <= 0f) return@everyArm
            val s = BlossomArmIkRig.solveBackArm(side, a, null)
            for (i in 1..8) {
                val p = s.elbow + (s.wrist - s.elbow).normalized() * ((fore + 1.3f) * i / 8f)
                val torso = BlossomArmIkRig.evaluateTorsoOnlySdfApprox(p.x, p.y, p.z)
                val h = FloatArray(3) { c -> (floatArrayOf(p.x, p.y, p.z)[c] - FreeRoll.HEAD[c]) / FreeRoll.HEAD_R[c] }
                val head = sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2])
                if ((p.y < 4.9f && torso < 0.1f) || head < 1f) {
                    bad++
                    if (bad < 12) report.append("side $side $a point $i $p: torso %.2f head %.2f\n".format(torso, head))
                    break
                }
            }
        }
        assertEquals(report.toString(), 0, bad)
    }

    private fun meshes(scene: VulvaAnatomySceneMesh) = listOf(scene.blossomBodyMesh, scene.blossomPalmsMesh, scene.blossomHandsMesh, scene.blossomNailsMesh)

    private fun drawn(s: VulvaDeformationState, scene: VulvaAnatomySceneMesh = VulvaAnatomySceneMesh()): List<FloatArray> {
        scene.update(s, includeLithotomyBody = true)
        return meshes(scene).map { m -> FloatArray(3 * m.vertexCount) { m.vertexBuffer.get(it / 3 * st + it % 3) } }
    }

    private fun farthest(a: List<FloatArray>, b: List<FloatArray>): Float {
        var most = 0f
        for (m in a.indices) for (i in a[m].indices) most = max(most, abs(a[m][i] - b[m][i]))
        return most
    }

    private val named = listOf(APP_DEFAULTS, APP_DEFAULTS.copy(sitUp = 1f),
        APP_DEFAULTS.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f, rightArmPose = BlossomArmPose.HAND_OVER_MOUTH, rightArmProgress = 1f))

    /** The first of her arm that a drag takes over moves nothing: no hop on taking hold, or on giving it back. */
    @Test
    fun takingHoldMovesNothingAtFirst() {
        for (s in named) {
            val before = drawn(s)
            val arm = FreeArm(80f, 30f, 70f, 20f)
            val none = drawn(s.copy(leftBackArm = BackArm(arm, 0f), rightBackArm = BackArm(arm, 0f)))
            for (m in before.indices) assertArrayEquals(before[m], none[m], 0f)
            val bit = farthest(before, drawn(s.copy(leftBackArm = BackArm(arm, 0.002f), rightBackArm = BackArm(arm, 0.002f))))
            assertTrue("a hop of $bit", bit in 1e-6f..0.05f)
        }
    }

    @Test
    fun takenOverTheReadyMadePoseCountsNoMore() {
        val arm = BackArm(FreeArm(80f, 30f, 70f, 20f))
        val a = drawn(named[0].copy(leftBackArm = arm, rightBackArm = arm))
        val b = drawn(named[2].copy(leftBackArm = arm, rightBackArm = arm))
        assertTrue("differs by ${farthest(a.drop(1), b.drop(1))}", farthest(a.drop(1), b.drop(1)) < 1e-4f)
        assertTrue("and it is posed", farthest(a, drawn(named[0])) > 2f)
    }

    /** One scene kept from frame to frame, as in the app: each change is drawn, and letting go brings the old pose back exactly. */
    @Test
    fun aKeptSceneFollowsEachChange() {
        val scene = VulvaAnatomySceneMesh()
        val s = APP_DEFAULTS
        val rest = drawn(s, scene)
        val steps = listOf(s.copy(leftBackArm = BackArm(FreeArm(60f, 20f, 40f), 0.5f)), s.copy(leftBackArm = BackArm(FreeArm(60f, 20f, 40f))),
            s.copy(leftBackArm = BackArm(FreeArm(70f, 20f, 40f))), s.copy(leftBackArm = BackArm(FreeArm(70f, 20f, 40f)), sitUp = 0.6f))
        var last = rest
        for (n in steps) {
            val now = drawn(n, scene)
            assertTrue("$n not drawn", farthest(now, last) > 0.05f)
            assertTrue("$n left something behind", farthest(now, drawn(n)) < 1e-4f)
            last = now
        }
        val back = drawn(s, scene)
        for (m in rest.indices) assertArrayEquals(rest[m], back[m], 1e-5f)
    }

    /** From the ready-made pose to the dragged one and back in small steps, her bones whole. */
    @Test
    fun theHandGlidesOver() {
        for (s in named) for (side in sides) {
            val near = PoseHandles.armAsDrawn(side, s)
            var last: BlossomArmIkRig.Vec3? = null
            for (i in 0..40) {
                val sol = BlossomArmIkRig.liveBackArm(side, s.withBackArm(side, BackArm(FreeArm(80f, 30f, 70f, 20f), i / 40f, near)))
                assertEquals(upper, (sol.elbow - sol.shoulder).len(), 2e-3f)
                assertEquals(fore, (sol.wrist - sol.elbow).len(), 2e-3f)
                last?.let { assertTrue("step $i: ${(sol.wrist - it).len()}", (sol.wrist - it).len() < 0.35f) }
                last = sol.wrist
            }
            val posed = BlossomArmIkRig.solveBackArm(side, FreeArm(80f, 30f, 70f, 20f), null, SitUpBend.angle(s))
            assertTrue("ends on the dragged arm", (posed.wrist - last!!).len() < 1e-3f)
        }
    }

    /** Let go of anywhere, her arm goes back to rest, or to the ready-made pose it is on its way to, over the bed and around her, not through them. */
    @Test
    fun onItsWayBackItPassesThroughNothing() {
        val report = StringBuilder()
        var bad = 0; var n = 0; var farthest = 0f
        // How deep her elbow, forearm and hand are in the bed, and in her trunk or head.
        fun deep(s: BlossomArmIkRig.SideArmIkSolution, sitUp: Float): Pair<Float, Float> {
            var bed = aboveBed(s.elbow, sitUp) - 0.35f
            var her = 9f
            for (i in 1..10) {
                val p = if (i <= 6) s.elbow + (s.wrist - s.elbow) * (i / 6f) else s.wrist + s.poseHand.axisY * (1.5f * (i - 6) / 4f)
                if (i > 6) bed = minOf(bed, aboveBed(p, sitUp) - 0.18f)
                val e = (p - BlossomArmIkRig.Vec3(FreeRoll.HEAD[0], FreeRoll.HEAD[1], FreeRoll.HEAD[2])).let { sqrt(sq(it.x / FreeRoll.HEAD_R[0]) + sq(it.y / FreeRoll.HEAD_R[1]) + sq(it.z / FreeRoll.HEAD_R[2])) - 1f }
                her = minOf(her, e, if (p.y < 4.9f) BlossomArmIkRig.evaluateTorsoOnlySdfApprox(p.x, p.y, p.z) else 9f)
            }
            return minOf(bed, 0f) to minOf(her, 0.1f)
        }
        for (pose in listOf(BlossomArmPose.REST, BlossomArmPose.UPPER_CHEST_REST, BlossomArmPose.GRAB_BREAST, BlossomArmPose.HAND_OVER_MOUTH)) for (sitUp in listOf(0f, 1f))
            for (raise in listOf(-40f, 0f, 45f, 90f, 140f)) for (out in listOf(0f, 40f, 85f)) for (elbow in listOf(0f, 60f, 130f)) for (turn in listOf(-60f, 20f, 100f)) {
                val a = FreeArm(raise, out, elbow, turn)
                // The ready-made pose sets out as the dragged one lets go, and takes twice as long.
                fun s(i: Int) = APP_DEFAULTS.copy(sitUp = sitUp, leftArmPose = pose, leftArmProgress = if (pose == BlossomArmPose.REST) 0f else i / (2f * STEPS))
                val start = PoseHandles.lettingGo(-1f, s(0).withBackArm(-1f, BackArm(a)))!!
                val way = (0..STEPS).map { BlossomArmIkRig.liveBackArm(-1f, s(it).withBackArm(-1f, start.copy(share = 1f - it / STEPS.toFloat()))) }
                n++
                assertTrue("$a starts elsewhere", (way[0].wrist - BlossomArmIkRig.liveBackArm(-1f, s(0).withBackArm(-1f, BackArm(a))).wrist).len() < 0.1f)
                way.zipWithNext { x, y -> farthest = max(farthest, (x.wrist - y.wrist).len()) }
                val from = deep(way.first(), sitUp)
                // No deeper than it was at first or the ready-made pose is by itself there.
                var bed = 0f; var her = 0f
                way.forEachIndexed { k, x ->
                    val at = deep(x, sitUp); val alone = deep(BlossomArmIkRig.liveBackArm(-1f, s(k)), sitUp)
                    bed = max(bed, minOf(from.first, alone.first) - at.first); her = max(her, minOf(from.second, alone.second) - at.second)
                }
                if (bed > 0.1f || her > 0.1f) { bad++; if (bad < 25) report.append("$pose sitting up $sitUp $a: %.2f into the bed, %.2f into her\n".format(bed, her)) }
            }
        assertEquals("$bad of $n, at most $farthest a step\n$report", 0, bad)
        assertTrue("$farthest in a step", farthest < 0.9f)
    }

    private fun sq(v: Float) = v * v

    /** Her hand, wrist and forearm as drawn lie on the bed, not in it. */
    @Test
    fun drawnOnTheBedItDoesNotSinkIn() {
        val report = StringBuilder()
        var ok = true
        val scene = VulvaAnatomySceneMesh()
        val q = FloatArray(3)
        for (sitUp in listOf(0f, 1f)) for (a in listOf(FreeArm(-40f, 30f, 0f), FreeArm(0f, 85f, 0f), FreeArm(0f, 80f, 90f, 80f), FreeArm(0f, 60f, 100f, -60f),
            FreeArm(140f, 40f, 90f), FreeArm(140f, 60f, 60f, 40f), FreeArm(10f, 30f, 30f, 80f))) {
            val s = APP_DEFAULTS.copy(sitUp = sitUp, leftBackArm = BackArm(a), rightBackArm = BackArm(a))
            scene.update(s, includeLithotomyBody = true)
            var low = 0f
            for (m in listOf(scene.blossomPalmsMesh, scene.blossomHandsMesh)) for (i in 0 until m.vertexCount) {
                for (c in 0..2) q[c] = m.vertexBuffer.get(i * st + c)
                low = max(low, BlossomBodyBuilder.mattressSurfaceZ(q[1]) - q[2])
            }
            report.append("sitting up $sitUp $a: %.3f\n".format(low))
            if (low > 0.06f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun aTouchFindsTheHandWhereItIsDrawn() {
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 12f, zoom = 0.2f, targetY = 1.5f, targetZ = 0f)
        for (sitUp in listOf(0f, 1f)) for (side in sides) {
            val s = APP_DEFAULTS.copy(sitUp = sitUp).withBackArm(side, BackArm(FreeArm(90f, 60f, 20f)))
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            val m = scene.blossomPalmsMesh
            val sum = FloatArray(3)
            var n = 0
            for (i in 0 until m.vertexCount) if (m.vertexBuffer.get(i * st) * side > 0f) { for (c in 0..2) sum[c] += m.vertexBuffer.get(i * st + c); n++ }
            val at = BlossomTouchHitResolver.posedProjector(cam, 0.86f, s).projectUnclamped(floatArrayOf(sum[0] / n, sum[1] / n, sum[2] / n))!!
            val hit = BlossomTouchHitResolver.resolveTouchZone(Offset(at.x, at.y), cam, 0.86f, s, showFullBody = true)
            assertEquals(if (side < 0f) TouchTargetZone.LEFT_HAND else TouchTargetZone.RIGHT_HAND, hit.zone)
        }
    }

    /** A dragged hand breathes with the skin under it, wherever it lies, as the arm it is on does. */
    @Test
    fun aDraggedHandBreathesWithHerArm() {
        assertEquals(0f, VulvaGlTextureView.evaluateHandBreathWeight(true, BlossomArmPose.REST, 0f), 0f)
        assertEquals(1f, VulvaGlTextureView.evaluateHandBreathWeight(true, BlossomArmPose.REST, 0f, dragged = 1f), 0f)
        assertEquals(0.5f, VulvaGlTextureView.evaluateHandBreathWeight(true, BlossomArmPose.REST, 0f, dragged = 0.5f), 1e-6f)
        assertEquals(1f, VulvaGlTextureView.evaluateHandBreathWeight(true, BlossomArmPose.UPPER_CHEST_REST, 1f, dragged = 0.5f), 1e-6f)
        assertEquals(0f, VulvaGlTextureView.evaluateHandBreathWeight(false, BlossomArmPose.REST, 0f, dragged = 1f), 0f)
    }

    /** A dragged arm is the user's: what she does with her hands by herself goes to the other arm, or waits. */
    @Test
    fun herOwnGesturesLeaveADraggedArmAlone() {
        for (left in listOf(true, false)) {
            val session = BlossomViewportSessionState()
            session.setBackArm(left, BackArm(FreeArm(90f, 60f, 20f)))
            val hers = session.eventGestureController
            repeat(20) { n ->
                val rest = BlossomArmPose.REST
                if (n % 2 == 0) hers.onEventStarted(rest, rest, twoHandSpreadActive = false, enabled = true, rng = Random(n))
                else hers.startPreview(EventGestureRoutine.COVER_AND_RELEASE, rest, rest, twoHandSpreadActive = false, nowMs = 0L, rng = Random(n))
                assertEquals("$left $n", false to true, (if (left) hers.autoControlledLeft else hers.autoControlledRight) to (if (left) hers.autoControlledRight else hers.autoControlledLeft))
                hers.onEventEndedOrCancelled()
                hers.stopPreview()
            }
            session.setBackArm(!left, BackArm(FreeArm(90f, 60f, 20f)))
            hers.onEventStarted(BlossomArmPose.REST, BlossomArmPose.REST, twoHandSpreadActive = false, enabled = true, rng = Random(1))
            assertEquals(false to false, hers.autoControlledLeft to hers.autoControlledRight)
            hers.onEventEndedOrCancelled()
            session.setBackArm(true, null)
            session.setBackArm(false, null)
            hers.onEventStarted(BlossomArmPose.REST, BlossomArmPose.REST, twoHandSpreadActive = false, enabled = true, rng = Random(1))
            assertTrue(hers.autoControlledLeft || hers.autoControlledRight)
        }
    }

    /** She can tell that her arm is not at rest. */
    @Test
    fun whatSheKnowsOfHerselfHasTheDraggedArm() {
        val session = BlossomViewportSessionState()
        session.setBackArm(true, BackArm(FreeArm(90f, 60f, 20f)))
        val knows = session.captureBodyContextSnapshot()
        assertEquals("posed" to BlossomArmPose.REST.wireLabel, knows.leftArmPose to knows.rightArmPose)
        session.allFoursMode = true
        assertEquals(BlossomArmPose.REST.wireLabel, session.captureBodyContextSnapshot().leftArmPose)
    }
}
