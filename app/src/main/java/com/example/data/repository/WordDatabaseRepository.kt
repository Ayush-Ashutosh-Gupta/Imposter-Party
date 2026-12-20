package com.example.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.ai.AiContent
import com.example.data.ai.AiFailure
import com.example.data.ai.AiResult
import com.example.data.ai.ContentRules
import com.example.data.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class SavedDatabase(
    val categories: List<Category>,
    val prompts: List<String>,
    val lastUpdatedAt: Long = 0L,
    val totalUpdates: Int = 0
) {
    val totalWords: Int get() = categories.sumOf { it.words.size }
    val totalCategories: Int get() = categories.size
    val totalPrompts: Int get() = prompts.size
}

data class DatabaseUpdateResult(
    val success: Boolean,
    val addedItems: Int,
    val database: SavedDatabase,
    val failure: AiFailure = AiFailure.NONE
)

/**
 * Owns the saved word database on the device: bundled defaults plus anything mixed in by Imposter-AI.
 * Update flow: load current -> fetch fresh content -> dedupe + prune -> merge -> save -> report added count.
 */
class WordDatabaseRepository(
    context: Context,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private val appContext = context.applicationContext

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val defaultDb: SavedDatabase by lazy {
        SavedDatabase(
            categories = WordBank.defaultCategories.map { category ->
                category.copy(words = ContentRules.dedupeWords(category.words))
            },
            prompts = ContentRules.dedupePrompts(WordBank.defaultPrompts),
            lastUpdatedAt = 0L,
            totalUpdates = 0
        )
    }

    fun defaultDatabase(): SavedDatabase = defaultDb

    fun loadDatabase(): SavedDatabase {
        val raw = try {
            prefs.getString(KEY_DATABASE, null)
        } catch (_: Exception) {
            null
        } ?: return defaultDatabase()
        return decode(raw) ?: defaultDatabase()
    }

    fun saveDatabase(database: SavedDatabase) {
        try {
            prefs.edit().putString(KEY_DATABASE, encode(database)).apply()
        } catch (_: Exception) {
            // Storage failure must never crash the game; the in-memory copy still works.
        }
    }

    suspend fun updateDatabase(fetch: suspend () -> AiResult): DatabaseUpdateResult {
        val outcome = try {
            fetch()
        } catch (_: Exception) {
            AiResult(failure = AiFailure.OFFLINE)
        }
        val fresh = outcome.content
        if (fresh == null || fresh.isEmpty) {
            return DatabaseUpdateResult(
                success = false,
                addedItems = 0,
                database = withContext(Dispatchers.IO) { loadDatabase() },
                failure = outcome.failure.takeIf { it != AiFailure.NONE } ?: AiFailure.EMPTY
            )
        }

        // Merge and save off the main thread: JSON parsing and storage can be slow on low-end phones.
        return withContext(Dispatchers.IO) {
            val current = loadDatabase()
            val merged = mergeContent(current, fresh, clock())
            saveDatabase(merged.database)
            DatabaseUpdateResult(success = true, addedItems = merged.addedItems, database = merged.database)
        }
    }

    internal fun mergeContent(current: SavedDatabase, fresh: AiContent, now: Long): MergeOutcome {
        val categories = ArrayList<Category>()
        val indexByName = HashMap<String, Int>()

        fun addPruned(category: Category) {
            val words = ContentRules.dedupeWords(category.words)
            if (words.isEmpty()) return
            val key = ContentRules.categoryKey(category.name)
            val existingIndex = indexByName[key]
            if (existingIndex != null) {
                val merged = capWords(categories[existingIndex].words + words)
                categories[existingIndex] = categories[existingIndex].copy(words = merged)
            } else {
                indexByName[key] = categories.size
                categories.add(category.copy(words = capWords(words)))
            }
        }

        current.categories.forEach { addPruned(it) }

        var addedWords = 0
        val usedIds = categories.map { it.id }.toMutableSet()

        fun mixCategory(name: String, icon: String, description: String, incomingWords: List<String>) {
            val cleanIncoming = ContentRules.dedupeWords(incomingWords)
            if (cleanIncoming.isEmpty()) return
            val key = ContentRules.categoryKey(name)
            val existingIndex = indexByName[key]
            if (existingIndex != null) {
                val existing = categories[existingIndex]
                val knownKeys = existing.words.map { it.lowercase() }.toSet()
                val newWords = cleanIncoming.filter { it.lowercase() !in knownKeys }
                if (newWords.isNotEmpty()) {
                    addedWords += newWords.size
                    val mergedWords = capWords(existing.words + newWords)
                    categories[existingIndex] = existing.copy(
                        iconEmoji = existing.iconEmoji.ifBlank { icon },
                        words = mergedWords
                    )
                }
            } else {
                var id = ContentRules.slugify(name)
                var suffix = 2
                while (!usedIds.add(id)) {
                    id = ContentRules.slugify(name) + "_" + suffix
                    suffix += 1
                }
                val category = Category(
                    id = id,
                    name = name,
                    iconEmoji = icon.ifBlank { "✨" },
                    description = description,
                    words = capWords(cleanIncoming)
                )
                indexByName[key] = categories.size
                categories.add(category)
                addedWords += cleanIncoming.size
            }
        }

        fresh.categories.forEach { category ->
            mixCategory(
                name = category.name,
                icon = category.iconEmoji,
                description = "Fresh picks from Imposter-AI",
                incomingWords = category.words
            )
        }

        if (fresh.names.isNotEmpty()) {
            mixCategory(
                name = NAMES_CATEGORY_NAME,
                icon = "🌟",
                description = "Fresh celebrity and character names from Imposter-AI",
                incomingWords = fresh.names
            )
        }

        val existingPrompts = ContentRules.dedupePrompts(current.prompts)
        val promptKeys = existingPrompts.map { it.lowercase() }.toMutableSet()
        val nextPrompts = ArrayList(existingPrompts)
        var addedPrompts = 0
        fresh.prompts.forEach { prompt ->
            val clean = ContentRules.cleanPrompt(prompt) ?: return@forEach
            if (promptKeys.add(clean.lowercase())) {
                nextPrompts.add(clean)
                addedPrompts += 1
            }
        }
        val cappedPrompts = if (nextPrompts.size > ContentRules.MAX_PROMPTS) {
            nextPrompts.takeLast(ContentRules.MAX_PROMPTS)
        } else {
            nextPrompts
        }

        val saved = SavedDatabase(
            categories = categories,
            prompts = cappedPrompts,
            lastUpdatedAt = now,
            totalUpdates = current.totalUpdates + 1
        )
        return MergeOutcome(saved, addedWords + addedPrompts)
    }

    private fun capWords(words: List<String>): List<String> =
        if (words.size > ContentRules.MAX_WORDS_PER_CATEGORY) {
            words.takeLast(ContentRules.MAX_WORDS_PER_CATEGORY)
        } else {
            words
        }

    internal fun encode(database: SavedDatabase): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("lastUpdatedAt", database.lastUpdatedAt)
        root.put("totalUpdates", database.totalUpdates)
        root.put("prompts", JSONArray(database.prompts))
        val categories = JSONArray()
        database.categories.forEach { category ->
            categories.put(
                JSONObject().apply {
                    put("id", category.id)
                    put("name", category.name)
                    put("icon", category.iconEmoji)
                    put("description", category.description)
                    put("words", JSONArray(category.words))
                }
            )
        }
        root.put("categories", categories)
        return root.toString()
    }

    internal fun decode(raw: String): SavedDatabase? {
        return try {
            val root = JSONObject(raw)
            val categories = ArrayList<Category>()
            val rawCategories = root.optJSONArray("categories") ?: return null
            for (i in 0 until rawCategories.length()) {
                val obj = rawCategories.optJSONObject(i) ?: continue
                val name = ContentRules.normalize(obj.optString("name"))
                if (name.length < 2) continue
                val words = ArrayList<String>()
                val rawWords = obj.optJSONArray("words")
                if (rawWords != null) {
                    for (j in 0 until rawWords.length()) {
                        rawWords.optString(j, "").let { if (it.isNotBlank()) words.add(it) }
                    }
                }
                val cleaned = ContentRules.dedupeWords(words)
                if (cleaned.isEmpty()) continue
                val id = obj.optString("id").ifBlank { ContentRules.slugify(name) }
                categories.add(
                    Category(
                        id = id,
                        name = name,
                        iconEmoji = obj.optString("icon").ifBlank { "✨" },
                        description = obj.optString("description").ifBlank { "Saved category" },
                        words = cleaned
                    )
                )
            }
            if (categories.isEmpty()) return null

            val prompts = ArrayList<String>()
            root.optJSONArray("prompts")?.let { array ->
                for (i in 0 until array.length()) {
                    array.optString(i, "").let { prompts.add(it) }
                }
            }
            val cleanedPrompts = ContentRules.dedupePrompts(prompts)
            SavedDatabase(
                categories = categories,
                prompts = cleanedPrompts.ifEmpty { defaultDatabase().prompts },
                lastUpdatedAt = root.optLong("lastUpdatedAt", 0L),
                totalUpdates = root.optInt("totalUpdates", 0)
            )
        } catch (_: Exception) {
            null
        }
    }

    data class MergeOutcome(val database: SavedDatabase, val addedItems: Int)

    companion object {
        const val PREFS_NAME = "imposter_party_word_db"
        private const val KEY_DATABASE = "saved_database_v1"
        const val NAMES_CATEGORY_NAME = "Famous Names"
    }
}
