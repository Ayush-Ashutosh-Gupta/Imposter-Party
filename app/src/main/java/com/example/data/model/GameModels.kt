package com.example.data.model

import androidx.compose.runtime.Immutable

enum class Role {
    CIVILIAN,
    IMPOSTER
}

@Immutable
data class Category(
    val id: String,
    val name: String,
    val iconEmoji: String,
    val description: String,
    val words: List<String>
)

@Immutable
data class PlayerSlot(
    val playerNumber: Int,
    val role: Role,
    val secretWord: String,
    val categoryName: String,
    val hasRevealedRole: Boolean = false,
    val name: String = ""
) {
    /** Host typed name, or the built-in slot label when the name is left empty. */
    val displayName: String
        get() = name.ifBlank { "Player #$playerNumber" }
}

enum class ImposterRatioMode(val label: String, val description: String) {
    BALANCED_AUTO("Auto Ratio (1 per 3-4 players)", "Calculates mathematically optimal imposter ratio"),
    SINGLE_IMPOSTER("1 Imposter (Classic)", "Exactly 1 secret imposter in the group"),
    TWO_IMPOSTERS("2 Imposters (Challenging)", "2 secret imposters working undercover"),
    THREE_IMPOSTERS("3 Imposters (Chaos)", "3 imposters for large parties")
}

@Immutable
data class GameState(
    val roundId: String = "",
    val category: Category? = null,
    val secretWord: String = "",
    val totalPlayers: Int = 6,
    val imposterCount: Int = 1,
    val hostPlays: Boolean = true,
    val playerSlots: List<PlayerSlot> = emptyList(),
    val isGameGenerated: Boolean = false,
    val firstSpeakerIndex: Int = 1,
    val isAllRevealed: Boolean = false,
    val hostPrompt: String = ""
) {
    fun isHostSlot(playerNumber: Int): Boolean = hostPlays && playerNumber == 1
}
