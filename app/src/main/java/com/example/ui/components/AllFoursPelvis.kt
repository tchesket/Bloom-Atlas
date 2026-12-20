package com.example.ui.components

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose-space correction shared by the All Fours surface, mounts and hit targets. */
internal object AllFoursPelvis {
    const val PITCH = 0.9599311f
    const val REACH = 1.11f
    const val LIFT = 0.09f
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
        val t = (r - 0.60f).coerceAtLeast(0f) / 1.04f
        val a = PITCH * w * ramp(r, 2.7f, 1.56f) / (1f + t*t)
        val d = -C*y + S*z
        val h = -S*y - C*z
        var rear = cos(a)*d - sin(a)*h
        var height = sin(a)*d + cos(a)*h
        height += LIFT * ramp(-height, 1.57f, 0.48f) * ramp(height, 1.94f, 0.93f) *
            ramp(ax, 2.4f, 0.92f) * ramp(rear, -1.55f, -0.28f)
        val k = (rear - 0.14f).coerceAtLeast(0f)
        val advance = REACH - 0.73f*k*k/(k + 0.045f) -
            0.22f * ramp(height, 0.35f, -1.1f) * ramp(ax, 0.20f, 1.07f) -
            0.06f * (1f - ramp(ax, 0.62f, 0.12f) * ramp(height, 1.06f, 0.41f))
        rear += advance * ramp(ax, 2.27f, 0.42f) * ramp(-height, 3.14f, 1.17f) * ramp(height, 2.25f, 1f) *
            ramp(rear, -1.98f, -0.44f) * ramp(rear, 2.6f, 1.92f)

        // Ease the inner thigh toward the midline without narrowing the central mount.
        val inner = ramp(height, -1.9f, 0.24f) * ramp(rear, -0.68f, 0.89f)
        val u = ax - 0.28f * ramp(ax, 0.11f, 0.76f) * ramp(ax, 2.04f, 0.66f) * inner
        val edge = ramp(ax, 2.7f, 2.22f) * ramp(r, 4.1f, 3.04f)
        height += edge * 0.19f * bell((height-1.06f)/0.91f) * bell((u-0.97f)/0.80f) *
            ramp(rear, -1.26f, 0.40f) * ramp(u, 0.11f, 0.55f)
        rear += edge * 0.235f * ramp(u, 0.11f, 0.76f) * bell((u-0.76f)/0.93f) *
            bell((height-0.55f)/0.77f) * ramp(rear, -0.8f, 0.81f)
        rear -= edge * 0.10f * ramp(u, 0.14f, 1.16f) * ramp(height, 0.16f, -1.3f) *
            ramp(height, -2.7f, -1.5f) * ramp(rear, -0.6f, 0.8f)
        height += edge * 0.19f * ramp(height, -0.35f, -1.46f) * ramp(height, -2.5f, -1.4f) *
            ramp(u, 0.86f, 0f) * ramp(rear, -1.36f, -0.28f)
        rear -= edge * 0.115f * bell(u/0.19f) * ramp(height, 0.43f, 1.04f) * ramp(rear, -0.8f, 0.91f)
        val width = 0.078f*bell((height-0.63f)/0.83f) - 0.035f*bell(height+1.1f)
        val lateral = u * (1f + edge * width * ramp(u, 0.12f, 1.35f) * ramp(rear, -1.5f, 0.11f))
        return floatArrayOf(if (x < 0f) -lateral else lateral, -C*rear - S*height, S*rear - C*height)
    }
}
