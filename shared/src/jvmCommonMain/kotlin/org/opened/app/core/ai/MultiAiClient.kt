package org.opened.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.AiCompletionResponse
import org.opened.app.core.ai.provider.AiTaskType
import org.opened.app.core.ai.provider.ConnectionTestResult
import org.opened.app.core.ai.provider.ModelSelectionMode
import org.opened.app.core.ai.provider.ProviderDiagnostics
import org.opened.app.core.platform.ApiKeyStore
import org.opened.app.core.platform.UserPreferencesStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MultiAiClient @Inject constructor(
    val capabilityRegistry: AiCapabilityRegistry,
    private val secureApiKeyStorage: ApiKeyStore,
    private val preferencesRepository: UserPreferencesStore
) {

    data class ActiveGenerationTarget(
        val provider: AiProvider,
        val model: String,
        val maxOutputTokens: Int
    )

    suspend fun resolveActiveGenerationTarget(
        taskType: AiTaskType = AiTaskType.GENERAL
    ): ActiveGenerationTarget {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val provider = AiProvider.fromId(prefs.selectedProvider)
        val selectionMode = ModelSelectionMode.fromId(prefs.selectionMode)

        val rawSavedModel = secureApiKeyStorage.getModelForProvider(provider).ifBlank {
            prefs.selectedModel.ifBlank { provider.defaultModel }
        }

        val effectiveModel = capabilityRegistry.resolveModel(
            provider = provider,
            mode = selectionMode,
            userSelectedModel = rawSavedModel,
            taskType = taskType
        )

        val effectiveMaxOutputTokens = resolveEffectiveMaxOutputTokens(
            provider = provider,
            model = effectiveModel,
            userOverrideMaxOutputTokens = prefs.maxOutputTokensOverride
        )

        return ActiveGenerationTarget(
            provider = provider,
            model = effectiveModel,
            maxOutputTokens = effectiveMaxOutputTokens
        )
    }

    fun resolveEffectiveMaxOutputTokens(
        provider: AiProvider,
        model: String,
        userOverrideMaxOutputTokens: Int = 0
    ): Int {
        val reportedOrDefault = try {
            capabilityRegistry.getCapabilities(provider, model).maxOutputTokens
        } catch (_: Exception) {
            MockTestBatchPlanner.defaultMaxOutputTokensFor(provider, model)
        }
        return MockTestBatchPlanner.resolveMaxOutputTokens(
            provider = provider,
            model = model,
            reportedMaxOutputTokens = reportedOrDefault,
            userOverrideMaxOutputTokens = userOverrideMaxOutputTokens
        )
    }

    suspend fun generateContent(
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false,
        taskType: AiTaskType = AiTaskType.GENERAL
    ): String = generateContentDetailed(systemInstruction, prompt, isJson, taskType).text

    suspend fun generateContentDetailed(
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false,
        taskType: AiTaskType = AiTaskType.GENERAL
    ): AiCompletionResponse = withContext(Dispatchers.IO) {
        val target = resolveActiveGenerationTarget(taskType)
        val adapter = capabilityRegistry.getAdapter(target.provider)
        adapter.generateContentDetailed(
            model = target.model,
            systemInstruction = systemInstruction,
            prompt = prompt,
            isJson = isJson,
            maxOutputTokens = target.maxOutputTokens
        )
    }

    fun streamGenerateContent(
        systemInstruction: String,
        prompt: String,
        taskType: AiTaskType = AiTaskType.CHAPTER_LESSON
    ): Flow<String> = flow {
        val prefs = preferencesRepository.userPreferencesFlow.first()
        val provider = AiProvider.fromId(prefs.selectedProvider)
        val selectionMode = ModelSelectionMode.fromId(prefs.selectionMode)

        val rawSavedModel = secureApiKeyStorage.getModelForProvider(provider).ifBlank {
            prefs.selectedModel.ifBlank { provider.defaultModel }
        }

        val effectiveModel = capabilityRegistry.resolveModel(
            provider = provider,
            mode = selectionMode,
            userSelectedModel = rawSavedModel,
            taskType = taskType
        )

        val adapter = capabilityRegistry.getAdapter(provider)
        adapter.streamGenerateContent(
            model = effectiveModel,
            systemInstruction = systemInstruction,
            prompt = prompt
        ).collect { chunk ->
            emit(chunk)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Tests connection and credentials for the specified provider.
     */
    suspend fun testConnection(provider: AiProvider): ConnectionTestResult {
        return capabilityRegistry.testConnection(provider)
    }

    /**
     * Fetches live available models from the provider's API.
     */
    suspend fun fetchLiveModels(provider: AiProvider): Result<List<String>> {
        return capabilityRegistry.fetchLiveModels(provider)
    }

    /**
     * Retrieves token usage and error diagnostics across all provider calls.
     */
    fun getDiagnostics(): ProviderDiagnostics {
        return capabilityRegistry.tokenUsageTracker.getDiagnostics()
    }
}
