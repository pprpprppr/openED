package org.opened.app.core.ai.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.Response
import org.opened.app.core.ai.GeminiApiException
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.min
import kotlin.random.Random

object BackoffRetry {

    private const val DEFAULT_MAX_RETRIES = 3
    private const val INITIAL_DELAY_MS = 1000L
    private const val MAX_DELAY_MS = 16000L
    private const val MAX_RETRY_AFTER_MS = 60000L

    val RETRYABLE_HTTP_CODES = setOf(429, 500, 502, 503, 504, 529)
    val NON_RETRYABLE_HTTP_CODES = setOf(400, 401, 403)

    /**
     * Executes an operation with exponential backoff + jitter for HTTP 429 and transient 5xx
     * (500, 502, 503, 504, 529), honoring Retry-After headers up to a retry cap.
     * Never retries 400/401/403 client/auth errors or CancellationException.
     */
    suspend fun <T> executeWithBackoff(
        maxRetries: Int = DEFAULT_MAX_RETRIES,
        initialDelayMs: Long = INITIAL_DELAY_MS,
        maxDelayMs: Long = MAX_DELAY_MS,
        jitterMaxMs: Long = 300L,
        delayFn: suspend (Long) -> Unit = { ms -> delay(ms) },
        onRetry: ((attempt: Int, delayMs: Long, reason: String) -> Unit)? = null,
        block: suspend (attempt: Int) -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastException: Throwable? = null

        for (attempt in 0..maxRetries) {
            try {
                return block(attempt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: NonRetryableHttpException) {
                throw e
            } catch (e: RateLimitException) {
                lastException = e
                if (attempt == maxRetries) throw e

                val baseDelay = e.retryAfterMillis ?: currentDelay
                val jitter = if (jitterMaxMs > 0) Random.nextLong(0, jitterMaxMs) else 0L
                val cap = if (e.retryAfterMillis != null) maxOf(maxDelayMs, MAX_RETRY_AFTER_MS) else maxDelayMs
                val effectiveDelay = min(baseDelay + jitter, cap)

                onRetry?.invoke(attempt + 1, effectiveDelay, e.message ?: "Rate limit (429)")
                delayFn(effectiveDelay)
                currentDelay = min(currentDelay * 2, maxDelayMs)
            } catch (e: ServerUnavailableException) {
                lastException = e
                if (attempt == maxRetries) throw e

                val baseDelay = e.retryAfterMillis ?: currentDelay
                val jitter = if (jitterMaxMs > 0) Random.nextLong(0, jitterMaxMs) else 0L
                val cap = if (e.retryAfterMillis != null) maxOf(maxDelayMs, MAX_RETRY_AFTER_MS) else maxDelayMs
                val effectiveDelay = min(baseDelay + jitter, cap)

                onRetry?.invoke(attempt + 1, effectiveDelay, e.message ?: "Server error (${e.statusCode})")
                delayFn(effectiveDelay)
                currentDelay = min(currentDelay * 2, maxDelayMs)
            } catch (e: GeminiApiException) {
                if (e.statusCode !in RETRYABLE_HTTP_CODES) throw e
                lastException = e
                if (attempt == maxRetries) throw e

                val retryAfterMs = e.retryAfterSeconds?.times(1000L)
                val baseDelay = retryAfterMs ?: currentDelay
                val jitter = if (jitterMaxMs > 0) Random.nextLong(0, jitterMaxMs) else 0L
                val cap = if (retryAfterMs != null) maxOf(maxDelayMs, MAX_RETRY_AFTER_MS) else maxDelayMs
                val effectiveDelay = min(baseDelay + jitter, cap)

                onRetry?.invoke(attempt + 1, effectiveDelay, e.message)
                delayFn(effectiveDelay)
                currentDelay = min(currentDelay * 2, maxDelayMs)
            }
        }

        throw lastException ?: IOException("Execution failed after $maxRetries retries")
    }

    fun parseRetryAfterMillis(headerValue: String?): Long? {
        val raw = headerValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        raw.toLongOrNull()?.let { seconds ->
            return (seconds.coerceAtLeast(0L)) * 1000L
        }
        raw.toDoubleOrNull()?.let { seconds ->
            return (seconds.coerceAtLeast(0.0) * 1000.0).toLong()
        }
        return try {
            val targetMs = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            val delta = targetMs - System.currentTimeMillis()
            delta.coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Inspects an HTTP status code, optional Retry-After header, and error body:
     * - Throws [NonRetryableHttpException] on 400/401/403 so auth/validation errors never retry.
     * - Throws [RateLimitException] on 429 or quota exhaustion.
     * - Throws [ServerUnavailableException] on 500, 502, 503, 504, and 529.
     */
    fun checkStatusCode(statusCode: Int, retryAfterHeader: String?, errorBody: String) {
        if (statusCode in NON_RETRYABLE_HTTP_CODES) {
            throw NonRetryableHttpException(statusCode, "HTTP $statusCode error: $errorBody")
        }

        val retryAfterMs = parseRetryAfterMillis(retryAfterHeader)
        val retryAfterSec = retryAfterMs?.let { (it + 999L) / 1000L }
        val lower = errorBody.lowercase()
        val isRateLimit = statusCode == 429 ||
            (statusCode !in 400..499 && (
                lower.contains("resource_exhausted") ||
                    lower.contains("quota exceeded") ||
                    lower.contains("limit: 0")
                ))

        if (isRateLimit) {
            throw RateLimitException(
                message = "Rate limit reached (HTTP $statusCode): $errorBody",
                retryAfterSeconds = retryAfterSec,
                retryAfterMillis = retryAfterMs
            )
        } else if (statusCode in setOf(500, 502, 503, 504, 529)) {
            throw ServerUnavailableException(
                message = "Server temporarily unavailable (HTTP $statusCode): $errorBody",
                statusCode = statusCode,
                retryAfterMillis = retryAfterMs
            )
        }
    }

    /**
     * Inspects an OkHttp response for non-retryable (400/401/403) or retryable (429/5xx) statuses.
     */
    fun checkRateLimitOrUnavailable(response: Response, errorBody: String) {
        checkStatusCode(response.code, response.header("Retry-After"), errorBody)
    }
}

class NonRetryableHttpException(
    val statusCode: Int,
    message: String
) : IOException(message)

class RateLimitException(
    message: String,
    val retryAfterSeconds: Long? = null,
    val retryAfterMillis: Long? = retryAfterSeconds?.times(1000L)
) : IOException(message)

class ServerUnavailableException(
    message: String,
    val statusCode: Int = 503,
    val retryAfterMillis: Long? = null
) : IOException(message)
