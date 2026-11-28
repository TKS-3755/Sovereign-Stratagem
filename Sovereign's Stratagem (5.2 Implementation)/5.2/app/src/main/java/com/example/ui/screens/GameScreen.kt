package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MatchRecord
import com.example.model.PieceType
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.GameMode
import com.example.viewmodel.GameUiState

@Composable
fun GameScreen(
    uiState: GameUiState,
    savedGames: List<MatchRecord>,
    onSquareClicked: (com.example.model.Coordinate) -> Unit,
    onDraftTargetClicked: (com.example.model.Coordinate) -> Unit,
    onSelectDraftType: (PieceType?) -> Unit,
    onOpenCodexForType: (PieceType) -> Unit,
    onOpenCodex: () -> Unit,
    onToggleSpectatorPause: () -> Unit,
    onStepSpectator: () -> Unit,
    onSetSpectatorSpeed: (Long) -> Unit,
    onToggleSound: () -> Unit,
    onUndo: () -> Unit,
    onFlipBoard: () -> Unit,
    onResign: () -> Unit,
    onRematch: () -> Unit,
    onSaveGame: (String) -> Unit,
    onLoadGame: (MatchRecord) -> Unit,
    onDeleteSavedGame: (Long) -> Unit,
    onImportFen: (String) -> Unit,
    onOpenSaveLoad: () -> Unit,
    onCloseSaveLoad: () -> Unit,
    onMainMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPauseMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = BentoBg,
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bento Header Bar
            GameTopBar(
                state = uiState.gameState,
                whiteTimeSeconds = uiState.whiteTimeRemaining,
                blackTimeSeconds = uiState.blackTimeRemaining,
                isSoundMuted = uiState.isSoundMuted,
                isAiThinking = uiState.isAiThinking,
                brainStats = uiState.brainStats,
                onToggleSound = onToggleSound,
                onUndo = onUndo,
                onFlipBoard = onFlipBoard,
                onOpenCodex = onOpenCodex,
                onOpenMenu = { showPauseMenu = true },
                canUndo = uiState.undoStack.isNotEmpty()
            )

            // MCTS Collective Intelligence Bar / Status
            if (uiState.lastAiCommentary != null && !uiState.gameState.isGameOver) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BentoPrimaryContainer.copy(alpha = 0.7f))
                        .border(1.dp, BentoPrimary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = null,
                                tint = BentoPrimaryDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = uiState.lastAiCommentary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BentoPrimaryDark,
                                maxLines = 1
                            )
                        }

                        if (uiState.lastMctsResult?.cloudPriorsFound == true) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BentoPrimaryDark)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "FIREBASE PRIORS",
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = uiState.gameState.statusMessage,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (uiState.gameState.status == com.example.model.GameStatus.CHECK) BentoError else BentoTextSecondary,
                    maxLines = 1
                )
            }

            // The Bento 11x11 Board View
            BoardView(
                state = uiState.gameState,
                selectedCoord = uiState.selectedCoord,
                validMoves = uiState.validMovesForSelected,
                draftingType = uiState.selectedDraftType,
                validDropCoords = uiState.validDropCoords,
                onSquareClicked = onSquareClicked,
                onDraftTargetClicked = onDraftTargetClicked,
                isFlipped = uiState.isBoardFlipped,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(vertical = 2.dp)
            )

            // MCTS Spectator / Self-Play Controls Bar
            if (uiState.gameMode == GameMode.AI_VS_AI) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BentoSurface)
                        .border(1.dp, BentoBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onToggleSpectatorPause,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (uiState.isSpectatorPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = "Pause / Resume",
                                    tint = BentoPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onStepSpectator,
                                enabled = uiState.isSpectatorPaused,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Step Move",
                                    tint = if (uiState.isSpectatorPaused) BentoPrimaryDark else BentoTextSecondary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text(
                            text = "MCTS SELF-PLAY (TRAINING FIREBASE BRAIN)",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            color = BentoPrimaryDark
                        )

                        // Speed buttons
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1000L to "1x", 500L to "2x", 200L to "5x").forEach { (delayMs, label) ->
                                val isSelected = uiState.spectatorDelayMs == delayMs
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) BentoPrimary else BentoSurfaceVariant)
                                        .clickable { onSetSpectatorSpeed(delayMs) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else BentoTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Bento Compartment: Treasury + Barracks Pool + Action status
                BarracksDock(
                    state = uiState.gameState,
                    selectedDraftType = uiState.selectedDraftType,
                    onSelectDraftType = onSelectDraftType,
                    onOpenCodexForType = onOpenCodexForType
                )
            }

            // Bento Footer: SS-FEN & Cloud Status
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BentoSurfaceVariant)
                    .border(1.dp, BentoBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "FIREBASE MCTS",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BentoPrimary
                        )
                        Text(
                            text = "• COPY FEN",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BentoTextSecondary
                        )
                    }

                    val fenNotation = uiState.gameState.toSsFen()
                    Text(
                        text = fenNotation.take(26) + if (fenNotation.length > 26) "..." else "",
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = BentoTextSecondary,
                        modifier = Modifier.clickable {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("SS-FEN", fenNotation)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "SS-FEN copied to clipboard!", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    // In-game pause / action menu modal
    if (showPauseMenu) {
        AlertDialog(
            onDismissRequest = { showPauseMenu = false },
            containerColor = BentoSurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "MATCH OPTIONS",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = BentoPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            showPauseMenu = false
                            onOpenSaveLoad()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BentoPrimaryContainer),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("menu_save_game")
                    ) {
                        Icon(imageVector = Icons.Default.BookmarkBorder, contentDescription = null, tint = BentoPrimaryDark)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save / Load Match", color = BentoPrimaryDark, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            showPauseMenu = false
                            onRematch()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BentoSurfaceVariant),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("menu_restart_match")
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = BentoTextPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restart Match", color = BentoTextPrimary, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            showPauseMenu = false
                            onResign()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BentoErrorContainer),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("menu_resign_match")
                    ) {
                        Icon(imageVector = Icons.Default.Flag, contentDescription = null, tint = BentoError)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Surrender / Resign", color = BentoError, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            showPauseMenu = false
                            onMainMenu()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("menu_return_main")
                    ) {
                        Icon(imageVector = Icons.Default.Home, contentDescription = null, tint = BentoTextSecondary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exit to Main Menu", color = BentoTextPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPauseMenu = false }) {
                    Text("Resume Match", color = BentoPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Save & Load Dialog
    if (uiState.showSaveLoadDialog) {
        SaveLoadDialog(
            currentGameState = uiState.gameState,
            savedGames = savedGames,
            onSaveGame = onSaveGame,
            onLoadGame = onLoadGame,
            onDeleteGame = onDeleteSavedGame,
            onImportFen = onImportFen,
            onDismiss = onCloseSaveLoad
        )
    }

    // Match End Dialog
    if (uiState.showEndDialog) {
        MatchEndDialog(
            state = uiState.gameState,
            onRematch = onRematch,
            onMainMenu = onMainMenu
        )
    }
}
