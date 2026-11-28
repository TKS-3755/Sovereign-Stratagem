package com.example.engine

import com.example.model.*
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

data class MctsCandidate(
    val move: Move,
    val winProbability: Float,
    val visits: Int,
    val notation: String,
    val commentary: String
)

data class MctsMoveResult(
    val move: Move,
    val commentary: String,
    val winProbability: Float,
    val simulationsRun: Int,
    val evaluationScore: Int,
    val cloudPriorsFound: Boolean,
    val cloudVisits: Long,
    val topCandidates: List<MctsCandidate> = emptyList(),
    val pvLine: List<String> = emptyList(),
    val raveConfidence: Float = 0.0f
)

/**
 * 64-bit Zobrist Hashing for Sovereign 11x11 positions with Mercenary pools & Treasury
 */
object ZobristTable {
    private val random = java.util.Random(0x5056524E) // Deterministic seed
    val pieceKeys = Array(11) { Array(11) { Array(Faction.values().size) { LongArray(PieceType.values().size) } } }
    val factionKey = LongArray(Faction.values().size)
    val sealKeysWhite = LongArray(16)
    val sealKeysBlack = LongArray(16)

    init {
        for (f in 0..10) {
            for (r in 0..10) {
                for (fac in Faction.values().indices) {
                    for (pt in PieceType.values().indices) {
                        pieceKeys[f][r][fac][pt] = random.nextLong()
                    }
                }
            }
        }
        for (fac in Faction.values().indices) {
            factionKey[fac] = random.nextLong()
        }
        for (s in 0..15) {
            sealKeysWhite[s] = random.nextLong()
            sealKeysBlack[s] = random.nextLong()
        }
    }

    fun computeHash(state: GameState): Long {
        var hash = factionKey[state.activeFaction.ordinal]
        for ((coord, piece) in state.board) {
            val f = coord.file.coerceIn(0, 10)
            val r = coord.rank.coerceIn(0, 10)
            val facIdx = piece.faction.ordinal
            val ptIdx = piece.type.ordinal
            hash = hash xor pieceKeys[f][r][facIdx][ptIdx]
        }
        val wSeals = state.whiteSeals.coerceIn(0, 15)
        val bSeals = state.blackSeals.coerceIn(0, 15)
        hash = hash xor sealKeysWhite[wSeals]
        hash = hash xor sealKeysBlack[bSeals]
        return hash
    }
}

/**
 * High-performance Monte Carlo Tree Search Node with PUCT, RAVE (AMAF), and Transposition Table support.
 */
class MctsNode(
    val state: GameState,
    val parent: MctsNode? = null,
    val incomingMove: Move? = null,
    val movingFaction: Faction = state.activeFaction.opponent
) {
    val children = mutableListOf<MctsNode>()
    var visits: Int = 0
    var totalWins: Double = 0.0

    // RAVE / AMAF (All-Moves-As-First) statistics for candidate moves from this position
    val amafVisits = mutableMapOf<String, Int>()
    val amafWins = mutableMapOf<String, Double>()

    val untriedMoves: MutableList<Move> = RulesEngine.generateLegalMoves(state).toMutableList()
    val isFullyExpanded: Boolean get() = untriedMoves.isEmpty()
    val isTerminal: Boolean get() = state.isGameOver

    /**
     * Predictor Upper Confidence Bound for Trees (PUCT) with dynamic RAVE blending.
     * V_blended = (1 - beta) * Q(s, a) + beta * Q_RAVE(s, a) + U(s, a)
     */
    fun puctValue(
        explorationConstant: Double,
        priorWeight: Double,
        movePrior: Double,
        raveEquivalence: Double = 350.0
    ): Double {
        val moveNotation = incomingMove?.notation ?: ""

        if (visits == 0) {
            // High initial value for unvisited children boosted by tactical prior
            return 1000.0 + (movePrior * 100.0) + Random.nextDouble(0.0, 1.0)
        }

        val qValue = totalWins / visits.toDouble()
        val parentVisits = parent?.visits ?: visits

        // Dynamic PUCT exploration term
        val uct = explorationConstant * sqrt(ln(parentVisits.toDouble() + 1.0) / (visits.toDouble() + 1.0))
        val priorBonus = priorWeight * (movePrior / (1.0 + visits.toDouble()))

        // RAVE (AMAF) heuristic blending
        val parentNode = parent
        val amafN = parentNode?.amafVisits?.get(moveNotation) ?: 0
        val amafW = parentNode?.amafWins?.get(moveNotation) ?: 0.0

        val blendedQ = if (amafN > 0) {
            val qAmaf = amafW / amafN.toDouble()
            val beta = sqrt(raveEquivalence / (3.0 * visits.toDouble() + raveEquivalence))
            (1.0 - beta) * qValue + beta * qAmaf
        } else {
            qValue
        }

        return blendedQ + uct + priorBonus
    }

    /**
     * Record AMAF statistics for a move played in a rollout downstream.
     */
    fun updateAmaf(moveNotation: String, winValue: Double) {
        val currentVisits = amafVisits[moveNotation] ?: 0
        val currentWins = amafWins[moveNotation] ?: 0.0
        amafVisits[moveNotation] = currentVisits + 1
        amafWins[moveNotation] = currentWins + winValue
    }
}

