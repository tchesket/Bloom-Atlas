package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Pure-Kotlin source-filter voice synthesizer for Blossom's non-verbal vocalizations.
 *
 * Each phrase is described as a small "score" of time-keyframed controls (pitch, voicing, breath,
 * vowel formants, nasality, creak, effort, ingressive airflow, tremor) that are rendered sample by
 * sample through:
 *  - A glottal pulse model whose open quotient and closure sharpness follow vocal effort (breathy
 *    soft voice vs. pressed intense voice), with per-period jitter/shimmer, slow 1/f pitch drift,
 *    irregular emotional tremor and end-of-phrase creak (vocal fry) instead of synthetic vibrato.
 *  - Pulse-synchronous aspiration noise plus independent breath turbulence (inhale and exhale), so
 *    breathing is audible between and around the voice rather than replaced by digital silence.
 *  - A five-formant oral cascade (adult female vowel targets) cross-faded with a nasal murmur branch
 *    (pole + antiresonance) for closed-lip "mm" hums that can open into a vowel.
 *
 * Levels are set by RMS per vocal style (never peak-normalized or saturated), and
 * [BlossomVocalPerformer] adds a small persistent room and a transparent safety limiter.
 */
internal object BlossomVocalSynth {

    const val SAMPLE_RATE_HZ = 24_000

    enum class VocalStyle {
        HUM_MMM,
        MOAN,
        /** Climax cry: open-vowel, intense but breathy, with catches/staccato rather than a sustained shriek. */
        SCREAM,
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

    data class BreathSpec(
        val durationSec: Float,
        val intensity: Float,
        val inhale: Boolean,
        /** 0 = through the mouth, 1 = through the nose. */
        val nasal: Float = 0f,
        val seed: Long = 1L
    )

    // ---------------------------------------------------------------------------------------------
    // Adult female vowel formant targets (F1, F2, F3 in Hz; Hillenbrand et al. 1995 averages).
    // ---------------------------------------------------------------------------------------------
    private val V_AH = floatArrayOf(900f, 1500f, 2850f)
    private val V_AW = floatArrayOf(780f, 1150f, 2820f)
    private val V_UH = floatArrayOf(760f, 1430f, 2900f)
    private val V_OH = floatArrayOf(560f, 1040f, 2830f)
    private val V_OO = floatArrayOf(470f, 1100f, 2740f)
    private val V_SCHWA = floatArrayOf(600f, 1620f, 2850f)
    private val V_REST = floatArrayOf(480f, 1500f, 2750f)

    // ---------------------------------------------------------------------------------------------
    // Control curves
    // ---------------------------------------------------------------------------------------------

    /** Piecewise-linear keyframed control with an O(1) forward cursor. Times are seconds. */
    private class Ctl(points: List<Pair<Float, Float>>) {
        private val t: FloatArray
        private val v: FloatArray
        private var cur = 0

        init {
            val sorted = if (points.isEmpty()) listOf(0f to 0f) else points.sortedBy { it.first }
            t = FloatArray(sorted.size) { sorted[it].first }
            v = FloatArray(sorted.size) { sorted[it].second }
        }

        fun at(x: Float): Float {
            if (x <= t[0]) return v[0]
            val last = t.size - 1
            if (x >= t[last]) return v[last]
            while (cur < last - 1 && x > t[cur + 1]) cur++
            while (cur > 0 && x < t[cur]) cur--
            val a = t[cur]
            val b = t[cur + 1]
            val u = if (b > a) (x - a) / (b - a) else 1f
            return v[cur] + (v[cur + 1] - v[cur]) * u
        }
    }

    private class Keys {
        val pts = ArrayList<Pair<Float, Float>>(16)
        fun k(time: Float, value: Float): Keys {
            pts.add(time to value)
            return this
        }
        fun build() = Ctl(pts)
    }

    private fun const(v: Float) = Ctl(listOf(0f to v))

    /** Vowel trajectory helper producing F1/F2/F3 control curves from (time, vowel) keyframes. */
    private class VowelPath {
        val f1 = Keys()
        val f2 = Keys()
        val f3 = Keys()
        fun k(time: Float, vowel: FloatArray, f1Scale: Float = 1f): VowelPath {
            f1.k(time, vowel[0] * f1Scale)
            f2.k(time, vowel[1])
            f3.k(time, vowel[2])
            return this
        }
    }

    private class Score(
        val durationSec: Float,
        val f0: Ctl,
        val voice: Ctl,
        val aspiration: Ctl,
        val breath: Ctl,
        val vowel: VowelPath,
        val nasal: Ctl,
        val creak: Ctl,
        val effort: Ctl,
        val ingress: Ctl,
        val tremor: Ctl,
        val jitter: Float,
        val targetRms: Float
    ) {
        val f1: Ctl = vowel.f1.build()
        val f2: Ctl = vowel.f2.build()
        val f3: Ctl = vowel.f3.build()
    }

    // ---------------------------------------------------------------------------------------------
    // Filters
    // ---------------------------------------------------------------------------------------------

    /** All-pole 2nd-order formant resonator with unity DC gain (Klatt cascade section). */
    private class Resonator {
        private var b0 = 1.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun tune(centerHz: Float, bandwidthHz: Float) {
            val fc = centerHz.toDouble().coerceIn(60.0, SAMPLE_RATE_HZ * 0.45)
            val bw = bandwidthHz.toDouble().coerceIn(30.0, 3000.0)
            val r = exp(-PI * bw / SAMPLE_RATE_HZ)
            a1 = -2.0 * r * cos(2.0 * PI * fc / SAMPLE_RATE_HZ)
            a2 = r * r
            b0 = 1.0 + a1 + a2
        }

        fun process(x: Double): Double {
            val y = b0 * x - a1 * y1 - a2 * y2
            y2 = y1
            y1 = y
            return y
        }
    }

