package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Settings "Muscles that firm": her biceps rises as her elbow bends, the back of her upper arm firms while that hand
 * carries her on all fours, her shoulder rounds as her arm goes up, and her calf firms while that leg carries her
 * standing.
 *
 * Each is a small bump added to the skin at rest, before the arm or leg is posed, so it goes along with the bone. How
 * large it is follows from the solved pose alone: 0 at rest, and the same pose always gives the same shape. A muscle
 * that shortens also thins a little toward its tendon. Only skin close round the bones of her upper arms and shins is
 * reached: her chest, trunk, thighs and feet are not.
 */
internal object MuscleFirming {
    /** Where each skinned vertex lies round its bone at rest: [WIDTH] floats each. */
    class Limb(val place: FloatArray, val axis: Array<Vec3>, val length: Float)

    /** Share along the bone, direction off it (3), 1 / distance off it, how much of a bump it takes. */
    private const val WIDTH = 6

    /** A bump of [height] at [centre] along the bone, [width] long, thinning the skin by [thin] at [tendon]. */
    private class Belly(val centre: Float, val width: Float, val height: Float, val tendon: Float, val tendonWidth: Float, val thin: Float)

    private val BICEPS = Belly(0.51f, 0.155f, 0.074f, 0.82f, 0.085f, 0.014f)
    private val TRICEPS = Belly(0.42f, 0.170f, 0.046f, 0.76f, 0.090f, 0.008f)
    private val DELTOID = Belly(0.13f, 0.140f, 0.046f, 0.42f, 0.080f, 0.012f)
    private val CALF = Belly(0.28f, 0.120f, 0.074f, 0.57f, 0.090f, 0.010f)

    /** How far one arm's or leg's muscles are firmed (0..1) and which way each rises, off the bone at rest. */
    class Pull(private val amounts: FloatArray, private val ways: Array<Vec3>, private val bellies: IntArray) {
        val any: Boolean get() = amounts.any { it > 0f }

        /** Adds this pull to vertex [k]'s rest position and normal in [pn] (normal left unnormalised). */
        fun apply(limb: Limb, k: Int, side: Int, pn: FloatArray) {
            val o = k * WIDTH
            val takes = limb.place[o + 5]
            if (takes <= 0f) return
            val u = limb.place[o]
            val rx = limb.place[o + 1]; val ry = limb.place[o + 2]; val rz = limb.place[o + 3]
            val near = limb.place[o + 4]
            var rise = 0f
            var gx = 0f; var gy = 0f; var gz = 0f
            val a = limb.axis[side]
            for (m in amounts.indices) {
                if (amounts[m] <= 0f) continue
                val b = ALL[bellies[m]]
                val e = (u - b.centre) / b.width; val t = (u - b.tendon) / b.tendonWidth
                val up = b.height * exp(-e * e); val down = b.thin * exp(-t * t)
                val w = ways[m]
                val c = rx * w.x + ry * w.y + rz * w.z
                val half = 0.5f * (1f + c)
                val round = half * half * half
                val s = amounts[m] * takes
                rise += s * (up - down) * round
                val along = s * round * (-2f * e / b.width * up + 2f * t / b.tendonWidth * down) / limb.length
                val across = s * (up - down) * 1.5f * half * half * near
                gx += a.x * along + (w.x - rx * c) * across
                gy += a.y * along + (w.y - ry * c) * across
                gz += a.z * along + (w.z - rz * c) * across
            }
            val out = pn[3] * rx + pn[4] * ry + pn[5] * rz
            pn[0] += rx * rise; pn[1] += ry * rise; pn[2] += rz * rise
            pn[3] -= gx * out; pn[4] -= gy * out; pn[5] -= gz * out
        }
    }

    private val ALL = arrayOf(BICEPS, TRICEPS, DELTOID, CALF)
    private val ARM = intArrayOf(0, 1, 2)
    private val LEG = intArrayOf(3)

    /** [side]'s index in [Limb.axis]. */
    fun index(side: Float) = if (side < 0f) 0 else 1

    /** Her upper arms' skin among [posNorm] (6 floats per vertex), kept clear of her chest and trunk. */
    fun upperArms(posNorm: FloatArray, sides: FloatArray): Limb = limb(posNorm, sides,
        Vec3(BlossomArmIkRig.SHOULDER_AX, BlossomArmIkRig.SHOULDER_Y, BlossomArmIkRig.SHOULDER_Z),
        Vec3(BlossomArmIkRig.ELBOW_AX, BlossomArmIkRig.ELBOW_Y, BlossomArmIkRig.ELBOW_Z)) { k, off ->
        // Out from her side by more at the armpit's height, whose folded skin is left alone.
        val y = posNorm[k * 6 + 1].coerceAtMost(3.64f)
        smoothStep(1.17f, 1.42f, abs(posNorm[k * 6]) + 0.35f * (3.2f - y)) * (1f - smoothStep(0.46f, 0.62f, off))
    }

