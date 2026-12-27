package com.example.ui.components

import com.example.ui.components.BlossomArmIkRig.Vec3
import kotlin.math.cos
import kotlin.math.sin

/** Table coordinates, shared with supportBend in the vertex shader. */
internal object AllFoursSupport {
    const val TUCK_LIFT = 0.10f
    private const val C = BlossomBodyBuilder.ALL_FOURS_FWD_Y
    private const val S = -BlossomBodyBuilder.ALL_FOURS_FWD_Z
    fun spine(level: Float) = if (level < 0f) 0.455f * level.coerceAtLeast(-1f) else 0.13f * level.coerceAtMost(1f)
    fun neck(level: Float) = if (level < 0f) -0.17f * level.coerceAtLeast(-1f) else 0.48f * level.coerceAtMost(1f)

    private fun ramp(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun turn(p: Vec3, radians: Float, f0: Float, h0: Float): Vec3 {
        val y = p.y - (C*f0 - S*h0)
        val z = p.z - (-S*f0 - C*h0)
        val c = cos(radians) - 1f
        val s = sin(radians)
        return Vec3(p.x, p.y + c*y + s*z, p.z + c*z - s*y)
    }

    fun lifted(p: Vec3): Vec3 {
        val f = C*p.y - S*p.z
        val h = -S*p.y - C*p.z
        val lift = TUCK_LIFT * ramp((f+3.1f)/1.1f) * ramp((2.65f-f)/1.9f) * ramp((h+2.95f)/2.1f)
        return Vec3(p.x, p.y - S*lift, p.z - C*lift)
    }

    /**
     * [rigid] is the head rig's cervical weight: 1 on her skull and face, which lift as one piece,
     * falling to 0 at the neck seam, where the head meets the body's gradual neck bend.
     */
    fun posed(p: Vec3, level: Float, rigid: Float = 0f): Vec3 {
        if (level == 0f) return p
        val f = C*p.y - S*p.z
        val head = if (kotlin.math.abs(p.x) < 1.08f && -S*p.y - C*p.z > -2f) {
            val bend = ramp((f - 4.85f) / 0.90f)
            turn(p, neck(level) * (bend + (1f - bend) * rigid.coerceIn(0f, 1f)), 5.3f, -0.12f)
        } else p
        return turn(head, spine(level) * ramp((f - 0.65f) / 2f), 1.5f, 0.2f)
    }

    // Skin the arms in the upper torso's local frame. The shader then carries
    // the entire shoulder seam and both arms through the same rigid rotation.
    fun local(p: Vec3, level: Float) = turn(p, -spine(level), 1.5f, 0.2f)
    fun localDirection(v: Vec3, level: Float) = turn(v, -spine(level), 0f, 0f)
}
// AI Studio sync refresh 2026-12-22
