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

private fun AppColors.toMaterialColorScheme(): androidx.compose.material3.ColorScheme {
    return if (isDark) {
        DarkColorScheme.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primarySoft,
            onPrimaryContainer = onPrimarySoft,
            secondary = secondary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceSubtle,
            onSurfaceVariant = textMuted,
            outline = borderStrong,
            outlineVariant = border,
            surfaceContainerLowest = background,
            surfaceContainerLow = sidebar,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceSubtle,
            surfaceContainerHighest = surfaceHover
        )
    } else {
        LightColorScheme.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primarySoft,
            onPrimaryContainer = onPrimarySoft,
            secondary = secondary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceSubtle,
            onSurfaceVariant = textMuted,
            outline = borderStrong,
            outlineVariant = border,
            surfaceContainerLowest = surface,
            surfaceContainerLow = background,
            surfaceContainer = sidebar,
            surfaceContainerHigh = surfaceSubtle,
            surfaceContainerHighest = surfaceHover
        )
    }
}

@Composable
fun OpenEDTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    highContrast: Boolean = false,
    reducedMotion: Boolean = false,
    density: AppDensity = AppDensity.COMPACT,
    themeVariant: AppThemeVariant = AppThemeVariant.DEFAULT,
    themePreset: AppThemePreset? = null,
    borderlessOverride: Boolean = false,
    content: @Composable () -> Unit
) {
    val effectiveDark = when {
        themePreset?.isDarkOverride != null -> themePreset.isDarkOverride
        else -> darkTheme
    }

    val baseAppColors = when {
        highContrast && effectiveDark -> HighContrastDarkAppColors
        highContrast && !effectiveDark -> HighContrastLightAppColors
        themePreset == AppThemePreset.ZEN_DARK -> ZenDarkAppColors
        themePreset == AppThemePreset.NORDIC_DARK -> NordicDarkAppColors
        themePreset == AppThemePreset.LINEN_LIGHT -> LinenLightAppColors
        themePreset == AppThemePreset.SEPIA_LIGHT -> SepiaLightAppColors
        themePreset == AppThemePreset.CLASSIC -> ClassicDarkAppColors
        themePreset == AppThemePreset.DARK -> DarkAppColors
        themePreset == AppThemePreset.LIGHT -> LightAppColors
        effectiveDark && themeVariant == AppThemeVariant.DESKTOP_CLASSIC -> ClassicDarkAppColors
        effectiveDark -> DarkAppColors
        else -> LightAppColors
    }

    val appColors = if (borderlessOverride && !highContrast && !baseAppColors.isBorderless) {
        baseAppColors.copy(isBorderless = true)
    } else {
        baseAppColors
    }

    val dynamicScheme = if (dynamicColor && !highContrast && (themePreset == null || themePreset == AppThemePreset.SYSTEM)) {
        platformDynamicColorScheme(effectiveDark)
    } else null

    val colorScheme = when {
        highContrast && effectiveDark -> HighContrastDarkColorScheme
        highContrast && !effectiveDark -> HighContrastLightColorScheme
        dynamicScheme != null -> dynamicScheme
        else -> appColors.toMaterialColorScheme()
    }

    val spacing = when (density) {
        AppDensity.COMPACT -> CompactAppSpacing
        AppDensity.COMFORTABLE -> ComfortableAppSpacing
    }
    val sizes = when (density) {
        AppDensity.COMPACT -> CompactAppSizes
        AppDensity.COMFORTABLE -> ComfortableAppSizes
    }

    PlatformThemeSideEffect(colorScheme = colorScheme, darkTheme = effectiveDark)
    val openEdTypography = rememberOpenEDTypography()
    val openEdMonoFamily = rememberOpenEDMonoFontFamily()

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalAppDensity provides density,
        LocalAppSpacing provides spacing,
        LocalAppSizes provides sizes,
        LocalAppColors provides appColors,
        LocalOpenEDMonoFontFamily provides openEdMonoFamily
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = openEdTypography,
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
    themePreset: AppThemePreset? = null,
    borderlessOverride: Boolean = false,
    content: @Composable () -> Unit
) {
    OpenEDTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        highContrast = highContrast,
        reducedMotion = reducedMotion,
        density = density,
        themeVariant = themeVariant,
        themePreset = themePreset,
        borderlessOverride = borderlessOverride,
        content = content
    )
}
