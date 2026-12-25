package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lying and sitting ([FreePosition.rolled]): from her position's own up, the ground's up turned until she lies steady,
 * as a body put down on the ground rolls. Over the points P that may touch (trunk, seat, thighs, lower legs and feet,
 * her head as an ellipsoid and each shoulder as a ball, not her arms), her centre of mass stands
 * h(up) = max (centre of mass - P) . up above the ground, and she rolls downhill: while its foot on the ground lies
 * outside what touches, she tips over the nearest edge of it, which lowers h; once inside, she rests. What touches is
 * first taken within [CONTACT] of the ground, then ever closer (to [CONTACT_END]), so she rests on skin that really
 * touches, and the rest moves evenly with the sliders. Broadly steady at the start ([STEADY]), she does not roll.
 */
internal object FreeRoll {
    const val CONTACT = 0.12f
    const val CONTACT_END = 0.01f
    /** Lying this far inside what touches at her position's own up, she stays on it: her skin gives way before she rolls. */
    const val STEADY = 1.0f
    /** The largest tip of a round, in radians, and the golden-section steps that find its lowest point (to .04 degrees). */
    private const val STEP = 0.10f
    private const val SEARCH = 10
    private const val GOLDEN = 0.618034f
    private const val ROUNDS = 100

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
     * The point of the convex hull of [pts] (pairs on the ground) nearest the origin and its distance: (x, y, distance),
     * the distance negative with the origin inside.
     */
    fun nearest(pts: List<FloatArray>): FloatArray {
        val ps = pts.sortedWith(compareBy({ it[0] }, { it[1] }))
        fun cr(o: FloatArray, a: FloatArray, b: FloatArray) = (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
        val h = ArrayList<FloatArray>()
        for (p in ps) { while (h.size >= 2 && cr(h[h.size - 2], h[h.size - 1], p) <= 0f) h.removeAt(h.size - 1); h.add(p) }
        val lower = h.size + 1
        for (p in ps.asReversed()) { while (h.size >= lower && cr(h[h.size - 2], h[h.size - 1], p) <= 0f) h.removeAt(h.size - 1); h.add(p) }
        if (h.size > 1) h.removeAt(h.size - 1)
        var inside = h.size >= 3
        val best = floatArrayOf(0f, 0f, Float.MAX_VALUE)
        for (i in h.indices) {
            val a = h[i]; val b = h[(i + 1) % h.size]
            val ex = b[0] - a[0]; val ey = b[1] - a[1]
            if (ey * a[0] - ex * a[1] < 0f) inside = false
            val t = (-(a[0] * ex + a[1] * ey) / (ex * ex + ey * ey).coerceAtLeast(1e-18f)).coerceIn(0f, 1f)
            val x = a[0] + t * ex; val y = a[1] + t * ey
            val d = sqrt(x * x + y * y)
            if (d < best[2]) { best[0] = x; best[1] = y; best[2] = d }
        }
        if (inside) best[2] = -best[2]
        return best
    }

    /** The rolled up for her drawn [skin] points, [extras] and centre of mass [com], from [start]. */
    fun roll(skin: FloatArray, extras: Extras, com: Vec3, start: Vec3): Vec3 {
        fun lowest(up: Vec3): Float {
            var lo = Float.MAX_VALUE
            for (i in 0 until skin.size / 3) lo = min(lo, up.x * skin[3 * i] + up.y * skin[3 * i + 1] + up.z * skin[3 * i + 2])
            for (p in extraPoints(extras, up)) lo = min(lo, p.dot(up))
            return lo
        }
        var up = start.normalized()
        var lo = lowest(up)
        var contact = CONTACT
        for (round in 0 until ROUNDS) {
            // What touches, on the ground about the centre of mass's foot.
            val g = Ground(up.x, up.y, up.z, 0f)
            val pts = ArrayList<FloatArray>()
            fun add(x: Float, y: Float, z: Float) {
                if (up.x * x + up.y * y + up.z * z - lo > contact) return
                val dx = x - com.x; val dy = y - com.y; val dz = z - com.z
                pts.add(floatArrayOf(g.sideX * dx + g.sideY * dy + g.sideZ * dz, g.fwdX * dx + g.fwdY * dy + g.fwdZ * dz))
            }
            for (i in 0 until skin.size / 3) add(skin[3 * i], skin[3 * i + 1], skin[3 * i + 2])
            for (p in extraPoints(extras, up)) add(p.x, p.y, p.z)
            val q = nearest(pts)
            val d = q[2]
            if (round == 0 && d <= -STEADY) break
            var tipped = false
            if (d >= 1e-3f) {
                // Outside: she tips over the nearest edge, up turning toward it, to where she stands lowest.
                val dir = Vec3(g.sideX * q[0] + g.fwdX * q[1], g.sideY * q[0] + g.fwdY * q[1], g.sideZ * q[0] + g.fwdZ * q[1]) * (1f / d)
                fun tip(a: Float) = (up * cos(a) + dir * sin(a)).normalized()
                fun height(u: Vec3) = com.dot(u) - lowest(u)
                var from = 0f; var to = STEP
                var a = to - GOLDEN * (to - from); var b = from + GOLDEN * (to - from)
                var ha = height(tip(a)); var hb = height(tip(b))
                repeat(SEARCH) {
                    if (ha < hb) { to = b; b = a; hb = ha; a = to - GOLDEN * (to - from); ha = height(tip(a)) }
                    else { from = a; a = b; ha = hb; b = from + GOLDEN * (to - from); hb = height(tip(b)) }
                }
                val next = tip(if (ha < hb) a else b)
                if (min(ha, hb) < com.dot(up) - lo - 1e-5f) { up = next; lo = lowest(next); tipped = true }
            }
            if (!tipped) {
                if (contact <= CONTACT_END) break
                contact *= 0.5f
            }
        }
        return up
    }
}
