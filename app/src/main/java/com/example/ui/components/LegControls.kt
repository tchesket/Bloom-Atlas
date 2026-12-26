package com.example.ui.components

/**
 * The rules behind the Movements menu's leg sliders. On all fours they set the free pose's leg angles ([FreeLegPose],
 * [VulvaRealism.freePose]); on her back they set that position's own leg settings ([OnBackLegs]), so her pelvis stays
 * where On Back puts it. The positions, back and arms beyond that are the free movement alpha (Settings).
 */
internal object LegControls {
    /** The alpha's positions. Lying on her back is left out: the On Back position does that, pelvis included. */
    val ALPHA_POSITIONS: List<FreePosition> =
        listOf(FreePosition.KNEELING_UP, FreePosition.STANDING, FreePosition.SITTING, FreePosition.ON_SIDE)

    /** How far outward (degrees) a leg on all fours turns per unit of its spread (measured on the leg rig). */
    private const val OUTWARD_PER_SPREAD = 18f

    /**
     * Which leg (-1 or +1 along x) a slider moves: the one on that side of the screen in the position's opening view,
     * seen from her feet. On her back she faces the camera, on all fours she faces away from it.
     */
    fun side(left: Boolean, allFours: Boolean): Float = if (left == allFours) 1f else -1f

    /** A hip bend as the slider shows it in [position]: 0 fully bent, 1 as straight as it goes. */
    fun straightness(hipDeg: Float, position: FreePosition = FreePosition.ALL_FOURS): Float =
        ((position.hipMax - hipDeg) / (position.hipMax - position.hipMin)).coerceIn(0f, 1f)

    /** The hip bend (degrees) for a slider at [straightness] in [position]. */
    fun hipDeg(straightness: Float, position: FreePosition = FreePosition.ALL_FOURS): Float =
        position.hipMax + (position.hipMin - position.hipMax) * straightness.coerceIn(0f, 1f)

    /** [r] with her legs following the all-fours sliders, which need the pelvis joint. */
    fun adjusting(r: VulvaRealism): VulvaRealism = r.copy(pelvisJoint = true, freePose = true)

    /** What stays of [p] without the alpha: her legs on all fours, or nothing from one of the alpha's positions. */
    fun legsOnly(p: FreeLegPose): FreeLegPose =
        if (p.position != FreePosition.ALL_FOURS) FreeLegPose()
        else FreeLegPose(p.leftHipDeg, p.rightHipDeg, p.outwardDeg, p.kneeDeg, outwardSplitDeg = p.outwardSplitDeg, kneeSplitDeg = p.kneeSplitDeg)

    /** Where the all-fours sliders start with her knees spread by [leftSpread] and [rightSpread], so nothing jumps. */
    fun start(leftSpread: Float, rightSpread: Float): FreeLegPose {
        // As drawn: a spread from On Back can be wider than all fours goes.
        fun drawn(v: Float) = v.coerceIn(BlossomLegIkRig.ALL_FOURS_MIN_LEG_SPREAD, BlossomLegIkRig.ALL_FOURS_MAX_LEG_SPREAD)
        val l = drawn(leftSpread)
        val r = drawn(rightSpread)
        return dragged(FreeLegPose(), 0.5f * (l + r)).copy(outwardSplitDeg = 0.5f * OUTWARD_PER_SPREAD * (r - l))
    }

    /** [p] after a knee is dragged sideways by [spread] (as the drag would have changed that leg's spread). */
    fun dragged(p: FreeLegPose, spread: Float): FreeLegPose =
        p.copy(outwardDeg = (p.outwardDeg + OUTWARD_PER_SPREAD * spread).coerceIn(FreeLegPose.OUTWARD_MIN, FreeLegPose.OUTWARD_MAX))
}

/** [side]'s hip bend (-1 or +1 along x), degrees. */
internal fun FreeLegPose.hipOf(side: Float): Float = if (side < 0f) leftHipDeg else rightHipDeg

/** This pose with [side]'s hip bent to [deg]. */
internal fun FreeLegPose.withHip(side: Float, deg: Float): FreeLegPose =
    if (side < 0f) copy(leftHipDeg = deg) else copy(rightHipDeg = deg)

/**
 * Her legs on her back as the sliders set them: each leg from bent (0) to straight (1), how far apart both are
 * (-0.88..1, 0 at rest) and how far the knees fall out ([kneesOut], frog legs, 0..1). A leg cannot be straight and
 * fallen out at once: asking for more of one takes just enough off the other, so nothing jumps.
 */
internal data class OnBackLegs(val left: Float, val right: Float, val apart: Float, val kneesOut: Float) {
    /** [side]'s leg (-1 or +1 along x) straightened to [straight]. */
    fun withLeg(side: Float, straight: Float): OnBackLegs {
        val v = straight.coerceIn(0f, 1f)
        val next = if (side < 0f) copy(left = v) else copy(right = v)
        return next.copy(kneesOut = minOf(kneesOut, 1f - maxOf(next.left, next.right)))
    }

    fun withApart(v: Float): OnBackLegs = copy(apart = v.coerceIn(APART_MIN, APART_MAX))

    fun withKneesOut(v: Float): OnBackLegs {
        val k = v.coerceIn(0f, 1f)
        return copy(kneesOut = k, left = minOf(left, 1f - k), right = minOf(right, 1f - k))
    }

    fun leg(side: Float): Float = if (side < 0f) left else right

    companion object {
        const val APART_MIN = BlossomSdfBodyBuilder.MANUAL_MIN_LEG_SPREAD
        const val APART_MAX = 1f
    }
}
