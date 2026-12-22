package com.example.data.ai

import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.UnknownHostException
import java.util.Locale

private const val GEMINI_TAG = "BlossomGeminiBackend"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Selectable LLM backend provider for Talk to Blossom (Alpha).
 */
enum class BlossomLlmProvider(
    val wireName: String,
    val displayLabel: String
) {
    OPENAI("openai", "OpenAI"),
    GEMINI("gemini", "Gemini");

    companion object {
        fun fromWireName(raw: String?): BlossomLlmProvider {
            val normalized = raw?.trim()?.lowercase(Locale.US) ?: return OPENAI
            return entries.firstOrNull { it.wireName == normalized || it.name.lowercase(Locale.US) == normalized }
                ?: OPENAI
        }
    }
}

data class BlossomGeminiResult(
    val text: String,
    val elapsedMs: Long
)

/**
 * Injectable abstraction for Gemini inference via Firebase AI Logic so unit tests can verify
 * routing, schema parsing, timeouts, and error handling without live network calls.
 */
interface BlossomGeminiBackend {
    val modelId: String

    suspend fun generateTurnJson(
        instructions: String,
        history: List<BlossomChatTurn>,
        userTurnText: String
    ): BlossomGeminiResult

    suspend fun testConnectionJson(
        instructions: String,
        prompt: String
    ): BlossomGeminiResult
}

/**
 * Firebase AI Logic Gemini implementation using App Check attestation (no client-side API key).
 *
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`, `maxOutputTokens = 4096`) with streaming JSON
 * accumulation and automatic split-timeout failover (`25s` primary -> `35s` fallback) to
 * `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) on transient availability/quota/timeout errors.
 */
