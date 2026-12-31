package com.example.ui.components

/**
 * Her buttocks lagging behind her legs as they move, then settling: each change of her legs kicks the buttock springs
 * ([VulvaDeformationState.leftGluteX] and the rest, drawn by [BlossomSdfBodyBuilder.applyGluteElasticity]) the other
 * way, and the springs bring them back with a little wobble. A leg going up leaves its buttock behind toward her feet,
 * one going out leaves it toward her middle.
 */
internal object LegJiggle {
    /** Kick along her body per degree a leg is raised. */
    const val RAISE_KICK = 0.05f
    /** Kick across her per unit her legs go apart or fall out (frog legs). */
    const val SPREAD_KICK = 4f
    /** No kick is bigger than this (a whole pose applied at once). */
    const val MAX = 0.5f

    /** What of her legs moves her buttocks. */
    data class Legs(
        val leftRaise: Float, val rightRaise: Float,
        val leftExtend: Float, val rightExtend: Float,
        val frog: Float, val leftSpread: Float, val rightSpread: Float
    )

    /** The kick for a move from [was] to [now] into [out]: left x, left y, right x, right y (as the buttock springs). */
    fun kick(was: Legs, now: Legs, out: FloatArray) {
        val frog = now.frog - was.frog
        // Her left is -x: going out it moves -x, so its buttock lags toward +x.
        out[0] = (SPREAD_KICK * (now.leftSpread - was.leftSpread + frog)).coerceIn(-MAX, MAX)
        out[1] = (-RAISE_KICK * (now.leftRaise - was.leftRaise)).coerceIn(-MAX, MAX)
        out[2] = (-SPREAD_KICK * (now.rightSpread - was.rightSpread + frog)).coerceIn(-MAX, MAX)
        out[3] = (-RAISE_KICK * (now.rightRaise - was.rightRaise)).coerceIn(-MAX, MAX)
    }
}
