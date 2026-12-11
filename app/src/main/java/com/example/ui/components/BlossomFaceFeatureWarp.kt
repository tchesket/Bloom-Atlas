package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * v87 feature proportions toward the reference renders, as one smooth warp of the v84 head frame.
 *
 * Everything on the v84 head is authored in head-local "sculpt" coordinates (eye centres, lid curves,
 * lip parting line, oral sleeve, teeth). Rather than re-authoring all of those constants, the head
 * frame itself is warped: [BlossomUpperBodyBuilder.v84HeadLocalToWorld] applies [forward] before the
 * rigid head transform and [BlossomUpperBodyBuilder.v84HeadWorldToLocal] applies [inverse] after it.
 * Builders, the SDF projection, blink / lash / jaw rigs and touch mapping therefore keep working in
 * sculpt space unchanged, and the fragment shader undoes the same warp (`faceWarpInv`, kept in sync
 * with this file in VulvaGlRenderer) before its sculpt-space lip, lid and brow masks.
 *
 * The warp is a displacement field D, so forward(p) = p + D(p):
 * - Eyes: a uniform scale of [EYE_SCALE] about each eyeball centre inside [EYE_R0] (eyeball, lids,
 *   lashes stay rigid and spherical), set back by [EYE_SHIFT_Z] so the cornea does not push forward,
 *   fading smoothly to zero at [EYE_R1] (< the eye's distance to the midline, so the nose is untouched).
 * - Lower face: a vertical shift that lengthens the nose base, philtrum and upper lip (fuller upper
 *   lip), lowers the mouth by ~0.04 and the chin by ~0.03, fading out toward the ears and the neck.
 * - Mouth: a gentle horizontal widening of the lip band ([MOUTH_WIDEN]).
 * Every component keeps the Jacobian well away from zero, so the map is a smooth bijection and the
 * fixed-point [inverse] converges in a few steps.
 */
internal object BlossomFaceFeatureWarp {
    const val EYE_SCALE = 1.12f
    const val EYE_SHIFT_Z = -0.030f
    private const val EYE_R0 = 0.150f
    private const val EYE_R1 = 0.248f
    // Outer-canthus lift (positive canthal tilt) as a small roll of each eye core about its centre
    private const val EYE_ROLL_SIN = 0.0698f // 4 degrees
    private const val EYE_ROLL_COS = 0.99756f
    private const val EYE_CX = BlossomCraniofacialV84Builder.EYE_CENTER_X
    private const val EYE_CY = BlossomCraniofacialV84Builder.EYE_CENTER_Y
    private const val EYE_CZ = BlossomCraniofacialV84Builder.EYE_CENTER_Z

    /** Eyeball centre z after the warp (the eye core moves rigidly by [EYE_SHIFT_Z]). */
    const val EYE_CENTER_Z_WARPED = EYE_CZ + EYE_SHIFT_Z

    private const val MOUTH_WIDEN = 0.09f

    private val scratch = ThreadLocal.withInitial { FloatArray(3) }

    private fun ss(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Vertical lower-face shift profile (sculpt y -> dy); zero above y = -0.15 and below y = -1.0. */
    internal fun lowerFaceShiftY(y: Float): Float =
        -0.024f * (1f - ss(-0.36f, -0.15f, y)) -
            0.020f * (1f - ss(-0.44f, -0.34f, y)) -
            0.025f * (1f - ss(-0.72f, -0.56f, y)) +
            0.069f * (1f - ss(-1.00f, -0.74f, y))

    /** Writes D(x, y, z) into [out]; returns false (and zeros) where the warp is the identity. */
    internal fun displacement(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        var dx = 0f
        var dy = 0f
        var dz = 0f
        val ax = abs(x)
        var any = false
        if (y > -0.17f && y < 0.235f && z > 0.04f) {
            val ex = ax - EYE_CX
            val ey = y - EYE_CY
            val ez = z - EYE_CZ
            // Falloff distance: tighter toward the brow (sy) so the brow stays put while the eye sets back,
            // and stretched behind the eyeball (sz) so the interior never folds.
            val sy = if (ey > 0f) 1.35f else 1.15f
            val sz = if (ez < 0f) 0.5f else 1f
            val r2 = ex * ex + (ey * sy) * (ey * sy) + (ez * sz) * (ez * sz)
            if (r2 < EYE_R1 * EYE_R1) {
                val phi = 1f - ss(EYE_R0, EYE_R1, sqrt(r2))
                // Core map: c + EYE_SCALE * Roll(p - c) + (0, 0, EYE_SHIFT_Z)
                val rx = ex * EYE_ROLL_COS - ey * EYE_ROLL_SIN
                val ry = ex * EYE_ROLL_SIN + ey * EYE_ROLL_COS
                val dEx = (EYE_SCALE * rx - ex) * phi
                dx += if (x < 0f) -dEx else dEx
                dy += (EYE_SCALE * ry - ey) * phi
                dz += ((EYE_SCALE - 1f) * ez + EYE_SHIFT_Z) * phi
                any = true
            }
        }
        // Brow and lower forehead forward (soft nasion, eyes sit under the brow) and cheekbones forward
        // (eyes sit above and behind the malar eminence), as in the reference profile.
        if (y > -0.30f && y < 0.80f && z > 0.36f && ax < 0.62f) {
            val fy = ss(0.06f, 0.24f, y) * (1f - ss(0.40f, 0.78f, y))
            val brow = 0.050f * fy * exp(-(ax / 0.34f) * (ax / 0.34f)) * (1f - ss(0.46f, 0.62f, ax)) * ss(0.40f, 0.62f, z)
            val cxk = (ax - 0.28f) / 0.10f
            val cyk = (y + 0.09f) / 0.075f
            val cheek = 0.030f * exp(-cxk * cxk - cyk * cyk) * ss(0.50f, 0.64f, z)
            dz += brow + cheek
            any = true
        }
        if (y < -0.13f && y > -1.0f && z > -0.02f && ax < 0.58f) {
            val f = (1f - ss(0.30f, 0.58f, ax)) * ss(-0.02f, 0.28f, z)
            if (f > 0f) {
                dy += lowerFaceShiftY(y) * f
                val gy = (y + 0.43f) / 0.075f
                val g = exp(-gy * gy) * (1f - ss(0.17f, 0.36f, ax)) * ss(0.25f, 0.45f, z)
                dx += x * MOUTH_WIDEN * g * f
                // Soften the mentolabial fold under the lower lip
                val mx = ax / 0.10f
                val my = (y + 0.53f) / 0.035f
                dz += 0.010f * exp(-mx * mx - my * my) * ss(0.60f, 0.74f, z) * f
                // Lips sit slightly less proud of the face (reference profile)
                val ly = (y + 0.425f) / 0.065f
                dz -= 0.012f * exp(-ly * ly) * (1f - ss(0.12f, 0.30f, ax)) * ss(0.55f, 0.72f, z) * f
                // Broader, rounder chin front
                val cy = (y + 0.66f) / 0.08f
                dx += x * 0.10f * exp(-cy * cy) * (1f - ss(0.18f, 0.40f, ax)) * f
                any = true
            }
        }
        out[0] = dx
        out[1] = dy
        out[2] = dz
        return any
    }

    /** Sculpt-space head-local point -> warped head-local point. */
    internal fun forward(x: Float, y: Float, z: Float, out: FloatArray) {
        val d = scratch.get()!!
        displacement(x, y, z, d)
        out[0] = x + d[0]
        out[1] = y + d[1]
        out[2] = z + d[2]
    }

    /** Warped head-local point -> sculpt-space head-local point (fixed-point inverse of [forward]). */
    internal fun inverse(px: Float, py: Float, pz: Float, out: FloatArray) {
        val d = scratch.get()!!
        if (!displacement(px, py, pz, d)) {
            // The warp is a bijection that is the identity outside its support, so it maps the support
            // onto itself: a point outside it is its own source.
            out[0] = px
            out[1] = py
            out[2] = pz
            return
        }
        var qx = px - d[0]
        var qy = py - d[1]
        var qz = pz - d[2]
        for (iter in 0 until 14) {
            displacement(qx, qy, qz, d)
            val nx = px - d[0]
            val ny = py - d[1]
            val nz = pz - d[2]
            val err = abs(nx - qx) + abs(ny - qy) + abs(nz - qz)
            qx = nx
            qy = ny
            qz = nz
            if (err < 1e-7f) break
        }
        out[0] = qx
        out[1] = qy
        out[2] = qz
    }
}
