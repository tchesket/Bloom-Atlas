package com.example

import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * A free pose keeps her pelvis where it belongs: one blend ([FreeLegPose.blend]) between the pelvis joint's turn on
 * her back ([PelvisJoint.onBack], without the mattress) and her trunk on all fours, so with her hips fairly straight
 * the vulva does not slide back to the front of her body.
 *
 * The pelvis turn is read as the turn in the y-z plane that best carries her pelvis's full-share skin (near the midline,
 * from the mons to the anus) from rest to where it is drawn. The real On Back with the joint and the real All Fours are
 * read the same way: they are the two ends.
 */
class BlossomFreePelvisTurnTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val joint = VulvaRealism.DEFAULT.copy(pelvisJoint = true)
    private val free = APP_DEFAULTS.copy(vulvaRealism = joint.copy(freePose = true), allFoursMode = true)

    private fun scene(s: VulvaDeformationState) = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }

    /** Her pelvis's full-share skin near the midline: the points the turn is read over. */
    private fun points(sc: VulvaAnatomySceneMesh): IntArray {
        val sup = sc.freeSupport
        return (0 until sc.blossomBodyMesh.vertexCount).filter { v ->
            val x = sup.restX(v); val y = sup.restY(v); val z = sup.restZ(v)
            abs(x) < 0.15f && y > -0.95f && y < 0.3f && z > -0.6f && PelvisJoint.reach(x, y, z) >= 0.999f
        }.toIntArray()
    }

    /** Degrees: the turn that best carries [rest] (y, z) onto [drawn] (y, z), toward her feet positive. */
    private fun fit(rest: FloatArray, drawn: FloatArray): Float {
        val n = rest.size / 3
        var ry = 0.0; var rz = 0.0; var dy = 0.0; var dz = 0.0
        for (i in 0 until n) { ry += rest[3*i+1]; rz += rest[3*i+2]; dy += drawn[3*i+1]; dz += drawn[3*i+2] }
        ry /= n; rz /= n; dy /= n; dz /= n
        var cross = 0.0; var dot = 0.0
        for (i in 0 until n) {
            val ay = rest[3*i+1] - ry; val az = rest[3*i+2] - rz; val by = drawn[3*i+1] - dy; val bz = drawn[3*i+2] - dz
            cross += ay * bz - az * by; dot += ay * by + az * bz
        }
        return Math.toDegrees(atan2(cross, dot)).toFloat()
    }

    /** The turn of [sc]'s pelvis, each point drawn by [draw] (vertex, out). */
    private fun turn(sc: VulvaAnatomySceneMesh, pts: IntArray, draw: (Int, FloatArray) -> Unit): Float {
        val sup = sc.freeSupport
        val rest = FloatArray(3 * pts.size); val drawn = FloatArray(3 * pts.size); val q = FloatArray(3)
        for ((i, v) in pts.withIndex()) {
            rest[3*i] = sup.restX(v); rest[3*i+1] = sup.restY(v); rest[3*i+2] = sup.restZ(v)
            draw(v, q); q.copyInto(drawn, 3 * i)
        }
        return fit(rest, drawn)
    }

    /** The real On Back with the joint and the real All Fours: the pelvis turn's two ends. */
    private val ends: Pair<Float, Float> by lazy {
        fun end(allFours: Boolean, pose: (FloatArray, FloatArray) -> FloatArray): Float {
            val sc = scene(APP_DEFAULTS.copy(vulvaRealism = joint, allFoursMode = allFours))
            val sup = sc.freeSupport; val b = sc.blossomBodyMesh.vertexBuffer
            return turn(sc, points(sc)) { v, out ->
                pose(floatArrayOf(b.get(v*st), b.get(v*st+1), b.get(v*st+2)), floatArrayOf(sup.restX(v), sup.restY(v), sup.restZ(v))).copyInto(out)
            }
        }
        end(false) { p, r -> PelvisJoint.onBack(p[0], p[1], p[2], r[0], r[1], r[2]) } to
            end(true) { p, r -> PelvisJoint.allFoursTrunk(p[0], p[1], p[2], r[0], r[1], r[2]) }
    }

    private fun freeTurn(sc: VulvaAnatomySceneMesh, p: FreeLegPose): Float {
        val s = free.copy(freeLegPose = p)
        sc.update(s, includeLithotomyBody = true)
        val f = FreeLegPose.of(s)!!
        return turn(sc, points(sc)) { v, out -> sc.freeSupport.drawnBody(f, v, out) }
    }

    private fun bare(p: FreeLegPose, left: Float, right: Float) =
        p.copy(leftHipDeg = left, rightHipDeg = right, archDeg = 0f, leanDeg = 0f, twistDeg = 0f)

    private val positions = FreePosition.values().filter { it != FreePosition.ALL_FOURS }

    @Test
    fun theBlendStartsFromTheJointsTurnWithoutTheMattress() {
        // At blend 0 a point is where the pelvis joint turns it on her back ([PelvisJoint.onBack]), except that a free
        // pose has no mattress: nothing is held at its top.
        // The grid is fine just above the mattress top (z -1.14), where on her back the mattress holds a point.
        var clamped = 0
        val ys = (-12..3).map { it * 0.1f } + (-130..-100).map { it * 0.01f }
        val zs = (-14..1).map { it * 0.1f } + (-116..-108).map { it * 0.01f }
        for (x in listOf(0f, 0.3f)) for (y in ys) for (z in zs) {
            val a = PelvisJoint.angle(x, y, z, free = true)
            val dy = y - PelvisJoint.PIVOT_Y; val dz = z - PelvisJoint.PIVOT_Z
            val ey = PelvisJoint.PIVOT_Y + kotlin.math.cos(a) * dy - kotlin.math.sin(a) * dz
            val ez = PelvisJoint.PIVOT_Z + kotlin.math.sin(a) * dy + kotlin.math.cos(a) * dz
            val p = PelvisJoint.freePose(x, y, z, x, y, z, 0f)
            assertTrue("($x, $y, $z): ${p.toList()} vs ($x, $ey, $ez)", abs(p[0] - x) < 1e-5f && abs(p[1] - ey) < 1e-5f && abs(p[2] - ez) < 1e-5f)
            if (abs(PelvisJoint.onBack(x, y, z)[2] - ez) > 1e-4f) clamped++
        }
        assertTrue("the grid reaches below the mattress", clamped > 0)
    }

    @Test
    fun theEndsAreTheRealOnBackAndAllFours() {
        val (onBack, allFours) = ends
        assertTrue("On Back $onBack", abs(onBack - 40f) < 0.5f)
        assertTrue("All Fours $allFours", allFours > 54f && allFours < 60f)
    }

    /** The hip bends a position is tested at: its slider's range (sitting 90 to 120, the others 12 to 90). */
    private fun hips(pos: FreePosition) =
        if (pos == FreePosition.SITTING) listOf(90f, 96f, 102f, 108f, 114f, 120f) else listOf(12f, 30f, 45f, 60f, 75f, 90f)

    /**
     * 5.6's limits: the turn is never below 39 or above the real All Fours' plus 1, and never drops as her hips bend,
     * except by up to 2 degrees from 12 to 30: there her leg rig alone turns the skin back a little (as it did before the
     * pelvis kept the joint's turn), while the blend has not begun.
     */
    private val lowest = 39f
    private val dipFrom12To30 = 2f

    @Test
    fun herPelvisTurnsBetweenOnBackAndAllFoursAndNeverBackAsHerHipsBend() {
        // For every free position, both hips over its slider's range, no back sliders.
        val (lo, hi) = ends
        val report = StringBuilder("On Back %.2f, All Fours %.2f\n".format(lo, hi))
        var ok = true
        for (pos in positions) {
            val sc = scene(free.copy(freeLegPose = pos.start()))
            var last = -1e9f
            report.append(pos.name)
            for (h in hips(pos)) {
                val t = freeTurn(sc, bare(pos.start(), h, h))
                report.append(" %.0f:%.2f".format(h, t))
                val dip = if (h <= 30f) dipFrom12To30 else 0.05f
                if (t < lowest || t > hi + 1f || t < last - dip) { ok = false; report.append("!") }
                last = t
            }
            report.append("\n")
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun oneHipStraightAndTheOtherBentStaysBetweenTheEnds() {
        val (lo, hi) = ends
        val report = StringBuilder("On Back %.2f, All Fours %.2f\n".format(lo, hi))
        var ok = true
        for (pos in positions) {
            val sc = scene(free.copy(freeLegPose = pos.start()))
            val (a, b) = hips(pos).first() to hips(pos).last()
            for ((l, r) in listOf(a to b, b to a)) {
                val t = freeTurn(sc, bare(pos.start(), l, r))
                report.append("${pos.name} $l/$r: %.2f\n".format(t))
                if (t < lowest || t > hi + 1f) ok = false
            }
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun aDegreeOfHipMovesNoPelvisPointFar() {
        // Moving a hip slider 1 degree never moves a point of her pelvis more than .05. Sitting is measured over its range
        // (90 to 120) and reported, not held to it (5.6: .05 for the other positions).
        // Her pelvis: skin with at least half the turn ([PelvisJoint.reach], free); skin with less is her upper thighs,
        // carried by the leg itself.
        val report = StringBuilder()
        var worst = 0f
        for (pos in listOf(FreePosition.KNEELING_UP, FreePosition.ON_SIDE, FreePosition.SITTING)) {
            val sc = scene(free.copy(freeLegPose = pos.start()))
            val sup = sc.freeSupport
            val pelvis = (0 until sc.blossomBodyMesh.vertexCount).filter { v ->
                PelvisJoint.reach(sup.restX(v), sup.restY(v), sup.restZ(v), free = true) >= 0.5f }.toIntArray()
            fun drawn(p: FreeLegPose): FloatArray {
                val s = free.copy(freeLegPose = p)
                sc.update(s, includeLithotomyBody = true)
                val f = FreeLegPose.of(s)!!
                val out = FloatArray(3 * pelvis.size); val q = FloatArray(3)
                for ((i, v) in pelvis.withIndex()) { sup.drawnBody(f, v, q); q.copyInto(out, 3 * i) }
                return out
            }
            val steps = if (pos == FreePosition.SITTING) listOf(90f, 95f, 100f, 105f, 110f, 115f, 119f)
                else listOf(12f, 30f, 38f, 46f, 52f, 56f, 60f, 66f, 74f, 81f, 89f)
            for (side in listOf(-1f, 1f)) for (h in steps) {
                val other = pos.start().leftHipDeg
                fun pose(d: Float) = if (side < 0f) bare(pos.start(), d, other) else bare(pos.start(), other, d)
                val a = drawn(pose(h)); val b = drawn(pose(h + 1f))
                var m = 0f
                for (i in pelvis.indices) {
                    val dx = b[3*i] - a[3*i]; val dy = b[3*i+1] - a[3*i+1]; val dz = b[3*i+2] - a[3*i+2]
                    m = maxOf(m, sqrt(dx*dx + dy*dy + dz*dz))
                }
                if (pos == FreePosition.SITTING) { if (m > 0.05f) report.append("(sitting, reported) side $side $h->${h + 1}: %.3f\n".format(m)); continue }
                if (m > worst) worst = m
                if (m > 0.05f) report.append("${pos.name} side $side $h->${h + 1}: %.3f\n".format(m))
            }
        }
        assertTrue("worst %.3f\n$report".format(worst), worst <= 0.05f)
    }

    /** Triangles of [tris] that are flipped in [p] against [ref], and the longest edge of [p] over its length in [ref]. */
    private class Mesh(val tris: IntArray, val keep: BooleanArray)

    private fun normal(p: FloatArray, a: Int, b: Int, c: Int): FloatArray {
        val ux = p[3*b]-p[3*a]; val uy = p[3*b+1]-p[3*a+1]; val uz = p[3*b+2]-p[3*a+2]
        val vx = p[3*c]-p[3*a]; val vy = p[3*c+1]-p[3*a+1]; val vz = p[3*c+2]-p[3*a+2]
        val nx = uy*vz-uz*vy; val ny = uz*vx-ux*vz; val nz = ux*vy-uy*vx
        val l = sqrt(nx*nx+ny*ny+nz*nz)
        return if (l < 1e-12f) floatArrayOf(0f, 0f, 0f) else floatArrayOf(nx/l, ny/l, nz/l)
    }

    private fun len(p: FloatArray, a: Int, b: Int): Float {
        val dx = p[3*b]-p[3*a]; val dy = p[3*b+1]-p[3*a+1]; val dz = p[3*b+2]-p[3*a+2]
        return sqrt(dx*dx+dy*dy+dz*dz)
    }

    /** Where her thighs, buttocks and lower back meet her pelvis: triangles with every corner on some share of the turn. */
    private fun junction(sc: VulvaAnatomySceneMesh): Mesh {
        val sup = sc.freeSupport; val body = sc.blossomBodyMesh
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) ints!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
        fun near(v: Int) = abs(sup.restX(v)) < 1.75f && sup.restY(v) > -2.4f && sup.restY(v) < 1.6f &&
            PelvisJoint.reach(sup.restX(v), sup.restY(v), sup.restZ(v), free = true) > 0f
        return Mesh(tris, BooleanArray(tris.size / 3) { t -> near(tris[3*t]) && near(tris[3*t+1]) && near(tris[3*t+2]) })
    }

    private fun flipped(m: Mesh, ref: FloatArray, p: FloatArray, t: Int): Boolean {
        val a = m.tris[3*t]; val b = m.tris[3*t+1]; val c = m.tris[3*t+2]
        val n0 = normal(ref, a, b, c); val n1 = normal(p, a, b, c)
        return n0[0]*n1[0] + n0[1]*n1[1] + n0[2]*n1[2] < 0f
    }

    private fun stretch(m: Mesh, ref: FloatArray, p: FloatArray): Float {
        var worst = 0f
        for (t in m.keep.indices) if (m.keep[t]) for (e in 0..2) {
            val u = m.tris[3*t+e]; val w = m.tris[3*t+(e+1)%3]
            worst = maxOf(worst, len(p, u, w) / maxOf(len(ref, u, w), 1e-6f))
        }
        return worst
    }

    @Test
    fun theThighsButtocksAndLowerBackMeetHerPelvisWithoutTearsOrFlips() {
        // The real On Back with the joint: how far its turn stretches her skin against her uploaded skin, and which
        // triangles it turns over.
        val onBackFlips = HashSet<Int>()
        val onBack = run {
            val sc = scene(APP_DEFAULTS.copy(vulvaRealism = joint, allFoursMode = false))
            val sup = sc.freeSupport; val body = sc.blossomBodyMesh; val n = body.vertexCount
            val up = FloatArray(3*n); val dr = FloatArray(3*n)
            for (v in 0 until n) {
                for (k in 0..2) up[3*v+k] = body.vertexBuffer.get(v*st+k)
                PelvisJoint.onBack(up[3*v], up[3*v+1], up[3*v+2], sup.restX(v), sup.restY(v), sup.restZ(v)).copyInto(dr, 3*v)
            }
            val m = junction(sc)
            for (t in m.keep.indices) if (m.keep[t] && flipped(m, up, dr, t)) onBackFlips.add(t)
            stretch(m, up, dr)
        }
        // In a free pose: the turned end ([PelvisJoint.freePose] at 0) turns over no triangle against her uploaded skin
        // that the real On Back does not (5.6: standing, lying flat and on her side with the legs close, outward 5,
        // turned over some in the groin crease before the free fade) and stretches it no more than the real On Back
        // does; the blend turns over no triangle that neither end turns over (no edge can be longer than at both ends).
        val report = StringBuilder("On Back stretch %.2f\n".format(onBack))
        var ok = true
        for (pos in positions) for ((l, r) in if (pos == FreePosition.SITTING) listOf(90f to 90f, 105f to 105f, 120f to 120f, 90f to 120f)
                else listOf(12f to 12f, 30f to 30f, 45f to 45f, 70f to 70f, 12f to 90f)) {
            val sc = scene(free.copy(freeLegPose = pos.start()))
            val s = free.copy(freeLegPose = bare(pos.start(), l, r))
            sc.update(s, includeLithotomyBody = true)
            val f = FreeLegPose.of(s)!!
            val sup = sc.freeSupport; val body = sc.blossomBodyMesh; val n = body.vertexCount
            val up = FloatArray(3*n); val turned = FloatArray(3*n); val allFours = FloatArray(3*n); val dr = FloatArray(3*n)
            for (v in 0 until n) {
                for (k in 0..2) up[3*v+k] = body.vertexBuffer.get(v*st+k)
                val rx = sup.restX(v); val ry = sup.restY(v); val rz = sup.restZ(v)
                PelvisJoint.freePose(up[3*v], up[3*v+1], up[3*v+2], rx, ry, rz, 0f).copyInto(turned, 3*v)
                PelvisJoint.freePose(up[3*v], up[3*v+1], up[3*v+2], rx, ry, rz, 1f).copyInto(allFours, 3*v)
                PelvisJoint.freePose(up[3*v], up[3*v+1], up[3*v+2], rx, ry, rz, f.blend).copyInto(dr, 3*v)
            }
            val m = junction(sc)
            var turnedFlips = 0; var newFlips = 0
            for (t in m.keep.indices) if (m.keep[t]) {
                if (flipped(m, up, turned, t) && t !in onBackFlips) turnedFlips++
                if (flipped(m, up, dr, t) && !flipped(m, up, turned, t) && !flipped(m, up, allFours, t)) newFlips++
            }
            // The stretch is held where the turned end is what is drawn (blend 0); with her hips bent it weighs little.
            val turnedStretch = stretch(m, up, turned)
            report.append("${pos.name} $l/$r (blend %.2f): turned end flips the On Back has not $turnedFlips, stretch %.2f; flips only in the blend $newFlips\n".format(f.blend, turnedStretch))
            if (turnedFlips > 0 || newFlips > 0 || (f.blend == 0f && turnedStretch > onBack + 0.05f)) ok = false
        }
        assertTrue(report.toString(), ok)
    }
}