    /** Constant 0 dB peak band-pass (zeros at DC and Nyquist) for high-frequency breath "air". */
    private class BandPass {
        private var b0 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun tune(centerHz: Float, bandwidthHz: Float) {
            val r = exp(-PI * bandwidthHz / SAMPLE_RATE_HZ)
            a1 = -2.0 * r * cos(2.0 * PI * centerHz / SAMPLE_RATE_HZ)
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

    private const val NASAL_MID = 1.8
    private const val NASAL_HIGH = 1.2

    private fun gauss(rng: Random): Double =
        (rng.nextDouble() + rng.nextDouble() + rng.nextDouble() + rng.nextDouble() - 2.0) * 1.732

    /** One-pole smoothing coefficient for a time constant in seconds. */
    private fun smoothK(tauSec: Double): Double = 1.0 - exp(-1.0 / (tauSec * SAMPLE_RATE_HZ))

    // ---------------------------------------------------------------------------------------------
    // Renderer
    // ---------------------------------------------------------------------------------------------

    private fun render(score: Score, seed: Long): FloatArray {
        val sr = SAMPLE_RATE_HZ
        val n = max(1, (score.durationSec * sr).toInt())
        val out = FloatArray(n)
        val rng = Random(seed)

        val o1 = Resonator(); val o2 = Resonator(); val o3 = Resonator(); val o4 = Resonator(); val o5 = Resonator()
        val n1 = Resonator()
        val nMid = BandPass(); val nHigh = BandPass()
        val air = BandPass()
        n1.tune(270f, 120f)
        nMid.tune(880f, 320f)
        nHigh.tune(2300f, 900f)
        air.tune(2900f, 2400f)

        val kF0 = smoothK(0.028)
        val kAmp = smoothK(0.007)
        val kSlow = smoothK(0.020)
        val kDrift = 2.0 * PI * 1.3 / sr
        val driftNorm = 1.0 / sqrt(kDrift / 2.0)
        val kTrem = 2.0 * PI * 7.0 / sr
        val tremNorm = 1.0 / sqrt(kTrem / 2.0)
        val kFlutter = 2.0 * PI * 28.0 / sr
        val flutterNorm = 1.0 / sqrt(kFlutter / 2.0)

        var f0 = score.f0.at(0f).toDouble()
        var voiceAmp = 0.0
        var asp = score.aspiration.at(0f).toDouble()
        var breath = 0.0
        var nasal = score.nasal.at(0f).toDouble()
        var creak = 0.0
        var effort = score.effort.at(0f).toDouble()
        var ingress = score.ingress.at(0f).toDouble()
        var tremor = 0.0

        var f0T = f0; var voiceT = 0.0; var aspT = asp; var breathT = 0.0; var nasalT = nasal
        var creakT = 0.0; var effortT = effort; var ingressT = ingress; var tremorT = 0.0
        var tiltK1 = 0.3
        var tiltK2 = 0.6
        var airK = 0.5
        var breathK = 0.6

        var drift = 0.0
        var tremN1 = 0.0
        var tremN2 = 0.0
        var flutter = 0.0
        var phase = rng.nextDouble()
        var prevFlow = 0.0
        var tilt1 = 0.0
        var tilt2 = 0.0
        var aspHpX = 0.0
        var aspHpY = 0.0
        var breathLp = 0.0
        var airLp = 0.0
        var dcX = 0.0
        var dcY = 0.0
        var jitterMul = 1.0
        var shimmerMul = 1.0
        var pulseAmp = 1.0
        val fryHz = 72.0 + rng.nextDouble() * 22.0

        for (i in 0 until n) {
            val t = i.toFloat() / sr
            if (i % 24 == 0) {
                f0T = score.f0.at(t).toDouble()
                voiceT = score.voice.at(t).toDouble().coerceIn(0.0, 1.5)
                aspT = score.aspiration.at(t).toDouble().coerceIn(0.0, 1.5)
                breathT = score.breath.at(t).toDouble().coerceIn(0.0, 1.5)
                nasalT = score.nasal.at(t).toDouble().coerceIn(0.0, 1.0)
                creakT = score.creak.at(t).toDouble().coerceIn(0.0, 1.0)
                effortT = score.effort.at(t).toDouble().coerceIn(0.0, 1.0)
                ingressT = score.ingress.at(t).toDouble().coerceIn(0.0, 1.0)
                tremorT = score.tremor.at(t).toDouble().coerceIn(0.0, 1.0)

                val breathy = (asp * 0.6 + ingress * 0.5).coerceIn(0.0, 1.0)
                val bwScale = (1.0 + 0.5 * ingress).toFloat()
                val f1 = score.f1.at(t)
                val f2 = score.f2.at(t)
                val f3 = score.f3.at(t)
                o1.tune(f1, ((70.0 + 70.0 * breathy + 0.12 * f0) * bwScale).toFloat())
                o2.tune(f2, ((95.0 + 50.0 * breathy) * bwScale).toFloat())
                o3.tune(f3, ((150.0 + 60.0 * breathy) * bwScale).toFloat())
                o4.tune(max(f3 + 850f, 3850f), 260f * bwScale)
                o5.tune(4800f, 380f * bwScale)

                // Spectral tilt: breathy/soft voice is dark, effortful voice is brighter (never buzzy).
                val fc1 = 800.0 + 2600.0 * effort.pow(1.2) + 900.0 * creak
                val fc2 = 2600.0 + 4200.0 * effort
                tiltK1 = (2.0 * PI * fc1 / sr).coerceAtMost(0.9)
                tiltK2 = (2.0 * PI * fc2 / sr).coerceAtMost(0.9)
                // Breath source rolls off above ~2.5-4 kHz (inhales brighter, nasal air softer).
                breathK = 2.0 * PI * (2400.0 + 1500.0 * ingress) / sr
                airK = 2.0 * PI * (3400.0 - 1300.0 * nasal) / sr
            }

            // Control smoothing (natural glides, click-free voicing).
            f0 += (f0T - f0) * kF0
            voiceAmp += (voiceT - voiceAmp) * kAmp
            asp += (aspT - asp) * kSlow
            breath += (breathT - breath) * kAmp
            nasal += (nasalT - nasal) * kSlow
            creak += (creakT - creak) * kSlow
            effort += (effortT - effort) * kSlow
            ingress += (ingressT - ingress) * kSlow
            tremor += (tremorT - tremor) * kSlow

            // Slow 1/f-like pitch drift and irregular (noise, not sine) emotional tremor.
            drift += kDrift * (gauss(rng) - drift)
            tremN1 += kTrem * (gauss(rng) - tremN1)
            tremN2 += kTrem * (tremN1 * tremNorm - tremN2)
            flutter += kFlutter * (gauss(rng) - flutter)
            val tremShape = (tremN2 * 0.9).coerceIn(-2.5, 2.5)

            val g = (1.0 + drift * driftNorm * 0.010 + tremShape * 0.022 * tremor)
            var f0Inst = f0 * g
            f0Inst = f0Inst * (1.0 - creak) + fryHz * creak
            f0Inst = (f0Inst * jitterMul).coerceIn(55.0, 900.0)

            phase += f0Inst / sr
            if (phase >= 1.0) {
                phase -= phase.toInt().toDouble()
                val jit = score.jitter * (1.0 + 14.0 * creak)
                jitterMul = 1.0 + gauss(rng) * jit
                shimmerMul = 1.0 + gauss(rng) * (0.035 + 0.20 * creak)
                pulseAmp = if (creak > 0.25 && rng.nextDouble() < 0.35 * creak) 0.45 + 0.4 * rng.nextDouble() else 1.0
            }

            // Glottal flow pulse: open quotient and closure sharpness follow effort; creak = short pulses.
            val oq = ((0.86 - 0.28 * effort) * (1.0 - creak) + 0.34 * creak).coerceIn(0.30, 0.92)
            val sharp = (0.25 + 0.75 * effort + creak).coerceIn(0.0, 1.0)
            val flow = if (phase >= oq) {
                0.0
            } else {
                val tp = oq * 0.62
                if (phase < tp) {
                    0.5 * (1.0 - cos(PI * phase / tp))
                } else {
                    val x = (phase - tp) / (oq - tp)
                    val smooth = 0.5 * (1.0 + cos(PI * x))
                    val abrupt = cos(0.5 * PI * x)
                    smooth + (abrupt - smooth) * sharp
                }
            }
            val dFlow = (flow - prevFlow) * (sr / f0Inst) * 0.11
            prevFlow = flow

            tilt1 += tiltK1 * (dFlow - tilt1)
            tilt2 += tiltK2 * (tilt1 - tilt2)
            val voiced = tilt2 * voiceAmp * shimmerMul * pulseAmp * (1.0 - 0.35 * tremor * (0.5 + 0.5 * tremShape / 2.5))

            // Aspiration: high-passed noise gated by the glottal cycle (louder while the glottis is open).
            val nAsp = gauss(rng)
            aspHpY = 0.93 * (aspHpY + nAsp - aspHpX)
            aspHpX = nAsp
            val aspiration = aspHpY * asp * voiceAmp * (0.30 + 0.70 * flow) * 0.13

            // Free breath turbulence (exhale/inhale) with flutter so it never sounds like steady hiss.
            val turb = (1.0 + 0.30 * (flutter * flutterNorm).coerceIn(-2.5, 2.5))
            breathLp += breathK * (gauss(rng) - breathLp)
            val breathExc = breathLp * breath * turb * 0.095

            val exc = voiced + aspiration + breathExc * (1.0 - 0.35 * ingress)

            val oral = o5.process(o4.process(o3.process(o2.process(o1.process(exc)))))
            // Nasal murmur: dominant low nasal pole with weak mid/upper nasal resonances (the oral
            // antiresonance region between them stays hollow).
            val nasalOut = n1.process(exc) + nMid.process(exc) * NASAL_MID + nHigh.process(exc) * NASAL_HIGH
            var y = oral * (1.0 - nasal) + nasalOut * nasal

            // Front-of-mouth / nostril air: brighter on inhales, gentle on exhales.
            val airAmt = breath * (0.03 + 0.20 * ingress + 0.06 * nasal) + asp * voiceAmp * 0.03
            airLp += airK * (air.process(gauss(rng)) - airLp)
            y += airLp * airAmt * turb * 0.09

            // DC / rumble blocker (~60 Hz).
            val hp = y - dcX + 0.984 * dcY
            dcX = y
            dcY = hp
            out[i] = hp.toFloat()
        }
        return normalizeRms(out, score.targetRms)
    }

    /** Scales so that the RMS of the active part (frames above -26 dB of the loudest) hits [target]. */
    private fun normalizeRms(samples: FloatArray, target: Float): FloatArray {
        val frame = SAMPLE_RATE_HZ / 50
        val frames = ArrayList<Double>()
        var i = 0
        while (i < samples.size) {
            val end = min(samples.size, i + frame)
            var s = 0.0
            for (j in i until end) s += samples[j].toDouble() * samples[j]
            frames.add(s / (end - i).coerceAtLeast(1))
            i = end
        }
        val maxMs = frames.maxOrNull() ?: 0.0
        if (maxMs <= 1e-14) return samples
        val gate = maxMs * 0.0025
        var acc = 0.0
        var cnt = 0
        for (m in frames) if (m >= gate) { acc += m; cnt++ }
        val rms = sqrt(acc / cnt.coerceAtLeast(1))
        var scale = target / rms
        var peak = 0f
        for (s in samples) peak = max(peak, abs(s))
        if (peak * scale > 0.92) scale = 0.92 / peak
        for (j in samples.indices) samples[j] = (samples[j] * scale).toFloat()
        return samples
    }

    // ---------------------------------------------------------------------------------------------
    // Public synthesis entry points
    // ---------------------------------------------------------------------------------------------

    /** Synthesizes one vocal phrase into `[-1, 1]` PCM floats at [SAMPLE_RATE_HZ]. */
    fun synthesizePhrase(spec: VocalPhraseSpec): FloatArray {
        val rng = Random(spec.seed)
        val score = when (spec.style) {
            VocalStyle.HUM_MMM -> humScore(spec, rng)
            VocalStyle.MOAN -> moanScore(spec, rng)
            VocalStyle.SCREAM -> cryScore(spec, rng)
            VocalStyle.SIGH -> sighScore(spec, rng)
        }
        return render(score, spec.seed xor 0x5DEECE66DL)
    }

    /** Synthesizes an unvoiced breath (inhale or exhale, mouth or nose). */
    fun synthesizeBreath(spec: BreathSpec): FloatArray {
        val rng = Random(spec.seed)
        val d = spec.durationSec.coerceIn(0.08f, 3f)
        val i = spec.intensity.coerceIn(0f, 1f)
        val breath = Keys()
        if (spec.inhale) {
            // Crescendo, then a quick stop as the inhale ends (gasps stop abruptly).
            val peakAt = d * (if (i > 0.65f) 0.62f else 0.78f)
            breath.k(0f, 0f).k(d * 0.12f, 0.45f).k(peakAt, 1f).k(d - 0.035f, 0.85f).k(d, 0f)
        } else {
            breath.k(0f, 0f).k(min(0.06f, d * 0.2f), 1f).k(d * 0.45f, 0.62f).k(d * 0.8f, 0.25f).k(d, 0f)
        }
        val open = if (spec.inhale) mixV(V_SCHWA, V_AH, 0.3f + 0.5f * i) else mixV(V_REST, V_SCHWA, i)
        val jit = 1f + (rng.nextFloat() - 0.5f) * 0.12f
        val vowel = VowelPath().k(0f, open, jit).k(d, if (spec.inhale) open else V_REST, jit)
        val targetRms = if (spec.inhale) 0.010f + 0.034f * i else 0.008f + 0.026f * i
        val score = Score(
            durationSec = d,
            f0 = const(200f),
            voice = const(0f),
            aspiration = const(0f),
            breath = breath.build(),
            vowel = vowel,
            nasal = const(spec.nasal.coerceIn(0f, 1f)),
            creak = const(0f),
            effort = const(0.3f),
            ingress = const(if (spec.inhale) 1f else 0f),
            tremor = const(0f),
            jitter = 0.01f,
            targetRms = targetRms * (1f - 0.45f * spec.nasal.coerceIn(0f, 1f))
        )
        return render(score, spec.seed xor 0x2545F491L)
    }

    private fun mixV(a: FloatArray, b: FloatArray, t: Float): FloatArray =
        floatArrayOf(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)

    // ---------------------------------------------------------------------------------------------
    // Phrase scores
    // ---------------------------------------------------------------------------------------------

    /** Closed-lip "mm" hum: single fall, two-beat "mm-mm", or "mm-ah" opening into a vowel. */
    private fun humScore(s: VocalPhraseSpec, rng: Random): Score {
        val d = s.durationSec.coerceIn(0.35f, 2.0f)
        val i = s.intensity.coerceIn(0f, 1f)
        val b = s.breathiness.coerceIn(0f, 1f)
        val roll = rng.nextFloat()
        val opens = s.vowelOpenness > 0.12f && roll < 0.22f + 0.5f * s.vowelOpenness
        val twoBeat = !opens && roll > 0.70f
        val on = 0.04f + rng.nextFloat() * 0.03f

        val f0 = Keys()
        val voice = Keys()
        val nasal = Keys()
        val vowel = VowelPath().k(0f, V_UH)
        when {
            twoBeat -> {
                val mid = d * (0.40f + rng.nextFloat() * 0.08f)
                f0.k(0f, s.baseF0Hz * 0.96f).k(on, s.baseF0Hz * 0.96f).k(mid * 0.55f, s.peakF0Hz * 0.95f)
                    .k(mid, s.baseF0Hz).k(mid + 0.05f, s.baseF0Hz * 1.04f).k(mid + (d - mid) * 0.35f, s.peakF0Hz)
                    .k(d * 0.86f, s.endF0Hz).k(d, s.endF0Hz * 0.9f)
                voice.k(0f, 0f).k(on, 0f).k(on + 0.08f, 0.85f).k(mid - 0.04f, 0.75f).k(mid, 0.18f)
                    .k(mid + 0.05f, 0.95f).k(d * 0.78f, 0.75f).k(d - 0.05f, 0.2f).k(d, 0f)
                nasal.k(0f, 1f)
            }
            opens -> {
                val openAt = d * (0.36f + rng.nextFloat() * 0.12f)
                val target = if (s.vowelOpenness > 0.45f) V_AH else V_UH
                f0.k(0f, s.baseF0Hz * 0.96f).k(on, s.baseF0Hz * 0.96f).k(openAt, s.baseF0Hz * 1.03f)
                    .k(openAt + 0.12f, s.peakF0Hz).k(d * 0.86f, s.endF0Hz).k(d, s.endF0Hz * 0.88f)
                voice.k(0f, 0f).k(on, 0f).k(on + 0.09f, 0.8f).k(openAt, 0.85f).k(openAt + 0.10f, 1.05f)
                    .k(d * 0.75f, 0.75f).k(d - 0.06f, 0.18f).k(d, 0f)
                nasal.k(0f, 1f).k(openAt, 1f).k(openAt + 0.10f, 0f)
                vowel.k(openAt, V_UH).k(openAt + 0.12f, target).k(d, mixV(target, V_SCHWA, 0.5f))
            }
            else -> {
                val crest = d * (0.22f + rng.nextFloat() * 0.18f)
                f0.k(0f, s.baseF0Hz * 0.95f).k(on, s.baseF0Hz * 0.95f).k(crest, s.peakF0Hz)
                    .k(d * 0.82f, s.endF0Hz).k(d, s.endF0Hz * 0.86f)
                voice.k(0f, 0f).k(on, 0f).k(on + 0.10f, 0.85f).k(crest, 1f).k(d * 0.75f, 0.68f)
                    .k(d - 0.06f, 0.18f).k(d, 0f)
                nasal.k(0f, 1f)
            }
        }
        val creak = Keys().k(0f, 0f).k(d * 0.70f, 0f).k(d * 0.94f, if (rng.nextFloat() < 0.6f) 0.65f else 0.25f)
        // A little nasal breath leads in; the hum releases on a soft "hm" exhale.
        val breath = Keys().k(0f, 0.12f).k(on, 0.12f).k(on + 0.06f, 0.02f).k(d * 0.80f, 0.02f)
            .k(d - 0.05f, 0.26f + 0.2f * b).k(d, 0f)
        return Score(
            durationSec = d,
            f0 = f0.build(),
            voice = voice.build(),
            aspiration = Keys().k(0f, 0.2f + 0.3f * b).k(d * 0.7f, 0.2f + 0.3f * b).k(d, 0.7f).build(),
            breath = breath.build(),
            vowel = vowel,
            nasal = nasal.build(),
            creak = creak.build(),
            effort = Keys().k(0f, 0.18f + 0.25f * i).k(d, 0.12f + 0.15f * i).build(),
            ingress = const(0f),
            tremor = const(0f),
            jitter = 0.006f,
            targetRms = 0.046f + 0.030f * i
        )
    }

    /** Breathy moan: [h]-onset, quick rise, slow sagging fall, breathy release (often into creak). */
    private fun moanScore(s: VocalPhraseSpec, rng: Random): Score {
        val d = s.durationSec.coerceIn(0.4f, 2.4f)
        val i = s.intensity.coerceIn(0f, 1f)
        val b = s.breathiness.coerceIn(0f, 1f)
        val o = s.vowelOpenness.coerceIn(0f, 1f)
        val startMm = rng.nextFloat() < 0.22f
        val main = when {
            o > 0.62f -> if (rng.nextFloat() < 0.6f) V_AH else V_AW
            o > 0.38f -> when (rng.nextInt(4)) { 0 -> V_AH; 1 -> V_OH; else -> V_UH }
            else -> if (rng.nextBoolean()) V_OH else V_UH
        }
        val startV = if (startMm) V_UH else when (rng.nextInt(3)) { 0 -> V_OH; 1 -> V_UH; else -> main }
        val tH = if (startMm) 0.03f else 0.05f + rng.nextFloat() * 0.04f
        val crest = tH + d * (0.12f + rng.nextFloat() * 0.16f)
        val sagEnd = mixF(s.peakF0Hz, s.endF0Hz, 0.45f)

        val f0 = Keys().k(0f, s.baseF0Hz * 0.9f).k(tH, s.baseF0Hz * 0.9f).k(tH + 0.07f, s.baseF0Hz)
            .k(crest, s.peakF0Hz).k(d * 0.55f, sagEnd).k(d * 0.86f, s.endF0Hz).k(d, s.endF0Hz * 0.88f)
        val voice = Keys().k(0f, 0f).k(tH, 0f).k(tH + 0.07f + 0.05f * (1f - i), 0.82f).k(crest, 1f)
            .k(d * 0.7f, 0.72f).k(d - 0.09f, 0.28f).k(d, 0f)
        if (rng.nextFloat() < 0.3f && d > 0.8f) {
            // Second swell ("ah... AH-h"): voice and pitch lift again before the final fall.
            val s2 = d * (0.52f + rng.nextFloat() * 0.1f)
            f0.k(s2, mixF(s.peakF0Hz, s.endF0Hz, 0.6f)).k(s2 + 0.12f, s.peakF0Hz * 0.96f)
            voice.k(s2, 0.6f).k(s2 + 0.1f, 0.92f)
        }
        val creakEnd = if (rng.nextFloat() < 0.55f) 0.6f else 0.15f
        val vowel = VowelPath().k(0f, startV).k(crest * 0.9f, startV).k(crest + 0.12f, main)
            .k(d * 0.7f, main).k(d, mixV(main, V_SCHWA, 0.6f))
        val nasal = if (startMm) Keys().k(0f, 1f).k(crest * 0.8f, 1f).k(crest * 0.8f + 0.09f, 0f) else Keys().k(0f, 0f)
        val hBreath = 0.32f * (0.5f + b)
        val breath = Keys().k(0f, if (startMm) 0.05f else hBreath).k(tH, if (startMm) 0.05f else hBreath)
            .k(tH + 0.06f, 0.03f).k(d * 0.75f, 0.03f).k(d - 0.1f, 0.30f * (0.4f + b)).k(d, 0f)
        val tremorDepth = ((i - 0.5f) * 0.9f).coerceIn(0f, 0.45f)
        return Score(
            durationSec = d,
            f0 = f0.build(),
            voice = voice.build(),
            aspiration = Keys().k(0f, 0.32f + 0.45f * b).k(d * 0.6f, 0.32f + 0.45f * b).k(d, 0.85f).build(),
            breath = breath.build(),
            vowel = vowel,
            nasal = nasal.build(),
            creak = Keys().k(0f, 0f).k(d * 0.80f, 0f).k(d * 0.96f, creakEnd).build(),
            effort = Keys().k(0f, 0.28f + 0.42f * i).k(crest, 0.34f + 0.48f * i).k(d, 0.18f + 0.2f * i).build(),
            ingress = const(0f),
            tremor = Keys().k(0f, 0f).k(crest, tremorDepth).k(d, tremorDepth * 0.6f).build(),
            jitter = 0.007f + 0.006f * i,
            targetRms = 0.055f + 0.065f * i
        )
    }

    /** Climax cry: either a held open "aah" broken by catches, or staccato "ah-ah-ah" with sharp in-breaths. */
    private fun cryScore(s: VocalPhraseSpec, rng: Random): Score {
        val d = s.durationSec.coerceIn(0.4f, 2.4f)
        val i = s.intensity.coerceIn(0f, 1f)
        val b = s.breathiness.coerceIn(0f, 1f)
        val f0 = Keys()
        val voice = Keys()
        val breath = Keys()
        val ingress = Keys()
        val creak = Keys().k(0f, 0f)
        val main = if (s.vowelOpenness > 0.8f) V_AH else mixV(V_AH, V_UH, 0.4f)
        val vowel = VowelPath().k(0f, main)
        val staccato = rng.nextFloat() < 0.42f

        if (staccato) {
            val count = 3 + rng.nextInt(3)
            val slot = d / count
            var t0 = 0f
            for (k in 0 until count) {
                val last = k == count - 1
                val len = if (last) slot * 1.0f else slot * (0.66f + rng.nextFloat() * 0.12f)
                val top = s.peakF0Hz * (1f - 0.045f * k) * (0.97f + rng.nextFloat() * 0.06f)
                val amp = (1f - 0.07f * k).coerceAtLeast(0.6f)
                f0.k(t0, top * 0.9f).k(t0 + 0.035f, top).k(t0 + len * 0.6f, top * 0.95f)
                    .k(t0 + len, if (last) s.endF0Hz else top * 0.86f)
                voice.k(t0, 0f).k(t0 + 0.025f, amp).k(t0 + len * 0.65f, amp * 0.8f).k(t0 + len - 0.02f, amp * 0.3f).k(t0 + len, 0f)
                breath.k(t0 + len, 0.08f)
                if (!last) {
                    // Quick sharp in-breath between syllables.
                    val gapEnd = t0 + slot
                    breath.k(t0 + len + 0.015f, 0.55f).k(gapEnd - 0.012f, 0.75f).k(gapEnd, 0.05f)
                    ingress.k(t0 + len + 0.005f, 0f).k(t0 + len + 0.015f, 1f).k(gapEnd - 0.005f, 1f).k(gapEnd, 0f)
                } else {
                    creak.k(t0 + len * 0.6f, 0f).k(t0 + len * 0.95f, if (rng.nextBoolean()) 0.5f else 0.1f)
                    breath.k(t0 + len * 0.8f, 0.1f).k(d - 0.02f, 0.4f).k(d, 0f)
                }
                t0 += slot
            }
            ingress.k(0f, 0f)
        } else {
            val rise = 0.06f + d * 0.10f
            f0.k(0f, s.baseF0Hz * 0.94f).k(0.03f, s.baseF0Hz).k(rise, s.peakF0Hz)
                .k(d * 0.6f, s.peakF0Hz * 0.95f).k(d * 0.86f, s.endF0Hz * 1.04f).k(d, s.endF0Hz * 0.9f)
            voice.k(0f, 0f).k(0.03f, 0f).k(0.075f, 1f).k(d * 0.55f, 0.92f).k(d * 0.85f, 0.55f).k(d - 0.05f, 0.18f).k(d, 0f)
            // Glottal catches: brief drops in voicing with a small pitch break after each.
            val catches = 1 + rng.nextInt(3)
            for (c in 0 until catches) {
                val at = d * (0.32f + 0.5f * (c + rng.nextFloat() * 0.6f) / catches)
                val depth = 0.12f + rng.nextFloat() * 0.2f
                voice.k(at - 0.018f, 0.9f).k(at, depth).k(at + 0.035f, depth).k(at + 0.06f, 0.95f)
                f0.k(at + 0.035f, s.peakF0Hz * (0.9f + rng.nextFloat() * 0.08f)).k(at + 0.09f, s.peakF0Hz * 0.96f)
            }
            breath.k(0f, 0.35f).k(0.04f, 0.06f).k(d * 0.8f, 0.06f).k(d - 0.1f, 0.42f).k(d, 0f)
            ingress.k(0f, 0f)
            creak.k(d * 0.82f, 0f).k(d * 0.97f, if (rng.nextFloat() < 0.35f) 0.5f else 0f)
            vowel.k(d * 0.7f, main).k(d, mixV(main, V_UH, 0.7f))
        }
        return Score(
            durationSec = d,
            f0 = f0.build(),
            voice = voice.build(),
            aspiration = Keys().k(0f, 0.28f + 0.35f * b).k(d * 0.7f, 0.28f + 0.35f * b).k(d, 0.75f).build(),
            breath = breath.build(),
            vowel = vowel,
            nasal = const(0f),
            creak = creak.build(),
            effort = Keys().k(0f, 0.55f + 0.30f * i).k(d * 0.6f, 0.5f + 0.3f * i).k(d, 0.3f).build(),
            ingress = ingress.build(),
            tremor = const((0.25f + 0.35f * i).coerceAtMost(0.6f)),
            jitter = 0.010f + 0.006f * i,
            targetRms = 0.085f + 0.065f * i
        )
    }

    /** Sigh: a long open-mouth exhale with a light, falling voiced "hah" at its start. */
    private fun sighScore(s: VocalPhraseSpec, rng: Random): Score {
        val d = s.durationSec.coerceIn(0.6f, 3.0f)
        val i = s.intensity.coerceIn(0f, 1f)
        val vEnd = d * (0.30f + rng.nextFloat() * 0.14f)
        val voiceLevel = (0.35f + 0.9f * i).coerceAtMost(0.75f)
        return Score(
            durationSec = d,
            f0 = Keys().k(0f, s.baseF0Hz).k(0.12f, s.peakF0Hz).k(vEnd, s.endF0Hz).k(d, s.endF0Hz * 0.85f).build(),
            voice = Keys().k(0f, 0f).k(0.05f, 0f).k(0.13f, voiceLevel).k(vEnd * 0.65f, voiceLevel * 0.7f).k(vEnd, 0f).build(),
            aspiration = const(0.75f),
            breath = Keys().k(0f, 0f).k(0.05f, 0.85f).k(d * 0.25f, 0.72f).k(d * 0.7f, 0.3f).k(d, 0f).build(),
            vowel = VowelPath().k(0f, V_AH).k(vEnd, V_SCHWA).k(d, V_REST),
            nasal = const(0f),
            creak = Keys().k(0f, 0f).k(vEnd * 0.55f, 0f).k(vEnd, 0.7f).build(),
            effort = const(0.16f),
            ingress = const(0f),
            tremor = const(0f),
            jitter = 0.008f,
            targetRms = 0.026f + 0.030f * i
        )
    }

    private fun mixF(a: Float, b: Float, t: Float) = a + (b - a) * t

    // ---------------------------------------------------------------------------------------------
    // Phrase specs (adult female speaking range is ~165-255 Hz; vocalizations rise above it only
    // briefly and at climax).
    // ---------------------------------------------------------------------------------------------

    /** Soft closed-lip "mm" hums when HR > 100 BPM. */
    fun buildArousedHumPhrase(hrFractionOver100: Float, seed: Long): VocalPhraseSpec {
        val u = hrFractionOver100.coerceIn(0f, 1f)
        val rng = Random(seed)
        val base = 192f + 18f * u + rng.nextFloat() * 18f
        val peak = base + 16f + rng.nextFloat() * 22f
        val end = base - 18f + rng.nextFloat() * 10f
        return VocalPhraseSpec(
            durationSec = 0.55f + rng.nextFloat() * 0.45f,
            baseF0Hz = base,
            peakF0Hz = peak,
            endF0Hz = end.coerceAtLeast(165f),
            intensity = (0.25f + 0.35f * u).coerceIn(0.2f, 0.6f),
            breathiness = 0.45f,
            vowelOpenness = (0.05f + 0.35f * u).coerceIn(0f, 0.4f),
            seed = seed,
            style = VocalStyle.HUM_MMM
        )
    }

    /** Building moans during the 136 -> 152 BPM pre-event sequence. */
    fun buildPreEventPhrase(progress: Float, seed: Long): VocalPhraseSpec {
        val u = progress.coerceIn(0f, 1f)
        val rng = Random(seed)
        val base = 205f + 40f * u + (rng.nextFloat() - 0.5f) * 16f
        val peak = base + 45f + 55f * u + rng.nextFloat() * 25f
        return VocalPhraseSpec(
            durationSec = 0.65f + rng.nextFloat() * 0.5f,
            baseF0Hz = base,
            peakF0Hz = peak,
            endF0Hz = 185f + 25f * u + rng.nextFloat() * 15f,
            intensity = (0.38f + 0.40f * u).coerceIn(0.3f, 0.82f),
            breathiness = (0.72f - 0.2f * u).coerceIn(0.4f, 0.8f),
            vowelOpenness = (0.35f + 0.45f * u).coerceIn(0.25f, 0.85f),
            seed = seed,
            style = VocalStyle.MOAN
        )
    }

    /** Climax vocalizations: intense cries at the leg-slam and early waves, then moans, then aftershocks. */
    fun buildPeakClimaxPhrase(elapsedFrac: Float, waveIndex: Int, seed: Long): VocalPhraseSpec {
        val f = elapsedFrac.coerceIn(0f, 1f)
        val rng = Random(seed)
        return when {
            f < 0.42f -> {
                val first = waveIndex == 0
                val base = if (first) 300f + rng.nextFloat() * 25f else 280f + rng.nextFloat() * 30f
                val peak = if (first) 420f + rng.nextFloat() * 40f else 370f + rng.nextFloat() * 50f
                VocalPhraseSpec(
                    durationSec = if (first) 1.25f else 0.85f + rng.nextFloat() * 0.45f,
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 225f + rng.nextFloat() * 30f,
                    intensity = if (first) 0.95f else 0.8f + rng.nextFloat() * 0.15f,
                    breathiness = 0.45f + rng.nextFloat() * 0.2f,
                    vowelOpenness = 0.85f + rng.nextFloat() * 0.15f,
                    seed = seed,
                    style = VocalStyle.SCREAM
                )
            }
            f < 0.76f -> {
                val cry = waveIndex % 2 == 0 && rng.nextFloat() < 0.7f
                val base = if (cry) 265f + rng.nextFloat() * 30f else 230f + rng.nextFloat() * 25f
                val peak = if (cry) 340f + rng.nextFloat() * 45f else 300f + rng.nextFloat() * 40f
                VocalPhraseSpec(
                    durationSec = 0.75f + rng.nextFloat() * 0.5f,
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 205f + rng.nextFloat() * 25f,
                    intensity = (if (cry) 0.72f else 0.62f) + rng.nextFloat() * 0.12f,
                    breathiness = 0.55f + rng.nextFloat() * 0.2f,
                    vowelOpenness = if (cry) 0.82f + rng.nextFloat() * 0.15f else 0.55f + rng.nextFloat() * 0.25f,
                    seed = seed,
                    style = if (cry) VocalStyle.SCREAM else VocalStyle.MOAN
                )
            }
            else -> VocalPhraseSpec(
                durationSec = 0.7f + rng.nextFloat() * 0.5f,
                baseF0Hz = 215f + rng.nextFloat() * 20f,
                peakF0Hz = 255f + rng.nextFloat() * 30f,
                endF0Hz = 180f + rng.nextFloat() * 15f,
                intensity = (0.35f + (1f - f) * 0.9f).coerceIn(0.3f, 0.6f),
                breathiness = 0.75f + rng.nextFloat() * 0.15f,
                vowelOpenness = 0.45f + rng.nextFloat() * 0.25f,
                seed = seed,
                style = VocalStyle.MOAN
            )
        }
    }

    fun buildPostPeakSighPhrase(sighIndex: Int, seed: Long): VocalPhraseSpec {
        val fade = (1f - sighIndex * 0.16f).coerceIn(0.42f, 1f)
        val rng = Random(seed)
        return VocalPhraseSpec(
            durationSec = 1.5f + sighIndex.coerceAtMost(3) * 0.12f + rng.nextFloat() * 0.3f,
            baseF0Hz = 215f - sighIndex * 5f,
            peakF0Hz = 228f - sighIndex * 6f,
            endF0Hz = 175f - sighIndex * 4f,
            intensity = (0.34f * fade).coerceIn(0.2f, 0.42f),
            breathiness = 0.9f,
            vowelOpenness = (0.42f * fade).coerceIn(0.24f, 0.5f),
            seed = seed,
            style = VocalStyle.SIGH
        )
    }
}

/**
 * Stateful performer that strings phrases together with natural breathing, a small room and a
 * transparent limiter. Each `*Cycle` call returns the next block of PCM for the audio thread.
 */
internal class BlossomVocalPerformer(seed: Long, private val outputGain: Float = 1.6f) {
    private val rng = Random(seed)
    private val room = BlossomVocalRoom()

