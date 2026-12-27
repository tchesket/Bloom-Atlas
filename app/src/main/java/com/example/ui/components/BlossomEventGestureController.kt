package com.example.ui.components

import kotlin.random.Random

/**
 * Automated hand-gesture routines available during the 136 BPM sequence (when opted in via
 * Beta Lab's "Event gestures" toggle) and in Beta Lab's isolated Gesture Preview panel.
 */
enum class EventGestureRoutine(val displayLabel: String) {
    COVER_AND_RELEASE("Cover & Release"),
    COVER_AND_SETTLE("Cover & Settle"),
    QUIET("Quiet")
}

/**
 * Coarse phase of the 136 BPM sequence (and its identical Gesture Preview timeline).
 */
enum class EventGesturePhase(val displayLabel: String) {
    IDLE("Idle"),
    PRE_EVENT("Pre-event"),
    PEAK("Peak"),
    RECOVERY("Recovery")
}

/**
 * Arm pose commands emitted by [BlossomEventGestureController].
 * Non-null fields are emitted ONLY for arms currently auto-controlled by the controller;
 * user-owned arms are ALWAYS null.
 */
data class EventGestureArmOutput(
    val leftCommand: BlossomArmPose? = null,
    val rightCommand: BlossomArmPose? = null
) {
    val hasCommands: Boolean
        get() = leftCommand != null || rightCommand != null
}

/**
 * Captures the exact chosen routine, arm side, and timing offsets for a preview run so
 * "Replay" reproduces the exact same variation.
 */
data class EventGesturePreviewSpec(
    val routine: EventGestureRoutine,
    val armIsLeft: Boolean,
    val preOnsetMs: Long,
    val peakTransitionMs: Long,
    val recoveryReleaseMs: Long
)

/**
 * Pure, deterministic state machine managing optional automatic gestures during the
 * 136 BPM sequence as well as isolated Beta Lab gesture previews.
 *
 * Ownership invariants:
 * 1. Only arms at [BlossomArmPose.REST] (and not in 2-hand spread) when an event/preview begins
 *    are eligible for automatic control; pre-posed arms stay user-owned and untouched.
 * 2. If both arms are free, only ONE arm is taken automatically (the other stays untouched).
 * 3. Any user arm command (Movements, Ask to Spread, Talk, Reset) immediately transfers ownership
 *    of that arm to the user for the remainder of the active event/preview.
 * 4. Event end, cancellation, Reset, or toggling Event gestures OFF releases ONLY auto-controlled
 *    arms back to [BlossomArmPose.REST] and never disturbs user-owned arms.
 * 5. Persisting this controller inside [BlossomViewportSessionState] keeps an in-flight event or
 *    preview continuous across viewport close/reopen without re-rolling its routine or timings.
 */
class BlossomEventGestureController {

    var isEventActive: Boolean = false
        private set

    var isPreviewActive: Boolean = false
        private set

    var activeRoutine: EventGestureRoutine? = null
        private set

    var activePhase: EventGesturePhase = EventGesturePhase.IDLE
        private set

    var lastSelectedRoutine: EventGestureRoutine? = null
        private set

    var lastPreviewSpec: EventGesturePreviewSpec? = null
        private set

    var userOwnedLeft: Boolean = false
        private set

    var userOwnedRight: Boolean = false
        private set

    /** An arm posed by dragging ([BackArm]) is the user's, as one in a ready-made pose is. */
    var leftDragged: Boolean = false
    var rightDragged: Boolean = false

    var autoControlledLeft: Boolean = false
        private set

    var autoControlledRight: Boolean = false
        private set

    var preOnsetMs: Long = 1_900L
        private set

    var peakTransitionMs: Long = 3_600L
        private set

    var recoveryReleaseMs: Long = 1_400L
        private set

    var previewStartMs: Long = 0L
        private set

    private var lastEmittedPose: BlossomArmPose = BlossomArmPose.REST
    private var lastAutoArmIsLeft: Boolean? = null

    val isRunning: Boolean
        get() = isEventActive || isPreviewActive

