package com.example.voice

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class VoskModelAvailability(
    val isAvailable: Boolean,
    val sourceLabel: String,
    val localDirectoryPath: String? = null,
    val assetDirectoryName: String? = null
)

class VoskModelManager(private val context: Context) {

    companion object {
        const val ASSET_MODEL_DIR = "model-fr"
        const val INTERNAL_MODEL_DIR = "vosk-model-fr"
    }

    fun getLocalModelDir(): File = File(context.filesDir, INTERNAL_MODEL_DIR)

    fun checkAvailability(): VoskModelAvailability {
        val localDir = getLocalModelDir()
        if (isValidVoskModelDir(localDir)) {
            return VoskModelAvailability(
                isAvailable = true,
                sourceLabel = "Modèle Vosk FR importé",
                localDirectoryPath = localDir.absolutePath
            )
        }

        val hasAssetModel = VoskSpeechManager.ASSET_MODEL_CANDIDATES.any { candidate ->
            val confEntries = runCatching { context.assets.list("$candidate/conf") }.getOrNull()
            val amEntries = runCatching { context.assets.list("$candidate/am") }.getOrNull()
            !confEntries.isNullOrEmpty() && !amEntries.isNullOrEmpty()
        }

        if (hasAssetModel) {
            return VoskModelAvailability(
                isAvailable = true,
                sourceLabel = "Modèle Vosk FR intégré",
                assetDirectoryName = ASSET_MODEL_DIR
            )
        }

        return VoskModelAvailability(
            isAvailable = false,
            sourceLabel = "Aucun modèle Vosk FR installé"
        )
    }

    suspend fun importModelFromZip(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val stagingDir = File(context.cacheDir, "vosk_import_tmp").apply {
                deleteRecursively()
                mkdirs()
            }

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: error("Impossible d'ouvrir le fichier sélectionné.")

            inputStream.use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zis ->
                    val canonicalStaging = stagingDir.canonicalPath
                    val buffer = ByteArray(8192)
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(stagingDir, entry.name)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalStaging + File.separator)) {
                            throw SecurityException("Entrée ZIP invalide : ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                var count = zis.read(buffer)
                                while (count != -1) {
                                    fos.write(buffer, 0, count)
                                    count = zis.read(buffer)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val resolvedRoot = findModelRoot(stagingDir)
                ?: error("L'archive ne contient pas de modèle Vosk valide (conf/ ou am/ introuvable).")

            val targetDir = getLocalModelDir()
            targetDir.deleteRecursively()
            if (!resolvedRoot.renameTo(targetDir)) {
                resolvedRoot.copyRecursively(targetDir, overwrite = true)
            }
            stagingDir.deleteRecursively()

            if (!isValidVoskModelDir(targetDir)) {
                targetDir.deleteRecursively()
                error("Structure du modèle Vosk invalide après extraction.")
            }

            targetDir
        }
    }

    fun deleteImportedModel() {
        getLocalModelDir().deleteRecursively()
    }

    private fun findModelRoot(root: File): File? {
        if (isValidVoskModelDir(root)) return root
        val children = root.listFiles()?.filter { it.isDirectory } ?: return null
        for (child in children) {
            if (isValidVoskModelDir(child)) return child
            val nested = findModelRoot(child)
            if (nested != null) return nested
        }
        return null
    }

    fun isValidVoskModelDir(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        val confDir = File(dir, "conf")
        val amDir = File(dir, "am")
        return confDir.isDirectory && amDir.isDirectory
    }
}
