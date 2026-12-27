package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose-space correction shared by the All Fours surface, mounts and hit targets. */
internal object AllFoursPelvis {
    const val PITCH = 0.9599311f
    // The curved profile is fitted in its original coordinate system.
    // Move the completed surface and the rigid mount by the same distance.
    private const val PROFILE_REACH = 1.17f
    const val REACH = 0.96f
    const val LIFT = 0.242f
    private const val C = BlossomBodyBuilder.ALL_FOURS_FWD_Y
    private const val S = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
    private val ca = cos(PITCH)
    private val sa = sin(PITCH)

    // Inverse pitch of the table's forward axis. The tube is built in bind space.
    val axisY = ca*C - sa*S
    val axisZ = -sa*C - ca*S

    // On her back with the all-fours placement: the share of [surface]'s move a rest point keeps ([onBackKeep]).
    // The shader's afOnBackKeep repeats these numbers.
    /**
     * On all fours she arches her back and tips her pelvis up, so the vulva points up behind her. Lying on her back
     * she does not: with the all-fours placement on her back the all-fours pelvis tips back down by [ARCH_OUT]
     * (radians) about her hips ([ARCH_PIVOT_Y], [ARCH_PIVOT_Z], the leg rig's hip pivot), vulva, canal and all.
     */
    const val ARCH_OUT = 0.2617994f
    const val ARCH_PIVOT_Y = BlossomSdfBodyBuilder.HIP_PIVOT_Y
    const val ARCH_PIVOT_Z = BlossomSdfBodyBuilder.HIP_PIVOT_Z
    private val archC = cos(ARCH_OUT)
    private val archS = sin(ARCH_OUT)

    /** A point tipped back down by [ARCH_OUT] about the hip pivot (her pelvis on her back, from its all-fours tilt). */
    fun archOutY(y: Float, z: Float) = ARCH_PIVOT_Y + archC*(y - ARCH_PIVOT_Y) + archS*(z - ARCH_PIVOT_Z)
    fun archOutZ(y: Float, z: Float) = ARCH_PIVOT_Z - archS*(y - ARCH_PIVOT_Y) + archC*(z - ARCH_PIVOT_Z)
    /** A direction tipped back down by [ARCH_OUT]. */
    fun archOutDirY(dy: Float, dz: Float) = archC*dy + archS*dz
    fun archOutDirZ(dy: Float, dz: Float) = -archS*dy + archC*dz

    /** How far the waist is drawn in on all fours, at its narrowest (the shader's alignPelvis repeats it). */
    const val WAIST_IN = 0.08f

    // Full over the vulva and outer lips only: further out the all-fours inner-thigh contour (shaped for kneeling)
    // read as ridges down her thighs.
    const val KEEP_X_FULL = 0.50f
    const val KEEP_X_NONE = 1.10f
    const val KEEP_HEAD_FULL = 0.55f
    const val KEEP_HEAD_NONE = 1.15f
    const val KEEP_FEET_NONE = -2.3f
    const val KEEP_FEET_FULL = -1.6f
    // Wide enough toward the table that the cheeks never fold where the two shapes meet.
    const val KEEP_TABLE_NONE = -1.20f
    const val KEEP_TABLE_FULL = -0.70f

    fun mountY(y: Float, z: Float) = ca*y - sa*z - C*REACH - S*LIFT
    fun mountZ(y: Float, z: Float) = sa*y + ca*z + S*REACH - C*LIFT

    private fun ramp(x: Float, a: Float, b: Float): Float {
        val t = ((x-a)/(b-a)).coerceIn(0f, 1f)
        return t*t*(3f-2f*t)
    }

    private fun bell(x: Float) = exp(-x*x)

    private fun excess(x: Float, start: Float, width: Float): Float {
        val k = (x - start).coerceAtLeast(0f)
        return k*k/(k + width)
    }

