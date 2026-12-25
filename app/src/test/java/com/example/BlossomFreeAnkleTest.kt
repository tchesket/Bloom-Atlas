package com.example

import com.example.ui.components.BlossomArmIkRig
import com.example.ui.components.BlossomLegIkRig
import com.example.ui.components.DynamicGlMesh
import com.example.ui.components.FreeLegPose
import com.example.ui.components.FreePosition
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaRealism
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A free pose's ankles: however far the foot turns on the shin (flat on the ground standing and squatting, laid on its
 * top kneeling), the skin bends smoothly, the heel and sole keep their shape and the shin stays straight.
 */
class BlossomFreeAnkleTest {
    private val base = APP_DEFAULTS.copy(vulvaRealism = VulvaRealism.DEFAULT.copy(pelvisJoint = true, freePose = true), allFoursMode = true)
    private val standing = FreePosition.STANDING.start()
    private val squatting = standing.copy(leftHipDeg = 90f, rightHipDeg = 90f, outwardDeg = 8f, kneeDeg = 90f)
    private val kneeling = FreePosition.KNEELING_UP.start()
    private val allFours = FreePosition.ALL_FOURS.start()

    /** Her legs' skin: rest and posed point of each vertex (6 floats), its side, and the legs that posed it. */
    private class Shot(val rest: FloatArray, val posed: FloatArray, val tris: IntArray, val left: BlossomLegIkRig.SideLegIkSolution, val right: BlossomLegIkRig.SideLegIkSolution) {
        fun leg(x: Float) = if (x < 0f) left else right
    }

    private fun shot(p: FreeLegPose): Shot {
        val s = base.copy(freeLegPose = p)
        val sc = VulvaAnatomySceneMesh().also { it.update(s, includeLithotomyBody = true) }
        val m = sc.blossomBodyMesh; val c = sc.blossomLegSkinCache; val st = DynamicGlMesh.FLOATS_PER_VERTEX
        val rest = FloatArray(m.vertexCount * 3) { Float.NaN }
        for (k in c.bodyVertIndices.indices) for (a in 0..2) rest[3*c.bodyVertIndices[k]+a] = c.bodyBasePosNorm[6*k+a]
        val posed = FloatArray(m.vertexCount * 3) { m.vertexBuffer.get(it / 3 * st + it % 3) }
        val ints = m.intIndexBuffer
        val tris = IntArray(m.indexCount) { k -> if (m.usesIntIndices) ints!!.get(k) else m.indexBuffer.get(k).toInt() and 0xFFFF }
        val legs = BlossomLegIkRig.freePoseLegs(s)
        return Shot(rest, posed, tris, legs.left, legs.right)
    }

    private fun normal(v: FloatArray, t: IntArray, f: Int): FloatArray? {
        val a = 3*t[3*f]; val b = 3*t[3*f+1]; val c = 3*t[3*f+2]
        val ux = v[b]-v[a]; val uy = v[b+1]-v[a+1]; val uz = v[b+2]-v[a+2]
        val wx = v[c]-v[a]; val wy = v[c+1]-v[a+1]; val wz = v[c+2]-v[a+2]
        val nx = uy*wz-uz*wy; val ny = uz*wx-ux*wz; val nz = ux*wy-uy*wx
        val l = sqrt(nx*nx + ny*ny + nz*nz)
        return if (l < 1e-12f) null else floatArrayOf(nx/l, ny/l, nz/l)
    }

    /** Creases (over 30 degrees, 15 more than at rest) and sharp ones (over 70, 30 more) below the middle of the shins. */
    private fun creases(sh: Shot): IntArray {
        val t = sh.tris
        val edges = HashMap<Long, IntArray>()
        for (f in 0 until t.size / 3) for (e in 0..2) {
            val u = t[3*f+e]; val w = t[3*f+(e+1)%3]
            if (!(sh.rest[3*u+1] < -3.2f && sh.rest[3*w+1] < -3.2f)) continue
            val k = min(u, w).toLong() * 10000000L + max(u, w)
            val cur = edges[k]
            if (cur == null) edges[k] = intArrayOf(f, -1) else if (cur[1] < 0) cur[1] = f
        }
        fun angle(v: FloatArray, e: IntArray): Double? {
            val a = normal(v, t, e[0]) ?: return null
            val b = normal(v, t, e[1]) ?: return null
            return Math.toDegrees(acos((a[0]*b[0] + a[1]*b[1] + a[2]*b[2]).coerceIn(-1f, 1f)).toDouble())
        }
        var crease = 0; var sharp = 0
        for (e in edges.values) {
            if (e[1] < 0) continue
            val a0 = angle(sh.rest, e) ?: continue
            val a1 = angle(sh.posed, e) ?: continue
            if (a0 > 100.0 || a0.isNaN()) continue
            if (a1 > 30.0 && a1 - a0 > 15.0) crease++
            if (a1 > 70.0 && a1 - a0 > 30.0) sharp++
        }
        return intArrayOf(crease, sharp)
    }

