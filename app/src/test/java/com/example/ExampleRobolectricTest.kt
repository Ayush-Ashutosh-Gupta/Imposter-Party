package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiContent
import com.example.data.ai.AiContentParser
import com.example.data.ai.AiFailure
import com.example.data.ai.AiResult
import com.example.data.ai.ImposterAi
import com.example.data.model.Category
import com.example.data.model.ImposterRatioMode
import com.example.data.model.Role
import com.example.data.repository.DatabaseUpdateResult
import com.example.data.repository.SavedDatabase
import com.example.data.repository.WordBank
import com.example.data.repository.WordDatabaseRepository
import com.example.domain.GameEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private val sampleCategory = Category(
    id = "animals",
    name = "Animals & Wildlife",
    iconEmoji = "🦁",
    description = "Test category",
    words = listOf("Penguin", "Chameleon", "Kangaroo", "Octopus")
  )

  @Test
  fun read_string_from_context() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Imposter Party", context.getString(R.string.app_name))
  }

  @Test
  fun test_game_engine_role_distribution() {
    val gameState = GameEngine.generateNewGame(
      totalPlayers = 7,
      category = sampleCategory,
      imposterCount = 2
    )

    assertEquals(7, gameState.playerSlots.size)
    assertEquals(2, gameState.playerSlots.count { it.role == Role.IMPOSTER })
    assertEquals(5, gameState.playerSlots.count { it.role == Role.CIVILIAN })
    assertEquals((1..7).toList(), gameState.playerSlots.map { it.playerNumber })
    assertTrue(gameState.isGameGenerated)
    assertTrue(gameState.isHostSlot(1))
    assertFalse(gameState.isHostSlot(2))

    // Pass-and-play reveal data is complete for every slot.
    gameState.playerSlots.forEach { slot ->
      assertTrue(slot.secretWord.isNotBlank())
      assertEquals(gameState.secretWord, slot.secretWord)
      assertEquals("Animals & Wildlife", slot.categoryName)
      assertFalse(slot.hasRevealedRole)
    }
  }

  @Test
  fun test_host_not_playing_has_no_host_slot() {
    val gameState = GameEngine.generateNewGame(
      totalPlayers = 5,
      category = sampleCategory,
      imposterCount = 1,
      hostPlays = false
    )

    assertFalse(gameState.hostPlays)
    gameState.playerSlots.forEach { slot ->
      assertFalse(gameState.isHostSlot(slot.playerNumber))
    }
  }

  @Test
  fun test_player_names_are_optional_and_used_everywhere() {
    val named = GameEngine.generateNewGame(
      totalPlayers = 4,
      category = sampleCategory,
      imposterCount = 1,
      playerNames = listOf("  Ada  ", "", "Grace Hopper", "Lin")
    )

    assertEquals("Ada", named.playerSlots[0].name)
    assertEquals("Ada", named.playerSlots[0].displayName)
    // Empty name falls back to the default label.
    assertEquals("", named.playerSlots[1].name)
    assertEquals("Player #2", named.playerSlots[1].displayName)
    assertEquals("Grace Hopper", named.playerSlots[2].displayName)

    // Missing names and long names stay safe.
    val shortList = GameEngine.generateNewGame(
      totalPlayers = 3,
      category = sampleCategory,
      imposterCount = 1,
      playerNames = listOf("A".repeat(60), "Bob")
    )
    assertEquals(GameEngine.MAX_PLAYER_NAME_LENGTH, shortList.playerSlots[0].name.length)
    assertEquals("Bob", shortList.playerSlots[1].name)
    assertEquals("Player #3", shortList.playerSlots[2].displayName)

    // No names at all keeps the built-in labels.
    val unnamed = GameEngine.generateNewGame(totalPlayers = 3, category = sampleCategory, imposterCount = 1)
    assertEquals(listOf("Player #1", "Player #2", "Player #3"), unnamed.playerSlots.map { it.displayName })
  }

  @Test
  fun test_calculate_imposters() {
    assertEquals(1, GameEngine.calculateImposters(4, ImposterRatioMode.BALANCED_AUTO))
    assertEquals(2, GameEngine.calculateImposters(7, ImposterRatioMode.BALANCED_AUTO))
    assertEquals(1, GameEngine.calculateImposters(12, ImposterRatioMode.SINGLE_IMPOSTER))
    assertEquals(2, GameEngine.calculateImposters(10, ImposterRatioMode.TWO_IMPOSTERS))
    // Maximum would be 3 imposters for 7 players, so 4 is clamped to 3.
    assertEquals(3, GameEngine.calculateImposters(7, ImposterRatioMode.THREE_IMPOSTERS))
  }

  @Test
  fun test_avoided_words_are_not_repeated() {
    val avoided = setOf("Penguin", "Chameleon", "Kangaroo")
    val gameState = GameEngine.generateNewGame(
      totalPlayers = 6,
      category = sampleCategory,
      imposterCount = 1,
      avoidedWords = avoided
    )

    assertEquals("Octopus", gameState.secretWord)

    // When every word was already used, the engine still returns a valid word.
    val allAvoided = sampleCategory.words.map { GameEngine.normalizeWordKey(it) }.toSet()
    val fallbackState = GameEngine.generateNewGame(
      totalPlayers = 6,
      category = sampleCategory,
      imposterCount = 1,
      avoidedWords = allAvoided
    )
    assertTrue(fallbackState.secretWord in sampleCategory.words)
  }

  @Test
  fun test_custom_word_and_prompt_are_used() {
    val gameState = GameEngine.generateNewGame(
      totalPlayers = 4,
      category = sampleCategory,
      imposterCount = 1,
      customSecretWord = "  Moonlight  ",
      hostPrompt = "Give a one word clue."
    )

    assertEquals("Moonlight", gameState.secretWord)
    assertEquals("Give a one word clue.", gameState.hostPrompt)
  }

  @Test
  fun test_ai_content_parser_valid_json() {
    val raw = """
      {
        "categories": [
          {"name": "Space Trivia", "icon": "🚀", "words": ["Astronaut", "Black Hole", "Astronaut", "Thing", "Nebula"]}
        ],
        "names": ["Ada Lovelace", "Sherlock Holmes", "Ada Lovelace"],
        "prompts": ["Describe your word as a movie trailer voiceover.", "Describe your word as a movie trailer voiceover."]
      }
    """.trimIndent()

    val content = AiContentParser.parse(raw, listOf("Animals & Wildlife"))
    assertNotNull(content)
    assertEquals(1, content!!.categories.size)
    val space = content.categories.first()
    assertEquals("Space Trivia", space.name)
    assertEquals(listOf("Astronaut", "Black Hole", "Nebula"), space.words)
    assertEquals(listOf("Ada Lovelace", "Sherlock Holmes"), content.names)
    assertEquals(1, content.prompts.size)
  }

  @Test
  fun test_ai_content_parser_handles_fences_and_invalid_input() {
    val fenced = "```json\n{\"categories\":[{\"name\":\"Retro Games\",\"words\":[\"Pac-Man\",\"Tetris\"]}]}\n```"
    val content = AiContentParser.parse(fenced)
    assertNotNull(content)
    assertEquals("Retro Games", content!!.categories.first().name)

    assertNull(AiContentParser.parse("not json at all"))
    assertNull(AiContentParser.parse(""))
    assertNull(AiContentParser.parse("{\"categories\":[]}"))
    assertNull(AiContentParser.parse("{\"categories\":[{\"name\":\"Empty\",\"words\":[\"thing\",\"stuff\"]}]}"))
  }

  @Test
  fun test_parse_completion_body() {
    val chat = """{"choices":[{"message":{"role":"assistant","content":"{\"names\":[\"Mozart\"]}"}}]}"""
    assertEquals("{\"names\":[\"Mozart\"]}", ImposterAi.parseCompletionBody(chat))

    val arrayContent = """{"choices":[{"message":{"content":[{"type":"text","text":"{\"names\":"},{"type":"text","text":"[\"Mozart\"]}"}]}}]}"""
    assertEquals("{\"names\":[\"Mozart\"]}", ImposterAi.parseCompletionBody(arrayContent))

    val plain = "{\"categories\":[]}"
    assertEquals(plain, ImposterAi.parseCompletionBody(plain))

    assertNull(ImposterAi.parseCompletionBody(""))
    assertNull(ImposterAi.parseCompletionBody("{\"error\":\"rate limit\"}"))
  }

  @Test
  fun test_database_update_merges_saves_and_reloads() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = WordDatabaseRepository(context) { 123456L }

    val initial = repository.loadDatabase()
    assertTrue(initial.categories.isNotEmpty())
    val initialWords = initial.totalWords

    val fresh = AiContent(
      categories = listOf(
        Category(
          id = "ai_space",
          name = "Space Trivia",
          iconEmoji = "🚀",
          description = "",
          words = listOf("Astronaut", "Black Hole", "Comet")
        ),
        Category(
          id = "ai_movies",
          name = initial.categories.first().name,
          iconEmoji = "🎬",
          description = "",
          words = listOf("Inception", "Brand New Movie", "Another New Movie")
        )
      ),
      names = listOf("Ada Lovelace", "Sherlock Holmes"),
      prompts = listOf("Act out your word without speaking.")
    )

    val result = repository.updateDatabase { AiResult(content = fresh) }
    assertTrue(result.success)
    assertEquals(AiFailure.NONE, result.failure)
    // 3 space words + 2 new movie words + 2 names + 1 prompt
    assertEquals(8, result.addedItems)
    assertEquals(123456L, result.database.lastUpdatedAt)
    assertEquals(1, result.database.totalUpdates)

    val space = result.database.categories.first { it.name == "Space Trivia" }
    assertEquals(listOf("Astronaut", "Black Hole", "Comet"), space.words)
    val movieCategory = result.database.categories.first { it.name == initial.categories.first().name }
    assertTrue(movieCategory.words.contains("Inception"))
    assertTrue(movieCategory.words.contains("Brand New Movie"))
    assertEquals(initial.categories.first().words.size + 2, movieCategory.words.size)
    val names = result.database.categories.first { it.name == WordDatabaseRepository.NAMES_CATEGORY_NAME }
    assertTrue(names.words.containsAll(listOf("Ada Lovelace", "Sherlock Holmes")))
    assertEquals(initial.totalPrompts + 1, result.database.totalPrompts)

    // Saved on device: a new repository instance loads the updated set.
    val reloaded = WordDatabaseRepository(context).loadDatabase()
    assertEquals(initialWords + 7, reloaded.totalWords)
    assertTrue(reloaded.categories.any { it.name == "Space Trivia" })
    assertTrue(reloaded.prompts.contains("Act out your word without speaking."))

    // Duplicate update adds nothing new.
    val second = repository.updateDatabase { AiResult(content = fresh) }
    assertTrue(second.success)
    assertEquals(0, second.addedItems)
    assertEquals(2, second.database.totalUpdates)
  }

  @Test
  fun test_database_update_failure_keeps_saved_data() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = WordDatabaseRepository(context) { 999L }
    repository.saveDatabase(
      SavedDatabase(
        categories = listOf(sampleCategory),
        prompts = listOf("Give one clue only."),
        lastUpdatedAt = 55L,
        totalUpdates = 1
      )
    )

    val failed: DatabaseUpdateResult = repository.updateDatabase { AiResult(failure = AiFailure.OFFLINE) }
    assertFalse(failed.success)
    assertEquals(AiFailure.OFFLINE, failed.failure)
    assertEquals(0, failed.addedItems)
    assertEquals(55L, failed.database.lastUpdatedAt)
    assertEquals(1, failed.database.totalUpdates)

    val reloaded = repository.loadDatabase()
    assertEquals(listOf("Give one clue only."), reloaded.prompts)
    assertEquals(sampleCategory.words, reloaded.categories.first().words)
  }

  @Test
  fun test_database_update_empty_content_reports_failure() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = WordDatabaseRepository(context) { 999L }

    val empty = repository.updateDatabase { AiResult(content = null, failure = AiFailure.BUSY) }
    assertFalse(empty.success)
    assertEquals(AiFailure.BUSY, empty.failure)

    // A fetch that throws counts as offline, never as a crash.
    val crashed = repository.updateDatabase { throw IllegalStateException("no network") }
    assertFalse(crashed.success)
    assertEquals(AiFailure.OFFLINE, crashed.failure)
  }

  @Test
  fun test_database_caps_stay_lightweight() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = WordDatabaseRepository(context)
    val manyWords = (1..80).map { "Unique Word $it" }
    val manyPrompts = (1..20).map { "Give a special clue about the word number $it." }

    val result = repository.updateDatabase {
      AiResult(
        content = AiContent(
          categories = listOf(
            Category(id = "ai_big", name = "Big Category", iconEmoji = "✨", description = "", words = manyWords)
          ),
          names = emptyList(),
          prompts = manyPrompts
        )
      )
    }
    assertTrue(result.success)
    val category = result.database.categories.first { it.name == "Big Category" }
    assertEquals(48, category.words.size)
    assertTrue(result.database.prompts.size <= 12)
  }
}
