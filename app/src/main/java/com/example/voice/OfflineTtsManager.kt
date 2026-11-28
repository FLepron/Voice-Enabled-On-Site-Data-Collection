package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

data class TtsEngineOption(
    val packageName: String,
    val label: String,
    val isRhVoice: Boolean
)

data class TtsStatus(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeEnginePackage: String? = null,
    val activeEngineLabel: String = "Initialisation...",
    val isRhVoiceInstalled: Boolean = false,
    val isUsingRhVoice: Boolean = false,
    val frenchOfflineVoiceAvailable: Boolean = false,
    val availableEngines: List<TtsEngineOption> = emptyList(),
    val statusMessageFr: String = "Initialisation de la synthèse vocale..."
)

class OfflineTtsManager(private val context: Context) {

    private val _status = MutableStateFlow(TtsStatus())
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    private var tts: TextToSpeech? = null
    private var requestedEnginePackage: String? = null

    fun initialize(preferredEnginePackage: String? = null) {
        requestedEnginePackage = preferredEnginePackage
        shutdownInternal()

        val targetPackage = preferredEnginePackage ?: RhVoiceTtsHelper.findInstalledRhVoicePackage(context)
        createTtsInstance(targetPackage)
    }

    private fun createTtsInstance(enginePackage: String?) {
        val listener = TextToSpeech.OnInitListener { initStatus ->
            val currentTts = tts ?: return@OnInitListener
            val engines = runCatching {
                currentTts.engines.map { info ->
                    TtsEngineOption(
                        packageName = info.name,
                        label = info.label,
                        isRhVoice = RhVoiceTtsHelper.isRhVoicePackage(info.name, info.label)
                    )
                }
            }.getOrDefault(emptyList())

            val resolvedRhPackage = RhVoiceTtsHelper.resolvePreferredEnginePackage(
                availableEngines = engines,
                userPreferredPackage = requestedEnginePackage
            )

            if (requestedEnginePackage == null &&
                resolvedRhPackage != null &&
                enginePackage != resolvedRhPackage
            ) {
                createTtsInstance(resolvedRhPackage)
                return@OnInitListener
            }

            val rhInstalled = engines.any { it.isRhVoice } || RhVoiceTtsHelper.isRhVoiceInstalled(context)

            if (initStatus != TextToSpeech.SUCCESS) {
                _status.update {
                    it.copy(
                        isReady = false,
                        availableEngines = engines,
                        isRhVoiceInstalled = rhInstalled,
                        activeEngineLabel = "Indisponible",
                        statusMessageFr = "Moteur TTS indisponible sur cet appareil."
                    )
                }
                return@OnInitListener
            }

            configureFrenchOfflineVoice(currentTts, enginePackage, engines, rhInstalled)
        }

        tts = if (!enginePackage.isNullOrBlank()) {
            TextToSpeech(context.applicationContext, listener, enginePackage)
        } else {
            TextToSpeech(context.applicationContext, listener)
        }
    }

    private fun configureFrenchOfflineVoice(
        engine: TextToSpeech,
        boundPackage: String?,
        engines: List<TtsEngineOption>,
        rhInstalled: Boolean
    ) {
        val localeResult = engine.setLanguage(Locale.FRANCE)
            .let { result ->
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.FRENCH)
                } else {
                    result
                }
            }

        engine.setSpeechRate(RhVoiceTtsHelper.DEFAULT_SPEECH_RATE)
        engine.setPitch(RhVoiceTtsHelper.DEFAULT_PITCH)

        val offlineFrenchVoice = RhVoiceTtsHelper.selectBestOfflineFrenchVoice(
            runCatching { engine.voices }.getOrNull()
        )
        if (offlineFrenchVoice != null) {
            runCatching { engine.voice = offlineFrenchVoice }
        }

        val activePkg = boundPackage ?: engine.defaultEngine
        val activeOpt = engines.firstOrNull { it.packageName == activePkg }
        val usingRh = activeOpt?.isRhVoice == true || RhVoiceTtsHelper.isRhVoicePackage(activePkg)

        val langSupported = localeResult != TextToSpeech.LANG_MISSING_DATA &&
            localeResult != TextToSpeech.LANG_NOT_SUPPORTED

        val offlineReady = langSupported && (offlineFrenchVoice != null || usingRh)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _status.update { it.copy(isSpeaking = true) }
            }

            override fun onDone(utteranceId: String?) {
                _status.update { it.copy(isSpeaking = false) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _status.update { it.copy(isSpeaking = false) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _status.update { it.copy(isSpeaking = false) }
            }
        })

        val label = activeOpt?.label ?: if (usingRh) "RHVoice" else (activePkg ?: "TTS Système")
        val statusMsg = when {
            usingRh && langSupported -> "RHVoice prêt en français (100% hors-ligne)."
            offlineReady -> "$label prêt en français hors-ligne."
            langSupported -> "$label actif (vérifiez la voix française hors-ligne dans les réglages Android)."
            else -> "Voix française non installée pour $label. Installez RHVoice ou le pack français hors-ligne."
        }

        _status.update {
            it.copy(
                isReady = langSupported,
                activeEnginePackage = activePkg,
                activeEngineLabel = label,
                isRhVoiceInstalled = rhInstalled,
                isUsingRhVoice = usingRh,
                frenchOfflineVoiceAvailable = offlineReady,
                availableEngines = engines,
                statusMessageFr = statusMsg
            )
        }
    }

    fun speak(text: String) {
        val currentTts = tts ?: return
        if (!_status.value.isReady || text.isBlank()) return

        val utteranceId = UUID.randomUUID().toString()
        val params = RhVoiceTtsHelper.buildOfflineUtteranceParams(utteranceId)
        currentTts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _status.update { it.copy(isSpeaking = false) }
    }

    fun switchEngine(packageName: String?) {
        initialize(packageName)
    }

    private fun shutdownInternal() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    fun shutdown() {
        shutdownInternal()
        _status.update { it.copy(isReady = false, isSpeaking = false) }
    }
}
