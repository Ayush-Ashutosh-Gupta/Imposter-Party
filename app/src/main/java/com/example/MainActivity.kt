package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Category
import com.example.data.model.GameState
import com.example.data.repository.WordBank
import com.example.domain.GameEngine
import com.example.ui.screens.HostSetupScreen
import com.example.ui.screens.QrBoardScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.MyApplicationTheme

enum class Screen {
    SETUP,
    BOARD,
    DECODER
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                ImposterPartyApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImposterPartyApp() {
    var currentScreen by remember { mutableStateOf(Screen.SETUP) }
    var currentCategory by remember { mutableStateOf(WordBank.defaultCategories[0]) }
    var currentTotalPlayers by remember { mutableStateOf(6) }
    var currentImposterCount by remember { mutableStateOf(1) }
    var currentCustomWord by remember { mutableStateOf<String?>(null) }

    var gameState by remember {
        mutableStateOf(
            GameEngine.generateNewGame(
                totalPlayers = 6,
                category = WordBank.defaultCategories[0],
                imposterCount = 1
            )
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("main_scaffold"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "IMPOSTER PARTY",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                    )
                },
                actions = {
                    if (currentScreen != Screen.DECODER) {
                        IconButton(
                            onClick = { currentScreen = Screen.DECODER },
                            modifier = Modifier.testTag("open_decoder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "Role Decoder Tool",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "ScreenTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { screen ->
            when (screen) {
                Screen.SETUP -> {
                    HostSetupScreen(
                        onGenerateGame = { totalPlayers, category, imposterCount, customWord ->
                            currentTotalPlayers = totalPlayers
                            currentCategory = category
                            currentImposterCount = imposterCount
                            currentCustomWord = customWord

                            gameState = GameEngine.generateNewGame(
                                totalPlayers = totalPlayers,
                                category = category,
                                imposterCount = imposterCount,
                                customSecretWord = customWord
                            )
                            currentScreen = Screen.BOARD
                        }
                    )
                }

                Screen.BOARD -> {
                    QrBoardScreen(
                        gameState = gameState,
                        onNewRound = {
                            gameState = GameEngine.generateNewGame(
                                totalPlayers = currentTotalPlayers,
                                category = currentCategory,
                                imposterCount = currentImposterCount,
                                customSecretWord = currentCustomWord
                            )
                        },
                        onBackToSetup = {
                            currentScreen = Screen.SETUP
                        },
                        onSlotCheckedToggled = { playerNumber ->
                            val updatedSlots = gameState.playerSlots.map { slot ->
                                if (slot.playerNumber == playerNumber) {
                                    slot.copy(isChecked = !slot.isChecked)
                                } else slot
                            }
                            gameState = gameState.copy(playerSlots = updatedSlots)
                        }
                    )
                }

                Screen.DECODER -> {
                    ScannerScreen(
                        onBack = {
                            currentScreen = if (gameState.isGameGenerated) Screen.BOARD else Screen.SETUP
                        }
                    )
                }
            }
        }
    }
}
