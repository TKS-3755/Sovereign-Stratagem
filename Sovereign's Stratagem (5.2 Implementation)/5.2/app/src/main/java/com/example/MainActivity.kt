package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.ui.screens.*
import com.example.ui.theme.BentoBg
import com.example.ui.theme.SovereignTheme
import com.example.viewmodel.AppScreen
import com.example.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SovereignTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding(),
                    color = BentoBg
                ) {
                    SovereignApp(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun SovereignApp(viewModel: GameViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val savedGames by viewModel.savedGames.collectAsState()
    val completedMatches by viewModel.completedMatches.collectAsState()

    when (uiState.currentScreen) {
        AppScreen.MAIN_MENU -> {
            MainMenuScreen(
                activeMercenaries = uiState.activeMercenaries,
                autoFlipOnTurn = uiState.autoFlipOnTurn,
                brainStats = uiState.brainStats,
                onStartGame = { mode, faction, mercs, timer, autoFlip ->
                    viewModel.startNewGame(
                        gameMode = mode,
                        humanFaction = faction,
                        mercenaries = mercs,
                        timerSetting = timer,
                        autoFlip = autoFlip
                    )
                },
                onToggleAutoFlip = { viewModel.toggleAutoFlip() },
                onOpenBarracksSetup = { viewModel.setBarracksSetupDialog(true) },
                onOpenSaveLoad = { viewModel.setSaveLoadDialog(true) },
                onOpenHistory = { viewModel.navigateTo(AppScreen.MATCH_HISTORY) },
                onOpenCodex = { viewModel.navigateTo(AppScreen.CODEX) }
            )
        }

        AppScreen.IN_GAME -> {
            GameScreen(
                uiState = uiState,
                savedGames = savedGames,
                onSquareClicked = { coord -> viewModel.selectSquare(coord) },
                onDraftTargetClicked = { coord -> viewModel.dropDraftedUnit(coord) },
                onSelectDraftType = { type -> viewModel.selectDraftType(type) },
                onOpenCodexForType = { type -> viewModel.navigateTo(AppScreen.CODEX, type) },
                onOpenCodex = { viewModel.navigateTo(AppScreen.CODEX) },
                onToggleSpectatorPause = { viewModel.toggleSpectatorPause() },
                onStepSpectator = { viewModel.stepSpectatorMove() },
                onSetSpectatorSpeed = { delayMs -> viewModel.setSpectatorSpeed(delayMs) },
                onToggleSound = { viewModel.toggleSound() },
                onUndo = { viewModel.undoMove() },
                onFlipBoard = { viewModel.flipBoard() },
                onResign = { viewModel.resignActivePlayer() },
                onRematch = { viewModel.startNewGame() },
                onSaveGame = { title -> viewModel.saveCurrentGame(title) },
                onLoadGame = { record -> viewModel.loadGame(record) },
                onDeleteSavedGame = { id -> viewModel.deleteSavedGame(id) },
                onImportFen = { fen -> viewModel.loadFromFen(fen) },
                onOpenSaveLoad = { viewModel.setSaveLoadDialog(true) },
                onCloseSaveLoad = { viewModel.setSaveLoadDialog(false) },
                onMainMenu = { viewModel.navigateTo(AppScreen.MAIN_MENU) }
            )
        }

        AppScreen.CODEX -> {
            CodexScreen(
                initialType = uiState.codexTargetType,
                onBack = {
                    val prevScreen = if (uiState.gameState.moveHistory.isNotEmpty()) AppScreen.IN_GAME else AppScreen.MAIN_MENU
                    viewModel.navigateTo(prevScreen)
                }
            )
        }

        AppScreen.MATCH_HISTORY -> {
            MatchHistoryScreen(
                matchHistory = completedMatches,
                onDeleteMatch = { id -> viewModel.deleteSavedGame(id) },
                onClearAllHistory = { viewModel.clearMatchHistory() },
                onBack = { viewModel.navigateTo(AppScreen.MAIN_MENU) }
            )
        }
    }

    if (uiState.showBarracksSetup) {
        BarracksSetupDialog(
            initialSelection = uiState.activeMercenaries,
            onConfirm = { selectedMercs -> viewModel.updateMercenaries(selectedMercs) },
            onDismiss = { viewModel.setBarracksSetupDialog(false) }
        )
    }

    if (uiState.showSaveLoadDialog && uiState.currentScreen == AppScreen.MAIN_MENU) {
        SaveLoadDialog(
            currentGameState = null,
            savedGames = savedGames,
            onSaveGame = {},
            onLoadGame = { record -> viewModel.loadGame(record) },
            onDeleteGame = { id -> viewModel.deleteSavedGame(id) },
            onImportFen = { fen -> viewModel.loadFromFen(fen) },
            onDismiss = { viewModel.setSaveLoadDialog(false) }
        )
    }
}
