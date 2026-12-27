package com.example.ui.components

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Her free pose, set by the leg sliders in the Movements menu ([LegControls]): her legs posed by joint angles instead of a named position. On all fours with the
 * pelvis joint on ([VulvaRealism.freePose], [VulvaRealism.pelvisJoint]), the leg rig runs its all-fours path with both
 * spreads 0 but takes its hip, knee and ankle from these angles ([knee], [ankle], [hip]), bending the hip less and the
 * knee more where needed to keep the knee and ankle clear of the table, and turns each foot down from relaxed only as
 * far as its toes need to clear it; her body's shape is one blend for the whole body between where her skin is drawn
 * and her trunk on all fours ([blend], [PelvisJoint.freePose]). Angles in degrees: each hip bends 12-90, both legs turn
 * outward 2-45, both knees bend 0-90 (each by its own angle where they are split, [outwardOf], [kneeOf]).
 *
 * Each hip bend is held at [HIP_MIN] or more however a pose is built (sliders, [copy], saved or restored state): a pose
 * asked for below it is the same pose as at [HIP_MIN]. Below it her thigh rises behind a buttock that stays put; the
 * last degrees toward a straight leg come from her lower back instead.
 *
 * Her lower back ([FreeBack]): arch/round ([archDeg], + arches), lean ([leanDeg]) and twist ([twistDeg]), all 0 by
 * default; with all three at 0 nothing changes. The hip sliders are the hips' angles against the table; inside her
 * body each hip gains the pelvis's pitch by that leg's share of the all-fours shape ([hipDeg]), and that angle is the
 * one used for her legs, lift, blend and buttocks.
 */
