package com.example

import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.OnBackTilt
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import com.example.ui.components.DynamicGlMesh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Beta Lab "Pelvis joint" (in progress, [OnBackTilt.pelvisJoint]): one pelvis for every pose. On her back her pelvis is
 * placed as the all-fours placement places it, but each point's share of the move is read from where it lies at rest
 * (its bind position), so posing her legs moves no skin into or out of her pelvis.
 */
class BlossomPelvisJointTest {

    private val off = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private fun joint(s: VulvaDeformationState) = s.copy(vulvaRealism = s.vulvaRealism.copy(pelvisJoint = true))
    private fun placement(s: VulvaDeformationState) =
        s.copy(vulvaRealism = s.vulvaRealism.copy(onBackAllFoursPlacement = true))

    /** Her body as drawn with [s]'s legs: rest (bind) and posed positions, and where the joint and today's placement put it. */
    private class Drawn(val bind: FloatArray, val posed: FloatArray, val joint: FloatArray, val placed: FloatArray) {
        val count get() = bind.size / 3
        fun moved(i: Int, to: FloatArray) = dist(to, posed, i)
        fun dist(a: FloatArray, b: FloatArray, i: Int): Float {
            val dx = a[3*i] - b[3*i]; val dy = a[3*i+1] - b[3*i+1]; val dz = a[3*i+2] - b[3*i+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
    }

    private fun drawn(s: VulvaDeformationState): Drawn {
        val js = joint(s)
        val ps = placement(s)
        val scene = VulvaAnatomySceneMesh()
        scene.update(js, includeLithotomyBody = true)
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val bind = FloatArray(3*n); val posed = FloatArray(3*n); val j = FloatArray(3*n); val p = FloatArray(3*n)
        for (i in 0 until n) {
            val bx = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            val by = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val bz = hole[4*i+2]
            val x = body.vertexData[i*st]; val y = body.vertexData[i*st+1]; val z = body.vertexData[i*st+2]
            val a = OnBackTilt.surface(js, x, y, z, bx, by, bz)
            val b = OnBackTilt.surface(ps, x, y, z)
            for (k in 0..2) {
                bind[3*i+k] = floatArrayOf(bx, by, bz)[k]; posed[3*i+k] = floatArrayOf(x, y, z)[k]
                j[3*i+k] = a[k]; p[3*i+k] = b[k]
            }
        }
        return Drawn(bind, posed, j, p)
    }

    private fun midThigh(d: Drawn, i: Int): Boolean {
        val x = abs(d.bind[3*i]); val y = d.bind[3*i+1]
        return y < -1.6f && y > -2.4f && x > 0.5f && x < 1.5f
    }

    /** The most a leg pose's mid-thighs move with [to]. */
    private fun midThighMove(d: Drawn, to: FloatArray): Float {
        var m = 0f
        for (i in 0 until d.count) if (midThigh(d, i)) m = max(m, d.moved(i, to))
        return m
    }

    private val legPoses = listOf(
        "flat" to off.copy(leftLegExtend = 1f, rightLegExtend = 1f),
        "together" to off.copy(leftLegSpread = -0.4f, rightLegSpread = -0.4f),
        "apart" to off.copy(leftLegSpread = 0.6f, rightLegSpread = 0.6f),
        "frog" to off.copy(frogLegs = 1f),
        "sitting up" to off.copy(sitUp = 1f)
    )

    @Test
    fun itIsOffByDefaultOnlyActsOnHerBackAndWinsOverBothOtherSwitches() {
        assertFalse(VulvaRealism.DEFAULT.pelvisJoint)
        assertTrue(VulvaRealism.ALL.pelvisJoint)
        val on = joint(off)
        assertFalse(OnBackTilt.pelvisJoint(off))
        assertTrue(OnBackTilt.pelvisJoint(on))
        assertTrue(OnBackTilt.active(on))
        assertFalse("all fours keeps its own pelvis", OnBackTilt.pelvisJoint(on.copy(allFoursMode = true)))
        assertEquals(3, OnBackTilt.mode(on))
        val all = on.copy(vulvaRealism = on.vulvaRealism.copy(onBackExamAngle = true, onBackAllFoursPlacement = true))
        assertEquals(3, OnBackTilt.mode(all))
        assertFalse("the exam turn stands aside", OnBackTilt.examAngle(all))
    }

    @Test
    fun withHerLegsAtRestHerPelvisSitsWhereTheAllFoursPlacementPutsIt() {
        val d = drawn(off)
        var worst = 0f
        for (i in 0 until d.count) worst = max(worst, d.dist(d.joint, d.placed, i))
        assertTrue("legs at rest: the joint within 0.05 of the all-fours placement, was $worst", worst <= 0.05f)
    }

    @Test
    fun posingHerLegsDragsNoSkinIntoOrOutOfHerPelvis() {
        val atRest = drawn(off)
        val rest = midThighMove(atRest, atRest.joint)
        for ((name, s) in legPoses) {
            val d = drawn(s)
            val m = midThighMove(d, d.joint)
            assertTrue("$name: her mid-thighs move $m, at most as with her legs at rest ($rest)", m <= rest + 0.005f)
        }
        // Today's placement read the share where her legs had moved: legs together dragged her thighs in.
        val together = drawn(off.copy(leftLegSpread = -0.4f, rightLegSpread = -0.4f))
        assertTrue(midThighMove(together, together.placed) > 0.25f)
    }

    @Test
    fun herKneesArmsAndWaistStayPutInEveryLegPose() {
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val d = drawn(s)
            for (i in 0 until d.count) {
                val x = abs(d.bind[3*i]); val y = d.bind[3*i+1]
                val part = when {
                    y < -2.4f -> "knee or shin"
                    x > 1.75f && y > -1.5f -> "arm"
                    y > 1.2f && y < 2.6f -> "waist"
                    else -> continue
                }
                assertEquals("$name: her $part stays put", 0f, d.moved(i, d.joint), 1e-5f)
            }
        }
    }
}
