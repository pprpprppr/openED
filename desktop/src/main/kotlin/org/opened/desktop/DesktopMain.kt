package org.opened.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import com.formdev.flatlaf.FlatDarkLaf
import com.formdev.flatlaf.FlatLightLaf
import java.awt.Window as AwtWindow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.plan.StudyPlanScheduler
import org.opened.app.ui.platform.LocalOpenEdViewModelFactory
import org.opened.app.ui.platform.LocalPlatformBackupSection
import org.opened.app.ui.platform.LocalPlatformExamReminderSync
import org.opened.app.ui.platform.LocalPlatformFileExporter
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.ExamWidthPreset
import org.opened.app.ui.theme.ReaderWidthPreset
import org.opened.desktop.ui.DesktopAppShell
import org.opened.desktop.ui.DesktopLayoutController
import org.opened.desktop.ui.DesktopWindowFullscreenCoordinator
import org.opened.desktop.ui.LocalDesktopLayoutController
import org.opened.desktop.ui.theme.DesktopOpenEDTheme
import java.awt.Color
import java.awt.Dimension
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO
import javax.swing.UIManager

val LocalDesktopWindow = staticCompositionLocalOf<AwtWindow?> { null }

/**
 * Holds hoisted ViewModel, Lifecycle, and SaveableState owners above the decorated/borderless
 * Window host split so swapping OS window hosts never destroys NavBackStackEntry lifecycles,
 * ViewModels, exam timers, scratchpads, or saved UI state.
 */
internal class DesktopRootHostState : ViewModelStoreOwner, LifecycleOwner {
    private val store = ViewModelStore()
    private val lifecycleRegistry = LifecycleRegistry(this).apply {
        currentState = Lifecycle.State.RESUMED
    }

    override val viewModelStore: ViewModelStore
        get() = store

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    var activeSaveableRegistry by mutableStateOf(
        SaveableStateRegistry(restoredValues = null) { true }
    )
        private set

    fun snapshotSaveableState() {
        val savedState = activeSaveableRegistry.performSave()
        activeSaveableRegistry = SaveableStateRegistry(restoredValues = savedState) { true }
    }

    fun dispose() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}