    /** Her shins' skin; [shin] is each vertex's share of the shin's bone. */
    fun calves(posNorm: FloatArray, sides: FloatArray, shin: FloatArray): Limb = limb(posNorm, sides,
        Vec3(BlossomLegIkRig.KNEE_AX, BlossomLegIkRig.KNEE_Y, BlossomLegIkRig.KNEE_Z),
        Vec3(BlossomLegIkRig.ANKLE_AX, BlossomLegIkRig.ANKLE_Y, BlossomLegIkRig.ANKLE_Z)) { k, off ->
        smoothStep(0.5f, 1f, shin[k]) * (1f - smoothStep(0.62f, 0.80f, off))
    }

    private fun limb(posNorm: FloatArray, sides: FloatArray, from: Vec3, to: Vec3, takes: (Int, Float) -> Float): Limb {
        val out = FloatArray(sides.size * WIDTH)
        val d = to - from
        val length = d.len()
        for (k in sides.indices) {
            val s = if (sides[k] < 0f) -1f else 1f
            val vx = posNorm[k * 6] * s - from.x; val vy = posNorm[k * 6 + 1] - from.y; val vz = posNorm[k * 6 + 2] - from.z
            val u = (vx * d.x + vy * d.y + vz * d.z) / (length * length)
            // Off the bone's line, past its ends too: the way off it never turns suddenly there.
            val ox = vx - d.x * u; val oy = vy - d.y * u; val oz = vz - d.z * u
            val off = sqrt(ox * ox + oy * oy + oz * oz)
            if (u < -0.6f || u > 1.1f || off < 1e-3f) continue
            val o = k * WIDTH
            out[o] = u
            out[o + 1] = ox / off * s; out[o + 2] = oy / off; out[o + 3] = oz / off
            out[o + 4] = 1f / off.coerceAtLeast(0.12f)
            // Close to the line (the cap of the shoulder above the bone) "off it" has no way: no bump there.
            out[o + 5] = takes(k, off) * smoothStep(0.05f, 0.20f, off)
        }
        val a = d * (1f / length)
        return Limb(out, arrayOf(Vec3(-a.x, a.y, a.z), a), length)
    }

    /** One arm's muscles in the pose [sol]; [carries]: its hand holds her up on all fours. Null: nothing to add. */
    fun arm(sol: BlossomArmIkRig.SideArmIkSolution, frames: BlossomArmIkRig.ArmSkinFrames, carries: Boolean): Pull? {
        val rest = sol.restUpper.axisY; val upper = sol.poseUpper.axisY; val fore = sol.poseForearm.axisY
        val bend = angle(upper, fore) - angle(rest, sol.restForearm.axisY)
        val biceps = smoothStep(0.15f, 1.75f, bend)
        val shoulder = smoothStep(0.30f, 1.40f, angle(rest, upper))
        val triceps = if (carries) 1f else 0f
        // The side her forearm folds to, on her skin at rest: where that is depends on how her arm is turned.
        val at = sol.restUpper.origin + rest * (BICEPS.centre * frames.upperLen)
        val m = FloatArray(9)
        BlossomArmIkRig.upperSkinRotation(frames, sol, at.x, at.y, at.z, m)
        val f = fore - upper * fore.dot(upper)
        val back = Vec3(m[0] * f.x + m[3] * f.y + m[6] * f.z, m[1] * f.x + m[4] * f.y + m[7] * f.z, m[2] * f.x + m[5] * f.y + m[8] * f.z)
        val inside = (back - rest * back.dot(rest)).let { if (it.len() < 1e-3f) front(rest) else it.normalized() }
        val outward = (Vec3(sol.side, 0f, 0f) - rest * (sol.side * rest.x)).normalized()
        val cap = (outward + front(rest) * 0.55f).normalized()
        return Pull(floatArrayOf(biceps, triceps, shoulder), arrayOf(inside, inside * -1f, cap), ARM).takeIf { it.any }
    }

    /** One calf in the pose [sol]: firm with the share of her it carries standing; pointed, only a little. Null: nothing. */
    fun calf(sol: BlossomLegIkRig.SideLegIkSolution): Pull? {
        if (sol.isRestPose) return null
        val free = sol.free
        val share = if (free?.position == FreePosition.STANDING) (free.balance?.share(sol.side) ?: 0.5f).coerceIn(0f, 1f) else 0f
        // Half of her on each leg already firms them most of the way.
        val carrying = share * (1.7f - 0.7f * share)
        val pointed = 0.25f * smoothStep(0.64f, 1f, sol.poseShin.axisY.dot(sol.poseFoot.axisY))
        val shin = sol.restShin.axisY
        // Behind the shin: away from where the toes point.
        val toe = sol.restFoot.axisY
        val behind = (toe - shin * toe.dot(shin)).normalized() * -1f
        return Pull(floatArrayOf((carrying + pointed).coerceAtMost(1f)), arrayOf(behind), LEG).takeIf { it.any }
    }

    private fun front(along: Vec3) = (Vec3(0f, 0f, 1f) - along * along.z).normalized()
    private fun angle(a: Vec3, b: Vec3) = acos(a.dot(b).coerceIn(-1f, 1f))
    private fun smoothStep(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
}
