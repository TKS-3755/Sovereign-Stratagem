package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.Faction
import com.example.model.GameState
import com.example.model.GameStatus
import com.example.ui.theme.*

@Composable
fun MatchEndDialog(
    state: GameState,
    onRematch: () -> Unit,
    onMainMenu: () -> Unit
) {
    val context = LocalContext.current
    val isWin = state.winner != null
    val isWhiteWin = state.winner == Faction.WHITE
    val titleText = when (state.status) {
        GameStatus.CHECKMATE -> "${state.winner?.displayName?.uppercase()} REIGNS SUPREME!"
        GameStatus.IMMOBILIZATION_VICTORY -> "${state.winner?.displayName?.uppercase()} CLAIMS IMMOBILIZATION VICTORY!"
        GameStatus.STALEMATE, GameStatus.DRAW_REPETITION -> "PEACEFUL STALEMATE"
        GameStatus.DRAW_FIFTY_MOVES -> "DRAW (50-MOVE RULE)"
        GameStatus.DRAW_INSUFFICIENT_MATERIAL -> "DRAW (INSUFFICIENT MATERIAL)"
        GameStatus.RESIGNATION -> "${state.winner?.displayName?.uppercase()} WINS BY RESIGNATION"
        else -> "MATCH CONCLUDED"
    }

    val bannerColor = if (isWin) BentoPrimary else BentoTextSecondary

    Dialog(onDismissRequest = {}) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f),
            colors = CardDefaults.cardColors(containerColor = BentoSurface),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, BentoBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Trophy Badge
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(BentoPrimaryContainer)
                        .border(1.5.dp, BentoPrimary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isWin) Icons.Default.EmojiEvents else Icons.Default.Handshake,
                        contentDescription = null,
                        tint = BentoPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = titleText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.5.sp,
                    color = BentoPrimaryDark
                )

                Text(
                    text = state.statusMessage,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    color = BentoTextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // SSN History Box
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    colors = CardDefaults.cardColors(containerColor = BentoSurfaceVariant),
                    border = BorderStroke(1.dp, BentoBorderLight),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MATCH NOTATION (SSN)",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BentoPrimary
                            )
                            IconButton(
                                onClick = {
                                    val ssnMoves = state.moveHistory.mapIndexed { idx, move ->
                                        val turn = (idx / 2) + 1
                                        if (idx % 2 == 0) "$turn. ${move.toSsnString()}" else move.toSsnString()
                                    }.joinToString(" ")
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("SSN Notation", ssnMoves)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "SSN copied to clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy SSN",
                                    tint = BentoTextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = BentoBorderLight, thickness = 0.5.dp)

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val turns = state.moveHistory.chunked(2)
                            itemsIndexed(turns) { index, pair ->
                                val turnNum = index + 1
                                val whiteMove = pair.getOrNull(0)?.toSsnString() ?: ""
                                val blackMove = pair.getOrNull(1)?.toSsnString() ?: ""
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "$turnNum.",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BentoTextSecondary,
                                        modifier = Modifier.width(26.dp)
                                    )
                                    Text(
                                        text = whiteMove,
                                        fontSize = 10.5.sp,
                                        color = BentoTextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = blackMove,
                                        fontSize = 10.5.sp,
                                        color = BentoTextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onMainMenu,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, BentoBorder),
                        modifier = Modifier.weight(1f).testTag("button_main_menu")
                    ) {
                        Text("Main Menu", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = BentoTextPrimary)
                    }

                    Button(
                        onClick = onRematch,
                        colors = ButtonDefaults.buttonColors(containerColor = BentoPrimary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).testTag("button_rematch")
                    ) {
                        Text("Rematch", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
