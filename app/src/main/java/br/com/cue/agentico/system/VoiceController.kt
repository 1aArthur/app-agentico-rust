package br.com.cue.agentico.system

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

data class VoiceUiSnapshot(
    val sttAvailable: Boolean = false,
    val ttsReady: Boolean = false,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val partialTranscript: String = "",
    val availableVoices: List<String> = emptyList(),
    val selectedVoice: String? = null,
    val selectedLanguageTag: String = "pt-BR",
    val lastError: String? = null,
)

/**
 * Controlador de voz thread-safe usando exclusivamente APIs públicas do Android:
 * - SpeechRecognizer: acionado SOMENTE por toque explícito, destruído após cada sessão.
 * - TextToSpeech: volume, idioma validado, voz e interrupção imediata.
 */
class VoiceController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    @Volatile
    private var isReleased = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null

    private val _state = MutableStateFlow(
        VoiceUiSnapshot(sttAvailable = SpeechRecognizer.isRecognitionAvailable(appContext)),
    )
    val state: StateFlow<VoiceUiSnapshot> = _state.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (isReleased) return@TextToSpeech
                val ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    val tts = textToSpeech
                    val voices = runCatching {
                        tts?.voices
                            ?.filter { it.locale.language in setOf("pt", "en", "es", "fr") }
                            ?.sortedBy { it.name }
                            ?.map { it.name }
                            .orEmpty()
                    }.getOrDefault(emptyList())
                    runCatching {
                        val locale = Locale.forLanguageTag(_state.value.selectedLanguageTag)
                        val avail = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA
                        if (avail >= TextToSpeech.LANG_AVAILABLE) {
                            tts?.language = locale
                        }
                    }
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (isReleased) return
                            _state.update { it.copy(isSpeaking = true) }
                            onSpeakingChanged(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            if (isReleased) return
                            _state.update { it.copy(isSpeaking = false) }
                            onSpeakingChanged(false)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (isReleased) return
                            _state.update { it.copy(isSpeaking = false, lastError = "Erro ao reproduzir voz") }
                            onSpeakingChanged(false)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (isReleased) return
                            _state.update {
                                it.copy(isSpeaking = false, lastError = "Erro ao reproduzir voz ($errorCode)")
                            }
                            onSpeakingChanged(false)
                        }
                    })
                    _state.update { it.copy(ttsReady = true, availableVoices = voices) }
                } else {
                    _state.update { it.copy(ttsReady = false) }
                }
            }
        } catch (_: RuntimeException) {
            _state.update { it.copy(ttsReady = false) }
        }
    }

    fun startListening(languageTag: String = _state.value.selectedLanguageTag) {
        if (isReleased) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            val msg = "Reconhecimento de fala indisponível neste dispositivo"
            _state.update { it.copy(lastError = msg, isListening = false) }
            onError(msg)
            return
        }
        stopSpeaking()
        stopListening()
        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (_: RuntimeException) {
            val msg = "Não foi possível criar o reconhecedor de fala"
            _state.update { it.copy(isListening = false, lastError = msg) }
            onError(msg)
            return
        }
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.update { it.copy(isListening = true, partialTranscript = "", lastError = null) }
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.update { it.copy(isListening = false) }
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Erro de áudio"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissão de microfone necessária"
                    SpeechRecognizer.ERROR_NO_MATCH -> "Nenhuma fala reconhecida"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tempo de fala esgotado"
                    else -> "Falha no reconhecimento de fala ($error)"
                }
                destroyRecognizerOnly()
                _state.update { it.copy(isListening = false, lastError = msg) }
                onError(msg)
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                destroyRecognizerOnly()
                _state.update { it.copy(isListening = false, partialTranscript = text) }
                if (text.isNotEmpty()) {
                    onFinalTranscript(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                _state.update { it.copy(partialTranscript = partial) }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer.startListening(intent)
        } catch (_: SecurityException) {
            destroyRecognizerOnly()
            val msg = "Permissão de microfone negada"
            _state.update { it.copy(isListening = false, lastError = msg) }
            onError(msg)
        } catch (_: RuntimeException) {
            destroyRecognizerOnly()
            val msg = "Não foi possível iniciar o microfone"
            _state.update { it.copy(isListening = false, lastError = msg) }
            onError(msg)
        }
    }

    private fun destroyRecognizerOnly() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            runCatching { current.cancel() }
            runCatching { current.destroy() }
        }
    }

    fun stopListening() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            runCatching { current.stopListening() }
            runCatching { current.cancel() }
            runCatching { current.destroy() }
        }
        _state.update { it.copy(isListening = false) }
    }

    fun setLanguage(languageTag: String) {
        val tts = textToSpeech
        if (tts != null) {
            runCatching {
                val locale = Locale.forLanguageTag(languageTag)
                val avail = tts.isLanguageAvailable(locale)
                if (avail >= TextToSpeech.LANG_AVAILABLE) {
                    tts.language = locale
                }
            }
        }
        _state.update { it.copy(selectedLanguageTag = languageTag) }
    }

    fun setVoice(voiceName: String?) {
        val tts = textToSpeech
        if (tts != null && voiceName != null) {
            runCatching {
                val match = tts.voices?.firstOrNull { it.name == voiceName }
                if (match != null) tts.voice = match
            }
        }
        _state.update { it.copy(selectedVoice = voiceName) }
    }

    fun speak(text: String, volume: Float = 0.9f) {
        if (isReleased) return
        val clean = text.trim()
        val tts = textToSpeech
        if (clean.isEmpty() || tts == null || !_state.value.ttsReady) return
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        val utteranceId = "anyclick-${UUID.randomUUID()}"
        runCatching {
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.onFailure {
            _state.update { it.copy(isSpeaking = false, lastError = "Falha ao reproduzir fala") }
            onSpeakingChanged(false)
        }
    }

    fun stopSpeaking() {
        val wasSpeaking = _state.value.isSpeaking
        runCatching { textToSpeech?.stop() }
        _state.update { it.copy(isSpeaking = false) }
        if (wasSpeaking) {
            onSpeakingChanged(false)
        }
    }

    fun release() {
        isReleased = true
        stopListening()
        stopSpeaking()
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
    }
}
