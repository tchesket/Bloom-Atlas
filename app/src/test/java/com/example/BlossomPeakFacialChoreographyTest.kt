package com.example

import com.example.ui.components.BlossomPeakFacialChoreography
import com.example.ui.components.PEAK_EPISODE_DURATION_MS
import com.example.ui.components.PEAK_EYELID_CLOSE_DURATION_MS
import com.example.ui.components.VulvaAnatomySceneMesh
import com.example.ui.components.VulvaDeformationState
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class BlossomPeakFacialChoreographyTest {

    @Test
    fun preEventFacialBuildupEvolvesContinuouslyWithoutFreezing() {
        var minMouth = Float.MAX_VALUE
        var maxMouth = Float.MIN_VALUE
        var minBrow = Float.MAX_VALUE
        var maxBrow = -Float.MAX_VALUE
        var maxWarmth = 0f
        var maxNostril = 0f
        var maxDroop = 0f
        var maxStaticSpanSteps = 0
        var currentStaticSteps = 0

        var prev = BlossomPeakFacialChoreography.computePreEventFacialFrame(0f, phaseSeed = 1.1f)
        for (step in 1..240) {
            val u = step / 240f
            val cur = BlossomPeakFacialChoreography.computePreEventFacialFrame(u, phaseSeed = 1.1f)
            if (cur.mouthOpen < minMouth) minMouth = cur.mouthOpen
            if (cur.mouthOpen > maxMouth) maxMouth = cur.mouthOpen
            if (cur.faceBrow < minBrow) minBrow = cur.faceBrow
            if (cur.faceBrow > maxBrow) maxBrow = cur.faceBrow
            if (cur.faceWarmth > maxWarmth) maxWarmth = cur.faceWarmth
            if (cur.nostrilBreath > maxNostril) maxNostril = cur.nostrilBreath
            if (cur.eyeDroop > maxDroop) maxDroop = cur.eyeDroop

            val delta = abs(cur.mouthOpen - prev.mouthOpen) +
                abs(cur.faceBrow - prev.faceBrow) +
                abs(cur.faceWarmth - prev.faceWarmth) +
                abs(cur.nostrilBreath - prev.nostrilBreath)
            if (u > 0.08f && delta < 0.002f) {
                currentStaticSteps++
                if (currentStaticSteps > maxStaticSpanSteps) maxStaticSpanSteps = currentStaticSteps
            } else {
                currentStaticSteps = 0
            }
            prev = cur
        }

        assertTrue("Pre-event mouth should progress from near-closed to parted gasps (min=$minMouth max=$maxMouth)", minMouth < 0.05f && maxMouth > 0.36f)
        assertTrue("Pre-event brow should alternate knit & raised arch (min=$minBrow max=$maxBrow)", minBrow < -0.25f && maxBrow > 0.30f)
        assertTrue("Pre-event warmth should build visibly (max=$maxWarmth)", maxWarmth > 0.45f)
        assertTrue("Pre-event nostril flare should breathe visibly (max=$maxNostril)", maxNostril > 0.60f)
        assertTrue("Pre-event heavy-lidded droop should remain subtle (max=$maxDroop)", maxDroop in 0.16f..0.34f)
        assertTrue("Pre-event facial channels must not freeze (maxStaticSpanSteps=$maxStaticSpanSteps)", maxStaticSpanSteps <= 3)
    }

    @Test
    fun mainPeakMouthBeatsModulateWidelyWithoutLockingWideOpen() {
        for (seed in 1..30) {
            val beats = BlossomPeakFacialChoreography.buildMainPeakMouthBeats(
                rng = Random(seed * 3571),
                totalDurationMs = PEAK_EPISODE_DURATION_MS
            )
            assertTrue("Seed $seed: should schedule rich multi-wave mouth beats (got ${beats.size})", beats.size >= 22)

            val minOpen = beats.minOf { it.targetOpen }
            val maxOpen = beats.maxOf { it.targetOpen }
            val maxHold = beats.maxOf { it.holdMs }
            val totalMs = beats.sumOf { it.moveMs.toLong() + it.holdMs }

            assertTrue("Seed $seed: mouth must draw in / partly close during valleys (minOpen=$minOpen)", minOpen <= 0.22f)
            assertTrue("Seed $seed: mouth must hit full open gasp peaks (maxOpen=$maxOpen)", maxOpen >= 0.80f)
            assertTrue("Seed $seed: mouth must never freeze in long static holds (maxHold=$maxHold)", maxHold <= 180L)
            assertTrue("Seed $seed: mouth schedule should span nearly full 16s window ($totalMs ms)", totalMs in 14_500L..PEAK_EPISODE_DURATION_MS)

            // Verify no consecutive plateau stuck above 0.62 for > 2 beats in a row
            var wideStreak = 0
            var maxWideStreak = 0
            for (b in beats) {
                if (b.targetOpen > 0.62f) {
                    wideStreak++
                    if (wideStreak > maxWideStreak) maxWideStreak = wideStreak
                } else {
                    wideStreak = 0
                }
            }
            assertTrue("Seed $seed: mouth must not stall wide-open for extended streaks (maxWideStreak=$maxWideStreak)", maxWideStreak <= 2)
        }
    }

    @Test
    fun mainPeakExpressionBeatsEvolveContinuouslyAcrossInitialHoldAndMainWaves() {
        for (seed in 1..30) {
            val beats = BlossomPeakFacialChoreography.buildMainPeakExpressionBeats(
                rng = Random(seed * 5381),
                totalDurationMs = PEAK_EPISODE_DURATION_MS
            )
            assertTrue("Seed $seed: should schedule frequent expression shifts (got ${beats.size})", beats.size >= 18)

            var elapsed = 0L
            var beatsInsideInitial4s = 0
            for (i in beats.indices) {
                val b = beats[i]
                if (i > 0) {
                    assertNotEquals(
                        "Seed $seed beat $i: consecutive beats must not repeat the same expression archetype",
                        beats[i - 1].archetype,
                        b.archetype
                    )
                }
                assertTrue("Seed $seed beat $i: expression hold must stay brief (got ${b.holdMs})", b.holdMs <= 180L)
                if (elapsed < PEAK_EYELID_CLOSE_DURATION_MS) beatsInsideInitial4s++
                elapsed += maxOf(b.browMs, b.warmthMs, b.lipSoftMs, b.nostrilMs).toLong() + b.holdMs
            }

            assertTrue(
                "Seed $seed: face must shift expressions repeatedly even during initial 4s eye closure (got $beatsInsideInitial4s)",
                beatsInsideInitial4s >= 5
            )
            assertTrue("Seed $seed: brows must furrow deeply on surges", beats.minOf { it.faceBrow } <= -0.55f)
            assertTrue("Seed $seed: brows must arch high on vulnerable waves", beats.maxOf { it.faceBrow } >= 0.55f)
            assertTrue("Seed $seed: warmth must modulate dynamically", beats.maxOf { it.faceWarmth } - beats.minOf { it.faceWarmth } >= 0.45f)
        }
    }

    @Test
    fun mainPeakEyeMoodModulatesDroopAndGazeBetweenBlinks() {
        for (seed in 1..20) {
            val beats = BlossomPeakFacialChoreography.buildMainPeakEyeMoodBeats(
                rng = Random(seed * 9137),
                initialHoldMs = PEAK_EYELID_CLOSE_DURATION_MS,
                totalDurationMs = PEAK_EPISODE_DURATION_MS
            )
            assertTrue("Seed $seed: should schedule varied post-hold eye mood shifts (got ${beats.size})", beats.size >= 12)
            val postHold = beats.drop(1)
            assertTrue("Seed $seed: post-hold droop should vary from bright wide to dreamy heavy-lidded", postHold.maxOf { it.eyeDroop } - postHold.minOf { it.eyeDroop } >= 0.18f)
            assertTrue("Seed $seed: post-hold gazeY should shift expressively", postHold.maxOf { it.gazeY } - postHold.minOf { it.gazeY } >= 0.30f)
        }
    }

    @Test
    fun v84FaceBrowAndWarmthMorphsRestoreBitIdenticallyAtRest() {
        val scene = VulvaAnatomySceneMesh(includeLithotomyBody = true)
        val restHead = scene.blossomHeadMesh.vertexData.copyOf()

        // Exercise intense furrowed brow + cheek warmth + mouth open
        scene.update(
            VulvaDeformationState(
                faceBrow = -0.85f,
                faceWarmth = 0.90f,
                faceLipSoft = 0.65f,
                nostrilBreath = 0.85f,
                mouthOpen = 0.72f
            ),
            includeLithotomyBody = true
        )
        var maxDelta = 0f
        for (i in restHead.indices) {
            val d = abs(scene.blossomHeadMesh.vertexData[i] - restHead[i])
            if (d > maxDelta) maxDelta = d
        }
        assertTrue("Active peak facial morphs must visibly deform head vertices (maxDelta=$maxDelta)", maxDelta > 0.02f)

        // Return to rest -> must restore bit-identically
        scene.update(VulvaDeformationState(), includeLithotomyBody = true)
        assertTrue("Head mesh must restore bit-identically when facial expression channels return to 0", restHead.contentEquals(scene.blossomHeadMesh.vertexData))
    }
}
// AI Studio sync refresh 2026-12-22
