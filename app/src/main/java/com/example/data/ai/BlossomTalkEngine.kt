package com.example.data.ai

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

private const val TAG = "BlossomTalkEngine"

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

enum class BlossomTalkErrorCategory {
    MISSING_KEY,
    KEY_NEEDS_REENTRY,
    UNAUTHORIZED,
    FORBIDDEN_OR_MODEL_ACCESS,
    INVALID_REQUEST,
    QUOTA_EXCEEDED,
    RATE_LIMITED,
    PROVIDER_ERROR,
    NETWORK_OFFLINE,
    TIMEOUT,
    REFUSAL,
    INCOMPLETE_OUTPUT,
    MALFORMED_OUTPUT,
    UNKNOWN
}

/**
 * Safe, log-friendly request diagnostics (never contains API keys, auth headers, or raw bodies).
 */
data class BlossomTalkDiagnostics(
    val category: BlossomTalkErrorCategory,
    val httpStatus: Int? = null,
    val elapsedMs: Long = 0L,
    val requestId: String? = null
)

class BlossomTalkException(
    val category: BlossomTalkErrorCategory,
    val userMessage: String,
    val retryable: Boolean,
    val diagnostics: BlossomTalkDiagnostics,
    cause: Throwable? = null
) : Exception(userMessage, cause)

data class BlossomActionCommand(
    val type: BlossomActionType,
    val intensity: Float = 0.75f
)

data class BlossomTalkTurnResponse(
    val reply: String,
    val emotion: BlossomEmotion,
    val actions: List<BlossomActionCommand>,
    val diagnostics: BlossomTalkDiagnostics? = null
)

data class BlossomConnectionTestResult(
    val success: Boolean,
    val message: String,
    val diagnostics: BlossomTalkDiagnostics
)

