package com.example.ui.components

import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Selectable recorded voice sets: [assetDir] supplies hums, build-up moans and post-climax sighs,
 * [climaxAssetDir] supplies the climax phase (leg-slam through come-down).
 */
internal enum class BlossomVoiceClipSet(val assetDir: String, val climaxAssetDir: String, val label: String) {
    /** Default: voice actress Jackie Calistahhh (CC BY 4.0, see assets/blossom_voice/CREDITS.txt). */
    STUDIO("blossom_voice", "blossom_voice", "Voice by Jackie Calistahhh"),
    /** Optional alternative: CC0 recordings (see assets/blossom_voice_alt/CREDITS.txt). */
    ALT("blossom_voice_alt", "blossom_voice_alt", "Voice: Alt (CC0)"),
    /** Mix: the Alt (CC0) voice outside the climax, the Studio voice for the climax. */
    MIX("blossom_voice_alt", "blossom_voice", "Voice: Mix (Alt + Jackie Calistahhh)");

    /** Next set for the settings chip: Studio -> Alt -> Mix -> Studio. */
    fun next(): BlossomVoiceClipSet = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromOrdinal(ordinal: Int): BlossomVoiceClipSet = entries.getOrElse(ordinal) { STUDIO }
    }
}

/**
 * Recorded voice clips for Blossom's vocalizations, loaded from an asset folder such as
 * `assets/blossom_voice/` (see [BlossomVoiceClipSet]).
 *
 * `manifest.tsv` lists one clip per line: `file<TAB>category<TAB>intensity` where category is one of
 * [BlossomVoiceClipLibrary.Category] and intensity is 0..1 within that category. Clips are 16-bit PCM
 * mono WAV at [SAMPLE_RATE_HZ], already trimmed and loudness-matched; lines starting with `#` are
 * comments. If the folder or manifest is missing, [load] returns null and the engine falls back to
 * the built-in synthesizer.
 */
internal class BlossomVoiceClipLibrary private constructor(
    val clips: Map<Category, List<Clip>>
) {
    enum class Category {
        /** Closed-mouth "mm" hums. */
        HUM,
        /** Quiet, low-arousal moans. */
        SOFT,
        /** Fuller moans for the build-up. */
        MEDIUM,
        /** Loud, high single moans/cries. */
        INTENSE,
        /** Multi-second climax sequences. */
        CLIMAX,
        /** Coming down, sighs and afterglow. */
        AFTER
    }

    class Clip(val name: String, val category: Category, val intensity: Float, val samples: FloatArray)

    fun pool(category: Category): List<Clip> = clips[category].orEmpty()

    companion object {
        const val SAMPLE_RATE_HZ = 24_000

        /** Loads the clips in [assetDir] through [open] (asset-relative path -> stream, or null if missing). */
        fun load(assetDir: String, open: (String) -> InputStream?): BlossomVoiceClipLibrary? {
            val manifest = runCatching { open("$assetDir/manifest.tsv")?.use { it.readBytes().decodeToString() } }
                .getOrNull() ?: return null
            val byCategory = HashMap<Category, MutableList<Clip>>()
            for (raw in manifest.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val cols = line.split('\t')
                if (cols.size < 3) continue
                val category = runCatching { Category.valueOf(cols[1].trim()) }.getOrNull() ?: continue
                val intensity = cols[2].trim().toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.5f
                val samples = runCatching { open("$assetDir/${cols[0].trim()}")?.use { decodeWavMono16(it.readBytes()) } }
                    .getOrNull() ?: continue
                if (samples.isEmpty()) continue
                byCategory.getOrPut(category) { ArrayList() }.add(Clip(cols[0].trim(), category, intensity, samples))
            }
            if (byCategory.values.sumOf { it.size } == 0) return null
            return BlossomVoiceClipLibrary(byCategory.mapValues { (_, v) -> v.sortedBy { it.intensity } })
        }

        /** Minimal RIFF/WAVE reader for 16-bit PCM mono at [SAMPLE_RATE_HZ]; returns empty on anything else. */
        fun decodeWavMono16(bytes: ByteArray): FloatArray {
            fun u16(o: Int) = (bytes[o].toInt() and 0xFF) or ((bytes[o + 1].toInt() and 0xFF) shl 8)
            fun u32(o: Int) = u16(o) or (u16(o + 2) shl 16)
            if (bytes.size < 12 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) return FloatArray(0)
            var pos = 12
            var channels = 0
            var rate = 0
            var bits = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val size = u32(pos + 4)
                val body = pos + 8
                if (id == "fmt " && body + 16 <= bytes.size) {
                    if (u16(body) != 1) return FloatArray(0)
                    channels = u16(body + 2)
                    rate = u32(body + 4)
                    bits = u16(body + 14)
                } else if (id == "data") {
                    if (channels != 1 || bits != 16 || rate != SAMPLE_RATE_HZ) return FloatArray(0)
                    val n = min(size, bytes.size - body) / 2
                    return FloatArray(n) { i ->
                        val v = (u16(body + i * 2) shl 16) shr 16
                        v / 32768f
                    }
                }
                pos = body + size + (size and 1)
            }
            return FloatArray(0)
        }
    }
}

