package org.opened.app.ui.navigation

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Wizard : Screen("wizard")
    object Settings : Screen("settings")
    object ExamPlan : Screen("exam_plan")
    object CodePrepHub : Screen("code_prep")

    object CodePrepSession : Screen("code_prep_session/{setId}") {
        fun createRoute(setId: String): String = "code_prep_session/$setId"
    }

    object CodePrepResult : Screen("code_prep_result/{setId}") {
        fun createRoute(setId: String): String = "code_prep_result/$setId"
    }

    object MockTestList : Screen("mock_tests/{pathId}") {
        fun createRoute(pathId: String): String = "mock_tests/$pathId"
    }

    object TakeMockTest : Screen("take_mock_test/{testId}") {
        fun createRoute(testId: String): String = "take_mock_test/$testId"
    }

    object MockTestResult : Screen("mock_test_result/{testId}") {
        fun createRoute(testId: String): String = "mock_test_result/$testId"
    }

    object Workspace : Screen("workspace/{pathId}?chapterId={chapterId}") {
        fun createRoute(pathId: String, chapterId: String? = null): String {
            return if (chapterId != null) {
                "workspace/$pathId?chapterId=$chapterId"
            } else {
                "workspace/$pathId"
            }
        }
    }
}
