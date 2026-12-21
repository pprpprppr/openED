package org.opened.app.core.datastore

import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.AiProviderModels

data class UserPreferences(
    val selectedProvider: String = AiProvider.GEMINI.id,
    val selectedModel: String = DEFAULT_MODEL,
    val selectionMode: String = "auto",
    val customBaseUrl: String = DEFAULT_CUSTOM_BASE_URL,
    val customSystemInstructions: String = "",
    val autoBackupEnabled: Boolean = true,
    val lastBackupTimestamp: Long = 0L,
    val backupAccountEmail: String? = null,
    val backupDriveFileId: String? = null,
    // Phase 8: Accessibility & Localization
    val learningLanguage: String = DEFAULT_LEARNING_LANGUAGE,
    val bilingualTerminologyEnabled: Boolean = false,
    val highContrastEnabled: Boolean = false,
    val reducedMotionEnabled: Boolean = false,
    // Phase 9: Multi-Device Sync Provider
    val syncProviderId: String = DEFAULT_SYNC_PROVIDER,
    val webDavServerUrl: String = "",
    val webDavUsername: String = "",
    val linkedBackupUri: String? = null,
    // Mock Test / AI Output Token Override (0 = Auto/Model Default)
    val maxOutputTokensOverride: Int = 0,
    // UI Density ("compact" default, or "comfortable")
    val uiDensity: String = DEFAULT_UI_DENSITY,
    // Theme & Borderless + Desktop Reading / Exam Layout
    val themePreset: String = DEFAULT_THEME_PRESET,
    val borderlessEnabled: Boolean = false,
    val readerWidthPreset: String = DEFAULT_READER_WIDTH,
    val readerFontScale: Float = DEFAULT_FONT_SCALE,
    val examWidthPreset: String = DEFAULT_EXAM_WIDTH,
    val examFontScale: Float = DEFAULT_FONT_SCALE,
    val examDefaultFullscreen: Boolean = false,
    val codePrepFontScale: Float = DEFAULT_FONT_SCALE,
    val monthlyBudgetUsd: Double = 0.0,
    val sm2ReviewStateJson: String = "{}"
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val DEFAULT_CUSTOM_BASE_URL = "http://localhost:11434/v1"
        val SUPPORTED_MODELS = AiProviderModels.GEMINI_MODELS
        const val DEFAULT_LEARNING_LANGUAGE = "English"
        const val DEFAULT_SYNC_PROVIDER = "LOCAL"
        const val DEFAULT_UI_DENSITY = "compact"
        const val DEFAULT_THEME_PRESET = "system"
        const val DEFAULT_READER_WIDTH = "balanced"
        const val DEFAULT_EXAM_WIDTH = "balanced"
        const val DEFAULT_FONT_SCALE = 1.0f
        val SUPPORTED_LANGUAGES = listOf("English", "Spanish", "French", "German", "Mandarin", "Hindi", "Arabic", "Portuguese", "Japanese")
        val SUPPORTED_SYNC_PROVIDERS = listOf("LOCAL", "GOOGLE_DRIVE", "WEBDAV")
        const val DEFAULT_SYSTEM_INSTRUCTIONS =
            "You are openED, an expert mentor who writes self-study courses. Match the style to the subject: for technical and engineering topics write like a senior practitioner's handbook or official documentation, not an essay. Be direct and concrete. Explain clearly, prefer working examples, diagrams and real-world usage over abstract discussion, and never pad. Respect the learner's level and do not re-teach what they already know."
    }
}