    /**
     * Begins automatic gesture orchestration when the 136 BPM pre-event buildup starts.
     * Calling again while [isEventActive] is already true is a safe no-op so reopening the
     * viewport mid-event preserves the exact active routine, timings, and arm ownership.
     */
    fun onEventStarted(
        leftCurrentPose: BlossomArmPose,
        rightCurrentPose: BlossomArmPose,
        twoHandSpreadActive: Boolean,
        enabled: Boolean,
        rng: Random = Random.Default
    ): EventGestureArmOutput {
        if (isEventActive) return EventGestureArmOutput()

        // Cancel any running preview before a real 136 BPM sequence takes over.
        val cancelPreviewOutput = if (isPreviewActive) stopPreview() else EventGestureArmOutput()

        if (!enabled) {
            return cancelPreviewOutput
        }

        val effectiveLeftPose = cancelPreviewOutput.leftCommand ?: leftCurrentPose
        val effectiveRightPose = cancelPreviewOutput.rightCommand ?: rightCurrentPose

        val routine = pickWeightedRoutine(rng)
        lastSelectedRoutine = routine

        val timing = sampleTimingOffsets(rng)
        isEventActive = true
        isPreviewActive = false
        activeRoutine = routine
        activePhase = EventGesturePhase.PRE_EVENT
        preOnsetMs = timing.preOnsetMs
        peakTransitionMs = timing.peakTransitionMs
        recoveryReleaseMs = timing.recoveryReleaseMs
        lastEmittedPose = BlossomArmPose.REST

        assignArmOwnership(
            leftCurrentPose = effectiveLeftPose,
            rightCurrentPose = effectiveRightPose,
            twoHandSpreadActive = twoHandSpreadActive,
            preferredArmIsLeft = null,
            rng = rng
        )

        return cancelPreviewOutput
    }

    /**
     * Immediately cedes automatic control of the specified arm to the user for the remainder
     * of the active event or preview.
     */
    fun onUserArmCommand(isLeft: Boolean) {
        if (isLeft) {
            userOwnedLeft = true
            autoControlledLeft = false
        } else {
            userOwnedRight = true
            autoControlledRight = false
        }
    }

    /**
     * Immediately cedes automatic control of both arms to the user (e.g. 2-hand spread, Relax All).
     */
    fun onUserBothArmsCommand() {
        userOwnedLeft = true
        userOwnedRight = true
        autoControlledLeft = false
        autoControlledRight = false
    }

    /**
     * Evaluates the active routine for the given phase and elapsed time within that phase.
     * Shared 1:1 between the real 136 BPM sequence and Beta Lab's Gesture Preview.
     */
    fun evaluateTick(
        phase: EventGesturePhase,
        phaseElapsedMs: Long
    ): EventGestureArmOutput {
        if (!isRunning) return EventGestureArmOutput()
        val routine = activeRoutine ?: return EventGestureArmOutput()
        activePhase = phase

        val elapsed = phaseElapsedMs.coerceAtLeast(0L)
        val desiredPose = desiredPoseFor(routine, phase, elapsed)

        if (!autoControlledLeft && !autoControlledRight) {
            lastEmittedPose = desiredPose
            return EventGestureArmOutput()
        }

        if (desiredPose == lastEmittedPose) {
            return EventGestureArmOutput()
        }

        lastEmittedPose = desiredPose
        return EventGestureArmOutput(
            leftCommand = if (autoControlledLeft) desiredPose else null,
            rightCommand = if (autoControlledRight) desiredPose else null
        )
    }

    /**
     * Ends or cancels the active 136 BPM gesture run, releasing ONLY auto-controlled arm(s)
     * back to [BlossomArmPose.REST] while leaving user-owned arms undisturbed.
     */
    fun onEventEndedOrCancelled(): EventGestureArmOutput {
        if (!isEventActive) return EventGestureArmOutput()
        val output = EventGestureArmOutput(
            leftCommand = if (autoControlledLeft) BlossomArmPose.REST else null,
            rightCommand = if (autoControlledRight) BlossomArmPose.REST else null
        )
        clearEventState()
        return output
    }

    /**
     * Called when the user disables Beta Lab's "Event gestures" toggle mid-event.
     * Releases ONLY auto-controlled arm(s) back to [BlossomArmPose.REST].
     */
    fun onToggleDisabled(): EventGestureArmOutput = onEventEndedOrCancelled()

