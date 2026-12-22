package com.example.ui.components

import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Small involuntary leg movements while something is in her: a faint tremor in each thigh and now and then a
 * twitch (mostly a quick squeeze inward, sometimes a jerk outward), each leg on its own clock. How often and how
 * big follows [step]'s drive (0..1, how much she is being penetrated and how hard), and a push against her cervix
 * kicks a sharper twitch at once. With no drive they ease back to nothing. Offsets are in leg-spread units.
 */
internal class BlossomInvoluntaryLegs(seed: Long) {
    private val rng = Random(seed)
    private val twitchAmp = FloatArray(2)
    private val twitchAge = floatArrayOf(9f, 9f)
    private val phase = floatArrayOf(rng.nextFloat() * 6.28f, rng.nextFloat() * 6.28f)
    private var level = 0f
    private var t = 0f

    /** The latest offsets (left, right). */
    val offset = FloatArray(2)

    /** Moves on [dt] seconds with [drive] (0..1); [kick] (0..1, 0 for none) is a push against her cervix now. */
    fun step(dt: Float, drive: Float, kick: Float = 0f): FloatArray {
        t += dt
        val d = drive.coerceIn(0f, 1f)
        // Quick to rise, slower to settle.
        level += (d - level) * (1f - exp(-dt / (if (d > level) 0.25f else 1.2f)))
        for (leg in 0..1) {
            twitchAge[leg] += dt
            val rate = if (level > 0.02f) TWITCH_RATE_MIN + TWITCH_RATE_GAIN * level else 0f
            val fire = kick > 0f && (leg == 0 || rng.nextFloat() < 0.7f) || rng.nextFloat() < rate * dt
            if (fire && twitchAge[leg] > 0.35f) {
                val sign = if (rng.nextFloat() < SQUEEZE_SHARE) -1f else 1f
                val size = if (kick > 0f) KICK_AMP * (0.6f + 0.4f * kick) else TWITCH_AMP_MIN + TWITCH_AMP_GAIN * level
                twitchAmp[leg] = sign * size * (0.7f + 0.6f * rng.nextFloat())
                twitchAge[leg] = 0f
            }
            // A twitch: out in about a tenth of a second, back over a third.
            val a = twitchAge[leg]
            val shape = if (a < TWITCH_UP) a / TWITCH_UP else exp(-(a - TWITCH_UP) / TWITCH_BACK)
            val tremor = (TREMOR_MIN + TREMOR_GAIN * level) * level.coerceAtMost(1f) *
                (sin(t * 37f + phase[leg]) * 0.6f + sin(t * 23.3f + 1.7f * phase[leg]) * 0.4f)
            offset[leg] = twitchAmp[leg] * shape + tremor
        }
        return offset
    }

    companion object {
        const val TWITCH_RATE_MIN = 0.12f
        const val TWITCH_RATE_GAIN = 0.9f
        const val TWITCH_AMP_MIN = 0.012f
        const val TWITCH_AMP_GAIN = 0.045f
        const val KICK_AMP = 0.075f
        const val SQUEEZE_SHARE = 0.65f
        const val TWITCH_UP = 0.10f
        const val TWITCH_BACK = 0.12f
        const val TREMOR_MIN = 0.002f
        const val TREMOR_GAIN = 0.008f
    }
}
// AI Studio sync refresh 2026-12-22
