package org.opened.app.ui.settings

import androidx.compose.runtime.Immutable
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.AiProviderModels
import org.opened.app.core.ai.provider.ModelSelectionMode
import org.opened.app.core.ai.provider.ProviderDiagnostics
import org.opened.app.core.ai.provider.TokenCostSummary
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppThemePreset

@Immutable
data class SettingsUiState(
    val selectedProvider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val hasApiKey: Boolean = false,
    val customBaseUrl: String = UserPreferences.DEFAULT_CUSTOM_BASE_URL,
    val selectedModel: String = UserPreferences.DEFAULT_MODEL,
    val selectionMode: ModelSelectionMode = ModelSelectionMode.AUTO,
    val availableModels: List<String> = AiProviderModels.GEMINI_MODELS,
    val isSyncingModels: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestResult: String? = null,
    val customModelInput: String = "",
    val customSystemInstructions: String = "",
    val isCustomInstructionsExpanded: Boolean = false,
    val showGeneratePromptDialog: Boolean = false,
    val isGeneratingPrompt: Boolean = false,
    val promptIdeaDraft: String = "",
    val generatedPromptPreview: String? = null,
    val promptGenerationError: String? = null,
    val systemInstructions: String = UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS,
    val autoBackupEnabled: Boolean = true,
    val lastBackupTimestamp: Long = 0L,
    val googleAccountEmail: String? = null,
    val isAuthorizedWithDrive: Boolean = false,
    // Phase 8: Accessibility & Localization
    val learningLanguage: String = UserPreferences.DEFAULT_LEARNING_LANGUAGE,
    val bilingualTerminologyEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false,
    val reducedMotionEnabled: Boolean = false,
    val uiDensity: AppDensity = AppDensity.COMPACT,
    val themePreset: AppThemePreset = AppThemePreset.SYSTEM,
    val borderlessEnabled: Boolean = false,
    // Phase 9: Sync Architecture
    val syncProviderId: String = UserPreferences.DEFAULT_SYNC_PROVIDER,
    val webDavServerUrl: String = "",
    val webDavUsername: String = "",
    val linkedBackupUri: String? = null,
    val maxOutputTokensOverride: Int = 0,
    val effectiveModelMaxOutputTokens: Int = org.opened.app.core.ai.MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS,
    val tokenCostSummary: TokenCostSummary = TokenCostSummary(),
    val monthlyBudgetUsd: Double = 0.0,
    val monthlySpendUsd: Double = 0.0,
    val providerDiagnostics: ProviderDiagnostics? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val isDriveAuthorized: Boolean get() = isAuthorizedWithDrive
    val hasLinkedBackupFile: Boolean get() = !linkedBackupUri.isNullOrBlank()
}
