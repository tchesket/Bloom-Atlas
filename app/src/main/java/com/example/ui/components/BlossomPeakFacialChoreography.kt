package com.example.ui.components

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Multi-wave facial expression choreography for Blossom's peak-event sequence:
 *  - Phase 1 (8s Pre-Event): progressive breathy lip parting, alternating brow tension/lift,
 *    building cheek warmth, alar nostril flare, subtle heavy-lidded droop & longing gaze drift.
 *  - Phase 2 (16s Main Peak): continuously evolving mouth/jaw gasp-and-draw-in waves (eliminating
 *    the static wide-open plateau), staggered brow/cheek/lip/nostril micro-expression cycles active
 *    even during the initial 4-second closed-eye crest, and dreamy heavy-lidded aperture + gaze
 *    modulation between post-hold blinks.
 */
internal object BlossomPeakFacialChoreography {

    private const val TAU = (2.0 * PI).toFloat()

    internal data class PreEventFacialFrame(
        val mouthOpen: Float,
        val faceBrow: Float,
        val faceWarmth: Float,
        val faceLipSoft: Float,
        val nostrilBreath: Float,
        val eyeDroop: Float,
        val gazeX: Float,
        val gazeY: Float
    )

    internal data class PeakMouthBeat(
        val targetOpen: Float,
        val moveMs: Int,
        val holdMs: Long
    )

    internal enum class PeakExprArchetype {
        FURROW_SURGE,
        VULNERABLE_ARCH,
        MELTED_RELEASE,
        QUIVER_SQUINT,
        BREATHLESS_CATCH
    }

    internal data class PeakExpressionBeat(
        val archetype: PeakExprArchetype,
        val faceBrow: Float,
        val faceWarmth: Float,
        val faceLipSoft: Float,
        val nostrilBreath: Float,
        val browMs: Int,
        val warmthMs: Int,
        val lipSoftMs: Int,
        val nostrilMs: Int,
        val holdMs: Long
    )

