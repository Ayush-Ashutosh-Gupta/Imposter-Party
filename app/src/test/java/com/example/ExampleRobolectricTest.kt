package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ImposterRatioMode
import com.example.data.model.Role
import com.example.data.repository.WordBank
import com.example.domain.GameEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun read_string_from_context() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Imposter Party", appName)
  }

  @Test
  fun test_game_engine_role_distribution() {
    val category = WordBank.defaultCategories[0]
    val totalPlayers = 7
    val imposterCount = 2

    val gameState = GameEngine.generateNewGame(
      totalPlayers = totalPlayers,
      category = category,
      imposterCount = imposterCount
    )

    assertEquals(totalPlayers, gameState.playerSlots.size)
    val actualImposters = gameState.playerSlots.count { it.role == Role.IMPOSTER }
    val actualCivilians = gameState.playerSlots.count { it.role == Role.CIVILIAN }

    assertEquals(2, actualImposters)
    assertEquals(5, actualCivilians)

    // Verify QR payloads are populated for all slots
    gameState.playerSlots.forEach { slot ->
      assertTrue(slot.qrPayload.isNotBlank())
      assertTrue(slot.qrPayload.contains(gameState.roundId))
      assertTrue(slot.qrPayload.contains("PLAYER #${slot.playerNumber}"))
    }
  }

  @Test
  fun test_qr_payload_decode() {
    val payload = GameEngine.buildQrPayload(
      roundId = "R-1001",
      playerNumber = 3,
      role = Role.CIVILIAN,
      categoryName = "Animals & Wildlife",
      secretWord = "Penguin"
    )

    val decoded = GameEngine.parseQrPayload(payload)
    assertNotNull(decoded)
    assertEquals("R-1001", decoded?.roundId)
    assertEquals(3, decoded?.playerNumber)
    assertEquals(Role.CIVILIAN, decoded?.role)
    assertEquals("Animals & Wildlife", decoded?.category)
    assertEquals("Penguin", decoded?.secretWord)
  }
}
