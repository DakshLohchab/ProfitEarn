package com.example.data.network

import android.util.Log
import com.example.data.model.NewsCitation
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

data class GeminiGroundedResult(
    val content: String,
    val modelUsed: String,
    val searchQueries: List<String> = emptyList(),
    val citations: List<NewsCitation> = emptyList(),
    val searchEntryPointHtml: String? = null
)

sealed interface GeminiStreamEvent {
    data class TextDelta(val text: String) : GeminiStreamEvent
    data class GroundingUpdate(
        val searchQueries: List<String>,
        val citations: List<NewsCitation>,
        val modelUsed: String
    ) : GeminiStreamEvent
}

class GeminiSearchGroundingClient {

    companion object {
        private const val TAG = "GeminiSearchClient"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private fun createGroundedModel(
        modelName: String,
        thinkingLevelValue: ThinkingLevel,
        systemPrompt: String,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = thinkingLevelValue
            }
        },
        systemInstruction = content { text(systemPrompt) },
        tools = listOf(Tool.googleSearch())
    )

    // Lazy default models (never evaluated eagerly at construction time)
    private val defaultPrimaryModel by lazy {
        createGroundedModel(
            modelName = PRIMARY_MODEL,
            thinkingLevelValue = ThinkingLevel.LOW,
            systemPrompt = "You are ProfitEarn's live Indian IPO & Global Market research analyst. Always verify current dates, prices, SEBI filings, and market news using Google Search.",
            maxTokens = 4096
        )
    }

    private val defaultFallbackModel by lazy {
        createGroundedModel(
            modelName = FALLBACK_MODEL,
            thinkingLevelValue = ThinkingLevel.MINIMAL,
            systemPrompt = "You are ProfitEarn's live Indian IPO & Global Market research analyst. Always verify current dates, prices, SEBI filings, and market news using Google Search.",
            maxTokens = 4096
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    private fun extractGrounding(
        response: GenerateContentResponse,
        collectedQueries: LinkedHashSet<String>,
        collectedCitations: LinkedHashMap<String, NewsCitation>
    ): String? {
        var entryHtml: String? = null
        val metadata = response.candidates.firstOrNull()?.groundingMetadata ?: return null
        metadata.webSearchQueries.forEach { q ->
            val trimmed = q.trim()
            if (trimmed.isNotBlank()) {
                collectedQueries.add(trimmed)
            }
        }
        metadata.groundingChunks.forEach { chunk ->
            val web = chunk.web ?: return@forEach
            val uri = web.uri?.trim().orEmpty()
            val title = web.title?.trim().orEmpty()
            if (uri.startsWith("http")) {
                val cleanHost = runCatching {
                    java.net.URI(uri).host?.removePrefix("www.").orEmpty()
                }.getOrDefault("")
                val displayTitle = title.ifBlank { cleanHost.ifBlank { "Google Search Source" } }
                val sourceLabel = cleanHost.ifBlank { "Google Search" }
                collectedCitations.putIfAbsent(
                    uri,
                    NewsCitation(
                        title = displayTitle,
                        source = "Google Search • $sourceLabel",
                        url = uri,
                        snippet = "Verified via live Google Search Grounding",
                        publishedAt = "Live Search",
                        publishedAtMs = System.currentTimeMillis()
                    )
                )
            }
        }
        val rendered = metadata.searchEntryPoint?.renderedContent
        if (!rendered.isNullOrBlank()) {
            entryHtml = rendered
        }
        return entryHtml
    }

    /**
     * Executes a Google Search-grounded Gemini inference call using streaming with split-timeout failover
     * (`gemini-4-hydrogen` LOW -> `gemini-3.5-flash-lite` MINIMAL).
     */
    suspend fun completeGroundedJson(
        systemPrompt: String,
        userPrompt: String,
        maxOutputTokens: Int = 4096
    ): Result<GeminiGroundedResult> {
        return try {
            val primary = if (systemPrompt.isBlank()) {
                defaultPrimaryModel
            } else {
                createGroundedModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt, maxOutputTokens)
            }
            val fallback = if (systemPrompt.isBlank()) {
                defaultFallbackModel
            } else {
                createGroundedModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt, maxOutputTokens)
            }

            val grounded = runWithFallback(primary, fallback) { model, usedModelName ->
                val textBuffer = StringBuilder()
                val queries = LinkedHashSet<String>()
                val citations = LinkedHashMap<String, NewsCitation>()
                var entryPointHtml: String? = null

                model.generateContentStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        textBuffer.append(delta)
                    }
                    val html = extractGrounding(chunk, queries, citations)
                    if (!html.isNullOrBlank()) {
                        entryPointHtml = html
                    }
                }

                GeminiGroundedResult(
                    content = textBuffer.toString().trim(),
                    modelUsed = "$usedModelName (Google Search)",
                    searchQueries = queries.toList(),
                    citations = citations.values.toList(),
                    searchEntryPointHtml = entryPointHtml
                )
            }

            if (grounded.content.isBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty response."))
            } else {
                Result.success(grounded)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini Search Grounding timed out after fallback attempt", e)
            Result.failure(Exception("Google Search grounding timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini Search Grounding failed", e)
            Result.failure(e)
        }
    }

    /**
     * Streams a multi-turn Copilot conversation grounded in live Google Search via Firebase AI Logic.
     */
    fun streamGroundedChat(
        systemPrompt: String,
        history: List<OpenRouterChatMessage>
    ): Flow<GeminiStreamEvent> = flow {
        val cleanedHistory = history.filter { it.role != "system" && it.content.isNotBlank() }
        val lastUserIdx = cleanedHistory.indexOfLast { it.role == "user" }
        if (lastUserIdx == -1) {
            throw IllegalArgumentException("No user message provided for Copilot.")
        }
        val latestUserMessage = cleanedHistory[lastUserIdx].content

        val normalizedTurns = mutableListOf<Pair<String, String>>()
        for (msg in cleanedHistory.take(lastUserIdx)) {
            val geminiRole = if (msg.role == "assistant" || msg.role == "model") "model" else "user"
            if (normalizedTurns.isEmpty() && geminiRole != "user") {
                continue
            }
            if (normalizedTurns.lastOrNull()?.first == geminiRole) {
                continue
            }
            normalizedTurns.add(geminiRole to msg.content)
        }
        if (normalizedTurns.lastOrNull()?.first == "user") {
            normalizedTurns.removeAt(normalizedTurns.lastIndex)
        }
        val priorTurns = normalizedTurns.map { (role, text) ->
            content(role) { text(text) }
        }

        val primary = createGroundedModel(
            modelName = PRIMARY_MODEL,
            thinkingLevelValue = ThinkingLevel.LOW,
            systemPrompt = systemPrompt,
            maxTokens = 4096
        )
        val fallback = createGroundedModel(
            modelName = FALLBACK_MODEL,
            thinkingLevelValue = ThinkingLevel.MINIMAL,
            systemPrompt = systemPrompt,
            maxTokens = 4096
        )

        var emittedAnyText = false
        val collectedQueries = LinkedHashSet<String>()
        val collectedCitations = LinkedHashMap<String, NewsCitation>()

        suspend fun streamFrom(model: GenerativeModel, modelLabel: String) {
            val chat = model.startChat(history = priorTurns)
            chat.sendMessageStream(latestUserMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    emittedAnyText = true
                    emit(GeminiStreamEvent.TextDelta(delta))
                }
                extractGrounding(chunk, collectedQueries, collectedCitations)
            }
            if (collectedQueries.isNotEmpty() || collectedCitations.isNotEmpty()) {
                emit(
                    GeminiStreamEvent.GroundingUpdate(
                        searchQueries = collectedQueries.toList(),
                        citations = collectedCitations.values.toList(),
                        modelUsed = "$modelLabel (Google Search)"
                    )
                )
            }
        }

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                streamFrom(primary, PRIMARY_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyText) throw e
            Log.w(TAG, "Copilot primary stream timed out; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamFrom(fallback, FALLBACK_MODEL)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnyText || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Copilot primary stream hit transient error; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamFrom(fallback, FALLBACK_MODEL)
            }
        }
    }
}
