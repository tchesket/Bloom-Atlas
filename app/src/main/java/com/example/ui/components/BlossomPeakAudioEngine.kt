package com.example.ui.components

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Pure-Kotlin formant-filtered human female vocalization synthesizer for Blossom's climax sequence.
 *
 * Uses a source-filter laryngeal speech model:
 *  - Bandlimited multi-harmonic glottal excitation with pitch-period jitter, amplitude shimmer,
 *    spectral tilt modulation (`intensity`), and phase-coupled glottal aspiration turbulence (`[h]`).
 *  - Three continuous biquad vocal-tract formant resonators (`F1`, `F2`, `F3`) + sub-glottal
 *    chest warmth transitioning smoothly across closed-lip hums, open-mouth moans, and ecstatic cries.
 *  - Early studio room reflections + warm soft saturation for organic, non-electronic output.
 */
internal object BlossomVocalSynth {

    const val SAMPLE_RATE_HZ = 24_000

    data class VocalPhraseSpec(
        val durationSec: Float,
        val baseF0Hz: Float,
        val peakF0Hz: Float,
        val endF0Hz: Float,
        val intensity: Float,
        val breathiness: Float,
        val vowelOpenness: Float,
        val vibratoHz: Float = 5.4f,
        val vibratoDepthHz: Float = 14f,
        val seed: Long = 1L
    )

    private class BiquadResonator {
        private var b0 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun tune(centerHz: Float, bandwidthHz: Float, sampleRate: Int = SAMPLE_RATE_HZ) {
            val fc = centerHz.toDouble().coerceIn(80.0, sampleRate * 0.45)
            val bw = bandwidthHz.toDouble().coerceIn(30.0, 1200.0)
            val w0 = 2.0 * PI * fc / sampleRate.toDouble()
            val q = (fc / bw).coerceAtLeast(0.75)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            // Constant-skirt peak gain ~ Q-compensated for balanced vocal tract energy
            b0 = (alpha * q.coerceAtMost(8.0)) / a0
            b2 = -b0
            a1 = (-2.0 * cos(w0)) / a0
            a2 = (1.0 - alpha) / a0
        }

        fun process(x: Double): Double {
            val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }
    }

