package com.example.ui.components

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Pure-Kotlin cascade vocal-tract & breathing synthesizer for Blossom.
 *
 * Acoustic architecture:
 *  - Soft asymmetric Rosenberg/KLGLOTT88 glottal volume-velocity flow derivative with spectral-tilt
 *    low-pass filtering, brownian micro-pitch drift, phase-locked open-glottis aspiration noise (`[h]`),
 *    and ZERO buzzy static sine harmonics or mechanical vibrato.
 *  - Series-cascade all-pole formant resonators (`F1 -> F2 -> F3 -> F4`, plus nasal murmur & oral-occlusion
 *    antiformant branch for closed-lip `"mmm"` hums) tuned to natural female vocal tract acoustics.
 *  - Dedicated pure turbulence-filtered **heavy breathing** (`BREATH_INHALE` / `BREATH_EXHALE`) for
 *    intimate rushing inhales, gasped intakes between screams, and warm breathless exhales.
 */
internal object BlossomVocalSynth {

    const val SAMPLE_RATE_HZ = 24_000

    enum class VocalStyle {
        HUM_MMM,
        MOAN,
        SCREAM,
        BREATH_INHALE,
        BREATH_EXHALE,
        SIGH
    }

    data class VocalPhraseSpec(
        val durationSec: Float,
        val baseF0Hz: Float,
        val peakF0Hz: Float,
        val endF0Hz: Float,
        val intensity: Float,
        val breathiness: Float,
        val vowelOpenness: Float,
        val vibratoHz: Float = 5.2f,
        val vibratoDepthHz: Float = 6f,
        val seed: Long = 1L,
        val style: VocalStyle = VocalStyle.MOAN
    )

    /** Unconditionally stable all-pole 2nd-order vocal tract formant resonator (exact DC unity gain). */
    private class CascadeFormant {
        private var b0 = 1.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun tune(centerHz: Float, bandwidthHz: Float, sampleRate: Int = SAMPLE_RATE_HZ) {
            val fc = centerHz.toDouble().coerceIn(80.0, sampleRate * 0.44)
            val bw = bandwidthHz.toDouble().coerceIn(45.0, 1400.0)
            val r = exp(-PI * bw / sampleRate.toDouble()).coerceIn(0.1, 0.992)
            val w0 = 2.0 * PI * fc / sampleRate.toDouble()
            a1 = -2.0 * r * cos(w0)
            a2 = r * r
            b0 = (1.0 + a1 + a2).coerceAtLeast(1e-5)
        }

        fun process(x: Double): Double {
            val y = b0 * x - a1 * y1 - a2 * y2
            y2 = y1
            y1 = y
            return y
        }
    }

    /** Constant 0 dB peak 2-pole bandpass filter with exact zeros at DC & Nyquist for clean breath airflow. */
    private class BreathBandPass {
        private var b0 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun tune(centerHz: Float, bandwidthHz: Float, sampleRate: Int = SAMPLE_RATE_HZ) {
            val fc = centerHz.toDouble().coerceIn(120.0, sampleRate * 0.42)
            val bw = bandwidthHz.toDouble().coerceIn(80.0, 1800.0)
            val r = exp(-PI * bw / sampleRate.toDouble()).coerceIn(0.1, 0.985)
            val w0 = 2.0 * PI * fc / sampleRate.toDouble()
            a1 = -2.0 * r * cos(w0)
            a2 = r * r
            b0 = (1.0 - a2) * 0.5
        }

