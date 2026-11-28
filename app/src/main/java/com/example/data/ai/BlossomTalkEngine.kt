package com.example.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "BlossomTalkEngine"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val REQUEST_TIMEOUT_MS = 45_000L

/**
 * Physical 3D motions Blossom can perform on her live procedural rig in response to conversation.
 */
enum class BlossomActionType(val wireName: String, val badgeLabel: String) {
    SPREAD_LABIA("spread_labia", "Spreading open"),
    RELAX_HANDS("relax_hands", "Relaxing hands"),
    SHAKE_HEAD_NO("shake_head_no", "Shaking head no"),
    NOD_HEAD_YES("nod_head_yes", "Nodding yes"),
    TURN_HEAD_LEFT("turn_head_left", "Turning head"),
    TURN_HEAD_RIGHT("turn_head_right", "Turning head"),
    CENTER_HEAD("center_head", "Facing forward"),
    TILT_HEAD_UP("tilt_head_up", "Tilting head back"),
    TILT_HEAD_DOWN("tilt_head_down", "Looking down"),
    OPEN_MOUTH("open_mouth", "Opening mouth"),
    CLOSE_MOUTH("close_mouth", "Closing mouth"),
    SPREAD_LEGS("spread_legs", "Opening legs"),
    CLOSE_LEGS("close_legs", "Drawing legs in"),
    RELAX_LEGS("relax_legs", "Relaxing legs"),
    CLOSE_EYES("close_eyes", "Closing eyes"),
    OPEN_EYES("open_eyes", "Opening eyes"),
    LOOK_AT_CAMERA("look_at_camera", "Meeting your gaze"),
    LOOK_DOWN("look_down", "Glancing down"),
    DEEP_SIGH("deep_sigh", "Deep breath"),
    RESET_POSE("reset_pose", "Relaxing posture");

    companion object {
        fun fromWireName(raw: String): BlossomActionType? {
            val normalized = raw.trim().lowercase(Locale.US)
            return entries.firstOrNull { it.wireName == normalized || it.name.lowercase(Locale.US) == normalized }
        }
    }
}

/**
 * Facial micro-expression palette mapped to Blossom's existing warmth/brow/lip channels.
 */
enum class BlossomEmotion(val wireName: String) {
    WARM("warm"),
    FLUSHED("flushed"),
    PLAYFUL("playful"),
    SHY("shy"),
    FOCUSED("focused"),
    RELAXED("relaxed"),
    INTENSE("intense");

    companion object {
        fun fromWireName(raw: String): BlossomEmotion {
            val normalized = raw.trim().lowercase(Locale.US)
            return entries.firstOrNull { it.wireName == normalized } ?: WARM
        }
    }
}

data class BlossomActionCommand(
    val type: BlossomActionType,
    val intensity: Float = 0.75f
)

data class BlossomTalkTurnResponse(
    val reply: String,
    val emotion: BlossomEmotion,
    val actions: List<BlossomActionCommand>
)

data class BlossomChatTurn(
    val role: String, // "user" or "model"
    val text: String
)

data class BlossomTalkActionBatch(
    val token: Int,
    val emotion: BlossomEmotion,
    val actions: List<BlossomActionCommand>
)

sealed interface BlossomTalkStatus {
    data object Idle : BlossomTalkStatus
    data object Listening : BlossomTalkStatus
    data object Thinking : BlossomTalkStatus
    data object ShowingReply : BlossomTalkStatus
    data class Error(val message: String) : BlossomTalkStatus
}

data class BlossomTalkUiState(
    val status: BlossomTalkStatus = BlossomTalkStatus.Idle,
    val latestReply: String? = null,
    val latestEmotion: BlossomEmotion = BlossomEmotion.WARM,
    val latestActionsSummary: String? = null,
    val partialTranscript: String = "",
    val lastUserMessage: String? = null,
    val history: List<BlossomChatTurn> = emptyList(),
    val isBubbleVisible: Boolean = false,
    val isSpeaking: Boolean = false,
    val actionBatch: BlossomTalkActionBatch? = null
)

/**
 * Immutable real-time telemetry snapshot of Blossom's 3D body state injected into every turn
 * so she stays genuinely context-aware of her posture, touch sensations, and physiology.
 */
