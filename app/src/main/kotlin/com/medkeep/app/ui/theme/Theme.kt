package com.medkeep.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class MedKeepDimens(
    val screenPadH: Dp = 16.dp,
    val screenPadV: Dp = 14.dp,
    val sectionGap: Dp = 18.dp,
    val itemGap: Dp = 12.dp,
    val cardPadH: Dp = 16.dp,
    val cardPadV: Dp = 14.dp,
    val cardRadius: Dp = 18.dp,
    val iconBox: Dp = 38.dp,
    val iconSize: Dp = 19.dp,
    val rowGap: Dp = 14.dp,
    val buttonHeight: Dp = 48.dp,
    val dividerStart: Dp = 68.dp
)

val StandardDimens = MedKeepDimens()
val CompactDimens = MedKeepDimens(
    screenPadH = 10.dp,
    screenPadV = 8.dp,
    sectionGap = 9.dp,
    itemGap = 6.dp,
    cardPadH = 11.dp,
    cardPadV = 8.dp,
    cardRadius = 12.dp,
    iconBox = 28.dp,
    iconSize = 15.dp,
    rowGap = 10.dp,
    buttonHeight = 40.dp,
    dividerStart = 49.dp
)

val LocalCompactMode = compositionLocalOf { false }
val LocalDimens = compositionLocalOf { StandardDimens }

const val COMPACT_DENSITY_SCALE = 0.94f
const val COMPACT_FONT_SCALE = 1.0f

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
fun MedKeepTheme(
    compact: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val effectiveDensity = remember(baseDensity, compact) {
        if (compact) {
            Density(
                density = baseDensity.density * COMPACT_DENSITY_SCALE,
                fontScale = baseDensity.fontScale * COMPACT_FONT_SCALE
            )
        } else {
            baseDensity
        }
    }
    CompositionLocalProvider(
        LocalCompactMode provides compact,
        LocalDimens provides if (compact) CompactDimens else StandardDimens,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = MedKeepLightColors,
            typography = Typography,
            content = content
        )
    }
}
