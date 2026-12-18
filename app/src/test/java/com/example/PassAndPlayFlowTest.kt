package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.Category
import com.example.domain.GameEngine
import com.example.ui.screens.PassAndPlayScreen
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class PassAndPlayFlowTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val category = Category(
    id = "animals",
    name = "Animals & Wildlife",
    iconEmoji = "🦁",
    description = "Test category",
    words = listOf("Penguin", "Chameleon", "Kangaroo", "Octopus")
  )

  @Test
  fun pass_and_play_flow_reveals_every_slot_and_starts_new_round() {
    val gameState = GameEngine.generateNewGame(
      totalPlayers = 3,
      category = category,
      imposterCount = 1
    )
    var newRoundClicks = 0

    composeTestRule.setContent {
      MyApplicationTheme {
        PassAndPlayScreen(
          gameState = gameState,
          onNewRound = { newRoundClicks += 1 },
          onBackToSetup = {}
        )
      }
    }

    repeat(3) {
      composeTestRule.onNodeWithTag("handoff_reveal_button").performClick()
      composeTestRule.onNodeWithTag("privacy_shield_dialog", useUnmergedTree = true)
        .assertIsDisplayed()
      composeTestRule.onNodeWithTag("reveal_role_button").performClick()
      composeTestRule.onNodeWithTag("done_reveal_button").performClick()
      composeTestRule.waitForIdle()
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag("new_round_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("new_round_button").performScrollTo().performClick()
    assertEquals(1, newRoundClicks)
  }
}
