package org.opened.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import org.opened.app.ui.designsystem.AppBadge
import org.opened.app.ui.designsystem.AppButton
import org.opened.app.ui.designsystem.AppButtonVariant
import org.opened.app.ui.designsystem.AppIconButton
import org.opened.app.ui.designsystem.SectionHeader
import org.opened.app.ui.navigation.Screen
import org.opened.app.ui.theme.AppTheme
import org.opened.app.ui.theme.LocalReducedMotion
import org.opened.desktop.DesktopAppContainer
import org.opened.desktop.DesktopThemeMode
import org.opened.desktop.ui.components.DesktopCommandPaletteDialog
import org.opened.desktop.ui.components.DesktopHoverIconButton
import org.opened.desktop.ui.components.DesktopSidebarPrefs
import org.opened.desktop.ui.components.DesktopThemeSwitcher
import org.opened.desktop.ui.components.DesktopTooltipBox
import org.opened.desktop.ui.components.buildBaseCommandPaletteActions
import org.opened.desktop.ui.screens.DesktopCodePrepHubScreen
import org.opened.desktop.ui.screens.DesktopCodePrepPlaygroundScreen
import org.opened.desktop.ui.screens.DesktopCodePrepResultScreen
import org.opened.desktop.ui.screens.DesktopExamPlanScreen
import org.opened.desktop.ui.screens.DesktopHomeScreen
import org.opened.desktop.ui.screens.DesktopMockTestListScreen
import org.opened.desktop.ui.screens.DesktopMockTestResultScreen
import org.opened.desktop.ui.screens.DesktopSettingsScreen
import org.opened.desktop.ui.screens.DesktopTakeMockTestScreen
import org.opened.desktop.ui.screens.DesktopWizardScreen
import org.opened.desktop.ui.screens.DesktopWorkspaceScreen

private const val ROUTE_GLOBAL_MOCK_TESTS = "mock_tests/"
internal const val ROUTE_CODE_PREP_HUB = "code_prep"
internal const val ROUTE_CODE_PREP_SESSION = "code_prep_session/{setId}"
internal const val ROUTE_CODE_PREP_RESULT = "code_prep_result/{setId}"

