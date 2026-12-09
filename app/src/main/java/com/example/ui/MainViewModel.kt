package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DevisDatabase
import com.example.data.local.DevisEntity
import com.example.data.local.DevisRepository
import com.example.data.local.OfflinePreferencesRepository
import com.example.data.local.OfflineSettings
import com.example.data.local.PreferredSttMode
import com.example.domain.nlu.DimensionField
import com.example.domain.nlu.FrenchDimensionInterpreter
import com.example.domain.nlu.FrenchFormatters
import com.example.voice.OfflineSttManager
import com.example.voice.OfflineTtsManager
import com.example.voice.SttEngineDiagnostics
import com.example.voice.SttUiState
import com.example.voice.TtsStatus
import com.example.voice.VoskModelManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DevisFormState(
    val editingDevisId: Long? = null,
    val nomChantier: String = "Chantier Principal",
    val nomPiece: String = "Pièce 1",
    val hauteurText: String = "",
    val largeurText: String = "",
    val longueurText: String = "",
    val prixAuM2Text: String = "45",
    val notes: String = "",
    val lastTranscript: String? = null,
    val lastResponseMessage: String? = null,
    val lastUnderstood: Boolean? = null,
    val recentlyUpdatedFields: Set<DimensionField> = emptySet(),
    val chantierRecentlyUpdated: Boolean = false,
    val prixRecentlyUpdated: Boolean = false,
    val modelImportInProgress: Boolean = false,
    val modelImportFeedback: String? = null,
    val bannerFeedback: String? = null
) {
    val hauteurMeters: Double? get() = parsePositiveDecimal(hauteurText)
    val largeurMeters: Double? get() = parsePositiveDecimal(largeurText)
    val longueurMeters: Double? get() = parsePositiveDecimal(longueurText)
    val prixAuM2Parsed: Double? get() = parseNonNegativeDecimal(prixAuM2Text)
    val prixAuM2: Double get() = prixAuM2Parsed ?: 0.0

    val surfaceSolM2: Double?
        get() {
            val l = largeurMeters ?: return null
            val L = longueurMeters ?: return null
            return l * L
        }

    val surfaceMursM2: Double?
        get() {
            val h = hauteurMeters ?: return null
            val l = largeurMeters ?: return null
            val L = longueurMeters ?: return null
            return 2.0 * (l + L) * h
        }

    val volumeM3: Double?
        get() {
            val h = hauteurMeters ?: return null
            val l = largeurMeters ?: return null
            val L = longueurMeters ?: return null
            return h * l * L
        }

    val montantEstimeEur: Double?
        get() {
            val surface = surfaceSolM2 ?: return null
            val unitPrice = prixAuM2Parsed ?: return null
            return surface * unitPrice
        }

    val hasAnyDimension: Boolean
        get() = hauteurMeters != null || largeurMeters != null || longueurMeters != null

    private fun parsePositiveDecimal(text: String): Double? {
        val cleaned = text.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun parseNonNegativeDecimal(text: String): Double? {
        val cleaned = text.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it >= 0.0 }
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = DevisDatabase.getInstance(application)
    private val devisRepository = DevisRepository(database.devisDao())
    private val prefsRepository = OfflinePreferencesRepository(application)
    private val voskModelManager = VoskModelManager(application)
    private val sttManager = OfflineSttManager(application, voskModelManager)
    private val ttsManager = OfflineTtsManager(application)

    private val _formState = MutableStateFlow(DevisFormState())
    val formState: StateFlow<DevisFormState> = _formState.asStateFlow()

    val savedDevis: StateFlow<List<DevisEntity>> = devisRepository.allDevis
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val settings: StateFlow<OfflineSettings> = prefsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = OfflineSettings()
        )

    val sttState: StateFlow<SttUiState> = sttManager.uiState
    val sttDiagnostics: StateFlow<SttEngineDiagnostics> = sttManager.diagnostics
    val ttsStatus: StateFlow<TtsStatus> = ttsManager.status

    init {
        viewModelScope.launch {
            val initialSettings = prefsRepository.settings.first()
            _formState.update {
                it.copy(prixAuM2Text = FrenchFormatters.formatInputText(initialSettings.defaultPrixAuM2))
            }
            sttManager.refreshAndLoadModels(initialSettings.preferredSttMode)
            ttsManager.initialize(initialSettings.preferredTtsEnginePackage)
        }
    }

    fun toggleVoiceCapture() {
        when (sttState.value) {
            is SttUiState.Listening -> sttManager.stopListening()
            else -> {
                ttsManager.stopSpeaking()
                sttManager.startListening(settings.value.preferredSttMode) { transcript ->
                    processVoiceTranscript(transcript)
                }
            }
        }
    }

    fun processVoiceTranscript(transcript: String) {
        val result = FrenchDimensionInterpreter.interpret(transcript)
        _formState.update { current ->
            if (result.clearRequested) {
                current.copy(
                    hauteurText = "",
                    largeurText = "",
                    longueurText = "",
                    lastTranscript = transcript,
                    lastResponseMessage = result.confirmationSpeechFr,
                    lastUnderstood = true,
                    recentlyUpdatedFields = emptySet(),
                    chantierRecentlyUpdated = false,
                    prixRecentlyUpdated = false
                )
            } else if (result.understood) {
                current.copy(
                    nomChantier = result.nomChantier ?: current.nomChantier,
                    hauteurText = result.hauteurMeters?.let { FrenchFormatters.formatInputText(it) }
                        ?: current.hauteurText,
                    largeurText = result.largeurMeters?.let { FrenchFormatters.formatInputText(it) }
                        ?: current.largeurText,
                    longueurText = result.longueurMeters?.let { FrenchFormatters.formatInputText(it) }
                        ?: current.longueurText,
                    prixAuM2Text = result.prixAuM2Eur?.let { FrenchFormatters.formatInputText(it) }
                        ?: current.prixAuM2Text,
                    lastTranscript = transcript,
                    lastResponseMessage = result.confirmationSpeechFr,
                    lastUnderstood = true,
                    recentlyUpdatedFields = result.updatedFieldSet,
                    chantierRecentlyUpdated = result.nomChantier != null,
                    prixRecentlyUpdated = result.prixAuM2Eur != null
                )
            } else {
                current.copy(
                    lastTranscript = transcript,
                    lastResponseMessage = result.confirmationSpeechFr,
                    lastUnderstood = false,
                    recentlyUpdatedFields = emptySet(),
                    chantierRecentlyUpdated = false,
                    prixRecentlyUpdated = false
                )
            }
        }

        if (settings.value.autoSpeakConfirmation) {
            ttsManager.speak(result.confirmationSpeechFr)
        }

        if (result.updatedFieldSet.isNotEmpty() || result.nomChantier != null || result.prixAuM2Eur != null) {
            viewModelScope.launch {
                delay(2800)
                _formState.update {
                    it.copy(
                        recentlyUpdatedFields = emptySet(),
                        chantierRecentlyUpdated = false,
                        prixRecentlyUpdated = false
                    )
                }
            }
        }
    }

    fun replayLastResponse() {
        val msg = _formState.value.lastResponseMessage ?: return
        ttsManager.speak(msg)
    }

    fun updateNomChantier(value: String) {
        val alphanumeric = value
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '\'' || it == '_' }
            .take(64)
        _formState.update { it.copy(nomChantier = alphanumeric) }
    }

    fun updateNomPiece(value: String) {
        _formState.update { it.copy(nomPiece = value.take(48)) }
    }

    fun updateDimensionText(field: DimensionField, value: String) {
        val sanitized = sanitizeDecimalInput(value, maxDecimalPlaces = 3)
        _formState.update {
            when (field) {
                DimensionField.HAUTEUR -> it.copy(hauteurText = sanitized)
                DimensionField.LARGEUR -> it.copy(largeurText = sanitized)
                DimensionField.LONGUEUR -> it.copy(longueurText = sanitized)
            }
        }
    }

    fun updatePrixAuM2Text(value: String) {
        val sanitized = sanitizeDecimalInput(value, maxDecimalPlaces = 2)
        _formState.update { it.copy(prixAuM2Text = sanitized) }
    }

    private fun sanitizeDecimalInput(raw: String, maxDecimalPlaces: Int): String {
        val builder = StringBuilder()
        var hasSeparator = false
        var decimalCount = 0
        for (ch in raw) {
            when {
                ch.isDigit() -> {
                    if (!hasSeparator || decimalCount < maxDecimalPlaces) {
                        builder.append(ch)
                        if (hasSeparator) decimalCount++
                    }
                }
                (ch == ',' || ch == '.') && !hasSeparator -> {
                    if (builder.isEmpty()) builder.append('0')
                    builder.append(ch)
                    hasSeparator = true
                }
            }
        }
        return builder.toString()
    }

    fun updateNotes(value: String) {
        _formState.update { it.copy(notes = value) }
    }

    fun resetDimensions() {
        _formState.update {
            it.copy(
                editingDevisId = null,
                hauteurText = "",
                largeurText = "",
                longueurText = "",
                notes = "",
                lastTranscript = null,
                lastResponseMessage = null,
                lastUnderstood = null,
                recentlyUpdatedFields = emptySet()
            )
        }
    }

    fun saveCurrentQuote() {
        val form = _formState.value
        if (!form.hasAnyDimension) {
            _formState.update {
                it.copy(bannerFeedback = "Saisissez au moins une dimension avant d'enregistrer.")
            }
            return
        }

        viewModelScope.launch {
            val entity = DevisEntity(
                id = form.editingDevisId ?: 0L,
                nomChantier = form.nomChantier.ifBlank { "Chantier Principal" },
                nomPiece = form.nomPiece.ifBlank { "Pièce" },
                hauteurM = form.hauteurMeters,
                largeurM = form.largeurMeters,
                longueurM = form.longueurMeters,
                prixAuM2 = form.prixAuM2,
                notes = form.notes
            )
            val savedId = devisRepository.saveDevis(entity)
            _formState.update {
                it.copy(
                    editingDevisId = savedId,
                    bannerFeedback = "Devis « ${entity.nomPiece} » enregistré localement."
                )
            }
            if (settings.value.autoSpeakConfirmation) {
                ttsManager.speak("Devis pour ${entity.nomPiece} enregistré hors-ligne.")
            }
        }
    }

    fun loadQuoteIntoEditor(devis: DevisEntity) {
        _formState.update {
            it.copy(
                editingDevisId = devis.id,
                nomChantier = devis.nomChantier,
                nomPiece = devis.nomPiece,
                hauteurText = devis.hauteurM?.let { v -> FrenchFormatters.formatInputText(v) }.orEmpty(),
                largeurText = devis.largeurM?.let { v -> FrenchFormatters.formatInputText(v) }.orEmpty(),
                longueurText = devis.longueurM?.let { v -> FrenchFormatters.formatInputText(v) }.orEmpty(),
                prixAuM2Text = FrenchFormatters.formatInputText(devis.prixAuM2),
                notes = devis.notes,
                lastTranscript = null,
                lastResponseMessage = "Devis chargé : ${devis.nomPiece}. Vous pouvez modifier les mesures à la voix.",
                lastUnderstood = true
            )
        }
    }

    fun deleteQuote(id: Long) {
        viewModelScope.launch {
            devisRepository.deleteDevis(id)
            if (_formState.value.editingDevisId == id) {
                _formState.update { it.copy(editingDevisId = null) }
            }
        }
    }

    fun clearBannerFeedback() {
        _formState.update { it.copy(bannerFeedback = null) }
    }

    fun importVoskModelZip(uri: Uri) {
        viewModelScope.launch {
            _formState.update {
                it.copy(modelImportInProgress = true, modelImportFeedback = null)
            }
            val res = voskModelManager.importModelFromZip(uri)
            res.onSuccess {
                sttManager.resetVoskModel()
                sttManager.refreshAndLoadModels(settings.value.preferredSttMode)
                _formState.update {
                    it.copy(
                        modelImportInProgress = false,
                        modelImportFeedback = "Modèle Vosk FR importé et prêt hors-ligne."
                    )
                }
            }.onFailure { err ->
                _formState.update {
                    it.copy(
                        modelImportInProgress = false,
                        modelImportFeedback = "Échec d'import : ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun deleteVoskModel() {
        voskModelManager.deleteImportedModel()
        sttManager.resetVoskModel()
        _formState.update {
            it.copy(modelImportFeedback = "Modèle Vosk local supprimé.")
        }
    }

    fun setSttMode(mode: PreferredSttMode) {
        viewModelScope.launch {
            prefsRepository.setPreferredSttMode(mode)
            sttManager.updatePreferredMode(mode)
        }
    }

    fun selectTtsEngine(packageName: String?) {
        viewModelScope.launch {
            prefsRepository.setPreferredTtsEngine(packageName)
            ttsManager.switchEngine(packageName)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAutoSpeakConfirmation(enabled)
        }
    }

    fun updateDefaultPrixAuM2(value: Double) {
        viewModelScope.launch {
            prefsRepository.setDefaultPrixAuM2(value)
            _formState.update { it.copy(prixAuM2Text = FrenchFormatters.formatInputText(value)) }
        }
    }

    fun speakSampleText(text: String) {
        ttsManager.speak(text)
    }

    override fun onCleared() {
        super.onCleared()
        sttManager.shutdown()
        ttsManager.shutdown()
    }
}