        fun process(x: Double): Double {
            val y = b0 * (x - x2) - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    /** Subtle 2nd-order FIR antiformant zero for nasal coupling (`"mmm"` closed-lip murmur). */
    private class NasalAntiZero {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0

        fun tune(zeroHz: Float, bandwidthHz: Float, sampleRate: Int = SAMPLE_RATE_HZ) {
            val fz = zeroHz.toDouble().coerceIn(200.0, sampleRate * 0.44)
            val bw = bandwidthHz.toDouble().coerceIn(80.0, 1200.0)
            val r = exp(-PI * bw / sampleRate.toDouble()).coerceIn(0.2, 0.96)
            val w0 = 2.0 * PI * fz / sampleRate.toDouble()
            val c1 = -2.0 * r * cos(w0)
            val c2 = r * r
            val norm = (1.0 + c1 + c2).coerceAtLeast(0.05)
            b0 = 1.0 / norm
            b1 = c1 / norm
            b2 = c2 / norm
        }

        fun process(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2
            x2 = x1
            x1 = x
            return y
        }
    }

    /** Evaluates one soft asymmetric Rosenberg glottal pulse flow sample at normalized phase [ph] in `[0, 1)`. */
    private fun rosenbergFlow(ph: Double, openQuotient: Double): Double {
        if (ph >= openQuotient) return 0.0
        val tp = openQuotient * 0.64
        return if (ph < tp) {
            val x = ph / tp
            0.5 * (1.0 - cos(PI * x))
        } else {
            val x = (ph - tp) / (openQuotient - tp).coerceAtLeast(0.04)
            val c = 0.5 * (1.0 + cos(PI * x))
            c * sqrt(c.coerceAtLeast(0.0))
        }
    }

    /** Synthesizes one organic continuous vocal or breathing phrase into normalized `[-1f, 1f]` PCM floats. */
    fun synthesizePhrase(spec: VocalPhraseSpec): FloatArray {
        val totalSamples = (spec.durationSec.coerceIn(0.20f, 3.8f) * SAMPLE_RATE_HZ).toInt()
        val out = FloatArray(totalSamples)
        val rng = Random(spec.seed)
        val intensity = spec.intensity.coerceIn(0f, 1f)
        val breathiness = spec.breathiness.coerceIn(0f, 1f)
        val openness = spec.vowelOpenness.coerceIn(0.05f, 1f)

        if (spec.style == VocalStyle.BREATH_INHALE || spec.style == VocalStyle.BREATH_EXHALE) {
            return synthesizeBreathOnly(spec, totalSamples, out, rng, intensity)
        }

        val f1 = CascadeFormant()
        val f2 = CascadeFormant()
        val f3 = CascadeFormant()
        val f4 = CascadeFormant()
        val fAir = BreathBandPass()
        val nasalZero = NasalAntiZero()
        val isHum = spec.style == VocalStyle.HUM_MMM
        val isScream = spec.style == VocalStyle.SCREAM
        val isSigh = spec.style == VocalStyle.SIGH

        nasalZero.tune(zeroHz = 960f, bandwidthHz = 280f)
        fAir.tune(centerHz = if (isScream) 2050f else 1550f, bandwidthHz = if (isScream) 1050f else 920f)

        var phase = rng.nextDouble() * 0.35
        var prevFlow = 0.0
        var tiltLp = 0.0
        var dcBlockX1 = 0.0
        var dcBlockY1 = 0.0
        var pinkA = 0.0
        var pinkB = 0.0
        var driftWalk = 0.0
        var ampDrift = 1.0
        var jitterMul = 1.0
        var shimmerMul = 1.0
        var subFreqMul = 1.0

        // Short intimate studio room taps (subtle soft-room reflection without metallic comb)
        val tap1Len = (0.017f * SAMPLE_RATE_HZ).toInt()
        val tap2Len = (0.029f * SAMPLE_RATE_HZ).toInt()
        val roomBuf = DoubleArray(tap2Len + 4)
        var roomHead = 0
        var roomLp = 0.0

        // Pre-phonation soft breathy `[h]` onset (`35..105ms`) makes moans & cries enter organically
        val onsetBreathSec = when (spec.style) {
            VocalStyle.SCREAM -> 0.028f + rng.nextFloat() * 0.016f
            VocalStyle.HUM_MMM -> 0.040f + rng.nextFloat() * 0.025f
            VocalStyle.SIGH -> 0.085f
            else -> 0.055f + rng.nextFloat() * 0.035f
        }
        val voiceAttackSec = when (spec.style) {
            VocalStyle.SCREAM -> 0.052f
            VocalStyle.HUM_MMM -> 0.095f
            else -> 0.085f + (1f - intensity) * 0.045f
        }
        val releaseSec = when (spec.style) {
            VocalStyle.SCREAM -> 0.24f + rng.nextFloat() * 0.12f
            VocalStyle.HUM_MMM -> 0.22f
            VocalStyle.SIGH -> 0.42f
            else -> 0.26f + (1f - intensity) * 0.14f
        }
        val crestPos = when (spec.style) {
            VocalStyle.SCREAM -> 0.22f + rng.nextFloat() * 0.12f
            VocalStyle.HUM_MMM -> 0.46f + rng.nextFloat() * 0.10f
            VocalStyle.SIGH -> 0.16f
            else -> 0.34f + rng.nextFloat() * 0.14f
        }
        val driftPhase = rng.nextDouble() * 2.0 * PI

        for (i in 0 until totalSamples) {
            val tSec = i.toFloat() / SAMPLE_RATE_HZ
            val u = i.toFloat() / max(1, totalSamples - 1)

            // Morph vocal tract formants smoothly every 48 samples (~2ms) with zero heap allocation
            if ((i % 48) == 0) {
                val breathSwell = sin(u * PI.toFloat())
                val f1Hz: Float
                val bw1: Float
                val f2Hz: Float
                val bw2: Float
                val f3Hz: Float
                val bw3: Float
                val f4Hz: Float
                val bw4: Float
                when {
                    isHum -> {
                        f1Hz = 265f + 42f * breathSwell; bw1 = 105f
                        f2Hz = 1060f + 120f * breathSwell; bw2 = 230f
                        f3Hz = 2520f + 90f * breathSwell; bw3 = 320f
                        f4Hz = 3620f; bw4 = 440f
                    }
                    isScream -> {
                        val open = (0.78f + 0.22f * breathSwell).coerceIn(0.6f, 1f)
                        f1Hz = 780f + 175f * open; bw1 = 128f + 32f * intensity
                        f2Hz = 1380f + 260f * open; bw2 = 175f + 40f * intensity
                        f3Hz = 2920f + 190f * open; bw3 = 240f
                        f4Hz = 3820f + 90f * open; bw4 = 350f
                    }
                    isSigh -> {
                        f1Hz = 480f + 140f * (1f - u); bw1 = 145f
                        f2Hz = 1180f + 160f * (1f - u); bw2 = 210f
                        f3Hz = 2720f; bw3 = 280f
                        f4Hz = 3680f; bw4 = 400f
                    }
                    else -> {
                        // Feminine moan morphing softly: warm [uh/oh] -> parted open [ah] -> soft [uh]
                        val aMix = smoothStep(0.08f, 0.38f, u) * (1f - 0.35f * smoothStep(0.65f, 1f, u)) * openness
                        f1Hz = 470f + 340f * aMix + 45f * intensity; bw1 = 112f + 26f * intensity
                        f2Hz = 1040f + 380f * aMix; bw2 = 155f + 35f * intensity
                        f3Hz = 2780f + 170f * aMix; bw3 = 235f
                        f4Hz = 3740f + 80f * aMix; bw4 = 360f
                    }
                }
                f1.tune(f1Hz, bw1)
                f2.tune(f2Hz, bw2)
                f3.tune(f3Hz, bw3)
                f4.tune(f4Hz, bw4)
            }

            // Smooth pitch arch + organic aperiodic inflection (avoid rigid sinusoidal synth vibrato)
            val pitchContour = if (u < crestPos) {
                val p = smoothStep(0f, crestPos, u)
                spec.baseF0Hz + (spec.peakF0Hz - spec.baseF0Hz) * p
            } else {
                val p = smoothStep(crestPos, 1f, u)
                spec.peakF0Hz + (spec.endF0Hz - spec.peakF0Hz) * p
            }
            // Organic slow random pitch inflection + faint emotional laryngeal tremor ONLY near emotional peaks
            driftWalk = driftWalk * 0.9992 + (rng.nextDouble() - 0.5) * 0.055
            val emoQuiver = if (isScream || intensity > 0.72f) {
                val qEnv = smoothStep(0.18f, 0.55f, u) * (1f - smoothStep(0.75f, 1f, u) * 0.6f)
                sin(2.0 * PI * spec.vibratoHz * tSec + driftPhase + driftWalk * 2.2) *
                    (spec.vibratoDepthHz * 0.55) * qEnv
            } else {
                sin(2.0 * PI * 2.1 * tSec + driftPhase) * 2.5
            }
            val instF0 = (pitchContour + emoQuiver + driftWalk * 12.0).coerceIn(195.0, 740.0) * jitterMul * subFreqMul

            val oq = when {
                isHum -> 0.80
                isSigh -> 0.82
                isScream -> (0.58 + 0.08 * (1.0 - intensity)).coerceIn(0.55, 0.68)
                else -> (0.69 + 0.11 * breathiness).coerceIn(0.64, 0.82)
            }

            phase += instF0 / SAMPLE_RATE_HZ
            if (phase >= 1.0) {
                phase -= phase.toInt().toDouble()
                val jit = if (isScream) 0.028 else 0.016
                jitterMul = 1.0 + (rng.nextDouble() - 0.5) * jit
                shimmerMul = 1.0 + (rng.nextDouble() - 0.5) * (if (isScream) 0.09 else 0.045)
                ampDrift = (ampDrift * 0.82 + 0.18 * (1.0 + (rng.nextDouble() - 0.5) * 0.16)).coerceIn(0.84, 1.16)
                // Rare tiny period-doubling / emotional vocal catch on intense climax screams
                subFreqMul = if (isScream && u in 0.45f..0.80f && rng.nextFloat() < 0.08f) 0.975 else 1.0
            }

            // Glottal flow derivative -> spectral tilt smoothing (warm human voice, NO sharp saw/comb!)
            val flow = rosenbergFlow(phase, oq)
            val rawGlottal = (flow - prevFlow) * (SAMPLE_RATE_HZ / instF0.coerceAtLeast(180.0)) * 0.12
            prevFlow = flow
            val tiltCutoffHz = when {
                isHum -> 620.0
                isScream -> 2400.0 + 900.0 * intensity
                isSigh -> 1150.0
                else -> 1350.0 + 850.0 * intensity
            }
            val tiltAlpha = (2.0 * PI * tiltCutoffHz / SAMPLE_RATE_HZ).coerceIn(0.05, 0.72)
            tiltLp += tiltAlpha * (rawGlottal - tiltLp)

            // Pink + velvet breath aspiration coupled to open glottis + trailing breathy exhale tail
            val w1 = (rng.nextDouble() + rng.nextDouble() - 1.0) * 0.707
            pinkA = pinkA * 0.72 + w1 * 0.28
            pinkB = pinkB * 0.88 + pinkA * 0.12
            val airNoise = fAir.process(pinkA * 0.65 + pinkB * 0.35)

            val phonStart = (onsetBreathSec - 0.012f).coerceAtLeast(0f)
            val voiceAtt = smoothStep(phonStart, phonStart + voiceAttackSec, tSec)
            val voiceRel = 1f - smoothStep((spec.durationSec - releaseSec).coerceAtLeast(phonStart + voiceAttackSec), spec.durationSec, tSec)
            val gaspCatchMod = if (isScream && u > 0.62f) {
                1.0 - 0.18 * (0.5 + 0.5 * sin(2.0 * PI * 7.2 * tSec + 0.4))
            } else 1.0

            val glottalAirGate = 0.24 + 0.76 * (flow / 1.0).coerceIn(0.0, 1.0)
            val preAndPostBreath = smoothStep(0f, 0.025f, tSec) * (1f - smoothStep(spec.durationSec - 0.14f, spec.durationSec, tSec))
            val airLevel = when {
                isHum -> 0.08f * preAndPostBreath + 0.16f * smoothStep(0.65f, 0.95f, u) * preAndPostBreath
                isScream -> (0.22f + 0.24f * (1f - voiceRel)) * preAndPostBreath
                isSigh -> 0.44f * preAndPostBreath
                else -> (0.20f + 0.30f * breathiness + 0.22f * (1f - voiceRel)) * preAndPostBreath
            }

            val voiceExc = tiltLp * voiceAtt * voiceRel * shimmerMul * ampDrift * gaspCatchMod
            val exc = voiceExc + airNoise * glottalAirGate * airLevel * 0.34

            var y = f1.process(exc)
            if (isHum) {
                // Soft closed-lip nasal murmur: attenuate oral upper brightness & roll through nasal antiformant
                y = nasalZero.process(y) * 0.92
                y = f2.process(y * 0.45) + y * 0.55
                y = f3.process(y) * 0.25 + y * 0.75
            } else {
                y = f2.process(y)
                y = f3.process(y)
                y = f4.process(y)
            }

            // Gentle DC blocker removes any slow flow offset
            val dcOut = y - dcBlockX1 + 0.995 * dcBlockY1
            dcBlockX1 = y
            dcBlockY1 = dcOut

            // Mix clean breathy vocal-tract air shimmer softly alongside phonation
            val routedVoice = dcOut + airNoise * airLevel * (if (isHum) 0.10 else 0.18)

            val tap1 = roomBuf[(roomHead - tap1Len + roomBuf.size) % roomBuf.size]
            val tap2 = roomBuf[(roomHead - tap2Len + roomBuf.size) % roomBuf.size]
            roomLp = roomLp * 0.55 + (tap1 * 0.13 + tap2 * 0.08) * 0.45
            roomBuf[roomHead] = routedVoice
            roomHead = (roomHead + 1) % roomBuf.size

            val levelScale = when {
                isHum -> 0.56f + 0.22f * intensity
                isScream -> 1.15f + 0.32f * intensity
                isSigh -> 0.46f + 0.14f * intensity
                else -> 0.78f + 0.32f * intensity
            }
            out[i] = tanh((routedVoice + roomLp) * levelScale).toFloat().coerceIn(-0.98f, 0.98f)
        }
        return normalizePeakSoftly(out, targetPeak = when {
            isScream -> 0.88f
            isHum -> 0.46f
            isSigh -> 0.34f
            else -> 0.68f + 0.14f * intensity
        })
    }

    private fun synthesizeBreathOnly(
        spec: VocalPhraseSpec,
        totalSamples: Int,
        out: FloatArray,
        rng: Random,
        intensity: Float
    ): FloatArray {
        val isInhale = spec.style == VocalStyle.BREATH_INHALE
        val throatF1 = BreathBandPass().apply {
            tune(if (isInhale) 540f else 410f, if (isInhale) 360f else 310f)
        }
        val mouthF2 = BreathBandPass().apply {
            tune(if (isInhale) 1280f else 960f, if (isInhale) 520f else 460f)
        }
        val softAir = BreathBandPass().apply {
            tune(if (isInhale) 2100f else 1720f, 760f)
        }
        var pinkA = 0.0
        var lpBreath = 0.0
        val lpAlpha = if (isInhale) 0.42 else 0.34

        val peakU = if (isInhale) 0.54f else 0.22f
        for (i in 0 until totalSamples) {
            val u = i.toFloat() / max(1, totalSamples - 1)
            val env = if (isInhale) {
                // Smooth rising intake with gentle palate taper (no sudden onset/release clicks)
                smoothStep(0f, peakU, u) * (1f - smoothStep(0.70f, 1f, u))
            } else {
                // Warm effortless open-mouth exhale tapering smoothly into silence
                smoothStep(0f, 0.22f, u) * (1f - smoothStep(0.28f, 1f, u))
            }
            // Subtle smooth diaphragm airflow undulation
            val flowMod = 1.0 - (0.04 + 0.06 * intensity) * (0.5 + 0.5 * sin(2.0 * PI * 4.8 * (i.toFloat() / SAMPLE_RATE_HZ)))
            // Sum 4 uniform draws for clean Gaussian-like air turbulence (no harsh rectangular white spikes)
            val gauss = (rng.nextDouble() + rng.nextDouble() + rng.nextDouble() + rng.nextDouble() - 2.0) * 0.707
            pinkA = pinkA * 0.68 + gauss * 0.32
            // Parallel 0 dB-peak resonators + low-pass warmth -> zero sub-bass thump, zero series ringing
            val colored = throatF1.process(pinkA) * 0.58 + mouthF2.process(pinkA) * 0.45 + softAir.process(gauss) * 0.14
            lpBreath += lpAlpha * (colored - lpBreath)
            // Strictly linear airflow scaling (NEVER run stochastic breath noise through tanh saturation)
            out[i] = (lpBreath * env * flowMod).toFloat()
        }
        val targetRms = if (isInhale) (0.044f + 0.048f * intensity) else (0.038f + 0.042f * intensity)
        return normalizeRmsWithHeadroom(out, targetRms = targetRms, maxPeakCeiling = 0.62f)
    }

    private fun normalizeRmsWithHeadroom(
        samples: FloatArray,
        targetRms: Float,
        maxPeakCeiling: Float
    ): FloatArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        var maxAbs = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxAbs) maxAbs = a
            sumSq += s.toDouble() * s.toDouble()
        }
        val rms = sqrt(sumSq / samples.size).toFloat()
        if (rms < 1e-6f || maxAbs < 1e-6f) return samples
        val rmsScale = targetRms / rms
        val peakCapScale = maxPeakCeiling / maxAbs
        val scale = min(rmsScale, peakCapScale)
        for (i in samples.indices) {
            samples[i] = (samples[i] * scale).coerceIn(-maxPeakCeiling, maxPeakCeiling)
        }
        return samples
    }

    private fun normalizePeakSoftly(samples: FloatArray, targetPeak: Float): FloatArray {
        var maxAbs = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs < 1e-5f) return samples
        val scale = (targetPeak / maxAbs).coerceAtMost(3.2f)
        for (i in samples.indices) {
            samples[i] = (samples[i] * scale).coerceIn(-0.98f, 0.98f)
        }
        return samples
    }

    /** Soft closed-lip `"mmm"` aroused hums when HR > 100 BPM (`255–345 Hz` feminine melodic hum). */
    fun buildArousedHumPhrase(hrFractionOver100: Float, seed: Long): VocalPhraseSpec {
        val u = hrFractionOver100.coerceIn(0f, 1f)
        val rng = Random(seed)
        val risingQuery = rng.nextFloat() < 0.48f
        val base = 252f + 26f * u + rng.nextFloat() * 22f
        val peak = base + 34f + rng.nextFloat() * 34f
        val end = if (risingQuery) base + 24f + rng.nextFloat() * 18f else base - 16f + rng.nextFloat() * 14f
        return VocalPhraseSpec(
            durationSec = 0.62f + rng.nextFloat() * 0.38f,
            baseF0Hz = base,
            peakF0Hz = peak,
            endF0Hz = end.coerceAtLeast(225f),
            intensity = (0.28f + 0.30f * u).coerceIn(0.24f, 0.62f),
            breathiness = 0.44f,
            vowelOpenness = 0.18f,
            vibratoHz = 4.2f,
            vibratoDepthHz = 3.5f,
            seed = seed,
            style = VocalStyle.HUM_MMM
        )
    }

    /** Heavy breathing phrases (audible rapid inhales & breathless warm exhales). */
    fun buildHeavyBreathPhrase(inhale: Boolean, intensity: Float, seed: Long): VocalPhraseSpec {
        val rng = Random(seed)
        return VocalPhraseSpec(
            durationSec = if (inhale) 0.34f + rng.nextFloat() * 0.22f else 0.48f + rng.nextFloat() * 0.32f,
            baseF0Hz = 280f,
            peakF0Hz = 280f,
            endF0Hz = 260f,
            intensity = intensity.coerceIn(0.25f, 1f),
            breathiness = 1f,
            vowelOpenness = if (inhale) 0.55f else 0.72f,
            seed = seed,
            style = if (inhale) VocalStyle.BREATH_INHALE else VocalStyle.BREATH_EXHALE
        )
    }

    /** Higher-pitched feminine buildup moans during the 136 -> 152 BPM pre-event sequence. */
    fun buildPreEventPhrase(progress: Float, seed: Long): VocalPhraseSpec {
        val u = progress.coerceIn(0f, 1f)
        val rng = Random(seed)
        val base = 292f + 62f * u + (rng.nextFloat() - 0.5f) * 20f
        val peak = 348f + 102f * u + rng.nextFloat() * 28f
        return VocalPhraseSpec(
            durationSec = 0.72f + rng.nextFloat() * 0.42f,
            baseF0Hz = base,
            peakF0Hz = peak,
            endF0Hz = 258f + 38f * u + rng.nextFloat() * 18f,
            intensity = (0.42f + 0.38f * u).coerceIn(0.36f, 0.84f),
            breathiness = (0.72f - 0.18f * u).coerceIn(0.42f, 0.80f),
            vowelOpenness = (0.42f + 0.38f * u).coerceIn(0.32f, 0.86f),
            vibratoHz = 4.9f + u * 0.6f,
            vibratoDepthHz = 4f + 5f * u,
            seed = seed,
            style = VocalStyle.MOAN
        )
    }

    /** Pleasurable screams at HR 152 leg-slam (`waveIndex == 0`) & surging higher-pitched climax waves. */
    fun buildPeakClimaxPhrase(elapsedFrac: Float, waveIndex: Int, seed: Long): VocalPhraseSpec {
        val f = elapsedFrac.coerceIn(0f, 1f)
        val rng = Random(seed)
        return when {
            // Immediate pleasurable scream when HR hits 152 & legs slam shut, plus first intense climax waves
            f < 0.42f -> {
                val isFirstLegSlam = waveIndex == 0
                val base = if (isFirstLegSlam) 435f + rng.nextFloat() * 45f else 390f + rng.nextFloat() * 55f
                val peak = if (isFirstLegSlam) 565f + rng.nextFloat() * 80f else 510f + rng.nextFloat() * 85f
                VocalPhraseSpec(
                    durationSec = if (isFirstLegSlam) 1.55f else (1.05f + rng.nextFloat() * 0.60f),
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 345f + rng.nextFloat() * 55f,
                    intensity = (if (isFirstLegSlam) 0.96f else 0.84f + rng.nextFloat() * 0.15f).coerceIn(0f, 1f),
                    breathiness = 0.46f + rng.nextFloat() * 0.18f,
                    vowelOpenness = 0.88f + rng.nextFloat() * 0.12f,
                    vibratoHz = 5.4f + rng.nextFloat() * 0.9f,
                    vibratoDepthHz = 10f + rng.nextFloat() * 6f,
                    seed = seed,
                    style = VocalStyle.SCREAM
                )
            }
            // Middle surging climax waves: high pleasure cries mixed with breathless higher-pitched moans
            f < 0.76f -> {
                val isScream = waveIndex % 2 == 0 || rng.nextFloat() < 0.45f
                val base = if (isScream) 375f + rng.nextFloat() * 55f else 318f + rng.nextFloat() * 42f
                val peak = if (isScream) 495f + rng.nextFloat() * 75f else 395f + rng.nextFloat() * 52f
                VocalPhraseSpec(
                    durationSec = 0.88f + rng.nextFloat() * 0.62f,
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 278f + rng.nextFloat() * 40f,
                    intensity = ((if (isScream) 0.82f else 0.66f) + rng.nextFloat() * 0.14f).coerceIn(0f, 1f),
                    breathiness = 0.56f + rng.nextFloat() * 0.20f,
                    vowelOpenness = if (isScream) 0.82f + rng.nextFloat() * 0.16f else 0.60f + rng.nextFloat() * 0.22f,
                    vibratoHz = 5.0f + rng.nextFloat() * 0.8f,
                    vibratoDepthHz = 7f + rng.nextFloat() * 5f,
                    seed = seed,
                    style = if (isScream) VocalStyle.SCREAM else VocalStyle.MOAN
                )
            }
            // Late aftershock higher-pitched quivering moans
            else -> {
                VocalPhraseSpec(
                    durationSec = 0.72f + rng.nextFloat() * 0.52f,
                    baseF0Hz = 286f + rng.nextFloat() * 34f,
                    peakF0Hz = 342f + rng.nextFloat() * 46f,
                    endF0Hz = 242f + rng.nextFloat() * 24f,
                    intensity = (0.44f + (1f - f) * 0.72f).coerceIn(0.36f, 0.72f),
                    breathiness = 0.74f + rng.nextFloat() * 0.16f,
                    vowelOpenness = 0.48f + rng.nextFloat() * 0.24f,
                    vibratoHz = 4.6f,
                    vibratoDepthHz = 4.5f,
                    seed = seed,
                    style = VocalStyle.MOAN
                )
            }
        }
    }

    fun buildPostPeakSighPhrase(sighIndex: Int, seed: Long): VocalPhraseSpec {
        val fade = (1f - sighIndex * 0.16f).coerceIn(0.42f, 1f)
        return VocalPhraseSpec(
            durationSec = 1.05f + (sighIndex.coerceAtMost(3) * 0.15f),
            baseF0Hz = 276f - sighIndex * 9f,
            peakF0Hz = 294f - sighIndex * 10f,
            endF0Hz = 224f - sighIndex * 6f,
            intensity = (0.34f * fade).coerceIn(0.20f, 0.42f),
            breathiness = 0.86f,
            vowelOpenness = (0.42f * fade).coerceIn(0.24f, 0.50f),
            vibratoHz = 4.1f,
            vibratoDepthHz = 3f,
            seed = seed,
            style = VocalStyle.SIGH
        )
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Race-free, persistent-stream Android [AudioTrack] engine driving Blossom's vocalizations:
 *  - Aroused `"mmm"` hums + heavy breathing when HR > 100 BPM
 *  - Higher-pitched buildup moans & urgent breathy gasps during 136 -> 152 BPM pre-event
 *  - Immediate pleasurable screams + heavy breathing synchronized with the 152 BPM leg-slam climax
 *  - Heavy recovery breaths & exhausted sighs during post-climax cooldown
 */
internal class BlossomPeakAudioEngine {

    enum class AudioMode {
        NONE,
        AROUSED_HUM_100,
        PRE_EVENT_136,
        PEAK_CLIMAX_152,
        POST_SIGH
    }

    private val sessionGen = AtomicInteger(0)
    private val activeMode = AtomicReference(AudioMode.NONE)
    private val currentTrackRef = AtomicReference<AudioTrack?>(null)
    @Volatile
    private var workerThread: Thread? = null

    val currentMode: AudioMode
        get() = activeMode.get()

    fun playArousedHumsOver100(
        enabled: Boolean,
        getHeartRateBpm: () -> Float,
        shouldKeepPlaying: () -> Boolean
    ) {
        if (!enabled) {
            stopIfMode(AudioMode.AROUSED_HUM_100)
            return
        }
        startSession("blossom_hum_100_audio", AudioMode.AROUSED_HUM_100, System.nanoTime()) { myGen, track, rng ->
            var phraseIdx = 0
            while (isSessionCurrent(myGen) && shouldKeepPlaying()) {
                val bpm = getHeartRateBpm()
                val frac = ((bpm - 100f) / 36f).coerceIn(0f, 1f)
                // Alternate warm closed-lip "mmm" hums with intimate heavy breathing
                if (phraseIdx % 3 == 1) {
                    val inh = BlossomVocalSynth.synthesizePhrase(
                        BlossomVocalSynth.buildHeavyBreathPhrase(inhale = true, intensity = 0.35f + 0.35f * frac, seed = rng.nextLong())
                    )
                    writeSamplesBlocking(myGen, track, inh, gain = 0.42f)
                    if (!isSessionCurrent(myGen) || !shouldKeepPlaying()) break
                    val exh = BlossomVocalSynth.synthesizePhrase(
                        BlossomVocalSynth.buildHeavyBreathPhrase(inhale = false, intensity = 0.32f + 0.32f * frac, seed = rng.nextLong())
                    )
                    writeSamplesBlocking(myGen, track, exh, gain = 0.38f)
                } else {
                    val humSpec = BlossomVocalSynth.buildArousedHumPhrase(frac, rng.nextLong())
                    writeSamplesBlocking(myGen, track, BlossomVocalSynth.synthesizePhrase(humSpec), gain = 0.64f)
                    if (!isSessionCurrent(myGen) || !shouldKeepPlaying()) break
                    if (rng.nextFloat() < 0.65f) {
                        val pant = BlossomVocalSynth.synthesizePhrase(
                            BlossomVocalSynth.buildHeavyBreathPhrase(inhale = true, intensity = 0.30f + 0.30f * frac, seed = rng.nextLong())
                        )
                        writeSilenceMs(myGen, track, 80L + rng.nextInt(120))
                        writeSamplesBlocking(myGen, track, pant, gain = 0.34f)
                    }
                }
                if (!isSessionCurrent(myGen) || !shouldKeepPlaying()) break
                val restMs = ((1f - frac * 0.52f) * (900L + rng.nextInt(750))).toLong().coerceIn(320L, 1650L)
                writeSilenceMs(myGen, track, restMs)
                phraseIdx++
            }
        }
    }

    fun playPreEventMoans(
        enabled: Boolean,
        startMs: Long,
        durationMs: Long,
        isStillPreEvent: () -> Boolean
    ) {
        if (!enabled) {
            stop()
            return
        }
        startSession("blossom_pre_peak_audio", AudioMode.PRE_EVENT_136, startMs) { myGen, track, rng ->
            var step = 0
            while (isSessionCurrent(myGen) && isStillPreEvent()) {
                val now = System.currentTimeMillis()
                val progress = ((now - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                // Urgent shaky heavy inhale right before higher-pitched moan
                if (step > 0 || rng.nextFloat() < 0.7f) {
                    val gasp = BlossomVocalSynth.synthesizePhrase(
                        BlossomVocalSynth.buildHeavyBreathPhrase(inhale = true, intensity = 0.45f + 0.40f * progress, seed = rng.nextLong())
                    )
                    writeSamplesBlocking(myGen, track, gasp, gain = 0.46f)
                    if (!isSessionCurrent(myGen) || !isStillPreEvent()) break
                    writeSilenceMs(myGen, track, 35L + rng.nextInt(45))
                }
                val spec = BlossomVocalSynth.buildPreEventPhrase(progress, rng.nextLong())
                writeSamplesBlocking(myGen, track, BlossomVocalSynth.synthesizePhrase(spec), gain = 0.74f + 0.14f * progress)
                if (!isSessionCurrent(myGen) || !isStillPreEvent()) break
                val gapMs = ((1f - progress * 0.65f) * (420L + rng.nextInt(320))).toLong().coerceIn(110L, 760L)
                writeSilenceMs(myGen, track, gapMs)
                step++
            }
        }
    }

    fun playPeakClimax(
        enabled: Boolean,
        startMs: Long,
        endMs: Long,
        isStillPeak: () -> Boolean
    ) {
        if (!enabled) {
            stop()
            return
        }
        val totalDur = (endMs - startMs).coerceAtLeast(1_000L).toFloat()
        startSession("blossom_peak_climax_audio", AudioMode.PEAK_CLIMAX_152, startMs xor 0x6A09E667L) { myGen, track, rng ->
            var waveIdx = 0
            while (isSessionCurrent(myGen) && isStillPeak() && System.currentTimeMillis() < endMs) {
                val now = System.currentTimeMillis()
                val elapsedFrac = ((now - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
                // waveIdx == 0 erupts IMMEDIATELY at 0ms when HR hits 152 & legs slam shut!
                val spec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac, waveIdx, rng.nextLong())
                val samples = BlossomVocalSynth.synthesizePhrase(spec)
                val gain = if (elapsedFrac < 0.42f) 0.96f else if (elapsedFrac < 0.76f) 0.88f else 0.72f
                writeSamplesBlocking(myGen, track, samples, gain = gain)
                if (!isSessionCurrent(myGen) || !isStillPeak() || System.currentTimeMillis() >= endMs) break

                // Heavy gasping inhale & ragged exhale between climax screams/moans
                val breathIntensity = (0.95f - elapsedFrac * 0.35f).coerceIn(0.45f, 0.96f)
                val gaspIn = BlossomVocalSynth.synthesizePhrase(
                    BlossomVocalSynth.buildHeavyBreathPhrase(inhale = true, intensity = breathIntensity, seed = rng.nextLong())
                )
                writeSilenceMs(myGen, track, 45L)
                writeSamplesBlocking(myGen, track, gaspIn, gain = 0.50f)
                if (!isSessionCurrent(myGen) || !isStillPeak() || System.currentTimeMillis() >= endMs) break

                if (elapsedFrac >= 0.40f && rng.nextFloat() < 0.55f) {
                    val gaspOut = BlossomVocalSynth.synthesizePhrase(
                        BlossomVocalSynth.buildHeavyBreathPhrase(inhale = false, intensity = breathIntensity * 0.88f, seed = rng.nextLong())
                    )
                    writeSamplesBlocking(myGen, track, gaspOut, gain = 0.44f)
                    if (!isSessionCurrent(myGen) || !isStillPeak() || System.currentTimeMillis() >= endMs) break
                }

                val pause = ((if (elapsedFrac < 0.42f) 60L else 120L) + rng.nextInt(140))
                    .coerceAtMost((endMs - System.currentTimeMillis()).coerceAtLeast(0L))
                writeSilenceMs(myGen, track, pause)
                waveIdx++
            }
        }
    }

    fun playSingleHeavyBreath(enabled: Boolean, inhale: Boolean, intensity: Float, seed: Long) {
        if (!enabled) return
        startSession("blossom_heavy_breath_audio", AudioMode.POST_SIGH, seed) { myGen, track, _ ->
            val spec = BlossomVocalSynth.buildHeavyBreathPhrase(
                inhale = inhale,
                intensity = intensity,
                seed = seed
            )
            writeSamplesBlocking(myGen, track, BlossomVocalSynth.synthesizePhrase(spec), gain = 0.42f)
        }
    }

    fun playSingleSigh(enabled: Boolean, sighIndex: Int, seed: Long, includeHeavyInhale: Boolean = true) {
        if (!enabled) return
        startSession("blossom_sigh_audio", AudioMode.POST_SIGH, seed) { myGen, track, rng ->
            if (includeHeavyInhale) {
                val inhale = BlossomVocalSynth.synthesizePhrase(
                    BlossomVocalSynth.buildHeavyBreathPhrase(
                        inhale = true,
                        intensity = (0.78f - sighIndex * 0.14f).coerceIn(0.32f, 0.80f),
                        seed = rng.nextLong()
                    )
                )
                writeSamplesBlocking(myGen, track, inhale, gain = 0.44f)
                if (!isSessionCurrent(myGen)) return@startSession
                writeSilenceMs(myGen, track, 120L)
            }
            val spec = BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex, seed)
            writeSamplesBlocking(myGen, track, BlossomVocalSynth.synthesizePhrase(spec), gain = 0.58f)
            if (isSessionCurrent(myGen)) {
                val trailBreath = BlossomVocalSynth.synthesizePhrase(
                    BlossomVocalSynth.buildHeavyBreathPhrase(inhale = false, intensity = 0.40f, seed = rng.nextLong())
                )
                writeSamplesBlocking(myGen, track, trailBreath, gain = 0.34f)
            }
        }
    }

    fun stopIfMode(mode: AudioMode) {
        if (activeMode.get() == mode) {
            stop()
        }
    }

    fun stop() {
        sessionGen.incrementAndGet()
        activeMode.set(AudioMode.NONE)
        releaseCurrentTrack()
        workerThread?.let { t -> runCatching { t.interrupt() } }
        workerThread = null
    }

    fun release() {
        stop()
    }

    private fun isSessionCurrent(gen: Int): Boolean = sessionGen.get() == gen

    private fun releaseCurrentTrack() {
        currentTrackRef.getAndSet(null)?.let { track ->
            runCatching {
                track.pause()
                track.flush()
            }
        }
    }

    private fun openStreamingTrack(): AudioTrack? {
        val minBufBytes = AudioTrack.getMinBufferSize(
            BlossomVocalSynth.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(BlossomVocalSynth.SAMPLE_RATE_HZ)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBufBytes)
                .build()
                .also { it.play() }
        }.getOrNull()
    }

    private fun startSession(
        threadName: String,
        mode: AudioMode,
        seed: Long,
        block: (myGen: Int, track: AudioTrack, rng: Random) -> Unit
    ) {
        val myGen = sessionGen.incrementAndGet()
        activeMode.set(mode)
        releaseCurrentTrack()
        workerThread?.let { t -> runCatching { t.interrupt() } }

        val thread = Thread(
            {
                val rng = Random(seed)
                val track = openStreamingTrack() ?: return@Thread
                if (!isSessionCurrent(myGen)) {
                    runCatching { track.release() }
                    return@Thread
                }
                currentTrackRef.set(track)
                try {
                    block(myGen, track, rng)
                } catch (_: InterruptedException) {
                    // Expected cancellation when transitioning to next vocal phase or mute
                } catch (_: Exception) {
                    // Safe fallback on hardware without AudioTrack output (e.g. headless/Robolectric)
                } finally {
                    // Owning worker thread releases its own AudioTrack after exiting any blocking write()
                    currentTrackRef.compareAndSet(track, null)
                    runCatching {
                        track.pause()
                        track.flush()
                        track.release()
                    }
                    if (isSessionCurrent(myGen)) {
                        activeMode.compareAndSet(mode, AudioMode.NONE)
                    }
                }
            },
            threadName
        ).apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY - 1
        }
        workerThread = thread
        thread.start()
    }

    private fun writeSamplesBlocking(gen: Int, track: AudioTrack, samples: FloatArray, gain: Float) {
        if (!isSessionCurrent(gen) || samples.isEmpty()) return
        val pcm16 = ShortArray(samples.size) { idx ->
            val v = (samples[idx] * gain).coerceIn(-1f, 1f)
            (v * 32767f).toInt().toShort()
        }
        val chunkSize = 768
        var offset = 0
        while (offset < pcm16.size && isSessionCurrent(gen)) {
            val count = min(chunkSize, pcm16.size - offset)
            val written = track.write(pcm16, offset, count)
            if (written <= 0) break
            offset += written
        }
    }

    private fun writeSilenceMs(gen: Int, track: AudioTrack, durationMs: Long) {
        if (!isSessionCurrent(gen) || durationMs <= 0L) return
        val totalShorts = ((durationMs.coerceIn(0L, 2500L) * BlossomVocalSynth.SAMPLE_RATE_HZ) / 1000L).toInt()
        if (totalShorts <= 0) return
        val zeroBuf = ShortArray(min(768, totalShorts))
        var remaining = totalShorts
        while (remaining > 0 && isSessionCurrent(gen)) {
            val n = min(zeroBuf.size, remaining)
            val written = track.write(zeroBuf, 0, n)
            if (written <= 0) break
            remaining -= written
        }
    }
}