fun main() {
    runCatching {
        FlatDarkLaf.setup()
    }.onFailure {
        runCatching {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
        }
    }

    val container = DesktopAppContainer()

    application {
        val regularWindowState = rememberWindowState(width = 1320.dp, height = 860.dp)
        val appIcon = remember { BitmapPainter(createOpenEdAppIcon().toComposeImageBitmap()) }
        val userPrefs by container.preferencesStore.userPreferencesFlow.collectAsState(initial = UserPreferences())
        val themeMode by container.preferencesStore.desktopThemeModeFlow.collectAsState(initial = DesktopThemeMode.MODERN_DARK)
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val isWorkspaceRoute = currentRoute?.startsWith("workspace/") == true
        val isTakingExam = currentRoute?.startsWith("take_mock_test") == true
        val scope = rememberCoroutineScope()

        // Keep ViewModelStore, LifecycleOwner, SaveableStateRegistry, and active transition flag
        // hoisted above the Window host split so swapping between decorated and borderless
        // full-screen windows never destroys NavBackStackEntry lifecycles, resets navigation state,
        // exam timers, scratchpads, or cancels active AI generation jobs.
        val rootHostState = remember { DesktopRootHostState() }
        DisposableEffect(rootHostState) {
            onDispose { rootHostState.dispose() }
        }
        var activeAwtWindow by remember { mutableStateOf<AwtWindow?>(null) }
        var borderlessInitialPosition by remember { mutableStateOf<WindowPosition>(WindowPosition.PlatformDefault) }
        var borderlessInitialSize by remember { mutableStateOf(DpSize(1280.dp, 800.dp)) }

        var isReaderZenMode by remember { mutableStateOf(false) }
        val fullscreenCoordinator = remember { DesktopWindowFullscreenCoordinator() }
        var isWindowFullscreen by remember { mutableStateOf(false) }
        var useBorderlessWindow by remember { mutableStateOf(false) }
        var pendingMinimizeAfterFullscreenExit by remember { mutableStateOf(false) }
        var escapeKeyDownInWindow by remember { mutableStateOf(false) }
        val windowHostSwapRef = remember { AtomicBoolean(false) }
        val checkWindowHostTransitioning = remember { { windowHostSwapRef.get() } }

        fun applyPlacementAndSyncFullscreen(nextPlacement: WindowPlacement) {
            val nextFullscreen = fullscreenCoordinator.isFullscreen
            val nextUseBorderless = fullscreenCoordinator.usesBorderlessWindow
            if (nextUseBorderless != useBorderlessWindow) {
                if (nextUseBorderless) {
                    val bounds = runCatching { activeAwtWindow?.graphicsConfiguration?.bounds }.getOrNull()
                    if (bounds != null) {
                        val insetX = (bounds.width / 8).coerceIn(24, 96)
                        val insetY = (bounds.height / 8).coerceIn(24, 96)
                        borderlessInitialPosition = WindowPosition(
                            x = (bounds.x + insetX).dp,
                            y = (bounds.y + insetY).dp
                        )
                        borderlessInitialSize = DpSize(
                            width = (bounds.width * 0.8f).toInt().coerceIn(800, 1440).dp,
                            height = (bounds.height * 0.8f).toInt().coerceIn(560, 960).dp
                        )
                    } else {
                        borderlessInitialPosition = WindowPosition.PlatformDefault
                        borderlessInitialSize = DpSize(1280.dp, 800.dp)
                    }
                }
                windowHostSwapRef.set(true)
                rootHostState.snapshotSaveableState()
                escapeKeyDownInWindow = false
                useBorderlessWindow = nextUseBorderless
            }
            isWindowFullscreen = nextFullscreen
            if (!nextUseBorderless && nextPlacement != regularWindowState.placement) {
                regularWindowState.placement = nextPlacement
            }
        }

        fun applyFullscreenEnabled(enabled: Boolean) {
            pendingMinimizeAfterFullscreenExit = false
            applyPlacementAndSyncFullscreen(
                fullscreenCoordinator.setFullscreen(
                    enabled = enabled,
                    currentPlacement = regularWindowState.placement
                )
            )
        }

        fun requestMinimizeWindow() {
            val (nextPlacement, exitedFullscreen) = fullscreenCoordinator.prepareForMinimize(regularWindowState.placement)
            if (exitedFullscreen) {
                pendingMinimizeAfterFullscreenExit = true
                applyPlacementAndSyncFullscreen(nextPlacement)
            } else {
                pendingMinimizeAfterFullscreenExit = false
                scope.launch {
                    if (regularWindowState.isMinimized) {
                        regularWindowState.isMinimized = false
                        withFrameNanos { }
                    }
                    regularWindowState.isMinimized = true
                }
            }
        }

        fun handleWindowPreviewKeyEvent(event: KeyEvent): Boolean {
            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                escapeKeyDownInWindow = true
            }
            return if (event.type == KeyEventType.KeyUp && event.key == Key.F11) {
                pendingMinimizeAfterFullscreenExit = false
                applyPlacementAndSyncFullscreen(
                    fullscreenCoordinator.toggleFullscreen(regularWindowState.placement)
                )
                true
            } else {
                false
            }
        }

        fun handleWindowKeyEvent(event: KeyEvent): Boolean {
            return when {
                event.type == KeyEventType.KeyUp && event.key == Key.Escape -> {
                    val pressedInMainWindow = escapeKeyDownInWindow
                    escapeKeyDownInWindow = false
                    if (!pressedInMainWindow) {
                        false
                    } else if (fullscreenCoordinator.isFullscreen || regularWindowState.placement == WindowPlacement.Fullscreen) {
                        applyFullscreenEnabled(false)
                        true
                    } else if (isTakingExam) {
                        false
                    } else if (isWorkspaceRoute && isReaderZenMode) {
                        isReaderZenMode = false
                        true
                    } else {
                        navController.popBackStack()
                        true
                    }
                }
                else -> false
            }
        }

        LaunchedEffect(themeMode) {
            runCatching {
                if (!themeMode.isDark) {
                    FlatLightLaf.setup()
                } else {
                    FlatDarkLaf.setup()
                }
            }
        }

        LaunchedEffect(Unit) {
            runCatching {
                val plans = container.repository.getAllExamPlans()
                val activeReminderPlans = plans.filter { it.reminderEnabled }
                if (activeReminderPlans.isNotEmpty()) {
                    val todayKey = StudyPlanScheduler.formatDateKey(System.currentTimeMillis())
                    val primary = activeReminderPlans.minByOrNull { it.targetExamDateMillis } ?: return@runCatching
                    val tasks = container.repository.getTasksForPlanFlow(primary.id).first()
                    val dueCount = tasks.count { !it.isCompleted && it.scheduledDateKey <= todayKey }
                    val daysLeft = StudyPlanScheduler.daysRemaining(primary.targetExamDateMillis)
                    if (dueCount > 0) {
                        showDesktopTrayReminder(
                            title = "openED Exam Countdown: ${primary.examName}",
                            message = "$daysLeft day(s) left • $dueCount study block(s) due today"
                        )
                    }
                }
            }
        }

        LaunchedEffect(useBorderlessWindow) {
            if (windowHostSwapRef.get()) {
                withFrameNanos { }
                windowHostSwapRef.set(false)
            }
        }

        LaunchedEffect(isWorkspaceRoute) {
            if (!isWorkspaceRoute && isReaderZenMode) {
                isReaderZenMode = false
            }
        }

        LaunchedEffect(isTakingExam, userPrefs.examDefaultFullscreen) {
            val nextPlacement = fullscreenCoordinator.onExamRouteStateChanged(
                isTakingExam = isTakingExam,
                examDefaultFullscreen = userPrefs.examDefaultFullscreen,
                currentPlacement = regularWindowState.placement
            )
            applyPlacementAndSyncFullscreen(nextPlacement)
        }

        LaunchedEffect(useBorderlessWindow, regularWindowState.placement, pendingMinimizeAfterFullscreenExit) {
            if (
                pendingMinimizeAfterFullscreenExit &&
                !useBorderlessWindow &&
                regularWindowState.placement != WindowPlacement.Fullscreen
            ) {
                pendingMinimizeAfterFullscreenExit = false
                withFrameNanos { }
                withFrameNanos { }
                if (regularWindowState.isMinimized) {
                    regularWindowState.isMinimized = false
                    withFrameNanos { }
                }
                regularWindowState.isMinimized = true
            }
        }

        val renderWindowContent: @Composable FrameWindowScope.() -> Unit = {
            LaunchedEffect(window) {
                activeAwtWindow = window
                window.minimumSize = Dimension(960, 620)
                if (useBorderlessWindow) {
                    runCatching {
                        window.toFront()
                        window.requestFocus()
                    }
                }
            }

            val layoutController = remember(
                userPrefs.readerWidthPreset,
                userPrefs.readerFontScale,
                isReaderZenMode,
                userPrefs.examWidthPreset,
                userPrefs.examFontScale,
                userPrefs.examDefaultFullscreen,
                userPrefs.codePrepFontScale,
                isWindowFullscreen,
                regularWindowState.placement
            ) {
                DesktopLayoutController(
                    readerWidthPreset = ReaderWidthPreset.fromId(userPrefs.readerWidthPreset),
                    readerFontScale = userPrefs.readerFontScale.coerceIn(0.80f, 1.50f),
                    isReaderZenMode = isReaderZenMode,
                    examWidthPreset = ExamWidthPreset.fromId(userPrefs.examWidthPreset),
                    examFontScale = userPrefs.examFontScale.coerceIn(0.80f, 2.00f),
                    examDefaultFullscreen = userPrefs.examDefaultFullscreen,
                    codePrepFontScale = userPrefs.codePrepFontScale.coerceIn(0.80f, 2.00f),
                    isWindowFullscreen = isWindowFullscreen || regularWindowState.placement == WindowPlacement.Fullscreen,
                    isWindowHostTransitioning = checkWindowHostTransitioning,
                    onSetReaderWidthPreset = { preset ->
                        scope.launch { container.preferencesStore.setReaderWidthPreset(preset.id) }
                    },
                    onSetReaderFontScale = { scale ->
                        scope.launch { container.preferencesStore.setReaderFontScale(scale) }
                    },
                    onSetReaderZenMode = { zen ->
                        isReaderZenMode = zen
                    },
                    onSetExamWidthPreset = { preset ->
                        scope.launch { container.preferencesStore.setExamWidthPreset(preset.id) }
                    },
                    onSetExamFontScale = { scale ->
                        scope.launch { container.preferencesStore.setExamFontScale(scale) }
                    },
                    onSetExamDefaultFullscreen = { enabled ->
                        scope.launch { container.preferencesStore.setExamDefaultFullscreen(enabled) }
                    },
                    onSetCodePrepFontScale = { scale ->
                        scope.launch { container.preferencesStore.setCodePrepFontScale(scale) }
                    },
                    onSetWindowFullscreen = { fullscreen ->
                        applyFullscreenEnabled(fullscreen)
                    },
                    onToggleWindowFullscreen = {
                        pendingMinimizeAfterFullscreenExit = false
                        applyPlacementAndSyncFullscreen(
                            fullscreenCoordinator.toggleFullscreen(regularWindowState.placement)
                        )
                    },
                    onMinimizeWindow = {
                        requestMinimizeWindow()
                    }
                )
            }

            DesktopOpenEDTheme(
                themeMode = themeMode,
                highContrast = userPrefs.highContrastEnabled,
                reducedMotion = userPrefs.reducedMotionEnabled,
                density = AppDensity.fromId(userPrefs.uiDensity),
                borderlessOverride = userPrefs.borderlessEnabled
            ) {
                CompositionLocalProvider(
                    LocalSaveableStateRegistry provides rootHostState.activeSaveableRegistry,
                    LocalLifecycleOwner provides rootHostState,
                    LocalViewModelStoreOwner provides rootHostState,
                    LocalDesktopWindow provides window,
                    LocalDesktopLayoutController provides layoutController,
                    LocalOpenEdViewModelFactory provides container.viewModelFactory,
                    LocalPlatformBackupSection provides { uiState, vm ->
                        DesktopBackupAndExportSection(uiState = uiState, viewModel = vm)
                    },
                    LocalPlatformExamReminderSync provides { updatedPlans ->
                        val enabled = updatedPlans.filter { it.reminderEnabled }
                        if (enabled.isNotEmpty()) {
                            val nextPlan = enabled.minByOrNull { it.targetExamDateMillis }
                            if (nextPlan != null) {
                                val daysLeft = StudyPlanScheduler.daysRemaining(nextPlan.targetExamDateMillis)
                                showDesktopTrayReminder(
                                    title = "Study Plan Reminder Armed",
                                    message = String.format(
                                        "%s (%d days left) daily reminder set for %02d:00",
                                        nextPlan.examName,
                                        daysLeft,
                                        nextPlan.reminderHour
                                    )
                                )
                            }
                        }
                    },
                    LocalPlatformFileExporter provides { request, onCompleted ->
                        saveExportedFileWithSystemFileChooser(
                            parentWindow = window,
                            request = request,
                            onCompleted = onCompleted
                        )
                    }
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        DesktopAppShell(
                            container = container,
                            navController = navController,
                            appIcon = appIcon,
                            themeMode = themeMode,
                            onSelectThemeMode = { selectedMode ->
                                scope.launch {
                                    container.preferencesStore.setDesktopThemeMode(selectedMode)
                                    container.preferencesStore.setBorderlessEnabled(selectedMode.isBorderless)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (useBorderlessWindow) {
            val borderlessWindowState = rememberWindowState(
                placement = WindowPlacement.Maximized,
                position = borderlessInitialPosition,
                size = borderlessInitialSize
            )
            Window(
                onCloseRequest = {
                    exitApplication()
                },
                state = borderlessWindowState,
                title = "openED — PC Knowledge Studio",
                icon = appIcon,
                undecorated = true,
                resizable = true,
                onPreviewKeyEvent = ::handleWindowPreviewKeyEvent,
                onKeyEvent = ::handleWindowKeyEvent,
                content = renderWindowContent
            )
        } else {
            Window(
                onCloseRequest = {
                    exitApplication()
                },
                state = regularWindowState,
                title = "openED — PC Knowledge Studio",
                icon = appIcon,
                undecorated = false,
                onPreviewKeyEvent = ::handleWindowPreviewKeyEvent,
                onKeyEvent = ::handleWindowKeyEvent,
                content = renderWindowContent
            )
        }
    }
}

private fun createOpenEdAppIcon(): BufferedImage {
    val stream = DesktopAppContainer::class.java.getResourceAsStream("/icon.png")
    if (stream != null) {
        val loaded = runCatching { stream.use { ImageIO.read(it) } }.getOrNull()
        if (loaded != null) return loaded
    }
    val size = 128
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

    val gradient = GradientPaint(0f, 0f, Color(0x4F46E5), size.toFloat(), size.toFloat(), Color(0x0EA5E9))
    g.paint = gradient
    g.fillRoundRect(4, 4, size - 8, size - 8, 28, 28)

    g.color = Color.WHITE
    g.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, 54)
    val fm = g.fontMetrics
    val label = "oE"
    val x = (size - fm.stringWidth(label)) / 2
    val y = (size - fm.height) / 2 + fm.ascent
    g.drawString(label, x, y)
    g.dispose()
    return img
}

private fun showDesktopTrayReminder(title: String, message: String) {
    runCatching {
        if (!java.awt.SystemTray.isSupported()) return
        val tray = java.awt.SystemTray.getSystemTray()
        val existingIcon = tray.trayIcons.firstOrNull { it.toolTip == "openED Study Plan" }
        val icon = existingIcon ?: java.awt.TrayIcon(createOpenEdAppIcon(), "openED Study Plan").apply {
            isImageAutoSize = true
            tray.add(this)
        }
        icon.displayMessage(title, message, java.awt.TrayIcon.MessageType.INFO)
    }
}
