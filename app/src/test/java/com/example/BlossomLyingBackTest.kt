package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeNeck
import com.example.ui.components.LyingBack
import com.example.ui.components.LyingBend
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Her lower back on her back ([LyingBend], the alpha's arch, lean and twist): her pelvis and legs stay exactly where
 * they are, her chest, arms and head go over the bed and not through it, and nothing of her folds.
 */
class BlossomLyingBackTest {
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val poses = buildList {
        for (a in listOf(-30f, -15f, 0f, 10f, 20f)) for (l in listOf(-20f, 0f, 20f)) for (t in listOf(-20f, 0f, 20f)) add(LyingBack(a, l, t))
    }.filterNot { it.straight }

    private companion object {
        val scene by lazy { VulvaAnatomySceneMesh().apply { update(APP_DEFAULTS, includeLithotomyBody = true) } }
    }

    private class Skin(val at: FloatArray, val restX: FloatArray, val restY: FloatArray)

    /** Her body's skin as it lies, and where each point rests. */
    private val body by lazy {
        val m = scene.blossomBodyMesh; val hole = scene.blossomBodyBindHoleData; val n = m.vertexCount
        Skin(FloatArray(3 * n) { m.vertexBuffer.get(it / 3 * st + it % 3) }, FloatArray(n) { hole[4 * it] * BlossomSdfBodyBuilder.PATCH_RX },
            FloatArray(n) { hole[4 * it + 1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y })
    }
    private val tris by lazy {
        val m = scene.blossomBodyMesh; val ints = m.intIndexBuffer
        IntArray(m.indexCount) { k -> if (m.usesIntIndices) ints!!.get(k) else m.indexBuffer.get(k).toInt() and 0xFFFF }
    }

    private fun drawnBody(b: LyingBend): FloatArray {
        val q = FloatArray(3); val out = FloatArray(body.at.size)
        for (i in body.restX.indices) {
            val o = 3 * i
            q[0] = body.at[o]; q[1] = body.at[o + 1]; q[2] = body.at[o + 2]
            b.neck?.draw(q[0], q[1], q[2], body.restX[i], q)
            b.draw(q[0], q[1], q[2], LyingBend.MODE_BODY, body.restX[i], body.restY[i], q)
            q.copyInto(out, o)
        }
        return out
    }

    private fun bed(y: Float) = BlossomBodyBuilder.mattressSurfaceZ(y)

    @Test
    fun straightThereIsNoBend() {
        assertNull(LyingBend.of(null))
        assertNull(LyingBend.of(LyingBack()))
        assertNotNull(LyingBend.of(LyingBack(leanDeg = 1f)))
    }

    /** Whatever the sliders say, nothing below her waist moves at all: her hips, legs and pelvis. */
    @Test
    fun belowHerWaistNothingMoves() {
        assertTrue(scene.blossomVulvaPatchMesh.maxY < LyingBend.Y0)
        for (p in poses) {
            val d = drawnBody(LyingBend.of(p)!!)
            for (i in body.restX.indices) {
                if (body.restY[i] > LyingBend.Y0 || PelvisJoint.isArm(body.restX[i], body.restY[i])) continue
                for (c in 0..2) assertEquals("$p", body.at[3 * i + c], d[3 * i + c], 1e-6f)
            }
        }
    }

    /** Each slider moves her chest the way it is named: hollow lifts her ribs, round curls her up, lean goes sideways, twist rolls. */
    @Test
    fun eachSliderMovesHerTheWayItSays() {
        fun at(p: LyingBack, x: Float, y: Float, z: Float) = FloatArray(3).also { LyingBend.of(p)!!.bend(x, y, z, it) }
        val ribs = at(LyingBack(archDeg = 20f), 0f, 2.6f, bed(2.6f))
        assertTrue("hollow: ribs ${ribs[2] - bed(2.6f)}", ribs[2] - bed(2.6f) in 0.2f..0.6f)
        val shoulders = at(LyingBack(archDeg = 20f), 0f, 4.4f, bed(4.4f))
        assertTrue("shoulders ${shoulders[2] - bed(shoulders[1])}", shoulders[2] - bed(shoulders[1]) in -0.15f..0.1f)
        val up = at(LyingBack(archDeg = -30f), 0f, 4.4f, bed(4.4f))
        assertTrue("round: ${up[2] - bed(4.4f)}", up[2] - bed(4.4f) > 0.8f)
        for (s in listOf(-1f, 1f)) {
            val over = at(LyingBack(leanDeg = 20f * s), 0f, 4.4f, -0.65f)
            assertTrue("lean $s: ${over[0]}", abs(over[0]) in 0.5f..1.1f)
            assertEquals("the other way the other side", -over[0], at(LyingBack(leanDeg = -20f * s), 0f, 4.4f, -0.65f)[0], 1e-4f)
            assertEquals("flat on the bed", -0.65f, over[2], 0.02f)
            val l = at(LyingBack(twistDeg = 20f * s), -1.3f, 4.2f, -1.2f)
            val r = at(LyingBack(twistDeg = 20f * s), 1.3f, 4.2f, -1.2f)
            assertTrue("twist $s: ${l[2]} ${r[2]}", abs(l[2] - r[2]) in 0.7f..1.1f)
        }
    }

    /** Lean and twist turn her chest the same way about as on all fours, where her pelvis turns under her chest. */
    @Test
    fun itTurnsAsOnAllFours() {
        val pose = com.example.ui.components.FreeLegPose(82f, 82f, archDeg = 8f, leanDeg = 12f, twistDeg = -6f).back!!
        // (Off her back a raised leg eases her twist: what is left of it.)
        val b = LyingBend.of(LyingBack(pose.arch, pose.lean, pose.twist))!!
        for ((a, c) in listOf(pose.nx to b.nx, pose.ny to b.ny, pose.nz to b.nz)) assertEquals(a, c, 1e-5f)
        // From her chest her pelvis turns by +angle; from her pelvis her chest by -angle.
        val o = FloatArray(3); val p = FloatArray(3)
        b.chest(0f, 0f, 0f, o); b.chest(0f, 1f, 0f, p)
        val a = -b.angle
        assertEquals("sideways", -b.nz * sin(a) + b.nx * b.ny * (1 - cos(a)), p[0] - o[0], 1e-5f)
        assertEquals("up", b.nx * sin(a) + b.nz * b.ny * (1 - cos(a)), p[2] - o[2], 1e-5f)
        val all = com.example.ui.components.FreeLegPose(82f, 82f, archDeg = 20f, leanDeg = 20f).back!!
        assertEquals("together held as on all fours", all.angle, LyingBend.of(LyingBack(20f, 20f))!!.angle, 1e-5f)
    }

    /** Her back sinks into the bed by no more than a body does, and her head no deeper into the pillow than it lies. */
    @Test
    fun sheLiesOnTheBedNotInIt() {
        val head = scene.blossomHeadMesh; val hn = head.vertexCount; val q = FloatArray(3)
        val report = StringBuilder(); var bad = 0
        for (p in poses) {
            val b = LyingBend.of(p)!!
            val d = drawnBody(b)
            var low = 9f
            for (i in body.restX.indices) {
                if (body.restY[i] < LyingBend.Y0 || PelvisJoint.isArm(body.restX[i], body.restY[i])) continue
                low = min(low, d[3 * i + 2] - bed(d[3 * i + 1]))
            }
            var headLow = 9f
            for (i in 0 until hn) {
                q[0] = head.vertexBuffer.get(i * st); q[1] = head.vertexBuffer.get(i * st + 1); q[2] = head.vertexBuffer.get(i * st + 2)
                b.neck?.draw(q[0], q[1], q[2], 0f, q)
                b.draw(q[0], q[1], q[2], LyingBend.MODE_DRAWN, 0f, 0f, q)
                headLow = min(headLow, q[2] - bed(q[1]))
            }
            if (low < -0.24f || headLow < 0.20f) { bad++; report.append("$p back %.3f head %.3f raise %.2f\n".format(low, headLow, b.raise)) }
        }
        assertEquals(report.toString(), 0, bad)
    }

    /** Leaning, twisting or hollowing her back she keeps lying: some of her upper back and her head stay down on the bed. */
    @Test
    fun sheKeepsLying() {
        val head = scene.blossomHeadMesh; val q = FloatArray(3)
        for (p in poses.filter { it.archDeg >= 0f }) {
            val b = LyingBend.of(p)!!
            val d = drawnBody(b)
            var low = 9f
            for (i in body.restX.indices) if (body.restY[i] in 3.4f..4.8f && abs(body.restX[i]) < 1.5f) low = min(low, d[3 * i + 2] - bed(d[3 * i + 1]))
            assertTrue("$p: her upper back is $low off the bed", low < 0.06f)
            var headLow = 9f
            for (i in 0 until head.vertexCount) {
                q[0] = head.vertexBuffer.get(i * st); q[1] = head.vertexBuffer.get(i * st + 1); q[2] = head.vertexBuffer.get(i * st + 2)
                b.neck?.draw(q[0], q[1], q[2], 0f, q)
                b.draw(q[0], q[1], q[2], LyingBend.MODE_DRAWN, 0f, 0f, q)
                headLow = min(headLow, q[2] - bed(q[1]))
            }
            assertTrue("$p: her head is $headLow off the bed (0.35 as she lies)", headLow < 0.50f)
        }
    }

    /** No triangle of her skin is turned over or crushed. */
    @Test
    fun nothingFolds() {
        fun normal(v: FloatArray, f: Int, out: FloatArray): Float {
            val a = 3 * tris[3 * f]; val b = 3 * tris[3 * f + 1]; val c = 3 * tris[3 * f + 2]
            val ux = v[b] - v[a]; val uy = v[b + 1] - v[a + 1]; val uz = v[b + 2] - v[a + 2]
            val wx = v[c] - v[a]; val wy = v[c + 1] - v[a + 1]; val wz = v[c + 2] - v[a + 2]
            out[0] = uy * wz - uz * wy; out[1] = uz * wx - ux * wz; out[2] = ux * wy - uy * wx
            return sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2])
        }
        val a = FloatArray(3); val b = FloatArray(3); val t = FloatArray(3)
        for (p in poses) {
            val bend = LyingBend.of(p)!!
            val d = drawnBody(bend)
            var over = 0; var crushed = 0; var stretched = 0
            for (f in 0 until tris.size / 3) {
                val i = tris[3 * f]
                if (body.restY[i] < 0.9f) continue
                val la = normal(body.at, f, a); val lb = normal(d, f, b)
                if (la < 1e-8f) continue
                // The triangle's own facing turned as its skin is.
                bend.drawNormal(body.at[3 * i], body.at[3 * i + 1], body.at[3 * i + 2], LyingBend.MODE_BODY, body.restX[i], body.restY[i],
                    a[0] / la, a[1] / la, a[2] / la, t)
                if (body.at[3 * i + 1] < FreeNeck.BASE_Y && (t[0] * b[0] + t[1] * b[1] + t[2] * b[2]) < 0f) over++
                if (lb < 0.25f * la) crushed++
                if (lb > 3f * la) stretched++
            }
            assertEquals("$p turned over", 0, over)
            assertEquals("$p crushed", 0, crushed)
            assertEquals("$p stretched", 0, stretched)
        }
    }

    /** One more degree on a slider never makes her jump. */
    @Test
    fun aDegreeMovesHerALittle() {
        var worst = 0f; var where = ""
        fun step(a: LyingBack, b: LyingBack) {
            val x = LyingBend.of(a); val y = LyingBend.of(b)
            val da = if (x == null) body.at else drawnBody(x); val db = if (y == null) body.at else drawnBody(y)
            var m = 0f
            for (i in da.indices) m = max(m, abs(da[i] - db[i]))
            if (m > worst) { worst = m; where = "$a to $b" }
        }
        for (v in -30 until 20) step(LyingBack(archDeg = v.toFloat()), LyingBack(archDeg = v + 1f))
        for (v in -20 until 20) {
            step(LyingBack(leanDeg = v.toFloat()), LyingBack(leanDeg = v + 1f))
            step(LyingBack(twistDeg = v.toFloat()), LyingBack(twistDeg = v + 1f))
            step(LyingBack(15f, v.toFloat(), 15f), LyingBack(15f, v + 1f, 15f))
        }
        assertTrue("$worst at $where", worst < 0.16f)
    }

    @Test
    fun mirroredSlidersMirrorHer() {
        val a = FloatArray(3); val b = FloatArray(3)
        for (p in poses) {
            val l = LyingBend.of(p)!!; val r = LyingBend.of(LyingBack(p.archDeg, -p.leanDeg, -p.twistDeg))!!
            for (y in listOf(0.5f, 1.5f, 2.6f, 3.6f, 5f)) for (x in listOf(-1.2f, 0f, 0.8f)) {
                l.bend(x, y, -0.4f, a); r.bend(-x, y, -0.4f, b)
                assertEquals(-a[0], b[0], 1e-4f); assertEquals(a[1], b[1], 1e-4f); assertEquals(a[2], b[2], 1e-4f)
            }
        }
    }

    /** A point as drawn is found back on her, whether it is on the bend or carried with her chest. */
    @Test
    fun itCanBeUndone() {
        val rnd = java.util.Random(5); val q = FloatArray(3); val w = FloatArray(3)
        for (p in poses) {
            val b = LyingBend.of(p)!!
            repeat(200) {
                val x = rnd.nextFloat() * 3f - 1.5f; val y = rnd.nextFloat() * 8f - 1f; val z = rnd.nextFloat() * 1.4f - 1.6f
                b.bend(x, y, z, q); b.unbend(q[0], q[1], q[2], w)
                assertEquals("$p $x $y $z", 0f, abs(w[0] - x) + abs(w[1] - y) + abs(w[2] - z), 2e-3f)
                b.chest(x, y, z, q); b.chestInverse(q[0], q[1], q[2], w)
                assertEquals("$p chest", 0f, abs(w[0] - x) + abs(w[1] - y) + abs(w[2] - z), 1e-4f)
                // Anywhere about her there is a point that is drawn there.
                b.unbend(x * 2f, y, z, w); b.bend(w[0], w[1], w[2], q)
                assertEquals("$p back at ${x * 2f} $y $z", 0f, abs(q[0] - x * 2f) + abs(q[1] - y) + abs(q[2] - z), 2e-3f)
            }
        }
    }

    /** The skin's facing as drawn is square to the skin as drawn. */
    @Test
    fun theFacingFollowsTheSkin() {
        val rnd = java.util.Random(7); val h = 1e-2f
        for (p in poses) {
            val b = LyingBend.of(p)!!
            repeat(60) {
                val y = 1.2f + rnd.nextFloat() * 3.4f; val x = rnd.nextFloat() * 2f - 1f; val z = rnd.nextFloat() * 1.3f - 1.5f
                val n = FloatArray(3) { rnd.nextFloat() - 0.5f }
                val l = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]); for (i in 0..2) n[i] /= l
                val u = if (abs(n[0]) < 0.8f) floatArrayOf(0f, n[2], -n[1]) else floatArrayOf(-n[2], 0f, n[0])
                val v = floatArrayOf(n[1] * u[2] - n[2] * u[1], n[2] * u[0] - n[0] * u[2], n[0] * u[1] - n[1] * u[0])
                val f = FloatArray(3); val g = FloatArray(3); val m = FloatArray(3)
                b.drawNormal(x, y, z, LyingBend.MODE_DRAWN, 0f, 0f, n[0], n[1], n[2], m)
                assertEquals(1f, sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]), 1e-4f)
                for (t in listOf(u, v)) {
                    b.bend(x + h * t[0], y + h * t[1], z + h * t[2], f); b.bend(x - h * t[0], y - h * t[1], z - h * t[2], g)
                    val d = FloatArray(3) { (f[it] - g[it]) / (2 * h) }
                    assertEquals("$p at $x $y $z", 0f, d[0] * m[0] + d[1] * m[1] + d[2] * m[2], 0.02f)
                }
            }
        }
    }

    /** The pillow and the bed's dents go with her head and back; the bed's edges and its foot end stay. */
    @Test
    fun theBedGoesWithHer() {
        val o = FloatArray(2); val q = FloatArray(3)
        for (p in poses) {
            val b = LyingBend.of(p)!!
            for (y in listOf(1.5f, 2.6f, 3.4f, 4.5f, 6.5f)) {
                b.bend(0f, y, LyingBend.PZ, q); b.bed(0f, y, o)
                val far = max(abs(q[0] - o[0]), abs(q[1] - o[1]))
                assertTrue("$p at $y: $far", far < 0.10f)
                for (x in listOf(-3f, -2.6f, 2.6f, 3f)) { b.bed(x, y, o); assertEquals("the edge keeps its line", x, o[0], 0f) }
            }
            for (x in listOf(-2f, 0f, 1f)) for (y in listOf(-7f, 0f, 1.08f, 8.55f)) { b.bed(x, y, o); assertEquals(x, o[0], 1e-6f); assertEquals(y, o[1], 1e-6f) }
        }
        // A little lean moves the pillow as one piece.
        val b = LyingBend.of(LyingBack(leanDeg = 8f))!!
        b.bed(0f, 6.5f, o); val by = o[0]
        for (x in listOf(-1.4f, 1.4f)) { b.bed(x, 6.5f, o); assertEquals(by, o[0] - x, 0.02f) }
    }

    /** The bed never folds over itself, and where it goes can be undone. */
    @Test
    fun theBedDoesNotFold() {
        val a = FloatArray(2); val b = FloatArray(2); val c = FloatArray(2); val h = 0.05f
        for (p in poses) {
            val l = LyingBend.of(p)!!
            var x = -2.9f
            while (x < 2.9f) {
                var y = 0.9f
                while (y < 8.5f) {
                    l.bed(x, y, a); l.bed(x + h, y, b); l.bed(x, y + h, c)
                    val area = ((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])) / (h * h)
                    assertTrue("$p at $x $y: $area", area > 0.2f)
                    l.bedBack(a[0], a[1], b)
                    assertEquals("$p at $x $y", 0f, abs(b[0] - x) + abs(b[1] - y), 4e-3f)
                    y += 0.31f
                }
                x += 0.23f
            }
        }
    }

    /** The vertex shader's lyingBack, line for line (its lines are pinned in BlossomSkinDetailShaderTest). */
    private fun shaderLyingBack(b: LyingBend, mode: Int, p: FloatArray, n: FloatArray, rx: Float, ry: Float) {
        val k = floatArrayOf(b.nx, b.ny, b.nz)
        fun grow(u: Float) = u * u * (3f - 2f * u)
        fun rot(v: FloatArray, a: Float): FloatArray {
            val c = cos(a); val s = sin(a); val d = (k[0]*v[0] + k[1]*v[1] + k[2]*v[2]) * (1f - c)
            return floatArrayOf(v[0]*c + (k[1]*v[2] - k[2]*v[1])*s + k[0]*d, v[1]*c + (k[2]*v[0] - k[0]*v[2])*s + k[1]*d,
                v[2]*c + (k[0]*v[1] - k[1]*v[0])*s + k[2]*d)
        }
        var by = p[1]
        var chest = mode > 6.5f
        if (mode < 5.5f) { by = min(by, ry); chest = ry > -0.6f && abs(rx) + 0.26f * ry > 2.10f }
        val u = if (chest) 1f else ((by - 1.08f) / 2.32f).coerceIn(0f, 1f)
        if (u <= 0f) return
        val hf = 0.5f * u
        var cx = 0f; var cy = 0f
        for ((x, g) in listOf(-0.9324695f to 0.1713245f, -0.6612094f to 0.3607616f, -0.2386192f to 0.4679139f,
                0.2386192f to 0.4679139f, 0.6612094f to 0.3607616f, 0.9324695f to 0.1713245f)) {
            val a = -b.angle * grow(hf * (x + 1f))
            cx += 2.32f * hf * g * cos(a); cy += 2.32f * hf * g * sin(a)
        }
        val q = (2.32f * u - cx) * k[1]
        val o = floatArrayOf(q * k[0] - cy * k[2], 1.08f + cx + q * k[1], -0.65f + cy * k[0] + q * k[2] + b.raise * grow(u))
        val v = floatArrayOf(p[0], p[1] - 1.08f - u * 2.32f, p[2] + 0.65f)
        val ar = -b.angle * grow(u)
        val r = rot(v, ar)
        for (i in 0..2) p[i] = o[i] + r[i]
        val slope = 6f * u * (1f - u) / 2.32f
        val e = rot(floatArrayOf(0f, 0f, b.raise * slope), -ar)
        val w = -b.angle * slope
        val a = floatArrayOf(w * (k[1]*v[2] - k[2]*v[1]) + e[0], w * (k[2]*v[0] - k[0]*v[2]) + e[1], w * (k[0]*v[1] - k[1]*v[0]) + e[2])
        val nn = rot(floatArrayOf(n[0] * (1f + a[1]), n[1] - n[0] * a[0] - n[2] * a[2], n[2] * (1f + a[1])), ar)
        val l = sqrt(nn[0] * nn[0] + nn[1] * nn[1] + nn[2] * nn[2])
        for (i in 0..2) n[i] = nn[i] / l
    }

    @Test
    fun theCpuMatchesTheShaderForPointsAndNormals() {
        val rnd = java.util.Random(3); val q = FloatArray(3); val qn = FloatArray(3)
        for (pose in listOf(LyingBack(20f, 10f, 10f), LyingBack(-30f, -15f, 15f), LyingBack(0f, 20f, 0f), LyingBack(0f, 0f, -20f))) {
            val b = LyingBend.of(pose)!!
            repeat(3000) {
                val x = rnd.nextFloat() * 4f - 2f; val y = rnd.nextFloat() * 10f - 3f; val z = rnd.nextFloat() * 3f - 1.5f
                val rx = x + rnd.nextFloat() * 0.6f - 0.3f; val ry = y + rnd.nextFloat() * 2f - 1f
                val n0 = FloatArray(3) { rnd.nextFloat() - 0.5f }
                val l = sqrt(n0[0] * n0[0] + n0[1] * n0[1] + n0[2] * n0[2]); for (i in 0..2) n0[i] /= l
                for (mode in 5..7) {
                    val p = floatArrayOf(x, y, z); val n = n0.copyOf()
                    shaderLyingBack(b, mode, p, n, rx, ry)
                    b.draw(x, y, z, mode, rx, ry, q)
                    b.drawNormal(x, y, z, mode, rx, ry, n0[0], n0[1], n0[2], qn)
                    for (i in 0..2) {
                        assertEquals("mode $mode point", q[i], p[i], 2e-4f)
                        assertEquals("mode $mode normal", qn[i], n[i], 3e-4f)
                    }
                }
            }
        }
    }

    /** What of the scene bends with her: her body, head, hair, breasts and hands and the bed; not her private parts or what is in them. */
    @Test
    fun everyMeshGoesItsOwnWay() {
        val m = scene
        fun mode(mesh: DynamicGlMesh, material: Float) = LyingBend.modeOf(m, mesh, material)
        assertEquals(LyingBend.MODE_BODY, mode(m.blossomBodyMesh, 0f))
        for (mesh in listOf(m.blossomVulvaPatchMesh, m.glansMesh, m.labiaHoodArchMesh, m.vaginalCanalMesh)) assertEquals(0, mode(mesh, 0f))
        for (material in listOf(8f, 10f, 11f, 12f, 13f)) assertEquals(0, mode(DynamicGlMesh(3, 3), material))
        for (mesh in listOf(m.blossomPalmsMesh, m.blossomHandsMesh)) assertEquals(LyingBend.MODE_CHEST, mode(mesh, 0f))
        assertEquals("nails", LyingBend.MODE_CHEST, mode(DynamicGlMesh(3, 3), 4f))
        assertEquals("the bed", LyingBend.MODE_BED, mode(m.examCushionMesh, 1f))
        assertEquals("her head", LyingBend.MODE_DRAWN, mode(m.blossomHeadMesh, 0f))
        for (material in listOf(2f, 3f, 5f, 6f, 7f, 9f)) assertEquals("eyes, hair, mouth, bra", LyingBend.MODE_DRAWN, mode(DynamicGlMesh(3, 3), material))
        // The rest of her skin is all up on her chest, or all down at her feet, which stay.
        for (mesh in m.blossomSkinMeshes) if (mode(mesh, 0f) == LyingBend.MODE_DRAWN) assertTrue("${mesh.minY}..${mesh.maxY}", mesh.minY > LyingBend.Y0 || mesh.maxY < LyingBend.Y0)
    }

    /** The shadow of an arm lies on the bed right under where the arm comes. */
    @Test
    fun anArmsShadowLiesUnderIt() {
        val o = FloatArray(3); val at = FloatArray(2); val q = FloatArray(3)
        for (p in poses) {
            val b = LyingBend.of(p)!!
            for (x in listOf(-2.2f, -1.2f, 2.3f)) for (y in listOf(0.5f, 2.3f, 4f)) for (z in listOf(-1.4f, 0f)) {
                b.chest(x, y, z, q); b.shadowOnBed(x, y, z, o); b.bed(o[0], o[1], at)
                assertEquals("$p", 0f, abs(at[0] - q[0]) + abs(at[1] - q[1]), 4e-3f)
                assertEquals("as high above it", q[2] - bed(q[1]), o[2] - bed(o[1]), 1e-4f)
            }
        }
    }

    /** She only lies so on her back. */
    @Test
    fun onAllFoursItIsNotHers() {
        val s = com.example.ui.components.VulvaDeformationState(lyingBack = LyingBack(archDeg = 10f))
        assertNotNull(LyingBend.of(s))
        assertNull(LyingBend.of(s.copy(allFoursMode = true)))
        assertNull(LyingBend.of(com.example.ui.components.VulvaDeformationState()))
    }
}
