package org.opened.desktop.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.window.WindowPlacement
import org.opened.app.ui.designsystem.SelectionChipOption
import org.opened.app.ui.theme.ExamWidthPreset
import org.opened.app.ui.theme.ReaderWidthPreset

import kotlin.math.roundToInt

val DESKTOP_TEXT_SCALE_OPTIONS: List<SelectionChipOption<Float>> = listOf(
    SelectionChipOption(0.80f, "80%"),
    SelectionChipOption(0.90f, "90%"),
    SelectionChipOption(1.00f, "100%"),
    SelectionChipOption(1.15f, "115%"),
    SelectionChipOption(1.30f, "130%"),
    SelectionChipOption(1.50f, "150%")
)

val DESKTOP_EXTENDED_TEXT_SCALE_OPTIONS: List<SelectionChipOption<Float>> = DESKTOP_TEXT_SCALE_OPTIONS + listOf(
    SelectionChipOption(1.75f, "175%"),
    SelectionChipOption(2.00f, "200%")
)

fun formatTextScalePercent(scale: Float): String = "${(scale * 100f).roundToInt()}%"

/**
 * Steps [current] to the nearest adjacent preset in [options] along [delta] (-1 smaller, +1 larger).
 */
fun stepDesktopFontScale(
    current: Float,
    delta: Int,
    options: List<SelectionChipOption<Float>> = DESKTOP_EXTENDED_TEXT_SCALE_OPTIONS
): Float {
    if (options.isEmpty()) return current
    val nearestIdx = options.indices.minByOrNull { kotlin.math.abs(options[it].value - current) } ?: 0
    val targetIdx = (nearestIdx + delta).coerceIn(0, options.lastIndex)
    return options[targetIdx].value
}

/**
 * Platform strategy for presenting true full screen on desktop without OpenJDK
 * exclusive-fullscreen lockups while keeping native OS window chrome normally.
 */
enum class DesktopFullscreenMode {
    /**
     * Linux (X11/Wayland) and Windows swap temporarily to an undecorated, maximized
     * Window host so no OS titlebar appears and exiting destroys the undecorated frame
     * cleanly without triggering OpenJDK `X11GraphicsDevice.setFullScreenWindow`.
     */
    BORDERLESS_WINDOW,

    /**
     * macOS enters native Spaces fullscreen (`WindowPlacement.Fullscreen`).
     */
    NATIVE_EXCLUSIVE;

    companion object {
        fun defaultForOs(osName: String = System.getProperty("os.name").orEmpty()): DesktopFullscreenMode {
            return if (
                osName.contains("mac", ignoreCase = true) ||
                osName.contains("darwin", ignoreCase = true)
            ) {
                NATIVE_EXCLUSIVE
            } else {
                BORDERLESS_WINDOW
            }
        }
    }
}

/**
 * Coordinates fullscreen entry, exit, route cleanup, and safe minimization across desktop OSes.
 * Preserves pre-fullscreen regular-window placement (`Floating` vs `Maximized`), drives
 * borderless window swapping on Linux and Windows via [usesBorderlessWindow], and retains
 * native Spaces fullscreen on macOS.
 */
class DesktopWindowFullscreenCoordinator(
    initialPreFullscreenPlacement: WindowPlacement = WindowPlacement.Floating,
    val mode: DesktopFullscreenMode = DesktopFullscreenMode.defaultForOs()
) {
    var preFullscreenPlacement: WindowPlacement =
        initialPreFullscreenPlacement.takeIf { it != WindowPlacement.Fullscreen } ?: WindowPlacement.Floating
        private set

    var isFullscreen: Boolean = false
        private set

    val usesBorderlessWindow: Boolean
        get() = isFullscreen && mode == DesktopFullscreenMode.BORDERLESS_WINDOW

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
            return if (mode == DesktopFullscreenMode.NATIVE_EXCLUSIVE) {
                WindowPlacement.Fullscreen
            } else {
                preFullscreenPlacement
            }
        }

        val wasActive = isFullscreen || currentPlacement == WindowPlacement.Fullscreen
        isFullscreen = false
        return if (wasActive) preFullscreenPlacement else currentPlacement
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
     * Exits active fullscreen/borderless presentation before iconifying so the window
     * always minimizes on the standard decorated OS window host cleanly.
     * Returns `(targetPlacementBeforeMinimize, exitedFullscreenFirst)`.
     */
    fun prepareForMinimize(currentPlacement: WindowPlacement): Pair<WindowPlacement, Boolean> {
        return if (isFullscreen || currentPlacement == WindowPlacement.Fullscreen) {
            setFullscreen(enabled = false, currentPlacement = currentPlacement) to true
        } else {
            currentPlacement to false
        }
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
    val codePrepFontScale: Float = 1.0f,
    val isWindowFullscreen: Boolean = false,
    val isWindowHostTransitioning: () -> Boolean = { false },
    val onSetReaderWidthPreset: (ReaderWidthPreset) -> Unit = {},
    val onSetReaderFontScale: (Float) -> Unit = {},
    val onSetReaderZenMode: (Boolean) -> Unit = {},
    val onSetExamWidthPreset: (ExamWidthPreset) -> Unit = {},
    val onSetExamFontScale: (Float) -> Unit = {},
    val onSetExamDefaultFullscreen: (Boolean) -> Unit = {},
    val onSetCodePrepFontScale: (Float) -> Unit = {},
    val onSetWindowFullscreen: (Boolean) -> Unit = {},
    val onToggleWindowFullscreen: () -> Unit = {},
    val onMinimizeWindow: () -> Unit = {}
)

val LocalDesktopLayoutController = staticCompositionLocalOf { DesktopLayoutController() }
