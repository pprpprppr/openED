package org.opened.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * User-selectable layout density. Defaults to [COMPACT] for faster scanning and higher
 * information density while preserving a minimum 48dp touch target on all interactive elements.
 */
enum class AppDensity(val id: String, val label: String) {
    COMPACT("compact", "Compact"),
    COMFORTABLE("comfortable", "Comfortable");

    companion object {
        fun fromId(id: String?): AppDensity =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: COMPACT
    }
}

enum class AppThemeVariant {
    DEFAULT,
    DESKTOP_CLASSIC
}

enum class AppThemePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val isDarkOverride: Boolean?,
    val isBorderlessDefault: Boolean
) {
    SYSTEM("system", "System", "Follow device appearance", null, false),
    DARK("dark", "Midnight Dark", "Crisp indigo dark with subtle hairlines", true, false),
    LIGHT("white", "Daylight Paper", "Clean pure white daylight theme", false, false),
    ZEN_DARK("zen_dark", "Zen Ink", "2026 borderless dark tonal workspace", true, true),
    NORDIC_DARK("nordic_dark", "Nordic Mist", "2026 borderless charcoal & mint-teal", true, true),
    LINEN_LIGHT("linen_light", "Soft Linen", "2026 borderless warm editorial daylight", false, true),
    SEPIA_LIGHT("sepia_light", "Warm Sepia", "2026 borderless eye-care ivory paper", false, true),
    CLASSIC("existing", "Classic Studio", "Original openED cyan dark theme", true, false);

    companion object {
        fun fromId(id: String?): AppThemePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

enum class ReaderWidthPreset(
    val id: String,
    val label: String,
    val maxWidthDp: Dp?
) {
    FOCUSED("focused", "Narrow (760dp)", 760.dp),
    BALANCED("balanced", "Balanced (1000dp)", 1000.dp),
    WIDE("wide", "Wide (1240dp)", 1240.dp),
    FULL("full", "Full Width", null);

    companion object {
        fun fromId(id: String?): ReaderWidthPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

enum class ExamWidthPreset(
    val id: String,
    val label: String,
    val maxWidthDp: Dp?
) {
    FOCUSED("focused", "Focused (820dp)", 820.dp),
    BALANCED("balanced", "Wide (1120dp)", 1120.dp),
    FULL("full", "Full Width", null);

    companion object {
        fun fromId(id: String?): ExamWidthPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

@Immutable
data class AppSpacing(
    val xxs: Dp,
    val xs: Dp,
    val sm: Dp,
    val md: Dp,
    val lg: Dp,
    val xl: Dp,
    val cardPadding: Dp,
    val sectionGap: Dp,
    val screenHorizontal: Dp,
    val minTouchTarget: Dp = 48.dp
)

val CompactAppSpacing = AppSpacing(
    xxs = 2.dp,
    xs = 4.dp,
    sm = 8.dp,
    md = 12.dp,
    lg = 16.dp,
    xl = 20.dp,
    cardPadding = 12.dp,
    sectionGap = 12.dp,
    screenHorizontal = 16.dp
)

val ComfortableAppSpacing = AppSpacing(
    xxs = 4.dp,
    xs = 6.dp,
    sm = 10.dp,
    md = 16.dp,
    lg = 20.dp,
    xl = 24.dp,
    cardPadding = 16.dp,
    sectionGap = 16.dp,
    screenHorizontal = 16.dp
)

@Immutable
data class AppComponentSizes(
    val buttonHeight: Dp,
    val smallButtonHeight: Dp,
    val chipHeight: Dp,
    val topBarHeight: Dp,
    val iconXs: Dp,
    val iconSm: Dp,
    val iconMd: Dp,
    val iconLg: Dp,
    val minTouchTarget: Dp = 48.dp,
    val maxContentWidth: Dp = 1120.dp,
    val maxReadingWidth: Dp = 760.dp,
    val sidebarWidth: Dp = 232.dp
)

val CompactAppSizes = AppComponentSizes(
    buttonHeight = 36.dp,
    smallButtonHeight = 32.dp,
    chipHeight = 32.dp,
    topBarHeight = 52.dp,
    iconXs = 14.dp,
    iconSm = 16.dp,
    iconMd = 18.dp,
    iconLg = 22.dp
)

val ComfortableAppSizes = AppComponentSizes(
    buttonHeight = 42.dp,
    smallButtonHeight = 36.dp,
    chipHeight = 36.dp,
    topBarHeight = 56.dp,
    iconXs = 15.dp,
    iconSm = 17.dp,
    iconMd = 20.dp,
    iconLg = 24.dp
)

@Immutable
data class AppColors(
    val isDark: Boolean,
    val isBorderless: Boolean = false,
    val background: Color,
    val sidebar: Color,
    val header: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val surfaceHover: Color,
    val border: Color,
    val borderStrong: Color,
    val primary: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val onPrimarySoft: Color,
    val secondary: Color,
    val secondarySoft: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val info: Color,
    val infoSoft: Color
)

val LocalAppDensity = staticCompositionLocalOf { AppDensity.COMPACT }
val LocalAppSpacing = staticCompositionLocalOf { CompactAppSpacing }
val LocalAppSizes = staticCompositionLocalOf { CompactAppSizes }
val LocalAppColors = staticCompositionLocalOf { DarkAppColors }

object AppTheme {
    val density: AppDensity
        @Composable
        @ReadOnlyComposable
        get() = LocalAppDensity.current

    val spacing: AppSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalAppSpacing.current

    val sizes: AppComponentSizes
        @Composable
        @ReadOnlyComposable
        get() = LocalAppSizes.current

    val colors: AppColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppColors.current
}
