package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePoseButtocks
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
import kotlin.math.ceil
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
                       val patchDrawn: FloatArray, val upload: FloatArray, val restNz: FloatArray, val arm: Set<Int>)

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
        return Shot(rest, drawn, tris, pr, pd, upload, FloatArray(n) { hole[4*it+3] },
            scene.blossomArmSkinCache.bodyVertIndices.toHashSet())
    }

    private fun dist(a: FloatArray, b: FloatArray, i: Int): Float {
        val dx = a[3*i] - b[3*i]; val dy = a[3*i+1] - b[3*i+1]; val dz = a[3*i+2] - b[3*i+2]
        return sqrt(dx*dx + dy*dy + dz*dz)
    }

    @Test
    fun theMixLeavesHerShinsAndFeetWhereHerLegPutsThem() {
        // PelvisJoint.freePose picks skin by where it is drawn; below her knees (rest y under -2.9) it no longer
        // takes any, fading in up to -2.2, so a bent knee does not hand it her shins and feet.
        for (u in listOf(0.4f, 1f)) for ((x, y, z) in listOf(Triple(0.8f, -1.2f, 2.9f), Triple(-0.6f, 0.4f, 3.3f), Triple(0.2f, -3.5f, 1.5f))) {
            val below = PelvisJoint.freePose(x, y, z, 0.7f, -3.1f, -0.5f, u)
            assertArrayEquals(floatArrayOf(x, y, z), below, 0f)
            // Its straight-hip end is the point turned as the pelvis joint turns it (PelvisJoint.turned), not the point
            // as drawn: that was the fault the pelvis note fixed.
            val full = PelvisJoint.freePose(x, y, z, 0.7f, -2.2f, -0.5f, u)
            val t = PelvisJoint.allFoursTrunk(x, y, z, 0.7f, -2.2f, -0.5f, 0f, 0f)
            val a = PelvisJoint.turned(x, y, z, 0.7f, -2.2f, -0.5f)
            assertArrayEquals(floatArrayOf((1f - u) * a[0] + u * t[0], (1f - u) * a[1] + u * t[1], (1f - u) * a[2] + u * t[2]), full, 1e-6f)
        }
    }

    @Test
    fun withTheSwitchOffNothingChanges() {
        // Only on all fours, with the pelvis joint and the switch on.
        assertNull(FreeLegPose.of(af.copy(freeLegPose = FreeLegPose(30f, 30f, 7f, 69f))))
        assertNull(FreeLegPose.of(free(30f, 30f, 7f, 69f).copy(allFoursMode = false)))
        assertNull(FreeLegPose.of(free(30f, 30f, 7f, 69f).copy(vulvaRealism = JOINT_OFF.copy(freePose = true))))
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
        val p = FreeLegPose(20f, 90f, 10f, 80f)
        assertEquals(0.5f, p.blend, 1e-6f)
        assertEquals(0f, p.lift(-1f), 1e-6f)
        assertEquals(1f, p.lift(+1f), 1e-6f)
        assertEquals(0f, FreeLegPose(30f, 30f, 7f, 69f).blend, 0f)
        assertEquals(1f, FreeLegPose(82f, 82f, 7f, 69f).blend, 0f)
        // The mix of the point turned as the pelvis joint turns it on her back and her trunk on all fours (from the
        // point as drawn, so nothing is turned twice), from one point and rest point.
        val turn = PelvisJoint.angle(0.3f, -0.4f, -0.2f, free = true)
        val ty = -0.4f - PelvisJoint.PIVOT_Y; val tz = -0.2f - PelvisJoint.PIVOT_Z
        val a = floatArrayOf(0.3f, PelvisJoint.PIVOT_Y + kotlin.math.cos(turn) * ty - kotlin.math.sin(turn) * tz,
            PelvisJoint.PIVOT_Z + kotlin.math.sin(turn) * ty + kotlin.math.cos(turn) * tz)
        val b = PelvisJoint.allFoursTrunk(0.3f, -0.4f, -0.2f, 0.3f, -0.4f, -0.2f)
        val m = PelvisJoint.freePose(0.3f, -0.4f, -0.2f, 0.3f, -0.4f, -0.2f, 0.25f)
        for (k in 0..2) assertEquals(a[k] + 0.25f * (b[k] - a[k]), m[k], 1e-6f)
    }

    @Test
    fun atEightyTwoDegreesSheMatchesTheApprovedAllFoursAboveTheKnee() {
        val approved = shot(af)
        val posed = shot(free(82f, 82f, 7f, 69f))
        // The groove above the anus (FreePoseButtocks, step 4) is the one place she differs; it is checked on its own.
        fun inGroove(i: Int) = abs(approved.rest[3*i]) < 0.55f && approved.rest[3*i+1] > -0.85f && approved.rest[3*i+1] < 0.25f &&
            approved.rest[3*i+2] < -0.6f
        var worst = 0f
        for (i in 0 until approved.rest.size / 3) {
            val x = abs(approved.rest[3*i]); val y = approved.rest[3*i+1]
            if (x < 1.75f && y > -2.2f && y < 3.2f && !inGroove(i)) worst = max(worst, dist(approved.drawn, posed.drawn, i))
        }
        assertTrue("above the knee she is $worst from the approved all fours", worst <= 0.06f)
        // In the groove's area, against the same pose with the buttock shaping off: 5.6's drawn midline (rest |x| under
        // .04) by rest y, each within .03, and nothing there moves more than .33.
        FreePoseButtocks.closeAndSoften = false
        val off = try { shot(free(82f, 82f, 7f, 69f)) } finally { FreePoseButtocks.closeAndSoften = true }
        val ys = floatArrayOf(-0.46f, -0.38f, -0.30f, -0.22f, -0.14f, -0.06f, 0.02f, 0.10f)
        val expect = floatArrayOf(0.30f, 0.26f, 0.19f, 0.11f, 0.05f, 0.02f, 0.01f, 0.00f)
        for (k in ys.indices) {
            val mid = (0 until posed.rest.size / 3).filter { inGroove(it) && abs(posed.rest[3*it]) < 0.04f && abs(posed.rest[3*it+1] - ys[k]) < 0.04f }
            assertEquals("groove midline at rest y ${ys[k]}", expect[k], mid.map { dist(off.drawn, posed.drawn, it) }.average().toFloat(), 0.03f)
        }
        var most = 0f
        for (i in 0 until posed.rest.size / 3) if (inGroove(i)) most = max(most, dist(off.drawn, posed.drawn, i))
        assertTrue("the groove moves her $most", most <= 0.33f)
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
        var crease = 0; var sharp = 0; var creaseX = 0; var sharpX = 0
        for (e in edges.values) {
            if (e[1] < 0) continue
            fun inside(v: Int) = abs(sh.rest[3*v]) < xMax && sh.rest[3*v+1] >= y0 && sh.rest[3*v+1] <= y1
            if (!inside(e[2]) || !inside(e[3])) continue
            val atRest = angle(sh.rest, e) ?: continue
            val now = angle(sh.drawn, e) ?: continue
            val c = now > 30.0 && now - atRest > 15.0; val s = now > 70.0 && now - atRest > 30.0
            // These poses have no back bend, so drawn is already as posed before it.
            if (cleftOrContact(sh.rest, sh.drawn, e[2], e[3])) { if (c) creaseX++; if (s) sharpX++ }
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
            // Hips start at 12 ([FreeLegPose.HIP_MIN]); 20 is measured as before.
            // The last two numbers: the crack's floor and the cheeks in contact ([cleftOrContact]), 5.6's count with
            // the buttock shaping (FreePoseButtocks) closing the cheeks; their own ceiling by the same rule.
            // Where the blend is below 1 the counts are new with the pelvis note: the old ones were measured on the
            // drawing whose pelvis lost the joint's turn (the fault). These are 5.6's, with a free pose's own fade
            // (PelvisJoint.reach, free, its table share spread across her cheeks), and measured the same here. The old
            // counts, in order: 20 2/0 26/9, 30 1/0 23/9, 45 0/0 12/0, 56 23/0 1/0, 70 194/33 3/0, 20/90 36/0 12/3,
            // 20 out 2 7/0 29/9, 20/82 34/0 12/3, 20/60 3/0 11/3, 20 out 30 0/0 0/0, 82/20 45/0 13/5. Hips 82 and 90
            // (blend 1) keep theirs.
            Triple("hips 20", free(20f, 20f, 7f, 69f), intArrayOf(4, 0, 1, 0, 28, 9)),
            Triple("hips 30", free(30f, 30f, 7f, 69f), intArrayOf(4, 0, 1, 0, 24, 9)),
            Triple("hips 45", free(45f, 45f, 7f, 69f), intArrayOf(1, 0, 1, 0, 14, 0)),
            Triple("hips 56", free(56f, 56f, 7f, 69f), intArrayOf(50, 1, 1, 0, 2, 0)),
            Triple("hips 70", free(70f, 70f, 7f, 69f), intArrayOf(211, 42, 1, 0, 3, 0)),
            Triple("hips 82", free(82f, 82f, 7f, 69f), intArrayOf(369, 78, 41, 17, 4, 0)),
            Triple("hips 90", free(90f, 90f, 7f, 69f), intArrayOf(367, 79, 42, 17, 4, 0)),
            Triple("left 20, right 90, outward 10, knee 80", free(20f, 90f, 10f, 80f), intArrayOf(68, 1, 1, 0, 12, 4)),
            Triple("hips 20, outward 2, knee 5", free(20f, 20f, 2f, 5f), intArrayOf(7, 0, 1, 0, 30, 9)),
            // For these 5.6 gave the hips and trunk only (-1: the ankles are reported, not checked).
            Triple("left 20, right 82", free(20f, 82f, 7f, 69f), intArrayOf(82, 1, -1, -1, 14, 4)),
            Triple("left 20, right 60, knee 60", free(20f, 60f, 7f, 60f), intArrayOf(13, 0, -1, -1, 13, 3)),
            Triple("hips 20, outward 30, knee 30", free(20f, 20f, 30f, 30f), intArrayOf(5, 0, -1, -1, 4, 0)),
            // Measured here, not given by 5.6 (and the last two of hips 70 and 90).
            Triple("left 82, right 20, knee 20", free(82f, 20f, 7f, 20f), intArrayOf(79, 1, -1, -1, 12, 5))
        )
        val report = StringBuilder()
        var ok = true
        for ((name, s, c) in cases) {
            val sh = shot(s)
            val trunk = creases(sh)
            val ankles = creases(sh, -4.7f, -3.4f, Float.MAX_VALUE)
            val lim = intArrayOf(ceiling(c[0], false), ceiling(c[1], true),
                if (c[2] < 0) Int.MAX_VALUE else ceiling(c[2], false), if (c[3] < 0) Int.MAX_VALUE else ceiling(c[3], true),
                if (c[4] < 0) Int.MAX_VALUE else ceiling(c[4], false), if (c[5] < 0) Int.MAX_VALUE else ceiling(c[5], true))
            report.append("$name: hips and trunk ${trunk[0]}/${trunk[1]} (at most ${lim[0]}/${lim[1]}), " +
                "ankles ${ankles[0]}/${ankles[1]} (at most ${lim[2]}/${lim[3]}), " +
                "crack floor and cheeks in contact ${trunk[2]}/${trunk[3]} (at most ${lim[4]}/${lim[5]}). ")
            if (trunk[0] > lim[0] || trunk[1] > lim[1] || ankles[0] > lim[2] || ankles[1] > lim[3] || trunk[2] > lim[4] || trunk[3] > lim[5]) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    /**
     * 5.6's measure, which does not depend on which way her pelvis faces: in side view, how far [side]'s buttock stands
     * off the straight line from her upper thigh to her lower back. Her skin on that side resting at 0.4 < |x| < 1.0,
     * z < -0.15, facing back (rest nz < 0), not her arm; the line from the mean drawn (y, z) of the skin resting at y
     * -1.75 to -1.35 to that of y 1.3 to 1.9; the largest distance outside it (toward her back) of the skin resting at y
     * -1.2 to 1.2.
     */
    private fun buttockOut(sh: Shot, side: Float): Float {
        fun skin(i: Int) = sh.rest[3*i] * side > 0f && abs(sh.rest[3*i]) > 0.4f && abs(sh.rest[3*i]) < 1.0f &&
            sh.rest[3*i+2] < -0.15f && sh.restNz[i] < 0f && i !in sh.arm
        fun mean(y0: Float, y1: Float): FloatArray {
            var y = 0.0; var z = 0.0; var n = 0
            for (i in 0 until sh.rest.size / 3) if (skin(i) && sh.rest[3*i+1] in y0..y1) { y += sh.drawn[3*i+1]; z += sh.drawn[3*i+2]; n++ }
            return floatArrayOf((y / n).toFloat(), (z / n).toFloat())
        }
        val a = mean(-1.75f, -1.35f); val b = mean(1.3f, 1.9f)
        val dy = b[0] - a[0]; val dz = b[1] - a[1]; val l = sqrt(dy * dy + dz * dz)
        // Outward: the line's normal turned toward her back (-z at rest, where the line runs up her back along +y).
        val ny = dz / l; val nz = -dy / l
        var out = -Float.MAX_VALUE
        for (i in 0 until sh.rest.size / 3) if (skin(i) && sh.rest[3*i+1] in -1.2f..1.2f)
            out = maxOf(out, (sh.drawn[3*i+1] - a[0]) * ny + (sh.drawn[3*i+2] - a[1]) * nz)
        return out
    }

    @Test
    fun atLowHipBendsHerButtocksStayRound() {
        // 5.6's measure on both sides, at most 0.03 below 5.6's numbers (left, right). The measure and the numbers are new
        // with the pelvis note: the old measure sliced along a fixed axis, which the pelvis's turn rotates. Her pelvis
        // tucked as the joint tucks it flattens the line of her lower back and buttock a little (the approved real On
        // Back is 0.48 and 0.49).
        val cases = listOf(
            Triple("20/20", free(20f, 20f, 7f, 69f), 0.63f to 0.63f),
            Triple("30/30", free(30f, 30f, 7f, 69f), 0.71f to 0.71f),
            Triple("45/45", free(45f, 45f, 7f, 69f), 0.59f to 0.59f),
            Triple("56/56", free(56f, 56f, 7f, 69f), 0.61f to 0.61f),
            Triple("70/70", free(70f, 70f, 7f, 69f), 0.85f to 0.86f),
            Triple("82/82", free(82f, 82f, 7f, 69f), 1.16f to 1.17f),
            Triple("20/90, outward 10, knee 80", free(20f, 90f, 10f, 80f), 0.30f to 1.07f),
            Triple("20/20, outward 2, knee 5", free(20f, 20f, 2f, 5f), 0.63f to 0.63f),
            Triple("20/82", free(20f, 82f, 7f, 69f), 0.29f to 1.03f),
            Triple("20/60, knee 60", free(20f, 60f, 7f, 60f), 0.41f to 0.68f),
            Triple("20/20, outward 30, knee 30", free(20f, 20f, 30f, 30f), 0.65f to 0.65f),
            Triple("82/20, knee 20", free(82f, 20f, 7f, 20f), 1.02f to 0.29f)
        )
        val report = StringBuilder()
        var ok = true
        for ((name, s, expect) in cases) {
            val sh = shot(s)
            val l = buttockOut(sh, -1f); val r = buttockOut(sh, 1f)
            report.append(String.format("%s: %.2f / %.2f (at least %.2f / %.2f). ", name, l, r, expect.first - 0.03f, expect.second - 0.03f))
            if (l < expect.first - 0.03f || r < expect.second - 0.03f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun aHipAskedForBelowTwelveComesOutAtTwelve() {
        // However the pose is built: the constructor, copy (the sliders, saved or restored state).
        assertEquals(FreeLegPose(12f, 12f, 7f, 69f), FreeLegPose(0f, 5f, 7f, 69f))
        assertEquals(12f, FreeLegPose().copy(leftHipDeg = -10f).leftHipDeg, 0f)
        assertEquals(12f, FreeLegPose(82f, 8f).rightHipDeg, 0f)
        assertEquals(82f, FreeLegPose(82f, 8f).leftHipDeg, 0f)
        assertEquals(12f, FreeLegPose.HIP_MIN, 0f)
        // And she is drawn the same.
        for ((asked, at) in listOf(free(0f, 5f, 7f, 69f) to free(12f, 12f, 7f, 69f), free(4f, 82f, 7f, 69f) to free(12f, 82f, 7f, 69f))) {
            val a = shot(asked); val b = shot(at)
            assertTrue(a.upload.contentEquals(b.upload))
            assertTrue(a.drawn.contentEquals(b.drawn))
            assertTrue(a.patchDrawn.contentEquals(b.patchDrawn))
        }
    }

    /**
     * The groove between buttock and thigh on [side], on the surface itself (5.6): her body's triangles with every
     * corner on that side, resting above y -2.4 and not on her arms, cut by the planes drawn |x| = .5, .6 ... 1.3. Along
     * each cut, the lowest z at every drawn y from -2.4 to .8 (step .05), interpolated along the cut's segments (a y with
     * no surface is skipped); a y's dip is its z less the higher of the lowest z above it and below it. The largest dip.
     * (Slicing loose vertices instead measured the spacing of the vertices on a rounder cheek.)
     */
    private fun groove(sh: Shot, side: Float): Float {
        val t = sh.tris
        val tris = (0 until t.size / 3).filter { f -> (0..2).all { k -> val v = t[3*f+k]
            sh.rest[3*v] * side > 0f && sh.rest[3*v+1] > -2.4f && v !in sh.arm } }
        var best = 0f
        for (c in 5..13) {
            val cx = c / 10f
            val low = HashMap<Int, Float>()
            for (f in tris) {
                val ys = FloatArray(2); val zs = FloatArray(2); var m = 0
                for (k in 0..2) {
                    val a = t[3*f+k]; val b = t[3*f+(k+1)%3]
                    val da = side * sh.drawn[3*a] - cx; val db = side * sh.drawn[3*b] - cx
                    if ((da <= 0f) == (db <= 0f) || m == 2) continue
                    val u = da / (da - db)
                    ys[m] = sh.drawn[3*a+1] + u * (sh.drawn[3*b+1] - sh.drawn[3*a+1])
                    zs[m] = sh.drawn[3*a+2] + u * (sh.drawn[3*b+2] - sh.drawn[3*a+2]); m++
                }
                if (m < 2) continue
                val y0 = min(ys[0], ys[1]); val y1 = max(ys[0], ys[1])
                for (g in max(0, ceil((y0 + 2.4f) / 0.05f - 1e-4f).toInt())..min(64, floor((y1 + 2.4f) / 0.05f + 1e-4f).toInt())) {
                    val y = -2.4f + g * 0.05f
                    val z = if (y1 - y0 < 1e-6f) min(zs[0], zs[1]) else zs[0] + (y - ys[0]) / (ys[1] - ys[0]) * (zs[1] - zs[0])
                    low[g] = min(low[g] ?: Float.MAX_VALUE, z)
                }
            }
            val gs = low.keys.sorted()
            for (q in 1 until gs.size - 1) {
                val above = gs.subList(q + 1, gs.size).minOf { low[it]!! }
                val below = gs.subList(0, q).minOf { low[it]!! }
                best = max(best, low[gs[q]]!! - max(above, below))
            }
        }
        return best
    }

    @Test
    fun noGrooveBetweenButtockAndThigh() {
        // On either side, at most .008 (5.6, on the surface: 20/20 .003, 20/60 .006, 12/12 .008; with no buttock
        // shaping .021, and with only its .20 rounding taken out .009).
        val cases = listOf(
            "20/20" to free(20f, 20f, 7f, 69f), "20/20, outward 2, knee 5" to free(20f, 20f, 2f, 5f),
            "20/20, outward 30, knee 30" to free(20f, 20f, 30f, 30f), "20/60, knee 60" to free(20f, 60f, 7f, 60f),
            "20/82" to free(20f, 82f, 7f, 69f), "20/90, outward 10, knee 80" to free(20f, 90f, 10f, 80f),
            "12/12" to free(12f, 12f, 7f, 69f)
        )
        val report = StringBuilder()
        var ok = true
        for ((name, s) in cases) {
            val sh = shot(s)
            val g = max(groove(sh, -1f), groove(sh, 1f))
            report.append(String.format("%s: %.3f. ", name, g))
            if (g > 0.008f) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun theRoundingIsPerSideAndGoneAtEightyTwo() {
        // Each hip lifts by its own bend; at 82 degrees the rounding is gone.
        val p = FreeLegPose(20f, 82f, 7f, 69f)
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
        for (left in listOf(20f, 45f, 90f)) for (right in listOf(20f, 45f, 90f)) for (out in listOf(2f, 45f)) for (knee in listOf(0f, 45f, 90f)) {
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
        for (h in listOf(20f, 30f, 56f, 82f)) {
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
        for (h in listOf(20f, 30f, 56f, 82f, 89f)) {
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
