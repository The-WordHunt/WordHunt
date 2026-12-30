package com.example.ui

import com.example.data.local.PreferencesRepository
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.MultiplayerConstants
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerLiveHudState
import com.example.data.remote.firebase.MultiplayerMatchResultSummary
import com.example.data.remote.firebase.MultiplayerPackCatalog
import com.example.data.remote.firebase.MultiplayerPlayerDoc
import com.example.data.remote.firebase.MultiplayerPlayerResultCard
import com.example.data.remote.firebase.MultiplayerRepository
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.MultiplayerRoomDoc
import com.example.data.remote.firebase.MultiplayerRoomStatus
import com.example.data.remote.firebase.MultiplayerRoundDoc
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.domain.engine.BuiltMultiplayerPassage
import com.example.domain.engine.MultiplayerMatchWinner
import com.example.domain.engine.MultiplayerScoreBreakdown
import com.example.domain.engine.MultiplayerScoring
import com.example.domain.engine.MultiplayerTeamSummary
import com.example.domain.engine.VsAssistCostQuote
import com.example.domain.engine.VsAssistType
import com.example.domain.engine.VsTeam
import com.example.domain.model.AvatarCatalog
import com.example.domain.model.PuzzleSession
import com.example.domain.model.VsModeConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Coordinates unified PvP (`1v1`) & TvT (`2v2`) sticky single-clue buzzer matches
 * over the lean `(default)` Firestore schema (`rooms/{roomId}` + `players` + `rounds`).
 *
 * - Zero `stakeLedger` / coin-escrow logic.
 * - Single shared passage loaded from CDN & SHA-256 verified.
 * - Local `mm:ss` match clock + grace countdown (`0` Firestore writes/sec).
 * - Atomic `claimRoundFind` / `advanceExpiredRound` transitions.
 * - Hunt free assist quota first, then doubling Diamonds (`1 -> 2 -> 4 -> 8...`); `Revealer` OFF.
 * - Anti-farm rewarded-win caps checked before awarding Coins + Diamonds.
 */
