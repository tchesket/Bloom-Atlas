package com.example

import com.example.ui.components.BackArm
import com.example.ui.components.BackBed
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Settings "Muscles that firm" ([com.example.ui.components.MuscleFirming]): 1 unit is about 10 cm. */
class FirmMusclesTest {
    private val stride = DynamicGlMesh.FLOATS_PER_VERTEX
    private val scene by lazy { VulvaAnatomySceneMesh().also { it.update(APP_DEFAULTS, includeLithotomyBody = true) } }
    private val free = APP_DEFAULTS.copy(allFoursMode = true, vulvaRealism = APP_DEFAULTS.vulvaRealism.copy(pelvisJoint = true, freePose = true))

    private fun bent(elbow: Float, raise: Float = 20f) = APP_DEFAULTS.copy(leftBackArm = BackArm(FreeArm(raiseDeg = raise, outDeg = 20f, elbowDeg = elbow)))
    private fun at(p: FreePosition, left: Float = p.hipDeg) =
        free.copy(freeLegPose = FreeLegPose(left, p.hipDeg, p.outwardDeg, p.kneeDeg, p.archDeg, position = p, leftArm = p.arm, rightArm = p.arm))

    private fun body(s: VulvaDeformationState, firm: Boolean): FloatArray {
        scene.update(s.copy(firmMuscles = firm), includeLithotomyBody = true)
        return scene.blossomBodyMesh.vertexData.copyOf(scene.blossomBodyMesh.vertexCount * stride)
    }

    /** Moved: how far (units) each body vertex goes out along its own skin when her muscles firm in [s]. */
    private class Firmed(val off: FloatArray, val on: FloatArray, val out: FloatArray)
    private fun firmed(s: VulvaDeformationState): Firmed {
        val off = body(s, false); val on = body(s, true)
        return Firmed(off, on, FloatArray(off.size / stride) { v -> val o = v * stride; (0..2).sumOf { ((on[o + it] - off[o + it]) * off[o + 3 + it]).toDouble() }.toFloat() })
    }
    private fun moved(f: Firmed, v: Int): Float { val o = v * stride; return sqrt((0..2).sumOf { val d = f.on[o + it] - f.off[o + it]; (d * d).toDouble() }).toFloat() }

    private val rest by lazy { body(APP_DEFAULTS, false) }
    private fun onSide(v: Int, side: Float) = rest[v * stride] * side > 0f
    /** Along her upper arm (0 shoulder .. 1 elbow) at rest and how far off its line; for arm skin only. */
    private fun upperArm(v: Int): Pair<Float, Float> = along(v, BlossomArmIkRig.Vec3(BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z),
        BlossomArmIkRig.Vec3(BlossomArmIkRig.ELBOW_AX, BlossomArmIkRig.ELBOW_Y, BlossomArmIkRig.ELBOW_Z))
    private fun shin(v: Int): Pair<Float, Float> = along(v, BlossomArmIkRig.Vec3(BlossomLegIkRig.KNEE_AX, BlossomLegIkRig.KNEE_Y, BlossomLegIkRig.KNEE_Z),
        BlossomArmIkRig.Vec3(BlossomLegIkRig.ANKLE_AX, BlossomLegIkRig.ANKLE_Y, BlossomLegIkRig.ANKLE_Z))
    private fun along(v: Int, a: BlossomArmIkRig.Vec3, b: BlossomArmIkRig.Vec3): Pair<Float, Float> {
        val p = BlossomArmIkRig.Vec3(abs(rest[v * stride]), rest[v * stride + 1], rest[v * stride + 2])
        val d = b - a; val u = (p - a).dot(d) / d.dot(d)
        return u to (p - a - d * u.coerceIn(0f, 1f)).len()
    }
    private val all by lazy { 0 until rest.size / stride }
    private val leftUpperArm by lazy { all.filter { onSide(it, -1f) && upperArm(it).let { (u, r) -> u in 0.05f..0.95f && r < 0.5f } } }
    private val leftCalf by lazy { all.filter { onSide(it, -1f) && shin(it).let { (u, r) -> u in 0.02f..0.98f && r < 0.7f } } }

    @Test
    fun itIsOffAtFirstAndAtRestNothingChanges() {
        assertFalse(VulvaDeformationState().firmMuscles)
        assertArrayEquals(body(APP_DEFAULTS, false), body(APP_DEFAULTS, true), 0f)
    }

