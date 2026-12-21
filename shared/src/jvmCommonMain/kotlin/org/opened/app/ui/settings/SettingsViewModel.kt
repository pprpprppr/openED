package org.opened.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opened.app.core.ai.AiLearningEngine
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.ai.AiProviderModels
import org.opened.app.core.ai.MockTestBatchPlanner
import org.opened.app.core.ai.MultiAiClient
import org.opened.app.core.ai.formatUserFriendlyAiError
import org.opened.app.core.ai.provider.AiCostAggregator
import org.opened.app.core.ai.provider.AiTaskType
import org.opened.app.core.ai.provider.ModelSelectionMode
import org.opened.app.core.datastore.UserPreferences
import org.opened.app.core.drive.SyncConflictResolution
import org.opened.app.core.platform.ApiKeyStorageHelper
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.PlatformBackupGateway
import org.opened.app.core.platform.UserPreferencesStore
import org.opened.app.core.sync.SyncManager
import org.opened.app.core.sync.SyncResult
import org.opened.app.domain.repository.OpenEDRepository
import org.opened.app.ui.theme.AppDensity
import org.opened.app.ui.theme.AppThemePreset
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

class SettingsViewModel @Inject constructor(
    private val apiKeyStorage: ApiKeyStore,
    private val preferencesRepository: UserPreferencesStore,
    private val backupGateway: PlatformBackupGateway,
    private val multiAiClient: MultiAiClient,
    private val syncManager: SyncManager,
    private val aiLearningEngine: AiLearningEngine,
    private val repository: OpenEDRepository
) : ViewModel() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is kotlinx.coroutines.CancellationException) return@CoroutineExceptionHandler
        _uiState.update {
            it.copy(
                isBusy = false,
                isSyncingModels = false,
                errorMessage = throwable.localizedMessage ?: "An unexpected error occurred in Settings."
            )
        }
    }

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadPreferences()
        checkKeyAndAuth()
        observeTokenUsage()
    }

    private fun observeTokenUsage() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            combine(
                repository.getAllAiUsageLogsFlow(),
                repository.getAllMockTestsFlow()
            ) { logs, tests ->
                val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
                val monthlySpend = logs.filter { it.timestamp >= thirtyDaysAgo }.sumOf { it.estimatedCostUsd }
                Triple(
                    AiCostAggregator.aggregate(logs, tests.associateBy { it.id }),
                    multiAiClient.getDiagnostics(),
                    monthlySpend
                )
            }.catch { _ -> }.collectLatest { (summary, diag, monthlySpend) ->
                _uiState.update {
                    it.copy(
                        tokenCostSummary = summary,
                        providerDiagnostics = diag,
                        monthlySpendUsd = monthlySpend
                    )
                }
            }
        }
    }

    fun clearTokenUsageLogs() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            repository.clearAiUsageLogs()
            multiAiClient.capabilityRegistry.tokenUsageTracker.clear()
            _uiState.update {
                it.copy(
                    tokenCostSummary = AiCostAggregator.aggregate(emptyList()),
                    monthlySpendUsd = 0.0,
                    providerDiagnostics = multiAiClient.getDiagnostics(),
                    statusMessage = "Cleared token & cost history."
                )
            }
        }
    }

    fun setMonthlyBudgetUsd(budgetUsd: Double) {
        val sanitized = budgetUsd.coerceAtLeast(0.0)
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setMonthlyBudgetUsd(sanitized)
            _uiState.update {
                it.copy(
                    monthlyBudgetUsd = sanitized,
                    statusMessage = if (sanitized > 0.0) "Monthly API budget set to $${String.format(java.util.Locale.US, "%.2f", sanitized)}." else "Monthly API budget alert disabled."
                )
            }
        }
    }

    fun checkKeyAndAuth() {
        try {
            val email = backupGateway.getLastSignedInEmail()
            val isAuth = backupGateway.isAuthorizedWithDrive()

            _uiState.update {
                it.copy(
                    googleAccountEmail = email,
                    isAuthorizedWithDrive = isAuth
                )
            }
        } catch (_: Exception) {}
    }

    fun getAppDataDirectoryPath(): String = backupGateway.getAppDataDirectoryPath()

    private fun loadPreferences() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.userPreferencesFlow
                .catch { e ->
                    _uiState.update { it.copy(errorMessage = e.localizedMessage) }
                }
                .collectLatest { prefs ->
                    val provider = AiProvider.fromId(prefs.selectedProvider)
                    val currentKey = apiKeyStorage.getApiKeyForProvider(provider).orEmpty()
                    val hasKey = apiKeyStorage.hasApiKeyForProvider(provider)
                    val rawModel = apiKeyStorage.getModelForProvider(provider).ifBlank {
                        prefs.selectedModel.ifBlank { provider.defaultModel }
                    }
                    val currentModel = if (provider == AiProvider.GEMINI && ApiKeyStorageHelper.isDeprecatedGeminiModel(rawModel)) {
                        val migrated = "gemini-3.8-flash"
                        apiKeyStorage.saveModelForProvider(AiProvider.GEMINI, migrated)
                        preferencesRepository.setSelectedModel(migrated)
                        migrated
                    } else {
                        rawModel
                    }
                    if (provider == AiProvider.GEMINI && ApiKeyStorageHelper.isDeprecatedGeminiModel(prefs.selectedModel)) {
                        preferencesRepository.setSelectedModel("gemini-3.8-flash")
                    }
                    val presets = AiProviderModels.getModelsForProvider(provider)

                    val selectionMode = ModelSelectionMode.fromId(prefs.selectionMode)
                    val resolvedQuizModel = multiAiClient.capabilityRegistry.resolveModel(
                        provider = provider,
                        mode = selectionMode,
                        userSelectedModel = currentModel,
                        taskType = AiTaskType.FLASHCARDS_QUIZ
                    )
                    val effectiveMaxTokens = multiAiClient.resolveEffectiveMaxOutputTokens(
                        provider = provider,
                        model = resolvedQuizModel,
                        userOverrideMaxOutputTokens = prefs.maxOutputTokensOverride
                    )

                    _uiState.update {
                        it.copy(
                            selectedProvider = provider,
                            apiKey = currentKey,
                            hasApiKey = hasKey,
                            customBaseUrl = apiKeyStorage.getCustomBaseUrl(),
                            selectedModel = currentModel,
                            selectionMode = selectionMode,
                            availableModels = if (presets.isNotEmpty()) presets else it.availableModels,
                            customSystemInstructions = prefs.customSystemInstructions,
                            systemInstructions = if (prefs.customSystemInstructions.isNotBlank()) {
                                prefs.customSystemInstructions
                            } else {
                                UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS
                            },
                            autoBackupEnabled = prefs.autoBackupEnabled,
                            lastBackupTimestamp = prefs.lastBackupTimestamp,
                            googleAccountEmail = prefs.backupAccountEmail,
                            learningLanguage = prefs.learningLanguage,
                            bilingualTerminologyEnabled = prefs.bilingualTerminologyEnabled,
                            highContrastEnabled = prefs.highContrastEnabled,
                            reducedMotionEnabled = prefs.reducedMotionEnabled,
                            uiDensity = AppDensity.fromId(prefs.uiDensity),
                            themePreset = AppThemePreset.fromId(prefs.themePreset),
                            borderlessEnabled = prefs.borderlessEnabled,
                            syncProviderId = prefs.syncProviderId,
                            webDavServerUrl = prefs.webDavServerUrl,
                            webDavUsername = prefs.webDavUsername,
                            linkedBackupUri = prefs.linkedBackupUri,
                            maxOutputTokensOverride = prefs.maxOutputTokensOverride,
                            effectiveModelMaxOutputTokens = effectiveMaxTokens,
                            monthlyBudgetUsd = prefs.monthlyBudgetUsd
                        )
                    }
                }
        }
    }

    fun selectProvider(provider: AiProvider) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setSelectedProvider(provider.id)
                val currentKey = apiKeyStorage.getApiKeyForProvider(provider).orEmpty()
                val hasKey = apiKeyStorage.hasApiKeyForProvider(provider)
                val savedModel = apiKeyStorage.getModelForProvider(provider).ifBlank { provider.defaultModel }
                val presets = AiProviderModels.getModelsForProvider(provider)
                preferencesRepository.setSelectedModel(savedModel)

                _uiState.update {
                    it.copy(
                        selectedProvider = provider,
                        apiKey = currentKey,
                        hasApiKey = hasKey,
                        availableModels = presets,
                        selectedModel = savedModel,
                        customModelInput = ""
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun setApiKeyInput(key: String) {
        _uiState.update { it.copy(apiKey = key) }
    }

    fun saveApiKey() {
        val provider = _uiState.value.selectedProvider
        val key = _uiState.value.apiKey.trim()
        if (key.isNotBlank()) {
            viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
                try {
                    apiKeyStorage.saveApiKeyForProvider(provider, key)
                    _uiState.update {
                        it.copy(
                            hasApiKey = true,
                            statusMessage = "${provider.displayName} API key securely saved in Android Keystore."
                        )
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to save key.") }
                }
            }
        }
    }

    fun clearApiKey() {
        val provider = _uiState.value.selectedProvider
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                apiKeyStorage.clearApiKeyForProvider(provider)
                _uiState.update {
                    it.copy(
                        apiKey = "",
                        hasApiKey = false,
                        statusMessage = "${provider.displayName} API Key cleared."
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to clear key.") }
            }
        }
    }

    fun selectCustomPreset(presetUrl: String) {
        val sanitized = ApiKeyStorageHelper.sanitizeCustomBaseUrl(presetUrl)
        _uiState.update { it.copy(customBaseUrl = sanitized) }
        apiKeyStorage.saveCustomBaseUrl(sanitized)
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setCustomBaseUrl(sanitized)
            _uiState.update { it.copy(statusMessage = "Custom API endpoint set to $sanitized") }
        }
    }

    fun setCustomBaseUrlInput(url: String) {
        _uiState.update { it.copy(customBaseUrl = url) }
    }

    fun saveCustomBaseUrl() {
        val raw = _uiState.value.customBaseUrl.trim()
        val sanitized = ApiKeyStorageHelper.sanitizeCustomBaseUrl(raw)
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomBaseUrl(sanitized)
                apiKeyStorage.saveCustomBaseUrl(sanitized)
                _uiState.update {
                    it.copy(
                        customBaseUrl = sanitized,
                        statusMessage = "Custom API endpoint saved."
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatUserFriendlyAiError(e.localizedMessage ?: "Failed to save endpoint.")) }
            }
        }
    }

    fun selectModel(model: String) {
        val cleanModel = model.trim()
        if (cleanModel.isBlank()) return
        val provider = _uiState.value.selectedProvider

        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setSelectedModel(cleanModel)
                apiKeyStorage.saveModelForProvider(provider, cleanModel)
                preferencesRepository.setSelectionMode(org.opened.app.core.ai.provider.ModelSelectionMode.MANUAL.id)
                _uiState.update {
                    val updatedModels = if (cleanModel !in it.availableModels) {
                        listOf(cleanModel) + it.availableModels
                    } else {
                        it.availableModels
                    }
                    val updatedMaxTokens = multiAiClient.resolveEffectiveMaxOutputTokens(
                        provider = provider,
                        model = cleanModel,
                        userOverrideMaxOutputTokens = _uiState.value.maxOutputTokensOverride
                    )
                    it.copy(
                        selectedModel = cleanModel,
                        availableModels = updatedModels,
                        selectionMode = org.opened.app.core.ai.provider.ModelSelectionMode.MANUAL,
                        effectiveModelMaxOutputTokens = updatedMaxTokens,
                        statusMessage = "Active model set to '$cleanModel' (Manual mode)"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to select model.") }
            }
        }
    }

    fun setCustomModelInput(model: String) {
        _uiState.update { it.copy(customModelInput = model) }
    }

    fun applyCustomModel() {
        val model = _uiState.value.customModelInput.trim()
        if (model.isNotBlank()) {
            selectModel(model)
            _uiState.update { it.copy(statusMessage = "Active model set to '$model'") }
        }
    }

    fun syncLiveModels() {
        val provider = _uiState.value.selectedProvider
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isSyncingModels = true, errorMessage = null) }
            multiAiClient.fetchLiveModels(provider)
                .onSuccess { liveModels ->
                    val filteredLiveModels = if (provider == AiProvider.GEMINI) {
                        liveModels.filterNot { ApiKeyStorageHelper.isDeprecatedGeminiModel(it) }
                    } else {
                        liveModels
                    }
                    val presets = AiProviderModels.getModelsForProvider(provider)
                    val combined = (filteredLiveModels + presets).distinct().filter { it.isNotBlank() }
                    val updatedMaxTokens = multiAiClient.resolveEffectiveMaxOutputTokens(
                        provider = provider,
                        model = _uiState.value.selectedModel,
                        userOverrideMaxOutputTokens = _uiState.value.maxOutputTokensOverride
                    )
                    _uiState.update {
                        it.copy(
                            isSyncingModels = false,
                            availableModels = combined,
                            effectiveModelMaxOutputTokens = updatedMaxTokens,
                            statusMessage = "Synced ${filteredLiveModels.size} live models from ${provider.displayName} API!"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSyncingModels = false,
                            errorMessage = formatUserFriendlyAiError(error.localizedMessage ?: "Failed to sync models from API.")
                        )
                    }
                }
        }
    }

    fun selectSelectionMode(mode: org.opened.app.core.ai.provider.ModelSelectionMode) {
        val provider = _uiState.value.selectedProvider
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setSelectionMode(mode.id)
                var updatedModel = _uiState.value.selectedModel
                if (provider == AiProvider.GEMINI) {
                    val targetModel = when (mode) {
                        org.opened.app.core.ai.provider.ModelSelectionMode.AUTO,
                        org.opened.app.core.ai.provider.ModelSelectionMode.BALANCED -> "gemini-3.8-flash"
                        org.opened.app.core.ai.provider.ModelSelectionMode.QUALITY -> "gemini-3.8-flash"
                        org.opened.app.core.ai.provider.ModelSelectionMode.ECONOMY -> "gemini-3.5-flash-lite"
                        org.opened.app.core.ai.provider.ModelSelectionMode.MANUAL -> updatedModel
                    }
                    updatedModel = targetModel
                    preferencesRepository.setSelectedModel(targetModel)
                    apiKeyStorage.saveModelForProvider(provider, targetModel)
                }
                val resolvedModel = multiAiClient.capabilityRegistry.resolveModel(
                    provider = provider,
                    mode = mode,
                    userSelectedModel = updatedModel,
                    taskType = AiTaskType.FLASHCARDS_QUIZ
                )
                val updatedMaxTokens = multiAiClient.resolveEffectiveMaxOutputTokens(
                    provider = provider,
                    model = resolvedModel,
                    userOverrideMaxOutputTokens = _uiState.value.maxOutputTokensOverride
                )
                _uiState.update {
                    it.copy(
                        selectionMode = mode,
                        selectedModel = updatedModel,
                        effectiveModelMaxOutputTokens = updatedMaxTokens,
                        statusMessage = "AI selection mode set to ${mode.displayName}"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = formatUserFriendlyAiError(e.localizedMessage ?: "Failed to set mode.")) }
            }
        }
    }

    fun testConnection() {
        val provider = _uiState.value.selectedProvider
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = multiAiClient.testConnection(provider)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestResult = if (result.isSuccess) {
                        "Connected (${result.latencyMs}ms, ${result.availableModelsCount} models)"
                    } else {
                        "Failed: ${result.error ?: result.message}"
                    },
                    statusMessage = if (result.isSuccess) result.message else null,
                    errorMessage = if (!result.isSuccess) formatUserFriendlyAiError(result.error ?: result.message) else null
                )
            }
        }
    }

    fun setCustomSystemInstructions(instructions: String) {
        _uiState.update { it.copy(customSystemInstructions = instructions) }
    }

    fun toggleCustomTemplate(templateText: String) {
        val snippet = templateText.trim()
        val current = _uiState.value.customSystemInstructions.trim()
        val isPresent = current.contains(snippet, ignoreCase = true)
        val updated = if (isPresent) {
            current.replace(snippet, "")
                .lines()
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
                .trim()
        } else {
            if (current.isBlank()) {
                snippet
            } else {
                "$current\n\n$snippet"
            }
        }

        _uiState.update {
            it.copy(
                customSystemInstructions = updated,
                statusMessage = if (isPresent) "Template removed." else "Template applied & saved."
            )
        }

        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomSystemInstructions(updated)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun saveCustomSystemInstructions() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomSystemInstructions(_uiState.value.customSystemInstructions)
                _uiState.update { it.copy(statusMessage = "Custom instructions saved successfully.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun clearCustomSystemInstructions() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomSystemInstructions("")
                _uiState.update {
                    it.copy(
                        customSystemInstructions = "",
                        statusMessage = "Custom instructions cleared."
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun toggleCustomInstructionsExpanded() {
        _uiState.update { it.copy(isCustomInstructionsExpanded = !it.isCustomInstructionsExpanded) }
    }

    fun setMaxOutputTokensOverride(rawTokens: Int) {
        val sanitized = if (rawTokens <= 0) 0 else rawTokens.coerceIn(
            MockTestBatchPlanner.MIN_OVERRIDE_TOKENS,
            MockTestBatchPlanner.MAX_OVERRIDE_TOKENS
        )
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setMaxOutputTokensOverride(sanitized)
                val updatedEffective = multiAiClient.resolveEffectiveMaxOutputTokens(
                    provider = _uiState.value.selectedProvider,
                    model = _uiState.value.selectedModel,
                    userOverrideMaxOutputTokens = sanitized
                )
                _uiState.update {
                    it.copy(
                        maxOutputTokensOverride = sanitized,
                        effectiveModelMaxOutputTokens = updatedEffective,
                        statusMessage = if (sanitized == 0) {
                            "Max output tokens reset to Auto (model default: $updatedEffective)."
                        } else {
                            "Max output tokens overridden to $sanitized."
                        }
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to update token limit.") }
            }
        }
    }

    fun openGeneratePromptDialog(initialNotes: String = "") {
        val defaultNotes = if (initialNotes.isNotBlank()) {
            initialNotes
        } else {
            _uiState.value.customSystemInstructions
        }
        _uiState.update {
            it.copy(
                showGeneratePromptDialog = true,
                promptIdeaDraft = defaultNotes,
                generatedPromptPreview = null,
                promptGenerationError = null
            )
        }
    }

    fun closeGeneratePromptDialog() {
        _uiState.update {
            it.copy(
                showGeneratePromptDialog = false,
                isGeneratingPrompt = false,
                generatedPromptPreview = null,
                promptGenerationError = null
            )
        }
    }

    fun setPromptIdeaDraft(draft: String) {
        _uiState.update { it.copy(promptIdeaDraft = draft) }
    }

    fun generateSystemInstructionPrompt() {
        val draft = _uiState.value.promptIdeaDraft.trim()
        val targetSubject = "Universal Polymath Mentor"
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isGeneratingPrompt = true, promptGenerationError = null) }
            val effectiveNotes = if (draft.isNotBlank()) {
                draft
            } else {
                "Be a patient, clear, and rigorous mentor across academic disciplines who uses active recall, practical analogies, and step-by-step examples."
            }
            val result = aiLearningEngine.generateSystemInstruction(
                userNotes = effectiveNotes,
                targetSubject = targetSubject
            )
            result.onSuccess { generatedText ->
                _uiState.update {
                    it.copy(
                        isGeneratingPrompt = false,
                        generatedPromptPreview = generatedText
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGeneratingPrompt = false,
                        promptGenerationError = formatUserFriendlyAiError(err.localizedMessage ?: "Failed to generate prompt.")
                    )
                }
            }
        }
    }

    fun applyGeneratedPrompt() {
        val generated = _uiState.value.generatedPromptPreview
        if (!generated.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    customSystemInstructions = generated,
                    showGeneratePromptDialog = false,
                    generatedPromptPreview = null,
                    statusMessage = "AI prompt applied to Custom Instructions! Saved successfully."
                )
            }
            viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
                try {
                    preferencesRepository.setCustomSystemInstructions(generated)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = e.localizedMessage) }
                }
            }
        }
    }

    fun setSystemInstructions(instructions: String) {
        _uiState.update { it.copy(systemInstructions = instructions) }
    }

    fun saveSystemInstructions() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomSystemInstructions(_uiState.value.systemInstructions)
                _uiState.update { it.copy(statusMessage = "System instructions saved.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun applySystemInstructionPreset(presetInstructions: String) {
        _uiState.update { it.copy(systemInstructions = presetInstructions) }
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setCustomSystemInstructions(presetInstructions)
                _uiState.update { it.copy(statusMessage = "Preset persona applied & saved.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun resetSystemInstructions() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                val defaultInstructions = UserPreferences.DEFAULT_SYSTEM_INSTRUCTIONS
                preferencesRepository.setCustomSystemInstructions(defaultInstructions)
                _uiState.update {
                    it.copy(
                        systemInstructions = defaultInstructions,
                        statusMessage = "Reset to default instructions."
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun toggleAutoBackup(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setAutoBackupEnabled(enabled)
                if (enabled) {
                    backupGateway.schedulePeriodicBackup()
                } else {
                    backupGateway.cancelPeriodicBackup()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun onGoogleAccountConnected(email: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                preferencesRepository.setBackupAccountEmail(email)
                checkKeyAndAuth()
                _uiState.update {
                    it.copy(statusMessage = "Connected to Google Drive as $email")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Sign in failed.") }
            }
        }
    }

    fun onGoogleSignInError(statusCode: Int, message: String?) {
        _uiState.update {
            it.copy(
                isBusy = false,
                statusMessage = "Direct Google Drive file backup via 'Backup Now' is ready to use! (Background OAuth auto-sync requires registering your build's SHA-1 fingerprint in Google Cloud Console)."
            )
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            try {
                backupGateway.signOutGoogle()
                checkKeyAndAuth()
                _uiState.update { it.copy(statusMessage = "Signed out from Google Drive.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.localizedMessage) }
            }
        }
    }

    fun syncWithActiveProvider() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = syncManager.synchronize()
            when (result) {
                is SyncResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = result.message,
                            lastBackupTimestamp = result.timestamp
                        )
                    }
                }
                is SyncResult.ConflictResolved -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = result.message
                        )
                    }
                }
                is SyncResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = formatUserFriendlyAiError(result.reason)
                        )
                    }
                }
            }
        }
    }

    fun backupToGoogleDrive() {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = backupGateway.uploadBackupToDrive()
            result.fold(
                onSuccess = { _ ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Successfully uploaded backup to Google Drive!"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = formatUserFriendlyAiError(error.localizedMessage ?: "Backup failed.")
                        )
                    }
                }
            )
        }
    }

    fun restoreFromGoogleDrive(resolution: SyncConflictResolution) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = backupGateway.restoreBackupFromDrive(resolution)
            result.fold(
                onSuccess = {
                    val modeLabel = if (resolution == SyncConflictResolution.OVERWRITE_LOCAL) "overwritten" else "merged"
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "Knowledge Base successfully restored and $modeLabel!"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = formatUserFriendlyAiError(error.localizedMessage ?: "Restore failed.")
                        )
                    }
                }
            )
        }
    }

    fun setLinkedBackupUri(uriString: String?) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setLinkedBackupUri(uriString)
            _uiState.update { it.copy(linkedBackupUri = uriString) }
        }
    }

    fun backupToLinkedUri(uriString: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            try {
                val result = backupGateway.backupToLinkedUri(uriString)
                result.fold(
                    onSuccess = {
                        val now = System.currentTimeMillis()
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                lastBackupTimestamp = now,
                                statusMessage = "Backup successfully saved to linked Google Drive / storage file!"
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = formatUserFriendlyAiError(error.localizedMessage ?: "Failed to write to linked backup file.")
                            )
                        }
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = formatUserFriendlyAiError(e.localizedMessage ?: "Failed to write to linked backup file.")
                    )
                }
            }
        }
    }

    fun backupToStream(outputStream: OutputStream) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            try {
                val zipBytes = backupGateway.createBackupZipBytes()
                outputStream.use { it.write(zipBytes) }
                val now = System.currentTimeMillis()
                preferencesRepository.setLastBackupTimestamp(now)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        lastBackupTimestamp = now,
                        statusMessage = "Backup successfully saved to selected storage!"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = formatUserFriendlyAiError(e.localizedMessage ?: "Failed to save backup to storage.")
                    )
                }
            }
        }
    }

    fun restoreFromStream(inputStream: InputStream, resolution: SyncConflictResolution) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            try {
                val zipBytes = inputStream.use { it.readBytes() }
                backupGateway.restoreFromZipBytes(zipBytes, resolution)
                val modeLabel = if (resolution == SyncConflictResolution.OVERWRITE_LOCAL) "overwritten" else "merged"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Knowledge Base successfully restored and $modeLabel!"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = formatUserFriendlyAiError(e.localizedMessage ?: "Failed to restore backup from selected file.")
                    )
                }
            }
        }
    }

    fun backupToFile(file: File) {
        backupToStream(file.outputStream())
    }

    fun restoreFromFile(file: File, resolution: SyncConflictResolution) {
        restoreFromStream(file.inputStream(), resolution)
    }

    suspend fun getExportZipBytes(): ByteArray = withContext(Dispatchers.IO) {
        backupGateway.createBackupZipBytes()
    }

    suspend fun importZipBytes(bytes: ByteArray, resolution: SyncConflictResolution) = withContext(Dispatchers.IO) {
        backupGateway.restoreFromZipBytes(bytes, resolution)
        _uiState.update { it.copy(statusMessage = "Imported backup successfully.") }
    }

    fun setLearningLanguage(language: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setLearningLanguage(language)
            _uiState.update { it.copy(learningLanguage = language) }
        }
    }

    fun setBilingualTerminologyEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setBilingualTerminologyEnabled(enabled)
            _uiState.update { it.copy(bilingualTerminologyEnabled = enabled) }
        }
    }

    fun setHighContrastEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setHighContrastEnabled(enabled)
            _uiState.update { it.copy(highContrastEnabled = enabled) }
        }
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setReducedMotionEnabled(enabled)
            _uiState.update { it.copy(reducedMotionEnabled = enabled) }
        }
    }

    fun setUiDensity(density: AppDensity) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setUiDensity(density.id)
            _uiState.update { it.copy(uiDensity = density) }
        }
    }

    fun setThemePreset(preset: AppThemePreset) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setThemePreset(preset.id)
            preferencesRepository.setBorderlessEnabled(preset.isBorderlessDefault)
            _uiState.update {
                it.copy(
                    themePreset = preset,
                    borderlessEnabled = preset.isBorderlessDefault
                )
            }
        }
    }

    fun setBorderlessEnabled(enabled: Boolean) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setBorderlessEnabled(enabled)
            _uiState.update { it.copy(borderlessEnabled = enabled) }
        }
    }

    fun setSyncProviderId(providerId: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setSyncProviderId(providerId)
            _uiState.update { it.copy(syncProviderId = providerId) }
        }
    }

    fun setWebDavConfig(url: String, username: String) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            preferencesRepository.setWebDavConfig(url, username)
            _uiState.update { it.copy(webDavServerUrl = url, webDavUsername = username) }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun exportObsidianVault(onResult: (File) -> Unit) {
        viewModelScope.launch(exceptionHandler + Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { backupGateway.exportObsidianVault() }
                .onSuccess { file ->
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Obsidian Vault exported.") }
                    withContext(Dispatchers.Main) { onResult(file) }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Export failed.") }
                }
        }
    }
}