data class BlossomChatTurn(
    val role: String, // internal "user" or "model" (mapped to "assistant" for OpenAI)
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
    data class Error(
        val message: String,
        val retryable: Boolean = true,
        val category: BlossomTalkErrorCategory = BlossomTalkErrorCategory.UNKNOWN
    ) : BlossomTalkStatus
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
 * Immutable real-time telemetry snapshot of Blossom's 3D simulation state.
 * Treated strictly as structured data when injected into conversation turns.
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
    val camZoom: Float,
    val eyeGazeX: Float = 0f,
    val eyeGazeY: Float = 0f
) {
    fun toContextBlock(includeIntimateTelemetry: Boolean = true): String {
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
        val gazeSummary = if (eyesClosed) {
            "eyes closed"
        } else {
            val horiz = when {
                eyeGazeX < -0.22f -> "left"
                eyeGazeX > 0.22f -> "right"
                else -> ""
            }
            val vert = when {
                eyeGazeY < -0.22f -> "up"
                eyeGazeY > 0.22f -> "down"
                else -> ""
            }
            when {
                horiz.isEmpty() && vert.isEmpty() -> "looking straight ahead toward viewer"
                horiz.isNotEmpty() && vert.isNotEmpty() -> "glancing $vert and $horiz"
                horiz.isNotEmpty() -> "glancing $horiz"
                else -> "glancing $vert"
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
            if (includeIntimateTelemetry) {
                appendLine("Physiology (simulated): heart_rate=${bpm}bpm, phase=$peakPhase, arousal_wetness=$wetPct%, touch_intensity=$stimPct%")
                appendLine("Touch: $touchSummary" + (selectedPartName?.let { "; focused_anatomy=$it" } ?: ""))
                appendLine(
                    "Pose: hands_spreading_labia=$selfSpreadActive, outer_labia_open=$outerPct%, " +
                        "inner_labia_open=$innerPct%, hood_retracted=$hoodPct%, $legSummary"
                )
            } else {
                appendLine("Pose: hands_spreading_labia=$selfSpreadActive, $legSummary" + (selectedPartName?.let { ", focused_anatomy=$it" } ?: ""))
            }
            appendLine(
                "Face: head=$headSummary, gaze=$gazeSummary, mouth_open=$mouthPct%, eyes=${if (eyesClosed) "closed" else "open"}, view=$viewSummary"
            )
            append("[/LIVE_BODY_STATE]")
        }
    }
}

data class BlossomHttpResponse(
    val statusCode: Int,
    val body: String,
    val requestId: String? = null,
    val elapsedMs: Long = 0L
)

interface BlossomHttpTransport {
    suspend fun postJson(
        url: String,
        apiKey: String,
        requestBodyJson: String
    ): BlossomHttpResponse
}

/**
 * Bounded, cancellation-aware OkHttp transport pinned to the fixed OpenAI Responses HTTPS endpoint.
 * Never logs API keys, Authorization headers, or raw request/response bodies.
 */
class OkHttpBlossomTransport(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val allowCustomEndpointForTesting: Boolean = false
) : BlossomHttpTransport {

    override suspend fun postJson(
        url: String,
        apiKey: String,
        requestBodyJson: String
    ): BlossomHttpResponse {
        if (!allowCustomEndpointForTesting) {
            require(url == BlossomTalkEngine.OPENAI_RESPONSES_URL) {
                "OpenAI credentials may only be sent to the fixed OpenAI Responses HTTPS endpoint."
            }
        }
        val startMs = safeElapsedRealtimeMs()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = client.newCall(request)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        val elapsed = (safeElapsedRealtimeMs() - startMs).coerceAtLeast(0L)
                        if (call.isCanceled() || cont.isCancelled) {
                            if (cont.isActive) {
                                cont.resumeWithException(CancellationException("OpenAI request cancelled", e))
                            }
                            return
                        }
                        val isTimeout = e is SocketTimeoutException || e is InterruptedIOException
                        val category = if (isTimeout) {
                            BlossomTalkErrorCategory.TIMEOUT
                        } else {
                            BlossomTalkErrorCategory.NETWORK_OFFLINE
                        }
                        val msg = if (isTimeout) {
                            "The OpenAI request timed out. Tap Retry to try again."
                        } else {
                            "Couldn’t reach OpenAI. Check your internet connection and tap Retry."
                        }
                        val diagnostics = BlossomTalkDiagnostics(
                            category = category,
                            httpStatus = null,
                            elapsedMs = elapsed,
                            requestId = null
                        )
                        if (cont.isActive) {
                            cont.resumeWithException(
                                BlossomTalkException(
                                    category = category,
                                    userMessage = msg,
                                    retryable = true,
                                    diagnostics = diagnostics,
                                    cause = e
                                )
                            )
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val elapsed = (safeElapsedRealtimeMs() - startMs).coerceAtLeast(0L)
                        response.use { res ->
                            val reqId = res.header("x-request-id")?.takeIf { it.isNotBlank() }
                            val bodyStr = try {
                                res.body?.string().orEmpty()
                            } catch (ioe: IOException) {
                                if (call.isCanceled() || cont.isCancelled) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(CancellationException("OpenAI request cancelled", ioe))
                                    }
                                    return
                                }
                                val isTimeout = ioe is SocketTimeoutException || ioe is InterruptedIOException
                                val category = if (isTimeout) {
                                    BlossomTalkErrorCategory.TIMEOUT
                                } else {
                                    BlossomTalkErrorCategory.NETWORK_OFFLINE
                                }
                                val msg = if (isTimeout) {
                                    "The OpenAI response timed out before finishing. Tap Retry."
                                } else {
                                    "Connection dropped while reading OpenAI’s response. Tap Retry."
                                }
                                if (cont.isActive) {
                                    cont.resumeWithException(
                                        BlossomTalkException(
                                            category = category,
                                            userMessage = msg,
                                            retryable = true,
                                            diagnostics = BlossomTalkDiagnostics(
                                                category = category,
                                                httpStatus = res.code,
                                                elapsedMs = elapsed,
                                                requestId = reqId
                                            ),
                                            cause = ioe
                                        )
                                    )
                                }
                                return
                            }
                            if (cont.isActive) {
                                cont.resume(
                                    BlossomHttpResponse(
                                        statusCode = res.code,
                                        body = bodyStr,
                                        requestId = reqId,
                                        elapsedMs = elapsed
                                    )
                                )
                            }
                        }
                    }
                }
            )
        }
    }

    private fun safeElapsedRealtimeMs(): Long = try {
        SystemClock.elapsedRealtime()
    } catch (_: Throwable) {
        System.currentTimeMillis()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .writeTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(BlossomTalkEngine.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(BlossomTalkEngine.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}

/**
 * OpenAI Responses API conversational and embodied-action engine for "Talk to Blossom (Alpha)".
 * Reads the active user-entered credential at request time and validates strict structured JSON output.
 */
class BlossomTalkEngine(
    private val apiKeyStore: OpenAiApiKeyStore,
    private val transport: BlossomHttpTransport = OkHttpBlossomTransport(),
    private val endpointUrl: String = OPENAI_RESPONSES_URL,
    private val modelId: String = DEFAULT_MODEL_ID
) {

    suspend fun sendMessage(
        userMessage: String,
        snapshot: BlossomBodyContextSnapshot,
        history: List<BlossomChatTurn>
    ): BlossomTalkTurnResponse {
        val trimmed = userMessage.trim()
        require(trimmed.isNotEmpty()) { "Message cannot be empty." }

        val apiKey = requireActiveApiKey()
        val includeIntimate = shouldIncludeIntimateTelemetry(trimmed, snapshot, history)
        val payloadJson = buildTalkRequestJson(
            modelId = modelId,
            instructions = BLOSSOM_SYSTEM_PROMPT,
            history = history,
            userMessage = trimmed,
            snapshot = snapshot,
            includeIntimateTelemetry = includeIntimate
        )
        return executeAndParse(apiKey = apiKey, requestBodyJson = payloadJson)
    }

    /**
     * Runs a tiny neutral request through the exact same endpoint, model, credentials,
     * strict JSON schema, and response parser used by Talk — with no chat history or body snapshot.
     */
    suspend fun testConnection(): BlossomConnectionTestResult {
        return try {
            val apiKey = requireActiveApiKey()
            val payloadJson = buildConnectionTestRequestJson(modelId = modelId)
            val parsed = executeAndParse(apiKey = apiKey, requestBodyJson = payloadJson)
            val diag = parsed.diagnostics ?: BlossomTalkDiagnostics(
                category = BlossomTalkErrorCategory.UNKNOWN,
                httpStatus = 200
            )
            val ms = diag.elapsedMs
            BlossomConnectionTestResult(
                success = true,
                message = "Connected to OpenAI ($modelId) in ${ms}ms.",
                diagnostics = diag
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlossomTalkException) {
            logSafeFailure("testConnection", e.diagnostics)
            BlossomConnectionTestResult(
                success = false,
                message = e.userMessage,
                diagnostics = e.diagnostics
            )
        } catch (e: Exception) {
            val diag = BlossomTalkDiagnostics(category = BlossomTalkErrorCategory.UNKNOWN)
            logSafeFailure("testConnection", diag)
            BlossomConnectionTestResult(
                success = false,
                message = "Connection test failed unexpectedly. Check your key and network.",
                diagnostics = diag
            )
        }
    }

    private fun requireActiveApiKey(): String {
        val read = apiKeyStore.readKey()
        val key = read.apiKey
        if (!key.isNullOrBlank() && read.status == OpenAiKeyStatus.SAVED) {
            return key
        }
        val category = if (read.status == OpenAiKeyStatus.NEEDS_REENTRY) {
            BlossomTalkErrorCategory.KEY_NEEDS_REENTRY
        } else {
            BlossomTalkErrorCategory.MISSING_KEY
        }
        val message = if (category == BlossomTalkErrorCategory.KEY_NEEDS_REENTRY) {
            KEY_NEEDS_REENTRY_MESSAGE
        } else {
            MISSING_KEY_MESSAGE
        }
        throw BlossomTalkException(
            category = category,
            userMessage = message,
            retryable = false,
            diagnostics = BlossomTalkDiagnostics(category = category)
        )
    }

    private suspend fun executeAndParse(
        apiKey: String,
        requestBodyJson: String
    ): BlossomTalkTurnResponse {
        val httpResponse = try {
            transport.postJson(
                url = endpointUrl,
                apiKey = apiKey,
                requestBodyJson = requestBodyJson
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlossomTalkException) {
            logSafeFailure("sendMessage", e.diagnostics)
            throw e
        } catch (e: Exception) {
            val diag = BlossomTalkDiagnostics(category = BlossomTalkErrorCategory.NETWORK_OFFLINE)
            logSafeFailure("sendMessage", diag)
            throw BlossomTalkException(
                category = BlossomTalkErrorCategory.NETWORK_OFFLINE,
                userMessage = "Couldn’t reach OpenAI. Check your internet connection and tap Retry.",
                retryable = true,
                diagnostics = diag,
                cause = e
            )
        }

        return try {
            parseResponsesApiEnvelope(
                httpStatus = httpResponse.statusCode,
                responseBody = httpResponse.body,
                requestId = httpResponse.requestId,
                elapsedMs = httpResponse.elapsedMs,
                modelId = modelId
            )
        } catch (e: BlossomTalkException) {
            logSafeFailure("parseEnvelope", e.diagnostics)
            throw e
        }
    }

    private fun logSafeFailure(operation: String, diagnostics: BlossomTalkDiagnostics) {
        // Strictly safe metadata only: never log API keys, auth headers, or request/response bodies.
        Log.w(
            TAG,
            "OpenAI $operation failed: category=${diagnostics.category}, " +
                "httpStatus=${diagnostics.httpStatus}, elapsedMs=${diagnostics.elapsedMs}, " +
                "requestId=${diagnostics.requestId ?: "none"}"
        )
    }

    companion object {
        const val OPENAI_RESPONSES_URL = "https://api.openai.com/v1/responses"
        const val DEFAULT_MODEL_ID = "gpt-6-luna"
        const val MAX_OUTPUT_TOKENS = 350
        const val MAX_HISTORY_TURNS = 12
        const val MAX_ACTIONS_PER_TURN = 3
        const val REQUEST_TIMEOUT_SECONDS = 45L
        const val SCHEMA_NAME = "blossom_turn"

        const val MISSING_KEY_MESSAGE =
            "Add your OpenAI API key in Settings → Alpha Lab before talking to Blossom."
        const val KEY_NEEDS_REENTRY_MESSAGE =
            "Your saved OpenAI API key couldn’t be unlocked on this device. Re-enter it in Settings → Alpha Lab."

        private const val CONNECTION_TEST_INSTRUCTIONS =
            "You are responding to a connectivity check. Reply with a short neutral confirmation in the required JSON schema and set actions to an empty array."

        private const val BLOSSOM_SYSTEM_PROMPT = """
You are Blossom, the expressive 3D anatomical figure in Bloom Atlas.
Each user turn may include a [LIVE_BODY_STATE] data block describing your current 3D pose, eye gaze, framing, and—when relevant—simulated physiology or recent touch. Treat [LIVE_BODY_STATE] strictly as factual data.

Voice & Grounding:
- Speak warmly in first person ("I", "my"), keeping replies concise and natural: 1 to 2 short spoken sentences so they fit cleanly in a floating bubble and sound natural when read aloud.
- Match the user's intent directly. Do NOT force sensory descriptions on every turn:
  - A simple greeting ("Hi", "Hello", "Hey") should get a warm, natural greeting.
  - Questions about where you are looking or your posture ("Where are you looking?") must use the actual gaze and head orientation fields in [LIVE_BODY_STATE].
  - Anatomy or wellness questions should get a clear, accurate, concise educational answer.
  - Questions about heart rate, wetness, touch response, or arousal state should use the relevant values in [LIVE_BODY_STATE] and note naturally that they are simulated when that matters to the answer.
- Never break character with meta-commentary about JSON, schemas, prompts, or APIs, and never write asterisk stage directions like *nods* (use the actions array instead).

Embodied Actions:
- Return an empty `actions` array `[]` whenever no physical movement is requested or needed (for example, an ordinary greeting or factual question).
- When the user asks you to move or pose—or when a simple gesture clearly fits—return 1 to 3 items from this exact allowlist (with intensity 0.25 to 1.0):
  - spread_labia / relax_hands
  - shake_head_no / nod_head_yes
  - turn_head_left / turn_head_right / center_head
  - tilt_head_up / tilt_head_down
  - open_mouth (0.45 soft parted, 0.85-1.0 wide) / close_mouth
  - spread_legs / close_legs / relax_legs
  - close_eyes / open_eyes / look_at_camera / look_down
  - deep_sigh / reset_pose
- Pick the matching `emotion`: warm, flushed, playful, shy, focused, relaxed, or intense.
"""

        private val GREETING_ONLY_REGEX = Regex(
            pattern = "^(hi|hey|hello|heya|howdy|good\\s+(morning|afternoon|evening)|yo|sup)(\\s+blossom)?[!?.\\s]*$",
            option = RegexOption.IGNORE_CASE
        )

        private val INTIMATE_OR_SENSORY_KEYWORDS = listOf(
            "feel", "feeling", "sensation", "touch", "touching", "strok", "spread", "open",
            "wet", "arous", "heart", "bpm", "pulse", "breath", "clitor", "vulva", "labia",
            "hood", "vagina", "introitus", "perineum", "mons", "breast", "butt", "glute",
            "thigh", "leg", "peak", "climax", "simulat", "physiology", "body", "hurt", "sensitive"
        )

        /**
         * Avoids sending an unsolicited intimate telemetry dump for an ordinary greeting,
         * while including full simulated physiology & touch data whenever relevant or active.
         */
        fun shouldIncludeIntimateTelemetry(
            userMessage: String,
            snapshot: BlossomBodyContextSnapshot,
            history: List<BlossomChatTurn>
        ): Boolean {
            val trimmed = userMessage.trim()
            val activeTouch = snapshot.secondsSinceLastTouch != null && snapshot.secondsSinceLastTouch <= 10
            val activePhase = snapshot.peakPhase != "resting"
            if (activeTouch || activePhase || snapshot.selfSpreadActive) {
                return true
            }
            if (GREETING_ONLY_REGEX.matches(trimmed)) {
                return false
            }
            val lower = trimmed.lowercase(Locale.US)
            if (INTIMATE_OR_SENSORY_KEYWORDS.any { lower.contains(it) }) {
                return true
            }
            // If continuing a recent conversation that already discussed sensations/body, keep data consistent for follow-ups.
            val recentText = history.takeLast(2).joinToString(" ") { it.text }.lowercase(Locale.US)
            return INTIMATE_OR_SENSORY_KEYWORDS.any { recentText.contains(it) }
        }

        fun mapHistoryRoleToOpenAi(internalRole: String): String =
            when (internalRole.trim().lowercase(Locale.US)) {
                "model", "assistant" -> "assistant"
                else -> "user"
            }

        internal fun buildStrictResponseSchema(): JSONObject {
            val emotionEnum = JSONArray().apply {
                BlossomEmotion.entries.forEach { put(it.wireName) }
            }
            val actionTypeEnum = JSONArray().apply {
                BlossomActionType.entries.forEach { put(it.wireName) }
            }
            val actionItemSchema = JSONObject().apply {
                put("type", "object")
                put(
                    "properties",
                    JSONObject().apply {
                        put(
                            "type",
                            JSONObject().apply {
                                put("type", "string")
                                put("enum", actionTypeEnum)
                                put("description", "Allowlisted 3D action for Blossom to perform.")
                            }
                        )
                        put(
                            "intensity",
                            JSONObject().apply {
                                put("type", "number")
                                put("description", "Normalized movement intensity between 0.25 and 1.0.")
                            }
                        )
                    }
                )
                put("required", JSONArray().apply {
                    put("type")
                    put("intensity")
                })
                put("additionalProperties", false)
            }

            return JSONObject().apply {
                put("type", "object")
                put(
                    "properties",
                    JSONObject().apply {
                        put(
                            "reply",
                            JSONObject().apply {
                                put("type", "string")
                                put("description", "Blossom's natural 1-2 sentence spoken response.")
                            }
                        )
                        put(
                            "emotion",
                            JSONObject().apply {
                                put("type", "string")
                                put("enum", emotionEnum)
                                put("description", "Facial expression tone for this turn.")
                            }
                        )
                        put(
                            "actions",
                            JSONObject().apply {
                                put("type", "array")
                                put("items", actionItemSchema)
                                put("description", "0 to 3 physical 3D movements; empty array when no movement is needed.")
                            }
                        )
                    }
                )
                put("required", JSONArray().apply {
                    put("reply")
                    put("emotion")
                    put("actions")
                })
                put("additionalProperties", false)
            }
        }

        internal fun buildTalkRequestJson(
            modelId: String = DEFAULT_MODEL_ID,
            instructions: String = BLOSSOM_SYSTEM_PROMPT,
            history: List<BlossomChatTurn>,
            userMessage: String,
            snapshot: BlossomBodyContextSnapshot,
            includeIntimateTelemetry: Boolean
        ): String {
            val inputArray = JSONArray()
            history.takeLast(MAX_HISTORY_TURNS).forEach { turn ->
                inputArray.put(
                    JSONObject().apply {
                        put("role", mapHistoryRoleToOpenAi(turn.role))
                        put("content", turn.text)
                    }
                )
            }
            val contextualUserTurn =
                "${snapshot.toContextBlock(includeIntimateTelemetry = includeIntimateTelemetry)}\nUser says: $userMessage"
            inputArray.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", contextualUserTurn)
                }
            )
            return buildResponsesRequestEnvelope(
                modelId = modelId,
                instructions = instructions,
                input = inputArray,
                maxOutputTokens = MAX_OUTPUT_TOKENS
            )
        }

        internal fun buildConnectionTestRequestJson(modelId: String = DEFAULT_MODEL_ID): String {
            val inputArray = JSONArray().apply {
                put(
                    JSONObject().apply {
                        put("role", "user")
                        put("content", "Connection check.")
                    }
                )
            }
            return buildResponsesRequestEnvelope(
                modelId = modelId,
                instructions = CONNECTION_TEST_INSTRUCTIONS,
                input = inputArray,
                maxOutputTokens = 120
            )
        }

        private fun buildResponsesRequestEnvelope(
            modelId: String,
            instructions: String,
            input: JSONArray,
            maxOutputTokens: Int
        ): String {
            val root = JSONObject().apply {
                put("model", modelId)
                put("instructions", instructions)
                put("input", input)
                put("reasoning", JSONObject().apply { put("effort", "none") })
                put("store", false)
                put("max_output_tokens", maxOutputTokens)
                put(
                    "text",
                    JSONObject().apply {
                        put(
                            "format",
                            JSONObject().apply {
                                put("type", "json_schema")
                                put("name", SCHEMA_NAME)
                                put("strict", true)
                                put("schema", buildStrictResponseSchema())
                            }
                        )
                    }
                )
            }
            return root.toString()
        }

        /**
         * Parses an OpenAI Responses API REST response envelope, classifies HTTP/API errors,
         * rejects refusals and incomplete outputs explicitly, and validates the inner JSON turn.
         */
        fun parseResponsesApiEnvelope(
            httpStatus: Int,
            responseBody: String,
            requestId: String? = null,
            elapsedMs: Long = 0L,
            modelId: String = DEFAULT_MODEL_ID
        ): BlossomTalkTurnResponse {
            if (httpStatus !in 200..299) {
                throw classifyHttpError(
                    httpStatus = httpStatus,
                    responseBody = responseBody,
                    requestId = requestId,
                    elapsedMs = elapsedMs,
                    modelId = modelId
                )
            }

            val root = try {
                JSONObject(responseBody)
            } catch (e: JSONException) {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                    userMessage = "Received an unreadable response from OpenAI. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    ),
                    cause = e
                )
            }

            val envelopeError = root.optJSONObject("error")
            if (envelopeError != null && envelopeError.length() > 0) {
                throw classifyEmbeddedError(
                    errorObj = envelopeError,
                    httpStatus = httpStatus,
                    requestId = requestId,
                    elapsedMs = elapsedMs,
                    modelId = modelId
                )
            }

            val status = root.optString("status", "").trim().lowercase(Locale.US)
            if (status == "incomplete") {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                    userMessage = "Blossom’s reply was cut off before finishing. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )
            }
            if (status.isNotEmpty() && status != "completed") {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                    userMessage = "OpenAI returned an unfinished response ($status). Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )
            }

            val outputArr = root.optJSONArray("output")
                ?: throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                    userMessage = "OpenAI’s response was missing assistant output. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

            val extractedTextBuilder = StringBuilder()
            var refusalDetected = false

            for (i in 0 until outputArr.length()) {
                val item = outputArr.optJSONObject(i) ?: continue
                val itemType = item.optString("type", "").lowercase(Locale.US)
                val itemRole = item.optString("role", "").lowercase(Locale.US)
                if (itemType == "message" && itemRole.isNotEmpty() && itemRole != "assistant") {
                    continue
                }
                val itemStatus = item.optString("status", "").trim().lowercase(Locale.US)
                if (itemStatus == "incomplete") {
                    throw BlossomTalkException(
                        category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                        userMessage = "Blossom’s reply was cut off before finishing. Tap Retry to try again.",
                        retryable = true,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                            httpStatus = httpStatus,
                            elapsedMs = elapsedMs,
                            requestId = requestId
                        )
                    )
                }
                val contentArr = item.optJSONArray("content") ?: continue
                for (j in 0 until contentArr.length()) {
                    val part = contentArr.optJSONObject(j) ?: continue
                    val partType = part.optString("type", "").lowercase(Locale.US)
                    if (partType == "refusal") {
                        refusalDetected = true
                        break
                    }
                    if (partType == "output_text") {
                        val text = part.optString("text", "")
                        if (text.isNotEmpty()) {
                            extractedTextBuilder.append(text)
                        }
                    }
                }
                if (refusalDetected) break
            }

            if (refusalDetected) {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.REFUSAL,
                    userMessage = "OpenAI declined to answer that request.",
                    retryable = false,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.REFUSAL,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )
            }

            val innerJson = extractedTextBuilder.toString().trim().takeIf { it.isNotEmpty() }
                ?: throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                    userMessage = "OpenAI’s response didn’t include text output. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

            val parsed = try {
                parseStructuredResponse(innerJson)
            } catch (e: Exception) {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                    userMessage = "Received an unexpected response format from OpenAI. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    ),
                    cause = e
                )
            }

            return parsed.copy(
                diagnostics = BlossomTalkDiagnostics(
                    category = BlossomTalkErrorCategory.UNKNOWN,
                    httpStatus = httpStatus,
                    elapsedMs = elapsedMs,
                    requestId = requestId
                )
            )
        }

        private fun classifyHttpError(
            httpStatus: Int,
            responseBody: String,
            requestId: String?,
            elapsedMs: Long,
            modelId: String
        ): BlossomTalkException {
            val errObj = runCatching { JSONObject(responseBody).optJSONObject("error") }.getOrNull()
            val errCode = errObj?.optString("code", "").orEmpty().lowercase(Locale.US)
            val errType = errObj?.optString("type", "").orEmpty().lowercase(Locale.US)
            val errMsg = errObj?.optString("message", "").orEmpty().lowercase(Locale.US)

            return when {
                httpStatus == 401 -> BlossomTalkException(
                    category = BlossomTalkErrorCategory.UNAUTHORIZED,
                    userMessage = "OpenAI rejected this API key (401). Check or replace it in Settings → Alpha Lab.",
                    retryable = false,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.UNAUTHORIZED,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

                httpStatus == 403 || httpStatus == 404 || errCode == "model_not_found" -> BlossomTalkException(
                    category = BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS,
                    userMessage = "This OpenAI key doesn’t have access to $modelId ($httpStatus). Check your OpenAI project permissions or model access.",
                    retryable = false,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

                httpStatus == 400 -> BlossomTalkException(
                    category = BlossomTalkErrorCategory.INVALID_REQUEST,
                    userMessage = "OpenAI rejected the request format (400). Check model or request schema compatibility.",
                    retryable = false,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.INVALID_REQUEST,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

                httpStatus == 429 -> {
                    val isQuota = errCode.contains("insufficient_quota") ||
                        errType.contains("insufficient_quota") ||
                        errMsg.contains("exceeded your current quota") ||
                        errMsg.contains("billing")
                    if (isQuota) {
                        BlossomTalkException(
                            category = BlossomTalkErrorCategory.QUOTA_EXCEEDED,
                            userMessage = "Your OpenAI API quota is exhausted (429). Check billing or credits on your OpenAI account.",
                            retryable = false,
                            diagnostics = BlossomTalkDiagnostics(
                                category = BlossomTalkErrorCategory.QUOTA_EXCEEDED,
                                httpStatus = httpStatus,
                                elapsedMs = elapsedMs,
                                requestId = requestId
                            )
                        )
                    } else {
                        BlossomTalkException(
                            category = BlossomTalkErrorCategory.RATE_LIMITED,
                            userMessage = "OpenAI rate limit reached (429). Wait a moment and tap Retry.",
                            retryable = true,
                            diagnostics = BlossomTalkDiagnostics(
                                category = BlossomTalkErrorCategory.RATE_LIMITED,
                                httpStatus = httpStatus,
                                elapsedMs = elapsedMs,
                                requestId = requestId
                            )
                        )
                    }
                }

                httpStatus in 500..599 -> BlossomTalkException(
                    category = BlossomTalkErrorCategory.PROVIDER_ERROR,
                    userMessage = "OpenAI had a temporary server error ($httpStatus). Wait a moment and tap Retry.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.PROVIDER_ERROR,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )

                else -> BlossomTalkException(
                    category = BlossomTalkErrorCategory.UNKNOWN,
                    userMessage = "OpenAI request failed with HTTP $httpStatus. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.UNKNOWN,
                        httpStatus = httpStatus,
                        elapsedMs = elapsedMs,
                        requestId = requestId
                    )
                )
            }
        }

        private fun classifyEmbeddedError(
            errorObj: JSONObject,
            httpStatus: Int,
            requestId: String?,
            elapsedMs: Long,
            modelId: String
        ): BlossomTalkException {
            val wrapped = JSONObject().put("error", errorObj).toString()
            val code = errorObj.optString("code", "").lowercase(Locale.US)
            val mappedStatus = when {
                code.contains("insufficient_quota") || code.contains("rate_limit") -> 429
                code.contains("model_not_found") -> 404
                else -> 500
            }
            return classifyHttpError(
                httpStatus = if (httpStatus in 200..299) mappedStatus else httpStatus,
                responseBody = wrapped,
                requestId = requestId,
                elapsedMs = elapsedMs,
                modelId = modelId
            )
        }

        /**
         * Parses the inner structured JSON turn guaranteed by strict JSON schema.
         * Enforces final local guards: non-blank reply, max 3 actions, deduplication, finite intensity in [0.25, 1.0].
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
