package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lying and sitting ([FreePosition.rolled]): from her position's own up, the ground's up turned until she rests on it
 * balanced. Over her skin points P (what may touch: trunk, seat, thighs, lower legs and feet, her head as an ellipsoid
 * and each shoulder as a ball, not her arms), s = (centre of mass - P) . up, and the energy F = T log sum exp(s / T)
 * (T 0.03: the centre of mass's height over the lowest of them, softly). Its gradient along the ground,
 * g = sum softmax(s) (centre of mass - P) less its part along up, turns up by -step g / |g|: kept (step x 1.3, at most
 * 0.03) if F drops, else undone (step x 0.4); from step 0.02, at most 400 rounds, and stopped once the balance margin
 * ([margin]) is 0.30 or more, checked every 4 rounds over all the points.
 */
internal object FreeRoll {
    const val T = 0.03f
    const val STEP = 0.02f
    const val STEP_MAX = 0.03f
    const val ROUNDS = 400
    const val CONTACT = 0.12f
    const val ENOUGH = 0.30f

    /** Her head for the balance: an ellipsoid at rest (0, 6.55, -0.75), radii 0.75 / 1.05 / 0.95. */
    private val HEAD = floatArrayOf(0f, 6.55f, -0.75f)
    private val HEAD_R = floatArrayOf(0.75f, 1.05f, 0.95f)

    /** What she rests on, apart from her skin: her head ellipsoid's axes (scaled) and centre, and her shoulder joints. */
    class Extras(val headCentre: Vec3, val headAxes: Array<Vec3>, val shoulders: Array<Vec3>)

    fun extras(pose: FreeLegPose): Extras {
        val back = pose.back
        val c = FreeBalance.trunkPoint(pose, back, HEAD[0], HEAD[1], HEAD[2])
        val axes = Array(3) { i ->
            val d = floatArrayOf(0f, 0f, 0f); d[i] = 0.01f
            (FreeBalance.trunkPoint(pose, back, HEAD[0] + d[0], HEAD[1] + d[1], HEAD[2] + d[2]) - c).normalized() * HEAD_R[i]
        }
        val sh = Array(2) { i ->
            val side = if (i == 0) -1f else 1f
            FreeBalance.trunkPoint(pose, back, side * BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z)
        }
        return Extras(c, axes, sh)
    }

    /** The extra points that may touch along [up]: the head ellipsoid's lowest point and each shoulder ball's. */
    fun extraPoints(e: Extras, up: Vec3): Array<Vec3> {
        var sx = 0f; var sy = 0f; var sz = 0f; var n2 = 0f
        for (a in e.headAxes) { val d = a.dot(up); sx += a.x * d; sy += a.y * d; sz += a.z * d; n2 += d * d }
        val n = sqrt(n2).coerceAtLeast(1e-6f)
        val head = Vec3(e.headCentre.x - sx / n, e.headCentre.y - sy / n, e.headCentre.z - sz / n)
        return arrayOf(head, e.shoulders[0] - up * FreeSupport.SHOULDER_BALL, e.shoulders[1] - up * FreeSupport.SHOULDER_BALL)
    }

    /**
     * How far inside the hull of what touches (within [CONTACT] of the lowest of [skin] and the extras, along [up]) her
     * centre of mass [com] lies, on the ground (negative outside).
     */
    fun margin(skin: FloatArray, e: Extras, com: Vec3, up: Vec3): Float {
        val g = Ground(up.x, up.y, up.z, 0f)
        val extra = extraPoints(e, up)
        var lo = Float.MAX_VALUE
        for (i in 0 until skin.size / 3) lo = min(lo, up.x * skin[3 * i] + up.y * skin[3 * i + 1] + up.z * skin[3 * i + 2])
        for (p in extra) lo = min(lo, p.dot(up))
        val pts = ArrayList<FloatArray>()
        fun add(x: Float, y: Float, z: Float) {
            if (up.x * x + up.y * y + up.z * z - lo <= CONTACT)
                pts.add(floatArrayOf(g.sideX * x + g.sideY * y + g.sideZ * z, g.fwdX * x + g.fwdY * y + g.fwdZ * z))
        }
        for (i in 0 until skin.size / 3) add(skin[3 * i], skin[3 * i + 1], skin[3 * i + 2])
        for (p in extra) add(p.x, p.y, p.z)
        val c = floatArrayOf(g.sideX * com.x + g.sideY * com.y + g.sideZ * com.z, g.fwdX * com.x + g.fwdY * com.y + g.fwdZ * com.z)
        return hullMargin(pts, c)
    }

    /** Signed distance of [c] inside the convex hull of [pts] (negative outside; -1 with fewer than 3 points). */
    fun hullMargin(pts: List<FloatArray>, c: FloatArray): Float {
        if (pts.size < 3) return -1f
        val ps = pts.sortedWith(compareBy({ it[0] }, { it[1] }))
        fun cr(o: FloatArray, a: FloatArray, b: FloatArray) = (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
        val h = ArrayList<FloatArray>()
        for (p in ps) { while (h.size >= 2 && cr(h[h.size - 2], h[h.size - 1], p) <= 0f) h.removeAt(h.size - 1); h.add(p) }
        val lower = h.size + 1
        for (p in ps.asReversed()) { while (h.size >= lower && cr(h[h.size - 2], h[h.size - 1], p) <= 0f) h.removeAt(h.size - 1); h.add(p) }
        h.removeAt(h.size - 1)
        if (h.size < 3) return -1f
        var m = Float.MAX_VALUE
        var inside = true
        for (i in h.indices) {
            val a = h[i]; val b = h[(i + 1) % h.size]
            val ex = b[0] - a[0]; val ey = b[1] - a[1]
            val l = sqrt(ex * ex + ey * ey).coerceAtLeast(1e-9f)
            val d = (ex * (c[1] - a[1]) - ey * (c[0] - a[0])) / l
            if (d < 0f) inside = false
            m = min(m, abs(d))
        }
        return if (inside) m else -m
    }

    /** The soft-min energy F along [up] and its gradient along the ground (into [g]). */
    private fun energy(skin: FloatArray, extra: Array<Vec3>, com: Vec3, up: Vec3, g: FloatArray?): Float {
        val n = skin.size / 3
        var smax = -Float.MAX_VALUE
        fun s(x: Float, y: Float, z: Float) = (com.x - x) * up.x + (com.y - y) * up.y + (com.z - z) * up.z
        for (i in 0 until n) smax = maxOf(smax, s(skin[3 * i], skin[3 * i + 1], skin[3 * i + 2]))
        for (p in extra) smax = maxOf(smax, s(p.x, p.y, p.z))
        var sum = 0.0
        var gx = 0.0; var gy = 0.0; var gz = 0.0
        fun acc(x: Float, y: Float, z: Float) {
            val w = exp(((s(x, y, z) - smax) / T).toDouble())
            sum += w
            if (g != null) { gx += w * (com.x - x); gy += w * (com.y - y); gz += w * (com.z - z) }
        }
        for (i in 0 until n) acc(skin[3 * i], skin[3 * i + 1], skin[3 * i + 2])
        for (p in extra) acc(p.x, p.y, p.z)
        if (g != null) {
            gx /= sum; gy /= sum; gz /= sum
            val along = gx * up.x + gy * up.y + gz * up.z
            g[0] = (gx - along * up.x).toFloat(); g[1] = (gy - along * up.y).toFloat(); g[2] = (gz - along * up.z).toFloat()
        }
        return smax + T * ln(sum).toFloat()
    }

    /** The rolled up for her drawn [skin] points, [extras] and centre of mass [com], from [start]. */
    fun roll(skin: FloatArray, extras: Extras, com: Vec3, start: Vec3): Vec3 {
        var up = start.normalized()
        var step = STEP
        val g = FloatArray(3)
        var f = energy(skin, extraPoints(extras, up), com, up, g)
        for (round in 0 until ROUNDS) {
            if (round % 4 == 0 && margin(skin, extras, com, up) >= ENOUGH) break
            val gl = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2])
            if (gl < 1e-7f) break
            val next = Vec3(up.x - step * g[0] / gl, up.y - step * g[1] / gl, up.z - step * g[2] / gl).normalized()
            val gn = FloatArray(3)
            val fn = energy(skin, extraPoints(extras, next), com, next, gn)
            if (fn < f) {
                up = next; f = fn; gn.copyInto(g)
                step = min(step * 1.3f, STEP_MAX)
            } else step *= 0.4f
        }
        return up
    }
}
