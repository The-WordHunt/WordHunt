package com.example.data.remote.firebase

import android.content.Context
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.MultiplayerPassageSpec
import com.example.domain.engine.VsTeam
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.VsModeConstants
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

class RoomAccessDeniedException(message: String) : IllegalStateException(message)

/**
 * Lean `(default)` Firestore repository for unified PvP (`1v1`) & TvT (`2v2`) sticky
 * single-clue matches. Strictly matches `firestore.rules` 1:1 with zero `stakeLedger` writes.
 */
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
        AvatarCatalog.sanitizeDisplayName(raw).ifBlank { "@$fallbackUsername" }
            .take(AvatarCatalog.MAX_DISPLAY_NAME_LENGTH)

    private fun sanitizeTopicId(raw: String?): String =
        raw?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(64)
            ?: VsModeConstants.DEFAULT_TOPIC_ID

    private fun normalizeRoomCode(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

    private fun sanitizeMode(mode: String): String =
        if (mode == MultiplayerConstants.MODE_TVT_2V2) {
            MultiplayerConstants.MODE_TVT_2V2
        } else {
            MultiplayerConstants.MODE_PVP_1V1
        }

    private fun buildNewPlayerMap(
        uid: String,
        memberUids: List<String>,
        username: String,
        displayName: String,
        avatarId: String,
        team: String,
        nowMs: Long
    ): LinkedHashMap<String, Any> = linkedMapOf(
        "uid" to uid,
        "memberUids" to memberUids,
        "username" to username,
        "displayName" to displayName,
        "avatarId" to AvatarCatalog.sanitizeId(avatarId),
        "team" to if (team == "B") "B" else "A",
        "ready" to false,
        "passageHashVerified" to false,
        "totalPoints" to 0,
        "roundsWon" to 0,
        "totalFound" to 0,
        "totalMistakes" to 0,
        "hintsUsed" to 0,
        "clueHelpersUsed" to 0,
        "lastHeartbeatMs" to nowMs,
        "disconnected" to false,
        "forfeited" to false,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun buildRoundFieldsMap(doc: MultiplayerRoundDoc): LinkedHashMap<String, Any?> = linkedMapOf(
        "roundIndex" to doc.roundIndex,
        "memberUids" to doc.memberUids,
        "teamALocked" to doc.teamALocked,
        "teamAFinderUid" to doc.teamAFinderUid,
        "teamAPoints" to doc.teamAPoints,
        "teamAWrongTaps" to doc.teamAWrongTaps,
        "teamAAssistsUsed" to doc.teamAAssistsUsed,
        "teamAElapsedMs" to doc.teamAElapsedMs,
        "teamAClaimedAtMs" to doc.teamAClaimedAtMs,
        "teamBLocked" to doc.teamBLocked,
        "teamBFinderUid" to doc.teamBFinderUid,
        "teamBPoints" to doc.teamBPoints,
        "teamBWrongTaps" to doc.teamBWrongTaps,
        "teamBAssistsUsed" to doc.teamBAssistsUsed,
        "teamBElapsedMs" to doc.teamBElapsedMs,
        "teamBClaimedAtMs" to doc.teamBClaimedAtMs,
        "graceSecondsGranted" to doc.graceSecondsGranted,
        "rivalTeamWithGrace" to doc.rivalTeamWithGrace,
        "closed" to doc.closed
    )

    /**
     * Unified room creation transaction with collision-safe 6-char `roomCodes/{code}` allocation.
     */
    suspend fun createRoom(
        mode: String,
        difficultyLevel: Int,
        topicId: String,
        hostUsername: String,
        hostDisplayName: String,
        hostAvatarId: String = AvatarCatalog.DEFAULT_ID
    ): Result<MultiplayerRoomDoc> {
        val roomId = "room_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            val uid = requireUid()
            val safeMode = sanitizeMode(mode)
            val safeDiff = VsModeConstants.clampDifficultyLevel(difficultyLevel)
            val safeTopic = sanitizeTopicId(topicId)
            val safeUsername = sanitizeUsername(hostUsername, uid)
            val safeDisplay = sanitizeDisplayName(hostDisplayName, safeUsername)
            val safeAvatar = AvatarCatalog.sanitizeId(hostAvatarId)
            val nowMs = System.currentTimeMillis()

            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val playerRef = roomRef.collection(SUBCOLLECTION_PLAYERS).document(uid)

            var createdRoomCode = ""
            var attempt = 0
            while (attempt < 4) {
                attempt++
                val candidateCode = MultiplayerConstants.generateRoomCode()
                val codeRef = db.collection(COLLECTION_ROOM_CODES).document(candidateCode)

                val roomData = linkedMapOf<String, Any?>(
                    "roomCode" to candidateCode,
                    "hostUid" to uid,
                    "mode" to safeMode,
                    "status" to MultiplayerRoomStatus.LOBBY.wireName,
                    "difficultyLevel" to safeDiff,
                    "topicId" to safeTopic,
                    "memberUids" to listOf(uid),
                    "invitedUids" to emptyList<String>(),
                    "teamA" to listOf(uid),
                    "teamB" to emptyList<String>(),
                    "totalRounds" to 0,
                    "currentRoundIndex" to 0,
                    "teamAPoints" to 0,
                    "teamBPoints" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val codeData = linkedMapOf<String, Any>(
                    "roomId" to roomId,
                    "hostUid" to uid,
                    "roomCode" to candidateCode,
                    "mode" to safeMode,
                    "status" to MultiplayerRoomStatus.LOBBY.wireName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val playerData = buildNewPlayerMap(
                    uid = uid,
                    memberUids = listOf(uid),
                    username = safeUsername,
                    displayName = safeDisplay,
                    avatarId = safeAvatar,
                    team = "A",
                    nowMs = nowMs
                )

                val collision = db.runTransaction { tx ->
                    val existingCode = tx.get(codeRef)
                    if (existingCode.exists()) return@runTransaction true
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
                    mode = safeMode,
                    status = MultiplayerRoomStatus.LOBBY,
                    difficultyLevel = safeDiff,
                    topicId = safeTopic,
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
        fromAvatarId: String = AvatarCatalog.DEFAULT_ID,
        target: UsernameSearchResult,
        difficultyLevel: Int = room.difficultyLevel,
        topicId: String = room.topicId,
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
            val safeFrom = sanitizeUsername(fromUsername, uid)
            val safeFromAvatar = AvatarCatalog.sanitizeId(fromAvatarId)
            val safeTo = sanitizeUsername(target.username, target.uid)
            val safeDiff = VsModeConstants.clampDifficultyLevel(difficultyLevel)
            val safeTopic = sanitizeTopicId(topicId)
            val safeSlot = if (teamSlot == "A") "A" else "B"
            val expiresAtMs = System.currentTimeMillis() + VsModeConstants.INVITE_EXPIRY_MS

            val roomRef = db.collection(COLLECTION_ROOMS).document(room.roomId)
            val inviteRef = db.collection(COLLECTION_INVITES).document(inviteId)

            val inviteData = linkedMapOf<String, Any>(
                "roomId" to room.roomId,
                "fromUid" to uid,
                "fromUsername" to safeFrom,
                "fromAvatarId" to safeFromAvatar,
                "toUid" to target.uid,
                "toUsername" to safeTo,
                "mode" to sanitizeMode(room.mode),
                "difficultyLevel" to safeDiff,
                "topicId" to safeTopic,
                "teamSlot" to safeSlot,
                "status" to "PENDING",
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { tx ->
                val roomSnap = tx.get(roomRef)
                if (!roomSnap.exists()) throw IllegalStateException("This room no longer exists.")
                if (roomSnap.getString("hostUid") != uid) throw IllegalStateException("Only the host can send invites.")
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
                    fromAvatarId = safeFromAvatar,
                    toUid = target.uid,
                    toUsername = safeTo,
                    mode = sanitizeMode(room.mode),
                    difficultyLevel = safeDiff,
                    topicId = safeTopic,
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
            .limit(25)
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
        myDisplayName: String,
        myAvatarId: String = AvatarCatalog.DEFAULT_ID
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
            val safeAvatar = AvatarCatalog.sanitizeId(myAvatarId)
            val nowMs = System.currentTimeMillis()

            val inviteRef = db.collection(COLLECTION_INVITES).document(invite.inviteId)
            val roomRef = db.collection(COLLECTION_ROOMS).document(invite.roomId)
            val myPlayerRef = roomRef.collection(SUBCOLLECTION_PLAYERS).document(uid)

            db.runTransaction { tx ->
                val roomSnap = transactionGetRoom(tx, roomRef)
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

                // Read all existing player docs BEFORE any writes.
                val existingPlayerSnaps = existingMembers
                    .filter { it != uid }
                    .map { memberId ->
                        val ref = roomRef.collection(SUBCOLLECTION_PLAYERS).document(memberId)
                        ref to tx.get(ref)
                    }
                val myPlayerSnap = tx.get(myPlayerRef)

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

                tx.update(
                    inviteRef,
                    mapOf("status" to "ACCEPTED", "updatedAt" to FieldValue.serverTimestamp())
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
                    tx.update(roomRef, roomUpdates)
                }

                existingPlayerSnaps.forEach { (ref, snap) ->
                    if (snap.exists()) {
                        val docMembers = snap.stringList("memberUids")
                        if (uid !in docMembers) {
                            tx.update(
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
                    tx.set(
                        myPlayerRef,
                        buildNewPlayerMap(
                            uid = uid,
                            memberUids = updatedMembers,
                            username = safeUsername,
                            displayName = safeDisplay,
                            avatarId = safeAvatar,
                            team = assignedTeam,
                            nowMs = nowMs
                        )
                    )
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

    private fun transactionGetRoom(
        tx: com.google.firebase.firestore.Transaction,
        roomRef: com.google.firebase.firestore.DocumentReference
    ): DocumentSnapshot {
        val snap = tx.get(roomRef)
        if (!snap.exists()) throw IllegalStateException("This room no longer exists.")
        return snap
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
                if (!inviteSnap.exists()) throw IllegalStateException("Invite not found.")
                if (inviteSnap.getString("status") != "PENDING") return@runTransaction
                roomIdToClean = inviteSnap.getString("roomId").orEmpty()
                targetUidToClean = inviteSnap.getString("toUid").orEmpty()
                tx.update(
                    inviteRef,
                    mapOf("status" to nextStatus, "updatedAt" to FieldValue.serverTimestamp())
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
                return Result.failure(IllegalStateException("That match has already ended."))
            }
            try {
                val roomSnap = db.collection(COLLECTION_ROOMS).document(roomId).get().await()
                if (!roomSnap.exists()) {
                    return Result.failure(IllegalStateException("Match room not found."))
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

    fun observeRoomRounds(roomId: String): Flow<List<MultiplayerRoundDoc>> =
        db.collection(COLLECTION_ROOMS).document(roomId)
            .collection(SUBCOLLECTION_ROUNDS)
            .whereArrayContains("memberUids", requireUid())
            .snapshots()
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { it.toRoundDoc() }
                    .sortedBy { it.roundIndex }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                (firestoreError ?: (error as? Exception))?.let {
                    handleFirestoreError(it, OperationType.LIST, "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_ROUNDS")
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
            val totalRounds = spec.sharedClues.size.coerceIn(0, VsModeConstants.MAX_TOTAL_ROUNDS)
            db.runBatch { batch ->
                batch.update(
                    db.collection(COLLECTION_ROOMS).document(roomId),
                    mapOf(
                        "passage" to spec.toFirestoreMap(),
                        "passageHash" to passageHash.take(128),
                        "totalRounds" to totalRounds,
                        "currentRoundIndex" to 0,
                        "roundStartedAtMs" to 0L,
                        "roundGraceEndsAtMs" to 0L,
                        "roundFirstTeam" to null,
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
        @Suppress("UNUSED_PARAMETER") totalWords: Int = 0,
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
        @Suppress("UNUSED_PARAMETER") targetWordCount: Int = 0
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            val startsAtMs = System.currentTimeMillis() + 4_000L
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.COUNTDOWN.wireName,
                        "startsAtMs" to startsAtMs,
                        "roundStartedAtMs" to startsAtMs,
                        "roundGraceEndsAtMs" to 0L,
                        "roundFirstTeam" to null,
                        "currentRoundIndex" to 0,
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
            val nowMs = System.currentTimeMillis()
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update(
                    mapOf(
                        "status" to MultiplayerRoomStatus.IN_PROGRESS.wireName,
                        "roundStartedAtMs" to nowMs,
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

    /**
     * Atomic sticky single-clue lock transaction (`rooms/{roomId}/rounds/{roundIndex}`).
     * - Writes **once per team** (simultaneous-find race conditions handled cleanly).
     * - First team starts the rival grace window (`min(15s, 5s + wrongTaps * 2s)`).
     * - Second team records its steal inside the window, closes the round, and advances
     *   `room.currentRoundIndex` (or marks `COMPLETED` after the final round).
     */
    suspend fun claimRoundFind(
        roomId: String,
        roundIndex: Int,
        team: VsTeam,
        wrongTaps: Int,
        assistsUsed: Int,
        extraPaidAssistsUsed: Int,
        elapsedMs: Long
    ): Result<RoundClaimResult> {
        val safeRound = roundIndex.coerceIn(0, VsModeConstants.MAX_TOTAL_ROUNDS - 1)
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_ROUNDS/$safeRound"
        return try {
            val uid = requireUid()
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val roundRef = roomRef.collection(SUBCOLLECTION_ROUNDS).document(safeRound.toString())
            val nowMs = System.currentTimeMillis()

            val result = db.runTransaction { tx ->
                val roomSnap = transactionGetRoom(tx, roomRef)
                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status != MultiplayerRoomStatus.IN_PROGRESS) {
                    return@runTransaction RoundClaimResult(
                        roundIndex = safeRound,
                        claimed = false,
                        roundAlreadyClosed = true,
                        roundClosed = true,
                        matchCompleted = status == MultiplayerRoomStatus.COMPLETED
                    )
                }

                val currentRound = (roomSnap.getLong("currentRoundIndex") ?: 0L).toInt()
                if (currentRound != safeRound) {
                    return@runTransaction RoundClaimResult(
                        roundIndex = safeRound,
                        claimed = false,
                        roundAlreadyClosed = true,
                        roundClosed = true,
                        nextRoundIndex = currentRound
                    )
                }

                val memberUids = roomSnap.stringList("memberUids")
                val teamA = roomSnap.stringList("teamA")
                val teamB = roomSnap.stringList("teamB")
                if (uid !in memberUids) {
                    throw RoomAccessDeniedException("You are not a member of this room.")
                }
                val expectedTeamList = if (team == VsTeam.A) teamA else teamB
                if (uid !in expectedTeamList) {
                    throw RoomAccessDeniedException("Player does not belong to Team ${team.name}.")
                }

                val roundSnap = tx.get(roundRef)
                val existingRound = roundSnap.toRoundDoc()
                val diffLevel = (roomSnap.getLong("difficultyLevel") ?: 4L).toInt()
                val totalRounds = (roomSnap.getLong("totalRounds") ?: 0L).toInt()
                val prevTeamAPts = (roomSnap.getLong("teamAPoints") ?: 0L).toInt()
                val prevTeamBPts = (roomSnap.getLong("teamBPoints") ?: 0L).toInt()

                val (nextRound, claimResult) = MultiplayerConstants.computeRoundClaimTransition(
                    existing = existingRound,
                    roundIndex = safeRound,
                    memberUids = memberUids,
                    difficultyLevel = diffLevel,
                    team = team,
                    finderUid = uid,
                    wrongTaps = wrongTaps,
                    assistsUsed = assistsUsed,
                    extraPaidAssistsUsed = extraPaidAssistsUsed,
                    elapsedMs = elapsedMs,
                    nowMs = nowMs
                )
                if (!claimResult.claimed) {
                    return@runTransaction claimResult.copy(nextRoundIndex = currentRound)
                }

                val roundFields = buildRoundFieldsMap(nextRound)
                roundFields["updatedAt"] = FieldValue.serverTimestamp()
                if (!roundSnap.exists()) {
                    roundFields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(roundRef, roundFields)
                } else {
                    tx.update(roundRef, roundFields)
                }

                val newTeamAPts = (prevTeamAPts + if (team == VsTeam.A) claimResult.pointsAwarded else 0)
                    .coerceIn(0, 1_000_000)
                val newTeamBPts = (prevTeamBPts + if (team == VsTeam.B) claimResult.pointsAwarded else 0)
                    .coerceIn(0, 1_000_000)

                val roomUpdates = mutableMapOf<String, Any?>(
                    "teamAPoints" to newTeamAPts,
                    "teamBPoints" to newTeamBPts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                var nextRoundIdx = safeRound
                var matchCompleted = false
                if (claimResult.isFirstFinder) {
                    roomUpdates["roundFirstTeam"] = team.name
                    roomUpdates["roundGraceEndsAtMs"] = claimResult.graceEndsAtMs
                } else {
                    nextRoundIdx = (safeRound + 1).coerceAtMost(totalRounds.coerceAtLeast(safeRound + 1))
                    roomUpdates["currentRoundIndex"] = nextRoundIdx
                    roomUpdates["roundFirstTeam"] = null
                    roomUpdates["roundGraceEndsAtMs"] = 0L
                    roomUpdates["roundStartedAtMs"] = nowMs
                    if (totalRounds > 0 && nextRoundIdx >= totalRounds) {
                        matchCompleted = true
                        roomUpdates["status"] = MultiplayerRoomStatus.COMPLETED.wireName
                        roomUpdates["winnerTeam"] = MultiplayerConstants.winnerTeamFromPoints(newTeamAPts, newTeamBPts)
                        roomUpdates["endedAtMs"] = nowMs
                    }
                }
                tx.update(roomRef, roomUpdates)

                claimResult.copy(
                    matchCompleted = matchCompleted,
                    nextRoundIndex = nextRoundIdx
                )
            }.await()

            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Idempotent transition when either the rival's grace window OR the per-clue AFK max timer
     * expires. Returns `true` if this client performed the transition, `false` if already moved.
     */
    suspend fun advanceExpiredRound(roomId: String, roundIndex: Int): Result<Boolean> {
        val safeRound = roundIndex.coerceIn(0, VsModeConstants.MAX_TOTAL_ROUNDS - 1)
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_ROUNDS/$safeRound"
        return try {
            val uid = requireUid()
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val roundRef = roomRef.collection(SUBCOLLECTION_ROUNDS).document(safeRound.toString())
            val nowMs = System.currentTimeMillis()

            val advanced = db.runTransaction { tx ->
                val roomSnap = transactionGetRoom(tx, roomRef)
                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status != MultiplayerRoomStatus.IN_PROGRESS) return@runTransaction false

                val memberUids = roomSnap.stringList("memberUids")
                if (uid !in memberUids) return@runTransaction false

                val currentRound = (roomSnap.getLong("currentRoundIndex") ?: 0L).toInt()
                if (currentRound != safeRound) return@runTransaction false

                val diffLevel = (roomSnap.getLong("difficultyLevel") ?: 4L).toInt()
                val totalRounds = (roomSnap.getLong("totalRounds") ?: 0L).toInt()
                val roundStartedAtMs = roomSnap.getLong("roundStartedAtMs") ?: 0L
                val roundGraceEndsAtMs = roomSnap.getLong("roundGraceEndsAtMs") ?: 0L

                val isExpired = if (roundGraceEndsAtMs > 0L) {
                    nowMs >= roundGraceEndsAtMs
                } else {
                    val maxMs = VsModeConstants.maxRoundSecondsFor(diffLevel) * 1_000L
                    roundStartedAtMs > 0L && nowMs >= roundStartedAtMs + maxMs
                }
                if (!isExpired) return@runTransaction false

                val roundSnap = tx.get(roundRef)
                val existingRound = roundSnap.toRoundDoc()
                if (existingRound?.closed == true) {
                    // Round already closed; just ensure room index catches up if needed.
                } else if (existingRound != null) {
                    tx.update(
                        roundRef,
                        mapOf("closed" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                } else {
                    val emptyClosed = buildRoundFieldsMap(
                        MultiplayerRoundDoc(roundIndex = safeRound, memberUids = memberUids, closed = true)
                    )
                    emptyClosed["createdAt"] = FieldValue.serverTimestamp()
                    emptyClosed["updatedAt"] = FieldValue.serverTimestamp()
                    tx.set(roundRef, emptyClosed)
                }

                val nextRoundIdx = (safeRound + 1).coerceAtMost(totalRounds.coerceAtLeast(safeRound + 1))
                val teamAPts = (roomSnap.getLong("teamAPoints") ?: 0L).toInt()
                val teamBPts = (roomSnap.getLong("teamBPoints") ?: 0L).toInt()
                val roomUpdates = mutableMapOf<String, Any?>(
                    "currentRoundIndex" to nextRoundIdx,
                    "roundFirstTeam" to null,
                    "roundGraceEndsAtMs" to 0L,
                    "roundStartedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (totalRounds > 0 && nextRoundIdx >= totalRounds) {
                    roomUpdates["status"] = MultiplayerRoomStatus.COMPLETED.wireName
                    roomUpdates["winnerTeam"] = MultiplayerConstants.winnerTeamFromPoints(teamAPts, teamBPts)
                    roomUpdates["endedAtMs"] = nowMs
                }
                tx.update(roomRef, roomUpdates)
                true
            }.await()

            Result.success(advanced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks the room `COMPLETED` idempotently from total per-clue `teamAPoints` vs `teamBPoints`
     * (or opponent win on forfeit).
     */
    suspend fun finalizeMatchIfReady(
        roomId: String,
        roomCode: String,
        isHost: Boolean,
        forfeitedTeam: String? = null
    ): Result<String> {
        val path = "$COLLECTION_ROOMS/$roomId"
        return try {
            requireUid()
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val nowMs = System.currentTimeMillis()
            val winner = db.runTransaction { tx ->
                val roomSnap = transactionGetRoom(tx, roomRef)
                val status = MultiplayerRoomStatus.fromWireName(roomSnap.getString("status"))
                if (status == MultiplayerRoomStatus.COMPLETED || status == MultiplayerRoomStatus.CANCELLED) {
                    return@runTransaction roomSnap.getString("winnerTeam") ?: "DRAW"
                }
                val teamAPts = (roomSnap.getLong("teamAPoints") ?: 0L).toInt()
                val teamBPts = (roomSnap.getLong("teamBPoints") ?: 0L).toInt()
                val computedWinner = MultiplayerConstants.winnerTeamFromPoints(teamAPts, teamBPts, forfeitedTeam)
                tx.update(
                    roomRef,
                    mapOf(
                        "status" to MultiplayerRoomStatus.COMPLETED.wireName,
                        "winnerTeam" to computedWinner,
                        "endedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                computedWinner
            }.await()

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
            Result.success(winner)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Lean player stat sync matching `isValidRoomPlayer` allow-listed keys strictly.
     */
    suspend fun updatePlayerStats(
        roomId: String,
        uid: String,
        totalPoints: Int,
        roundsWon: Int,
        totalFound: Int,
        totalMistakes: Int,
        hintsUsed: Int,
        clueHelpersUsed: Int,
        forfeited: Boolean = false
    ): Result<Unit> {
        val path = "$COLLECTION_ROOMS/$roomId/$SUBCOLLECTION_PLAYERS/$uid"
        return try {
            val signedInUid = requireUid()
            check(signedInUid == uid) { "Cannot update another player's stats." }
            db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PLAYERS).document(uid)
                .update(
                    mapOf(
                        "totalPoints" to totalPoints.coerceIn(0, 1_000_000),
                        "roundsWon" to roundsWon.coerceIn(0, 60),
                        "totalFound" to totalFound.coerceIn(0, 60),
                        "totalMistakes" to totalMistakes.coerceIn(0, 10_000),
                        "hintsUsed" to hintsUsed.coerceIn(0, 500),
                        "clueHelpersUsed" to clueHelpersUsed.coerceIn(0, 500),
                        "forfeited" to forfeited,
                        "disconnected" to false,
                        "lastHeartbeatMs" to System.currentTimeMillis(),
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

    suspend fun sendHeartbeat(roomId: String, uid: String): Result<Unit> =
        try {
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
            Result.failure(e)
        }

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
                val roomSnap = transactionGetRoom(tx, roomRef)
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
                    mapOf("team" to safeTeam, "updatedAt" to FieldValue.serverTimestamp())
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

    /**
     * Silently deletes a finished (`COMPLETED` or `CANCELLED`) room hosted by [hostUid],
     * removing subcollections (`players`, `rounds`) and matching `invites` before deleting
     * the parent `rooms/{roomId}` document and `roomCodes/{roomCode}` lookup.
     */
    suspend fun deleteFinishedRoom(
        roomId: String,
        roomCode: String,
        hostUid: String
    ): Result<Unit> {
        val cleanRoomId = roomId.trim()
        val cleanHostUid = hostUid.trim()
        if (cleanRoomId.isEmpty() || cleanHostUid.isEmpty()) return Result.success(Unit)
        val path = "$COLLECTION_ROOMS/$cleanRoomId"
        return try {
            val roomRef = db.collection(COLLECTION_ROOMS).document(cleanRoomId)
            val roomSnap = roomRef.get().await()
            if (!roomSnap.exists()) {
                val fallbackCode = roomCode.trim().uppercase(Locale.US)
                if (fallbackCode.isNotEmpty()) {
                    runCatching {
                        db.collection(COLLECTION_ROOM_CODES).document(fallbackCode).delete().await()
                    }
                }
                return Result.success(Unit)
            }
            val actualHostUid = roomSnap.getString("hostUid").orEmpty()
            val status = roomSnap.getString("status").orEmpty()
            if (actualHostUid != cleanHostUid ||
                (status != MultiplayerRoomStatus.COMPLETED.wireName &&
                    status != MultiplayerRoomStatus.CANCELLED.wireName)
            ) {
                return Result.success(Unit)
            }
            val effectiveCode = roomSnap.getString("roomCode")
                ?.trim()
                ?.uppercase(Locale.US)
                ?.ifBlank { roomCode.trim().uppercase(Locale.US) }
                ?: roomCode.trim().uppercase(Locale.US)

            // 1. Delete subcollections first (delete rules verify parent room exists & is terminal).
            val playersSnap = roomRef.collection(SUBCOLLECTION_PLAYERS)
                .whereArrayContains("memberUids", cleanHostUid)
                .get()
                .await()
            val roundsSnap = roomRef.collection(SUBCOLLECTION_ROUNDS)
                .whereArrayContains("memberUids", cleanHostUid)
                .get()
                .await()

            val subRefs = buildList {
                playersSnap.documents.forEach { add(it.reference) }
                roundsSnap.documents.forEach { add(it.reference) }
            }
            subRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // 2. Clean up invites for this room (single-field index on fromUid).
            runCatching {
                val invitesSnap = db.collection(COLLECTION_INVITES)
                    .whereEqualTo("fromUid", cleanHostUid)
                    .limit(100)
                    .get()
                    .await()
                val roomInvites = invitesSnap.documents.filter {
                    it.getString("roomId") == cleanRoomId
                }
                val pendingRefs = roomInvites
                    .filter { it.getString("status") == "PENDING" }
                    .map { it.reference }
                val deletableRefs = roomInvites
                    .filter {
                        it.getString("status") in setOf(
                            "ACCEPTED",
                            "DECLINED",
                            "EXPIRED",
                            "CANCELLED"
                        )
                    }
                    .map { it.reference }
                if (pendingRefs.isNotEmpty() || deletableRefs.isNotEmpty()) {
                    val invBatch = db.batch()
                    pendingRefs.forEach { ref ->
                        invBatch.update(
                            ref,
                            mapOf(
                                "status" to "CANCELLED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    deletableRefs.forEach { invBatch.delete(it) }
                    invBatch.commit().await()
                }
                if (pendingRefs.isNotEmpty()) {
                    val cleanupBatch = db.batch()
                    pendingRefs.forEach { cleanupBatch.delete(it) }
                    cleanupBatch.commit().await()
                }
            }

            // 3. Delete parent room & roomCode lookup independently.
            roomRef.delete().await()
            if (effectiveCode.isNotEmpty()) {
                runCatching {
                    db.collection(COLLECTION_ROOM_CODES).document(effectiveCode).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Best-effort startup sweep for any old `COMPLETED` or `CANCELLED` rooms hosted by [hostUid]
     * (e.g. if the host closed the app straight from the Result screen). Reuses the enabled
     * `(memberUids CONTAINS, status ASC, updatedAt DESC)` composite index.
     */
    suspend fun cleanupStaleHostedRooms(
        hostUid: String,
        minAgeMs: Long = STALE_FINISHED_ROOM_AGE_MS,
        maxPerStatus: Long = 10L
    ): Result<Int> {
        val cleanHostUid = hostUid.trim()
        if (cleanHostUid.isEmpty()) return Result.success(0)
        val nowMs = System.currentTimeMillis()
        var deletedCount = 0
        val terminalStatuses = listOf(
            MultiplayerRoomStatus.COMPLETED.wireName,
            MultiplayerRoomStatus.CANCELLED.wireName
        )
        return try {
            for (status in terminalStatuses) {
                val snap = runCatching {
                    db.collection(COLLECTION_ROOMS)
                        .whereArrayContains("memberUids", cleanHostUid)
                        .whereEqualTo("status", status)
                        .orderBy("updatedAt", Query.Direction.DESCENDING)
                        .limit(maxPerStatus.coerceIn(1L, 20L))
                        .get()
                        .await()
                }.getOrNull() ?: continue
                for (doc in snap.documents) {
                    if (doc.getString("hostUid") != cleanHostUid) continue
                    val endedAtMs = (doc.getLong("endedAtMs") ?: 0L).coerceAtLeast(0L)
                    val updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    val referenceMs = maxOf(endedAtMs, updatedAtMs)
                    if (referenceMs > 0L && nowMs - referenceMs < minAgeMs) continue
                    val code = doc.getString("roomCode").orEmpty()
                    if (deleteFinishedRoom(doc.id, code, cleanHostUid).isSuccess) {
                        deletedCount++
                    }
                }
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Temporary Compatibility Overloads (Removed in Step 6 when Coordinator migrates) ---

    @Deprecated("Use createRoom(mode, difficultyLevel, topicId, ...) in Step 6.")
    suspend fun createPvPRoom(
        hostUsername: String,
        hostDisplayName: String
    ): Result<MultiplayerRoomDoc> = createRoom(
        mode = MultiplayerConstants.MODE_PVP_1V1,
        difficultyLevel = 4,
        topicId = VsModeConstants.DEFAULT_TOPIC_ID,
        hostUsername = hostUsername,
        hostDisplayName = hostDisplayName
    )

    @Deprecated("Use createRoom(mode, difficultyLevel, topicId, ...) in Step 6.")
    suspend fun createTvTRoom(
        @Suppress("UNUSED_PARAMETER") stakeCoins: Int,
        hostUsername: String,
        hostDisplayName: String
    ): Result<MultiplayerRoomDoc> = createRoom(
        mode = MultiplayerConstants.MODE_TVT_2V2,
        difficultyLevel = 4,
        topicId = VsModeConstants.DEFAULT_TOPIC_ID,
        hostUsername = hostUsername,
        hostDisplayName = hostDisplayName
    )

    @Deprecated("Use sendInvite(room, fromUsername, fromAvatarId, target, difficultyLevel, topicId, teamSlot) in Step 6.")
    suspend fun sendInvite(
        room: MultiplayerRoomDoc,
        fromUsername: String,
        target: UsernameSearchResult,
        @Suppress("UNUSED_PARAMETER") targetWordCount: Int,
        difficultyLevel: Int,
        teamSlot: String = "B"
    ): Result<MultiplayerInviteDoc> = sendInvite(
        room = room,
        fromUsername = fromUsername,
        fromAvatarId = AvatarCatalog.DEFAULT_ID,
        target = target,
        difficultyLevel = difficultyLevel,
        topicId = room.topicId,
        teamSlot = teamSlot
    )

    @Deprecated("Use updatePlayerStats in Step 6.")
    suspend fun updatePlayerProgress(
        roomId: String,
        uid: String,
        foundCount: Int,
        @Suppress("UNUSED_PARAMETER") totalWords: Int,
        score: Int,
        @Suppress("UNUSED_PARAMETER") accuracyPct: Int,
        hintsUsed: Int,
        @Suppress("UNUSED_PARAMETER") elapsedSeconds: Int,
        @Suppress("UNUSED_PARAMETER") finished: Boolean,
        forfeited: Boolean = false
    ): Result<Unit> = updatePlayerStats(
        roomId = roomId,
        uid = uid,
        totalPoints = score,
        roundsWon = 0,
        totalFound = foundCount,
        totalMistakes = 0,
        hintsUsed = hintsUsed,
        clueHelpersUsed = 0,
        forfeited = forfeited
    )

    @Deprecated("stakeLedger removed in sticky buzzer rewrite; returns no-op false until Step 6 removes caller.")
    suspend fun recordStakeLedgerIdempotent(
        @Suppress("UNUSED_PARAMETER") roomId: String,
        @Suppress("UNUSED_PARAMETER") txType: String,
        @Suppress("UNUSED_PARAMETER") amountCoins: Int,
        @Suppress("UNUSED_PARAMETER") markPlayerLocked: Boolean? = null,
        @Suppress("UNUSED_PARAMETER") markPlayerSettled: Boolean? = null
    ): Result<Boolean> = Result.success(false)

    @Deprecated("stakeLedger removed; no-op until Step 6 removes caller.")
    suspend fun markPlayerStakeSettled(
        @Suppress("UNUSED_PARAMETER") roomId: String,
        @Suppress("UNUSED_PARAMETER") uid: String
    ): Result<Unit> = Result.success(Unit)

    @Deprecated("Use finalizeMatchIfReady in Step 6.")
    suspend fun settleRoom(
        roomId: String,
        roomCode: String,
        isHost: Boolean,
        @Suppress("UNUSED_PARAMETER") winnerTeam: String
    ): Result<Unit> = finalizeMatchIfReady(roomId, roomCode, isHost, forfeitedTeam = null).map { Unit }

    // --- Snapshot Mappers ---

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
            difficultyLevel = ((data["difficultyLevel"] as? Number)?.toInt() ?: 4)
                .coerceIn(VsModeConstants.MIN_DIFFICULTY_LEVEL, VsModeConstants.MAX_DIFFICULTY_LEVEL),
            topicId = sanitizeTopicId(data["topicId"] as? String),
            memberUids = stringList("memberUids"),
            invitedUids = stringList("invitedUids"),
            teamA = stringList("teamA"),
            teamB = stringList("teamB"),
            passage = passageSpec,
            passageHash = (data["passageHash"] as? String).orEmpty(),
            totalRounds = (data["totalRounds"] as? Number)?.toInt() ?: 0,
            currentRoundIndex = (data["currentRoundIndex"] as? Number)?.toInt() ?: 0,
            roundStartedAtMs = (data["roundStartedAtMs"] as? Number)?.toLong() ?: 0L,
            roundGraceEndsAtMs = (data["roundGraceEndsAtMs"] as? Number)?.toLong() ?: 0L,
            roundFirstTeam = data["roundFirstTeam"] as? String,
            teamAPoints = (data["teamAPoints"] as? Number)?.toInt() ?: 0,
            teamBPoints = (data["teamBPoints"] as? Number)?.toInt() ?: 0,
            winnerTeam = data["winnerTeam"] as? String,
            startsAtMs = (data["startsAtMs"] as? Number)?.toLong() ?: 0L,
            endedAtMs = (data["endedAtMs"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun DocumentSnapshot.toPlayerDoc(): MultiplayerPlayerDoc? {
        if (!exists()) return null
        val data = data ?: return null
        val totalPts = (data["totalPoints"] as? Number)?.toInt() ?: 0
        val totalFound = (data["totalFound"] as? Number)?.toInt() ?: 0
        return MultiplayerPlayerDoc(
            uid = (data["uid"] as? String) ?: id,
            memberUids = stringList("memberUids"),
            username = (data["username"] as? String).orEmpty(),
            displayName = (data["displayName"] as? String).orEmpty(),
            avatarId = AvatarCatalog.sanitizeId(data["avatarId"] as? String),
            team = (data["team"] as? String) ?: "A",
            ready = data["ready"] == true,
            passageHashVerified = data["passageHashVerified"] == true,
            totalPoints = totalPts,
            roundsWon = (data["roundsWon"] as? Number)?.toInt() ?: 0,
            totalFound = totalFound,
            totalMistakes = (data["totalMistakes"] as? Number)?.toInt() ?: 0,
            hintsUsed = (data["hintsUsed"] as? Number)?.toInt() ?: 0,
            clueHelpersUsed = (data["clueHelpersUsed"] as? Number)?.toInt() ?: 0,
            lastHeartbeatMs = (data["lastHeartbeatMs"] as? Number)?.toLong() ?: 0L,
            disconnected = data["disconnected"] == true,
            forfeited = data["forfeited"] == true
        )
    }

    private fun DocumentSnapshot.toRoundDoc(): MultiplayerRoundDoc? {
        if (!exists()) return null
        val data = data ?: return null
        return MultiplayerRoundDoc(
            roundIndex = (data["roundIndex"] as? Number)?.toInt() ?: id.toIntOrNull() ?: 0,
            memberUids = stringList("memberUids"),
            teamALocked = data["teamALocked"] == true,
            teamAFinderUid = data["teamAFinderUid"] as? String,
            teamAPoints = (data["teamAPoints"] as? Number)?.toInt() ?: 0,
            teamAWrongTaps = (data["teamAWrongTaps"] as? Number)?.toInt() ?: 0,
            teamAAssistsUsed = (data["teamAAssistsUsed"] as? Number)?.toInt() ?: 0,
            teamAElapsedMs = (data["teamAElapsedMs"] as? Number)?.toLong() ?: 0L,
            teamAClaimedAtMs = (data["teamAClaimedAtMs"] as? Number)?.toLong(),
            teamBLocked = data["teamBLocked"] == true,
            teamBFinderUid = data["teamBFinderUid"] as? String,
            teamBPoints = (data["teamBPoints"] as? Number)?.toInt() ?: 0,
            teamBWrongTaps = (data["teamBWrongTaps"] as? Number)?.toInt() ?: 0,
            teamBAssistsUsed = (data["teamBAssistsUsed"] as? Number)?.toInt() ?: 0,
            teamBElapsedMs = (data["teamBElapsedMs"] as? Number)?.toLong() ?: 0L,
            teamBClaimedAtMs = (data["teamBClaimedAtMs"] as? Number)?.toLong(),
            graceSecondsGranted = (data["graceSecondsGranted"] as? Number)?.toInt() ?: 0,
            rivalTeamWithGrace = data["rivalTeamWithGrace"] as? String,
            closed = data["closed"] == true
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
            fromAvatarId = AvatarCatalog.sanitizeId(data["fromAvatarId"] as? String),
            toUid = (data["toUid"] as? String).orEmpty(),
            toUsername = (data["toUsername"] as? String).orEmpty(),
            mode = (data["mode"] as? String) ?: MultiplayerConstants.MODE_PVP_1V1,
            difficultyLevel = ((data["difficultyLevel"] as? Number)?.toInt() ?: 4)
                .coerceIn(VsModeConstants.MIN_DIFFICULTY_LEVEL, VsModeConstants.MAX_DIFFICULTY_LEVEL),
            topicId = sanitizeTopicId(data["topicId"] as? String),
            teamSlot = (data["teamSlot"] as? String) ?: "B",
            status = (data["status"] as? String) ?: "PENDING",
            expiresAtMs = (data["expiresAtMs"] as? Number)?.toLong() ?: 0L
        )
    }

    companion object {
        const val COLLECTION_INVITES = "invites"
        const val COLLECTION_ROOM_CODES = "roomCodes"
        const val COLLECTION_ROOMS = "rooms"
        const val SUBCOLLECTION_PLAYERS = "players"
        const val SUBCOLLECTION_ROUNDS = "rounds"
        const val STALE_FINISHED_ROOM_AGE_MS = 120_000L
    }
}