/**
 * Sequences recorded clips into blocks of PCM for each vocal phase, mirroring the synthesizer's timeline:
 * hums when HR > 100, build-up moans during the 8 s pre-event, climax sequences and cries for the
 * 16 s peak, then a come-down and sighs. Each pool is drawn from a shuffle bag so clips don't repeat
 * back to back, with a tiny playback-rate variation (±1.5%) so repeats are less recognizable.
 */
internal class BlossomVoiceClipPerformer(
    private val library: BlossomVoiceClipLibrary,
    seed: Long,
    /** Library for the climax phase; defaults to [library] (see [BlossomVoiceClipSet.MIX]). */
    private val climaxLibrary: BlossomVoiceClipLibrary = library
) {
    private val rng = Random(seed)
    private val sr = BlossomVoiceClipLibrary.SAMPLE_RATE_HZ
    private val bags = HashMap<Pair<BlossomVoiceClipLibrary, BlossomVoiceClipLibrary.Category>, ArrayDeque<BlossomVoiceClipLibrary.Clip>>()
    private var lastClip: BlossomVoiceClipLibrary.Clip? = null
    private var cameDown = false
    /** Library the current phase draws from (switched to [climaxLibrary] inside [climaxCycle]). */
    private var active: BlossomVoiceClipLibrary = library

    private fun pick(category: BlossomVoiceClipLibrary.Category): BlossomVoiceClipLibrary.Clip? {
        val pool = active.pool(category)
        if (pool.isEmpty()) return null
        val bag = bags.getOrPut(active to category) { ArrayDeque() }
        if (bag.isEmpty()) {
            val shuffled = pool.shuffled(rng).toMutableList()
            if (shuffled.size > 1 && shuffled.first() === lastClip) shuffled.add(shuffled.removeAt(0))
            bag.addAll(shuffled)
        }
        return bag.removeFirst().also { lastClip = it }
    }

    /** First non-empty pool among [order]. */
    private fun pickAny(vararg order: BlossomVoiceClipLibrary.Category): BlossomVoiceClipLibrary.Clip? {
        for (c in order) pick(c)?.let { return it }
        return null
    }

    private fun render(clip: BlossomVoiceClipLibrary.Clip?, gain: Float, gapSec: Float): FloatArray {
        val gap = max(0, (gapSec * sr).toInt())
        if (clip == null) return FloatArray(gap)
        val rate = 1.0 + (rng.nextDouble() - 0.5) * 0.03
        val src = clip.samples
        val n = max(1, (src.size / rate).toInt())
        val out = FloatArray(n + gap)
        for (i in 0 until n) {
            val p = i * rate
            val k = p.toInt()
            if (k >= src.size - 1) {
                out[i] = src[src.size - 1] * gain
                continue
            }
            val f = (p - k).toFloat()
            out[i] = (src[k] + (src[k + 1] - src[k]) * f) * gain
        }
        for (i in 0 until n) out[i] = out[i].coerceIn(-0.98f, 0.98f)
        return out
    }

    private fun between(a: Float, b: Float) = a + (b - a) * rng.nextFloat()

    /** Soft hum or quiet moan, then a resting pause (shorter as HR rises). */
    fun humCycle(hrFractionOver100: Float): FloatArray {
        active = library
        val u = hrFractionOver100.coerceIn(0f, 1f)
        val clip = if (rng.nextFloat() < 0.65f - 0.35f * u) {
            pickAny(BlossomVoiceClipLibrary.Category.HUM, BlossomVoiceClipLibrary.Category.SOFT)
        } else {
            pickAny(BlossomVoiceClipLibrary.Category.SOFT, BlossomVoiceClipLibrary.Category.HUM)
        }
        cameDown = false
        return render(clip, gain = 0.50f + 0.20f * u, gapSec = (1f - 0.45f * u) * between(1.4f, 2.8f))
    }

    /** Build-up moans: soft -> medium -> intense as progress goes 0 -> 1, with shrinking pauses. */
    fun buildupCycle(progress: Float): FloatArray {
        active = library
        val p = progress.coerceIn(0f, 1f)
        val roll = rng.nextFloat()
        val clip = when {
            p < 0.25f -> if (roll < 0.6f) pickAny(BlossomVoiceClipLibrary.Category.SOFT, BlossomVoiceClipLibrary.Category.MEDIUM)
            else pickAny(BlossomVoiceClipLibrary.Category.MEDIUM, BlossomVoiceClipLibrary.Category.SOFT)
            p < 0.7f -> if (roll < 0.8f) pickAny(BlossomVoiceClipLibrary.Category.MEDIUM, BlossomVoiceClipLibrary.Category.SOFT)
            else pickAny(BlossomVoiceClipLibrary.Category.INTENSE, BlossomVoiceClipLibrary.Category.MEDIUM)
            else -> if (roll < 0.55f) pickAny(BlossomVoiceClipLibrary.Category.INTENSE, BlossomVoiceClipLibrary.Category.MEDIUM)
            else pickAny(BlossomVoiceClipLibrary.Category.MEDIUM, BlossomVoiceClipLibrary.Category.INTENSE)
        }
        cameDown = false
        return render(clip, gain = 0.72f + 0.26f * p, gapSec = (1f - 0.7f * p) * between(0.25f, 0.65f))
    }

    /**
     * Climax: opens on a full climax sequence at the leg-slam (wave 0), keeps cries and sequences
     * coming with short breaths in the first half, eases into single moans, then comes down.
     */
    fun climaxCycle(elapsedFrac: Float, waveIndex: Int): FloatArray {
        active = climaxLibrary
        val f = elapsedFrac.coerceIn(0f, 1f)
        return when {
            waveIndex == 0 -> {
                cameDown = false
                render(
                    pickAny(BlossomVoiceClipLibrary.Category.CLIMAX, BlossomVoiceClipLibrary.Category.INTENSE),
                    gain = 1f,
                    gapSec = between(0.10f, 0.25f)
                )
            }
            f < 0.5f -> render(
                if (rng.nextFloat() < 0.4f) pickAny(BlossomVoiceClipLibrary.Category.CLIMAX, BlossomVoiceClipLibrary.Category.INTENSE)
                else pickAny(BlossomVoiceClipLibrary.Category.INTENSE, BlossomVoiceClipLibrary.Category.CLIMAX),
                gain = 0.95f,
                gapSec = between(0.12f, 0.35f)
            )
            f < 0.72f -> render(
                if (rng.nextFloat() < 0.55f) pickAny(BlossomVoiceClipLibrary.Category.INTENSE, BlossomVoiceClipLibrary.Category.MEDIUM)
                else pickAny(BlossomVoiceClipLibrary.Category.MEDIUM, BlossomVoiceClipLibrary.Category.INTENSE),
                gain = 0.85f,
                gapSec = between(0.3f, 0.6f)
            )
            !cameDown -> {
                cameDown = true
                render(
                    pickAny(BlossomVoiceClipLibrary.Category.AFTER, BlossomVoiceClipLibrary.Category.SOFT),
                    gain = 0.8f,
                    gapSec = between(0.6f, 1.0f)
                )
            }
            else -> render(
                pickAny(BlossomVoiceClipLibrary.Category.SOFT, BlossomVoiceClipLibrary.Category.AFTER),
                gain = (0.75f - (f - 0.72f)).coerceAtLeast(0.5f),
                gapSec = between(0.8f, 1.4f)
            )
        }
    }

    /** Post-climax sigh, quieter with each repetition. */
    fun sigh(sighIndex: Int): FloatArray {
        active = library
        val gain = (0.72f - 0.08f * sighIndex).coerceAtLeast(0.45f)
        return render(pickAny(BlossomVoiceClipLibrary.Category.AFTER, BlossomVoiceClipLibrary.Category.SOFT), gain, 0f)
    }
}
// AI Studio sync refresh 2026-12-22
