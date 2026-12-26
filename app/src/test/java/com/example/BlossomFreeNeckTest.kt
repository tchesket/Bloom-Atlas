package com.example

import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.FreeRoll
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * A free pose's neck: lying down her head rests on the ground (or, too far from it, hangs toward it as far as a neck
 * goes), moving as one piece on a smoothly bent neck; upright and on all fours nothing changes.
 */
class BlossomFreeNeckTest {
    private val base = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true,
        betaV84CraniofacialSdf = true) // the head the app shows
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private class Shot(val scene: VulvaAnatomySceneMesh, val pose: FreeLegPose)

    private fun shot(p: FreeLegPose, pitch: Float = 0f, turn: Float = 0f, olderHead: Boolean = false): Shot {
        val s = base.copy(freeLegPose = p, headPitch = pitch, headTurn = turn, betaV84CraniofacialSdf = !olderHead)
        val sc = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }
        return Shot(sc, FreeLegPose.of(s)!!)
    }

    /** Her head, hair, eyes and mouth as drawn. */
    private fun drawn(sh: Shot, mesh: DynamicGlMesh, bent: Boolean = true): FloatArray {
        val q = FloatArray(3)
        val out = FloatArray(3 * mesh.vertexCount)
        for (v in 0 until mesh.vertexCount) {
            for (a in 0..2) q[a] = mesh.vertexBuffer.get(v * st + a)
            if (bent) sh.pose.neck?.draw(q[0], q[1], q[2], 0f, q)
            q.copyInto(out, 3 * v)
        }
        return out
    }

    private fun lowest(sh: Shot, p: FloatArray): Float {
        var lo = Float.MAX_VALUE
        for (v in 0 until p.size / 3) lo = minOf(lo, sh.pose.ground.clear(p[3 * v], p[3 * v + 1], p[3 * v + 2]))
        return lo
    }

    private val lying = mapOf(
        "on her back" to FreePosition.ON_BACK.start(),
        "on her back, arch 10" to FreePosition.ON_BACK.start().copy(archDeg = 10f),
        "on her back, arch 20" to FreePosition.ON_BACK.start().copy(archDeg = 20f),
        "on her back, twist 10" to FreePosition.ON_BACK.start().copy(twistDeg = 10f),
        "lying flat" to FreePosition.LYING_FLAT.start(),
        "lying flat, arch 0" to FreePosition.LYING_FLAT.start().copy(archDeg = 0f),
    )

    @Test
    fun lyingDownHerHeadRestsOnTheGround() {
        restsOnTheGround(lying, olderHead = false)
    }

    @Test
    fun theOlderHeadRestsOnTheGroundToo() {
        restsOnTheGround(lying.filterKeys { "arch" !in it }, olderHead = true)
    }

    private fun restsOnTheGround(poses: Map<String, FreeLegPose>, olderHead: Boolean) {
        val off = poses.mapNotNull { (name, p) ->
            val sh = shot(p, olderHead = olderHead)
            val c = lowest(sh, drawn(sh, sh.scene.blossomHeadMesh))
            if (c in -0.03f..0.12f) null else "$name: %.2f above the ground".format(c)
        }
        assertTrue(off.joinToString("; "), off.isEmpty())
    }

    @Test
    fun tooFarFromTheGroundHerHeadHangsTowardIt() {
        val off = listOf(
            "on her back, rounded" to FreePosition.ON_BACK.start().copy(archDeg = -30f),
            "on her side" to FreePosition.ON_SIDE.start(),
        ).mapNotNull { (name, p) ->
            val sh = shot(p)
            val m = sh.scene.blossomHeadMesh
            val before = lowest(sh, drawn(sh, m, bent = false))
            val after = lowest(sh, drawn(sh, m))
            if (after < before - 0.3f && after > -0.03f) null else "$name: %.2f above the ground, in line %.2f".format(after, before)
        }
        assertTrue(off.joinToString("; "), off.isEmpty())
    }

    @Test
    fun herHeadMovesAsOnePiece() {
        val level = faceBends(0f)
        assertTrue("her face bends by $level", level <= 0.01f)
        // Nodding all the way her chin dips onto her throat, and gives a little with it.
        val nodding = faceBends(1f)
        assertTrue("nodding, her chin bends by $nodding", nodding <= 0.05f)
    }

    /** How much the distances across her head and face change, her head turned and nodded by [pitch]. */
    private fun faceBends(pitch: Float): Float {
        val sh = shot(FreePosition.ON_SIDE.start(), pitch = pitch, turn = 0.6f)
        val m = sh.scene.blossomHeadMesh
        val w = sh.scene.blossomHeadRigCache.headCervicalRotWeights
        val a = drawn(sh, m, bent = false); val b = drawn(sh, m)
        val rigid = (0 until m.vertexCount).filter { w[it] >= 0.9999f }
        fun d(p: FloatArray, i: Int, j: Int): Float {
            val x = p[3*i]-p[3*j]; val y = p[3*i+1]-p[3*j+1]; val z = p[3*i+2]-p[3*j+2]
            return sqrt(x*x + y*y + z*z)
        }
        var worst = 0f
        // Against the top of her head and one point on each side of it.
        val top = rigid.maxByOrNull { a[3*it+1] }!!; val left = rigid.minByOrNull { a[3*it] }!!; val front = rigid.maxByOrNull { a[3*it+2] }!!
        for (i in rigid) for (j in intArrayOf(top, left, front)) worst = maxOf(worst, abs(d(a, i, j) - d(b, i, j)))
        assertTrue("moved", (0 until m.vertexCount).any { abs(a[3*it] - b[3*it]) > 0.1f })
        return worst
    }

    @Test
    fun herNeckStaysWholeAndSmooth() {
        val off = ArrayList<String>()
        for ((name, p) in lying + ("on her side" to FreePosition.ON_SIDE.start()) +
            ("on her back, rounded" to FreePosition.ON_BACK.start().copy(archDeg = -30f))) {
            val sh = shot(p)
            val body = sh.scene.blossomBodyMesh; val head = sh.scene.blossomHeadMesh; val sup = sh.scene.freeSupport
            // Where head and body skin meet, they still meet.
            val h0 = drawn(sh, head, bent = false); val h1 = drawn(sh, head)
            val seam = (0 until head.vertexCount).filter { h0[3*it+1] < 5.30f }
            val b0 = FloatArray(3 * body.vertexCount); val b1 = FloatArray(3 * body.vertexCount); val q = FloatArray(3)
            for (v in 0 until body.vertexCount) {
                for (a in 0..2) b0[3*v+a] = body.vertexBuffer.get(v * st + a)
                sup.drawnBody(sh.pose, v, q); q.copyInto(b1, 3 * v)
            }
            val neck = (0 until body.vertexCount).filter { sup.restY(it) in 5.0f..5.6f && abs(sup.restX(it)) < 0.6f }
            var gap = 0f
            for (i in seam) {
                var best = Float.MAX_VALUE; var at = -1
                for (j in neck) {
                    val x = h0[3*i]-b0[3*j]; val y = h0[3*i+1]-b0[3*j+1]; val z = h0[3*i+2]-b0[3*j+2]
                    val d = x*x + y*y + z*z
                    if (d < best) { best = d; at = j }
                }
                if (best > 0.03f * 0.03f) continue
                var s = 0f
                for (a in 0..2) { val d = (h1[3*i+a]-b1[3*at+a]) - (h0[3*i+a]-b0[3*at+a]); s += d * d }
                gap = maxOf(gap, sqrt(s))
            }
            if (gap > 0.02f) off += "$name: the seam opens by %.3f".format(gap)
            // No triangle of the neck, or of the head and hair, folds over.
            fun folds(m: DynamicGlMesh, p0: FloatArray, p1: FloatArray, use: (Int) -> Boolean): Int {
                var n = 0
                for (f in 0 until m.indexCount / 3) {
                    val t = IntArray(3) { k -> if (m.usesIntIndices) m.intIndexBuffer!!.get(3*f+k) else m.indexBuffer.get(3*f+k).toInt() and 0xFFFF }
                    if (t.any { !use(it) }) continue
                    val a = normal(p0, t) ?: continue; val b = normal(p1, t) ?: continue
                    if (a[0]*b[0] + a[1]*b[1] + a[2]*b[2] < 0.5f) n++
                }
                return n
            }
            val f = folds(body, b0, b1) { sup.restY(it) > 4.4f && abs(sup.restX(it)) < 0.6f } + folds(head, h0, h1) { true }
            if (f > 0) off += "$name: $f triangles turn over 60 degrees"
        }
        assertTrue(off.joinToString("; "), off.isEmpty())
    }

    private fun normal(v: FloatArray, t: IntArray): FloatArray? {
        val a = 3*t[0]; val b = 3*t[1]; val c = 3*t[2]
        val ux = v[b]-v[a]; val uy = v[b+1]-v[a+1]; val uz = v[b+2]-v[a+2]
        val wx = v[c]-v[a]; val wy = v[c+1]-v[a+1]; val wz = v[c+2]-v[a+2]
        val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-9f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    @Test
    fun herHeadRestsOnAnArmUnderIt() {
        val side = FreePosition.ON_SIDE.start()
        val back = FreePosition.ON_BACK.start()
        val off = listOf(FreeArm(140f, 20f, 60f, 0f), FreeArm(140f, 0f, 90f, 40f), FreeArm(120f, 40f, 110f, 0f), FreeArm(110f, 10f, 120f, 60f))
            .flatMap { a -> listOf("on her side, $a" to side.copy(leftArm = a, rightArm = a), "on her back, $a" to back.copy(leftArm = a, rightArm = a)) }
            .mapNotNull { (name, p) ->
                val sh = shot(p)
                val line = armInHead(sh, bent = false); val bent = armInHead(sh, bent = true)
                // Her head never moves into an arm: where an arm is already against it, no further.
                if (bent >= minOf(0.95f, line - 0.02f)) null else "$name: arm at %.2f of her head, in line %.2f".format(bent, line)
            }
        assertTrue(off.joinToString("; "), off.isEmpty())
    }

    /** The nearest skin of her arms and hands to the middle of her head, 1 at its surface ([FreeRoll.HEAD]). */
    private fun armInHead(sh: Shot, bent: Boolean): Float {
        fun at(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z).also { if (bent) sh.pose.neck?.draw(x, y, z, 0f, it) }
        val h = FreeRoll.HEAD
        val c = at(h[0], h[1], h[2])
        val axes = Array(3) { i -> val e = h.clone(); e[i] += 0.5f; val q = at(e[0], e[1], e[2]); FloatArray(3) { (q[it] - c[it]) / 0.5f } }
        fun size(p: FloatArray): Float {
            var t = 0f
            for (i in 0..2) { val d = ((p[0]-c[0])*axes[i][0] + (p[1]-c[1])*axes[i][1] + (p[2]-c[2])*axes[i][2]) / FreeRoll.HEAD_R[i]; t += d * d }
            return sqrt(t)
        }
        var lo = Float.MAX_VALUE
        val q = FloatArray(3)
        val sup = sh.scene.freeSupport
        for (v in 0 until sh.scene.blossomBodyMesh.vertexCount) {
            if (!PelvisJoint.isArm(sup.restX(v), sup.restY(v))) continue
            sup.drawnBody(sh.pose, v, q); lo = minOf(lo, size(q))
        }
        for (m in listOf(sh.scene.blossomHandsMesh, sh.scene.blossomPalmsMesh)) for (v in 0 until m.vertexCount) {
            for (a in 0..2) q[a] = m.vertexBuffer.get(v * st + a)
            lo = minOf(lo, size(q))
        }
        return lo
    }

    @Test
    fun uprightAndOnAllFoursNothingChanges() {
        for (p in listOf(FreePosition.ALL_FOURS, FreePosition.KNEELING_UP, FreePosition.STANDING, FreePosition.SITTING))
            assertNull(p.label, shot(p.start()).pose.neck)
    }

    @Test
    fun theNeckFollowsTheSlidersSmoothly() {
        var last = Float.NaN
        var worst = 0f
        for (arch in -30..20 step 2) {
            val a = shot(FreePosition.ON_BACK.start().copy(archDeg = arch.toFloat())).pose.neck?.angle ?: 0f
            if (!last.isNaN()) worst = maxOf(worst, abs(a - last))
            last = a
        }
        // About 1.3 degrees a step; where her whole body starts to roll ([FreeRoll]) her neck makes up for it at once.
        assertEquals("degrees per 2 degrees of arch", 0f, Math.toDegrees(worst.toDouble()).toFloat(), 6f)
    }
}