    /**
     * Starts an isolated Beta Lab gesture preview for the chosen [routine].
     * Never alters heart rate, arousal, wetness, or 136 BPM physiological state.
     */
    fun startPreview(
        routine: EventGestureRoutine,
        leftCurrentPose: BlossomArmPose,
        rightCurrentPose: BlossomArmPose,
        twoHandSpreadActive: Boolean,
        nowMs: Long,
        rng: Random = Random.Default
    ): EventGestureArmOutput {
        if (isEventActive) return EventGestureArmOutput()

        val priorStop = if (isPreviewActive) stopPreview() else EventGestureArmOutput()
        val effectiveLeft = priorStop.leftCommand ?: leftCurrentPose
        val effectiveRight = priorStop.rightCommand ?: rightCurrentPose

        val timing = sampleTimingOffsets(rng)
        isPreviewActive = true
        activeRoutine = routine
        activePhase = EventGesturePhase.PRE_EVENT
        previewStartMs = nowMs
        preOnsetMs = timing.preOnsetMs
        peakTransitionMs = timing.peakTransitionMs
        recoveryReleaseMs = timing.recoveryReleaseMs
        lastEmittedPose = BlossomArmPose.REST

        val chosenSide = assignArmOwnership(
            leftCurrentPose = effectiveLeft,
            rightCurrentPose = effectiveRight,
            twoHandSpreadActive = twoHandSpreadActive,
            preferredArmIsLeft = null,
            rng = rng
        )

        lastPreviewSpec = EventGesturePreviewSpec(
            routine = routine,
            armIsLeft = chosenSide ?: (lastAutoArmIsLeft ?: false),
            preOnsetMs = preOnsetMs,
            peakTransitionMs = peakTransitionMs,
            recoveryReleaseMs = recoveryReleaseMs
        )
        return priorStop
    }

    /**
     * Replays the exact last previewed variation (same routine, same side if free, same timings).
     * Falls back to [startPreview] if no prior preview has run yet or if the selected routine changed.
     */
    fun replayPreview(
        fallbackRoutine: EventGestureRoutine,
        leftCurrentPose: BlossomArmPose,
        rightCurrentPose: BlossomArmPose,
        twoHandSpreadActive: Boolean,
        nowMs: Long,
        rng: Random = Random.Default
    ): EventGestureArmOutput {
        if (isEventActive) return EventGestureArmOutput()
        val spec = lastPreviewSpec
        if (spec == null || spec.routine != fallbackRoutine) {
            return startPreview(
                routine = fallbackRoutine,
                leftCurrentPose = leftCurrentPose,
                rightCurrentPose = rightCurrentPose,
                twoHandSpreadActive = twoHandSpreadActive,
                nowMs = nowMs,
                rng = rng
            )
        }

        val priorStop = if (isPreviewActive) stopPreview() else EventGestureArmOutput()
        val effectiveLeft = priorStop.leftCommand ?: leftCurrentPose
        val effectiveRight = priorStop.rightCommand ?: rightCurrentPose

        isPreviewActive = true
        activeRoutine = spec.routine
        activePhase = EventGesturePhase.PRE_EVENT
        previewStartMs = nowMs
        preOnsetMs = spec.preOnsetMs
        peakTransitionMs = spec.peakTransitionMs
        recoveryReleaseMs = spec.recoveryReleaseMs
        lastEmittedPose = BlossomArmPose.REST

        assignArmOwnership(
            leftCurrentPose = effectiveLeft,
            rightCurrentPose = effectiveRight,
            twoHandSpreadActive = twoHandSpreadActive,
            preferredArmIsLeft = spec.armIsLeft,
            rng = rng
        )
        return priorStop
    }