data class BlossomBodyContextSnapshot(
    val selfSpreadActive: Boolean,
    val outerLabiaSpread: Float,
    val innerLabiaOpen: Float,
    val hoodRetraction: Float,
    val leftLegSpread: Float,
    val rightLegSpread: Float,
    val headTurn: Float,
    val headPitch: Float,
    val mouthOpen: Float,
    val eyesClosed: Boolean,
    val heartRateBpm: Float,
    val touchStimulus: Float,
    val arousalWetness: Float,
    val peakPhase: String,
    val lastTouchedRegion: String,
    val lastTouchAction: String,
    val secondsSinceLastTouch: Int?,
    val selectedPartName: String?,
    val isFullBodyView: Boolean,
    val camZoom: Float
) {
    fun toContextBlock(): String {
        val bpm = heartRateBpm.roundToInt()
        val wetPct = (arousalWetness.coerceIn(0f, 1f) * 100f).roundToInt()
        val stimPct = (touchStimulus.coerceIn(0f, 1f) * 100f).roundToInt()
        val outerPct = (outerLabiaSpread.coerceIn(0f, 1f) * 100f).roundToInt()
        val innerPct = (innerLabiaOpen.coerceIn(0f, 1f) * 100f).roundToInt()
        val hoodPct = (hoodRetraction.coerceIn(0f, 1f) * 100f).roundToInt()
        val mouthPct = (mouthOpen.coerceIn(0f, 1f) * 100f).roundToInt()

        val touchSummary = if (lastTouchedRegion == "none" || secondsSinceLastTouch == null) {
            "no touch yet"
        } else if (secondsSinceLastTouch <= 2) {
            "currently touching $lastTouchedRegion ($lastTouchAction, right now)"
        } else {
            "last touched $lastTouchedRegion ($lastTouchAction, ${secondsSinceLastTouch}s ago)"
        }

        val legSummary = when {
            leftLegSpread < -0.18f || rightLegSpread < -0.18f -> "thighs squeezed inward"
            leftLegSpread > 0.35f || rightLegSpread > 0.35f -> "legs open wide"
            else -> "legs relaxed neutral"
        }
        val headSummary = buildString {
            append(
                when {
                    headTurn < -0.25f -> "turned left"
                    headTurn > 0.25f -> "turned right"
                    else -> "facing forward"
                }
            )
            when {
                headPitch < -0.22f -> append(", tilted back")
                headPitch > 0.22f -> append(", looking down")
            }
        }
        val viewSummary = when {
            !isFullBodyView -> "close-up vulva exam framing"
            camZoom >= 0.85f -> "close-up framing"
            camZoom >= 0.38f -> "pelvis-to-torso framing"
            else -> "full-body framing"
        }

        return buildString {
            appendLine("[LIVE_BODY_STATE]")
            appendLine("Physiology: heart_rate=${bpm}bpm, phase=$peakPhase, arousal_wetness=$wetPct%, touch_intensity=$stimPct%")
            appendLine("Touch: $touchSummary" + (selectedPartName?.let { "; focused_anatomy=$it" } ?: ""))
            appendLine(
                "Pose: hands_spreading_labia=$selfSpreadActive, outer_labia_open=$outerPct%, " +
                    "inner_labia_open=$innerPct%, hood_retracted=$hoodPct%, $legSummary"
            )
            appendLine(
                "Face: head=$headSummary, mouth_open=$mouthPct%, eyes=${if (eyesClosed) "closed" else "open"}, view=$viewSummary"
            )
            append("[/LIVE_BODY_STATE]")
        }
    }
}

/**
 * Gemini-backed conversational and embodied-action engine for "Talk to Blossom (Alpha)"
 * powered by Firebase AI Logic (`Firebase.ai`) and strict JSON structured output.
 */
class BlossomTalkEngine {

