package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Race-free, persistent-stream Android [AudioTrack] engine driving Blossom's vocalizations
 * (synthesized by [BlossomVocalSynth], sequenced with breathing by [BlossomVocalPerformer]):
 *  - Soft `"mm"` hums with quiet nasal breathing when HR > 100 BPM
 *  - Building breathy moans with in-breaths during the 136 -> 152 BPM pre-event
 *  - Gasps, cries and moans with panting, synchronized with the 152 BPM leg-slam climax
 *  - Long breathy sighs during post-climax cooldown
 */
@Suppress("UNUSED_PARAMETER")
internal class BlossomPeakAudioEngine(context: Context? = null) {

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
        startSession("blossom_hum_100_audio", AudioMode.AROUSED_HUM_100, System.nanoTime()) { myGen, track, performer ->
            while (isSessionCurrent(myGen) && shouldKeepPlaying()) {
                val frac = ((getHeartRateBpm() - 100f) / 36f).coerceIn(0f, 1f)
                writeSamplesBlocking(myGen, track, performer.humCycle(frac))
            }
        }
    }

    fun playPreEventMoans(
        enabled: Boolean,
        startMs: Long,
        durationMs: Long,
        getHeartRateBpm: () -> Float = { 142f },
        isStillPreEvent: () -> Boolean
    ) {
        if (!enabled) {
            stop()
            return
        }
        startSession("blossom_pre_peak_audio", AudioMode.PRE_EVENT_136, startMs) { myGen, track, performer ->
            while (isSessionCurrent(myGen) && isStillPreEvent()) {
                val now = System.currentTimeMillis()
                val progress = ((now - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                writeSamplesBlocking(myGen, track, performer.buildupCycle(progress))
            }
        }
    }

    fun playPeakClimax(
        enabled: Boolean,
        startMs: Long,
        endMs: Long,
        getHeartRateBpm: () -> Float = { 152f },
        isStillPeak: () -> Boolean
    ) {
        if (!enabled) {
            stop()
            return
        }
        val totalDur = (endMs - startMs).coerceAtLeast(1_000L).toFloat()
        startSession("blossom_peak_climax_audio", AudioMode.PEAK_CLIMAX_152, startMs xor 0x6A09E667L) { myGen, track, performer ->
            var waveIdx = 0
            while (isSessionCurrent(myGen) && isStillPeak() && System.currentTimeMillis() < endMs) {
                val now = System.currentTimeMillis()
                val elapsedFrac = ((now - startMs).toFloat() / totalDur).coerceIn(0f, 1f)
                // waveIdx == 0 starts immediately when HR hits 152 and the legs slam shut.
                writeSamplesBlocking(myGen, track, performer.climaxCycle(elapsedFrac, waveIdx))
                waveIdx++
            }
        }
    }

    fun playSingleSigh(enabled: Boolean, sighIndex: Int, seed: Long) {
        if (!enabled) return
        startSession("blossom_sigh_audio", AudioMode.POST_SIGH, seed) { myGen, track, performer ->
            writeSamplesBlocking(myGen, track, performer.sigh(sighIndex, seed))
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
        // ~250 ms of headroom so synthesizing the next breath/phrase block never underruns.
        val minBufBytes = max(
            AudioTrack.getMinBufferSize(
                BlossomVocalSynth.SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ),
            BlossomVocalSynth.SAMPLE_RATE_HZ / 2
        )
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
        block: (myGen: Int, track: AudioTrack, performer: BlossomVocalPerformer) -> Unit
    ) {
        val myGen = sessionGen.incrementAndGet()
        activeMode.set(mode)
        releaseCurrentTrack()
        workerThread?.let { t -> runCatching { t.interrupt() } }

        val thread = Thread(
            {
                val performer = BlossomVocalPerformer(Random(seed).nextLong())
                val track = openStreamingTrack() ?: return@Thread
                if (!isSessionCurrent(myGen)) {
                    runCatching { track.release() }
                    return@Thread
                }
                currentTrackRef.set(track)
                try {
                    block(myGen, track, performer)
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

    private fun writeSamplesBlocking(gen: Int, track: AudioTrack, samples: FloatArray) {
        if (!isSessionCurrent(gen) || samples.isEmpty()) return
        val pcm16 = ShortArray(samples.size) { idx ->
            val v = samples[idx].coerceIn(-1f, 1f)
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
}