    // CPU counterpart of alignPelvis for landmarks and contact points. Work in
    // lateral distance, posterior depth and height relative to the support plane.
    // The leg spreads (uAfLegs in the shader; the left leg is at x < 0) only move
    // the inner-thigh walls in front of the vulva.
    fun surface(x: Float, y: Float, z: Float, leftSpread: Float = 0f, rightSpread: Float = 0f): FloatArray {
        val radius = sqrt(y*y + z*z)
        val ax = abs(x)
        if (radius >= 4.1f || ax >= 2.7f) return floatArrayOf(x, y, z)
        val d = -C*y + S*z
        val h = -S*y - C*z

        // Three shears reproduce the rigid pitch at the mount. Keep wide dorsal
        // ramps on the back (h > 0) for positive Jacobian, and release the ventral
        // belly and front-upper-thigh quadrant (d < 0, h < 0) so the lower abdomen
        // cannot form a hanging pouch and the anterior thighs stay round.
        val influence = ramp(ax, 1.92f, 0.22f)
        val shear = sa/(1f + ca) * influence
        val ventralD = ramp(h, 0.05f, -0.38f) * ramp(d, 0.10f, -0.85f)
        val frontThighD = ramp(ax, 0.18f, 0.80f) * ramp(h, 0.10f, -0.40f) * ramp(d, 0.68f, -0.25f)
        var rear = d - shear*h * ramp(h, -1.90f, -0.32f) * ramp(h, 2.5f, 1.45f) *
            ramp(d, -2.9f, -1f) * ramp(d, 3.3f, 2.08f) * (1f - ventralD) * (1f - frontThighD)
        val bend = rear * ramp(rear, -0.45f, 0.04f) * ramp(rear, 3.1f, 0.36f)
        val spine = ramp(h, 0.29f, 1.12f) * ramp(rear, 0.70f, -0.42f)
        var height = h + sa*influence*bend * ramp(h, -1.65f, -0.28f) * ramp(h, 2.1f, 0.46f) * (1f - spine)
        height += LIFT * ramp(height, -1.7f, -0.47f) * ramp(height, 1.86f, 0.32f) *
            ramp(ax, 1.77f, 0.23f) * ramp(rear, -0.85f, 0.0f) * ramp(rear, 2f, 0.5f)
        val ventralR = ramp(height, 0.15f, -0.32f) * ramp(rear, 0.05f, -0.85f)
        val frontThighR = ramp(ax, 0.18f, 0.80f) * ramp(height, 0.10f, -0.40f) * ramp(rear, 0.68f, -0.25f)
        rear -= shear*(height - LIFT) * ramp(height, -1.94f, -0.53f) * ramp(height, 2.5f, 1.45f) *
            ramp(rear, -2.7f, -1.4f) * ramp(rear, 3.15f, 1.91f) * (1f - ventralR) * (1f - frontThighR)

        // Let the upper transition follow the depth of the original surface.
        // In a pitched pose, the rear edge of the thigh otherwise maps to a
        // nearly constant height and makes a shelf across the join.
        val sweep = ramp(rear, 0.10f, 1.17f) * ramp(rear, 1.70f, 1.04f) *
            ramp(ax, 1.45f, 0.60f)
        val settle = ramp(ax, 1.27f, 0.45f) * ramp(rear, -0.36f, 0.24f)
        height += (0.342f * sweep - 0.085f * settle) *
            ramp(height, 0.49f, 0.78f) * ramp(height, 1.70f, 0.96f)

        // Span the patch and thigh with one gently curved surface. Retain a
        // positive depth slope through the blend for animated and asymmetric poses.
        val pitched = rear
        val advance = PROFILE_REACH - 0.535f*excess(rear, 0.04f, 0.05f) - 0.292f*excess(rear, 0.32f, 0.098f)
        val dh = height - 0.45f
        val arc = 1.315f - 0.797f*rear - 0.125f*dh*dh
        val medial = ramp(ax, 0.08f, 0.49f) * ramp(ax, 1.23f, 0.70f) *
            ramp(height, -0.80f, -0.12f) * ramp(height, 1.51f, 0.83f) * ramp(rear, -0.76f, 0.03f)
        val leg = (0.18f + 0.13f*ramp(height, 0.49f, -0.58f)) * ramp(ax, 0.27f, 1.17f)
        val frontThighAdv = ramp(ax, 0.15f, 0.72f) * ramp(height, 0.15f, -0.35f) * ramp(rear, 0.86f, -0.25f)
        rear += (advance + medial*(arc - advance) - leg) * ramp(ax, 2.26f, 0.42f) *
            ramp(rear, -1.55f, -0.05f) * ramp(rear, 2.7f, 1.98f) *
            ramp(height, 2.15f, 0.84f) * ramp(height, -1.75f, -0.10f) * (1f - frontThighAdv)

        // Roll after the depth change. Using the old depth here lets adjacent
        // points cross when the two displacement gradients oppose each other.
        val roll = (0.17f + 0.55f*ramp(height, 0.98f, 0.02f)) * excess(ax, 0.04f, 0.055f) *
            ramp(ax, 1.89f, 0.77f) * ramp(height, -2.16f, -0.63f) * ramp(height, 1.85f, 0.68f)
        val u = ax - roll * ramp(rear, 1.885f, 0.905f) * ramp(rear, -0.7f, 0.60f)

        // Carry volume over the sacrum and place the projection on the broad
        // lateral lobes, with a gradual return to the posterior thigh.
        height += 0.22f * ramp(u, 0.13f, 0.84f) * bell((height-1.13f)/0.87f) *
            bell((u-0.72f)/1.07f) * ramp(rear, -1.3f, 0.44f)
        height += 0.22f * ramp(u, 0.85f, 0.05f) * ramp(height, 0.5f, 1.1f) * bell((rear-0.86f)/0.76f)
        rear += 0.287f * ramp(u, 0.23f, 1.01f) * bell((height-0.58f)/1.14f) * ramp(height, 2.02f, 1.05f) *
            bell((u-1.09f)/0.99f) * ramp(rear, -1f, 1.18f)

        // Unload the thigh below the hip, leaving its front and the knee alone.
        // Limit the central projection as the knees come together.
        val taper = bell((height + 0.86f)/0.96f) * ramp(height, -2.21f, -1.12f) * ramp(height, 0.45f, -0.61f)
        rear -= 0.214f * taper * ramp(rear, 0.14f, 1.52f) * ramp(u, 2.4f, 1.61f)
        rear -= 0.66f * excess(rear, 1.245f, 0.09f) * ramp(u, 1.75f, 0.73f) *
            ramp(height, -2.14f, -0.96f) * ramp(height, 0.58f, -0.68f)

        val offset = rear - 0.235f
        val crown = 1.27f + 0.19f*ramp(u, 0.01f, 0.74f) - 0.16f*offset*offset - 0.62f*excess(rear, 0.615f, 0.40f)
        height += 0.15f * (crown - height) * ramp(height, 0.60f, 1.32f) *
            ramp(u, 1.52f, 0.79f) * ramp(rear, -0.86f, 0.28f) * ramp(rear, 1.77f, 1.32f)

        // Let the two upper contours separate gradually above the join.
        val midline = bell(u/0.21f) * ramp(rear, 0.04f, 1.16f) * ramp(height, 0.58f, 1.32f)
        rear -= 0.14f * midline
        height -= 0.085f * midline

        // The fine patch and coarse body meet at different depth gradients.
        // Give both a common curved profile, retaining some depth variation
        // for motion. Release the mount below the join and the lateral thigh.
        val dz = height - 0.50f
        val dx = excess(u, 0f, 0.065f) - 0.76f
        val groove = bell(u/0.21f)
        // Keep a fraction of the depth before the two meshes are compressed.
        // Measure it against the expected section at this height, so a thicker
        // thigh does not move the entire join outward when the knees close.
        val section = ramp(ax, 0.256f, 0.69f)
        val turn = ramp(height, 0.76f, 1.22f) * ramp(ax, 0.70f, 0.34f)
        val restDepth = 0.16f + (1.14f - 0.58f*dz)*section + 0.39f*turn
        val profile = 0.145f*(pitched - restDepth) + 1.492f - 0.122f*dz*dz - 0.58f*dx*dx -
            0.95f*excess(height, 1.07f, 0.16f) -
            0.17f*groove*ramp(height, 0.64f, 1.29f)
        val blend = 1f - ramp(u, 0.42f, 0.12f)*ramp(height, 1.1f, 0.60f)
        val bridge = blend * ramp(0.7f*u + 0.3f*ax, 1.3f, 0.80f) *
            ramp(height, -0.98f, 0.36f) * ramp(height, 1.48f, 1.10f)
        rear += 0.90f * bridge * ramp(rear, 0.48f, 0.96f) * (profile - rear)

        // Bridge the waist with a single longitudinal arc before support bending.
        // The original table pose flattens the middle of the back. Restore the
        // transverse curve and leave the flanks and shoulder blades free.
        val lumbar = ramp(rear, -3.86f, -0.40f)
        // The spine groove fades out above the sacrum and toward the shoulder blades.
        val back = 0.84f + 0.46f*lumbar - (0.27f - 0.12f*lumbar)*u*u -
            0.032f*bell(u/0.22f)*ramp(rear, -3.1f, -2.5f)*ramp(rear, -1.15f, -1.6f)
        height += 0.62f * (back - height) * ramp(height, 0.06f, 0.65f) *
            ramp(u, 1.54f, 0.94f) * ramp(rear, -4.10f, -3.04f) * ramp(rear, -0.16f, -1.06f)
        // Let the lower back dip between the ribs and the pelvis, then sway the
        // lumbar back down so the buttocks rise out of a hollow. The sway spares
        // the belly and ends at the crest of the cheeks, so nothing behind it moves.
        height -= 0.12f * bell((rear + 1.95f)/0.75f) * ramp(height, 0.30f, 0.80f) * ramp(u, 1.60f, 1.10f)
        height -= 0.30f * bell((rear + 2.3f)/1.8f) * ramp(height, -0.6f, 0.3f) * ramp(u, 1.8f, 1.2f) *
            ramp(rear, 0.05f, -1.05f)
        val edge = ramp(ax, 2.7f, 2.28f) * ramp(radius, 4.1f, 3.04f)
        // Ease the inward pressure at mid-thigh only where the two legs
        // approach each other. Keep the centerline and knee fixed.
        val contact = 0.043f * ramp(u, 0f, 0.11f) * ramp(u, 0.53f, 0.15f) *
            bell((height + 1.31f)/0.56f) * ramp(rear, -0.52f, 0.12f)
        // Round the two inside corners without moving the central mount.
        val root = ramp(u, 0.082f, 0.247f) * ramp(u, 0.68f, 0.29f)
        height -= 0.18f * root * ramp(height, -1.14f, -0.41f) * ramp(height, 0.38f, -0.045f) *
            ramp(rear, -0.55f, 0.46f) * ramp(rear, 1.63f, 1.22f)

        // Narrow the flanks, roll the top down and blend into the upright
        // thigh. Both offsets release before the planted knee.
        val trim = ramp(rear, -0.94f, 0.86f) * ramp(height, -2.04f, -1.02f)
        val waist = ramp(rear, -1.76f, -0.36f) * ramp(height, -2.55f, -0.32f)
        // Also draw the waist in a little from the lower ribs to the hips. On her back the table spreads her waist
        // slightly; off it, it is about as wide as before (more than this reads as a pinched, alien waist).
        var lateral = ax + edge*(u + contact - ax - 0.17f*waist*ramp(u, 0.47f, 1.81f) -
            WAIST_IN*ramp(rear, -3.4f, -2.2f)*ramp(rear, -0.35f, -1.45f)*ramp(u, 0.25f, 1.35f)*ramp(height, -0.90f, -0.40f))
        val inner = 0.14f * bell((height + 1.42f)/0.47f) * ramp(u, 1.0f, 0.70f)
        rear -= trim * (PROFILE_REACH - REACH + 0.14f*ramp(height, 0.77f, 1.67f)) +
            inner * ramp(rear, 0.52f, 1.18f)
        rear = d + edge*(rear - d)
        height = h + edge*(height - h)

        // Match the vertex shader's inner-thigh arc at full closure.
        // The incoming width controls how quickly it releases as the legs open.
        val medialFit = ramp(height, -2.83f, -1.78f) * ramp(height, 0.01f, -0.33f) *
            ramp(ax, 0.77f, 0.46f) * ramp(lateral, 0.03f, 0.122f) *
            ramp(lateral, 0.56f, 0.25f) * ramp(rear, -0.16f, 0.40f) * ramp(rear, 1.24f, 1.0f)
        val t = rear - 0.54f
        val arcX = 0.171f - 0.049f*ramp(height, -0.75f, -0.22f) +
            0.047f*excess(-height, 0.94f, 0.43f) +
            0.16f*t*t + 0.40f*excess(rear, 0.84f, 0.22f)
        // Closed legs hold the inner thighs to the arc. As the legs open, the walls
        // in front of the vulva are only pushed apart, so the groin opens instead of
        // closing into a narrow channel; behind the vulva the arc still holds.
        val open = ramp(if (x < 0f) leftSpread else rightSpread,
            BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD, -0.10f)
        val gap = arcX - lateral
        val keep = 1f - open * (1f - ramp(rear, 0.55f, 0.85f))
        lateral += 0.96f * medialFit * (keep*gap + (1f - keep)*0.5f*(gap + sqrt(gap*gap + 0.0009f)))
        // Fill the medial face of each outer lip so it reads as a round pillow
        // from behind. Zero on the midline, so the canal mount stays put.
        rear += 0.05f * ramp(lateral, 0.02f, 0.10f) * ramp(lateral, 0.25f, 0.12f) *
            ramp(height, -0.26f, -0.06f) * ramp(height, 0.55f, 0.05f) * ramp(rear, 0.78f, 0.96f)

        // Shape the loaded side of the thigh in table coordinates, after the
        // two meshes have met. Leave the mount and the outer silhouette alone.
        val foldHeight = height + 0.68f - 0.19f*ramp(lateral, 0.44f, 1.50f)
        val fold = ramp(lateral, 0.24f, 0.54f) * ramp(lateral, 1.63f, 1.03f) *
            ramp(rear, 0.49f, 1.04f) * bell(foldHeight/0.155f)
        rear -= (0.061f - 0.022f*open) * fold
        return floatArrayOf(if (x < 0f) -lateral else lateral, -C*rear - S*height, S*rear - C*height)
    }

