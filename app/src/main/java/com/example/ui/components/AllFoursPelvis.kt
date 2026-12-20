package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose-space correction shared by the All Fours surface, mounts and hit targets. */
internal object AllFoursPelvis {
    const val PITCH = 0.9599311f
    const val REACH = 1.39f
    const val LIFT = 0.24f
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

    // Mirror alignPelvis for the few CPU landmarks and contact points. Coordinates
    // after the twist are lateral distance, posterior depth and height above the table.
    fun surface(x: Float, y: Float, z: Float): FloatArray {
        val r = sqrt(y*y + z*z)
        val ax = abs(x)
        if (r >= 4.1f || ax >= 2.7f) return floatArrayOf(x, y, z)
        val w = ramp(ax, 1.8f, 0.21f)
        val t = (r - 0.60f).coerceAtLeast(0f) / 1.07f
        val a = PITCH * w * ramp(r, 2.7f, 1.56f) / (1f + t*t)
        val d = -C*y + S*z
        val h = -S*y - C*z
        var rear = cos(a)*d - sin(a)*h
        var height = sin(a)*d + cos(a)*h
        // Raise the central surface with its mount. Keep the lift local to the
        // pelvis so that spreading a leg doesn't lift the whole thigh with it.
        height += LIFT * ramp(height, -1.52f, -0.43f) * ramp(height, 1.36f, 0.33f) *
            ramp(ax, 1.44f, 0.23f) * ramp(abs(rear), 1.92f, 0.76f)

        // Reduce the depth difference across the join from both sides. Already
        // prominent skin needs less travel, particularly below the hip crease.
        // Split compression between the join and the outer crest. Using the
        // crest slope everywhere can squash the join and reverse its shading.
        val join = (rear - 0.03f).coerceAtLeast(0f)
        val crest = (rear - 0.72f).coerceAtLeast(0f)
        val advance = REACH - 0.56f*join*join/(join + 0.05f) - 0.25f*crest*crest/(crest + 0.075f) -
            (0.23f + 0.25f * ramp(height, 0.68f, -0.49f)) * ramp(ax, 0.13f, 1.01f) +
            0.13f * ramp(height, 0.52f, 0.93f) * ramp(ax, 0.43f, 0.07f)
        rear += advance * ramp(ax, 2.12f, 0.31f) * ramp(height, -1.78f, -0.34f) * ramp(height, 2.04f, 0.88f) *
            ramp(rear, -1.79f, -0.4f) * ramp(rear, 2.7f, 1.98f)

        // End the inward pull before the rearward advance ends. Extending both
        // down the leg turns the medial side of the cross-section into a wedge.
        val inner = ramp(height, -1.23f, 0.40f) * ramp(rear, -1.02f, 0.88f)
        val u = ax - 0.24f * ramp(ax, 0.10f, 0.88f) * ramp(ax, 2.13f, 0.66f) * inner
        val edge = ramp(ax, 2.7f, 2.22f) * ramp(r, 4.1f, 3.04f)
        height += edge * 0.23f * bell((height-1.02f)/0.82f) * bell((u-0.89f)/0.86f) *
            ramp(rear, -1.35f, 0.29f) * ramp(u, 0.12f, 0.65f)
        rear += edge * 0.05f * ramp(u, 0.11f, 0.62f) * bell((u-0.82f)/0.82f) *
            bell((height-0.46f)/0.86f) * ramp(rear, -0.75f, 1f)
        rear -= edge * 0.18f * ramp(height, -0.16f, -1.22f) * ramp(height, -2.4f, -1.26f) *
            ramp(rear, -0.92f, 0.48f) * ramp(u, 2.38f, 1.55f)
        rear -= edge * 0.09f * ramp(height, 0.53f, 1.26f) * ramp(height, 2.1f, 1.4f) *
            ramp(u, 0.94f, 0.17f) * ramp(rear, -0.3f, 1.24f)
        val width = 0.065f*bell((height-0.53f)/0.82f) - 0.03f*bell((height+1f)/0.97f)
        val lateral = u * (1f + edge * width * ramp(u, 0.13f, 1.3f) * ramp(rear, -1.5f, 0.11f))
        return floatArrayOf(if (x < 0f) -lateral else lateral, -C*rear - S*height, S*rear - C*height)
    }
}
