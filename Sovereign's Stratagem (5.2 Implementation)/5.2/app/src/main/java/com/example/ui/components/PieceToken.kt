package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Faction
import com.example.model.Piece
import com.example.model.PieceType
import com.example.ui.theme.*

@Composable
fun PieceToken(
    piece: Piece,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    isSelected: Boolean = false
) {
    val isWhite = piece.faction == Faction.WHITE

    val tokenBg = if (isWhite) Color.White else BentoPrimaryDark
    val tokenBorder = when {
        isSelected -> BentoPrimary
        isWhite -> BentoPrimary.copy(alpha = 0.5f)
        else -> BentoPrimaryLight.copy(alpha = 0.6f)
    }

    val iconColor = if (isWhite) {
        if (piece.type == PieceType.SOVEREIGN) BentoPrimary else BentoTextPrimary
    } else {
        if (piece.type == PieceType.SOVEREIGN) BentoPrimaryLight else Color(0xFFF3EDF7)
    }

    Box(
        modifier = modifier
            .size(size)
            .shadow(if (isSelected) 6.dp else 2.dp, CircleShape)
            .clip(CircleShape)
            .background(tokenBg)
            .border(if (isSelected) 2.dp else 1.2.dp, tokenBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            val icon = getPieceIcon(piece.activeType)
            Icon(
                imageVector = icon,
                contentDescription = piece.activeType.unitName,
                tint = iconColor,
                modifier = Modifier.size(size * 0.54f)
            )

            // Letter / Star badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (piece.isPromoted) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Veteran",
                        tint = if (isWhite) BentoPrimary else BentoPrimaryLight,
                        modifier = Modifier.size(7.dp)
                    )
                }
                Text(
                    text = piece.activeType.code.toString(),
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Black,
                    color = iconColor.copy(alpha = 0.85f),
                    lineHeight = 7.sp
                )
            }
        }

        // Condemnation chains overlay if condemned
        if (piece.isCondemned) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x9949454F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Condemned",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.45f)
                )
            }
        }
    }
}

fun getPieceIcon(type: PieceType): ImageVector = when (type) {
    PieceType.SOVEREIGN -> Icons.Default.MilitaryTech
    PieceType.SENTINEL -> Icons.Default.Shield
    PieceType.PIKEMAN -> Icons.Default.Navigation
    PieceType.VETERAN -> Icons.Default.Star
    PieceType.CAVALRY -> Icons.Default.Pets
    PieceType.ARTILLERY -> Icons.Default.Whatshot
    PieceType.CHARIOT -> Icons.Default.DirectionsCar
    PieceType.ASSASSIN -> Icons.Default.VisibilityOff
    PieceType.ZEALOT -> Icons.Default.FlashOn
    PieceType.RANGER -> Icons.Default.GpsFixed
    PieceType.HOPLITE -> Icons.Default.Security
    PieceType.MYSTIC -> Icons.Default.AutoFixHigh
    PieceType.ILLUSIONIST -> Icons.Default.SyncAlt
    PieceType.FALCONER -> Icons.Default.Air
    PieceType.INQUISITOR -> Icons.Default.Balance
    PieceType.GOLEM -> Icons.Default.SquareFoot
    PieceType.DERVISH -> Icons.Default.Cyclone
    PieceType.NECROMANCER -> Icons.Default.Healing
    PieceType.DRAGOON -> Icons.Default.DoubleArrow
}