    /**
     * Synthesizes one natural continuous vocal phrase into normalized `[-1f, 1f]` PCM floats.
     */
    fun synthesizePhrase(spec: VocalPhraseSpec): FloatArray {
        val totalSamples = (spec.durationSec.coerceIn(0.25f, 4.0f) * SAMPLE_RATE_HZ).toInt()
        val out = FloatArray(totalSamples)
        val rng = Random(spec.seed)

        val f1Filter = BiquadResonator()
        val f2Filter = BiquadResonator()
        val f3Filter = BiquadResonator()
        val airFilter = BiquadResonator()
        airFilter.tune(centerHz = 3400f, bandwidthHz = 1800f)

        val intensity = spec.intensity.coerceIn(0f, 1f)
        val breathiness = spec.breathiness.coerceIn(0f, 1f)
        val openness = spec.vowelOpenness.coerceIn(0.05f, 1f)

        // Sub-glottal chest low-pass state + early room reflection delay taps
        var chestLp = 0.0
        var pinkNoise = 0.0
        val delay1Len = (0.019f * SAMPLE_RATE_HZ).toInt()
        val delay2Len = (0.033f * SAMPLE_RATE_HZ).toInt()
        val delayBuf = DoubleArray(delay2Len + 4)
        var delayHead = 0

        var phase = rng.nextDouble()
        var jitterMul = 1.0
        var shimmerMul = 1.0
        var subState = 0.0

        val attackSec = (0.045f + (1f - intensity) * 0.065f).coerceIn(0.03f, 0.16f)
        val releaseSec = (0.18f + (1f - intensity) * 0.18f).coerceIn(0.12f, 0.42f)

        for (i in 0 until totalSamples) {
            val tSec = i.toFloat() / SAMPLE_RATE_HZ
            val u = i.toFloat() / max(1, totalSamples - 1)

            // Update formant filters gently every 64 samples (~2.7ms) along vowel evolution
            if ((i and 63) == 0) {
                val archOpen = (openness * (0.76f + 0.24f * sin(u * PI.toFloat()))).coerceIn(0.05f, 1f)
                // Smooth morph: hum/uh [340,940] -> oh [560,1040] -> ecstasy open ah [880,1480]
                val f1 = 360f + 520f * archOpen + intensity * 75f * sin(u * PI.toFloat())
                val f2 = 960f + 540f * archOpen - 110f * (1f - archOpen)
                val f3 = 2620f + 290f * archOpen
                f1Filter.tune(f1, 78f + 38f * intensity)
                f2Filter.tune(f2, 108f + 42f * intensity)
                f3Filter.tune(f3, 175f + 55f * intensity)
            }

            // Smooth pitch arch: onset rise -> trembling peak -> expressive trailing fall
            val crestPos = 0.34f
            val pitchContour = if (u < crestPos) {
                val p = smoothStep(0f, crestPos, u)
                spec.baseF0Hz + (spec.peakF0Hz - spec.baseF0Hz) * p
            } else {
                val p = smoothStep(crestPos, 1f, u)
                spec.peakF0Hz + (spec.endF0Hz - spec.peakF0Hz) * p
            }
            val vibEnv = smoothStep(0.08f, 0.28f, u) * (1f - smoothStep(0.84f, 1f, u) * 0.55f)
            val vibHz = spec.vibratoHz * (0.94f + 0.12f * sin(u * 3.1f))
            val vibrato = sin(2.0 * PI * vibHz * tSec) * spec.vibratoDepthHz * vibEnv
            // Slow organic instability + mild pitch wobble on high screams
            val macroSway = sin(2.0 * PI * 1.45 * tSec + 0.7) * (4.0 + 7.5 * intensity)
            val instF0 = (pitchContour + vibrato + macroSway).coerceIn(135.0, 620.0) * jitterMul

            phase += instF0 / SAMPLE_RATE_HZ
            if (phase >= 1.0) {
                phase -= phase.toInt().toDouble()
                // Subtle cycle-to-cycle physiological jitter & shimmer prevents metallic buzz
                jitterMul = 1.0 + (rng.nextDouble() - 0.5) * 0.022
                shimmerMul = 1.0 + (rng.nextDouble() - 0.5) * 0.065
                subState = (rng.nextDouble() - 0.5) * 0.04
            }

            // Amplitude envelope: breathy onset -> sustained emotional surge (or trembling sob/catch) -> soft exhale
            val att = smoothStep(0f, attackSec, tSec)
            val rel = 1f - smoothStep((spec.durationSec - releaseSec).coerceAtLeast(attackSec), spec.durationSec, tSec)
            val tremoloPulse = 1.0 - (0.14 * intensity * (0.5 + 0.5 * sin(2.0 * PI * 6.8 * tSec + 1.1)))
            val ampEnv = att * rel * tremoloPulse * shimmerMul

            // Bandlimited Chebyshev harmonic laryngeal stack (single sin/cos per sample, 0 aliasing!)
            val theta = 2.0 * PI * phase
            val cosT = cos(theta)
            val sinT = sin(theta)
            var sPrev2 = 0.0
            var sPrev1 = sinT
            val spectralTilt = 1.48 - 0.68 * intensity
            val maxHarmonic = min(14, (9600.0 / instF0).toInt().coerceAtLeast(2))
            var glottal = sinT * 1.0
            for (h in 2..maxHarmonic) {
                val sCur = 2.0 * cosT * sPrev1 - sPrev2
                sPrev2 = sPrev1
                sPrev1 = sCur
                val weight = exp(-spectralTilt * (h - 1) * 0.34) / sqrt(h.toDouble())
                // Slight natural harmonic phase skew creates warmer female glottal asymmetry
                glottal += sCur * weight * (if ((h and 1) == 0) 0.92 else 1.0)
            }
            glottal = glottal * 0.42 + subState

            // Phased glottal aspiration turbulence (stronger when vocal folds are open + during exhales!)
            val white = rng.nextDouble() * 2.0 - 1.0
            pinkNoise = pinkNoise * 0.72 + white * 0.28
            val glottalOpenMod = 0.58 + 0.42 * sin(theta + 0.4)
            val airBurst = pinkNoise * glottalOpenMod * (0.16 + 0.58 * breathiness + 0.20 * (1f - rel))
            val airShaped = airFilter.process(airBurst)

            // Vocal tract filtering: F1/F2/F3 resonance + chest warmth
            val exc = glottal * (0.55 + 0.45 * intensity) + airShaped * 0.32
            val y1 = f1Filter.process(exc)
            val y2 = f2Filter.process(exc)
            val y3 = f3Filter.process(exc)
            chestLp = chestLp * 0.92 + glottal * 0.08

            val rawVoice = (y1 * 0.54 + y2 * 0.30 + y3 * 0.14 + chestLp * 0.22 + airShaped * 0.36) * ampEnv

            // Soft natural early room reflection (subtle intimate presence)
            val tap1 = delayBuf[(delayHead - delay1Len + delayBuf.size) % delayBuf.size]
            val tap2 = delayBuf[(delayHead - delay2Len + delayBuf.size) % delayBuf.size]
            delayBuf[delayHead] = rawVoice
            delayHead = (delayHead + 1) % delayBuf.size

            val mixed = (rawVoice + tap1 * 0.16 + tap2 * 0.09) * (0.34 + 0.62 * intensity)
            out[i] = tanh(mixed * 1.15).toFloat().coerceIn(-0.98f, 0.98f)
        }
        return out
    }

