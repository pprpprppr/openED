package org.opened.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.opened.app.core.ai.provider.AiCapabilityRegistry
import org.opened.app.core.ai.provider.AiCompletionResponse
import org.opened.app.core.ai.provider.AiTaskType
import org.opened.app.core.ai.provider.AiUsageAttribution
import org.opened.app.core.ai.provider.ConnectionTestResult
import org.opened.app.core.ai.provider.ModelSelectionMode
import org.opened.app.core.ai.provider.ProviderDiagnostics
import org.opened.app.core.database.entity.AiUsageFeature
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

    private fun defaultAttributionForTaskType(taskType: AiTaskType): AiUsageAttribution {
        val feature = when (taskType) {
            AiTaskType.CURRICULUM_SYNTHESIS -> AiUsageFeature.SYLLABUS
            AiTaskType.CHAPTER_LESSON -> AiUsageFeature.CHAPTER
            AiTaskType.FLASHCARDS_QUIZ -> AiUsageFeature.MASTERY
            AiTaskType.REFINEMENT_QA -> AiUsageFeature.REFINE_QA
            AiTaskType.GENERAL -> AiUsageFeature.GENERAL
        }
        return AiUsageAttribution(feature = feature)
    }

    suspend fun generateContentDetailed(
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false,
        taskType: AiTaskType = AiTaskType.GENERAL
    ): AiCompletionResponse {
        val attribution = currentCoroutineContext()[AiUsageAttribution] ?: defaultAttributionForTaskType(taskType)
        return withContext(Dispatchers.IO + attribution) {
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
    }

    fun streamGenerateContent(
        systemInstruction: String,
        prompt: String,
        taskType: AiTaskType = AiTaskType.CHAPTER_LESSON
    ): Flow<String> = flow {
        val startTime = System.currentTimeMillis()
        val attribution = currentCoroutineContext()[AiUsageAttribution] ?: defaultAttributionForTaskType(taskType)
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
        val capabilities = adapter.getCapabilities(effectiveModel)
        var emittedChars = 0
        try {
            adapter.streamGenerateContent(
                model = effectiveModel,
                systemInstruction = systemInstruction,
                prompt = prompt
            ).collect { chunk ->
                emittedChars += chunk.length
                emit(chunk)
            }
            if (emittedChars > 0) {
                capabilityRegistry.tokenUsageTracker.recordUsage(
                    providerId = provider.id,
                    modelId = effectiveModel,
                    inputTokens = ((prompt.length + systemInstruction.length) / 4).coerceAtLeast(1),
                    outputTokens = (emittedChars / 4).coerceAtLeast(1),
                    costPerMillionInput = capabilities.inputCostPerMillion,
                    costPerMillionOutput = capabilities.outputCostPerMillion,
                    latencyMs = System.currentTimeMillis() - startTime,
                    featureType = attribution.feature.name,
                    testId = attribution.testId,
                    pathId = attribution.pathId,
                    isEstimatedTokens = true
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            if (emittedChars > 0) {
                capabilityRegistry.tokenUsageTracker.recordUsage(
                    providerId = provider.id,
                    modelId = effectiveModel,
                    inputTokens = ((prompt.length + systemInstruction.length) / 4).coerceAtLeast(1),
                    outputTokens = (emittedChars / 4).coerceAtLeast(1),
                    costPerMillionInput = capabilities.inputCostPerMillion,
                    costPerMillionOutput = capabilities.outputCostPerMillion,
                    latencyMs = System.currentTimeMillis() - startTime,
                    featureType = attribution.feature.name,
                    testId = attribution.testId,
                    pathId = attribution.pathId,
                    isEstimatedTokens = true
                )
            }
            throw e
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