    private fun breath(durationSec: Float, intensity: Float, inhale: Boolean, nasal: Float): FloatArray =
        BlossomVocalSynth.synthesizeBreath(
            BlossomVocalSynth.BreathSpec(durationSec, intensity, inhale, nasal, rng.nextLong())
        )

    private fun silence(sec: Float) = FloatArray(max(0, (sec * BlossomVocalSynth.SAMPLE_RATE_HZ).toInt()))

    private fun concat(parts: List<FloatArray>): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var o = 0
        for (p in parts) {
            p.copyInto(out, o)
            o += p.size
        }
        return out
    }

    /** "Mm" hum followed by a rest with quiet nasal breathing. */
    fun humCycle(hrFractionOver100: Float): FloatArray {
        val frac = hrFractionOver100.coerceIn(0f, 1f)
        val hum = BlossomVocalSynth.synthesizePhrase(BlossomVocalSynth.buildArousedHumPhrase(frac, rng.nextLong()))
        val restSec = ((1f - frac * 0.5f) * (1.0f + rng.nextFloat() * 0.8f)).coerceIn(0.45f, 1.8f)
        val inhaleSec = (0.42f + rng.nextFloat() * 0.25f).coerceAtMost(restSec * 0.8f)
        val parts = listOf(
            hum,
            silence(restSec - inhaleSec),
            breath(inhaleSec, 0.10f + 0.20f * frac, inhale = true, nasal = 0.85f)
        )
        return room.process(concat(parts), outputGain)
    }

