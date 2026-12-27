package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AesGcmKeyProvider
import com.example.data.ai.AndroidKeystoreOpenAiKeyStore
import com.example.data.ai.ApiKeyReadResult
import com.example.data.ai.BlossomActionCommand
import com.example.data.ai.BlossomActionType
import com.example.data.ai.BlossomBodyContextSnapshot
import com.example.data.ai.BlossomChatTurn
import com.example.data.ai.BlossomEmotion
import com.example.data.ai.BlossomGeminiBackend
import com.example.data.ai.BlossomGeminiResult
import com.example.data.ai.BlossomHttpResponse
import com.example.data.ai.BlossomHttpTransport
import com.example.data.ai.BlossomLlmProvider
import com.example.data.ai.BlossomTalkDiagnostics
import com.example.data.ai.BlossomTalkEngine
import com.example.data.ai.BlossomTalkErrorCategory
import com.example.data.ai.BlossomTalkException
import com.example.data.ai.BlossomTalkStatus
import com.example.data.ai.FirebaseAiBlossomGeminiBackend
import com.example.data.ai.OkHttpBlossomTransport
import com.example.data.ai.OpenAiApiKeyStore
import com.example.data.ai.OpenAiKeyStatus
import com.example.data.repository.UserPreferencesState
import com.example.ui.components.BlossomViewportSessionState
import com.example.ui.viewmodel.AtlasUiState
import com.example.ui.viewmodel.AtlasViewModel
import com.example.ui.viewmodel.OpenAiConnectionTestState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlossomTalkUnitTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- Preserved parser, snapshot, and Alpha-default tests ---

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
        session.eyeGazeX = 0.45f
        session.eyeGazeY = -0.35f
        session.manualMouthOpen = 0.50f
        session.eyeBlink = 0.90f
        session.heartRateBpm = 144.2f
        session.touchStimulus = 0.88f
        session.arousalWetness = 0.82f
        session.peakEpisodeActive = true
        session.recordTouchTelemetry(
            regionLabel = "Clitoral Glans",
            actionType = "gentle glide and stretch",
            isOngoing = false,
            nowMs = 10_000L
        )

        val snapshot = session.captureBodyContextSnapshot(
            selectedPartName = "Clitoral Glans",
            nowMs = 11_200L
        )
        val block = snapshot.toContextBlock()

        assertTrue(snapshot.selfSpreadActive)
        assertFalse(snapshot.isTouchOngoing)
        assertEquals("peak_climax", snapshot.peakPhase)
        assertEquals(1, snapshot.secondsSinceLastTouch)
        assertTrue(block.contains("heart_rate=144bpm"))
        assertTrue(block.contains("phase=peak_climax"))
        assertTrue(block.contains("arousal_wetness=82%"))
        assertTrue(block.contains("past gentle glide and stretch on Clitoral Glans (1s ago)"))
        assertFalse(block.contains("currently touching"))
        assertTrue(block.contains("exam_spread_pose_active=true"))
        assertTrue(block.contains("legs open wide"))
        assertTrue(block.contains("turned left, looking down"))
        assertTrue(block.contains("eyes=closed"))

        // When contact is explicitly ongoing, context reports ongoing contact; clearing reverts to past event.
        session.recordTouchTelemetry(
            regionLabel = "Clitoral Glans",
            actionType = "gentle glide and stretch",
            isOngoing = true,
            nowMs = 11_000L
        )
        val ongoingBlock = session.captureBodyContextSnapshot(nowMs = 11_200L).toContextBlock()
        assertTrue(ongoingBlock.contains("ongoing contact on Clitoral Glans"))
        session.clearOngoingTouch()
        val afterLiftBlock = session.captureBodyContextSnapshot(nowMs = 11_500L).toContextBlock()
        assertTrue(afterLiftBlock.contains("past gentle glide and stretch on Clitoral Glans"))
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

    // --- OpenAI Responses API transport, schema, role mapping, and envelope tests ---

    @Test
    fun sendMessage_validReplyWithNodHeadYes_verifiesRequestSchemaAndActionParsing() = runTest {
        val keyStore = FakeApiKeyStore("sk-test-valid-key")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    reply = "Sure, nodding yes for you.",
                    emotion = "warm",
                    actionsJson = """[{"type":"nod_head_yes","intensity":0.8}]"""
                ),
                requestId = "req_nod_001",
                elapsedMs = 210L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)

        val result = engine.sendMessage(
            userMessage = "Nod yes",
            snapshot = defaultRestingSnapshot(),
            history = emptyList()
        )

        assertEquals(1, transport.requests.size)
        val req = transport.requests.single()
        assertEquals(BlossomTalkEngine.OPENAI_RESPONSES_URL, req.url)
        assertEquals("sk-test-valid-key", req.apiKey)

        val body = JSONObject(req.bodyJson)
        assertEquals(BlossomTalkEngine.DEFAULT_MODEL_ID, body.getString("model"))
        assertEquals("none", body.getJSONObject("reasoning").getString("effort"))
        assertFalse(body.getBoolean("store"))
        assertEquals(BlossomTalkEngine.MAX_OUTPUT_TOKENS, body.getInt("max_output_tokens"))
        assertTrue(body.getString("instructions").isNotBlank())

        val format = body.getJSONObject("text").getJSONObject("format")
        assertEquals("json_schema", format.getString("type"))
        assertEquals("blossom_turn", format.getString("name"))
        assertTrue(format.getBoolean("strict"))
        val schema = format.getJSONObject("schema")
        assertFalse(schema.getBoolean("additionalProperties"))
        val actionSchema = schema.getJSONObject("properties").getJSONObject("actions").getJSONObject("items")
        assertFalse(actionSchema.getBoolean("additionalProperties"))
        assertEquals(
            listOf("type", "intensity"),
            actionSchema.getJSONArray("required").toStringList()
        )
        assertEquals(
            BlossomEmotion.entries.map { it.wireName },
            schema.getJSONObject("properties").getJSONObject("emotion").getJSONArray("enum").toStringList()
        )
        assertEquals(
            BlossomActionType.entries.map { it.wireName },
            actionSchema.getJSONObject("properties").getJSONObject("type").getJSONArray("enum").toStringList()
        )

        assertEquals("Sure, nodding yes for you.", result.reply)
        assertEquals(BlossomEmotion.WARM, result.emotion)
        assertEquals(1, result.actions.size)
        assertEquals(BlossomActionType.NOD_HEAD_YES, result.actions[0].type)
        assertEquals(0.8f, result.actions[0].intensity, 0.0001f)
    }

    @Test
    fun sendMessage_validGreetingWithNoActions_omitsIntimateTelemetryDump() = runTest {
        val keyStore = FakeApiKeyStore("sk-test-greeting")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    reply = "Hi there, good to see you.",
                    emotion = "warm",
                    actionsJson = "[]"
                ),
                requestId = "req_hi_001",
                elapsedMs = 150L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)

        val result = engine.sendMessage(
            userMessage = "Hi",
            snapshot = defaultRestingSnapshot(),
            history = emptyList()
        )

        assertEquals("Hi there, good to see you.", result.reply)
        assertTrue(result.actions.isEmpty())
        assertNull(BlossomTalkEngine.formatActionsSummary(result.actions))

        val input = JSONObject(transport.requests.single().bodyJson).getJSONArray("input")
        assertEquals(1, input.length())
        val userContent = input.getJSONObject(0).getString("content")
        assertTrue(userContent.contains("User says: Hi"))
        assertTrue(userContent.contains("gaze="))
        assertFalse(userContent.contains("outer_labia_open"))
        assertFalse(userContent.contains("arousal_wetness"))
    }

    @Test
    fun sendMessage_mapsModelRoleToAssistant_capsHistoryAt12_andIncludesNewUserOnce() = runTest {
        val keyStore = FakeApiKeyStore("sk-test-history")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope("I am looking straight toward you.", "focused", "[]"),
                requestId = "req_hist_001",
                elapsedMs = 180L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)

        val longHistory = (1..16).map { i ->
            if (i % 2 == 1) BlossomChatTurn("user", "User turn $i")
            else BlossomChatTurn("model", "Model reply $i")
        }

        engine.sendMessage(
            userMessage = "Where are you looking?",
            snapshot = defaultRestingSnapshot(),
            history = longHistory
        )

        val input = JSONObject(transport.requests.single().bodyJson).getJSONArray("input")
        // 12 capped history items + 1 new user message = 13 total
        assertEquals(13, input.length())
        assertEquals("user", input.getJSONObject(0).getString("role"))
        assertEquals("User turn 5", input.getJSONObject(0).getString("content"))
        assertEquals("assistant", input.getJSONObject(1).getString("role"))
        assertEquals("Model reply 6", input.getJSONObject(1).getString("content"))

        // Verify no raw "model" role remains anywhere
        for (i in 0 until input.length()) {
            assertNotEquals("model", input.getJSONObject(i).getString("role"))
        }

        // Verify new user message appears exactly once at the end
        val last = input.getJSONObject(12)
        assertEquals("user", last.getString("role"))
        assertTrue(last.getString("content").endsWith("User says: Where are you looking?"))
        var occurrences = 0
        for (i in 0 until input.length()) {
            if (input.getJSONObject(i).getString("content").contains("Where are you looking?")) {
                occurrences++
            }
        }
        assertEquals(1, occurrences)
    }

    @Test
    fun parseResponsesApiEnvelope_refusalInHttp200_throwsNonRetryableRefusal() {
        val refusalEnvelope = """
            {
              "id": "resp_refusal",
              "status": "completed",
              "output": [
                {
                  "type": "message",
                  "role": "assistant",
                  "status": "completed",
                  "content": [
                    {"type": "refusal", "refusal": "I cannot assist with that."}
                  ]
                }
              ]
            }
        """.trimIndent()

        try {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 200,
                responseBody = refusalEnvelope,
                requestId = "req_ref_200",
                elapsedMs = 140L
            )
            throw AssertionError("Expected BlossomTalkException for refusal")
        } catch (e: BlossomTalkException) {
            assertEquals(BlossomTalkErrorCategory.REFUSAL, e.category)
            assertFalse(e.retryable)
            assertEquals("req_ref_200", e.diagnostics.requestId)
        }
    }

    @Test
    fun parseResponsesApiEnvelope_incompleteStatus_rejectsPartialOutputAndRunsNoActions() {
        val incompleteEnvelope = """
            {
              "id": "resp_inc",
              "status": "incomplete",
              "incomplete_details": {"reason": "max_output_tokens"},
              "output": [
                {
                  "type": "message",
                  "role": "assistant",
                  "content": [
                    {"type": "output_text", "text": "{\"reply\":\"Nodding\",\"emotion\":\"warm\",\"actions\":[{\"type\":\"nod_head_yes\",\"intensity\":0.8}]}"}
                  ]
                }
              ]
            }
        """.trimIndent()

        try {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 200,
                responseBody = incompleteEnvelope,
                requestId = "req_inc_001",
                elapsedMs = 310L
            )
            throw AssertionError("Expected BlossomTalkException for incomplete status")
        } catch (e: BlossomTalkException) {
            assertEquals(BlossomTalkErrorCategory.INCOMPLETE_OUTPUT, e.category)
            assertTrue(e.retryable)
        }
    }

    @Test
    fun parseResponsesApiEnvelope_classifiesBadKeyQuotaRateLimitAndServerErrors() {
        // 401 bad key
        val err401 = runCatching {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 401,
                responseBody = """{"error":{"message":"Incorrect API key provided","type":"invalid_request_error","code":"invalid_api_key"}}""",
                requestId = "req_401"
            )
        }.exceptionOrNull() as BlossomTalkException
        assertEquals(BlossomTalkErrorCategory.UNAUTHORIZED, err401.category)
        assertFalse(err401.retryable)
        assertEquals(401, err401.diagnostics.httpStatus)
        assertEquals("req_401", err401.diagnostics.requestId)

        // 429 exhausted quota
        val errQuota = runCatching {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 429,
                responseBody = """{"error":{"message":"You exceeded your current quota","type":"insufficient_quota","code":"insufficient_quota"}}""",
                requestId = "req_quota"
            )
        }.exceptionOrNull() as BlossomTalkException
        assertEquals(BlossomTalkErrorCategory.QUOTA_EXCEEDED, errQuota.category)
        assertFalse(errQuota.retryable)

        // 429 transient rate limit
        val errRate = runCatching {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 429,
                responseBody = """{"error":{"message":"Rate limit reached for requests","type":"requests","code":"rate_limit_exceeded"}}""",
                requestId = "req_rate"
            )
        }.exceptionOrNull() as BlossomTalkException
        assertEquals(BlossomTalkErrorCategory.RATE_LIMITED, errRate.category)
        assertTrue(errRate.retryable)

        // 404 model access
        val errModel = runCatching {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 404,
                responseBody = """{"error":{"message":"Model not found","code":"model_not_found"}}""",
                requestId = "req_404"
            )
        }.exceptionOrNull() as BlossomTalkException
        assertEquals(BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS, errModel.category)
        assertFalse(errModel.retryable)

        // 503 provider error
        val err503 = runCatching {
            BlossomTalkEngine.parseResponsesApiEnvelope(
                httpStatus = 503,
                responseBody = """{"error":{"message":"Service unavailable"}}""",
                requestId = "req_503"
            )
        }.exceptionOrNull() as BlossomTalkException
        assertEquals(BlossomTalkErrorCategory.PROVIDER_ERROR, err503.category)
        assertTrue(err503.retryable)
    }

    @Test
    fun okHttpTransport_timeoutMapsToTimeoutCategory() = runBlocking {
        // Bind a local socket that accepts the TCP connection and never responds so OkHttp hits its read timeout.
        ServerSocket(0).use { server ->
            val port = server.localPort
            val serverThread = thread(start = true) {
                runCatching {
                    server.accept().use { client ->
                        Thread.sleep(1500L)
                    }
                }
            }
            val fastTimeoutClient = OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(250, TimeUnit.MILLISECONDS)
                .callTimeout(350, TimeUnit.MILLISECONDS)
                .build()
            val transport = OkHttpBlossomTransport(
                client = fastTimeoutClient,
                allowCustomEndpointForTesting = true
            )
            val engine = BlossomTalkEngine(
                apiKeyStore = FakeApiKeyStore("sk-timeout-test"),
                transport = transport,
                endpointUrl = "http://127.0.0.1:$port/v1/responses"
            )

            try {
                engine.sendMessage("Hi", defaultRestingSnapshot(), emptyList())
                throw AssertionError("Expected timeout exception")
            } catch (e: BlossomTalkException) {
                assertEquals(BlossomTalkErrorCategory.TIMEOUT, e.category)
                assertTrue(e.retryable)
                assertTrue(e.cause is SocketTimeoutException || e.cause != null)
            } finally {
                serverThread.interrupt()
            }
        }
    }

    @Test
    fun okHttpTransport_realLoopbackPost_sendsBearerAuthAndExtractsRequestId() = runBlocking {
        var capturedRequestLine = ""
        var capturedAuthHeader = ""
        ServerSocket(0).use { server ->
            val port = server.localPort
            val serverThread = thread(start = true) {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    capturedRequestLine = reader.readLine().orEmpty()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Authorization:", ignoreCase = true)) {
                            capturedAuthHeader = line.substringAfter(":").trim()
                        }
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                    }
                    if (contentLength > 0) {
                        val buf = CharArray(contentLength)
                        reader.read(buf, 0, contentLength)
                    }
                    val respBody = buildCompletedEnvelope("Hello!", "warm", "[]")
                    val httpResp = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/json\r\n")
                        append("x-request-id: req_loopback_99\r\n")
                        append("Content-Length: ${respBody.toByteArray().size}\r\n")
                        append("Connection: close\r\n\r\n")
                        append(respBody)
                    }
                    socket.getOutputStream().write(httpResp.toByteArray())
                    socket.getOutputStream().flush()
                }
            }

            val transport = OkHttpBlossomTransport(allowCustomEndpointForTesting = true)
            val engine = BlossomTalkEngine(
                apiKeyStore = FakeApiKeyStore("sk-live-wire-check"),
                transport = transport,
                endpointUrl = "http://127.0.0.1:$port/v1/responses"
            )
            val result = engine.sendMessage("Hi", defaultRestingSnapshot(), emptyList())
            serverThread.join(2000L)

            assertTrue(capturedRequestLine.startsWith("POST /v1/responses"))
            assertEquals("Bearer sk-live-wire-check", capturedAuthHeader)
            assertEquals("Hello!", result.reply)
            assertEquals("req_loopback_99", result.diagnostics?.requestId)
        }
    }

    // --- ViewModel lifecycle, cancellation + late response, missing key, refusal retry, test connection ---

    @Test
    fun viewModel_missingKeyStartsNoNetworkCallAndShowsSettingsLocation() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore(null)
        val transport = RecordingTransport { _, _, _ ->
            throw AssertionError("Transport must NOT be called when no API key is saved")
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Hi")
        advanceUntilIdle()

        assertEquals(0, transport.requests.size)
        val status = vm.uiState.value.talkState.status
        assertTrue(status is BlossomTalkStatus.Error)
        val err = status as BlossomTalkStatus.Error
        assertEquals(BlossomTalkErrorCategory.MISSING_KEY, err.category)
        assertFalse(err.retryable)
        assertTrue(err.message.contains("Settings"))
        assertTrue(vm.uiState.value.talkState.isBubbleVisible)
        assertNull(vm.uiState.value.talkState.actionBatch)
    }

    @Test
    fun viewModel_cancellationFollowedByLateResponse_neverUpdatesBubbleOrDispatchesActions() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-cancel-test")
        val firstGate = CompletableDeferred<BlossomHttpResponse>()
        var callCount = 0
        val transport = RecordingTransport { _, _, _ ->
            callCount += 1
            if (callCount == 1) {
                // Simulate a transport that returns late even after cancellation
                firstGate.await()
            } else {
                BlossomHttpResponse(
                    statusCode = 200,
                    body = buildCompletedEnvelope("Second reply only.", "relaxed", "[]"),
                    requestId = "req_second"
                )
            }
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Nod yes")
        testScheduler.runCurrent()
        assertEquals(BlossomTalkStatus.Thinking, vm.uiState.value.talkState.status)

        // Cancel first request by sending a replacement message
        vm.sendTalkToBlossomMessage("Hi")
        advanceUntilIdle()

        // Now complete the stale first response late
        firstGate.complete(
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    "Stale nod reply",
                    "playful",
                    """[{"type":"nod_head_yes","intensity":0.9}]"""
                ),
                requestId = "req_stale"
            )
        )
        advanceUntilIdle()

        assertEquals("Second reply only.", vm.uiState.value.talkState.latestReply)
        assertTrue(vm.uiState.value.talkState.actionBatch?.actions.orEmpty().isEmpty())
        assertEquals(2, vm.uiState.value.talkState.history.size)
    }

    @Test
    fun viewModel_removingKeyCancelsInFlightTalkRequestAndBlocksLateResponse() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-remove-cancel")
        val gate = CompletableDeferred<BlossomHttpResponse>()
        val transport = RecordingTransport { _, _, _ -> gate.await() }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Nod yes")
        testScheduler.runCurrent()

        vm.removeOpenAiApiKey()
        gate.complete(
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    "Late reply after key removal",
                    "warm",
                    """[{"type":"nod_head_yes","intensity":0.9}]"""
                )
            )
        )
        advanceUntilIdle()

        assertEquals(OpenAiKeyStatus.NOT_SET, vm.uiState.value.openAiKeyStatus)
        assertNull(vm.uiState.value.talkState.latestReply)
        assertNull(vm.uiState.value.talkState.actionBatch)
        assertTrue(vm.uiState.value.talkState.history.isEmpty())
    }

    @Test
    fun viewModel_refusalDoesNotRetryAndTestConnectionDoesNotTouchChatOrActions() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-test-conn")
        var mode = "test_ok"
        val transport = RecordingTransport { _, _, _ ->
            if (mode == "test_ok") {
                BlossomHttpResponse(
                    statusCode = 200,
                    body = buildCompletedEnvelope("OK.", "relaxed", "[]"),
                    requestId = "req_conn_ok",
                    elapsedMs = 95L
                )
            } else {
                BlossomHttpResponse(
                    statusCode = 200,
                    body = """
                        {
                          "status": "completed",
                          "output": [
                            {"type":"message","role":"assistant","content":[{"type":"refusal","refusal":"Declined."}]}
                          ]
                        }
                    """.trimIndent(),
                    requestId = "req_refuse"
                )
            }
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        // 1. Test connection works even while Talk is OFF, sends no history/body snapshot, and touches no Talk state
        vm.testOpenAiConnection()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.openAiConnectionTestState is OpenAiConnectionTestState.Success)
        assertTrue(vm.uiState.value.talkState.history.isEmpty())
        assertNull(vm.uiState.value.talkState.latestReply)
        assertNull(vm.uiState.value.talkState.actionBatch)
        assertFalse(vm.uiState.value.talkState.isSpeaking)
        val testPayload = JSONObject(transport.requests.single().bodyJson)
        val testInput = testPayload.getJSONArray("input")
        assertEquals(1, testInput.length())
        assertFalse(testInput.getJSONObject(0).getString("content").contains("LIVE_BODY_STATE"))

        // 2. Refusal in Talk cannot be retried via retryLastTalkMessage()
        mode = "refusal"
        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Something refused")
        advanceUntilIdle()

        val status = vm.uiState.value.talkState.status as BlossomTalkStatus.Error
        assertEquals(BlossomTalkErrorCategory.REFUSAL, status.category)
        assertFalse(status.retryable)
        val countBeforeRetry = transport.requests.size
        vm.retryLastTalkMessage()
        advanceUntilIdle()
        assertEquals(countBeforeRetry, transport.requests.size)
        assertNull(vm.uiState.value.talkState.actionBatch)
    }

    // --- Encrypted key storage: save, replace, remove, fresh IV, invalidated key recovery ---

    @Test
    fun encryptedKeyStore_saveReplaceRemoveFreshIvAndInvalidatedKeyRecovery() {
        val tempDir = java.nio.file.Files.createTempDirectory("bloom_key_test").toFile()
        try {
            val file = File(tempDir, "openai_api_credential.bin")
            val provider = FakeAesGcmKeyProvider()
            val store = AndroidKeystoreOpenAiKeyStore(file, provider)

            assertEquals(OpenAiKeyStatus.NOT_SET, store.getStatus())
            assertNull(store.readKey().apiKey)

            // Save key
            assertTrue(store.saveKey("  sk-first-secret-key  "))
            assertEquals(OpenAiKeyStatus.SAVED, store.getStatus())
            assertEquals("sk-first-secret-key", store.readKey().apiKey)
            val blob1 = file.readBytes()
            assertFalse(String(blob1).contains("sk-first-secret-key"))

            // Saving again must produce a fresh random IV (different ciphertext bytes)
            assertTrue(store.saveKey("sk-first-secret-key"))
            val blob2 = file.readBytes()
            val iv1 = blob1.copyOfRange(2, 14)
            val iv2 = blob2.copyOfRange(2, 14)
            assertFalse(iv1.contentEquals(iv2))

            // Replace key takes effect immediately on next read
            assertTrue(store.saveKey("sk-second-replaced-key"))
            assertEquals("sk-second-replaced-key", store.readKey().apiKey)

            // Simulate restored blob / invalidated Keystore key -> asks for re-entry cleanly
            provider.invalidateCurrentKey()
            val afterInvalidation = store.readKey()
            assertEquals(OpenAiKeyStatus.NEEDS_REENTRY, afterInvalidation.status)
            assertNull(afterInvalidation.apiKey)

            // Saving a fresh key recovers automatically by regenerating the key
            assertTrue(store.saveKey("sk-recovered-key"))
            assertEquals(OpenAiKeyStatus.SAVED, store.getStatus())
            assertEquals("sk-recovered-key", store.readKey().apiKey)

            // Remove deletes encrypted blob cleanly
            store.removeKey()
            assertFalse(file.exists())
            assertEquals(OpenAiKeyStatus.NOT_SET, store.getStatus())
            assertNull(store.readKey().apiKey)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun viewModel_saveReplaceRemoveKey_updatesStatusAndNeverStoresPlaintextInUiState() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore(null)
        val transport = RecordingTransport { _, apiKey, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope("Echo check", "warm", "[]"),
                requestId = "req_for_${apiKey.takeLast(4)}"
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        assertEquals(OpenAiKeyStatus.NOT_SET, vm.uiState.value.openAiKeyStatus)

        assertTrue(vm.saveOpenAiApiKey("sk-alpha-1111"))
        assertEquals(OpenAiKeyStatus.SAVED, vm.uiState.value.openAiKeyStatus)
        assertEquals("Key saved", vm.uiState.value.openAiKeyFeedback)
        assertFalse(vm.uiState.value.toString().contains("sk-alpha-1111"))

        // Replace key -> next request uses the replacement immediately
        assertTrue(vm.saveOpenAiApiKey("sk-beta-2222"))
        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Hi")
        advanceUntilIdle()
        assertEquals("sk-beta-2222", transport.requests.single().apiKey)

        // Remove key
        vm.removeOpenAiApiKey()
        assertEquals(OpenAiKeyStatus.NOT_SET, vm.uiState.value.openAiKeyStatus)
    }

    @Test
    fun viewModel_retryTransientError_doesNotDuplicateHistoryOrReplayActions() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-retry-test")
        var attempt = 0
        val transport = RecordingTransport { _, _, _ ->
            attempt += 1
            when (attempt) {
                1 -> BlossomHttpResponse(
                    statusCode = 200,
                    body = buildCompletedEnvelope(
                        "Nodding yes.",
                        "warm",
                        """[{"type":"nod_head_yes","intensity":0.75}]"""
                    ),
                    requestId = "req_turn1"
                )
                2 -> BlossomHttpResponse(
                    statusCode = 503,
                    body = """{"error":{"message":"Temporary outage"}}""",
                    requestId = "req_turn2_fail"
                )
                else -> BlossomHttpResponse(
                    statusCode = 200,
                    body = buildCompletedEnvelope("Recovered cleanly.", "relaxed", "[]"),
                    requestId = "req_turn2_ok"
                )
            }
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Nod yes")
        advanceUntilIdle()
        val firstBatchToken = vm.uiState.value.talkState.actionBatch?.token
        assertEquals(2, vm.uiState.value.talkState.history.size)

        // Second message fails with transient 503: history stays at 2, action batch token unchanged
        vm.sendTalkToBlossomMessage("How are you?")
        advanceUntilIdle()
        val err = vm.uiState.value.talkState.status as BlossomTalkStatus.Error
        assertTrue(err.retryable)
        assertEquals(2, vm.uiState.value.talkState.history.size)
        assertEquals(firstBatchToken, vm.uiState.value.talkState.actionBatch?.token)

        // Manual retry succeeds: history becomes exactly 4 (no duplicate user message) and new batch has no nod replay
        vm.retryLastTalkMessage()
        advanceUntilIdle()
        assertEquals(BlossomTalkStatus.ShowingReply, vm.uiState.value.talkState.status)
        assertEquals("Recovered cleanly.", vm.uiState.value.talkState.latestReply)
        assertEquals(4, vm.uiState.value.talkState.history.size)
        assertEquals(
            listOf("Nod yes", "Nodding yes.", "How are you?", "Recovered cleanly."),
            vm.uiState.value.talkState.history.map { it.text }
        )
        assertTrue(vm.uiState.value.talkState.actionBatch?.actions.orEmpty().isEmpty())
    }

    // --- v40.0 Focused fixes: independent pose entry points, selective context, past touch, prompt grounding ---

    @Test
    fun entryPoint1_poseOff_chatSpreadCommand_dispatchesSpreadLabiaOnceWithoutPhysiologyDump() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-v40-pose-off")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    reply = "Sure, I’ll hold the spread pose for you.",
                    emotion = "warm",
                    actionsJson = """[{"type":"spread_labia","intensity":0.85}]"""
                ),
                requestId = "req_pose_cmd_1",
                elapsedMs = 175L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        // Start fresh with the exam spread pose OFF (button untouched) and non-zero physiology in background.
        assertFalse(vm.blossomViewportState.blossomSpreadPoseActive)
        vm.blossomViewportState.heartRateBpm = 104f
        vm.blossomViewportState.arousalWetness = 0.42f
        vm.blossomViewportState.touchStimulus = 0.35f

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Please do the spread pose")
        advanceUntilIdle()

        assertEquals(1, transport.requests.size)
        val reqBody = JSONObject(transport.requests.single().bodyJson)
        val userContent = reqBody.getJSONArray("input").getJSONObject(0).getString("content")
        assertTrue(userContent.contains("exam_spread_pose_active=false"))
        assertFalse(userContent.contains("heart_rate="))
        assertFalse(userContent.contains("arousal_wetness="))
        assertFalse(userContent.contains("touch_intensity="))
        assertFalse(userContent.contains("outer_labia_open="))

        val batch = vm.uiState.value.talkState.actionBatch
        assertNotNull(batch)
        assertEquals(1, batch!!.actions.size)
        assertEquals(BlossomActionType.SPREAD_LABIA, batch.actions.single().type)
    }

    @Test
    fun entryPoint2_manualPoseOn_askWhatPose_capturesActivePoseFlagWithoutUnrelatedPhysiology() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-v40-pose-on")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    reply = "I’m holding the Ask Blossom to Spread exam pose right now.",
                    emotion = "relaxed",
                    actionsJson = "[]"
                ),
                requestId = "req_pose_query_1",
                elapsedMs = 140L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        // Start fresh and turn the pose ON manually (as if tapping the UI toggle button), with elevated physiology.
        vm.blossomViewportState.blossomSpreadPoseActive = true
        vm.blossomViewportState.leftOuterSpread = 0.78f
        vm.blossomViewportState.leftInnerOpen = 0.64f
        vm.blossomViewportState.heartRateBpm = 118f
        vm.blossomViewportState.arousalWetness = 0.55f
        vm.blossomViewportState.touchStimulus = 0.72f

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("What pose are you holding?")
        advanceUntilIdle()

        assertEquals(1, transport.requests.size)
        val reqBody = JSONObject(transport.requests.single().bodyJson)
        val userContent = reqBody.getJSONArray("input").getJSONObject(0).getString("content")
        assertTrue(userContent.contains("exam_spread_pose_active=true"))
        // Active pose alone must NOT dump unrelated physiology or unrequested percentages
        assertFalse(userContent.contains("heart_rate="))
        assertFalse(userContent.contains("arousal_wetness="))
        assertFalse(userContent.contains("touch_intensity="))
        assertFalse(userContent.contains("phase="))
        assertFalse(userContent.contains("outer_labia_open="))
        assertFalse(userContent.contains("Touch:"))
        assertTrue(vm.uiState.value.talkState.actionBatch?.actions.orEmpty().isEmpty())
    }

    @Test
    fun touchFollowUp_howDoesThatFeelAfterTap_includesPastTouchContextWithoutUnrelatedPhysiology() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore("sk-v40-touch-feel")
        val transport = RecordingTransport { _, _, _ ->
            BlossomHttpResponse(
                statusCode = 200,
                body = buildCompletedEnvelope(
                    reply = "I felt a tap on my right breast.",
                    emotion = "warm",
                    actionsJson = "[]"
                ),
                requestId = "req_touch_feel_1",
                elapsedMs = 150L
            )
        }
        val engine = BlossomTalkEngine(apiKeyStore = keyStore, transport = transport)
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        // Record a completed recent tap (finger already lifted -> isOngoing = false) plus non-resting physiology.
        vm.blossomViewportState.recordTouchTelemetry(
            regionLabel = "right breast",
            actionType = "tap",
            isOngoing = false,
            nowMs = System.currentTimeMillis() - 1_000L
        )
        vm.blossomViewportState.heartRateBpm = 112f
        vm.blossomViewportState.arousalWetness = 0.44f
        vm.blossomViewportState.touchStimulus = 0.60f
        vm.blossomViewportState.peakPreEventActive = true

        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("How does that feel?")
        advanceUntilIdle()

        assertEquals(1, transport.requests.size)
        val userContent = JSONObject(transport.requests.single().bodyJson)
            .getJSONArray("input")
            .getJSONObject(0)
            .getString("content")

        // Must include touch region, action, and age phrased as a past event
        assertTrue(userContent.contains("Touch: past tap on right breast"))
        assertTrue(userContent.contains("ago)"))
        assertFalse(userContent.contains("currently touching"))
        assertFalse(userContent.contains("ongoing contact"))
        // Must NOT attach unrelated physiology or unrequested measurements on the word "feel"
        assertFalse(userContent.contains("heart_rate="))
        assertFalse(userContent.contains("arousal_wetness="))
        assertFalse(userContent.contains("touch_intensity="))
        assertFalse(userContent.contains("phase="))
        assertFalse(userContent.contains("outer_labia_open="))
        assertFalse(userContent.contains("Focused anatomy:"))
    }

    @Test
    fun selectiveContext_attachesOnlyRequestedPhysiologyOrMeasurementsAndAvoidsFalseMatches() = runTest {
        val richSnapshot = defaultRestingSnapshot().copy(
            selfSpreadActive = true,
            outerLabiaSpread = 0.74f,
            innerLabiaOpen = 0.62f,
            hoodRetraction = 0.45f,
            heartRateBpm = 118f,
            arousalWetness = 0.37f,
            touchStimulus = 0.52f,
            peakPhase = "pre_event_buildup",
            lastTouchedRegion = "right side",
            lastTouchAction = "tap",
            secondsSinceLastTouch = 1,
            isTouchOngoing = false
        )

        // 1. Heart rate question -> only heart_rate, no wetness/phase/touch/labia %
        val hrSelection = BlossomTalkEngine.selectContextForMessage("What is your heart rate?", richSnapshot)
        val hrBlock = richSnapshot.toContextBlock(hrSelection)
        assertTrue(hrBlock.contains("heart_rate=118bpm"))
        assertFalse(hrBlock.contains("arousal_wetness="))
        assertFalse(hrBlock.contains("phase="))
        assertFalse(hrBlock.contains("touch_intensity="))
        assertFalse(hrBlock.contains("outer_labia_open="))
        assertFalse(hrBlock.contains("Touch:"))

        // 2. Wetness question -> only arousal_wetness
        val wetSelection = BlossomTalkEngine.selectContextForMessage("How wet are you?", richSnapshot)
        val wetBlock = richSnapshot.toContextBlock(wetSelection)
        assertTrue(wetBlock.contains("arousal_wetness=37%"))
        assertFalse(wetBlock.contains("heart_rate="))
        assertFalse(wetBlock.contains("phase="))
        assertFalse(wetBlock.contains("touch_intensity="))

        // 3. Measurement question -> includes pose percentages without unrelated physiology
        val measSelection = BlossomTalkEngine.selectContextForMessage(
            "How open are your labia right now in percent?",
            richSnapshot
        )
        val measBlock = richSnapshot.toContextBlock(measSelection)
        assertTrue(measBlock.contains("exam_spread_pose_active=true"))
        assertTrue(measBlock.contains("outer_labia_open=74%"))
        assertTrue(measBlock.contains("inner_labia_open=62%"))
        assertTrue(measBlock.contains("hood_retracted=45%"))
        assertFalse(measBlock.contains("heart_rate="))
        assertFalse(measBlock.contains("arousal_wetness="))

        // 4. Ordinary greeting with active pose & recent tap -> minimal context (no pose/touch/physiology dump)
        val hiSelection = BlossomTalkEngine.selectContextForMessage("Hi Blossom!", richSnapshot)
        val hiBlock = richSnapshot.toContextBlock(hiSelection)
        assertFalse(hiBlock.contains("heart_rate="))
        assertFalse(hiBlock.contains("arousal_wetness="))
        assertFalse(hiBlock.contains("Touch:"))
        assertFalse(hiBlock.contains("Pose:"))

        // 5. Substring guard: "speak" must not trigger "peak" phase telemetry
        val speakSelection = BlossomTalkEngine.selectContextForMessage("Can you speak a little softer?", richSnapshot)
        assertFalse(speakSelection.includePeakPhase)
        assertFalse(speakSelection.hasAnyPhysiology)
    }

    @Test
    fun productionSystemPrompt_groundsRealControlsCharacterDialogueAndMeasurements() {
        val prompt = BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT
        assertTrue(prompt.contains("Ask Blossom to Spread"))
        assertTrue(prompt.contains("spread_labia"))
        assertTrue(prompt.contains("relax_hands"))
        assertTrue(prompt.contains("spread_legs"))
        assertTrue(prompt.contains("exam_spread_pose_active=true"))
        assertTrue(prompt.contains("I’m already holding that pose"))
        assertTrue(prompt.contains("Can you do that pose?"))
        assertTrue(prompt.contains("I felt a tap on my right side"))
        assertTrue(prompt.contains("Mention simulation only when asked"))
        assertTrue(prompt.contains("Give percentages only when the user asks for measurements"))
    }

    @Test
    fun v47IndependentArmMovementsAndPersistentEyesTalkActionsAndContext() {
        // 1. All 8 new independent arm action wire names + close_eyes/open_eyes parse cleanly
        val expectedNewTypes = listOf(
            "spread_labia_left" to BlossomActionType.SPREAD_LABIA_LEFT,
            "spread_labia_right" to BlossomActionType.SPREAD_LABIA_RIGHT,
            "grab_left_breast" to BlossomActionType.GRAB_LEFT_BREAST,
            "grab_right_breast" to BlossomActionType.GRAB_RIGHT_BREAST,
            "hand_over_mouth_left" to BlossomActionType.HAND_OVER_MOUTH_LEFT,
            "hand_over_mouth_right" to BlossomActionType.HAND_OVER_MOUTH_RIGHT,
            "release_left_arm" to BlossomActionType.RELEASE_LEFT_ARM,
            "release_right_arm" to BlossomActionType.RELEASE_RIGHT_ARM
        )
        for ((wire, expectedEnum) in expectedNewTypes) {
            val json = """{"reply":"Sure.","emotion":"warm","actions":[{"type":"$wire","intensity":0.85}]}"""
            val parsed = BlossomTalkEngine.parseStructuredResponse(json)
            assertEquals(1, parsed.actions.size)
            assertEquals(expectedEnum, parsed.actions[0].type)
            assertTrue("Prompt must document $wire", BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT.contains(wire))
        }

        // 2. Simultaneous independent combo (left arm spreads labia while right arm grabs right breast + closes eyes)
        val comboJson = """
            {
              "reply": "Okay, holding both for you and closing my eyes.",
              "emotion": "flushed",
              "actions": [
                {"type": "spread_labia_left", "intensity": 0.9},
                {"type": "grab_right_breast", "intensity": 0.85},
                {"type": "close_eyes", "intensity": 1.0}
              ]
            }
        """.trimIndent()
        val comboParsed = BlossomTalkEngine.parseStructuredResponse(comboJson)
        assertEquals(3, comboParsed.actions.size)
        assertEquals(
            listOf(BlossomActionType.SPREAD_LABIA_LEFT, BlossomActionType.GRAB_RIGHT_BREAST, BlossomActionType.CLOSE_EYES),
            comboParsed.actions.map { it.type }
        )

        // 3. Body context snapshot reports active independent arm poses and clitoral engorgement when relevant
        val session = BlossomViewportSessionState()
        session.leftArmPose = com.example.ui.components.BlossomArmPose.SPREAD_LABIA_1H_V
        session.rightArmPose = com.example.ui.components.BlossomArmPose.GRAB_BREAST
        session.eyesHeldClosed = true
        session.eyeBlink = 1.0f
        session.heartRateBpm = 136f
        session.arousalWetness = 0.925f
        session.clitoralEngorgement = 0.27f

        val snap = session.captureBodyContextSnapshot(nowMs = 5_000L)
        assertTrue(snap.eyesClosed)
        assertEquals(com.example.ui.components.BlossomArmPose.SPREAD_LABIA_1H_V.wireLabel, snap.leftArmPose)
        assertEquals(com.example.ui.components.BlossomArmPose.GRAB_BREAST.wireLabel, snap.rightArmPose)
        assertEquals(0.27f, snap.clitoralEngorgement, 1e-5f)

        val poseSel = BlossomTalkEngine.selectContextForMessage("What are your hands doing right now?", snap)
        val poseBlock = snap.toContextBlock(poseSel)
        assertTrue(poseBlock.contains("left_arm=${com.example.ui.components.BlossomArmPose.SPREAD_LABIA_1H_V.wireLabel}"))
        assertTrue(poseBlock.contains("right_arm=${com.example.ui.components.BlossomArmPose.GRAB_BREAST.wireLabel}"))

        val physSel = BlossomTalkEngine.selectContextForMessage("How swollen and wet are you?", snap)
        val physBlock = snap.toContextBlock(physSel)
        assertTrue(physBlock.contains("clitoral_engorgement=27%"))
        assertTrue(physBlock.contains("arousal_wetness=93%"))
    }

    @Test
    fun poseContextNamesHerBodyPosition() {
        // She can be on all fours, sitting partly up or in frog legs; the pose line said none of it.
        val base = defaultRestingSnapshot()
        val sel = BlossomTalkEngine.selectContextForMessage("What position are you in?", base)
        assertTrue(sel.includePose)
        assertTrue(base.toContextBlock(sel).contains("Pose: body=lying on back,"))
        assertTrue(base.copy(allFours = true, toesTucked = true).toContextBlock(sel)
            .contains("body=on all fours (hands and knees, toes tucked)"))
        assertTrue(base.copy(sitUp = 1f).toContextBlock(sel).contains("body=lying back, sitting partly up"))
        assertTrue(base.copy(frogLegs = 1f).toContextBlock(sel).contains("legs in frog-leg position"))
        assertFalse(base.copy(allFours = true, frogLegs = 1f).toContextBlock(sel).contains("frog-leg"))
        assertTrue(BlossomTalkEngine.selectContextForMessage("Are you on all fours?", base).includePose)
        assertTrue(BlossomTalkEngine.selectContextForMessage("Can you sit up?", base).includePose)

        val session = BlossomViewportSessionState()
        session.allFoursMode = true
        session.toesTucked = true
        session.sitUp = 1f
        val snap = session.captureBodyContextSnapshot(nowMs = 1_000L)
        assertTrue(snap.allFours && snap.toesTucked)
        assertEquals("sitting up does not apply on all fours", 0f, snap.sitUp, 0f)
    }

    // --- Helpers ---

    private fun defaultRestingSnapshot(): BlossomBodyContextSnapshot = BlossomBodyContextSnapshot(
        selfSpreadActive = false,
        outerLabiaSpread = 0f,
        innerLabiaOpen = 0f,
        hoodRetraction = 0f,
        leftLegSpread = 0f,
        rightLegSpread = 0f,
        headTurn = 0f,
        headPitch = 0f,
        mouthOpen = 0f,
        eyesClosed = false,
        heartRateBpm = 68f,
        touchStimulus = 0f,
        arousalWetness = 0f,
        peakPhase = "resting",
        lastTouchedRegion = "none",
        lastTouchAction = "none",
        secondsSinceLastTouch = null,
        selectedPartName = null,
        isFullBodyView = true,
        camZoom = 1.0f,
        eyeGazeX = 0f,
        eyeGazeY = 0f
    )

    private fun buildCompletedEnvelope(
        reply: String,
        emotion: String,
        actionsJson: String
    ): String {
        val innerJson = JSONObject().apply {
            put("reply", reply)
            put("emotion", emotion)
            put("actions", JSONArray(actionsJson))
        }.toString()

        return JSONObject().apply {
            put("id", "resp_test")
            put("status", "completed")
            put(
                "output",
                JSONArray().put(
                    JSONObject().apply {
                        put("type", "message")
                        put("role", "assistant")
                        put("status", "completed")
                        put(
                            "content",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("type", "output_text")
                                    put("text", innerJson)
                                }
                            )
                        )
                    }
                )
            )
        }.toString()
    }

    private fun JSONArray.toStringList(): List<String> =
        (0 until length()).map { getString(it) }

    // --- v49.0 OpenAI vs Built-in Gemini (Firebase AI Logic) provider switching ---

    @Test
    fun v49GeminiProvider_routesWithoutOpenAiKey_andParsesEmbodiedActions() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore(null) // Explicitly NO OpenAI key configured
        val openAiTransport = RecordingTransport { _, _, _ ->
            throw AssertionError("OpenAI transport must not be called when Gemini provider is selected")
        }
        val geminiBackend = RecordingGeminiBackend(
            turnResponder = { _, _, _ ->
                BlossomGeminiResult(
                    text = """{"reply":"Sure, I’ll close my eyes and rest my right hand there.","emotion":"warm","actions":[{"type":"close_eyes","intensity":0.85},{"type":"grab_right_breast","intensity":0.9}]}""",
                    elapsedMs = 142L
                )
            },
            testResponder = { _, _ ->
                BlossomGeminiResult(
                    text = """{"reply":"Gemini ready.","emotion":"relaxed","actions":[]}""",
                    elapsedMs = 95L
                )
            }
        )
        val engine = BlossomTalkEngine(
            apiKeyStore = keyStore,
            transport = openAiTransport,
            geminiBackend = geminiBackend
        )
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        assertEquals(BlossomLlmProvider.OPENAI, vm.uiState.value.talkLlmProvider)
        vm.setTalkLlmProvider(BlossomLlmProvider.GEMINI)
        assertEquals(BlossomLlmProvider.GEMINI, vm.uiState.value.talkLlmProvider)

        // Connection test succeeds under Gemini without any OpenAI key
        vm.testOpenAiConnection()
        advanceUntilIdle()
        val testSuccess = vm.uiState.value.openAiConnectionTestState as OpenAiConnectionTestState.Success
        assertTrue(testSuccess.message.contains("Connected to Gemini (${FirebaseAiBlossomGeminiBackend.DEFAULT_GEMINI_MODEL_ID})"))
        assertEquals(1, geminiBackend.testCalls.size)
        assertEquals(0, openAiTransport.requests.size)

        // Chat turn succeeds under Gemini without any OpenAI key and dispatches actions cleanly
        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Close your eyes and cup your right breast")
        advanceUntilIdle()

        assertEquals(0, openAiTransport.requests.size)
        assertEquals(1, geminiBackend.turnCalls.size)
        assertTrue(geminiBackend.turnCalls.single().userTurnText.contains("[LIVE_BODY_STATE]"))
        assertEquals(BlossomTalkStatus.ShowingReply, vm.uiState.value.talkState.status)
        assertEquals(
            "Sure, I’ll close my eyes and rest my right hand there.",
            vm.uiState.value.talkState.latestReply
        )
        val actions = vm.uiState.value.talkState.actionBatch?.actions.orEmpty()
        assertEquals(
            listOf(BlossomActionType.CLOSE_EYES, BlossomActionType.GRAB_RIGHT_BREAST),
            actions.map { it.type }
        )
    }

    @Test
    fun v49GeminiProvider_clearsMissingKeyErrorOnSwitch_andClassifiesErrorsCleanly() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val keyStore = FakeApiKeyStore(null)
        val openAiTransport = RecordingTransport { _, _, _ ->
            throw AssertionError("OpenAI transport should not be called")
        }
        val geminiBackend = RecordingGeminiBackend(
            turnResponder = { _, _, _ ->
                throw RuntimeException("HTTP 403 App Check token rejected")
            },
            testResponder = { _, _ ->
                BlossomGeminiResult(
                    text = """{"reply":"OK","emotion":"warm","actions":[]}""",
                    elapsedMs = 60L
                )
            }
        )
        val engine = BlossomTalkEngine(
            apiKeyStore = keyStore,
            transport = openAiTransport,
            geminiBackend = geminiBackend
        )
        val vm = AtlasViewModel.createForTesting(app, keyStore, engine)

        // Under OpenAI with no key, sending shows MISSING_KEY error
        vm.setTalkToBlossomAlphaEnabled(true)
        vm.sendTalkToBlossomMessage("Hello")
        advanceUntilIdle()
        val missingKeyErr = vm.uiState.value.talkState.status as BlossomTalkStatus.Error
        assertEquals(BlossomTalkErrorCategory.MISSING_KEY, missingKeyErr.category)

        // Switching to Gemini clears the stale MISSING_KEY bubble immediately
        vm.setTalkLlmProvider(BlossomLlmProvider.GEMINI)
        assertEquals(BlossomTalkStatus.Idle, vm.uiState.value.talkState.status)
        assertFalse(vm.uiState.value.talkState.isBubbleVisible)

        // Gemini 403 / App Check error surfaces transparently
        vm.sendTalkToBlossomMessage("Hello")
        advanceUntilIdle()
        val geminiErr = vm.uiState.value.talkState.status as BlossomTalkStatus.Error
        assertEquals(BlossomTalkErrorCategory.FORBIDDEN_OR_MODEL_ACCESS, geminiErr.category)
        assertFalse(geminiErr.retryable)

        // Switching back to OpenAI re-enforces OpenAI key gate
        vm.setTalkLlmProvider(BlossomLlmProvider.OPENAI)
        vm.sendTalkToBlossomMessage("Hello again")
        advanceUntilIdle()
        val openAiErr = vm.uiState.value.talkState.status as BlossomTalkStatus.Error
        assertEquals(BlossomTalkErrorCategory.MISSING_KEY, openAiErr.category)
    }

    @Test
    fun v50TalkActions_legExtensionAndUpperChestRest_parseSchemaAndContext() {
        val newWireActions = listOf(
            "rest_left_hand_chest" to BlossomActionType.REST_LEFT_HAND_CHEST,
            "rest_right_hand_chest" to BlossomActionType.REST_RIGHT_HAND_CHEST,
            "extend_left_leg" to BlossomActionType.EXTEND_LEFT_LEG,
            "extend_right_leg" to BlossomActionType.EXTEND_RIGHT_LEG,
            "extend_both_legs" to BlossomActionType.EXTEND_BOTH_LEGS,
            "bend_left_leg" to BlossomActionType.BEND_LEFT_LEG,
            "bend_right_leg" to BlossomActionType.BEND_RIGHT_LEG,
            "bend_both_legs" to BlossomActionType.BEND_BOTH_LEGS
        )

        // 1. All 8 new actions parse cleanly, exist in strict JSON schema enum, and appear in system prompt allowlist
        val schema = BlossomTalkEngine.buildStrictResponseSchema()
        val actionEnum = schema
            .getJSONObject("properties")
            .getJSONObject("actions")
            .getJSONObject("items")
            .getJSONObject("properties")
            .getJSONObject("type")
            .getJSONArray("enum")
        val enumValues = (0 until actionEnum.length()).map { actionEnum.getString(it) }.toSet()

        for ((wire, expected) in newWireActions) {
            assertEquals("Wire name $wire must resolve to $expected", expected, BlossomActionType.fromWireName(wire))
            assertTrue("Schema enum must include $wire", enumValues.contains(wire))
            assertTrue("System prompt allowlist must include $wire", BlossomTalkEngine.BLOSSOM_SYSTEM_PROMPT.contains(wire))
        }

        // 2. Structured response parsing accepts combined leg extension + upper-chest hand actions
        val parsed = BlossomTalkEngine.parseStructuredResponse(
            """{"reply":"Stretching my left leg out and resting my right hand on my chest.","emotion":"relaxed","actions":[{"type":"extend_left_leg","intensity":0.9},{"type":"rest_right_hand_chest","intensity":0.8}]}"""
        )
        assertEquals(2, parsed.actions.size)
        assertEquals(BlossomActionType.EXTEND_LEFT_LEG, parsed.actions[0].type)
        assertEquals(BlossomActionType.REST_RIGHT_HAND_CHEST, parsed.actions[1].type)

        // 3. Body context snapshot reflects extended legs and POSE_REGEX selects pose context for "extend"/"bend" queries
        val snapshot = BlossomBodyContextSnapshot(
            selfSpreadActive = false,
            outerLabiaSpread = 0f,
            innerLabiaOpen = 0f,
            hoodRetraction = 0f,
            leftLegSpread = 0f,
            rightLegSpread = 0f,
            headTurn = 0f,
            headPitch = 0f,
            mouthOpen = 0f,
            eyesClosed = false,
            heartRateBpm = 66f,
            touchStimulus = 0f,
            arousalWetness = 0f,
            peakPhase = "resting",
            lastTouchedRegion = "none",
            lastTouchAction = "none",
            secondsSinceLastTouch = null,
            selectedPartName = null,
            isFullBodyView = true,
            camZoom = 0.14f,
            leftLegExtended = true,
            rightLegExtended = false
        )
        val sel = BlossomTalkEngine.selectContextForMessage("Can you bend your left knee back?", snapshot)
        assertTrue("Leg extension/bend prompt must include pose context", sel.includePose)
        val block = snapshot.toContextBlock(sel)
        assertTrue("Context block must report extended left leg state: $block", block.contains("left leg extended straight"))
    }

    private data class CapturedGeminiTurn(
        val instructions: String,
        val history: List<BlossomChatTurn>,
        val userTurnText: String
    )

    private class RecordingGeminiBackend(
        override val modelId: String = FirebaseAiBlossomGeminiBackend.DEFAULT_GEMINI_MODEL_ID,
        private val turnResponder: suspend (String, List<BlossomChatTurn>, String) -> BlossomGeminiResult,
        private val testResponder: suspend (String, String) -> BlossomGeminiResult
    ) : BlossomGeminiBackend {
        val turnCalls = mutableListOf<CapturedGeminiTurn>()
        val testCalls = mutableListOf<Pair<String, String>>()

        override suspend fun generateTurnJson(
            instructions: String,
            history: List<BlossomChatTurn>,
            userTurnText: String
        ): BlossomGeminiResult {
            turnCalls.add(CapturedGeminiTurn(instructions, history, userTurnText))
            return turnResponder(instructions, history, userTurnText)
        }

        override suspend fun testConnectionJson(
            instructions: String,
            prompt: String
        ): BlossomGeminiResult {
            testCalls.add(instructions to prompt)
            return testResponder(instructions, prompt)
        }
    }

    private data class CapturedRequest(
        val url: String,
        val apiKey: String,
        val bodyJson: String
    )

    private class RecordingTransport(
        private val responder: suspend (url: String, apiKey: String, bodyJson: String) -> BlossomHttpResponse
    ) : BlossomHttpTransport {
        val requests = mutableListOf<CapturedRequest>()

        override suspend fun postJson(
            url: String,
            apiKey: String,
            requestBodyJson: String
        ): BlossomHttpResponse {
            requests.add(CapturedRequest(url, apiKey, requestBodyJson))
            return responder(url, apiKey, requestBodyJson)
        }
    }

    private class FakeApiKeyStore(initialKey: String?) : OpenAiApiKeyStore {
        private var storedKey: String? = initialKey
        var forceNeedsReentry: Boolean = false

        override fun getStatus(): OpenAiKeyStatus = when {
            forceNeedsReentry -> OpenAiKeyStatus.NEEDS_REENTRY
            storedKey.isNullOrBlank() -> OpenAiKeyStatus.NOT_SET
            else -> OpenAiKeyStatus.SAVED
        }

        override fun readKey(): ApiKeyReadResult = ApiKeyReadResult(
            apiKey = if (forceNeedsReentry) null else storedKey,
            status = getStatus()
        )

        override fun saveKey(rawKey: String): Boolean {
            val cleaned = rawKey.trim()
            if (!AndroidKeystoreOpenAiKeyStore.isPlausibleApiKey(cleaned)) return false
            storedKey = cleaned
            forceNeedsReentry = false
            return true
        }

        override fun removeKey() {
            storedKey = null
            forceNeedsReentry = false
        }
    }

    private class FakeAesGcmKeyProvider : AesGcmKeyProvider {
        private var currentKey: SecretKey? = null

        override fun requiresCallerGeneratedIv(): Boolean = true

        override fun getOrCreateKey(): SecretKey {
            return currentKey ?: generateAes256().also { currentKey = it }
        }

        override fun getExistingKey(): SecretKey? = currentKey

        override fun resetKey(): SecretKey = generateAes256().also { currentKey = it }

        fun invalidateCurrentKey() {
            currentKey = generateAes256()
        }

        private fun generateAes256(): SecretKey =
            KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
// AI Studio sync refresh 2026-12-22
