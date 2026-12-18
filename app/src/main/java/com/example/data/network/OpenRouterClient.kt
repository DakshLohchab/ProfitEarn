package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.FreeLlmModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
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
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "OpenRouterClient"
        private const val ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
        private const val APP_REFERER = "https://profitearn.app"
        private const val APP_TITLE = "ProfitEarn"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    fun hasValidApiKey(): Boolean {
        val key = BuildConfig.OPENROUTER_API_KEY.trim()
        return key.isNotBlank() &&
            key != "your_openrouter_api_key_here" &&
            !key.startsWith("MY_") &&
            key.length >= 12
    }

    private fun buildModelCandidates(preferred: FreeLlmModel): List<String> {
        val ordered = LinkedHashSet<String>()
        if (FreeLlmModel.isAllowedOpenRouterFreeModel(preferred.modelId)) {
            ordered.add(preferred.modelId)
        }
        FreeLlmModel.FALLBACK_CHAIN.forEach { id ->
            if (FreeLlmModel.isAllowedOpenRouterFreeModel(id)) {
                ordered.add(id)
            }
        }
        return ordered.toList()
    }

    suspend fun complete(
        messages: List<OpenRouterChatMessage>,
        preferredModel: FreeLlmModel = FreeLlmModel.OPENROUTER_FREE,
        expectJson: Boolean = false,
        temperature: Double = 0.25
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
        var lastError: Exception = OpenRouterException("All free OpenRouter models failed.")

        for (modelId in candidates) {
            if (!FreeLlmModel.isAllowedOpenRouterFreeModel(modelId)) continue

            // Exponential backoff retry for HTTP 429 on each free model
            var backoffMs = 1000L
            for (attempt in 1..3) {
                try {
                    val payload = JSONObject().apply {
                        put("model", modelId)
                        put("temperature", temperature)
                        put("stream", false)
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

                    val request = Request.Builder()
                        .url(ENDPOINT)
                        .header("Authorization", "Bearer ${BuildConfig.OPENROUTER_API_KEY.trim()}")
                        .header("HTTP-Referer", APP_REFERER)
                        .header("X-Title", APP_TITLE)
                        .header("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        val bodyText = response.body?.string().orEmpty()
                        if (response.code == 429) {
                            Log.w(TAG, "HTTP 429 on $modelId (attempt $attempt), backing off ${backoffMs}ms")
                            lastError = OpenRouterException(
                                "Free-tier rate limit (429) on $modelId. Retrying fallback model…",
                                isRateLimited = true
                            )
                            if (attempt < 3) {
                                delay(backoffMs)
                                backoffMs *= 2
                                return@use
                            } else {
                                break
                            }
                        }

                        if (!response.isSuccessful) {
                            Log.w(TAG, "OpenRouter error ${response.code} on $modelId: ${bodyText.take(240)}")
                            lastError = OpenRouterException("OpenRouter HTTP ${response.code} on $modelId")
                            break
                        }

                        val json = JSONObject(bodyText)
                        val content = json.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content", "")
                            ?.trim()
                            .orEmpty()
                        val resolvedModel = json.optString("model", modelId).ifBlank { modelId }

                        if (content.isNotBlank()) {
                            return@withContext Result.success(
                                OpenRouterResponse(content = content, modelUsed = resolvedModel)
                            )
                        } else {
                            lastError = OpenRouterException("Empty response from $modelId")
                            break
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Exception calling $modelId: ${e.message}")
                    lastError = e
                    break
                }
            }
        }

        Result.failure(lastError)
    }

    fun streamChat(
        messages: List<OpenRouterChatMessage>,
        preferredModel: FreeLlmModel = FreeLlmModel.OPENROUTER_FREE
    ): Flow<String> = flow {
        if (!hasValidApiKey()) {
            throw OpenRouterException(
                "Add OPENROUTER_API_KEY in the AI Studio Secrets panel to stream responses from OpenRouter $0 free models.",
                isMissingKey = true
            )
        }

        val candidates = buildModelCandidates(preferredModel)
        var lastError: Exception = OpenRouterException("Unable to stream from OpenRouter free models.")

        for (modelId in candidates) {
            if (!FreeLlmModel.isAllowedOpenRouterFreeModel(modelId)) continue

            var backoffMs = 1000L
            for (attempt in 1..2) {
                try {
                    val payload = JSONObject().apply {
                        put("model", modelId)
                        put("stream", true)
                        put("temperature", 0.35)
                        put("messages", JSONArray().apply {
                            messages.forEach { msg ->
                                put(JSONObject().apply {
                                    put("role", msg.role)
                                    put("content", msg.content)
                                })
                            }
                        })
                    }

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
                            lastError = OpenRouterException(
                                "Rate limited (429) on $modelId",
                                isRateLimited = true
                            )
                            if (attempt < 2) {
                                delay(backoffMs)
                                backoffMs *= 2
                                return@use
                            } else {
                                break
                            }
                        }

                        if (!response.isSuccessful) {
                            lastError = OpenRouterException("OpenRouter stream HTTP ${response.code} on $modelId")
                            break
                        }

                        val source = response.body?.byteStream() ?: break
                        val reader = BufferedReader(InputStreamReader(source))
                        var emittedAny = false
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            if (data.isBlank()) continue
                            try {
                                val chunk = JSONObject(data)
                                if (chunk.has("error")) {
                                    val errObj = chunk.optJSONObject("error")
                                    val errMsg = errObj?.optString("message", "OpenRouter stream error")
                                        ?: "OpenRouter stream error"
                                    lastError = OpenRouterException("OpenRouter ($modelId): $errMsg")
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
                            } catch (_: Exception) {
                                // Ignore non-JSON SSE keepalive comments
                            }
                        }
                        if (emittedAny) return@flow
                    }
                } catch (e: Exception) {
                    lastError = e
                    break
                }
            }
        }
        // Final safety net: try a standard non-streaming OpenRouter completion if SSE streaming was blocked
        val nonStreamResult = complete(
            messages = messages,
            preferredModel = preferredModel,
            expectJson = false,
            temperature = 0.35
        )
        val fallbackContent = nonStreamResult.getOrNull()?.content.orEmpty()
        if (fallbackContent.isNotBlank()) {
            emit(fallbackContent)
            return@flow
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
