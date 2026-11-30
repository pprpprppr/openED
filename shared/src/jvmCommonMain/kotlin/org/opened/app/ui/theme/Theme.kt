package org.opened.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.opened.app.ui.platform.PlatformThemeSideEffect
import org.opened.app.ui.platform.platformDynamicColorScheme

val LocalReducedMotion = staticCompositionLocalOf { false }

private val DarkColorScheme = darkColorScheme(
    primary = DarkAppColors.primary,
    onPrimary = DarkAppColors.onPrimary,
    primaryContainer = OpenEDPrimaryContainer,
    onPrimaryContainer = OpenEDOnPrimaryContainer,
    secondary = DarkAppColors.secondary,
    onSecondary = Color(0xFF001F25),
    secondaryContainer = OpenEDSecondaryContainer,
    onSecondaryContainer = OpenEDOnSecondaryContainer,
    tertiary = OpenEDTertiaryDark,
    onTertiary = Color(0xFF1E103D),
    tertiaryContainer = OpenEDTertiaryContainer,
    onTertiaryContainer = OpenEDOnTertiaryContainer,
    background = DarkAppColors.background,
    onBackground = DarkAppColors.textPrimary,
    surface = DarkAppColors.surface,
    onSurface = DarkAppColors.textPrimary,
    surfaceVariant = DarkAppColors.surfaceSubtle,
    onSurfaceVariant = DarkAppColors.textMuted,
    outline = DarkAppColors.borderStrong,
    outlineVariant = DarkAppColors.border,
    error = DarkAppColors.danger,
    onError = Color(0xFF1F0909),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    surfaceContainerLowest = Color(0xFF080B11),
    surfaceContainerLow = DarkAppColors.sidebar,
    surfaceContainer = DarkAppColors.surface,
    surfaceContainerHigh = DarkAppColors.surfaceSubtle,
    surfaceContainerHighest = OpenEDDarkSurfaceHighlight
)

private val LightColorScheme = lightColorScheme(
    primary = LightAppColors.primary,
    onPrimary = LightAppColors.onPrimary,
    primaryContainer = OpenEDLightPrimaryContainer,
    onPrimaryContainer = OpenEDLightOnPrimaryContainer,
    secondary = LightAppColors.secondary,
    onSecondary = OpenEDOnSecondary,
    secondaryContainer = OpenEDLightSecondaryContainer,
    onSecondaryContainer = OpenEDLightOnSecondaryContainer,
    tertiary = OpenEDTertiary,
    onTertiary = OpenEDOnTertiary,
    tertiaryContainer = OpenEDLightTertiaryContainer,
    onTertiaryContainer = OpenEDLightOnTertiaryContainer,
    background = LightAppColors.background,
    onBackground = LightAppColors.textPrimary,
    surface = LightAppColors.surface,
    onSurface = LightAppColors.textPrimary,
    surfaceVariant = LightAppColors.surfaceSubtle,
    onSurfaceVariant = LightAppColors.textMuted,
    outline = LightAppColors.borderStrong,
    outlineVariant = LightAppColors.border,
    error = LightAppColors.danger,
    onError = Color.White,
    errorContainer = LightAppColors.dangerSoft,
    onErrorContainer = Color(0xFF7F1D1D),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1)
)

private val ClassicDarkColorScheme = DarkColorScheme.copy(
    background = ClassicDarkAppColors.background,
    onBackground = ClassicDarkAppColors.textPrimary,
    surface = ClassicDarkAppColors.surface,
    onSurface = ClassicDarkAppColors.textPrimary,
    surfaceVariant = ClassicDarkAppColors.surfaceSubtle,
    onSurfaceVariant = ClassicDarkAppColors.textMuted,
    outline = ClassicDarkAppColors.borderStrong,
    outlineVariant = ClassicDarkAppColors.border
)

