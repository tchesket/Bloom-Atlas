package com.example.ui.components

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Deterministic blink ownership, recovery, and effective-closure policy for Blossom's eyes.
 *
 * Prevents stuck-closed eyelids across:
 *  - Interrupted/cancelled involuntary idle blinks (both symmetric and asymmetric L/R).
 *  - Intentional hold/release transitions (`eyesHeldClosed` / Movements toggle / Talk actions).
 *  - Partial closures (`0.001f..0.35f`) that previously bypassed the old `> 0.35f` release guard.
 *  - Mid-blink session save/restore (transient idle blinks never persist closed state across recomposition).
 */
internal object BlossomBlinkController {

    internal const val OPEN_EPSILON = 0.001f
    internal const val HOLD_CLOSED_TARGET = 0.98f

    /**
     * Returns the initial blink pair `(left, right)` to load when mounting or restoring from session state.
     * Intentional holds (`eyesHeldClosed == true`) and active peak episodes preserve their closure;
     * transient idle blink snapshots always mount cleanly open (`0f, 0f`).
     */
    internal fun resolveRestoredBlinkValues(
        eyesHeldClosed: Boolean,
        peakEpisodeActive: Boolean,
        savedBlinkL: Float,
        savedBlinkR: Float
    ): Pair<Float, Float> {
        return when {
            eyesHeldClosed -> HOLD_CLOSED_TARGET to HOLD_CLOSED_TARGET
            peakEpisodeActive -> savedBlinkL.coerceIn(0f, 1f) to savedBlinkR.coerceIn(0f, 1f)
            else -> 0f to 0f
        }
    }

    /**
     * Returns the blink pair `(left, right)` to persist into session state on disposal.
     * Preserves intentional holds while preventing mid-blink snapshots from stranding closed lids.
     */
    internal fun resolvePersistedBlinkValues(
        eyesHeldClosed: Boolean,
        peakEpisodeActive: Boolean,
        currentBlinkL: Float,
        currentBlinkR: Float
    ): Pair<Float, Float> {
        return when {
            eyesHeldClosed -> HOLD_CLOSED_TARGET to HOLD_CLOSED_TARGET
            peakEpisodeActive -> currentBlinkL.coerceIn(0f, 1f) to currentBlinkR.coerceIn(0f, 1f)
            else -> 0f to 0f
        }
    }

    /**
     * Returns true when eyes have no active hold/peak owner yet either lid remains partially or fully closed.
     */
    internal fun needsReopenRecovery(
        eyesHeldClosed: Boolean,
        peakEpisodeActive: Boolean,
        currentBlinkL: Float,
        currentBlinkR: Float
    ): Boolean {
        if (eyesHeldClosed || peakEpisodeActive) return false
        return currentBlinkL > OPEN_EPSILON || currentBlinkR > OPEN_EPSILON
    }

    /**
     * Computes effective per-eye lid closure `(effBlinkL, effBlinkR)` from requested blink,
     * optional asymmetric offset, gaze vertical tracking, and soft-resting-eyes flag.
     *
     * Legacy/v83 modes retain exact historical weights (`restSoftLid = 0.135f`, `downTrack <= 0.30f`).
     * v84 craniofacial SDF already sculpts a relaxed natural upper-lid overlap in its neutral mesh,
     * so soft-resting and downward gaze tracking apply gentler offsets that keep open eyes expressive
     * without prematurely half-closing the lid.
     */
    internal fun computeEffectiveEyeBlinks(
        eyeBlink: Float,
        eyeBlinkRightOffset: Float,
        eyeGazeY: Float,
        eyelidGazeTrack: Float,
        softRestingEyes: Boolean,
        useV84CraniofacialSdf: Boolean
    ): Pair<Float, Float> {
        val blinkLBase = eyeBlink.coerceIn(0f, 1f)
        val blinkRBase = (blinkLBase + eyeBlinkRightOffset).coerceIn(0f, 1f)
        val gazeY = eyeGazeY.coerceIn(-1f, 1f)
        val lidTrackW = eyelidGazeTrack.coerceIn(0f, 1f)

        val upEase = smoothStep(0f, 1f, gazeY)
        val restSoftLid = if (softRestingEyes) {
            val baseSoft = if (useV84CraniofacialSdf) 0.025f else 0.135f
            baseSoft * (1f - 0.72f * upEase)
        } else {
            0f
        }
        val downTrackClosure = if (lidTrackW > 1e-4f && gazeY < 0f) {
            val downGain = if (useV84CraniofacialSdf) 0.16f else 0.28f
            val downCap = if (useV84CraniofacialSdf) 0.16f else 0.30f
            (-gazeY * downGain * lidTrackW).coerceIn(0f, downCap)
        } else {
            0f
        }
        val baseCap = if (useV84CraniofacialSdf) 0.18f else 0.42f
        val baseLidClosure = (restSoftLid + downTrackClosure * (1f - restSoftLid)).coerceIn(0f, baseCap)

        val effBlinkL = if (baseLidClosure > 1e-4f) {
            (blinkLBase + baseLidClosure * (1f - blinkLBase)).coerceIn(0f, 1f)
        } else {
            blinkLBase
        }
        val effBlinkR = if (baseLidClosure > 1e-4f) {
            (blinkRBase + baseLidClosure * (1f - blinkRBase)).coerceIn(0f, 1f)
        } else {
            blinkRBase
        }
        return effBlinkL to effBlinkR
    }

