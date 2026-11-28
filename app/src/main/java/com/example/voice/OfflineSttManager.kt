package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.local.PreferredSttMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class SttUiState {
    data object Idle : SttUiState()
    data class Listening(
        val partialText: String = "",
        val engineLabel: String,
        val remainingFraction: Float = 1f,
        val remainingSeconds: Float = OfflineSttManager.SILENCE_TIMEOUT_MS / 1000f
    ) : SttUiState()
    data class Error(val messageFr: String) : SttUiState()
}

data class SttEngineDiagnostics(
    val voskModelInstalled: Boolean = false,
    val voskModelLoaded: Boolean = false,
    val voskSourceLabel: String = "Aucun modèle Vosk FR",
    val androidSpeechAvailable: Boolean = false,
    val activeEngineLabel: String = "Vérification..."
)

class OfflineSttManager(
    private val context: Context,
    private val modelManager: VoskModelManager
) {
    companion object {
        const val SILENCE_TIMEOUT_MS = 4000L
        private const val COUNTDOWN_TICK_MS = 50L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    val voskSpeechManager = VoskSpeechManager(context, modelManager)

    private val _uiState = MutableStateFlow<SttUiState>(SttUiState.Idle)
    val uiState: StateFlow<SttUiState> = _uiState.asStateFlow()

    private val _diagnostics = MutableStateFlow(SttEngineDiagnostics())
    val diagnostics: StateFlow<SttEngineDiagnostics> = _diagnostics.asStateFlow()

    private var androidSpeechRecognizer: SpeechRecognizer? = null
    private var currentTranscriptCallback: ((String) -> Unit)? = null
    private var countdownJob: Job? = null
    @Volatile
    private var lastActivityTimestampMs: Long = 0L
    @Volatile
    private var latestPartialText: String = ""
    private var activeListeningEngineLabel: String = ""

    fun refreshAndLoadModels(preferredMode: PreferredSttMode = PreferredSttMode.AUTO) {
        val availability = modelManager.checkAvailability()
        val androidAvailable = SpeechRecognizer.isRecognitionAvailable(context)

        _diagnostics.update {
            it.copy(
                voskModelInstalled = availability.isAvailable,
                voskSourceLabel = availability.sourceLabel,
                androidSpeechAvailable = androidAvailable,
                activeEngineLabel = computeActiveEngineLabel(
                    mode = preferredMode,
                    voskLoaded = voskSpeechManager.isModelLoaded,
                    voskInstalled = availability.isAvailable,
                    androidAvailable = androidAvailable
                )
            )
        }

        scope.launch {
            val state = voskSpeechManager.initializeModel()
            val updatedAvailability = modelManager.checkAvailability()
            val loaded = state is VoskModelState.Ready
            val sourceLabel = when (state) {
                is VoskModelState.Ready -> state.sourceLabel
                is VoskModelState.Error -> state.messageFr
                else -> updatedAvailability.sourceLabel
            }
            _diagnostics.update {
                it.copy(
                    voskModelInstalled = updatedAvailability.isAvailable || loaded,
                    voskModelLoaded = loaded,
                    voskSourceLabel = sourceLabel,
                    androidSpeechAvailable = androidAvailable,
                    activeEngineLabel = computeActiveEngineLabel(
                        mode = preferredMode,
                        voskLoaded = loaded,
                        voskInstalled = updatedAvailability.isAvailable || loaded,
                        androidAvailable = androidAvailable
                    )
                )
            }
        }
    }

    fun updatePreferredMode(mode: PreferredSttMode) {
        val diag = _diagnostics.value
        _diagnostics.update {
            it.copy(
                activeEngineLabel = computeActiveEngineLabel(
                    mode = mode,
                    voskLoaded = diag.voskModelLoaded,
                    voskInstalled = diag.voskModelInstalled,
                    androidAvailable = diag.androidSpeechAvailable
                )
            )
        }
    }

    private fun computeActiveEngineLabel(
        mode: PreferredSttMode,
        voskLoaded: Boolean,
        voskInstalled: Boolean,
        androidAvailable: Boolean
    ): String = when (mode) {
        PreferredSttMode.VOSK -> if (voskLoaded || voskInstalled) "Vosk FR (Hors-ligne)" else "Vosk FR (Modèle requis)"
        PreferredSttMode.ANDROID_OFFLINE -> if (androidAvailable) "Android FR (Hors-ligne)" else "Android STT indisponible"
        PreferredSttMode.AUTO -> when {
            voskLoaded || voskInstalled -> "Vosk FR (Hors-ligne)"
            androidAvailable -> "Android FR (Hors-ligne)"
            else -> "Modèle Vosk FR requis"
        }
    }

    fun startListening(
        preferredMode: PreferredSttMode,
        onFinalTranscript: (String) -> Unit
    ) {
        stopListeningInternal(dispatchPartial = false)
        currentTranscriptCallback = onFinalTranscript
        latestPartialText = ""

        val useVosk = when (preferredMode) {
            PreferredSttMode.VOSK -> true
            PreferredSttMode.ANDROID_OFFLINE -> false
            PreferredSttMode.AUTO -> voskSpeechManager.isModelLoaded
        }

        if (useVosk) {
            if (!voskSpeechManager.isModelLoaded) {
                _uiState.value = SttUiState.Error(
                    "Modèle Vosk français absent. Importez vosk-model-small-fr-0.22.zip dans l'onglet Moteurs ou placez-le dans assets/model-fr."
                )
                return
            }
            startVoskListening()
        } else {
            startAndroidOfflineListening()
        }
    }

    private fun startVoskListening() {
        val engineLabel = "Vosk FR (Hors-ligne)"
        activeListeningEngineLabel = engineLabel
        val started = voskSpeechManager.startListening(
            onPartial = { partial ->
                if (partial != latestPartialText) {
                    latestPartialText = partial
                    resetSilenceTimer()
                }
            },
            onResult = { text ->
                finishWithTranscript(text)
            },
            onError = { errorMsg ->
                cancelSilenceTimer()
                _uiState.value = SttUiState.Error(errorMsg)
            },
            onTimeout = {
                cancelSilenceTimer()
                _uiState.value = SttUiState.Idle
            }
        )
        if (started) {
            startSilenceCountdown(engineLabel, autoStopOnExpiry = true)
        }
    }

    private fun startAndroidOfflineListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _uiState.value = SttUiState.Error(
                    "Aucun service de reconnaissance vocale détecté. Importez le modèle Vosk FR (.zip) dans Moteurs."
                )
                return@post
            }

            runCatching {
                androidSpeechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                androidSpeechRecognizer = recognizer
                val engineLabel = "Android FR (Hors-ligne)"
                activeListeningEngineLabel = engineLabel

                recognizer.setRecognitionListener(object : android.speech.RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        startSilenceCountdown(engineLabel, autoStopOnExpiry = false)
                    }

                    override fun onBeginningOfSpeech() {
                        resetSilenceTimer()
                    }

                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        cancelSilenceTimer()
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Aucune parole détectée. Réessayez."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Pack vocal français hors-ligne non installé. Importez le modèle Vosk FR."
                            SpeechRecognizer.ERROR_AUDIO -> "Erreur audio du microphone."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission microphone requise."
                            else -> "Reconnaissance vocale hors-ligne indisponible (code $error). Utilisez Vosk FR."
                        }
                        _uiState.value = SttUiState.Error(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        cancelSilenceTimer()
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull().orEmpty()
                        if (best.isNotBlank()) {
                            finishWithTranscript(best)
                        } else {
                            _uiState.value = SttUiState.Idle
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank() && partial != latestPartialText) {
                            latestPartialText = partial
                            resetSilenceTimer()
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, SILENCE_TIMEOUT_MS)
                }
                recognizer.startListening(intent)
            }.onFailure { err ->
                cancelSilenceTimer()
                _uiState.value = SttUiState.Error("Erreur STT Android : ${err.localizedMessage}")
            }
        }
    }

    private fun startSilenceCountdown(engineLabel: String, autoStopOnExpiry: Boolean) {
        cancelSilenceTimer()
        lastActivityTimestampMs = System.currentTimeMillis()
        _uiState.value = SttUiState.Listening(
            partialText = latestPartialText,
            engineLabel = engineLabel,
            remainingFraction = 1f,
            remainingSeconds = SILENCE_TIMEOUT_MS / 1000f
        )

        countdownJob = mainScope.launch {
            while (isActive) {
                val elapsed = System.currentTimeMillis() - lastActivityTimestampMs
                val remainingMs = (SILENCE_TIMEOUT_MS - elapsed).coerceAtLeast(0L)
                val fraction = (remainingMs.toFloat() / SILENCE_TIMEOUT_MS.toFloat()).coerceIn(0f, 1f)
                val seconds = remainingMs / 1000f

                _uiState.value = SttUiState.Listening(
                    partialText = latestPartialText,
                    engineLabel = engineLabel,
                    remainingFraction = fraction,
                    remainingSeconds = seconds
                )

                if (remainingMs == 0L) {
                    if (autoStopOnExpiry) {
                        voskSpeechManager.stopListening()
                        delay(150L)
                        voskSpeechManager.forceFinalizeNow()
                    }
                    break
                }
                delay(COUNTDOWN_TICK_MS)
            }
        }
    }

    private fun resetSilenceTimer() {
        lastActivityTimestampMs = System.currentTimeMillis()
    }

    private fun cancelSilenceTimer() {
        countdownJob?.cancel()
        countdownJob = null
    }

    fun stopListening() {
        stopListeningInternal(dispatchPartial = true)
    }

    private fun stopListeningInternal(dispatchPartial: Boolean) {
        cancelSilenceTimer()
        if (dispatchPartial) {
            voskSpeechManager.stopListening()
            mainScope.launch {
                delay(150L)
                voskSpeechManager.forceFinalizeNow()
            }
        } else {
            voskSpeechManager.cancelListening()
        }

        mainHandler.post {
            runCatching {
                androidSpeechRecognizer?.stopListening()
                if (!dispatchPartial) {
                    androidSpeechRecognizer?.cancel()
                }
            }
        }

        if (!dispatchPartial) {
            _uiState.value = SttUiState.Idle
        }
    }

    private fun finishWithTranscript(text: String) {
        cancelSilenceTimer()
        val cb = currentTranscriptCallback
        currentTranscriptCallback = null
        mainHandler.post {
            _uiState.value = SttUiState.Idle
            cb?.invoke(text)
        }
    }

    fun resetVoskModel() {
        stopListeningInternal(dispatchPartial = false)
        voskSpeechManager.releaseModel()
        refreshAndLoadModels()
    }

    fun shutdown() {
        stopListeningInternal(dispatchPartial = false)
        mainHandler.post {
            runCatching { androidSpeechRecognizer?.destroy() }
            androidSpeechRecognizer = null
        }
        voskSpeechManager.releaseModel()
    }
}