private val HighContrastDarkColorScheme = darkColorScheme(
    primary = HighContrastDarkAppColors.primary,
    onPrimary = HighContrastDarkAppColors.onPrimary,
    primaryContainer = HighContrastDarkAppColors.primarySoft,
    onPrimaryContainer = HighContrastDarkAppColors.onPrimarySoft,
    secondary = HighContrastDarkAppColors.secondary,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF0E7490),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF5B21B6),
    onTertiaryContainer = Color.White,
    background = HighContrastDarkAppColors.background,
    onBackground = HighContrastDarkAppColors.textPrimary,
    surface = HighContrastDarkAppColors.surface,
    onSurface = HighContrastDarkAppColors.textPrimary,
    surfaceVariant = HighContrastDarkAppColors.surfaceSubtle,
    onSurfaceVariant = HighContrastDarkAppColors.textMuted,
    outline = HighContrastDarkAppColors.borderStrong,
    outlineVariant = HighContrastDarkAppColors.border
)

private val HighContrastLightColorScheme = lightColorScheme(
    primary = HighContrastLightAppColors.primary,
    onPrimary = HighContrastLightAppColors.onPrimary,
    primaryContainer = HighContrastLightAppColors.primarySoft,
    onPrimaryContainer = HighContrastLightAppColors.onPrimarySoft,
    secondary = HighContrastLightAppColors.secondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF4C1D95),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color.Black,
    background = HighContrastLightAppColors.background,
    onBackground = HighContrastLightAppColors.textPrimary,
    surface = HighContrastLightAppColors.surface,
    onSurface = HighContrastLightAppColors.textPrimary,
    surfaceVariant = HighContrastLightAppColors.surfaceSubtle,
    onSurfaceVariant = HighContrastLightAppColors.textMuted,
    outline = HighContrastLightAppColors.borderStrong,
    outlineVariant = HighContrastLightAppColors.border
)

@Composable
fun OpenEDTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    highContrast: Boolean = false,
    reducedMotion: Boolean = false,
    density: AppDensity = AppDensity.COMPACT,
    themeVariant: AppThemeVariant = AppThemeVariant.DEFAULT,
    content: @Composable () -> Unit
) {
    val dynamicScheme = if (dynamicColor) platformDynamicColorScheme(darkTheme) else null
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkColorScheme
        highContrast && !darkTheme -> HighContrastLightColorScheme
        dynamicScheme != null -> dynamicScheme
        darkTheme && themeVariant == AppThemeVariant.DESKTOP_CLASSIC -> ClassicDarkColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val appColors = when {
        highContrast && darkTheme -> HighContrastDarkAppColors
        highContrast && !darkTheme -> HighContrastLightAppColors
        darkTheme && themeVariant == AppThemeVariant.DESKTOP_CLASSIC -> ClassicDarkAppColors
        darkTheme -> DarkAppColors
        else -> LightAppColors
    }

    val spacing = when (density) {
        AppDensity.COMPACT -> CompactAppSpacing
        AppDensity.COMFORTABLE -> ComfortableAppSpacing
    }
    val sizes = when (density) {
        AppDensity.COMPACT -> CompactAppSizes
        AppDensity.COMFORTABLE -> ComfortableAppSizes
    }

    PlatformThemeSideEffect(colorScheme = colorScheme, darkTheme = darkTheme)

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalAppDensity provides density,
        LocalAppSpacing provides spacing,
        LocalAppSizes provides sizes,
        LocalAppColors provides appColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = OpenEDShapes,
            content = content
        )
    }
}

@Composable
fun OpenEdTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    highContrast: Boolean = false,
    reducedMotion: Boolean = false,
    density: AppDensity = AppDensity.COMPACT,
    themeVariant: AppThemeVariant = AppThemeVariant.DEFAULT,
    content: @Composable () -> Unit
) {
    OpenEDTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        highContrast = highContrast,
        reducedMotion = reducedMotion,
        density = density,
        themeVariant = themeVariant,
        content = content
    )
}
