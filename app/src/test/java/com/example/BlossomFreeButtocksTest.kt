package com.example

import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePoseButtocks
import com.example.ui.components.FreePosition
import com.example.ui.components.Ground
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Free pose buttocks ([FreePoseButtocks]). Below a hip bend of 82 the cheeks close and round, the middle above the crack
 * lifts with them, and below 20 the fold under each buttock is softened; with the hips bent a short groove carries the
 * crack a few centimetres above the anus and fades out slowly. Measured on the uploaded body skin against the same
 * pose with the shaping off (only its old 0.20 rounding), knee 3, outward 5, back straight unless named.
 */
class BlossomFreeButtocksTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private class S(val pos: FloatArray, val drawn: FloatArray, val rest: FloatArray, val tris: IntArray, val patch: FloatArray)

    companion object {
        private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
        private val shots = HashMap<Pair<FreeLegPose, Boolean>, S>()
        val P12 = FreeLegPose(12f, 12f, 5f, 3f)
        val P45 = FreeLegPose(45f, 45f, 5f, 3f)
        val P60 = FreeLegPose(60f, 60f, 5f, 3f)
        val P82 = FreeLegPose(82f, 82f, 5f, 3f)
        val ALL_FOURS = FreeLegPose()
        val ONE_UP = FreeLegPose(12f, 82f, 5f, 3f)
        val OUT20 = FreeLegPose(12f, 12f, 20f, 3f)
        val BACK12 = FreeLegPose(12f, 12f, 5f, 3f, position = FreePosition.ON_BACK)
    }

    private fun meshPos(m: DynamicGlMesh) = FloatArray(3 * m.vertexCount) { m.vertexBuffer.get((it / 3) * st + it % 3) }

    private fun shot(p: FreeLegPose, shape: Boolean): S = shots.getOrPut(p to shape) {
        FreePoseButtocks.closeAndSoften = shape
        try {
            val s = af.copy(freeLegPose = p)
            val sc = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }
            val f = FreeLegPose.of(s)!!
            val b = sc.blossomBodyMesh; val n = b.vertexCount; val sup = sc.freeSupport
            val rest = FloatArray(3 * n); val drawn = FloatArray(3 * n); val q = FloatArray(3)
            for (v in 0 until n) {
                rest[3*v] = sup.restX(v); rest[3*v+1] = sup.restY(v); rest[3*v+2] = sup.restZ(v)
                sup.drawnBody(f, v, q); for (k in 0..2) drawn[3*v+k] = q[k]
            }
            val ints = b.intIndexBuffer
            val tris = IntArray(b.indexCount) { k -> if (b.usesIntIndices) ints!!.get(k) else b.indexBuffer.get(k).toInt() and 0xFFFF }
            S(meshPos(b), drawn, rest, tris, meshPos(sc.blossomVulvaPatchMesh))
        } finally {
            FreePoseButtocks.closeAndSoften = true
        }
    }

    private fun edges(t: IntArray): Collection<IntArray> {
        val e = HashMap<Long, IntArray>(); var f = 0
        while (f * 3 + 2 < t.size) {
            for (k in 0..2) {
                val u = t[3*f+k]; val w = t[3*f+(k+1)%3]; val key = min(u, w).toLong() * 10000000L + max(u, w)
                val cur = e[key]; if (cur == null) e[key] = intArrayOf(f, -1, u, w) else if (cur[1] < 0) cur[1] = f
            }
            f++
        }
        return e.values
    }

    private fun faceNormal(p: FloatArray, t: IntArray, f: Int): FloatArray? {
        val a = t[3*f]; val b = t[3*f+1]; val c = t[3*f+2]
        val ux = p[3*b]-p[3*a]; val uy = p[3*b+1]-p[3*a+1]; val uz = p[3*b+2]-p[3*a+2]
        val wx = p[3*c]-p[3*a]; val wy = p[3*c+1]-p[3*a+1]; val wz = p[3*c+2]-p[3*a+2]
        val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz); return if (l < 1e-12f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    private fun dihedral(p: FloatArray, t: IntArray, e: IntArray): Float? {
        if (e[1] < 0) return null
        val a = faceNormal(p, t, e[0]) ?: return null; val b = faceNormal(p, t, e[1]) ?: return null
        return Math.toDegrees(acos((a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1f, 1f)).toDouble()).toFloat()
    }

    /** Skin facing back (rest z under -0.3) within 0.09 of rest y [y], by rest |x| in [lo, hi). */
    private fun band(s: S, y: Float, lo: Float, hi: Float) = (0 until s.pos.size / 3).filter {
        abs(s.rest[3*it+1] - y) <= 0.09f && s.rest[3*it+2] < -0.3f && abs(s.rest[3*it]) >= lo && abs(s.rest[3*it]) < hi
    }

    /** 5.6's crack depth: mean posed z of the middle (rest |x| under .07) minus the lowest posed z at |x| .15-1.1. */
    private fun depth(s: S, y: Float): Float {
        val mid = band(s, y, 0f, 0.07f); val side = band(s, y, 0.15f, 1.1f)
        return mid.map { s.pos[3*it+2] }.average().toFloat() - side.minOf { s.pos[3*it+2] }
    }

    /** 5.6's dent: mean posed z of the middle (rest |x| under .07) minus that at rest |x| .5-.9. Positive = sunk in. */
    private fun dent(s: S, y: Float): Float {
        val mid = band(s, y, 0f, 0.07f); val side = band(s, y, 0.5f, 0.9f)
        return mid.map { s.pos[3*it+2] }.average().toFloat() - side.map { s.pos[3*it+2] }.average().toFloat()
    }

    /** The crack's top: rest y where its depth falls through .09, in cm above the anus centre (rest y -0.86). */
    private fun crackTopCm(s: S): Float {
        var py = -0.5f; var pd = depth(s, py); var y = py + 0.02f
        while (y <= 1.6f) {
            val d = depth(s, y)
            if (pd >= 0.09f && d < 0.09f) return (py + (y - py) * (pd - 0.09f) / (pd - d) + 0.86f) * 10f
            py = y; pd = d; y += 0.02f
        }
        return Float.NaN
    }

    /** 5.6's fold turn: at drawn x = -[c], the largest rise of atan2(ny, -nz) going down within 0.5 (rear skin). */
    private fun foldTurn(s: S, c: Float): Float {
        val nn = FloatArray(s.pos.size)
        for (f in 0 until s.tris.size / 3) {
            val n = faceNormal(s.pos, s.tris, f) ?: continue
            for (k in 0..2) { val v = s.tris[3*f+k]; nn[3*v] += n[0]; nn[3*v+1] += n[1]; nn[3*v+2] += n[2] }
        }
        val ys = (5..23).map { -it / 10f }
        val phi = ys.map { y ->
            val idx = (0 until s.pos.size / 3).filter { abs(s.pos[3*it] + c) < 0.05f && abs(s.pos[3*it+1] - y) <= 0.07f }
            if (idx.isEmpty()) Float.NaN else {
                val zb = idx.minOf { s.pos[3*it+2] }
                idx.filter { s.pos[3*it+2] < zb + 0.15f }.map { Math.toDegrees(atan2(nn[3*it+1].toDouble(), -nn[3*it+2].toDouble())) }.average().toFloat()
            }
        }
        var best = 0f
        for (a in ys.indices) for (b in a + 1 until ys.size) {
            if (ys[a] - ys[b] > 0.5001f) break
            if (!phi[a].isNaN() && !phi[b].isNaN()) best = max(best, phi[b] - phi[a])
        }
        return best
    }

    /** 5.6's gap: at drawn y, twice the least |x| of skin within 0.03 of the rearmost z plus [d]. */
    private fun gap(s: S, y: Float, d: Float): Float {
        val idx = (0 until s.pos.size / 3).filter { abs(s.pos[3*it+1] - y) < 0.03f && abs(s.pos[3*it]) < 1.6f }
        val zb = idx.minOf { s.pos[3*it+2] }
        val sel = idx.filter { abs(s.pos[3*it+2] - (zb + d)) <= 0.03f }
        return if (sel.isEmpty()) Float.NaN else 2f * sel.minOf { abs(s.pos[3*it]) }
    }

    @Test
    fun thePatchTheAnusAndTheirSeamNeverMoveAndNothingFolds() {
        for (p in listOf(P12, ONE_UP, P45, ALL_FOURS, OUT20, BACK12)) {
            val a = shot(p, false); val b = shot(p, true)
            for (i in a.patch.indices) assertEquals("$p patch", a.patch[i], b.patch[i], 0f)
            val seam = HashSet<Int>()
            for (e in edges(a.tris)) if (e[1] < 0) for (v in intArrayOf(e[2], e[3]))
                if (a.rest[3*v+1] > -1.8f && a.rest[3*v+1] < 0.9f && abs(a.rest[3*v]) < 0.8f) seam.add(v)
            assertTrue(seam.size > 20)
            for (v in seam) for (k in 0..2) assertEquals("$p seam $v", a.pos[3*v+k], b.pos[3*v+k], 0f)
            fun crossed(s: S) = (0 until s.pos.size / 3).count { abs(s.rest[3*it]) > 0.01f && s.pos[3*it] * s.rest[3*it] < 0f }
            assertTrue("$p crosses the middle", crossed(b) <= crossed(a))
            for (f in 0 until a.tris.size / 3) {
                val na = faceNormal(a.pos, a.tris, f) ?: continue; val nb = faceNormal(b.pos, b.tris, f) ?: continue
                assertTrue("$p face $f turned over", na[0]*nb[0] + na[1]*nb[1] + na[2]*nb[2] >= 0f)
            }
            // Her hips are no wider or narrower: 0.02, and 0.025 with the legs out 20 (5.6: -.022 there is fine).
            fun halfWidth(s: S) = (0 until s.pos.size / 3).filter { s.pos[3*it+1] > -1.0f && s.pos[3*it+1] < 0.6f &&
                !PelvisJoint.isArm(s.rest[3*it], s.rest[3*it+1]) }.maxOf { abs(s.pos[3*it]) }
            assertEquals("$p hip half-width", halfWidth(a), halfWidth(b), if (p.outwardDeg > 10f) 0.025f else 0.02f)
        }
    }

    @Test
    fun onAllFoursOnlyTheGrooveMoves() {
        // At hips 82 only the groove above the anus acts: skin moves only within rest |x| .55, and the side outline
        // (along the table) drops at most .07 (the middle is her rearmost skin there).
        val a = shot(ALL_FOURS, false); val b = shot(ALL_FOURS, true)
        for (v in 0 until a.pos.size / 3) {
            var m = 0f; for (k in 0..2) m = max(m, abs(a.pos[3*v+k] - b.pos[3*v+k]))
            if (m > 1e-5f) assertTrue("vertex $v at rest |x| ${a.rest[3*v]} moved", abs(a.rest[3*v]) < 0.55f)
        }
        val g = Ground.ALL_FOURS
        fun outline(s: S): Map<Int, Float> {
            val m = HashMap<Int, Float>()
            for (v in 0 until s.pos.size / 3) {
                if (PelvisJoint.isArm(s.rest[3*v], s.rest[3*v+1])) continue
                val f = g.fwdX*s.drawn[3*v] + g.fwdY*s.drawn[3*v+1] + g.fwdZ*s.drawn[3*v+2]
                val u = g.upX*s.drawn[3*v] + g.upY*s.drawn[3*v+1] + g.upZ*s.drawn[3*v+2]
                val k = floor(f / 0.05f).toInt(); m[k] = max(m[k] ?: -99f, u)
            }
            return m
        }
        val oa = outline(a); val ob = outline(b)
        for ((k, v) in oa) { val w = ob[k] ?: continue; assertTrue("outline at ${k * 0.05f} moved ${v - w}", abs(v - w) <= 0.07f) }
    }

    @Test
    fun theCrackEndsAFewCentimetresAboveTheAnus() {
        // 5.6: top of the crack (depth .09) 8.0 cm above the anus centre standing, 7.4 at 45, 6.3 at 60, 5.3 on all
        // fours; with the shaping off it ran 15.4 standing and stopped at the anus on all fours.
        for ((p, cm) in listOf(P12 to 8.0f, P45 to 7.4f, P60 to 6.3f, ALL_FOURS to 5.3f))
            assertEquals("$p crack top", cm, crackTopCm(shot(p, true)), 0.4f)
        // Depth by rest y (-.5, -.3, -.1, .1), 5.6's table.
        val ys = floatArrayOf(-0.5f, -0.3f, -0.1f, 0.1f)
        for ((p, e) in listOf(P12 to floatArrayOf(0.66f, 0.27f, 0.12f, 0.02f), P45 to floatArrayOf(0.55f, 0.20f, 0.08f, 0.02f),
                P60 to floatArrayOf(0.46f, 0.14f, 0.04f, 0.01f), ALL_FOURS to floatArrayOf(0.37f, 0.08f, 0.01f, 0.00f)))
            for (k in ys.indices) assertEquals("$p depth at ${ys[k]}", e[k], depth(shot(p, true), ys[k]), 0.02f)
    }

    @Test
    fun noDentInHerLowerBack() {
        // Above the crack (rest y .2 to 2.0) the middle never sits deeper than the skin beside it, in any pose.
        for (p in listOf(P12, P45, P60, ALL_FOURS, ONE_UP, OUT20, BACK12)) {
            val b = shot(p, true); var y = 0.2f
            while (y <= 2.0f) { val d = dent(b, y); assertTrue("$p dent $d at rest y $y", d <= 0f); y += 0.05f }
        }
    }

    @Test
    fun theGrooveFadesOutWithoutACrease() {
        // 5.6's arc check: over body edges with both ends at rest |x| under .55, y -.42 to .4, z under -.6, the largest
        // rise in bend against the shaping off is at most 12 degrees along the mesh rows (|dy| under half |dx|), at
        // hips 82 and 60; the other edges there (not both on the middle) too, at hips 82.
        for (p in listOf(ALL_FOURS, P60)) {
            val a = shot(p, false); val b = shot(p, true); var row = 0f; var other = 0f
            for (e in edges(a.tris)) {
                val u = e[2]; val w = e[3]
                fun inside(v: Int) = abs(a.rest[3*v]) < 0.55f && a.rest[3*v+1] in -0.42f..0.4f && a.rest[3*v+2] < -0.6f
                if (!inside(u) || !inside(w)) continue
                val inc = (dihedral(b.pos, b.tris, e) ?: continue) - (dihedral(a.pos, a.tris, e) ?: continue)
                if (abs(a.rest[3*u+1] - a.rest[3*w+1]) < 0.5f * abs(a.rest[3*u] - a.rest[3*w])) row = max(row, inc)
                else if (!(abs(a.rest[3*u]) <= 0.05f && abs(a.rest[3*w]) <= 0.05f)) other = max(other, inc)
            }
            assertTrue("$p bend along the rows +$row", row <= 12f)
            if (p == ALL_FOURS) assertTrue("$p other bends +$other", other <= 12f)
        }
    }

    @Test
    fun noNewSharpEdgesWhereTheSkinShows() {
        // Over edges the shaping moved (more than .01) where the skin shows (posed |x| over .02), leaving out the
        // crack's own floor (both ends at rest |x| .05 or less): 5.6's sharpest edge per pose, and how many pass 30.
        val limits = listOf(Triple(P12, 32f, 1), Triple(ONE_UP, 31f, 1), Triple(P45, 40f, 1), Triple(P60, 33f, 1),
            Triple(ALL_FOURS, 22.5f, 0), Triple(OUT20, 37f, 3), Triple(BACK12, 34f, 2))
        for ((p, limit, over) in limits) {
            val a = shot(p, false); val b = shot(p, true); var sharpest = 0f; var count = 0
            for (e in edges(a.tris)) {
                val u = e[2]; val w = e[3]
                var mv = 0f
                for (k in 0..2) { mv = max(mv, abs(a.pos[3*u+k] - b.pos[3*u+k])); mv = max(mv, abs(a.pos[3*w+k] - b.pos[3*w+k])) }
                if (mv <= 0.01f || max(abs(b.pos[3*u]), abs(b.pos[3*w])) <= 0.02f) continue
                if (abs(a.rest[3*u]) <= 0.05f && abs(a.rest[3*w]) <= 0.05f) continue
                val d = dihedral(b.pos, b.tris, e) ?: continue
                sharpest = max(sharpest, d); if (d > 30f) count++
            }
            assertTrue("$p sharpest $sharpest", sharpest <= limit)
            assertTrue("$p $count edges over 30", count <= over)
        }
    }

    @Test
    fun atTwelveTheFoldSoftensAndTheCheeksClose() {
        val a = shot(P12, false); val b = shot(P12, true)
        // 5.6: fold turn at x .95 / 1.2 / 1.45 / 1.6 to 27/35/38/34 (10% over that allowed), never above before.
        val expect = floatArrayOf(27f, 35f, 38f, 34f)
        val before = listOf(0.95f, 1.2f, 1.45f, 1.6f).map { foldTurn(a, it) }
        val after = listOf(0.95f, 1.2f, 1.45f, 1.6f).map { foldTurn(b, it) }
        for (k in 0..3) assertTrue("fold turn before $before after $after", after[k] <= expect[k] * 1.1f && after[k] <= before[k])
        // The cheeks close toward the crack's floor: at drawn y -.2 / -.3 / -.5, gap .06 / .06 / .13 at depth .1 and
        // .00 / .03 / .06 at depth .2 (closed further than with the shaping off).
        for ((y, e) in listOf(-0.2f to floatArrayOf(0.06f, 0.00f), -0.3f to floatArrayOf(0.06f, 0.03f), -0.5f to floatArrayOf(0.13f, 0.06f))) {
            assertEquals("gap .1 at $y", e[0], gap(b, y, 0.1f), 0.03f)
            assertEquals("gap .2 at $y", e[1], gap(b, y, 0.2f), 0.03f)
            assertTrue("gap .1 at $y not closer than before", gap(b, y, 0.1f) <= gap(a, y, 0.1f))
        }
    }

    @Test
    fun theFoldKeptFromTwelveMatchesTheLiveOne() {
        // Below 20 the fold's offsets come from 12/12 ([FreePoseButtocks.fold12]); with her back bent or leaning they
        // stay within 0.005 of running the 120 rounds live.
        for (p in listOf(FreeLegPose(16f, 16f, 5f, 3f, 20f), FreeLegPose(16f, 16f, 5f, 3f, 0f, 20f), FreeLegPose(12f, 12f, 5f, 3f, 20f))) {
            val kept = shot(p, true)
            FreePoseButtocks.foldLive = true
            val live = try {
                val sc = VulvaAnatomySceneMesh().also { it.update(af.copy(freeLegPose = p), includeLithotomyBody = true) }
                meshPos(sc.blossomBodyMesh)
            } finally { FreePoseButtocks.foldLive = false }
            var worst = 0f
            for (i in kept.pos.indices) worst = max(worst, abs(kept.pos[i] - live[i]))
            assertTrue("$p kept vs live $worst", worst <= 0.005f)
        }
    }

    @Test
    fun theFirstUpdateLooksLikeEveryLaterOne() {
        // The first build rewrites the rest array the shaping reads; a seam setting does too. Either way the update
        // that does it already gives what every later update of the same pose gives.
        for (p in listOf(FreeLegPose(12f, 12f, 45f, 3f), FreeLegPose(16f, 16f, 5f, 3f, 20f))) {
            val s = af.copy(freeLegPose = p)
            val sc = VulvaAnatomySceneMesh()
            sc.update(s, includeLithotomyBody = true); val first = meshPos(sc.blossomBodyMesh)
            sc.update(s, includeLithotomyBody = true); val second = meshPos(sc.blossomBodyMesh)
            assertTrue("$p first update differs", first.contentEquals(second))
            val changed = s.copy(betaShortPerineum = !s.betaShortPerineum)
            sc.update(changed, includeLithotomyBody = true); val inPlace = meshPos(sc.blossomBodyMesh)
            sc.update(changed, includeLithotomyBody = true)
            assertTrue("$p update after a seam setting differs", inPlace.contentEquals(meshPos(sc.blossomBodyMesh)))
        }
    }
}
