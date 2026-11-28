package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEffects
import com.example.data.MatchRecord
import com.example.data.MatchRepository
import com.example.data.SovereignDatabase
import com.example.engine.CloudBrainStats
import com.example.engine.FirebaseMctsService
import com.example.engine.MctsMoveResult
import com.example.engine.RulesEngine
import com.example.engine.SovereignAI
import com.example.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppScreen {
    MAIN_MENU,
    IN_GAME,
    CODEX,
    MATCH_HISTORY
}

enum class GameMode(val displayName: String) {
    VS_AI("Play vs Sovereign MCTS AI"),
    PASS_AND_PLAY("Pass & Play (2 Players)"),
    AI_VS_AI("MCTS Self-Play (Train Cloud Brain)")
}

enum class MatchTimer(val seconds: Int?, val displayName: String) {
    CASUAL(null, "Casual (No Clock)"),
    RAPID_5(300, "5 Min Rapid"),
    BLITZ_10(600, "10 Min Blitz"),
    STANDARD_15(900, "15 Min Standard")
}

data class GameUiState(
    val gameState: GameState = GameState.createInitial(),
    val currentScreen: AppScreen = AppScreen.MAIN_MENU,
    val gameMode: GameMode = GameMode.VS_AI,
    val humanFaction: Faction = Faction.WHITE,
    val isAiThinking: Boolean = false,
    val lastAiCommentary: String? = null,
    val lastMctsResult: MctsMoveResult? = null,
    val brainStats: CloudBrainStats = CloudBrainStats(),
    val isSpectatorPaused: Boolean = false,
    val spectatorDelayMs: Long = 800L,
    val selectedCoord: Coordinate? = null,
    val validMovesForSelected: List<Move> = emptyList(),
    val selectedDraftType: PieceType? = null,
    val validDropCoords: List<Coordinate> = emptyList(),
    val isBoardFlipped: Boolean = false,
    val autoFlipOnTurn: Boolean = false,
    val isSoundMuted: Boolean = false,
    val showBarracksSetup: Boolean = false,
    val showSaveLoadDialog: Boolean = false,
    val showEndDialog: Boolean = false,
    val matchTimerSetting: MatchTimer = MatchTimer.CASUAL,
    val whiteTimeRemaining: Int? = null,
    val blackTimeRemaining: Int? = null,
    val activeMercenaries: List<PieceType> = listOf(PieceType.CAVALRY, PieceType.ARTILLERY, PieceType.RANGER),
    val codexTargetType: PieceType? = null,
    val undoStack: List<GameState> = emptyList()
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SovereignDatabase.getInstance(application)
    private val repository = MatchRepository(database.matchDao())
    val firebaseMctsService = FirebaseMctsService(application, database.mctsDao())

    val savedGames: StateFlow<List<MatchRecord>>
    val completedMatches: StateFlow<List<MatchRecord>>

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var aiTurnJob: Job? = null
    private val matchTrajectory = mutableListOf<Pair<GameState, Move>>()

    init {
        savedGames = repository.savedGames.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        completedMatches = repository.completedMatches.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Observe Firebase MCTS collective stats
        viewModelScope.launch {
            firebaseMctsService.brainStats.collect { stats ->
                _uiState.value = _uiState.value.copy(brainStats = stats)
            }
        }
    }

    fun startNewGame(
        gameMode: GameMode = _uiState.value.gameMode,
        humanFaction: Faction = _uiState.value.humanFaction,
        mercenaries: List<PieceType> = _uiState.value.activeMercenaries,
        timerSetting: MatchTimer = _uiState.value.matchTimerSetting,
        autoFlip: Boolean = _uiState.value.autoFlipOnTurn
    ) {
        timerJob?.cancel()
        aiTurnJob?.cancel()
        matchTrajectory.clear()
        val initial = GameState.createInitial(mercenaries = mercenaries)

        val flipBoard = (gameMode == GameMode.VS_AI && humanFaction == Faction.BLACK)

        _uiState.value = _uiState.value.copy(
            gameState = initial,
            currentScreen = AppScreen.IN_GAME,
            gameMode = gameMode,
            humanFaction = humanFaction,
            isAiThinking = false,
            lastAiCommentary = null,
            lastMctsResult = null,
            isSpectatorPaused = false,
            selectedCoord = null,
            validMovesForSelected = emptyList(),
            selectedDraftType = null,
            validDropCoords = emptyList(),
            activeMercenaries = mercenaries,
            matchTimerSetting = timerSetting,
            autoFlipOnTurn = if (gameMode == GameMode.PASS_AND_PLAY) autoFlip else false,
            isBoardFlipped = flipBoard,
            whiteTimeRemaining = timerSetting.seconds,
            blackTimeRemaining = timerSetting.seconds,
            showEndDialog = false,
            undoStack = emptyList()
        )

        startTimerIfNeeded()
        triggerAiTurnIfNeeded()
    }

    fun navigateTo(screen: AppScreen, codexType: PieceType? = null) {
        _uiState.value = _uiState.value.copy(
            currentScreen = screen,
            codexTargetType = codexType
        )
    }

    fun setBarracksSetupDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showBarracksSetup = show)
    }

    fun setSaveLoadDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSaveLoadDialog = show)
    }

    fun updateMercenaries(newMercs: List<PieceType>) {
        _uiState.value = _uiState.value.copy(
            activeMercenaries = newMercs,
            showBarracksSetup = false
        )
    }

    fun toggleAutoFlip() {
        _uiState.value = _uiState.value.copy(autoFlipOnTurn = !_uiState.value.autoFlipOnTurn)
    }

    fun flipBoard() {
        _uiState.value = _uiState.value.copy(isBoardFlipped = !_uiState.value.isBoardFlipped)
    }

    fun toggleSound() {
        val newMuted = !_uiState.value.isSoundMuted
        SoundEffects.setMuted(newMuted)
        _uiState.value = _uiState.value.copy(isSoundMuted = newMuted)
    }

    // Spectator Controls
    fun toggleSpectatorPause() {
        val newPaused = !_uiState.value.isSpectatorPaused
        _uiState.value = _uiState.value.copy(isSpectatorPaused = newPaused)
        if (!newPaused) {
            triggerAiTurnIfNeeded()
        }
    }

    fun setSpectatorSpeed(delayMs: Long) {
        _uiState.value = _uiState.value.copy(spectatorDelayMs = delayMs)
    }

    fun stepSpectatorMove() {
        if (_uiState.value.gameMode == GameMode.AI_VS_AI && !_uiState.value.gameState.isGameOver) {
            performSingleAiStep()
        }
    }

    // Square selection & Move execution for Human Turn
    fun selectSquare(coord: Coordinate) {
        val currentState = _uiState.value.gameState
        if (currentState.status != GameStatus.IN_PROGRESS && currentState.status != GameStatus.CHECK) return
        if (isCurrentTurnAiControlled()) return

        if (_uiState.value.selectedDraftType != null) {
            _uiState.value = _uiState.value.copy(
                selectedDraftType = null,
                validDropCoords = emptyList()
            )
        }

        val clickedPiece = currentState.board[coord]
        val currentSelected = _uiState.value.selectedCoord

        if (currentSelected != null) {
            val matchingMove = _uiState.value.validMovesForSelected.find { move ->
                when (move) {
                    is Move.StandardMove -> move.to == coord
                    is Move.CaptureMove -> move.to == coord
                    is Move.IllusionistSwap -> move.targetCoord == coord
                    is Move.RangerVolley -> move.targetCoord == coord
                    is Move.ZealotBloodlust -> move.bonusCoord == coord
                    is Move.GolemPush -> move.enemyCoord == coord
                    is Move.DervishCleave -> move.to == coord
                    is Move.NecromancerRaise -> move.spawnCoord == coord
                    is Move.DragoonImpale -> move.landingCoord == coord
                    is Move.DropMove -> false
                }
            }

            if (matchingMove != null) {
                executeMove(matchingMove)
                return
            }
        }

        if (clickedPiece != null && clickedPiece.faction == currentState.activeFaction) {
            val validMoves = RulesEngine.getLegalMovesForPiece(currentState, coord)
            _uiState.value = _uiState.value.copy(
                selectedCoord = coord,
                validMovesForSelected = validMoves
            )
        } else {
            _uiState.value = _uiState.value.copy(
                selectedCoord = null,
                validMovesForSelected = emptyList()
            )
        }
    }

    fun selectDraftType(type: PieceType?) {
        val currentState = _uiState.value.gameState
        if (currentState.status != GameStatus.IN_PROGRESS && currentState.status != GameStatus.CHECK) return
        if (isCurrentTurnAiControlled()) return

        if (type == null) {
            _uiState.value = _uiState.value.copy(
                selectedDraftType = null,
                validDropCoords = emptyList()
            )
            return
        }

        val seals = currentState.getSeals(currentState.activeFaction)
        val poolCount = currentState.barracksPool[type] ?: 0
        if (seals <= 0 || poolCount <= 0) return

        val validDrops = RulesEngine.getValidDropCoordinates(currentState, currentState.activeFaction, type)

        _uiState.value = _uiState.value.copy(
            selectedDraftType = type,
            validDropCoords = validDrops,
            selectedCoord = null,
            validMovesForSelected = emptyList()
        )
    }

    fun dropDraftedUnit(coord: Coordinate) {
        val currentState = _uiState.value.gameState
        val draftType = _uiState.value.selectedDraftType ?: return
        if (isCurrentTurnAiControlled()) return

        if (!_uiState.value.validDropCoords.contains(coord)) return

        val dropMove = Move.DropMove(
            to = coord,
            pieceType = draftType,
            faction = currentState.activeFaction
        )

        executeMove(dropMove)
    }

    private fun isCurrentTurnAiControlled(): Boolean {
        val state = _uiState.value
        return when (state.gameMode) {
            GameMode.PASS_AND_PLAY -> false
            GameMode.VS_AI -> state.gameState.activeFaction != state.humanFaction
            GameMode.AI_VS_AI -> true
        }
    }

    private fun executeMove(move: Move, aiCommentary: String? = null, mctsResult: MctsMoveResult? = null) {
        val currentState = _uiState.value.gameState
        matchTrajectory.add(currentState to move)
        val nextState = RulesEngine.applyMove(currentState, move)

        when (move) {
            is Move.CaptureMove -> SoundEffects.playCapture()
            is Move.DropMove -> SoundEffects.playDraft()
            is Move.IllusionistSwap, is Move.RangerVolley, is Move.GolemPush,
            is Move.DervishCleave, is Move.NecromancerRaise, is Move.DragoonImpale,
            is Move.ZealotBloodlust -> SoundEffects.playSpecialAbility()
            else -> SoundEffects.playMove()
        }

        if (nextState.status == GameStatus.CHECK) {
            SoundEffects.playCheck()
        } else if (nextState.status == GameStatus.CHECKMATE || nextState.status == GameStatus.IMMOBILIZATION_VICTORY) {
            SoundEffects.playVictory()
        }

        val updatedUndo = _uiState.value.undoStack + currentState

        val shouldFlip = _uiState.value.autoFlipOnTurn &&
                _uiState.value.gameMode == GameMode.PASS_AND_PLAY &&
                (nextState.status == GameStatus.IN_PROGRESS || nextState.status == GameStatus.CHECK)

        _uiState.value = _uiState.value.copy(
            gameState = nextState,
            selectedCoord = null,
            validMovesForSelected = emptyList(),
            selectedDraftType = null,
            validDropCoords = emptyList(),
            lastAiCommentary = aiCommentary,
            lastMctsResult = mctsResult,
            isBoardFlipped = if (shouldFlip) nextState.activeFaction == Faction.BLACK else _uiState.value.isBoardFlipped,
            undoStack = updatedUndo,
            showEndDialog = nextState.isGameOver
        )

        if (nextState.isGameOver) {
            timerJob?.cancel()
            // Feed entire game trajectory into the centralized Firebase MCTS Collective Brain!
            firebaseMctsService.recordMatchTrajectory(
                trajectory = matchTrajectory.toList(),
                winner = nextState.winner,
                isDraw = nextState.isDraw
            )

            viewModelScope.launch {
                val modeTitle = when (_uiState.value.gameMode) {
                    GameMode.PASS_AND_PLAY -> "Pass & Play"
                    GameMode.VS_AI -> "vs Sovereign MCTS AI"
                    GameMode.AI_VS_AI -> "MCTS Cloud Self-Play"
                }
                val title = "$modeTitle #${System.currentTimeMillis() % 10000}"
                repository.archiveCompletedMatch(nextState, title)
            }
        } else {
            triggerAiTurnIfNeeded()
        }
    }

    private fun triggerAiTurnIfNeeded() {
        if (!isCurrentTurnAiControlled()) return
        if (_uiState.value.gameState.isGameOver) return
        if (_uiState.value.gameMode == GameMode.AI_VS_AI && _uiState.value.isSpectatorPaused) return

        aiTurnJob?.cancel()
        aiTurnJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAiThinking = true)

            val delayDuration = if (_uiState.value.gameMode == GameMode.AI_VS_AI) {
                _uiState.value.spectatorDelayMs
            } else {
                350L
            }
            delay(delayDuration)

            performSingleAiStep()
        }
    }

    private fun performSingleAiStep() {
        viewModelScope.launch {
            val currentState = _uiState.value.gameState
            if (currentState.isGameOver) {
                _uiState.value = _uiState.value.copy(isAiThinking = false)
                return@launch
            }

            // Execute single unified MCTS engine with collective Firebase priors
            val result = SovereignAI.chooseMove(currentState, firebaseMctsService)
            _uiState.value = _uiState.value.copy(isAiThinking = false)

            if (result != null) {
                executeMove(result.move, result.commentary, result)
            }
        }
    }

    fun undoMove() {
        val stack = _uiState.value.undoStack
        if (stack.isEmpty()) return

        aiTurnJob?.cancel()

        val targetIndex = if (_uiState.value.gameMode == GameMode.VS_AI && stack.size >= 2) {
            stack.size - 2
        } else {
            stack.size - 1
        }

        val restoredState = stack[targetIndex]
        val newStack = stack.take(targetIndex)
        if (matchTrajectory.isNotEmpty()) {
            val removeCount = stack.size - targetIndex
            repeat(minOf(removeCount, matchTrajectory.size)) {
                matchTrajectory.removeAt(matchTrajectory.size - 1)
            }
        }

        _uiState.value = _uiState.value.copy(
            gameState = restoredState,
            selectedCoord = null,
            validMovesForSelected = emptyList(),
            selectedDraftType = null,
            validDropCoords = emptyList(),
            undoStack = newStack,
            showEndDialog = false,
            isAiThinking = false
        )
    }

    fun resignActivePlayer() {
        val current = _uiState.value.gameState
        if (current.isGameOver) return

        val winner = current.activeFaction.opponent
        val resignedState = current.copy(
            status = GameStatus.CHECKMATE,
            winner = winner,
            statusMessage = "${current.activeFaction.displayName} has surrendered. ${winner.displayName} wins!"
        )
        _uiState.value = _uiState.value.copy(
            gameState = resignedState,
            showEndDialog = true
        )

        firebaseMctsService.recordMatchTrajectory(
            trajectory = matchTrajectory.toList(),
            winner = winner,
            isDraw = false
        )

        viewModelScope.launch {
            val title = "Surrender Match #${System.currentTimeMillis() % 10000}"
            repository.archiveCompletedMatch(resignedState, title)
        }
    }

    fun saveCurrentGame(title: String) {
        viewModelScope.launch {
            val saveTitle = if (title.isBlank()) "Saved Match #${System.currentTimeMillis() % 10000}" else title
            repository.saveOngoingGame(_uiState.value.gameState, saveTitle)
            _uiState.value = _uiState.value.copy(showSaveLoadDialog = false)
        }
    }

    fun loadGame(record: MatchRecord) {
        val restoredState = GameState.fromSsFen(record.currentFen)
        _uiState.value = _uiState.value.copy(
            gameState = restoredState,
            currentScreen = AppScreen.IN_GAME,
            showSaveLoadDialog = false,
            showEndDialog = restoredState.isGameOver,
            selectedCoord = null,
            validMovesForSelected = emptyList(),
            selectedDraftType = null,
            validDropCoords = emptyList(),
            activeMercenaries = restoredState.activeMercenaries,
            undoStack = emptyList()
        )
        matchTrajectory.clear()
    }

    fun loadFromFen(fen: String) {
        try {
            val restoredState = GameState.fromSsFen(fen)
            _uiState.value = _uiState.value.copy(
                gameState = restoredState,
                currentScreen = AppScreen.IN_GAME,
                showSaveLoadDialog = false,
                showEndDialog = restoredState.isGameOver,
                selectedCoord = null,
                validMovesForSelected = emptyList(),
                selectedDraftType = null,
                validDropCoords = emptyList(),
                activeMercenaries = restoredState.activeMercenaries,
                undoStack = emptyList()
            )
            matchTrajectory.clear()
        } catch (_: Exception) {}
    }

    fun deleteSavedGame(id: Long) {
        viewModelScope.launch {
            repository.deleteMatch(id)
        }
    }

    fun clearMatchHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    private fun startTimerIfNeeded() {
        if (_uiState.value.matchTimerSetting == MatchTimer.CASUAL) return

        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _uiState.value
                if (state.gameState.isGameOver || state.isAiThinking) continue

                if (state.gameState.activeFaction == Faction.WHITE) {
                    val remaining = (state.whiteTimeRemaining ?: 300) - 1
                    if (remaining <= 0) {
                        handleTimeOut(Faction.WHITE)
                        break
                    }
                    _uiState.value = state.copy(whiteTimeRemaining = remaining)
                } else {
                    val remaining = (state.blackTimeRemaining ?: 300) - 1
                    if (remaining <= 0) {
                        handleTimeOut(Faction.BLACK)
                        break
                    }
                    _uiState.value = state.copy(blackTimeRemaining = remaining)
                }
            }
        }
    }

    private fun handleTimeOut(flaggedFaction: Faction) {
        val winner = flaggedFaction.opponent
        val timeoutState = _uiState.value.gameState.copy(
            status = GameStatus.CHECKMATE,
            winner = winner,
            statusMessage = "${flaggedFaction.displayName} ran out of time! ${winner.displayName} wins on clock."
        )
        _uiState.value = _uiState.value.copy(
            gameState = timeoutState,
            showEndDialog = true
        )
        SoundEffects.playVictory()

        firebaseMctsService.recordMatchTrajectory(
            trajectory = matchTrajectory.toList(),
            winner = winner,
            isDraw = false
        )
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        aiTurnJob?.cancel()
    }
}
