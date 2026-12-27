package com.example

import com.example.ui.components.AllFoursContours
import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeArm
import com.example.ui.components.FreeBack
import com.example.ui.components.FreeLegPose
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Free pose arms: her arm told by where its skin rests ([PelvisJoint.isArm]), and free arms ([FreeArm]), on the app's
 * real defaults. 5.6's numbers plus 10% (2 where 0 to 2) as ceilings.
 */
class BlossomFreeArmTest {

    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
    private fun free(l: Float, r: Float, o: Float, k: Float, arch: Float = 0f, lean: Float = 0f, twist: Float = 0f,
                     left: FreeArm? = null, right: FreeArm? = null) =
        af.copy(freeLegPose = FreeLegPose(l, r, o, k, arch, lean, twist, left, right))

    private class Shot(val rest: FloatArray, val drawn: FloatArray, val flat: FloatArray, val upload: FloatArray, val data: FloatArray,
                       val nrm: FloatArray, val tris: IntArray, val hands: FloatArray, val handsRig: FloatArray)

    private fun shot(s: VulvaDeformationState, scene: VulvaAnatomySceneMesh = VulvaAnatomySceneMesh()): Shot {
        scene.update(s, includeLithotomyBody = true)
        val free = FreeLegPose.of(s)!!
        val back = free.back
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val rest = FloatArray(3*n); val drawn = FloatArray(3*n); val flat = FloatArray(3*n); val up = FloatArray(3*n)
        val data = FloatArray(3*n); val nrm = FloatArray(3*n); val q = FloatArray(3)
        for (i in 0 until n) {
            rest[3*i] = hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX
            rest[3*i+1] = hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
            rest[3*i+2] = hole[4*i+2]
            for (k in 0..2) {
                up[3*i+k] = body.vertexBuffer.get(i*st+k); data[3*i+k] = body.vertexData[i*st+k]; nrm[3*i+k] = body.vertexBuffer.get(i*st+3+k)
            }
            val p = PelvisJoint.freePose(up[3*i], up[3*i+1], up[3*i+2], rest[3*i], rest[3*i+1], rest[3*i+2], free.blend)
            p.copyInto(flat, 3*i)
            if (back != null) back.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, rest[3*i], rest[3*i+1], q) else p.copyInto(q)
            q.copyInto(drawn, 3*i)
        }
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { k -> if (body.usesIntIndices) ints!!.get(k) else body.indexBuffer.get(k).toInt() and 0xFFFF }
        val rig = ArrayList<Float>(); val hands = ArrayList<Float>()
        for (m in listOf(scene.blossomPalmsMesh, scene.blossomHandsMesh)) for (i in 0 until m.vertexCount) {
            val x = m.vertexBuffer.get(i*st); val y = m.vertexBuffer.get(i*st+1); val z = m.vertexBuffer.get(i*st+2)
            rig.add(x); rig.add(y); rig.add(z)
            if (back != null) back.draw(x, y, z, FreeBack.MODE_TIP, x, y, q) else { q[0] = x; q[1] = y; q[2] = z }
            hands.add(q[0]); hands.add(q[1]); hands.add(q[2])
        }
        return Shot(rest, drawn, flat, up, data, nrm, tris, hands.toFloatArray(), rig.toFloatArray())
    }

    private fun normal(v: FloatArray, t: IntArray, f: Int): FloatArray? {
        val a = t[3*f]; val b = t[3*f+1]; val c = t[3*f+2]
        val ux = v[3*b]-v[3*a]; val uy = v[3*b+1]-v[3*a+1]; val uz = v[3*b+2]-v[3*a+2]
        val wx = v[3*c]-v[3*a]; val wy = v[3*c+1]-v[3*a+1]; val wz = v[3*c+2]-v[3*a+2]
        val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-12f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    /** Creases (over 30 degrees, 15 more than at rest) and sharp ones (over 70, 30 more) with both ends resting [inside]. */
    private fun creases(sh: Shot, inside: (Float, Float) -> Boolean): IntArray {
        val t = sh.tris
        val edges = HashMap<Long, IntArray>()
        for (f in 0 until t.size / 3) for (e in 0..2) {
            val u = t[3*f+e]; val w = t[3*f+(e+1)%3]
            val k = min(u, w).toLong() * 10000000L + max(u, w)
            val cur = edges[k]
            if (cur == null) edges[k] = intArrayOf(f, -1, u, w) else if (cur[1] < 0) cur[1] = f
        }
        fun angle(v: FloatArray, e: IntArray): Double? {
            val a = normal(v, t, e[0]) ?: return null
            val b = normal(v, t, e[1]) ?: return null
            return Math.toDegrees(acos((a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1f, 1f)).toDouble())
        }
        var crease = 0; var sharp = 0
        for (e in edges.values) {
            if (e[1] < 0) continue
            if (!inside(sh.rest[3*e[2]], sh.rest[3*e[2]+1]) || !inside(sh.rest[3*e[3]], sh.rest[3*e[3]+1])) continue
            val a0 = angle(sh.rest, e) ?: continue
            val a1 = angle(sh.drawn, e) ?: continue
            if (a1 > 30.0 && a1 - a0 > 15.0) crease++
            if (a1 > 70.0 && a1 - a0 > 30.0) sharp++
        }
        return intArrayOf(crease, sharp)
    }

    private val shoulder = { x: Float, y: Float -> abs(x) > 0.8f && y > 3.0f }
    private val elbow = { x: Float, y: Float -> PelvisJoint.isArm(x, y) && abs(y - 2.28f) < 0.6f }
    private fun ceiling(n: Int) = if (n <= 2) 2 else floor(n * 1.1f).toInt()
    private fun height(v: FloatArray, i: Int) =
        (BlossomBodyBuilder.allFoursTableSurfaceZ(v[3*i+1]) - v[3*i+2]) * -BlossomBodyBuilder.ALL_FOURS_UP_Z

    @Test
    fun theArmIsToldByWhereItRests() {
        assertTrue(PelvisJoint.isArm(2.3f, 2.2f))
        assertTrue(PelvisJoint.isArm(-2.34f, 0.4f))
        assertFalse(PelvisJoint.isArm(1.0f, 3.5f))
        assertFalse(PelvisJoint.isArm(2.3f, -1.0f))
        // Her trunk blend leaves an arm where it is.
        val p = PelvisJoint.allFoursTrunk(2.2f, 2.6f, 1.0f, 2.3f, 2.2f, 0.9f)
        assertEquals(2.2f, p[0], 0f); assertEquals(2.6f, p[1], 0f); assertEquals(1.0f, p[2], 0f)
    }

    @Test
    fun aBentBackTearsNoArm() {
        // Edges of her arms stretched past 1.5 times their length with her back flat: none.
        val report = StringBuilder()
        var ok = true
        for (a in listOf(floatArrayOf(82f, 82f, 20f, 0f), floatArrayOf(20f, 82f, 20f, 0f), floatArrayOf(56f, 56f, 20f, 0f), floatArrayOf(82f, 82f, 20f, 20f))) {
            val sh = shot(free(a[0], a[1], 7f, 69f, a[2], 0f, a[3]))
            var torn = 0
            val seen = HashSet<Long>()
            for (f in 0 until sh.tris.size / 3) for (e in 0..2) {
                val u = sh.tris[3*f+e]; val w = sh.tris[3*f+(e+1)%3]
                if (!PelvisJoint.isArm(sh.rest[3*u], sh.rest[3*u+1]) && !PelvisJoint.isArm(sh.rest[3*w], sh.rest[3*w+1])) continue
                if (!seen.add(min(u, w).toLong() * 10000000L + max(u, w))) continue
                fun len(v: FloatArray) = sqrt((v[3*u]-v[3*w]).let { it*it } + (v[3*u+1]-v[3*w+1]).let { it*it } + (v[3*u+2]-v[3*w+2]).let { it*it })
                val l0 = len(sh.flat)
                if (l0 > 1e-6f && len(sh.drawn) > 1.5f * l0) torn++
            }
            report.append("${a.joinToString("/") { it.toInt().toString() }}: $torn. ")
            if (torn > 0) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun handsAndToenailsTakeTheBackAsTheyShould() {
        // Her hands always tip only; her toenails, sharing the nails mesh, are placed so that tipping turns them with her pelvis.
        val s = free(82f, 82f, 7f, 69f, 20f, 10f, 10f)
        val scene = VulvaAnatomySceneMesh()
        scene.update(s, includeLithotomyBody = true)
        val back = FreeLegPose.of(s)!!.back!!
        val nails = scene.blossomNailsMesh
        val start = scene.blossomLegSkinCache.toeNailStartVert
        val q = FloatArray(3); val r = FloatArray(3)
        var worst = 0f
        for (i in start until nails.vertexCount) {
            back.draw(nails.vertexBuffer.get(i*st), nails.vertexBuffer.get(i*st+1), nails.vertexBuffer.get(i*st+2), FreeBack.MODE_TIP, 0f, 0f, q)
            back.pelvis(nails.vertexData[i*st], nails.vertexData[i*st+1], nails.vertexData[i*st+2], r)
            for (k in 0..2) worst = max(worst, abs(q[k] - r[k]))
        }
        assertTrue("toenails off by $worst", worst < 1e-4f)
        for (i in 0 until start) for (k in 0..2) assertEquals(nails.vertexData[i*st+k], nails.vertexBuffer.get(i*st+k), 0f)
    }

    @Test
    fun freeArmsAsMeasured() {
        // raise, out, elbow, turn: shoulder and elbow creases (5.6's, +10%), and her forearm and hand off the table.
        val cases = listOf(
            floatArrayOf(0f, 20f, 10f, 0f, 5f, 0f, 0f, 0f), floatArrayOf(60f, 10f, 40f, 0f, 37f, 10f, 9f, 0f),
            floatArrayOf(90f, 20f, 90f, 0f, 48f, 4f, 16f, 0f), floatArrayOf(140f, 20f, 20f, 0f, 91f, 1f, 0f, 0f),
            floatArrayOf(-40f, 25f, 10f, 0f, 12f, 0f, 0f, 0f))
        val report = StringBuilder()
        var ok = true
        for (back in listOf(floatArrayOf(0f, 0f, 0f), floatArrayOf(20f, 0f, 0f), floatArrayOf(-30f, 0f, 0f), floatArrayOf(0f, 0f, -20f), floatArrayOf(20f, 20f, 20f))) {
            for (c in cases) {
                if (back[0] != 0f || back[2] != 0f) if (c[0] != 60f && c[0] != 90f) continue
                val arm = FreeArm(c[0], c[1], c[2], c[3])
                val sh = shot(free(82f, 82f, 7f, 69f, back[0], back[1], back[2], arm, arm))
                val s = creases(sh, shoulder); val e = creases(sh, elbow)
                var low = 9f
                for (i in 0 until sh.hands.size / 3) low = min(low, height(sh.hands, i))
                for (i in 0 until sh.rest.size / 3) if (PelvisJoint.isArm(sh.rest[3*i], sh.rest[3*i+1]) && sh.rest[3*i+1] < 2.28f) low = min(low, height(sh.drawn, i))
                report.append(String.format("back %s arm %s: shoulder %d/%d elbow %d/%d low %.2f. ", back.joinToString("/") { it.toInt().toString() },
                    c.copyOf(4).joinToString(",") { it.toInt().toString() }, s[0], s[1], e[0], e[1], low))
                if (s[0] > ceiling(c[4].toInt()) || s[1] > ceiling(c[5].toInt()) || e[0] > ceiling(c[6].toInt()) + (if (back.any { it != 0f }) 3 else 0) ||
                    e[1] > ceiling(c[7].toInt()) || low < 0.10f) ok = false
            }
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun oneFreeArmMovesNothingOfTheOtherSide() {
        val both = shot(free(82f, 82f, 7f, 69f))
        val one = shot(free(82f, 82f, 7f, 69f, left = FreeArm(90f, 30f, 60f, 20f, 10f)))
        for (i in 0 until both.rest.size / 3) if (both.rest[3*i] > 0.05f) for (k in 0..2) assertEquals(both.drawn[3*i+k], one.drawn[3*i+k], 0f)
        for (i in 0 until both.hands.size / 3) if (both.hands[3*i] > 0f) for (k in 0..2) assertEquals(both.hands[3*i+k], one.hands[3*i+k], 0f)
    }

    @Test
    fun aFreeArmStopsAtHerBody() {
        // Her hand into her torso at most 0.13 (+10%) over turns inward.
        var worst = 0f
        for (raise in listOf(0f, 20f, 60f, 90f)) for (turn in listOf(20f, 40f, 80f)) {
            val arm = FreeArm(raise, 17f, 45f, turn)
            val sh = shot(free(82f, 82f, 7f, 69f, left = arm, right = arm))
            for (i in 0 until sh.handsRig.size / 3)
                worst = max(worst, -BlossomArmIkRig.evaluateTorsoOnlySdfApprox(sh.handsRig[3*i], sh.handsRig[3*i+1], sh.handsRig[3*i+2]))
        }
        assertTrue("hand into her body $worst", worst <= 0.13f * 1.1f)
    }

    @Test
    fun theContourPassLeavesAFreeArmAsPosed() {
        // A free arm hanging by her side reaches into the all-fours contour pass's skin: the pass leaves it exactly as
        // the arm rig posed it (without the skip it would move it).
        val s = free(82f, 82f, 7f, 69f, left = FreeArm(0f, 20f, 10f, 0f))
        val scene = VulvaAnatomySceneMesh()
        scene.update(s, includeLithotomyBody = true)
        val body = scene.blossomBodyMesh
        val bind = scene.blossomBodyBindHoleData
        val before = FloatArray(body.vertexCount * st) { body.vertexBuffer.get(it) }
        fun leftArmMoved(): Float {
            var m = 0f
            for (i in 0 until body.vertexCount) {
                val x = bind[4*i] * BlossomSdfBodyBuilder.PATCH_RX
                val y = bind[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y
                if (x < 0f && PelvisJoint.isArm(x, y)) m = max(m, (0..2).maxOf { abs(body.vertexBuffer.get(i*st+it) - before[i*st+it]) })
            }
            for (i in before.indices) body.vertexBuffer.put(i, before[i])
            return m
        }
        AllFoursContours(body).smoothUpload(null, FreeLegPose.of(s), bind)
        assertEquals(0f, leftArmMoved(), 0f)
        AllFoursContours(body).smoothUpload(null, null, null)
        assertTrue("without the skip the pass moves it", leftArmMoved() > 0f)
    }

    @Test
    fun noTurnedTrianglesUpToTheElbowsLimit() {
        fun turned(sh: Shot): Int {
            var c = 0
            for (f in 0 until sh.tris.size / 3) {
                val a = sh.tris[3*f]; val b = sh.tris[3*f+1]; val cc = sh.tris[3*f+2]
                if (!PelvisJoint.isArm(sh.rest[3*a], sh.rest[3*a+1]) && !shoulder(sh.rest[3*a], sh.rest[3*a+1])) continue
                val nf = normal(sh.upload, sh.tris, f) ?: continue
                val mx = sh.nrm[3*a] + sh.nrm[3*b] + sh.nrm[3*cc]; val my = sh.nrm[3*a+1] + sh.nrm[3*b+1] + sh.nrm[3*cc+1]
                val mz = sh.nrm[3*a+2] + sh.nrm[3*b+2] + sh.nrm[3*cc+2]
                if (nf[0]*mx + nf[1]*my + nf[2]*mz < 0f) c++
            }
            return c
        }
        val onTable = turned(shot(free(82f, 82f, 7f, 69f)))
        val report = StringBuilder("on the table $onTable. ")
        var ok = true
        for (raise in listOf(0f, 90f, 140f)) for (turn in listOf(-60f, 80f)) {
            val arm = FreeArm(raise, 20f, FreeArm.ELBOW_MAX, turn)
            val n = turned(shot(free(82f, 82f, 7f, 69f, left = arm, right = arm)))
            report.append("$raise/$turn: $n. ")
            if (n > onTable) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    @Test
    fun aHandMovesLittlePerDegreeOfASlider() {
        var worst = 0f
        val base = floatArrayOf(60f, 20f, 40f, 0f, 0f)
        for (k in 0..4) {
            val a0 = base.copyOf(); val a1 = base.copyOf(); a1[k] += 1f
            val s0 = shot(free(82f, 82f, 7f, 69f, left = FreeArm(a0[0], a0[1], a0[2], a0[3], a0[4])))
            val s1 = shot(free(82f, 82f, 7f, 69f, left = FreeArm(a1[0], a1[1], a1[2], a1[3], a1[4])))
            for (i in 0 until s0.hands.size / 3) worst = max(worst, sqrt((0..2).sumOf { ((s0.hands[3*i+it] - s1.hands[3*i+it]).toDouble()).let { d -> d * d } }).toFloat())
        }
        assertTrue("hand per degree $worst", worst <= 0.15f * 1.1f)
    }
}
