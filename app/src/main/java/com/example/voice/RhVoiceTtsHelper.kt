package com.example.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Classe utilitaire dédiée à l'intégration du moteur de synthèse vocale hors-ligne RHVoice
 * (`com.github.olga_yakovleva.rhvoice.android`) via l'API standard Android `TextToSpeech`.
 *
 * RHVoice n'étant pas publié en tant qu'artefact Maven/JitPack autonome, cette classe gère :
 * - la détection automatique du moteur RHVoice installé sur l'appareil,
 * - la sélection stricte de voix françaises hors-ligne (`!isNetworkConnectionRequired`),
 * - les paramètres de synthèse vocale adaptés au chantier,
 * - l'ouverture des écrans d'installation RHVoice / données vocales si absent.
 */
object RhVoiceTtsHelper {

    const val RHVOICE_PACKAGE = "com.github.olga_yakovleva.rhvoice.android"
    const val RHVOICE_FDROID_URL = "https://f-droid.org/packages/com.github.olga_yakovleva.rhvoice.android/"
    const val DEFAULT_SPEECH_RATE = 1.0f
    const val DEFAULT_PITCH = 1.0f

    fun isRhVoicePackage(packageName: String?, label: String? = null): Boolean {
        if (packageName == RHVOICE_PACKAGE) return true
        if (packageName?.contains("rhvoice", ignoreCase = true) == true) return true
        if (label?.contains("rhvoice", ignoreCase = true) == true) return true
        return false
    }

    fun isRhVoiceInstalled(context: Context): Boolean {
        return findInstalledRhVoicePackage(context) != null
    }

    fun findInstalledRhVoicePackage(context: Context): String? {
        val pm = context.packageManager
        val directMatch = runCatching {
            pm.getPackageInfo(RHVOICE_PACKAGE, 0)
            RHVOICE_PACKAGE
        }.getOrNull()
        if (directMatch != null) return directMatch

        val ttsIntent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
        val services = runCatching { pm.queryIntentServices(ttsIntent, 0) }.getOrDefault(emptyList())
        return services
            .mapNotNull { it.serviceInfo?.packageName }
            .firstOrNull { isRhVoicePackage(it) }
    }

    fun selectBestOfflineFrenchVoice(voices: Collection<Voice>?): Voice? {
        if (voices.isNullOrEmpty()) return null
        return voices
            .filter { voice ->
                voice.locale.language.equals(Locale.FRENCH.language, ignoreCase = true) &&
                    !voice.isNetworkConnectionRequired
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale.country.equals("FR", ignoreCase = true) }
                    .thenByDescending { it.quality }
                    .thenBy { it.latency }
            )
            .firstOrNull()
    }

    fun resolvePreferredEnginePackage(
        availableEngines: List<TtsEngineOption>,
        userPreferredPackage: String?
    ): String? {
        if (!userPreferredPackage.isNullOrBlank()) {
            return userPreferredPackage
        }
        return availableEngines.firstOrNull { it.isRhVoice }?.packageName
    }

    fun buildOfflineUtteranceParams(utteranceId: String): Bundle {
        return Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
    }

    fun createRhVoiceDownloadIntent(): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(RHVOICE_FDROID_URL))
    }

    fun createInstallTtsDataIntent(enginePackage: String? = null): Intent {
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            if (!enginePackage.isNullOrBlank()) {
                setPackage(enginePackage)
            }
        }
    }
}
