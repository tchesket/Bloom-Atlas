package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A free pose's neck ([FreeLegPose]): lying down, her neck lets her head down until it rests on the ground, by at most
 * what a neck does without effort ([BACK], [SIDE], [FRONT]), or on an arm of hers under it; the more upright her
 * trunk, the less (from [LYING] to [UPRIGHT] of the ground's up along her body), and on all fours, kneeling and
 * standing not at all. It turns by [angle] about the axis ([nx], 0, [nz]) through the base of her neck, growing up the
 * neck by where a point is drawn ([share]), so her head, face and hair move as one piece. Drawn before her back's bend ([FreeBack]), which leaves her neck and
 * head as they are; the vertex shader mirrors [draw].
 */
internal class FreeNeck private constructor(val nx: Float, val nz: Float, val angle: Float) {
    /** A point of her head, hair or neck drawn at (x, y, z), resting at [restX] (0 off her body's skin), into [out]. */
    fun draw(x: Float, y: Float, z: Float, restX: Float, out: FloatArray) {
        turn(x, y, z, angle * share(y) * (1f - smooth(SHOULDER_IN, SHOULDER_OUT, abs(restX))), out)
    }

    /** Where a point carried with her head was before her neck bent, into [out]. */
    fun undo(x: Float, y: Float, z: Float, out: FloatArray) = turn(x, y, z, -angle, out)

    /** A direction (x, y, z) on her head, hair or neck, drawn at height [at] and [restX] from the middle, turned with it, into [out]. */
    fun turned(x: Float, y: Float, z: Float, at: Float, restX: Float, out: FloatArray) {
        turn(x, y + PIVOT_Y, z + PIVOT_Z, angle * share(at) * (1f - smooth(SHOULDER_IN, SHOULDER_OUT, abs(restX))), out)
        out[1] -= PIVOT_Y; out[2] -= PIVOT_Z
    }

    private fun turn(x: Float, y: Float, z: Float, a: Float, out: FloatArray) {
        val c = cos(a); val s = sin(a)
        val vy = y - PIVOT_Y; val vz = z - PIVOT_Z
        // Rodrigues about (nx, 0, nz): v cos + (k x v) sin + k (k . v)(1 - cos).
        val d = (nx * x + nz * vz) * (1f - c)
        out[0] = x * c - nz * vy * s + nx * d
        out[1] = PIVOT_Y + vy * c + (nz * x - nx * vz) * s
        out[2] = PIVOT_Z + vz * c + nx * vy * s + nz * d
    }

    companion object {
        /** The neck bends between these heights, drawn: none at its base, all of it from the jaw up. */
        const val BASE_Y = 4.65f
        const val HEAD_Y = 5.5f
        /** The base of her neck, which it turns about. */
        const val PIVOT_Y = 5.0f
        const val PIVOT_Z = -0.99f
        /** Her body's skin takes the bend up to this far from the middle, none of it past her shoulders. */
        const val SHOULDER_IN = 0.55f
        const val SHOULDER_OUT = 0.85f
        /** The most her neck lets her head down: backward, to a side and forward (radians: 28, 25 and 20 degrees). */
        private const val BACK = 0.49f
        private const val SIDE = 0.44f
        private const val FRONT = 0.35f
        /** How far the ground's up may run along her body for all of it, and from where on she holds her head herself. */
        private const val LYING = 0.35f
        private const val UPRIGHT = 0.75f
        /** Her skull's height above the ground at rest: her hair, pressed flat. */
        private const val HAIR = 0.08f
        private const val STEPS = 16
        /** The points taken along each bone of an arm, her hand's length to her fingertips, and the steps toward an arm. */
        private const val BONE_POINTS = 8
        private const val HAND = 1.45f
        private const val ARM_STEPS = 12

        /** Whether [a] and [b] bend her neck exactly alike ([draw]). */
        fun sameBend(a: FreeNeck?, b: FreeNeck?): Boolean =
            a === b || (a != null && b != null && a.nx == b.nx && a.nz == b.nz && a.angle == b.angle)

        /** A point's share of the bend, by the height it is drawn at. */
        fun share(y: Float) = smooth(BASE_Y, HEAD_Y, y)

        private fun smooth(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /** [pose]'s neck on its ground, or null with her head in line with her back. */
        fun of(pose: FreeLegPose): FreeNeck? {
            if (!pose.position.rolled || pose.groundHeight.isNaN() || pose.groundHeight >= FreeGroundHeights.FAR) return null
            val g = pose.ground
            val lying = 1f - smooth(LYING, UPRIGHT, abs(g.upY))
            val l = sqrt(g.upX * g.upX + g.upZ * g.upZ)
            if (lying <= 0f || l < 1e-4f) return null
            // Turning about y x down takes her head toward the ground.
            val nx = -g.upZ / l; val nz = g.upX / l
            val a = lower(g, nx, nz, lying, HAIR)
            val rests = if (a > 0f) ontoArm(pose, nx, nz, a) else a
            return if (abs(rests) < 1e-4f) null else FreeNeck(nx, nz, rests)
        }

        /** The turn about (nx, 0, nz) that leaves her skull [high] above [g], or as near as [lying] of her neck's limits allows. */
        private fun lower(g: Ground, nx: Float, nz: Float, lying: Float, high: Float): Float {
            val l = sqrt(g.upX * g.upX + g.upZ * g.upZ)
            val most = lying * limit(-g.upX / l, -g.upZ / l)
            val least = -lying * limit(g.upX / l, g.upZ / l)
            var lo = least; var hi = most
            return when {
                height(g, nx, nz, most) >= high -> most
                height(g, nx, nz, least) <= high -> least
                else -> {
                    repeat(STEPS) { val mid = 0.5f * (lo + hi); if (height(g, nx, nz, mid) > high) lo = mid else hi = mid }
                    0.5f * (lo + hi)
                }
            }
        }

        /** Her neck as she lies on her back with her lower back bent ([LyingBend]): her skull from [low] to [high] above the bed [g] under it. */
        fun onBed(g: Ground, low: Float, high: Float): FreeNeck? {
            val l = sqrt(g.upX * g.upX + g.upZ * g.upZ)
            val nx = -g.upZ / l; val nz = g.upX / l
            val a = lower(g, nx, nz, 1f, above(g).coerceIn(low, high))
            return if (abs(a) < 1e-3f) null else FreeNeck(nx, nz, a)
        }

        /** How far her skull is above [g] with her head in line with her back. */
        fun above(g: Ground): Float = height(g, 1f, 0f, 0f)

        /** How far her skull is above [g] with her head held off it as far as her neck goes. */
        fun highest(g: Ground): Float {
            val l = sqrt(g.upX * g.upX + g.upZ * g.upZ)
            return height(g, -g.upZ / l, g.upX / l, -limit(g.upX / l, g.upZ / l))
        }

        /** The most her neck bends toward (x, z), a unit direction across her body: an ellipse of the three limits. */
        private fun limit(x: Float, z: Float): Float {
            val a = x / SIDE; val b = z / (if (z < 0f) BACK else FRONT)
            return 1f / sqrt(a * a + b * b)
        }

        /** [a], or less where her head comes to rest on an arm of hers first: as far as it goes without moving into one. */
        private fun ontoArm(pose: FreeLegPose, nx: Float, nz: Float, a: Float): Float {
            // Along each free arm, as it is drawn: points on its bones and their flesh around them.
            val at = ArrayList<FloatArray>()
            for (side in floatArrayOf(-1f, 1f)) {
                val arm = BlossomArmIkRig.solveAllFoursSupportArm(side, back = pose.back, free = pose.arm(side) ?: continue,
                    ground = pose.ground, offAllFours = true)
                fun bone(p: Vec3, q: Vec3, rp: Float, rq: Float) {
                    for (i in 0..BONE_POINTS) {
                        val t = i.toFloat() / BONE_POINTS
                        at += floatArrayOf(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t, p.z + (q.z - p.z) * t, rp + (rq - rp) * t)
                    }
                }
                bone(arm.shoulder, arm.elbow, 0.40f, 0.32f)
                bone(arm.elbow, arm.wrist, 0.32f, 0.20f)
                // Her hand is flat: three lines across its width, and its thumb.
                val along = arm.poseHand.axisY; val across = arm.poseHand.axisX * side
                for (x in floatArrayOf(-0.18f, 0f, 0.18f))
                    bone(arm.wrist + across * x, arm.wrist + across * x + along * HAND, 0.16f, 0.12f)
                bone(arm.wrist + across * 0.25f + along * 0.3f, arm.wrist + across * 0.38f + along * 0.9f, 0.13f, 0.11f)
            }
            if (at.isEmpty()) return a
            /** How near the nearest arm is to her head turned by [t]: 1 touching, less inside. */
            fun nearest(t: Float): Float {
                val (c, axes) = skull(nx, nz, t)
                var lo = Float.MAX_VALUE
                for (p in at) {
                    var d2 = 0f
                    for (i in 0..2) {
                        val e = axes[i]
                        val d = ((p[0] - c[0]) * e[0] + (p[1] - c[1]) * e[1] + (p[2] - c[2]) * e[2]) / (FreeRoll.HEAD_R[i] + p[3])
                        d2 += d * d
                    }
                    lo = min(lo, d2)
                }
                return lo
            }
            // In small steps, so an arm in her head's way is not passed over; then to where it touches.
            var lo = 0f
            for (i in 1..ARM_STEPS) {
                val t = a * i / ARM_STEPS
                if (nearest(t) >= 1f) { lo = t; continue }
                var hi = t
                repeat(STEPS) { val mid = 0.5f * (lo + hi); if (nearest(mid) >= 1f) lo = mid else hi = mid }
                return lo
            }
            return a
        }

        /** Her skull ([FreeRoll.HEAD]) with her neck turned by [a] about (nx, 0, nz): its middle and its three axes. */
        private fun skull(nx: Float, nz: Float, a: Float): Pair<FloatArray, Array<FloatArray>> {
            val neck = FreeNeck(nx, nz, a)
            val c = FloatArray(3)
            val h = FreeRoll.HEAD
            neck.turn(h[0], h[1], h[2], a, c)
            val axes = Array(3) { i ->
                val e = FloatArray(3)
                neck.turn(h[0] + (if (i == 0) 1f else 0f), h[1] + (if (i == 1) 1f else 0f), h[2] + (if (i == 2) 1f else 0f), a, e)
                for (j in 0..2) e[j] -= c[j]
                e
            }
            return c to axes
        }

        /** How far her skull ([FreeRoll.HEAD]) is above [g] with her neck turned by [a] about (nx, 0, nz). */
        private fun height(g: Ground, nx: Float, nz: Float, a: Float): Float {
            val (c, axes) = skull(nx, nz, a)
            var r = 0f
            for (i in 0..2) {
                val d = (axes[i][0] * g.upX + axes[i][1] * g.upY + axes[i][2] * g.upZ) * FreeRoll.HEAD_R[i]
                r += d * d
            }
            return g.clear(c[0], c[1], c[2]) - sqrt(r)
        }
    }
}
