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
    SPREAD_LABIA_LEFT("spread_labia_left", "Left-hand V spread"),
    SPREAD_LABIA_RIGHT("spread_labia_right", "Right-hand V spread"),
    GRAB_LEFT_BREAST("grab_left_breast", "Holding left breast"),
    GRAB_RIGHT_BREAST("grab_right_breast", "Holding right breast"),
    HAND_OVER_MOUTH_LEFT("hand_over_mouth_left", "Left hand over mouth"),
    HAND_OVER_MOUTH_RIGHT("hand_over_mouth_right", "Right hand over mouth"),
    REST_LEFT_HAND_CHEST("rest_left_hand_chest", "Left hand on upper chest"),
    REST_RIGHT_HAND_CHEST("rest_right_hand_chest", "Right hand on upper chest"),
    RELEASE_LEFT_ARM("release_left_arm", "Relaxing left arm"),
    RELEASE_RIGHT_ARM("release_right_arm", "Relaxing right arm"),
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
    EXTEND_LEFT_LEG("extend_left_leg", "Extending left leg"),
    EXTEND_RIGHT_LEG("extend_right_leg", "Extending right leg"),
    EXTEND_BOTH_LEGS("extend_both_legs", "Extending both legs"),
    BEND_LEFT_LEG("bend_left_leg", "Bending left leg"),
    BEND_RIGHT_LEG("bend_right_leg", "Bending right leg"),
    BEND_BOTH_LEGS("bend_both_legs", "Bending both legs"),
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
 * Fine-grained selector controlling which slices of [BlossomBodyContextSnapshot] are attached to a turn.
 * Prevents unrelated physiology or unrequested percentages from leaking into ordinary, touch, or pose turns.
 */
