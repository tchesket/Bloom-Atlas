package com.example.ui.components

import kotlin.math.abs
import kotlin.math.min

/**
 * Press-and-hold drag of the seated butt plug, mirroring the press-and-hold mouth drag: once held, dragging
 * along the plug's axis draws it out (the bulb stretching the ring) or pushes it back in. The ring resists
 * more as it stretches over the bulb, and draws the plug back in when it is let go.
 */
internal object BlossomButtPlugDrag {
    /** Press-and-hold time before a touch on the jewel base takes hold of the plug. */
    const val HOLD_ACTIVATION_MS = 280L

    /** Withdraw after a drag of [axisDelta] (screen-normalized, + = out along the plug axis). */
    fun applyDrag(withdraw: Float, axisDelta: Float): Float {
        val w = withdraw.coerceIn(0f, 1f)
        val stretch = stretchFraction(w)
        // Pulling out fights the ring as it widens; pushing in is easier.
        val gain = if (axisDelta > 0f) 2.6f * (1f - 0.62f * stretch) else 2.6f
        return (w + axisDelta * gain).coerceIn(0f, 1f)
    }

    /** One release step: the ring draws the plug back in, faster while it is stretched wide. */
    fun settle(withdraw: Float, dtSec: Float): Float {
        val w = withdraw.coerceIn(0f, 1f)
        if (w <= 0f) return 0f
        return (w - dtSec * (0.9f + 2.2f * w)).coerceAtLeast(0f)
    }

    /** 0 when seated at the neck, 1 when the widest part of the bulb is in the ring. */
    fun stretchFraction(withdraw: Float): Float =
        (BlossomButtPlugBuilder.radiusAtSphincter(withdraw) - BlossomButtPlugBuilder.radiusAtSphincter(0f)) /
            (BlossomButtPlugBuilder.radiusAtSphincter(1f) - BlossomButtPlugBuilder.radiusAtSphincter(0f))

    /** Stimulus while holding: grows with the ring stretch and with how fast the plug moves (withdraw/s). */
    fun stimulusLevel(withdraw: Float, speedPerSec: Float): Float {
        val motion = min(1f, abs(speedPerSec) * 0.6f)
        return (0.30f + 0.48f * stretchFraction(withdraw) + 0.22f * motion).coerceIn(0f, 1f)
    }
}
