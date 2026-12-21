package org.opened.desktop.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.opened.app.ui.theme.AppColors
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.AppThemePreset
import org.opened.app.ui.theme.AppThemeVariant
import org.opened.app.ui.theme.DarkAppColors
import org.opened.app.ui.theme.LocalAppColors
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
        val baseColors = AppTheme.colors
        val colors = applyDesktopSurfaceStepping(themeMode, baseColors)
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
        CompositionLocalProvider(
            LocalAppColors provides colors,
            LocalDesktopTokens provides tokens
        ) {
            content()
        }
    }
}

/**
 * Ensures deliberate luminance stepping on Desktop:
 * canvas -> sidebar -> card surface -> elevated control/popover, paired with subtle hairline borders.
 */
private fun applyDesktopSurfaceStepping(mode: DesktopThemeMode, base: AppColors): AppColors {
    return when (mode) {
        DesktopThemeMode.MODERN_DARK -> base.copy(
            background = Color(0xFF0A0D14),
            sidebar = Color(0xFF101521),
            header = Color(0xFF0E131D),
            surface = Color(0xFF161C29),
            surfaceSubtle = Color(0xFF20293B),
            surfaceHover = Color(0xFF293449),
            border = Color(0xFF33415C).copy(alpha = 0.42f),
            borderStrong = Color(0xFF475569).copy(alpha = 0.65f)
        )
        DesktopThemeMode.MODERN_WHITE -> base.copy(
            background = Color(0xFFF1F5F9),
            sidebar = Color(0xFFE9EEF5),
            header = Color(0xFFF8FAFC),
            surface = Color(0xFFFFFFFF),
            surfaceSubtle = Color(0xFFE8EDF4),
            surfaceHover = Color(0xFFDCE3EE),
            border = Color(0xFFCBD5E1).copy(alpha = 0.7f),
            borderStrong = Color(0xFF94A3B8).copy(alpha = 0.75f)
        )
        DesktopThemeMode.ZEN_DARK -> base.copy(
            background = Color(0xFF0B0E14),
            sidebar = Color(0xFF121722),
            header = Color(0xFF0F131C),
            surface = Color(0xFF1A202E),
            surfaceSubtle = Color(0xFF232B3D),
            surfaceHover = Color(0xFF2D374E),
            border = Color(0xFF3B4763).copy(alpha = 0.35f),
            borderStrong = Color(0xFF4E5D7E).copy(alpha = 0.55f)
        )
        DesktopThemeMode.LINEN_LIGHT -> base.copy(
            background = Color(0xFFEEECE5),
            sidebar = Color(0xFFE4E1D8),
            header = Color(0xFFF4F2EC),
            surface = Color(0xFFFCFBF8),
            surfaceSubtle = Color(0xFFE7E4DC),
            surfaceHover = Color(0xFFDBD7CD),
            border = Color(0xFFC9C4B8).copy(alpha = 0.55f),
            borderStrong = Color(0xFFAAA496).copy(alpha = 0.7f)
        )
        else -> base
    }
}
