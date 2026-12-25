package com.example.ui.components

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Beta Lab "Free pose" (in progress): her legs posed by joint angles instead of a named position. On all fours with the
 * pelvis joint on ([VulvaRealism.freePose], [VulvaRealism.pelvisJoint]), the leg rig runs its all-fours path with both
 * spreads 0 but takes its hip, knee and ankle from these angles ([knee], [ankle], [hip]), bending the hip less and the
 * knee more where needed to keep the knee and ankle clear of the table, and turns each foot down from relaxed only as
 * far as its toes need to clear it; her body's shape is one blend for the whole body between where her skin is drawn
 * and her trunk on all fours ([blend], [PelvisJoint.freePose]). Angles in degrees: each hip bends 20-90, both legs turn
 * outward 2-45, both knees bend 0-90.
 *
 * Each hip bend is held at [HIP_MIN] or more however a pose is built (sliders, [copy], saved or restored state): a pose
 * asked for below it is the same pose as at [HIP_MIN]. Below it her thigh rises behind a buttock that stays put; the
 * last degrees toward a straight leg are to come from her lower back arching instead.
 */
class FreeLegPose(
    leftHipDeg: Float = 82f,
    rightHipDeg: Float = 82f,
    val outwardDeg: Float = 7f,
    val kneeDeg: Float = 69f,
) {
    /** The left hip's bend, never below [HIP_MIN]. */
    val leftHipDeg: Float = leftHipDeg.coerceAtLeast(HIP_MIN)

    /** The right hip's bend, never below [HIP_MIN]. */
    val rightHipDeg: Float = rightHipDeg.coerceAtLeast(HIP_MIN)

    fun copy(
        leftHipDeg: Float = this.leftHipDeg,
        rightHipDeg: Float = this.rightHipDeg,
        outwardDeg: Float = this.outwardDeg,
        kneeDeg: Float = this.kneeDeg,
    ) = FreeLegPose(leftHipDeg, rightHipDeg, outwardDeg, kneeDeg)

    override fun equals(other: Any?): Boolean = other is FreeLegPose &&
        leftHipDeg.compareTo(other.leftHipDeg) == 0 && rightHipDeg.compareTo(other.rightHipDeg) == 0 &&
        outwardDeg.compareTo(other.outwardDeg) == 0 && kneeDeg.compareTo(other.kneeDeg) == 0

    override fun hashCode(): Int =
        ((leftHipDeg.hashCode() * 31 + rightHipDeg.hashCode()) * 31 + outwardDeg.hashCode()) * 31 + kneeDeg.hashCode()

    override fun toString(): String =
        "FreeLegPose(leftHipDeg=$leftHipDeg, rightHipDeg=$rightHipDeg, outwardDeg=$outwardDeg, kneeDeg=$kneeDeg)"

    private fun rad(d: Float) = d * (Math.PI.toFloat() / 180f)

    /** How far [side]'s hip lifts with the pelvis, 0..1: from that side's hip bend, none at 30 degrees, all of it by 82. */
    fun lift(side: Float): Float = ((hipDeg(side) - 30f) / 52f).coerceIn(0f, 1f)

    /** One leg's share of the all-fours shape: smooth, none at 30 degrees of hip bend, all of it by 82. */
    fun legBlend(hipDeg: Float): Float {
        val t = ((hipDeg - 30f) / 52f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** The whole body's share of the all-fours shape: the average of both legs' (never one per side). */
    val blend: Float
        get() = 0.5f * (legBlend(leftHipDeg) + legBlend(rightHipDeg))

    /** The hip for [side] (-1 left, +1 right) from its rest point: lifted with the pelvis by that side's [lift]. */
    internal fun hip(side: Float, restHip: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 =
        restHip + BlossomArmIkRig.Vec3(0f, -0.06f, -0.26f) * lift(side)

    /** [side]'s hip bend on its slider. */
    fun hipDeg(side: Float) = if (side < 0f) leftHipDeg else rightHipDeg

    /** The knee: from the hip, turned outward and bent toward her front by [hipDeg], [femurLength] away. */
    internal fun knee(side: Float, hip: BlossomArmIkRig.Vec3, femurLength: Float, hipDeg: Float): BlossomArmIkRig.Vec3 {
        val bend = rad(hipDeg)
        val out = rad(outwardDeg)
        return hip + BlossomArmIkRig.Vec3(side * sin(out), -cos(out) * cos(bend), cos(out) * sin(bend)) * femurLength
    }

    /** The ankle: from the knee, the shin bent back by [kneeDeg] from the thigh's [hipDeg], [shinLength] away. */
    internal fun ankle(side: Float, knee: BlossomArmIkRig.Vec3, shinLength: Float, hipDeg: Float, kneeDeg: Float): BlossomArmIkRig.Vec3 {
        val a = rad(hipDeg) - rad(kneeDeg)
        val dx = -side * 0.09f
        val dy = -cos(a)
        val dz = sin(a)
        val l = sqrt(dx * dx + dy * dy + dz * dz)
        return knee + BlossomArmIkRig.Vec3(dx / l, dy / l, dz / l) * shinLength
    }

    companion object {
        /** The least hip bend (degrees) a free pose has, on its sliders and however else it is built. */
        const val HIP_MIN = 20f
        const val HIP_MAX = 90f
        /** Least clearance of the knee above the all-fours table, along its up direction ([BlossomLegIkRig]). */
        const val KNEE_CLEAR = 0.35f
        /** Least clearance of the ankle above the table, along its up direction. */
        const val ANKLE_CLEAR = 0.25f
        /** The knee may bend this far (degrees) to keep the ankle clear of the table. */
        const val KNEE_LIMIT = 150f
        /** Least height of the toes above the table (along z), turning the foot down from relaxed if needed. */
        const val TOE_CLEAR = 0.12f
        const val OUTWARD_MIN = 2f
        const val OUTWARD_MAX = 45f
        const val KNEE_MAX = 90f

        /** The free pose [s] is drawn with, or null: only on all fours, with the pelvis joint and the switch on. */
        fun of(s: VulvaDeformationState): FreeLegPose? =
            if (s.allFoursMode && s.vulvaRealism.pelvisJoint && s.vulvaRealism.freePose) s.freeLegPose else null
    }
}
