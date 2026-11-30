package org.opened.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.opened.app.core.ai.provider.AiCompletionResponse
import org.opened.app.core.platform.ApiKeyStore
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

class MissingApiKeyException(
    message: String = "Gemini API Key is missing. Please configure your key in Settings."
) : IllegalStateException(message)

class GeminiApiException(
    val statusCode: Int,
    override val message: String,
    val retryAfterSeconds: Long? = null
) : IOException("Gemini API error ($statusCode): $message")

@Singleton
class GeminiApiClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val secureApiKeyStorage: ApiKeyStore
) {
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val baseUrl = "https://generativelanguage.googleapis.com/v1beta/models"

    private fun executeGenerateCall(targetModel: String, requestBodyJson: String, apiKey: String): okhttp3.Response {
        val url = "$baseUrl/$targetModel:generateContent?key=$apiKey"
        val httpRequest = Request.Builder()
            .url(url)
            .post(requestBodyJson.toRequestBody(jsonMediaType))
            .build()
        return client.newCall(httpRequest).execute()
    }

    private fun executeStreamCall(targetModel: String, requestBodyJson: String, apiKey: String): okhttp3.Response {
        val url = "$baseUrl/$targetModel:streamGenerateContent?alt=sse&key=$apiKey"
        val httpRequest = Request.Builder()
            .url(url)
            .post(requestBodyJson.toRequestBody(jsonMediaType))
            .build()
        return client.newCall(httpRequest).execute()
    }

    suspend fun generateContent(
        model: String,
        request: GeminiGenerateRequest
    ): String = generateContentDetailed(model, request).text

    suspend fun generateContentDetailed(
        model: String,
        request: GeminiGenerateRequest
    ): AiCompletionResponse = withContext(Dispatchers.IO) {
        val apiKey = secureApiKeyStorage.getApiKey()
            ?: throw MissingApiKeyException()

        val effectiveRequest = if (request.generationConfig?.maxOutputTokens == null) {
            val cfg = (request.generationConfig ?: GeminiGenerationConfig())
                .copy(maxOutputTokens = MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS)
            request.copy(generationConfig = cfg)
        } else {
            request
        }
        val requestBodyJson = json.encodeToString(GeminiGenerateRequest.serializer(), effectiveRequest)

        val fallbackChain = buildFallbackChain(model)
        var response: okhttp3.Response? = null
        var lastErrorMsg: String? = null
        var lastStatusCode = 0
        var lastRetryAfterSeconds: Long? = null

        for (targetModel in fallbackChain) {
            val currentResponse = executeGenerateCall(targetModel, requestBodyJson, apiKey)
            if (currentResponse.isSuccessful) {
                response = currentResponse
                break
            }

            lastStatusCode = currentResponse.code
            lastRetryAfterSeconds = org.opened.app.core.ai.provider.BackoffRetry
                .parseRetryAfterMillis(currentResponse.header("Retry-After"))
                ?.let { (it + 999L) / 1000L }
            val errorBody = currentResponse.body?.string().orEmpty()
            lastErrorMsg = try {
                val parsed = json.decodeFromString(GeminiGenerateResponse.serializer(), errorBody)
                parsed.error?.message ?: errorBody
            } catch (e: Exception) {
                errorBody
            }
            currentResponse.close()

            // Automatically fall back along active Gemini 3 chain only on 404 or 429
            if (lastStatusCode != 404 && lastStatusCode != 429) {
                throw GeminiApiException(lastStatusCode, lastErrorMsg, lastRetryAfterSeconds)
            }
        }

        val finalResponse = response ?: throw GeminiApiException(
            lastStatusCode.takeIf { it != 0 } ?: 429,
            lastErrorMsg ?: "Request failed for model $model",
            lastRetryAfterSeconds
        )

        finalResponse.use { resp ->
            val responseBody = resp.body?.string().orEmpty()
            val parsedResponse = json.decodeFromString(GeminiGenerateResponse.serializer(), responseBody)
            val candidate = parsedResponse.candidates?.firstOrNull()
            val text = candidate
                ?.content
                ?.parts
                ?.joinToString("") { it.text }
                .orEmpty()
            val finishReason = candidate?.finishReason
            val usage = parsedResponse.usageMetadata
            val promptTokens = usage?.promptTokenCount
            val outputTokens = usage?.candidatesTokenCount
                ?: if (usage?.totalTokenCount != null && promptTokens != null) {
                    (usage.totalTokenCount - promptTokens).coerceAtLeast(0)
                } else null

            AiCompletionResponse(
                text = text,
                finishReason = finishReason,
                wasTruncated = AiCompletionResponse.isTruncatedStopReason(finishReason),
                inputTokens = promptTokens,
                outputTokens = outputTokens
            )
        }
    }

    fun streamGenerateContent(
        model: String,
        request: GeminiGenerateRequest
    ): Flow<String> = flow {
        val apiKey = secureApiKeyStorage.getApiKey()
            ?: throw MissingApiKeyException()

        val effectiveRequest = if (request.generationConfig?.maxOutputTokens == null) {
            val cfg = (request.generationConfig ?: GeminiGenerationConfig())
                .copy(maxOutputTokens = MockTestBatchPlanner.DEFAULT_MAX_OUTPUT_TOKENS)
            request.copy(generationConfig = cfg)
        } else {
            request
        }
        val requestBodyJson = json.encodeToString(GeminiGenerateRequest.serializer(), effectiveRequest)

        val fallbackChain = buildFallbackChain(model)
        var response: okhttp3.Response? = null
        var lastErrorMsg: String? = null
        var lastStatusCode = 0

        for (targetModel in fallbackChain) {
            val currentResponse = executeStreamCall(targetModel, requestBodyJson, apiKey)
            if (currentResponse.isSuccessful) {
                response = currentResponse
                break
            }

            lastStatusCode = currentResponse.code
            val errorBody = currentResponse.body?.string().orEmpty()
            lastErrorMsg = try {
                val parsed = json.decodeFromString(GeminiGenerateResponse.serializer(), errorBody)
                parsed.error?.message ?: errorBody
            } catch (e: Exception) {
                errorBody
            }
            currentResponse.close()

            // Automatically fall back along active Gemini 3 chain only on 404 or 429
            if (lastStatusCode != 404 && lastStatusCode != 429) {
                throw GeminiApiException(lastStatusCode, lastErrorMsg)
            }
        }

        val finalResponse = response ?: throw GeminiApiException(
            lastStatusCode.takeIf { it != 0 } ?: 429,
            lastErrorMsg ?: "Streaming request failed for model $model"
        )

        val body = finalResponse.body ?: throw IOException("Empty response body from Gemini streaming endpoint")
        body.byteStream().use { inputStream ->
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                val sseDataBuffer = StringBuilder()

                suspend fun tryParseAndEmit(jsonStr: String): Boolean {
                    if (jsonStr.isBlank()) return false
                    return try {
                        val parsed = json.decodeFromString(GeminiGenerateResponse.serializer(), jsonStr)
                        if (parsed.error != null) {
                            throw GeminiApiException(parsed.error.code ?: 400, parsed.error.message ?: "Gemini streaming error")
                        }
                        val chunkText = parsed.candidates
                            ?.firstOrNull()
                            ?.content
                            ?.parts
                            ?.joinToString("") { it.text }
                            .orEmpty()

                        if (chunkText.isNotEmpty()) {
                            emit(chunkText)
                        }
                        true
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: GeminiApiException) {
                        throw e
                    } catch (e: Exception) {
                        false
                    }
                }

                while (reader.readLine().also { line = it } != null) {
                    val rawLine = line ?: break
                    val trimmed = rawLine.trim()

                    if (trimmed.isEmpty()) {
                        // Empty line signals dispatch of current SSE event block
                        if (sseDataBuffer.isNotEmpty()) {
                            tryParseAndEmit(sseDataBuffer.toString())
                            sseDataBuffer.clear()
                        }
                    } else if (trimmed.startsWith("data:")) {
                        val payload = trimmed.substring(5).trim()
                        if (payload.isNotEmpty()) {
                            if (sseDataBuffer.isNotEmpty()) {
                                sseDataBuffer.append("\n").append(payload)
                                if (tryParseAndEmit(sseDataBuffer.toString())) {
                                    sseDataBuffer.clear()
                                }
                            } else {
                                val parsedImmediately = tryParseAndEmit(payload)
                                if (!parsedImmediately) {
                                    sseDataBuffer.append(payload)
                                }
                            }
                        }
                    }
                }

                // Flush any remaining buffer at end of stream
                if (sseDataBuffer.isNotEmpty()) {
                    tryParseAndEmit(sseDataBuffer.toString())
                }
            }
        }
        finalResponse.close()
    }.flowOn(Dispatchers.IO)

    companion object {
        val GEMINI_FALLBACK_CHAIN = listOf(
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite"
        )

        fun buildFallbackChain(initialModel: String): List<String> {
            val chain = mutableListOf(initialModel)
            for (fallback in GEMINI_FALLBACK_CHAIN) {
                if (fallback != initialModel && !chain.contains(fallback)) {
                    chain.add(fallback)
                }
            }
            return chain
        }
    }
}
