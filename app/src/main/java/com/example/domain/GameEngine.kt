package com.example.domain

import com.example.data.model.Category
import com.example.data.model.GameState
import com.example.data.model.ImposterRatioMode
import com.example.data.model.PlayerSlot
import com.example.data.model.Role
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.random.Random

object GameEngine {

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
        customSecretWord: String? = null
    ): GameState {
        val safePlayerCount = totalPlayers.coerceIn(3, 15)
        val safeImposterCount = imposterCount.coerceIn(1, ((safePlayerCount - 1) / 2).coerceAtLeast(1))
        
        val chosenWord = if (!customSecretWord.isNullOrBlank()) {
            customSecretWord.trim()
        } else {
            category.words.randomOrNull() ?: "Mystery Object"
        }

        val roundCode = (1000..9999).random().toString()
        val roundId = "R-$roundCode"

        // Pick distinct imposter slot numbers between 1 and safePlayerCount
        val allSlots = (1..safePlayerCount).toList().shuffled()
        val imposterSlots = allSlots.take(safeImposterCount).toSet()

        val slots = (1..safePlayerCount).map { slotNumber ->
            val isImposter = imposterSlots.contains(slotNumber)
            val role = if (isImposter) Role.IMPOSTER else Role.CIVILIAN
            val wordToDisplay = if (isImposter) "IMPOSTER" else chosenWord
            
            val payload = buildQrPayload(
                roundId = roundId,
                playerNumber = slotNumber,
                role = role,
                categoryName = category.name,
                secretWord = wordToDisplay
            )

            PlayerSlot(
                playerNumber = slotNumber,
                role = role,
                secretWord = chosenWord,
                categoryName = category.name,
                qrPayload = payload,
                isChecked = false
            )
        }

        val firstSpeaker = (1..safePlayerCount).random()

        return GameState(
            roundId = roundId,
            category = category,
            secretWord = chosenWord,
            totalPlayers = safePlayerCount,
            imposterCount = safeImposterCount,
            playerSlots = slots,
            isGameGenerated = true,
            isHostRevealed = false,
            firstSpeakerIndex = firstSpeaker,
            isAllRevealed = false
        )
    }

    fun buildQrPayload(
        roundId: String,
        playerNumber: Int,
        role: Role,
        categoryName: String,
        secretWord: String
    ): String {
        return if (role == Role.IMPOSTER) {
            """
            🎭 PLAYER #$playerNumber ROLE CARD
            ══════════════════════
            🚨 ROLE: IMPOSTER
            📂 CATEGORY: $categoryName
            🔑 SECRET WORD: ??? (UNKNOWN)
            ══════════════════════
            🤫 You do NOT know the word!
            Bluff your clues, blend in, and don't get caught!
            [Round: $roundId]
            """.trimIndent()
        } else {
            """
            🎭 PLAYER #$playerNumber ROLE CARD
            ══════════════════════
            👥 ROLE: CIVILIAN
            📂 CATEGORY: $categoryName
            🔑 SECRET WORD: $secretWord
            ══════════════════════
            💡 Give subtle clues about the secret word.
            Find and vote out the Imposter!
            [Round: $roundId]
            """.trimIndent()
        }
    }

    data class DecodedRolePayload(
        val roundId: String,
        val playerNumber: Int,
        val role: Role,
        val category: String,
        val secretWord: String
    )

    fun parseQrPayload(payload: String): DecodedRolePayload? {
        return try {
            val text = payload.trim()
            if (text.contains("PLAYER #") || text.contains("ROLE:")) {
                val playerNumRegex = Regex("""PLAYER #(\d+)""")
                val playerMatch = playerNumRegex.find(text)
                val playerNum = playerMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1

                val isImposter = text.contains("ROLE: IMPOSTER") || text.contains("IMPOSTER")
                val role = if (isImposter) Role.IMPOSTER else Role.CIVILIAN

                val catRegex = Regex("""CATEGORY:\s*(.+)""")
                val catMatch = catRegex.find(text)
                val cat = catMatch?.groupValues?.get(1)?.trim() ?: "General"

                val wordRegex = Regex("""SECRET WORD:\s*(.+)""")
                val wordMatch = wordRegex.find(text)
                val rawWord = wordMatch?.groupValues?.get(1)?.trim() ?: (if (isImposter) "IMPOSTER" else "Secret Word")
                val word = if (rawWord.startsWith("???")) "IMPOSTER" else rawWord

                val roundRegex = Regex("""\[Round:\s*(.+)\]""")
                val roundMatch = roundRegex.find(text)
                val round = roundMatch?.groupValues?.get(1)?.trim() ?: "R-1001"

                return DecodedRolePayload(
                    roundId = round,
                    playerNumber = playerNum,
                    role = role,
                    category = cat,
                    secretWord = word
                )
            }

            if (!payload.contains("player=") && !payload.contains("role=")) {
                return null
            }
            val uriParams = payload.substringAfter("?", "")
            if (uriParams.isEmpty()) return null
            
            val map = uriParams.split("&").associate { param ->
                val parts = param.split("=", limit = 2)
                if (parts.size == 2) parts[0] to URLDecoder.decode(parts[1], StandardCharsets.UTF_8.toString())
                else parts[0] to ""
            }

            val round = map["round"] ?: "Unknown"
            val player = map["player"]?.toIntOrNull() ?: 1
            val roleStr = map["role"] ?: "CIVILIAN"
            val role = if (roleStr.equals("IMPOSTER", ignoreCase = true)) Role.IMPOSTER else Role.CIVILIAN
            val cat = map["cat"] ?: "General"
            val word = map["w"] ?: map["word"] ?: (if (role == Role.IMPOSTER) "IMPOSTER" else "Secret Word")

            DecodedRolePayload(
                roundId = round,
                playerNumber = player,
                role = role,
                category = cat,
                secretWord = word
            )
        } catch (_: Exception) {
            null
        }
    }
}
