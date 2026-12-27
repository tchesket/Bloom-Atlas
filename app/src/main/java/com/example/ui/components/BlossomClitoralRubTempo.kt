package com.example.ui.components

import kotlin.math.sin

/**
 * Tempo of the RUB_CLITORIS self-touch: slow, deliberate circles at first that build smoothly into a
 * fast rhythm over [RAMP_SEC] of continuous contact, then hold. The stimulus level builds with it, so the
 * heart rate climbs gently at first and faster as the rhythm quickens.
 */
internal object BlossomClitoralRubTempo {
    const val RAMP_SEC = 26f
    /** ~0.38 circles per second. */
    const val START_RAD_PER_SEC = 2.4f
    /** ~1.6 circles per second. */
    const val PEAK_RAD_PER_SEC = 10.2f

    /** 0 at first contact, eases in and settles at 1 after [RAMP_SEC]. */
    fun ramp(elapsedSec: Float): Float {
        val t = (elapsedSec / RAMP_SEC).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Angular speed of the fingertip circle (rad/s) after [elapsedSec] of contact, at circle angle [angleRad]. */
    fun angularSpeed(elapsedSec: Float, angleRad: Float): Float {
        val base = START_RAD_PER_SEC + (PEAK_RAD_PER_SEC - START_RAD_PER_SEC) * ramp(elapsedSec)
        // Slightly quicker on the downstroke, as a real hand is; never enough to stall or reverse.
        return base * (1f + 0.07f * sin(angleRad * 0.5f))
    }

    /** Stimulus pushed to the heart-rate model while the fingers are in contact. */
    fun stimulusLevel(elapsedSec: Float): Float = 0.55f + 0.45f * ramp(elapsedSec)
}
// AI Studio sync refresh 2026-12-22
