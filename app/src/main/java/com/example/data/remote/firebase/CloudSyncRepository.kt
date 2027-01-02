package com.example.data.remote.firebase

import android.content.Context
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.CloudUserSnapshot
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.LevelBitsetCodec
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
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
    IllegalStateException("@$username is already taken. Try another.")

data class UsernameSearchResult(
    val uid: String,
    val username: String,
    val displayName: String,
    val avatarId: String = AvatarCatalog.DEFAULT_ID,
    val rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER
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
     * Atomically reserves a unique lowercase @username in `/usernames/{normalized}` with
     * `avatarId`, `displayName`, and `rankTier`, and mirrors them onto `/users/{uid}`.
     * Previous handle (if any) is deleted inside the same transaction.
     */
    suspend fun claimUsername(
        uid: String,
        rawUsername: String,
        displayName: String,
        email: String? = null,
        avatarId: String = AvatarCatalog.DEFAULT_ID,
        rankTier: String = AvatarCatalog.DEFAULT_RANK_TIER,
        initialSnapshot: CloudUserSnapshot? = null
    ): Result<String> {
        val normalized = CloudSyncMerger.normalizeUsername(rawUsername)
        if (!CloudSyncMerger.isValidUsername(normalized)) {
            return Result.failure(
                IllegalArgumentException("Use 3–20 lowercase letters, digits, or underscores.")
            )
        }
        val safeDisplayName = AvatarCatalog.sanitizeDisplayName(displayName)
            .ifBlank { normalized.take(AvatarCatalog.MAX_DISPLAY_NAME_LENGTH) }
        val safeAvatarId = AvatarCatalog.sanitizeId(avatarId)
        val safeRankTier = AvatarCatalog.sanitizeRankTier(rankTier)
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

                // Read previous handle doc before any writes so Firestore rules never fail
                // with PERMISSION_DENIED when deleting a missing or differently-owned handle.
                val prevRef = previousUsername?.let { db.collection(COLLECTION_USERNAMES).document(it) }
                val prevSnap = prevRef?.let { transaction.get(it) }

                if (!existingUsernameSnap.exists()) {
                    val usernameDoc = mapOf(
                        "uid" to uid,
                        "username" to normalized,
                        "displayName" to safeDisplayName,
                        "avatarId" to safeAvatarId,
                        "rankTier" to safeRankTier,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    transaction.set(usernameRef, usernameDoc)
                }

                if (prevRef != null && prevSnap?.exists() == true && prevSnap.getString("uid") == uid) {
                    transaction.delete(prevRef)
                }

                if (existingUserSnap.exists()) {
                    transaction.update(
                        userRef,
                        mapOf(
                            "username" to normalized,
                            "displayName" to safeDisplayName,
                            "avatarId" to safeAvatarId,
                            "rankTier" to safeRankTier,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val initialUserDoc = if (initialSnapshot != null) {
                        buildUserProfilePayload(
                            uid = uid,
                            email = email,
                            snapshot = initialSnapshot.copy(
                                uid = uid,
                                username = normalized,
                                displayName = safeDisplayName,
                                avatarId = safeAvatarId,
                                rankTier = safeRankTier
                            ),
                            includeCreatedAt = true,
                            deviceId = null
                        )
                    } else {
                        mutableMapOf<String, Any>(
                            "uid" to uid,
                            "username" to normalized,
                            "displayName" to safeDisplayName,
                            "avatarId" to safeAvatarId,
                            "rankTier" to safeRankTier,
                            "onlinePoints" to 0,
                            "wins" to 0,
                            "losses" to 0,
                            "draws" to 0,
                            "schemaVersion" to CloudSyncMerger.CURRENT_SCHEMA_VERSION,
                            "journeyLevel" to 1,
                            "coins" to HuntCoinEconomy.WELCOME_BONUS_COINS,
                            "diamonds" to 0,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).also { map ->
                            if (!email.isNullOrBlank()) {
                                map["email"] = email.trim().take(254)
                            }
                        }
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
                        displayName = doc.getString("displayName").orEmpty().ifBlank { "@$username" },
                        avatarId = AvatarCatalog.sanitizeId(doc.getString("avatarId")),
                        rankTier = AvatarCatalog.sanitizeRankTier(doc.getString("rankTier"))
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

    /**
     * Builds the strict `(default)` Firestore payload matching `firestore.rules` `/users/{uid}`.
     * Zero legacy dead fields (`pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*`, `photoUrl`).
     */
    internal fun buildUserProfilePayload(
        uid: String,
        email: String?,
        snapshot: CloudUserSnapshot,
        includeCreatedAt: Boolean,
        deviceId: String?
    ): Map<String, Any> {
        val rawUsername = CloudSyncMerger.normalizeUsername(snapshot.username)
        val safeUsername = rawUsername.takeIf { CloudSyncMerger.isValidUsername(it) }
        val safeDisplayName = AvatarCatalog.sanitizeDisplayName(snapshot.displayName).ifBlank { null }
        val completedBits = LevelBitsetCodec.encodeLevelSet(snapshot.completedCampaignLevels)
        val masteryBits = LevelBitsetCodec.encodeLevelSet(snapshot.masteryDiamondLevels)
        val starsPacked = LevelBitsetCodec.encodeLevelStars(snapshot.campaignLevelStars)
        val masteryTiersPacked = LevelBitsetCodec.encodeLevelMasteryTiers(snapshot.campaignLevelMasteryTiers)
        val attemptsJson = LevelBitsetCodec.encodeLevelAttempts(snapshot.campaignLevelAttempts)

        val boundedTiers = snapshot.huntTopicTiers.entries
            .take(HuntAdaptiveEngine.MAX_STORED_TOPICS)
            .associate { it.key.take(64) to HuntAdaptiveEngine.clampTier(it.value) }

        val boundedOpponents = CloudSyncMerger.sanitizeOpponentsMap(snapshot.onlineRewardOpponentsToday)

        val map = linkedMapOf<String, Any?>(
            "uid" to if (includeCreatedAt) uid else null,
            "email" to email?.trim()?.take(254)?.ifBlank { null },
            "username" to safeUsername,
            "displayName" to safeDisplayName,
            "avatarId" to AvatarCatalog.sanitizeId(snapshot.avatarId),
            "rankTier" to AvatarCatalog.sanitizeRankTier(snapshot.rankTier),
            "onlinePoints" to snapshot.onlinePoints.coerceAtLeast(0),
            "wins" to snapshot.wins.coerceAtLeast(0),
            "losses" to snapshot.losses.coerceAtLeast(0),
            "draws" to snapshot.draws.coerceAtLeast(0),
            "schemaVersion" to snapshot.schemaVersion.coerceIn(CloudSyncMerger.CURRENT_SCHEMA_VERSION, 10),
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
            "streakDays" to snapshot.streakDays.coerceAtLeast(0),
            "lastPlayedEpochDay" to snapshot.lastPlayedEpochDay.takeIf { it in 0L..1_000_000L },
            "totalSolved" to snapshot.totalSolved.coerceAtLeast(0),
            "dailySolvedDate" to snapshot.dailySolvedDate.take(16).ifBlank { null },
            "dailyStreak" to snapshot.dailyStreak.coerceAtLeast(0),
            "dailyBestAccuracyPct" to snapshot.dailyBestAccuracyPct.coerceIn(0, 100),
            "dailyBestSeconds" to snapshot.dailyBestSeconds.coerceIn(0, 86_400),
            "onlineRewardDate" to snapshot.onlineRewardDate.take(16).ifBlank { null },
            "onlineRewardWinsToday" to snapshot.onlineRewardWinsToday.coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY),
            "onlineRewardOpponentsToday" to boundedOpponents.ifEmpty { null },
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

        val rawOpponents = data["onlineRewardOpponentsToday"] as? Map<*, *>
        val opponents = linkedMapOf<String, Int>()
        rawOpponents?.forEach { (k, v) ->
            val key = k as? String
            val num = (v as? Number)?.toInt()
            if (!key.isNullOrBlank() && num != null && num > 0) {
                opponents[key.take(128)] = num
            }
        }

        val updatedTs = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: (data["updatedAt"] as? Timestamp)
        val updatedAtMs = updatedTs?.toDate()?.time ?: 0L

        return CloudUserSnapshot(
            uid = (data["uid"] as? String) ?: id,
            username = (data["username"] as? String).orEmpty(),
            displayName = AvatarCatalog.sanitizeDisplayName(data["displayName"] as? String),
            avatarId = AvatarCatalog.sanitizeId(data["avatarId"] as? String),
            rankTier = AvatarCatalog.sanitizeRankTier(data["rankTier"] as? String),
            onlinePoints = ((data["onlinePoints"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            wins = ((data["wins"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            losses = ((data["losses"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            draws = ((data["draws"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            schemaVersion = (data["schemaVersion"] as? Number)?.toInt()
                ?: CloudSyncMerger.CURRENT_SCHEMA_VERSION,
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
            streakDays = ((data["streakDays"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            lastPlayedEpochDay = (data["lastPlayedEpochDay"] as? Number)?.toLong() ?: -1L,
            totalSolved = ((data["totalSolved"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            dailySolvedDate = (data["dailySolvedDate"] as? String).orEmpty().take(16),
            dailyStreak = ((data["dailyStreak"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            dailyBestAccuracyPct = ((data["dailyBestAccuracyPct"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, 100),
            dailyBestSeconds = ((data["dailyBestSeconds"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, 86_400),
            onlineRewardDate = (data["onlineRewardDate"] as? String).orEmpty().take(16),
            onlineRewardWinsToday = ((data["onlineRewardWinsToday"] as? Number)?.toInt() ?: 0)
                .coerceIn(0, AvatarCatalog.MAX_ONLINE_REWARD_WINS_PER_DAY),
            onlineRewardOpponentsToday = CloudSyncMerger.sanitizeOpponentsMap(opponents),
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

    /**
     * Deletes the signed-in user's cloud records (`invites`, recent `dailyChallenges` entries,
     * owned `@username` reservation, and `users/{uid}` profile) while requiring zero new
     * composite indexes. Fails loudly only if deleting `users/{uid}` itself fails.
     */
    suspend fun deleteUserCloudData(
        uid: String,
        cachedUsername: String,
        dailyDateKeysToCheck: List<String>
    ): Result<Unit> {
        val cleanUid = uid.trim()
        val path = "$COLLECTION_USERS/$cleanUid"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == cleanUid) { "Signed-in user changed; refusing cross-user delete." }

            val userRef = db.collection(COLLECTION_USERS).document(cleanUid)
            val userSnap = runCatching { userRef.get().await() }.getOrNull()
            val cloudUsername = userSnap?.getString("username").orEmpty()
            val cloudDailySolvedDate = userSnap?.getString("dailySolvedDate").orEmpty()

            // 1. Delete sent and received invites (single-field indexes on fromUid / toUid).
            runCatching {
                val sentSnap = db.collection("invites").whereEqualTo("fromUid", cleanUid).get().await()
                val recvSnap = db.collection("invites").whereEqualTo("toUid", cleanUid).get().await()
                val allInvites = (sentSnap.documents + recvSnap.documents).distinctBy { it.id }
                val pendingFromMe = allInvites.filter {
                    it.getString("status") == "PENDING" && it.getString("fromUid") == cleanUid
                }
                val pendingToMe = allInvites.filter {
                    it.getString("status") == "PENDING" && it.getString("toUid") == cleanUid
                }
                val deletableNow = allInvites.filter {
                    it.getString("status") in setOf("ACCEPTED", "DECLINED", "EXPIRED", "CANCELLED")
                }
                val pendingAll = pendingFromMe + pendingToMe
                if (pendingAll.isNotEmpty()) {
                    pendingAll.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { doc ->
                            val nextStatus = if (doc.getString("fromUid") == cleanUid) "CANCELLED" else "DECLINED"
                            batch.update(
                                doc.reference,
                                mapOf(
                                    "status" to nextStatus,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        batch.commit().await()
                    }
                }
                (deletableNow + pendingAll).chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            // 2. Delete recent & known Daily Challenge leaderboard entries (exact doc refs).
            val dateKeyRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
            val uniqueDates = (dailyDateKeysToCheck + cloudDailySolvedDate)
                .map { it.trim() }
                .filter { dateKeyRegex.matches(it) }
                .distinct()
            for (dateKey in uniqueDates) {
                runCatching {
                    val entryRef = db.collection("dailyChallenges")
                        .document(dateKey)
                        .collection("entries")
                        .document(cleanUid)
                    if (entryRef.get().await().exists()) {
                        entryRef.delete().await()
                    }
                }
            }

            // 3. Release claimed @username(s) if owned by this user.
            val candidateHandles = listOf(cloudUsername, cachedUsername)
                .map { CloudSyncMerger.normalizeUsername(it) }
                .filter { CloudSyncMerger.isValidUsername(it) }
                .distinct()
            for (handle in candidateHandles) {
                runCatching {
                    val handleRef = db.collection(COLLECTION_USERNAMES).document(handle)
                    val snap = handleRef.get().await()
                    if (snap.exists() && snap.getString("uid") == cleanUid) {
                        handleRef.delete().await()
                    }
                }
            }

            // 4. Delete private profile doc (requires updated firestore.rules).
            if (userSnap == null || userSnap.exists()) {
                userRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_USERNAMES = "usernames"

        fun isNotFoundError(throwable: Throwable?): Boolean {
            if (throwable == null) return false
            val firestoreEx = generateSequence(throwable) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            return firestoreEx?.code == FirebaseFirestoreException.Code.NOT_FOUND
        }
    }
}