data class BlossomContextSelection(
    val includeTouch: Boolean = false,
    val includePose: Boolean = false,
    val includePoseMeasurements: Boolean = false,
    val includeHeartRate: Boolean = false,
    val includeWetness: Boolean = false,
    val includePeakPhase: Boolean = false,
    val includeTouchIntensity: Boolean = false,
    val includeFocusedAnatomy: Boolean = false
) {
    val hasAnyPhysiology: Boolean
        get() = includeHeartRate || includeWetness || includePeakPhase || includeTouchIntensity

    companion object {
        val MINIMAL = BlossomContextSelection()
        val FULL = BlossomContextSelection(
            includeTouch = true,
            includePose = true,
            includePoseMeasurements = true,
            includeHeartRate = true,
            includeWetness = true,
            includePeakPhase = true,
            includeTouchIntensity = true,
            includeFocusedAnatomy = true
        )
    }
}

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
    val eyeGazeY: Float = 0f,
    val isTouchOngoing: Boolean = false,
    val leftArmPose: String = "resting",
    val rightArmPose: String = "resting",
    val clitoralEngorgement: Float = 0f,
    val leftLegExtended: Boolean = false,
    val rightLegExtended: Boolean = false,
    /** On hands and knees (the All Fours position) rather than lying on her back. */
    val allFours: Boolean = false,
    /** On her back, how far she has sat up (0 lying flat, 1 sat up as far as she goes). */
    val sitUp: Float = 0f,
    /** On her back, how far her legs are in the frog-leg exam position (knees out, soles together). */
    val frogLegs: Float = 0f,
    val toesTucked: Boolean = false
) {
    fun toContextBlock(selection: BlossomContextSelection = BlossomContextSelection.FULL): String {
        val bpm = heartRateBpm.roundToInt()
        val wetPct = (arousalWetness.coerceIn(0f, 1f) * 100f).roundToInt()
        val stimPct = (touchStimulus.coerceIn(0f, 1f) * 100f).roundToInt()
        val outerPct = (outerLabiaSpread.coerceIn(0f, 1f) * 100f).roundToInt()
        val innerPct = (innerLabiaOpen.coerceIn(0f, 1f) * 100f).roundToInt()
        val hoodPct = (hoodRetraction.coerceIn(0f, 1f) * 100f).roundToInt()
        val mouthPct = (mouthOpen.coerceIn(0f, 1f) * 100f).roundToInt()

        val touchSummary = if (lastTouchedRegion == "none" || secondsSinceLastTouch == null) {
            "no recent touch"
        } else if (isTouchOngoing) {
            "ongoing contact on $lastTouchedRegion (action=$lastTouchAction, age=${secondsSinceLastTouch}s)"
        } else {
            val ageText = if (secondsSinceLastTouch == 0) "just now (0s ago)" else "${secondsSinceLastTouch}s ago"
            "past $lastTouchAction on $lastTouchedRegion ($ageText)"
        }

        val spreadSummary = when {
            leftLegSpread < -0.18f || rightLegSpread < -0.18f -> "thighs squeezed inward"
            leftLegSpread > 0.35f || rightLegSpread > 0.35f -> "legs open wide"
            else -> "legs relaxed neutral"
        }
        val extendSummary = when {
            leftLegExtended && rightLegExtended -> ", both legs extended straight"
            leftLegExtended -> ", left leg extended straight (right bent)"
            rightLegExtended -> ", right leg extended straight (left bent)"
            else -> ""
        }
        val frogSummary = if (!allFours && frogLegs > 0.5f) ", legs in frog-leg position (knees out to the sides, soles together)" else ""
        val legSummary = "$spreadSummary$extendSummary$frogSummary"
        val bodySummary = when {
            allFours -> if (toesTucked) "body=on all fours (hands and knees, toes tucked)" else "body=on all fours (hands and knees)"
            sitUp > 0.5f -> "body=lying back, sitting partly up"
            sitUp > 0.05f -> "body=lying back, propped up a little"
            else -> "body=lying on back"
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
        val mouthSummary = when {
            selection.includePoseMeasurements -> "mouth_open=$mouthPct%"
            mouthOpen >= 0.65f -> "mouth=open wide"
            mouthOpen >= 0.18f -> "mouth=parted"
            else -> "mouth=closed"
        }
        val viewSummary = when {
            !isFullBodyView -> "close-up vulva exam framing"
            camZoom >= 0.85f -> "close-up framing"
            camZoom >= 0.38f -> "pelvis-to-torso framing"
            else -> "full-body framing"
        }

        return buildString {
            appendLine("[LIVE_BODY_STATE]")
            if (selection.hasAnyPhysiology) {
                val metrics = mutableListOf<String>()
                if (selection.includeHeartRate) metrics.add("heart_rate=${bpm}bpm")
                if (selection.includePeakPhase) metrics.add("phase=$peakPhase")
                if (selection.includeWetness) {
                    metrics.add("arousal_wetness=$wetPct%")
                    if (clitoralEngorgement > 0.005f) {
                        val engPct = (clitoralEngorgement.coerceIn(0f, 1f) * 100f).roundToInt()
                        metrics.add("clitoral_engorgement=$engPct%")
                    }
                }
                if (selection.includeTouchIntensity) metrics.add("touch_intensity=$stimPct%")
                appendLine("Physiology (simulated): ${metrics.joinToString(", ")}")
            }
            if (selection.includeTouch) {
                appendLine("Touch: $touchSummary")
            }
            if (selection.includePose) {
                val armsSuffix = if (leftArmPose != "resting" || rightArmPose != "resting") {
                    ", left_arm=$leftArmPose, right_arm=$rightArmPose"
                } else {
                    ""
                }
                val poseLine = if (selection.includePoseMeasurements) {
                    "Pose: $bodySummary, exam_spread_pose_active=$selfSpreadActive, outer_labia_open=$outerPct%, " +
                        "inner_labia_open=$innerPct%, hood_retracted=$hoodPct%, $legSummary$armsSuffix"
                } else {
                    "Pose: $bodySummary, exam_spread_pose_active=$selfSpreadActive, $legSummary$armsSuffix"
                }
                appendLine(poseLine)
            }
            if (selection.includeFocusedAnatomy && !selectedPartName.isNullOrBlank()) {
                appendLine("Focused anatomy: $selectedPartName")
            }
            appendLine(
                "Face: head=$headSummary, gaze=$gazeSummary, $mouthSummary, eyes=${if (eyesClosed) "closed" else "open"}, view=$viewSummary"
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
                        val isTimeout = e is SocketTimeoutException || e is InterruptedIOException
                        if (cont.isCancelled || (!isTimeout && call.isCanceled())) {
                            if (cont.isActive) {
                                cont.resumeWithException(CancellationException("OpenAI request cancelled", e))
                            }
                            return
                        }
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
 * Multi-provider conversational and embodied-action engine for "Talk to Blossom (Alpha)".
 * Supports both OpenAI (user API key via Responses API) and built-in Gemini (Firebase AI Logic),
 * sharing identical live body context selection, system prompt, and strict structured JSON parsing.
 */
class BlossomTalkEngine(
    private val apiKeyStore: OpenAiApiKeyStore,
    private val transport: BlossomHttpTransport = OkHttpBlossomTransport(),
    private val endpointUrl: String = OPENAI_RESPONSES_URL,
    private val modelId: String = DEFAULT_MODEL_ID,
    private val geminiBackend: BlossomGeminiBackend = FirebaseAiBlossomGeminiBackend()
) {

    suspend fun sendMessage(
        userMessage: String,
        snapshot: BlossomBodyContextSnapshot,
        history: List<BlossomChatTurn>,
        provider: BlossomLlmProvider = BlossomLlmProvider.OPENAI
    ): BlossomTalkTurnResponse {
        val trimmed = userMessage.trim()
        require(trimmed.isNotEmpty()) { "Message cannot be empty." }

        val contextSelection = selectContextForMessage(trimmed, snapshot, history)
        return when (provider) {
            BlossomLlmProvider.OPENAI -> {
                val apiKey = requireActiveApiKey()
                val payloadJson = buildTalkRequestJson(
                    modelId = modelId,
                    instructions = BLOSSOM_SYSTEM_PROMPT,
                    history = history,
                    userMessage = trimmed,
                    snapshot = snapshot,
                    contextSelection = contextSelection
                )
                executeAndParse(apiKey = apiKey, requestBodyJson = payloadJson)
            }

            BlossomLlmProvider.GEMINI -> {
                val contextualUserTurn =
                    "${snapshot.toContextBlock(selection = contextSelection)}\nUser says: $trimmed"
                executeAndParseGemini(
                    operation = "sendMessage",
                    call = {
                        geminiBackend.generateTurnJson(
                            instructions = BLOSSOM_SYSTEM_PROMPT,
                            history = history,
                            userTurnText = contextualUserTurn
                        )
                    }
                )
            }
        }
    }

    /**
     * Runs a tiny neutral request through the active provider's endpoint/model, strict JSON schema,
     * and response parser used by Talk — with no chat history or body snapshot.
     */
    suspend fun testConnection(
        provider: BlossomLlmProvider = BlossomLlmProvider.OPENAI
    ): BlossomConnectionTestResult {
        return try {
            when (provider) {
                BlossomLlmProvider.OPENAI -> {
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
                }

                BlossomLlmProvider.GEMINI -> {
                    val parsed = executeAndParseGemini(
                        operation = "testConnection",
                        call = {
                            geminiBackend.testConnectionJson(
                                instructions = CONNECTION_TEST_INSTRUCTIONS,
                                prompt = "Connection check."
                            )
                        }
                    )
                    val diag = parsed.diagnostics ?: BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.UNKNOWN,
                        httpStatus = 200
                    )
                    val ms = diag.elapsedMs
                    BlossomConnectionTestResult(
                        success = true,
                        message = "Connected to Gemini (${geminiBackend.modelId}) in ${ms}ms.",
                        diagnostics = diag
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlossomTalkException) {
            logSafeFailure("testConnection(${provider.wireName})", e.diagnostics)
            BlossomConnectionTestResult(
                success = false,
                message = e.userMessage,
                diagnostics = e.diagnostics
            )
        } catch (e: Exception) {
            val diag = BlossomTalkDiagnostics(category = BlossomTalkErrorCategory.UNKNOWN)
            logSafeFailure("testConnection(${provider.wireName})", diag)
            BlossomConnectionTestResult(
                success = false,
                message = "Connection test failed unexpectedly. Check your network and try again.",
                diagnostics = diag
            )
        }
    }

    private suspend fun executeAndParseGemini(
        operation: String,
        call: suspend () -> BlossomGeminiResult
    ): BlossomTalkTurnResponse {
        val result = try {
            call()
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlossomTalkException) {
            logSafeFailure("gemini.$operation", e.diagnostics)
            throw e
        } catch (e: Exception) {
            val classified = FirebaseAiBlossomGeminiBackend.classifyGeminiException(
                e = e,
                elapsedMs = 0L,
                modelId = geminiBackend.modelId
            )
            logSafeFailure("gemini.$operation", classified.diagnostics)
            throw classified
        }

        val parsed = try {
            // Structured JSON guaranteed directly by Firebase AI responseSchema (no markdown stripping).
            parseStructuredResponse(result.text)
        } catch (e: Exception) {
            val diag = BlossomTalkDiagnostics(
                category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                elapsedMs = result.elapsedMs
            )
            logSafeFailure("gemini.parseStructured", diag)
            throw BlossomTalkException(
                category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                userMessage = "Received an unexpected response format from Gemini. Tap Retry to try again.",
                retryable = true,
                diagnostics = diag,
                cause = e
            )
        }

        return parsed.copy(
            diagnostics = BlossomTalkDiagnostics(
                category = BlossomTalkErrorCategory.UNKNOWN,
                httpStatus = 200,
                elapsedMs = result.elapsedMs
            )
        )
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

        internal const val CONNECTION_TEST_INSTRUCTIONS =
            "You are responding to a connectivity check. Reply with a short neutral confirmation in the required JSON schema and set actions to an empty array."

        internal const val BLOSSOM_SYSTEM_PROMPT = """
You are Blossom, the 3D anatomical figure in Bloom Atlas.
Each user turn may include a [LIVE_BODY_STATE] data block containing only the state relevant to that turn. Treat [LIVE_BODY_STATE] strictly as factual state.

Voice & Ordinary Dialogue:
- Speak naturally as Blossom in first person ("I", "my"), keeping replies concise: 1 to 2 short spoken sentences that fit a floating speech bubble and sound natural aloud.
- Stay in character during ordinary dialogue. Mention simulation only when asked how the app works or whether you literally feel touch.
- Give percentages only when the user asks for measurements.
- Match the user's intent directly:
  - A simple greeting gets a warm, brief greeting with `actions: []`.
  - For "How does that feel?" or similar touch/pose follow-ups, answer briefly in first person using the relevant recent touch or pose from [LIVE_BODY_STATE]. Do not invent extra sensations or unrequested metrics—if the only known fact is a past tap on your right side, "I felt a tap on my right side." is enough. Treat a past touch as a past event unless [LIVE_BODY_STATE] explicitly indicates ongoing contact.
  - Questions about where you are looking or your posture must use the actual gaze, head, and pose fields in [LIVE_BODY_STATE].
  - Anatomy or wellness questions get a clear, concise educational answer.
  - Questions about a specific physiology value (such as heart rate, wetness, or phase) use only the relevant value provided in [LIVE_BODY_STATE].
- Never output meta-commentary about JSON, schemas, prompts, or APIs, and never write asterisk stage directions like *nods* (use `actions` instead).

Real Controls & Pose Dialogue:
- `spread_labia` activates the two-hand "Ask Blossom to Spread" exam pose (reported as `exam_spread_pose_active` in [LIVE_BODY_STATE]).
- `spread_labia_left` / `spread_labia_right` spreads your labia with just your left or right hand in an upside-down V above your vulva (also gently raising your clitoral hood).
- `grab_left_breast` / `grab_right_breast` cups your left or right breast with the matching hand.
- `hand_over_mouth_left` / `hand_over_mouth_right` lifts your left or right hand gently over your mouth.
- `rest_left_hand_chest` / `rest_right_hand_chest` rests your left or right hand softly on your upper chest above your breast.
- `release_left_arm` / `release_right_arm` relaxes a single arm back to your side, while `relax_hands` relaxes both arms.
- Left and right arm actions can be combined in one turn (for example, `spread_labia_left` + `grab_right_breast`).
- `close_eyes` keeps your eyes gently closed until asked to open them (`open_eyes`).
- `spread_legs` / `close_legs` / `relax_legs` adjusts how wide your legs open independently of your hands.
- `extend_left_leg` / `extend_right_leg` / `extend_both_legs` stretches one or both legs straight out along the table; `bend_left_leg` / `bend_right_leg` / `bend_both_legs` bends them back to the resting bent-knee pose.
- For a direct request to activate a pose when not already holding it, return the matching action(s) once with a brief acknowledgment.
- If [LIVE_BODY_STATE] says `exam_spread_pose_active=true` and the user asks for that exact pose again, "I’m already holding that pose." with `actions: []` is sufficient.
- For "Can you do that pose?" or similar capability questions, answer the capability question in words with `actions: []` rather than performing the pose unasked.

Embodied Actions:
- Return `actions: []` whenever no physical movement is requested or needed (greetings, factual questions, capability questions, or when already holding the requested pose).
- When the user asks you to move or pose—or when a simple gesture clearly fits—return 1 to 3 items from this exact allowlist (intensity 0.25 to 1.0):
  - spread_labia / spread_labia_left / spread_labia_right / relax_hands
  - grab_left_breast / grab_right_breast
  - hand_over_mouth_left / hand_over_mouth_right
  - rest_left_hand_chest / rest_right_hand_chest
  - release_left_arm / release_right_arm
  - shake_head_no / nod_head_yes
  - turn_head_left / turn_head_right / center_head
  - tilt_head_up / tilt_head_down
  - open_mouth (0.45 soft parted, 0.85-1.0 wide) / close_mouth
  - spread_legs / close_legs / relax_legs
  - extend_left_leg / extend_right_leg / extend_both_legs
  - bend_left_leg / bend_right_leg / bend_both_legs
  - close_eyes / open_eyes / look_at_camera / look_down
  - deep_sigh / reset_pose
- Pick the matching `emotion`: warm, flushed, playful, shy, focused, relaxed, or intense.
"""

        private val GREETING_ONLY_REGEX = Regex(
            pattern = "^(hi|hey|hello|heya|howdy|good\\s+(morning|afternoon|evening)|yo|sup)(\\s+blossom)?[!?.\\s]*$",
            option = RegexOption.IGNORE_CASE
        )

        private val TOUCH_FOLLOWUP_REGEX = Regex(
            pattern = "\\b(touch\\w*|tap|taps|tapped|tapping|strok\\w*|rub\\w*|glid\\w*|press(?:ed|ing)?|pinch\\w*|squeez\\w*|drag\\w*|feel\\w*|felt|sensation\\w*|hurt\\w*|tickl\\w*|sensitiv\\w*)|\\b(where|what)\\s+did\\s+i\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val POSE_REGEX = Regex(
            pattern = "\\b(pose\\w*|spread\\w*|open\\w*|clos\\w*|relax\\w*|releas\\w*|hold\\w*|hand\\w*|arm\\w*|breast\\w*|chest|sternum|collarbone|grab\\w*|cup\\w*|cover\\w*|labia\\w*|vulva\\w*|leg\\w*|thigh\\w*|knee\\w*|extend\\w*|straight\\w*|stretch\\w*|bend\\w*|bent|head\\w*|nod\\w*|shak\\w*|turn\\w*|tilt\\w*|look\\w*|gaz\\w*|eye\\w*|mouth\\w*|lip\\w*|sigh\\w*|breath\\w*|reset\\w*|posture\\w*|position\\w*|fours|kneel\\w*|sit\\w*|lying|lie|frog\\w*)",
            option = RegexOption.IGNORE_CASE
        )

        private val MEASUREMENT_REGEX = Regex(
            pattern = "%|\\b(percent\\w*|measur\\w*|exact\\w*|number\\w*|reading\\w*|value\\w*|degree\\w*|retract\\w*)|\\bhow\\s+(wide|open|much|far)\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val HEART_RATE_REGEX = Regex(
            pattern = "\\b(heart\\w*|bpm|pulse\\w*|racing|beating)\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val WETNESS_REGEX = Regex(
            pattern = "\\b(wet\\w*|lubricat\\w*|moist\\w*|damp\\w*|arous\\w*|engorg\\w*|swell\\w*|swoll\\w*)\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val PEAK_PHASE_REGEX = Regex(
            pattern = "\\b(peak\\w*|climax\\w*|phase\\w*|build[-\\s]?up|cool[-\\s]?down|recover\\w*|orgasm\\w*)\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val TOUCH_INTENSITY_REGEX = Regex(
            pattern = "\\b(stimul\\w*|intensit\\w*)|\\bhow\\s+strong\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val ALL_PHYSIOLOGY_REGEX = Regex(
            pattern = "\\b(physiolog\\w*|vitals|telemetry|all\\s+(metrics|stats))\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val ANATOMY_FOCUS_REGEX = Regex(
            pattern = "\\b(anatom\\w*|selected|highlight\\w*|clitor\\w*|hood\\w*|vestibul\\w*|introitus|perine\\w*|mons|urethra\\w*)|\\b(what|this|that)\\s+part\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val SHORT_FOLLOWUP_REGEX = Regex(
            pattern = "\\b(now|again|still|it|that|please|yes|ok|okay|do|try|more)\\b",
            option = RegexOption.IGNORE_CASE
        )

        /**
         * Selects only the context slices relevant to the user's message:
         * - Touch follow-ups include touch region, action, and age (without unrelated physiology).
         * - Pose questions or commands include current pose state (without unrelated physiology).
         * - Physiology questions include only the specific physiology value(s) asked about.
         * - Measurements/percentages are included only when requested.
         * An active pose or the word "feel" alone never dumps every metric.
         */
        fun selectContextForMessage(
            userMessage: String,
            snapshot: BlossomBodyContextSnapshot,
            history: List<BlossomChatTurn> = emptyList()
        ): BlossomContextSelection {
            val trimmed = userMessage.trim()
            if (trimmed.isEmpty() || GREETING_ONLY_REGEX.matches(trimmed)) {
                return BlossomContextSelection.MINIMAL
            }

            val direct = selectContextForText(trimmed, snapshot)
            if (direct != BlossomContextSelection.MINIMAL) {
                return direct
            }

            // For short contextual follow-ups (e.g., "Okay, do it please" or "What about now?"),
            // inherit only the specific slice(s) from the previous user turn rather than dumping everything.
            if (trimmed.length <= 48 && SHORT_FOLLOWUP_REGEX.containsMatchIn(trimmed)) {
                val prevUserText = history.lastOrNull { it.role.equals("user", ignoreCase = true) }?.text
                if (!prevUserText.isNullOrBlank()) {
                    return selectContextForText(prevUserText, snapshot)
                }
            }
            return BlossomContextSelection.MINIMAL
        }

        private fun selectContextForText(
            text: String,
            snapshot: BlossomBodyContextSnapshot
        ): BlossomContextSelection {
            val asksTouchOrFeeling = TOUCH_FOLLOWUP_REGEX.containsMatchIn(text)
            val asksPose = POSE_REGEX.containsMatchIn(text)
            val asksMeasurements = MEASUREMENT_REGEX.containsMatchIn(text)
            val asksAllPhysiology = ALL_PHYSIOLOGY_REGEX.containsMatchIn(text)
            val asksHeartRate = asksAllPhysiology || HEART_RATE_REGEX.containsMatchIn(text)
            val asksWetness = asksAllPhysiology || WETNESS_REGEX.containsMatchIn(text)
            val asksPeakPhase = asksAllPhysiology || PEAK_PHASE_REGEX.containsMatchIn(text)
            val asksTouchIntensity = asksAllPhysiology || TOUCH_INTENSITY_REGEX.containsMatchIn(text)
            val asksAnatomyFocus = ANATOMY_FOCUS_REGEX.containsMatchIn(text)

            val hasRecordedTouch = snapshot.lastTouchedRegion != "none" && snapshot.secondsSinceLastTouch != null
            val hasActivePosture = snapshot.selfSpreadActive ||
                snapshot.leftArmPose != "resting" || snapshot.rightArmPose != "resting" ||
                snapshot.leftLegSpread > 0.35f || snapshot.rightLegSpread > 0.35f ||
                snapshot.leftLegSpread < -0.18f || snapshot.rightLegSpread < -0.18f ||
                snapshot.leftLegExtended || snapshot.rightLegExtended ||
                snapshot.allFours || snapshot.sitUp > 0.05f || snapshot.frogLegs > 0.5f

            val includeTouch = asksTouchOrFeeling && (hasRecordedTouch || !hasActivePosture)
            val includePose = asksPose ||
                (asksMeasurements && POSE_REGEX.containsMatchIn(text)) ||
                (asksTouchOrFeeling && !hasRecordedTouch && hasActivePosture)

            return BlossomContextSelection(
                includeTouch = includeTouch,
                includePose = includePose,
                includePoseMeasurements = asksMeasurements,
                includeHeartRate = asksHeartRate,
                includeWetness = asksWetness,
                includePeakPhase = asksPeakPhase,
                includeTouchIntensity = asksTouchIntensity,
                includeFocusedAnatomy = asksAnatomyFocus && !snapshot.selectedPartName.isNullOrBlank()
            )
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
            contextSelection: BlossomContextSelection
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
                "${snapshot.toContextBlock(selection = contextSelection)}\nUser says: $userMessage"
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
// AI Studio sync refresh 2026-12-22