    internal data class PeakEyeMoodBeat(
        val eyeDroop: Float,
        val gazeX: Float,
        val gazeY: Float,
        val droopMs: Int,
        val gazeMs: Int,
        val holdMs: Long
    )

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Evaluates a smooth, continuously moving facial buildup frame across the 8-second pre-event
     * (`u in 0f..1f`). Overlapping incommensurate breath/tension harmonics prevent static plateaus
     * or mechanical looping while ramping naturally into the main peak's opening gasp.
     */
    internal fun computePreEventFacialFrame(
        u: Float,
        phaseSeed: Float = 0f
    ): PreEventFacialFrame {
        val t = u.coerceIn(0f, 1f)
        val env = smoothStep(0.03f, 0.32f, t)
        val lateRamp = smoothStep(0.45f, 0.96f, t)

        // Accelerating breath cycles across the 8 seconds (~4.8 breaths, quickening near t = 1)
        val breathPhase = TAU * (3.2f * t + 1.45f * t * t) + phaseSeed
        val breathWave = 0.5f + 0.5f * sin(breathPhase)
        val breathSharp = breathWave * breathWave

        // Mouth: soft parted breaths early -> rising irregular gasps that open and partly close
        val mouthFloor = 0.03f + 0.14f * lateRamp
        val mouthAmp = (0.09f + 0.29f * lateRamp) * (0.72f + 0.28f * sin(TAU * 1.35f * t + phaseSeed * 1.7f))
        val mouthOpen = ((mouthFloor + mouthAmp * breathSharp) * env).coerceIn(0f, 0.54f)

        // Brow: alternates between knitted concentration (-0.52) and expectant vulnerable arch (+0.58)
        val browWave = sin(TAU * 2.15f * t + phaseSeed * 0.9f) * 0.68f +
            cos(TAU * 3.70f * t - phaseSeed * 1.3f) * 0.32f
        val browBias = -0.10f * smoothStep(0.20f, 0.70f, t) + 0.22f * smoothStep(0.74f, 1.0f, t)
        val faceBrow = ((browWave * (0.34f + 0.34f * t) + browBias) * env).coerceIn(-0.62f, 0.66f)

        // Cheek/lower-lid warmth & tension pulses out-of-phase with brow so face feels alive
        val warmthWave = 0.5f + 0.5f * sin(TAU * 2.65f * t + 1.15f + phaseSeed * 0.6f)
        val faceWarmth = ((0.14f + 0.28f * t + 0.30f * warmthWave) * env).coerceIn(0f, 0.72f)

        // Lower-lip breath softness peaks on the gentler exhale troughs
        val lipWave = 0.5f + 0.5f * cos(breathPhase - 0.55f)
        val faceLipSoft = ((0.12f + 0.44f * lipWave * (0.65f + 0.35f * t)) * env).coerceIn(0f, 0.66f)

        // Nostril alar flare tracks hurried pre-event inhales
        val nostrilWave = 0.5f + 0.5f * sin(breathPhase + 0.42f)
        val nostrilBreath = ((0.14f + 0.30f * t + 0.48f * nostrilWave) * env).coerceIn(0f, 0.92f)

        // Dreamy heavy-lidded anticipation that gently rises and softens (never locks shut)
        val droopWave = 0.5f + 0.5f * sin(TAU * 1.85f * t + 0.7f + phaseSeed)
        val eyeDroop = ((0.05f + 0.14f * lateRamp + 0.13f * droopWave) * env).coerceIn(0f, 0.32f)

        // Soft upward longing gaze + gentle lateral drift
        val gazeX = (sin(TAU * 1.25f * t + phaseSeed * 1.4f) * (0.14f + 0.14f * t) * env).coerceIn(-0.34f, 0.34f)
        val gazeY = ((0.08f + 0.22f * lateRamp + 0.12f * sin(TAU * 1.95f * t + 0.5f)) * env).coerceIn(-0.10f, 0.42f)

        return PreEventFacialFrame(
            mouthOpen = mouthOpen,
            faceBrow = faceBrow,
            faceWarmth = faceWarmth,
            faceLipSoft = faceLipSoft,
            nostrilBreath = nostrilBreath,
            eyeDroop = eyeDroop,
            gazeX = gazeX,
            gazeY = gazeY
        )
    }

