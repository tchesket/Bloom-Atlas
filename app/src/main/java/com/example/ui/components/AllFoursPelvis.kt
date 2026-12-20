package com.example.ui.components

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pose-space correction shared by the All Fours surface, mounts and hit targets. */
internal object AllFoursPelvis {
    const val PITCH = 1.0471976f
    const val REACH = 0.85f
    const val LIFT = 0.21f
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

    // Matches alignPelvis in the vertex shader. A radial twist preserves radius,
    // then two monotone adjustments lift and advance the recessed surface.
    fun surface(x: Float, y: Float, z: Float): FloatArray {
        val r = sqrt(y*y + z*z)
        val ax = abs(x)
        if (r >= 4.1f || ax >= 2.1f) return floatArrayOf(x, y, z)
        val w = ramp(ax, 1.65f, 0.23f)
        val t = (r - 0.60f).coerceAtLeast(0f) / 0.87f
        val a = PITCH * w * ramp(r, 2.5f, 1.5f) / (1f + t*t)
        val d = -C*y + S*z
        val h = -S*y - C*z
        var rear = cos(a)*d - sin(a)*h
        var height = sin(a)*d + cos(a)*h
        height += LIFT * w * ramp(-height, 2.15f, 0.46f) * ramp(height, 1.38f, 0.33f) *
            ramp(abs(rear), 2f, 0.45f)
        val k = (rear - 0.14f).coerceAtLeast(0f)
        val advance = REACH - 0.79f*k*k/(k + 0.045f) -
            0.23f * ramp(height, 0.62f, -0.72f) * ramp(ax, 0.22f, 0.96f)
        rear += advance * ramp(ax, 2.1f, 0.51f) * ramp(-height, 2.9f, 1.48f) * ramp(height, 1.92f, 0.95f) *
            ramp(rear, -2.2f, -0.42f) * ramp(rear, 2.65f, 1.90f)
        return floatArrayOf(x, -C*rear - S*height, S*rear - C*height)
    }
}