    /** In-breath, building moan (sometimes two), and a breathy pause. */
    fun buildupCycle(progress: Float): FloatArray {
        val p = progress.coerceIn(0f, 1f)
        val parts = ArrayList<FloatArray>()
        parts += breath(0.26f + rng.nextFloat() * 0.14f - 0.08f * p, 0.35f + 0.45f * p, inhale = true, nasal = 0f)
        parts += BlossomVocalSynth.synthesizePhrase(BlossomVocalSynth.buildPreEventPhrase(p, rng.nextLong()))
        if (p > 0.45f && rng.nextFloat() < 0.35f) {
            parts += breath(0.14f + rng.nextFloat() * 0.06f, 0.6f, inhale = true, nasal = 0f)
            parts += BlossomVocalSynth.synthesizePhrase(BlossomVocalSynth.buildPreEventPhrase(p, rng.nextLong()))
        }
        val gapSec = ((1f - p * 0.65f) * (0.42f + rng.nextFloat() * 0.32f)).coerceIn(0.12f, 0.76f)
        if (gapSec > 0.3f) {
            parts += breath(gapSec * 0.6f, 0.3f + 0.3f * p, inhale = false, nasal = 0f)
            parts += silence(gapSec * 0.4f)
        } else {
            parts += silence(gapSec)
        }
        return room.process(concat(parts), outputGain)
    }

