package com.example

import com.example.ui.components.AllFoursPelvis
import com.example.ui.components.BlossomSdfBodyBuilder
import com.example.ui.components.BlossomSpeculumBuilder
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.PelvisJoint
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Beta Lab "Pelvis joint" on all fours ([PelvisJoint.allFoursTrunk]): her pelvis and legs stay exactly as the approved
 * all-fours shape ([AllFoursPelvis.surface]); only her trunk changes, blended toward her spine bent along its length;
 * her chest, arms and head stay where they are.
 */
class BlossomPelvisJointAllFoursTest {

    private val st = DynamicGlMesh.FLOATS_PER_VERTEX
    private val af = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true), allFoursMode = true)
    private fun posesOf(base: VulvaDeformationState) = listOf(
        "narrow" to base.copy(leftLegSpread = -0.38f, rightLegSpread = -0.38f),
        "neutral" to base,
        "wide" to base.copy(leftLegSpread = 0.55f, rightLegSpread = 0.55f),
        "tucked toes" to base.copy(toesTucked = true)
    )
    private val poses = posesOf(af)

    /** One mesh on all fours: rest (bind) and posed positions, the approved shape and the joint's, and its triangles. */
    private class Drawn(val bind: FloatArray, val posed: FloatArray, val approved: FloatArray, val joint: FloatArray,
                        val tris: IntArray) {
        val count get() = bind.size / 3
        fun gap(i: Int): Float {
            val dx = joint[3*i] - approved[3*i]; val dy = joint[3*i+1] - approved[3*i+1]; val dz = joint[3*i+2] - approved[3*i+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
    }

    private fun drawn(s: VulvaDeformationState): Pair<Drawn, Drawn> {
        val scene = VulvaAnatomySceneMesh()
        scene.update(s, includeLithotomyBody = true)
        val hole = scene.blossomBodyBindHoleData
        // The patch rests where the renderer says it does (its rest snapshot, marked w = -3), the body at its bind position.
        val pbind = scene.blossomVulvaPatchBindData
        fun of(mesh: DynamicGlMesh, body: Boolean): Drawn {
            val n = mesh.vertexCount
            val b = FloatArray(3*n); val p = FloatArray(3*n); val o = FloatArray(3*n); val j = FloatArray(3*n)
            for (i in 0 until n) {
                val x = mesh.vertexData[i*st]; val y = mesh.vertexData[i*st+1]; val z = mesh.vertexData[i*st+2]
                val r = if (body) hole else if (pbind.size >= 4*(i+1)) pbind else null
                val bx = if (r != null) r[4*i] * BlossomSdfBodyBuilder.PATCH_RX else x
                val by = if (r != null) r[4*i+1] * BlossomSdfBodyBuilder.PATCH_RY + BlossomSdfBodyBuilder.PATCH_CENTER_Y else y
                val bz = if (r != null) r[4*i+2] else z
                val a = AllFoursPelvis.surface(x, y, z, s.leftLegSpread, s.rightLegSpread)
                val t = PelvisJoint.allFoursTrunk(x, y, z, bx, by, bz, s.leftLegSpread, s.rightLegSpread)
                for (k in 0..2) {
                    b[3*i+k] = floatArrayOf(bx, by, bz)[k]; p[3*i+k] = floatArrayOf(x, y, z)[k]; o[3*i+k] = a[k]; j[3*i+k] = t[k]
                }
            }
            val ints = mesh.intIndexBuffer
            val tris = IntArray(mesh.indexCount) { k -> if (mesh.usesIntIndices) ints!!.get(k) else mesh.indexBuffer.get(k).toInt() and 0xFFFF }
            return Drawn(b, p, o, j, tris)
        }
        return Pair(of(scene.blossomBodyMesh, true), of(scene.blossomVulvaPatchMesh, false))
    }

    @Test
    fun withTheSwitchOffAllFoursIsTheApprovedShape() {
        val off = af.copy(vulvaRealism = VulvaRealism.DEFAULT, leftLegSpread = 0.3f, rightLegSpread = -0.1f)
        for (pt in listOf(floatArrayOf(0f, -0.21f, -0.10f), floatArrayOf(0.4f, 1.5f, -0.9f), floatArrayOf(0f, 2.5f, 0.6f))) {
            assertArrayEquals(AllFoursPelvis.surface(pt[0], pt[1], pt[2], 0.3f, -0.1f),
                PelvisJoint.allFoursSurface(off, pt[0], pt[1], pt[2]), 0f)
        }
    }

    @Test
    fun herPelvisAndLegsStayAsApprovedAndHerChestArmsAndHeadStayPut() {
        for ((name, s) in poses) {
            val body = drawn(s).first
            var legs = 0; var below = 0f; var chest = 0
            for (i in 0 until body.count) {
                val by = body.bind[3*i+1]
                val posedFar = abs(body.posed[3*i+1] - by) + abs(body.posed[3*i+2] - body.bind[3*i+2]) > 0.1f
                if (by < -0.29f && posedFar) {
                    legs++
                    assertEquals("$name: leg vertex $i is the approved one", 0f, body.gap(i), 0f)
                }
                if (by < 0f) below = max(below, body.gap(i))
                if (body.posed[3*i+1] > PelvisJoint.TRUNK_CHEST_Y) {
                    chest++
                    for (k in 0..2) assertEquals("$name: chest, arm or head vertex $i stays", body.posed[3*i+k], body.joint[3*i+k], 0f)
                }
            }
            assertTrue("$name: legs checked ($legs)", legs > 1000)
            assertTrue("$name: chest, arms and head checked ($chest)", chest > 1000)
            assertTrue("$name: skin below rest height 0 moves $below from the approved shape", below <= 0.03f)
        }
    }

    @Test
    fun herSpineKeepsItsLengthAndHerChestStaysPut() {
        // Points on the spine (offset 0 from it) spaced along it stay that far apart, measured along the bent curve.
        val n = 96
        var length = 0f
        var prev = FloatArray(3).also { PelvisJoint.spine(0f, PelvisJoint.TRUNK_Y0, PelvisJoint.TRUNK_PIVOT_Z, PelvisJoint.TRUNK_Y0, it) }
        for (k in 1..n) {
            val y = PelvisJoint.TRUNK_Y0 + PelvisJoint.TRUNK_LENGTH * k / n
            val q = FloatArray(3).also { PelvisJoint.spine(0f, y, PelvisJoint.TRUNK_PIVOT_Z, y, it) }
            length += sqrt((q[1] - prev[1]) * (q[1] - prev[1]) + (q[2] - prev[2]) * (q[2] - prev[2]))
            prev = q
        }
        assertEquals(PelvisJoint.TRUNK_LENGTH, length, 2e-3f)
        val top = FloatArray(3).also { PelvisJoint.spine(0.3f, 3.4f, -0.6f, 3.4f, it) }
        assertArrayEquals(floatArrayOf(0.3f, 3.4f, -0.6f), top, 1e-5f)
        assertEquals(-30.0, Math.toDegrees(PelvisJoint.TRUNK_TURN.toDouble()), 1e-4)
    }

    @Test
    fun herBackIsLessSquashedAndHerBellyNoMoreStretchedThanApproved() {
        val body = drawn(af).first
        val edges = floatArrayOf(0.35f, 0.92f, 1.49f, 2.06f, 2.63f, 3.2f)
        val backA = bands(body, body.approved, false, edges); val backJ = bands(body, body.joint, false, edges)
        val bellyA = bands(body, body.approved, true, edges); val bellyJ = bands(body, body.joint, true, edges)
        // The floor 0.50 is a measured, accepted value (0.52 with the app's defaults; approved 0.37), not a target.
        assertTrue("back worst ${backJ.min()} (approved ${backA.min()})", backJ.min() >= 0.50f && backJ.min() > backA.min())
        assertTrue("belly worst ${bellyJ.max()} (approved ${bellyA.max()})", bellyJ.max() <= bellyA.max() + 0.1f)
    }

    /** Along her midline (rest |x| < 0.06), per band of rest height: drawn length over rest length. */
    private fun bands(d: Drawn, drawnAt: FloatArray, front: Boolean, edges: FloatArray): FloatArray {
        val pick = HashMap<Int, Int>()
        for (i in 0 until d.count) {
            val x = abs(d.bind[3*i]); val z = d.bind[3*i+2]
            if (x >= 0.06f || (front && z <= -0.45f) || (!front && z >= -0.75f)) continue
            val b = floor(d.bind[3*i+1] / 0.05f).toInt()
            val cur = pick[b]
            if (cur == null || (front && z > d.bind[3*cur+2]) || (!front && z < d.bind[3*cur+2])) pick[b] = i
        }
        val keys = pick.keys.sorted()
        val rest = FloatArray(edges.size - 1); val drawn = FloatArray(edges.size - 1)
        for (k in 0 until keys.size - 1) {
            val i = pick[keys[k]]!!; val j = pick[keys[k+1]]!!
            val mid = 0.5f * (d.bind[3*i+1] + d.bind[3*j+1])
            val band = (0 until edges.size - 1).firstOrNull { mid >= edges[it] && mid < edges[it+1] } ?: continue
            fun len(a: FloatArray) = sqrt((a[3*j+1] - a[3*i+1]).let { it*it } + (a[3*j+2] - a[3*i+2]).let { it*it })
            rest[band] += len(d.bind); drawn[band] += len(drawnAt)
        }
        return FloatArray(rest.size) { drawn[it] / rest[it] }
    }

    @Test
    fun theVulvaPatchStaysOnHerSkinAndNothingTurnsOver() {
        val report = StringBuilder()
        var ok = true
        for ((name, s) in seamPoses) {
            val (body, patch) = drawn(s)
            var worst = 0f; var seam = 0
            val cell = 0.01f
            fun key(x: Float, y: Float, z: Float) =
                (floor(x/cell).toLong() * 73856093L) xor (floor(y/cell).toLong() * 19349663L) xor (floor(z/cell).toLong() * 83492791L)
            val grid = HashMap<Long, MutableList<Int>>()
            for (i in 0 until body.count) grid.getOrPut(key(body.posed[3*i], body.posed[3*i+1], body.posed[3*i+2])) { mutableListOf() }.add(i)
            for (k in 0 until patch.count) {
                var best = -1; var bd = 0.004f
                for (gx in -1..1) for (gy in -1..1) for (gz in -1..1) {
                    val list = grid[key(patch.posed[3*k] + gx*cell, patch.posed[3*k+1] + gy*cell, patch.posed[3*k+2] + gz*cell)] ?: continue
                    for (i in list) {
                        val dx = body.posed[3*i] - patch.posed[3*k]
                        val dy = body.posed[3*i+1] - patch.posed[3*k+1]; val dz = body.posed[3*i+2] - patch.posed[3*k+2]
                        val dd = sqrt(dx*dx + dy*dy + dz*dz)
                        if (dd < bd) { bd = dd; best = i }
                    }
                }
                if (best < 0) continue
                seam++
                fun sep(a: FloatArray, b: FloatArray): Float {
                    val dx = a[3*k] - b[3*best]; val dy = a[3*k+1] - b[3*best+1]; val dz = a[3*k+2] - b[3*best+2]
                    return sqrt(dx*dx + dy*dy + dz*dz)
                }
                worst = max(worst, sep(patch.joint, body.joint) - sep(patch.approved, body.approved))
            }
            assertTrue("$name: the seam was checked ($seam)", seam > 20)
            // Her leg rig crushes slivers (under 0.005 high in the approved shape) at the patch's side edge by the groin:
            // which way those face is not defined, so a sliver that turns over is left out, 30 at most per stance.
            var flips = 0; var slivers = 0
            for (d in listOf(body, patch)) {
                var j = 0
                while (j + 2 < d.tris.size) {
                    val a = d.tris[j]; val b = d.tris[j+1]; val c = d.tris[j+2]
                    j += 3
                    val na = normal(d.approved, a, b, c) ?: continue
                    val nj = normal(d.joint, a, b, c) ?: continue
                    if (na[0]*nj[0] + na[1]*nj[1] + na[2]*nj[2] >= 0f) continue
                    if (height(d.approved, a, b, c) < 0.005f) slivers++ else flips++
                }
            }
            report.append(String.format("%s: seam opens %.4f more than approved, %d triangles turned over, %d slivers left out. ",
                name, worst, flips, slivers))
            if (worst >= 0.001f || flips > 0 || slivers > 30) ok = false
        }
        assertTrue(report.toString(), ok)
    }

    /** A triangle's height over its longest edge. */
    private fun height(v: FloatArray, a: Int, b: Int, c: Int): Float {
        fun len(i: Int, k: Int): Float {
            val dx = v[3*i] - v[3*k]; val dy = v[3*i+1] - v[3*k+1]; val dz = v[3*i+2] - v[3*k+2]
            return sqrt(dx*dx + dy*dy + dz*dz)
        }
        val ab = len(a, b); val bc = len(b, c); val ca = len(c, a)
        val longest = max(ab, max(bc, ca))
        if (longest < 1e-9f) return 0f
        val n = normal(v, a, b, c) ?: return 0f
        val ux = v[3*b] - v[3*a]; val uy = v[3*b+1] - v[3*a+1]; val uz = v[3*b+2] - v[3*a+2]
        val wx = v[3*c] - v[3*a]; val wy = v[3*c+1] - v[3*a+1]; val wz = v[3*c+2] - v[3*a+2]
        val area2 = (uy*wz - uz*wy) * n[0] + (uz*wx - ux*wz) * n[1] + (ux*wy - uy*wx) * n[2]
        return abs(area2) / longest
    }

    /** The stances above and an uneven one, on the app's real defaults: her leg rig moves the vulva patch. */
    private val seamPoses = poses + ("uneven" to af.copy(leftLegSpread = -0.38f, rightLegSpread = 0.55f))

    private fun normal(v: FloatArray, a: Int, b: Int, c: Int): FloatArray? {
        val ux = v[3*b] - v[3*a]; val uy = v[3*b+1] - v[3*a+1]; val uz = v[3*b+2] - v[3*a+2]
        val wx = v[3*c] - v[3*a]; val wy = v[3*c+1] - v[3*a+1]; val wz = v[3*c+2] - v[3*a+2]
        val nx = uy*wz - uz*wy; val ny = uz*wx - ux*wz; val nz = ux*wy - uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-9f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    @Test
    fun theShadersNormalMathsMatchesFiniteDifferences() {
        // The vertex shader turns the normal by the bent spine's analytic Jacobian, the point and its rest position
        // moving together; check those columns, and the blend's gradient, against finite differences.
        val h = 1e-3f
        for (pt in listOf(floatArrayOf(0.2f, 1.6f, -0.9f, 1.7f), floatArrayOf(-0.4f, 2.4f, 0.5f, 2.2f),
                          floatArrayOf(0.1f, 0.4f, -0.8f, 0.4f), floatArrayOf(0.6f, 3.4f, 0.2f, 2.9f))) {
            val (x, y, z, by) = pt.toList()
            val t0 = (min(y, by) - PelvisJoint.TRUNK_Y0) / PelvisJoint.TRUNK_LENGTH
            val t = t0.coerceIn(0f, 1f)
            val e = y - PelvisJoint.TRUNK_Y0 - t * PelvisJoint.TRUNK_LENGTH
            val hz = z - PelvisJoint.TRUNK_PIVOT_Z
            val r = PelvisJoint.TRUNK_TURN * (t*t*(3f - 2f*t) - 1f)
            var ay = floatArrayOf(cos(r), sin(r))
            if (t0 > 0f && t0 < 1f) {
                val dr = PelvisJoint.TRUNK_TURN * 6f * t * (1f - t) / PelvisJoint.TRUNK_LENGTH
                ay = floatArrayOf(ay[0] + dr * (-sin(r) * e - cos(r) * hz), ay[1] + dr * (cos(r) * e - sin(r) * hz))
            }
            val az = floatArrayOf(-sin(r), cos(r))
            val plus = FloatArray(3).also { PelvisJoint.spine(x, y + h, z, by + h, it) }
            val minus = FloatArray(3).also { PelvisJoint.spine(x, y - h, z, by - h, it) }
            assertEquals((plus[1] - minus[1]) / (2*h), ay[0], 2e-3f)
            assertEquals((plus[2] - minus[2]) / (2*h), ay[1], 2e-3f)
            val zp = FloatArray(3).also { PelvisJoint.spine(x, y, z + h, by, it) }
            val zm = FloatArray(3).also { PelvisJoint.spine(x, y, z - h, by, it) }
            assertEquals((zp[1] - zm[1]) / (2*h), az[0], 2e-3f)
            assertEquals((zp[2] - zm[2]) / (2*h), az[1], 2e-3f)
            // The blend's gradient, as the shader builds it from the smoothstep slopes.
            val bz = z
            fun ss(v: Float, a: Float, b: Float): Pair<Float, Float> {
                val u = ((v - a) / (b - a)).coerceIn(0f, 1f)
                return Pair(u*u*(3f - 2f*u), 6f*u*(1f - u)/(b - a))
            }
            val g = ss(bz, -0.7f, 0.7f); val s1 = ss(by, -0.29f, 2.72f); val s2 = ss(by, 0.05f, 2.73f)
            assertEquals((1f - g.first)*s1.first + g.first*s2.first, PelvisJoint.trunkShare(by, bz), 1e-6f)
            val wy = (1f - g.first)*s1.second + g.first*s2.second
            val wz = g.second*(s2.first - s1.first)
            assertEquals((PelvisJoint.trunkShare(by + h, bz) - PelvisJoint.trunkShare(by - h, bz)) / (2*h), wy, 2e-3f)
            assertEquals((PelvisJoint.trunkShare(by, bz + h) - PelvisJoint.trunkShare(by, bz - h)) / (2*h), wz, 2e-3f)
        }
    }

    @Test
    fun theCanalKeepsItsApprovedMount() {
        val scene = VulvaAnatomySceneMesh()
        scene.update(af.copy(vulvaRealism = VulvaRealism.DEFAULT, showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val approved = BlossomSpeculumBuilder.publishedAnchor!!
        scene.update(af.copy(showSpeculum = true, speculumInsert = 0.6f), includeLithotomyBody = true)
        val joint = BlossomSpeculumBuilder.publishedAnchor!!
        assertEquals(approved, joint)
    }
}
