package com.example.data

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
import android.speech.tts.Voice
import java.util.Locale
import java.util.UUID

/**
 * Native Android voice bridge equivalent to Web Speech API (`speechSynthesis` + `SpeechRecognition`):
 * - Selects a female Hindi (`hi-IN`) or Indian-English (`en-IN`) TTS voice with gentle pitch/rate.
 * - Runs `SpeechRecognizer` with `hi-IN` language preference for Hindi/Hinglish/English commands.
 * - Reports clear, graceful status/error messages when recognition is unavailable or denied.
 */
class VoiceAssistantEngine(
    context: Context,
    private val onTtsReady: (voiceLocaleLabel: String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeechError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts ?: return@post
                        val selectedLabel = configureIndianFemaleVoice(engine)
                        engine.setPitch(1.06f)
                        engine.setSpeechRate(0.96f)
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post { onSpeakingChanged(true) }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post { onSpeakingChanged(false) }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post { onSpeakingChanged(false) }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                mainHandler.post { onSpeakingChanged(false) }
                            }
                        })
                        isTtsInitialized = true
                        onTtsReady(selectedLabel)
                    } else {
                        isTtsInitialized = false
                        onSpeechError("Voice synthesis is unavailable on this device. Text replies remain active.")
                    }
                }
            }
        } catch (_: Exception) {
            isTtsInitialized = false
            mainHandler.post {
                onSpeechError("Voice synthesis could not initialize on this device.")
            }
        }
    }

    private fun configureIndianFemaleVoice(engine: TextToSpeech): String {
        val hiIn = Locale("hi", "IN")
        val enIn = Locale("en", "IN")
        val voices: Set<Voice> = runCatching { engine.voices }.getOrNull().orEmpty()

        val femaleHints = listOf("female", "hia", "hid", "hie", "enf", "sfg", "lekha", "aditi", "kavya", "priya", "heera", "neerja", "#female")
        val preferredVoice = voices.firstOrNull { v ->
            val loc = v.locale
            val matchesHi = loc.language.equals("hi", true) && loc.country.equals("IN", true)
            val isFemale = femaleHints.any { hint -> v.name.contains(hint, true) }
            matchesHi && isFemale && !v.isNetworkConnectionRequired
        } ?: voices.firstOrNull { v ->
            v.locale.language.equals("hi", true) && v.locale.country.equals("IN", true) &&
                femaleHints.any { hint -> v.name.contains(hint, true) }
        } ?: voices.firstOrNull { v ->
            v.locale.language.equals("en", true) && v.locale.country.equals("IN", true) &&
                femaleHints.any { hint -> v.name.contains(hint, true) }
        } ?: voices.firstOrNull { v ->
            v.locale.language.equals("hi", true)
        } ?: voices.firstOrNull { v ->
            v.locale.language.equals("en", true) && v.locale.country.equals("IN", true)
        }

        if (preferredVoice != null) {
            val res = engine.setVoice(preferredVoice)
            if (res == TextToSpeech.SUCCESS) {
                return "${preferredVoice.locale.displayLanguage} (${preferredVoice.locale.country})"
            }
        }

        val hiResult = engine.setLanguage(hiIn)
        if (hiResult != TextToSpeech.LANG_MISSING_DATA && hiResult != TextToSpeech.LANG_NOT_SUPPORTED) {
            return "Hindi (IN)"
        }
        val enInResult = engine.setLanguage(enIn)
        if (enInResult != TextToSpeech.LANG_MISSING_DATA && enInResult != TextToSpeech.LANG_NOT_SUPPORTED) {
            return "English (IN)"
        }
        engine.setLanguage(Locale.getDefault())
        return Locale.getDefault().displayName
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (!isTtsInitialized) {
            onSpeechError("Voice engine is still starting up — reply shown as text.")
            return
        }
        mainHandler.post {
            try {
                stopListening()
                val utteranceId = UUID.randomUUID().toString()
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            } catch (_: Exception) {
                onSpeakingChanged(false)
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            runCatching { tts?.stop() }
            onSpeakingChanged(false)
        }
    }

    fun isRecognitionAvailable(): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    fun startListening() {
        mainHandler.post {
            if (!isRecognitionAvailable()) {
                onSpeechError("Speech recognition isn't supported on this device/emulator. Use the text input box below instead.")
                return@post
            }
            stopSpeaking()
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        onListeningChanged(true)
                    }

                    override fun onBeginningOfSpeech() {
                        onListeningChanged(true)
                    }

                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        onListeningChanged(false)
                    }

                    override fun onError(error: Int) {
                        onListeningChanged(false)
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "Microphone permission denied. Please allow mic access or type your command below."
                            SpeechRecognizer.ERROR_NO_MATCH ->
                                "Didn't catch that clearly. Tap the mic and try again, or type below."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "No voice detected. Tap the mic to speak again."
                            SpeechRecognizer.ERROR_AUDIO ->
                                "Audio recording issue — try again or use text input."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Network error during speech recognition. You can also type your command."
                            else ->
                                "Voice input stopped (code $error). You can type your command below."
                        }
                        onSpeechError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        onListeningChanged(false)
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        if (best.isNotBlank()) {
                            onFinalTranscript(best)
                        } else {
                            onSpeechError("Didn't catch that clearly. Try speaking again or type below.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            onPartialTranscript(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer.startListening(intent)
                onListeningChanged(true)
            } catch (_: Exception) {
                onListeningChanged(false)
                onSpeechError("Could not start microphone listening. Use the text input fallback below.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.cancel() }
            onListeningChanged(false)
        }
    }

    fun release() {
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            isTtsInitialized = false
        }
    }
}
