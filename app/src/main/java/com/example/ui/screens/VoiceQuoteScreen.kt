package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.nlu.DimensionField
import com.example.domain.nlu.FrenchFormatters
import com.example.ui.DevisFormState
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SuccessEmeraldContainer
import com.example.voice.SttEngineDiagnostics
import com.example.voice.SttUiState
import com.example.voice.TtsStatus
import java.util.Locale

@Composable
fun VoiceQuoteScreen(
    formState: DevisFormState,
    sttState: SttUiState,
    sttDiagnostics: SttEngineDiagnostics,
    ttsStatus: TtsStatus,
    onToggleMic: () -> Unit,
    onReplayResponse: () -> Unit,
    onNomChantierChange: (String) -> Unit,
    onNomPieceChange: (String) -> Unit,
    onDimensionChange: (DimensionField, String) -> Unit,
    onPrixChange: (String) -> Unit,
    onResetDimensions: () -> Unit,
    onSaveQuote: () -> Unit,
    onOpenEnginesTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            onToggleMic()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header & Offline Badges
                item {
                    OfflineStatusHeader(
                        sttLabel = sttDiagnostics.activeEngineLabel,
                        ttsLabel = if (ttsStatus.isUsingRhVoice) "TTS : RHVoice" else "TTS : ${ttsStatus.activeEngineLabel}",
                        onOpenEnginesTab = onOpenEnginesTab
                    )
                }

                // Architectural Blueprint Hero Summary Card
                item {
                    BlueprintSummaryCard(formState = formState)
                }

                // Microphone permission card when not granted yet
                if (!hasMicPermission) {
                    item {
                        MicPermissionCard(
                            onRequestPermission = {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        )
                    }
                }

                // Voice Transcript & Spoken Confirmation Banner
                if (formState.lastResponseMessage != null || sttState is SttUiState.Error || sttState is SttUiState.Listening) {
                    item {
                        VoiceFeedbackBanner(
                            formState = formState,
                            sttState = sttState,
                            onReplayResponse = onReplayResponse,
                            onOpenEnginesTab = onOpenEnginesTab
                        )
                    }
                }

                // Chantier / Piece / Prix au m² Identification
                item {
                    SiteMetadataRow(
                        nomChantier = formState.nomChantier,
                        nomPiece = formState.nomPiece,
                        prixAuM2Text = formState.prixAuM2Text,
                        chantierRecentlyUpdated = formState.chantierRecentlyUpdated,
                        prixRecentlyUpdated = formState.prixRecentlyUpdated,
                        onNomChantierChange = onNomChantierChange,
                        onNomPieceChange = onNomPieceChange,
                        onPrixChange = onPrixChange
                    )
                }

                // The 3 Core Measurement Fields: Hauteur, Largeur, Longueur
                item {
                    Text(
                        text = "Dimensions de la pièce",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                item {
                    DimensionInputCard(
                        field = DimensionField.HAUTEUR,
                        axisCode = "H",
                        icon = Icons.Rounded.Height,
                        valueText = formState.hauteurText,
                        parsedMeters = formState.hauteurMeters,
                        isRecentlyUpdated = DimensionField.HAUTEUR in formState.recentlyUpdatedFields,
                        testTag = "hauteur_input",
                        onValueChange = { onDimensionChange(DimensionField.HAUTEUR, it) }
                    )
                }

                item {
                    DimensionInputCard(
                        field = DimensionField.LARGEUR,
                        axisCode = "l",
                        icon = Icons.Rounded.SwapHoriz,
                        valueText = formState.largeurText,
                        parsedMeters = formState.largeurMeters,
                        isRecentlyUpdated = DimensionField.LARGEUR in formState.recentlyUpdatedFields,
                        testTag = "largeur_input",
                        onValueChange = { onDimensionChange(DimensionField.LARGEUR, it) }
                    )
                }

                item {
                    DimensionInputCard(
                        field = DimensionField.LONGUEUR,
                        axisCode = "L",
                        icon = Icons.Rounded.Straighten,
                        valueText = formState.longueurText,
                        parsedMeters = formState.longueurMeters,
                        isRecentlyUpdated = DimensionField.LONGUEUR in formState.recentlyUpdatedFields,
                        testTag = "longueur_input",
                        onValueChange = { onDimensionChange(DimensionField.LONGUEUR, it) }
                    )
                }

                // Hint card for voice commands
                item {
                    VoiceTipsStrip()
                }
            }

            // Bottom Tactile Voice Action Dock
            VoiceActionDock(
                sttState = sttState,
                hasAnyDimension = formState.hasAnyDimension,
                isSpeakingTts = ttsStatus.isSpeaking,
                onMicClick = {
                    if (hasMicPermission) {
                        onToggleMic()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onResetClick = onResetDimensions,
                onSaveClick = onSaveQuote
            )
        }
    }
}

@Composable
private fun OfflineStatusHeader(
    sttLabel: String,
    ttsLabel: String,
    onOpenEnginesTab: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Devis Vocal",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Relevé de chantier hors-ligne",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = SuccessEmeraldContainer,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AirplanemodeActive,
                        contentDescription = "Mode avion hors-ligne actif",
                        tint = SuccessEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Hors-ligne",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SuccessEmerald
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EngineChip(
                text = "STT : $sttLabel",
                onClick = onOpenEnginesTab,
                modifier = Modifier.weight(1f)
            )
            EngineChip(
                text = ttsLabel,
                onClick = onOpenEnginesTab,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EngineChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun BlueprintSummaryCard(formState: DevisFormState) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_chantier_blueprint_1795038321375),
                contentDescription = "Plan isométrique de la pièce",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF142E59).copy(alpha = 0.94f),
                                Color(0xFF1B3B6F).copy(alpha = 0.84f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formState.nomPiece.ifBlank { "Pièce" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formState.nomChantier.ifBlank { "Chantier" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    formState.montantEstimeEur?.let { totalEur ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "${FrenchFormatters.formatCurrencyForDisplay(totalEur)} HT",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricPill(
                        label = "Surface sol",
                        value = formState.surfaceSolM2?.let {
                            String.format(Locale.FRANCE, "%.2f m²", it)
                        } ?: "-- m²",
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Murs",
                        value = formState.surfaceMursM2?.let {
                            String.format(Locale.FRANCE, "%.2f m²", it)
                        } ?: "-- m²",
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Volume",
                        value = formState.volumeM3?.let {
                            String.format(Locale.FRANCE, "%.2f m³", it)
                        } ?: "-- m³",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MicPermissionCard(onRequestPermission: () -> Unit) {
    OutlinedCard(
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MicNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Microphone requis",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Autorisez le micro pour dicter vos dimensions en français hors-ligne.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onRequestPermission,
                modifier = Modifier.testTag("grant_mic_button")
            ) {
                Text("Autoriser")
            }
        }
    }
}

@Composable
private fun VoiceFeedbackBanner(
    formState: DevisFormState,
    sttState: SttUiState,
    onReplayResponse: () -> Unit,
    onOpenEnginesTab: () -> Unit
) {
    val isListening = sttState is SttUiState.Listening
    val isErrorStt = sttState is SttUiState.Error
    val understood = formState.lastUnderstood

    val containerColor = when {
        isListening -> MaterialTheme.colorScheme.primaryContainer
        isErrorStt -> ErrorCrimsonContainer
        understood == true -> SuccessEmeraldContainer
        understood == false -> ErrorCrimsonContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = when {
        isListening -> MaterialTheme.colorScheme.onPrimaryContainer
        isErrorStt -> ErrorCrimson
        understood == true -> SuccessEmerald
        understood == false -> ErrorCrimson
        else -> MaterialTheme.colorScheme.onSurface
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (sttState) {
                is SttUiState.Listening -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = contentColor
                        )
                        Text(
                            text = "Écoute en cours (${sttState.engineLabel})...",
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor
                        )
                    }
                    if (sttState.partialText.isNotBlank()) {
                        Text(
                            text = "« ${sttState.partialText} »",
                            style = MaterialTheme.typography.bodyLarge,
                            color = contentColor
                        )
                    } else {
                        Text(
                            text = "Dictez par exemple : « Hauteur 2,5 mètres, longueur 4 mètres »",
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }

                is SttUiState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = contentColor
                        )
                        Text(
                            text = sttState.messageFr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    TextButton(
                        onClick = onOpenEnginesTab,
                        colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
                    ) {
                        Text("Configurer Vosk / Moteurs", fontWeight = FontWeight.Bold)
                    }
                }

                SttUiState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (understood == true) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = contentColor
                            )
                            Text(
                                text = formState.lastResponseMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor
                            )
                        }
                        IconButton(
                            onClick = onReplayResponse,
                            modifier = Modifier.testTag("replay_tts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Réécouter la confirmation vocale",
                                tint = contentColor
                            )
                        }
                    }

                    formState.lastTranscript?.let { heard ->
                        Text(
                            text = "Entendu : « $heard »",
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteMetadataRow(
    nomChantier: String,
    nomPiece: String,
    prixAuM2Text: String,
    chantierRecentlyUpdated: Boolean,
    prixRecentlyUpdated: Boolean,
    onNomChantierChange: (String) -> Unit,
    onNomPieceChange: (String) -> Unit,
    onPrixChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = nomChantier,
            onValueChange = onNomChantierChange,
            label = { Text("Nom du chantier") },
            placeholder = { Text("Ex : Villa Martin 12B") },
            supportingText = { Text("Texte alphanumérique (modifiable au clavier ou à la voix)") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Business,
                    contentDescription = null,
                    tint = if (chantierRecentlyUpdated) SuccessEmerald else MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (nomChantier.isNotEmpty()) {
                    IconButton(onClick = { onNomChantierChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Effacer le nom du chantier"
                        )
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chantier_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = nomPiece,
                onValueChange = onNomPieceChange,
                label = { Text("Pièce") },
                placeholder = { Text("Ex : Salon") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("piece_input")
            )
            OutlinedTextField(
                value = prixAuM2Text,
                onValueChange = onPrixChange,
                label = { Text("Prix (€ / m²)") },
                placeholder = { Text("45,00") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Euro,
                        contentDescription = null,
                        tint = if (prixRecentlyUpdated) SuccessEmerald else MaterialTheme.colorScheme.secondary
                    )
                },
                suffix = { Text("€/m²") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("prix_m2_input")
            )
        }
    }
}

@Composable
private fun DimensionInputCard(
    field: DimensionField,
    axisCode: String,
    icon: ImageVector,
    valueText: String,
    parsedMeters: Double?,
    isRecentlyUpdated: Boolean,
    testTag: String,
    onValueChange: (String) -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (isRecentlyUpdated) SuccessEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        animationSpec = tween(300),
        label = "dimension_border"
    )
    val cardContainer by animateColorAsState(
        targetValue = if (isRecentlyUpdated) {
            SuccessEmeraldContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(300),
        label = "dimension_bg"
    )

    OutlinedCard(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (isRecentlyUpdated) 2.dp else 1.dp, borderColor),
        colors = CardDefaults.outlinedCardColors(containerColor = cardContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isRecentlyUpdated) SuccessEmerald else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = field.labelFr,
                        tint = if (isRecentlyUpdated) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = field.labelFr,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = axisCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = parsedMeters?.let {
                        val unitWord = if (it < 2.0) "mètre" else "mètres"
                        "${FrenchFormatters.formatMetersForDisplay(it)} $unitWord (${FrenchFormatters.formatCentimetersForDisplay(it)} cm)"
                    } ?: "Non renseigné",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isRecentlyUpdated) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = onValueChange,
                singleLine = true,
                placeholder = { Text("0,00") },
                suffix = { Text("m") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily
                ),
                modifier = Modifier
                    .width(126.dp)
                    .testTag(testTag)
            )
        }
    }
}

@Composable
private fun VoiceTipsStrip() {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.RecordVoiceOver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Exemples : « Chantier Villa Martin 12B, prix 48,50 euros par mètre carré » • « Hauteur 2,5 m, longueur 4 m » • « Largeur 312 centimètres »",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VoiceActionDock(
    sttState: SttUiState,
    hasAnyDimension: Boolean,
    isSpeakingTts: Boolean,
    onMicClick: () -> Unit,
    onResetClick: () -> Unit,
    onSaveClick: () -> Unit
) {
    val isListening = sttState is SttUiState.Listening
    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.03f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_scale"
    )

    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetClick,
                    enabled = hasAnyDimension && !isListening,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reset_dimensions_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Effacer les dimensions"
                    )
                }

                Button(
                    onClick = onMicClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) ErrorCrimson else MaterialTheme.colorScheme.secondary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .scale(pulseScale)
                        .testTag("mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Arrêter la dictée" else "Dicter les dimensions",
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isListening -> "Arrêter l'écoute"
                            isSpeakingTts -> "Réponse vocale..."
                            else -> "Dicter (FR)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalButton(
                    onClick = onSaveClick,
                    enabled = hasAnyDimension && !isListening,
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("save_quote_button"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = "Enregistrer le devis"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sauver")
                }
            }

            AnimatedVisibility(visible = sttState is SttUiState.Listening) {
                val listeningState = sttState as? SttUiState.Listening
                val fraction = listeningState?.remainingFraction ?: 1f
                val seconds = listeningState?.remainingSeconds ?: 4.0f
                val percent = (fraction * 100).toInt()
                val barColor = if (fraction > 0.35f) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    ErrorCrimson
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("silence_countdown_container"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("silence_countdown_bar")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Temps restant pour parler (se réinitialise à chaque mot)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(Locale.FRANCE, "%.1f s (%d %%)", seconds, percent),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                    }
                }
            }
        }
    }
}
