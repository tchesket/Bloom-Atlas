package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Beta Lab "Pelvis joint" (in progress, [OnBackTilt.pelvisJoint]) on her back: her pelvis turns as one piece toward
 * her feet by [ANGLE] about the pivot ([PIVOT_Y], [PIVOT_Z]), in place of the all-fours pelvis. Each point of her skin
 * turns about that one pivot by its own angle ([angle]), read from where it lies at rest (her body's bind position), so
 * posing her legs moves no skin into or out of her pelvis. The angle is the whole [ANGLE] over her pelvis (the vulva,
 * perineum, anus and cleft, with the inner thighs and cheeks around them) and fades out before her hips' outer side,
 * up her lower belly and back, down her upper thighs and onto the table. The table's share is read along the arc each
 * point travels, so skin turning down toward the table slows before it can overtake the skin below it (no fold under
 * her buttocks); nothing ends below the table top. The vaginal canal turns rigidly by the whole angle. The vertex
 * shader mirrors this (turnPelvisJoint).
 */
internal object PelvisJoint {
    /** How far her pelvis turns toward her feet: 40°, in radians. */
    const val ANGLE = 0.6981317f

    /**
     * Where the pivot sits on the line from deep behind the vulva, near the table (0), to the front of the vulva (1).
     * A higher pivot slides her mons less toward her feet and stretches her lower belly less, but turns the underside of
     * her buttocks down toward the table: past 0.55 a few triangles fold there with her legs flat.
     */
    const val T = 0.5f
    const val PIVOT_Y = -0.82f + 0.92f * T
    const val PIVOT_Z = -0.94f + 1.14f * T

    /**
     * The joint's one hip centre (per side, at +-[HIP_AX]): her leg rig swings the thighs about it (the full-front-thigh
     * hip), and the joint's pelvis carries it, so the hip the legs hang from and the hip the pelvis turns with are the
     * same point. The skinning pivot ([BlossomSdfBodyBuilder.HIP_PIVOT_Y]) is a separate thing and stays.
     */
    const val HIP_AX = BlossomSdfBodyBuilder.HIP_FULL_FRONT_AX
    const val HIP_Y = BlossomSdfBodyBuilder.HIP_FULL_FRONT_Y
    const val HIP_Z = BlossomSdfBodyBuilder.HIP_FULL_FRONT_Z

    /** Full share within [X_FULL] of the midline, none past [X_NONE]. */
    const val X_FULL = 0.50f
    const val X_NONE = 1.10f
    /** Full share below [HEAD_FULL] (rest y), none above [HEAD_NONE]: the turn fades up her lower belly and back. */
    const val HEAD_FULL = 0.35f
    const val HEAD_NONE = 1.85f
    /** None below [FEET_NONE], full above [FEET_FULL]: the turn fades out down her upper thighs, above mid-thigh. */
    const val FEET_NONE = -1.9f
    const val FEET_FULL = -1.0f
    /** None below [TABLE_NONE], full above [TABLE_FULL], along each point's arc: the turn fades onto the table. */
    const val TABLE_NONE = -1.20f
    const val TABLE_FULL = -0.70f
    /**
     * The front of her thighs stays out of the turn, handed over up the inner thigh wall: none of the hold within
     * [THIGH_X_NONE] of the midline (the pelvis core turns whole), all of it past [THIGH_X_FULL]; none at the back
     * ([THIGH_Z_NONE]), all of it on the front ([THIGH_Z_FULL]); and only below her groin ([THIGH_UP_FULL], gone by
     * [THIGH_UP_NONE]). Without it the turn's side fade ran straight down the front of each thigh as a hard line.
     */
    const val THIGH_X_NONE = 0.35f
    const val THIGH_X_FULL = 0.65f
    const val THIGH_Z_NONE = -0.10f
    const val THIGH_Z_FULL = 0.90f
    const val THIGH_UP_FULL = 0.60f
    const val THIGH_UP_NONE = 1.60f
    /** Steps along each point's arc for the table's share. */
    const val PATH_STEPS = 4

    private val cosA = cos(ANGLE)
    private val sinA = sin(ANGLE)

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** The share of the turn a point resting at (x, y, z) has before the table: her sides, belly, back and thighs. */
    fun reach(x: Float, y: Float, z: Float): Float {
        val thigh = ramp(abs(x), THIGH_X_NONE, THIGH_X_FULL) * ramp(z, THIGH_Z_NONE, THIGH_Z_FULL) *
            (1f - ramp(y, THIGH_UP_FULL, THIGH_UP_NONE))
        return (1f - ramp(abs(x), X_FULL, X_NONE)) * (1f - thigh) * (1f - ramp(y, HEAD_FULL, HEAD_NONE)) *
            ramp(y, FEET_NONE, FEET_FULL)
    }

    /**
     * How far (radians) a point resting at (x, y, z) turns: [reach] times the table's share, read in [PATH_STEPS] steps
     * along the arc the point travels about the pivot.
     */
    fun angle(x: Float, y: Float, z: Float): Float {
        val reach = reach(x, y, z)
        if (reach <= 0f) return 0f
        var a = 0f
        repeat(PATH_STEPS) {
            val zz = PIVOT_Z + sin(a) * (y - PIVOT_Y) + cos(a) * (z - PIVOT_Z)
            a += ANGLE / PATH_STEPS * reach * ramp(zz, TABLE_NONE, TABLE_FULL)
        }
        return a
    }

    /** How much of [ANGLE] a point turns by, 0..1, from where it lies at rest. */
    fun share(x: Float, y: Float, z: Float): Float = angle(x, y, z) / ANGLE

    /** Where a point of her skin drawn at (x, y, z), resting at ([bx], [by], [bz]), is once her pelvis has turned. */
    fun onBack(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray {
        val a = angle(bx, by, bz)
        if (a <= 0f) return floatArrayOf(x, y, z)
        val c = cos(a)
        val s = sin(a)
        val dy = y - PIVOT_Y
        val dz = z - PIVOT_Z
        // Lying on the table, nothing turns down through its top.
        val tz = maxOf(PIVOT_Z + s * dy + c * dz, minOf(z, BlossomBodyBuilder.MATTRESS_TOP_Z))
        return floatArrayOf(x, PIVOT_Y + c * dy - s * dz, tz)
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
