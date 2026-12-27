package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeBack
import com.example.ui.components.FreeLegPose
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Free pose lower back ([FreeBack]: arch/round, lean, twist), on the app's real defaults. 5.6's numbers, plus 10%
 * where they are limits.
 */
class BlossomFreeBackTest {

    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
    private fun free(l: Float, r: Float, o: Float, k: Float, arch: Float = 0f, lean: Float = 0f, twist: Float = 0f) =
        af.copy(freeLegPose = FreeLegPose(l, r, o, k, arch, lean, twist))

    /** Her body and patch as drawn (and her body without the back), her hands and toes as drawn, her rest positions. */
    private class Shot(val rest: FloatArray, val drawn: FloatArray, val noBack: FloatArray, val tris: IntArray,
                       val patchRest: FloatArray, val patchDrawn: FloatArray, val hands: FloatArray, val toes: FloatArray)

    private fun shot(s: VulvaDeformationState): Shot {
        val scene = VulvaAnatomySceneMesh()
        scene.update(s, includeLithotomyBody = true)
        val free = FreeLegPose.of(s)!!
        val back = free.back
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val rest = FloatArray(3*n); val drawn = FloatArray(3*n); val noBack = FloatArray(3*n); val q = FloatArray(3)
        for (i in 0 until n) {
            rest[3*i] = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            rest[3*i+1] = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            rest[3*i+2] = hole[4*i+2]
            val p = PelvisJoint.freePose(body.vertexBuffer.get(i*st), body.vertexBuffer.get(i*st+1), body.vertexBuffer.get(i*st+2),
                rest[3*i], rest[3*i+1], rest[3*i+2], free.blend)
            for (k in 0..2) noBack[3*i+k] = p[k]
            if (back != null) back.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, rest[3*i], rest[3*i+1], q) else p.copyInto(q)
            for (k in 0..2) drawn[3*i+k] = q[k]
        }
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) ints!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
        val patch = scene.blossomVulvaPatchMesh
        val pbind = scene.blossomVulvaPatchBindData
        val m = patch.vertexCount
        val pr = FloatArray(3*m); val pd = FloatArray(3*m)
        for (i in 0 until m) {
            pr[3*i] = pbind[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            pr[3*i+1] = pbind[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            pr[3*i+2] = pbind[4*i+2]
            val p = PelvisJoint.freePose(patch.vertexData[i*st], patch.vertexData[i*st+1], patch.vertexData[i*st+2],
                pr[3*i], pr[3*i+1], pr[3*i+2], free.blend)
            if (back != null) back.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, pr[3*i], pr[3*i+1], q) else p.copyInto(q)
            for (k in 0..2) pd[3*i+k] = q[k]
        }
        fun other(mesh: DynamicGlMesh, mode: Int): FloatArray = FloatArray(3 * mesh.vertexCount).also { o ->
            for (i in 0 until mesh.vertexCount) {
                val x = mesh.vertexBuffer.get(i*st); val y = mesh.vertexBuffer.get(i*st+1); val z = mesh.vertexBuffer.get(i*st+2)
                if (back != null) back.draw(x, y, z, mode, x, y, q) else { q[0] = x; q[1] = y; q[2] = z }
                for (k in 0..2) o[3*i+k] = q[k]
            }
        }
        return Shot(rest, drawn, noBack, tris, pr, pd,
            other(scene.blossomPalmsMesh, FreeBack.MODE_TIP) + other(scene.blossomHandsMesh, FreeBack.MODE_TIP),
            other(scene.blossomToesMesh, FreeBack.MODE_DRAWN))
    }

    /** Creases/sharp on her hips and trunk (both ends of the edge at rest |x| < 1.75, y -2.2 to 3.2). */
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
        var crease = 0; var sharp = 0; var creaseX = 0; var sharpX = 0
        for (e in edges.values) {
            if (e[1] < 0) continue
            fun inside(v: Int) = abs(sh.rest[3*v]) < 1.75f && sh.rest[3*v+1] >= -2.2f && sh.rest[3*v+1] <= 3.2f
            if (!inside(e[2]) || !inside(e[3])) continue
            val atRest = angle(sh.rest, t, e) ?: continue
            val now = angle(sh.drawn, t, e) ?: continue
            val c = now > 30.0 && now - atRest > 15.0; val s = now > 70.0 && now - atRest > 30.0
            if (cleftOrContact(sh.rest, sh.noBack, e[2], e[3])) { if (c) creaseX++; if (s) sharpX++ }
            else { if (c) crease++; if (s) sharp++ }
        }
        return intArrayOf(crease, sharp, creaseX, sharpX)
    }

    /**
     * 5.6's two groups counted apart from the other creases: the crack's floor (both ends at rest |x| .05 or less) and
     * the cheeks in contact (both ends within |x| .03 as posed before her back's bend [beforeBack], so a twisted back
     * does not move them out; the edge's middle at rest y -1.0 to .2 and z under -.6).
     */
    private fun cleftOrContact(rest: FloatArray, beforeBack: FloatArray, u: Int, w: Int): Boolean {
        if (abs(rest[3*u]) <= 0.05f && abs(rest[3*w]) <= 0.05f) return true
        val my = 0.5f * (rest[3*u+1] + rest[3*w+1]); val mz = 0.5f * (rest[3*u+2] + rest[3*w+2])
        return abs(beforeBack[3*u]) <= 0.03f && abs(beforeBack[3*w]) <= 0.03f && my >= -1.0f && my <= 0.2f && mz < -0.6f
    }

    private fun normal(v: FloatArray, t: IntArray, f: Int): FloatArray? {
        val a = t[3*f]; val b = t[3*f+1]; val c = t[3*f+2]
        val ux = v[3*b]-v[3*a]; val uy = v[3*b+1]-v[3*a+1]; val uz = v[3*b+2]-v[3*a+2]
        val wx = v[3*c]-v[3*a]; val wy = v[3*c+1]-v[3*a+1]; val wz = v[3*c+2]-v[3*a+2]
        val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-12f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    private fun angle(v: FloatArray, t: IntArray, e: IntArray): Double? {
        val a = normal(v, t, e[0]) ?: return null
        val b = normal(v, t, e[1]) ?: return null
        return Math.toDegrees(acos((a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1f, 1f)).toDouble())
    }

    private fun ceiling(n: Int, sharp: Boolean) = when {
        sharp && n == 0 -> 0
        n <= 1 -> 2
        else -> floor(n * 1.1f).toInt()
    }

    /** The widest gap between the patch and her body where they meet at rest. */
    private fun seam(sh: Shot): Float {
        val cell = 0.02f
        fun key(x: Float, y: Float, z: Float) =
            (floor(x/cell).toLong() * 73856093L) xor (floor(y/cell).toLong() * 19349663L) xor (floor(z/cell).toLong() * 83492791L)
        val grid = HashMap<Long, MutableList<Int>>()
        for (i in 0 until sh.rest.size / 3) grid.getOrPut(key(sh.rest[3*i], sh.rest[3*i+1], sh.rest[3*i+2])) { mutableListOf() }.add(i)
        var worst = 0f
        for (k in 0 until sh.patchRest.size / 3) {
            val x = sh.patchRest[3*k]; val y = sh.patchRest[3*k+1]; val z = sh.patchRest[3*k+2]
            for (gx in -1..1) for (gy in -1..1) for (gz in -1..1) for (i in grid[key(x + gx*cell, y + gy*cell, z + gz*cell)] ?: continue) {
                val dx = sh.rest[3*i] - x; val dy = sh.rest[3*i+1] - y; val dz = sh.rest[3*i+2] - z
                if (dx*dx + dy*dy + dz*dz > cell*cell) continue
                val ex = sh.patchDrawn[3*k] - sh.drawn[3*i]; val ey = sh.patchDrawn[3*k+1] - sh.drawn[3*i+1]
                val ez = sh.patchDrawn[3*k+2] - sh.drawn[3*i+2]
                worst = max(worst, sqrt(ex*ex + ey*ey + ez*ez))
            }
        }
        return worst
    }

    /** Triangles the back turns over: drawn facing against how they face without it. */
    private fun turned(sh: Shot): Int {
        var c = 0
        for (f in 0 until sh.tris.size / 3) {
            val a = normal(sh.drawn, sh.tris, f) ?: continue
            val b = normal(sh.noBack, sh.tris, f) ?: continue
            if (a[0]*b[0] + a[1]*b[1] + a[2]*b[2] < 0f) c++
        }
        return c
    }

    private fun height(v: FloatArray, i: Int) =
        (BlossomBodyBuilder.allFoursTableSurfaceZ(v[3*i+1]) - v[3*i+2]) * -BlossomBodyBuilder.ALL_FOURS_UP_Z

    @Test
    fun withAllThreeAtZeroNothingChanges() {
        // No back at all: every user of the pose takes its slider hips and blend as before.
        val p = FreeLegPose(20f, 82f, 7f, 69f)
        assertNull(p.back)
        assertNull(FreeLegPose(20f, 82f, 7f, 69f, 0f, 0f, 0f).back)
        assertEquals(p, FreeLegPose(20f, 82f, 7f, 69f, 0f, 0f, 0f))
        assertEquals(p.sliderHipDeg(-1f), p.hipDeg(-1f), 0f)
        assertEquals(p.sliderHipDeg(1f), p.hipDeg(1f), 0f)
        assertEquals(0.5f * (p.legBlend(20f) + p.legBlend(82f)), p.blend, 0f)
        // And each slider alone makes one.
        assertTrue(FreeLegPose(20f, 82f, 7f, 69f, archDeg = 1f).back != null)
        assertTrue(FreeLegPose(20f, 82f, 7f, 69f, leanDeg = -1f).back != null)
        assertTrue(FreeLegPose(20f, 82f, 7f, 69f, twistDeg = 1f).back != null)
        assertTrue(FreeLegPose(20f, 82f, 7f, 69f, archDeg = 1f) != p)
    }

    @Test
    fun settleAndPitchAsMeasured() {
        val a = FreeLegPose(82f, 82f, 7f, 69f, archDeg = 20f)
        val b = a.back!!
        assertEquals(-7.3, Math.toDegrees(b.settle.toDouble()), 0.1)
        assertEquals(12.7f, b.pitch, 0.1f)
        assertEquals(95f, a.hipDeg(-1f), 0.5f)
        assertEquals(95f, a.hipDeg(1f), 0.5f)
        val r = FreeLegPose(82f, 82f, 7f, 69f, archDeg = -30f)
        assertEquals(12.3, Math.toDegrees(r.back!!.settle.toDouble()), 0.1)
        assertEquals(-17.7f, r.back!!.pitch, 0.1f)
        assertEquals(64f, r.hipDeg(1f), 0.5f)
        // The inner hip is not capped at 90; a raised (20) hip keeps its slider.
        assertTrue(a.hipDeg(1f) > FreeLegPose.HIP_MAX)
        assertEquals(20f, FreeLegPose(20f, 82f, 7f, 69f, archDeg = 20f).hipDeg(-1f), 0f)
    }

    @Test
    fun creasesStayUnderTheMeasuredCeilings() {
        // The last two numbers: the crack's floor and the cheeks in contact ([cleftOrContact]), counted on their own with
        // the buttock shaping (FreePoseButtocks) closing the cheeks; 5.6's for back 0/0/0, measured here for the rest.
        // Where the blend is below 1 (every row but four at 82/82) the counts are measured again with the pelvis note
        // (a free pose's own fade, its table share spread across her cheeks): the old ones were measured on the drawing
        // whose pelvis lost the joint's turn. The old counts, in order: 20/82 34/0 12/3, 42/0 14/3, 5/0 10/3, 29/0 12/3,
        // 35/0 12/3, 40/0 14/3; 82/82 back -30 (blend .73) 114/8 3/0; 56/56 23/0 1/0, 72/1 3/0, 1/0 8/0; 20/20 2/0 26/9
        // (all four).
        val cases = listOf(
            "20/82 back 0/0/0" to (free(20f, 82f, 7f, 69f) to intArrayOf(82, 1, 14, 4)),
            "20/82 back 20/0/0" to (free(20f, 82f, 7f, 69f, 20f) to intArrayOf(88, 1, 15, 4)),
            "20/82 back -30/0/0" to (free(20f, 82f, 7f, 69f, -30f) to intArrayOf(23, 0, 13, 3)),
            "20/82 back 0/0/20" to (free(20f, 82f, 7f, 69f, 0f, 0f, 20f) to intArrayOf(73, 1, 14, 4)),
            "20/82 back 0/0/-20" to (free(20f, 82f, 7f, 69f, 0f, 0f, -20f) to intArrayOf(84, 1, 14, 4)),
            "20/82 back 20/20/20" to (free(20f, 82f, 7f, 69f, 20f, 20f, 20f) to intArrayOf(87, 1, 15, 4)),
            "82/82 back 0/0/0" to (free(82f, 82f, 7f, 69f) to intArrayOf(369, 78, 4, 0)),
            "82/82 back 20/0/0" to (free(82f, 82f, 7f, 69f, 20f) to intArrayOf(413, 93, 5, 2)),
            "82/82 back -30/0/0" to (free(82f, 82f, 7f, 69f, -30f) to intArrayOf(140, 19, 2, 0)),
            "82/82 back 0/20/0" to (free(82f, 82f, 7f, 69f, 0f, 20f) to intArrayOf(348, 72, 4, 0)),
            "82/82 back 20/20/20" to (free(82f, 82f, 7f, 69f, 20f, 20f, 20f) to intArrayOf(408, 93, 5, 2)),
            "56/56 back 0/0/0" to (free(56f, 56f, 7f, 69f) to intArrayOf(50, 1, 2, 0)),
            "56/56 back 20/0/0" to (free(56f, 56f, 7f, 69f, 20f) to intArrayOf(97, 6, 1, 0)),
            "56/56 back -30/0/0" to (free(56f, 56f, 7f, 69f, -30f) to intArrayOf(7, 0, 10, 0)),
            "20/20 back 0/0/0" to (free(20f, 20f, 7f, 69f) to intArrayOf(4, 0, 28, 9)),
            "20/20 back 20/0/0" to (free(20f, 20f, 7f, 69f, 20f) to intArrayOf(4, 0, 28, 9)),
            "20/20 back -30/0/0" to (free(20f, 20f, 7f, 69f, -30f) to intArrayOf(4, 0, 28, 9)),
            "20/20 back 0/0/20" to (free(20f, 20f, 7f, 69f, 0f, 0f, 20f) to intArrayOf(4, 0, 28, 9))
        )
        val report = StringBuilder()
        var ok = true
        for ((name, v) in cases) {
            val c = creases(shot(v.first))
            val lim = intArrayOf(ceiling(v.second[0], false), ceiling(v.second[1], true),
                if (v.second[2] < 0) Int.MAX_VALUE else ceiling(v.second[2], false), if (v.second[3] < 0) Int.MAX_VALUE else ceiling(v.second[3], true))
            report.append("$name: ${c[0]}/${c[1]} (at most ${lim[0]}/${lim[1]}), crack floor and cheeks in contact ${c[2]}/${c[3]} (at most ${lim[2]}/${lim[3]}). ")
            if (c[0] > lim[0] || c[1] > lim[1] || c[2] > lim[2] || c[3] > lim[3]) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    /** The render poses and a few more: seam, turned triangles, knees, feet and hands against the table. */
    private val posesToCheck = listOf(
        floatArrayOf(20f, 82f, 7f, 69f, 20f, 0f, 0f), floatArrayOf(82f, 82f, 7f, 69f, 20f, 0f, 0f),
        floatArrayOf(82f, 82f, 7f, 69f, -30f, 0f, 0f), floatArrayOf(20f, 82f, 7f, 69f, 0f, 0f, 20f),
        floatArrayOf(20f, 82f, 7f, 69f, 0f, 0f, -20f), floatArrayOf(82f, 82f, 7f, 69f, 0f, 20f, 0f),
        floatArrayOf(82f, 82f, 7f, 69f, 20f, 20f, 20f), floatArrayOf(82f, 82f, 7f, 69f, 0f, 0f, 20f),
        floatArrayOf(56f, 56f, 7f, 69f, -30f, 0f, 0f), floatArrayOf(82f, 20f, 7f, 20f, 10f, -15f, 10f)
    )

    @Test
    fun noTurnedTrianglesAndTheSeamHolds() {
        val report = StringBuilder()
        var ok = true
        for (a in posesToCheck) {
            val sh = shot(free(a[0], a[1], a[2], a[3], a[4], a[5], a[6]))
            val tu = turned(sh)
            val se = seam(sh)
            report.append(String.format("%s: turned %d, seam %.3f. ", a.joinToString("/") { it.toInt().toString() }, tu, se))
            if (tu > 0 || se > 0.095f * 1.1f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun kneesFeetAndHandsAgainstTheTable() {
        // Knees and shins (rest y -4.6 to -2.2) at most 0.02 (+10%) below the table; a kneeling leg's feet above it;
        // hands on it as with her back straight, moved at most 0.04 (+10%).
        val report = StringBuilder()
        var ok = true
        val straight = HashMap<String, Shot>()
        for (a in posesToCheck) {
            val legs = a.copyOf(4).joinToString("/")
            val sh = shot(free(a[0], a[1], a[2], a[3], a[4], a[5], a[6]))
            val zero = straight.getOrPut(legs) { shot(free(a[0], a[1], a[2], a[3])) }
            var knee = 9f
            val foot = floatArrayOf(9f, 9f)
            for (i in 0 until sh.rest.size / 3) {
                if (abs(sh.rest[3*i]) < 0.3f) continue
                val ry = sh.rest[3*i+1]
                val side = if (sh.rest[3*i] < 0f) 0 else 1
                if (ry in -4.6f..-2.2f) knee = min(knee, height(sh.drawn, i))
                else if (ry < -4.6f) foot[side] = min(foot[side], height(sh.drawn, i))
            }
            for (i in 0 until sh.toes.size / 3) {
                val side = if (sh.toes[3*i] < 0f) 0 else 1
                foot[side] = min(foot[side], height(sh.toes, i))
            }
            var hand = 9f
            var moved = 0f
            for (i in 0 until sh.hands.size / 3) {
                hand = min(hand, height(sh.hands, i))
                moved = max(moved, sqrt((sh.hands[3*i] - zero.hands[3*i]).let { it * it } +
                    (sh.hands[3*i+1] - zero.hands[3*i+1]).let { it * it } + (sh.hands[3*i+2] - zero.hands[3*i+2]).let { it * it }))
            }
            val kneelL = a[0] >= 70f; val kneelR = a[1] >= 70f
            report.append(String.format("%s: knees %.3f, feet %.3f/%.3f, hands %.3f moved %.3f. ",
                a.joinToString("/") { it.toInt().toString() }, knee, foot[0], foot[1], hand, moved))
            if (knee < -0.02f * 1.1f || (kneelL && foot[0] <= 0f) || (kneelR && foot[1] <= 0f) || hand < 0f || moved > 0.04f * 1.1f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun aTwistedHipLiftsItsKneeALittle() {
        // 82/82 with twist 20: the lifted knee is about 0.05 up (expected).
        val sh = shot(free(82f, 82f, 7f, 69f, 0f, 0f, 20f))
        var right = 9f
        for (i in 0 until sh.rest.size / 3) if (sh.rest[3*i] > 0.3f && sh.rest[3*i+1] in -4.6f..-2.2f) right = min(right, height(sh.drawn, i))
        assertEquals(0.05f, right, 0.02f)
    }

    @Test
    fun perDegreeOfAnySlider() {
        // Legs and feet at most 0.154 (+10%) per degree of any slider; hips and trunk at most 0.061 (+10%) at 82/82.
        // (At 20/82 her raised thigh's top, rest y above -2.2, swings with a lean at about 0.08 per degree.)
        val report = StringBuilder()
        var ok = true
        for (legs in listOf(floatArrayOf(82f, 82f, 7f, 69f), floatArrayOf(20f, 82f, 7f, 69f))) {
            for (k in 0..2) for (v in listOf(-20f, -1f, 0f, 19f)) {
                val a0 = floatArrayOf(0f, 0f, 0f); val a1 = floatArrayOf(0f, 0f, 0f)
                a0[k] = v; a1[k] = v + 1f
                val p0 = shot(free(legs[0], legs[1], legs[2], legs[3], a0[0], a0[1], a0[2]))
                val p1 = shot(free(legs[0], legs[1], legs[2], legs[3], a1[0], a1[1], a1[2]))
                var trunk = 0f; var leg = 0f
                for (i in 0 until p0.rest.size / 3) {
                    val d = sqrt((p0.drawn[3*i]-p1.drawn[3*i]).let { it * it } + (p0.drawn[3*i+1]-p1.drawn[3*i+1]).let { it * it } +
                        (p0.drawn[3*i+2]-p1.drawn[3*i+2]).let { it * it })
                    val rx = abs(p0.rest[3*i]); val ry = p0.rest[3*i+1]
                    if (rx < 1.75f && ry > -2.2f && ry < 3.2f) trunk = max(trunk, d)
                    if (ry < 0.6f) leg = max(leg, d)
                }
                report.append(String.format("%s %s %.0f: %.4f/%.4f. ", legs.joinToString("/") { it.toInt().toString() },
                    listOf("arch", "lean", "twist")[k], v, trunk, leg))
                if (leg > 0.154f * 1.1f || (legs[0] == 82f && trunk > 0.061f * 1.1f)) ok = false
            }
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun mirroredPosesMatch() {
        // 82/20 with lean and twist negated is 20/82 mirrored: the same settle, pitch and hips, the back's shape
        // mirrored exactly, and her mirrored skin no further off its mirror than with her back straight.
        val a = FreeLegPose(20f, 82f, 7f, 69f, 15f, 12f, 10f)
        val b = FreeLegPose(82f, 20f, 7f, 69f, 15f, -12f, -10f)
        assertEquals(a.back!!.settle, b.back!!.settle, 1e-6f)
        assertEquals(a.back!!.pitch, b.back!!.pitch, 1e-5f)
        assertEquals(a.hipDeg(-1f), b.hipDeg(1f), 1e-5f)
        assertEquals(a.hipDeg(1f), b.hipDeg(-1f), 1e-5f)
        val rnd = java.util.Random(7)
        val qa = FloatArray(3); val qb = FloatArray(3)
        repeat(5000) {
            val x = rnd.nextFloat() * 4f - 2f; val y = rnd.nextFloat() * 10f - 6f; val z = rnd.nextFloat() * 3f - 1.5f
            val by = y + rnd.nextFloat() - 0.5f
            a.back!!.draw(x, y, z, FreeBack.MODE_BODY, x, by, qa)
            b.back!!.draw(-x, y, z, FreeBack.MODE_BODY, -x, by, qb)
            assertEquals(qa[0], -qb[0], 1e-5f); assertEquals(qa[1], qb[1], 1e-5f); assertEquals(qa[2], qb[2], 1e-5f)
        }
        fun offMirror(sa: Shot, sb: Shot): Float {
            val cell = 0.02f
            fun key(x: Float, y: Float, z: Float) =
                (floor(x/cell).toLong() * 73856093L) xor (floor(y/cell).toLong() * 19349663L) xor (floor(z/cell).toLong() * 83492791L)
            val grid = HashMap<Long, MutableList<Int>>()
            for (i in 0 until sb.rest.size / 3) grid.getOrPut(key(sb.rest[3*i], sb.rest[3*i+1], sb.rest[3*i+2])) { mutableListOf() }.add(i)
            var worst = 0f
            for (i in 0 until sa.rest.size / 3) {
                val x = -sa.rest[3*i]; val y = sa.rest[3*i+1]; val z = sa.rest[3*i+2]
                var best = -1; var bd = 1e-6f
                for (gx in -1..1) for (gy in -1..1) for (gz in -1..1) for (j in grid[key(x + gx*cell, y + gy*cell, z + gz*cell)] ?: continue) {
                    val d = (sb.rest[3*j]-x).let { it * it } + (sb.rest[3*j+1]-y).let { it * it } + (sb.rest[3*j+2]-z).let { it * it }
                    if (d < bd) { bd = d; best = j }
                }
                if (best < 0) continue
                worst = max(worst, sqrt((sa.drawn[3*i] + sb.drawn[3*best]).let { it * it } +
                    (sa.drawn[3*i+1] - sb.drawn[3*best+1]).let { it * it } + (sa.drawn[3*i+2] - sb.drawn[3*best+2]).let { it * it }))
            }
            return worst
        }
        val bent = offMirror(shot(free(20f, 82f, 7f, 69f, 15f, 12f, 10f)), shot(free(82f, 20f, 7f, 69f, 15f, -12f, -10f)))
        val straight = offMirror(shot(free(20f, 82f, 7f, 69f)), shot(free(82f, 20f, 7f, 69f)))
        assertTrue("bent $bent, straight $straight", bent <= straight + 0.002f)
    }

    /**
     * The vertex shader's freeBack, line for line (its lines are pinned in BlossomSkinDetailShaderTest): [mode] 1 her
     * body or patch resting at ([rx], [ry]), 2 her pelvis, 3 another mesh, 4 her hands and nails.
     */
    private fun shaderFreeBack(b: FreeBack, mode: Int, p: FloatArray, n: FloatArray, rx: Float, ry: Float) {
        val k = floatArrayOf(b.nx, b.ny, b.nz)
        val w = b.angle
        fun phase(u: Float) = 1f - u * u * (3f - 2f * u)
        fun rot(v: FloatArray, a: Float): FloatArray {
            val c = cos(a); val s = sin(a); val d = (k[0]*v[0] + k[1]*v[1] + k[2]*v[2]) * (1f - c)
            return floatArrayOf(v[0]*c + (k[1]*v[2] - k[2]*v[1])*s + k[0]*d, v[1]*c + (k[2]*v[0] - k[0]*v[2])*s + k[1]*d,
                v[2]*c + (k[0]*v[1] - k[1]*v[0])*s + k[2]*d)
        }
        var by = p[1]
        var tipOnly = false
        if (mode < 2) { by = ry; tipOnly = p[1] > 3f || (by > -0.6f && abs(rx) + 0.26f * by > 2.10f) }
        else if (mode < 3) by = -9f
        else if (mode < 4) tipOnly = p[1] > 3f
        else tipOnly = true
        if (!tipOnly) {
            val u = ((min(p[1], by) - 1.08f) / 1.92f).coerceIn(0f, 1f)
            val hf = 0.5f * (1f - u)
            var cx = 0f; var cy = 0f
            for ((x, g) in listOf(-0.9324695f to 0.1713245f, -0.6612094f to 0.3607616f, -0.2386192f to 0.4679139f,
                    0.2386192f to 0.4679139f, 0.6612094f to 0.3607616f, 0.9324695f to 0.1713245f)) {
                val a = w * phase(u + hf * (x + 1f))
                cx += 1.92f * hf * g * cos(a); cy += 1.92f * hf * g * sin(a)
            }
            val q = (1.92f * (1f - u) - cx) * k[1]
            val o = floatArrayOf(cy * k[2] - q * k[0], 3f - cx - q * k[1], -0.65f - cy * k[0] - q * k[2])
            val v = floatArrayOf(p[0], p[1] - 1.08f - u * 1.92f, p[2] + 0.65f)
            val ar = w * phase(u)
            val th = if (u > 0f && u < 1f) -w * 6f * u * (1f - u) / 1.92f else 0f
            val a = floatArrayOf(th * (k[1]*v[2] - k[2]*v[1]), th * (k[2]*v[0] - k[0]*v[2]), th * (k[0]*v[1] - k[1]*v[0]))
            val nn = floatArrayOf(n[0] * (1f + a[1]), n[1] - n[0] * a[0] - n[2] * a[2], n[2] * (1f + a[1]))
            val r = rot(v, ar)
            for (i in 0..2) p[i] = o[i] + r[i]
            rot(nn, ar).copyInto(n)
        }
        val c = cos(b.settle); val s = sin(b.settle)
        val dy = p[1] - FreeBack.SH_Y; val dz = p[2] - FreeBack.SH_Z
        p[1] = FreeBack.SH_Y + c * dy - s * dz; p[2] = FreeBack.SH_Z + s * dy + c * dz
        val ny = c * n[1] - s * n[2]; val nz = s * n[1] + c * n[2]
        val l = sqrt(n[0] * n[0] + ny * ny + nz * nz)
        n[0] /= l; n[1] = ny / l; n[2] = nz / l
    }

    @Test
    fun theCpuMatchesTheShaderForPointsAndNormals() {
        val rnd = java.util.Random(3)
        val q = FloatArray(3); val qn = FloatArray(3)
        for (pose in listOf(FreeLegPose(82f, 82f, 7f, 69f, 20f, 10f, 10f), FreeLegPose(20f, 82f, 7f, 69f, -30f, -15f, 15f))) {
            val b = pose.back!!
            repeat(4000) {
                val x = rnd.nextFloat() * 4f - 2f; val y = rnd.nextFloat() * 10f - 6f; val z = rnd.nextFloat() * 3f - 1.5f
                val rx = x + rnd.nextFloat() * 0.6f - 0.3f; val ry = y + rnd.nextFloat() * 2f - 1f
                var nx = rnd.nextFloat() - 0.5f; var ny = rnd.nextFloat() - 0.5f; var nz = rnd.nextFloat() - 0.5f
                val l = sqrt(nx*nx + ny*ny + nz*nz); nx /= l; ny /= l; nz /= l
                for (mode in 1..4) {
                    val p = floatArrayOf(x, y, z); val n = floatArrayOf(nx, ny, nz)
                    shaderFreeBack(b, mode, p, n, rx, ry)
                    b.draw(x, y, z, mode, rx, ry, q)
                    b.drawNormal(x, y, z, mode, rx, ry, nx, ny, nz, qn)
                    for (i in 0..2) {
                        assertEquals("mode $mode point", q[i], p[i], 2e-4f)
                        assertEquals("mode $mode normal", qn[i], n[i], 2e-4f)
                    }
                }
            }
        }
    }
}