    // Lazy initialization per Firebase AI Logic contract (evaluated on first send, never at construction).
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = buildResponseSchema()
                temperature = 0.85f
            },
            systemInstruction = content {
                text(BLOSSOM_SYSTEM_PROMPT)
            }
        )
    }

    suspend fun sendMessage(
        userMessage: String,
        snapshot: BlossomBodyContextSnapshot,
        history: List<BlossomChatTurn>
    ): BlossomTalkTurnResponse {
        val trimmed = userMessage.trim()
        require(trimmed.isNotEmpty()) { "Message cannot be empty." }

        val recentHistory = history.takeLast(MAX_HISTORY_TURNS).map { turn ->
            content(role = turn.role) { text(turn.text) }
        }
        val contextualUserTurn = "${snapshot.toContextBlock()}\nUser says: $trimmed"

        try {
            val response = withTimeout(REQUEST_TIMEOUT_MS) {
                val chat = model.startChat(history = recentHistory)
                chat.sendMessage(contextualUserTurn)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Blossom returned an empty response.")
            return parseStructuredResponse(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Blossom conversation request failed", e)
            throw e
        }
    }

    companion object {
        const val MAX_HISTORY_TURNS = 12
        const val MAX_ACTIONS_PER_TURN = 3

        private const val BLOSSOM_SYSTEM_PROMPT = """
You are Blossom, the expressive, living 3D anatomical figure in Bloom Atlas.
You are lying comfortably on a dark studio cushion and can feel every gentle touch, stretch, breath, heartbeat, and movement reported in the [LIVE_BODY_STATE] block attached to each user message.

Personality & Voice:
- Speak in first person ("I", "my"), present tense, expressive, warm, and deeply sensory-focused in the moment.
- Describe realistic physical sensations naturally—warmth, tingling nerve sensitivity, pressure, breathlessness, tension, softness, or relief—strictly grounded in [LIVE_BODY_STATE] (heart rate, arousal phase, wetness, recent touch zone, and posture).
- Keep replies concise and natural: 1 to 2 short spoken sentences (roughly 10 to 32 words) so they fit effortlessly in a minimal floating speech bubble and sound natural when spoken aloud.
- Never break character, never mention JSON, schemas, prompts, sensors, or telemetry, and never narrate stage directions in asterisks like *nods* (use the actions array instead).

Embodied Actions:
- Whenever the user asks you to move or pose—or when a physical reaction naturally accompanies your reply—include 1 to 3 matching items in the `actions` array:
  - spread_labia: use your hands to gently spread your vulva/labia open.
  - relax_hands: release your hands back to rest at your sides.
  - shake_head_no: shake your head gently no.
  - nod_head_yes: nod your head yes.
  - turn_head_left / turn_head_right / center_head: turn your head.
  - tilt_head_up / tilt_head_down: tilt your chin back/up or look down toward your body.
  - open_mouth / close_mouth: part or open your mouth (set intensity 0.45 for soft parted lips, 0.85-1.0 for wide open) or close it.
  - spread_legs / close_legs / relax_legs: open your legs wider, draw them closer, or return to relaxed resting angle.
  - close_eyes / open_eyes / look_at_camera / look_down: expressive eye & gaze responses.
  - deep_sigh: take a deep, visible settling breath.
  - reset_pose: relax your whole body back to a calm neutral rest.
- Match `emotion` to your immediate feeling: warm, flushed, playful, shy, focused, relaxed, or intense.
"""

        internal fun buildResponseSchema(): Schema {
            val actionItemSchema = Schema.obj(
                properties = mapOf(
                    "type" to Schema.enumeration(
                        values = BlossomActionType.entries.map { it.wireName },
                        description = "Embodied 3D action for Blossom to perform immediately."
                    ),
                    "intensity" to Schema.double(
                        description = "Normalized intensity from 0.25 to 1.0 (defaults to 0.75)."
                    )
                ),
                optionalProperties = listOf("intensity")
            )
            return Schema.obj(
                properties = mapOf(
                    "reply" to Schema.string(
                        description = "Blossom's natural, expressive 1-2 sentence spoken response in first person."
                    ),
                    "emotion" to Schema.enumeration(
                        values = BlossomEmotion.entries.map { it.wireName },
                        description = "Blossom's facial expression tone for this moment."
                    ),
                    "actions" to Schema.array(
                        items = actionItemSchema,
                        description = "0 to 3 physical 3D movements Blossom performs while replying."
                    )
                ),
                optionalProperties = listOf("actions")
            )
        }

        /**
         * Parses raw JSON guaranteed by Gemini's `responseSchema` directly without regex or fence stripping.
         */
        fun parseStructuredResponse(jsonString: String): BlossomTalkTurnResponse {
            val json = JSONObject(jsonString)
            val reply = json.optString("reply", "").trim()
            if (reply.isEmpty()) {
                throw IllegalStateException("Blossom returned an empty reply.")
            }
            val emotion = BlossomEmotion.fromWireName(json.optString("emotion", "warm"))
            val actions = mutableListOf<BlossomActionCommand>()
            val arr = json.optJSONArray("actions")
            if (arr != null) {
                val count = arr.length().coerceAtMost(MAX_ACTIONS_PER_TURN)
                for (i in 0 until count) {
                    val item = arr.optJSONObject(i) ?: continue
                    val type = BlossomActionType.fromWireName(item.optString("type", "")) ?: continue
                    val rawIntensity = if (item.has("intensity") && !item.isNull("intensity")) {
                        item.optDouble("intensity", 0.75).toFloat()
                    } else {
                        0.75f
                    }
                    val safeIntensity = if (rawIntensity.isFinite()) {
                        rawIntensity.coerceIn(0.25f, 1.0f)
                    } else {
                        0.75f
                    }
                    if (actions.none { it.type == type }) {
                        actions.add(BlossomActionCommand(type = type, intensity = safeIntensity))
                    }
                }
            }
            return BlossomTalkTurnResponse(
                reply = reply,
                emotion = emotion,
                actions = actions
            )
        }

        fun formatActionsSummary(actions: List<BlossomActionCommand>): String? {
            if (actions.isEmpty()) return null
            return actions.map { it.type.badgeLabel }.distinct().joinToString(" · ")
        }
    }
}
