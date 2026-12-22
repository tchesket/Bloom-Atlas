package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Coordinates Android on-device voice dictation ([SpeechRecognizer]) and spoken replies
 * ([TextToSpeech]) for Talk to Blossom (Alpha), keeping UI composables lifecycle-safe and concise.
 */
internal class BlossomVoiceBridge(
    context: Context,
    private val onListeningUpdate: (Boolean, String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeechPlaybackChanged: (Boolean) -> Unit,
    private val onNotice: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val utteranceCounter = AtomicInteger(0)

    private var ttsEngine: TextToSpeech? = null
    private var ttsInitialized = false
    private var pendingUtterance: Triple<String, Float, Float>? = null

    private var recognizer: SpeechRecognizer? = null
    private var listeningActive = false

    init {
        ttsEngine = TextToSpeech(appContext) { initCode ->
            if (initCode != TextToSpeech.SUCCESS) return@TextToSpeech
            val engine = ttsEngine ?: return@TextToSpeech
            val langResult = engine.setLanguage(Locale.getDefault())
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { onSpeechPlaybackChanged(true) }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onSpeechPlaybackChanged(false) }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onSpeechPlaybackChanged(false) }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { onSpeechPlaybackChanged(false) }
                    }
                }
            )
            ttsInitialized = true
            pendingUtterance?.let { (text, bpm, wetness) ->
                pendingUtterance = null
                speak(text, bpm, wetness)
            }
        }
    }

    fun speak(reply: String, heartRateBpm: Float, arousalWetness: Float) {
        val cleaned = reply.trim()
        if (cleaned.isEmpty()) return
        val engine = ttsEngine ?: return
        if (!ttsInitialized) {
            pendingUtterance = Triple(cleaned, heartRateBpm, arousalWetness)
            return
        }
        val bpmRatio = ((heartRateBpm - 68f) / 84f).coerceIn(0f, 1f)
        val arousal = arousalWetness.coerceIn(0f, 1f)
        val pitch = (1.03f + arousal * 0.06f + bpmRatio * 0.03f).coerceIn(0.95f, 1.15f)
        val rate = (0.96f + bpmRatio * 0.10f).coerceIn(0.90f, 1.10f)
        engine.setPitch(pitch)
        engine.setSpeechRate(rate)
        val uid = "blossom_turn_${utteranceCounter.incrementAndGet()}"
        engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, uid)
    }

    fun stopSpeaking() {
        pendingUtterance = null
        runCatching { ttsEngine?.stop() }
        onSpeechPlaybackChanged(false)
    }

    fun isDictationSupported(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startDictation(unavailableMessage: String) {
        if (!isDictationSupported()) {
            onNotice(unavailableMessage)
            return
        }
        stopSpeaking()
        stopDictation()

        val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = sr
        listeningActive = true
        onListeningUpdate(true, "")

        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    listeningActive = false
                }

                override fun onError(error: Int) {
                    listeningActive = false
                    onListeningUpdate(false, "")
                    if (error != SpeechRecognizer.ERROR_CLIENT &&
                        error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        onNotice("Voice capture interrupted — try tapping the mic again or typing.")
                    }
                }

                override fun onResults(results: Bundle?) {
                    listeningActive = false
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    onListeningUpdate(false, "")
                    if (spoken.isNotEmpty()) {
                        onFinalTranscript(spoken)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!listeningActive) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        onListeningUpdate(true, partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
        )

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        runCatching {
            sr.startListening(intent)
        }.onFailure {
            listeningActive = false
            onListeningUpdate(false, "")
            onNotice(unavailableMessage)
        }
    }

    fun stopDictation() {
        listeningActive = false
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
        onListeningUpdate(false, "")
    }

    fun pauseAudio() {
        stopDictation()
        stopSpeaking()
    }

    fun release() {
        pauseAudio()
        runCatching { ttsEngine?.shutdown() }
        ttsEngine = null
        ttsInitialized = false
    }
}
// AI Studio sync refresh 2026-12-22
