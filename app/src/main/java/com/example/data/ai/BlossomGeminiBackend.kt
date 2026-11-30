package com.example.data.ai

import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.UnknownHostException
import java.util.Locale

private const val GEMINI_TAG = "BlossomGeminiBackend"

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
 * Uses `gemini-3.8-flash` with strict `Schema.obj(...)` structured JSON output and 60s timeout.
 */
class FirebaseAiBlossomGeminiBackend(
    override val modelId: String = DEFAULT_GEMINI_MODEL_ID,
    private val timeoutMs: Long = GEMINI_TIMEOUT_MS
) : BlossomGeminiBackend {

    private val structuredConfig by lazy {
        generationConfig {
            responseMimeType = "application/json"
            responseSchema = buildGeminiTurnSchema()
            maxOutputTokens = BlossomTalkEngine.MAX_OUTPUT_TOKENS
        }
    }

    private val connectionTestConfig by lazy {
        generationConfig {
            responseMimeType = "application/json"
            responseSchema = buildGeminiTurnSchema()
            maxOutputTokens = 120
        }
    }

    private val talkModel by lazy {
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = structuredConfig,
            systemInstruction = content { text(BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT) }
        )
    }

    private val connectionTestModel by lazy {
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = connectionTestConfig,
            systemInstruction = content { text(BlossomTalkEngine.CONNECTION_TEST_INSTRUCTIONS) }
        )
    }

    override suspend fun generateTurnJson(
        instructions: String,
        history: List<BlossomChatTurn>,
        userTurnText: String
    ): BlossomGeminiResult {
        val startMs = safeElapsedRealtimeMs()
        val model = if (instructions == BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT) {
            talkModel
        } else {
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = structuredConfig,
                systemInstruction = content { text(instructions) }
            )
        }
        val chatHistory = history.takeLast(BlossomTalkEngine.MAX_HISTORY_TURNS).map { turn ->
            val geminiRole = mapHistoryRoleToGemini(turn.role)
            content(geminiRole) { text(turn.text) }
        }
        return executeGeminiCall(startMs = startMs) {
            val chat = model.startChat(history = chatHistory)
            val response = chat.sendMessage(userTurnText)
            response.text
        }
    }

    override suspend fun testConnectionJson(
        instructions: String,
        prompt: String
    ): BlossomGeminiResult {
        val startMs = safeElapsedRealtimeMs()
        val model = if (instructions == BlossomTalkEngine.CONNECTION_TEST_INSTRUCTIONS) {
            connectionTestModel
        } else {
            Firebase.ai.generativeModel(
                modelName = modelId,
                generationConfig = connectionTestConfig,
                systemInstruction = content { text(instructions) }
            )
        }
        return executeGeminiCall(startMs = startMs) {
            val response = model.generateContent(prompt)
            response.text
        }
    }

    private suspend fun executeGeminiCall(
        startMs: Long,
        block: suspend () -> String?
    ): BlossomGeminiResult {
        try {
            val rawText = withTimeout(timeoutMs) { block() }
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
            Log.e(GEMINI_TAG, "Gemini request timed out after ${elapsed}ms", e)
            throw BlossomTalkException(
                category = BlossomTalkErrorCategory.TIMEOUT,
                userMessage = "Gemini timed out after 60 seconds. Tap Retry to try again.",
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

    private fun safeElapsedRealtimeMs(): Long = try {
        SystemClock.elapsedRealtime()
    } catch (_: Throwable) {
        System.currentTimeMillis()
    }

    companion object {
        const val DEFAULT_GEMINI_MODEL_ID = "gemini-3.8-flash"
        const val GEMINI_TIMEOUT_MS = 60_000L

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

                lower.contains("quota") || lower.contains("resource_exhausted") || lower.contains("429") ->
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
