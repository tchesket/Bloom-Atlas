package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Beta Lab "Pelvis joint" (in progress, [OnBackTilt.pelvisJoint]) on her back: her pelvis turns as one piece toward
 * her feet by [ANGLE] about the pivot ([PIVOT_Y], [PIVOT_Z]), in place of the all-fours pelvis. Each point of her skin
 * turns by [ANGLE] times its share ([share]), read from where it lies at rest (her body's bind position), so posing
 * her legs moves no skin into or out of her pelvis. The share is 1 over her pelvis (the vulva, perineum, anus and
 * cleft, with the inner thighs and cheeks around them) and fades out before her hips' outer side, up her lower belly
 * and back, down her thighs and onto the table. The vaginal canal turns rigidly by the whole angle. The vertex shader
 * mirrors this (turnPelvisJoint).
 */
internal object PelvisJoint {
    /** How far her pelvis turns toward her feet: 40°, in radians. */
    const val ANGLE = 0.6981317f

    /**
     * Where the pivot sits on the line from deep behind the vulva, near the table (0), to the front of the vulva (1).
     * A higher pivot slides her mons less toward her feet and stretches her lower belly less, but sinks the underside
     * of her buttocks toward the table: from about 0.4 up the turn folds the skin there.
     */
    const val T = 0.25f
    const val PIVOT_Y = -0.82f + 0.92f * T
    const val PIVOT_Z = -0.94f + 1.14f * T

    /** Full share within [X_FULL] of the midline, none past [X_NONE]. */
    const val X_FULL = 0.50f
    const val X_NONE = 1.10f
    /** Full share below [HEAD_FULL] (rest y), none above [HEAD_NONE]: the turn fades up her lower belly and back. */
    const val HEAD_FULL = 0.35f
    const val HEAD_NONE = 1.85f
    /** None below [FEET_NONE], full above [FEET_FULL]: the turn fades down her thighs. */
    const val FEET_NONE = -2.3f
    const val FEET_FULL = -1.6f
    /** None below [TABLE_NONE], full above [TABLE_FULL]: the turn fades onto the table. */
    const val TABLE_NONE = -1.20f
    const val TABLE_FULL = -0.70f

    private val cosA = cos(ANGLE)
    private val sinA = sin(ANGLE)

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** How much of [ANGLE] a point turns by, 0..1, from where it lies at rest. */
    fun share(x: Float, y: Float, z: Float): Float =
        (1f - ramp(abs(x), X_FULL, X_NONE)) * (1f - ramp(y, HEAD_FULL, HEAD_NONE)) *
            ramp(y, FEET_NONE, FEET_FULL) * ramp(z, TABLE_NONE, TABLE_FULL)

    /** Where a point of her skin drawn at (x, y, z), resting at ([bx], [by], [bz]), is once her pelvis has turned. */
    fun onBack(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray {
        val w = share(bx, by, bz)
        if (w <= 0f) return floatArrayOf(x, y, z)
        val a = ANGLE * w
        val c = cos(a)
        val s = sin(a)
        val dy = y - PIVOT_Y
        val dz = z - PIVOT_Z
        return floatArrayOf(x, PIVOT_Y + c * dy - s * dz, PIVOT_Z + s * dy + c * dz)
    }

    /** [onBack] for a point at rest (not posed by her leg rig): items, fluids, landmarks and touch targets. */
    fun onBack(x: Float, y: Float, z: Float): FloatArray = onBack(x, y, z, x, y, z)

    /** A point of the canal (or anything held in it), turned rigidly by the full [ANGLE]. */
    fun turnY(y: Float, z: Float) = PIVOT_Y + cosA * (y - PIVOT_Y) - sinA * (z - PIVOT_Z)
    fun turnZ(y: Float, z: Float) = PIVOT_Z + sinA * (y - PIVOT_Y) + cosA * (z - PIVOT_Z)

    /** A direction in the y-z plane, turned by the full [ANGLE]. */
    fun turnDirY(dy: Float, dz: Float) = cosA * dy - sinA * dz
    fun turnDirZ(dy: Float, dz: Float) = sinA * dy + cosA * dz
}
