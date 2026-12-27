package com.example

import com.example.ui.components.BlossomCanalToyBuilder
import com.example.ui.components.PEAK_EPISODE_TRIGGER_BPM
import com.example.ui.components.VulvaGlTextureView
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Her own strokes with the dildo (or a running vibrator held in) take her heart rate up to the climax trigger, as the
 * canvas drives it: a stimulus every 42 ms (sensitivity = max(decayed, level), drive full) and the heart rate stepped
 * every 65 ms. Mirrors the canvas's stroke: about the deeper half of the insertion, quickening from 0.55 to 1.25 strokes
 * a second over 25 s.
 */
class BlossomToyClimaxTest {

    private fun secondsToClimax(level: (t: Float, insert: Float, speed: Float) -> Float): Float {
        var hr = VulvaGlTextureView.RESTING_HEART_RATE_BPM
        var sens = 0f
        var t = 0f
        var phase = 0f
        var lastIns = 0.74f
        var sinceHr = 0f
        val dt = 0.042f
        while (t < 240f) {
            val hz = 0.55f + 0.70f * min(1f, t / 25f)
            phase += 2f * PI.toFloat() * hz * dt
            val ins = 0.74f + 0.26f * sin(phase)
            val speed = (ins - lastIns) / dt
            lastIns = ins
            sens = max(sens * 0.86f, level(t, ins, speed))
            sinceHr += dt
            if (sinceHr >= 0.065f) {
                hr = VulvaGlTextureView.stepHeartRateBpm(hr, sinceHr, sens, 1f, 0f)
                sinceHr = 0f
            }
            if (hr >= PEAK_EPISODE_TRIGGER_BPM) return t
            t += dt
        }
        return Float.POSITIVE_INFINITY
    }

    @Test
    fun herOwnStrokesWithTheDildoTakeHerToClimax() {
        val t = secondsToClimax { _, ins, speed -> BlossomCanalToyBuilder.stimulusLevel(BlossomCanalToyBuilder.DILDO, ins, speed, false) }
        assertTrue("climax within two minutes of her own strokes, got $t s", t < 120f)
    }

    @Test
    fun aRunningVibratorTakesHerToClimaxToo() {
        val t = secondsToClimax { _, ins, speed -> BlossomCanalToyBuilder.stimulusLevel(BlossomCanalToyBuilder.VIBRATOR, ins, speed, true) }
        assertTrue("climax within two minutes, got $t s", t < 120f)
    }
}
// AI Studio sync refresh 2026-12-22