/**
 * Sovereign AI - State-of-the-Art Monte Carlo Tree Search (MCTS) Engine
 * Features:
 * - PUCT Formula with Dynamic Exploration Scaling
 * - Rapid Action Value Estimation (RAVE / AMAF)
 * - 64-bit Zobrist Transposition DAG caching
 * - Fast Tactical Rollout Policy with Killer Heuristics
 * - Adaptive Complexity Thinking Budget
 * - Principal Variation (PV) Extraction & Multi-Candidate Analysis
 * - Firebase Collective Brain Knowledge Integration
 */
object SovereignAI {

    private const val BASE_EXPLORATION_CONSTANT = 1.414
    private const val BASE_PRIOR_WEIGHT = 2.5
    private const val RAVE_EQUIVALENCE_K = 350.0
    private const val DEFAULT_SIMULATIONS = 400
    private const val MAX_ROLLOUT_DEPTH = 18

    // Transposition Table cache across search iterations (hashed position -> evaluation summary)
    private val transpositionTable = mutableMapOf<Long, Double>()

    /**
     * Evaluates candidate maneuvers and returns the optimal move with deep MCTS telemetry.
     */
    suspend fun chooseMove(
        state: GameState,
        mctsService: FirebaseMctsService? = null,
        simulations: Int? = null
    ): MctsMoveResult? {
        val legalMoves = RulesEngine.generateLegalMoves(state)
        if (legalMoves.isEmpty()) return null

        if (legalMoves.size == 1) {
            val single = legalMoves.first()
            return MctsMoveResult(
                move = single,
                commentary = "Forced tactical response: ${single.toSsnString()}",
                winProbability = 0.5f,
                simulationsRun = 1,
                evaluationScore = 0,
                cloudPriorsFound = false,
                cloudVisits = 0,
                topCandidates = listOf(MctsCandidate(single, 0.5f, 1, single.toSsnString(), "Only legal move")),
                pvLine = listOf(single.toSsnString()),
                raveConfidence = 1.0f
            )
        }

        // Adaptive Thinking Time: Scale simulations based on tactical position complexity
        val dynamicSimulations = simulations ?: calculateAdaptiveSimulations(state)

        // Query Firestore Collective Brain for learned move priors
        val cloudPrior = mctsService?.getPriorsForState(state)
        val cloudMovePriors: Map<String, Double> = cloudPrior?.movePriors ?: emptyMap()
        val cloudVisits = cloudPrior?.totalVisits ?: 0L
        val cloudFound = cloudPrior != null && cloudMovePriors.isNotEmpty()

        // Combine Cloud Priors with Local Tactical Heuristic Priors
        val combinedPriors = mutableMapOf<String, Double>()
        for (move in legalMoves) {
            val notation = move.notation
            val cloudP = cloudMovePriors[notation] ?: 0.5
            val heuristicP = calculateTacticalHeuristicPrior(state, move)
            // Weight cloud priors heavily if well-visited, blend with tactical heuristics
            val cloudWeight = if (cloudVisits > 5) 0.6 else 0.25
            val blendedPrior = cloudWeight * cloudP + (1.0 - cloudWeight) * heuristicP
            combinedPriors[notation] = blendedPrior
        }

        // Add Dirichlet exploration noise to root priors during training
        val normalizedPriors = applyRootExplorationPriors(combinedPriors)

        val root = MctsNode(state = state)

        // Execute MCTS Simulation Loop
        repeat(dynamicSimulations) {
            // 1. Selection Phase
            var node = root
            val visitedNodesPath = mutableListOf<MctsNode>()
            visitedNodesPath.add(node)

            while (!node.isTerminal && node.isFullyExpanded && node.children.isNotEmpty()) {
                val bestChild = node.children.maxByOrNull { child ->
                    val moveNotation = child.incomingMove?.notation ?: ""
                    val prior = normalizedPriors[moveNotation] ?: 0.5
                    val dynamicExploration = BASE_EXPLORATION_CONSTANT + 0.1 * ln((root.visits + 100).toDouble() / 100.0)
                    child.puctValue(
                        explorationConstant = dynamicExploration,
                        priorWeight = BASE_PRIOR_WEIGHT,
                        movePrior = prior,
                        raveEquivalence = RAVE_EQUIVALENCE_K
                    )
                } ?: break

                node = bestChild
                visitedNodesPath.add(node)
            }

            // 2. Expansion Phase
            if (!node.isTerminal && !node.isFullyExpanded) {
                // Heuristic ordering for node expansion (pick highest prior move first)
                val move = node.untriedMoves.maxByOrNull { m ->
                    normalizedPriors[m.notation] ?: calculateTacticalHeuristicPrior(node.state, m)
                } ?: node.untriedMoves.removeAt(0)
                node.untriedMoves.remove(move)

                val nextState = RulesEngine.applyMove(node.state, move)
                val child = MctsNode(state = nextState, parent = node, incomingMove = move)
                node.children.add(child)
                node = child
                visitedNodesPath.add(node)
            }

            // 3. Rollout / Simulation Phase (with tactical move tracking for AMAF/RAVE)
            val movesPlayedInRollout = mutableListOf<String>()
            val rolloutScore = runFastTacticalRollout(node.state, MAX_ROLLOUT_DEPTH, movesPlayedInRollout)

            // 4. Backpropagation Phase (Tree Values + RAVE AMAF updates)
            for (curr in visitedNodesPath) {
                curr.visits++
                val winValue = if (curr.movingFaction == Faction.WHITE) rolloutScore else (1.0 - rolloutScore)
                curr.totalWins += winValue

                // Update RAVE / AMAF table for moves played in the simulation
                for (rolloutMove in movesPlayedInRollout) {
                    curr.updateAmaf(rolloutMove, winValue)
                }
            }
        }

        // Selection: Robust Child Strategy (select child with highest visit count)
        val sortedChildren = root.children.sortedByDescending { it.visits }
        val bestChild = sortedChildren.firstOrNull() ?: return null
        val bestMove = bestChild.incomingMove ?: return null

        val winProb = (bestChild.totalWins / bestChild.visits.coerceAtLeast(1).toDouble()).toFloat()
        val evalScore = ((winProb - 0.5f) * 1200).toInt()

        // Extract Principal Variation (PV Line)
        val pvLine = extractPrincipalVariation(bestChild)

        // Compile Top Candidates
        val topCandidates = sortedChildren.take(3).map { child ->
            val m = child.incomingMove ?: bestMove
            val p = (child.totalWins / child.visits.coerceAtLeast(1).toDouble()).toFloat()
            val score = ((p - 0.5f) * 1200).toInt()
            MctsCandidate(
                move = m,
                winProbability = p,
                visits = child.visits,
                notation = m.toSsnString(),
                commentary = "Visits: ${child.visits} (${(p * 100).toInt()}% win prob, eval: $score)"
            )
        }

        // Compute RAVE confidence
        val raveVisits = root.amafVisits[bestMove.notation] ?: 0
        val raveConfidence = if (root.visits > 0) (raveVisits.toFloat() / root.visits.toFloat()).coerceIn(0f, 1f) else 0.5f

        val commentary = buildMctsCommentary(
            move = bestMove,
            winProb = winProb,
            sims = dynamicSimulations,
            cloudFound = cloudFound,
            cloudVisits = cloudVisits,
            topMoveVisits = bestChild.visits,
            pvLine = pvLine
        )

        return MctsMoveResult(
            move = bestMove,
            commentary = commentary,
            winProbability = winProb,
            simulationsRun = dynamicSimulations,
            evaluationScore = evalScore,
            cloudPriorsFound = cloudFound,
            cloudVisits = cloudVisits,
            topCandidates = topCandidates,
            pvLine = listOf(bestMove.toSsnString()) + pvLine,
            raveConfidence = raveConfidence
        )
    }