    /**
     * Advances the isolated Beta Lab Gesture Preview timeline (8s Pre-event -> 16s Peak -> 4s Recovery)
     * through the exact same [evaluateTick] state transitions as the live 136 BPM event.
     */
    fun tickPreview(nowMs: Long): EventGestureArmOutput {
        if (!isPreviewActive) return EventGestureArmOutput()
        val elapsed = (nowMs - previewStartMs).coerceAtLeast(0L)
        return when {
            elapsed < PREVIEW_PRE_EVENT_MS -> {
                evaluateTick(EventGesturePhase.PRE_EVENT, elapsed)
            }
            elapsed < PREVIEW_PRE_EVENT_MS + PREVIEW_PEAK_MS -> {
                evaluateTick(EventGesturePhase.PEAK, elapsed - PREVIEW_PRE_EVENT_MS)
            }
            elapsed < PREVIEW_TOTAL_MS -> {
                evaluateTick(EventGesturePhase.RECOVERY, elapsed - PREVIEW_PRE_EVENT_MS - PREVIEW_PEAK_MS)
            }
            else -> {
                stopPreview()
            }
        }
    }

    /**
     * Stops the active Gesture Preview immediately, releasing ONLY auto-controlled arm(s).
     */
    fun stopPreview(): EventGestureArmOutput {
        if (!isPreviewActive) return EventGestureArmOutput()
        val output = EventGestureArmOutput(
            leftCommand = if (autoControlledLeft) BlossomArmPose.REST else null,
            rightCommand = if (autoControlledRight) BlossomArmPose.REST else null
        )
        isPreviewActive = false
        activeRoutine = null
        activePhase = EventGesturePhase.IDLE
        autoControlledLeft = false
        autoControlledRight = false
        userOwnedLeft = false
        userOwnedRight = false
        lastEmittedPose = BlossomArmPose.REST
        return output
    }

    /**
     * Concise status text for Beta Lab's Gesture Preview panel.
     */
    fun previewStatusLabel(nowMs: Long): String {
        if (!isPreviewActive) return ""
        val routineLabel = activeRoutine?.displayLabel ?: "Preview"
        val elapsedSec = ((nowMs - previewStartMs).coerceAtLeast(0L) / 1000L).toInt()
        val sideLabel = when {
            autoControlledLeft -> "Left hand"
            autoControlledRight -> "Right hand"
            else -> "Skipped (arms posed)"
        }
        return "$routineLabel · ${activePhase.displayLabel} (${elapsedSec}s) · $sideLabel"
    }

    private fun clearEventState() {
        isEventActive = false
        activeRoutine = null
        activePhase = EventGesturePhase.IDLE
        autoControlledLeft = false
        autoControlledRight = false
        userOwnedLeft = false
        userOwnedRight = false
        lastEmittedPose = BlossomArmPose.REST
    }

    private fun assignArmOwnership(
        leftCurrentPose: BlossomArmPose,
        rightCurrentPose: BlossomArmPose,
        twoHandSpreadActive: Boolean,
        preferredArmIsLeft: Boolean?,
        rng: Random
    ): Boolean? {
        userOwnedLeft = twoHandSpreadActive || leftDragged || leftCurrentPose != BlossomArmPose.REST
        userOwnedRight = twoHandSpreadActive || rightDragged || rightCurrentPose != BlossomArmPose.REST

        val leftFree = !userOwnedLeft
        val rightFree = !userOwnedRight

        val chosenLeft: Boolean? = when {
            !leftFree && !rightFree -> null
            leftFree && !rightFree -> true
            !leftFree && rightFree -> false
            preferredArmIsLeft != null -> preferredArmIsLeft
            else -> {
                // Modest natural alternation with randomness when both arms are free.
                val flip = rng.nextFloat()
                if (lastAutoArmIsLeft != null && flip < 0.65f) {
                    !lastAutoArmIsLeft!!
                } else {
                    rng.nextBoolean()
                }
            }
        }

        autoControlledLeft = chosenLeft == true
        autoControlledRight = chosenLeft == false
        if (chosenLeft != null) {
            lastAutoArmIsLeft = chosenLeft
        }
        return chosenLeft
    }