    /** Bending her elbow, the biceps rises on the side her forearm folds to, by about 7 mm, wherever her arm is. */
    @Test
    fun theBicepsRisesInsideTheFoldAsHerElbowBends() {
        for (raise in listOf(0f, 60f, 130f)) {
            var before = 0f
            for (elbow in listOf(30f, 60f, 85f)) {
                val f = firmed(bent(elbow, raise)); val sol = BlossomArmIkRig.liveBackArm(-1f, bent(elbow, raise))
                val top = leftUpperArm.maxBy { f.out[it] }
                assertTrue("raise $raise elbow $elbow: ${f.out[top]} after $before", f.out[top] > before)
                before = f.out[top]
                if (elbow > 80f) {
                    assertTrue("raise $raise: ${f.out[top]}", f.out[top] in 0.03f..0.09f)
                    val u = sol.poseUpper.axisY; val fold = sol.poseForearm.axisY - u * u.dot(sol.poseForearm.axisY)
                    val p = BlossomArmIkRig.Vec3(f.off[top * stride], f.off[top * stride + 1], f.off[top * stride + 2]) - sol.shoulder
                    val side = p - u * u.dot(p)
                    assertTrue("raise $raise faces the fold", side.normalized().dot(fold.normalized()) > 0.8f)
                    assertTrue("mid arm", upperArm(top).first in 0.35f..0.65f)
                }
            }
        }
    }

    @Test
    fun raisingHerArmTheShoulderRoundsUp() {
        val low = firmed(bent(20f, 5f)); val high = firmed(bent(20f, 100f))
        val cap = leftUpperArm.filter { upperArm(it).first < 0.35f }
        assertTrue(cap.maxOf { low.out[it] } < 0.01f)
        assertTrue("${cap.maxOf { high.out[it] }}", cap.maxOf { high.out[it] } in 0.025f..0.06f)
    }

    /** On all fours, holding herself up, the back of the upper arm firms; a lifted arm's does not. */
    @Test
    fun theTricepsFirmsOnlyUnderHerWeight() {
        val fours = free.copy(supportLevel = 1f)
        val held = firmed(fours)
        val lifted = firmed(fours.copy(freeLegPose = FreeLegPose(leftArm = FreeArm(60f, 20f, 26f, 0f))))
        val mid = leftUpperArm.filter { upperArm(it).first in 0.3f..0.6f }
        assertTrue("${mid.maxOf { held.out[it] }}", mid.maxOf { held.out[it] } in 0.015f..0.06f)
        assertTrue("${mid.maxOf { lifted.out[it] }}", mid.maxOf { lifted.out[it] } < 0.5f * mid.maxOf { held.out[it] })
    }

    @Test
    fun herCalfFirmsWhenItCarriesHer() {
        fun top(p: FreePosition) = firmed(at(p)).let { f -> leftCalf.maxOf { f.out[it] } }
        assertTrue("standing ${top(FreePosition.STANDING)}", top(FreePosition.STANDING) in 0.03f..0.08f)
        assertTrue(top(FreePosition.SITTING) < 0.002f)
        assertTrue(top(FreePosition.LYING_FLAT) < 0.002f)
        assertTrue("kneeling, the foot only lies there", top(FreePosition.KNEELING_UP) in 0f..0.025f)
        val f = firmed(at(FreePosition.STANDING))
        assertTrue("upper half", shin(leftCalf.maxBy { f.out[it] }).first in 0.18f..0.40f)
    }

    @Test
    fun onlyUpperArmsShouldersAndCalvesChange() {
        for (s in listOf(bent(85f, 100f), at(FreePosition.STANDING), free, APP_DEFAULTS.copy(leftArmPose = BlossomArmPose.UPPER_CHEST_REST, leftArmProgress = 1f, leftLegExtend = 1f))) {
            val f = firmed(s)
            // Smoothing the armpit passes on up to about 0.1 mm of it.
            for (v in all) if (moved(f, v) > 2e-3f) {
                val ax = abs(rest[v * stride]); val arm = upperArm(v); val leg = shin(v)
                val inArm = ax > 1.10f && arm.first > -0.25f && arm.first < 1.1f && arm.second < 0.65f && rest[v * stride + 1] > 1.8f
                val inCalf = leg.first in 0f..0.95f && leg.second < 0.82f && rest[v * stride + 1] < -2f
                assertTrue("vertex $v at ${rest[v * stride]}, ${rest[v * stride + 1]}, ${rest[v * stride + 2]} moved ${moved(f, v)}", inArm || inCalf)
            }
            fun others(firm: Boolean): List<FloatArray> { scene.update(s.copy(firmMuscles = firm), true)
                return listOf(scene.blossomVulvaPatchMesh, scene.blossomToesMesh, scene.blossomHandsMesh, scene.blossomPalmsMesh, scene.blossomNailsMesh).map { it.vertexData.copyOf() } }
            others(false).zip(others(true)).forEach { (a, b) -> assertArrayEquals(a, b, 0f) }
        }
    }