    /** Gasp, cry or moan, then panting; intensity and pacing follow the climax timeline. */
    fun climaxCycle(elapsedFrac: Float, waveIndex: Int): FloatArray {
        val f = elapsedFrac.coerceIn(0f, 1f)
        val parts = ArrayList<FloatArray>()
        val spec = BlossomVocalSynth.buildPeakClimaxPhrase(f, waveIndex, rng.nextLong())
        if (waveIndex > 0 || rng.nextBoolean()) {
            parts += breath(0.16f + rng.nextFloat() * 0.1f, if (f < 0.42f) 0.85f else 0.6f, inhale = true, nasal = 0f)
        }
        parts += BlossomVocalSynth.synthesizePhrase(spec)
        val pants = when {
            f < 0.42f -> rng.nextInt(2)
            f < 0.76f -> 1 + rng.nextInt(2)
            else -> 1 + rng.nextInt(2)
        }
        val paceSec = if (f < 0.76f) 0.17f else 0.28f
        val strength = if (f < 0.76f) 0.6f else (0.5f - (f - 0.76f)).coerceAtLeast(0.25f)
        repeat(pants) {
            parts += breath(paceSec + rng.nextFloat() * 0.06f, strength, inhale = false, nasal = 0f)
            parts += breath(paceSec * 0.9f + rng.nextFloat() * 0.05f, strength, inhale = true, nasal = 0f)
        }
        parts += silence(0.04f + rng.nextFloat() * 0.08f)
        return room.process(concat(parts), outputGain)
    }

