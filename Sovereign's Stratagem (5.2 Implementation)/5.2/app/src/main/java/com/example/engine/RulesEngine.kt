package com.example.engine

import com.example.model.*

object RulesEngine {

    /**
     * Generates all legal moves for the active faction in the given game state.
     */
    fun generateLegalMoves(state: GameState): List<Move> {
        if (state.isGameOver) return emptyList()

        val pseudoMoves = generatePseudoLegalMoves(state, state.activeFaction)
        val sovereignCoord = state.getSovereignCoord(state.activeFaction)

        // Filter moves that leave or put own Sovereign in capture/check if Sovereign exists
        val legalMoves = pseudoMoves.filter { move ->
            val nextState = applyMoveInternal(state, move, skipCheckEval = true)
            val ownSovereign = nextState.getSovereignCoord(state.activeFaction)
            if (ownSovereign == null) {
                false // Sovereign was lost
            } else {
                !isSquareAttacked(nextState, ownSovereign, state.activeFaction.opponent)
            }
        }

        // Tag moves with check / checkmate info against the opponent
        return legalMoves.map { move ->
            val nextState = applyMoveInternal(state, move, skipCheckEval = true)
            val enemySovereign = nextState.getSovereignCoord(state.activeFaction.opponent)
            val isCheck = enemySovereign != null && isSquareAttacked(nextState, enemySovereign, state.activeFaction)
            var isCheckmate = false
            if (isCheck) {
                val enemyResponses = generateLegalMovesForFaction(nextState, state.activeFaction.opponent)
                if (enemyResponses.isEmpty()) {
                    isCheckmate = true
                }
            }
            move.withCheck(isCheck, isCheckmate)
        }
    }

    /**
     * Gets legal moves specifically originating from or executed by the piece at the given coordinate.
     */
    fun getLegalMovesForPiece(state: GameState, coord: Coordinate): List<Move> {
        return generateLegalMoves(state).filter { move ->
            when (move) {
                is Move.StandardMove -> move.from == coord
                is Move.CaptureMove -> move.from == coord
                is Move.IllusionistSwap -> move.from == coord
                is Move.RangerVolley -> move.rangerCoord == coord
                is Move.ZealotBloodlust -> move.from == coord
                is Move.GolemPush -> move.from == coord
                is Move.DervishCleave -> move.from == coord
                is Move.NecromancerRaise -> move.necromancerCoord == coord
                is Move.DragoonImpale -> move.from == coord
                is Move.DropMove -> false
            }
        }
    }

    private fun generateLegalMovesForFaction(state: GameState, faction: Faction): List<Move> {
        val pseudoMoves = generatePseudoLegalMoves(state, faction)
        return pseudoMoves.filter { move ->
            val nextState = applyMoveInternal(state, move, skipCheckEval = true)
            val ownSovereign = nextState.getSovereignCoord(faction)
            if (ownSovereign == null) {
                false
            } else {
                !isSquareAttacked(nextState, ownSovereign, faction.opponent)
            }
        }
    }

    /**
     * Generates all candidate pseudo-legal maneuvers and draft drops.
     */
    fun generatePseudoLegalMoves(state: GameState, faction: Faction): List<Move> {
        val moves = mutableListOf<Move>()

        // 1. Piece Maneuvers
        for ((coord, piece) in state.board) {
            if (piece.faction != faction) continue
            if (state.condemnedPieceIds.contains(piece.id)) continue // Condemned pieces cannot move

            generatePieceMoves(state, coord, piece, moves)
        }

        // 2. Call to Arms (Draft & Drop)
        val seals = state.getSeals(faction)
        if (seals > 0) {
            for ((mercenaryType, count) in state.barracksPool) {
                if (count <= 0) continue

                val validDropCoords = getValidDropCoordinates(state, faction, mercenaryType)
                for (dropCoord in validDropCoords) {
                    moves.add(Move.DropMove(to = dropCoord, pieceType = mercenaryType, faction = faction))
                }
            }
        }

        return moves
    }

    /**
     * Gets valid drop coordinates for a draft action on 11x11 board (Version 5.2), enforcing:
     * - Citadel (E1-G3 / E9-G11) or Sovereign-adjacent empty squares (or Frontier Row 6 for Assassin)
     * - Inquisitor condemnation aura (cannot drop adjacent to an Inquisitor)
     * - Instant Threat Rule (cannot drop into a square that directly threatens enemy Sovereign on next turn)
     */
    fun getValidDropCoordinates(state: GameState, faction: Faction, mercenaryType: PieceType): List<Coordinate> {
        val candidateCoords = mutableSetOf<Coordinate>()
        val sovereignCoord = state.getSovereignCoord(faction)

        // 1. Empty squares inside Citadel (files 4..6, ranks 0..2 for White; ranks 8..10 for Black)
        for (f in 4..6) {
            val rankRange = if (faction == Faction.WHITE) 0..2 else 8..10
            for (r in rankRange) {
                val coord = Coordinate(f, r)
                if (!state.board.containsKey(coord)) {
                    candidateCoords.add(coord)
                }
            }
        }

        // 2. Empty squares adjacent (Chebyshev dist 1) to Sovereign
        if (sovereignCoord != null) {
            for (df in -1..1) {
                for (dr in -1..1) {
                    if (df == 0 && dr == 0) continue
                    val nf = sovereignCoord.file + df
                    val nr = sovereignCoord.rank + dr
                    if (nf in 0..10 && nr in 0..10) {
                        val coord = Coordinate(nf, nr)
                        if (!state.board.containsKey(coord)) {
                            candidateCoords.add(coord)
                        }
                    }
                }
            }
        }

        // 3. Assassin Frontier Infiltration (Row 6 -> rank index 5)
        if (mercenaryType == PieceType.ASSASSIN) {
            for (f in 0..10) {
                val frontierCoord = Coordinate(f, 5)
                if (!state.board.containsKey(frontierCoord)) {
                    candidateCoords.add(frontierCoord)
                }
            }
        }

        val enemySovereignCoord = state.getSovereignCoord(faction.opponent)

        return candidateCoords.filter { dropCoord ->
            // Inquisitor Aura check: cannot drop adjacent to Inquisitor
            val adjacentToInquisitor = state.condemnedInquisitorCoords.any { inqCoord ->
                dropCoord.chebyshevDistanceTo(inqCoord) <= 1
            }
            if (adjacentToInquisitor) return@filter false

            // Instant Threat Rule: A dropped piece cannot be placed in a square from which
            // it could legally capture the enemy Sovereign on its next move.
            if (enemySovereignCoord != null) {
                val testPiece = Piece.create(mercenaryType, faction)
                val testBoard = state.board + (dropCoord to testPiece)
                val tempState = state.copy(board = testBoard)
                if (canPieceDirectlyAttack(tempState, dropCoord, testPiece, enemySovereignCoord)) {
                    return@filter false
                }
            }

            true
        }
    }