    /**
     * On her back with the all-fours placement (Beta Lab): the share of [surface]'s move a rest point keeps, 0..1.
     * Her pelvis is the all-fours one (the same vulva, perineum, anus and cleft, with the inner thighs and cheeks
     * around them); the share fades out before her hips' outer side and her arms, up her lower belly and back, down
     * her thighs and onto the table, so the rest of her body lies as it does without the switch.
     */
    fun onBackKeep(x: Float, y: Float, z: Float): Float =
        (1f - ramp(abs(x), KEEP_X_FULL, KEEP_X_NONE)) * (1f - ramp(y, KEEP_HEAD_FULL, KEEP_HEAD_NONE)) *
            ramp(y, KEEP_FEET_NONE, KEEP_FEET_FULL) * ramp(z, KEEP_TABLE_NONE, KEEP_TABLE_FULL)

    /**
     * Where a rest point of the skin is on her back with the all-fours placement: [surface], tipped back down by the
     * arch ([archOutY]), kept by [onBackKeep].
     */
    fun onBack(x: Float, y: Float, z: Float): FloatArray {
        val w = onBackKeep(x, y, z)
        if (w <= 0f) return floatArrayOf(x, y, z)
        val q = surface(x, y, z)
        val qy = archOutY(q[1], q[2])
        val qz = archOutZ(q[1], q[2])
        return floatArrayOf(x + w*(q[0] - x), y + w*(qy - y), z + w*(qz - z))
    }
}
// AI Studio sync refresh 2026-12-22
