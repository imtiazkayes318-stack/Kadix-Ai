package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

private const val TAG = "VoiceController"

enum class VoiceLocale(val tag: String, val label: String) {
    ENGLISH("en-US", "English"),
    BENGALI("bn-BD", "বাংলা")
}

data class VoiceUiState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val rmsLevel: Float = 0f,
    val selectedLocale: VoiceLocale = VoiceLocale.ENGLISH,
    val isSpeaking: Boolean = false,
    val speakingMessageId: String? = null,
    val isTtsReady: Boolean = false,
    val voiceError: String? = null
)

class VoiceAssistantController(private val context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var lastSpokenText: String = ""
    private var speechRate: Float = 1.0f

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true) }
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false, speakingMessageId = null) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update {
                                it.copy(
                                    isSpeaking = false,
                                    speakingMessageId = null,
                                    voiceError = "Audio playback error occurred."
                                )
                            }
                        }
                    })
                    _state.update { it.copy(isTtsReady = true) }
                } else {
                    Log.w(TAG, "TextToSpeech initialization returned status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun setVoiceLocale(locale: VoiceLocale) {
        _state.update { it.copy(selectedLocale = locale, voiceError = null) }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.6f)
        textToSpeech?.setSpeechRate(speechRate)
    }

    fun clearError() {
        _state.update { it.copy(voiceError = null) }
    }

    fun clearTranscript() {
        _state.update { it.copy(partialTranscript = "", finalTranscript = "") }
    }

    fun startListening(onResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.update {
                it.copy(
                    isListening = false,
                    voiceError = "Speech recognition service is not available on this device."
                )
            }
            return
        }

        stopSpeaking()
        speechRecognizer?.destroy()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update {
                    it.copy(
                        isListening = true,
                        partialTranscript = "",
                        voiceError = null,
                        rmsLevel = 0.1f
                    )
                }
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                _state.update { it.copy(rmsLevel = normalized) }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.update { it.copy(isListening = false, rmsLevel = 0f) }
            }

            override fun onError(error: Int) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Microphone audio capture error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Voice recognition requires network connectivity."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Please try speaking again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap microphone to try again."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Please wait."
                    else -> "Voice recognition could not complete."
                }
                _state.update {
                    it.copy(
                        isListening = false,
                        rmsLevel = 0f,
                        voiceError = message
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                _state.update {
                    it.copy(
                        isListening = false,
                        rmsLevel = 0f,
                        partialTranscript = text,
                        finalTranscript = text,
                        voiceError = if (text.isBlank()) "No speech recognized." else null
                    )
                }
                if (text.isNotBlank()) {
                    onResult(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _state.update { it.copy(partialTranscript = partial) }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val localeTag = _state.value.selectedLocale.tag
        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            recognizer.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _state.update {
                it.copy(
                    isListening = false,
                    voiceError = "Could not start voice recognition on this device."
                )
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isListening = false, rmsLevel = 0f) }
    }

    fun speak(messageId: String, markdownText: String) {
        val tts = textToSpeech
        if (tts == null || !_state.value.isTtsReady) {
            _state.update { it.copy(voiceError = "Text-to-Speech engine is still initializing.") }
            return
        }

        val cleanText = cleanMarkdownForSpeech(markdownText)
        if (cleanText.isBlank()) return

        if (_state.value.isSpeaking && _state.value.speakingMessageId == messageId) {
            stopSpeaking()
            return
        }

        val containsBengali = cleanText.any { it in '\u0980'..'\u09FF' }
        val targetLocale = if (containsBengali) Locale("bn", "BD") else Locale.US
        val langResult = tts.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US)
        }

        tts.setSpeechRate(speechRate)
        lastSpokenText = cleanText
        _state.update {
            it.copy(
                isSpeaking = true,
                speakingMessageId = messageId,
                voiceError = null
            )
        }
        tts.speak(cleanText.take(3500), TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stopSpeaking() {
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isSpeaking = false, speakingMessageId = null) }
    }

    private fun cleanMarkdownForSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " Code snippet omitted. ")
            .replace(Regex("`([^`]*)`"), "$1")
            .replace(Regex("[#*_~>]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun destroy() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
        } catch (_: Exception) {
        }
    }
}