    private fun generatePieceMoves(
        state: GameState,
        from: Coordinate,
        piece: Piece,
        moves: MutableList<Move>
    ) {
        when (piece.activeType) {
            PieceType.SOVEREIGN -> generateSovereignMoves(state, from, piece, moves)
            PieceType.SENTINEL -> generateSentinelMoves(state, from, piece, moves)
            PieceType.PIKEMAN -> generatePikemanMoves(state, from, piece, moves)
            PieceType.VETERAN -> generateVeteranMoves(state, from, piece, moves)
            PieceType.CAVALRY -> generateCavalryMoves(state, from, piece, moves)
            PieceType.ARTILLERY -> generateArtilleryMoves(state, from, piece, moves)
            PieceType.CHARIOT -> generateChariotMoves(state, from, piece, moves)
            PieceType.ASSASSIN -> generateAssassinMoves(state, from, piece, moves)
            PieceType.ZEALOT -> generateZealotMoves(state, from, piece, moves)
            PieceType.RANGER -> generateRangerMoves(state, from, piece, moves)
            PieceType.HOPLITE -> generateHopliteMoves(state, from, piece, moves)
            PieceType.MYSTIC -> generateMysticMoves(state, from, piece, moves)
            PieceType.ILLUSIONIST -> generateIllusionistMoves(state, from, piece, moves)
            PieceType.FALCONER -> generateFalconerMoves(state, from, piece, moves)
            PieceType.INQUISITOR -> generateInquisitorMoves(state, from, piece, moves)
            PieceType.GOLEM -> generateGolemMoves(state, from, piece, moves)
            PieceType.DERVISH -> generateDervishMoves(state, from, piece, moves)
            PieceType.NECROMANCER -> generateNecromancerMoves(state, from, piece, moves)
            PieceType.DRAGOON -> generateDragoonMoves(state, from, piece, moves)
        }
    }

