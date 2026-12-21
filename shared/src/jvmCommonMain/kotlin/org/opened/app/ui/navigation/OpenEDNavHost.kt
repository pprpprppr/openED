package org.opened.app.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import org.opened.app.ui.codeprep.CodePrepHubScreen
import org.opened.app.ui.codeprep.CodePrepPlaygroundScreen
import org.opened.app.ui.codeprep.CodePrepResultScreen
import org.opened.app.ui.home.HomeScreen
import org.opened.app.ui.mocktest.MockTestListScreen
import org.opened.app.ui.mocktest.MockTestResultScreen
import org.opened.app.ui.mocktest.TakeMockTestScreen
import org.opened.app.ui.plan.ExamPlanScreen
import org.opened.app.ui.settings.SettingsScreen
import org.opened.app.ui.theme.LocalReducedMotion
import org.opened.app.ui.wizard.DiagnosticWizardScreen
import org.opened.app.ui.workspace.CourseWorkspaceScreen

@Composable
fun OpenEDNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier,
        enterTransition = { if (reducedMotion) EnterTransition.None else fadeIn(tween(160)) },
        exitTransition = { if (reducedMotion) ExitTransition.None else fadeOut(tween(120)) },
        popEnterTransition = { if (reducedMotion) EnterTransition.None else fadeIn(tween(150)) },
        popExitTransition = { if (reducedMotion) ExitTransition.None else fadeOut(tween(120)) }
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                onNavigateToWizard = { navController.navigate(Screen.Wizard.route) },
                onNavigateToWorkspace = { pathId, chapterId ->
                    navController.navigate(Screen.Workspace.createRoute(pathId, chapterId))
                },
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToMockTests = { pathId ->
                    navController.navigate(Screen.MockTestList.createRoute(pathId))
                },
                onTakeMockTest = { testId ->
                    navController.navigate(Screen.TakeMockTest.createRoute(testId))
                },
                onViewMockTestResult = { testId ->
                    navController.navigate(Screen.MockTestResult.createRoute(testId))
                },
                onStartCodePrepSession = { setId ->
                    navController.navigate(Screen.CodePrepSession.createRoute(setId))
                },
                onViewCodePrepResult = { setId ->
                    navController.navigate(Screen.CodePrepResult.createRoute(setId))
                }
            )
        }

        composable(Screen.Wizard.route) {
            DiagnosticWizardScreen(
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
            CourseWorkspaceScreen(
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
            MockTestListScreen(
                pathId = pathId,
                onNavigateBack = { navController.popBackStack() },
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
            TakeMockTestScreen(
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
            MockTestResultScreen(
                testId = testId,
                onNavigateBack = { navController.popBackStack() },
                onRetakeTest = { retakeTestId ->
                    navController.navigate(Screen.TakeMockTest.createRoute(retakeTestId)) {
                        popUpTo(Screen.MockTestResult.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.ExamPlan.route) {
            ExamPlanScreen(
                isTab = false,
                onNavigateBack = { navController.popBackStack() },
                onOpenWorkspace = { pathId, chapterId ->
                    navController.navigate(Screen.Workspace.createRoute(pathId, chapterId))
                },
                onOpenMockTests = { pathId ->
                    navController.navigate(Screen.MockTestList.createRoute(pathId))
                }
            )
        }

        composable(Screen.CodePrepHub.route) {
            CodePrepHubScreen(
                isTab = false,
                onNavigateBack = { navController.popBackStack() },
                onStartOrResumeSession = { setId ->
                    navController.navigate(Screen.CodePrepSession.createRoute(setId))
                },
                onViewResults = { setId ->
                    navController.navigate(Screen.CodePrepResult.createRoute(setId))
                }
            )
        }

        composable(
            route = Screen.CodePrepSession.route,
            arguments = listOf(navArgument("setId") { type = NavType.StringType })
        ) { backStackEntry ->
            val setId = backStackEntry.arguments?.getString("setId").orEmpty()
            CodePrepPlaygroundScreen(
                setId = setId,
                onNavigateBack = { navController.popBackStack() },
                onSessionFinished = { completedId ->
                    navController.navigate(Screen.CodePrepResult.createRoute(completedId)) {
                        popUpTo(Screen.CodePrepSession.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.CodePrepResult.route,
            arguments = listOf(navArgument("setId") { type = NavType.StringType })
        ) { backStackEntry ->
            val setId = backStackEntry.arguments?.getString("setId").orEmpty()
            CodePrepResultScreen(
                setId = setId,
                onNavigateBack = { navController.popBackStack() },
                onReopenPlayground = { targetId ->
                    navController.navigate(Screen.CodePrepSession.createRoute(targetId)) {
                        popUpTo(Screen.CodePrepResult.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
