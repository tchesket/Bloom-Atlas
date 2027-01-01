package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Beta Lab "Pelvis joint" (in progress, [OnBackTilt.pelvisJoint]) on her back: her pelvis turns as one piece toward
 * her feet by [ANGLE] about the pivot ([PIVOT_Y], [PIVOT_Z]), in place of the all-fours pelvis. Each point of her skin
 * turns about that one pivot by its own angle ([angle]): how much of her pelvis it is ([reach]) is read from where it
 * lies at rest (her body's bind position), so posing her legs moves no skin into or out of her pelvis; the table's
 * share is read along its arc from where it is drawn. Her leg rig moves the vulva patch too (with the full-front
 * thigh, the app's default), so the patch reads its rest position the same way
 * ([VulvaAnatomySceneMesh.blossomVulvaPatchBindData]): the patch and the body beside it turn alike and the seam stays
 * closed. The angle is the whole [ANGLE] over her pelvis (the vulva,
 * perineum, anus and cleft, with the inner thighs and cheeks around them) and fades out before her hips' outer side,
 * up her lower belly and back, down her upper thighs and onto the table. The table's share is read along the arc each
 * point travels from where it is drawn, so skin turning down toward the table slows before it can overtake the skin
 * below it (no fold under her buttocks); nothing ends below the table top. The vaginal canal turns rigidly by the whole angle. The vertex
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

    // A free pose's own fade ([turned]): it has no table to lie on, so the turn is handed over to her thighs more
    // gently: wider and further forward up the inner thigh wall, further down her thighs, its table share read in more
    // steps. On her back the values above stay.
    const val FREE_THIGH_X_FULL = 0.95f
    const val FREE_THIGH_Z_NONE = 0.10f
    const val FREE_THIGH_Z_FULL = 1.20f
    const val FREE_FEET_NONE = -2.4f
    const val FREE_PATH_STEPS = 16
    // With no table the turn still stops across the middle of her cheeks: spread out there, and wider at her sides.
    const val FREE_X_NONE = 1.40f
    const val FREE_TABLE_NONE = -1.60f
    const val FREE_TABLE_FULL = -0.40f

    private val cosA = cos(ANGLE)
    private val sinA = sin(ANGLE)

    private fun ramp(v: Float, a: Float, b: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * The share of the turn a point resting at (x, y, z) has before the table: her sides, belly, back and thighs. [free]:
     * a free pose's own fade ([FREE_THIGH_X_FULL]).
     */
    fun reach(x: Float, y: Float, z: Float, free: Boolean = false): Float {
        val thighXFull = if (free) FREE_THIGH_X_FULL else THIGH_X_FULL
        val thighZNone = if (free) FREE_THIGH_Z_NONE else THIGH_Z_NONE
        val thighZFull = if (free) FREE_THIGH_Z_FULL else THIGH_Z_FULL
        val feetNone = if (free) FREE_FEET_NONE else FEET_NONE
        val xNone = if (free) FREE_X_NONE else X_NONE
        val thigh = ramp(abs(x), THIGH_X_NONE, thighXFull) * ramp(z, thighZNone, thighZFull) *
            (1f - ramp(y, THIGH_UP_FULL, THIGH_UP_NONE))
        return (1f - ramp(abs(x), X_FULL, xNone)) * (1f - thigh) * (1f - ramp(y, HEAD_FULL, HEAD_NONE)) *
            ramp(y, feetNone, FEET_FULL)
    }

    /**
     * How far (radians) a point resting at (x, y, z) and drawn at heights ([py], [pz]) turns: [reach], read where it
     * rests, times the table's share, read in [PATH_STEPS] steps along the arc the point travels about the pivot from
     * where it is drawn (her leg rig moves the skin under her buttocks against the table: read at rest, the table's
     * share let some of it turn down through skin beside it). A point at rest passes its rest heights as both.
     */
    fun angle(x: Float, y: Float, z: Float, py: Float = y, pz: Float = z, free: Boolean = false): Float {
        val reach = reach(x, y, z, free)
        if (reach <= 0f) return 0f
        val steps = if (free) FREE_PATH_STEPS else PATH_STEPS
        val tableNone = if (free) FREE_TABLE_NONE else TABLE_NONE
        val tableFull = if (free) FREE_TABLE_FULL else TABLE_FULL
        var a = 0f
        repeat(steps) {
            val zz = PIVOT_Z + sin(a) * (py - PIVOT_Y) + cos(a) * (pz - PIVOT_Z)
            a += ANGLE / steps * reach * ramp(zz, tableNone, tableFull)
        }
        return a
    }

    /** How much of [ANGLE] a point turns by, 0..1, resting at (x, y, z) and drawn at heights ([py], [pz]). */
    fun share(x: Float, y: Float, z: Float, py: Float = y, pz: Float = z): Float = angle(x, y, z, py, pz) / ANGLE

    /**
     * Where a point of her skin drawn at (x, y, z), resting at ([bx], [by], [bz]), is once her pelvis has turned. The
     * rest position is her body's bind position, or for the vulva patch the leg rig's rest snapshot of it.
     */
    fun onBack(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float, table: Boolean = true): FloatArray {
        val a = angle(bx, by, bz, y, z)
        if (a <= 0f) return floatArrayOf(x, y, z)
        val c = cos(a)
        val s = sin(a)
        val dy = y - PIVOT_Y
        val dz = z - PIVOT_Z
        // Lying on the table, nothing turns down through its top ([table] false: turned as if there were none, which
        // [offBack] can undo; drawn, the table holds it again).
        val turnedZ = PIVOT_Z + s * dy + c * dz
        val tz = if (table) maxOf(turnedZ, minOf(z, BlossomBodyBuilder.MATTRESS_TOP_Z)) else turnedZ
        return floatArrayOf(x, PIVOT_Y + c * dy - s * dz, tz)
    }

    /**
     * What [onBack] is to be handed for it to bring skin resting at ([bx], [by], [bz]) to [p], clear of the table: written
     * over [p]. ([y], [z]): heights near the answer.
     */
    fun offBack(p: FloatArray, y: Float, z: Float, bx: Float, by: Float, bz: Float) {
        val dy = p[1] - PIVOT_Y
        val dz = p[2] - PIVOT_Z
        p[1] = y; p[2] = z
        // The turn hardly depends on the heights: a few looks settle it.
        repeat(4) {
            val a = angle(bx, by, bz, p[1], p[2])
            p[1] = PIVOT_Y + cos(a) * dy + sin(a) * dz
            p[2] = PIVOT_Z - sin(a) * dy + cos(a) * dz
        }
    }

    /**
     * [onBack] without the mattress: where a point drawn at (x, y, z), resting at ([bx], [by], [bz]), is once her pelvis
     * has turned, nothing held at the table top, the turn faded as a free pose fades it ([reach] free). A free pose has
     * no mattress: this is its straight-hip end ([freePose]).
     */
    fun turned(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float): FloatArray {
        val a = angle(bx, by, bz, y, z, free = true)
        if (a <= 0f) return floatArrayOf(x, y, z)
        val c = cos(a)
        val s = sin(a)
        val dy = y - PIVOT_Y
        val dz = z - PIVOT_Z
        return floatArrayOf(x, PIVOT_Y + c * dy - s * dz, PIVOT_Z + s * dy + c * dz)
    }

    // On all fours. The approved all-fours pelvis and legs stay exactly as they are; only her trunk changes.

    /** How far her spine bends along its length on all fours, in all: -30 degrees, from her chest down to her waist. */
    const val TRUNK_TURN = -0.5235988f
    /** The bending part of her spine: from rest height [TRUNK_Y0], [TRUNK_LENGTH] long, about height [TRUNK_PIVOT_Z]. */
    const val TRUNK_Y0 = 1.08f
    const val TRUNK_LENGTH = 1.92f
    const val TRUNK_PIVOT_Z = -0.25f
    /** Posed above this height a point is her chest, arms or head, and stays exactly where it is. */
    const val TRUNK_CHEST_Y = 3.0f

    /**
     * Whether her body's skin resting at ([restX], [restY]) is her arm: above rest y -0.6 and out past a line from
     * |x| 2.10 at y 0 leaning in as it rises (|x| + 0.26 y > 2.10). Read where the skin rests, so an arm counts as one
     * wherever it is posed. Her trunk blend leaves it where it is ([allFoursTrunk]); her lower back only tips it
     * ([FreeBack]). The vertex shader mirrors this.
     */
    fun isArm(restX: Float, restY: Float): Boolean = restY > -0.6f && abs(restX) + 0.26f * restY > 2.10f

    internal val gaussX = floatArrayOf(-0.9324695f, -0.6612094f, -0.2386192f, 0.2386192f, 0.6612094f, 0.9324695f)
    internal val gaussW = floatArrayOf(0.1713245f, 0.3607616f, 0.4679139f, 0.4679139f, 0.3607616f, 0.1713245f)

    private fun smooth(u: Float) = u * u * (3f - 2f * u)

    /**
     * Her spine bent along its length: the bend's turn grows smoothly from none at her chest to all of [TRUNK_TURN] at
     * her waist, the spine keeps its length (its points are found by integrating along it), her chest stays put, and
     * below the bend her pelvis turns as one solid piece. A point drawn at (x, [y], [z]) takes its place along the spine
     * from the lower of where it is drawn and where it rests ([by]). Written to [out].
     */
    fun spine(x: Float, y: Float, z: Float, by: Float, out: FloatArray) {
        val t = ((minOf(y, by) - TRUNK_Y0) / TRUNK_LENGTH).coerceIn(0f, 1f)
        val e = y - TRUNK_Y0 - t * TRUNK_LENGTH
        val h = z - TRUNK_PIVOT_Z
        val hf = (1f - t) / 2f
        var cy = TRUNK_Y0 + TRUNK_LENGTH
        var cz = TRUNK_PIVOT_Z
        for (i in 0 until 6) {
            val r = TRUNK_TURN * (smooth(t + hf * (gaussX[i] + 1f)) - 1f)
            cy -= TRUNK_LENGTH * hf * gaussW[i] * cos(r)
            cz -= TRUNK_LENGTH * hf * gaussW[i] * sin(r)
        }
        val r = TRUNK_TURN * (smooth(t) - 1f)
        out[0] = x
        out[1] = cy + cos(r) * e - sin(r) * h
        out[2] = cz + sin(r) * e + cos(r) * h
    }

    /** How much of the bent spine (rather than the approved shape) a point resting at heights ([by], [bz]) takes. */
    fun trunkShare(by: Float, bz: Float): Float {
        val g = ramp(bz, -0.7f, 0.7f)
        return (1f - g) * ramp(by, -0.29f, 2.72f) + g * ramp(by, 0.05f, 2.73f)
    }

    /**
     * On all fours with the joint: where a point of her drawn at (x, y, z), resting at ([bx], [by], [bz]), is: her pelvis
     * and legs as the approved all-fours shape ([AllFoursPelvis.surface] with her leg spreads), her trunk blended
     * toward her spine bent along its length ([spine], by [trunkShare]), her chest, arms and head where they are.
     */
    fun allFoursTrunk(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float,
                      leftSpread: Float = 0f, rightSpread: Float = 0f): FloatArray {
        if (y > TRUNK_CHEST_Y || isArm(bx, by)) return floatArrayOf(x, y, z)
        val o = AllFoursPelvis.surface(x, y, z, leftSpread, rightSpread)
        val w = trunkShare(by, bz)
        if (w <= 0f) return o
        val a = FloatArray(3).also { spine(x, y, z, by, it) }
        return floatArrayOf(o[0] + w * (a[0] - o[0]), o[1] + w * (a[1] - o[1]), o[2] + w * (a[2] - o[2]))
    }

    /**
     * Free pose ([FreeLegPose]): one blend for the whole body, by [u] (her [FreeLegPose.blend]), between her pelvis
     * turned as the joint turns it on her back ([turned]: no mattress) and her trunk on all fours ([allFoursTrunk], both
     * spreads 0), each from the point drawn at (x, y, z), resting at ([bx], [by], [bz]), so nothing is turned twice. With
     * her hips fairly straight her pelvis keeps the joint's turn: the vulva stays under her, not at the front of her
     * body. The vertex shader mirrors this.
     */
    fun freePose(x: Float, y: Float, z: Float, bx: Float, by: Float, bz: Float, u: Float): FloatArray {
        // At the whole blend the turned end is left out, as the shader leaves it: exactly the all-fours shape, also
        // where her knees fade the blend out.
        val a = if (u >= 1f) floatArrayOf(x, y, z) else turned(x, y, z, bx, by, bz)
        val b = allFoursTrunk(x, y, z, bx, by, bz, 0f, 0f)
        // Not below her knees (rest y -2.9 to -2.2): the trunk shape picks skin by where it is drawn, so with a knee
        // bent it would take her shins and feet too.
        val t = ((by + 2.9f) / 0.7f).coerceIn(0f, 1f)
        val w = u * (t * t * (3f - 2f * t))
        // As the shader's mix: each end exactly at w 0 and 1.
        val k = 1f - w
        return floatArrayOf(k * a[0] + w * b[0], k * a[1] + w * b[1], k * a[2] + w * b[2])
    }

    /**
     * Where a rest point is drawn on all fours (items, fluids, landmarks, touch targets): in a free pose as
     * [freePose], with the joint as [allFoursTrunk], else the approved all-fours shape ([AllFoursPelvis.surface]).
     */
    fun allFoursSurface(s: VulvaDeformationState, x: Float, y: Float, z: Float): FloatArray {
        FreeLegPose.of(s)?.let { f ->
            val p = freePose(x, y, z, x, y, z, f.blend)
            // Her lower back ([FreeBack]): on her pelvis this is her pelvis turned and tipped ([FreeBack.pelvis]).
            f.back?.draw(p[0], p[1], p[2], FreeBack.MODE_BODY, x, y, p)
            return p
        }
        return if (s.vulvaRealism.pelvisJoint) allFoursTrunk(x, y, z, x, y, z, s.leftLegSpread, s.rightLegSpread)
        else AllFoursPelvis.surface(x, y, z, s.leftLegSpread, s.rightLegSpread)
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
