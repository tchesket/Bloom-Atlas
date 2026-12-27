package com.example

import com.example.ui.components.BlossomArmPose
import com.example.ui.components.BlossomEventGestureController
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.components.EventGesturePhase
import com.example.ui.components.EventGestureRoutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BlossomEventGestureControllerTest {

    @Test
    fun weightedSelection_avoidsImmediateRepeatAndKeepsQuietLowerFrequency() {
        val ctrl = BlossomEventGestureController()
        val rng = Random(2026050L)
        val counts = mutableMapOf(
            EventGestureRoutine.COVER_AND_RELEASE to 0,
            EventGestureRoutine.COVER_AND_SETTLE to 0,
            EventGestureRoutine.QUIET to 0
        )
        var prev: EventGestureRoutine? = null
        repeat(150) {
            ctrl.onEventStarted(
                leftCurrentPose = BlossomArmPose.REST,
                rightCurrentPose = BlossomArmPose.REST,
                twoHandSpreadActive = false,
                enabled = true,
                rng = rng
            )
            val picked = ctrl.activeRoutine
            assertNotNull(picked)
            if (prev != null) {
                assertNotEquals("Consecutive 136 BPM events must not repeat the exact same routine", prev, picked)
            }
            counts[picked!!] = counts.getValue(picked) + 1
            prev = picked
            ctrl.onEventEndedOrCancelled()
        }
        val quietCount = counts.getValue(EventGestureRoutine.QUIET)
        val coverReleaseCount = counts.getValue(EventGestureRoutine.COVER_AND_RELEASE)
        val coverSettleCount = counts.getValue(EventGestureRoutine.COVER_AND_SETTLE)
        assertTrue("Quiet routine should occur less frequently than Cover & Release ($quietCount < $coverReleaseCount)", quietCount < coverReleaseCount)
        assertTrue("Quiet routine should occur less frequently than Cover & Settle ($quietCount < $coverSettleCount)", quietCount < coverSettleCount)
        assertTrue("Quiet routine should still occur occasionally ($quietCount >= 8)", quietCount >= 8)
    }

    @Test
    fun timelines_coverAndRelease_coverAndSettle_andQuiet_emitExpectedTransitions() {
        val ctrl = BlossomEventGestureController()

        // 1. Cover & Release via Preview (uses identical evaluateTick logic as 136 BPM)
        val start0 = 10_000L
        ctrl.startPreview(
            routine = EventGestureRoutine.COVER_AND_RELEASE,
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            nowMs = start0,
            rng = Random(7)
        )
        val isLeft = ctrl.autoControlledLeft
        assertTrue("Exactly one free arm should be auto-controlled", ctrl.autoControlledLeft xor ctrl.autoControlledRight)

        fun poseOf(out: com.example.ui.components.EventGestureArmOutput): BlossomArmPose? =
            if (isLeft) out.leftCommand else out.rightCommand

        // Before preOnsetMs -> still REST (no emission)
        assertNull(poseOf(ctrl.tickPreview(start0 + 500L)))
        // After preOnsetMs -> HAND_OVER_MOUTH
        assertEquals(BlossomArmPose.HAND_OVER_MOUTH, poseOf(ctrl.tickPreview(start0 + ctrl.preOnsetMs + 50L)))
        // Early peak before peakTransitionMs -> holds HAND_OVER_MOUTH (no duplicate emission)
        assertNull(poseOf(ctrl.tickPreview(start0 + BlossomEventGestureController.PREVIEW_PRE_EVENT_MS + 500L)))
        // Peak after peakTransitionMs -> releases to REST
        assertEquals(
            BlossomArmPose.REST,
            poseOf(ctrl.tickPreview(start0 + BlossomEventGestureController.PREVIEW_PRE_EVENT_MS + ctrl.peakTransitionMs + 50L))
        )
        // Past total duration -> auto-stops cleanly
        ctrl.tickPreview(start0 + BlossomEventGestureController.PREVIEW_TOTAL_MS + 100L)
        assertFalse(ctrl.isPreviewActive)

        // 2. Cover & Settle: Pre-event -> HAND_OVER_MOUTH, Peak -> UPPER_CHEST_REST, Recovery -> REST
        val start1 = 50_000L
        ctrl.startPreview(
            routine = EventGestureRoutine.COVER_AND_SETTLE,
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            nowMs = start1,
            rng = Random(11)
        )
        val settleLeft = ctrl.autoControlledLeft
        fun settlePose(out: com.example.ui.components.EventGestureArmOutput): BlossomArmPose? =
            if (settleLeft) out.leftCommand else out.rightCommand

        assertEquals(BlossomArmPose.HAND_OVER_MOUTH, settlePose(ctrl.tickPreview(start1 + ctrl.preOnsetMs + 10L)))
        assertEquals(
            BlossomArmPose.UPPER_CHEST_REST,
            settlePose(ctrl.tickPreview(start1 + BlossomEventGestureController.PREVIEW_PRE_EVENT_MS + ctrl.peakTransitionMs + 10L))
        )
        assertEquals(
            BlossomArmPose.REST,
            settlePose(
                ctrl.tickPreview(
                    start1 + BlossomEventGestureController.PREVIEW_PRE_EVENT_MS +
                        BlossomEventGestureController.PREVIEW_PEAK_MS + ctrl.recoveryReleaseMs + 10L
                )
            )
        )
        ctrl.stopPreview()

        // 3. Quiet: never moves either arm away from REST
        val start2 = 90_000L
        ctrl.startPreview(
            routine = EventGestureRoutine.QUIET,
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            nowMs = start2,
            rng = Random(13)
        )
        for (dt in longArrayOf(0L, 2_500L, 8_500L, 14_000L, 25_000L)) {
            val out = ctrl.tickPreview(start2 + dt)
            assertFalse("Quiet routine must not emit non-REST gestures", out.hasCommands)
        }
        ctrl.stopPreview()
    }

    @Test
    fun ownershipRules_preservePrePosedArms_useSingleFreeArm_andCedeOnUserCommand() {
        val ctrl = BlossomEventGestureController()

        // 1. Pre-posed left arm -> only right arm is auto-controlled, left arm NEVER touched
        ctrl.onEventStarted(
            leftCurrentPose = BlossomArmPose.GRAB_BREAST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            enabled = true,
            rng = Random(2)
        )
        assertTrue(ctrl.userOwnedLeft)
        assertFalse(ctrl.autoControlledLeft)
        assertTrue(ctrl.autoControlledRight)

        val preOut = ctrl.evaluateTick(EventGesturePhase.PRE_EVENT, 5_000L)
        assertNull("Pre-posed left arm must never receive auto command", preOut.leftCommand)
        val endOut = ctrl.onEventEndedOrCancelled()
        assertNull("Pre-posed left arm must NOT be reset when event ends", endOut.leftCommand)
        assertEquals("Auto-controlled right arm must return to REST on event end", BlossomArmPose.REST, endOut.rightCommand)

        // 2. Both arms posed (or 2-hand spread) -> skips cleanly without taking either arm
        ctrl.onEventStarted(
            leftCurrentPose = BlossomArmPose.SPREAD_LABIA_2H,
            rightCurrentPose = BlossomArmPose.SPREAD_LABIA_2H,
            twoHandSpreadActive = true,
            enabled = true,
            rng = Random(3)
        )
        assertFalse(ctrl.autoControlledLeft)
        assertFalse(ctrl.autoControlledRight)
        assertFalse(ctrl.evaluateTick(EventGesturePhase.PRE_EVENT, 6_000L).hasCommands)
        assertFalse(ctrl.onEventEndedOrCancelled().hasCommands)

        // 3. Mid-event user arm command immediately cedes control; toggling OFF does not disturb user arm
        ctrl.onEventStarted(
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            enabled = true,
            rng = Random(4)
        )
        val tookLeft = ctrl.autoControlledLeft
        ctrl.onUserArmCommand(isLeft = tookLeft)
        assertFalse("Controller must cede auto control immediately on user arm command", ctrl.autoControlledLeft)
        assertFalse("Other arm remains untouched", ctrl.autoControlledRight)
        assertFalse(ctrl.evaluateTick(EventGesturePhase.PEAK, 6_000L).hasCommands)
        val disableOut = ctrl.onToggleDisabled()
        assertFalse("Disabling Event gestures must NOT reset user-taken arm", disableOut.hasCommands)
    }

    @Test
    fun viewportReopenContinuity_andPreviewReplay_preserveExactVariationWithoutChangingHeartRate() {
        val session = BlossomViewportSessionState()
        val initialBpm = session.heartRateBpm
        val initialWetness = session.arousalWetness
        val ctrl = session.eventGestureController

        // 1. Mid-event reopen calling onEventStarted again is a no-op (no re-roll!)
        ctrl.onEventStarted(
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            enabled = true,
            rng = Random(101)
        )
        val routineBefore = ctrl.activeRoutine
        val preMsBefore = ctrl.preOnsetMs
        val peakMsBefore = ctrl.peakTransitionMs
        val leftAutoBefore = ctrl.autoControlledLeft

        ctrl.onEventStarted(
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            enabled = true,
            rng = Random(999)
        )
        assertEquals(routineBefore, ctrl.activeRoutine)
        assertEquals(preMsBefore, ctrl.preOnsetMs)
        assertEquals(peakMsBefore, ctrl.peakTransitionMs)
        assertEquals(leftAutoBefore, ctrl.autoControlledLeft)
        ctrl.onEventEndedOrCancelled()

        // 2. Beta Lab Gesture Preview + Replay reproduces exact same side & timing without touching HR/physiology
        ctrl.startPreview(
            routine = EventGestureRoutine.COVER_AND_SETTLE,
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            nowMs = 1_000L,
            rng = Random(42)
        )
        val firstLeft = ctrl.autoControlledLeft
        val firstPreMs = ctrl.preOnsetMs
        val firstPeakMs = ctrl.peakTransitionMs
        val firstRecMs = ctrl.recoveryReleaseMs
        ctrl.stopPreview()

        ctrl.replayPreview(
            fallbackRoutine = EventGestureRoutine.COVER_AND_SETTLE,
            leftCurrentPose = BlossomArmPose.REST,
            rightCurrentPose = BlossomArmPose.REST,
            twoHandSpreadActive = false,
            nowMs = 20_000L,
            rng = Random(777)
        )
        assertEquals("Replay must reuse exact same arm side", firstLeft, ctrl.autoControlledLeft)
        assertEquals("Replay must reuse exact same pre-event onset timing", firstPreMs, ctrl.preOnsetMs)
        assertEquals("Replay must reuse exact same peak transition timing", firstPeakMs, ctrl.peakTransitionMs)
        assertEquals("Replay must reuse exact same recovery timing", firstRecMs, ctrl.recoveryReleaseMs)
        ctrl.stopPreview()

        // Verify preview never changed heart rate, wetness, or 136 BPM event flags
        assertEquals(initialBpm, session.heartRateBpm, 0f)
        assertEquals(initialWetness, session.arousalWetness, 0f)
        assertFalse(session.peakPreEventActive)
        assertFalse(session.peakEpisodeActive)
    }
}
// AI Studio sync refresh 2026-12-22
