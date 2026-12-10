package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.BlossomVocalPerformer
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

    private fun peak(samples: FloatArray): Float = samples.maxOf { abs(it) }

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
    fun vocalSynthProducesHumsMoans152ScreamAndSighWithoutHeavyBreathing() {
        assertEquals(
            setOf(VocalStyle.HUM_MMM, VocalStyle.MOAN, VocalStyle.SCREAM, VocalStyle.SIGH),
            VocalStyle.entries.toSet()
        )

        val humSpec = BlossomVocalSynth.buildArousedHumPhrase(hrFractionOver100 = 0.45f, seed = 55L)
        val preSpec = BlossomVocalSynth.buildPreEventPhrase(progress = 0.5f, seed = 101L)
        val legSlamScreamSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.0f, waveIndex = 0, seed = 202L)
        val peakMoanSpec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac = 0.62f, waveIndex = 3, seed = 303L)
        val sighSpec = BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex = 0, seed = 404L)

        assertEquals(VocalStyle.HUM_MMM, humSpec.style)
        assertEquals(VocalStyle.MOAN, preSpec.style)
        assertEquals(VocalStyle.SCREAM, legSlamScreamSpec.style)
        assertEquals(VocalStyle.SIGH, sighSpec.style)

        // Adult female register: speaking pitch ~165-255 Hz, rising above it only for cries.
        assertTrue("'mm' hum should sit in the adult speaking range (${humSpec.baseF0Hz})", humSpec.baseF0Hz in 180f..245f)
        assertTrue(
            "Pre-event moans should start in the adult range and rise (${preSpec.baseF0Hz} -> ${preSpec.peakF0Hz})",
            preSpec.baseF0Hz in 190f..265f && preSpec.peakF0Hz > preSpec.baseF0Hz + 30f
        )
        assertTrue(
            "Leg-slam cry should peak high but not shrill (${legSlamScreamSpec.peakF0Hz})",
            legSlamScreamSpec.peakF0Hz in 380f..480f
        )
        assertTrue("Sigh should fall low (${sighSpec.endF0Hz})", sighSpec.endF0Hz < sighSpec.baseF0Hz && sighSpec.baseF0Hz < 235f)

        val humSamples = BlossomVocalSynth.synthesizePhrase(humSpec)
        val preSamples = BlossomVocalSynth.synthesizePhrase(preSpec)
        val screamSamples = BlossomVocalSynth.synthesizePhrase(legSlamScreamSpec)
        val moanSamples = BlossomVocalSynth.synthesizePhrase(peakMoanSpec)
        val sighSamples = BlossomVocalSynth.synthesizePhrase(sighSpec)

        assertFiniteNormalizedAudible("hum_mmm", humSamples)
        assertFiniteNormalizedAudible("pre_moan", preSamples)
        assertFiniteNormalizedAudible("scream_152", screamSamples)
        assertFiniteNormalizedAudible("climax_moan", moanSamples)
        assertFiniteNormalizedAudible("post_sigh", sighSamples)

        val rmsScream = rms(screamSamples)
        val rmsSigh = rms(sighSamples)
        val rmsHum = rms(humSamples)
        assertTrue(
            "Climax scream RMS ($rmsScream) must clearly exceed soft sigh ($rmsSigh) and 'mmm' hum ($rmsHum)",
            rmsScream > rmsSigh && rmsScream > rmsHum
        )
        assertTrue(
            "Climax scream peak F0 (${legSlamScreamSpec.peakF0Hz}) should exceed pre-event base pitch (${preSpec.baseF0Hz})",
            legSlamScreamSpec.peakF0Hz > preSpec.baseF0Hz + 120f
        )
        for ((label, arr) in listOf("hum" to humSamples, "moan" to preSamples, "cry" to screamSamples, "sigh" to sighSamples)) {
            assertTrue("$label must not be driven into clipping (peak ${peak(arr)})", peak(arr) < 0.95f)
        }
    }

    @Test
    fun breathsAreAudibleButSitWellBelowTheVoice() {
        val moan = BlossomVocalSynth.synthesizePhrase(BlossomVocalSynth.buildPreEventPhrase(0.5f, 7L))
        val inhale = BlossomVocalSynth.synthesizeBreath(BlossomVocalSynth.BreathSpec(0.35f, 0.6f, inhale = true, seed = 8L))
        val exhale = BlossomVocalSynth.synthesizeBreath(BlossomVocalSynth.BreathSpec(0.5f, 0.5f, inhale = false, seed = 9L))
        val nasal = BlossomVocalSynth.synthesizeBreath(BlossomVocalSynth.BreathSpec(0.5f, 0.2f, inhale = true, nasal = 0.85f, seed = 10L))
        assertFiniteNormalizedAudible("inhale", inhale)
        assertFiniteNormalizedAudible("exhale", exhale)
        assertTrue("nasal breath must not be silent", peak(nasal) > 0.003f)
        val moanRms = rms(moan)
        assertTrue("inhale (${rms(inhale)}) should be well below the moan ($moanRms)", rms(inhale) < moanRms * 0.6f)
        assertTrue("exhale (${rms(exhale)}) should be well below the moan ($moanRms)", rms(exhale) < moanRms * 0.6f)
        assertTrue("nasal breath (${rms(nasal)}) should be quieter than a mouth inhale (${rms(inhale)})", rms(nasal) < rms(inhale))
    }

    @Test
    fun performerCyclesIncludeBreathingAndStayInRange() {
        val performer = BlossomVocalPerformer(seed = 42L)
        val cycles = listOf(
            "hum" to performer.humCycle(0.5f),
            "buildup" to performer.buildupCycle(0.6f),
            "climax_first" to performer.climaxCycle(0f, 0),
            "climax_late" to performer.climaxCycle(0.85f, 9),
            "sigh" to performer.sigh(0, 77L)
        )
        for ((label, arr) in cycles) {
            assertFiniteNormalizedAudible(label, arr)
            assertTrue("$label stays under the limiter ceiling (${peak(arr)})", peak(arr) < 1.0f)
        }
        // A hum cycle is hum + rest + nasal in-breath, so its tail must not be digital silence.
        val hum = cycles[0].second
        val tail = hum.copyOfRange(hum.size - BlossomVocalSynth.SAMPLE_RATE_HZ / 5, hum.size)
        assertTrue("hum cycle should end on an audible in-breath", peak(tail) > 0.002f)
    }
}
