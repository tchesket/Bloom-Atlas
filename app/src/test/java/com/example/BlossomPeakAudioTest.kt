package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.BlossomVocalSynth
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BlossomPeakAudioTest {

    private fun rms(samples: FloatArray): Float {
        var sumSq = 0.0
        for (s in samples) {
            sumSq += s.toDouble() * s.toDouble()
        }
        return sqrt(sumSq / samples.size.coerceAtLeast(1)).toFloat()
    }

    @Test
    fun peakAudioDefaultsOnInSessionState() {
        val session = BlossomViewportSessionState()
        assertTrue("Peak voice audio should default ON", session.peakAudioEnabled)
    }

    @Test
    fun vocalSynthProducesFiniteNormalizedPhrasesAcrossAllClimaxPhases() {
        val preSpec = BlossomVocalSynth.buildPreEventPhrase(progress = 0.5f, seed = 101L)
        val peakScreamSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.12f, waveIndex = 0, seed = 202L)
        val peakMoanSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.60f, waveIndex = 3, seed = 303L)
        val sighSpec = BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex = 0, seed = 404L)

        val preSamples = BlossomVocalSynth.synthesizePhrase(preSpec)
        val screamSamples = BlossomVocalSynth.synthesizePhrase(peakScreamSpec)
        val moanSamples = BlossomVocalSynth.synthesizePhrase(peakMoanSpec)
        val sighSamples = BlossomVocalSynth.synthesizePhrase(sighSpec)

        for ((label, arr) in listOf(
            "pre" to preSamples,
            "scream" to screamSamples,
            "moan" to moanSamples,
            "sigh" to sighSamples
        )) {
            assertTrue("$label samples must be non-empty", arr.size >= BlossomVocalSynth.SAMPLE_RATE_HZ / 4)
            var peakAbs = 0f
            for (v in arr) {
                assertTrue("$label sample must be finite", v.isFinite())
                val a = abs(v)
                assertTrue("$label sample $v must stay normalized within [-1, 1]", a <= 1.0f)
                if (a > peakAbs) peakAbs = a
            }
            assertTrue("$label waveform must have audible amplitude ($peakAbs)", peakAbs > 0.02f)
        }

        // Peak pleasure screams must have higher vocal pitch & stronger RMS acoustic energy than soft exhale sighs
        val rmsScream = rms(screamSamples)
        val rmsSigh = rms(sighSamples)
        assertTrue(
            "Climax scream RMS ($rmsScream) should exceed soft post-peak sigh RMS ($rmsSigh)",
            rmsScream > rmsSigh
        )
        assertTrue(
            "Climax scream peak F0 (${peakScreamSpec.peakF0Hz}) should exceed pre-event base pitch (${preSpec.baseF0Hz})",
            peakScreamSpec.peakF0Hz > preSpec.baseF0Hz + 120f
        )
    }
}
