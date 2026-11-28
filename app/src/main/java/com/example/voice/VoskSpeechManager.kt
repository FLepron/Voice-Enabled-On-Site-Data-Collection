package com.example.voice

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

sealed class VoskModelState {
    data object Uninitialized : VoskModelState()
    data class Loading(val messageFr: String) : VoskModelState()
    data class Ready(val sourceLabel: String) : VoskModelState()
    data class MissingModel(val messageFr: String) : VoskModelState()
    data class Error(val messageFr: String) : VoskModelState()
}

/**
 * Gestionnaire dédié à la reconnaissance vocale hors-ligne Vosk en français.
 * - Charge le modèle acoustique français depuis `assets/` (ex: `assets/model-fr`)
 *   ou depuis le stockage interne importé (`filesDir/vosk-model-fr`).
 * - Initialise `Model`, `Recognizer` et `SpeechService` à 16 kHz hors-ligne.
 */
class VoskSpeechManager(
    private val context: Context,
    private val modelManager: VoskModelManager
) {
    companion object {
        const val SAMPLE_RATE = 16000.0f
        val ASSET_MODEL_CANDIDATES = listOf(
            "model-fr",
            "vosk-model-fr",
            "vosk-model-small-fr-0.22",
            "model-small-fr"
        )
    }

    private val loadMutex = Mutex()

    private val _modelState = MutableStateFlow<VoskModelState>(VoskModelState.Uninitialized)
    val modelState: StateFlow<VoskModelState> = _modelState.asStateFlow()

    private var voskModel: Model? = null
    private var speechService: SpeechService? = null
    private val accumulatedSegments = mutableListOf<String>()
    private var lastPartialText: String = ""
    private var currentOnFinalResult: ((String) -> Unit)? = null
    private var currentOnTimeout: (() -> Unit)? = null
    private var sessionFinalized = false

    val isModelLoaded: Boolean
        get() = voskModel != null

    /**
     * Recherche et charge le modèle de langue française hors-ligne :
     * 1. Vérifie d'abord un modèle déjà décompressé dans `filesDir/vosk-model-fr`.
     * 2. Sinon, recherche un modèle embarqué dans `assets/` (`model-fr`, `vosk-model-small-fr-0.22`, etc.),
     *    le copie dans le stockage interne et l'initialise.
     */
    suspend fun initializeModel(): VoskModelState = loadMutex.withLock {
        voskModel?.let {
            val ready = VoskModelState.Ready(
                sourceLabel = modelManager.checkAvailability().sourceLabel
            )
            _modelState.value = ready
            return@withLock ready
        }

        withContext(Dispatchers.IO) {
            runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }

            val localDir = modelManager.getLocalModelDir()
            if (modelManager.isValidVoskModelDir(localDir)) {
                return@withContext loadModelFromDirectory(
                    dir = localDir,
                    sourceLabel = "Modèle Vosk FR local"
                )
            }

            val assetCandidate = findBundledFrenchAssetModel()
            if (assetCandidate != null) {
                _modelState.value = VoskModelState.Loading(
                    "Extraction du modèle français ($assetCandidate)..."
                )
                return@withContext unpackAndLoadAssetModel(assetCandidate)
            }

            val missing = VoskModelState.MissingModel(
                "Aucun modèle Vosk FR trouvé dans assets/model-fr ni importé."
            )
            _modelState.value = missing
            missing
        }
    }

    fun findBundledFrenchAssetModel(): String? {
        val assets = context.assets
        for (candidate in ASSET_MODEL_CANDIDATES) {
            val confEntries = runCatching { assets.list("$candidate/conf") }.getOrNull()
            val amEntries = runCatching { assets.list("$candidate/am") }.getOrNull()
            if (!confEntries.isNullOrEmpty() && !amEntries.isNullOrEmpty()) {
                return candidate
            }
        }
        return null
    }

    private suspend fun unpackAndLoadAssetModel(assetName: String): VoskModelState {
        val hasUuid = runCatching {
            context.assets.list(assetName)?.contains("uuid") == true
        }.getOrDefault(false)

        if (hasUuid) {
            val unpackedWithStorageService = unpackViaStorageService(assetName)
            if (unpackedWithStorageService != null) {
                voskModel = unpackedWithStorageService
                val ready = VoskModelState.Ready("Modèle Vosk FR intégré ($assetName)")
                _modelState.value = ready
                return ready
            }
        }

        // Copie récursive directe depuis AssetManager (fonctionne même sans fichier uuid)
        val targetDir = modelManager.getLocalModelDir()
        return runCatching {
            targetDir.deleteRecursively()
            copyAssetFolder(context.assets, assetName, targetDir)
            if (!modelManager.isValidVoskModelDir(targetDir)) {
                targetDir.deleteRecursively()
                error("Le dossier assets/$assetName ne contient pas un modèle Vosk complet.")
            }
            loadModelFromDirectory(
                dir = targetDir,
                sourceLabel = "Modèle Vosk FR intégré ($assetName)"
            )
        }.getOrElse { err ->
            val errorState = VoskModelState.Error(
                "Impossible de charger le modèle depuis assets/$assetName : ${err.localizedMessage}"
            )
            _modelState.value = errorState
            errorState
        }
    }

    private suspend fun unpackViaStorageService(assetName: String): Model? =
        suspendCoroutine { continuation ->
            StorageService.unpack(
                context,
                assetName,
                VoskModelManager.INTERNAL_MODEL_DIR,
                { model -> continuation.resume(model) },
                { continuation.resume(null) }
            )
        }

    private fun loadModelFromDirectory(dir: File, sourceLabel: String): VoskModelState {
        _modelState.value = VoskModelState.Loading("Chargement du modèle Vosk FR...")
        return runCatching {
            val model = Model(dir.absolutePath)
            voskModel = model
            val ready = VoskModelState.Ready(sourceLabel)
            _modelState.value = ready
            ready
        }.getOrElse { err ->
            val errState = VoskModelState.Error(
                "Échec d'initialisation Vosk : ${err.localizedMessage}"
            )
            _modelState.value = errState
            errState
        }
    }

    private fun copyAssetFolder(assets: AssetManager, assetPath: String, destDir: File) {
        val entries = assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            destDir.mkdirs()
            for (child in entries) {
                copyAssetFolder(assets, "$assetPath/$child", File(destDir, child))
            }
        }
    }

    /**
     * Démarre l'écoute micro hors-ligne avec `Recognizer` et `SpeechService`.
     * Accumule tous les segments parlés (`onResult` + `onPartialResult`) jusqu'à
     * l'arrêt explicite (`stopListening`) ou l'expiration du délai de silence.
     */
    fun startListening(
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onTimeout: () -> Unit
    ): Boolean {
        val model = voskModel ?: run {
            onError("Modèle Vosk français non chargé. Importez vosk-model-small-fr-0.22.zip ou placez-le dans assets/model-fr.")
            return false
        }

        stopListeningInternal()
        accumulatedSegments.clear()
        lastPartialText = ""
        currentOnFinalResult = onResult
        currentOnTimeout = onTimeout
        sessionFinalized = false

        return try {
            val recognizer = Recognizer(model, SAMPLE_RATE)
            val service = SpeechService(recognizer, SAMPLE_RATE)
            speechService = service
            service.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String?) {
                    val partial = extractJsonField(hypothesis, "partial")
                    if (partial.isNotBlank()) {
                        lastPartialText = partial
                        onPartial(buildCombinedTranscript(partial))
                    }
                }

                override fun onResult(hypothesis: String?) {
                    val segment = extractJsonField(hypothesis, "text")
                    if (segment.isNotBlank()) {
                        accumulatedSegments.add(segment)
                        lastPartialText = ""
                        onPartial(buildCombinedTranscript(""))
                    }
                }

                override fun onFinalResult(hypothesis: String?) {
                    val finalSegment = extractJsonField(hypothesis, "text")
                        .ifBlank { lastPartialText }
                    if (finalSegment.isNotBlank()) {
                        accumulatedSegments.add(finalSegment)
                    }
                    lastPartialText = ""
                    finalizeSession()
                }

                override fun onError(exception: Exception?) {
                    stopListeningInternal()
                    if (!sessionFinalized) {
                        sessionFinalized = true
                        onError(exception?.localizedMessage ?: "Erreur d'écoute Vosk.")
                    }
                }

                override fun onTimeout() {
                    finalizeSession()
                }
            })
            true
        } catch (e: IOException) {
            stopListeningInternal()
            onError("Impossible d'ouvrir le microphone : ${e.localizedMessage}")
            false
        }
    }

    fun buildCombinedTranscript(currentPartial: String = lastPartialText): String {
        return buildList {
            addAll(accumulatedSegments)
            if (currentPartial.isNotBlank()) add(currentPartial)
        }.joinToString(" ").trim()
    }

    fun stopListening() {
        val service = speechService
        if (service != null) {
            runCatching { service.stop() }
            // Si onFinalResult ne se déclenche pas immédiatement, finalise proprement avec l'accumulé
            if (!sessionFinalized && (accumulatedSegments.isNotEmpty() || lastPartialText.isNotBlank())) {
                // Laisse une chance au callback Vosk onFinalResult, sinon finalizeSession est idempotent
            }
        } else {
            finalizeSession()
        }
    }

    fun forceFinalizeNow() {
        if (!sessionFinalized) {
            if (lastPartialText.isNotBlank()) {
                accumulatedSegments.add(lastPartialText)
                lastPartialText = ""
            }
            finalizeSession()
        }
    }

    private fun finalizeSession() {
        if (sessionFinalized) return
        sessionFinalized = true
        val fullText = buildCombinedTranscript("")
        val onRes = currentOnFinalResult
        val onTout = currentOnTimeout
        stopListeningInternal()
        if (fullText.isNotBlank()) {
            onRes?.invoke(fullText)
        } else {
            onTout?.invoke()
        }
    }

    fun cancelListening() {
        sessionFinalized = true
        currentOnFinalResult = null
        currentOnTimeout = null
        accumulatedSegments.clear()
        lastPartialText = ""
        stopListeningInternal()
    }

    private fun stopListeningInternal() {
        runCatching {
            speechService?.stop()
            speechService?.shutdown()
        }
        speechService = null
    }

    fun releaseModel() {
        stopListeningInternal()
        runCatching { voskModel?.close() }
        voskModel = null
        _modelState.value = VoskModelState.Uninitialized
    }

    fun extractJsonField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching {
            JSONObject(json).optString(key, "").trim()
        }.getOrDefault("")
    }
}
