package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose-space correction shared by the All Fours surface, mounts and hit targets. */
internal object AllFoursPelvis {
    const val PITCH = 0.9599311f
    const val REACH = 1.445f
    const val LIFT = 0.23f
    private const val C = BlossomBodyBuilder.ALL_FOURS_FWD_Y
    private const val S = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
    private val ca = cos(PITCH)
    private val sa = sin(PITCH)

    // Inverse pitch of the table's forward axis. The tube is built in bind space.
    val axisY = ca*C - sa*S
    val axisZ = -sa*C - ca*S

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
    fun surface(x: Float, y: Float, z: Float): FloatArray {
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
        // The three front-thigh releases below used to share one narrow lateral
        // band (ax 0.30..0.85), stacking their slopes into a depth cliff across
        // the hip/inner-thigh join: rear depth fell ~1.6 units over ax 0.5..0.8
        // while the roll compressed lateral motion, stretching that skin. The
        // widened ramps keep the same centers and the same full release on the
        // front thigh, but spread the transition over roughly twice the width.
        // At ax = 0 they are still exactly zero, so the mount is unchanged.
        val frontThighD = ramp(ax, 0.12f, 1.08f) * ramp(h, 0.22f, -0.62f) * ramp(d, 0.45f, -0.15f)
        var rear = d - shear*h * ramp(h, -2.12f, -0.53f) * ramp(h, 2.5f, 1.45f) *
            ramp(d, -2.9f, -1f) * ramp(d, 3.3f, 2.08f) * (1f - ventralD) * (1f - frontThighD)
        val bend = rear * ramp(rear, -0.45f, 0.04f) * ramp(rear, 3.1f, 0.36f)
        val spine = ramp(h, 0.29f, 1.12f) * ramp(rear, 0.70f, -0.42f)
        var height = h + sa*influence*bend * ramp(h, -1.94f, -0.48f) * ramp(h, 2.1f, 0.46f) * (1f - spine)
        height += LIFT * ramp(height, -1.7f, -0.47f) * ramp(height, 1.86f, 0.32f) *
            ramp(ax, 1.77f, 0.23f) * ramp(rear, -0.85f, 0.0f) * ramp(rear, 2f, 0.5f)
        val ventralR = ramp(height, 0.15f, -0.32f) * ramp(rear, 0.05f, -0.85f)
        val frontThighR = ramp(ax, 0.12f, 1.08f) * ramp(height, 0.22f, -0.62f) * ramp(rear, 0.45f, -0.15f)
        rear -= shear*(height - LIFT) * ramp(height, -1.94f, -0.53f) * ramp(height, 2.5f, 1.45f) *
            ramp(rear, -2.7f, -1.4f) * ramp(rear, 3.15f, 1.91f) * (1f - ventralR) * (1f - frontThighR)

        // Roll the medial thigh inward before advancing the surface. Using the
        // original depth here separates the inner wall from the high point of the hip.
        val roll = (0.534f + 0.155f*ramp(height, 0.50f, -0.85f)) * excess(ax, 0.04f, 0.055f) *
            ramp(ax, 1.89f, 0.77f) * ramp(height, -2.31f, -0.76f) * ramp(height, 1.85f, 0.68f)
        val u = ax - roll * ramp(rear, 1.55f, -0.16f) * ramp(rear, -0.55f, 0.15f)

        // Span the patch and thigh with one gently curved surface. Retain a
        // positive depth slope through the blend for animated and asymmetric poses.
        val advance = REACH - 0.535f*excess(rear, 0.04f, 0.05f) - 0.292f*excess(rear, 0.32f, 0.098f)
        val dh = height - 0.45f
        val arc = 1.56f - 0.797f*rear - 0.125f*dh*dh
        val medial = ramp(ax, 0.08f, 0.56f) * ramp(ax, 1.23f, 0.70f) *
            ramp(height, -0.80f, -0.12f) * ramp(height, 1.51f, 0.83f) * ramp(rear, -0.76f, 0.105f)
        val leg = (0.16f + 0.215f*ramp(height, 0.49f, -0.58f)) * ramp(ax, 0.27f, 1.17f)
        val frontThighAdv = ramp(ax, 0.10f, 1.02f) * ramp(height, 0.28f, -0.58f) * ramp(rear, 0.48f, -0.15f)
        rear += (advance + medial*(arc - advance) - leg) * ramp(ax, 2.26f, 0.42f) *
            ramp(rear, -1.55f, -0.05f) * ramp(rear, 2.7f, 1.98f) *
            ramp(height, 2.15f, 0.84f) * ramp(height, -1.91f, -0.30f) * (1f - frontThighAdv)

        // Carry volume over the sacrum and place the projection on the broad
        // lateral lobes, with a gradual return to the posterior thigh. These
        // bells are deliberately lower and wider than the first pass: on the
        // posed body+patch mesh the tighter bells raised two silhouette humps
        // 0.09 units above the sacral center and pushed the cheek crest to
        // 1.90, reading as a shelf across the upper butt. The softer bells
        // measure a 0.06 hump and a 1.87 crest on the same mesh.
        height += 0.26f * ramp(u, 0.13f, 0.84f) * bell((height-1.13f)/1.25f) *
            bell((u-0.72f)/1.07f) * ramp(rear, -1.3f, 0.44f)
        height += 0.16f * ramp(u, 0.85f, 0.05f) * ramp(height, 0.5f, 1.1f) * bell((rear-0.86f)/1.0f)
        rear += 0.26f * ramp(u, 0.14f, 1.12f) * bell((height-0.57f)/1.20f) *
            bell((u-1.09f)/0.99f) * ramp(rear, -1f, 1.18f)
        rear -= 0.115f * ramp(height, -0.20f, -1.30f) * ramp(height, -2.35f, -1.29f) *
            ramp(rear, -1f, 1.01f) * ramp(u, 2.23f, 1.34f)

        // Blend the lumbar slope across the full width of the back.
        height += 0.058f * bell((rear+2.62f)/0.94f) * ramp(height, 0.12f, 0.75f) * ramp(u, 1.65f, 0.55f)
        val edge = ramp(ax, 2.7f, 2.28f) * ramp(radius, 4.1f, 3.04f)
        val lateral = ax + edge*(u - ax)
        rear = d + edge*(rear - d)
        height = h + edge*(height - h)
        return floatArrayOf(if (x < 0f) -lateral else lateral, -C*rear - S*height, S*rear - C*height)
    }
}
