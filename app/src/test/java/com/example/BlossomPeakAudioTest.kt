package com.example

import com.example.ui.components.BlossomClimaxSpeech
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.BlossomVocalSynth
import com.example.ui.components.BlossomVocalSynth.VocalStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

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

        // Feminine higher-pitched register checks
        assertTrue("Aroused 'mmm' hum should sit in feminine 245+ Hz register", humSpec.baseF0Hz >= 245f)
        assertTrue("Pre-event moans should be higher-pitched (>= 280 Hz base, >= 340 Hz peak)", preSpec.baseF0Hz >= 280f && preSpec.peakF0Hz >= 340f)
        assertTrue("152 BPM leg-slam scream must surge >= 550 Hz peak", legSlamScreamSpec.peakF0Hz >= 550f)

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
    }

    @Test
    fun climaxSpeechPhrasesScaleWithHeartRateAndOccurAtLowRandomFrequency() {
        val expectedPhrases = listOf(
            "fuck", "oh", "oh my god", "yes", "oh god", "holy fuck", "yes yes yes", "ooh", "Jesus"
        )
        assertEquals(expectedPhrases, BlossomClimaxSpeech.PHRASES)

        // Higher HR produces strictly stronger vocal intensity (volume, pitch, urgency) without spelling acronyms in all-caps
        val calm = BlossomClimaxSpeech.buildSpeechParams("oh my god", heartRateBpm = 105f)
        val building = BlossomClimaxSpeech.buildSpeechParams("oh my god", heartRateBpm = 136f)
        val peak = BlossomClimaxSpeech.buildSpeechParams("oh my god", heartRateBpm = 152f)
        assertTrue("Intensity must increase with HR", calm.intensity < building.intensity && building.intensity < peak.intensity)
        assertTrue("Volume must increase with HR", calm.volume < building.volume && building.volume < peak.volume)
        assertTrue("Pitch must rise with HR", calm.pitch < building.pitch && building.pitch < peak.pitch)
        assertTrue("Rate must accelerate with HR", calm.speechRate < building.speechRate && building.speechRate < peak.speechRate)
        assertFalse("TTS string must not be all-uppercase", peak.spokenText == peak.spokenText.uppercase())

        // Simulated climax episodes produce low random frequency with natural variation & full phrase coverage
        val rng = Random(2026L)
        var zeroEpisodes = 0
        var multiEpisodes = 0
        var totalSpoken = 0
        val seenPhrases = mutableSetOf<String>()
        val episodes = 150
        for (ep in 0 until episodes) {
            val budget = BlossomClimaxSpeech.rollEpisodeSpeechBudget(rng)
            var spoken = 0
            var lastSpoken: String? = null
            var lastMs = 0L
            var minGap = 2400L + rng.nextInt(2200)
            // Initial waveIdx == 0 (leg slam) must never be interrupted by spoken words
            assertFalse(
                BlossomClimaxSpeech.shouldSpeakInPeakWave(
                    waveIndex = 0,
                    elapsedFrac = 0.08f,
                    spokenCount = spoken,
                    episodeBudget = budget,
                    msSinceLastSpoken = 5000L,
                    minGapMs = minGap,
                    rng = rng
                )
            )
            for (wave in 1..8) {
                val simMs = 1800L + wave * 1500L
                val frac = (simMs / 16_000f).coerceIn(0f, 1f)
                if (BlossomClimaxSpeech.shouldSpeakInPeakWave(wave, frac, spoken, budget, simMs - lastMs, minGap, rng)) {
                    val nextPhrase = BlossomClimaxSpeech.pickNextPhrase(lastSpoken, 1.0f, rng)
                    seenPhrases.add(nextPhrase)
                    lastSpoken = nextPhrase
                    spoken++
                    lastMs = simMs
                    minGap = 3200L + rng.nextInt(3200)
                }
            }
            if (spoken == 0) zeroEpisodes++
            if (spoken >= 2) multiEpisodes++
            totalSpoken += spoken
        }
        val avgPerEpisode = totalSpoken.toFloat() / episodes.toFloat()
        assertTrue("Average climax words ($avgPerEpisode) should stay low (~0.4..1.8)", avgPerEpisode in 0.35f..1.85f)
        assertTrue("Some climaxes should skip words (zero=$zeroEpisodes) and some include >1 (multi=$multiEpisodes)", zeroEpisodes > 5 && multiEpisodes > 5)
        assertEquals("All 9 requested phrases should be reachable", expectedPhrases.toSet(), seenPhrases)
    }
}
