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
    fun onBack(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray =
        turn(x, y, z, bx, by, bz, table = true)

    /** The turn about the pivot; lying on the [table], nothing ends below its top. */
    private fun turn(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float, table: Boolean): FloatArray {
        val a = angle(bx, by, bz)
        if (a <= 0f) return floatArrayOf(x, y, z)
        val c = cos(a)
        val s = sin(a)
        val dy = y - PIVOT_Y
        val dz = z - PIVOT_Z
        val tz = PIVOT_Z + s * dy + c * dz
        return floatArrayOf(x, PIVOT_Y + c * dy - s * dz,
            if (table) maxOf(tz, minOf(z, BlossomBodyBuilder.MATTRESS_TOP_Z)) else tz)
    }

    /**
     * On all fours her back arches: everything below her waist turns up as one piece along [SitUpBend]'s arc bent the
     * other way, by this angle (15°); her chest, arms and head stay where they are.
     */
    const val ARCH = -0.2617994f

    /** Posed above this height a point rides with her chest: her arms on all fours. */
    const val ARCH_CHEST_Y = 3.0f

    /**
     * The height along the arc a point drawn at height [y] and resting at height [by] takes in the arch: her arms by
     * where they are posed (up by her chest), everything else by the lower of the two, so her legs stay with her pelvis
     * however they are posed.
     */
    fun archAt(y: Float, by: Float): Float = if (y > ARCH_CHEST_Y) y else minOf(y, by)

    /** Where a point drawn at (x, y, z) is once her back arches, its place along the arc read at [arcY]. */
    fun arch(x: Float, y: Float, z: Float, arcY: Float): FloatArray {
        val out = FloatArray(3)
        SitUpBend.bendAt(x, y, z, arcY, ARCH, out)
        SitUpBend.upperInverse(out[0], out[1], out[2], ARCH, out)
        return out
    }

    /**
     * The table under her on all fours, carried back into her pelvis's frame (before the arch), where her leg rig
     * poses her legs: its up and forward directions are the table's turned by [ARCH], and [tableHeight] is how far a
     * point there is above the table (along up), so a leg posed against this plane lands on the table once arched.
     */
    val tableUpY = cos(ARCH) * BlossomBodyBuilder.ALL_FOURS_UP_Y - sin(ARCH) * BlossomBodyBuilder.ALL_FOURS_UP_Z
    val tableUpZ = sin(ARCH) * BlossomBodyBuilder.ALL_FOURS_UP_Y + cos(ARCH) * BlossomBodyBuilder.ALL_FOURS_UP_Z
    val tableFwdY = cos(ARCH) * BlossomBodyBuilder.ALL_FOURS_FWD_Y - sin(ARCH) * BlossomBodyBuilder.ALL_FOURS_FWD_Z
    val tableFwdZ = sin(ARCH) * BlossomBodyBuilder.ALL_FOURS_FWD_Y + cos(ARCH) * BlossomBodyBuilder.ALL_FOURS_FWD_Z
    private val tableLevel: Float = FloatArray(3).let {
        // A point on the table, carried back through the arch's lower-body turn (the inverse of upperInverse).
        SitUpBend.upper(0f, 0.72f, BlossomBodyBuilder.allFoursTableSurfaceZ(0.72f), ARCH, it)
        tableUpY * it[1] + tableUpZ * it[2]
    }

    /** How far the point (y, z) in her pelvis's frame is above the table (along [tableUpY], [tableUpZ]). */
    fun tableHeight(y: Float, z: Float): Float = tableUpY * y + tableUpZ * z - tableLevel

    /**
     * Keeps the point at [p] ([iy], [iz] its y and z) at least [padZ] above the table in her pelvis's frame; [padZ] is
     * measured as the all-fours table clamps measure theirs, along z.
     */
    fun keepAboveTable(p: FloatArray, iy: Int, iz: Int, padZ: Float) {
        val pad = padZ * -BlossomBodyBuilder.ALL_FOURS_UP_Z
        val h = tableHeight(p[iy], p[iz])
        if (h < pad) {
            p[iy] += tableUpY * (pad - h)
            p[iz] += tableUpZ * (pad - h)
        }
    }

    /** A point carried by the arch's lower-body turn (below the arc: her pelvis and legs). */
    fun archLower(x: Float, y: Float, z: Float): FloatArray = FloatArray(3).also {
        SitUpBend.upperInverse(x, y, z, ARCH, it)
    }

    /** A direction in the y-z plane carried with her pelvis by the arch (everything below the arc turns by -[ARCH]). */
    fun archDirY(dy: Float, dz: Float) = cos(-ARCH) * dy - sin(-ARCH) * dz
    fun archDirZ(dy: Float, dz: Float) = sin(-ARCH) * dy + cos(-ARCH) * dz

    /**
     * On all fours with the joint: where a point of her skin drawn at (x, y, z), resting at ([bx], [by], [bz]), is: her
     * pelvis turned (no table under her pelvis here), then her back arched.
     */
    fun allFours(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray {
        val q = turn(x, y, z, bx, by, bz, table = false)
        return arch(q[0], q[1], q[2], archAt(q[1], by))
    }

    /** [allFours] for a point at rest: items, fluids, landmarks and touch targets. */
    fun allFours(x: Float, y: Float, z: Float): FloatArray = allFours(x, y, z, x, y, z)

    /**
     * Where a rest point is drawn on all fours: through the joint when it is on, else the all-fours pelvis
     * ([AllFoursPelvis.surface], with her leg spreads).
     */
    fun allFoursSurface(s: VulvaDeformationState, x: Float, y: Float, z: Float): FloatArray =
        if (s.vulvaRealism.pelvisJoint) allFours(x, y, z)
        else AllFoursPelvis.surface(x, y, z, s.leftLegSpread, s.rightLegSpread)

    /** [onBack] for a point at rest (not posed by her leg rig): items, fluids, landmarks and touch targets. */
    fun onBack(x: Float, y: Float, z: Float): FloatArray = onBack(x, y, z, x, y, z)

    /** A point of the canal (or anything held in it), turned rigidly by the full [ANGLE]. */
    fun turnY(y: Float, z: Float) = PIVOT_Y + cosA * (y - PIVOT_Y) - sinA * (z - PIVOT_Z)
    fun turnZ(y: Float, z: Float) = PIVOT_Z + sinA * (y - PIVOT_Y) + cosA * (z - PIVOT_Z)

    /** A direction in the y-z plane, turned by the full [ANGLE]. */
    fun turnDirY(dy: Float, dz: Float) = cosA * dy - sinA * dz
    fun turnDirZ(dy: Float, dz: Float) = sinA * dy + cosA * dz
}
