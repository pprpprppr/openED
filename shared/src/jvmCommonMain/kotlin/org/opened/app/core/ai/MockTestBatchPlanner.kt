package org.opened.app.core.ai

import kotlin.math.min

/**
 * Plans mock test batch sizes dynamically around provider/model output-token limits
 * so large tests (50-300 questions) avoid mid-JSON truncation.
 */
object MockTestBatchPlanner {

    const val DEFAULT_MAX_OUTPUT_TOKENS = 8192
    const val MIN_OVERRIDE_TOKENS = 1024
    const val MAX_OVERRIDE_TOKENS = 131_072
    const val TOKENS_PER_QUESTION = 300
    const val USABLE_OUTPUT_RATIO = 0.60
    const val MIN_BATCH_SIZE = 5
    const val MAX_BATCH_SIZE = 20
    const val MAX_QUESTIONS_PER_TEST = 300
    const val DEFAULT_CONCURRENCY_SEQUENTIAL = 1
    const val DEFAULT_CONCURRENCY_PARALLEL = 2

    data class BatchPlan(
        val batchSizes: List<Int>,
        val maxBatchSize: Int,
        val effectiveMaxOutputTokens: Int,
        val recommendedConcurrency: Int = DEFAULT_CONCURRENCY_SEQUENTIAL
    ) {
        val estimatedCalls: Int get() = batchSizes.size
    }

    /**
     * Defaults batch concurrency to 1 for Gemini free tier and Custom/Ollama endpoints
     * to avoid RPM bursts and local queue saturation, allowing 2 concurrent calls for
     * OpenAI, Anthropic, and paid-tier Gemini.
     */
    fun recommendedConcurrency(
        provider: AiProvider,
        model: String = "",
        isGeminiFreeTier: Boolean = true
    ): Int {
        return when (provider) {
            AiProvider.CUSTOM -> DEFAULT_CONCURRENCY_SEQUENTIAL
            AiProvider.GEMINI -> if (isGeminiFreeTier) DEFAULT_CONCURRENCY_SEQUENTIAL else DEFAULT_CONCURRENCY_PARALLEL
            AiProvider.OPENAI, AiProvider.CLAUDE -> DEFAULT_CONCURRENCY_PARALLEL
        }.coerceIn(DEFAULT_CONCURRENCY_SEQUENTIAL, DEFAULT_CONCURRENCY_PARALLEL)
    }

    private val OPEN_AI_REASONING_REGEX = Regex("""(^|[/:_-])o[134]($|[-_])""")

    /**
     * Returns true for OpenAI o-series reasoning models that require `max_completion_tokens`
     * instead of `max_tokens`.
     */
    fun isOpenAiReasoningModel(model: String): Boolean {
        val normalized = model.trim().lowercase()
        if (normalized.isBlank()) return false
        return OPEN_AI_REASONING_REGEX.containsMatchIn(normalized)
    }

    /**
     * Conservative default output token limits for known models.
     * Unknown models always fall back to [DEFAULT_MAX_OUTPUT_TOKENS] (8192).
     */
    fun defaultMaxOutputTokensFor(provider: AiProvider, model: String): Int {
        val m = model.trim().lowercase()
        if (m.isBlank()) return DEFAULT_MAX_OUTPUT_TOKENS

        return when (provider) {
            AiProvider.GEMINI -> when {
                m.contains("gemini-3") || m.contains("gemini-2.5") -> 65_536
                else -> DEFAULT_MAX_OUTPUT_TOKENS
            }
            AiProvider.CLAUDE -> when {
                m.contains("claude-sonnet-4") ||
                    m.contains("claude-opus-4") ||
                    m.contains("claude-haiku-4") ||
                    m.contains("claude-3-7") -> 16_384
                m.contains("claude-3-5") -> 8192
                m.contains("claude-3-opus") ||
                    m.contains("claude-3-sonnet") ||
                    m.contains("claude-3-haiku") -> 4096
                else -> DEFAULT_MAX_OUTPUT_TOKENS
            }
            AiProvider.OPENAI -> when {
                isOpenAiReasoningModel(m) -> 32_768
                m.contains("gpt-4.1") -> 32_768
                m.contains("gpt-4o") -> 16_384
                m.contains("gpt-4-turbo") || m.contains("gpt-3.5") -> 4096
                else -> DEFAULT_MAX_OUTPUT_TOKENS
            }
            AiProvider.CUSTOM -> DEFAULT_MAX_OUTPUT_TOKENS
        }
    }

    /**
     * Resolves the effective max output token limit with priority:
     * 1. Explicit Settings override (> 0)
     * 2. Provider-reported live limit (e.g. OpenRouter `max_completion_tokens`, Gemini `outputTokenLimit`)
     * 3. Conservative model default / safe fallback (8192)
     */
    fun resolveMaxOutputTokens(
        provider: AiProvider,
        model: String,
        reportedMaxOutputTokens: Int? = null,
        userOverrideMaxOutputTokens: Int = 0
    ): Int {
        if (userOverrideMaxOutputTokens > 0) {
            return userOverrideMaxOutputTokens.coerceIn(MIN_OVERRIDE_TOKENS, MAX_OVERRIDE_TOKENS)
        }
        if (reportedMaxOutputTokens != null && reportedMaxOutputTokens > 0) {
            return reportedMaxOutputTokens.coerceAtLeast(MIN_OVERRIDE_TOKENS)
        }
        return defaultMaxOutputTokensFor(provider, model)
    }

    /**
     * Computes max questions per batch using ~300 output tokens/question,
     * keeping 40% headroom (60% usable budget), clamped to [MIN_BATCH_SIZE..MAX_BATCH_SIZE].
     */
    fun maxBatchSizeForOutputTokens(maxOutputTokens: Int): Int {
        val safeBudget = maxOutputTokens.coerceAtLeast(MIN_OVERRIDE_TOKENS)
        val rawCapacity = ((safeBudget * USABLE_OUTPUT_RATIO) / TOKENS_PER_QUESTION).toInt()
        return rawCapacity.coerceIn(MIN_BATCH_SIZE, MAX_BATCH_SIZE)
    }

    /**
     * Splits [totalQuestions] (clamped to [1..MAX_QUESTIONS_PER_TEST]) into batches sized
     * safely for [maxOutputTokens].
     */
    fun planBatches(
        totalQuestions: Int,
        maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
        concurrency: Int = DEFAULT_CONCURRENCY_SEQUENTIAL
    ): BatchPlan {
        val effectiveTokens = maxOutputTokens.coerceAtLeast(MIN_OVERRIDE_TOKENS)
        val maxBatch = maxBatchSizeForOutputTokens(effectiveTokens)
        val boundedConcurrency = concurrency.coerceIn(DEFAULT_CONCURRENCY_SEQUENTIAL, DEFAULT_CONCURRENCY_PARALLEL)
        if (totalQuestions <= 0) {
            return BatchPlan(emptyList(), maxBatch, effectiveTokens, boundedConcurrency)
        }
        val clampedTotal = totalQuestions.coerceAtMost(MAX_QUESTIONS_PER_TEST)
        val batches = mutableListOf<Int>()
        var remaining = clampedTotal
        while (remaining > 0) {
            val next = min(maxBatch, remaining)
            batches.add(next)
            remaining -= next
        }
        return BatchPlan(
            batchSizes = batches,
            maxBatchSize = maxBatch,
            effectiveMaxOutputTokens = effectiveTokens,
            recommendedConcurrency = boundedConcurrency
        )
    }
}
