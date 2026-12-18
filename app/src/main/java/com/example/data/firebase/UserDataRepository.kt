package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.CopilotMessage
import com.example.data.model.CopilotThread
import com.example.data.model.SavedIpoVerdict
import com.example.data.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserDataRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(100)
        return cleaned.ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    // --- Watchlist ---

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertWatchlistItem(
        symbolOrId: String,
        name: String,
        itemType: String,
        subtitle: String,
        verdictOrChange: String
    ): Result<Unit> {
        var docPath = "users/unknown/watchlist"
        return try {
            val uid = requireUserId()
            val validType = if (itemType in setOf("IPO", "STOCK", "INDEX")) itemType else "STOCK"
            val docId = sanitizeDocId("${validType.lowercase()}_$symbolOrId")
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            docPath = docRef.path

            val safeSymbol = symbolOrId.trim().take(80).ifBlank { docId }
            val safeName = name.trim().take(140).ifBlank { safeSymbol }
            val safeSubtitle = subtitle.trim().take(160)
            val safeVerdict = verdictOrChange.trim().take(120)

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "subtitle" to safeSubtitle,
                        "verdictOrChange" to safeVerdict,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "symbolOrId" to safeSymbol,
                        "name" to safeName,
                        "itemType" to validType,
                        "subtitle" to safeSubtitle,
                        "verdictOrChange" to safeVerdict,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeWatchlistItem(docId: String): Result<Unit> {
        var docPath = "users/unknown/watchlist/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Watchlist docId cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Saved IPO Verdicts ---

    fun observeSavedVerdicts(userId: String): Flow<List<SavedIpoVerdict>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/saved_verdicts"
        emitAll(
            db.collection("users").document(uid).collection("saved_verdicts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedIpoVerdict::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveIpoVerdict(
        ipoName: String,
        overallVerdict: String,
        score: Int,
        listingGainVerdict: String,
        listingGainRange: String,
        longTermVerdict: String,
        summary: String,
        lotsPlanned: Int = 1,
        estimatedProfitText: String = ""
    ): Result<Unit> {
        var docPath = "users/unknown/saved_verdicts"
        return try {
            val uid = requireUserId()
            val docId = sanitizeDocId("verdict_$ipoName")
            val docRef = db.collection("users").document(uid).collection("saved_verdicts").document(docId)
            docPath = docRef.path

            val safeName = ipoName.trim().take(140).ifBlank { "IPO Analysis" }
            val safeVerdict = overallVerdict.trim().take(60).ifBlank { "NEUTRAL / HIGH RISK" }
            val safeScore = score.coerceIn(0, 100).toLong()
            val safeListingVerdict = listingGainVerdict.trim().take(40).ifBlank { "Moderate" }
            val safeListingRange = listingGainRange.trim().take(120)
            val safeLongTerm = longTermVerdict.trim().take(40).ifBlank { "Wait for Dip" }
            val safeSummary = summary.trim().take(2000).ifBlank { "Saved IPO verdict." }
            val safeLots = lotsPlanned.coerceIn(0, 10000).toLong()
            val safeProfit = estimatedProfitText.trim().take(200)

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "overallVerdict" to safeVerdict,
                        "score" to safeScore,
                        "listingGainVerdict" to safeListingVerdict,
                        "listingGainRange" to safeListingRange,
                        "longTermVerdict" to safeLongTerm,
                        "summary" to safeSummary,
                        "lotsPlanned" to safeLots,
                        "estimatedProfitText" to safeProfit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "ipoName" to safeName,
                        "overallVerdict" to safeVerdict,
                        "score" to safeScore,
                        "listingGainVerdict" to safeListingVerdict,
                        "listingGainRange" to safeListingRange,
                        "longTermVerdict" to safeLongTerm,
                        "summary" to safeSummary,
                        "lotsPlanned" to safeLots,
                        "estimatedProfitText" to safeProfit,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedVerdict(verdictId: String): Result<Unit> {
        var docPath = "users/unknown/saved_verdicts/$verdictId"
        return try {
            val uid = requireUserId()
            require(verdictId.isNotBlank()) { "Verdict ID cannot be blank" }
            val docRef = db.collection("users").document(uid).collection("saved_verdicts").document(verdictId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Copilot Threads & Messages ---

    fun observeCopilotThreads(userId: String): Flow<List<CopilotThread>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/copilot_threads"
        emitAll(
            db.collection("users").document(uid).collection("copilot_threads")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CopilotThread::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeThreadMessages(userId: String, threadId: String): Flow<List<CopilotMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        require(threadId.isNotBlank()) { "threadId cannot be blank" }
        val path = "users/$uid/copilot_threads/$threadId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("copilot_threads").document(threadId)
                .collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CopilotMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCopilotThread(
        title: String,
        contextLabel: String,
        modelUsed: String
    ): Result<String> {
        var docPath = "users/unknown/copilot_threads"
        return try {
            val uid = requireUserId()
            val threadId = "thread_${System.currentTimeMillis()}"
            val docRef = db.collection("users").document(uid)
                .collection("copilot_threads").document(threadId)
            docPath = docRef.path

            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(160).ifBlank { "ProfitEarn Copilot Session" },
                    "contextLabel" to contextLabel.trim().take(160),
                    "modelUsed" to modelUsed.trim().take(120).ifBlank { "openrouter/free" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(threadId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendCopilotMessage(
        threadId: String,
        role: String,
        content: String,
        workflowType: String,
        modelUsed: String
    ): Result<Unit> {
        var docPath = "users/unknown/copilot_threads/$threadId/messages"
        return try {
            val uid = requireUserId()
            require(threadId.isNotBlank()) { "threadId cannot be blank" }
            val safeRole = if (role == "assistant") "assistant" else "user"
            val safeContent = content.trim().take(12000).ifBlank { "(empty response)" }
            val safeWorkflow = workflowType.trim().take(80).ifBlank { "chat" }
            val msgId = "msg_${System.currentTimeMillis()}_${(100..999).random()}"

            val threadRef = db.collection("users").document(uid)
                .collection("copilot_threads").document(threadId)
            val msgRef = threadRef.collection("messages").document(msgId)
            docPath = msgRef.path

            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "role" to safeRole,
                    "content" to safeContent,
                    "workflowType" to safeWorkflow,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            threadRef.update(
                mapOf(
                    "modelUsed" to modelUsed.trim().take(120).ifBlank { "openrouter/free" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCopilotThread(threadId: String): Result<Unit> {
        var docPath = "users/unknown/copilot_threads/$threadId"
        return try {
            val uid = requireUserId()
            val threadRef = db.collection("users").document(uid)
                .collection("copilot_threads").document(threadId)
            docPath = threadRef.path
            val messages = threadRef.collection("messages").get().await()
            messages.documents.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            threadRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
