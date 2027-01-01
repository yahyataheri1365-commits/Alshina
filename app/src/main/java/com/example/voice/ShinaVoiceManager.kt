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
import java.util.Locale
import java.util.UUID

enum class VoiceStatus(val persianLabel: String) {
    READY("آماده"),
    LISTENING("در حال شنیدن..."),
    PROCESSING("در حال پردازش..."),
    SPEAKING("در حال صحبت..."),
    RECONNECTING("در حال اتصال مجدد..."),
    ERROR("خطا در صدا")
}

class ShinaVoiceManager(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
    private val onWakeWordDetected: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var continuousMode = false

    private val _status = MutableStateFlow(VoiceStatus.READY)
    val status: StateFlow<VoiceStatus> = _status.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var speechRate = 1.0f
    private var speechPitch = 1.0f

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val persianLocale = Locale("fa", "IR")
                    val res = tts?.setLanguage(persianLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        Log.w(TAG, "Persian TTS voice not installed; using device default locale.")
                        tts?.setLanguage(Locale.getDefault())
                    }
                    tts?.setSpeechRate(speechRate)
                    tts?.setPitch(speechPitch)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _status.value = VoiceStatus.SPEAKING
                        }

                        override fun onDone(utteranceId: String?) {
                            _status.value = VoiceStatus.READY
                            if (continuousMode) {
                                startListening(continuous = true)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _status.value = VoiceStatus.READY
                        }
                    })
                    ttsReady = true
                } else {
                    Log.e(TAG, "TTS initialization failed: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech", e)
        }
    }

    fun updateVoiceTuning(speed: Double, pitch: Double) {
        speechRate = speed.toFloat().coerceIn(0.5f, 2.0f)
        speechPitch = pitch.toFloat().coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun setProcessing() {
        _status.value = VoiceStatus.PROCESSING
        _audioLevel.value = 0.25f
    }

    fun setReady() {
        _status.value = VoiceStatus.READY
        _audioLevel.value = 0f
    }

    fun startListening(continuous: Boolean = false) {
        continuousMode = continuous
        _lastError.value = null
        // Interrupt speaking for natural barge-in
        stopSpeaking()

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _status.value = VoiceStatus.ERROR
            _lastError.value = "سرویس تشخیص گفتار روی این دستگاه فعال نیست."
            return
        }

        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(createListener())
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            }
            _partialText.value = ""
            _status.value = VoiceStatus.LISTENING
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer start failed", e)
            _status.value = VoiceStatus.ERROR
            _lastError.value = e.localizedMessage ?: "خطا در شروع ضبط صدا"
        }
    }

    fun stopListening() {
        continuousMode = false
        _audioLevel.value = 0f
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
        } catch (_: Exception) {
        }
        if (_status.value == VoiceStatus.LISTENING || _status.value == VoiceStatus.RECONNECTING) {
            _status.value = VoiceStatus.READY
        }
    }

    fun speak(text: String) {
        val clean = text
            .replace(Regex("```[\\s\\S]*?```"), " کد تولید شد. ")
            .replace(Regex("[*_#`>]"), "")
            .trim()
        if (clean.isBlank()) return
        if (!ttsReady || tts == null) {
            Log.w(TAG, "TTS not ready yet")
            return
        }
        _status.value = VoiceStatus.SPEAKING
        tts?.speak(
            clean.take(1600),
            TextToSpeech.QUEUE_FLUSH,
            null,
            UUID.randomUUID().toString()
        )
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (_status.value == VoiceStatus.SPEAKING) {
            _status.value = VoiceStatus.READY
        }
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _status.value = VoiceStatus.LISTENING
            _lastError.value = null
        }

        override fun onBeginningOfSpeech() {
            _status.value = VoiceStatus.LISTENING
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _audioLevel.value = normalized
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _audioLevel.value = 0f
            _status.value = VoiceStatus.PROCESSING
        }

        override fun onError(error: Int) {
            _audioLevel.value = 0f
            val shouldRetry = continuousMode && (
                error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                )
            if (shouldRetry) {
                _status.value = VoiceStatus.RECONNECTING
                startListening(continuous = true)
                return
            }
            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "خطا در دسترسی به میکروفون"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفون صادر نشده است"
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "خطای شبکه در تشخیص گفتار"
                SpeechRecognizer.ERROR_NO_MATCH -> "صدایی تشخیص داده نشد، دوباره تلاش کنید"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "زمان شنیدن به پایان رسید"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "سرویس گفتار مشغول است"
                else -> "خطا در تشخیص گفتار (کد $error)"
            }
            _lastError.value = msg
            _status.value = VoiceStatus.ERROR
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
            _audioLevel.value = 0f
            if (text.isNotEmpty()) {
                val wakePhrases = listOf("سلام شینا", "هی شینا", "شینا")
                val matchedWake = wakePhrases.firstOrNull { text.startsWith(it) }
                if (matchedWake != null && continuousMode) {
                    val command = text.removePrefix(matchedWake).trim()
                    onWakeWordDetected(command.ifBlank { text })
                } else {
                    onFinalTranscript(text)
                }
            } else {
                _status.value = VoiceStatus.READY
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            _partialText.value = matches?.firstOrNull()?.trim().orEmpty()
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun release() {
        continuousMode = false
        try {
            recognizer?.destroy()
            recognizer = null
        } catch (_: Exception) {
        }
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "ShinaVoiceManager"
    }
}