    fun sigh(sighIndex: Int, seed: Long): FloatArray =
        room.process(BlossomVocalSynth.synthesizePhrase(BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex, seed)), outputGain)
}

/**
 * Small, soft-furnished room (RT60 ~0.3 s): a few early reflections plus a damped Schroeder tail,
 * mixed low so the voice sits in a space instead of sounding like a dry synthesizer. Followed by a
 * soft-knee limiter that only touches peaks above -4 dBFS.
 */
internal class BlossomVocalRoom {
    private val sr = BlossomVocalSynth.SAMPLE_RATE_HZ
    private fun ms(v: Double) = (v * sr / 1000.0).toInt()

    private val combLen = intArrayOf(ms(23.3), ms(27.9), ms(31.1), ms(35.7))
    private val combBuf = Array(4) { DoubleArray(combLen[it]) }
    private val combIdx = IntArray(4)
    private val combLp = DoubleArray(4)
    private val combFb = DoubleArray(4) { 10.0.pow(-3.0 * combLen[it] / (sr * 0.30)) }

    private val apLen = intArrayOf(ms(5.1), ms(1.7))
    private val apBuf = Array(2) { DoubleArray(apLen[it]) }
    private val apIdx = IntArray(2)

    private val earlyBuf = DoubleArray(ms(30.0))
    private var earlyIdx = 0
    private val earlyTap = intArrayOf(ms(4.7), ms(9.3), ms(14.1), ms(21.7))
    private val earlyGain = doubleArrayOf(0.10, 0.07, 0.05, 0.035)
    private var earlyLp = 0.0
    private var tailLp = 0.0

