package org.opened.desktop.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.theme.ExamWidthPreset
import org.opened.app.ui.theme.ReaderWidthPreset

val DESKTOP_TEXT_SCALE_OPTIONS: List<SelectionChipOption<Float>> = listOf(
    SelectionChipOption(0.80f, "80%"),
    SelectionChipOption(0.90f, "90%"),
    SelectionChipOption(1.00f, "100%"),
    SelectionChipOption(1.15f, "115%"),
    SelectionChipOption(1.30f, "130%"),
    SelectionChipOption(1.50f, "150%")
)

@Immutable
data class DesktopLayoutController(
    val readerWidthPreset: ReaderWidthPreset = ReaderWidthPreset.BALANCED,
    val readerFontScale: Float = 1.0f,
    val isReaderZenMode: Boolean = false,
    val examWidthPreset: ExamWidthPreset = ExamWidthPreset.BALANCED,
    val examFontScale: Float = 1.0f,
    val examDefaultFullscreen: Boolean = false,
    val isWindowFullscreen: Boolean = false,
    val onSetReaderWidthPreset: (ReaderWidthPreset) -> Unit = {},
    val onSetReaderFontScale: (Float) -> Unit = {},
    val onSetReaderZenMode: (Boolean) -> Unit = {},
    val onSetExamWidthPreset: (ExamWidthPreset) -> Unit = {},
    val onSetExamFontScale: (Float) -> Unit = {},
    val onSetExamDefaultFullscreen: (Boolean) -> Unit = {},
    val onSetWindowFullscreen: (Boolean) -> Unit = {},
    val onToggleWindowFullscreen: () -> Unit = {}
)

val LocalDesktopLayoutController = staticCompositionLocalOf { DesktopLayoutController() }
