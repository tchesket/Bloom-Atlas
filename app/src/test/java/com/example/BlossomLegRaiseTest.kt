package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomCameraProjector
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomTouchHitResolver
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.LyingBack
import com.example.ui.components.LyingBend
import com.example.ui.components.PelvisJoint
import com.example.ui.components.SitUpBend
import com.example.ui.components.TouchTargetZone
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaCamera3D
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A leg raised off the bed as she lies on her back ([VulvaDeformationState.leftLegRaise]): the whole leg, however it lies,
 * turned up about its hip.
 */
class BlossomLegRaiseTest {
    private val sides = listOf(-1f, 1f)

    /** Her legs as the sliders can have them on the bed. */
    private val lying = listOf(APP_DEFAULTS, APP_DEFAULTS.copy(leftLegExtend = 1f, rightLegExtend = 1f),
        APP_DEFAULTS.copy(leftLegExtend = 0.5f, rightLegExtend = 0.5f, leftLegSpread = 0.7f, rightLegSpread = 0.7f),
        APP_DEFAULTS.copy(frogLegs = 1f), APP_DEFAULTS.copy(leftLegSpread = -0.4f, rightLegSpread = -0.4f))

    private fun VulvaDeformationState.raised(left: Float, right: Float = left) = copy(leftLegRaise = left, rightLegRaise = right)
    private fun leg(s: VulvaDeformationState, side: Float) = BlossomLegIkRig.legsOf(s).let { if (side < 0f) it.left else it.right }
    private fun apart(a: BlossomArmIkRig.Vec3, b: BlossomArmIkRig.Vec3) = (a - b).len()

    /** How far (degrees) from flat toward her feet the way from the hip to [p] is turned up toward her chest. */
    private fun up(hip: BlossomArmIkRig.Vec3, p: BlossomArmIkRig.Vec3) = Math.toDegrees(atan2(p.z - hip.z, hip.y - p.y).toDouble()).toFloat()

    @Test
    fun sheLiesWithHerFeetOnTheBedUnlessRaised() {
        assertEquals(0f, VulvaDeformationState().leftLegRaise, 0f)
        assertEquals(0f, VulvaDeformationState().rightLegRaise, 0f)
    }

    @Test
    fun aStraightLegGoesUpUntilItPointsAtTheCeiling() {
        val flat = APP_DEFAULTS.copy(leftLegExtend = 1f, rightLegExtend = 1f)
        for (side in sides) {
            var was = up(leg(flat, side).hip, leg(flat, side).ankle)
            assertTrue("flat on the bed: $was", abs(was) < 12f)
            for (deg in listOf(15f, 30f, 45f, 60f, 75f, 90f)) {
                val l = leg(flat.raised(deg), side)
                val now = up(l.hip, l.ankle)
                assertEquals("raised by $deg", was + 15f, now, 0.1f)
                was = now
            }
            assertTrue("straight up: $was", was in 78f..100f)
        }
    }

    @Test
    fun aBentLegBringsItsKneeTowardHerChest() {
        for (side in sides) {
            val l = leg(APP_DEFAULTS.raised(90f), side)
            assertTrue("past straight up: ${l.knee}", up(l.hip, l.knee) in 110f..130f)
            assertTrue("the foot off the bed, over her: ${l.ankle}", l.ankle.z > 3f)
        }
    }

    @Test
    fun theLegTurnsAsOnePieceAboutItsHip() {
        for (s in lying) for (deg in listOf(0.5f, 20f, 55f, 90f)) for (side in sides) {
            val a = leg(s, side)
            val b = leg(s.raised(deg), side)
            assertEquals("the hip stays", 0f, apart(a.hip, b.hip), 0f)
            assertEquals("thigh", a.femurLength, b.femurLength, 1e-4f)
            assertEquals("shin", a.shinLength, b.shinLength, 1e-4f)
            assertEquals("as bent as before", apart(a.hip, a.ankle), apart(b.hip, b.ankle), 1e-3f)
            for ((p, q) in listOf(a.knee to b.knee, a.ankle to b.ankle)) assertEquals("as far to the side as before", p.x, q.x, 1e-4f)
            assertEquals(deg, up(b.hip, b.knee) - up(a.hip, a.knee), 0.05f)
            // The foot keeps its place on the shin.
            assertEquals(a.poseShin.axisY.dot(a.poseFoot.axisY), b.poseShin.axisY.dot(b.poseFoot.axisY), 1e-3f)
            assertEquals(a.poseShin.axisZ.dot(a.poseFoot.axisZ), b.poseShin.axisZ.dot(b.poseFoot.axisZ), 1e-3f)
        }
    }

