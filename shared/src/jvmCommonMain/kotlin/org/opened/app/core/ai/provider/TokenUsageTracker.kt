package org.opened.app.core.ai.provider

import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.withContext
import org.opened.app.core.ai.AiProvider
import org.opened.app.core.database.entity.AiUsageFeature
import org.opened.app.core.database.entity.AiUsageLogEntity
import org.opened.app.core.database.entity.MockTestEntity
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext

object AiUsageContextHolder {
    private val local = ThreadLocal<AiUsageAttribution?>()

    fun get(): AiUsageAttribution? = local.get()

    fun set(value: AiUsageAttribution?) {
        if (value == null) {
            local.remove()
        } else {
            local.set(value)
        }
    }
}

/**
 * Propagates AI feature/test/course attribution across coroutine thread switches (Dispatchers.IO, async, flows).
 */
data class AiUsageAttribution(
    val feature: AiUsageFeature,
    val testId: String? = null,
    val pathId: String? = null
) : ThreadContextElement<AiUsageAttribution?> {
    companion object Key : CoroutineContext.Key<AiUsageAttribution>

    override val key: CoroutineContext.Key<AiUsageAttribution> get() = Key

    override fun updateThreadContext(context: CoroutineContext): AiUsageAttribution? {
        val previous = AiUsageContextHolder.get()
        AiUsageContextHolder.set(this)
        return previous
    }

    override fun restoreThreadContext(context: CoroutineContext, oldState: AiUsageAttribution?) {
        AiUsageContextHolder.set(oldState)
    }
}

suspend inline fun <T> withAiUsageAttribution(
    feature: AiUsageFeature,
    testId: String? = null,
    pathId: String? = null,
    crossinline block: suspend () -> T
): T = withContext(AiUsageAttribution(feature = feature, testId = testId, pathId = pathId)) {
    block()
}

data class TokenUsageRecord(
    val providerId: String,
    val modelId: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val estimatedCostUsd: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val featureType: String = AiUsageFeature.GENERAL.name,
    val testId: String? = null,
    val pathId: String? = null,
    val isEstimatedTokens: Boolean = false
)

data class ProviderDiagnostics(
    val totalRequests: Int,
    val successfulRequests: Int,
    val failedRequests: Int,
    val totalInputTokens: Long,
    val totalOutputTokens: Long,
    val totalEstimatedCostUsd: Double,
    val lastLatencyMs: Long,
    val rateLimitCount: Int
)

data class ProviderCostBreakdown(
    val providerId: String,
    val providerName: String,
    val requests: Int,
    val inputTokens: Long,
    val outputTokens: Long,
    val estimatedCostUsd: Double
) {
    val totalTokens: Long get() = inputTokens + outputTokens
}

data class FeatureCostBreakdown(
    val feature: AiUsageFeature,
    val requests: Int,
    val inputTokens: Long,
    val outputTokens: Long,
    val estimatedCostUsd: Double
) {
    val totalTokens: Long get() = inputTokens + outputTokens
}

data class TestCostBreakdown(
    val testId: String,
    val testTitle: String,
    val requests: Int,
    val inputTokens: Long,
    val outputTokens: Long,
    val estimatedCostUsd: Double,
    val lastUsedAt: Long
) {
    val totalTokens: Long get() = inputTokens + outputTokens
}

data class TokenCostSummary(
    val totalRequests: Int = 0,
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val totalEstimatedCostUsd: Double = 0.0,
    val byProvider: List<ProviderCostBreakdown> = emptyList(),
    val byFeature: List<FeatureCostBreakdown> = emptyList(),
    val byTest: List<TestCostBreakdown> = emptyList()
) {
    val totalTokens: Long get() = totalInputTokens + totalOutputTokens
}

