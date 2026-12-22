package com.example.ui.components

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Press-and-hold drag of the seated butt plug, mirroring the press-and-hold mouth drag: once held, dragging
 * along the plug's axis draws it out (the bulb stretching the ring) or pushes it back in. The ring resists
 * more as it stretches over the bulb, and draws the plug back in when it is let go.
 */
internal object BlossomButtPlugDrag {
    /** Press-and-hold time before a touch on the jewel base takes hold of the plug. */
    const val HOLD_ACTIVATION_MS = 280L

    /** Finger margin around the projected base, and the smallest touch radius when zoomed out (screen-normalized). */
    private const val HIT_MARGIN = 1.35f
    private const val MIN_HIT_RADIUS = 0.032f

    /** Below this projected travel length the axis points too nearly at the camera to follow exactly. */
    private const val MIN_TRAVEL = 0.08f

    /** Whether a touch at ([touchX], [touchY]) lands on the projected base ellipse (all screen-normalized). */
    fun hitsBase(touchX: Float, touchY: Float, baseX: Float, baseY: Float, radiusX: Float, radiusY: Float): Boolean {
        val ex = max(radiusX * HIT_MARGIN, MIN_HIT_RADIUS)
        val ey = max(radiusY * HIT_MARGIN, MIN_HIT_RADIUS)
        val dx = (touchX - baseX) / ex
        val dy = (touchY - baseY) / ey
        return dx * dx + dy * dy <= 1f
    }

    /**
     * Withdraw change for a finger drag ([dragX], [dragY]) given the screen displacement of the base over the full
     * travel ([travelX], [travelY]): the base follows the finger along its projected axis. When the axis points
     * nearly at the camera the direction eases to "down the screen" and the travel is floored, so it stays bounded.
     */
    fun dragToWithdrawDelta(dragX: Float, dragY: Float, travelX: Float, travelY: Float): Float {
        val len = hypot(travelX, travelY)
        val blend = (1f - len / MIN_TRAVEL).coerceIn(0f, 1f)
        val dirX = (if (len > 1e-6f) travelX / len else 0f) * (1f - blend)
        val dirY = (if (len > 1e-6f) travelY / len else 0f) * (1f - blend) + blend
        val dirLen = hypot(dirX, dirY).coerceAtLeast(1e-6f)
        return (dragX * dirX + dragY * dirY) / dirLen / max(len, MIN_TRAVEL)
    }

    /** Withdraw after a finger-follow change of [followDelta] (+ = out along the plug axis). */
    fun applyDrag(withdraw: Float, followDelta: Float): Float {
        val w = withdraw.coerceIn(0f, 1f)
        val stretch = stretchFraction(w)
        // Pulling out fights the ring as it widens; pushing in is easier.
        val gain = if (followDelta > 0f) 1f - 0.62f * stretch else 1f
        return (w + followDelta * gain).coerceIn(0f, 1f)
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
// AI Studio sync refresh 2026-12-22