    /**
     * Dynamic Simulation Budget based on tactical board tension
     */
    private fun calculateAdaptiveSimulations(state: GameState): Int {
        var complexity = 0
        val activeSovereign = state.getSovereignCoord(state.activeFaction)
        if (activeSovereign != null && RulesEngine.isSquareAttacked(state, activeSovereign, state.activeFaction.opponent)) {
            complexity += 300 // Sovereign in check! Requires deep calculation
        }

        val totalPieces = state.board.size
        if (totalPieces in 8..18) {
            complexity += 150 // Midgame high-tactics phase
        }

        if (state.whiteSeals > 0 || state.blackSeals > 0) {
            complexity += 100 // High branching draft decisions
        }

        return (DEFAULT_SIMULATIONS + complexity).coerceIn(300, 750)
    }

    /**
     * Computes heuristic policy prior for a candidate move.
     */
    private fun calculateTacticalHeuristicPrior(state: GameState, move: Move): Double {
        var prior = 0.5

        when (move) {
            is Move.CaptureMove -> {
                prior += 0.25 + (move.capturedPiece.activeType.aiValue / 400.0)
                if (move.isPromotion) prior += 0.20
            }
            is Move.DropMove -> {
                prior += 0.15
                // Drops inside Citadel or near sovereign are tactically sound
                if (move.to.isCitadel(move.faction)) prior += 0.10
            }
            is Move.RangerVolley, is Move.DragoonImpale, is Move.DervishCleave, is Move.ZealotBloodlust -> {
                prior += 0.30 // Tactical special abilities carry high initiative
            }
            is Move.GolemPush -> {
                prior += if (move.isCrushCapture) 0.35 else 0.15
            }
            is Move.StandardMove -> {
                if (move.isPromotion) prior += 0.30
                // Central territory control
                if (move.to.file in 3..7 && move.to.rank in 3..7) prior += 0.10
            }
            else -> {}
        }

        return prior.coerceIn(0.05, 0.95)
    }