class FreeLegPose(
    leftHipDeg: Float = 82f,
    rightHipDeg: Float = 82f,
    val outwardDeg: Float = 7f,
    val kneeDeg: Float = 69f,
    archDeg: Float = 0f,
    leanDeg: Float = 0f,
    twistDeg: Float = 0f,
    /** Her arms ([FreeArm]): null keeps that hand on the table as before. */
    val leftArm: FreeArm? = null,
    val rightArm: FreeArm? = null,
    /** Her position ([FreePosition]): what she rests on, and so its ground's direction. */
    val position: FreePosition = FreePosition.ALL_FOURS,
    /**
     * The height of her ground ([Ground.height]); NaN for the position's own: on all fours the exam table, else as
     * measured ([FreeGroundHeights], filled in by [of]).
     */
    val groundHeight: Float = Float.NaN,
    /**
     * Kneeling and standing ([FreePosition.balanced]): where her balance puts the ground and how her carrying legs meet
     * it ([FreeBalance]); filled in with the height by [of], null for the position's own ground.
     */
    val balance: FreeBalance.Solution? = null,
    /** On her back ([FreePosition.ON_BACK]): her feet on the ground (knees solved, soles flat) or, off, as the sliders. */
    val feetDown: Boolean = true,
    /**
     * Each leg on its own: half of how much further her right leg turns outward, and its knee bends, than her left's
     * ([outwardOf], [kneeOf]). 0 for both alike; [outwardDeg] and [kneeDeg] stay the two legs' average.
     */
    val outwardSplitDeg: Float = 0f,
    val kneeSplitDeg: Float = 0f,
) {
    /** What she rests on ([Ground]): her position's ground (or her balance's) at its height. */
    val ground: Ground by lazy {
        val h = when {
            !groundHeight.isNaN() -> groundHeight
            position == FreePosition.ALL_FOURS -> Ground.ALL_FOURS.height
            else -> FreeGroundHeights.FAR
        }
        val b = balance
        if (b != null) Ground(b.upX, b.upY, b.upZ, h) else position.groundAt(h)
    }

    /** Whether [side]'s leg carries her (kneeling, standing: [balance]'s share 0.5 or more); false elsewhere. */
    fun carries(side: Float): Boolean = (balance?.share(side) ?: 0f) >= 0.5f

    /** On her back with her feet on the ground: the knees solved so each ankle is [FEET_DOWN_ANKLE] above it, soles flat. */
    val feetOnGround: Boolean get() = position == FreePosition.ON_BACK && feetDown

    /** The knee angle [side]'s leg is posed with where it carries her: the balance's when kneeling, else its own. */
    fun posedKneeDeg(side: Float): Float = balance?.kneeDeg?.takeIf { !it.isNaN() } ?: kneeOf(side)

    /** [side]'s share of a split about [average], within its slider's range ([average] itself without a split). */
    private fun ofSide(side: Float, average: Float, split: Float, min: Float, max: Float): Float =
        if (split == 0f) average else (average + (if (side < 0f) -split else split)).coerceIn(min, max)

    /** How far [side]'s leg (-1 left, +1 right) turns outward. */
    fun outwardOf(side: Float): Float = ofSide(side, outwardDeg, outwardSplitDeg, OUTWARD_MIN, OUTWARD_MAX)

    /** [side]'s knee bend. */
    fun kneeOf(side: Float): Float = ofSide(side, kneeDeg, kneeSplitDeg, 0f, KNEE_MAX)

    /** This pose with [side]'s leg alone turned outward by [deg]. */
    fun withOutward(side: Float, deg: Float): FreeLegPose {
        val v = deg.coerceIn(OUTWARD_MIN, OUTWARD_MAX)
        val other = outwardOf(-side)
        return copy(outwardDeg = 0.5f * (v + other), outwardSplitDeg = 0.5f * (if (side < 0f) other - v else v - other))
    }

    /** This pose with [side]'s knee alone bent by [deg]. */
    fun withKnee(side: Float, deg: Float): FreeLegPose {
        val v = deg.coerceIn(0f, KNEE_MAX)
        val other = kneeOf(-side)
        return copy(kneeDeg = 0.5f * (v + other), kneeSplitDeg = 0.5f * (if (side < 0f) other - v else v - other))
    }

    /** The left hip's bend, never below its position's least ([FreePosition.hipMin]); sitting, nor above its most. */
    val leftHipDeg: Float = hipIn(position, leftHipDeg)

    /** The right hip's bend, held as the left's. */
    val rightHipDeg: Float = hipIn(position, rightHipDeg)

    /** Her lower back's arch (+) or rounding (-), lean and twist (degrees), each held to its slider's range. */
    val archDeg: Float = archDeg.coerceIn(ARCH_MIN, ARCH_MAX)
    val leanDeg: Float = leanDeg.coerceIn(-LEAN_MAX, LEAN_MAX)
    val twistDeg: Float = twistDeg.coerceIn(-TWIST_MAX, TWIST_MAX)

    /** Her lower back for this pose, or null with all three sliders at 0. */
    internal val back: FreeBack? by lazy { FreeBack.of(this) }

    /** Lying, her neck bent so her head rests on the ground ([FreeNeck]), or null with her head in line with her back. */
    internal val neck: FreeNeck? by lazy { FreeNeck.of(this) }

    fun copy(
        leftHipDeg: Float = this.leftHipDeg,
        rightHipDeg: Float = this.rightHipDeg,
        outwardDeg: Float = this.outwardDeg,
        kneeDeg: Float = this.kneeDeg,
        archDeg: Float = this.archDeg,
        leanDeg: Float = this.leanDeg,
        twistDeg: Float = this.twistDeg,
        leftArm: FreeArm? = this.leftArm,
        rightArm: FreeArm? = this.rightArm,
        position: FreePosition = this.position,
        groundHeight: Float = this.groundHeight,
        balance: FreeBalance.Solution? = this.balance,
        feetDown: Boolean = this.feetDown,
        outwardSplitDeg: Float = this.outwardSplitDeg,
        kneeSplitDeg: Float = this.kneeSplitDeg,
    ) = FreeLegPose(leftHipDeg, rightHipDeg, outwardDeg, kneeDeg, archDeg, leanDeg, twistDeg, leftArm, rightArm, position, groundHeight,
        balance, feetDown, outwardSplitDeg, kneeSplitDeg)

    /** [side]'s arm (-1 left, +1 right), or null with that hand on the table. */
    fun arm(side: Float): FreeArm? = if (side < 0f) leftArm else rightArm

    /** This pose without its arms: what her legs, back and body shape depend on. */
    val withoutArms: FreeLegPose
        get() = if (leftArm == null && rightArm == null) this else copy(leftArm = null, rightArm = null)

    override fun equals(other: Any?): Boolean = other is FreeLegPose &&
        leftHipDeg.compareTo(other.leftHipDeg) == 0 && rightHipDeg.compareTo(other.rightHipDeg) == 0 &&
        outwardDeg.compareTo(other.outwardDeg) == 0 && kneeDeg.compareTo(other.kneeDeg) == 0 &&
        archDeg.compareTo(other.archDeg) == 0 && leanDeg.compareTo(other.leanDeg) == 0 &&
        twistDeg.compareTo(other.twistDeg) == 0 && leftArm == other.leftArm && rightArm == other.rightArm &&
        position == other.position && groundHeight.compareTo(other.groundHeight) == 0 && balance == other.balance &&
        feetDown == other.feetDown && outwardSplitDeg.compareTo(other.outwardSplitDeg) == 0 &&
        kneeSplitDeg.compareTo(other.kneeSplitDeg) == 0

    override fun hashCode(): Int {
        var h = ((leftHipDeg.hashCode() * 31 + rightHipDeg.hashCode()) * 31 + outwardDeg.hashCode()) * 31 + kneeDeg.hashCode()
        h = ((h * 31 + archDeg.hashCode()) * 31 + leanDeg.hashCode()) * 31 + twistDeg.hashCode()
        h = (h * 31 + (leftArm?.hashCode() ?: 0)) * 31 + (rightArm?.hashCode() ?: 0)
        h = (((h * 31 + position.hashCode()) * 31 + groundHeight.hashCode()) * 31 + (balance?.hashCode() ?: 0)) * 31 + feetDown.hashCode()
        return (h * 31 + outwardSplitDeg.hashCode()) * 31 + kneeSplitDeg.hashCode()
    }

    override fun toString(): String =
        "FreeLegPose(leftHipDeg=$leftHipDeg, rightHipDeg=$rightHipDeg, outwardDeg=$outwardDeg, kneeDeg=$kneeDeg, " +
            "archDeg=$archDeg, leanDeg=$leanDeg, twistDeg=$twistDeg, leftArm=$leftArm, rightArm=$rightArm, position=$position, groundHeight=$groundHeight, balance=$balance, feetDown=$feetDown, " +
            "outwardSplitDeg=$outwardSplitDeg, kneeSplitDeg=$kneeSplitDeg)"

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
        get() = 0.5f * (legBlend(hipDeg(-1f)) + legBlend(hipDeg(1f)))

    /** The hip for [side] (-1 left, +1 right) from its rest point: lifted with the pelvis by that side's [lift]. */
    internal fun hip(side: Float, restHip: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 =
        restHip + BlossomArmIkRig.Vec3(0f, -0.06f, -0.26f) * lift(side)

    /** The hip for [side] as it would be lifted at a hip bend of [deg] ([hip] at that bend). */
    internal fun hipAt(side: Float, restHip: BlossomArmIkRig.Vec3, deg: Float): BlossomArmIkRig.Vec3 =
        restHip + BlossomArmIkRig.Vec3(0f, -0.06f, -0.26f) * ((deg - 30f) / 52f).coerceIn(0f, 1f)

    /** [side]'s hip bend on its slider (against the table). */
    fun sliderHipDeg(side: Float) = if (side < 0f) leftHipDeg else rightHipDeg

    /**
     * [side]'s hip bend inside her body: the slider, plus her pelvis's pitch from her lower back by that leg's share of
     * the all-fours shape ([FreeBack.innerHipDeg]); the slider itself with her back straight. Not capped at [HIP_MAX].
     */
    fun hipDeg(side: Float): Float = back?.innerHipDeg(this, side) ?: sliderHipDeg(side)

    /** The knee: from the hip, turned outward and bent toward her front by [hipDeg], [femurLength] away. */
    internal fun knee(side: Float, hip: BlossomArmIkRig.Vec3, femurLength: Float, hipDeg: Float, outDeg: Float = outwardOf(side)): BlossomArmIkRig.Vec3 {
        val bend = rad(hipDeg)
        val out = rad(outDeg)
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
        const val HIP_MIN = 12f
        const val HIP_MAX = 90f

        private fun hipIn(position: FreePosition, deg: Float) =
            if (position == FreePosition.SITTING) deg.coerceIn(position.hipMin, position.hipMax) else deg.coerceAtLeast(HIP_MIN)
        /** Sitting: how high each ankle joint is held above the floor, and by how far past [FreePosition.hipMin] the sole is flat. */
        const val SITTING_ANKLE = 0.24f
        const val SITTING_SOLE_FLAT = 15f
        /** Least clearance of the knee above the all-fours table, along its up direction ([BlossomLegIkRig]). */
        const val KNEE_CLEAR = 0.35f
        /** Least clearance of the ankle above the table, along its up direction. */
        const val ANKLE_CLEAR = 0.25f
        /** Lying on her side, the farthest the ground turns her lower leg inward (degrees outward). */
        const val SIDE_IN_MAX = -30f
        /** The knee may bend this far (degrees) to keep the ankle clear of the table. */
        const val KNEE_LIMIT = 150f
        /** On her back with her feet down: how high each ankle joint is held above the ground. */
        const val FEET_DOWN_ANKLE = 0.24f
        /** Above this hip bend her feet-down knee stays at its solution here, and her foot eases back to relaxed. */
        const val FEET_DOWN_HIP = 40f
        /** Least height of the toes above the table (along z), turning the foot down from relaxed if needed. */
        const val TOE_CLEAR = 0.12f
        /** Her lower back's sliders (degrees): arch/round, lean and twist. */
        const val ARCH_MIN = -30f
        const val ARCH_MAX = 20f
        const val LEAN_MAX = 20f
        const val TWIST_MAX = 20f
        const val OUTWARD_MIN = 2f
        const val OUTWARD_MAX = 45f
        const val KNEE_MAX = 90f

        /** The free pose [s] is drawn with, or null: only on all fours, with the pelvis joint and the switch on. */
        fun of(s: VulvaDeformationState): FreeLegPose? {
            if (!(s.allFoursMode && s.vulvaRealism.pelvisJoint && s.vulvaRealism.freePose)) return null
            val p = s.freeLegPose
            // Off all fours its ground's height is the one measured for this pose ([FreeGroundHeights]).
            return if (p.position == FreePosition.ALL_FOURS || !p.groundHeight.isNaN()) p
                else FreeGroundHeights.resolve(p, s.betaRealismFullFrontThigh)
        }
    }
}

/**
 * One free arm in a free pose ([FreeLegPose.leftArm], [FreeLegPose.rightArm]) or on her back ([BackArm]), in degrees,
 * each held to what her arm can do (its slider's range; dragged, the elbow and forearm go further): [raiseDeg] (0 along her side, 90 straight in front, 140 overhead), [outDeg] away from her side, [elbowDeg]
 * bend, [turnDeg] the forearm about the upper arm (+ inward), [palmDeg] the hand about the forearm. Switched to free it
 * starts at the defaults. Solved by [BlossomArmIkRig.solveAllFoursSupportArm].
 */
class FreeArm(
    raiseDeg: Float = 60f,
    outDeg: Float = 20f,
    elbowDeg: Float = 40f,
    turnDeg: Float = 0f,
    palmDeg: Float = 0f,
) {
    val raiseDeg: Float = raiseDeg.coerceIn(RAISE_MIN, RAISE_MAX)
    val outDeg: Float = outDeg.coerceIn(0f, OUT_MAX)
    val elbowDeg: Float = elbowDeg.coerceIn(0f, ELBOW_LIMIT)
    val turnDeg: Float = turnDeg.coerceIn(TURN_MIN, TURN_LIMIT)
    val palmDeg: Float = palmDeg.coerceIn(PALM_MIN, PALM_MAX)

    fun copy(raiseDeg: Float = this.raiseDeg, outDeg: Float = this.outDeg, elbowDeg: Float = this.elbowDeg,
             turnDeg: Float = this.turnDeg, palmDeg: Float = this.palmDeg) = FreeArm(raiseDeg, outDeg, elbowDeg, turnDeg, palmDeg)

    override fun equals(other: Any?): Boolean = other is FreeArm &&
        raiseDeg.compareTo(other.raiseDeg) == 0 && outDeg.compareTo(other.outDeg) == 0 &&
        elbowDeg.compareTo(other.elbowDeg) == 0 && turnDeg.compareTo(other.turnDeg) == 0 && palmDeg.compareTo(other.palmDeg) == 0

    override fun hashCode(): Int =
        (((raiseDeg.hashCode() * 31 + outDeg.hashCode()) * 31 + elbowDeg.hashCode()) * 31 + turnDeg.hashCode()) * 31 + palmDeg.hashCode()

    override fun toString(): String = "FreeArm(raise=$raiseDeg, out=$outDeg, elbow=$elbowDeg, turn=$turnDeg, palm=$palmDeg)"

    companion object {
        const val RAISE_MIN = -40f
        const val RAISE_MAX = 140f
        const val OUT_MAX = 85f
        /** Past 100 a few triangles of the elbow turn over. */
        const val ELBOW_MAX = 100f
        /** How far her elbow bends and her forearm turns in at all, as in her ready-made poses: dragged on her back, where her hand reaches her face. */
        const val ELBOW_LIMIT = 130f
        const val TURN_LIMIT = 100f
        fun elbowMax(onBack: Boolean) = if (onBack) ELBOW_LIMIT else ELBOW_MAX
        fun turnMax(onBack: Boolean) = if (onBack) TURN_LIMIT else TURN_MAX
        const val TURN_MIN = -60f
        const val TURN_MAX = 80f
        /** Wide enough for a hanging hand to face her thigh ([FreePosition.HANG_PALM]) on either side. */
        const val PALM_MIN = -70f
        const val PALM_MAX = 70f
    }
}
