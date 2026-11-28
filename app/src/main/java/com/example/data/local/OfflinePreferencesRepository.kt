package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.offlinePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "devis_vocal_prefs"
)

enum class PreferredSttMode(val labelFr: String) {
    AUTO("Automatique (Vosk prioritaire)"),
    VOSK("Vosk (Modèle local FR)"),
    ANDROID_OFFLINE("Android Hors-ligne (fr-FR)")
}

data class OfflineSettings(
    val preferredSttMode: PreferredSttMode = PreferredSttMode.AUTO,
    val preferredTtsEnginePackage: String? = null,
    val autoSpeakConfirmation: Boolean = true,
    val defaultPrixAuM2: Double = 45.0
)

class OfflinePreferencesRepository(private val context: Context) {

    private object Keys {
        val STT_MODE = stringPreferencesKey("stt_mode")
        val TTS_ENGINE_PKG = stringPreferencesKey("tts_engine_pkg")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val DEFAULT_PRIX_M2 = doublePreferencesKey("default_prix_m2")
    }

    val settings: Flow<OfflineSettings> = context.offlinePrefsDataStore.data.map { prefs ->
        val sttModeName = prefs[Keys.STT_MODE]
        val sttMode = PreferredSttMode.entries.firstOrNull { it.name == sttModeName }
            ?: PreferredSttMode.AUTO
        OfflineSettings(
            preferredSttMode = sttMode,
            preferredTtsEnginePackage = prefs[Keys.TTS_ENGINE_PKG]?.takeIf { it.isNotBlank() },
            autoSpeakConfirmation = prefs[Keys.AUTO_SPEAK] ?: true,
            defaultPrixAuM2 = prefs[Keys.DEFAULT_PRIX_M2] ?: 45.0
        )
    }

    suspend fun setPreferredSttMode(mode: PreferredSttMode) {
        context.offlinePrefsDataStore.edit { it[Keys.STT_MODE] = mode.name }
    }

    suspend fun setPreferredTtsEngine(packageName: String?) {
        context.offlinePrefsDataStore.edit {
            if (packageName.isNullOrBlank()) {
                it.remove(Keys.TTS_ENGINE_PKG)
            } else {
                it[Keys.TTS_ENGINE_PKG] = packageName
            }
        }
    }

    suspend fun setAutoSpeakConfirmation(enabled: Boolean) {
        context.offlinePrefsDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setDefaultPrixAuM2(price: Double) {
        context.offlinePrefsDataStore.edit { it[Keys.DEFAULT_PRIX_M2] = price }
    }
}