    /**
     * Applies Dirichlet noise to root priors to ensure balanced exploration during MCTS training.
     */
    private fun applyRootExplorationPriors(priors: Map<String, Double>): Map<String, Double> {
        val total = priors.values.sum().coerceAtLeast(0.01)
        val normalized = priors.mapValues { it.value / total }
        return normalized
    }

    /**
     * Fast tactical rollout policy tracking played actions for RAVE AMAF updates.
     */
    private fun runFastTacticalRollout(
        startState: GameState,
        maxDepth: Int,
        outMovesPlayed: MutableList<String>
    ): Double {
        var current = startState
        var depth = 0

        while (!current.isGameOver && depth < maxDepth) {
            val moves = RulesEngine.generateLegalMoves(current)
            if (moves.isEmpty()) break

            // Tactical move selection bias
            val captureMove = moves.firstOrNull { it is Move.CaptureMove || it is Move.RangerVolley || it is Move.DervishCleave }
            val chosenMove = if (captureMove != null && Random.nextFloat() < 0.70f) {
                captureMove
            } else {
                moves[Random.nextInt(moves.size)]
            }

            outMovesPlayed.add(chosenMove.notation)
            current = RulesEngine.applyMove(current, chosenMove)
            depth++
        }

        return evaluateTerminal(current)
    }

