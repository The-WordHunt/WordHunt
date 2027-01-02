package com.example.data.remote.firebase

import android.content.Context
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.model.AvatarCatalog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

data class GlobalLeaderboardEntry(
    val uid: String,
    val username: String,
    val displayName: String,
    val avatarId: String,
    val rankTier: String,
    val score: Int,
    val accuracyPct: Int,
    val hintsUsed: Int,
    val elapsedSeconds: Int,
    val submittedAtMs: Long = 0L
)

data class GlobalLeaderboardResult(
    val utcDateKey: String,
    val topEntries: List<GlobalLeaderboardEntry>,
    val myEntry: GlobalLeaderboardEntry?,
    val myRank: Int?
)

/**
 * Lean one-shot Firestore repository for `dailyChallenges/{utcDateKey}/entries/{uid}`.
 * Matches `firestore.rules` and `firestore.indexes.json` 1:1 (immutable first-completion entry,
 * Top 50 query ordered by score DESC, accuracyPct DESC, elapsedSeconds ASC).
 */
class DailyChallengeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreDatabaseProvider.get(context.applicationContext),
        auth = Firebase.auth
    )

    private fun entriesRef(utcDateKey: String) = db
        .collection("dailyChallenges")
        .document(utcDateKey.trim())
        .collection("entries")

    /**
     * Submits the player's completion entry once per UTC day (`allow update: if false`).
     * Returns `Result.success(true)` when newly created, `Result.success(false)` if already submitted.
     */
    suspend fun submitEntry(
        utcDateKey: String,
        username: String,
        displayName: String,
        avatarId: String,
        rankTier: String,
        score: Int,
        accuracyPct: Int,
        hintsUsed: Int,
        elapsedSeconds: Int
    ): Result<Boolean> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to join the global leaderboard."))
        val safeDate = utcDateKey.trim()
        if (!DATE_KEY_REGEX.matches(safeDate)) {
            return Result.failure(IllegalArgumentException("Invalid UTC date key."))
        }
        val normalizedUsername = CloudSyncMerger.normalizeUsername(username)
        if (!CloudSyncMerger.isValidUsername(normalizedUsername)) {
            return Result.failure(IllegalStateException("Claim an @username first to appear on the leaderboard."))
        }
        val safeDisplay = AvatarCatalog.sanitizeDisplayName(displayName)
            .ifBlank { normalizedUsername }
            .take(AvatarCatalog.MAX_DISPLAY_NAME_LENGTH)
        val payload = hashMapOf<String, Any>(
            "uid" to user.uid,
            "username" to normalizedUsername,
            "displayName" to safeDisplay,
            "avatarId" to AvatarCatalog.sanitizeId(avatarId),
            "rankTier" to AvatarCatalog.sanitizeRankTier(rankTier),
            "score" to score.coerceIn(0, GlobalChallengeSpec.MAX_SCORE),
            "accuracyPct" to accuracyPct.coerceIn(0, 100),
            "hintsUsed" to hintsUsed.coerceIn(0, 500),
            "elapsedSeconds" to elapsedSeconds.coerceIn(0, 86_400),
            "submittedAt" to FieldValue.serverTimestamp()
        )
        return try {
            val docRef = entriesRef(safeDate).document(user.uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(false)
            }
            docRef.set(payload).await()
            Result.success(true)
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.ALREADY_EXISTS
            ) {
                // Rule denies overwrite if entry already exists for this UTC day
                Result.success(false)
            } else {
                handleFirestoreError(e, OperationType.CREATE, "dailyChallenges/$safeDate/entries/${user.uid}")
                Result.failure(Exception("Unable to submit score right now. Please try again later.", e))
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "dailyChallenges/$safeDate/entries/${user.uid}")
            Result.failure(Exception("Unable to submit score right now. Please try again later.", e))
        }
    }

    /**
     * Fetches the UTC day's Top 50 leaderboard with a single Spark-friendly `get()` query.
     */
    suspend fun fetchTopLeaderboard(
        utcDateKey: String,
        limit: Int = GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT
    ): Result<GlobalLeaderboardResult> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to view the Global Leaderboard."))
        val safeDate = utcDateKey.trim()
        if (!DATE_KEY_REGEX.matches(safeDate)) {
            return Result.failure(IllegalArgumentException("Invalid UTC date key."))
        }
        val safeLimit = limit.coerceIn(1, 100).toLong()
        return try {
            val snapshot = entriesRef(safeDate)
                .orderBy("score", Query.Direction.DESCENDING)
                .orderBy("accuracyPct", Query.Direction.DESCENDING)
                .orderBy("elapsedSeconds", Query.Direction.ASCENDING)
                .limit(safeLimit)
                .get()
                .await()

            val entries = snapshot.documents.mapNotNull(::parseEntry)
            val myIdx = entries.indexOfFirst { it.uid == user.uid }
            val myEntry: GlobalLeaderboardEntry?
            val myRank: Int?
            if (myIdx >= 0) {
                myEntry = entries[myIdx]
                myRank = myIdx + 1
            } else if (snapshot.size().toLong() < safeLimit) {
                // Full leaderboard fits on this page, so absence means user hasn't submitted yet.
                myEntry = null
                myRank = null
            } else {
                val ownSnap = entriesRef(safeDate).document(user.uid).get().await()
                myEntry = if (ownSnap.exists()) parseEntry(ownSnap) else null
                myRank = null
            }

            Result.success(
                GlobalLeaderboardResult(
                    utcDateKey = safeDate,
                    topEntries = entries,
                    myEntry = myEntry,
                    myRank = myRank
                )
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "dailyChallenges/$safeDate/entries")
            Result.failure(Exception("Unable to load leaderboard right now. Check connection and retry.", e))
        }
    }

    private fun parseEntry(doc: com.google.firebase.firestore.DocumentSnapshot): GlobalLeaderboardEntry? {
        val data = doc.data ?: return null
        val uid = (data["uid"] as? String).orEmpty().ifBlank { doc.id }
        val username = (data["username"] as? String).orEmpty()
        if (uid.isBlank() || username.isBlank()) return null
        return GlobalLeaderboardEntry(
            uid = uid,
            username = username,
            displayName = AvatarCatalog.sanitizeDisplayName(data["displayName"] as? String).ifBlank { username },
            avatarId = AvatarCatalog.sanitizeId(data["avatarId"] as? String),
            rankTier = AvatarCatalog.sanitizeRankTier(data["rankTier"] as? String),
            score = ((data["score"] as? Number)?.toInt() ?: 0).coerceIn(0, GlobalChallengeSpec.MAX_SCORE),
            accuracyPct = ((data["accuracyPct"] as? Number)?.toInt() ?: 0).coerceIn(0, 100),
            hintsUsed = ((data["hintsUsed"] as? Number)?.toInt() ?: 0).coerceIn(0, 500),
            elapsedSeconds = ((data["elapsedSeconds"] as? Number)?.toInt() ?: 0).coerceIn(0, 86_400),
            submittedAtMs = (data["submittedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L
        )
    }

    companion object {
        private val DATE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

        fun encodeCacheJson(result: GlobalLeaderboardResult): String {
            val root = JSONObject()
            root.put("utcDateKey", result.utcDateKey)
            val arr = JSONArray()
            result.topEntries.forEach { arr.put(entryToJson(it)) }
            root.put("topEntries", arr)
            if (result.myEntry != null) {
                root.put("myEntry", entryToJson(result.myEntry))
            }
            if (result.myRank != null) {
                root.put("myRank", result.myRank)
            }
            return root.toString()
        }

        fun decodeCacheJson(rawJson: String): GlobalLeaderboardResult? {
            if (rawJson.isBlank()) return null
            return runCatching {
                val root = JSONObject(rawJson)
                val dateKey = root.optString("utcDateKey").trim()
                if (!DATE_KEY_REGEX.matches(dateKey)) return@runCatching null
                val arr = root.optJSONArray("topEntries") ?: JSONArray()
                val entries = ArrayList<GlobalLeaderboardEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    jsonToEntry(obj)?.let { entries.add(it) }
                }
                val myEntry = root.optJSONObject("myEntry")?.let(::jsonToEntry)
                val myRank = if (root.has("myRank") && !root.isNull("myRank")) {
                    root.optInt("myRank").takeIf { it > 0 }
                } else null
                GlobalLeaderboardResult(
                    utcDateKey = dateKey,
                    topEntries = entries,
                    myEntry = myEntry,
                    myRank = myRank
                )
            }.getOrNull()
        }

        private fun entryToJson(entry: GlobalLeaderboardEntry): JSONObject = JSONObject().apply {
            put("uid", entry.uid)
            put("username", entry.username)
            put("displayName", entry.displayName)
            put("avatarId", entry.avatarId)
            put("rankTier", entry.rankTier)
            put("score", entry.score)
            put("accuracyPct", entry.accuracyPct)
            put("hintsUsed", entry.hintsUsed)
            put("elapsedSeconds", entry.elapsedSeconds)
            put("submittedAtMs", entry.submittedAtMs)
        }

        private fun jsonToEntry(obj: JSONObject): GlobalLeaderboardEntry? {
            val uid = obj.optString("uid").trim()
            val username = obj.optString("username").trim()
            if (uid.isBlank() || username.isBlank()) return null
            return GlobalLeaderboardEntry(
                uid = uid,
                username = username,
                displayName = AvatarCatalog.sanitizeDisplayName(obj.optString("displayName")).ifBlank { username },
                avatarId = AvatarCatalog.sanitizeId(obj.optString("avatarId")),
                rankTier = AvatarCatalog.sanitizeRankTier(obj.optString("rankTier")),
                score = obj.optInt("score", 0).coerceIn(0, GlobalChallengeSpec.MAX_SCORE),
                accuracyPct = obj.optInt("accuracyPct", 0).coerceIn(0, 100),
                hintsUsed = obj.optInt("hintsUsed", 0).coerceIn(0, 500),
                elapsedSeconds = obj.optInt("elapsedSeconds", 0).coerceIn(0, 86_400),
                submittedAtMs = obj.optLong("submittedAtMs", 0L).coerceAtLeast(0L)
            )
        }
    }
}