    private fun desiredPoseFor(
        routine: EventGestureRoutine,
        phase: EventGesturePhase,
        phaseElapsedMs: Long
    ): BlossomArmPose = when (routine) {
        EventGestureRoutine.QUIET -> BlossomArmPose.REST
        EventGestureRoutine.COVER_AND_RELEASE -> when (phase) {
            EventGesturePhase.PRE_EVENT -> {
                if (phaseElapsedMs >= preOnsetMs) BlossomArmPose.HAND_OVER_MOUTH else BlossomArmPose.REST
            }
            EventGesturePhase.PEAK -> {
                if (phaseElapsedMs >= peakTransitionMs) BlossomArmPose.REST else BlossomArmPose.HAND_OVER_MOUTH
            }
            EventGesturePhase.RECOVERY, EventGesturePhase.IDLE -> BlossomArmPose.REST
        }
        EventGestureRoutine.COVER_AND_SETTLE -> when (phase) {
            EventGesturePhase.PRE_EVENT -> {
                if (phaseElapsedMs >= preOnsetMs) BlossomArmPose.HAND_OVER_MOUTH else BlossomArmPose.REST
            }
            EventGesturePhase.PEAK -> {
                if (phaseElapsedMs >= peakTransitionMs) BlossomArmPose.UPPER_CHEST_REST else BlossomArmPose.HAND_OVER_MOUTH
            }
            EventGesturePhase.RECOVERY -> {
                if (phaseElapsedMs >= recoveryReleaseMs) BlossomArmPose.REST else BlossomArmPose.UPPER_CHEST_REST
            }
            EventGesturePhase.IDLE -> BlossomArmPose.REST
        }
    }

    internal fun pickWeightedRoutine(rng: Random): EventGestureRoutine {
        val candidates = EventGestureRoutine.entries.filter { it != lastSelectedRoutine }
        val pool = if (candidates.isNotEmpty()) candidates else EventGestureRoutine.entries
        val totalWeight = pool.sumOf { routineWeight(it).toDouble() }.toFloat().coerceAtLeast(1e-4f)
        var cursor = rng.nextFloat() * totalWeight
        for (routine in pool) {
            cursor -= routineWeight(routine)
            if (cursor <= 0f) return routine
        }
        return pool.last()
    }

    private data class TimingSample(
        val preOnsetMs: Long,
        val peakTransitionMs: Long,
        val recoveryReleaseMs: Long
    )

    private fun sampleTimingOffsets(rng: Random): TimingSample = TimingSample(
        preOnsetMs = PRE_ONSET_MIN_MS + rng.nextLong(PRE_ONSET_MAX_MS - PRE_ONSET_MIN_MS + 1L),
        peakTransitionMs = PEAK_TRANSITION_MIN_MS + rng.nextLong(PEAK_TRANSITION_MAX_MS - PEAK_TRANSITION_MIN_MS + 1L),
        recoveryReleaseMs = RECOVERY_RELEASE_MIN_MS + rng.nextLong(RECOVERY_RELEASE_MAX_MS - RECOVERY_RELEASE_MIN_MS + 1L)
    )

    companion object {
        const val PREVIEW_PRE_EVENT_MS = 8_000L
        const val PREVIEW_PEAK_MS = 16_000L
        const val PREVIEW_RECOVERY_MS = 4_000L
        const val PREVIEW_TOTAL_MS = PREVIEW_PRE_EVENT_MS + PREVIEW_PEAK_MS + PREVIEW_RECOVERY_MS

        const val PRE_ONSET_MIN_MS = 1_400L
        const val PRE_ONSET_MAX_MS = 2_800L
        const val PEAK_TRANSITION_MIN_MS = 2_800L
        const val PEAK_TRANSITION_MAX_MS = 4_800L
        const val RECOVERY_RELEASE_MIN_MS = 1_000L
        const val RECOVERY_RELEASE_MAX_MS = 2_200L

        const val WEIGHT_COVER_AND_RELEASE = 0.42f
        const val WEIGHT_COVER_AND_SETTLE = 0.42f
        const val WEIGHT_QUIET = 0.16f

        fun routineWeight(routine: EventGestureRoutine): Float = when (routine) {
            EventGestureRoutine.COVER_AND_RELEASE -> WEIGHT_COVER_AND_RELEASE
            EventGestureRoutine.COVER_AND_SETTLE -> WEIGHT_COVER_AND_SETTLE
            EventGestureRoutine.QUIET -> WEIGHT_QUIET
        }
    }
}
// AI Studio sync refresh 2026-12-22
