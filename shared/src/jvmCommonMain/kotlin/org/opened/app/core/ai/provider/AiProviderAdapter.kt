package org.opened.app.core.ai.provider

import kotlinx.coroutines.flow.Flow
import org.opened.app.core.ai.AiProvider

/**
 * Completion result carrying generated text and provider termination metadata.
 */
data class AiCompletionResponse(
    val text: String,
    val finishReason: String? = null,
    val wasTruncated: Boolean = isTruncatedStopReason(finishReason),
    val inputTokens: Int? = null,
    val outputTokens: Int? = null
) {
    companion object {
        fun isTruncatedStopReason(reason: String?): Boolean {
            val normalized = reason?.trim()?.lowercase().orEmpty()
            return normalized == "max_tokens" ||
                normalized == "length" ||
                normalized == "max_output_tokens"
        }
    }
}

/**
 * Universal adapter interface for AI providers in openED.
 * Encapsulates provider-specific HTTP headers, payloads, SSE streaming,
 * connection diagnostics, and model capabilities.
 */
interface AiProviderAdapter {
    val provider: AiProvider

    /**
     * Executes a non-streaming completion request.
     */
    suspend fun generateContent(
        model: String,
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false
    ): String

    /**
     * Executes a non-streaming completion request with an optional explicit output-token cap.
     */
    suspend fun generateContentWithMaxTokens(
        model: String,
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false,
        maxOutputTokens: Int? = null
    ): String = generateContent(model, systemInstruction, prompt, isJson)

    /**
     * Executes a non-streaming completion request and returns text + finish reason metadata.
     */
    suspend fun generateContentDetailed(
        model: String,
        systemInstruction: String,
        prompt: String,
        isJson: Boolean = false,
        maxOutputTokens: Int? = null
    ): AiCompletionResponse = AiCompletionResponse(
        text = generateContentWithMaxTokens(model, systemInstruction, prompt, isJson, maxOutputTokens)
    )

    /**
     * Executes a streaming SSE completion request.
     */
    fun streamGenerateContent(
        model: String,
        systemInstruction: String,
        prompt: String
    ): Flow<String>

    /**
     * Tests connectivity to the provider endpoint and validates credentials.
     */
    suspend fun testConnection(): ConnectionTestResult

    /**
     * Fetches live available models from the provider's remote/local catalog.
     */
    suspend fun fetchLiveModels(): Result<List<String>>

    /**
     * Returns known capabilities for a specific model ID under this provider.
     */
    fun getCapabilities(model: String): ModelCapability
}
