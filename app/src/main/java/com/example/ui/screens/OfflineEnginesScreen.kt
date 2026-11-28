package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineSettings
import com.example.data.local.PreferredSttMode
import com.example.ui.DevisFormState
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SuccessEmeraldContainer
import com.example.voice.SttEngineDiagnostics
import com.example.voice.TtsStatus

@Composable
fun OfflineEnginesScreen(
    formState: DevisFormState,
    settings: OfflineSettings,
    sttDiagnostics: SttEngineDiagnostics,
    ttsStatus: TtsStatus,
    onSelectSttMode: (PreferredSttMode) -> Unit,
    onImportVoskZip: (android.net.Uri) -> Unit,
    onDeleteVoskModel: () -> Unit,
    onSelectTtsEngine: (String?) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onSpeakSample: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportVoskZip(uri)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Moteurs Vocaux Hors-Ligne",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Configuration Vosk (STT), RHVoice (TTS) et compréhension française locale sans internet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // STT Section — Vosk + Android Offline
            item {
                OutlinedCard(shape = MaterialTheme.shapes.large) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Reconnaissance vocale (STT FR)",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        Surface(
                            color = if (sttDiagnostics.voskModelLoaded) SuccessEmeraldContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (sttDiagnostics.voskModelLoaded) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = SuccessEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "${sttDiagnostics.voskSourceLabel} • Moteur actif : ${sttDiagnostics.activeEngineLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (sttDiagnostics.voskModelLoaded) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        PreferredSttMode.entries.forEach { mode ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.preferredSttMode == mode,
                                    onClick = { onSelectSttMode(mode) },
                                    modifier = Modifier.testTag("stt_mode_${mode.name}")
                                )
                                Text(
                                    text = mode.labelFr,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        Text(
                            text = "1. Téléchargez « vosk-model-small-fr-0.22.zip » (~41 Mo) dans le navigateur du simulateur, puis importez le fichier ZIP ci-dessous. Une fois importé, le mode avion fonctionne à 100 %.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip")
                                )
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_vosk_link_button")
                        ) {
                            Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Télécharger vosk-model-small-fr-0.22.zip")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    zipPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                enabled = !formState.modelImportInProgress,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_vosk_button")
                            ) {
                                if (formState.modelImportInProgress) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(imageVector = Icons.Rounded.FolderZip, contentDescription = null)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Importer Vosk FR (.zip)")
                            }

                            if (sttDiagnostics.voskModelInstalled) {
                                OutlinedButton(
                                    onClick = onDeleteVoskModel,
                                    modifier = Modifier.testTag("delete_vosk_button")
                                ) {
                                    Icon(imageVector = Icons.Rounded.DeleteOutline, contentDescription = "Supprimer le modèle Vosk")
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent("com.android.settings.TTS_SETTINGS")
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                    }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("android_speech_settings_button")
                        ) {
                            Icon(imageVector = Icons.Rounded.Settings, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Paramètres vocaux Android (packs FR)")
                        }

                        formState.modelImportFeedback?.let { feedback ->
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // TTS Section — RHVoice + Android Offline TTS
            item {
                OutlinedCard(shape = MaterialTheme.shapes.large) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Synthèse vocale (RHVoice / TTS)",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        Surface(
                            color = if (ttsStatus.isUsingRhVoice) SuccessEmeraldContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = if (ttsStatus.isUsingRhVoice) BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.4f)) else null
                        ) {
                            Text(
                                text = ttsStatus.statusMessageFr,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ttsStatus.isUsingRhVoice) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Réponse vocale automatique",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Switch(
                                checked = settings.autoSpeakConfirmation,
                                onCheckedChange = onToggleAutoSpeak,
                                modifier = Modifier.testTag("auto_speak_switch")
                            )
                        }

                        if (ttsStatus.availableEngines.isNotEmpty()) {
                            Text(
                                text = "Moteurs TTS détectés sur l'appareil :",
                                style = MaterialTheme.typography.labelLarge
                            )
                            ttsStatus.availableEngines.forEach { engine ->
                                val selected = ttsStatus.activeEnginePackage == engine.packageName
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { onSelectTtsEngine(engine.packageName) }
                                    )
                                    Column {
                                        Text(
                                            text = if (engine.isRhVoice) "${engine.label} (RHVoice recommandé)" else engine.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (engine.isRhVoice) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            text = engine.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                onSpeakSample("Bonjour. La synthèse vocale française hors-ligne est prête pour la saisie de devis.")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_tts_button")
                        ) {
                            Icon(imageVector = Icons.Rounded.VolumeUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Tester la voix française")
                        }

                        if (!ttsStatus.isRhVoiceInstalled) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(com.example.voice.RhVoiceTtsHelper.createRhVoiceDownloadIntent())
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("install_rhvoice_button")
                            ) {
                                Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Installer RHVoice (F-Droid)")
                            }
                        }
                    }
                }
            }

            // French Voice Acceptance Examples Card
            item {
                OutlinedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Phrases vocales reconnues hors-ligne",
                            style = MaterialTheme.typography.titleLarge
                        )
                        val examples = listOf(
                            "« La pièce a une hauteur de 2,5 mètres »" to "Hauteur -> 2,5 m",
                            "« Hauteur de 2,5 mètres, longueur 4 mètres »" to "Hauteur -> 2,5 m et Longueur -> 4 m",
                            "« Largeur 312 centimètres »" to "Largeur -> 3,12 m (conversion auto)",
                            "« Deux mètres cinquante de hauteur »" to "Hauteur -> 2,5 m (nombres parlés)"
                        )
                        examples.forEach { (phrase, result) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = phrase,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = result,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onSpeakSample(phrase.removeSurrounding("« ", " »"))
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VolumeUp,
                                        contentDescription = "Écouter l'exemple"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
