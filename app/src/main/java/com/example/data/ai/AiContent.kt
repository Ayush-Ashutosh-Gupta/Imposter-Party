package com.example.data.ai

import com.example.data.model.Category
import org.json.JSONArray
import org.json.JSONObject

data class AiContent(
    val categories: List<Category>,
    val names: List<String>,
    val prompts: List<String>
) {
    val isEmpty: Boolean
        get() = categories.all { it.words.isEmpty() } && names.isEmpty() && prompts.isEmpty()
}

/** Why an online content update did not deliver fresh data. */
enum class AiFailure {
    NONE,
    OFFLINE,
    BUSY,
    EMPTY
}

/** Outcome of one online content call: either fresh content, or the reason it is missing. */
data class AiResult(
    val content: AiContent? = null,
    val failure: AiFailure = AiFailure.NONE
)

object ContentRules {
    const val MAX_WORD_LENGTH = 48
    const val MAX_PROMPT_LENGTH = 140
    const val MAX_WORDS_PER_CATEGORY = 48
    const val MAX_PROMPTS = 12

    private val BORING_WORDS = setOf(
        "thing", "things", "object", "objects", "item", "items", "stuff", "random",
        "misc", "general", "unknown", "something", "nothing", "other", "word", "words",
        "secret word", "placeholder", "example", "sample", "test", "tbd", "n/a", "na",
        "none", "null", "undefined", "etc"
    )

    private val PLACEHOLDER_MARKERS = listOf(
        "lorem ipsum", "placeholder", "your word here", "insert ", "???", "<", ">", "{", "}"
    )

    private val whitespaceRegex = Regex("\\s+")
    private val slugRegex = Regex("[^a-z0-9]+")
    internal val codeFenceRegex = Regex("```(?:json|JSON)?")

    fun normalize(raw: String): String = raw.trim().replace(whitespaceRegex, " ")

    fun isBoring(word: String): Boolean {
        val lower = normalize(word).lowercase()
        if (lower.length < 2) return true
        if (lower in BORING_WORDS) return true
        return PLACEHOLDER_MARKERS.any { lower.contains(it) }
    }

    fun cleanWord(raw: String?): String? {
        val word = normalize(raw ?: return null)
        if (word.length < 2 || word.length > MAX_WORD_LENGTH) return null
        if (isBoring(word)) return null
        if (word.none { it.isLetter() }) return null
        return word
    }

    fun cleanPrompt(raw: String?): String? {
        val prompt = normalize(raw ?: return null)
        if (prompt.length < 8 || prompt.length > MAX_PROMPT_LENGTH) return null
        if (isBoring(prompt)) return null
        if (prompt.none { it.isLetter() }) return null
        return prompt
    }

    fun dedupeWords(words: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>(words.size)
        for (word in words) {
            val clean = cleanWord(word) ?: continue
            if (seen.add(clean.lowercase())) result.add(clean)
        }
        return result
    }

    fun dedupePrompts(prompts: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>(prompts.size)
        for (prompt in prompts) {
            val clean = cleanPrompt(prompt) ?: continue
            if (seen.add(clean.lowercase())) result.add(clean)
        }
        return result
    }

    fun slugify(name: String): String =
        name.lowercase()
            .replace(slugRegex, "_")
            .trim('_')
            .ifBlank { "ai_category" }

    fun categoryKey(name: String): String = normalize(name).lowercase()
}

object AiContentParser {

    fun parse(raw: String?, existingCategoryNames: Collection<String> = emptyList()): AiContent? {
        val jsonText = extractJsonObject(raw ?: return null) ?: return null
        val root = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }

        val knownKeys = existingCategoryNames
            .map { ContentRules.categoryKey(it) }
            .toMutableSet()

        val categories = ArrayList<Category>()
        val categoryIndex = HashMap<String, Int>()

        val rawCategories = root.optJSONArray("categories")
        if (rawCategories != null) {
            for (i in 0 until rawCategories.length()) {
                val obj = rawCategories.optJSONObject(i) ?: continue
                val name = ContentRules.normalize(
                    obj.optString("name").ifBlank { obj.optString("category") }
                )
                if (name.length < 2 || name.length > 40) continue
                val icon = obj.optString("icon").ifBlank { obj.optString("iconEmoji") }
                    .trim().takeIf { it.isNotBlank() } ?: "✨"
                val words = readWords(obj)
                if (words.isEmpty()) continue

                val key = ContentRules.categoryKey(name)
                val existingIndex = categoryIndex[key]
                if (existingIndex != null) {
                    val merged = ContentRules.dedupeWords(categories[existingIndex].words + words)
                    categories[existingIndex] = categories[existingIndex].copy(words = merged)
                } else {
                    // Merge with a bundled category name so fresh words mix into the existing set.
                    val id = if (key in knownKeys) {
                        "ai_" + ContentRules.slugify(name)
                    } else {
                        "ai_" + ContentRules.slugify(name) + "_" + (categories.size + 1)
                    }
                    categoryIndex[key] = categories.size
                    categories.add(
                        Category(
                            id = id,
                            name = name,
                            iconEmoji = icon.take(4),
                            description = "Fresh picks from Imposter-AI",
                            words = ContentRules.dedupeWords(words)
                        )
                    )
                }
            }
        }

        val names = ContentRules.dedupeWords(readStringArray(root, "names"))
        val prompts = ContentRules.dedupePrompts(readStringArray(root, "prompts"))

        val content = AiContent(categories = categories, names = names, prompts = prompts)
        return if (content.isEmpty) null else content
    }

    internal fun extractJsonObject(raw: String): String? {
        var text = raw.trim()
        // Remove markdown code fences if present.
        text = text.replace(ContentRules.codeFenceRegex, "").trim()
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start == -1 || end == -1 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun readWords(obj: JSONObject): List<String> {
        val words = ArrayList<String>()
        val array = obj.optJSONArray("words") ?: obj.optJSONArray("items")
        if (array != null) {
            for (i in 0 until array.length()) {
                val word = array.optString(i, "")
                ContentRules.cleanWord(word)?.let { words.add(it) }
            }
        }
        return ContentRules.dedupeWords(words).take(30)
    }

    private fun readStringArray(root: JSONObject, key: String): List<String> {
        val result = ArrayList<String>()
        val array: JSONArray = root.optJSONArray(key) ?: return result
        for (i in 0 until array.length()) {
            val value = array.optString(i, "")
            result.add(value)
        }
        return result
    }
}