    /**
     * Runs a single structured blink (symmetric or slightly staggered L/R asymmetric) using child
     * coroutines strictly scoped to this call.
     *
     * Guarantees:
     *  - Cancelling the caller cancels BOTH left and right lid animations immediately (zero orphan jobs).
     *  - On cancellation or abnormal exit when no intentional hold/peak is active, `resetBothToOpen()`
     *    runs inside `NonCancellable` so neither lid can remain stranded closed.
     *  - On normal completion, both lids settle cleanly to `0f` (never leaving stale `eyeBlinkR`).
     */
    internal suspend fun runStructuredSingleBlink(
        amp: Float,
        closeMs: Int,
        holdMs: Long,
        openMs: Int,
        asymmetric: Boolean,
        leadLeft: Boolean,
        staggerMs: Long,
        closeJitterMs: Int,
        openJitterMs: Int,
        trailAmp: Float,
        isHoldOrPeakActive: () -> Boolean,
        animateLeft: suspend (target: Float, durationMs: Int) -> Unit,
        animateRight: suspend (target: Float, durationMs: Int) -> Unit,
        snapLeft: suspend (target: Float) -> Unit,
        snapRight: suspend (target: Float) -> Unit
    ) {
        var completedOpen = false
        try {
            if (!asymmetric) {
                animateLeft(amp, closeMs.coerceAtLeast(32))
                if (holdMs > 0L) delay(holdMs)
                animateLeft(0f, openMs.coerceAtLeast(48))
                snapRight(0f)
                completedOpen = true
                return
            }

            coroutineScope {
                val leftJob = launch {
                    if (!leadLeft && staggerMs > 0L) delay(staggerMs)
                    val cMs = (closeMs + if (leadLeft) 0 else closeJitterMs).coerceAtLeast(48)
                    val oMs = (openMs + if (leadLeft) 0 else openJitterMs).coerceAtLeast(90)
                    val targetAmp = if (leadLeft) amp else trailAmp
                    animateLeft(targetAmp, cMs)
                    if (holdMs > 0L) delay(holdMs)
                    animateLeft(0f, oMs)
                }
                val rightJob = launch {
                    if (leadLeft && staggerMs > 0L) delay(staggerMs)
                    val cMs = (closeMs + if (!leadLeft) 0 else closeJitterMs).coerceAtLeast(48)
                    val oMs = (openMs + if (!leadLeft) 0 else openJitterMs).coerceAtLeast(90)
                    val targetAmp = if (!leadLeft) amp else trailAmp
                    animateRight(targetAmp, cMs)
                    if (holdMs > 0L) delay(holdMs)
                    animateRight(0f, oMs)
                }
                leftJob.join()
                rightJob.join()
            }
            completedOpen = true
        } finally {
            if (!completedOpen && !isHoldOrPeakActive()) {
                withContext(NonCancellable) {
                    snapLeft(0f)
                    snapRight(0f)
                }
            }
        }
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
// AI Studio sync refresh 2026-12-22
