package com.medkeep.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MedKeepLightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = TealOnContainer,
    secondary = TealDark,
    onSecondary = Color.White,
    secondaryContainer = TealSoft,
    onSecondaryContainer = TealDark,
    tertiary = TealBright,
    error = RedAlert,
    onError = Color.White,
    errorContainer = RedBg,
    onErrorContainer = RedAlert,
    background = SurfaceCanvas,
    onBackground = SlateInk,
    surface = SurfaceCard,
    onSurface = SlateInk,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateMuted,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle
)

@Composable
fun MedKeepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MedKeepLightColors,
        typography = Typography,
        content = content
    )
}
