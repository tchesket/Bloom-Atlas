package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The shape of her hip with a leg raised ([LegRaise]), for the skin there to lie on ([LegRaiseSkin]): her pelvis where
 * it is, her buttock turned part of the way with the leg (the muscle stretching from her pelvis to her thigh), and her
 * upper leg as it lies on the bed, turned up about the hip; blended as her body is built
 * ([BlossomSdfBodyBuilder.evaluateBodySdf]) and kept off the bed. Skin turned only part of the way by the raise is
 * laid back onto this, so it cannot hang off in a lip or sweep out into a bulge.
 */
internal object LegRaiseHip {
    /** How much of the raise her buttock turns by about the hip. */
    internal var BUTTOCK_TURN = 0.85f
    /** The skin is laid onto the shape fully from this raise up (degrees), not at all with the leg down. */
    internal var FULL_FROM = 25f
    /** Not within this of her protected core; fully from twice as far. */
    internal var CORE_KEEP = 0.30f
    /** Steps toward the surface. */
    internal var STEPS = 2
    /** Only skin outside the shape is drawn in (a lip or bulge); skin inside it is left. */
    internal var INWARD_ONLY = true
    /** How much of the way onto the surface. */
    internal var AMOUNT = 0.5f

    private fun smin(a: Float, b: Float, k: Float): Float {
        val h = (k - abs(a - b)).coerceAtLeast(0f) / k
        return min(a, b) - h * h * h * k * (1f / 6f)
    }

    private fun smax(a: Float, b: Float, k: Float): Float = -smin(-a, -b, k)

    private fun sdEllipsoid(px: Float, py: Float, pz: Float, rx: Float, ry: Float, rz: Float): Float {
        val k0x = px / rx; val k0y = py / ry; val k0z = pz / rz
        val k0 = sqrt(k0x * k0x + k0y * k0y + k0z * k0z)
        if (k0 < 1e-6f) return -min(rx, min(ry, rz))
        val k1x = px / (rx * rx); val k1y = py / (ry * ry); val k1z = pz / (rz * rz)
        val k1 = sqrt(k1x * k1x + k1y * k1y + k1z * k1z)
        return k0 * (k0 - 1f) / k1
    }

    /** ([y], [z]) turned back down about [hip] by [deg] (the inverse of the raise's turn), into [out] (y, z). */
    private fun unturn(y: Float, z: Float, hip: BlossomArmIkRig.Vec3, deg: Float, out: FloatArray) {
        val a = deg * (Math.PI.toFloat() / 180f)
        val c = cos(a); val s = sin(a)
        val dy = y - hip.y; val dz = z - hip.z
        out[0] = hip.y + dy * c - dz * s
        out[1] = hip.z + dz * c + dy * s
    }

    /** The point as it was posed on the bed taken back to where the leg rests (its femur frames), into [out]. */
    private fun toRest(x: Float, y: Float, z: Float, leg: BlossomLegIkRig.SideLegIkSolution, out: FloatArray) {
        if (leg.isRestPose) { out[0] = x; out[1] = y; out[2] = z; return }
        val p = leg.poseFemur; val r = leg.restFemur
        val dx = x - p.origin.x; val dy = y - p.origin.y; val dz = z - p.origin.z
        val a = dx * p.axisX.x + dy * p.axisX.y + dz * p.axisX.z
        val b = dx * p.axisY.x + dy * p.axisY.y + dz * p.axisY.z
        val c = dx * p.axisZ.x + dy * p.axisZ.y + dz * p.axisZ.z
        out[0] = r.origin.x + a * r.axisX.x + b * r.axisY.x + c * r.axisZ.x
        out[1] = r.origin.y + a * r.axisX.y + b * r.axisY.y + c * r.axisZ.y
        out[2] = r.origin.z + a * r.axisX.z + b * r.axisY.z + c * r.axisZ.z
    }

    private val yz = FloatArray(2)
    private val rest = FloatArray(3)

