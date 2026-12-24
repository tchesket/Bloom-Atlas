package com.example

import com.example.ui.components.BlossomBodyBuilder
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.OnBackTilt
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Beta Lab "Pelvis joint" (in progress, [OnBackTilt.pelvisJoint]): one pelvis for every pose. On her back her pelvis
 * turns as one piece toward her feet ([PelvisJoint]); each point's share of the turn is read from where it lies at rest
 * (its bind position), so posing her legs moves no skin into or out of her pelvis.
 */
class BlossomPelvisJointTest {

    private val off = VulvaDeformationState(vulvaRealism = VulvaRealism.DEFAULT)
    private val st = DynamicGlMesh.FLOATS_PER_VERTEX

    private fun joint(s: VulvaDeformationState) = s.copy(vulvaRealism = s.vulvaRealism.copy(pelvisJoint = true))

    /** Her skin as drawn with [s]'s legs: rest (bind) and posed positions, where the joint puts it, and its triangles. */
    private class Drawn(val bind: FloatArray, val posed: FloatArray, val turned: FloatArray, val tris: IntArray,
                        val patchPosed: FloatArray, val patchTurned: FloatArray, val patchTris: IntArray) {
        val count get() = bind.size / 3
        fun moved(i: Int): Float {
            val dx = turned[3*i] - posed[3*i]; val dy = turned[3*i+1] - posed[3*i+1]; val dz = turned[3*i+2] - posed[3*i+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
    }

    private fun drawn(s: VulvaDeformationState): Drawn {
        val js = joint(s)
        val scene = VulvaAnatomySceneMesh()
        scene.update(js, includeLithotomyBody = true)
        val body = scene.blossomBodyMesh
        val hole = scene.blossomBodyBindHoleData
        val n = body.vertexCount
        val bind = FloatArray(3*n); val posed = FloatArray(3*n); val turned = FloatArray(3*n)
        for (i in 0 until n) {
            val b = floatArrayOf(hole[4*i] * BlossomSdfBodyBuilder.PATCH_RX,
                hole[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y, hole[4*i+2])
            val p = floatArrayOf(body.vertexData[i*st], body.vertexData[i*st+1], body.vertexData[i*st+2])
            val q = OnBackTilt.surface(js, p[0], p[1], p[2], b[0], b[1], b[2])
            for (k in 0..2) { bind[3*i+k] = b[k]; posed[3*i+k] = p[k]; turned[3*i+k] = q[k] }
        }
        val ints = body.intIndexBuffer
        val tris = IntArray(body.indexCount) { j -> if (body.usesIntIndices) ints!!.get(j) else body.indexBuffer.get(j).toInt() and 0xFFFF }
        val patch = scene.blossomVulvaPatchMesh
        val pp = FloatArray(3*patch.vertexCount); val pt = FloatArray(3*patch.vertexCount)
        for (i in 0 until patch.vertexCount) {
            val x = patch.vertexData[i*st]; val y = patch.vertexData[i*st+1]; val z = patch.vertexData[i*st+2]
            val q = OnBackTilt.surface(js, x, y, z)
            pp[3*i] = x; pp[3*i+1] = y; pp[3*i+2] = z
            pt[3*i] = q[0]; pt[3*i+1] = q[1]; pt[3*i+2] = q[2]
        }
        val pints = patch.intIndexBuffer
        val ptris = IntArray(patch.indexCount) { j -> if (patch.usesIntIndices) pints!!.get(j) else patch.indexBuffer.get(j).toInt() and 0xFFFF }
        return Drawn(bind, posed, turned, tris, pp, pt, ptris)
    }

    private fun midThigh(d: Drawn, i: Int): Boolean {
        val x = abs(d.bind[3*i]); val y = d.bind[3*i+1]
        return y < -1.6f && y > -2.4f && x > 0.5f && x < 1.5f
    }

    private fun midThighMove(d: Drawn): Float {
        var m = 0f
        for (i in 0 until d.count) if (midThigh(d, i)) m = max(m, d.moved(i))
        return m
    }

    private val legPoses = listOf(
        "flat" to off.copy(leftLegExtend = 1f, rightLegExtend = 1f),
        "together" to off.copy(leftLegSpread = -0.4f, rightLegSpread = -0.4f),
        "apart" to off.copy(leftLegSpread = 0.6f, rightLegSpread = 0.6f),
        "frog" to off.copy(frogLegs = 1f),
        "sitting up" to off.copy(sitUp = 1f)
    )

    @Test
    fun itIsOffByDefaultOnlyActsOnHerBackAndWinsOverBothOtherSwitches() {
        assertFalse(VulvaRealism.DEFAULT.pelvisJoint)
        assertTrue(VulvaRealism.ALL.pelvisJoint)
        val on = joint(off)
        assertFalse(OnBackTilt.pelvisJoint(off))
        assertTrue(OnBackTilt.pelvisJoint(on))
        assertTrue(OnBackTilt.active(on))
        assertFalse("all fours keeps its own pelvis", OnBackTilt.pelvisJoint(on.copy(allFoursMode = true)))
        assertEquals(3, OnBackTilt.mode(on))
        val all = on.copy(vulvaRealism = on.vulvaRealism.copy(onBackExamAngle = true, onBackAllFoursPlacement = true))
        assertEquals(3, OnBackTilt.mode(all))
        assertFalse("the exam turn stands aside", OnBackTilt.examAngle(all))
        assertFalse("the all-fours placement stands aside", OnBackTilt.allFoursPlacement(all))
        assertArrayEquals(PelvisJoint.onBack(0.1f, -0.2f, 0.05f), OnBackTilt.surface(all, 0.1f, -0.2f, 0.05f))
    }

    private fun assertArrayEquals(a: FloatArray, b: FloatArray) {
        for (k in a.indices) assertEquals(a[k], b[k], 1e-6f)
    }

    @Test
    fun herPelvisTurnsAsOnePieceTowardHerFeetByFortyDegrees() {
        // The front of the vulva, the opening and the anus all turn fully, so the pelvis between them turns rigidly.
        val front = floatArrayOf(0f, 0.30f, 0.10f)
        val opening = floatArrayOf(0f, -0.35f, -0.05f)
        val anus = floatArrayOf(0f, -0.78f, -0.42f)
        for (p in listOf(front, opening, anus)) assertEquals(1f, PelvisJoint.share(p[0], p[1], p[2]), 1e-6f)
        val a = PelvisJoint.onBack(front[0], front[1], front[2])
        val b = PelvisJoint.onBack(anus[0], anus[1], anus[2])
        val before = atan2(front[2] - anus[2], front[1] - anus[1])
        val after = atan2(a[2] - b[2], a[1] - b[1])
        assertEquals(Math.toDegrees(PelvisJoint.ANGLE.toDouble()), Math.toDegrees((after - before).toDouble()), 1e-3)
        assertEquals(40.0, Math.toDegrees(PelvisJoint.ANGLE.toDouble()), 1e-4)
        // Toward her feet: the vulva, which faced the ceiling, now faces down along her legs as well.
        val o = PelvisJoint.onBack(opening[0], opening[1], opening[2])
        assertTrue("the opening moves toward her feet", o[1] < opening[1])
        // Her lower belly, back, outer hips and the table under her keep their place.
        for (p in listOf(floatArrayOf(0f, 1.9f, 0.6f), floatArrayOf(1.2f, -0.4f, 0f), floatArrayOf(0f, 0f, -1.25f))) {
            assertArrayEquals(p, PelvisJoint.onBack(p[0], p[1], p[2]))
        }
    }

    @Test
    fun theTurnNeverFoldsHerSkinNorPushesItThroughTheTable() {
        val table = BlossomBodyBuilder.MATTRESS_TOP_Z
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val d = drawn(s)
            // With her legs flat her leg rig crushes a few triangles at the outer hip, lying on the table, from about
            // 5 mm high to under half a millimetre before the joint touches them: which way those face is not
            // defined, so they are left out (only with her legs flat, only on the table, and 15 at most).
            var crushed = 0
            val body = folds(d.tris, d.bind, d.posed, d.turned) { a, b, c ->
                val onTable = abs((d.posed[3*a+2] + d.posed[3*b+2] + d.posed[3*c+2]) / 3f - table) <= 0.02f
                (name == "flat" && onTable && height(d.posed, a, b, c) < 0.005f).also { if (it) crushed++ }
            }
            val patch = folds(d.patchTris, d.patchPosed, d.patchPosed, d.patchTurned) { _, _, _ -> false }
            var through = 0
            for (i in 0 until d.count) {
                if (d.turned[3*i+2] < minOf(d.posed[3*i+2], table) - 1e-5f) through++
            }
            for (k in 0 until d.patchPosed.size / 3) {
                if (d.patchTurned[3*k+2] < minOf(d.patchPosed[3*k+2], table) - 1e-5f) through++
            }
            assertTrue("$name: $crushed triangles crushed by her leg rig", crushed <= 15)
            assertEquals("$name: folded body triangles", 0, body)
            assertEquals("$name: folded patch triangles", 0, patch)
            assertEquals("$name: skin pushed through the table", 0, through)
        }
    }

    /**
     * Triangles of [tris] that turn inside out: each must face the way it would had it turned rigidly by its share,
     * read at [share] (rest) positions. [skip] leaves a triangle out.
     */
    private fun folds(tris: IntArray, share: FloatArray, posed: FloatArray, turned: FloatArray,
                      skip: (Int, Int, Int) -> Boolean): Int {
        var folds = 0
        var j = 0
        while (j + 2 < tris.size) {
            val a = tris[j]; val b = tris[j+1]; val c = tris[j+2]
            j += 3
            val w = (PelvisJoint.share(share[3*a], share[3*a+1], share[3*a+2]) +
                PelvisJoint.share(share[3*b], share[3*b+1], share[3*b+2]) +
                PelvisJoint.share(share[3*c], share[3*c+1], share[3*c+2])) / 3f
            if (w <= 0.001f || skip(a, b, c)) continue
            val n0 = normal(posed, a, b, c) ?: continue
            val n1 = normal(turned, a, b, c) ?: continue
            val ang = PelvisJoint.ANGLE * w
            val ey = cos(ang) * n0[1] - sin(ang) * n0[2]
            val ez = sin(ang) * n0[1] + cos(ang) * n0[2]
            if (n1[0]*n0[0] + n1[1]*ey + n1[2]*ez < 0f) folds++
        }
        return folds
    }

    @Test
    fun theFrontOfHerUpperThighsBarelyTiltsInEveryLegPose() {
        // The turn's side fade once ran straight down the front of each thigh as a hard line (skin tilted 20-38
        // degrees, then stopped). The thigh front now stays out of the turn, handed over up the inner thigh wall.
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val d = drawn(s)
            val tilts = ArrayList<Float>()
            val t = d.tris
            var j = 0
            while (j + 2 < t.size) {
                val a = t[j]; val b = t[j+1]; val c = t[j+2]
                j += 3
                val cx = abs(d.bind[3*a] + d.bind[3*b] + d.bind[3*c]) / 3f
                val cy = (d.bind[3*a+1] + d.bind[3*b+1] + d.bind[3*c+1]) / 3f
                val cz = (d.bind[3*a+2] + d.bind[3*b+2] + d.bind[3*c+2]) / 3f
                if (cx < 0.72f || cx > 1.6f || cy < -2.1f || cy > 0.3f || cz <= 0.3f) continue
                val nb = normal(d.bind, a, b, c) ?: continue
                if (nb[2] <= 0.5f) continue  // facing front (up, lying on her back)
                val n0 = normal(d.posed, a, b, c) ?: continue
                val n1 = normal(d.turned, a, b, c) ?: continue
                val dot = (n0[0]*n1[0] + n0[1]*n1[1] + n0[2]*n1[2]).coerceIn(-1f, 1f)
                tilts.add(Math.toDegrees(kotlin.math.acos(dot).toDouble()).toFloat())
            }
            tilts.sort()
            assertTrue("$name: the thigh front was checked (${tilts.size} triangles)", tilts.size > 200)
            val p99 = tilts[(0.99 * (tilts.size - 1)).toInt()]
            assertTrue("$name: the front of her upper thighs tilts $p99 degrees (99th percentile)", p99 <= 10f)
        }
    }

    @Test
    fun theJointHasOneHipAndLeavesHerLegsOnHerBackAsTheyAre() {
        // One hip centre: the one her leg rig swings the thighs about (full-front thigh, the app's default).
        assertEquals(0.94f, PelvisJoint.HIP_AX, 1e-6f)
        assertEquals(0.72f, PelvisJoint.HIP_Y, 1e-6f)
        assertEquals(-0.20f, PelvisJoint.HIP_Z, 1e-6f)
        assertEquals(com.example.ui.components.BlossomLegIkRig.HIP_FULL_AX, PelvisJoint.HIP_AX, 0f)
        assertEquals(com.example.ui.components.BlossomLegIkRig.HIP_FULL_Y, PelvisJoint.HIP_Y, 0f)
        assertEquals(com.example.ui.components.BlossomLegIkRig.HIP_FULL_Z, PelvisJoint.HIP_Z, 0f)
        // On her back the joint only turns what is drawn: her leg rig poses her legs exactly as without it.
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val a = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }.blossomBodyMesh
            val b = VulvaAnatomySceneMesh().also { it.update(joint(s), includeLithotomyBody = true) }.blossomBodyMesh
            assertEquals(a.vertexCount, b.vertexCount)
            for (i in 0 until a.vertexCount * st) assertEquals("$name: leg pose unchanged", a.vertexData[i], b.vertexData[i], 0f)
        }
    }

    /** The triangle's smallest height (twice its area over its longest edge). */
    private fun height(v: FloatArray, a: Int, b: Int, c: Int): Float {
        fun len(i: Int, k: Int): Float {
            val dx = v[3*k] - v[3*i]; val dy = v[3*k+1] - v[3*i+1]; val dz = v[3*k+2] - v[3*i+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
        val ux = v[3*b] - v[3*a]; val uy = v[3*b+1] - v[3*a+1]; val uz = v[3*b+2] - v[3*a+2]
        val wx = v[3*c] - v[3*a]; val wy = v[3*c+1] - v[3*a+1]; val wz = v[3*c+2] - v[3*a+2]
        val nx = uy*wz - uz*wy; val ny = uz*wx - ux*wz; val nz = ux*wy - uy*wx
        val longest = maxOf(len(a, b), len(b, c), len(c, a))
        return if (longest < 1e-9f) 0f else sqrt(nx*nx + ny*ny + nz*nz) / longest
    }

    private fun normal(v: FloatArray, a: Int, b: Int, c: Int): FloatArray? {
        val ux = v[3*b] - v[3*a]; val uy = v[3*b+1] - v[3*a+1]; val uz = v[3*b+2] - v[3*a+2]
        val wx = v[3*c] - v[3*a]; val wy = v[3*c+1] - v[3*a+1]; val wz = v[3*c+2] - v[3*a+2]
        val nx = uy*wz - uz*wy; val ny = uz*wx - ux*wz; val nz = ux*wy - uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-9f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    @Test
    fun theVulvaPatchStaysOnHerSkin() {
        // The patch reads its share from its own position (it is not posed), the body from its bind position: where
        // the patch meets the body they must turn alike in every leg pose, or the seam opens.
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val d = drawn(s)
            val cell = 0.01f
            val grid = HashMap<Long, MutableList<Int>>()
            fun key(x: Float, y: Float, z: Float) =
                (floor(x/cell).toLong() * 73856093L) xor (floor(y/cell).toLong() * 19349663L) xor (floor(z/cell).toLong() * 83492791L)
            for (i in 0 until d.count) grid.getOrPut(key(d.posed[3*i], d.posed[3*i+1], d.posed[3*i+2])) { mutableListOf() }.add(i)
            var seamVerts = 0
            var worst = 0f
            for (k in 0 until d.patchPosed.size / 3) {
                val x = d.patchPosed[3*k]; val y = d.patchPosed[3*k+1]; val z = d.patchPosed[3*k+2]
                var best = -1; var bd = 0.004f
                for (dx in -1..1) for (dy in -1..1) for (dz in -1..1) {
                    val list = grid[key(x + dx*cell, y + dy*cell, z + dz*cell)] ?: continue
                    for (i in list) {
                        val ex = d.posed[3*i] - x; val ey = d.posed[3*i+1] - y; val ez = d.posed[3*i+2] - z
                        val dd = sqrt(ex*ex + ey*ey + ez*ez)
                        if (dd < bd) { bd = dd; best = i }
                    }
                }
                if (best < 0) continue
                seamVerts++
                val gx = d.patchTurned[3*k] - d.turned[3*best]; val gy = d.patchTurned[3*k+1] - d.turned[3*best+1]
                val gz = d.patchTurned[3*k+2] - d.turned[3*best+2]
                worst = max(worst, sqrt(gx*gx + gy*gy + gz*gz) - bd)
            }
            assertTrue("$name: the patch meets the body", seamVerts > 20)
            assertTrue("$name: the seam opens by $worst", worst < 0.005f)
        }
    }

    @Test
    fun whatSitsInTheCanalTurnsRigidlyWithHerPelvis() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(off.copy(showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val rest = BlossomSpeculumBuilder.publishedAnchor!!
        scene.update(joint(off).copy(showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val turned = BlossomSpeculumBuilder.publishedAnchor!!
        assertEquals(rest.gripX, turned.gripX, 1e-4f)
        assertEquals(PelvisJoint.turnY(rest.gripY, rest.gripZ), turned.gripY, 2e-3f)
        assertEquals(PelvisJoint.turnZ(rest.gripY, rest.gripZ), turned.gripZ, 2e-3f)
        assertEquals(PelvisJoint.turnDirY(rest.axisY, rest.axisZ), turned.axisY, 1e-3f)
        assertEquals(PelvisJoint.turnDirZ(rest.axisY, rest.axisZ), turned.axisZ, 1e-3f)
    }

    @Test
    fun posingHerLegsDragsNoSkinIntoOrOutOfHerPelvis() {
        val rest = midThighMove(drawn(off))
        for ((name, s) in legPoses) {
            val m = midThighMove(drawn(s))
            assertTrue("$name: her mid-thighs move $m, at most as with her legs at rest ($rest)", m <= rest + 0.01f)
        }
    }

    @Test
    fun herKneesArmsAndWaistStayPutInEveryLegPose() {
        for ((name, s) in listOf("at rest" to off) + legPoses) {
            val d = drawn(s)
            for (i in 0 until d.count) {
                val x = abs(d.bind[3*i]); val y = d.bind[3*i+1]
                val part = when {
                    y < -2.4f -> "knee or shin"
                    x > 1.75f && y > -1.5f -> "arm"
                    y > 1.9f && y < 2.6f -> "waist"
                    else -> continue
                }
                assertEquals("$name: her $part stays put", 0f, d.moved(i), 1e-5f)
            }
        }
    }
}