class MultiplayerCoordinator(
    private val scope: CoroutineScope,
    private val repository: MultiplayerRepository,
    private val cdnPackManager: CdnPackManager,
    private val prefsRepository: PreferencesRepository,
    private val todayDateKey: () -> String,
    private val isOnline: () -> Boolean,
    private val onStartMatchSession: (PuzzleSession) -> Unit,
    private val onRoundChanged: (roundIndex: Int) -> Unit = {},
    private val onRoundClaimFeedback: (message: String) -> Unit = {},
    private val onMatchFinishedCleanup: () -> Unit,
    private val onCloudSyncNeeded: () -> Unit
) {
    private val _pendingInvites = MutableStateFlow<List<MultiplayerInviteDoc>>(emptyList())
    val pendingInvites: StateFlow<List<MultiplayerInviteDoc>> = _pendingInvites.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoomDoc?>(null)
    val activeRoom: StateFlow<MultiplayerRoomDoc?> = _activeRoom.asStateFlow()

    private val _activeRoomPlayers = MutableStateFlow<List<MultiplayerPlayerDoc>>(emptyList())
    val activeRoomPlayers: StateFlow<List<MultiplayerPlayerDoc>> = _activeRoomPlayers.asStateFlow()

    private val _activeRoomRounds = MutableStateFlow<List<MultiplayerRoundDoc>>(emptyList())
    val activeRoomRounds: StateFlow<List<MultiplayerRoundDoc>> = _activeRoomRounds.asStateFlow()

    private val _roomConfig = MutableStateFlow(MultiplayerRoomConfig())
    val roomConfig: StateFlow<MultiplayerRoomConfig> = _roomConfig.asStateFlow()

    private val _loadingMessage = MutableStateFlow<String?>(null)
    val loadingMessage: StateFlow<String?> = _loadingMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _countdownSeconds = MutableStateFlow<Int?>(null)
    val countdownSeconds: StateFlow<Int?> = _countdownSeconds.asStateFlow()

    private val _liveHud = MutableStateFlow<MultiplayerLiveHudState?>(null)
    val liveHud: StateFlow<MultiplayerLiveHudState?> = _liveHud.asStateFlow()

    private val _resultSummary = MutableStateFlow<MultiplayerMatchResultSummary?>(null)
    val resultSummary: StateFlow<MultiplayerMatchResultSummary?> = _resultSummary.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _inviteFeedback = MutableStateFlow<String?>(null)
    val inviteFeedback: StateFlow<String?> = _inviteFeedback.asStateFlow()

    private val _navigationEvent = MutableStateFlow<String?>(null)
    val navigationEvent: StateFlow<String?> = _navigationEvent.asStateFlow()

    private var currentUid: String? = null
    private var isAppInForeground: Boolean = true
    private var invitesJob: Job? = null
    private var staleCleanupJob: Job? = null
    private var roomJob: Job? = null
    private var playersJob: Job? = null
    private var countdownJob: Job? = null
    private var matchTickerJob: Job? = null

    private var builtPassage: BuiltMultiplayerPassage? = null
    private var loadedPassageHash: String? = null
    private var loadingGuestPassage: Boolean = false
    private var launchedMatchRoomId: String? = null
    private var countdownRoomId: String? = null
    private var autoStartedRoomId: String? = null
    private var matchStartedAtMs: Long = 0L
    private var lastActivityWriteMs: Long = 0L
    private var settledRoomIds = mutableSetOf<String>()
    private var rewardedRoomIds = mutableSetOf<String>()
    private var cleanedRoomIds = mutableSetOf<String>()
    private var statsFlushedRoomIds = mutableSetOf<String>()
    private var lastOpponentForRematch: UsernameSearchResult? = null

    // Per-round sticky-clue trackers
    private var trackedRoundIndex: Int = -1
    private var currentRoundStartedAtMs: Long = 0L
    private var currentRoundWrongTaps: Int = 0
    private var currentRoundAssistsUsed: Int = 0
    private var currentRoundExtraPaidAssistsUsed: Int = 0
    private var currentRoundSubmittedLock: Boolean = false
    private var isClaimingRound: Boolean = false
    private var lastAdvanceAttemptRound: Int = -1
    private var lastAdvanceAttemptMs: Long = 0L

    // Cumulative match counters for player doc stats
    private var freeHintsUsedInMatch: Int = 0
    private var freeClueHelpersUsedInMatch: Int = 0
    private var extraPaidAssistsInMatch: Int = 0
    private var hintsUsedInMatch: Int = 0
    private var clueHelpersUsedInMatch: Int = 0
    private var totalFoundInMatch: Int = 0
    private var totalMistakesInMatch: Int = 0
    private var roundsWonInMatch: Int = 0
    private var totalPointsInMatch: Int = 0
    private var forfeitedBySelf: Boolean = false

    val isInActiveMatch: Boolean
        get() {
            val room = _activeRoom.value ?: return false
            return room.status == MultiplayerRoomStatus.IN_PROGRESS && launchedMatchRoomId == room.roomId
        }

    fun currentRoundIndex(): Int = _activeRoom.value?.currentRoundIndex ?: 0

    fun activeDifficultyLevel(): Int =
        _activeRoom.value?.difficultyLevel ?: _roomConfig.value.difficultyLevel

    fun hasMyTeamLockedCurrentRound(): Boolean {
        val room = _activeRoom.value ?: return false
        val uid = currentUid ?: return false
        if (currentRoundSubmittedLock) return true
        val myTeam = room.teamOf(uid)
        val roundDoc = _activeRoomRounds.value.firstOrNull { it.roundIndex == room.currentRoundIndex }
            ?: return false
        return if (myTeam == "A") roundDoc.teamALocked else roundDoc.teamBLocked
    }

    fun consumeNavigationEvent() {
        _navigationEvent.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearInviteFeedback() {
        _inviteFeedback.value = null
    }

    fun onAuthChanged(user: AuthUser?) {
        val nextUid = user?.uid
        if (nextUid == currentUid) return
        currentUid = nextUid
        invitesJob?.cancel()
        invitesJob = null
        staleCleanupJob?.cancel()
        staleCleanupJob = null
        if (nextUid == null) {
            cleanedRoomIds.clear()
            statsFlushedRoomIds.clear()
            _pendingInvites.value = emptyList()
            detachRoomListeners(clearResult = true)
            return
        }
        if (isAppInForeground) {
            startInvitesListener(nextUid)
        }
        staleCleanupJob = scope.launch {
            if (isOnline() && runCatching { prefsRepository.hasMaybeStaleHostedRoom() }.getOrDefault(false)) {
                val outcome = repository.cleanupStaleHostedRoomsWithOutcome(nextUid).getOrNull()
                if (outcome != null && !outcome.hasRemainingOrErrors) {
                    runCatching { prefsRepository.setHasMaybeStaleHostedRoom(false) }
                }
            }
        }
    }

    fun onAppBackgrounded() {
        isAppInForeground = false
        invitesJob?.cancel()
        invitesJob = null
        cancelRoomSnapshotJobs()
        matchTickerJob?.cancel()
        matchTickerJob = null
    }

    fun onAppForegrounded() {
        isAppInForeground = true
        val uid = currentUid ?: return
        if (invitesJob?.isActive != true) {
            startInvitesListener(uid)
        }
        val room = _activeRoom.value ?: return
        if (isNonTerminalRoomStatus(room.status) &&
            (roomJob?.isActive != true || playersJob?.isActive != true)
        ) {
            startRoomSnapshotListeners(room.roomId)
        }
    }

    private fun startInvitesListener(uid: String) {
        invitesJob?.cancel()
        invitesJob = scope.launch {
            repository.observePendingInvites(uid)
                .catch { /* logged inside repository */ }
                .collect { invites ->
                    _pendingInvites.value = invites
                }
        }
    }

    private fun isNonTerminalRoomStatus(status: MultiplayerRoomStatus): Boolean =
        status == MultiplayerRoomStatus.LOBBY ||
            status == MultiplayerRoomStatus.LOADING ||
            status == MultiplayerRoomStatus.COUNTDOWN ||
            status == MultiplayerRoomStatus.IN_PROGRESS

    fun updateConfig(transform: (MultiplayerRoomConfig) -> MultiplayerRoomConfig) {
        _roomConfig.update(transform)
    }

    fun create1v1Room(
        hostUsername: String,
        hostDisplayName: String,
        autoInviteFriend: UsernameSearchResult? = null,
        hostAvatarId: String = AvatarCatalog.DEFAULT_ID
    ) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to create a live duel."
            return
        }
        if (currentUid == null) {
            _errorMessage.value = "Sign in with Google first."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        _inviteFeedback.value = null
        val cfg = _roomConfig.value
        val safeDiff = VsModeConstants.clampDifficultyLevel(cfg.difficultyLevel)
        val safeTopic = cfg.topicId.ifBlank { VsModeConstants.DEFAULT_TOPIC_ID }
        val safeWords = VsModeConstants.clampCustomWordCount(cfg.wordCount)
        val safeClues = VsModeConstants.clampCustomClueCount(cfg.clueCount)
        val safeTypes = VsModeConstants.sanitizeClueTypes(cfg.clueTypes)
        _roomConfig.update {
            it.copy(
                mode = MultiplayerConstants.MODE_PVP_1V1,
                difficultyLevel = safeDiff,
                topicId = safeTopic,
                wordCount = safeWords,
                clueCount = safeClues,
                clueTypes = safeTypes,
                displayMode = safeTypes.singleOrNull() ?: "MIXED"
            )
        }
        scope.launch {
            val created = repository.createRoom(
                mode = MultiplayerConstants.MODE_PVP_1V1,
                difficultyLevel = safeDiff,
                topicId = safeTopic,
                hostUsername = hostUsername,
                hostDisplayName = hostDisplayName,
                hostAvatarId = hostAvatarId,
                wordCount = safeWords,
                clueCount = safeClues,
                clueTypes = safeTypes
            )
            _isBusy.value = false
            created.onSuccess { room ->
                runCatching { prefsRepository.setHasMaybeStaleHostedRoom(true) }
                attachToRoom(room.roomId, initialRoom = room)
                _navigationEvent.value = ROUTE_MP_LOBBY
                if (autoInviteFriend != null) {
                    sendInvite(hostUsername, autoInviteFriend, teamSlot = "B", fromAvatarId = hostAvatarId)
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Couldn't create duel room."
            }
        }
    }

    fun create2v2Room(
        @Suppress("UNUSED_PARAMETER") stakeCoins: Int = 0,
        hostUsername: String,
        hostDisplayName: String,
        hostAvatarId: String = AvatarCatalog.DEFAULT_ID
    ) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to create a 2v2 match."
            return
        }
        if (currentUid == null) {
            _errorMessage.value = "Sign in with Google first."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        _inviteFeedback.value = null
        val cfg = _roomConfig.value
        val safeDiff = VsModeConstants.clampDifficultyLevel(cfg.difficultyLevel)
        val safeTopic = cfg.topicId.ifBlank { VsModeConstants.DEFAULT_TOPIC_ID }
        val safeWords = VsModeConstants.clampCustomWordCount(cfg.wordCount)
        val safeClues = VsModeConstants.clampCustomClueCount(cfg.clueCount)
        val safeTypes = VsModeConstants.sanitizeClueTypes(cfg.clueTypes)
        _roomConfig.update {
            it.copy(
                mode = MultiplayerConstants.MODE_TVT_2V2,
                difficultyLevel = safeDiff,
                topicId = safeTopic,
                wordCount = safeWords,
                clueCount = safeClues,
                clueTypes = safeTypes,
                displayMode = safeTypes.singleOrNull() ?: "MIXED"
            )
        }
        scope.launch {
            val created = repository.createRoom(
                mode = MultiplayerConstants.MODE_TVT_2V2,
                difficultyLevel = safeDiff,
                topicId = safeTopic,
                hostUsername = hostUsername,
                hostDisplayName = hostDisplayName,
                hostAvatarId = hostAvatarId,
                wordCount = safeWords,
                clueCount = safeClues,
                clueTypes = safeTypes
            )
            _isBusy.value = false
            created.onSuccess { room ->
                runCatching { prefsRepository.setHasMaybeStaleHostedRoom(true) }
                attachToRoom(room.roomId, initialRoom = room)
                _navigationEvent.value = ROUTE_MP_LOBBY
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Couldn't create 2v2 room."
            }
        }
    }

    fun swapPlayerTeam(targetUid: String, toTeam: String) {
        val room = _activeRoom.value ?: return
        if (room.hostUid != currentUid) return
        _errorMessage.value = null
        scope.launch {
            repository.swapPlayerTeam(room.roomId, targetUid, toTeam)
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Couldn't move player."
                }
        }
    }

    fun sendInvite(
        fromUsername: String,
        target: UsernameSearchResult,
        teamSlot: String = "B",
        fromAvatarId: String = AvatarCatalog.DEFAULT_ID
    ) {
        val room = _activeRoom.value ?: run {
            _errorMessage.value = "Create a match room first."
            return
        }
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to send invites."
            return
        }
        if (room.hostUid != currentUid) {
            _errorMessage.value = "Only the host can invite friends."
            return
        }
        _errorMessage.value = null
        _inviteFeedback.value = "Sending invite to @${target.username}…"
        val cfg = _roomConfig.value
        scope.launch {
            repository.sendInvite(
                room = room,
                fromUsername = fromUsername,
                fromAvatarId = fromAvatarId,
                target = target,
                difficultyLevel = room.difficultyLevel,
                topicId = room.topicId.ifBlank { cfg.topicId },
                teamSlot = teamSlot,
                wordCount = room.wordCount,
                clueCount = room.clueCount,
                clueTypes = room.clueTypes
            ).onSuccess {
                _inviteFeedback.value = "Invite sent to @${target.username} (Team $teamSlot)."
            }.onFailure { err ->
                _inviteFeedback.value = null
                _errorMessage.value = err.localizedMessage ?: "Couldn't send invite."
            }
        }
    }

    fun acceptInvite(
        invite: MultiplayerInviteDoc,
        myUsername: String,
        myDisplayName: String,
        myAvatarId: String = AvatarCatalog.DEFAULT_ID
    ) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to join this duel."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        scope.launch {
            repository.acceptInvite(
                invite = invite,
                myUsername = myUsername,
                myDisplayName = myDisplayName,
                myAvatarId = myAvatarId
            )
                .onSuccess { roomId ->
                    _isBusy.value = false
                    attachToRoom(roomId)
                    _navigationEvent.value = ROUTE_MP_LOBBY
                }
                .onFailure { err ->
                    _isBusy.value = false
                    _errorMessage.value = err.localizedMessage ?: "Couldn't accept invite."
                }
        }
    }

    fun declineInvite(inviteId: String) {
        scope.launch {
            repository.declineInvite(inviteId)
        }
    }

    fun joinRoomByCode(rawCode: String) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to join a room."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        scope.launch {
            repository.lookupRoomByCode(rawCode)
                .onSuccess { roomId ->
                    _isBusy.value = false
                    attachToRoom(roomId)
                    _navigationEvent.value = ROUTE_MP_LOBBY
                }
                .onFailure { err ->
                    _isBusy.value = false
                    _errorMessage.value = err.localizedMessage ?: "Couldn't join that room code."
                }
        }
    }

    fun hostStartLoadingPassage() {
        val room = _activeRoom.value ?: return
        val uid = currentUid ?: return
        if (room.hostUid != uid) return
        if (!room.isFullForMode) {
            _errorMessage.value = if (room.isTvT) {
                "Fill both teams (2 vs 2) before starting."
            } else {
                "Wait for your friend to join before starting."
            }
            return
        }
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to load the shared passage."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        val cfg = _roomConfig.value
        val diffLevel = VsModeConstants.clampDifficultyLevel(room.difficultyLevel)
        val packOption = MultiplayerPackCatalog.findById(room.topicId)
            ?: cfg.selectedPack
        val safeWordCount = VsModeConstants.clampCustomWordCount(room.wordCount)
        val safeClueCount = VsModeConstants.clampCustomClueCount(room.clueCount)
        val safeClueTypes = VsModeConstants.sanitizeClueTypes(room.clueTypes)
        val resolvedDisplayMode = safeClueTypes.singleOrNull() ?: "MIXED"
        _loadingMessage.value = "Preparing shared passage ($safeWordCount words · $safeClueCount clues)…"

        scope.launch {
            val seed = Random.nextLong(1_000L, Long.MAX_VALUE / 2L)
            val resolvedPack = if (packOption.packId == "surprise_mix") {
                val pool = MultiplayerPackCatalog.options.filter { it.packId != "surprise_mix" }
                if (pool.isNotEmpty()) {
                    val idx = ((seed % pool.size.toLong()).toInt() + pool.size) % pool.size
                    pool[idx]
                } else {
                    packOption
                }
            } else {
                packOption
            }
            val builtResult = cdnPackManager.hostPrepareMultiplayerPassage(
                sourceType = resolvedPack.sourceType,
                packId = resolvedPack.packId,
                targetWordCount = safeWordCount,
                difficultyLevel = diffLevel,
                displayMode = resolvedDisplayMode,
                seed = seed,
                allowNetwork = true,
                requireFullWordCount = false,
                clueCountOverride = safeClueCount,
                clueTypesOverride = safeClueTypes
            )
            builtResult.onSuccess { built ->
                builtPassage = built
                loadedPassageHash = built.passageHash
                val published = repository.publishPassageAndStartLoading(
                    roomId = room.roomId,
                    roomCode = room.roomCode,
                    spec = built.spec,
                    passageHash = built.passageHash
                )
                if (published.isSuccess) {
                    repository.markPlayerReady(
                        roomId = room.roomId,
                        uid = uid,
                        totalWords = built.session.targetWords.size,
                        hashVerified = true
                    )
                    _loadingMessage.value = if (room.isTvT) {
                        "Passage ready · Waiting for all 4 players…"
                    } else {
                        "Passage ready · Waiting for friend to verify…"
                    }
                } else {
                    _loadingMessage.value = null
                    _errorMessage.value = published.exceptionOrNull()?.localizedMessage
                        ?: "Couldn't publish match passage."
                }
                _isBusy.value = false
            }.onFailure { err ->
                _isBusy.value = false
                _loadingMessage.value = null
                _errorMessage.value = err.localizedMessage
                    ?: "Couldn't load pack '${packOption.title}' from CDN. Try another pack or retry."
            }
        }
    }

    fun guestLoadAndVerifyPassage(room: MultiplayerRoomDoc) {
        val uid = currentUid ?: return
        val spec = room.passage ?: return
        if (loadingGuestPassage) return
        val targetHash = room.passageHash.ifBlank { spec.sha256Hint }
        if (loadedPassageHash == targetHash && builtPassage != null) return

        loadingGuestPassage = true
        _errorMessage.value = null
        _loadingMessage.value = "Loading & verifying shared passage…"

        scope.launch {
            val result = cdnPackManager.loadAndBuildMultiplayerPassage(
                spec = spec,
                expectedPassageHash = targetHash,
                allowNetwork = true
            )
            loadingGuestPassage = false
            result.onSuccess { built ->
                builtPassage = built
                loadedPassageHash = built.passageHash
                repository.markPlayerReady(
                    roomId = room.roomId,
                    uid = uid,
                    totalWords = built.session.targetWords.size,
                    hashVerified = true
                )
                _loadingMessage.value = "Passage verified ✓ Waiting for countdown…"
            }.onFailure { err ->
                _loadingMessage.value = null
                _errorMessage.value = err.localizedMessage
                    ?: "Couldn't verify passage from CDN. Check internet and tap Retry."
                runCatching {
                    repository.markPlayerReady(
                        roomId = room.roomId,
                        uid = uid,
                        totalWords = 0,
                        hashVerified = false
                    )
                }
            }
        }
    }

    fun retryGuestPassageLoad() {
        val room = _activeRoom.value ?: return
        loadedPassageHash = null
        guestLoadAndVerifyPassage(room)
    }

    // --- Sticky Single-Clue Assist & Round Claim Controls ---

    fun quoteNextAssist(assistType: VsAssistType): VsAssistCostQuote {
        val freeUsed = when (assistType) {
            VsAssistType.HINT -> freeHintsUsedInMatch
            VsAssistType.CLUE_HELPER -> freeClueHelpersUsedInMatch
            VsAssistType.REVEALER -> 0
        }
        return MultiplayerScoring.quoteVsAssist(
            assistType = assistType,
            difficultyLevel = activeDifficultyLevel(),
            freeUsedCount = freeUsed,
            extraPaidUsedSoFar = extraPaidAssistsInMatch
        )
    }

    fun recordAssistUsed(assistType: VsAssistType, usesFreeAllowance: Boolean) {
        currentRoundAssistsUsed += 1
        when (assistType) {
            VsAssistType.HINT -> {
                hintsUsedInMatch += 1
                if (usesFreeAllowance) freeHintsUsedInMatch += 1
            }
            VsAssistType.CLUE_HELPER -> {
                clueHelpersUsedInMatch += 1
                if (usesFreeAllowance) freeClueHelpersUsedInMatch += 1
            }
            VsAssistType.REVEALER -> return
        }
        if (!usesFreeAllowance) {
            extraPaidAssistsInMatch += 1
            currentRoundExtraPaidAssistsUsed += 1
        }
        _activeRoom.value?.let { room ->
            refreshLiveHud(room, _activeRoomPlayers.value, _activeRoomRounds.value)
        }
    }

    fun recordWrongTapOnCurrentClue() {
        if (!isInActiveMatch || hasMyTeamLockedCurrentRound()) return
        currentRoundWrongTaps += 1
        totalMistakesInMatch += 1
    }

    fun submitCurrentClueFind() {
        val room = _activeRoom.value ?: return
        val uid = currentUid ?: return
        if (!isInActiveMatch) return
        if (isClaimingRound || hasMyTeamLockedCurrentRound()) return

        val myTeam = if (room.teamOf(uid) == "B") VsTeam.B else VsTeam.A
        val roundIndex = room.currentRoundIndex
        val startedMs = currentRoundStartedAtMs.takeIf { it > 0L }
            ?: room.roundStartedAtMs.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
        val wrongTaps = currentRoundWrongTaps
        val assistsUsed = currentRoundAssistsUsed
        val extraPaid = currentRoundExtraPaidAssistsUsed

        isClaimingRound = true
        currentRoundSubmittedLock = true

        scope.launch {
            try {
                val res = repository.claimRoundFind(
                    roomId = room.roomId,
                    roundIndex = roundIndex,
                    team = myTeam,
                    wrongTaps = wrongTaps,
                    assistsUsed = assistsUsed,
                    extraPaidAssistsUsed = extraPaid,
                    elapsedMs = elapsedMs
                )
                res.onSuccess { claim ->
                    if (claim.claimed) {
                        lastActivityWriteMs = System.currentTimeMillis()
                        totalFoundInMatch += 1
                        totalPointsInMatch += claim.pointsAwarded
                        if (claim.isFirstFinder) {
                            roundsWonInMatch += 1
                            onRoundClaimFeedback(
                                "Found! +${claim.pointsAwarded} pts · Rival gets ${claim.graceSecondsGranted}s bonus."
                            )
                        } else {
                            onRoundClaimFeedback(
                                "Locked in! +${claim.pointsAwarded} pts · Moving to next clue…"
                            )
                        }
                        if (claim.matchCompleted) {
                            flushFinalPlayerStatsIfNeeded(room.roomId, uid, forfeited = forfeitedBySelf)
                            onMatchFinishedCleanup()
                            _navigationEvent.value = ROUTE_MP_RESULT
                        }
                    } else if (claim.alreadyLocked) {
                        currentRoundSubmittedLock = true
                        onRoundClaimFeedback("Your team already locked this clue!")
                    } else if (claim.roundAlreadyClosed) {
                        currentRoundSubmittedLock = true
                        onRoundClaimFeedback("Round closed — moving to next clue.")
                    }
                }.onFailure { err ->
                    currentRoundSubmittedLock = false
                    _errorMessage.value = err.localizedMessage ?: "Couldn't submit find. Tap again."
                }
            } finally {
                isClaimingRound = false
                _activeRoom.value?.let { latest ->
                    refreshLiveHud(latest, _activeRoomPlayers.value, _activeRoomRounds.value)
                }
            }
        }
    }

    fun forfeitActiveMatch() {
        val room = _activeRoom.value ?: return
        val uid = currentUid ?: return
        if (forfeitedBySelf) return
        forfeitedBySelf = true
        val myTeam = room.teamOf(uid)
        onMatchFinishedCleanup()
        scope.launch {
            flushFinalPlayerStatsAwait(room.roomId, uid, forfeited = true)
            val finalized = repository.finalizeMatchIfReady(
                roomId = room.roomId,
                roomCode = room.roomCode,
                isHost = room.hostUid == uid,
                forfeitedTeam = myTeam
            )
            if (finalized.isSuccess) {
                settledRoomIds.add(room.roomId)
            }
            val completedRoom = room.copy(
                status = MultiplayerRoomStatus.COMPLETED,
                winnerTeam = finalized.getOrNull() ?: if (myTeam == "A") "B" else "A",
                endedAtMs = System.currentTimeMillis()
            )
            evaluateCompletedMatch(completedRoom, _activeRoomPlayers.value, _activeRoomRounds.value, localForfeited = true)
            _navigationEvent.value = ROUTE_MP_RESULT
        }
    }

    fun leaveOrCancelRoom() {
        val room = _activeRoom.value
        val uid = currentUid
        if (room != null && uid != null) {
            if (room.status == MultiplayerRoomStatus.LOBBY || room.status == MultiplayerRoomStatus.LOADING) {
                val isHost = room.hostUid == uid
                scope.launch {
                    val result = repository.cancelRoom(room.roomId, room.roomCode, isHost = isHost)
                    if (isHost && result.isSuccess) {
                        scheduleRoomCleanupIfHost(room.copy(status = MultiplayerRoomStatus.CANCELLED), uid)
                    }
                }
            } else if (room.status == MultiplayerRoomStatus.IN_PROGRESS) {
                forfeitActiveMatch()
                return
            } else if (room.status == MultiplayerRoomStatus.COMPLETED || room.status == MultiplayerRoomStatus.CANCELLED) {
                scheduleRoomCleanupIfHost(room, uid)
            }
        }
        detachRoomListeners(clearResult = true)
    }

    fun requestRematch(
        myUsername: String,
        myDisplayName: String,
        myAvatarId: String = AvatarCatalog.DEFAULT_ID
    ) {
        val prevRoom = _activeRoom.value
        val uid = currentUid
        val wasTvT = prevRoom?.isTvT == true || _roomConfig.value.isTvT
        val opponent = lastOpponentForRematch
        scheduleRoomCleanupIfHost(prevRoom, uid)
        detachRoomListeners(clearResult = true)
        if (wasTvT) {
            create2v2Room(0, myUsername, myDisplayName, myAvatarId)
        } else {
            create1v1Room(
                hostUsername = myUsername,
                hostDisplayName = myDisplayName,
                autoInviteFriend = opponent,
                hostAvatarId = myAvatarId
            )
        }
    }

    fun exitResultsToOnline() {
        scheduleRoomCleanupIfHost(_activeRoom.value, currentUid)
        detachRoomListeners(clearResult = true)
    }

    private fun scheduleRoomCleanupIfHost(room: MultiplayerRoomDoc?, uid: String?) {
        if (room == null || uid == null) return
        if (room.hostUid != uid) return
        if (room.status != MultiplayerRoomStatus.COMPLETED &&
            room.status != MultiplayerRoomStatus.CANCELLED
        ) {
            return
        }
        if (!cleanedRoomIds.add(room.roomId)) return
        scope.launch {
            if (!isOnline()) {
                cleanedRoomIds.remove(room.roomId)
                return@launch
            }
            val result = repository.deleteFinishedRoom(room.roomId, room.roomCode, uid)
            if (result.isFailure) {
                cleanedRoomIds.remove(room.roomId)
            }
        }
    }

    private fun attachToRoom(roomId: String, initialRoom: MultiplayerRoomDoc? = null) {
        detachRoomListeners(clearResult = true)
        _activeRoom.value = initialRoom
        _errorMessage.value = null
        _loadingMessage.value = null
        if (isAppInForeground) {
            startRoomSnapshotListeners(roomId)
        }
    }

    private fun startRoomSnapshotListeners(roomId: String) {
        cancelRoomSnapshotJobs()
        roomJob = scope.launch {
            repository.observeRoom(roomId)
                .catch { err ->
                    _errorMessage.value = err.localizedMessage ?: "Lost connection to duel room."
                }
                .collect { room ->
                    if (room == null) return@collect
                    _activeRoom.value = room
                    _activeRoomRounds.value = room.rounds
                    handleRoomUpdate(room)
                }
        }
        playersJob = scope.launch {
            repository.observeRoomPlayers(roomId)
                .catch { /* logged in repository */ }
                .collect { players ->
                    _activeRoomPlayers.value = players
                    val room = _activeRoom.value ?: return@collect
                    handlePlayersUpdate(room, players)
                }
        }
    }

    private fun handleRoomUpdate(room: MultiplayerRoomDoc) {
        val uid = currentUid ?: return
        val isHost = room.hostUid == uid
        val players = _activeRoomPlayers.value

        when (room.status) {
            MultiplayerRoomStatus.LOBBY -> {
                _countdownSeconds.value = null
                _loadingMessage.value = null
                maybeHostAutoStartWhenFull(room, players)
            }
            MultiplayerRoomStatus.LOADING -> {
                if (!isHost && room.passage != null) {
                    guestLoadAndVerifyPassage(room)
                }
                maybeHostStartCountdown(room, players)
            }
            MultiplayerRoomStatus.COUNTDOWN -> {
                startCountdownBarrierIfNeeded(room)
            }
            MultiplayerRoomStatus.IN_PROGRESS -> {
                launchMatchIfNeeded(room)
                syncRoundTracker(room)
                val myTeam = room.teamOf(uid)
                val currentDoc = room.rounds.firstOrNull { it.roundIndex == room.currentRoundIndex }
                if (currentDoc != null) {
                    val teamLocked = if (myTeam == "A") currentDoc.teamALocked else currentDoc.teamBLocked
                    if (teamLocked) currentRoundSubmittedLock = true
                }
                startMatchTickerIfNeeded()
                refreshLiveHud(room, players, room.rounds)
            }
            MultiplayerRoomStatus.COMPLETED -> {
                matchTickerJob?.cancel()
                matchTickerJob = null
                countdownJob?.cancel()
                countdownJob = null
                _countdownSeconds.value = null
                if (launchedMatchRoomId == room.roomId || forfeitedBySelf) {
                    flushFinalPlayerStatsIfNeeded(room.roomId, uid, forfeited = forfeitedBySelf)
                }
                onMatchFinishedCleanup()
                if (_resultSummary.value?.roomId == room.roomId) {
                    cancelRoomSnapshotJobs()
                } else {
                    evaluateCompletedMatch(room, players, room.rounds, forfeitedBySelf)
                }
            }
            MultiplayerRoomStatus.CANCELLED -> {
                matchTickerJob?.cancel()
                matchTickerJob = null
                countdownJob?.cancel()
                countdownJob = null
                _countdownSeconds.value = null
                _loadingMessage.value = null
                cancelRoomSnapshotJobs()
                if (launchedMatchRoomId == null && _resultSummary.value == null) {
                    _errorMessage.value = "This room was cancelled."
                }
            }
        }
    }

    private fun handlePlayersUpdate(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        val opponent = players.firstOrNull { it.uid != uid && room.teamOf(it.uid) != room.teamOf(uid) }
            ?: players.firstOrNull { it.uid != uid }
        if (opponent != null) {
            lastOpponentForRematch = UsernameSearchResult(
                uid = opponent.uid,
                username = opponent.username,
                displayName = opponent.displayName,
                avatarId = opponent.avatarId
            )
        }
        if (room.status == MultiplayerRoomStatus.LOBBY) {
            maybeHostAutoStartWhenFull(room, players)
        } else if (room.status == MultiplayerRoomStatus.LOADING) {
            maybeHostStartCountdown(room, players)
        }
        if (room.status == MultiplayerRoomStatus.IN_PROGRESS) {
            refreshLiveHud(room, players, _activeRoomRounds.value)
            // Check if any rival forfeited mid-match
            val myTeam = room.teamOf(uid)
            val rivalTeam = if (myTeam == "A") "B" else "A"
            val rivals = players.filter { room.teamOf(it.uid) == rivalTeam }
            if (rivals.isNotEmpty() && rivals.all { it.forfeited } && room.roomId !in settledRoomIds) {
                settledRoomIds.add(room.roomId)
                scope.launch {
                    repository.finalizeMatchIfReady(
                        roomId = room.roomId,
                        roomCode = room.roomCode,
                        isHost = room.hostUid == uid,
                        forfeitedTeam = rivalTeam
                    )
                }
            }
        } else if (room.status == MultiplayerRoomStatus.COMPLETED) {
            evaluateCompletedMatch(room, players, _activeRoomRounds.value, forfeitedBySelf)
        }
    }

    private fun syncRoundTracker(room: MultiplayerRoomDoc) {
        if (room.currentRoundIndex == trackedRoundIndex) return
        val previous = trackedRoundIndex
        trackedRoundIndex = room.currentRoundIndex
        currentRoundStartedAtMs = room.roundStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        currentRoundWrongTaps = 0
        currentRoundAssistsUsed = 0
        currentRoundExtraPaidAssistsUsed = 0
        currentRoundSubmittedLock = false
        if (previous >= 0) {
            onRoundChanged(trackedRoundIndex)
        }
    }

    private fun maybeHostAutoStartWhenFull(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        if (room.hostUid != uid || room.status != MultiplayerRoomStatus.LOBBY) return
        if (autoStartedRoomId == room.roomId || _isBusy.value) return
        if (players.size < room.requiredPlayers || !room.isFullForMode) return
        autoStartedRoomId = room.roomId
        hostStartLoadingPassage()
    }

    private fun maybeHostStartCountdown(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        if (room.hostUid != uid || room.status != MultiplayerRoomStatus.LOADING) return
        if (players.size < room.requiredPlayers) return
        val allReady = players.all { it.ready && it.passageHashVerified }
        if (allReady) {
            scope.launch {
                repository.startCountdown(
                    roomId = room.roomId,
                    roomCode = room.roomCode,
                    isHost = true
                )
            }
        }
    }

    private fun startCountdownBarrierIfNeeded(room: MultiplayerRoomDoc) {
        if (countdownRoomId == room.roomId) return
        if (builtPassage == null) return
        countdownRoomId = room.roomId
        _loadingMessage.value = null
        countdownJob?.cancel()
        countdownJob = scope.launch {
            val targetStartMs = room.startsAtMs.takeIf { it > 0L } ?: (System.currentTimeMillis() + 3_000L)
            while (true) {
                val remainingMs = targetStartMs - System.currentTimeMillis()
                val secs = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
                _countdownSeconds.value = secs
                if (remainingMs <= 0L) break
                delay(200L)
            }
            _countdownSeconds.value = null
            if (room.hostUid == currentUid) {
                repository.markRoomInProgress(room.roomId, room.roomCode, isHost = true)
            }
            resetMatchCounters()
            launchMatchIfNeeded(room)
            syncRoundTracker(room)
            startMatchTickerIfNeeded()
        }
    }

    private fun flushFinalPlayerStatsIfNeeded(roomId: String, uid: String, forfeited: Boolean) {
        scope.launch {
            flushFinalPlayerStatsAwait(roomId, uid, forfeited)
        }
    }

    private suspend fun flushFinalPlayerStatsAwait(roomId: String, uid: String, forfeited: Boolean) {
        if (!statsFlushedRoomIds.add(roomId)) return
        val pts = totalPointsInMatch
        val roundsWon = roundsWonInMatch
        val found = totalFoundInMatch
        val mistakes = totalMistakesInMatch
        val hints = hintsUsedInMatch
        val helpers = clueHelpersUsedInMatch
        runCatching {
            repository.updatePlayerStats(
                roomId = roomId,
                uid = uid,
                totalPoints = pts,
                roundsWon = roundsWon,
                totalFound = found,
                totalMistakes = mistakes,
                hintsUsed = hints,
                clueHelpersUsed = helpers,
                forfeited = forfeited
            )
        }
    }

    private fun resetMatchCounters() {
        trackedRoundIndex = -1
        currentRoundStartedAtMs = 0L
        currentRoundWrongTaps = 0
        currentRoundAssistsUsed = 0
        currentRoundExtraPaidAssistsUsed = 0
        currentRoundSubmittedLock = false
        isClaimingRound = false
        lastAdvanceAttemptRound = -1
        lastAdvanceAttemptMs = 0L
        freeHintsUsedInMatch = 0
        freeClueHelpersUsedInMatch = 0
        extraPaidAssistsInMatch = 0
        hintsUsedInMatch = 0
        clueHelpersUsedInMatch = 0
        totalFoundInMatch = 0
        totalMistakesInMatch = 0
        roundsWonInMatch = 0
        totalPointsInMatch = 0
        forfeitedBySelf = false
    }

    private fun launchMatchIfNeeded(room: MultiplayerRoomDoc) {
        if (launchedMatchRoomId == room.roomId) return
        val passage = builtPassage ?: return
        resetMatchCounters()
        launchedMatchRoomId = room.roomId
        matchStartedAtMs = room.startsAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        lastActivityWriteMs = System.currentTimeMillis()
        refreshLiveHud(room, _activeRoomPlayers.value, _activeRoomRounds.value)
        onStartMatchSession(passage.session)
        _navigationEvent.value = ROUTE_GAME
    }

    /**
     * Local 500ms ticker drives increasing `mm:ss` timer, grace countdown banner,
     * idempotent `advanceExpiredRound` calls, and smart 60s idle-only heartbeat.
     */
    private fun startMatchTickerIfNeeded() {
        if (!isAppInForeground) return
        if (matchTickerJob?.isActive == true) return
        val uid = currentUid ?: return
        matchTickerJob = scope.launch {
            if (lastActivityWriteMs <= 0L) {
                lastActivityWriteMs = matchStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            }
            while (true) {
                val room = _activeRoom.value ?: break
                if (room.status != MultiplayerRoomStatus.IN_PROGRESS) break
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastActivityWriteMs >= MultiplayerConstants.HEARTBEAT_INTERVAL_MS) {
                    lastActivityWriteMs = nowMs
                    repository.sendHeartbeat(room.roomId, uid)
                }

                val players = _activeRoomPlayers.value
                val rounds = _activeRoomRounds.value
                refreshLiveHud(room, players, rounds)

                // Check grace window or AFK hard cap expiry
                val maxRoundMs = VsModeConstants.maxRoundSecondsFor(room.difficultyLevel) * 1_000L
                val isGraceExpired = room.roundGraceEndsAtMs > 0L && nowMs >= room.roundGraceEndsAtMs
                val isAfkExpired = room.roundGraceEndsAtMs <= 0L &&
                    room.roundStartedAtMs > 0L &&
                    nowMs >= room.roundStartedAtMs + maxRoundMs
                if ((isGraceExpired || isAfkExpired) &&
                    (room.currentRoundIndex != lastAdvanceAttemptRound || nowMs - lastAdvanceAttemptMs >= 3_000L)
                ) {
                    lastAdvanceAttemptRound = room.currentRoundIndex
                    lastAdvanceAttemptMs = nowMs
                    scope.launch {
                        repository.advanceExpiredRound(room.roomId, room.currentRoundIndex)
                    }
                }

                // Check enemy disconnect grace timeout (120s since last heartbeat OR clue claim)
                val myTeam = room.teamOf(uid)
                val rivalTeam = if (myTeam == "A") "B" else "A"
                val enemies = players.filter { room.teamOf(it.uid) == rivalTeam }
                val allEnemiesAbandoned = enemies.isNotEmpty() && enemies.all { opp ->
                    val lastSeenMs = lastActiveMsForPlayer(opp, rounds)
                    opp.forfeited || (
                        lastSeenMs > 0L &&
                            matchStartedAtMs > 0L &&
                            nowMs - matchStartedAtMs > MultiplayerConstants.RECONNECT_FORFEIT_THRESHOLD_MS &&
                            nowMs - lastSeenMs > MultiplayerConstants.RECONNECT_FORFEIT_THRESHOLD_MS
                        )
                }
                if (allEnemiesAbandoned && room.roomId !in settledRoomIds) {
                    settledRoomIds.add(room.roomId)
                    val finalized = repository.finalizeMatchIfReady(
                        roomId = room.roomId,
                        roomCode = room.roomCode,
                        isHost = room.hostUid == uid,
                        forfeitedTeam = rivalTeam
                    )
                    if (finalized.isSuccess) {
                        val completedRoom = room.copy(
                            status = MultiplayerRoomStatus.COMPLETED,
                            winnerTeam = finalized.getOrNull() ?: myTeam,
                            endedAtMs = nowMs
                        )
                        onMatchFinishedCleanup()
                        evaluateCompletedMatch(completedRoom, players, rounds, localForfeited = false)
                        _navigationEvent.value = ROUTE_MP_RESULT
                        break
                    }
                }
                delay(500L)
            }
        }
    }

    private fun lastActiveMsForPlayer(
        player: MultiplayerPlayerDoc,
        rounds: List<MultiplayerRoundDoc>
    ): Long {
        var latest = player.lastHeartbeatMs
        for (round in rounds) {
            if (round.teamAFinderUid == player.uid && round.teamAClaimedAtMs != null && round.teamAClaimedAtMs > latest) {
                latest = round.teamAClaimedAtMs
            }
            if (round.teamBFinderUid == player.uid && round.teamBClaimedAtMs != null && round.teamBClaimedAtMs > latest) {
                latest = round.teamBClaimedAtMs
            }
        }
        return latest
    }

    private fun refreshLiveHud(
        room: MultiplayerRoomDoc,
        players: List<MultiplayerPlayerDoc>,
        rounds: List<MultiplayerRoundDoc>
    ) {
        val uid = currentUid ?: return
        val myTeam = room.teamOf(uid)
        val opp = players.firstOrNull { room.teamOf(it.uid) != myTeam }
        val teammate = players.firstOrNull { it.uid != uid && room.teamOf(it.uid) == myTeam }
        val nowMs = System.currentTimeMillis()
        val oppStale = players.any { p ->
            val lastSeenMs = lastActiveMsForPlayer(p, rounds)
            room.teamOf(p.uid) != myTeam && !p.forfeited &&
                lastSeenMs > 0L &&
                (nowMs - lastSeenMs) > MultiplayerConstants.RECONNECT_BANNER_THRESHOLD_MS
        }
        val mateStale = teammate != null && !teammate.forfeited && run {
            val lastSeenMs = lastActiveMsForPlayer(teammate, rounds)
            lastSeenMs > 0L &&
                (nowMs - lastSeenMs) > MultiplayerConstants.RECONNECT_BANNER_THRESHOLD_MS
        }

        val startBase = room.startsAtMs.takeIf { it > 0L } ?: matchStartedAtMs
        val elapsedMatchSec = if (startBase > 0L) {
            ((nowMs - startBase) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val graceSecRemaining = if (room.roundGraceEndsAtMs > 0L) {
            ((room.roundGraceEndsAtMs - nowMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val graceForMyTeam = graceSecRemaining > 0 &&
            room.roundFirstTeam != null &&
            room.roundFirstTeam != myTeam

        val maxRoundSec = VsModeConstants.maxRoundSecondsFor(room.difficultyLevel)
        val roundStartBase = room.roundStartedAtMs.takeIf { it > 0L } ?: currentRoundStartedAtMs
        val roundRemainingSec = if (graceSecRemaining > 0) {
            graceSecRemaining
        } else if (roundStartBase > 0L) {
            (maxRoundSec - ((nowMs - roundStartBase) / 1_000L).toInt()).coerceAtLeast(0)
        } else {
            maxRoundSec
        }

        val totalRounds = room.totalRounds.takeIf { it > 0 }
            ?: builtPassage?.session?.targetWords?.size
            ?: 0
        val myFoundRounds = rounds.count { if (myTeam == "A") it.teamALocked else it.teamBLocked }
        val oppFoundRounds = rounds.count { if (myTeam == "A") it.teamBLocked else it.teamALocked }

        _liveHud.value = MultiplayerLiveHudState(
            roomId = room.roomId,
            roomCode = room.roomCode,
            targetWordCount = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount,
            difficultyLevel = room.difficultyLevel,
            myScore = if (myTeam == "A") room.teamAPoints else room.teamBPoints,
            myFound = myFoundRounds,
            myTotal = totalRounds,
            opponentName = opp?.let { "@${it.username}" } ?: "Opponent",
            opponentScore = if (myTeam == "A") room.teamBPoints else room.teamAPoints,
            opponentFound = oppFoundRounds,
            opponentTotal = totalRounds,
            opponentReconnecting = oppStale,
            opponentForfeited = opp?.forfeited == true,
            opponentFinished = false,
            remainingSeconds = roundRemainingSec,
            isTvT = room.isTvT,
            stakeCoins = 0,
            myTeam = myTeam,
            teamAScore = room.teamAPoints,
            teamBScore = room.teamBPoints,
            teammateStatus = teammate?.let { "@${it.username}: ${it.totalPoints} pts" }.orEmpty(),
            teammateReconnecting = mateStale,
            currentRoundIndex = room.currentRoundIndex,
            totalRounds = totalRounds,
            elapsedMatchSeconds = elapsedMatchSec,
            graceSecondsRemaining = graceSecRemaining,
            graceForMyTeam = graceForMyTeam,
            roundFirstTeam = room.roundFirstTeam
        )
    }

    private fun evaluateCompletedMatch(
        room: MultiplayerRoomDoc,
        players: List<MultiplayerPlayerDoc>,
        rounds: List<MultiplayerRoundDoc>,
        localForfeited: Boolean
    ) {
        val uid = currentUid ?: return
        val myTeam = room.teamOf(uid)
        val sortedRounds = rounds.sortedBy { it.roundIndex }
        val resolvedRounds = sortedRounds.map { it.toRoundOutcome(room.difficultyLevel) }
        val rivalTeam = if (myTeam == "A") "B" else "A"
        val myTeamForfeited = localForfeited || players.filter { room.teamOf(it.uid) == myTeam }.all { it.forfeited && players.any { p -> room.teamOf(p.uid) == myTeam } }
        val rivalForfeited = players.any { room.teamOf(it.uid) == rivalTeam } &&
            players.filter { room.teamOf(it.uid) == rivalTeam }.all { it.forfeited }

        val outcome = MultiplayerScoring.resolveVsMatchOutcome(
            rounds = resolvedRounds,
            teamAForfeited = if (myTeam == "A") myTeamForfeited else rivalForfeited,
            teamBForfeited = if (myTeam == "B") myTeamForfeited else rivalForfeited
        )

        val winningTeam = room.winnerTeam?.takeIf { it in setOf("A", "B", "DRAW") } ?: when (outcome.winner) {
            MultiplayerMatchWinner.SIDE_A -> "A"
            MultiplayerMatchWinner.SIDE_B -> "B"
            MultiplayerMatchWinner.DRAW -> "DRAW"
        }
        val isDraw = winningTeam == "DRAW"
        val iWon = !isDraw && winningTeam == myTeam
        val myLoss = !isDraw && !iWon

        val totalRounds = room.totalRounds.takeIf { it > 0 } ?: sortedRounds.size.coerceAtLeast(1)
        val matchEndMs = room.endedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        val matchElapsedMs = if (room.startsAtMs > 0L) (matchEndMs - room.startsAtMs).coerceAtLeast(0L) else 0L
        val matchElapsedSec = (matchElapsedMs / 1_000L).toInt()

        val cards = players.map { p ->
            val isMe = p.uid == uid
            val totalTaps = (p.totalFound + p.totalMistakes).coerceAtLeast(1)
            val accPct = if (p.totalFound + p.totalMistakes == 0) 100
            else ((p.totalFound.toFloat() / totalTaps.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            val finalPts = if (isMe) maxOf(p.totalPoints, totalPointsInMatch) else p.totalPoints
            MultiplayerPlayerResultCard(
                uid = p.uid,
                displayName = p.displayName,
                username = p.username,
                avatarId = p.avatarId,
                isMe = isMe,
                team = room.teamOf(p.uid),
                foundWords = if (isMe) maxOf(p.totalFound, totalFoundInMatch) else p.totalFound,
                totalWords = totalRounds,
                accuracyPct = accPct,
                hintsUsed = if (isMe) maxOf(p.hintsUsed + p.clueHelpersUsed, hintsUsedInMatch + clueHelpersUsedInMatch)
                else (p.hintsUsed + p.clueHelpersUsed),
                elapsedSeconds = matchElapsedSec,
                forfeited = (isMe && localForfeited) || p.forfeited,
                breakdown = MultiplayerScoreBreakdown(
                    wordCountFactor = totalRounds,
                    difficultyFactor = 1.0 + (room.difficultyLevel * 0.12),
                    baseScore = VsModeConstants.BASE_CLUE_POINTS,
                    progressRatio = (p.totalFound.toDouble() / totalRounds.toDouble()).coerceIn(0.0, 1.0),
                    accuracyFactor = accPct / 100.0,
                    hintFactor = 1.0,
                    finalPoints = finalPts
                )
            )
        }
        val myCard = cards.firstOrNull { it.isMe } ?: MultiplayerPlayerResultCard(
            uid = uid,
            displayName = "You",
            username = "",
            isMe = true,
            team = myTeam,
            foundWords = totalFoundInMatch,
            totalWords = totalRounds,
            accuracyPct = 100,
            hintsUsed = hintsUsedInMatch + clueHelpersUsedInMatch,
            elapsedSeconds = matchElapsedSec,
            forfeited = localForfeited,
            breakdown = MultiplayerScoreBreakdown(totalRounds, 1.0, VsModeConstants.BASE_CLUE_POINTS, 0.0, 1.0, 1.0, totalPointsInMatch)
        )
        val oppCard = cards.firstOrNull { it.team != myTeam }
        val teamASummary = MultiplayerTeamSummary(
            totalPoints = room.teamAPoints,
            combinedAccuracyPct = (outcome.teamA.averageAccuracyFactor * 100.0).roundToInt().coerceIn(0, 100),
            combinedHintsUsed = outcome.teamA.totalAssistsUsed,
            maxElapsedSeconds = matchElapsedSec,
            allForfeited = if (myTeam == "A") myTeamForfeited else rivalForfeited
        )
        val teamBSummary = MultiplayerTeamSummary(
            totalPoints = room.teamBPoints,
            combinedAccuracyPct = (outcome.teamB.averageAccuracyFactor * 100.0).roundToInt().coerceIn(0, 100),
            combinedHintsUsed = outcome.teamB.totalAssistsUsed,
            maxElapsedSeconds = matchElapsedSec,
            allForfeited = if (myTeam == "B") myTeamForfeited else rivalForfeited
        )

        val reasonText = when {
            localForfeited -> "You forfeited"
            rivalForfeited -> "Winning by forfeit"
            isDraw -> "Exact draw"
            outcome.reason == "points" -> "Higher total clue points"
            outcome.reason == "accuracy_tiebreak" -> "Accuracy tie-breaker"
            outcome.reason == "assists_tiebreak" -> "Fewer assists tie-breaker"
            outcome.reason == "speed_tiebreak" -> "Faster lock tie-breaker"
            else -> "Higher total clue points"
        }

        val winnerLabel = when {
            isDraw -> "It's a Draw!"
            room.isTvT && iWon -> "Team $myTeam Wins!"
            room.isTvT -> "Team $winningTeam Wins"
            iWon -> "Victory!"
            else -> "${oppCard?.let { "@${it.username}" } ?: "Opponent"} Wins"
        }

        val primaryOpponentUid = oppCard?.uid.orEmpty()
        val roundsCompleted = sortedRounds.count { it.closed || it.teamALocked || it.teamBLocked }

        scope.launch {
            val dateKey = todayDateKey()
            val rewardState = prefsRepository.getOnlineRewardState(dateKey, primaryOpponentUid)
            var coinsAwarded = 0
            var diamondsAwarded = 0
            var remainingDaily = (VsModeConstants.MAX_REWARDED_WINS_PER_DAY - rewardState.winsToday).coerceAtLeast(0)

            if (room.roomId !in rewardedRoomIds) {
                rewardedRoomIds.add(room.roomId)
                val eval = MultiplayerScoring.evaluateOnlineMatchReward(
                    isWinner = iWon,
                    isDraw = isDraw,
                    isTvT = room.isTvT,
                    difficultyLevel = room.difficultyLevel,
                    roundsCompleted = roundsCompleted,
                    elapsedMs = matchElapsedMs,
                    forfeitedBySelf = localForfeited,
                    forfeitedByOpponent = rivalForfeited,
                    dailyRewardedWinsToday = rewardState.winsToday,
                    opponentRewardedWinsToday = rewardState.opponentWinsToday
                )
                coinsAwarded = eval.coinsAwarded
                diamondsAwarded = eval.diamondsAwarded
                remainingDaily = eval.remainingDailyWins
                val ptsDelta = when {
                    iWon -> 25
                    isDraw -> 5
                    else -> 0
                }
                prefsRepository.recordOnlineMatchOutcome(
                    dateKey = dateKey,
                    opponentUid = primaryOpponentUid,
                    isWin = iWon,
                    isLoss = myLoss,
                    isDraw = isDraw,
                    coinsEarned = coinsAwarded,
                    diamondsEarned = diamondsAwarded,
                    onlinePointsDelta = ptsDelta,
                    consumesDailyWinSlot = eval.consumesDailyWinSlot
                )
                onCloudSyncNeeded()
            } else {
                _resultSummary.value?.let { existing ->
                    if (existing.roomId == room.roomId) {
                        coinsAwarded = existing.winnerCoinsAwarded
                        diamondsAwarded = existing.winnerDiamondsAwarded
                        remainingDaily = existing.dailyRewardsRemaining
                    }
                }
            }

            _resultSummary.value = MultiplayerMatchResultSummary(
                roomId = room.roomId,
                roomCode = room.roomCode,
                targetWordCount = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount,
                difficultyLevel = room.difficultyLevel,
                winnerLabel = winnerLabel,
                iWon = iWon,
                isDraw = isDraw,
                tieBreakReason = reasonText,
                me = myCard,
                opponent = oppCard,
                winnerCoinsAwarded = coinsAwarded,
                winnerDiamondsAwarded = diamondsAwarded,
                waitingForOpponent = false,
                dailyRewardsRemaining = remainingDaily,
                isTvT = room.isTvT,
                stakeCoins = 0,
                rakePercent = 0,
                netCoinDelta = coinsAwarded,
                teamASummary = teamASummary,
                teamBSummary = teamBSummary,
                teamAPlayers = cards.filter { it.team == "A" },
                teamBPlayers = cards.filter { it.team == "B" },
                roundBreakdown = sortedRounds
            )
            _liveHud.value = null
            if (_navigationEvent.value == null && launchedMatchRoomId == room.roomId) {
                _navigationEvent.value = ROUTE_MP_RESULT
            }
            if (_activeRoom.value?.roomId == room.roomId &&
                _activeRoom.value?.status == MultiplayerRoomStatus.COMPLETED
            ) {
                cancelRoomSnapshotJobs()
            }
        }
    }

    private fun cancelRoomSnapshotJobs() {
        roomJob?.cancel()
        playersJob?.cancel()
        roomJob = null
        playersJob = null
    }

    private fun detachRoomListeners(clearResult: Boolean) {
        cancelRoomSnapshotJobs()
        countdownJob?.cancel()
        matchTickerJob?.cancel()
        countdownJob = null
        matchTickerJob = null
        builtPassage = null
        loadedPassageHash = null
        loadingGuestPassage = false
        launchedMatchRoomId = null
        countdownRoomId = null
        autoStartedRoomId = null
        matchStartedAtMs = 0L
        resetMatchCounters()
        _activeRoom.value = null
        _activeRoomPlayers.value = emptyList()
        _activeRoomRounds.value = emptyList()
        _loadingMessage.value = null
        _countdownSeconds.value = null
        _liveHud.value = null
        _inviteFeedback.value = null
        if (clearResult) {
            _resultSummary.value = null
        }
    }

    fun release() {
        invitesJob?.cancel()
        invitesJob = null
        staleCleanupJob?.cancel()
        staleCleanupJob = null
        detachRoomListeners(clearResult = true)
    }

    companion object {
        val availablePacks = MultiplayerPackCatalog.options
    }
}