    /** How far ([x], [y], [z]) is outside her posed hip ([legs] as raised); below 0 inside. */
    fun distance(x: Float, y: Float, z: Float, legs: BlossomLegIkRig.LegPairIkSolution): Float {
        val leg = if (x < 0f) legs.left else legs.right
        val side = if (x < 0f) -1f else 1f
        val parts = BlossomSdfBodyBuilder.evaluateBodySdfBreakdown(x, y, z)
        val cleft = parts.dPelvis - smin(parts.dTorso, parts.dGlute, 0.36f)
        // Her buttock, turned part of the way with her leg.
        unturn(y, z, leg.hip, leg.raise * BUTTOCK_TURN, yz)
        val glute = sdEllipsoid(abs(x) - 0.78f, yz[0] + 0.46f, yz[1] + 0.59f, 0.86f, 0.56f, 0.52f)
        val pelvis = smin(parts.dTorso, glute, 0.36f) + cleft
        // Her upper leg: turned back down, then back to where it rests from how it lies on the bed.
        unturn(y, z, leg.hip, leg.raise, yz)
        toRest(x, yz[0], yz[1], leg.lying ?: leg, rest)
        val across = side * rest[0]
        val upper = BlossomSdfBodyBuilder.evaluateUpperLegSdf(max(0f, across), rest[1], rest[2]) + max(0f, -across)
        val body = smin(pelvis, upper, 0.42f)
        return smax(body, BlossomSdfBodyBuilder.mattressSurfaceZ(y) + 0.005f - z, 0.12f)
    }

    /** The way out of her posed hip at ([x], [y], [z]) (unnormalised gradient of [distance]) into [out]. */
    fun gradient(x: Float, y: Float, z: Float, legs: BlossomLegIkRig.LegPairIkSolution, out: FloatArray) {
        val h = 0.01f
        out[0] = (distance(x + h, y, z, legs) - distance(x - h, y, z, legs)) / (2f * h)
        out[1] = (distance(x, y + h, z, legs) - distance(x, y - h, z, legs)) / (2f * h)
        out[2] = (distance(x, y, z + h, legs) - distance(x, y, z - h, legs)) / (2f * h)
    }

    /** How strongly skin is laid onto the shape at [deg] of raise. */
    fun strength(deg: Float): Float {
        val t = (deg / FULL_FROM).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** The point at [o] in [d] moved [w] (0..1) of the way onto her posed hip's surface; how far it moved. */
    fun lay(d: FloatArray, o: Int, legs: BlossomLegIkRig.LegPairIkSolution, w: Float, g: FloatArray): Float {
        if (w <= 0f) return 0f
        var x = d[o]; var y = d[o + 1]; var z = d[o + 2]
        if (INWARD_ONLY && distance(x, y, z, legs) <= 0f) return 0f
        repeat(STEPS) {
            val f = distance(x, y, z, legs)
            gradient(x, y, z, legs, g)
            val gl2 = g[0] * g[0] + g[1] * g[1] + g[2] * g[2]
            if (gl2 < 1e-8f) return@repeat
            x -= f * g[0] / gl2; y -= f * g[1] / gl2; z -= f * g[2] / gl2
        }
        val ww = w * AMOUNT
        val mx = ww * (x - d[o]); val my = ww * (y - d[o + 1]); val mz = ww * (z - d[o + 2])
        d[o] += mx; d[o + 1] += my; d[o + 2] += mz
        return sqrt(mx * mx + my * my + mz * mz)
    }

    /** The normal at [o] in [d] turned [w] of the way toward her posed hip's. */
    fun layNormal(d: FloatArray, o: Int, legs: BlossomLegIkRig.LegPairIkSolution, w: Float, g: FloatArray) {
        gradient(d[o], d[o + 1], d[o + 2], legs, g)
        val gl = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2])
        if (gl < 1e-6f) return
        var nx = d[o + 3] + w * (g[0] / gl - d[o + 3]); var ny = d[o + 4] + w * (g[1] / gl - d[o + 4]); var nz = d[o + 5] + w * (g[2] / gl - d[o + 5])
        val nl = sqrt(nx * nx + ny * ny + nz * nz)
        if (nl < 1e-6f) return
        d[o + 3] = nx / nl; d[o + 4] = ny / nl; d[o + 5] = nz / nl
    }
}