    private fun generateSovereignMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val nf = from.file + df
                val nr = from.rank + dr
                if (nf in 0..10 && nr in 0..10) {
                    val to = Coordinate(nf, nr)
                    // Sovereign CANNOT leave its 3x3 Citadel
                    if (to.isCitadel(piece.faction)) {
                        val destPiece = state.board[to]
                        if (destPiece == null) {
                            moves.add(Move.StandardMove(from, to, piece))
                        } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                            moves.add(Move.CaptureMove(from, to, piece, destPiece))
                        }
                    }
                }
            }
        }
    }

    private fun generateSentinelMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(
            Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1),
            Pair(1, 1), Pair(1, -1), Pair(-1, 1), Pair(-1, -1)
        )
        for ((df, dr) in dirs) {
            for (dist in 1..2) {
                val nf = from.file + df * dist
                val nr = from.rank + dr * dist
                if (nf in 0..10 && nr in 0..10) {
                    val to = Coordinate(nf, nr)
                    // Sentinel cannot step onto Frontier (Row 6) or enemy territory
                    if (to.isHomeTerritory(piece.faction)) {
                        val destPiece = state.board[to]
                        if (destPiece == null) {
                            moves.add(Move.StandardMove(from, to, piece))
                        } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                            moves.add(Move.CaptureMove(from, to, piece, destPiece))
                        }
                    }
                }
            }
        }
    }

    private fun generatePikemanMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val forwardDir = piece.faction.forwardDirection
        val targetRank = from.rank + forwardDir

        if (targetRank in 0..10) {
            // Straight forward move (empty only)
            val forwardCoord = Coordinate(from.file, targetRank)
            if (!state.board.containsKey(forwardCoord)) {
                val promotes = if (piece.faction == Faction.WHITE) targetRank >= 5 else targetRank <= 5
                moves.add(Move.StandardMove(from, forwardCoord, piece, isPromotion = promotes))
            }

            // Diagonal forward capture (enemy only)
            for (df in listOf(-1, 1)) {
                val targetFile = from.file + df
                if (targetFile in 0..10) {
                    val diagCoord = Coordinate(targetFile, targetRank)
                    val destPiece = state.board[diagCoord]
                    if (destPiece != null && destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, diagCoord, destPiece)) {
                        val promotes = if (piece.faction == Faction.WHITE) targetRank >= 5 else targetRank <= 5
                        moves.add(Move.CaptureMove(from, diagCoord, piece, destPiece, isPromotion = promotes))
                    }
                }
            }
        }
    }

    private fun generateVeteranMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val forwardDir = piece.faction.forwardDirection
        val isAtEndRank = from.rank == (if (piece.faction == Faction.WHITE) 10 else 0)

        if (!isAtEndRank) {
            // Forward step (empty or enemy)
            val forwardRank = from.rank + forwardDir
            if (forwardRank in 0..10) {
                val forwardCoord = Coordinate(from.file, forwardRank)
                val destPiece = state.board[forwardCoord]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, forwardCoord, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, forwardCoord, destPiece)) {
                    moves.add(Move.CaptureMove(from, forwardCoord, piece, destPiece))
                }

                // Diagonal forward steps
                for (df in listOf(-1, 1)) {
                    val nf = from.file + df
                    if (nf in 0..10) {
                        val diagCoord = Coordinate(nf, forwardRank)
                        val dPiece = state.board[diagCoord]
                        if (dPiece == null) {
                            moves.add(Move.StandardMove(from, diagCoord, piece))
                        } else if (dPiece.faction != piece.faction && canCaptureTarget(state, from, piece, diagCoord, dPiece)) {
                            moves.add(Move.CaptureMove(from, diagCoord, piece, dPiece))
                        }
                    }
                }
            }
        }

        // Horizontal left and right steps
        for (df in listOf(-1, 1)) {
            val nf = from.file + df
            if (nf in 0..10) {
                val horizCoord = Coordinate(nf, from.rank)
                val destPiece = state.board[horizCoord]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, horizCoord, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, horizCoord, destPiece)) {
                    moves.add(Move.CaptureMove(from, horizCoord, piece, destPiece))
                }
            }
        }
    }

    private fun generateCavalryMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val offsets = listOf(
            Pair(1, 2), Pair(2, 1), Pair(-1, 2), Pair(-2, 1),
            Pair(1, -2), Pair(2, -1), Pair(-1, -2), Pair(-2, -1)
        )
        for ((df, dr) in offsets) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                    moves.add(Move.CaptureMove(from, to, piece, destPiece))
                }
            }
        }
    }

    private fun generateArtilleryMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in dirs) {
            var step = 1
            var encounteredScreen = false

            while (true) {
                val nf = from.file + df * step
                val nr = from.rank + dr * step
                if (nf !in 0..10 || nr !in 0..10) break
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]

                if (!encounteredScreen) {
                    if (destPiece == null) {
                        moves.add(Move.StandardMove(from, to, piece))
                    } else {
                        encounteredScreen = true
                    }
                } else {
                    if (destPiece != null) {
                        if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                            moves.add(Move.CaptureMove(from, to, piece, destPiece))
                        }
                        break
                    }
                }
                step++
            }
        }
    }

    private fun generateChariotMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in dirs) {
            var step = 1
            while (true) {
                val nf = from.file + df * step
                val nr = from.rank + dr * step
                if (nf !in 0..10 || nr !in 0..10) break
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else {
                    if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                        moves.add(Move.CaptureMove(from, to, piece, destPiece))
                    }
                    break
                }
                step++
            }
        }
    }

    private fun generateAssassinMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in dirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                    moves.add(Move.CaptureMove(from, to, piece, destPiece))
                }
            }
        }
    }

    private fun generateZealotMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val diagDirs = listOf(Pair(1, 1), Pair(1, -1), Pair(-1, 1), Pair(-1, -1))
        for ((df, dr) in diagDirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                    // Option 1: Stay at capture square
                    moves.add(Move.CaptureMove(from, to, piece, destPiece))

                    // Option 2: Bloodlust bonus step to empty neighbor
                    for (bdf in -1..1) {
                        for (bdr in -1..1) {
                            if (bdf == 0 && bdr == 0) continue
                            val bnf = to.file + bdf
                            val bnr = to.rank + bdr
                            if (bnf in 0..10 && bnr in 0..10) {
                                val bonusCoord = Coordinate(bnf, bnr)
                                if (bonusCoord == from || !state.board.containsKey(bonusCoord)) {
                                    moves.add(Move.ZealotBloodlust(from, to, bonusCoord, piece, destPiece))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun generateRangerMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        // Standard 1 square move/capture
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val nf = from.file + df
                val nr = from.rank + dr
                if (nf in 0..10 && nr in 0..10) {
                    val to = Coordinate(nf, nr)
                    val destPiece = state.board[to]
                    if (destPiece == null) {
                        moves.add(Move.StandardMove(from, to, piece))
                    } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                        moves.add(Move.CaptureMove(from, to, piece, destPiece))
                    }
                }
            }
        }

        // Volley ability: 2 squares away orthogonally without moving (LOS must be clear)
        val orthoDirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in orthoDirs) {
            val midF = from.file + df
            val midR = from.rank + dr
            val targetF = from.file + df * 2
            val targetR = from.rank + dr * 2

            if (targetF in 0..10 && targetR in 0..10) {
                val midCoord = Coordinate(midF, midR)
                val targetCoord = Coordinate(targetF, targetR)
                if (!state.board.containsKey(midCoord)) { // LOS is clear
                    val targetPiece = state.board[targetCoord]
                    if (targetPiece != null && targetPiece.faction != piece.faction) {
                        moves.add(Move.RangerVolley(from, targetCoord, piece, targetPiece))
                    }
                }
            }
        }
    }

    private fun generateHopliteMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val forwardDir = piece.faction.forwardDirection
        val targetRank = from.rank + forwardDir

        // Forward 1 step
        if (targetRank in 0..10) {
            val forwardCoord = Coordinate(from.file, targetRank)
            val destPiece = state.board[forwardCoord]
            if (destPiece == null) {
                moves.add(Move.StandardMove(from, forwardCoord, piece))
            } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, forwardCoord, destPiece)) {
                moves.add(Move.CaptureMove(from, forwardCoord, piece, destPiece))
            }
        }

        // Horizontal 1 step left / right
        for (df in listOf(-1, 1)) {
            val nf = from.file + df
            if (nf in 0..10) {
                val horizCoord = Coordinate(nf, from.rank)
                val destPiece = state.board[horizCoord]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, horizCoord, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, horizCoord, destPiece)) {
                    moves.add(Move.CaptureMove(from, horizCoord, piece, destPiece))
                }
            }
        }
    }

    private fun generateMysticMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val diagDirs = listOf(Pair(1, 1), Pair(1, -1), Pair(-1, 1), Pair(-1, -1))
        for ((df, dr) in diagDirs) {
            var step = 1
            while (true) {
                val nf = from.file + df * step
                val nr = from.rank + dr * step
                if (nf !in 0..10 || nr !in 0..10) break
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else {
                    if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                        moves.add(Move.CaptureMove(from, to, piece, destPiece))
                    }
                    break
                }
                step++
            }
        }
    }

    private fun generateIllusionistMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val sovereignCoord = state.getSovereignCoord(piece.faction)

        // Illusionist cannot swap if inside enemy Citadel
        if (from.isCitadel(piece.faction.opponent)) return

        for (df in -2..2) {
            for (dr in -2..2) {
                if (df == 0 && dr == 0) continue
                val nf = from.file + df
                val nr = from.rank + dr
                if (nf in 0..10 && nr in 0..10) {
                    val targetCoord = Coordinate(nf, nr)
                    val targetPiece = state.board[targetCoord]

                    if (targetPiece != null && targetPiece.faction == piece.faction) {
                        // Cannot swap with Sovereign
                        if (targetPiece.type == PieceType.SOVEREIGN) continue
                        // Cannot swap with piece adjacent to Sovereign
                        if (sovereignCoord != null && targetCoord.chebyshevDistanceTo(sovereignCoord) <= 1) continue
                        // Cannot swap with piece inside enemy Citadel
                        if (targetCoord.isCitadel(piece.faction.opponent)) continue

                        moves.add(Move.IllusionistSwap(from, targetCoord, piece, targetPiece))
                    }
                }
            }
        }
    }

    private fun generateFalconerMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(
            Pair(3, 0), Pair(-3, 0), Pair(0, 3), Pair(0, -3),
            Pair(3, 3), Pair(3, -3), Pair(-3, 3), Pair(-3, -3)
        )
        for ((df, dr) in dirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                    moves.add(Move.CaptureMove(from, to, piece, destPiece))
                }
            }
        }
    }

    private fun generateInquisitorMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val nf = from.file + df
                val nr = from.rank + dr
                if (nf in 0..10 && nr in 0..10) {
                    val to = Coordinate(nf, nr)
                    val destPiece = state.board[to]
                    if (destPiece == null) {
                        moves.add(Move.StandardMove(from, to, piece))
                    } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                        moves.add(Move.CaptureMove(from, to, piece, destPiece))
                    }
                }
            }
        }
    }

    private fun generateGolemMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val orthoDirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in orthoDirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction) {
                    val pushF = to.file + df
                    val pushR = to.rank + dr

                    val isOffBoard = pushF !in 0..10 || pushR !in 0..10
                    val pushCoord = if (!isOffBoard) Coordinate(pushF, pushR) else null
                    val isBlocked = isOffBoard || state.board.containsKey(pushCoord)

                    if (isBlocked) {
                        moves.add(Move.GolemPush(from, to, pushCoord, piece, destPiece, isCrushCapture = true))
                    } else {
                        moves.add(Move.GolemPush(from, to, pushCoord, piece, destPiece, isCrushCapture = false))
                    }
                }
            }
        }
    }

    private fun generateDervishMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val dirs = listOf(Pair(2, 0), Pair(-2, 0), Pair(0, 2), Pair(0, -2))
        for ((df, dr) in dirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                if (!state.board.containsKey(to)) {
                    val cleaved = mutableListOf<Pair<Coordinate, Piece>>()
                    for (cdf in -1..1) {
                        for (cdr in -1..1) {
                            if (cdf == 0 && cdr == 0) continue
                            val cnf = to.file + cdf
                            val cnr = to.rank + cdr
                            if (cnf in 0..10 && cnr in 0..10) {
                                val cCoord = Coordinate(cnf, cnr)
                                val cPiece = state.board[cCoord]
                                if (cPiece != null && cPiece.faction != piece.faction &&
                                    (cPiece.type == PieceType.PIKEMAN || cPiece.type == PieceType.VETERAN)
                                ) {
                                    cleaved.add(cCoord to cPiece)
                                }
                            }
                        }
                    }
                    moves.add(Move.DervishCleave(from, to, piece, cleaved))
                }
            }
        }
    }

    private fun generateNecromancerMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        // Standard 1 square diagonal move/capture
        val diagDirs = listOf(Pair(1, 1), Pair(1, -1), Pair(-1, 1), Pair(-1, -1))
        for ((df, dr) in diagDirs) {
            val nf = from.file + df
            val nr = from.rank + dr
            if (nf in 0..10 && nr in 0..10) {
                val to = Coordinate(nf, nr)
                val destPiece = state.board[to]
                if (destPiece == null) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else if (destPiece.faction != piece.faction && canCaptureTarget(state, from, piece, to, destPiece)) {
                    moves.add(Move.CaptureMove(from, to, piece, destPiece))
                }
            }
        }

        // Raise Vanguard Ability (Version 5.2: up to starting 6 Pikemen on the board)
        val pikemenOnBoard = state.getPikemenCountOnBoard(piece.faction)
        val capturedPikemenCount = if (piece.faction == Faction.WHITE) {
            state.capturedWhitePieces.count { it.type == PieceType.PIKEMAN || it.type == PieceType.VETERAN }
        } else {
            state.capturedBlackPieces.count { it.type == PieceType.PIKEMAN || it.type == PieceType.VETERAN }
        }

        if (pikemenOnBoard < 6 && capturedPikemenCount > 0) {
            for (df in -1..1) {
                for (dr in -1..1) {
                    if (df == 0 && dr == 0) continue
                    val nf = from.file + df
                    val nr = from.rank + dr
                    if (nf in 0..10 && nr in 0..10) {
                        val spawnCoord = Coordinate(nf, nr)
                        if (!state.board.containsKey(spawnCoord)) {
                            val spawnedPiece = Piece.create(PieceType.PIKEMAN, piece.faction)
                            moves.add(Move.NecromancerRaise(from, spawnCoord, piece, spawnedPiece))
                        }
                    }
                }
            }
        }
    }

    private fun generateDragoonMoves(state: GameState, from: Coordinate, piece: Piece, moves: MutableList<Move>) {
        val orthoDirs = listOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        for ((df, dr) in orthoDirs) {
            var step = 1
            while (step <= 3) {
                val nf = from.file + df * step
                val nr = from.rank + dr * step
                if (nf !in 0..10 || nr !in 0..10) break
                val to = Coordinate(nf, nr)
                if (!state.board.containsKey(to)) {
                    moves.add(Move.StandardMove(from, to, piece))
                } else {
                    break
                }
                step++
            }

            // Impale Ability: Charges through 1 or 2 enemy pieces and lands on empty square
            val step1F = from.file + df
            val step1R = from.rank + dr
            if (step1F in 0..10 && step1R in 0..10) {
                val coord1 = Coordinate(step1F, step1R)
                val p1 = state.board[coord1]
                if (p1 != null && p1.faction != piece.faction) {
                    val step2F = from.file + df * 2
                    val step2R = from.rank + dr * 2
                    if (step2F in 0..10 && step2R in 0..10) {
                        val coord2 = Coordinate(step2F, step2R)
                        val p2 = state.board[coord2]
                        if (p2 == null) {
                            moves.add(Move.DragoonImpale(from, coord2, piece, listOf(coord1 to p1)))
                        } else if (p2.faction != piece.faction) {
                            val step3F = from.file + df * 3
                            val step3R = from.rank + dr * 3
                            if (step3F in 0..10 && step3R in 0..10) {
                                val coord3 = Coordinate(step3F, step3R)
                                if (!state.board.containsKey(coord3)) {
                                    moves.add(Move.DragoonImpale(from, coord3, piece, listOf(coord1 to p1, coord2 to p2)))
                                }
                            }
                        }
                    }
                } else if (p1 == null) {
                    val step2F = from.file + df * 2
                    val step2R = from.rank + dr * 2
                    if (step2F in 0..10 && step2R in 0..10) {
                        val coord2 = Coordinate(step2F, step2R)
                        val p2 = state.board[coord2]
                        if (p2 != null && p2.faction != piece.faction) {
                            val step3F = from.file + df * 3
                            val step3R = from.rank + dr * 3
                            if (step3F in 0..10 && step3R in 0..10) {
                                val coord3 = Coordinate(step3F, step3R)
                                if (!state.board.containsKey(coord3)) {
                                    moves.add(Move.DragoonImpale(from, coord3, piece, listOf(coord2 to p2)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Checks if a target piece can be captured by an attacking piece.
     * Enforces Hoplite Shield Wall: cannot be captured directly from the front.
     */
    fun canCaptureTarget(
        state: GameState,
        attackerCoord: Coordinate,
        attackerPiece: Piece,
        targetCoord: Coordinate,
        targetPiece: Piece
    ): Boolean {
        if (targetPiece.type == PieceType.HOPLITE) {
            val isDirectlyInFront = if (targetPiece.faction == Faction.WHITE) {
                attackerCoord.file == targetCoord.file && attackerCoord.rank == targetCoord.rank + 1
            } else {
                attackerCoord.file == targetCoord.file && attackerCoord.rank == targetCoord.rank - 1
            }
            if (isDirectlyInFront) {
                return false // Shield Wall protects from frontal attack
            }
        }
        return true
    }

    /**
     * Checks if a specific square is under attack by any piece of the attacking faction.
     */
    fun isSquareAttacked(state: GameState, targetCoord: Coordinate, attackingFaction: Faction): Boolean {
        for ((coord, piece) in state.board) {
            if (piece.faction != attackingFaction) continue
            if (canPieceDirectlyAttack(state, coord, piece, targetCoord)) {
                return true
            }
        }
        return false
    }

    /**
     * Checks if a piece at `from` can directly attack/capture the `targetCoord`.
     */
    fun canPieceDirectlyAttack(
        state: GameState,
        from: Coordinate,
        piece: Piece,
        targetCoord: Coordinate
    ): Boolean {
        val df = targetCoord.file - from.file
        val dr = targetCoord.rank - from.rank
        val absDf = kotlin.math.abs(df)
        val absDr = kotlin.math.abs(dr)

        when (piece.activeType) {
            PieceType.SOVEREIGN -> {
                return absDf <= 1 && absDr <= 1 && (absDf + absDr > 0) && targetCoord.isCitadel(piece.faction)
            }
            PieceType.SENTINEL -> {
                val isDiagOrOrtho = (absDf == 0 || absDr == 0 || absDf == absDr)
                val dist = maxOf(absDf, absDr)
                return isDiagOrOrtho && (dist in 1..2) && targetCoord.isHomeTerritory(piece.faction)
            }
            PieceType.PIKEMAN -> {
                val forwardDir = piece.faction.forwardDirection
                return dr == forwardDir && absDf == 1
            }
            PieceType.VETERAN -> {
                val forwardDir = piece.faction.forwardDirection
                val isAtEndRank = from.rank == (if (piece.faction == Faction.WHITE) 10 else 0)
                if (isAtEndRank) {
                    return dr == 0 && absDf == 1
                }
                return (dr == forwardDir && absDf <= 1) || (dr == 0 && absDf == 1)
            }
            PieceType.CAVALRY -> {
                return (absDf == 1 && absDr == 2) || (absDf == 2 && absDr == 1)
            }
            PieceType.ARTILLERY -> {
                if (absDf != 0 && absDr != 0) return false
                val stepF = if (df == 0) 0 else df / absDf
                val stepR = if (dr == 0) 0 else dr / absDr
                var step = 1
                var screens = 0
                while (true) {
                    val currF = from.file + stepF * step
                    val currR = from.rank + stepR * step
                    if (currF == targetCoord.file && currR == targetCoord.rank) {
                        return screens == 1
                    }
                    if (currF !in 0..10 || currR !in 0..10) return false
                    if (state.board.containsKey(Coordinate(currF, currR))) {
                        screens++
                        if (screens > 1) return false
                    }
                    step++
                }
            }
            PieceType.CHARIOT -> {
                if (absDf != 0 && absDr != 0) return false
                val stepF = if (df == 0) 0 else df / absDf
                val stepR = if (dr == 0) 0 else dr / absDr
                var step = 1
                while (true) {
                    val currF = from.file + stepF * step
                    val currR = from.rank + stepR * step
                    if (currF == targetCoord.file && currR == targetCoord.rank) {
                        return true
                    }
                    if (currF !in 0..10 || currR !in 0..10) return false
                    if (state.board.containsKey(Coordinate(currF, currR))) {
                        return false
                    }
                    step++
                }
            }
            PieceType.ASSASSIN -> {
                return (absDf == 1 && absDr == 0) || (absDf == 0 && absDr == 1)
            }
            PieceType.ZEALOT -> {
                return absDf == 1 && absDr == 1
            }
            PieceType.RANGER -> {
                if (absDf <= 1 && absDr <= 1 && (absDf + absDr > 0)) return true
                if ((absDf == 2 && absDr == 0) || (absDf == 0 && absDr == 2)) {
                    val midF = from.file + df / 2
                    val midR = from.rank + dr / 2
                    return !state.board.containsKey(Coordinate(midF, midR))
                }
                return false
            }
            PieceType.HOPLITE -> {
                val forwardDir = piece.faction.forwardDirection
                return (dr == forwardDir && absDf == 0) || (dr == 0 && absDf == 1)
            }
            PieceType.MYSTIC -> {
                if (absDf != absDr) return false
                val stepF = df / absDf
                val stepR = dr / absDr
                var step = 1
                while (true) {
                    val currF = from.file + stepF * step
                    val currR = from.rank + stepR * step
                    if (currF == targetCoord.file && currR == targetCoord.rank) {
                        return true
                    }
                    if (currF !in 0..10 || currR !in 0..10) return false
                    if (state.board.containsKey(Coordinate(currF, currR))) {
                        return false
                    }
                    step++
                }
            }
            PieceType.ILLUSIONIST -> return false
            PieceType.FALCONER -> {
                return (absDf == 3 && absDr == 0) || (absDf == 0 && absDr == 3) || (absDf == 3 && absDr == 3)
            }
            PieceType.INQUISITOR -> {
                return absDf <= 1 && absDr <= 1 && (absDf + absDr > 0)
            }
            PieceType.GOLEM -> {
                return (absDf == 1 && absDr == 0) || (absDf == 0 && absDr == 1)
            }
            PieceType.DERVISH -> return false
            PieceType.NECROMANCER -> {
                return absDf == 1 && absDr == 1
            }
            PieceType.DRAGOON -> {
                if (absDf != 0 && absDr != 0) return false
                val dist = maxOf(absDf, absDr)
                if (dist > 3) return false
                val stepF = if (df == 0) 0 else df / absDf
                val stepR = if (dr == 0) 0 else dr / absDr
                var step = 1
                while (step < dist) {
                    val currF = from.file + stepF * step
                    val currR = from.rank + stepR * step
                    if (state.board.containsKey(Coordinate(currF, currR))) return false
                    step++
                }
                return true
            }
        }
    }

    /**
     * Applies a move to the game state and returns the resulting new state.
     */
    fun applyMove(state: GameState, move: Move): GameState {
        val nextState = applyMoveInternal(state, move, skipCheckEval = false)
        val evaluatedState = evaluateEndConditions(nextState)
        return checkAndApplyInsufficientMaterialBounty(evaluatedState)
    }

    /**
     * Clause 1: Checks whether a faction has sufficient theoretical material to win.
     * A faction has sufficient material if:
     * - They possess draft seals and barracks units remain
     * - OR they have at least 1 Pikeman/Veteran on board
     * - OR they have at least 1 Mercenary on board
     * - OR they have 2+ Sentinels on board (a lone Sentinel cannot force mate against Sovereign)
     */
    fun hasSufficientTheoreticalMaterial(state: GameState, faction: Faction): Boolean {
        if (state.getSeals(faction) > 0 && state.barracksPool.values.any { it > 0 }) {
            return true
        }

        val factionPieces = state.board.values.filter { it.faction == faction }
        if (factionPieces.any { it.type == PieceType.PIKEMAN || it.type == PieceType.VETERAN }) {
            return true
        }
        if (factionPieces.any { it.type.isMercenary }) {
            return true
        }
        val sentinelCount = factionPieces.count { it.type == PieceType.SENTINEL }
        if (sentinelCount >= 2) {
            return true
        }

        return false
    }

    /**
     * If both players don't have sufficient pieces for theoretical win (Draw by insufficient material in chess),
     * both are awarded 5 draft seals each!
     */
    fun checkAndApplyInsufficientMaterialBounty(state: GameState): GameState {
        if (state.isGameOver) return state
        val whiteSufficient = hasSufficientTheoreticalMaterial(state, Faction.WHITE)
        val blackSufficient = hasSufficientTheoreticalMaterial(state, Faction.BLACK)

        if (!whiteSufficient && !blackSufficient) {
            val replenishedBarracks = if (state.barracksPool.values.all { it <= 0 }) {
                state.barracksPool.mapValues { 1 }
            } else {
                state.barracksPool
            }
            val nextWhite = state.whiteSeals + 5
            val nextBlack = state.blackSeals + 5
            return state.copy(
                whiteSeals = nextWhite,
                blackSeals = nextBlack,
                barracksPool = replenishedBarracks,
                insufficientMaterialBountiesGiven = state.insufficientMaterialBountiesGiven + 1,
                statusMessage = "⚔️ Emergency Bounty! Insufficient material detected: +5 Draft Seals granted to both factions!"
            )
        }
        return state
    }

    private fun applyMoveInternal(state: GameState, move: Move, skipCheckEval: Boolean): GameState {
        val newBoard = state.board.toMutableMap()
        val capturedWhite = state.capturedWhitePieces.toMutableList()
        val capturedBlack = state.capturedBlackPieces.toMutableList()
        var newWhiteSeals = state.whiteSeals
        var newBlackSeals = state.blackSeals
        val newBarracks = state.barracksPool.toMutableMap()
        var resetHalfMove = false

        val newCondemnedIds = mutableSetOf<String>()
        val newCondemnedInqCoords = mutableSetOf<Coordinate>()

        fun recordCapture(captured: Piece) {
            resetHalfMove = true
            if (captured.faction == Faction.WHITE) {
                capturedWhite.add(captured)
            } else {
                capturedBlack.add(captured)
            }
        }

        when (move) {
            is Move.StandardMove -> {
                if (move.isPromotion) resetHalfMove = true
                newBoard.remove(move.from)
                val movedPiece = if (move.isPromotion) move.piece.promote() else move.piece
                newBoard[move.to] = movedPiece

                if (movedPiece.type == PieceType.INQUISITOR) {
                    newCondemnedInqCoords.add(move.to)
                    for (df in -1..1) {
                        for (dr in -1..1) {
                            if (df == 0 && dr == 0) continue
                            val nf = move.to.file + df
                            val nr = move.to.rank + dr
                            if (nf in 0..10 && nr in 0..10) {
                                val adj = newBoard[Coordinate(nf, nr)]
                                if (adj != null && adj.type != PieceType.SOVEREIGN) {
                                    newCondemnedIds.add(adj.id)
                                }
                            }
                        }
                    }
                }
            }

            is Move.CaptureMove -> {
                resetHalfMove = true
                newBoard.remove(move.from)
                recordCapture(move.capturedPiece)
                val movedPiece = if (move.isPromotion) move.piece.promote() else move.piece
                newBoard[move.to] = movedPiece

                if (movedPiece.type == PieceType.INQUISITOR) {
                    newCondemnedInqCoords.add(move.to)
                    for (df in -1..1) {
                        for (dr in -1..1) {
                            if (df == 0 && dr == 0) continue
                            val nf = move.to.file + df
                            val nr = move.to.rank + dr
                            if (nf in 0..10 && nr in 0..10) {
                                val adj = newBoard[Coordinate(nf, nr)]
                                if (adj != null && adj.type != PieceType.SOVEREIGN) {
                                    newCondemnedIds.add(adj.id)
                                }
                            }
                        }
                    }
                }
            }

            is Move.DropMove -> {
                resetHalfMove = true
                if (move.faction == Faction.WHITE) {
                    newWhiteSeals--
                } else {
                    newBlackSeals--
                }
                val count = newBarracks[move.pieceType] ?: 0
                if (count > 0) {
                    newBarracks[move.pieceType] = count - 1
                }
                val droppedPiece = Piece.create(move.pieceType, move.faction)
                newBoard[move.to] = droppedPiece
            }

            is Move.IllusionistSwap -> {
                resetHalfMove = true
                newBoard[move.from] = move.targetPiece
                newBoard[move.targetCoord] = move.illusionistPiece
            }

            is Move.RangerVolley -> {
                resetHalfMove = true
                recordCapture(move.capturedPiece)
                newBoard.remove(move.targetCoord)
            }

            is Move.ZealotBloodlust -> {
                resetHalfMove = true
                newBoard.remove(move.from)
                recordCapture(move.capturedPiece)
                newBoard.remove(move.captureCoord)
                newBoard[move.bonusCoord] = move.zealotPiece
            }

            is Move.GolemPush -> {
                resetHalfMove = true
                newBoard.remove(move.from)
                newBoard[move.enemyCoord] = move.golemPiece
                if (move.isCrushCapture) {
                    recordCapture(move.pushedPiece)
                } else if (move.pushedCoord != null) {
                    newBoard[move.pushedCoord] = move.pushedPiece
                }
            }

            is Move.DervishCleave -> {
                resetHalfMove = true
                newBoard.remove(move.from)
                newBoard[move.to] = move.dervishPiece
                for ((cleaveCoord, cleavePiece) in move.cleavedPieces) {
                    recordCapture(cleavePiece)
                    newBoard.remove(cleaveCoord)
                }
            }

            is Move.NecromancerRaise -> {
                resetHalfMove = true
                newBoard[move.spawnCoord] = move.spawnedPiece
                if (move.spawnedPiece.faction == Faction.WHITE) {
                    val idx = capturedWhite.indexOfFirst { it.type == PieceType.PIKEMAN || it.type == PieceType.VETERAN }
                    if (idx >= 0) capturedWhite.removeAt(idx)
                } else {
                    val idx = capturedBlack.indexOfFirst { it.type == PieceType.PIKEMAN || it.type == PieceType.VETERAN }
                    if (idx >= 0) capturedBlack.removeAt(idx)
                }
            }

            is Move.DragoonImpale -> {
                resetHalfMove = true
                newBoard.remove(move.from)
                for ((impaleCoord, impalePiece) in move.impaledPieces) {
                    recordCapture(impalePiece)
                    newBoard.remove(impaleCoord)
                }
                newBoard[move.landingCoord] = move.dragoonPiece
            }
        }

        val nextFaction = state.activeFaction.opponent
        val nextFullMove = if (state.activeFaction == Faction.BLACK) state.fullMoveCount + 1 else state.fullMoveCount
        val nextHalfMove = if (resetHalfMove) 0 else state.halfMoveClock + 1

        return state.copy(
            board = newBoard,
            activeFaction = nextFaction,
            whiteSeals = newWhiteSeals,
            blackSeals = newBlackSeals,
            barracksPool = newBarracks,
            capturedWhitePieces = capturedWhite,
            capturedBlackPieces = capturedBlack,
            condemnedPieceIds = newCondemnedIds,
            condemnedInquisitorCoords = newCondemnedInqCoords,
            moveHistory = state.moveHistory + move,
            halfMoveClock = nextHalfMove,
            fullMoveCount = nextFullMove
        )
    }

    private fun evaluateEndConditions(state: GameState): GameState {
        val activeSovereign = state.getSovereignCoord(state.activeFaction)
        val opponentSovereign = state.getSovereignCoord(state.activeFaction.opponent)

        if (activeSovereign == null) {
            return state.copy(
                status = GameStatus.CHECKMATE,
                winner = state.activeFaction.opponent,
                statusMessage = "${state.activeFaction.opponent.displayName} captured the Sovereign and reigns victorious!"
            )
        }
        if (opponentSovereign == null) {
            return state.copy(
                status = GameStatus.CHECKMATE,
                winner = state.activeFaction,
                statusMessage = "${state.activeFaction.displayName} captured the Sovereign and reigns victorious!"
            )
        }

        // Clause 2: 50-Move Draw Rule (no capture, promotion, or call to action in 50 full moves / 100 plies)
        if (state.halfMoveClock >= 100) {
            return state.copy(
                status = GameStatus.DRAW_FIFTY_MOVES,
                winner = null,
                statusMessage = "Draw by 50-Move Rule: 50 full moves elapsed without capture, promotion, or call to action."
            )
        }

        val isInCheck = isSquareAttacked(state, activeSovereign, state.activeFaction.opponent)
        val legalMoves = generateLegalMoves(state)

        if (legalMoves.isEmpty()) {
            return if (isInCheck) {
                // Checkmate
                state.copy(
                    status = GameStatus.CHECKMATE,
                    winner = state.activeFaction.opponent,
                    statusMessage = "Checkmate! ${state.activeFaction.opponent.displayName} defeats ${state.activeFaction.displayName}."
                )
            } else {
                // Immobilization
                val opponentLegal = generateLegalMovesForFaction(state, state.activeFaction.opponent)
                if (opponentLegal.isEmpty()) {
                    state.copy(
                        status = GameStatus.STALEMATE,
                        winner = null,
                        statusMessage = "Mutual Immobilization! The realm ends in a peaceful Draw."
                    )
                } else {
                    state.copy(
                        status = GameStatus.IMMOBILIZATION_VICTORY,
                        winner = state.activeFaction.opponent,
                        statusMessage = "${state.activeFaction.displayName} is immobilized with no legal actions. ${state.activeFaction.opponent.displayName} claims victory!"
                    )
                }
            }
        }

        val status = if (isInCheck) GameStatus.CHECK else GameStatus.IN_PROGRESS
        val ssn = state.moveHistory.lastOrNull()?.toSsnString() ?: ""
        val checkAlert = if (isInCheck) " Sovereign in check!" else ""
        val message = "${state.activeFaction.displayName}'s turn ($ssn).$checkAlert"

        return state.copy(
            status = status,
            statusMessage = message
        )
    }
}