@Composable
fun DesktopAppShell(
    container: DesktopAppContainer,
    navController: NavHostController,
    appIcon: Painter,
    themeMode: DesktopThemeMode,
    onSelectThemeMode: (DesktopThemeMode) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val sizes = AppTheme.sizes
    val reducedMotion = LocalReducedMotion.current
    val layoutController = LocalDesktopLayoutController.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Home.route
    val isWorkspaceRoute = currentRoute.startsWith("workspace/")
    val isExamRoute = currentRoute.startsWith("take_mock_test")
    val isCodePrepPlayground = currentRoute.startsWith("code_prep_session")
    val showAppRail = !isExamRoute && !isCodePrepPlayground && !layoutController.isWindowFullscreen && !(isWorkspaceRoute && layoutController.isReaderZenMode)
    var showCommandPalette by remember { mutableStateOf(false) }
    var isSidebarCollapsed by remember { mutableStateOf(DesktopSidebarPrefs.loadCollapsed()) }
    val allPaths by container.repository.getAllStudyPathsFlow().collectAsState(initial = emptyList())
    val allTests by container.repository.getAllMockTestsFlow().collectAsState(initial = emptyList())
    val allCodePrepSets by container.repository.getAllCodePrepSetsFlow().collectAsState(initial = emptyList())

    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.repository.markStaleGeneratingMockTestsPartial(
            container.aiLearningEngine.activeGeneratingTestIdsSnapshot()
        )
    }

    fun toggleSidebar() {
        val next = !isSidebarCollapsed
        isSidebarCollapsed = next
        DesktopSidebarPrefs.saveCollapsed(next)
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(Screen.Home.route) { saveState = false }
            launchSingleTop = true
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .onPreviewKeyEvent { event ->
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.type == KeyEventType.KeyDown && mod && event.key == Key.K -> {
                        showCommandPalette = !showCommandPalette
                        true
                    }
                    // Safe desktop sidebar toggle: Ctrl+\ or Ctrl+Shift+B (never intercepts Ctrl+B in editors)
                    event.type == KeyEventType.KeyDown && mod && (
                        event.key == Key.Backslash || (event.isShiftPressed && event.key == Key.B)
                    ) -> {
                        toggleSidebar()
                        true
                    }
                    else -> false
                }
            }
    ) {
        AnimatedVisibility(
            visible = showAppRail,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) + expandHorizontally(tween(150)),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(120)) + shrinkHorizontally(tween(120))
        ) {
            val targetSidebarWidth = if (isSidebarCollapsed) 64.dp else 220.dp
            Row(modifier = Modifier.fillMaxHeight()) {
                Column(
                    modifier = Modifier
                        .width(targetSidebarWidth)
                        .fillMaxHeight()
                        .background(colors.sidebar)
                        .padding(horizontal = if (isSidebarCollapsed) spacing.xs else spacing.md, vertical = spacing.md),
                    horizontalAlignment = if (isSidebarCollapsed) Alignment.CenterHorizontally else Alignment.Start
                ) {
                    val brandInteraction = remember { MutableInteractionSource() }
                    val brandHovered by brandInteraction.collectIsHoveredAsState()
                    val brandFocused by brandInteraction.collectIsFocusedAsState()

                    if (isSidebarCollapsed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            DesktopTooltipBox(tooltip = "openED Home") {
                                Surface(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable(
                                            interactionSource = brandInteraction,
                                            indication = androidx.compose.material3.ripple(),
                                            onClick = { navigateTopLevel(Screen.Home.route) }
                                        ),
                                    shape = MaterialTheme.shapes.small,
                                    color = if (brandHovered) colors.surfaceHover else Color.Transparent,
                                    border = if (brandFocused) BorderStroke(1.5.dp, colors.primary) else null
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Image(
                                            painter = appIcon,
                                            contentDescription = "openED",
                                            modifier = Modifier.size(30.dp).clip(MaterialTheme.shapes.small)
                                        )
                                    }
                                }
                            }
                            DesktopHoverIconButton(
                                icon = Icons.Default.Menu,
                                contentDescription = "Expand sidebar (Ctrl+\\)",
                                onClick = ::toggleSidebar,
                                size = 32.dp
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = sizes.minTouchTarget)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(
                                        interactionSource = brandInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = { navigateTopLevel(Screen.Home.route) }
                                    ),
                                shape = MaterialTheme.shapes.small,
                                color = if (brandHovered) colors.surfaceHover else Color.Transparent,
                                border = if (brandFocused) BorderStroke(1.5.dp, colors.primary) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = spacing.xs, vertical = spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        painter = appIcon,
                                        contentDescription = "openED",
                                        modifier = Modifier.size(30.dp).clip(MaterialTheme.shapes.small)
                                    )
                                    Spacer(modifier = Modifier.width(spacing.sm))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "openED",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "Desktop Studio",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            DesktopHoverIconButton(
                                icon = Icons.AutoMirrored.Filled.MenuOpen,
                                contentDescription = "Collapse sidebar (Ctrl+\\)",
                                onClick = ::toggleSidebar,
                                size = 28.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.md))

                    if (isSidebarCollapsed) {
                        DesktopHoverIconButton(
                            icon = Icons.Default.Search,
                            contentDescription = "Quick Jump (Ctrl+K)",
                            onClick = { showCommandPalette = true },
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                    } else {
                        AppButton(
                            text = "Quick Jump (Ctrl+K)",
                            onClick = { showCommandPalette = true },
                            leadingIcon = Icons.Default.Search,
                            variant = AppButtonVariant.OUTLINED,
                            compactHeight = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.lg))

                    if (!isSidebarCollapsed) {
                        SectionHeader(
                            title = "Workspace",
                            modifier = Modifier.padding(horizontal = spacing.xs)
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                        horizontalAlignment = if (isSidebarCollapsed) Alignment.CenterHorizontally else Alignment.Start
                    ) {
                        SidebarNavItem(
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            label = "Courses",
                            selected = currentRoute == Screen.Home.route || currentRoute.startsWith("workspace/"),
                            collapsed = isSidebarCollapsed,
                            onClick = { navigateTopLevel(Screen.Home.route) }
                        )
                        SidebarNavItem(
                            icon = Icons.AutoMirrored.Filled.Assignment,
                            label = "Exam Prep",
                            selected = currentRoute.startsWith("mock_tests") ||
                                currentRoute.startsWith("take_mock_test") ||
                                currentRoute.startsWith("mock_test_result"),
                            collapsed = isSidebarCollapsed,
                            onClick = { navigateTopLevel(Screen.MockTestList.createRoute("")) }
                        )
                        SidebarNavItem(
                            icon = Icons.Default.Code,
                            label = "Code Prep",
                            selected = currentRoute.startsWith("code_prep"),
                            collapsed = isSidebarCollapsed,
                            onClick = { navigateTopLevel(ROUTE_CODE_PREP_HUB) }
                        )
                        SidebarNavItem(
                            icon = Icons.Default.CalendarMonth,
                            label = "Study Plan",
                            selected = currentRoute == Screen.ExamPlan.route,
                            collapsed = isSidebarCollapsed,
                            onClick = { navigateTopLevel(Screen.ExamPlan.route) }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(spacing.sm))

                    if (isSidebarCollapsed) {
                        DesktopHoverIconButton(
                            icon = Icons.Default.Contrast,
                            contentDescription = "Cycle Appearance (${themeMode.name.lowercase().replace('_', ' ')})",
                            onClick = {
                                val allModes = DesktopThemeMode.entries
                                val nextIdx = (allModes.indexOf(themeMode) + 1) % allModes.size
                                onSelectThemeMode(allModes[nextIdx])
                            },
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                    } else {
                        SectionHeader(
                            title = "Appearance",
                            modifier = Modifier.padding(horizontal = spacing.xs)
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        DesktopThemeSwitcher(
                            currentMode = themeMode,
                            onSelectMode = onSelectThemeMode
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.sm))

                    SidebarNavItem(
                        icon = Icons.Default.Settings,
                        label = "Settings",
                        selected = currentRoute == Screen.Settings.route,
                        collapsed = isSidebarCollapsed,
                        onClick = { navigateTopLevel(Screen.Settings.route) }
                    )
                }

                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.border.copy(alpha = 0.65f)))
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) },
                exitTransition = { if (reducedMotion) ExitTransition.None else fadeOut(tween(110)) },
                popEnterTransition = { if (reducedMotion) EnterTransition.None else fadeIn(tween(140)) },
                popExitTransition = { if (reducedMotion) ExitTransition.None else fadeOut(tween(110)) }
            ) {
                composable(Screen.Home.route) {
                    DesktopHomeScreen(
                        onNavigateToWizard = { navController.navigate(Screen.Wizard.route) },
                        onNavigateToWorkspace = { pathId, chapterId ->
                            navController.navigate(Screen.Workspace.createRoute(pathId, chapterId))
                        },
                        onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                        onNavigateToMockTests = { pathId ->
                            navController.navigate(Screen.MockTestList.createRoute(pathId))
                        },
                        onNavigateToStudyPlan = { navigateTopLevel(Screen.ExamPlan.route) },
                        onResumeMockTest = { testId ->
                            navController.navigate(Screen.TakeMockTest.createRoute(testId))
                        },
                        onResumeCodePrep = { setId ->
                            navController.navigate("code_prep_session/$setId")
                        },
                        recentPaths = allPaths,
                        recentMockTests = allTests,
                        recentCodePrepSets = allCodePrepSets
                    )
                }

                composable(Screen.Wizard.route) {
                    DesktopWizardScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onCourseCreated = { pathId ->
                            navController.navigate(Screen.Workspace.createRoute(pathId)) {
                                popUpTo(Screen.Home.route)
                            }
                        }
                    )
                }

                composable(
                    route = Screen.Workspace.route,
                    arguments = listOf(
                        navArgument("pathId") { type = NavType.StringType },
                        navArgument("chapterId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    val pathId = backStackEntry.arguments?.getString("pathId").orEmpty()
                    val chapterId = backStackEntry.arguments?.getString("chapterId")
                    DesktopWorkspaceScreen(
                        pathId = pathId,
                        initialChapterId = chapterId,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToMockTests = {
                            navController.navigate(Screen.MockTestList.createRoute(pathId))
                        }
                    )
                }

                composable(
                    route = Screen.MockTestList.route,
                    arguments = listOf(navArgument("pathId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val pathId = backStackEntry.arguments?.getString("pathId").orEmpty()
                    DesktopMockTestListScreen(
                        pathId = pathId,
                        onNavigateBack = if (pathId.isNotBlank()) ({ navController.popBackStack() }) else null,
                        onTakeTest = { testId ->
                            navController.navigate(Screen.TakeMockTest.createRoute(testId))
                        },
                        onViewResult = { testId ->
                            navController.navigate(Screen.MockTestResult.createRoute(testId))
                        }
                    )
                }

                composable(ROUTE_GLOBAL_MOCK_TESTS) {
                    DesktopMockTestListScreen(
                        pathId = "",
                        onNavigateBack = null,
                        onTakeTest = { testId ->
                            navController.navigate(Screen.TakeMockTest.createRoute(testId))
                        },
                        onViewResult = { testId ->
                            navController.navigate(Screen.MockTestResult.createRoute(testId))
                        }
                    )
                }

                composable(
                    route = Screen.TakeMockTest.route,
                    arguments = listOf(navArgument("testId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val testId = backStackEntry.arguments?.getString("testId").orEmpty()
                    DesktopTakeMockTestScreen(
                        testId = testId,
                        onNavigateBack = { navController.popBackStack() },
                        onTestSubmitted = { completedTestId ->
                            navController.navigate(Screen.MockTestResult.createRoute(completedTestId)) {
                                popUpTo(Screen.TakeMockTest.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(
                    route = Screen.MockTestResult.route,
                    arguments = listOf(navArgument("testId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val testId = backStackEntry.arguments?.getString("testId").orEmpty()
                    DesktopMockTestResultScreen(
                        testId = testId,
                        onNavigateBack = { navController.popBackStack() },
                        onRetakeTest = { retakeId ->
                            navController.navigate(Screen.TakeMockTest.createRoute(retakeId)) {
                                popUpTo(Screen.MockTestResult.route) { inclusive = true }
                            }
                        }
                    )
                }

                composable(Screen.Settings.route) {
                    DesktopSettingsScreen(
                        currentThemeMode = themeMode,
                        onSelectThemeMode = onSelectThemeMode,
                        onNavigateBack = { navigateTopLevel(Screen.Home.route) }
                    )
                }

                composable(Screen.ExamPlan.route) {
                    DesktopExamPlanScreen(
                        onNavigateBack = { navigateTopLevel(Screen.Home.route) },
                        onOpenWorkspace = { pathId, chapterId ->
                            navController.navigate(Screen.Workspace.createRoute(pathId, chapterId))
                        },
                        onOpenMockTests = { pathId ->
                            navController.navigate(Screen.MockTestList.createRoute(pathId))
                        }
                    )
                }

                composable(ROUTE_CODE_PREP_HUB) {
                    DesktopCodePrepHubScreen(
                        onStartOrResumeSession = { setId ->
                            navController.navigate("code_prep_session/$setId")
                        },
                        onViewResults = { setId ->
                            navController.navigate("code_prep_result/$setId")
                        }
                    )
                }

                composable(
                    route = ROUTE_CODE_PREP_SESSION,
                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val setId = backStackEntry.arguments?.getString("setId").orEmpty()
                    DesktopCodePrepPlaygroundScreen(
                        setId = setId,
                        onNavigateBack = { navController.popBackStack() },
                        onSessionFinished = { completedId ->
                            navController.navigate("code_prep_result/$completedId") {
                                popUpTo(ROUTE_CODE_PREP_SESSION) { inclusive = true }
                            }
                        }
                    )
                }

                composable(
                    route = ROUTE_CODE_PREP_RESULT,
                    arguments = listOf(navArgument("setId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val setId = backStackEntry.arguments?.getString("setId").orEmpty()
                    DesktopCodePrepResultScreen(
                        setId = setId,
                        onNavigateBack = { navController.popBackStack() },
                        onReopenPlayground = { targetId ->
                            navController.navigate("code_prep_session/$targetId") {
                                popUpTo(ROUTE_CODE_PREP_RESULT) { inclusive = true }
                            }
                        }
                    )
                }
            }

            if (layoutController.isWindowFullscreen && !isExamRoute) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = spacing.xs, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xxs)
                    ) {
                        AppIconButton(
                            icon = Icons.Default.Minimize,
                            contentDescription = "Minimize Window",
                            tint = colors.textMuted,
                            onClick = layoutController.onMinimizeWindow
                        )
                        AppButton(
                            text = "Exit Full Screen",
                            onClick = { layoutController.onSetWindowFullscreen(false) },
                            leadingIcon = Icons.Default.FullscreenExit,
                            variant = AppButtonVariant.OUTLINED,
                            compactHeight = true
                        )
                    }
                }
            }
            if (showCommandPalette) {
                val baseActions = buildBaseCommandPaletteActions(
                    onNewCourse = { navigateTopLevel(Screen.Wizard.route) },
                    onOpenCourses = { navigateTopLevel(Screen.Home.route) },
                    onOpenExams = { navigateTopLevel(Screen.MockTestList.createRoute("")) },
                    onOpenCodePrep = { navigateTopLevel(ROUTE_CODE_PREP_HUB) },
                    onOpenStudyPlan = { navigateTopLevel(Screen.ExamPlan.route) },
                    onOpenSettings = { navigateTopLevel(Screen.Settings.route) },
                    onCycleTheme = {
                        val allModes = DesktopThemeMode.entries
                        val nextIdx = (allModes.indexOf(themeMode) + 1) % allModes.size
                        onSelectThemeMode(allModes[nextIdx])
                    }
                )
                val dynamicEntries = remember(allPaths, allTests, allCodePrepSets, baseActions) {
                    baseActions +
                        allPaths.map { path ->
                            val sp = path.studyPath
                            org.opened.desktop.ui.components.CommandPaletteEntry(
                                id = "path_${sp.id}",
                                title = sp.title,
                                subtitle = sp.topic,
                                badge = "Course",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                onExecute = { navController.navigate(Screen.Workspace.createRoute(sp.id, null)) }
                            )
                        } +
                        allTests.map { test ->
                            org.opened.desktop.ui.components.CommandPaletteEntry(
                                id = "test_${test.id}",
                                title = test.title,
                                subtitle = test.targetExamName.ifBlank { test.examCategory.name },
                                badge = if (test.status == org.opened.app.core.database.entity.MockTestStatus.COMPLETED) "Results" else "Exam",
                                icon = Icons.AutoMirrored.Filled.Assignment,
                                onExecute = {
                                    if (test.status == org.opened.app.core.database.entity.MockTestStatus.COMPLETED) {
                                        navController.navigate(Screen.MockTestResult.createRoute(test.id))
                                    } else {
                                        navController.navigate(Screen.TakeMockTest.createRoute(test.id))
                                    }
                                }
                            )
                        } +
                        allCodePrepSets.map { set ->
                            org.opened.desktop.ui.components.CommandPaletteEntry(
                                id = "cp_${set.id}",
                                title = set.title,
                                subtitle = "${set.language} • ${set.totalQuestions} Qs",
                                badge = "Code Prep",
                                icon = Icons.Default.Code,
                                onExecute = { navController.navigate("code_prep_session/${set.id}") }
                            )
                        }
                }
                DesktopCommandPaletteDialog(
                    entries = dynamicEntries,
                    onDismiss = { showCommandPalette = false }
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    collapsed: Boolean = false,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val bg = when {
        selected -> colors.primarySoft
        isHovered -> colors.surfaceHover
        else -> Color.Transparent
    }
    val border = when {
        isFocused -> BorderStroke(1.5.dp, colors.primary)
        selected -> BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
        else -> null
    }

    if (collapsed) {
        DesktopTooltipBox(tooltip = label) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    ),
                shape = MaterialTheme.shapes.small,
                color = bg,
                border = border
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) colors.primary else colors.textMuted,
                        modifier = Modifier.size(AppTheme.sizes.iconMd)
                    )
                }
            }
        }
        return
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.sizes.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.primary else colors.textMuted,
                modifier = Modifier.size(AppTheme.sizes.iconMd)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.primary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                AppBadge(
                    text = badgeCount.toString(),
                    color = colors.onPrimary,
                    containerColor = colors.primary
                )
            }
        }
    }
}