    /**
     * Generates an organic multi-wave mouth choreography across the 16-second main peak.
     * Alternates wide gasped peaks (`0.72..0.96`), breathable half-closed/pursed valleys (`0.08..0.32`),
     * and expressive mid-moan openings (`0.40..0.66`) with brief crests (`<= 165ms`) so the mouth
     * never freezes wide open for multiple seconds.
     */
    internal fun buildMainPeakMouthBeats(
        rng: Random,
        totalDurationMs: Long
    ): List<PeakMouthBeat> {
        if (totalDurationMs < 400L) return emptyList()
        val beats = ArrayList<PeakMouthBeat>(34)

        // Beat 0: Immediate opening gasp into the peak onset (brief crest, then immediately breathes)
        val onsetTarget = 0.84f + rng.nextFloat() * 0.12f
        val onsetMove = 260 + rng.nextInt(80)
        val onsetHold = (110 + rng.nextInt(55)).toLong()
        beats.add(PeakMouthBeat(targetOpen = onsetTarget, moveMs = onsetMove, holdMs = onsetHold))

        var elapsed = onsetMove + onsetHold
        var lastOpen = onsetTarget
        var wideStreak = 1
        // Cycle phase: 0 = draw-in / partial close valley, 1 = surge gasp, 2 = mid breath/moan
        var phase = 0

        while (elapsed < totalDurationMs - 260L && beats.size < 42) {
            val remaining = totalDurationMs - elapsed
            val frac = (elapsed.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)

            val rawTarget = when {
                frac >= 0.86f -> {
                    // Late afterglow taper: gentle parted exhale waves softening toward closed
                    if (lastOpen > 0.30f) {
                        0.08f + rng.nextFloat() * 0.14f
                    } else {
                        0.26f + rng.nextFloat() * 0.18f
                    }
                }
                phase == 0 || wideStreak >= 2 -> {
                    // Breathless draw-in / near-closed clench / soft lip press valley
                    if (rng.nextFloat() < 0.38f) {
                        0.06f + rng.nextFloat() * 0.11f // tense near-closed bite/clench
                    } else {
                        0.16f + rng.nextFloat() * 0.17f // shallow parted draw-in
                    }
                }
                phase == 1 -> {
                    // Intense open gasp surge
                    0.72f + rng.nextFloat() * 0.24f
                }
                else -> {
                    // Expressive mid-open moan/exhale swell (distinctly below wide-open gasp)
                    0.36f + rng.nextFloat() * 0.22f
                }
            }

            // Guarantee visible contrast from the previous beat so the mouth never stalls
            val target = if (abs(rawTarget - lastOpen) < 0.22f) {
                if (lastOpen > 0.50f) (0.14f + rng.nextFloat() * 0.18f)
                else (0.64f + rng.nextFloat() * 0.26f)
            } else {
                rawTarget
            }.coerceIn(0.05f, 0.96f)

            val baseMove = when {
                frac >= 0.86f -> 380 + rng.nextInt(180)
                target > 0.70f -> 260 + rng.nextInt(180)
                target < 0.28f -> 250 + rng.nextInt(170)
                else -> 300 + rng.nextInt(190)
            }
            val moveMs = baseMove.coerceAtMost(remaining.toInt().coerceAtLeast(140))
            val holdMs = if (rng.nextFloat() < 0.38f && remaining - moveMs > 180L) {
                (65 + rng.nextInt(100)).toLong() // max 164ms brief expressive catch
            } else {
                0L
            }

            beats.add(PeakMouthBeat(targetOpen = target, moveMs = moveMs, holdMs = holdMs))
            elapsed += moveMs + holdMs
            lastOpen = target
            wideStreak = if (target > 0.62f) wideStreak + 1 else 0

            // Varied organic transitions (never locking wide open)
            phase = when {
                wideStreak >= 2 -> 0
                phase == 0 -> if (rng.nextFloat() < 0.68f) 1 else 2
                phase == 1 -> if (rng.nextFloat() < 0.72f) 0 else 2
                else -> if (rng.nextFloat() < 0.56f) 1 else 0
            }
        }
        return beats
    }