object AiCostAggregator {
    fun aggregate(
        logs: List<AiUsageLogEntity>,
        testsById: Map<String, MockTestEntity> = emptyMap()
    ): TokenCostSummary {
        if (logs.isEmpty()) return TokenCostSummary()

        var totalIn = 0L
        var totalOut = 0L
        var totalCost = 0.0

        val byProviderMap = linkedMapOf<String, MutableList<AiUsageLogEntity>>()
        val byFeatureMap = linkedMapOf<AiUsageFeature, MutableList<AiUsageLogEntity>>()
        val byTestMap = linkedMapOf<String, MutableList<AiUsageLogEntity>>()

        for (log in logs) {
            totalIn += log.inputTokens.toLong().coerceAtLeast(0L)
            totalOut += log.outputTokens.toLong().coerceAtLeast(0L)
            totalCost += log.estimatedCostUsd.coerceAtLeast(0.0)

            byProviderMap.getOrPut(log.providerId) { mutableListOf() }.add(log)
            val feature = AiUsageFeature.fromId(log.featureType)
            byFeatureMap.getOrPut(feature) { mutableListOf() }.add(log)
            val tid = log.testId?.takeIf { it.isNotBlank() }
            if (tid != null) {
                byTestMap.getOrPut(tid) { mutableListOf() }.add(log)
            }
        }

        val byProvider = byProviderMap.map { (providerId, entries) ->
            val providerName = AiProvider.entries.firstOrNull { it.id.equals(providerId, ignoreCase = true) }?.displayName
                ?: providerId.uppercase(Locale.US)
            ProviderCostBreakdown(
                providerId = providerId,
                providerName = providerName,
                requests = entries.size,
                inputTokens = entries.sumOf { it.inputTokens.toLong() },
                outputTokens = entries.sumOf { it.outputTokens.toLong() },
                estimatedCostUsd = entries.sumOf { it.estimatedCostUsd }
            )
        }.sortedWith(compareByDescending<ProviderCostBreakdown> { it.estimatedCostUsd }.thenByDescending { it.totalTokens })

        val byFeature = byFeatureMap.map { (feature, entries) ->
            FeatureCostBreakdown(
                feature = feature,
                requests = entries.size,
                inputTokens = entries.sumOf { it.inputTokens.toLong() },
                outputTokens = entries.sumOf { it.outputTokens.toLong() },
                estimatedCostUsd = entries.sumOf { it.estimatedCostUsd }
            )
        }.sortedWith(compareByDescending<FeatureCostBreakdown> { it.estimatedCostUsd }.thenByDescending { it.totalTokens })

        val byTest = byTestMap.map { (testId, entries) ->
            val testTitle = testsById[testId]?.title ?: "Mock Exam (${testId.take(6)})"
            TestCostBreakdown(
                testId = testId,
                testTitle = testTitle,
                requests = entries.size,
                inputTokens = entries.sumOf { it.inputTokens.toLong() },
                outputTokens = entries.sumOf { it.outputTokens.toLong() },
                estimatedCostUsd = entries.sumOf { it.estimatedCostUsd },
                lastUsedAt = entries.maxOfOrNull { it.timestamp } ?: 0L
            )
        }.sortedWith(compareByDescending<TestCostBreakdown> { it.lastUsedAt }.thenByDescending { it.estimatedCostUsd })

        return TokenCostSummary(
            totalRequests = logs.size,
            totalInputTokens = totalIn,
            totalOutputTokens = totalOut,
            totalEstimatedCostUsd = totalCost,
            byProvider = byProvider,
            byFeature = byFeature,
            byTest = byTest
        )
    }

    fun formatUsd(costUsd: Double): String {
        val safe = costUsd.coerceAtLeast(0.0)
        return when {
            safe == 0.0 -> "$0.00"
            safe < 0.0001 -> "<$0.0001"
            safe < 0.01 -> String.format(Locale.US, "$%.4f", safe)
            else -> String.format(Locale.US, "$%.3f", safe)
        }
    }

    fun formatTokens(tokens: Long): String {
        val safe = tokens.coerceAtLeast(0L)
        return when {
            safe >= 1_000_000L -> String.format(Locale.US, "%.2fM", safe / 1_000_000.0)
            safe >= 1_000L -> String.format(Locale.US, "%.1fK", safe / 1_000.0)
            else -> safe.toString()
        }
    }
}

@Singleton
class TokenUsageTracker @Inject constructor() {
    private val records = ConcurrentLinkedQueue<TokenUsageRecord>()
    private val totalRequests = AtomicInteger(0)
    private val successfulRequests = AtomicInteger(0)
    private val failedRequests = AtomicInteger(0)
    private val rateLimitHits = AtomicInteger(0)
    private val lastLatency = AtomicLong(0L)
    private val persistenceListener = AtomicReference<((AiUsageLogEntity) -> Unit)?>(null)

