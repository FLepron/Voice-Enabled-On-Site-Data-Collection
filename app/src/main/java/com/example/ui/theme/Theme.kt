package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = BlueprintCyanDark,
    onPrimary = OnBlueprintCyanDark,
    primaryContainer = BlueprintCobaltContainerDark,
    onPrimaryContainer = OnBlueprintCobaltContainerDark,
    secondary = ConstructionAmberDark,
    onSecondary = OnConstructionAmberDark,
    secondaryContainer = ConstructionAmberContainerDark,
    onSecondaryContainer = OnConstructionAmberContainerDark,
    tertiary = SlateTealDark,
    onTertiary = OnSlateTealDark,
    tertiaryContainer = SlateTealContainerDark,
    onTertiaryContainer = OnSlateTealContainerDark,
    background = CarbonPaper,
    onBackground = InkLight,
    surface = CarbonSurface,
    onSurface = InkLight,
    surfaceVariant = CarbonSurfaceVariant,
    onSurfaceVariant = InkLightMuted,
    outline = OutlineCarbon
)

private val LightColorScheme = lightColorScheme(
    primary = BlueprintCobalt,
    onPrimary = OnBlueprintCobalt,
    primaryContainer = BlueprintCobaltContainer,
    onPrimaryContainer = OnBlueprintCobaltContainer,
    secondary = ConstructionAmber,
    onSecondary = OnConstructionAmber,
    secondaryContainer = ConstructionAmberContainer,
    onSecondaryContainer = OnConstructionAmberContainer,
    tertiary = SlateTeal,
    onTertiary = OnSlateTeal,
    tertiaryContainer = SlateTealContainer,
    onTertiaryContainer = OnSlateTealContainer,
    background = DraftingPaper,
    onBackground = InkDark,
    surface = DraftingSurface,
    onSurface = InkDark,
    surfaceVariant = DraftingSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = OutlineWarm
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DevisVocalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
