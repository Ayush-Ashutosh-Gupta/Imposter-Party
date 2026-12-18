package com.example.data.ai

import com.example.data.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Imposter-AI: anonymous, keyless content helper for fresh words, names, categories and prompts.
 * UI text must only ever say "Imposter-AI".
 */
object ImposterAi {

    const val DISPLAY_NAME = "Imposter-AI"

    private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"
    private const val POLLINATIONS_CHAT_URL = "https://text.pollinations.ai/openai"
    private const val POLLINATIONS_TEXT_URL = "https://text.pollinations.ai/"
    private const val LLM7_CHAT_URL = "https://api.llm7.io/v1/chat/completions"

    private val systemInstruction =
        "You are Imposter-AI, the content helper for the party game Imposter Party. " +
            "You always reply with one valid JSON object only, with no markdown fences and no extra text."

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(16, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun fetchFreshContent(
        currentCategories: List<Category>,
        existingPrompts: List<String> = emptyList()
    ): AiContent? = withContext(Dispatchers.IO) {
        val prompt = buildPrompt(currentCategories, existingPrompts)
        val raw = requestCompletion(prompt) ?: return@withContext null
        AiContentParser.parse(raw, currentCategories.map { it.name })
    }

    internal fun buildPrompt(
        currentCategories: List<Category>,
        existingPrompts: List<String>
    ): String {
        val existingNames = currentCategories.joinToString(", ") { it.name }
        val existingWords = currentCategories
            .flatMap { it.words }
            .take(60)
            .joinToString(", ")
        val samplePrompts = existingPrompts.take(6).joinToString(" | ")
        return buildString {
            appendLine("Create fresh content for a party word game. Reply with ONLY this JSON shape:")
            appendLine("{\"categories\":[{\"name\":\"Category name\",\"icon\":\"one emoji\",\"words\":[\"Word 1\",\"Word 2\"]}],\"names\":[\"Name 1\",\"Name 2\"],\"prompts\":[\"Prompt 1\",\"Prompt 2\"]}")
            appendLine("Rules:")
            appendLine("- Give 3 new or fresh categories with 10 to 12 specific, fun, guessable secret words each.")
            appendLine("- Categories already in the game: $existingNames. You may refresh one of them or add new themes.")
            appendLine("- Do not repeat these existing words: $existingWords")
            appendLine("- names: 10 fresh famous people, movie characters, or fictional characters (keep each name short).")
            appendLine("- prompts: 4 short, funny discussion or clue prompts for a game host (8 to 90 characters each).")
            appendLine("- Avoid generic filler words like Object, Thing, Stuff, Item, Placeholder.")
            appendLine("- Avoid these existing prompts: $samplePrompts")
            appendLine("- No duplicates. Plain text only, no markdown, no comments.")
        }
    }

    private fun requestCompletion(prompt: String): String? {
        val seed = Random.nextInt(1, 1_000_000)

        // Primary: chat completion request.
        val chatBody = JSONObject().apply {
            put("model", "openai-fast")
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                put(JSONObject().put("role", "user").put("content", prompt))
            })
            put("temperature", 0.9)
            put("max_tokens", 1400)
            put("seed", seed)
            put("referrer", "imposter-party")
        }.toString()

        val primary = postJson(
            url = POLLINATIONS_CHAT_URL,
            body = chatBody,
            extraHeaders = mapOf("Referer" to "https://imposter-party.app/")
        )
        if (primary != null && AiContentParser.extractJsonObject(primary) != null) {
            return primary
        }

        // Secondary: plain text completion endpoint.
        val encodedPrompt = try {
            URLEncoder.encode("$systemInstruction\n\n$prompt", "UTF-8")
        } catch (_: Exception) {
            return null
        }
        val textUrl = "$POLLINATIONS_TEXT_URL$encodedPrompt?model=openai-fast&seed=$seed&referrer=imposter-party"
        val plain = getText(textUrl)
        if (plain != null && AiContentParser.extractJsonObject(plain) != null) {
            return plain
        }

        // Tertiary: fallback chat completion.
        val fallbackBody = JSONObject().apply {
            put("model", "gpt-oss:20b")
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                put(JSONObject().put("role", "user").put("content", prompt))
            })
            put("temperature", 0.8)
            put("max_tokens", 1800)
        }.toString()
        val fallback = postJson(LLM7_CHAT_URL, fallbackBody)
        if (fallback != null && AiContentParser.extractJsonObject(fallback) != null) {
            return fallback
        }

        return null
    }

    private fun postJson(url: String, body: String, extraHeaders: Map<String, String> = emptyMap()): String? {
        return try {
            val builder = Request.Builder()
                .url(url)
                .post(body.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .header("Accept", "application/json")
            extraHeaders.forEach { (key, value) -> builder.header(key, value) }
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                parseCompletionBody(raw)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getText(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json, text/plain")
                .header("Referer", "https://imposter-party.app/")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseCompletionBody(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("{")) return trimmed

        return try {
            val root = JSONObject(trimmed)
            if (root.has("error")) return null
            val choices = root.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0) ?: return null
                val message = first.optJSONObject("message")
                val content = extractContent(message?.opt("content"))
                    ?: first.optString("text").takeIf { it.isNotBlank() }
                return content
            }
            // The response may already be the content JSON itself.
            if (root.has("categories") || root.has("prompts") || root.has("names")) trimmed else null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractContent(content: Any?): String? {
        return when (content) {
            is String -> content
            is JSONArray -> {
                val parts = ArrayList<String>()
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i)
                    val text = part?.optString("text").orEmpty()
                    if (text.isNotBlank()) parts.add(text)
                }
                parts.joinToString("").takeIf { it.isNotBlank() }
            }
            else -> null
        }
    }
}
