package com.example.ui.components

/**
 * Her arm on her back as posed by dragging ([PoseMode]): [arm], taken over from her ready-made arm pose by [share] (1:
 * all of it). [near]: the free arm nearest that ready-made pose, if it has been looked for ([PoseHandles.armAsDrawn]).
 */
data class BackArm(val arm: FreeArm, val share: Float = 1f, val near: FreeArm? = null)

/** [side]'s dragged arm ([BackArm]), if she is on her back and has one. */
internal fun VulvaDeformationState.backArm(side: Float): BackArm? =
    (if (side < 0f) leftBackArm else rightBackArm)?.takeIf { !allFoursMode && it.share > 0f }

internal fun VulvaDeformationState.withBackArm(side: Float, arm: BackArm?): VulvaDeformationState =
    if (side < 0f) copy(leftBackArm = arm) else copy(rightBackArm = arm)

/**
 * The bed under her on her back, turned up with her upper body as she sits up by [angle], and her own body, as they
 * stop a dragged arm. Points are in her upper body's frame ([SitUpBend.upper], and before it [LyingBend.chest] with her
 * lower back bent).
 */
internal class BackBed(private val angle: Float, private val lying: LyingBend? = null) {
    private val q = FloatArray(3)

    /** Up from the bed, as her upper body sees it. */
    val up: BlossomArmIkRig.Vec3 = if (lying == null) BlossomArmIkRig.Vec3(0f, 0f, 1f) else {
        lying.chestTurnBack(0f, 0f, 1f, q); BlossomArmIkRig.Vec3(q[0], q[1], q[2])
    }

    /** Out to her [side] along the bed. */
    fun out(side: Float): BlossomArmIkRig.Vec3 = BlossomArmIkRig.Vec3(side, 0f, 0f) - up * (side * up.x)

    /** The part of [v] along the bed. */
    fun along(v: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 = v - up * v.dot(up)

    /** [along] as a direction; where [v] is straight up or down, out to her [side]. */
    fun way(v: BlossomArmIkRig.Vec3, side: Float): BlossomArmIkRig.Vec3 = along(v).let { if (it.len() < 1e-4f) out(side).normalized() else it.normalized() }

    private fun place(p: BlossomArmIkRig.Vec3) {
        if (lying == null) { SitUpBend.upper(p.x, p.y, p.z, angle, q); return }
        lying.chest(p.x, p.y, p.z, q)
        SitUpBend.upper(q[0], q[1], q[2], angle, q)
    }

    /** Where [p] is drawn. */
    fun drawn(p: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 {
        if (angle <= 0f && lying == null) return p
        place(p)
        return BlossomArmIkRig.Vec3(q[0], q[1], q[2])
    }

    /** How far [p] is above the bed. */
    fun clear(p: BlossomArmIkRig.Vec3): Float {
        place(p)
        SitUpBend.unbend(q[0], q[1], q[2], angle, q)
        return q[2] - BlossomBodyBuilder.mattressSurfaceZ(q[1])
    }

    /** Her forearm and hand from the elbow [el] along [d] lie on the bed or above it, all along, as thick as each part is. */
    fun rests(el: BlossomArmIkRig.Vec3, d: BlossomArmIkRig.Vec3, reach: Float): Boolean {
        for (i in 1..SAMPLES) {
            val at = reach * i / SAMPLES
            val w = (at / BlossomArmIkRig.FOREARM_LEN).coerceAtMost(1f)
            if (clear(el + d * at) < ELBOW + (HAND - ELBOW) * w) return false
        }
        return true
    }

    /** Her hand from the wrist at [w] along [d] lies on the bed or above it. */
    fun handRests(w: BlossomArmIkRig.Vec3, d: BlossomArmIkRig.Vec3): Boolean = (1..HAND_SAMPLES).all { clear(w + d * (HAND_LEN * it / HAND_SAMPLES)) >= HAND }

    /** How far [p] is off her trunk; far off at her neck and head. */
    fun offTrunk(p: BlossomArmIkRig.Vec3): Float {
        q[0] = p.x; q[1] = p.y; q[2] = p.z
        if (lying != null) { lying.chest(p.x, p.y, p.z, q); lying.unbend(q[0], q[1], q[2], q) }
        return if (q[1] < NECK) BlossomArmIkRig.evaluateTorsoOnlySdfApprox(q[0], q[1], q[2]) else Float.MAX_VALUE
    }

    /**
     * How far (as a part of its length to how far out it reaches) her upper arm let down to the side from the shoulder at
     * [p] leans down to lie on the bed: with her back curled up off it, further than lying straight ([SAG]).
     */
    fun sag(p: BlossomArmIkRig.Vec3): Float {
        if (lying == null) return SAG
        val c = ((clear(p) - ELBOW) / BlossomArmIkRig.UPPER_ARM_LEN + 0.03f).coerceIn(0f, 0.8f)
        return (c / kotlin.math.sqrt(1f - c * c)).coerceAtLeast(SAG)
    }

    /** Her forearm along [d] from the elbow [el], [share] of the way let down onto the bed where her bent back holds it up. */
    fun laidDown(d: BlossomArmIkRig.Vec3, el: BlossomArmIkRig.Vec3, share: Float): BlossomArmIkRig.Vec3 {
        if (lying == null || share <= 0f) return d
        val lies = ((clear(el) - HAND) / BlossomArmIkRig.FOREARM_LEN).coerceIn(-0.5f, 0.5f)
        return (d - up * ((lies + d.dot(up)).coerceAtLeast(0f) * share)).normalized()
    }

    /** The forearm's middle at [p] is clear of her trunk and her head. */
    fun clearOfHer(p: BlossomArmIkRig.Vec3): Boolean {
        // Her trunk below her chest and her head may be bent from where her chest has them.
        if (offTrunk(p) < TRUNK) return false
        q[0] = p.x; q[1] = p.y; q[2] = p.z
        lying?.neck?.undo(p.x, p.y, p.z, q)
        val hx = (q[0] - FreeRoll.HEAD[0]) / (FreeRoll.HEAD_R[0] + SKIN)
        val hy = (q[1] - FreeRoll.HEAD[1]) / (FreeRoll.HEAD_R[1] + SKIN)
        val hz = (q[2] - FreeRoll.HEAD[2]) / (FreeRoll.HEAD_R[2] + SKIN)
        return hx * hx + hy * hy + hz * hz >= 1f
    }

    /** The furthest down (as a part of a bone's direction) no further than [wanted] at which [ok]; null: [wanted] itself is. */
    inline fun lowest(wanted: Float, ok: (Float) -> Boolean): Float? {
        if (ok(wanted)) return null
        var hi = wanted
        var lo = wanted
        while (lo > -1f) {
            lo = (lo - 0.125f).coerceAtLeast(-1f)
            if (ok(lo)) break
            hi = lo
        }
        repeat(12) {
            val mid = 0.5f * (lo + hi)
            if (ok(mid)) lo = mid else hi = mid
        }
        return lo
    }

    companion object {
        /** Her elbow's and hand's middles above the bed, as her resting arm lies. */
        const val ELBOW = 0.355f
        const val HAND = 0.19f
        /** How far an arm out to the side leans down onto the bed (as a part of its direction). */
        const val SAG = 0.12f
        private const val HAND_LEN = 1.5f
        private const val HAND_SAMPLES = 5
        /** Her forearm's middle off her trunk: her resting arm lies 0.35 from it. */
        private const val TRUNK = 0.32f
        private const val SKIN = 0.30f
        private const val NECK = 4.9f
        private const val SAMPLES = 10
    }
}
