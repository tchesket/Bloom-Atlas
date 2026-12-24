package com.example

import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Beta Lab "Pelvis joint" on all fours ([PelvisJoint.allFours]): her pelvis turns as on her back (no table under it
 * here), then her back arches: everything below her waist turns up as one piece along the sit-up's arc bent the other
 * way ([PelvisJoint.ARCH]); her chest, arms and head stay where they are.
 */
class BlossomPelvisJointAllFoursTest {

    private val off = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private fun joint(s: VulvaDeformationState) = s.copy(vulvaRealism = s.vulvaRealism.copy(pelvisJoint = true))

    /** Her body on all fours: rest (bind) and posed positions, her pelvis turned (N), then arched too (P after N). */
    private class Posed(val bind: FloatArray, val posed: FloatArray, val turned: FloatArray, val arched: FloatArray) {
        val count get() = bind.size / 3
        fun moved(i: Int): Float {
            val dx = arched[3*i] - turned[3*i]; val dy = arched[3*i+1] - turned[3*i+1]; val dz = arched[3*i+2] - turned[3*i+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
    }

    private fun posed(s: VulvaDeformationState): Posed {
        val scene = VulvaAnatomySceneMesh()
        scene.update(joint(s).copy(allFoursMode = true), includeLithotomyBody = true)
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val bind = FloatArray(3*n); val p = FloatArray(3*n); val q = FloatArray(3*n); val r = FloatArray(3*n)
        for (i in 0 until n) {
            val bx = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            val by = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            val bz = hole[4*i+2]
            val x = body.vertexData[i*st]; val y = body.vertexData[i*st+1]; val z = body.vertexData[i*st+2]
            val nOnly = nTurn(x, y, z, bx, by, bz)
            val arched = PelvisJoint.arch(nOnly[0], nOnly[1], nOnly[2], PelvisJoint.archAt(nOnly[1], by))
            assertArrayEquals(arched, PelvisJoint.allFours(x, y, z, bx, by, bz), 1e-5f)
            bind[3*i] = bx; bind[3*i+1] = by; bind[3*i+2] = bz
            p[3*i] = x; p[3*i+1] = y; p[3*i+2] = z
            for (k in 0..2) { q[3*i+k] = nOnly[k]; r[3*i+k] = arched[k] }
        }
        return Posed(bind, p, q, r)
    }

    /** The joint's pelvis turn with no table under her (on all fours). */
    private fun nTurn(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray {
        val a = PelvisJoint.angle(bx, by, bz)
        if (a <= 0f) return floatArrayOf(x, y, z)
        val c = kotlin.math.cos(a); val s = kotlin.math.sin(a)
        val dy = y - PelvisJoint.PIVOT_Y; val dz = z - PelvisJoint.PIVOT_Z
        return floatArrayOf(x, PelvisJoint.PIVOT_Y + c*dy - s*dz, PelvisJoint.PIVOT_Z + s*dy + c*dz)
    }

    @Test
    fun herBackArchesFifteenDegreesAndOnlyBelowHerWaistMoves() {
        assertEquals(-15.0, Math.toDegrees(PelvisJoint.ARCH.toDouble()), 1e-4)
        // Her chest and anything posed up by it stay put.
        for (pt in listOf(floatArrayOf(0f, 4.0f, 0f), floatArrayOf(1.2f, 3.6f, -0.5f), floatArrayOf(0f, 5.5f, 0.3f))) {
            assertArrayEquals(pt, PelvisJoint.arch(pt[0], pt[1], pt[2], pt[1]), 1e-5f)
        }
        // Below the arc her body turns as one piece by 15 degrees, up toward her chest's side.
        val a = PelvisJoint.arch(0f, 0.30f, 0.10f, 0.30f)
        val b = PelvisJoint.arch(0f, -0.78f, -0.42f, -0.78f)
        val before = atan2(0.10 - (-0.42), 0.30 - (-0.78))
        val after = atan2((a[2] - b[2]).toDouble(), (a[1] - b[1]).toDouble())
        assertEquals(15.0, Math.toDegrees(after - before), 1e-3)
        // Her legs keep the lower body's frame however high they are posed: a knee posed at height 1.1 that rests at
        // -3 moves exactly as a point below the arc does.
        val knee = PelvisJoint.arch(1f, 1.1f, 3.7f, PelvisJoint.archAt(1.1f, -3f))
        val belowArc = PelvisJoint.arch(1f, 1.1f, 3.7f, 0f)
        assertArrayEquals(belowArc, knee, 1e-6f)
    }

    @Test
    fun theArchAloneBarelyStretchesHerBellyOrSquashesHerBack() {
        // Stage 3's gate: the arch on its own (after the pelvis turn) stretches her belly at most 1.15x and squashes
        // her back to no less than 0.85x along her midline.
        val d = posed(off)
        val belly = midlineStretch(d, front = true)
        val back = midlineStretch(d, front = false)
        assertTrue("belly stretch ${belly.second}", belly.second <= 1.15f)
        assertTrue("back squash ${back.first}", back.first >= 0.85f)
    }

    /** Over windows of 0.2 along her midline (rest y -0.5 to 3.6): the smallest and largest ratio of arched to turned length. */
    private fun midlineStretch(d: Posed, front: Boolean): Pair<Float, Float> {
        val bins = HashMap<Int, Int>()
        for (i in 0 until d.count) {
            val x = abs(d.turned[3*i]); val z = d.turned[3*i+2]
            if (x >= 0.06f || (front && z <= -0.45f) || (!front && z >= -0.75f)) continue
            val b = floor((d.turned[3*i+1] + 0.6f) / 0.05f).toInt()
            val cur = bins[b]
            if (cur == null || (front && z > d.turned[3*cur+2]) || (!front && z < d.turned[3*cur+2])) bins[b] = i
        }
        val keys = bins.keys.sorted()
        var lo = Float.MAX_VALUE; var hi = 0f
        fun seg(a: FloatArray, i: Int, j: Int): Float {
            val dy = a[3*j+1] - a[3*i+1]; val dz = a[3*j+2] - a[3*i+2]
            return sqrt(dy*dy + dz*dz)
        }
        for (w in 0 until keys.size - 4) {
            val y0 = keys[w] * 0.05f - 0.6f
            if (y0 < -0.5f || y0 > 3.6f) continue
            var lt = 0f; var la = 0f
            for (k in w until w + 4) {
                val i = bins[keys[k]]!!; val j = bins[keys[k+1]]!!
                lt += seg(d.turned, i, j); la += seg(d.arched, i, j)
            }
            if (lt < 1e-4f) continue
            lo = min(lo, la / lt); hi = max(hi, la / lt)
        }
        return Pair(lo, hi)
    }

    @Test
    fun herChestArmsAndHeadStayPutOnAllFours() {
        val d = posed(off)
        var arms = 0
        for (i in 0 until d.count) {
            // Past the arc's top (3.25): her chest and head, and her arms, which all fours poses up by her chest.
            if (d.posed[3*i+1] <= 3.26f) continue
            if (d.bind[3*i+1] < 3.0f) arms++
            assertEquals("chest, arm or head vertex $i stays put", 0f, d.moved(i), 1e-5f)
        }
        assertTrue("her arms were checked ($arms vertices rest below her chest)", arms > 100)
    }

    @Test
    fun whatSitsInTheCanalTurnsAndArchesWithHerPelvis() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(off.copy(showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val rest = BlossomSpeculumBuilder.publishedAnchor!!
        scene.update(joint(off).copy(allFoursMode = true, showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val a = BlossomSpeculumBuilder.publishedAnchor!!
        val g = PelvisJoint.arch(rest.gripX, PelvisJoint.turnY(rest.gripY, rest.gripZ), PelvisJoint.turnZ(rest.gripY, rest.gripZ), 0f)
        assertEquals(g[0], a.gripX, 1e-4f)
        assertEquals(g[1], a.gripY, 2e-3f)
        assertEquals(g[2], a.gripZ, 2e-3f)
        val ty = PelvisJoint.turnDirY(rest.axisY, rest.axisZ); val tz = PelvisJoint.turnDirZ(rest.axisY, rest.axisZ)
        assertEquals(PelvisJoint.archDirY(ty, tz), a.axisY, 1e-3f)
        assertEquals(PelvisJoint.archDirZ(ty, tz), a.axisZ, 1e-3f)
    }

    @Test
    fun itemsLabelsAndTouchFollowTheJointOnAllFoursOnlyWhenItIsOn() {
        val af = off.copy(allFoursMode = true, leftLegSpread = 0.2f, rightLegSpread = 0.1f)
        for (pt in listOf(floatArrayOf(0f, -0.21f, -0.10f), floatArrayOf(0f, -0.64f, 0.04f), floatArrayOf(0.2f, 0.02f, 0.22f))) {
            assertArrayEquals(AllFoursPelvis.surface(pt[0], pt[1], pt[2], 0.2f, 0.1f), PelvisJoint.allFoursSurface(af, pt[0], pt[1], pt[2]), 0f)
            assertArrayEquals(PelvisJoint.allFours(pt[0], pt[1], pt[2]), PelvisJoint.allFoursSurface(joint(af), pt[0], pt[1], pt[2]), 0f)
        }
    }
}