    fun buildPreEventPhrase(progress: Float, seed: Long): VocalPhraseSpec {
        val u = progress.coerceIn(0f, 1f)
        val rng = Random(seed)
        return VocalPhraseSpec(
            durationSec = 0.75f + rng.nextFloat() * 0.45f,
            baseF0Hz = 198f + 46f * u + (rng.nextFloat() - 0.5f) * 14f,
            peakF0Hz = 228f + 78f * u + rng.nextFloat() * 22f,
            endF0Hz = 178f + 26f * u,
            intensity = (0.26f + 0.42f * u).coerceIn(0.22f, 0.72f),
            breathiness = (0.76f - 0.22f * u).coerceIn(0.45f, 0.85f),
            vowelOpenness = (0.28f + 0.36f * u).coerceIn(0.20f, 0.70f),
            vibratoHz = 4.9f + u * 0.6f,
            vibratoDepthHz = 7f + 7f * u,
            seed = seed
        )
    }

    fun buildPeakClimaxPhrase(elapsedFrac: Float, waveIndex: Int, seed: Long): VocalPhraseSpec {
        val f = elapsedFrac.coerceIn(0f, 1f)
        val rng = Random(seed)
        return when {
            // Initial ecstasy surge & sustained pleasure screams/cries (first ~5.5s)
            f < 0.36f -> {
                val base = 315f + rng.nextFloat() * 65f
                val peak = if (waveIndex == 0) {
                    445f + rng.nextFloat() * 75f
                } else {
                    405f + rng.nextFloat() * 90f
                }
                VocalPhraseSpec(
                    durationSec = if (waveIndex == 0) 1.65f else (1.15f + rng.nextFloat() * 0.70f),
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 250f + rng.nextFloat() * 48f,
                    intensity = (0.86f + rng.nextFloat() * 0.14f).coerceIn(0f, 1f),
                    breathiness = 0.44f + rng.nextFloat() * 0.18f,
                    vowelOpenness = 0.84f + rng.nextFloat() * 0.16f,
                    vibratoHz = 5.4f + rng.nextFloat() * 0.8f,
                    vibratoDepthHz = 16f + rng.nextFloat() * 9f,
                    seed = seed
                )
            }
            // Middle surging climax waves: alternating emotional pleasure cries & deep quivering moans
            f < 0.74f -> {
                val isHighCry = rng.nextFloat() < 0.58f
                val base = if (isHighCry) 275f + rng.nextFloat() * 55f else 225f + rng.nextFloat() * 35f
                val peak = if (isHighCry) 375f + rng.nextFloat() * 85f else 285f + rng.nextFloat() * 50f
                VocalPhraseSpec(
                    durationSec = 0.95f + rng.nextFloat() * 0.75f,
                    baseF0Hz = base,
                    peakF0Hz = peak,
                    endF0Hz = 195f + rng.nextFloat() * 45f,
                    intensity = (if (isHighCry) 0.76f else 0.58f) + rng.nextFloat() * 0.16f,
                    breathiness = 0.52f + rng.nextFloat() * 0.22f,
                    vowelOpenness = if (isHighCry) 0.76f + rng.nextFloat() * 0.22f else 0.52f + rng.nextFloat() * 0.24f,
                    vibratoHz = 5.1f + rng.nextFloat() * 0.7f,
                    vibratoDepthHz = 12f + rng.nextFloat() * 8f,
                    seed = seed
                )
            }
            // Late aftershock moans & breathless tapering gasps
            else -> {
                VocalPhraseSpec(
                    durationSec = 0.75f + rng.nextFloat() * 0.65f,
                    baseF0Hz = 212f + rng.nextFloat() * 32f,
                    peakF0Hz = 248f + rng.nextFloat() * 44f,
                    endF0Hz = 168f + rng.nextFloat() * 24f,
                    intensity = (0.34f + (1f - f) * 0.85f).coerceIn(0.28f, 0.65f),
                    breathiness = 0.70f + rng.nextFloat() * 0.18f,
                    vowelOpenness = 0.40f + rng.nextFloat() * 0.30f,
                    vibratoHz = 4.6f + rng.nextFloat() * 0.6f,
                    vibratoDepthHz = 8f + rng.nextFloat() * 5f,
                    seed = seed
                )
            }
        }
    }