    // User-configurable monthly budget in USD (0.0 means unlimited)
    @Volatile
    var monthlyBudgetUsd: Double = 0.0

    fun setPersistenceListener(listener: ((AiUsageLogEntity) -> Unit)?) {
        persistenceListener.set(listener)
    }

    fun recordUsage(
        providerId: String,
        modelId: String,
        inputTokens: Int,
        outputTokens: Int,
        costPerMillionInput: Double = 0.0,
        costPerMillionOutput: Double = 0.0,
        latencyMs: Long = 0L,
        featureType: String? = null,
        testId: String? = null,
        pathId: String? = null,
        isEstimatedTokens: Boolean = false
    ) {
        val safeIn = inputTokens.coerceAtLeast(0)
        val safeOut = outputTokens.coerceAtLeast(0)
        val cost = (safeIn.toDouble() / 1_000_000.0 * costPerMillionInput) +
                (safeOut.toDouble() / 1_000_000.0 * costPerMillionOutput)

        val ctxAttr = AiUsageContextHolder.get()
        val resolvedFeature = featureType ?: ctxAttr?.feature?.name ?: AiUsageFeature.GENERAL.name
        val resolvedTestId = testId ?: ctxAttr?.testId
        val resolvedPathId = pathId ?: ctxAttr?.pathId
        val now = System.currentTimeMillis()

        val record = TokenUsageRecord(
            providerId = providerId,
            modelId = modelId,
            inputTokens = safeIn,
            outputTokens = safeOut,
            estimatedCostUsd = cost,
            timestamp = now,
            featureType = resolvedFeature,
            testId = resolvedTestId,
            pathId = resolvedPathId,
            isEstimatedTokens = isEstimatedTokens
        )
        records.add(record)
        totalRequests.incrementAndGet()
        successfulRequests.incrementAndGet()
        lastLatency.set(latencyMs)

        persistenceListener.get()?.let { listener ->
            runCatching {
                listener(
                    AiUsageLogEntity(
                        id = UUID.randomUUID().toString(),
                        providerId = providerId,
                        modelId = modelId,
                        featureType = resolvedFeature,
                        testId = resolvedTestId,
                        pathId = resolvedPathId,
                        inputTokens = safeIn,
                        outputTokens = safeOut,
                        estimatedCostUsd = cost,
                        latencyMs = latencyMs,
                        isEstimatedTokens = isEstimatedTokens,
                        timestamp = now
                    )
                )
            }
        }
    }

    fun recordFailure(isRateLimit: Boolean = false) {
        totalRequests.incrementAndGet()
        failedRequests.incrementAndGet()
        if (isRateLimit) {
            rateLimitHits.incrementAndGet()
        }
    }

    fun getTotalInputTokens(): Long = records.sumOf { it.inputTokens.toLong() }
    fun getTotalOutputTokens(): Long = records.sumOf { it.outputTokens.toLong() }
    fun getTotalEstimatedCostUsd(): Double = records.sumOf { it.estimatedCostUsd }

    fun isBudgetExceeded(): Boolean {
        if (monthlyBudgetUsd <= 0.0) return false
        return getTotalEstimatedCostUsd() >= monthlyBudgetUsd
    }

    fun getDiagnostics(): ProviderDiagnostics {
        return ProviderDiagnostics(
            totalRequests = totalRequests.get(),
            successfulRequests = successfulRequests.get(),
            failedRequests = failedRequests.get(),
            totalInputTokens = getTotalInputTokens(),
            totalOutputTokens = getTotalOutputTokens(),
            totalEstimatedCostUsd = getTotalEstimatedCostUsd(),
            lastLatencyMs = lastLatency.get(),
            rateLimitCount = rateLimitHits.get()
        )
    }

    fun clear() {
        records.clear()
        totalRequests.set(0)
        successfulRequests.set(0)
        failedRequests.set(0)
        rateLimitHits.set(0)
        lastLatency.set(0L)
    }
}
