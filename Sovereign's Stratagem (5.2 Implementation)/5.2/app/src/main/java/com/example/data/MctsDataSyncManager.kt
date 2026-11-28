package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

data class MctsSyncStatus(
    val isSyncing: Boolean = false,
    val isOnline: Boolean = true,
    val unsyncedCount: Int = 0,
    val totalSyncedCount: Long = 0L,
    val lastSyncTimestamp: Long = 0L,
    val statusMessage: String = "Sync Manager Ready"
)

/**
 * Data Sync Manager that uploads MCTS training results
 * (win/draw/loss records and path heuristics) to Firestore periodically.
 */
class MctsDataSyncManager(
    private val context: Context,
    private val mctsDao: MctsDao
) {
    private val TAG = "MctsDataSyncManager"
    private var firestore: FirebaseFirestore? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var periodicJob: Job? = null

    private val _syncStatus = MutableStateFlow(MctsSyncStatus())
    val syncStatus: StateFlow<MctsSyncStatus> = _syncStatus.asStateFlow()

    init {
        try {
            firestore = FirebaseFirestore.getInstance()
            _syncStatus.value = _syncStatus.value.copy(isOnline = true, statusMessage = "Online - Background Sync Active")
        } catch (e: Exception) {
            Log.w(TAG, "Firestore initialization: ${e.message}")
            _syncStatus.value = _syncStatus.value.copy(isOnline = false, statusMessage = "Offline Cache Active")
        }

        // Start periodic sync loop
        startPeriodicSync(periodMs = 25000L)
    }

    /**
     * Starts background periodic synchronization of MCTS training heuristics to Firestore.
     */
    fun startPeriodicSync(periodMs: Long = 25000L) {
        periodicJob?.cancel()
        periodicJob = scope.launch {
            while (isActive) {
                try {
                    syncUnsyncedBatch()
                } catch (e: Exception) {
                    Log.w(TAG, "Periodic sync iteration error: ${e.message}")
                }
                delay(periodMs)
            }
        }
    }

    fun stopPeriodicSync() {
        periodicJob?.cancel()
        periodicJob = null
    }

    /**
     * Trigger immediate synchronization of all pending training results and path heuristics.
     */
    fun triggerImmediateSync() {
        scope.launch {
            syncUnsyncedBatch()
        }
    }

    /**
     * Synchronizes a batch of unsynced MCTS nodes and heuristics to Firestore.
     */
    suspend fun syncUnsyncedBatch(): Int = withContext(Dispatchers.IO) {
        val db = firestore ?: run {
            _syncStatus.value = _syncStatus.value.copy(
                isOnline = false,
                statusMessage = "Offline - Local Room Cache Active"
            )
            return@withContext 0
        }

        val unsyncedNodes = try {
            mctsDao.getUnsyncedNodesBatch(200)
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading unsynced nodes: ${e.message}")
            return@withContext 0
        }

        if (unsyncedNodes.isEmpty()) {
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                unsyncedCount = 0,
                statusMessage = "All MCTS Heuristics Synced"
            )
            return@withContext 0
        }

        _syncStatus.value = _syncStatus.value.copy(
            isSyncing = true,
            unsyncedCount = unsyncedNodes.size,
            statusMessage = "Uploading ${unsyncedNodes.size} MCTS Heuristics..."
        )

        try {
            val batch = db.batch()
            val syncedHashes = mutableListOf<String>()

            var totalVisitsUploaded = 0L

            for (node in unsyncedNodes) {
                val docRef = db.collection("sovereign_mcts_brain").document(node.positionHash)

                val moveVisitsMap = try {
                    val json = JSONObject(node.moveVisitsJson)
                    json.keys().asSequence().associateWith { json.getLong(it) }
                } catch (e: Exception) {
                    emptyMap<String, Long>()
                }

                val moveScoresMap = try {
                    val json = JSONObject(node.moveScoresJson)
                    json.keys().asSequence().associateWith { json.getDouble(it) }
                } catch (e: Exception) {
                    emptyMap<String, Double>()
                }

                val cloudPayload = hashMapOf<String, Any>(
                    "visits" to FieldValue.increment(node.visits),
                    "whiteWins" to FieldValue.increment(node.whiteWins),
                    "blackWins" to FieldValue.increment(node.blackWins),
                    "draws" to FieldValue.increment(node.draws),
                    "lastUpdated" to System.currentTimeMillis()
                )

                if (node.bestMoveNotation != null) {
                    cloudPayload["bestMove"] = node.bestMoveNotation
                }

                // Add move distribution heuristics
                moveVisitsMap.forEach { (move, visits) ->
                    cloudPayload["moveVisits.$move"] = FieldValue.increment(visits)
                }
                moveScoresMap.forEach { (move, score) ->
                    cloudPayload["moveScores.$move"] = FieldValue.increment(score)
                }

                batch.set(docRef, cloudPayload, SetOptions.merge())
                syncedHashes.add(node.positionHash)
                totalVisitsUploaded += node.visits
            }

            // Update meta stats in Firestore
            val metaDoc = db.collection("sovereign_mcts_meta").document("global_stats")
            batch.set(
                metaDoc,
                hashMapOf(
                    "totalUniquePositions" to FieldValue.increment(syncedHashes.size.toLong()),
                    "totalSimulations" to FieldValue.increment(totalVisitsUploaded),
                    "lastActive" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )

            // Commit atomic batch to Firebase
            batch.commit().await()

            // Mark nodes as synced in local SQLite Room
            mctsDao.markAsSynced(syncedHashes)

            val now = System.currentTimeMillis()
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                isOnline = true,
                unsyncedCount = 0,
                totalSyncedCount = _syncStatus.value.totalSyncedCount + syncedHashes.size,
                lastSyncTimestamp = now,
                statusMessage = "Synced ${syncedHashes.size} MCTS positions to Collective Brain"
            )

            Log.d(TAG, "Successfully synced ${syncedHashes.size} positions to Firestore")
            return@withContext syncedHashes.size
        } catch (e: Exception) {
            Log.w(TAG, "MCTS Batch sync to Firestore failed: ${e.message}")
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                statusMessage = "Sync paused (${e.localizedMessage ?: "Network error"})"
            )
            return@withContext 0
        }
    }
}
