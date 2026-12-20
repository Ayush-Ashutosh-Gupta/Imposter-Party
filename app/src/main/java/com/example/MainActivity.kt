package com.example

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiFailure
import com.example.data.ai.AiResult
import com.example.data.ai.ImposterAi
import com.example.data.model.Category
import com.example.data.model.GameState
import com.example.data.repository.DatabaseUpdateResult
import com.example.data.repository.WordBank
import com.example.data.repository.WordDatabaseRepository
import com.example.domain.GameEngine
import com.example.ui.screens.HostSetupScreen
import com.example.ui.screens.PassAndPlayScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

enum class Screen {
    SETUP,
    GAME,
    SETTINGS
}

private const val BACKGROUND_REFRESH_COOLDOWN_MS = 30_000L
private const val BACKGROUND_REFRESH_RETRY_MS = 120_000L
private const val CUSTOM_CATEGORY_ID = "custom"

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
    val context = LocalContext.current
    val repository = remember(context) {
        WordDatabaseRepository(context.applicationContext)
    }
    val initialDatabase = remember(repository) { repository.loadDatabase() }

    var database by remember { mutableStateOf(initialDatabase) }
    var currentScreen by remember { mutableStateOf(Screen.SETUP) }
    var usedWords by remember { mutableStateOf(setOf<String>()) }

    var gameState by remember {
        mutableStateOf(
            GameEngine.generateNewGame(
                totalPlayers = 6,
                category = initialDatabase.categories.first(),
                imposterCount = 1,
                hostPrompt = initialDatabase.prompts.firstOrNull().orEmpty()
            )
        )
    }

    // Setup choices remembered between rounds
    var setupTotalPlayers by remember { mutableIntStateOf(6) }
    var setupImposterCount by remember { mutableIntStateOf(1) }
    var setupHostPlays by remember { mutableStateOf(true) }
    var setupCategoryId by remember { mutableStateOf(initialDatabase.categories.first().id) }
    var setupCustomCategory by remember { mutableStateOf<Category?>(null) }
    var setupCustomWord by remember { mutableStateOf<String?>(null) }
    var setupPlayerNames by remember { mutableStateOf(List(15) { "" }) }

    // Shown on the game screen when an online content refresh could not connect.
    var contentNotice by remember { mutableStateOf<AiFailure?>(null) }

    // Settings state
    var isUpdatingDatabase by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<DatabaseUpdateResult?>(null) }

    // Silent background refresh state
    var lastRefreshAttempt by remember { mutableLongStateOf(0L) }
    var isRoundRefreshing by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    fun refreshContentInBackground() {
        val now = SystemClock.elapsedRealtime()
        if (isRoundRefreshing || isUpdatingDatabase) return
        // A failed refresh waits longer, so a phone with no signal does not ask again on every round.
        val cooldown = if (contentNotice == null) {
            BACKGROUND_REFRESH_COOLDOWN_MS
        } else {
            BACKGROUND_REFRESH_RETRY_MS
        }
        if (lastRefreshAttempt != 0L && now - lastRefreshAttempt < cooldown) return
        lastRefreshAttempt = now
        isRoundRefreshing = true
        val snapshot = database
        scope.launch {
            val result = repository.updateDatabase {
                ImposterAi.fetchFreshContent(snapshot.categories, snapshot.prompts)
            }
            if (result.success) {
                database = result.database
                contentNotice = null
            } else {
                contentNotice = result.failure
            }
            isRoundRefreshing = false
        }
    }

    fun resolveCategory(categoryId: String, customCategory: Category?): Category {
        if (categoryId == CUSTOM_CATEGORY_ID && customCategory != null) return customCategory
        return database.categories.firstOrNull { it.id == categoryId }
            ?: database.categories.firstOrNull()
            ?: customCategory
            ?: gameState.category
            ?: WordBank.defaultCategories.first()
    }

    fun pickPrompt(previous: String): String {
        val prompts = database.prompts
        if (prompts.isEmpty()) return ""
        if (prompts.size == 1) return prompts.first()
        val fresh = prompts.filter { it != previous }
        return (fresh.ifEmpty { prompts }).random()
    }

    fun generateRound(
        totalPlayers: Int,
        category: Category,
        imposterCount: Int,
        customWord: String?,
        hostPlays: Boolean,
        playerNames: List<String> = setupPlayerNames
    ): GameState {
        val prompt = pickPrompt(gameState.hostPrompt)
        val next = GameEngine.generateNewGame(
            totalPlayers = totalPlayers,
            category = category,
            imposterCount = imposterCount,
            customSecretWord = customWord,
            hostPlays = hostPlays,
            avoidedWords = usedWords,
            hostPrompt = prompt,
            playerNames = playerNames
        )
        usedWords = usedWords + GameEngine.normalizeWordKey(next.secretWord)
        return next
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
                    if (currentScreen != Screen.SETTINGS) {
                        IconButton(
                            onClick = {
                                updateResult = null
                                currentScreen = Screen.SETTINGS
                            },
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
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
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "ScreenTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { screen ->
            when (screen) {
                Screen.SETUP -> {
                    HostSetupScreen(
                        onGenerateGame = { totalPlayers, category, imposterCount, customWord, hostPlays, playerNames ->
                            val resolved = if (category.id == CUSTOM_CATEGORY_ID) {
                                category
                            } else {
                                database.categories.firstOrNull { it.id == category.id } ?: category
                            }
                            setupTotalPlayers = totalPlayers
                            setupImposterCount = imposterCount
                            setupHostPlays = hostPlays
                            setupCategoryId = resolved.id
                            setupCustomCategory = if (resolved.id == CUSTOM_CATEGORY_ID) resolved else null
                            setupCustomWord = customWord
                            setupPlayerNames = playerNames

                            gameState = generateRound(
                                totalPlayers = totalPlayers,
                                category = resolved,
                                imposterCount = imposterCount,
                                customWord = customWord,
                                hostPlays = hostPlays,
                                playerNames = playerNames
                            )
                            currentScreen = Screen.GAME
                            refreshContentInBackground()
                        },
                        categories = database.categories,
                        initialPlayerNames = setupPlayerNames
                    )
                }

                Screen.GAME -> {
                    val state = gameState
                    key(state.roundId) {
                        PassAndPlayScreen(
                            gameState = state,
                            contentNotice = contentNotice,
                            onRetryContent = { contentNotice = null; refreshContentInBackground() },
                            onDismissNotice = { contentNotice = null },
                            onNewRound = {
                                val resolved = resolveCategory(setupCategoryId, setupCustomCategory)
                                val customWord = if (resolved.id == CUSTOM_CATEGORY_ID) setupCustomWord else null
                                gameState = generateRound(
                                    totalPlayers = setupTotalPlayers,
                                    category = resolved,
                                    imposterCount = setupImposterCount,
                                    customWord = customWord,
                                    hostPlays = setupHostPlays
                                )
                                refreshContentInBackground()
                            },
                            onBackToSetup = {
                                currentScreen = Screen.SETUP
                            }
                        )
                    }
                }

                Screen.SETTINGS -> {
                    SettingsScreen(
                        database = database,
                        isUpdating = isUpdatingDatabase || isRoundRefreshing,
                        lastResult = updateResult,
                        onUpdateDatabase = {
                            if (!isUpdatingDatabase && !isRoundRefreshing) {
                                isUpdatingDatabase = true
                                updateResult = null
                                val snapshot = database
                                scope.launch {
                                    val result = repository.updateDatabase {
                                        ImposterAi.fetchFreshContent(snapshot.categories, snapshot.prompts)
                                    }
                                    if (result.success) {
                                        database = result.database
                                        contentNotice = null
                                    }
                                    updateResult = result
                                    isUpdatingDatabase = false
                                }
                            }
                        },
                        onBack = {
                            currentScreen = if (gameState.isGameGenerated) Screen.GAME else Screen.SETUP
                        }
                    )
                }
            }
        }
    }
}
