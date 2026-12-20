package com.example.data.ai

import com.example.data.model.Category
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Imposter-AI: anonymous, keyless content helper for fresh words, names, categories and prompts.
 * UI text must only ever say "Imposter-AI".
 *
 * The helper tries several keyless online routes in order. Each route gets a few attempts, and a
 * route that reports a busy limit is skipped so the next one can answer. When no route answers at
 * all the caller gets [AiFailure.OFFLINE] and keeps the saved local database.
 */
object ImposterAi {

    const val DISPLAY_NAME = "Imposter-AI"

    private const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"
    private const val ATTEMPTS_PER_ROUTE = 2
    private const val TOTAL_BUDGET_MS = 40_000L

    private val systemInstruction =
        "You are Imposter-AI, the content helper for the party game Imposter Party. " +
            "You always reply with one valid JSON object only, with no markdown fences and no extra text."

    private data class Route(
        val url: String,
        val model: String,
        val extraHeaders: Map<String, String> = emptyMap()
    )

    // Keyless routes, tried in order. No account and no key is used for any of them.
    private val routes = listOf(
        Route("https://ai-gateway.kilo.ai/api/v1/chat/completions", "kilo-auto/free"),
        Route("https://grexlabs.in/api/v1/chat/completions", "auto:free"),
        Route("https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "gpt-oss-20b"),
        Route(
            "https://text.pollinations.ai/openai",
            "openai",
            mapOf("Referer" to "https://imposter-party.app/")
        )
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(22, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    // One online request at a time keeps the free routes calm and avoids double work on the phone.
    private val gate = Mutex()

    private sealed interface Reply {
        data class Body(val text: String) : Reply
        data object Busy : Reply
        data object Failed : Reply
    }

    suspend fun fetchFreshContent(
        currentCategories: List<Category>,
        existingPrompts: List<String> = emptyList()
    ): AiResult = withContext(Dispatchers.IO) {
        gate.withLock {
            val prompt = buildPrompt(currentCategories, existingPrompts)
            val categoryNames = currentCategories.map { it.name }
            val deadline = System.currentTimeMillis() + TOTAL_BUDGET_MS
            var sawAnyReply = false
            var sawBusy = false

            for (route in routes) {
                for (attempt in 0 until ATTEMPTS_PER_ROUTE) {
                    if (System.currentTimeMillis() >= deadline) break
                    when (val reply = postChat(route, prompt)) {
                        is Reply.Body -> {
                            sawAnyReply = true
                            val payload = parseCompletionBody(reply.text) ?: reply.text
                            val content = AiContentParser.parse(payload, categoryNames)
                            if (content != null && !content.isEmpty) return@withLock AiResult(content = content)
                        }
                        Reply.Busy -> {
                            sawAnyReply = true
                            sawBusy = true
                            // A busy route needs a long wait, so move on to the next one.
                            break
                        }
                        Reply.Failed -> sawAnyReply = true
                    }
                    if (attempt < ATTEMPTS_PER_ROUTE - 1) {
                        delay(1_200L * (attempt + 1))
                    }
                }
            }

            val failure = when {
                !sawAnyReply -> AiFailure.OFFLINE
                sawBusy -> AiFailure.BUSY
                else -> AiFailure.EMPTY
            }
            AiResult(failure = failure)
        }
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

    private fun postChat(route: Route, prompt: String): Reply {
        val body = JSONObject().apply {
            put("model", route.model)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                    put(JSONObject().put("role", "user").put("content", prompt))
                }
            )
            put("temperature", 0.8)
            put("max_tokens", 1500)
            put("seed", Random.nextInt(1, 1_000_000))
            put("referrer", "imposter-party")
        }.toString()

        return try {
            val builder = Request.Builder()
                .url(route.url)
                .post(body.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .header("Accept", "application/json")
            route.extraHeaders.forEach { (key, value) -> builder.header(key, value) }
            client.newCall(builder.build()).execute().use { response ->
                val code = response.code
                if (!response.isSuccessful) {
                    return when {
                        code == 402 || code == 429 || code == 503 -> Reply.Busy
                        else -> Reply.Failed
                    }
                }
                val raw = response.body?.string()
                if (raw.isNullOrBlank()) Reply.Failed else Reply.Body(raw)
            }
        } catch (_: Exception) {
            Reply.Failed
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
                return content?.takeIf { it.isNotBlank() }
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
