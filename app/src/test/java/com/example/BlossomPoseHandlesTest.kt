package com.example

import androidx.compose.ui.geometry.Offset
import com.example.ui.components.BackArm
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.LyingBack
import com.example.ui.components.LyingBend
import com.example.ui.components.OnBackLegs
import com.example.ui.components.PoseGrab
import com.example.ui.components.PoseHandle
import com.example.ui.components.PoseHandles
import com.example.ui.components.PosePart
import com.example.ui.components.ProjectedScreenPoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.backArm
import com.example.ui.components.hipOf
import com.example.ui.components.withBackArm
import com.example.ui.components.withHip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.sqrt

/** Posing her by dragging: the dots sit on her, follow the finger, and turn only that limb within its limits. */
class BlossomPoseHandlesTest {
    private val aspect = 0.86f
    private val onBack = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true))
    private val sides = listOf(-1f, 1f)
    private val positions = listOf(FreePosition.ALL_FOURS, FreePosition.KNEELING_UP, FreePosition.STANDING, FreePosition.SITTING, FreePosition.ON_SIDE)

    /** On her back with a leg raised (the alpha): one straight, the other's knee toward her chest; sitting up too. */
    private val raised = onBack.copy(leftLegRaise = 60f, rightLegRaise = 40f, leftLegExtend = 0.9f)

    /** On her back with her arms in ready-made poses, at rest, sitting up, and as dragged before. */
    private val armStates = listOf(onBack, onBack.copy(sitUp = 1f),
        onBack.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f, rightArmPose = BlossomArmPose.HAND_OVER_MOUTH, rightArmProgress = 1f),
        onBack.copy(sitUp = 0.5f, leftBackArm = BackArm(FreeArm(80f, 30f, 60f, 20f)), rightBackArm = BackArm(FreeArm(20f, 60f, 30f))))

    private fun free(p: FreeLegPose) = APP_DEFAULTS.copy(
        vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true, freeLegPose = p)

    /** [p] with its ground measured, as after a drawn frame. */
    private fun measured(p: FreeLegPose, scene: VulvaAnatomySceneMesh = VulvaAnatomySceneMesh()): VulvaDeformationState {
        val s = free(p)
        scene.update(s, includeLithotomyBody = true)
        return PoseHandles.grounded(s, null)
    }

    /** Each position as it starts, measured once. */
    private val starts by lazy { positions.associateWith { measured(it.start()) } }

    private fun camera(s: VulvaDeformationState, yaw: Float, pitch: Float = 12f) = VulvaCamera3D(yawDeg = yaw, pitchDeg = pitch,
        zoom = 0.2f, targetY = if (s.allFoursMode) 0.6f else -0.6f, targetZ = -0.3f, allFours = s.allFoursMode,
        ground = if (s.allFoursMode) FreeLegPose.of(s)?.position?.groundAt(0f)?.takeIf { s.freeLegPose.position != FreePosition.ALL_FOURS } else null)

    private fun at(h: PoseHandle, s: VulvaDeformationState, cam: VulvaCamera3D) = PoseHandles.screen(h, s, cam, aspect)!!.let { Offset(it.x, it.y) }
    private fun apart(a: Offset, b: Offset) = hypot((a.x - b.x) * aspect, a.y - b.y)

    /** [h] dragged from where it is to [to] in [n] finger moves. */
    private fun drag(h: PoseHandle, s0: VulvaDeformationState, cam: VulvaCamera3D, to: Offset, n: Int = 10, alpha: Boolean = true): VulvaDeformationState {
        var s = s0
        val from = at(h, s0, cam)
        val grab = PoseGrab(h, s0, alpha)
        for (i in 1..n) {
            grab.aim(s, cam, aspect, from + (to - from) * (i / n.toFloat()))
            s = grab.approach(s, 20f)
        }
        // The finger rests: a limb still swinging gets there.
        repeat(20) { if (!grab.arrived) s = grab.approach(s, 20f) }
        return s
    }

    @Test
    fun everyDotSitsOnHerSkinAsDrawn() {
        val report = StringBuilder()
        var ok = true
        fun check(name: String, s: VulvaDeformationState, skin: (Int, FloatArray) -> Unit, n: Int, parts: List<PosePart>) {
            val q = FloatArray(3)
            for (h in PoseHandles.available(s, alpha = true)) {
                if (h.part !in parts) continue
                val p = PoseHandles.point(h, s)
                var best = Float.MAX_VALUE
                for (i in 0 until n) {
                    skin(i, q)
                    val d = (q[0] - p[0]) * (q[0] - p[0]) + (q[1] - p[1]) * (q[1] - p[1]) + (q[2] - p[2]) * (q[2] - p[2])
                    if (d < best) best = d
                }
                // A limb's bone is within its radius of its skin.
                val limit = if (h.part == PosePart.KNEE) 0.62f else if (h.part == PosePart.ELBOW) 0.5f else 0.45f
                report.append("$name $h %.2f\n".format(sqrt(best)))
                if (sqrt(best) > limit) ok = false
            }
        }
        for (pos in positions) {
            val scene = VulvaAnatomySceneMesh()
            for (p in listOf(pos.start(), pos.start().copy(archDeg = 12f, leanDeg = 8f).withHip(1f, pos.hipMin + 40f).withOutward(1f, 28f))) {
                val s = measured(p, scene)
                val drawn = scene.freeSupport.drawn
                drawn.refresh(FreeLegPose.of(s)!!)
                check("$pos", s, { i, q -> for (c in 0..2) q[c] = drawn.points[3 * i + c] }, scene.blossomBodyMesh.vertexCount,
                    listOf(PosePart.KNEE, PosePart.FOOT, PosePart.ELBOW, PosePart.BACK))
            }
        }
        for (s in listOf(onBack, onBack.copy(leftLegSpread = 0.6f, rightLegExtend = 0.8f), onBack.copy(frogLegs = 1f), raised, onBack.copy(rightLegRaise = 90f))) {
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            val b = scene.blossomBodyMesh.vertexBuffer
            check("on back", s, { i, q -> for (c in 0..2) q[c] = b.get(i * DynamicGlMesh.FLOATS_PER_VERTEX + c) }, scene.blossomBodyMesh.vertexCount,
                listOf(PosePart.KNEE, PosePart.FOOT))
        }
        for (s in armStates) {
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            for ((part, mesh) in listOf(PosePart.ELBOW to scene.blossomBodyMesh, PosePart.HAND to scene.blossomPalmsMesh)) {
                assertEquals(2, PoseHandles.available(s, alpha = false).count { it.part == part })
                check("on back, arms", s, { i, q -> for (c in 0..2) q[c] = mesh.vertexBuffer.get(i * DynamicGlMesh.FLOATS_PER_VERTEX + c) }, mesh.vertexCount, listOf(part))
            }
        }
        assertTrue(report.toString(), ok)
    }

    /** With her lower back bent on her back the dots of her arms and back lie on her where she is drawn. */
    @Test
    fun theDotsGoWithHerBentBack() {
        val report = StringBuilder()
        var ok = true
        for (back in listOf(null, LyingBack(20f, 0f, 0f), LyingBack(-30f, 0f, 0f), LyingBack(0f, 20f, 0f), LyingBack(-10f, -10f, 15f))) for (arms in armStates) {
            val s = arms.copy(lyingBack = back)
            val bend = LyingBend.of(s)
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            for ((part, mesh) in listOf(PosePart.ELBOW to scene.blossomBodyMesh, PosePart.HAND to scene.blossomPalmsMesh, PosePart.BACK to scene.blossomBodyMesh)) for (h in PoseHandles.available(s, alpha = true)) {
                if (h.part != part) continue
                val p = PoseHandles.point(h, s)
                bend?.bend(p[0], p[1], p[2], p)
                val q = FloatArray(3)
                var best = Float.MAX_VALUE
                for (i in 0 until mesh.vertexCount) {
                    for (c in 0..2) q[c] = mesh.vertexBuffer.get(i * DynamicGlMesh.FLOATS_PER_VERTEX + c)
                    if (part == PosePart.BACK) bend?.bend(q[0], q[1], q[2], q) else bend?.chest(q[0], q[1], q[2], q)
                    best = minOf(best, gap(p, q))
                }
                // Her back's lies on her skin, a limb's in the middle of it.
                if (best > (if (part == PosePart.BACK) 0.1f else if (part == PosePart.ELBOW) 0.5f else 0.45f)) { ok = false; report.append("$back $h %.2f\n".format(best)) }
            }
        }
        assertTrue(report.toString(), ok)
    }

    /** Somewhere [h]'s own joints can take it from [s]: the same pose with them turned a good way. */
    private fun elsewhere(h: PoseHandle, s: VulvaDeformationState): VulvaDeformationState {
        val p = s.freeLegPose
        val a = h.side
        if (h.part == PosePart.ELBOW) {
            // Her elbow swung about the line from her shoulder to her hand, which stays.
            val from = if (s.allFoursMode) p.arm(a)!! else s.backArm(a)?.arm ?: PoseHandles.armAsDrawn(a, s)
            val d = PoseHandles.dials(h, if (s.allFoursMode) s else s.withBackArm(a, BackArm(from)))
            var t = if (s.allFoursMode) s else s.withBackArm(a, BackArm(from))
            for (dial in d) t = dial.set(t, (dial.get(t) + 18f).coerceIn(dial.min, dial.max))
            return t
        }
        if (h.part == PosePart.HAND && !s.allFoursMode) return s.withBackArm(a, BackArm(FreeArm(75f, 40f, 50f, 10f)))
        if (h.part == PosePart.BACK && !s.allFoursMode) return s.copy(lyingBack = LyingBack(-15f, 10f, 0f))
        if (!s.allFoursMode) return if (a < 0f) s.copy(leftLegSpread = s.leftLegSpread + 0.35f, leftLegExtend = 0.45f, leftLegRaise = if (s === onBack) 0f else s.leftLegRaise + 20f)
            else s.copy(rightLegSpread = s.rightLegSpread + 0.35f, rightLegExtend = 0.45f, rightLegRaise = if (s === onBack) 0f else s.rightLegRaise + 20f)
        // On her side the lower leg lies on the ground: it turns no further out.
        val lower = p.position == FreePosition.ON_SIDE && a < 0f
        val hip = if (p.hipOf(a) - 25f < p.position.hipMin) p.hipOf(a) + 25f else p.hipOf(a) - 25f
        val next = when (h.part) {
            PosePart.KNEE -> p.withHip(a, hip).withOutward(a, p.outwardOf(a) + if (lower) 0f else 14f)
            PosePart.FOOT -> p.withHip(a, hip).withOutward(a, p.outwardOf(a) + if (lower) 0f else 8f).withKnee(a, if (p.kneeOf(a) > 45f) p.kneeOf(a) - 30f else p.kneeOf(a) + 30f)
            PosePart.HAND -> FreeArm(80f, 35f, 60f).let { if (a < 0f) p.copy(leftArm = it) else p.copy(rightArm = it) }
            PosePart.ELBOW -> error("above")
            PosePart.BACK -> p.copy(archDeg = p.archDeg - 15f, leanDeg = 10f)
        }
        return s.copy(freeLegPose = next)
    }

    @Test
    fun aDotFollowsTheFingerInEveryPositionFromEverySide() {
        val report = StringBuilder()
        var ok = true
        val states = positions.map { it.name to starts.getValue(it) } + ("on back" to onBack) + ("raised" to raised) + ("raised, sitting up" to raised.copy(sitUp = 1f))
        for ((name, s) in states) for (yaw in listOf(0f, 40f, 90f, 180f)) for (h in PoseHandles.available(s, alpha = true)) {
            val cam = camera(s, yaw)
            val goal = at(h, elsewhere(h, s), cam)
            val got = drag(h, s, cam, goal)
            val left = apart(at(h, got, cam), goal)
            val way = apart(at(h, s, cam), goal)
            // 0.02 of the screen's height is less than a dot's own radius.
            if (left > maxOf(0.02f, 0.06f * way)) { ok = false; report.append("$name yaw $yaw $h: %.3f left of %.3f\n".format(left, way)) }
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun onlyTheLimbHeldMoves() {
        for (pos in positions) for (part in listOf(PosePart.KNEE, PosePart.FOOT, PosePart.HAND)) for (a in sides) {
            val h = PoseHandle(part, a)
            val s = starts.getValue(pos)
            val p = s.freeLegPose
            val cam = camera(s, 40f)
            val q = drag(h, s, cam, at(h, elsewhere(h, s), cam)).freeLegPose
            assertEquals("$pos $h other hip", p.hipOf(-a), q.hipOf(-a), 0f)
            assertEquals("$pos $h other outward", p.outwardOf(-a), q.outwardOf(-a), 1e-3f)
            assertEquals("$pos $h other knee", p.kneeOf(-a), q.kneeOf(-a), 1e-3f)
            assertEquals("$pos $h other arm", p.arm(-a), q.arm(-a))
            if (part == PosePart.HAND) assertEquals(p.withoutArms, q.withoutArms) else assertEquals(p.arm(a), q.arm(a))
            assertEquals(p.archDeg, q.archDeg, 0f)
        }
        val cam = camera(onBack, 0f)
        val h = PoseHandle(PosePart.FOOT, 1f)
        val s = drag(h, onBack, cam, at(h, elsewhere(h, onBack), cam))
        assertEquals(onBack.leftLegSpread, s.leftLegSpread, 0f)
        assertEquals(onBack.leftLegExtend, s.leftLegExtend, 0f)
        assertEquals(null, s.leftBackArm); assertEquals(null, s.rightBackArm)
        for (part in listOf(PosePart.HAND, PosePart.ELBOW)) for (a in sides) {
            val arm = PoseHandle(part, a)
            val t = drag(arm, onBack, cam, at(arm, elsewhere(arm, onBack), cam))
            assertEquals(1f, t.backArm(a)!!.share, 0f)
            assertEquals("$arm and nothing else", onBack, t.withBackArm(a, null))
        }
    }

    /** With the alpha a foot or knee pulled up off the bed comes up, on its own; without it her feet stay on the bed. */
    @Test
    fun aFootOrKneeIsPulledUpOffTheBedWithTheAlpha() {
        val report = StringBuilder()
        var ok = true
        for (s in listOf(onBack, onBack.copy(leftLegExtend = 1f, rightLegExtend = 1f), onBack.copy(sitUp = 1f, leftLegExtend = 0.5f, rightLegExtend = 0.5f))) for (yaw in listOf(90f, -50f, 60f))
            for (part in listOf(PosePart.FOOT, PosePart.KNEE)) for (a in sides) {
                val h = PoseHandle(part, a)
                val cam = camera(s, yaw)
                val up = if (a < 0f) s.copy(leftLegRaise = 60f) else s.copy(rightLegRaise = 60f)
                val goal = at(h, up, cam)
                val got = drag(h, s, cam, goal)
                val raise = if (a < 0f) got.leftLegRaise else got.rightLegRaise
                val left = apart(at(h, got, cam), goal)
                val height = PoseHandles.point(h, got)[2] - PoseHandles.point(h, s)[2]
                val wanted = PoseHandles.point(h, up)[2] - PoseHandles.point(h, s)[2]
                report.append("$h yaw $yaw extend ${s.leftLegExtend}: raised %.0f, %.3f from the finger, up %.2f of %.2f\n".format(raise, left, height, wanted))
                if (raise < 20f || left > 0.03f || height < 0.5f * wanted) ok = false
                assertEquals("the other leg", 0f, if (a < 0f) got.rightLegRaise else got.leftLegRaise, 0f)
                val without = drag(h, s, cam, goal, alpha = false)
                assertEquals(0f, without.leftLegRaise, 0f); assertEquals(0f, without.rightLegRaise, 0f)
            }
        assertTrue(report.toString(), ok)
    }

    /** Straightened, bent or moved aside along the bed from in front, a leg that lies there stays down. */
    @Test
    fun aLegDraggedAlongTheBedStaysOnIt() {
        val cam = camera(onBack, 0f)
        for (a in sides) {
            val foot = PoseHandle(PosePart.FOOT, a)
            val to = if (a < 0f) onBack.copy(leftLegExtend = 0.8f, leftLegSpread = 0.3f) else onBack.copy(rightLegExtend = 0.8f, rightLegSpread = 0.3f)
            val got = drag(foot, onBack, cam, at(foot, to, cam))
            assertTrue("raised ${got.leftLegRaise} ${got.rightLegRaise}", maxOf(got.leftLegRaise, got.rightLegRaise) < 6f)
        }
    }

    @Test
    fun draggedFarAwayEveryJointStaysInRangeAndTheDotComesBackToTheFinger() {
        val report = StringBuilder()
        var ok = true
        val states = positions.map { it.name to starts.getValue(it) } + ("on back" to onBack) + ("raised" to raised) + ("raised, sitting up" to raised.copy(sitUp = 1f))
        for ((name, s) in states) for (yaw in listOf(0f, 60f)) for (h in PoseHandles.available(s, alpha = true)) {
            val cam = camera(s, yaw)
            // A free arm does not reach her planted hand exactly: its nearest place is where it can come back to.
            val home = at(h, if (h.part == PosePart.HAND && !s.allFoursMode) s.withBackArm(h.side, BackArm(PoseHandles.armAsDrawn(h.side, s)))
                else if (h.part == PosePart.HAND && s.freeLegPose.arm(h.side) == null)
                s.copy(freeLegPose = PoseHandles.armFromTable(h.side, s).let { if (h.side < 0f) s.freeLegPose.copy(leftArm = it) else s.freeLegPose.copy(rightArm = it) })
                else s, cam)
            for (far in listOf(Offset(3f, 0.5f), Offset(-3f, 0.5f), Offset(0.5f, 3f), Offset(0.5f, -3f))) {
                val out = drag(h, s, cam, far)
                val p = out.freeLegPose
                for (a in sides) {
                    assertTrue("$name $h hip ${p.hipOf(a)}", p.hipOf(a) in p.position.hipMin..p.position.hipMax)
                    assertTrue("$name $h outward ${p.outwardOf(a)}", p.outwardOf(a) in FreeLegPose.OUTWARD_MIN..FreeLegPose.OUTWARD_MAX)
                    assertTrue("$name $h knee ${p.kneeOf(a)}", p.kneeOf(a) in 0f..FreeLegPose.KNEE_MAX)
                }
                for (arm in sides.mapNotNull { if (s.allFoursMode) p.arm(it) else out.backArm(it)?.arm }) assertTrue("$name $h $arm",
                    arm.raiseDeg in FreeArm.RAISE_MIN..FreeArm.RAISE_MAX && arm.outDeg in 0f..FreeArm.OUT_MAX &&
                        arm.elbowDeg in 0f..FreeArm.elbowMax(!s.allFoursMode) && arm.turnDeg in FreeArm.TURN_MIN..FreeArm.turnMax(!s.allFoursMode))
                out.lyingBack?.let { b ->
                    assertTrue("$name $h $b", b.archDeg in FreeLegPose.ARCH_MIN..FreeLegPose.ARCH_MAX && b.leanDeg in -FreeLegPose.LEAN_MAX..FreeLegPose.LEAN_MAX &&
                        b.twistDeg in -FreeLegPose.TWIST_MAX..FreeLegPose.TWIST_MAX)
                }
                assertTrue(out.leftLegExtend in 0f..1f && out.rightLegExtend in 0f..1f && out.frogLegs in 0f..1f)
                assertTrue(out.leftLegRaise in 0f..90f && out.rightLegRaise in 0f..90f)
                assertTrue(out.leftLegSpread in OnBackLegs.APART_MIN..1f && out.rightLegSpread in OnBackLegs.APART_MIN..1f)
                val back = drag(h, out, cam, home, n = 16)
                val left = apart(at(h, back, cam), home)
                if (!(left < 0.03f)) { ok = false; report.append("$name yaw $yaw $h from $far: %.3f from the finger\n".format(left)) }
            }
        }
        assertTrue(report.toString(), ok)
    }

    /** Lying on her side, a degree of turn carries her lower leg 8 cm along the floor: it still goes over in steps. */
    @Test
    fun aLimbNeverLeapsBetweenTwoFrames() {
        val report = StringBuilder()
        var ok = true
        val states = positions.map { it.name to starts.getValue(it) } + ("on back" to onBack) + ("raised" to raised) + ("raised, sitting up" to raised.copy(sitUp = 1f))
        for ((name, s0) in states) for (h in PoseHandles.available(s0, alpha = true)) for (to in listOf(Offset(1.2f, 0.5f), Offset(0.4f, -0.3f))) {
            val cam = camera(s0, 60f)
            val grab = PoseGrab(h, s0, alpha = true)
            var s = grab.approach(s0, 0f)
            var p = PoseHandles.point(h, s)
            val hand = PoseHandle(PosePart.HAND, h.side)
            var palm = if (h.part == PosePart.ELBOW) PoseHandles.point(hand, s) else p
            val deg = 7f
            grab.aim(s, cam, aspect, to)
            for (frame in 1..40) {
                s = grab.approach(s, deg)
                val q = PoseHandles.point(h, s)
                val d = sqrt((q[0] - p[0]) * (q[0] - p[0]) + (q[1] - p[1]) * (q[1] - p[1]) + (q[2] - p[2]) * (q[2] - p[2]))
                if (d > 1.3f) { ok = false; report.append("$name $h to $to frame $frame: %.2f\n".format(d)) }
                p = q
                if (h.part == PosePart.ELBOW) {
                    val w = PoseHandles.point(hand, s)
                    val m = sqrt((w[0] - palm[0]) * (w[0] - palm[0]) + (w[1] - palm[1]) * (w[1] - palm[1]) + (w[2] - palm[2]) * (w[2] - palm[2]))
                    if (m > 1.5f) { ok = false; report.append("$name $h to $to frame $frame, her hand: %.2f\n".format(m)) }
                    palm = w
                }
            }
        }
        assertTrue(report.toString(), ok)
    }

    private fun gap(a: FloatArray, b: FloatArray) = sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]))

    /** Taking hold of an arm in a ready-made pose, or dragged before: it goes over without the hand or elbow jumping away. */
    @Test
    fun anArmOnHerBackIsTakenOverWhereItIs() {
        val report = StringBuilder()
        var ok = true
        for ((n, s0) in (armStates + armStates.map { it.copy(lyingBack = LyingBack(-20f, 10f, 0f)) } + armStates.map { it.copy(lyingBack = LyingBack(15f, 0f, -12f)) }).withIndex()) for (part in listOf(PosePart.HAND, PosePart.ELBOW)) for (a in sides) {
            val h = PoseHandle(part, a)
            val cam = camera(s0, 40f)
            val was = PoseHandles.point(h, s0)
            val grab = PoseGrab(h, s0)
            var s = grab.approach(s0, 0f)
            assertTrue("no hop: ${gap(was, PoseHandles.point(h, s))}", gap(was, PoseHandles.point(h, s)) < 1e-3f)
            grab.aim(s, cam, aspect, grab.dot(cam, aspect)!!)
            var frames = 0
            var most = 0f
            while (!grab.arrived && frames < 60) { s = grab.approach(s, 7f); frames++; most = maxOf(most, gap(was, PoseHandles.point(h, s))) }
            assertEquals(1f, s.backArm(a)!!.share, 0f)
            report.append("$n $h: $frames frames, at most %.2f away\n".format(most))
            // 1 is 10 cm. Her hand over her mouth touches her face; a dragged one stops just short of it.
            if (frames > 25 || most > 0.75f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    /** Her elbow aimed by its dot: the hand stays where it was, if the arm still reaches. */
    @Test
    fun draggingAnElbowLeavesHerHandInPlace() {
        val report = StringBuilder()
        var ok = true
        val standing = starts.getValue(FreePosition.STANDING)
        val states = listOf("on back" to onBack.copy(leftBackArm = BackArm(FreeArm(60f, 25f, 70f, 10f)), rightBackArm = BackArm(FreeArm(60f, 25f, 70f, 10f))),
            "standing" to standing.copy(freeLegPose = standing.freeLegPose.copy(leftArm = FreeArm(50f, 30f, 70f, 10f), rightArm = FreeArm(50f, 30f, 70f, 10f))))
        for ((name, s) in states) for (a in sides) for (swing in listOf(-25f, 25f)) {
            val elbow = PoseHandle(PosePart.ELBOW, a)
            val hand = PoseHandle(PosePart.HAND, a)
            val was = PoseHandles.point(hand, s)
            // The elbow's own circle about the line from shoulder to hand: turned out, and raised as far as keeps the hand's distance.
            val out = PoseHandles.dials(elbow, s)[1]
            val raise = PoseHandles.dials(elbow, s)[0]
            val turned = out.set(s, (out.get(s) + swing).coerceIn(0f, 85f))
            val goal = (0..40).map { raise.set(turned, raise.get(s) - 40f + 2f * it) }.minByOrNull { gap(was, PoseHandles.point(hand, it)) }!!
            val cam = camera(s, 30f)
            val got = drag(elbow, s, cam, at(elbow, goal, cam))
            val moved = gap(PoseHandles.point(elbow, s), PoseHandles.point(elbow, got))
            val left = gap(was, PoseHandles.point(hand, got))
            report.append("$name $a $swing: elbow %.2f, hand %.2f\n".format(moved, left))
            if (moved < 0.35f || left > 0.35f * moved + 0.1f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun theDotsShownInEachPosition() {
        fun count(s: VulvaDeformationState, alpha: Boolean, part: PosePart) = PoseHandles.available(s, alpha).count { it.part == part }
        for (alpha in listOf(false, true)) {
            assertEquals(2, count(onBack, alpha, PosePart.HAND)); assertEquals(2, count(onBack, alpha, PosePart.ELBOW))
            assertEquals(if (alpha) 1 else 0, count(onBack, alpha, PosePart.BACK))
        }
        val allFours = starts.getValue(FreePosition.ALL_FOURS)
        assertEquals("a hand she leans on: no elbow to aim", 0, count(allFours, true, PosePart.ELBOW))
        assertEquals(1, count(allFours.copy(freeLegPose = allFours.freeLegPose.copy(leftArm = FreeArm())), true, PosePart.ELBOW))
        assertEquals(0, count(allFours, false, PosePart.HAND))
        assertEquals(2, count(starts.getValue(FreePosition.STANDING), true, PosePart.ELBOW))
    }

    @Test
    fun aFingerTakesTheNearestDotAndOfTwoTogetherTheOneInFront() {
        val front = PoseHandle(PosePart.KNEE, 1f) to ProjectedScreenPoint(0.50f, 0.50f, depth = 8f)
        val behind = PoseHandle(PosePart.KNEE, -1f) to ProjectedScreenPoint(0.52f, 0.50f, depth = 11f)
        val foot = PoseHandle(PosePart.FOOT, 1f) to ProjectedScreenPoint(0.60f, 0.60f, depth = 9f)
        val dots = listOf(behind, front, foot)
        fun hit(x: Float, y: Float) = PoseHandles.hit(dots, x, y, 1000f, 1000f, reachPx = 90f)
        assertEquals("on top of each other, the one in front", front.first, hit(520f, 500f))
        assertEquals(foot.first, hit(600f, 610f))
        val apart = listOf(behind.first to behind.second.copy(x = 0.44f), front)
        assertEquals("beside each other, the one under the finger", behind.first, PoseHandles.hit(apart, 440f, 500f, 1000f, 1000f, 90f))
        assertEquals(null, hit(100f, 100f))
    }

    @Test
    fun theOtherSideTakesTheSameLimb() {
        val p = FreeLegPose().withHip(1f, 30f).withOutward(1f, 25f).withKnee(1f, 40f)
        val m = PoseHandles.mirrored(PoseHandle(PosePart.KNEE, 1f), free(p)).freeLegPose
        for (a in sides) {
            assertEquals(30f, m.hipOf(a), 1e-3f); assertEquals(25f, m.outwardOf(a), 1e-3f); assertEquals(40f, m.kneeOf(a), 1e-3f)
        }
        val arms = PoseHandles.mirrored(PoseHandle(PosePart.HAND, -1f), free(p.copy(leftArm = FreeArm(50f, 30f, 20f, 10f, 40f)))).freeLegPose
        assertEquals(FreeArm(50f, 30f, 20f, 10f, -40f), arms.arm(1f))
        assertEquals("her legs stay", p.hipOf(-1f), arms.hipOf(-1f), 0f)
        val back = PoseHandles.mirrored(PoseHandle(PosePart.ELBOW, 1f), onBack.copy(rightBackArm = BackArm(FreeArm(50f, 30f, 20f, 10f, 40f))))
        assertEquals(BackArm(FreeArm(50f, 30f, 20f, 10f, -40f)), back.leftBackArm)
        assertEquals("her legs stay", onBack, back.copy(leftBackArm = null, rightBackArm = null))
        assertEquals(35f, PoseHandles.mirrored(PoseHandle(PosePart.FOOT, -1f), onBack.copy(leftLegRaise = 35f)).rightLegRaise, 0f)
        val b = PoseHandles.mirrored(PoseHandle(PosePart.FOOT, -1f), onBack.copy(leftLegSpread = 0.5f, leftLegExtend = 0.7f))
        assertEquals(0.5f, b.rightLegSpread, 0f)
        assertEquals(0.7f, b.rightLegExtend, 0f)
    }
}
