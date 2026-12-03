package org.opened.desktop.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.window.WindowPlacement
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

/**
 * Coordinates fullscreen entry, exit, route cleanup, and safe minimization.
 * On Linux X11/Wayland (e.g. Cinnamon/Muffin, GNOME/Mutter), OpenJDK's
 * `X11GraphicsDevice.setFullScreenWindow` (`WindowPlacement.Fullscreen`) can trap
 * windows in fullscreen without restoring bounds or decorations, so Linux uses
 * safe OS-managed `WindowPlacement.Maximized` focus mode instead.
 */
class DesktopWindowFullscreenCoordinator(
    initialPreFullscreenPlacement: WindowPlacement = WindowPlacement.Floating,
    private val useExclusiveFullscreenPlacement: Boolean = !isLinuxDesktopOs()
) {
    var preFullscreenPlacement: WindowPlacement =
        initialPreFullscreenPlacement.takeIf { it != WindowPlacement.Fullscreen } ?: WindowPlacement.Floating
        private set

    var isFullscreen: Boolean = false
        private set

    var autoExamFullscreenEntered: Boolean = false
        private set

    var wasExamRouteActive: Boolean = false
        private set

    fun setFullscreen(
        enabled: Boolean,
        currentPlacement: WindowPlacement
    ): WindowPlacement {
        if (enabled) {
            if (!isFullscreen && currentPlacement != WindowPlacement.Fullscreen) {
                preFullscreenPlacement = currentPlacement
            }
            isFullscreen = true
            return if (useExclusiveFullscreenPlacement) {
                WindowPlacement.Fullscreen
            } else {
                WindowPlacement.Maximized
            }
        }

        val wasActive = isFullscreen || currentPlacement == WindowPlacement.Fullscreen
        isFullscreen = false
        if (!wasActive) {
            return currentPlacement
        }
        return if (
            currentPlacement == WindowPlacement.Fullscreen ||
            useExclusiveFullscreenPlacement ||
            currentPlacement == WindowPlacement.Maximized
        ) {
            preFullscreenPlacement
        } else {
            currentPlacement
        }
    }

    fun toggleFullscreen(currentPlacement: WindowPlacement): WindowPlacement {
        val currentlyFullscreen = isFullscreen || currentPlacement == WindowPlacement.Fullscreen
        return setFullscreen(
            enabled = !currentlyFullscreen,
            currentPlacement = currentPlacement
        )
    }

    fun onExamRouteStateChanged(
        isTakingExam: Boolean,
        examDefaultFullscreen: Boolean,
        currentPlacement: WindowPlacement
    ): WindowPlacement {
        if (isTakingExam) {
            wasExamRouteActive = true
            if (examDefaultFullscreen && !autoExamFullscreenEntered) {
                autoExamFullscreenEntered = true
                return setFullscreen(enabled = true, currentPlacement = currentPlacement)
            }
            return currentPlacement
        }

        val nextPlacement = if (wasExamRouteActive) {
            setFullscreen(enabled = false, currentPlacement = currentPlacement)
        } else {
            currentPlacement
        }
        wasExamRouteActive = false
        autoExamFullscreenEntered = false
        return nextPlacement
    }

    /**
     * Exits exclusive fullscreen before iconifying so OS window managers accept minimize cleanly.
     * In non-exclusive focus mode (Linux), no exclusive lock exists so OS minimize works in place.
     * Returns `(targetPlacementBeforeMinimize, exitedExclusiveFullscreenFirst)`.
     */
    fun prepareForMinimize(currentPlacement: WindowPlacement): Pair<WindowPlacement, Boolean> {
        return if (useExclusiveFullscreenPlacement && currentPlacement == WindowPlacement.Fullscreen) {
            setFullscreen(enabled = false, currentPlacement = currentPlacement) to true
        } else {
            currentPlacement to false
        }
    }

    companion object {
        fun isLinuxDesktopOs(osName: String = System.getProperty("os.name").orEmpty()): Boolean =
            osName.contains("linux", ignoreCase = true)
    }
}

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
    val onToggleWindowFullscreen: () -> Unit = {},
    val onMinimizeWindow: () -> Unit = {}
)

val LocalDesktopLayoutController = staticCompositionLocalOf { DesktopLayoutController() }
