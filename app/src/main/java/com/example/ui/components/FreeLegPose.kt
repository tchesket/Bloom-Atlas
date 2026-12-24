package com.example.ui.components

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Beta Lab "Free pose" (in progress): her legs posed by joint angles instead of a named position. On all fours with the
 * pelvis joint on ([VulvaRealism.freePose], [VulvaRealism.pelvisJoint]), the leg rig runs its all-fours path with both
 * spreads 0 but takes its hip, knee and ankle from these angles ([knee], [ankle], [hip]); her body's shape is one blend
 * for the whole body between the pelvis joint on her back and her trunk on all fours ([blend],
 * [PelvisJoint.freePose]). Angles in degrees: each hip bends 0-110, both legs turn outward 2-45, both knees bend 0-90.
 */
data class FreeLegPose(
    val leftHipDeg: Float = 82f,
    val rightHipDeg: Float = 82f,
    val outwardDeg: Float = 7f,
    val kneeDeg: Float = 69f,
) {
    private fun rad(d: Float) = d * (Math.PI.toFloat() / 180f)

    /** How far both hips lift with the pelvis, 0..1: from the higher hip bend, none at 30 degrees, all of it by 82. */
    val lift: Float
        get() = ((max(leftHipDeg, rightHipDeg) - 30f) / 52f).coerceIn(0f, 1f)

    /** One leg's share of the all-fours shape: smooth, none at 30 degrees of hip bend, all of it by 82. */
    fun legBlend(hipDeg: Float): Float {
        val t = ((hipDeg - 30f) / 52f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** The whole body's share of the all-fours shape: the average of both legs' (never one per side). */
    val blend: Float
        get() = 0.5f * (legBlend(leftHipDeg) + legBlend(rightHipDeg))

    /** The hip for [side] (-1 left, +1 right) from its rest point: lifted with the pelvis by [lift]. */
    internal fun hip(restHip: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 =
        restHip + BlossomArmIkRig.Vec3(0f, -0.06f, -0.26f) * lift

    /** The knee: from the hip, turned outward and bent toward her front, [femurLength] away. */
    internal fun knee(side: Float, hip: BlossomArmIkRig.Vec3, femurLength: Float): BlossomArmIkRig.Vec3 {
        val bend = rad(if (side < 0f) leftHipDeg else rightHipDeg)
        val out = rad(outwardDeg)
        return hip + BlossomArmIkRig.Vec3(side * sin(out), -cos(out) * cos(bend), cos(out) * sin(bend)) * femurLength
    }

    /** The ankle: from the knee, the shin bent back by the knee angle, [shinLength] away. */
    internal fun ankle(side: Float, knee: BlossomArmIkRig.Vec3, shinLength: Float): BlossomArmIkRig.Vec3 {
        val a = rad(if (side < 0f) leftHipDeg else rightHipDeg) - rad(kneeDeg)
        val dx = -side * 0.09f
        val dy = -cos(a)
        val dz = sin(a)
        val l = sqrt(dx * dx + dy * dy + dz * dz)
        return knee + BlossomArmIkRig.Vec3(dx / l, dy / l, dz / l) * shinLength
    }

    companion object {
        const val HIP_MAX = 110f
        const val OUTWARD_MIN = 2f
        const val OUTWARD_MAX = 45f
        const val KNEE_MAX = 90f

        /** The free pose [s] is drawn with, or null: only on all fours, with the pelvis joint and the switch on. */
        fun of(s: VulvaDeformationState): FreeLegPose? =
            if (s.allFoursMode && s.vulvaRealism.pelvisJoint && s.vulvaRealism.freePose) s.freeLegPose else null
    }
}