    /**
     * Generates continuously shifting brow, cheek-squint warmth, lip-softness, and nostril flare
     * beats across the full 16-second main peak (including the initial 4-second closed-eye crest).
     * Never repeats the same archetype consecutively and staggers muscle durations so the face
     * evolves fluidly every ~0.45–0.90s.
     */
    internal fun buildMainPeakExpressionBeats(
        rng: Random,
        totalDurationMs: Long
    ): List<PeakExpressionBeat> {
        if (totalDurationMs < 400L) return emptyList()
        val beats = ArrayList<PeakExpressionBeat>(32)
        var elapsed = 0L
        var prevArchetype: PeakExprArchetype? = null

        val allArchetypes = PeakExprArchetype.entries
        while (elapsed < totalDurationMs - 280L && beats.size < 36) {
            val remaining = totalDurationMs - elapsed
            val frac = (elapsed.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)

            val archetype = when {
                beats.isEmpty() -> PeakExprArchetype.FURROW_SURGE
                beats.size == 1 -> PeakExprArchetype.VULNERABLE_ARCH
                frac >= 0.85f -> {
                    if (prevArchetype == PeakExprArchetype.MELTED_RELEASE) PeakExprArchetype.BREATHLESS_CATCH
                    else PeakExprArchetype.MELTED_RELEASE
                }
                else -> {
                    // Pick a genuinely distinct next micro-expression (favor brow-sign contrast!)
                    val candidates = allArchetypes.filter { it != prevArchetype }
                    candidates[rng.nextInt(candidates.size)]
                }
            }

            var brow: Float
            var warmth: Float
            var lipSoft: Float
            var nostril: Float
            when (archetype) {
                PeakExprArchetype.FURROW_SURGE -> {
                    brow = -(0.54f + rng.nextFloat() * 0.36f) // -0.90..-0.54 intense brow knit
                    warmth = 0.70f + rng.nextFloat() * 0.28f
                    lipSoft = 0.10f + rng.nextFloat() * 0.22f
                    nostril = 0.72f + rng.nextFloat() * 0.28f
                }
                PeakExprArchetype.VULNERABLE_ARCH -> {
                    brow = 0.56f + rng.nextFloat() * 0.40f // +0.56..+0.96 high vulnerable inner arch
                    warmth = 0.34f + rng.nextFloat() * 0.30f
                    lipSoft = 0.42f + rng.nextFloat() * 0.32f
                    nostril = 0.62f + rng.nextFloat() * 0.34f
                }
                PeakExprArchetype.MELTED_RELEASE -> {
                    brow = 0.08f + rng.nextFloat() * 0.28f // soft softened brow melt
                    warmth = 0.64f + rng.nextFloat() * 0.28f
                    lipSoft = 0.66f + rng.nextFloat() * 0.32f
                    nostril = 0.22f + rng.nextFloat() * 0.28f
                }
                PeakExprArchetype.QUIVER_SQUINT -> {
                    brow = -(0.34f + rng.nextFloat() * 0.36f) // -0.70..-0.34 cheek-squint squeeze
                    warmth = 0.78f + rng.nextFloat() * 0.22f
                    lipSoft = 0.24f + rng.nextFloat() * 0.28f
                    nostril = 0.52f + rng.nextFloat() * 0.34f
                }
                PeakExprArchetype.BREATHLESS_CATCH -> {
                    brow = 0.26f + rng.nextFloat() * 0.38f // quick open-brow inhale catch
                    warmth = 0.18f + rng.nextFloat() * 0.26f
                    lipSoft = 0.30f + rng.nextFloat() * 0.28f
                    nostril = 0.78f + rng.nextFloat() * 0.22f
                }
            }

            if (frac >= 0.85f) {
                // Soften intensity gently into warm afterglow in the last ~2.4s
                val fade = (1f - (frac - 0.85f) / 0.15f).coerceIn(0.35f, 1f)
                brow *= fade * 0.55f
                warmth = (0.36f + warmth * 0.42f * fade).coerceIn(0.25f, 0.78f)
                lipSoft = (0.38f + lipSoft * 0.40f * fade).coerceIn(0.25f, 0.82f)
                nostril *= fade * 0.60f
            }

            val baseMs = when {
                beats.isEmpty() -> 240 + rng.nextInt(90)
                frac >= 0.85f -> 560 + rng.nextInt(240)
                else -> 400 + rng.nextInt(360) // 400..759ms organic muscle transition
            }.coerceAtMost(remaining.toInt().coerceAtLeast(160))

            // Slight natural per-muscle timing stagger so brows/cheeks/lips don't lockstep mechanically
            val browMs = baseMs
            val warmthMs = (baseMs + rng.nextInt(141) - 60).coerceIn(160, remaining.toInt().coerceAtLeast(160))
            val lipSoftMs = (baseMs + rng.nextInt(141) - 70).coerceIn(160, remaining.toInt().coerceAtLeast(160))
            val nostrilMs = (baseMs - 40 + rng.nextInt(100)).coerceIn(150, remaining.toInt().coerceAtLeast(150))

            val maxChannelMs = maxOf(browMs, warmthMs, lipSoftMs, nostrilMs)
            val holdMs = if (rng.nextFloat() < 0.34f && remaining - maxChannelMs > 180L) {
                (60 + rng.nextInt(110)).toLong() // <= 169ms
            } else {
                0L
            }

            beats.add(
                PeakExpressionBeat(
                    archetype = archetype,
                    faceBrow = brow.coerceIn(-0.92f, 0.96f),
                    faceWarmth = warmth.coerceIn(0f, 1f),
                    faceLipSoft = lipSoft.coerceIn(0f, 1f),
                    nostrilBreath = nostril.coerceIn(0f, 1f),
                    browMs = browMs,
                    warmthMs = warmthMs,
                    lipSoftMs = lipSoftMs,
                    nostrilMs = nostrilMs,
                    holdMs = holdMs
                )
            )
            elapsed += maxChannelMs + holdMs
            prevArchetype = archetype
        }
        return beats
    }

