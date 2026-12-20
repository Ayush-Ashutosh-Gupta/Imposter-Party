package com.example.domain

import com.example.data.model.Category
import com.example.data.model.GameState
import com.example.data.model.ImposterRatioMode
import com.example.data.model.PlayerSlot
import com.example.data.model.Role
import kotlin.random.Random

object GameEngine {

    const val MAX_PLAYER_NAME_LENGTH = 20

    private val whitespaceRegex = Regex("\\s+")

    fun calculateImposters(playerCount: Int, mode: ImposterRatioMode, manualCount: Int = 1): Int {
        val maxImposters = ((playerCount - 1) / 2).coerceAtLeast(1)
        return when (mode) {
            ImposterRatioMode.BALANCED_AUTO -> {
                when {
                    playerCount <= 5 -> 1
                    playerCount <= 9 -> 2
                    playerCount <= 13 -> 3
                    else -> 4
                }.coerceIn(1, maxImposters)
            }
            ImposterRatioMode.SINGLE_IMPOSTER -> 1.coerceAtMost(maxImposters)
            ImposterRatioMode.TWO_IMPOSTERS -> 2.coerceAtMost(maxImposters)
            ImposterRatioMode.THREE_IMPOSTERS -> 3.coerceAtMost(maxImposters)
        }
    }

    fun generateNewGame(
        totalPlayers: Int,
        category: Category,
        imposterCount: Int,
        customSecretWord: String? = null,
        hostPlays: Boolean = true,
        avoidedWords: Set<String> = emptySet(),
        hostPrompt: String = "",
        playerNames: List<String> = emptyList()
    ): GameState {
        val safePlayerCount = totalPlayers.coerceIn(3, 15)
        val safeImposterCount = imposterCount.coerceIn(1, ((safePlayerCount - 1) / 2).coerceAtLeast(1))

        val chosenWord = if (!customSecretWord.isNullOrBlank()) {
            customSecretWord.trim()
        } else {
            pickFreshWord(category.words, avoidedWords)
        }

        val roundCode = (1000..9999).random().toString()
        val roundId = "R-$roundCode"

        // Pick distinct imposter slot numbers between 1 and safePlayerCount
        val allSlots = (1..safePlayerCount).toList().shuffled()
        val imposterSlots = allSlots.take(safeImposterCount).toSet()

        val slots = (1..safePlayerCount).map { slotNumber ->
            val isImposter = imposterSlots.contains(slotNumber)
            val role = if (isImposter) Role.IMPOSTER else Role.CIVILIAN

            PlayerSlot(
                playerNumber = slotNumber,
                role = role,
                secretWord = chosenWord,
                categoryName = category.name,
                hasRevealedRole = false,
                name = cleanPlayerName(playerNames.getOrNull(slotNumber - 1).orEmpty())
            )
        }

        val firstSpeaker = (1..safePlayerCount).random()

        return GameState(
            roundId = roundId,
            category = category,
            secretWord = chosenWord,
            totalPlayers = safePlayerCount,
            imposterCount = safeImposterCount,
            hostPlays = hostPlays,
            playerSlots = slots,
            isGameGenerated = true,
            firstSpeakerIndex = firstSpeaker,
            isAllRevealed = false,
            hostPrompt = hostPrompt
        )
    }

    private fun pickFreshWord(words: List<String>, avoidedWords: Set<String>): String {
        val cleanWords = words.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanWords.isEmpty()) return "Mystery Object"
        val avoidedLower = avoidedWords.map { it.lowercase() }.toSet()
        val freshPool = cleanWords.filter { it.lowercase() !in avoidedLower }
        val pool = if (freshPool.isNotEmpty()) freshPool else cleanWords
        return pool.randomOrNull() ?: "Mystery Object"
    }

    fun normalizeWordKey(word: String): String = word.trim().lowercase()

    /** Trim a host typed player name to one short line. An empty name keeps the default label. */
    fun cleanPlayerName(raw: String): String =
        raw.replace(whitespaceRegex, " ")
            .trim()
            .take(MAX_PLAYER_NAME_LENGTH)
}
