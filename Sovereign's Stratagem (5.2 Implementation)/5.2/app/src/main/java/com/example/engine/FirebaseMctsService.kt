package com.example.engine

import android.content.Context
import android.util.Log
import com.example.data.MctsDao
import com.example.data.MctsNodeEntity
import com.example.model.Faction
import com.example.model.GameState
import com.example.model.Move
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.security.MessageDigest

data class CloudBrainStats(
    val totalGlobalGames: Long = 0,
    val totalPositionsLearned: Long = 0,
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val unsyncedCount: Int = 0,
    val lastSyncTime: Long = 0L,
    val syncStatus: String = "Connected to Collective Brain"
)

class FirebaseMctsService(
    private val context: Context,
    private val mctsDao: MctsDao
) {
    private val TAG = "FirebaseMctsService"
    private var firestore: FirebaseFirestore? = null

    val syncManager = com.example.data.MctsDataSyncManager(context, mctsDao)

    private val _brainStats = MutableStateFlow(CloudBrainStats())
    val brainStats: StateFlow<CloudBrainStats> = _brainStats.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        try {
            firestore = FirebaseFirestore.getInstance()
            listenToGlobalStats()
        } catch (e: Exception) {
            Log.w(TAG, "Firestore initialization fallback: ${e.message}")
            _brainStats.value = _brainStats.value.copy(
                isOnline = false,
                syncStatus = "Local Brain Active (Offline Cache)"
            )
        }

        // Observe DataSyncManager
        scope.launch {
            syncManager.syncStatus.collect { syncState ->
                _brainStats.value = _brainStats.value.copy(
                    isSyncing = syncState.isSyncing,
                    unsyncedCount = syncState.unsyncedCount,
                    lastSyncTime = syncState.lastSyncTimestamp,
                    syncStatus = if (syncState.isSyncing) "Syncing MCTS Training to Cloud..." else _brainStats.value.syncStatus
                )
            }
        }
    }

    private fun listenToGlobalStats() {
        val db = firestore ?: return
        db.collection("sovereign_mcts_meta")
            .document("global_stats")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Stats listener failed", error)
                    _brainStats.value = _brainStats.value.copy(
                        isOnline = false,
                        syncStatus = "Local Cache Mode"
                    )
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val games = snapshot.getLong("totalGamesPlayed") ?: 0L
                    val positions = snapshot.getLong("totalUniquePositions") ?: 0L
                    _brainStats.value = CloudBrainStats(
                        totalGlobalGames = games,
                        totalPositionsLearned = positions,
                        isOnline = true,
                        syncStatus = "Collective Brain Synced ($games games learned)"
                    )
                }
            }
    }

    /**
     * Compute a canonical deterministic hash for a game state.
     */
    fun computeStateHash(state: GameState): String {
        val raw = StringBuilder()
        raw.append(state.activeFaction.name).append(";")
        raw.append(state.whiteSeals).append(",").append(state.blackSeals).append(";")
        state.board.entries.sortedWith(compareBy({ it.key.file }, { it.key.rank })).forEach { (coord, piece) ->
            raw.append(coord.notation).append(":").append(piece.faction.name.first()).append(piece.type.name.first()).append(";")
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toString().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }

    /**
     * Retrieve learned priors from Local Cache and Firebase Firestore.
     */
    suspend fun getPriorsForState(state: GameState): MctsPriorKnowledge = getLearnedPriors(state)

    suspend fun getLearnedPriors(state: GameState): MctsPriorKnowledge {
        val hash = computeStateHash(state)
        
        // 1. Check local Room database first for instant sub-millisecond retrieval
        val localNode = try {
            mctsDao.getNodeByHash(hash)
        } catch (e: Exception) {
            null
        }

        // 2. Query Firebase Firestore if online
        val db = firestore
        if (db != null) {
            try {
                val doc = withTimeoutOrNull(800) {
                    db.collection("sovereign_mcts_brain").document(hash).get().await()
                }
                if (doc != null && doc.exists()) {
                    val visits = doc.getLong("visits") ?: 0L
                    val whiteWins = doc.getDouble("whiteWins") ?: 0.0
                    val blackWins = doc.getDouble("blackWins") ?: 0.0
                    val moveVisitsRaw = doc.get("moveVisits") as? Map<*, *> ?: emptyMap<String, Any>()
                    val moveScoresRaw = doc.get("moveScores") as? Map<*, *> ?: emptyMap<String, Any>()

                    val moveVisits = moveVisitsRaw.mapNotNull { (k, v) ->
                        (k as? String)?.let { key -> (v as? Number)?.toLong()?.let { key to it } }
                    }.toMap()

                    val moveScores = moveScoresRaw.mapNotNull { (k, v) ->
                        (k as? String)?.let { key -> (v as? Number)?.toDouble()?.let { key to it } }
                    }.toMap()

                    // Update local cache asynchronously
                    scope.launch {
                        try {
                            val entity = MctsNodeEntity(
                                positionHash = hash,
                                visits = visits,
                                whiteWins = whiteWins,
                                blackWins = blackWins,
                                bestMoveNotation = doc.getString("bestMove"),
                                moveVisitsJson = JSONObject(moveVisits).toString(),
                                moveScoresJson = JSONObject(moveScores).toString(),
                                lastUpdated = System.currentTimeMillis(),
                                isSyncedWithFirebase = true
                            )
                            mctsDao.insertOrUpdate(entity)
                        } catch (e: Exception) {
                            Log.w(TAG, "Local cache update error: ${e.message}")
                        }
                    }

                    return MctsPriorKnowledge(
                        positionHash = hash,
                        totalVisits = visits,
                        whiteWins = whiteWins,
                        blackWins = blackWins,
                        moveVisits = moveVisits,
                        moveScores = moveScores,
                        fromCloud = true
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Firestore prior lookup timed out or failed, using local: ${e.message}")
            }
        }

        // Return local if available
        if (localNode != null) {
            val moveVisits = try {
                val json = JSONObject(localNode.moveVisitsJson)
                json.keys().asSequence().associateWith { json.getLong(it) }
            } catch (e: Exception) {
                emptyMap<String, Long>()
            }

            val moveScores = try {
                val json = JSONObject(localNode.moveScoresJson)
                json.keys().asSequence().associateWith { json.getDouble(it) }
            } catch (e: Exception) {
                emptyMap<String, Double>()
            }

            return MctsPriorKnowledge(
                positionHash = hash,
                totalVisits = localNode.visits,
                whiteWins = localNode.whiteWins,
                blackWins = localNode.blackWins,
                moveVisits = moveVisits,
                moveScores = moveScores,
                fromCloud = false
            )
        }

        return MctsPriorKnowledge(positionHash = hash, fromCloud = false)
    }

    /**
     * Record a completed match trajectory into the Centralized Firebase Collective Brain.
     * Backpropagates reward to all visited board states.
     */
    fun recordMatchTrajectory(
        trajectory: List<Pair<GameState, Move>>,
        winner: Faction?,
        isDraw: Boolean
    ) {
        scope.launch {
            try {
                val rewardForWhite = when {
                    isDraw -> 0.5
                    winner == Faction.WHITE -> 1.0
                    else -> 0.0
                }

                val db = firestore
                val batch = db?.batch()
                var batchCount = 0

                val newUniqueNodes = mutableListOf<MctsNodeEntity>()

                for ((state, move) in trajectory) {
                    val hash = computeStateHash(state)
                    val moveNotation = move.notation

                    // Local update
                    val existing = mctsDao.getNodeByHash(hash)
                    val currentVisits = (existing?.visits ?: 0L) + 1L
                    val currentWhiteWins = (existing?.whiteWins ?: 0.0) + rewardForWhite
                    val currentBlackWins = (existing?.blackWins ?: 0.0) + (1.0 - rewardForWhite)

                    val moveVisitsMap = mutableMapOf<String, Long>()
                    val moveScoresMap = mutableMapOf<String, Double>()
                    if (existing != null) {
                        try {
                            val vJson = JSONObject(existing.moveVisitsJson)
                            vJson.keys().forEach { k -> moveVisitsMap[k] = vJson.getLong(k) }
                            val sJson = JSONObject(existing.moveScoresJson)
                            sJson.keys().forEach { k -> moveScoresMap[k] = sJson.getDouble(k) }
                        } catch (_: Exception) {}
                    }
                    moveVisitsMap[moveNotation] = (moveVisitsMap[moveNotation] ?: 0L) + 1L
                    val moveReward = if (state.activeFaction == Faction.WHITE) rewardForWhite else (1.0 - rewardForWhite)
                    moveScoresMap[moveNotation] = (moveScoresMap[moveNotation] ?: 0.0) + moveReward

                    val entity = MctsNodeEntity(
                        positionHash = hash,
                        visits = currentVisits,
                        whiteWins = currentWhiteWins,
                        blackWins = currentBlackWins,
                        bestMoveNotation = moveNotation,
                        moveVisitsJson = JSONObject(moveVisitsMap as Map<*, *>).toString(),
                        moveScoresJson = JSONObject(moveScoresMap as Map<*, *>).toString(),
                        lastUpdated = System.currentTimeMillis(),
                        isSyncedWithFirebase = (db != null)
                    )
                    newUniqueNodes.add(entity)

                    // Cloud update
                    if (db != null && batch != null && batchCount < 450) {
                        val docRef = db.collection("sovereign_mcts_brain").document(hash)
                        val cloudData = hashMapOf(
                            "visits" to FieldValue.increment(1L),
                            "whiteWins" to FieldValue.increment(rewardForWhite),
                            "blackWins" to FieldValue.increment(1.0 - rewardForWhite),
                            "moveVisits.$moveNotation" to FieldValue.increment(1L),
                            "moveScores.$moveNotation" to FieldValue.increment(moveReward),
                            "bestMove" to moveNotation,
                            "lastUpdated" to System.currentTimeMillis()
                        )
                        batch.set(docRef, cloudData, SetOptions.merge())
                        batchCount++
                    }
                }

                // Save locally in Room
                mctsDao.insertOrUpdateAll(newUniqueNodes)

                // Commit cloud updates
                if (db != null && batch != null && batchCount > 0) {
                    // Update global stats
                    val statsDoc = db.collection("sovereign_mcts_meta").document("global_stats")
                    batch.set(
                        statsDoc,
                        hashMapOf(
                            "totalGamesPlayed" to FieldValue.increment(1L),
                            "totalUniquePositions" to FieldValue.increment(newUniqueNodes.size.toLong()),
                            "lastActive" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                    batch.commit().await()
                    Log.d(TAG, "Uploaded ${newUniqueNodes.size} state memories to Collective Firebase Brain")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync match trajectory to Firebase: ${e.message}")
            }
        }
    }
}

data class MctsPriorKnowledge(
    val positionHash: String,
    val totalVisits: Long = 0L,
    val whiteWins: Double = 0.0,
    val blackWins: Double = 0.0,
    val moveVisits: Map<String, Long> = emptyMap(),
    val moveScores: Map<String, Double> = emptyMap(),
    val fromCloud: Boolean = false
) {
    val movePriors: Map<String, Double> get() = moveVisits.mapValues { (move, visits) ->
        if (visits > 0) (moveScores[move] ?: 0.0) / visits.toDouble() else 0.5
    }

    fun getPriorForMove(moveNotation: String): Double {
        if (totalVisits == 0L || !moveVisits.containsKey(moveNotation)) return 0.5
        val visits = moveVisits[moveNotation] ?: 0L
        if (visits == 0L) return 0.5
        val score = moveScores[moveNotation] ?: 0.0
        return score / visits.toDouble()
    }
}