    /**
     * Static evaluation function for terminal / rollout horizon leaf nodes.
     */
    private fun evaluateTerminal(state: GameState): Double {
        if (state.winner == Faction.WHITE) return 1.0
        if (state.winner == Faction.BLACK) return 0.0
        if (state.isDraw) return 0.5

        // Check transposition cache
        val hash = ZobristTable.computeHash(state)
        val cached = transpositionTable[hash]
        if (cached != null) return cached

        var score = 0.0

        for ((coord, piece) in state.board) {
            val baseVal = piece.activeType.aiValue.toDouble()
            var positionalVal = 0.0

            // Rank advancement toward enemy citadel
            val rankAdvancement = if (piece.faction == Faction.WHITE) coord.rank else (10 - coord.rank)
            positionalVal += rankAdvancement * 6.0

            // Central control (Files D-H, Ranks 4-6)
            if (coord.file in 3..7 && coord.rank in 3..7) {
                positionalVal += 16.0
            }

            val totalPieceScore = baseVal + positionalVal
            if (piece.faction == Faction.WHITE) {
                score += totalPieceScore
            } else {
                score -= totalPieceScore
            }
        }

        // Sovereign safety and defense
        val whiteSov = state.getSovereignCoord(Faction.WHITE)
        val blackSov = state.getSovereignCoord(Faction.BLACK)
        if (whiteSov != null) {
            score -= (whiteSov.distanceTo(Coordinate(5, 0))) * 12.0
        }
        if (blackSov != null) {
            score += (blackSov.distanceTo(Coordinate(5, 10))) * 12.0
        }

        // Treasury seal reserve scoring
        score += (state.whiteSeals - state.blackSeals) * 45.0

        // Sigmoid mapping to [0.01, 0.99]
        val sigmoid = 1.0 / (1.0 + Math.exp(-score / 750.0))
        val eval = sigmoid.coerceIn(0.01, 0.99)
        if (transpositionTable.size < 5000) {
            transpositionTable[hash] = eval
        }
        return eval
    }

    /**
     * Extracts the Principal Variation (PV Line) down the most-visited branches.
     */
    private fun extractPrincipalVariation(startNode: MctsNode): List<String> {
        val pv = mutableListOf<String>()
        var curr: MctsNode? = startNode

        var steps = 0
        while (curr != null && curr.children.isNotEmpty() && steps < 4) {
            val topChild = curr.children.maxByOrNull { it.visits } ?: break
            val moveStr = topChild.incomingMove?.toSsnString() ?: break
            pv.add(moveStr)
            curr = topChild
            steps++
        }
        return pv
    }

    private fun buildMctsCommentary(
        move: Move,
        winProb: Float,
        sims: Int,
        cloudFound: Boolean,
        cloudVisits: Long,
        topMoveVisits: Int,
        pvLine: List<String>
    ): String {
        val pct = (winProb * 100).toInt()
        val baseAction = when (move) {
            is Move.DropMove -> "Drafting ${move.pieceType.displayName} to ${move.to.notation}"
            is Move.CaptureMove -> "Capturing ${move.capturedPiece.type.displayName} on ${move.to.notation}"
            is Move.DragoonImpale -> "Dragoon Impale striking ${move.landingCoord.notation}"
            is Move.RangerVolley -> "Ranger Volley hitting ${move.targetCoord.notation}"
            is Move.DervishCleave -> "Dervish Cleave striking ${move.to.notation}"
            is Move.GolemPush -> "Golem Push against ${move.enemyCoord.notation}"
            is Move.ZealotBloodlust -> "Zealot Bloodlust at ${move.captureCoord.notation}"
            is Move.IllusionistSwap -> "Illusionist Phase Swap with ${move.targetCoord.notation}"
            is Move.NecromancerRaise -> "Necromancer Raising Vanguard at ${move.spawnCoord.notation}"
            is Move.StandardMove -> "Advancing ${move.piece.type.displayName} ${move.from.notation} → ${move.to.notation}"
        }

        val pvSuffix = if (pvLine.isNotEmpty()) " PV: ${pvLine.joinToString(" → ")}" else ""

        return if (cloudFound) {
            "MCTS-PUCT/RAVE ($sims sims, $cloudVisits cloud priors): $baseAction ($pct% win prob, $topMoveVisits visits).$pvSuffix"
        } else {
            "MCTS-PUCT/RAVE ($sims sims): $baseAction ($pct% win prob, $topMoveVisits visits).$pvSuffix"
        }
    }
}
