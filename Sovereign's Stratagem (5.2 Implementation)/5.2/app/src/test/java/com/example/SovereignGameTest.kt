package com.example

import com.example.engine.RulesEngine
import com.example.engine.SovereignAI
import com.example.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SovereignGameTest {

    @Test
    fun testInitialGameStateSetupV52() {
        val state = GameState.createInitial()
        assertEquals(Faction.WHITE, state.activeFaction)
        assertEquals(5, state.whiteSeals)
        assertEquals(5, state.blackSeals)
        assertEquals(3, state.barracksPool.size)

        // Verify Sovereigns in 11x11 Citadels (F1 and F11)
        val whiteSovereign = state.getSovereignCoord(Faction.WHITE)
        val blackSovereign = state.getSovereignCoord(Faction.BLACK)
        assertEquals(Coordinate.fromNotation("f1"), whiteSovereign)
        assertEquals(Coordinate.fromNotation("f11"), blackSovereign)
        assertTrue(whiteSovereign!!.isCitadel(Faction.WHITE))
        assertTrue(blackSovereign!!.isCitadel(Faction.BLACK))

        // Check 6 Pikemen on row 3 & 9
        assertEquals(6, state.board.values.count { it.type == PieceType.PIKEMAN && it.faction == Faction.WHITE })
        assertEquals(6, state.board.values.count { it.type == PieceType.PIKEMAN && it.faction == Faction.BLACK })
    }

    @Test
    fun testPikemanMovementAndPromotionOnRow6() {
        val state = GameState.createInitial()
        val c3 = Coordinate.fromNotation("c3")
        val piece = state.board[c3]
        assertNotNull(piece)
        assertEquals(PieceType.PIKEMAN, piece!!.type)

        // Move forward 1 step (c3 to c4)
        val moves = RulesEngine.generateLegalMoves(state).filter {
            it is Move.StandardMove && it.from == c3
        }
        assertTrue(moves.isNotEmpty())
        val c4Move = moves.find { it is Move.StandardMove && it.to == Coordinate.fromNotation("c4") }
        assertNotNull(c4Move)

        val nextState = RulesEngine.applyMove(state, c4Move!!)
        assertEquals(Faction.BLACK, nextState.activeFaction)
        assertEquals(PieceType.PIKEMAN, nextState.board[Coordinate.fromNotation("c4")]?.type)
    }

    @Test
    fun testDraftingAndSealsDeduction() {
        val initialMercs = listOf(PieceType.ASSASSIN, PieceType.ARTILLERY, PieceType.CAVALRY)
        val state = GameState.createInitial(initialMercs)

        // Valid drop coordinates for White in Citadel or adj to Sovereign
        val validDrops = RulesEngine.getValidDropCoordinates(state, Faction.WHITE, PieceType.ARTILLERY)
        assertTrue(validDrops.isNotEmpty())
        val dropTarget = validDrops.first()

        val dropMove = Move.DropMove(
            to = dropTarget,
            pieceType = PieceType.ARTILLERY,
            faction = Faction.WHITE
        )
        val nextState = RulesEngine.applyMove(state, dropMove)

        assertEquals(4, nextState.whiteSeals)
        assertEquals(3, nextState.barracksPool[PieceType.ARTILLERY])
        assertEquals(PieceType.ARTILLERY, nextState.board[dropTarget]?.type)
        assertEquals(Faction.BLACK, nextState.activeFaction)
    }

    @Test
    fun testSsFenSerializationAndDeserializationV52() {
        val state = GameState.createInitial()
        val fen = state.toSsFen()
        assertTrue(fen.isNotEmpty())

        val restored = GameState.fromSsFen(fen)
        assertEquals(state.activeFaction, restored.activeFaction)
        assertEquals(state.whiteSeals, restored.whiteSeals)
        assertEquals(state.blackSeals, restored.blackSeals)
        assertEquals(state.board.size, restored.board.size)
    }

    @Test
    fun testMctsEngineGeneratesValidMove() = runBlocking {
        val state = GameState.createInitial()
        val mctsResult = SovereignAI.chooseMove(state, mctsService = null, simulations = 50)
        assertNotNull(mctsResult)
        assertTrue(mctsResult!!.commentary.isNotBlank())
        assertTrue(mctsResult.simulationsRun >= 50)
        assertNotNull(mctsResult.move)

        val legalMoves = RulesEngine.generateLegalMoves(state)
        assertTrue(legalMoves.any { it.notation == mctsResult.move.notation })
    }
}
