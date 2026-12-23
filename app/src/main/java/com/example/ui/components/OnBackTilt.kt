package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Beta Lab "On-back exam angle": on her back the vulva, perineum and vaginal canal turn toward her feet about the
 * front of the vulva, so the vulva faces down the table at about 40° and sits lower, closer to the anus, with the canal
 * running up toward her sacrum, as on an exam table. Without it the vulva faces the ceiling and the canal runs almost
 * straight down into the table.
 *
 * The shader's `tiltOnBack` turns the skin and the canal; this is its exact CPU counterpart for everything placed on
 * the skin or in the canal: items, fluids, finger targets, touch hits, labels and camera targets.
 *
 * The skin turns by [ANGLE] × [weight] about the hinge, in the y-z plane. The weight is 1 over the whole vulva and the
 * vaginal opening (so the rigidly turned canal meets the skin exactly), and falls off toward the thighs, in front of
 * the hinge (the mons stays put), away from the hinge (the buttocks and the cleft follow less and less) and near the
 * table.
 */
internal object OnBackTilt {
    /** How far the vulva turns toward her feet: 40°, in radians. */
    const val ANGLE = 0.6981317f
    /** The hinge, in the rest shape: at the front of the vulva, in front of the clitoris. */
    const val HINGE_Y = 0.30f
    const val HINGE_Z = 0.15f
    /** Full turn within [X_FULL] of the midline, none past [X_NONE]. */
    const val X_FULL = 0.30f
    const val X_NONE = 0.95f
    /** Full turn behind [FRONT_FULL] (relative to the hinge, along y), none in front of [FRONT_NONE]: the mons stays. */
    const val FRONT_FULL = -0.10f
    const val FRONT_NONE = 0.20f
    /** Full turn within [R_FULL] of the hinge (the vulva and the whole vaginal opening), none past [R_NONE]. */
    const val R_FULL = 0.72f
    const val R_NONE = 1.75f
    /** None below [Z_NONE], near the table; full above [Z_FULL]. */
    const val Z_NONE = -1.0f
    const val Z_FULL = -0.7f

    private val cosA = cos(ANGLE)
    private val sinA = sin(ANGLE)

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** How much of [ANGLE] a rest point turns by, 0..1. */
    fun weight(x: Float, y: Float, z: Float): Float {
        val dy = y - HINGE_Y
        val dz = z - HINGE_Z
        val r = sqrt(dy * dy + dz * dz)
        return (1f - ramp(abs(x), X_FULL, X_NONE)) * (1f - ramp(dy, FRONT_FULL, FRONT_NONE)) *
            (1f - ramp(r, R_FULL, R_NONE)) * ramp(z, Z_NONE, Z_FULL)
    }

    /** Where a rest point of the skin is once turned. */
    fun surface(x: Float, y: Float, z: Float): FloatArray {
        val w = weight(x, y, z)
        if (w <= 0f) return floatArrayOf(x, y, z)
        val a = ANGLE * w
        val c = cos(a)
        val s = sin(a)
        val dy = y - HINGE_Y
        val dz = z - HINGE_Z
        return floatArrayOf(x, HINGE_Y + c * dy - s * dz, HINGE_Z + s * dy + c * dz)
    }

    /** A point of the canal (or anything held in it), turned rigidly by the full [ANGLE]. */
    fun turnY(y: Float, z: Float) = HINGE_Y + cosA * (y - HINGE_Y) - sinA * (z - HINGE_Z)
    fun turnZ(y: Float, z: Float) = HINGE_Z + sinA * (y - HINGE_Y) + cosA * (z - HINGE_Z)

    /** A direction in the y-z plane, turned by the full [ANGLE]. */
    fun turnDirY(dy: Float, dz: Float) = cosA * dy - sinA * dz
    fun turnDirZ(dy: Float, dz: Float) = sinA * dy + cosA * dz

    /** Whether the turn applies: the beta is on and she is on her back. */
    fun active(s: VulvaDeformationState) = s.vulvaRealism.onBackExamAngle && !s.allFoursMode
}