    fun process(input: FloatArray, gain: Float = 1f): FloatArray {
        val out = FloatArray(input.size)
        for (i in input.indices) {
            val x = input[i].toDouble() * gain

            earlyBuf[earlyIdx] = x
            var early = 0.0
            for (k in earlyTap.indices) {
                early += earlyBuf[(earlyIdx - earlyTap[k] + earlyBuf.size) % earlyBuf.size] * earlyGain[k]
            }
            earlyIdx = (earlyIdx + 1) % earlyBuf.size
            earlyLp += 0.45 * (early - earlyLp)

            var late = 0.0
            for (c in 0 until 4) {
                val buf = combBuf[c]
                val y = buf[combIdx[c]]
                combLp[c] += 0.42 * (y - combLp[c])
                buf[combIdx[c]] = x + combLp[c] * combFb[c]
                combIdx[c] = (combIdx[c] + 1) % buf.size
                late += y
            }
            late *= 0.25
            for (a in 0 until 2) {
                val buf = apBuf[a]
                val d = buf[apIdx[a]]
                val v = late + 0.5 * d
                buf[apIdx[a]] = v
                apIdx[a] = (apIdx[a] + 1) % buf.size
                late = d - 0.5 * v
            }
            tailLp += 0.5 * (late - tailLp)

            val y = x + earlyLp + tailLp * 0.11
            out[i] = softLimit(y).toFloat()
        }
        return out
    }

    private fun softLimit(x: Double): Double {
        val th = 0.62
        val a = abs(x)
        if (a <= th) return x
        val over = (a - th) / (1.0 - th)
        val y = th + (1.0 - th) * tanh(over)
        return if (x < 0) -y else y
    }
}
