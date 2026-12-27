package com.example

import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeBack
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.FreeSupport
import com.example.ui.components.Ground
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Free pose positions ([FreePosition]): a ground and the sliders it starts from. Off all fours the ground is brought to
 * the lowest skin of what carries her; nothing of her is drawn through it.
 */
class BlossomFreePositionTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
    private val positions = listOf(FreePosition.KNEELING_UP, FreePosition.SITTING, FreePosition.ON_BACK, FreePosition.ON_SIDE)
    private fun variants(p: FreePosition) = listOf(
        "${p.name}" to p.start(), "${p.name} arch 20" to p.start().copy(archDeg = 20f),
        "${p.name} arch -30" to p.start().copy(archDeg = -30f), "${p.name} twist 20" to p.start().copy(twistDeg = 20f))

    private class Shot(val scene: VulvaAnatomySceneMesh, val free: FreeLegPose, val rest: FloatArray, val drawn: FloatArray, val tris: IntArray)

    private fun shot(p: FreeLegPose): Shot {
        val s = af.copy(freeLegPose = p)
        val scene = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }
        val free = FreeLegPose.of(s)!!
        val sup = scene.freeSupport
        val body = scene.blossomBodyMesh
        val n = body.vertexCount
        val rest = FloatArray(3 * n); val drawn = FloatArray(3 * n); val q = FloatArray(3)
        for (i in 0 until n) {
            rest[3*i] = sup.restX(i); rest[3*i+1] = sup.restY(i); rest[3*i+2] = sup.restZ(i)
            sup.drawnBody(free, i, q); for (k in 0..2) drawn[3*i+k] = q[k]
        }
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) ints!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
        return Shot(scene, free, rest, drawn, tris)
    }

    /** The lowest of each part of her above the ground: her body by [FreeSupport.parts], toes, hands and nails, patch. */
    private fun lowest(sh: Shot): Map<String, Float> {
        val g = sh.free.ground
        val out = HashMap<String, Float>()
        fun put(k: String, c: Float) { out[k] = min(out[k] ?: Float.MAX_VALUE, c) }
        val parts = sh.scene.freeSupport.parts
        for (i in 0 until sh.drawn.size / 3) {
            val p = parts[i].toInt()
            val name = when {
                p == 0 -> "arm"
                p and FreeSupport.BELOW_KNEE.toInt() != 0 -> "belowKnee"
                p and FreeSupport.THIGH.toInt() != 0 -> "thigh"
                p and FreeSupport.SEAT.toInt() != 0 -> "seat"
                else -> "trunk"
            }
            put(name, g.clear(sh.drawn[3*i], sh.drawn[3*i+1], sh.drawn[3*i+2]))
        }
        val q = FloatArray(3)
        for (v in 0 until sh.scene.blossomToesMesh.vertexCount) { sh.scene.freeSupport.drawnToe(sh.free, v, q); put("toes", g.clear(q[0], q[1], q[2])) }
        val back = sh.free.back
        for ((name, mesh) in listOf("hands" to sh.scene.blossomHandsMesh, "palms" to sh.scene.blossomPalmsMesh, "nails" to sh.scene.blossomNailsMesh)) {
            for (v in 0 until mesh.vertexCount) {
                val x = mesh.vertexBuffer.get(v*st); val y = mesh.vertexBuffer.get(v*st+1); val z = mesh.vertexBuffer.get(v*st+2)
                if (back != null) back.draw(x, y, z, FreeBack.MODE_TIP, x, y, q) else { q[0] = x; q[1] = y; q[2] = z }
                put(name, g.clear(q[0], q[1], q[2]))
            }
        }
        return out
    }

    @Test
    fun allFoursIsTheDefaultAndLeftAsItWas() {
        assertEquals(FreeLegPose(), FreePosition.ALL_FOURS.start())
        assertSame(Ground.ALL_FOURS, FreeLegPose().ground)
        // On all fours the pose is the state's own, its ground not looked up.
        val p = FreeLegPose(56f, 70f)
        assertSame(p, FreeLegPose.of(af.copy(freeLegPose = p)))
        // The other positions start with both arms free, their back straight.
        for (pos in positions) {
            val s = pos.start()
            assertEquals(pos, s.position)
            assertTrue(s.leftArm != null && s.rightArm != null)
            assertEquals(0f, s.archDeg + abs(s.leanDeg) + abs(s.twistDeg), 0f)
            assertFalse(pos.groundAt(1f).isAllFours)
        }
        assertEquals(FreeArm(60f, 20f, 60f, 0f), FreePosition.ON_SIDE.start().leftArm)
    }

    @Test
    fun whatCarriesHerTouchesTheGroundAndNothingIsBelowIt() {
        val report = StringBuilder()
        var ok = true
        for (pos in positions) for ((name, p) in variants(pos)) {
            val sh = shot(p)
            val support = sh.scene.freeSupport.lowest(sh.free)
            val low = lowest(sh)
            val worst = low.minByOrNull { it.value }!!
            report.append("$name: support ${"%.4f".format(support)}, lowest ${worst.key} ${"%.4f".format(worst.value)}\n")
            if (!FreeSupport.settled(support)) ok = false
            if (worst.value < -0.03f) ok = false
            // What touches (within 0.03) includes skin of what carries her.
            val carries = when (pos.support) {
                FreePosition.Support.KNEES_SHINS_FEET -> listOf("belowKnee", "toes")
                FreePosition.Support.SEAT_AND_THIGHS -> listOf("seat", "thigh")
                else -> listOf("trunk", "seat")
            }
            // Her trunk also rests on her shoulders, each a ball of FreeSupport.SHOULDER_BALL around its joint (5.6).
            val shoulders = if (pos.support == FreePosition.Support.TRUNK) floatArrayOf(-1f, 1f).minOf { side ->
                val j = com.example.ui.components.FreeBalance.trunkPoint(sh.free, sh.free.back, side * com.example.ui.components.BlossomArmIkRig.SHOULDER_AX,
                    com.example.ui.components.BlossomArmIkRig.SHOULDER_Y, com.example.ui.components.BlossomArmIkRig.SHOULDER_Z)
                sh.free.ground.clear(j.x, j.y, j.z) - FreeSupport.SHOULDER_BALL } else 9f
            if (carries.none { (low[it] ?: 9f) < 0.03f } && shoulders >= 0.03f) { ok = false; report.append("   nothing of ${carries} touches\n") }
        }
        assertTrue(report.toString(), ok)
    }

    /** Hip-area edges (|x| < 1.75, y -2.2 to 3.2 at rest): creases (over 30 degrees, 15 more than at rest), sharp (70, 30). */
    private fun creases(sh: Shot): IntArray {
        val t = sh.tris
        val edges = HashMap<Long, IntArray>()
        var f = 0
        while (f * 3 + 2 < t.size) {
            for (e in 0..2) {
                val u = t[3*f+e]; val w = t[3*f+(e+1)%3]
                val k = min(u, w).toLong() * 10000000L + max(u, w)
                val cur = edges[k]
                if (cur == null) edges[k] = intArrayOf(f, -1, u, w) else if (cur[1] < 0) cur[1] = f
            }
            f++
        }
        fun normal(v: FloatArray, f: Int): FloatArray? {
            val a = t[3*f]; val b = t[3*f+1]; val c = t[3*f+2]
            val ux = v[3*b]-v[3*a]; val uy = v[3*b+1]-v[3*a+1]; val uz = v[3*b+2]-v[3*a+2]
            val wx = v[3*c]-v[3*a]; val wy = v[3*c+1]-v[3*a+1]; val wz = v[3*c+2]-v[3*a+2]
            val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
            val l = sqrt(nx*nx + ny*ny + nz*nz)
            return if (l < 1e-12f) null else floatArrayOf(nx/l, ny/l, nz/l)
        }
        fun angle(v: FloatArray, e: IntArray): Double? {
            val a = normal(v, e[0]) ?: return null
            val b = normal(v, e[1]) ?: return null
            return Math.toDegrees(acos((a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1f, 1f)).toDouble())
        }
        fun inside(v: Int) = abs(sh.rest[3*v]) < 1.75f && sh.rest[3*v+1] >= -2.2f && sh.rest[3*v+1] <= 3.2f
        var crease = 0; var sharp = 0
        for (e in edges.values) {
            if (e[1] < 0 || !inside(e[2]) || !inside(e[3])) continue
            val r = angle(sh.rest, e) ?: continue
            val d = angle(sh.drawn, e) ?: continue
            if (d > 30.0 && d - r > 15.0) crease++
            if (d > 70.0 && d - r > 30.0) sharp++
        }
        return intArrayOf(crease, sharp)
    }

    @Test
    fun kneelingAndOnHerBackCreaseNoMoreThanApprovedAllFours() {
        // The approved all fours (82/82/69): 369 creases, 78 sharp. Kneeling and on her back measured 2/0 and 74/0 at
        // most, 193/36 with an arch of 20 on her back. (Sitting, at a hip bend of 90, is reported, not held here: 352/81.)
        val approved = creases(shot(FreeLegPose()))
        val report = StringBuilder("approved ${approved[0]}/${approved[1]}\n")
        var ok = true
        for (pos in listOf(FreePosition.KNEELING_UP, FreePosition.ON_BACK)) for ((name, p) in variants(pos)) {
            val c = creases(shot(p))
            report.append("$name ${c[0]}/${c[1]}\n")
            if (c[0] > approved[0] || c[1] > approved[1]) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun anArmOffTheTableStaysFreeAndTheTableHandIsOnlyOnAllFours() {
        // Off all fours both arms start free; the arm rig's free solve is what poses them there ([FreeArm]).
        for (pos in positions) {
            val sh = shot(pos.start())
            assertTrue(sh.free.leftArm != null && sh.free.rightArm != null)
            // Her arms' skin is drawn as the body is: nothing of it through the ground.
            var worst = Float.MAX_VALUE
            val g = sh.free.ground
            for (i in 0 until sh.drawn.size / 3) if (PelvisJoint.isArm(sh.rest[3*i], sh.rest[3*i+1]))
                worst = min(worst, g.clear(sh.drawn[3*i], sh.drawn[3*i+1], sh.drawn[3*i+2]))
            assertTrue("${pos.name} arm skin $worst below the ground", worst >= -0.03f)
        }
    }
}
