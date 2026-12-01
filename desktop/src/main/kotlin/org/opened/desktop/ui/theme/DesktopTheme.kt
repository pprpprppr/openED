package org.opened.desktop.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.AppThemePreset
import org.opened.app.ui.theme.AppThemeVariant
import org.opened.app.ui.theme.DarkAppColors
import org.opened.app.ui.theme.OpenEDTheme
import org.opened.desktop.DesktopThemeMode

@Immutable
data class DesktopTokens(
    val mode: DesktopThemeMode,
    val isDark: Boolean,
    val isBorderless: Boolean,
    val canvas: Color,
    val sidebar: Color,
    val header: Color,
    val card: Color,
    val cardSubtle: Color,
    val border: Color,
    val borderStrong: Color,
    val accent: Color,
    val accentSoft: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val LocalDesktopTokens = staticCompositionLocalOf {
    DesktopTokens(
        mode = DesktopThemeMode.MODERN_DARK,
        isDark = DarkAppColors.isDark,
        isBorderless = DarkAppColors.isBorderless,
        canvas = DarkAppColors.background,
        sidebar = DarkAppColors.sidebar,
        header = DarkAppColors.header,
        card = DarkAppColors.surface,
        cardSubtle = DarkAppColors.surfaceSubtle,
        border = DarkAppColors.border,
        borderStrong = DarkAppColors.borderStrong,
        accent = DarkAppColors.primary,
        accentSoft = DarkAppColors.primarySoft,
        secondaryAccent = DarkAppColors.secondary,
        textPrimary = DarkAppColors.textPrimary,
        textMuted = DarkAppColors.textMuted,
        success = DarkAppColors.success,
        warning = DarkAppColors.warning,
        danger = DarkAppColors.danger
    )
}

fun DesktopThemeMode.toAppThemePreset(): AppThemePreset = when (this) {
    DesktopThemeMode.MODERN_DARK -> AppThemePreset.DARK
    DesktopThemeMode.MODERN_WHITE -> AppThemePreset.LIGHT
    DesktopThemeMode.ZEN_DARK -> AppThemePreset.ZEN_DARK
    DesktopThemeMode.NORDIC_DARK -> AppThemePreset.NORDIC_DARK
    DesktopThemeMode.LINEN_LIGHT -> AppThemePreset.LINEN_LIGHT
    DesktopThemeMode.SEPIA_LIGHT -> AppThemePreset.SEPIA_LIGHT
    DesktopThemeMode.EXISTING -> AppThemePreset.CLASSIC
}

@Composable
fun DesktopOpenEDTheme(
    themeMode: DesktopThemeMode,
    highContrast: Boolean = false,
    reducedMotion: Boolean = false,
    density: AppDensity = AppDensity.COMPACT,
    borderlessOverride: Boolean = false,
    content: @Composable () -> Unit
) {
    val variant = if (themeMode == DesktopThemeMode.EXISTING) {
        AppThemeVariant.DESKTOP_CLASSIC
    } else {
        AppThemeVariant.DEFAULT
    }

    OpenEDTheme(
        darkTheme = themeMode.isDark,
        dynamicColor = false,
        highContrast = highContrast,
        reducedMotion = reducedMotion,
        density = density,
        themeVariant = variant,
        themePreset = themeMode.toAppThemePreset(),
        borderlessOverride = borderlessOverride
    ) {
        val colors = AppTheme.colors
        val tokens = DesktopTokens(
            mode = themeMode,
            isDark = colors.isDark,
            isBorderless = colors.isBorderless,
            canvas = colors.background,
            sidebar = colors.sidebar,
            header = colors.header,
            card = colors.surface,
            cardSubtle = colors.surfaceSubtle,
            border = colors.border,
            borderStrong = colors.borderStrong,
            accent = colors.primary,
            accentSoft = colors.primarySoft,
            secondaryAccent = colors.secondary,
            textPrimary = colors.textPrimary,
            textMuted = colors.textMuted,
            success = colors.success,
            warning = colors.warning,
            danger = colors.danger
        )
        CompositionLocalProvider(LocalDesktopTokens provides tokens) {
            content()
        }
    }
}