    /** How far vertex [i] is from where [rest] turned into [pose] would carry it, rigidly. */
    private fun off(sh: Shot, i: Int, rest: BlossomArmIkRig.OrthoFrame, pose: BlossomArmIkRig.OrthoFrame): Float {
        val q = FloatArray(6)
        BlossomArmIkRig.transformPointAndNormalBetweenFrames(rest, pose, sh.rest[3*i], sh.rest[3*i+1], sh.rest[3*i+2], 0f, 0f, 1f, q)
        val dx = sh.posed[3*i]-q[0]; val dy = sh.posed[3*i+1]-q[1]; val dz = sh.posed[3*i+2]-q[2]
        return sqrt(dx*dx + dy*dy + dz*dz)
    }

    @Test
    fun theAnklesBendWithoutSharpCreases() {
        for ((name, p, most) in listOf(Triple("standing", standing, 4), Triple("squatting", squatting, 27), Triple("kneeling", kneeling, 18), Triple("all fours", allFours, 15))) {
            val c = creases(shot(p))
            assertTrue("$name creases ${c[0]}, sharp ${c[1]}", c[0] <= most && c[1] == 0)
        }
    }

    @Test
    fun theHeelAndSoleKeepTheirShape() {
        for ((name, p) in listOf("standing" to standing, "squatting" to squatting, "kneeling" to kneeling, "all fours" to allFours)) {
            val sh = shot(p)
            var worst = 0f; var n = 0
            for (i in 0 until sh.rest.size / 3) {
                val x = sh.rest[3*i]; val y = sh.rest[3*i+1]; val z = sh.rest[3*i+2]
                // The sole, and the heel below and behind the ankle.
                if (!(y < -3.9f && z < -1.13f) && !(y < -4.35f && y > -4.6f && z < -1.0f)) continue
                n++
                val l = sh.leg(x)
                worst = max(worst, off(sh, i, l.restFoot, l.poseFoot))
            }
            assertTrue("$name: $n points of heel and sole, $worst off", n > 40 && worst <= 0.02f)
        }
    }

    @Test
    fun theShinsStayStraight() {
        for ((name, p) in listOf("standing" to standing, "squatting" to squatting, "kneeling" to kneeling, "all fours" to allFours)) {
            val sh = shot(p)
            for (side in listOf(-1f, 1f)) {
                val l = sh.leg(side); val a = l.restShin.axisY; val o = l.restFoot.origin
                for (band in 0..11) {
                    // The middle of each ring of skin above the ankle, against the shin's own turn.
                    val at = -1.2f + 0.1f * band
                    val m = FloatArray(3); var n = 0
                    val q = FloatArray(6)
                    for (i in 0 until sh.rest.size / 3) {
                        val x = sh.rest[3*i]; val y = sh.rest[3*i+1]; val z = sh.rest[3*i+2]
                        if (x.isNaN() || x * side <= 0f || y > -2.8f) continue
                        val d = (x-o.x)*a.x + (y-o.y)*a.y + (z-o.z)*a.z
                        if (d < at || d >= at + 0.12f) continue
                        BlossomArmIkRig.transformPointAndNormalBetweenFrames(l.restShin, l.poseShin, x, y, z, 0f, 0f, 1f, q)
                        for (k in 0..2) m[k] += sh.posed[3*i+k] - q[k]
                        n++
                    }
                    if (n < 8) continue
                    val u = l.poseShin.axisY
                    val along = (m[0]*u.x + m[1]*u.y + m[2]*u.z) / n
                    val bx = m[0]/n - u.x*along; val by = m[1]/n - u.y*along; val bz = m[2]/n - u.z*along
                    val bow = sqrt(bx*bx + by*by + bz*bz)
                    assertTrue("$name side $side at $at: the shin bows $bow", bow <= 0.08f)
                }
            }
        }
    }

    @Test
    fun aRelaxedAnkleKeepsItsRestShape() {
        // Both legs lifted behind her, clear of the table: nothing turns the feet and nothing presses on them.
        val sh = shot(allFours.copy(leftHipDeg = 20f, rightHipDeg = 20f, outwardDeg = 7f, kneeDeg = 20f))
        for (l in listOf(sh.left, sh.right)) assertTrue("foot ${l.freeAngles!![2]}", abs(l.freeAngles!![2]) < 0.01f)
        var worst = 0f
        for (i in 0 until sh.rest.size / 3) {
            val x = sh.rest[3*i]; val y = sh.rest[3*i+1]
            // Ankles and feet: the skin just under the knees has the knees' own corrections.
            if (!(y < -3.4f && sh.rest[3*i+2] < 0f)) continue
            val l = sh.leg(x)
            worst = max(worst, off(sh, i, l.restShin, l.poseShin))
        }
        assertTrue("$worst off", worst <= 0.005f)
    }
}
