package org.opened.app.ui.theme

import androidx.compose.ui.graphics.Color

// Shared Brand Palette - Studio Deep Indigo / Cyber Teal / Violet
val OpenEDPrimary = Color(0xFF4F46E5) // Indigo 600 (>= 4.5:1 on white)
val OpenEDPrimaryDark = Color(0xFF818CF8) // Indigo 400 (>= 4.5:1 on dark surface)
val OpenEDOnPrimary = Color(0xFFFFFFFF)
val OpenEDPrimaryContainer = Color(0xFF2E2A6E)
val OpenEDOnPrimaryContainer = Color(0xFFE0E7FF)
val OpenEDLightPrimaryContainer = Color(0xFFE0E7FF)
val OpenEDLightOnPrimaryContainer = Color(0xFF1E1B4B)

val OpenEDSecondary = Color(0xFF0284C7) // Sky 600 (>= 4.5:1 on white)
val OpenEDSecondaryDark = Color(0xFF38BDF8) // Sky 400
val OpenEDOnSecondary = Color(0xFFFFFFFF)
val OpenEDSecondaryContainer = Color(0xFF123B48)
val OpenEDOnSecondaryContainer = Color(0xFFCFFAFE)
val OpenEDLightSecondaryContainer = Color(0xFFE0F2FE)
val OpenEDLightOnSecondaryContainer = Color(0xFF0C4A6E)

val OpenEDTertiary = Color(0xFF6D28D9) // Violet 700
val OpenEDTertiaryDark = Color(0xFFA78BFA)
val OpenEDOnTertiary = Color(0xFFFFFFFF)
val OpenEDTertiaryContainer = Color(0xFF3E2470)
val OpenEDOnTertiaryContainer = Color(0xFFEDE9FE)
val OpenEDLightTertiaryContainer = Color(0xFFEDE9FE)
val OpenEDLightOnTertiaryContainer = Color(0xFF3B0764)

val OpenEDDarkBackground = Color(0xFF0A0D14)
val OpenEDDarkSurface = Color(0xFF121722)
val OpenEDDarkSurfaceVariant = Color(0xFF192030)
val OpenEDDarkSurfaceHighlight = Color(0xFF242E42)
val OpenEDDarkBorder = Color(0xFF232B3E)

val OpenEDLightBackground = Color(0xFFF8FAFC)
val OpenEDLightSurface = Color(0xFFFFFFFF)
val OpenEDLightSurfaceVariant = Color(0xFFF1F5F9)
val OpenEDLightBorder = Color(0xFFE2E8F0)

// Alert / Callout Colors
val CalloutNoteBorder = Color(0xFF3B82F6)
val CalloutNoteBackground = Color(0x1A3B82F6)
val CalloutTipBorder = Color(0xFF10B981)
val CalloutTipBackground = Color(0x1A10B981)
val CalloutImportantBorder = Color(0xFF8B5CF6)
val CalloutImportantBackground = Color(0x1A8B5CF6)
val CalloutWarningBorder = Color(0xFFF59E0B)
val CalloutWarningBackground = Color(0x1AF59E0B)
val CalloutCautionBorder = Color(0xFFEF4444)
val CalloutCautionBackground = Color(0x1AEF4444)

// Code block
val CodeBackgroundDark = Color(0xFF0D1117)
val CodeKeywordColor = Color(0xFFFF7B72)
val CodeStringColor = Color(0xFFA5D6FF)
val CodeCommentColor = Color(0xFF8B949E)
val CodeNumberColor = Color(0xFF79C0FF)
val CodeTypeColor = Color(0xFFFFA657)

val LightAppColors = AppColors(
    isDark = false,
    background = OpenEDLightBackground,
    sidebar = OpenEDLightBackground,
    header = OpenEDLightSurface,
    surface = OpenEDLightSurface,
    surfaceSubtle = OpenEDLightSurfaceVariant,
    surfaceHover = Color(0xFFE2E8F0),
    border = OpenEDLightBorder,
    borderStrong = Color(0xFFCBD5E1),
    primary = OpenEDPrimary,
    onPrimary = Color.White,
    primarySoft = OpenEDLightPrimaryContainer,
    onPrimarySoft = OpenEDLightOnPrimaryContainer,
    secondary = OpenEDSecondary,
    secondarySoft = OpenEDLightSecondaryContainer,
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF475569),
    success = Color(0xFF047857),
    successSoft = Color(0xFFD1FAE5),
    warning = Color(0xFFB45309),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEE2E2),
    info = Color(0xFF0369A1),
    infoSoft = Color(0xFFE0F2FE)
)

val DarkAppColors = AppColors(
    isDark = true,
    background = OpenEDDarkBackground,
    sidebar = Color(0xFF0F131D),
    header = Color(0xFF0D1119),
    surface = OpenEDDarkSurface,
    surfaceSubtle = OpenEDDarkSurfaceVariant,
    surfaceHover = OpenEDDarkSurfaceHighlight,
    border = OpenEDDarkBorder,
    borderStrong = Color(0xFF33415C),
    primary = OpenEDPrimaryDark,
    onPrimary = Color(0xFF0F172A),
    primarySoft = Color(0x2E818CF8),
    onPrimarySoft = OpenEDOnPrimaryContainer,
    secondary = OpenEDSecondaryDark,
    secondarySoft = Color(0x2438BDF8),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    success = Color(0xFF34D399),
    successSoft = Color(0x2610B981),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x26F59E0B),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x26EF4444),
    info = Color(0xFF38BDF8),
    infoSoft = Color(0x260EA5E9)
)

val ClassicDarkAppColors = DarkAppColors.copy(
    background = Color(0xFF0B0F19),
    sidebar = Color(0xFF0E1422),
    header = Color(0xFF0B0F19),
    surface = Color(0xFF111827),
    surfaceSubtle = Color(0xFF1F2937),
    surfaceHover = Color(0xFF374151),
    border = Color(0xFF2D3748),
    borderStrong = Color(0xFF4B5563),
    primary = Color(0xFF818CF8),
    secondary = Color(0xFF22D3EE)
)

val HighContrastLightAppColors = LightAppColors.copy(
    background = Color.White,
    sidebar = Color(0xFFFAFAFA),
    header = Color.White,
    surface = Color.White,
    surfaceSubtle = Color(0xFFF1F5F9),
    border = Color(0xFF334155),
    borderStrong = Color.Black,
    primary = Color(0xFF1E1B4B),
    onPrimary = Color.White,
    primarySoft = Color(0xFFE0E7FF),
    onPrimarySoft = Color.Black,
    secondary = Color(0xFF0C4A6E),
    textPrimary = Color.Black,
    textMuted = Color(0xFF0F172A)
)

val HighContrastDarkAppColors = DarkAppColors.copy(
    background = Color.Black,
    sidebar = Color(0xFF050505),
    header = Color.Black,
    surface = Color(0xFF080808),
    surfaceSubtle = Color(0xFF171717),
    surfaceHover = Color(0xFF262626),
    border = Color(0xFF52525B),
    borderStrong = Color(0xFFA5B4FC),
    primary = Color(0xFFA5B4FC),
    onPrimary = Color.Black,
    primarySoft = Color(0xFF312E81),
    onPrimarySoft = Color.White,
    secondary = Color(0xFF67E8F9),
    textPrimary = Color.White,
    textMuted = Color(0xFFE2E8F0)
)
