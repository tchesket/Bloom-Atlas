package com.example

import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.BlossomVoiceClipLibrary
import com.example.ui.components.BlossomVoiceClipLibrary.Category
import com.example.ui.components.BlossomVoiceClipPerformer
import com.example.ui.components.BlossomVoiceClipSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class BlossomVoiceClipsTest {

    private val assetsRoot: File = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .firstOrNull { it.isDirectory } ?: File("src/main/assets")

    private fun load(set: BlossomVoiceClipSet): BlossomVoiceClipLibrary? =
        BlossomVoiceClipLibrary.load(set.assetDir) { path -> File(assetsRoot, path).takeIf { it.isFile }?.inputStream() }

    private fun manifestEntries(set: BlossomVoiceClipSet): Int =
        File(assetsRoot, "${set.assetDir}/manifest.tsv").readLines().count { it.isNotBlank() && !it.startsWith("#") }

    private fun assertPlayable(label: String, samples: FloatArray) {
        assertTrue("$label must not be empty", samples.isNotEmpty())
        var peak = 0f
        for (v in samples) {
            assertTrue("$label sample must be finite", v.isFinite())
            peak = maxOf(peak, abs(v))
        }
        assertTrue("$label must be audible ($peak)", peak > 0.02f)
        assertTrue("$label must not clip ($peak)", peak < 0.99f)
    }

    @Test
    fun studioSetIsDefaultAndCoversEveryPhase() {
        assertEquals(BlossomVoiceClipSet.STUDIO, BlossomViewportSessionState().voiceClipSet)
        val lib = load(BlossomVoiceClipSet.STUDIO)
        assertNotNull("Studio voice clips must load from assets/${BlossomVoiceClipSet.STUDIO.assetDir}", lib)
        lib!!
        for (c in Category.entries) {
            assertTrue("Studio set needs $c clips", lib.pool(c).isNotEmpty())
        }
        assertEquals("every manifest entry must decode", manifestEntries(BlossomVoiceClipSet.STUDIO), lib.clips.values.sumOf { it.size })
        lib.clips.values.flatten().forEach { assertPlayable(it.name, it.samples) }
    }

    @Test
    fun studioSetIsCredited() {
        val credits = File(assetsRoot, "${BlossomVoiceClipSet.STUDIO.assetDir}/CREDITS.txt")
        assertTrue("Studio set must ship its CREDITS.txt", credits.isFile)
        val text = credits.readText()
        assertTrue(text.contains("Jackie Calistahhh") && text.contains("creativecommons.org/licenses/by/4.0"))
        assertTrue(BlossomVoiceClipSet.STUDIO.label.contains("Jackie Calistahhh"))
    }

    @Test
    fun altSetLoadsAndFallsBackForMissingCategories() {
        val lib = load(BlossomVoiceClipSet.ALT)
        assertNotNull("Alt voice clips must load", lib)
        lib!!
        assertEquals(manifestEntries(BlossomVoiceClipSet.ALT), lib.clips.values.sumOf { it.size })
        assertTrue(lib.pool(Category.MEDIUM).isNotEmpty() && lib.pool(Category.INTENSE).isNotEmpty())
        // Alt has no hums or sighs: the performer must fall back to other moans rather than go silent.
        val performer = BlossomVoiceClipPerformer(lib, seed = 5L)
        assertPlayable("alt hum", performer.humCycle(0.3f))
        assertPlayable("alt sigh", performer.sigh(0))
        assertTrue(File(assetsRoot, "${BlossomVoiceClipSet.ALT.assetDir}/CREDITS.txt").isFile)
    }

    @Test
    fun performerCyclesFollowTheTimeline() {
        val lib = load(BlossomVoiceClipSet.STUDIO)!!
        val sr = BlossomVoiceClipLibrary.SAMPLE_RATE_HZ
        val performer = BlossomVoiceClipPerformer(lib, seed = 11L)
        repeat(4) { assertPlayable("hum $it", performer.humCycle(0.5f)) }
        repeat(6) { assertPlayable("buildup $it", performer.buildupCycle(it / 5f)) }
        val opening = performer.climaxCycle(0f, 0)
        assertPlayable("climax opening", opening)
        assertTrue("leg-slam opens on a multi-second climax sequence (${opening.size / sr.toFloat()} s)", opening.size > sr)
        for (k in 1..10) assertPlayable("climax $k", performer.climaxCycle(k / 10f, k))
        repeat(3) { assertPlayable("sigh $it", performer.sigh(it)) }
    }

    @Test
    fun mixSetUsesAltOutsideClimaxAndStudioForClimax() {
        assertEquals(BlossomVoiceClipSet.ALT.assetDir, BlossomVoiceClipSet.MIX.assetDir)
        assertEquals(BlossomVoiceClipSet.STUDIO.assetDir, BlossomVoiceClipSet.MIX.climaxAssetDir)
        assertEquals(BlossomVoiceClipSet.ALT, BlossomVoiceClipSet.STUDIO.next())
        assertEquals(BlossomVoiceClipSet.MIX, BlossomVoiceClipSet.ALT.next())
        assertEquals(BlossomVoiceClipSet.STUDIO, BlossomVoiceClipSet.MIX.next())

        val alt = load(BlossomVoiceClipSet.ALT)!!
        val studio = load(BlossomVoiceClipSet.STUDIO)!!
        val performer = BlossomVoiceClipPerformer(alt, seed = 21L, climaxLibrary = studio)
        val studioClimaxMax = studio.pool(Category.CLIMAX).maxOf { it.samples.size }
        assertPlayable("mix hum", performer.humCycle(0.4f))
        assertPlayable("mix buildup", performer.buildupCycle(0.5f))
        val opening = performer.climaxCycle(0f, 0)
        assertPlayable("mix climax opening", opening)
        // The opening draws on the Studio climax pool (allowing for +-1.5% rate and a short gap).
        assertTrue("mix climax opening should come from the Studio set", opening.size <= studioClimaxMax * 1.02 + BlossomVoiceClipLibrary.SAMPLE_RATE_HZ / 3)
        assertPlayable("mix sigh", performer.sigh(0))
    }

    @Test
    fun missingAssetsReturnNullForSynthFallback() {
        assertEquals(null, BlossomVoiceClipLibrary.load("does_not_exist") { null })
    }
}
// AI Studio sync refresh 2026-12-22
