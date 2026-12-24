package com.example.data.remote.firebase

import android.content.Context
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.model.MultiplayerSpec
import com.google.firebase.Firebase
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
import java.util.Locale
import java.util.UUID

class RoomAccessDeniedException(message: String) : IllegalStateException(message)

class MultiplayerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreDatabaseProvider.get(context.applicationContext),
        auth = Firebase.auth
    )

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    private fun sanitizeUsername(raw: String, fallbackUid: String): String {
        val cleaned = CloudSyncMerger.normalizeUsername(raw)
        if (CloudSyncMerger.isValidUsername(cleaned)) return cleaned
        val fallback = "r_${fallbackUid.lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }.take(10)}"
        return if (CloudSyncMerger.isValidUsername(fallback)) fallback else "reader_01"
    }

    private fun sanitizeDisplayName(raw: String, fallbackUsername: String): String =
        raw.trim().ifBlank { "@$fallbackUsername" }.take(80)

    private fun normalizeRoomCode(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

    suspend fun createPvPRoom(
        hostUsername: String,
        hostDisplayName: String
    ): Result<MultiplayerRoomDoc> = createRoomInternal(
        mode = MultiplayerConstants.MODE_PVP_1V1,
        stakeCoins = MultiplayerSpec.PVP_1V1_STAKE_COINS,
        rakePercent = 0,
        hostUsername = hostUsername,
        hostDisplayName = hostDisplayName
    )

    suspend fun createTvTRoom(
        stakeCoins: Int,
        hostUsername: String,
        hostDisplayName: String
    ): Result<MultiplayerRoomDoc> {
        if (!MultiplayerSpec.isValidTvTStake(stakeCoins)) {
            return Result.failure(
                IllegalArgumentException("Select a valid 2v2 stake: ${MultiplayerSpec.TVT_STAKE_TIERS_COINS.joinToString("/")} Coins.")
            )
        }
        return createRoomInternal(
            mode = MultiplayerConstants.MODE_TVT_2V2,
            stakeCoins = stakeCoins,
            rakePercent = MultiplayerSpec.tvtRakePercent(stakeCoins),
            hostUsername = hostUsername,
            hostDisplayName = hostDisplayName
        )
    }

    private suspend fun createRoomInternal(
        mode: String,
        stakeCoins: Int,
        rakePercent: Int,
        hostUsername: String,
        hostDisplayName: String
    ): Result<MultiplayerRoomDoc> {
        val roomId = "room_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            val uid = requireUid()
            val safeUsername = sanitizeUsername(hostUsername, uid)
            val safeDisplay = sanitizeDisplayName(hostDisplayName, safeUsername)
            val nowMs = System.currentTimeMillis()

            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val playerRef = roomRef.collection(SUBCOLLECTION_PLAYERS).document(uid)

            var createdRoomCode = ""
            var attempt = 0
            while (attempt < 3) {
                attempt++
                val candidateCode = MultiplayerConstants.generateRoomCode()
                val codeRef = db.collection(COLLECTION_ROOM_CODES).document(candidateCode)

                val roomData = linkedMapOf<String, Any>(
                    "roomCode" to candidateCode,
                    "hostUid" to uid,
                    "mode" to mode,
                    "status" to MultiplayerRoomStatus.LOBBY.wireName,
                    "stakeCoins" to stakeCoins,
                    "rakePercent" to rakePercent,
                    "memberUids" to listOf(uid),
                    "invitedUids" to emptyList<String>(),
                    "teamA" to listOf(uid),
                    "teamB" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val codeData = linkedMapOf<String, Any>(
                    "roomId" to roomId,
                    "hostUid" to uid,
                    "roomCode" to candidateCode,
                    "mode" to mode,
                    "status" to MultiplayerRoomStatus.LOBBY.wireName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val playerData = linkedMapOf<String, Any>(
                    "uid" to uid,
                    "memberUids" to listOf(uid),
                    "username" to safeUsername,
                    "displayName" to safeDisplay,
                    "team" to "A",
                    "ready" to false,
                    "passageHashVerified" to false,
                    "foundCount" to 0,
                    "totalWords" to 0,
                    "score" to 0,
                    "accuracyPct" to 100,
                    "hintsUsed" to 0,
                    "elapsedSeconds" to 0,
                    "finished" to false,
                    "lastHeartbeatMs" to nowMs,
                    "disconnected" to false,
                    "forfeited" to false,
                    "stakeLocked" to false,
                    "stakeSettled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                val collision = db.runTransaction { tx ->
                    val existingCode = tx.get(codeRef)
                    if (existingCode.exists()) {
                        return@runTransaction true
                    }
                    tx.set(roomRef, roomData)
                    tx.set(codeRef, codeData)
                    tx.set(playerRef, playerData)
                    false
                }.await()

                if (!collision) {
                    createdRoomCode = candidateCode
                    break
                }
            }
            if (createdRoomCode.isEmpty()) {
                return Result.failure(IllegalStateException("Could not allocate a unique room code. Please try again."))
            }

            Result.success(
                MultiplayerRoomDoc(
                    roomId = roomId,
                    roomCode = createdRoomCode,
                    hostUid = uid,
                    mode = mode,
                    status = MultiplayerRoomStatus.LOBBY,
                    stakeCoins = stakeCoins,
                    rakePercent = rakePercent,
                    memberUids = listOf(uid),
                    invitedUids = emptyList(),
                    teamA = listOf(uid),
                    teamB = emptyList()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendInvite(
        room: MultiplayerRoomDoc,
        fromUsername: String,
        target: UsernameSearchResult,
        targetWordCount: Int,
        difficultyLevel: Int,
        teamSlot: String = "B"
    ): Result<MultiplayerInviteDoc> {
        val inviteId = "inv_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "$COLLECTION_INVITES/$inviteId"
        return try {
            val uid = requireUid()
            if (uid == target.uid) {
                return Result.failure(IllegalArgumentException("You can't invite yourself."))
            }
            if (room.hostUid != uid) {
                return Result.failure(IllegalStateException("Only the host can send invites."))
            }
            if (target.uid !in room.invitedUids && room.invitedUids.size >= 3) {
                return Result.failure(IllegalStateException("Maximum of 3 pending invites per room."))
            }
            val safeFrom = sanitizeUsername(fromUsername, uid)
            val safeTo = sanitizeUsername(target.username, target.uid)
            val safeWords = MultiplayerSpec.clampWordCount(targetWordCount)
            val safeDiff = MultiplayerSpec.clampDifficultyLevel(difficultyLevel)
            val safeSlot = if (teamSlot == "A") "A" else "B"
            val expiresAtMs = System.currentTimeMillis() + MultiplayerSpec.INVITE_EXPIRY_MS

            val roomRef = db.collection(COLLECTION_ROOMS).document(room.roomId)
            val inviteRef = db.collection(COLLECTION_INVITES).document(inviteId)

            val inviteData = linkedMapOf<String, Any>(
                "roomId" to room.roomId,
                "fromUid" to uid,
                "fromUsername" to safeFrom,
                "toUid" to target.uid,
                "toUsername" to safeTo,
                "mode" to room.mode,
                "targetWordCount" to safeWords,
                "difficultyLevel" to safeDiff,
                "stakeCoins" to room.stakeCoins,
                "teamSlot" to safeSlot,
                "status" to "PENDING",
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { tx ->
                val roomSnap = tx.get(roomRef)
                if (!roomSnap.exists()) {
                    throw IllegalStateException("This duel room no longer exists.")
                }
                if (roomSnap.getString("hostUid") != uid) {
                    throw IllegalStateException("Only the host can send invites.")
                }
                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status != MultiplayerRoomStatus.LOBBY) {
                    throw IllegalStateException("Invites can only be sent while in the lobby.")
                }
                val existingInvited = roomSnap.stringList("invitedUids")
                val existingMembers = roomSnap.stringList("memberUids")
                if (target.uid in existingMembers) {
                    throw IllegalStateException("@$safeTo is already in this room.")
                }
                val updatedInvited = (existingInvited + target.uid).distinct()
                if (updatedInvited.size > 3) {
                    throw IllegalStateException("Maximum of 3 pending invites per room.")
                }
                tx.update(
                    roomRef,
                    mapOf(
                        "invitedUids" to updatedInvited,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(inviteRef, inviteData)
            }.await()

            Result.success(
                MultiplayerInviteDoc(
                    inviteId = inviteId,
                    roomId = room.roomId,
                    fromUid = uid,
                    fromUsername = safeFrom,
                    toUid = target.uid,
                    toUsername = safeTo,
                    mode = room.mode,
                    targetWordCount = safeWords,
                    difficultyLevel = safeDiff,
                    stakeCoins = room.stakeCoins,
                    teamSlot = safeSlot,
                    status = "PENDING",
                    expiresAtMs = expiresAtMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePendingInvites(myUid: String): Flow<List<MultiplayerInviteDoc>> =
        db.collection(COLLECTION_INVITES)
            .whereEqualTo("toUid", myUid)
            .whereEqualTo("status", "PENDING")
            .snapshots()
            .map { snapshot ->
                val nowMs = System.currentTimeMillis()
                snapshot.documents
                    .mapNotNull { it.toInviteDoc() }
                    .filter { !it.isExpired(nowMs) }
                    .sortedByDescending { it.expiresAtMs }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) {
                    (firestoreError ?: (error as? Exception))?.let {
                        handleFirestoreError(it, OperationType.LIST, COLLECTION_INVITES)
                    }
                }
                throw error
            }

    suspend fun acceptInvite(
        invite: MultiplayerInviteDoc,
        myUsername: String,
        myDisplayName: String
    ): Result<String> {
        val path = "$COLLECTION_ROOMS/${invite.roomId}"
        return try {
            val uid = requireUid()
            if (invite.isExpired()) {
                runCatching { expireOrDeclineInvite(invite.inviteId, "EXPIRED") }
                return Result.failure(IllegalStateException("This invite has expired."))
            }
            val safeUsername = sanitizeUsername(myUsername, uid)
            val safeDisplay = sanitizeDisplayName(myDisplayName, safeUsername)
            val nowMs = System.currentTimeMillis()

            val inviteRef = db.collection(COLLECTION_INVITES).document(invite.inviteId)
            val roomRef = db.collection(COLLECTION_ROOMS).document(invite.roomId)
            val myPlayerRef = roomRef.collection(SUBCOLLECTION_PLAYERS).document(uid)

            db.runTransaction { transaction ->
                val roomSnap = transaction.get(roomRef)
                if (!roomSnap.exists()) {
                    throw IllegalStateException("This duel room no longer exists.")
                }
                val mode = roomSnap.getString("mode") ?: MultiplayerConstants.MODE_PVP_1V1
                val isTvT = mode == MultiplayerConstants.MODE_TVT_2V2
                val maxMembers = if (isTvT) 4 else 2
                val maxPerTeam = if (isTvT) 2 else 1

                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status != MultiplayerRoomStatus.LOBBY) {
                    throw IllegalStateException("This match has already started or closed.")
                }

                val existingMembers = roomSnap.stringList("memberUids")
                val existingInvited = roomSnap.stringList("invitedUids")
                val existingTeamA = roomSnap.stringList("teamA")
                val existingTeamB = roomSnap.stringList("teamB")
                val alreadyMember = uid in existingMembers

                if (!alreadyMember && existingMembers.size >= maxMembers) {
                    throw IllegalStateException(
                        if (isTvT) "This 2v2 room is already full." else "This 1v1 room is already full."
                    )
                }

                // Read all existing player docs BEFORE any writes (Firestore transaction requirement).
                val existingPlayerSnaps = existingMembers
                    .filter { it != uid }
                    .map { memberId ->
                        val ref = roomRef.collection(SUBCOLLECTION_PLAYERS).document(memberId)
                        ref to transaction.get(ref)
                    }
                val myPlayerSnap = transaction.get(myPlayerRef)

                val updatedMembers = if (alreadyMember) existingMembers else (existingMembers + uid).distinct()
                var updatedTeamA = existingTeamA
                var updatedTeamB = existingTeamB
                val assignedTeam: String

                if (uid in existingTeamA) {
                    assignedTeam = "A"
                } else if (uid in existingTeamB) {
                    assignedTeam = "B"
                } else {
                    val preferA = invite.teamSlot == "A"
                    if (preferA && existingTeamA.size < maxPerTeam) {
                        updatedTeamA = (existingTeamA + uid).distinct()
                        assignedTeam = "A"
                    } else if (existingTeamB.size < maxPerTeam) {
                        updatedTeamB = (existingTeamB + uid).distinct()
                        assignedTeam = "B"
                    } else if (existingTeamA.size < maxPerTeam) {
                        updatedTeamA = (existingTeamA + uid).distinct()
                        assignedTeam = "A"
                    } else {
                        throw IllegalStateException("No open team slots left.")
                    }
                }

                transaction.update(
                    inviteRef,
                    mapOf(
                        "status" to "ACCEPTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (!alreadyMember) {
                    val roomUpdates = mutableMapOf<String, Any>(
                        "memberUids" to updatedMembers,
                        "teamA" to updatedTeamA,
                        "teamB" to updatedTeamB,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (uid in existingInvited) {
                        roomUpdates["invitedUids"] = existingInvited.filter { it != uid }
                    }
                    transaction.update(roomRef, roomUpdates)
                }

                // Keep memberUids denormalized across all existing player docs for non-get() list queries.
                existingPlayerSnaps.forEach { (ref, snap) ->
                    if (snap.exists()) {
                        val docMembers = snap.stringList("memberUids")
                        if (uid !in docMembers) {
                            transaction.update(
                                ref,
                                mapOf(
                                    "memberUids" to (docMembers + uid).distinct(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                if (!myPlayerSnap.exists()) {
                    val myPlayerData = linkedMapOf<String, Any>(
                        "uid" to uid,
                        "memberUids" to updatedMembers,
                        "username" to safeUsername,
                        "displayName" to safeDisplay,
                        "team" to assignedTeam,
                        "ready" to false,
                        "passageHashVerified" to false,
                        "foundCount" to 0,
                        "totalWords" to 0,
                        "score" to 0,
                        "accuracyPct" to 100,
                        "hintsUsed" to 0,
                        "elapsedSeconds" to 0,
                        "finished" to false,
                        "lastHeartbeatMs" to nowMs,
                        "disconnected" to false,
                        "forfeited" to false,
                        "stakeLocked" to false,
                        "stakeSettled" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    transaction.set(myPlayerRef, myPlayerData)
                }
            }.await()

            Result.success(invite.roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun declineInvite(inviteId: String): Result<Unit> =
        expireOrDeclineInvite(inviteId, "DECLINED")

    suspend fun cancelInvite(inviteId: String): Result<Unit> =
        expireOrDeclineInvite(inviteId, "CANCELLED")

    private suspend fun expireOrDeclineInvite(inviteId: String, nextStatus: String): Result<Unit> {
        val path = "$COLLECTION_INVITES/$inviteId"
        return try {
            val uid = requireUid()
            val inviteRef = db.collection(COLLECTION_INVITES).document(inviteId)
            var roomIdToClean = ""
            var targetUidToClean = ""

            db.runTransaction { tx ->
                val inviteSnap = tx.get(inviteRef)
                if (!inviteSnap.exists()) {
                    throw IllegalStateException("Invite not found.")
                }
                if (inviteSnap.getString("status") != "PENDING") {
                    return@runTransaction
                }
                roomIdToClean = inviteSnap.getString("roomId").orEmpty()
                targetUidToClean = inviteSnap.getString("toUid").orEmpty()
                tx.update(
                    inviteRef,
                    mapOf(
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (roomIdToClean.isNotBlank() && targetUidToClean.isNotBlank()) {
                val roomRef = db.collection(COLLECTION_ROOMS).document(roomIdToClean)
                runCatching {
                    db.runTransaction { tx ->
                        val roomSnap = tx.get(roomRef)
                        if (!roomSnap.exists()) return@runTransaction
                        val roomStatus = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                        val existingInvited = roomSnap.stringList("invitedUids")
                        val existingMembers = roomSnap.stringList("memberUids")
                        val canRemove = roomStatus == MultiplayerRoomStatus.LOBBY &&
                            targetUidToClean in existingInvited &&
                            targetUidToClean !in existingMembers &&
                            (roomSnap.getString("hostUid") == uid || targetUidToClean == uid)
                        if (canRemove) {
                            tx.update(
                                roomRef,
                                mapOf(
                                    "invitedUids" to existingInvited.filter { it != targetUidToClean },
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }.await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Looks up a 6-character room code and returns its `roomId` when the signed-in user
     * is invited or already a member. Returns a clear message if uninvited.
     */
    suspend fun lookupRoomByCode(rawCode: String): Result<String> {
        val code = normalizeRoomCode(rawCode)
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("Enter a 6-character room code."))
        }
        return try {
            requireUid()
            val codeSnap = db.collection(COLLECTION_ROOM_CODES).document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalStateException("Room code \"$code\" not found."))
            }
            val roomId = codeSnap.getString("roomId").orEmpty()
            val status = MultiplayerRoomStatus.fromWireName(codeSnap.getString("status"))
            if (roomId.isBlank()) {
                return Result.failure(IllegalStateException("Room code \"$code\" is invalid."))
            }
            if (status == MultiplayerRoomStatus.COMPLETED || status == MultiplayerRoomStatus.CANCELLED) {
                return Result.failure(IllegalStateException("That duel has already ended."))
            }
            try {
                val roomSnap = db.collection(COLLECTION_ROOMS).document(roomId).get().await()
                if (!roomSnap.exists()) {
                    return Result.failure(IllegalStateException("Duel room not found."))
                }
                Result.success(roomId)
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    Result.failure(
                        RoomAccessDeniedException(
                            "Ask the host to invite your @username first, then tap Join."
                        )
                    )
                } else {
                    throw e
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$COLLECTION_ROOM_CODES/$code")
            Result.failure(e)
        }
    }

    fun observeRoom(roomId: String): Flow<MultiplayerRoomDoc?> =
        db.collection(COLLECTION_ROOMS).document(roomId)
            .snapshots()
            .map { it.toRoomDoc() }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                (firestoreError ?: (error as? Exception))?.let {
                    handleFirestoreError(it, OperationType.GET, "$COLLECTION_ROOMS/$roomId")
                }
                throw error
            }

    fun observeRoomPlayers(roomId: String): Flow<List<MultiplayerPlayerDoc>> =
        db.collection(COLLECTION_ROOMS).document(roomId)
            .collection(SUBCOLLECTION_PLAYERS)
            .whereArrayContains("memberUids", requireUid())
            .snapshots()
            .map { snapshot -> snapshot.documents.mapNotNull { it.toPlayerDoc() } }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                (firestoreError ?: (error as? Exception))?.let {
                    handleFirestoreError(it, OperationType.LIST, "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS")
                }
                throw error
            }

    suspend fun publishPassageAndStartLoading(
        roomId: String,
        roomCode: String,
        spec: MultiplayerPassageSpec,
        passageHash: String
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            requireUid()
            db.runBatch { batch ->
                batch.update(
                    db.collection(COLLECTION_ROOMS).document(roomId),
                    mapOf(
                        "passage" to spec.toFirestoreMap(),
                        "passageHash" to passageHash,
                        "status" to MultiplayerRoomStatus.LOADING.wireName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection(COLLECTION_ROOM_CODES).document(roomCode),
                    mapOf(
                        "status" to MultiplayerRoomStatus.LOADING.wireName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markPlayerReady(
        roomId: String,
        uid: String,
        totalWords: Int,
        hashVerified: Boolean
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS/$uid"
        return try {
            val signedInUid = requireUid()
            check(signedInUid == uid) { "Cannot update another player's ready state." }
            db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PLAYERS).document(uid)
                .update(
                    mapOf(
                        "ready" to hashVerified,
                        "passageHashVerified" to hashVerified,
                        "totalWords" to totalWords.coerceIn(0, 500),
                        "lastHeartbeatMs" to System.currentTimeMillis(),
                        "disconnected" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startCountdown(
        roomId: String,
        roomCode: String,
        isHost: Boolean,
        targetWordCount: Int
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            val nowMs = System.currentTimeMillis()
            val startsAtMs = nowMs + 4_000L
            // Generous match clock scaling from 8 min (2k) to 45 min (30k)
            val durationMinutes = (6 + (targetWordCount / 1_000) * 1.2).toLong().coerceIn(8L, 45L)
            val endsAtMs = startsAtMs + durationMinutes * 60_000L

            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.COUNTDOWN.wireName,
                        "startsAtMs" to startsAtMs,
                        "endsAtMs" to endsAtMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (isHost) {
                runCatching {
                    db.collection(COLLECTION_ROOM_CODES).document(roomCode)
                        .update(
                            mapOf(
                                "status" to MultiplayerRoomStatus.COUNTDOWN.wireName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markRoomInProgress(roomId: String, roomCode: String, isHost: Boolean): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.IN_PROGRESS.wireName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (isHost) {
                runCatching {
                    db.collection(COLLECTION_ROOM_CODES).document(roomCode)
                        .update(
                            mapOf(
                                "status" to MultiplayerRoomStatus.IN_PROGRESS.wireName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePlayerProgress(
        roomId: String,
        uid: String,
        foundCount: Int,
        totalWords: Int,
        score: Int,
        accuracyPct: Int,
        hintsUsed: Int,
        elapsedSeconds: Int,
        finished: Boolean,
        forfeited: Boolean = false
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS/$uid"
        return try {
            val signedInUid = requireUid()
            check(signedInUid == uid) { "Cannot update another player's match progress." }
            val nowMs = System.currentTimeMillis()
            val payload = linkedMapOf<String, Any>(
                "foundCount" to foundCount.coerceIn(0, 500),
                "totalWords" to totalWords.coerceIn(0, 500),
                "score" to score.coerceIn(0, 1_000_000),
                "accuracyPct" to accuracyPct.coerceIn(0, 100),
                "hintsUsed" to hintsUsed.coerceIn(0, 500),
                "elapsedSeconds" to elapsedSeconds.coerceIn(0, 86_400),
                "finished" to (finished || forfeited),
                "forfeited" to forfeited,
                "disconnected" to false,
                "lastHeartbeatMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (finished || forfeited) {
                payload["finishedAtMs"] = nowMs
            }
            db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PLAYERS).document(uid)
                .update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendHeartbeat(roomId: String, uid: String): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS/$uid"
        return try {
            db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PLAYERS).document(uid)
                .update(
                    mapOf(
                        "lastHeartbeatMs" to System.currentTimeMillis(),
                        "disconnected" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Do not crash gameplay on transient heartbeat blip
            Result.failure(e)
        }
    }

    /**
     * Moves a player between Team A and Team B while the room is in LOBBY (host only).
     */
    suspend fun swapPlayerTeam(
        roomId: String,
        targetUid: String,
        toTeam: String
    ): Result<Unit> {
        val safeTeam = if (toTeam == "B") "B" else "A"
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            val uid = requireUid()
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val playerRef = roomRef.collection(SUBCOLLECTION_PLAYERS).document(targetUid)
            db.runTransaction { tx ->
                val roomSnap = tx.get(roomRef)
                if (!roomSnap.exists()) throw IllegalStateException("Room not found.")
                if (roomSnap.getString("hostUid") != uid) throw IllegalStateException("Only the host can assign teams.")
                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status != MultiplayerRoomStatus.LOBBY) throw IllegalStateException("Teams are locked once loading begins.")

                val maxPerTeam = if (roomSnap.getString("mode") == MultiplayerConstants.MODE_TVT_2V2) 2 else 1
                val teamA = roomSnap.stringList("teamA").toMutableList()
                val teamB = roomSnap.stringList("teamB").toMutableList()
                teamA.remove(targetUid)
                teamB.remove(targetUid)
                if (safeTeam == "A") {
                    if (teamA.size >= maxPerTeam) throw IllegalStateException("Team A is already full.")
                    teamA.add(targetUid)
                } else {
                    if (teamB.size >= maxPerTeam) throw IllegalStateException("Team B is already full.")
                    teamB.add(targetUid)
                }

                tx.update(
                    roomRef,
                    mapOf(
                        "teamA" to teamA,
                        "teamB" to teamB,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    playerRef,
                    mapOf(
                        "team" to safeTeam,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Records an append-only idempotent stake ledger entry (`LOCK`, `PAYOUT`, or `REFUND`).
     * Returns `true` if newly created, or `false` if this deterministic transaction already ran.
     */
    suspend fun recordStakeLedgerIdempotent(
        roomId: String,
        txType: String,
        amountCoins: Int,
        markPlayerLocked: Boolean? = null,
        markPlayerSettled: Boolean? = null
    ): Result<Boolean> {
        val safeType = when (txType.uppercase(Locale.ROOT)) {
            "LOCK", "PAYOUT", "REFUND" -> txType.uppercase(Locale.ROOT)
            else -> return Result.failure(IllegalArgumentException("Invalid ledger txType: $txType"))
        }
        val uid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val txId = "${roomId}_${uid}_${safeType.lowercase(Locale.ROOT)}"
        val ledgerRef = db.collection(COLLECTION_STAKE_LEDGER).document(txId)
        val playerRef = db.collection(COLLECTION_ROOMS).document(roomId)
            .collection(SUBCOLLECTION_PLAYERS).document(uid)

        return try {
            var createdNew = false
            db.runTransaction { tx ->
                val existing = tx.get(ledgerRef)
                if (existing.exists()) {
                    createdNew = false
                    return@runTransaction
                }
                tx.set(
                    ledgerRef,
                    linkedMapOf<String, Any>(
                        "roomId" to roomId,
                        "uid" to uid,
                        "txType" to safeType,
                        "amountCoins" to amountCoins.coerceIn(0, 800),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                val playerUpdates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (markPlayerLocked != null) playerUpdates["stakeLocked"] = markPlayerLocked
                if (markPlayerSettled != null) playerUpdates["stakeSettled"] = markPlayerSettled
                if (playerUpdates.size > 1) {
                    tx.update(playerRef, playerUpdates)
                }
                createdNew = true
            }.await()
            Result.success(createdNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_STAKE_LEDGER/$txId")
            Result.failure(e)
        }
    }

    suspend fun markPlayerStakeSettled(
        roomId: String,
        uid: String
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS/$uid"
        return try {
            val signedInUid = requireUid()
            check(signedInUid == uid) { "Cannot settle another player's stake status." }
            db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PLAYERS).document(uid)
                .update(
                    mapOf(
                        "stakeSettled" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun settleRoom(
        roomId: String,
        roomCode: String,
        isHost: Boolean,
        winnerTeam: String
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        val safeWinner = when (winnerTeam) {
            "A", "B", "DRAW" -> winnerTeam
            else -> "DRAW"
        }
        return try {
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.COMPLETED.wireName,
                        "winnerTeam" to safeWinner,
                        "settledAtMs" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (isHost) {
                runCatching {
                    db.collection(COLLECTION_ROOM_CODES).document(roomCode)
                        .update(
                            mapOf(
                                "status" to MultiplayerRoomStatus.COMPLETED.wireName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelRoom(roomId: String, roomCode: String, isHost: Boolean): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.CANCELLED.wireName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (isHost) {
                runCatching {
                    db.collection(COLLECTION_ROOM_CODES).document(roomCode)
                        .update(
                            mapOf(
                                "status" to MultiplayerRoomStatus.CANCELLED.wireName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.stringList(field: String): List<String> =
        (get(field) as? List<*>)?.mapNotNull { it as? String }.orEmpty()

    private fun DocumentSnapshot.toRoomDoc(): MultiplayerRoomDoc? {
        if (!exists()) return null
        val data = data ?: return null
        val passageSpec = (data["passage"] as? Map<*, *>)?.let { MultiplayerPassageSpec.fromFirestoreMap(it) }
        return MultiplayerRoomDoc(
            roomId = id,
            roomCode = (data["roomCode"] as? String).orEmpty(),
            hostUid = (data["hostUid"] as? String).orEmpty(),
            mode = (data["mode"] as? String) ?: MultiplayerConstants.MODE_PVP_1V1,
            status = MultiplayerRoomStatus.fromWireName(data["status"] as? String),
            stakeCoins = (data["stakeCoins"] as? Number)?.toInt() ?: 0,
            rakePercent = (data["rakePercent"] as? Number)?.toInt() ?: 0,
            memberUids = stringList("memberUids"),
            invitedUids = stringList("invitedUids"),
            teamA = stringList("teamA"),
            teamB = stringList("teamB"),
            passage = passageSpec,
            passageHash = (data["passageHash"] as? String).orEmpty(),
            startsAtMs = (data["startsAtMs"] as? Number)?.toLong() ?: 0L,
            endsAtMs = (data["endsAtMs"] as? Number)?.toLong() ?: 0L,
            winnerTeam = data["winnerTeam"] as? String,
            settledAtMs = (data["settledAtMs"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun DocumentSnapshot.toPlayerDoc(): MultiplayerPlayerDoc? {
        if (!exists()) return null
        val data = data ?: return null
        return MultiplayerPlayerDoc(
            uid = (data["uid"] as? String) ?: id,
            memberUids = stringList("memberUids"),
            username = (data["username"] as? String).orEmpty(),
            displayName = (data["displayName"] as? String).orEmpty(),
            team = (data["team"] as? String) ?: "A",
            ready = data["ready"] == true,
            passageHashVerified = data["passageHashVerified"] == true,
            foundCount = (data["foundCount"] as? Number)?.toInt() ?: 0,
            totalWords = (data["totalWords"] as? Number)?.toInt() ?: 0,
            score = (data["score"] as? Number)?.toInt() ?: 0,
            accuracyPct = (data["accuracyPct"] as? Number)?.toInt() ?: 100,
            hintsUsed = (data["hintsUsed"] as? Number)?.toInt() ?: 0,
            elapsedSeconds = (data["elapsedSeconds"] as? Number)?.toInt() ?: 0,
            finished = data["finished"] == true,
            finishedAtMs = (data["finishedAtMs"] as? Number)?.toLong() ?: 0L,
            lastHeartbeatMs = (data["lastHeartbeatMs"] as? Number)?.toLong() ?: 0L,
            disconnected = data["disconnected"] == true,
            forfeited = data["forfeited"] == true,
            stakeLocked = data["stakeLocked"] == true,
            stakeSettled = data["stakeSettled"] == true
        )
    }

    private fun DocumentSnapshot.toInviteDoc(): MultiplayerInviteDoc? {
        if (!exists()) return null
        val data = data ?: return null
        return MultiplayerInviteDoc(
            inviteId = id,
            roomId = (data["roomId"] as? String).orEmpty(),
            fromUid = (data["fromUid"] as? String).orEmpty(),
            fromUsername = (data["fromUsername"] as? String).orEmpty(),
            toUid = (data["toUid"] as? String).orEmpty(),
            toUsername = (data["toUsername"] as? String).orEmpty(),
            mode = (data["mode"] as? String) ?: MultiplayerConstants.MODE_PVP_1V1,
            targetWordCount = ((data["targetWordCount"] as? Number)?.toInt() ?: MultiplayerSpec.DEFAULT_WORDS),
            difficultyLevel = ((data["difficultyLevel"] as? Number)?.toInt() ?: 4),
            stakeCoins = ((data["stakeCoins"] as? Number)?.toInt() ?: 0),
            teamSlot = (data["teamSlot"] as? String) ?: "B",
            status = (data["status"] as? String) ?: "PENDING",
            expiresAtMs = (data["expiresAtMs"] as? Number)?.toLong() ?: 0L
        )
    }

    companion object {
        const val COLLECTION_INVITES = "invites"
        const val COLLECTION_ROOM_CODES = "roomCodes"
        const val COLLECTION_ROOMS = "rooms"
        const val COLLECTION_STAKE_LEDGER = "stakeLedger"
        const val SUBCOLLECTION_PLAYERS = "players"
    }
}
