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

// Code block & embedded editor / diagram tokens
val CodeBackgroundDark = Color(0xFF0D1117)
val CodeHeaderDark = Color(0xFF161B22)
val CodeSurfaceDark = Color(0xFF21262D)
val CodeBorderDark = Color(0xFF30363D)
val CodeTextDark = Color(0xFFE6EDF3)
val CodePlainDark = Color(0xFFC9D1D9)
val CodeLineNumberDark = Color(0xFF6E7681)
val CodeCursorDark = Color(0xFF58A6FF)
val CodeSuccessColor = Color(0xFF34D399)
val CodeKeywordColor = Color(0xFFFF7B72)
val CodeStringColor = Color(0xFFA5D6FF)
val CodeCommentColor = Color(0xFF8B949E)
val CodeNumberColor = Color(0xFF79C0FF)
val CodeTypeColor = Color(0xFFFFA657)

// Diagram & chart canvas tokens
val CanvasSurfaceDark = Color(0xFF0F172A)
val CanvasNodeDark = Color(0xFF1E293B)
val CanvasEdgeLabelBgDark = Color(0xDD1E293B)
val CanvasControlsBgDark = Color(0xEE1E293B)
val CanvasGridDark = Color(0x2294A3B8)
val CanvasAxisDark = Color(0xFF64748B)
val CanvasLabelLight = Color(0xFFF1F5F9)
val CanvasCodeLight = Color(0xFFE2E8F0)
val CanvasEdgeLabelColor = Color(0xFFFBBF24)
val ChartSeriesIndigo = Color(0xFF6366F1)
val ChartSeriesEmerald = Color(0xFF10B981)
val ChartSeriesAmber = Color(0xFFF59E0B)
val ChartSeriesRose = Color(0xFFEC4899)
val ChartSeriesSky = Color(0xFF38BDF8)
val ChartSeriesPink = Color(0xFFF472B6)
val ChartSeriesViolet = Color(0xFFA78BFA)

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

// 2026 Tonal Borderless Themes (surface luminance layering, zero noisy box outlines)
val ZenDarkAppColors = DarkAppColors.copy(
    isDark = true,
    isBorderless = true,
    background = Color(0xFF0D1016),
    sidebar = Color(0xFF11151E),
    header = Color(0xFF0D1016),
    surface = Color(0xFF161B26),
    surfaceSubtle = Color(0xFF1F2636),
    surfaceHover = Color(0xFF283145),
    border = Color(0xFF1F2636),
    borderStrong = Color(0xFF394563),
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0B1020),
    primarySoft = Color(0x33818CF8),
    onPrimarySoft = Color(0xFFE0E7FF),
    secondary = Color(0xFF38BDF8),
    secondarySoft = Color(0x2838BDF8),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF9BA6B8)
)

val NordicDarkAppColors = DarkAppColors.copy(
    isDark = true,
    isBorderless = true,
    background = Color(0xFF0C1214),
    sidebar = Color(0xFF10181B),
    header = Color(0xFF0C1214),
    surface = Color(0xFF141E22),
    surfaceSubtle = Color(0xFF1C2A30),
    surfaceHover = Color(0xFF24363D),
    border = Color(0xFF1C2A30),
    borderStrong = Color(0xFF334C54),
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primarySoft = Color(0x2E2DD4BF),
    onPrimarySoft = Color(0xFFCCFBF1),
    secondary = Color(0xFF60A5FA),
    secondarySoft = Color(0x2660A5FA),
    textPrimary = Color(0xFFECFEFF),
    textMuted = Color(0xFF94B0B7)
)

val LinenLightAppColors = LightAppColors.copy(
    isDark = false,
    isBorderless = true,
    background = Color(0xFFF2F1EC),
    sidebar = Color(0xFFEBE9E2),
    header = Color(0xFFF2F1EC),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFE8E6DF),
    surfaceHover = Color(0xFFDFDCD3),
    border = Color(0xFFE4E2DA),
    borderStrong = Color(0xFFC9C5BA),
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primarySoft = Color(0xFFDBEAFE),
    onPrimarySoft = Color(0xFF1E3A8A),
    secondary = Color(0xFF0284C7),
    secondarySoft = Color(0xFFE0F2FE),
    textPrimary = Color(0xFF18181B),
    textMuted = Color(0xFF52525B)
)

val SepiaLightAppColors = LightAppColors.copy(
    isDark = false,
    isBorderless = true,
    background = Color(0xFFF3ECE0),
    sidebar = Color(0xFFEBE2D3),
    header = Color(0xFFF3ECE0),
    surface = Color(0xFFFCF9F2),
    surfaceSubtle = Color(0xFFEAE1D0),
    surfaceHover = Color(0xFFE0D4BE),
    border = Color(0xFFE3D8C5),
    borderStrong = Color(0xFFCBBBA0),
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primarySoft = Color(0xFFCCFBF1),
    onPrimarySoft = Color(0xFF134E4A),
    secondary = Color(0xFFB45309),
    secondarySoft = Color(0xFFFEF3C7),
    textPrimary = Color(0xFF231E18),
    textMuted = Color(0xFF5C5346)
)
