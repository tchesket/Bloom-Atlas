package com.example

import com.example.data.ai.BlossomActionCommand
import com.example.data.ai.BlossomActionType
import com.example.data.ai.BlossomEmotion
import com.example.data.ai.BlossomTalkEngine
import com.example.data.repository.UserPreferencesState
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.viewmodel.AtlasUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlossomTalkUnitTest {

    @Test
    fun parseStructuredResponse_extractsReplyEmotionAndClampedActions() {
        val json = """
            {
              "reply": "Mm, let me open up gently for you.",
              "emotion": "flushed",
              "actions": [
                {"type": "spread_labia", "intensity": 1.8},
                {"type": "open_mouth", "intensity": 0.1},
                {"type": "spread_labia", "intensity": 0.9},
                {"type": "unknown_gesture", "intensity": 0.5}
              ]
            }
        """.trimIndent()

        val parsed = BlossomTalkEngine.parseStructuredResponse(json)
        assertEquals("Mm, let me open up gently for you.", parsed.reply)
        assertEquals(BlossomEmotion.FLUSHED, parsed.emotion)
        assertEquals(2, parsed.actions.size)
        assertEquals(BlossomActionType.SPREAD_LABIA, parsed.actions[0].type)
        assertEquals(1.0f, parsed.actions[0].intensity, 0.0001f)
        assertEquals(BlossomActionType.OPEN_MOUTH, parsed.actions[1].type)
        assertEquals(0.25f, parsed.actions[1].intensity, 0.0001f)
    }

    @Test
    fun parseStructuredResponse_respectsMaxActionsCapAndDefaultIntensity() {
        val json = """
            {
              "reply": "Taking a slow breath.",
              "emotion": "relaxed",
              "actions": [
                {"type": "deep_sigh"},
                {"type": "close_eyes", "intensity": 0.7},
                {"type": "relax_legs", "intensity": 0.6},
                {"type": "nod_head_yes", "intensity": 0.8}
              ]
            }
        """.trimIndent()

        val parsed = BlossomTalkEngine.parseStructuredResponse(json)
        assertEquals(BlossomTalkEngine.MAX_ACTIONS_PER_TURN, parsed.actions.size)
        assertEquals(0.75f, parsed.actions[0].intensity, 0.0001f)
    }

    @Test(expected = IllegalStateException::class)
    fun parseStructuredResponse_rejectsBlankReply() {
        val json = """{"reply": "   ", "emotion": "warm", "actions": []}"""
        BlossomTalkEngine.parseStructuredResponse(json)
    }

    @Test
    fun formatActionsSummary_joinsDistinctLabelsOrReturnsNull() {
        assertNull(BlossomTalkEngine.formatActionsSummary(emptyList()))

        val summary = BlossomTalkEngine.formatActionsSummary(
            listOf(
                BlossomActionCommand(BlossomActionType.TURN_HEAD_LEFT, 0.7f),
                BlossomActionCommand(BlossomActionType.TURN_HEAD_RIGHT, 0.7f),
                BlossomActionCommand(BlossomActionType.OPEN_MOUTH, 0.6f)
            )
        )
        assertEquals("Turning head · Opening mouth", summary)
    }

    @Test
    fun bodyContextSnapshot_reflectsLivePhysiologyPostureAndTouch() {
        val session = BlossomViewportSessionState()
        session.blossomSpreadPoseActive = true
        session.leftOuterSpread = 0.72f
        session.leftInnerOpen = 0.65f
        session.hoodRetraction = 0.40f
        session.leftLegSpread = 0.55f
        session.headTurn = -0.40f
        session.headPitch = 0.30f
        session.manualMouthOpen = 0.50f
        session.eyeBlink = 0.90f
        session.heartRateBpm = 144.2f
        session.touchStimulus = 0.88f
        session.arousalWetness = 0.82f
        session.peakEpisodeActive = true
        session.recordTouchTelemetry(
            regionLabel = "Clitoral Glans",
            actionType = "gentle glide and stretch",
            nowMs = 10_000L
        )

        val snapshot = session.captureBodyContextSnapshot(
            selectedPartName = "Clitoral Glans",
            nowMs = 11_200L
        )
        val block = snapshot.toContextBlock()

        assertTrue(snapshot.selfSpreadActive)
        assertEquals("peak_climax", snapshot.peakPhase)
        assertEquals(1, snapshot.secondsSinceLastTouch)
        assertTrue(block.contains("heart_rate=144bpm"))
        assertTrue(block.contains("phase=peak_climax"))
        assertTrue(block.contains("arousal_wetness=82%"))
        assertTrue(block.contains("currently touching Clitoral Glans"))
        assertTrue(block.contains("legs open wide"))
        assertTrue(block.contains("turned left, looking down"))
        assertTrue(block.contains("eyes=closed"))
    }

    @Test
    fun alphaTalkFeature_isOptInOffByDefault() {
        val prefs = UserPreferencesState()
        assertFalse(prefs.talkToBlossomAlphaEnabled)
        assertTrue(prefs.talkToBlossomVoiceEnabled)

        val uiState = AtlasUiState()
        assertFalse(uiState.talkToBlossomAlphaEnabled)
        assertTrue(uiState.talkToBlossomVoiceEnabled)
        assertFalse(uiState.talkState.isBubbleVisible)
    }
}
