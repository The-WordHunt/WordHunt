package com.example.data.remote.firebase

import android.content.Context
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.MultiplayerSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UsernameTakenException(username: String) :
    IllegalStateException("@$username is already taken.")

data class UsernameSearchResult(
    val uid: String,
    val username: String,
    val displayName: String
)

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreDatabaseProvider.get(context.applicationContext),
        auth = Firebase.auth
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud sync.")

    fun observeUserProfile(uid: String): Flow<CloudUserSnapshot?> =
        db.collection(COLLECTION_USERS).document(uid)
            .snapshots()
            .map { snapshot -> snapshot.toCloudUserSnapshot() }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.GET, "$COLLECTION_USERS/$uid")
                }
                throw error
            }

    suspend fun fetchCloudProfile(uid: String): Result<CloudUserSnapshot?> {
        val path = "$COLLECTION_USERS/$uid"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user changed; refusing cross-user read." }
            val snapshot = db.collection(COLLECTION_USERS).document(uid).get().await()
            Result.success(snapshot.toCloudUserSnapshot())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun pushCloudProfile(
        uid: String,
        email: String?,
        snapshot: CloudUserSnapshot,
        isNewDoc: Boolean,
        deviceId: String? = null
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$uid"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection(COLLECTION_USERS).document(uid)
            val payload = buildUserProfilePayload(
                uid = uid,
                email = email,
                snapshot = snapshot,
                includeCreatedAt = isNewDoc,
                deviceId = deviceId
            )
            if (isNewDoc) {
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNewDoc) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically reserves a unique lowercase @username in `/usernames/{normalized}` and
     * updates `/users/{uid}.username`. If the user already owns a different username,
     * the previous handle is released inside the same transaction.
     */
    suspend fun claimUsername(
        uid: String,
        rawUsername: String,
        displayName: String,
        email: String? = null
    ): Result<String> {
        val normalized = CloudSyncMerger.normalizeUsername(rawUsername)
        if (!CloudSyncMerger.isValidUsername(normalized)) {
            return Result.failure(
                IllegalArgumentException("Use 3–20 lowercase letters, digits, or underscores.")
            )
        }
        val safeDisplayName = displayName.trim().ifBlank { normalized }.take(80)
        val path = "$COLLECTION_USERNAMES/$normalized"

        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user changed; refusing username claim." }

            val usernameRef = db.collection(COLLECTION_USERNAMES).document(normalized)
            val userRef = db.collection(COLLECTION_USERS).document(uid)

            db.runTransaction { transaction ->
                val existingUsernameSnap = transaction.get(usernameRef)
                val existingUserSnap = transaction.get(userRef)

                val existingOwner = existingUsernameSnap.getString("uid")
                if (existingUsernameSnap.exists() && existingOwner != uid) {
                    throw UsernameTakenException(normalized)
                }

                val previousUsername = existingUserSnap.getString("username")
                    ?.let { CloudSyncMerger.normalizeUsername(it) }
                    ?.takeIf { CloudSyncMerger.isValidUsername(it) && it != normalized }

                if (!existingUsernameSnap.exists()) {
                    val usernameDoc = mapOf(
                        "uid" to uid,
                        "username" to normalized,
                        "displayName" to safeDisplayName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    transaction.set(usernameRef, usernameDoc)
                }

                if (previousUsername != null) {
                    val prevRef = db.collection(COLLECTION_USERNAMES).document(previousUsername)
                    transaction.delete(prevRef)
                }

                if (existingUserSnap.exists()) {
                    transaction.update(
                        userRef,
                        mapOf(
                            "username" to normalized,
                            "displayName" to safeDisplayName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val initialUserDoc = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "username" to normalized,
                        "displayName" to safeDisplayName,
                        "schemaVersion" to 1,
                        "journeyLevel" to 1,
                        "coins" to HuntCoinEconomy.WELCOME_BONUS_COINS,
                        "diamonds" to 0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!email.isNullOrBlank()) {
                        initialUserDoc["email"] = email.trim().take(254)
                    }
                    transaction.set(userRef, initialUserDoc)
                }
            }.await()

            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UsernameTakenException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Searches the public `/usernames` directory by lowercase prefix (rule-capped to `<= 20` docs).
     */
    suspend fun searchUsernames(
        rawPrefix: String,
        maxResults: Long = 10L
    ): Result<List<UsernameSearchResult>> {
        val prefix = CloudSyncMerger.normalizeUsername(rawPrefix)
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
            .take(20)
        if (prefix.length < 2) {
            return Result.success(emptyList())
        }
        val cappedLimit = maxResults.coerceIn(1L, 20L)
        return try {
            val signedInUid = requireUserId()
            val querySnap = db.collection(COLLECTION_USERNAMES)
                .orderBy("username")
                .startAt(prefix)
                .endAt(prefix + "\uf8ff")
                .limit(cappedLimit)
                .get()
                .await()

            val results = querySnap.documents.mapNotNull { doc ->
                val uid = doc.getString("uid").orEmpty()
                val username = doc.getString("username").orEmpty()
                if (uid.isBlank() || username.isBlank() || uid == signedInUid) {
                    null
                } else {
                    UsernameSearchResult(
                        uid = uid,
                        username = username,
                        displayName = doc.getString("displayName").orEmpty().ifBlank { "@$username" }
                    )
                }
            }
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COLLECTION_USERNAMES)
            Result.failure(e)
        }
    }

    private fun buildUserProfilePayload(
        uid: String,
        email: String?,
        snapshot: CloudUserSnapshot,
        includeCreatedAt: Boolean,
        deviceId: String?
    ): Map<String, Any> {
        val rawUsername = CloudSyncMerger.normalizeUsername(snapshot.username)
        val safeUsername = rawUsername.takeIf { CloudSyncMerger.isValidUsername(it) }
        val completedBits = LevelBitsetCodec.encodeLevelSet(snapshot.completedCampaignLevels)
        val masteryBits = LevelBitsetCodec.encodeLevelSet(snapshot.masteryDiamondLevels)
        val starsPacked = LevelBitsetCodec.encodeLevelStars(snapshot.campaignLevelStars)
        val masteryTiersPacked = LevelBitsetCodec.encodeLevelMasteryTiers(snapshot.campaignLevelMasteryTiers)
        val attemptsJson = LevelBitsetCodec.encodeLevelAttempts(snapshot.campaignLevelAttempts)

        val boundedTiers = snapshot.huntTopicTiers.entries
            .take(HuntAdaptiveEngine.MAX_STORED_TOPICS)
            .associate { it.key.take(64) to HuntAdaptiveEngine.clampTier(it.value) }

        val map = linkedMapOf<String, Any?>(
            "uid" to if (includeCreatedAt) uid else null,
            "email" to email?.trim()?.take(254)?.ifBlank { null },
            "username" to safeUsername,
            "displayName" to snapshot.displayName.trim().take(80).ifBlank { null },
            "photoUrl" to snapshot.photoUrl.trim().take(500).ifBlank { null },
            "schemaVersion" to snapshot.schemaVersion.coerceIn(1, 10),
            "journeyLevel" to snapshot.journeyLevel.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL),
            "completedCampaignLevelsBits" to completedBits.ifEmpty { null },
            "masteryDiamondLevelsBits" to masteryBits.ifEmpty { null },
            "campaignLevelStarsPacked" to starsPacked.ifEmpty { null },
            "campaignLevelMasteryPacked" to masteryTiersPacked.ifEmpty { null },
            "campaignLevelAttemptsJson" to attemptsJson.ifEmpty { null },
            "unlockedCampaignBatches" to snapshot.unlockedCampaignBatches.coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES),
            "huntTopicTiers" to boundedTiers.ifEmpty { null },
            "coins" to snapshot.coins.coerceIn(0, 100_000_000),
            "diamonds" to snapshot.diamonds.coerceIn(0, 10_000_000),
            "lastDailyCoinsClaimMs" to snapshot.lastDailyCoinsClaimMs.coerceAtLeast(0L),
            "checkInStreakDay" to snapshot.checkInStreakDay.coerceIn(0, 7),
            "streakDays" to snapshot.streakDays.coerceAtLeast(0),
            "lastPlayedEpochDay" to snapshot.lastPlayedEpochDay.coerceAtLeast(0L),
            "totalSolved" to snapshot.totalSolved.coerceAtLeast(0),
            "dailySolvedDate" to snapshot.dailySolvedDate.take(20).ifBlank { null },
            "dailyStreak" to snapshot.dailyStreak.coerceAtLeast(0),
            "dailyBestAccuracyPct" to snapshot.dailyBestAccuracyPct.coerceIn(0, 100),
            "dailyBestSeconds" to snapshot.dailyBestSeconds.coerceAtLeast(0),
            "weeklyDiamondConversionsUsed" to snapshot.weeklyDiamondConversionsUsed.coerceIn(0, 10),
            "diamondConversionWeekKey" to snapshot.diamondConversionWeekKey.take(20).ifBlank { null },
            "dailyFreeDuelRewardsDate" to snapshot.dailyFreeDuelRewardsDate.take(20).ifBlank { null },
            "dailyFreeDuelRewardsCount" to snapshot.dailyFreeDuelRewardsCount.coerceIn(
                0,
                MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY
            ),
            "ownedReadingThemes" to (
                snapshot.ownedReadingThemes.filter { it.isNotBlank() && it.length <= 64 } +
                    ReadingPaperTheme.DEFAULT.id
                ).distinct().sorted().take(32),
            "activeReadingThemeId" to snapshot.activeReadingThemeId.trim().take(64).ifBlank { null },
            "ownedReadingFonts" to (
                snapshot.ownedReadingFonts.filter { it.isNotBlank() && it.length <= 64 } +
                    ReadingFontOption.DEFAULT.id
                ).distinct().sorted().take(32),
            "activeReadingFontId" to snapshot.activeReadingFontId.trim().take(64).ifBlank { null },
            "monthlyCycleNumber" to snapshot.monthlyCycleNumber.coerceIn(1, 100_000),
            "monthlyCycleStartEpochDay" to snapshot.monthlyCycleStartEpochDay.takeIf { it in 0L..1_000_000L },
            "monthlyClaimedDays" to snapshot.monthlyClaimedDays
                .filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
                .distinct()
                .sorted()
                .take(MonthlyCheckInSpec.CYCLE_LENGTH_DAYS)
                .ifEmpty { null },
            "monthlyLastClaimEpochDay" to snapshot.monthlyLastClaimEpochDay.takeIf { it in 0L..1_000_000L },
            "lastDeviceId" to deviceId?.trim()?.take(128)?.ifBlank { null },
            "createdAt" to if (includeCreatedAt) FieldValue.serverTimestamp() else null,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    private fun DocumentSnapshot.toCloudUserSnapshot(): CloudUserSnapshot? {
        if (!exists()) return null
        val data = data ?: return null
        val rawTiers = data["huntTopicTiers"] as? Map<*, *>
        val tiers = linkedMapOf<String, Int>()
        rawTiers?.forEach { (k, v) ->
            val key = k as? String
            val num = (v as? Number)?.toInt()
            if (!key.isNullOrBlank() && num != null) {
                tiers[key] = HuntAdaptiveEngine.clampTier(num)
            }
        }
        val updatedTs = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: (data["updatedAt"] as? Timestamp)
        val updatedAtMs = updatedTs?.toDate()?.time ?: 0L

        return CloudUserSnapshot(
            uid = (data["uid"] as? String) ?: id,
            username = (data["username"] as? String).orEmpty(),
            displayName = (data["displayName"] as? String).orEmpty(),
            photoUrl = (data["photoUrl"] as? String).orEmpty(),
            schemaVersion = (data["schemaVersion"] as? Number)?.toInt() ?: 1,
            journeyLevel = ((data["journeyLevel"] as? Number)?.toInt() ?: 1)
                .coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL),
            completedCampaignLevels = LevelBitsetCodec.decodeLevelSet(
                data["completedCampaignLevelsBits"] as? String
            ),
            masteryDiamondLevels = LevelBitsetCodec.decodeLevelSet(
                data["masteryDiamondLevelsBits"] as? String
            ),
            campaignLevelStars = LevelBitsetCodec.decodeLevelStars(
                data["campaignLevelStarsPacked"] as? String
            ),
            campaignLevelMasteryTiers = LevelBitsetCodec.decodeLevelMasteryTiers(
                data["campaignLevelMasteryPacked"] as? String
            ),
            campaignLevelAttempts = LevelBitsetCodec.decodeLevelAttempts(
                data["campaignLevelAttemptsJson"] as? String
            ),
            unlockedCampaignBatches = ((data["unlockedCampaignBatches"] as? Number)?.toInt() ?: 1)
                .coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES),
            huntTopicTiers = tiers,
            coins = ((data["coins"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            diamonds = ((data["diamonds"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            lastDailyCoinsClaimMs = ((data["lastDailyCoinsClaimMs"] as? Number)?.toLong() ?: 0L)
                .coerceAtLeast(0L),
            checkInStreakDay = ((data["checkInStreakDay"] as? Number)?.toInt() ?: 0).coerceIn(0, 7),
            streakDays = ((data["streakDays"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            lastPlayedEpochDay = (data["lastPlayedEpochDay"] as? Number)?.toLong() ?: -1L,
            totalSolved = ((data["totalSolved"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            dailySolvedDate = (data["dailySolvedDate"] as? String).orEmpty(),
            dailyStreak = ((data["dailyStreak"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            dailyBestAccuracyPct = ((data["dailyBestAccuracyPct"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, 100),
            dailyBestSeconds = ((data["dailyBestSeconds"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            weeklyDiamondConversionsUsed = ((data["weeklyDiamondConversionsUsed"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, 10),
            diamondConversionWeekKey = (data["diamondConversionWeekKey"] as? String).orEmpty(),
            dailyFreeDuelRewardsDate = (data["dailyFreeDuelRewardsDate"] as? String).orEmpty(),
            dailyFreeDuelRewardsCount = ((data["dailyFreeDuelRewardsCount"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY),
            ownedReadingThemes = (data["ownedReadingThemes"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { id -> id.isNotEmpty() && id.length <= 64 } }
                ?.toSet()
                .orEmpty(),
            activeReadingThemeId = (data["activeReadingThemeId"] as? String).orEmpty().take(64),
            ownedReadingFonts = (data["ownedReadingFonts"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { id -> id.isNotEmpty() && id.length <= 64 } }
                ?.toSet()
                .orEmpty(),
            activeReadingFontId = (data["activeReadingFontId"] as? String).orEmpty().take(64),
            monthlyCycleNumber = ((data["monthlyCycleNumber"] as? Number)?.toInt() ?: 1)
                .coerceIn(1, 100_000),
            monthlyCycleStartEpochDay = (data["monthlyCycleStartEpochDay"] as? Number)?.toLong() ?: -1L,
            monthlyClaimedDays = (data["monthlyClaimedDays"] as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }
                ?.filter { it in 1..MonthlyCheckInSpec.CYCLE_LENGTH_DAYS }
                ?.toSet()
                .orEmpty(),
            monthlyLastClaimEpochDay = (data["monthlyLastClaimEpochDay"] as? Number)?.toLong() ?: -1L,
            updatedAtMs = updatedAtMs
        )
    }

    companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_USERNAMES = "usernames"
    }
}
