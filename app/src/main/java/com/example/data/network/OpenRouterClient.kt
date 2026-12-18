package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.FreeLlmModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class OpenRouterChatMessage(
    val role: String,
    val content: String
)

data class OpenRouterResponse(
    val content: String,
    val modelUsed: String
)

class OpenRouterException(
    message: String,
    val isMissingKey: Boolean = false,
    val isRateLimited: Boolean = false
) : Exception(message)

class OpenRouterClient(
    private val httpClient: OkHttpClient = DEFAULT_HTTP_CLIENT
) {
    companion object {
        private const val TAG = "OpenRouterClient"
        private const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
        private const val APP_REFERER = "https://profitearn.app"
        private const val APP_TITLE = "ProfitEarn"
        private const val COOLDOWN_MS = 45_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val DEFAULT_HTTP_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(22, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }

    // Remembers temporarily rate-limited/failing free models so subsequent requests skip straight to healthy fast models
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()

    fun hasValidApiKey(): Boolean {
        val key = BuildConfig.OPENROUTER_API_KEY.trim()
        return key.isNotBlank() &&
            key != "your_openrouter_api_key_here" &&
            !key.startsWith("MY_") &&
            key.length >= 12
    }

    internal fun buildModelCandidates(
        preferred: FreeLlmModel,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val ordered = LinkedHashSet<String>()
        if (FreeLlmModel.isAllowedOpenRouterFreeModel(preferred.modelId)) {
            ordered.add(preferred.modelId)
        }
        FreeLlmModel.FALLBACK_CHAIN.forEach { id ->
            if (FreeLlmModel.isAllowedOpenRouterFreeModel(id)) {
                ordered.add(id)
            }
        }
        val all = ordered.toList()
        val ready = all.filter { (cooldownUntilMs[it] ?: 0L) <= nowMs }
        val cooling = all.filter { (cooldownUntilMs[it] ?: 0L) > nowMs }
        return ready + cooling
    }

    internal fun markModelCooldown(modelId: String, durationMs: Long = COOLDOWN_MS, nowMs: Long = System.currentTimeMillis()) {
        cooldownUntilMs[modelId] = nowMs + durationMs
    }

    private fun clearModelCooldown(modelId: String) {
        cooldownUntilMs.remove(modelId)
    }

    private fun buildRequestPayload(
        modelId: String,
        messages: List<OpenRouterChatMessage>,
        stream: Boolean,
        temperature: Double,
        maxTokens: Int,
        expectJson: Boolean
    ): JSONObject = JSONObject().apply {
        put("model", modelId)
        put("temperature", temperature)
        put("max_tokens", maxTokens)
        put("stream", stream)
        put("provider", JSONObject().apply {
            put("sort", "throughput")
            put("allow_fallbacks", true)
        })
        put("messages", JSONArray().apply {
            messages.forEach { msg ->
                put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", msg.content)
                })
            }
        })
        if (expectJson) {
            put("response_format", JSONObject().apply {
                put("type", "json_object")
            })
        }
    }

    private fun executeSingleComplete(
        modelId: String,
        messages: List<OpenRouterChatMessage>,
        expectJson: Boolean,
        temperature: Double,
        maxTokens: Int,
        allowRetryWithoutResponseFormat: Boolean = true
    ): Result<OpenRouterResponse> {
        val payload = buildRequestPayload(
            modelId = modelId,
            messages = messages,
            stream = false,
            temperature = temperature,
            maxTokens = maxTokens,
            expectJson = expectJson
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("Authorization", "Bearer ${BuildConfig.OPENROUTER_API_KEY.trim()}")
            .header("HTTP-Referer", APP_REFERER)
            .header("X-Title", APP_TITLE)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        var retryPlainJson = false
        httpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (response.code == 429) {
                Log.w(TAG, "HTTP 429 on $modelId; switching immediately to next candidate")
                markModelCooldown(modelId)
                return Result.failure(
                    OpenRouterException(
                        "Free-tier rate limit (429) on $modelId.",
                        isRateLimited = true
                    )
                )
            }
            if (response.code == 400 && expectJson && allowRetryWithoutResponseFormat) {
                retryPlainJson = true
            } else if (!response.isSuccessful) {
                Log.w(TAG, "OpenRouter error ${response.code} on $modelId: ${bodyText.take(200)}")
                if (response.code >= 500) markModelCooldown(modelId, 20_000L)
                return Result.failure(OpenRouterException("OpenRouter HTTP ${response.code} on $modelId"))
            } else {
                val json = JSONObject(bodyText)
                val content = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    ?.trim()
                    .orEmpty()
                val resolvedModel = json.optString("model", modelId).ifBlank { modelId }

                return if (content.isNotBlank()) {
                    clearModelCooldown(modelId)
                    Result.success(OpenRouterResponse(content = content, modelUsed = resolvedModel))
                } else {
                    Result.failure(OpenRouterException("Empty response from $modelId"))
                }
            }
        }
        return if (retryPlainJson) {
            executeSingleComplete(
                modelId = modelId,
                messages = messages,
                expectJson = false,
                temperature = temperature,
                maxTokens = maxTokens,
                allowRetryWithoutResponseFormat = false
            )
        } else {
            Result.failure(OpenRouterException("OpenRouter HTTP 400 on $modelId"))
        }
    }

    suspend fun complete(
        messages: List<OpenRouterChatMessage>,
        preferredModel: FreeLlmModel = FreeLlmModel.OPENROUTER_FREE,
        expectJson: Boolean = false,
        temperature: Double = 0.25,
        maxTokens: Int = 2400
    ): Result<OpenRouterResponse> = withContext(Dispatchers.IO) {
        if (!hasValidApiKey()) {
            return@withContext Result.failure(
                OpenRouterException(
                    "OPENROUTER_API_KEY is not configured. Add it in the AI Studio Secrets panel to enable $0 free-tier LLM synthesis.",
                    isMissingKey = true
                )
            )
        }

        val candidates = buildModelCandidates(preferredModel)
        var lastError: Throwable = OpenRouterException("All free OpenRouter models failed.")
        var sawRateLimit = false

        // Zero-sleep failover across free models for minimum latency
        for (modelId in candidates) {
            if (!FreeLlmModel.isAllowedOpenRouterFreeModel(modelId)) continue
            try {
                val res = executeSingleComplete(
                    modelId = modelId,
                    messages = messages,
                    expectJson = expectJson,
                    temperature = temperature,
                    maxTokens = maxTokens
                )
                if (res.isSuccess) return@withContext res
                val err = res.exceptionOrNull()
                if (err != null) {
                    lastError = err
                    if ((err as? OpenRouterException)?.isRateLimited == true) sawRateLimit = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Exception calling $modelId: ${e.message}")
                lastError = e
            }
        }

        // One short jittered retry on primary candidate only if all models were rate-limited
        val primary = candidates.firstOrNull()
        if (sawRateLimit && primary != null) {
            delay(350L)
            try {
                val retryRes = executeSingleComplete(
                    modelId = primary,
                    messages = messages,
                    expectJson = expectJson,
                    temperature = temperature,
                    maxTokens = maxTokens
                )
                if (retryRes.isSuccess) return@withContext retryRes
                retryRes.exceptionOrNull()?.let { lastError = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }

        Result.failure(lastError)
    }

    fun streamChat(
        messages: List<OpenRouterChatMessage>,
        preferredModel: FreeLlmModel = FreeLlmModel.OPENROUTER_FREE,
        maxTokens: Int = 1400
    ): Flow<String> = flow {
        if (!hasValidApiKey()) {
            throw OpenRouterException(
                "Add OPENROUTER_API_KEY in the AI Studio Secrets panel to stream responses from OpenRouter $0 free models.",
                isMissingKey = true
            )
        }

        val candidates = buildModelCandidates(preferredModel)
        var lastError: Exception = OpenRouterException("Unable to stream from OpenRouter free models.")
        var sawRateLimit = false

        for (modelId in candidates) {
            if (!FreeLlmModel.isAllowedOpenRouterFreeModel(modelId)) continue

            var streamError: OpenRouterException? = null
            var emittedAny = false
            try {
                val payload = buildRequestPayload(
                    modelId = modelId,
                    messages = messages,
                    stream = true,
                    temperature = 0.3,
                    maxTokens = maxTokens,
                    expectJson = false
                )

                val request = Request.Builder()
                    .url(ENDPOINT)
                    .header("Authorization", "Bearer ${BuildConfig.OPENROUTER_API_KEY.trim()}")
                    .header("HTTP-Referer", APP_REFERER)
                    .header("X-Title", APP_TITLE)
                    .header("Accept", "text/event-stream")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.code == 429) {
                        sawRateLimit = true
                        markModelCooldown(modelId)
                        lastError = OpenRouterException(
                            "Rate limited (429) on $modelId",
                            isRateLimited = true
                        )
                        return@use
                    }

                    if (!response.isSuccessful) {
                        if (response.code >= 500) markModelCooldown(modelId, 20_000L)
                        lastError = OpenRouterException("OpenRouter stream HTTP ${response.code} on $modelId")
                        return@use
                    }

                    clearModelCooldown(modelId)
                    val source = response.body?.byteStream() ?: return@use
                    val reader = BufferedReader(InputStreamReader(source))
                    while (true) {
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        if (data.isBlank()) continue
                        val chunk = try {
                            JSONObject(data)
                        } catch (_: Exception) {
                            // Ignore non-JSON SSE keepalive comments
                            continue
                        }
                        if (chunk.has("error")) {
                            val errObj = chunk.optJSONObject("error")
                            val errMsg = errObj?.optString("message", "OpenRouter stream error")
                                ?: "OpenRouter stream error"
                            val err = OpenRouterException("OpenRouter ($modelId): $errMsg")
                            lastError = err
                            streamError = err
                            break
                        }
                        val delta = chunk.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content", "")
                            .orEmpty()
                        if (delta.isNotEmpty()) {
                            emittedAny = true
                            emit(delta)
                        }
                    }
                }
                if (emittedAny) {
                    streamError?.let { throw it }
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }

        // Fast single non-stream safety net only if SSE transport itself failed without rate-limiting
        val fallbackModel = candidates.firstOrNull()
        if (!sawRateLimit && fallbackModel != null) {
            try {
                val res = executeSingleComplete(
                    modelId = fallbackModel,
                    messages = messages,
                    expectJson = false,
                    temperature = 0.3,
                    maxTokens = maxTokens
                )
                val fallbackContent = res.getOrNull()?.content.orEmpty()
                if (fallbackContent.isNotBlank()) {
                    emit(fallbackContent)
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError
    }.flowOn(Dispatchers.IO)

    fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw
            .replace(Regex("^```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^```\\s*"), "")
            .replace(Regex("```\\s*$"), "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return try {
            JSONObject(cleaned.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }
}
