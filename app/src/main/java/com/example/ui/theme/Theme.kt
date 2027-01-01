package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val ShinaDarkColorScheme = darkColorScheme(
    primary = ShinaCyan,
    onPrimary = ObsidianBg,
    primaryContainer = ShinaCyanContainerDark,
    onPrimaryContainer = ShinaCyanOnContainerDark,
    secondary = ShinaViolet,
    onSecondary = ObsidianText,
    secondaryContainer = ShinaVioletContainerDark,
    onSecondaryContainer = ShinaVioletOnContainerDark,
    tertiary = ShinaAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = ShinaAmberContainerDark,
    onTertiaryContainer = ShinaAmberOnContainerDark,
    background = ObsidianBg,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline.copy(alpha = 0.55f),
    error = ShinaError,
    onError = ObsidianText,
    errorContainer = ShinaErrorContainerDark,
    onErrorContainer = ObsidianText
)

private val ShinaLightColorScheme = lightColorScheme(
    primary = ShinaTealLight,
    onPrimary = PearlSurface,
    primaryContainer = ShinaTealContainerLight,
    onPrimaryContainer = ShinaTealOnContainerLight,
    secondary = ShinaIndigoLight,
    onSecondary = PearlSurface,
    secondaryContainer = ShinaIndigoContainerLight,
    onSecondaryContainer = ShinaIndigoOnContainerLight,
    tertiary = ShinaAmberLight,
    onTertiary = PearlSurface,
    tertiaryContainer = ShinaAmberContainerLight,
    onTertiaryContainer = ShinaAmberOnContainerLight,
    background = PearlBg,
    onBackground = PearlText,
    surface = PearlSurface,
    onSurface = PearlText,
    surfaceVariant = PearlSurfaceHigh,
    onSurfaceVariant = PearlTextMuted,
    surfaceContainerLowest = PearlSurface,
    surfaceContainerLow = PearlSurface,
    surfaceContainer = PearlSurfaceHigh,
    surfaceContainerHigh = PearlSurfaceHighest,
    surfaceContainerHighest = PearlSurfaceHighest,
    outline = PearlOutline,
    outlineVariant = PearlOutline.copy(alpha = 0.6f),
    error = ShinaError,
    onError = PearlSurface
)

val ShinaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShinaAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ShinaDarkColorScheme else ShinaLightColorScheme
    // Enforce full Persian Right-to-Left layout direction across the entire app
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShinaTypography,
            shapes = ShinaShapes,
            content = content
        )
    }
}