    @Test
    fun oneLegRaisesAlone() {
        for (s in lying) for (side in sides) {
            val before = leg(s, -side)
            val after = leg(if (side < 0f) s.raised(70f, 0f) else s.raised(0f, 70f), -side)
            assertEquals(0f, apart(before.knee, after.knee), 0f)
            assertEquals(0f, apart(before.ankle, after.ankle), 0f)
        }
    }

    @Test
    fun onAllFoursNothingIsRaised() {
        val s = APP_DEFAULTS.copy(allFoursMode = true)
        for (side in sides) assertEquals(0f, apart(leg(s, side).ankle, leg(s.raised(80f), side).ankle), 0f)
    }

    private class Drawn(s: VulvaDeformationState) {
        val scene = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }
        fun mesh(m: DynamicGlMesh) = FloatArray(m.vertexCount * 6) { i ->
            val v = i / 6 * DynamicGlMesh.FLOATS_PER_VERTEX
            m.vertexBuffer.get(v + i % 6)
        }
    }

    /** Below the knee her skin, toes and nails go up with the bones, no longer kept to the bed. */
    @Test
    fun herFootGoesUpWithTheLeg() {
        for (s in listOf(APP_DEFAULTS, APP_DEFAULTS.copy(leftLegExtend = 1f, rightLegExtend = 1f))) {
            val deg = 60f
            val down = Drawn(s)
            val up = Drawn(s.raised(deg, 0f))
            val hip = leg(s, -1f).hip
            val c = cos(Math.toRadians(deg.toDouble())).toFloat()
            val n = sin(Math.toRadians(deg.toDouble())).toFloat()
            val shin = leg(s, -1f)
            for ((name, get) in listOf<Pair<String, (VulvaAnatomySceneMesh) -> DynamicGlMesh>>("skin" to { it.blossomBodyMesh }, "toes" to { it.blossomToesMesh },
                "nails" to { it.blossomNailsMesh })) {
                val a = down.mesh(get(down.scene))
                val b = up.mesh(get(up.scene))
                var moved = 0
                for (i in a.indices step 6) {
                    // Her left lower leg: beyond the knee along the shin; her nails there are her toenails.
                    val along = (a[i] - shin.knee.x) * shin.poseShin.axisY.x + (a[i + 1] - shin.knee.y) * shin.poseShin.axisY.y + (a[i + 2] - shin.knee.z) * shin.poseShin.axisY.z
                    if (a[i] > 0f || along < 1.2f || a[i + 1] > -2.6f) {
                        if (a[i] > 0.3f) for (k in 0..2) assertEquals("$name: the other side stays", a[i + k], b[i + k], 5e-3f)
                        continue
                    }
                    // Skin pressed flat by the bed may come away from it.
                    if (a[i + 2] < BlossomBodyBuilder.MATTRESS_TOP_Z + 0.03f) continue
                    val y = a[i + 1] - hip.y
                    val z = a[i + 2] - hip.z
                    assertEquals("$name x", a[i], b[i], 2e-3f)
                    assertEquals("$name y", hip.y + y * c + z * n, b[i + 1], 2e-3f)
                    assertEquals("$name z", hip.z - y * n + z * c, b[i + 2], 2e-3f)
                    moved++
                }
                assertTrue("$name: $moved", moved > 20)
            }
        }
    }

    /** Her skin, toes and nails where they are drawn: her pelvis's joint, her lower back, then sitting up. */
    private class OnScreen(val scene: VulvaAnatomySceneMesh, s: VulvaDeformationState) {
        private val bind = scene.blossomBodyBindHoleData
        private val lying = LyingBend.of(s)
        private val sit = SitUpBend.angle(s)
        val rest = FloatArray(3 * scene.blossomBodyMesh.vertexCount) { i ->
            val v = i / 3
            when (i % 3) { 0 -> scene.freeSupport.restX(v); 1 -> scene.freeSupport.restY(v); else -> scene.freeSupport.restZ(v) }
        }
        /** Point and normal by vertex. */
        val skin = draw(scene.blossomBodyMesh) { v, p, n ->
            val r = floatArrayOf(rest[3 * v], rest[3 * v + 1], rest[3 * v + 2])
            PelvisJoint.onBack(p[0], p[1], p[2], r[0], r[1], r[2]).copyInto(p)
            bent(p, n, LyingBend.MODE_BODY, r[0], r[1])
        }
        val toes = draw(scene.blossomToesMesh) { _, p, n -> bent(p, n, LyingBend.MODE_DRAWN, 0f, 0f) }
        val nails = draw(scene.blossomNailsMesh) { _, p, n -> bent(p, n, LyingBend.MODE_CHEST, 0f, 0f) }

        private fun bent(p: FloatArray, n: FloatArray, mode: Int, restX: Float, restY: Float) {
            if (lying != null) {
                val q = FloatArray(3)
                lying.drawNormal(p[0], p[1], p[2], mode, restX, restY, n[0], n[1], n[2], q)
                lying.draw(p[0], p[1], p[2], mode, restX, restY, p)
                q.copyInto(n)
            }
            val a = SitUpBend.turnAt(p[1], sit)
            SitUpBend.bend(p[0], p[1], p[2], sit, p)
            val ny = n[1]; val nz = n[2]
            n[1] = cos(a) * ny - sin(a) * nz; n[2] = sin(a) * ny + cos(a) * nz
        }

        private fun draw(m: DynamicGlMesh, f: (Int, FloatArray, FloatArray) -> Unit): FloatArray {
            val out = FloatArray(6 * m.vertexCount)
            val p = FloatArray(3); val n = FloatArray(3)
            for (v in 0 until m.vertexCount) {
                for (k in 0..2) { p[k] = m.vertexBuffer.get(v * DynamicGlMesh.FLOATS_PER_VERTEX + k); n[k] = m.vertexBuffer.get(v * DynamicGlMesh.FLOATS_PER_VERTEX + 3 + k) }
                f(v, p, n)
                p.copyInto(out, 6 * v); n.copyInto(out, 6 * v + 3)
            }
            return out
        }
    }

    private val alpha = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true))
    private val bodies = listOf(1f to null, 0.5f to null, 0f to LyingBack(-30f, 0f, 0f), 0f to LyingBack(15f, 10f, -10f), 1f to LyingBack(-20f, 10f, 10f))

    private fun VulvaDeformationState.body(sit: Float, back: LyingBack?) = copy(sitUp = sit, lyingBack = back)

    /** All of her below her waist but her arms, and her toes and toenails, drawn the same in [a] and [b]. */
    private fun assertLegsAlike(what: String, a: OnScreen, b: OnScreen) {
        var worst = 0f; var at = 0; var turned = 1f
        for (v in 0 until a.skin.size / 6) {
            val x = a.rest[3 * v]; val y = a.rest[3 * v + 1]
            if (y > 0.80f || PelvisJoint.isArm(x, y) || abs(x) > 2.05f) continue
            val d = (0..2).maxOf { abs(a.skin[6 * v + it] - b.skin[6 * v + it]) }
            if (d > worst) { worst = d; at = v }
            turned = minOf(turned, (3..5).sumOf { (a.skin[6 * v + it] * b.skin[6 * v + it]).toDouble() }.toFloat())
        }
        assertTrue("$what: skin resting at (${a.rest[3 * at]}, ${a.rest[3 * at + 1]}, ${a.rest[3 * at + 2]}) off by $worst", worst < 0.004f)
        assertTrue("$what: skin turned $turned", turned > 0.995f)
        val nails = a.nails.size / 6
        for ((name, p, q) in listOf(Triple("toes", a.toes, b.toes), Triple("toenails", a.nails.copyOfRange(nails / 2 * 6, a.nails.size), b.nails.copyOfRange(nails / 2 * 6, b.nails.size))))
            for (i in p.indices) assertEquals("$what: $name", p[i], q[i], if (i % 6 < 3) 0.002f else 0.09f)
    }

    /** Sitting up or bending her back bends her where she is drawn high: a raised leg is not her chest and stays as it is. */
    @Test
    fun sittingUpOrBendingHerBackLeavesARaisedLegAlone() {
        for (s in listOf(alpha.raised(90f), alpha.raised(90f, 0f), alpha.copy(leftLegExtend = 0.5f, rightLegExtend = 1f).raised(80f, 60f),
            alpha.copy(leftLegSpread = 0.9f, rightLegSpread = 0.2f).raised(90f, 45f), alpha.copy(frogLegs = 1f).raised(75f))) {
            val flat = OnScreen(VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }, s)
            val scene = VulvaAnatomySceneMesh()
            for ((sit, back) in bodies) {
                val t = s.body(sit, back)
                scene.update(t, includeLithotomyBody = true)
                assertLegsAlike("raised ${s.leftLegRaise} ${s.rightLegRaise}, sitting up $sit, back $back", flat, OnScreen(scene, t))
            }
        }
    }

    /** Whichever changed first, she ends the same as built that way: raising, sitting up, lying down and lowering. */
    @Test
    fun raisingAndSittingUpInAnyOrderEndTheSame() {
        val scene = VulvaAnatomySceneMesh()
        for (t in listOf(alpha, alpha.body(1f, null), alpha.raised(90f).body(1f, null), alpha.raised(90f).body(0.4f, null), alpha.raised(90f).body(0.4f, LyingBack(-20f, 0f, 0f)),
            alpha.raised(90f), alpha.raised(90f).body(1f, null), alpha.raised(20f, 90f).body(1f, null), alpha.body(1f, null), alpha.body(1f, LyingBack(-20f, 0f, 0f)), alpha)) {
            scene.update(t, includeLithotomyBody = true)
            val fresh = VulvaAnatomySceneMesh().also { it.update(t, includeLithotomyBody = true) }
            assertLegsAlike("raised ${t.leftLegRaise} ${t.rightLegRaise}, sitting up ${t.sitUp}, back ${t.lyingBack}", OnScreen(fresh, t), OnScreen(scene, t))
        }
    }

    /** A finger on a raised knee, shin or foot is on that leg, even where it is in front of something else on her. */
    @Test
    fun aFingerOnARaisedLegIsOnThatLeg() {
        val aspect = 0.86f
        fun zone(p: BlossomArmIkRig.Vec3, s: VulvaDeformationState, cam: VulvaCamera3D): TouchTargetZone {
            // Her legs are drawn where they are solved, whatever her back does.
            val at = BlossomCameraProjector(cam, aspect).projectUnclamped(p.x, p.y, p.z)!!
            return BlossomTouchHitResolver.resolveTouchZone(at.toOffset(), cam, aspect, s, showFullBody = true).zone
        }
        val missed = ArrayList<String>()
        for (base in listOf(alpha.raised(90f), alpha.copy(leftLegExtend = 0.5f, rightLegExtend = 0.5f).raised(90f), alpha.copy(leftLegExtend = 1f, rightLegExtend = 1f).raised(60f),
            alpha.copy(leftLegExtend = 1f, rightLegExtend = 1f).raised(90f))) for ((sit, back) in listOf(0f to null) + bodies) for (yaw in listOf(0f, 40f, -40f, 80f)) {
            val s = base.body(sit, back)
            val cam = VulvaCamera3D(yawDeg = yaw, pitchDeg = 13f, zoom = 0.16f, targetY = 1.05f, targetZ = -0.62f)
            for (side in sides) {
                // Of two legs one behind the other the nearer takes the finger.
                if (side * yaw < 0f) continue
                val l = leg(s, side)
                for ((name, p) in listOf("knee" to l.knee, "shin" to (l.knee + l.ankle) * 0.5f, "foot" to l.ankle))
                    if (zone(p, s, cam) != (if (side < 0f) TouchTargetZone.LEFT_LEG else TouchTargetZone.RIGHT_LEG))
                        missed.add("$name $side yaw $yaw raised ${s.leftLegRaise} extend ${s.leftLegExtend} sit $sit $back: ${zone(p, s, cam)}")
            }
        }
        assertTrue("${missed.size}\n" + missed.take(20).joinToString("\n"), missed.isEmpty())
        // Lying straight they never were in front of anything: her breasts and head are found as before.
        val cam = VulvaCamera3D(yawDeg = 0f, pitchDeg = 13f, zoom = 0.16f, targetY = 1.05f, targetZ = -0.62f)
        assertEquals(TouchTargetZone.HEAD, zone(BlossomArmIkRig.Vec3(0f, 6.5f, -0.6f), alpha.raised(90f), cam))
    }
}