    fun buildPostPeakSighPhrase(sighIndex: Int, seed: Long): VocalPhraseSpec {
        val fade = (1f - sighIndex * 0.18f).coerceIn(0.35f, 1f)
        return VocalPhraseSpec(
            durationSec = 1.15f + (sighIndex.coerceAtMost(3) * 0.15f),
            baseF0Hz = 205f - sighIndex * 7f,
            peakF0Hz = 218f - sighIndex * 8f,
            endF0Hz = 158f,
            intensity = (0.28f * fade).coerceIn(0.14f, 0.34f),
            breathiness = 0.84f,
            vowelOpenness = (0.32f * fade).coerceIn(0.16f, 0.38f),
            vibratoHz = 4.3f,
            vibratoDepthHz = 5f,
            seed = seed
        )
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Lifecycle-safe Android [AudioTrack] streamer driving Blossom's procedural moans, screams in
 * pleasure, and recovery sighs during the climax sequence.
 */
internal class BlossomPeakAudioEngine {

    private val playbackActive = AtomicBoolean(false)
    private val currentTrackRef = AtomicReference<AudioTrack?>(null)
    @Volatile
    private var workerThread: Thread? = null

    fun playPreEventMoans(enabled: Boolean, startMs: Long, durationMs: Long, isStillPreEvent: () -> Boolean) {
        stop()
        if (!enabled) return
        startStreamLoop("blossom_pre_peak_audio", startMs) { rng ->
            while (playbackActive.get() && isStillPreEvent()) {
                val now = System.currentTimeMillis()
                val progress = ((now - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val spec = BlossomVocalSynth.buildPreEventPhrase(progress, rng.nextLong())
                playSynthesizedSamples(BlossomVocalSynth.synthesizePhrase(spec), gain = 0.62f)
                if (!playbackActive.get() || !isStillPreEvent()) break
                val gapMs = ((1f - progress * 0.62f) * (620L + rng.nextInt(480))).toLong().coerceIn(160L, 1050L)
                sleepInterruptibly(gapMs)
            }
        }
    }

    fun playPeakClimax(
        enabled: Boolean,
        startMs: Long,
        endMs: Long,
        isStillPeak: () -> Boolean
    ) {
        stop()
        if (!enabled) return
        val totalDur = (endMs - startMs).coerceAtLeast(1_000L).toFloat()
        startStreamLoop("blossom_peak_climax_audio", startMs xor 0x6A09E667L) { rng ->
            var waveIdx = 0
            while (playbackActive.get() && isStillPeak() && System.currentTimeMillis() < endMs) {
                val now = System.currentTimeMillis()
                val elapsedFrac = ((now - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
                val spec = BlossomVocalSynth.buildPeakClimaxPhrase(elapsedFrac, waveIdx, rng.nextLong())
                val samples = BlossomVocalSynth.synthesizePhrase(spec)
                val gain = if (elapsedFrac < 0.36f) 0.96f else if (elapsedFrac < 0.74f) 0.84f else 0.68f
                playSynthesizedSamples(samples, gain = gain)
                if (!playbackActive.get() || !isStillPeak() || System.currentTimeMillis() >= endMs) break
                val basePause = if (elapsedFrac < 0.36f) 110L else if (elapsedFrac < 0.74f) 180L else 320L
                val jitterPause = rng.nextInt(if (elapsedFrac < 0.5f) 190 else 360).toLong()
                sleepInterruptibly((basePause + jitterPause).coerceAtMost((endMs - System.currentTimeMillis()).coerceAtLeast(0L)))
                waveIdx++
            }
        }
    }

    fun playSingleSigh(enabled: Boolean, sighIndex: Int, seed: Long) {
        if (!enabled) return
        stop()
        startStreamLoop("blossom_sigh_audio", seed) {
            val spec = BlossomVocalSynth.buildPostPeakSighPhrase(sighIndex, seed)
            playSynthesizedSamples(BlossomVocalSynth.synthesizePhrase(spec), gain = 0.55f)
        }
    }

    fun stop() {
        playbackActive.set(false)
        currentTrackRef.getAndSet(null)?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
        }
        workerThread?.let { t ->
            runCatching { t.interrupt() }
        }
        workerThread = null
    }

    fun release() {
        stop()
    }

    private fun startStreamLoop(threadName: String, seed: Long, block: (Random) -> Unit) {
        playbackActive.set(true)
        val thread = Thread(
            {
                val rng = Random(seed)
                try {
                    block(rng)
                } catch (_: InterruptedException) {
                    // Normal cancellation when phase ends or paused
                } catch (_: Exception) {
                    // Safe fallback on restricted audio hardware / Robolectric
                } finally {
                    playbackActive.set(false)
                }
            },
            threadName
        ).apply {
            isDaemon = true
        }
        workerThread = thread
        thread.start()
    }

    private fun playSynthesizedSamples(samples: FloatArray, gain: Float) {
        if (!playbackActive.get() || samples.isEmpty()) return
        val pcm16 = ShortArray(samples.size) { idx ->
            val v = (samples[idx] * gain).coerceIn(-1f, 1f)
            (v * 32767f).toInt().toShort()
        }
        val minBufBytes = AudioTrack.getMinBufferSize(
            BlossomVocalSynth.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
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
        }.getOrNull() ?: return

        currentTrackRef.set(track)
        try {
            track.play()
            val chunkSize = 1024
            var offset = 0
            while (offset < pcm16.size && playbackActive.get()) {
                val count = min(chunkSize, pcm16.size - offset)
                val written = track.write(pcm16, offset, count)
                if (written <= 0) break
                offset += written
            }
        } finally {
            currentTrackRef.compareAndSet(track, null)
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    private fun sleepInterruptibly(ms: Long) {
        if (ms <= 0L) return
        Thread.sleep(ms)
    }
}
