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
 * stop a dragged arm. Points are in her upper body's frame ([SitUpBend.upper]).
 */
internal class BackBed(private val angle: Float) {
    private val q = FloatArray(3)

    /** Where [p] is drawn. */
    fun drawn(p: BlossomArmIkRig.Vec3): BlossomArmIkRig.Vec3 {
        if (angle <= 0f) return p
        SitUpBend.upper(p.x, p.y, p.z, angle, q)
        return BlossomArmIkRig.Vec3(q[0], q[1], q[2])
    }

    /** How far [p] is above the bed. */
    fun clear(p: BlossomArmIkRig.Vec3): Float {
        SitUpBend.upper(p.x, p.y, p.z, angle, q)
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

    /** The forearm's middle at [p] is clear of her trunk and her head. */
    fun clearOfHer(p: BlossomArmIkRig.Vec3): Boolean {
        if (p.y < NECK && BlossomArmIkRig.evaluateTorsoOnlySdfApprox(p.x, p.y, p.z) < TRUNK) return false
        val hx = (p.x - FreeRoll.HEAD[0]) / (FreeRoll.HEAD_R[0] + SKIN)
        val hy = (p.y - FreeRoll.HEAD[1]) / (FreeRoll.HEAD_R[1] + SKIN)
        val hz = (p.z - FreeRoll.HEAD[2]) / (FreeRoll.HEAD_R[2] + SKIN)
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