    /**
     * Generates expressive heavy-lidded aperture (`eyeDroop`) and soft upward/lateral gaze drift
     * beats across the 16-second main peak so open-eye moments between post-hold blinks feel dreamy,
     * fluttering, and emotionally alive rather than locked at a wide-open `0f` stare.
     */
    internal fun buildMainPeakEyeMoodBeats(
        rng: Random,
        initialHoldMs: Long,
        totalDurationMs: Long
    ): List<PeakEyeMoodBeat> {
        if (totalDurationMs < 600L) return emptyList()
        val beats = ArrayList<PeakEyeMoodBeat>(24)

        // Pre-position dreamy heavy lids + soft upward gaze while eyes are still closed during the
        // initial 4s hold, so reopening immediately reveals expressive heavy-lidded warmth
        val preOpenDroop = 0.26f + rng.nextFloat() * 0.12f
        val preOpenGazeY = 0.34f + rng.nextFloat() * 0.22f
        val preOpenGazeX = (rng.nextFloat() * 2f - 1f) * 0.24f
        val waitUntilOpen = (initialHoldMs - 420L).coerceAtLeast(250L).coerceAtMost(totalDurationMs - 250L)
        beats.add(
            PeakEyeMoodBeat(
                eyeDroop = preOpenDroop,
                gazeX = preOpenGazeX,
                gazeY = preOpenGazeY,
                droopMs = 420,
                gazeMs = 420,
                holdMs = waitUntilOpen
            )
        )

        var elapsed = 420L + waitUntilOpen
        var lastDroop = preOpenDroop
        var gazeSign = if (rng.nextBoolean()) 1f else -1f

        while (elapsed < totalDurationMs - 320L && beats.size < 28) {
            val remaining = totalDurationMs - elapsed
            val frac = (elapsed.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)

            // Alternate dreamy heavy-lidded surges (0.24..0.44) with briefer bright wide-open flashes (0.03..0.14)
            val rawDroop = when {
                frac >= 0.86f -> 0.14f + rng.nextFloat() * 0.14f
                lastDroop > 0.22f -> 0.03f + rng.nextFloat() * 0.13f
                else -> 0.24f + rng.nextFloat() * 0.20f
            }

            if (rng.nextFloat() < 0.72f) gazeSign = -gazeSign
            val gazeX = (gazeSign * (0.10f + rng.nextFloat() * 0.34f)).coerceIn(-0.48f, 0.48f)
            val gazeY = if (rawDroop > 0.20f) {
                // Soft dreamy upward roll during heavy-lidded waves
                0.24f + rng.nextFloat() * 0.38f
            } else {
                // Brief grounded/soft contact return when eyes widen
                -0.10f + rng.nextFloat() * 0.26f
            }.coerceIn(-0.18f, 0.66f)

            val droopMs = (380 + rng.nextInt(380)).coerceAtMost(remaining.toInt().coerceAtLeast(180))
            val gazeMs = (240 + rng.nextInt(340)).coerceAtMost(remaining.toInt().coerceAtLeast(160))
            val stepMs = maxOf(droopMs, gazeMs)
            val holdMs = if (remaining - stepMs > 220L) {
                (90 + rng.nextInt(170)).toLong() // 90..259ms subtle gaze settle
            } else {
                0L
            }

            beats.add(
                PeakEyeMoodBeat(
                    eyeDroop = rawDroop.coerceIn(0f, 0.46f),
                    gazeX = gazeX,
                    gazeY = gazeY,
                    droopMs = droopMs,
                    gazeMs = gazeMs,
                    holdMs = holdMs
                )
            )
            elapsed += stepMs + holdMs
            lastDroop = rawDroop
        }
        return beats
    }
}
// AI Studio sync refresh 2026-12-22