    /** No new creases or inside-out skin, and the shading follows the new shape. */
    @Test
    fun herSkinStaysSmooth() {
        val m = scene.blossomBodyMesh; val tris = m.indexCount / 3
        fun corner(i: Int) = if (m.usesIntIndices) m.intIndexBuffer!!.get(i) else m.indexBuffer.get(i).toInt() and 0xffff
        for (s in listOf(bent(85f, 100f), bent(85f, 0f), APP_DEFAULTS.copy(leftArmPose = BlossomArmPose.HAND_OVER_MOUTH, leftArmProgress = 1f), free.copy(supportLevel = 1f), at(FreePosition.STANDING))) {
            val f = firmed(s)
            fun face(d: FloatArray, t: Int): FloatArray { val a = corner(3 * t) * stride; val b = corner(3 * t + 1) * stride; val c = corner(3 * t + 2) * stride
                val u = FloatArray(3) { d[b + it] - d[a + it] }; val w = FloatArray(3) { d[c + it] - d[a + it] }
                val n = floatArrayOf(u[1] * w[2] - u[2] * w[1], u[2] * w[0] - u[0] * w[2], u[0] * w[1] - u[1] * w[0]); val l = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]).coerceAtLeast(1e-12f)
                return floatArrayOf(n[0] / l, n[1] / l, n[2] / l, l) }
            fun shade(d: FloatArray, t: Int, n: FloatArray): Float { var s2 = 0f; for (k in 0..2) { val o = corner(3 * t + k) * stride; for (i in 0..2) s2 += d[o + 3 + i] * n[i] / 3f }; return s2 }
            var worstTurn = 1f; var worstCrushed = 1f; var off = 0.0; var on = 0.0; var count = 0
            for (t in 0 until tris) {
                if ((0..2).none { moved(f, corner(3 * t + it)) > 1e-4f }) continue
                val a = face(f.off, t); val b = face(f.on, t)
                val turn = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
                // Deep in a folded armpit a few faces are crushed to nothing with or without it.
                if (a[3] < 0.1f * face(rest, t)[3]) worstCrushed = minOf(worstCrushed, turn) else worstTurn = minOf(worstTurn, turn)
                off += 1 - abs(shade(f.off, t, a)); on += 1 - abs(shade(f.on, t, b)); count++
            }
            assertTrue("$count", count > 200)
            assertTrue("a face turned ${Math.toDegrees(kotlin.math.acos(worstTurn).toDouble())}", worstTurn > 0.85f)
            assertTrue("a crushed face turned over", worstCrushed > 0f)
            assertTrue("shading off by ${on / count}, was ${off / count}", on / count < off / count + 0.002)
        }
    }

    @Test
    fun itGrowsEvenlyAndComesOffAgain() {
        var last = body(bent(10f, 60f), true); var step = 0f; var plain = body(bent(10f, 60f), false)
        for (e in 11..95) {
            val on = body(bent(e.toFloat(), 60f), true); val off = body(bent(e.toFloat(), 60f), false)
            for (v in leftUpperArm) { val o = v * stride
                step = max(step, sqrt((0..2).sumOf { val d = (on[o + it] - off[o + it]) - (last[o + it] - plain[o + it]); (d * d).toDouble() }).toFloat()) }
            last = on; plain = off
        }
        assertTrue("$step", step < 0.006f)
        val before = body(bent(85f), false); body(bent(85f), true)
        assertArrayEquals(before, body(bent(85f), false), 0f)
    }

    @Test
    fun lyingDownHerArmsStayOffTheBed() {
        val bed = BackBed(0f)
        for (raise in listOf(-20f, 0f, 60f, 150f)) for (elbow in listOf(20f, 85f)) {
            val f = firmed(bent(elbow, raise))
            fun low(d: FloatArray) = leftUpperArm.minOf { bed.clear(BlossomArmIkRig.Vec3(d[it * stride], d[it * stride + 1], d[it * stride + 2])) }
            assertTrue("raise $raise elbow $elbow: ${low(f.on)} was ${low(f.off)}", low(f.on) >= minOf(low(f.off), 0f) - 0.01f)
        }
    }
}
