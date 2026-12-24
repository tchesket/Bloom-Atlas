package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Beta Lab free pose ([FreeLegPose]), on the app's real defaults: on all fours with the pelvis joint, her legs by joint
 * angles and her body one blend between the joint on her back and her trunk on all fours ([PelvisJoint.freePose]).
 */
class BlossomFreePoseTest {

    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true), allFoursMode = true)
    private fun free(left: Float, right: Float, out: Float, knee: Float) =
        af.copy(vulvaRealism = af.vulvaRealism.copy(freePose = true), freeLegPose = FreeLegPose(left, right, out, knee))

    /** Her body and patch as drawn: rest positions, drawn positions (the GPU's upload, then the shader's shape), triangles. */
    private class Shot(val rest: FloatArray, val drawn: FloatArray, val tris: IntArray, val patchRest: FloatArray,
                       val patchDrawn: FloatArray, val upload: FloatArray, val restNz: FloatArray)

    private fun shot(s: VulvaDeformationState): Shot {
        val scene = VulvaAnatomySceneMesh()
        scene.update(s, includeLithotomyBody = true)
        val free = FreeLegPose.of(s)
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val rest = FloatArray(3*n); val drawn = FloatArray(3*n); val upload = FloatArray(3*n)
        for (i in 0 until n) {
            rest[3*i] = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            rest[3*i+1] = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            rest[3*i+2] = hole[4*i+2]
            val x = body.vertexBuffer.get(i*st); val y = body.vertexBuffer.get(i*st+1); val z = body.vertexBuffer.get(i*st+2)
            upload[3*i] = x; upload[3*i+1] = y; upload[3*i+2] = z
            val q = if (free != null) PelvisJoint.freePose(x, y, z, rest[3*i], rest[3*i+1], rest[3*i+2], free.blend)
                else PelvisJoint.allFoursTrunk(x, y, z, rest[3*i], rest[3*i+1], rest[3*i+2], s.leftLegSpread, s.rightLegSpread)
            for (k in 0..2) drawn[3*i+k] = q[k]
        }
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) ints!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
        val patch = scene.blossomVulvaPatchMesh
        val pbind = scene.blossomVulvaPatchBindData
        val m = patch.vertexCount
        val pr = FloatArray(3*m); val pd = FloatArray(3*m)
        for (i in 0 until m) {
            val x = patch.vertexData[i*st]; val y = patch.vertexData[i*st+1]; val z = patch.vertexData[i*st+2]
            pr[3*i] = pbind[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            pr[3*i+1] = pbind[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            pr[3*i+2] = pbind[4*i+2]
            val q = if (free != null) PelvisJoint.freePose(x, y, z, pr[3*i], pr[3*i+1], pr[3*i+2], free.blend)
                else PelvisJoint.allFoursTrunk(x, y, z, pr[3*i], pr[3*i+1], pr[3*i+2], s.leftLegSpread, s.rightLegSpread)
            for (k in 0..2) pd[3*i+k] = q[k]
        }
        return Shot(rest, drawn, tris, pr, pd, upload, FloatArray(n) { hole[4*it+3] })
    }

    private fun dist(a: FloatArray, b: FloatArray, i: Int): Float {
        val dx = a[3*i] - b[3*i]; val dy = a[3*i+1] - b[3*i+1]; val dz = a[3*i+2] - b[3*i+2]
        return sqrt(dx*dx + dy*dy + dz*dz)
    }

    @Test
    fun withTheSwitchOffNothingChanges() {
        // Only on all fours, with the pelvis joint and the switch on.
        assertNull(FreeLegPose.of(af.copy(freeLegPose = FreeLegPose(30f, 30f, 7f, 69f))))
        assertNull(FreeLegPose.of(free(30f, 30f, 7f, 69f).copy(allFoursMode = false)))
        assertNull(FreeLegPose.of(free(30f, 30f, 7f, 69f).copy(vulvaRealism = VulvaRealism.DEFAULT.copy(freePose = true))))
        assertTrue(VulvaRealism.DEFAULT.freePose.not() && VulvaRealism.ALL.freePose.not())
        // The angles alone (switch off) change nothing she is drawn with.
        val base = shot(af)
        val off = shot(af.copy(freeLegPose = FreeLegPose(30f, 0f, 40f, 10f)))
        assertArrayEquals(base.upload, off.upload, 0f)
        assertArrayEquals(base.drawn, off.drawn, 0f)
        assertArrayEquals(base.patchDrawn, off.patchDrawn, 0f)
        for (pt in listOf(floatArrayOf(0f, -0.21f, -0.10f), floatArrayOf(0.4f, 1.5f, -0.9f))) {
            assertArrayEquals(PelvisJoint.allFoursTrunk(pt[0], pt[1], pt[2], pt[0], pt[1], pt[2]),
                PelvisJoint.allFoursSurface(af.copy(freeLegPose = FreeLegPose(30f, 0f, 40f, 10f)), pt[0], pt[1], pt[2]), 0f)
        }
    }

    @Test
    fun oneBlendForTheWholeBody() {
        val p = FreeLegPose(0f, 90f, 10f, 80f)
        assertEquals(0.5f, p.blend, 1e-6f)
        assertEquals(0f, p.lift(-1f), 1e-6f)
        assertEquals(1f, p.lift(+1f), 1e-6f)
        assertEquals(0f, FreeLegPose(30f, 30f, 7f, 69f).blend, 0f)
        assertEquals(1f, FreeLegPose(82f, 82f, 7f, 69f).blend, 0f)
        // The mix of where the point is drawn and her trunk on all fours, from one point and rest point.
        val a = floatArrayOf(0.3f, -0.4f, -0.2f)
        val b = PelvisJoint.allFoursTrunk(0.3f, -0.4f, -0.2f, 0.3f, -0.4f, -0.2f)
        val m = PelvisJoint.freePose(0.3f, -0.4f, -0.2f, 0.3f, -0.4f, -0.2f, 0.25f)
        for (k in 0..2) assertEquals(a[k] + 0.25f * (b[k] - a[k]), m[k], 1e-6f)
    }

    @Test
    fun atEightyTwoDegreesSheMatchesTheApprovedAllFoursAboveTheKnee() {
        val approved = shot(af)
        val posed = shot(free(82f, 82f, 7f, 69f))
        var worst = 0f
        for (i in 0 until approved.rest.size / 3) {
            val x = abs(approved.rest[3*i]); val y = approved.rest[3*i+1]
            if (x < 1.75f && y > -2.2f && y < 3.2f) worst = max(worst, dist(approved.drawn, posed.drawn, i))
        }
        assertTrue("above the knee she is $worst from the approved all fours", worst <= 0.06f)
    }

    /**
     * Edges of her body with both ends at rest within |x| < [xMax] and y [y0] to [y1]: creases (over 30 degrees, 15 more
     * than at rest) and sharp ones (over 70, 30 more).
     */
    private fun creases(sh: Shot, y0: Float = -2.2f, y1: Float = 3.2f, xMax: Float = 1.75f): IntArray {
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
        var crease = 0; var sharp = 0
        for (e in edges.values) {
            if (e[1] < 0) continue
            fun inside(v: Int) = abs(sh.rest[3*v]) < xMax && sh.rest[3*v+1] >= y0 && sh.rest[3*v+1] <= y1
            if (!inside(e[2]) || !inside(e[3])) continue
            val atRest = angle(sh.rest, e) ?: continue
            val now = angle(sh.drawn, e) ?: continue
            if (now > 30.0 && now - atRest > 15.0) crease++
            if (now > 70.0 && now - atRest > 30.0) sharp++
        }
        return intArrayOf(crease, sharp)
    }

    /** 5.6's count plus 10%: 2 where it is 0 or 1 (none where a sharp count is 0). */
    private fun ceiling(n: Int, sharp: Boolean) = when {
        sharp && n == 0 -> 0
        n <= 1 -> 2
        else -> floor(n * 1.1f).toInt()
    }

    @Test
    fun creasesStayUnderTheMeasuredCeilings() {
        // Hips and trunk (|x| < 1.75, y -2.2 to 3.2 at rest) and ankles (y -4.7 to -3.4), outward 7 and knee 69 unless
        // given. The rise near 82 degrees comes from the approved all-fours shape (364/73 and 117/31 itself).
        val cases = listOf(
            Triple("hips 0", free(0f, 0f, 7f, 69f), intArrayOf(40, 0, 1, 0)),
            Triple("hips 15", free(15f, 15f, 7f, 69f), intArrayOf(5, 0, 1, 0)),
            Triple("hips 30", free(30f, 30f, 7f, 69f), intArrayOf(1, 0, 1, 0)),
            Triple("hips 45", free(45f, 45f, 7f, 69f), intArrayOf(0, 0, 1, 0)),
            Triple("hips 56", free(56f, 56f, 7f, 69f), intArrayOf(23, 0, 1, 0)),
            Triple("hips 70", free(70f, 70f, 7f, 69f), intArrayOf(194, 33, 1, 0)),
            Triple("hips 82", free(82f, 82f, 7f, 69f), intArrayOf(369, 78, 41, 17)),
            Triple("hips 90", free(90f, 90f, 7f, 69f), intArrayOf(367, 79, 42, 17)),
            Triple("left 0, right 90, outward 10, knee 80", free(0f, 90f, 10f, 80f), intArrayOf(58, 0, 1, 0)),
            Triple("hips 10", free(10f, 10f, 7f, 69f), intArrayOf(6, 0, 1, 0)),
            // For these 5.6 gave the hips and trunk only (-1: the ankles are reported, not checked).
            Triple("left 0, right 82", free(0f, 82f, 7f, 69f), intArrayOf(78, 0, -1, -1)),
            Triple("left 82, right 0, knee 20", free(82f, 0f, 7f, 20f), intArrayOf(92, 0, -1, -1)),
            Triple("left 20, right 60, knee 60", free(20f, 60f, 7f, 60f), intArrayOf(3, 0, -1, -1)),
            Triple("hips 0, outward 2, knee 5", free(0f, 0f, 2f, 5f), intArrayOf(85, 1, 1, 0))
        )
        val report = StringBuilder()
        var ok = true
        for ((name, s, c) in cases) {
            val sh = shot(s)
            val trunk = creases(sh)
            val ankles = creases(sh, -4.7f, -3.4f, Float.MAX_VALUE)
            val lim = intArrayOf(ceiling(c[0], false), ceiling(c[1], true),
                if (c[2] < 0) Int.MAX_VALUE else ceiling(c[2], false), if (c[3] < 0) Int.MAX_VALUE else ceiling(c[3], true))
            report.append("$name: hips and trunk ${trunk[0]}/${trunk[1]} (at most ${lim[0]}/${lim[1]}), " +
                "ankles ${ankles[0]}/${ankles[1]} (at most ${lim[2]}/${lim[3]}). ")
            if (trunk[0] > lim[0] || trunk[1] > lim[1] || ankles[0] > lim[2] || ankles[1] > lim[3]) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    /**
     * How far [side]'s buttock sticks out past its thigh, toward her back: her body on that side resting at 0.5 < |x| <
     * 0.95, facing back (rest nz < -0.1), y -2.2 to 1.4, sliced every 0.1 in drawn y (+-0.07) for its lowest z; the mean
     * of the slices from y -1.6 to -1.1 minus the lowest of those from -0.7 to 0.9.
     */
    private fun buttockOut(sh: Shot, side: Float): Float {
        val low = HashMap<Int, Float>()
        for (i in 0 until sh.rest.size / 3) {
            val x = sh.rest[3*i]; val y = sh.rest[3*i+1]
            if (x * side <= 0f || abs(x) <= 0.5f || abs(x) >= 0.95f || sh.restNz[i] >= -0.1f || y < -2.2f || y > 1.4f) continue
            val dy = sh.drawn[3*i+1]; val z = sh.drawn[3*i+2]
            for (k in -30..20) if (abs(dy - k * 0.1f) <= 0.07f) low[k] = min(low[k] ?: Float.MAX_VALUE, z)
        }
        val thigh = (-16..-11).mapNotNull { low[it] }
        val buttock = (-7..9).mapNotNull { low[it] }
        return thigh.average().toFloat() - buttock.minOrNull()!!
    }

    @Test
    fun atLowHipBendsHerButtocksStayRound() {
        // 5.6's measure on the low-bend side (the left where both match), at most 0.03 below 5.6's numbers.
        val cases = listOf(
            Triple("0/0", free(0f, 0f, 7f, 69f), -1f to 0.53f),
            Triple("10/10", free(10f, 10f, 7f, 69f), -1f to 0.70f),
            Triple("30/30", free(30f, 30f, 7f, 69f), -1f to 1.03f),
            Triple("45/45", free(45f, 45f, 7f, 69f), -1f to 0.84f),
            Triple("0/82", free(0f, 82f, 7f, 69f), -1f to 0.31f),
            Triple("82/0, knee 20", free(82f, 0f, 7f, 20f), 1f to 0.32f),
            Triple("0/90, outward 10, knee 80", free(0f, 90f, 10f, 80f), -1f to 0.29f),
            Triple("20/60, knee 60", free(20f, 60f, 7f, 60f), -1f to 0.73f),
            Triple("82/82", free(82f, 82f, 7f, 69f), -1f to 0.46f)
        )
        val report = StringBuilder()
        var ok = true
        for ((name, s, expect) in cases) {
            val out = buttockOut(shot(s), expect.first)
            report.append(String.format("%s: %.2f (at least %.2f). ", name, out, expect.second - 0.03f))
            if (out < expect.second - 0.03f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun theRoundingIsPerSideAndGoneAtEightyTwo() {
        // Each hip lifts by its own bend; at 82 degrees the rounding is gone.
        val p = FreeLegPose(0f, 82f, 7f, 69f)
        assertEquals(0f, p.lift(-1f), 0f)
        assertEquals(1f, p.lift(1f), 0f)
        assertEquals(1f, p.legBlend(82f), 0f)
        assertEquals(0f, p.legBlend(30f), 0f)
    }

    @Test
    fun noLegToeOrToenailCrossesTheTable() {
        // Over a grid of all four sliders: her legs (below her waist at rest), toes and toenails as drawn stay on the
        // near side of the all-fours table.
        val report = StringBuilder()
        var crossings = 0
        for (left in listOf(0f, 45f, 90f)) for (right in listOf(0f, 45f, 90f)) for (out in listOf(2f, 45f)) for (knee in listOf(0f, 45f, 90f)) {
            val s = free(left, right, out, knee)
            val scene = VulvaAnatomySceneMesh()
            scene.update(s, includeLithotomyBody = true)
            val u = FreeLegPose.of(s)!!.blend
            val body = scene.blossomBodyMesh
            val hole = scene.blossomBodyBindHoleData
            var worst = -1f
            for (i in 0 until body.vertexCount) {
                val by = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
                if (by > 0.6f) continue
                val bx = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX; val bz = hole[4*i+2]
                val q = PelvisJoint.freePose(body.vertexBuffer.get(i*st), body.vertexBuffer.get(i*st+1),
                    body.vertexBuffer.get(i*st+2), bx, by, bz, u)
                worst = max(worst, q[2] - BlossomBodyBuilder.allFoursTableSurfaceZ(q[1]))
            }
            for (m in listOf(scene.blossomToesMesh) + scene.blossomNailMeshes) {
                for (i in 0 until m.vertexCount) {
                    val y = m.vertexBuffer.get(i*st+1); val z = m.vertexBuffer.get(i*st+2)
                    worst = max(worst, z - BlossomBodyBuilder.allFoursTableSurfaceZ(y))
                }
            }
            if (worst > 0f) {
                crossings++
                report.append(String.format("hips %.0f/%.0f outward %.0f knee %.0f: %.4f past the table. ", left, right, out, knee, worst))
            }
        }
        assertEquals(report.toString(), 0, crossings)
    }

    @Test
    fun theSeamStaysWithinPointZeroNineUpToEightyTwoDegrees() {
        val report = StringBuilder()
        var ok = true
        for (h in listOf(0f, 30f, 56f, 82f)) {
            val sh = shot(free(h, h, 7f, 69f))
            val cell = 0.02f
            fun key(x: Float, y: Float, z: Float) =
                (floor(x/cell).toLong() * 73856093L) xor (floor(y/cell).toLong() * 19349663L) xor (floor(z/cell).toLong() * 83492791L)
            val grid = HashMap<Long, MutableList<Int>>()
            for (i in 0 until sh.rest.size / 3) grid.getOrPut(key(sh.rest[3*i], sh.rest[3*i+1], sh.rest[3*i+2])) { mutableListOf() }.add(i)
            var worst = 0f; var pairs = 0
            for (k in 0 until sh.patchRest.size / 3) {
                val x = sh.patchRest[3*k]; val y = sh.patchRest[3*k+1]; val z = sh.patchRest[3*k+2]
                for (gx in -1..1) for (gy in -1..1) for (gz in -1..1) {
                    for (i in grid[key(x + gx*cell, y + gy*cell, z + gz*cell)] ?: continue) {
                        val dx = sh.rest[3*i] - x; val dy = sh.rest[3*i+1] - y; val dz = sh.rest[3*i+2] - z
                        if (dx*dx + dy*dy + dz*dz > cell*cell) continue
                        pairs++
                        val ex = sh.patchDrawn[3*k] - sh.drawn[3*i]; val ey = sh.patchDrawn[3*k+1] - sh.drawn[3*i+1]
                        val ez = sh.patchDrawn[3*k+2] - sh.drawn[3*i+2]
                        worst = max(worst, sqrt(ex*ex + ey*ey + ez*ez))
                    }
                }
            }
            assertTrue("hips $h: patch and body meet at rest ($pairs pairs)", pairs > 200)
            report.append(String.format("hips %.0f: %.3f. ", h, worst))
            if (worst > 0.09f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun skinAboveTheKneeMovesAtMostPointZeroEightPerDegreeOfHipBend() {
        var worst = 0f
        for (h in listOf(0f, 30f, 56f, 82f, 89f)) {
            val a = shot(free(h, h, 7f, 69f))
            val b = shot(free(h + 1f, h + 1f, 7f, 69f))
            for (i in 0 until a.rest.size / 3) {
                if (a.rest[3*i+1] <= BlossomLegIkRig.KNEE_Y) continue
                worst = max(worst, dist(a.drawn, b.drawn, i))
            }
        }
        assertTrue("skin above the knee moves $worst per degree of hip bend", worst <= 0.08f)
    }
}