class FirebaseAiBlossomGeminiBackend(
    override val modelId: String = DEFAULT_GEMINI_MODEL_ID,
    private val fallbackModelId: String = FALLBACK_GEMINI_MODEL_ID,
    private val primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
    private val fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS
) : BlossomGeminiBackend {

    private val turnSchema by lazy { buildGeminiTurnSchema() }

    private fun buildStructuredConfig(
        level: ThinkingLevel,
        maxTokens: Int
    ) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = turnSchema
        // maxOutputTokens is shared with internal thinking tokens; setting 4096 (or 2048 for ping)
        // prevents ResponseStoppedException / MAX_TOKENS truncation during structured JSON replies.
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(
        targetModelId: String,
        level: ThinkingLevel,
        maxTokens: Int,
        instructions: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = targetModelId,
        generationConfig = buildStructuredConfig(level = level, maxTokens = maxTokens),
        safetySettings = educationalSafetySettings(),
        systemInstruction = content { text(instructions) }
    )

    private val primaryTalkModel by lazy {
        createModel(
            targetModelId = modelId,
            level = thinkingLevelForModel(modelId),
            maxTokens = STRUCTURED_MAX_OUTPUT_TOKENS,
            instructions = BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT
        )
    }

    private val fallbackTalkModel by lazy {
        createModel(
            targetModelId = fallbackModelId,
            level = thinkingLevelForModel(fallbackModelId),
            maxTokens = STRUCTURED_MAX_OUTPUT_TOKENS,
            instructions = BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT
        )
    }

    private val primaryConnectionTestModel by lazy {
        createModel(
            targetModelId = modelId,
            level = thinkingLevelForModel(modelId),
            maxTokens = CONNECTION_TEST_MAX_OUTPUT_TOKENS,
            instructions = BlossomTalkEngine.CONNECTION_TEST_INSTRUCTIONS
        )
    }

    private val fallbackConnectionTestModel by lazy {
        createModel(
            targetModelId = fallbackModelId,
            level = thinkingLevelForModel(fallbackModelId),
            maxTokens = CONNECTION_TEST_MAX_OUTPUT_TOKENS,
            instructions = BlossomTalkEngine.CONNECTION_TEST_INSTRUCTIONS
        )
    }

    override suspend fun generateTurnJson(
        instructions: String,
        history: List<BlossomChatTurn>,
        userTurnText: String
    ): BlossomGeminiResult {
        val startMs = safeElapsedRealtimeMs()
        val useDefaultPrompt = instructions == BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT
        val primary = if (useDefaultPrompt) {
            primaryTalkModel
        } else {
            createModel(
                targetModelId = modelId,
                level = thinkingLevelForModel(modelId),
                maxTokens = STRUCTURED_MAX_OUTPUT_TOKENS,
                instructions = instructions
            )
        }
        val fallback = if (useDefaultPrompt) {
            fallbackTalkModel
        } else {
            createModel(
                targetModelId = fallbackModelId,
                level = thinkingLevelForModel(fallbackModelId),
                maxTokens = STRUCTURED_MAX_OUTPUT_TOKENS,
                instructions = instructions
            )
        }
        val chatHistory = history.takeLast(BlossomTalkEngine.MAX_HISTORY_TURNS).map { turn ->
            val geminiRole = mapHistoryRoleToGemini(turn.role)
            content(geminiRole) { text(turn.text) }
        }
        return executeWithFailover(
            startMs = startMs,
            primary = primary,
            fallback = fallback
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userTurnText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    override suspend fun testConnectionJson(
        instructions: String,
        prompt: String
    ): BlossomGeminiResult {
        val startMs = safeElapsedRealtimeMs()
        val useDefaultPrompt = instructions == BlossomTalkEngine.CONNECTION_TEST_INSTRUCTIONS
        val primary = if (useDefaultPrompt) {
            primaryConnectionTestModel
        } else {
            createModel(
                targetModelId = modelId,
                level = thinkingLevelForModel(modelId),
                maxTokens = CONNECTION_TEST_MAX_OUTPUT_TOKENS,
                instructions = instructions
            )
        }
        val fallback = if (useDefaultPrompt) {
            fallbackConnectionTestModel
        } else {
            createModel(
                targetModelId = fallbackModelId,
                level = thinkingLevelForModel(fallbackModelId),
                maxTokens = CONNECTION_TEST_MAX_OUTPUT_TOKENS,
                instructions = instructions
            )
        }
        return executeWithFailover(
            startMs = startMs,
            primary = primary,
            fallback = fallback
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    private suspend fun executeWithFailover(
        startMs: Long,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> String?
    ): BlossomGeminiResult {
        try {
            val rawText = runPrimaryWithTransientFallback(
                primary = primary,
                fallback = fallback,
                block = block
            )
            val elapsed = (safeElapsedRealtimeMs() - startMs).coerceAtLeast(0L)
            val clean = rawText?.trim().orEmpty()
            if (clean.isEmpty()) {
                throw BlossomTalkException(
                    category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                    userMessage = "Gemini returned an empty response. Tap Retry to try again.",
                    retryable = true,
                    diagnostics = BlossomTalkDiagnostics(
                        category = BlossomTalkErrorCategory.MALFORMED_OUTPUT,
                        elapsedMs = elapsed
                    )
                )
            }
            return BlossomGeminiResult(text = clean, elapsedMs = elapsed)
        } catch (e: TimeoutCancellationException) {
            val elapsed = (safeElapsedRealtimeMs() - startMs).coerceAtLeast(0L)
            Log.e(GEMINI_TAG, "Gemini request timed out after ${elapsed}ms (primary + fallback)", e)
            throw BlossomTalkException(
                category = BlossomTalkErrorCategory.TIMEOUT,
                userMessage = "Gemini timed out after trying primary and fallback models. Tap Retry to try again.",
                retryable = true,
                diagnostics = BlossomTalkDiagnostics(
                    category = BlossomTalkErrorCategory.TIMEOUT,
                    elapsedMs = elapsed
                ),
                cause = e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: BlossomTalkException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (safeElapsedRealtimeMs() - startMs).coerceAtLeast(0L)
            Log.e(GEMINI_TAG, "Firebase AI Gemini request failed", e)
            throw classifyGeminiException(e = e, elapsedMs = elapsed, modelId = modelId)
        }
    }

    private suspend fun runPrimaryWithTransientFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> String?
    ): String? {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(GEMINI_TAG, "Primary model ($modelId) timed out after ${primaryTimeoutMs}ms; falling back to $fallbackModelId", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(GEMINI_TAG, "Primary model ($modelId) hit transient error; falling back to $fallbackModelId", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    private fun safeElapsedRealtimeMs(): Long = try {
        SystemClock.elapsedRealtime()
    } catch (_: Throwable) {
        System.currentTimeMillis()
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL_ID = "gemini-4-hydrogen"
        const val FALLBACK_GEMINI_MODEL_ID = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val GEMINI_TIMEOUT_MS = PRIMARY_TIMEOUT_MS + FALLBACK_TIMEOUT_MS
        const val STRUCTURED_MAX_OUTPUT_TOKENS = 4096
        const val CONNECTION_TEST_MAX_OUTPUT_TOKENS = 2048

        internal fun thinkingLevelForModel(modelName: String): ThinkingLevel =
            if (modelName.contains("flash-lite", ignoreCase = true)) {
                ThinkingLevel.MINIMAL
            } else {
                // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400; LOW minimizes latency safely.
                ThinkingLevel.LOW
            }

        internal fun educationalSafetySettings(): List<SafetySetting> = listOf(
            SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, HarmBlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.HARASSMENT, HarmBlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.HATE_SPEECH, HarmBlockThreshold.ONLY_HIGH),
            SafetySetting(HarmCategory.DANGEROUS_CONTENT, HarmBlockThreshold.ONLY_HIGH)
        )

        internal fun isTransientAiFailure(e: Exception): Boolean {
            if (e is RequestTimeoutException || e is QuotaExceededException) {
                return true
            }
            if (e is ServerException) {
                val message = (e.message ?: e.localizedMessage).orEmpty().lowercase(Locale.US)
                if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                    return false
                }
                return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                    TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
            }
            return false
        }

        fun mapHistoryRoleToGemini(internalRole: String): String =
            when (internalRole.trim().lowercase(Locale.US)) {
                "model", "assistant" -> "model"
                else -> "user"
            }

        internal fun buildGeminiTurnSchema(): Schema {
            val actionItemSchema = Schema.obj(
                properties = mapOf(
                    "type" to Schema.enumeration(
                        values = BlossomActionType.entries.map { it.wireName },
                        description = "Allowlisted 3D action for Blossom to perform."
                    ),
                    "intensity" to Schema.double(
                        description = "Normalized movement intensity between 0.25 and 1.0."
                    )
                )
            )
            return Schema.obj(
                properties = mapOf(
                    "reply" to Schema.string(
                        description = "Blossom's natural 1-2 sentence spoken response."
                    ),
                    "emotion" to Schema.enumeration(
                        values = BlossomEmotion.entries.map { it.wireName },
                        description = "Facial expression tone for this turn."
                    ),
                    "actions" to Schema.array(
                        items = actionItemSchema,
                        description = "0 to 3 physical 3D movements; empty array when no movement is needed."
                    )
                )
            )
        }

        internal fun classifyGeminiException(
            e: Exception,
            elapsedMs: Long,
            modelId: String
        ): BlossomTalkException {
            val rawMsg = e.localizedMessage ?: e.message.orEmpty()
            val lower = rawMsg.lowercase(Locale.US)
            return when {
                e is UnknownHostException || e is IOException ||
                    lower.contains("unable to resolve host") || lower.contains("network") ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.NETWORK_OFFLINE,
                        userMessage = "Couldn’t reach Gemini. Check your internet connection and tap Retry.",
                        retryable = true,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.NETWORK_OFFLINE,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )

                lower.contains("403") || lower.contains("app check") || lower.contains("attestation") ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS,
                        userMessage = rawMsg.ifBlank {
                            "Gemini access was rejected (App Check / 403) for $modelId."
                        },
                        retryable = false,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS,
                            httpStatus = 403,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )

                e is QuotaExceededException || lower.contains("quota") ||
                    lower.contains("resource_exhausted") || lower.contains("429") ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.RATE_LIMITED,
                        userMessage = rawMsg.ifBlank {
                            "Gemini rate limit or quota reached. Wait a moment and tap Retry."
                        },
                        retryable = true,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.RATE_LIMITED,
                            httpStatus = 429,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )

                e is ResponseStoppedException && lower.contains("max_tokens") ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                        userMessage = "Gemini stopped before finishing its reply (token limit). Tap Retry to try again.",
                        retryable = true,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.INCOMPLETE_OUTPUT,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )

                e is ResponseStoppedException ||
                    lower.contains("safety") || lower.contains("blocked") || lower.contains("recitation") ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.REFUSAL,
                        userMessage = "Gemini declined to answer that request.",
                        retryable = false,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.REFUSAL,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )

                else ->
                    BlossomTalkException(
                        category = BlossomTalkErrorCategory.PROVIDER_ERROR,
                        userMessage = rawMsg.ifBlank {
                            "Gemini request failed. Tap Retry to try again."
                        },
                        retryable = true,
                        diagnostics = BlossomTalkDiagnostics(
                            category = BlossomTalkErrorCategory.PROVIDER_ERROR,
                            elapsedMs = elapsedMs
                        ),
                        cause = e
                    )
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
