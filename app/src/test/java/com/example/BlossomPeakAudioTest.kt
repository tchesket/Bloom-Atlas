package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.BlossomVocalSynth
import com.example.ui.components.BlossomVocalSynth.VocalStyle
import org.junit.Assert.assertEquals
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

    private fun assertFiniteNormalizedAudible(label: String, arr: FloatArray) {
        assertTrue("$label samples must be non-empty", arr.size >= BlossomVocalSynth.SAMPLE_RATE_HZ / 5)
        var peakAbs = 0f
        for (v in arr) {
            assertTrue("$label sample must be finite", v.isFinite())
            val a = abs(v)
            assertTrue("$label sample $v must stay normalized within [-1, 1]", a <= 1.0f)
            if (a > peakAbs) peakAbs = a
        }
        assertTrue("$label waveform must have audible amplitude ($peakAbs)", peakAbs > 0.02f)
    }

    @Test
    fun peakAudioDefaultsOnInSessionState() {
        val session = BlossomViewportSessionState()
        assertTrue("Peak voice audio should default ON", session.peakAudioEnabled)
    }

    @Test
    fun vocalSynthProducesHigherPitchedMoans152ScreamMmmHumsAndHeavyBreathing() {
        val humSpec = BlossomVocalSynth.buildArousedHumPhrase(hrFractionOver100 = 0.45f, seed = 55L)
        val inhaleSpec = BlossomVocalSynth.buildHeavyBreathPhrase(inhale = true, intensity = 0.72f, seed = 66L)
        val exhaleSpec = BlossomVocalSynth.buildHeavyBreathPhrase(inhale = false, intensity = 0.68f, seed = 77L)
        val preSpec = BlossomVocalSynth.buildPreEventPhrase(progress = 0.5f, seed = 101L)
        val legSlamScreamSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.0f, waveIndex = 0, seed = 202L)
        val peakMoanSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.62f, waveIndex = 3, seed = 303L)
        val sighSpec = BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex = 0, seed = 404L)

        assertEquals(VocalStyle.HUM_MMM, humSpec.style)
        assertEquals(VocalStyle.BREATH_INHALE, inhaleSpec.style)
        assertEquals(VocalStyle.BREATH_EXHALE, exhaleSpec.style)
        assertEquals(VocalStyle.MOAN, preSpec.style)
        assertEquals(VocalStyle.SCREAM, legSlamScreamSpec.style)
        assertEquals(VocalStyle.SIGH, sighSpec.style)

        // Feminine higher-pitched register checks
        assertTrue("Aroused 'mmm' hum should sit in feminine 245+ Hz register", humSpec.baseF0Hz >= 245f)
        assertTrue("Pre-event moans should be higher-pitched (>= 280 Hz base, >= 340 Hz peak)", preSpec.baseF0Hz >= 280f && preSpec.peakF0Hz >= 340f)
        assertTrue("152 BPM leg-slam scream must surge >= 550 Hz peak", legSlamScreamSpec.peakF0Hz >= 550f)

        val humSamples = BlossomVocalSynth.synthesizePhrase(humSpec)
        val inhaleSamples = BlossomVocalSynth.synthesizePhrase(inhaleSpec)
        val exhaleSamples = BlossomVocalSynth.synthesizePhrase(exhaleSpec)
        val preSamples = BlossomVocalSynth.synthesizePhrase(preSpec)
        val screamSamples = BlossomVocalSynth.synthesizePhrase(legSlamScreamSpec)
        val moanSamples = BlossomVocalSynth.synthesizePhrase(peakMoanSpec)
        val sighSamples = BlossomVocalSynth.synthesizePhrase(sighSpec)

        assertFiniteNormalizedAudible("hum_mmm", humSamples)
        assertFiniteNormalizedAudible("breath_inhale", inhaleSamples)
        assertFiniteNormalizedAudible("breath_exhale", exhaleSamples)
        assertFiniteNormalizedAudible("pre_moan", preSamples)
        assertFiniteNormalizedAudible("scream_152", screamSamples)
        assertFiniteNormalizedAudible("climax_moan", moanSamples)
        assertFiniteNormalizedAudible("post_sigh", sighSamples)

        val rmsScream = rms(screamSamples)
        val rmsMoan = rms(moanSamples)
        val rmsSigh = rms(sighSamples)
        val rmsHum = rms(humSamples)
        val rmsInhale = rms(inhaleSamples)
        val rmsExhale = rms(exhaleSamples)
        val peakInhale = inhaleSamples.maxOf { abs(it) }
        val peakExhale = exhaleSamples.maxOf { abs(it) }
        assertTrue(
            "Climax scream RMS ($rmsScream) must clearly exceed soft sigh ($rmsSigh) and 'mmm' hum ($rmsHum)",
            rmsScream > rmsSigh && rmsScream > rmsHum
        )
        assertTrue(
            "Heavy breaths must stay cleanly mixed below climax screams & moans (inRms=$rmsInhale, exRms=$rmsExhale, moanRms=$rmsMoan, screamRms=$rmsScream)",
            rmsInhale in 0.03f..0.11f &&
                rmsExhale in 0.025f..0.10f &&
                rmsInhale < rmsScream * 0.75f &&
                rmsExhale < rmsScream * 0.75f &&
                rmsExhale < rmsMoan
        )
        assertTrue(
            "Heavy breaths must stay linear without overdrive clipping (peakIn=$peakInhale, peakOut=$peakExhale, crestIn=${peakInhale / rmsInhale})",
            peakInhale <= 0.62f &&
                peakExhale <= 0.62f &&
                (peakInhale / rmsInhale) >= 2.8f &&
                (peakExhale / rmsExhale) >= 2.8f
        )
        assertTrue(
            "Climax scream peak F0 (${legSlamScreamSpec.peakF0Hz}) should exceed pre-event base pitch (${preSpec.baseF0Hz})",
            legSlamScreamSpec.peakF0Hz > preSpec.baseF0Hz + 120f
        )
    }
}
