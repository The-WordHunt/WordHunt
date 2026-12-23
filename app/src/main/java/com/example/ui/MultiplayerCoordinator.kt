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
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.domain.engine.BuiltMultiplayerPassage
import com.example.domain.engine.MultiplayerMatchWinner
import com.example.domain.engine.MultiplayerPlayerResult
import com.example.domain.engine.MultiplayerPlayerScoreInput
import com.example.domain.engine.MultiplayerScoring
import com.example.domain.model.PuzzleSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

class MultiplayerCoordinator(
    private val scope: CoroutineScope,
    private val repository: MultiplayerRepository,
    private val cdnPackManager: CdnPackManager,
    private val prefsRepository: PreferencesRepository,
    private val todayDateKey: () -> String,
    private val isOnline: () -> Boolean,
    private val onStartMatchSession: (PuzzleSession) -> Unit,
    private val onMatchFinishedCleanup: () -> Unit,
    private val onCloudSyncNeeded: () -> Unit
) {
    private val _pendingInvites = MutableStateFlow<List<MultiplayerInviteDoc>>(emptyList())
    val pendingInvites: StateFlow<List<MultiplayerInviteDoc>> = _pendingInvites.asStateFlow()

    private val _activeRoom = MutableStateFlow<MultiplayerRoomDoc?>(null)
    val activeRoom: StateFlow<MultiplayerRoomDoc?> = _activeRoom.asStateFlow()

    private val _activeRoomPlayers = MutableStateFlow<List<MultiplayerPlayerDoc>>(emptyList())
    val activeRoomPlayers: StateFlow<List<MultiplayerPlayerDoc>> = _activeRoomPlayers.asStateFlow()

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
    private var invitesJob: Job? = null
    private var roomJob: Job? = null
    private var playersJob: Job? = null
    private var countdownJob: Job? = null
    private var heartbeatJob: Job? = null

    private var builtPassage: BuiltMultiplayerPassage? = null
    private var loadedPassageHash: String? = null
    private var loadingGuestPassage: Boolean = false
    private var launchedMatchRoomId: String? = null
    private var countdownRoomId: String? = null
    private var matchStartedAtMs: Long = 0L
    private var settledRoomIds = mutableSetOf<String>()
    private var rewardedRoomIds = mutableSetOf<String>()
    private var lockedStakeRoomIds = mutableSetOf<String>()
    private var settledStakeRoomIds = mutableSetOf<String>()
    private var settlingStakeRoomIds = mutableSetOf<String>()
    private var lastOpponentForRematch: UsernameSearchResult? = null
    private var lastMyScore: Int = 0
    private var lastMyFound: Int = 0
    private var lastMyTotal: Int = 0
    private var lastMyAccuracy: Int = 100
    private var lastMyHints: Int = 0
    private var lastMyElapsed: Int = 0

    val isInActiveMatch: Boolean
        get() {
            val room = _activeRoom.value ?: return false
            return room.status == MultiplayerRoomStatus.IN_PROGRESS && launchedMatchRoomId == room.roomId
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
        if (nextUid == null) {
            _pendingInvites.value = emptyList()
            detachRoomListeners(clearResult = true)
            return
        }
        invitesJob = scope.launch {
            repository.observePendingInvites(nextUid)
                .catch { /* logged inside repository */ }
                .collect { invites ->
                    _pendingInvites.value = invites
                }
        }
    }

    fun updateConfig(transform: (MultiplayerRoomConfig) -> MultiplayerRoomConfig) {
        _roomConfig.update(transform)
    }

    fun create1v1Room(
        hostUsername: String,
        hostDisplayName: String,
        autoInviteFriend: UsernameSearchResult? = null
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
        _roomConfig.update {
            it.copy(
                mode = MultiplayerConstants.MODE_PVP_1V1,
                stakeCoins = com.example.domain.model.MultiplayerSpec.PVP_1V1_STAKE_COINS
            )
        }
        scope.launch {
            val created = repository.createPvPRoom(hostUsername, hostDisplayName)
            _isBusy.value = false
            created.onSuccess { room ->
                attachToRoom(room.roomId, initialRoom = room)
                _navigationEvent.value = ROUTE_MP_LOBBY
                if (autoInviteFriend != null) {
                    sendInvite(hostUsername, autoInviteFriend, teamSlot = "B")
                }
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Couldn't create duel room."
            }
        }
    }

    fun create2v2Room(
        stakeCoins: Int,
        hostUsername: String,
        hostDisplayName: String
    ) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to create a 2v2 stake match."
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
        scope.launch {
            val currentCoins = prefsRepository.preferences.first().coins
            if (currentCoins < stakeCoins) {
                _isBusy.value = false
                _errorMessage.value = "Need $stakeCoins Coins to host this 2v2 match (you have $currentCoins)."
                return@launch
            }
            _roomConfig.update {
                it.copy(
                    mode = MultiplayerConstants.MODE_TVT_2V2,
                    stakeCoins = stakeCoins
                )
            }
            val created = repository.createTvTRoom(stakeCoins, hostUsername, hostDisplayName)
            _isBusy.value = false
            created.onSuccess { room ->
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
        teamSlot: String = "B"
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
                target = target,
                targetWordCount = cfg.targetWordCount,
                difficultyLevel = cfg.difficultyLevel,
                teamSlot = teamSlot
            ).onSuccess {
                _inviteFeedback.value = "Invite sent to @${target.username} (Team $teamSlot, valid 5 min)."
            }.onFailure { err ->
                _inviteFeedback.value = null
                _errorMessage.value = err.localizedMessage ?: "Couldn't send invite."
            }
        }
    }

    fun acceptInvite(
        invite: MultiplayerInviteDoc,
        myUsername: String,
        myDisplayName: String
    ) {
        if (!isOnline()) {
            _errorMessage.value = "Connect to the internet to join this duel."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        scope.launch {
            if (invite.stakeCoins > 0) {
                val coins = prefsRepository.preferences.first().coins
                if (coins < invite.stakeCoins) {
                    _isBusy.value = false
                    _errorMessage.value = "Need ${invite.stakeCoins} Coins to accept this 2v2 invite (you have $coins)."
                    return@launch
                }
            }
            repository.acceptInvite(invite, myUsername, myDisplayName)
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

    private suspend fun ensureStakeLockedForRoom(room: MultiplayerRoomDoc): Boolean {
        if (!room.isTvT || room.stakeCoins <= 0) return true
        val uid = currentUid ?: return false
        val meDoc = _activeRoomPlayers.value.firstOrNull { it.uid == uid }
        if (room.roomId in lockedStakeRoomIds || meDoc?.stakeLocked == true) {
            lockedStakeRoomIds.add(room.roomId)
            return true
        }
        // Deduct locally FIRST so Firestore's append-only LOCK ledger can never record a lock without Coins spent.
        val spend = prefsRepository.spendCoins(room.stakeCoins)
        if (!spend.success) {
            _errorMessage.value = "Need ${room.stakeCoins} Coins to lock your 2v2 stake (you have ${spend.coinsRemaining})."
            return false
        }
        val ledgerRes = repository.recordStakeLedgerIdempotent(
            roomId = room.roomId,
            txType = "LOCK",
            amountCoins = room.stakeCoins,
            markPlayerLocked = true
        )
        return ledgerRes.fold(
            onSuccess = { createdNew ->
                if (!createdNew) {
                    // Already locked on a prior session/attempt; restore the duplicate local deduction.
                    prefsRepository.creditCoins(room.stakeCoins)
                } else {
                    onCloudSyncNeeded()
                }
                lockedStakeRoomIds.add(room.roomId)
                true
            },
            onFailure = { err ->
                // Firestore LOCK write failed; restore local Coins immediately.
                prefsRepository.creditCoins(room.stakeCoins)
                _errorMessage.value = err.localizedMessage ?: "Couldn't lock ${room.stakeCoins}c stake."
                false
            }
        )
    }

    private suspend fun refundLockedStakeIfNeeded(room: MultiplayerRoomDoc) {
        if (!room.isTvT || room.stakeCoins <= 0) return
        val uid = currentUid ?: return
        val meDoc = _activeRoomPlayers.value.firstOrNull { it.uid == uid }
        val isLocked = room.roomId in lockedStakeRoomIds || meDoc?.stakeLocked == true
        val isAlreadySettled = room.roomId in settledStakeRoomIds || meDoc?.stakeSettled == true
        if (!isLocked || isAlreadySettled) return
        if (!settlingStakeRoomIds.add(room.roomId)) return
        try {
            val res = repository.recordStakeLedgerIdempotent(
                roomId = room.roomId,
                txType = "REFUND",
                amountCoins = room.stakeCoins,
                markPlayerSettled = true
            )
            res.onSuccess { createdNew ->
                lockedStakeRoomIds.add(room.roomId)
                settledStakeRoomIds.add(room.roomId)
                if (createdNew) {
                    prefsRepository.creditCoins(room.stakeCoins)
                    onCloudSyncNeeded()
                }
            }
        } finally {
            settlingStakeRoomIds.remove(room.roomId)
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
            _errorMessage.value = "Connect to the internet to load the CDN passage."
            return
        }
        if (_isBusy.value) return
        _isBusy.value = true
        _errorMessage.value = null
        val cfg = _roomConfig.value
        _loadingMessage.value = "Preparing ${cfg.targetWordCount / 1000}k-word CDN passage…"

        scope.launch {
            val seed = Random.nextLong(1_000L, Long.MAX_VALUE / 2L)
            val builtResult = cdnPackManager.hostPrepareMultiplayerPassage(
                sourceType = cfg.selectedPack.sourceType,
                packId = cfg.selectedPack.packId,
                targetWordCount = cfg.targetWordCount,
                difficultyLevel = cfg.difficultyLevel,
                displayMode = cfg.displayMode,
                seed = seed,
                allowNetwork = true,
                requireFullWordCount = true
            )
            builtResult.onSuccess { built ->
                if (!ensureStakeLockedForRoom(room)) {
                    _isBusy.value = false
                    _loadingMessage.value = null
                    return@onSuccess
                }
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
                        "Stake locked · Waiting for all 4 players…"
                    } else {
                        "Waiting for friend to verify passage…"
                    }
                } else {
                    _loadingMessage.value = null
                    val baseErr = published.exceptionOrNull()?.localizedMessage
                        ?: "Couldn't publish match passage."
                    _errorMessage.value = if (room.isTvT) {
                        "$baseErr Tap Start to retry (stake won't be charged twice), or Leave to refund."
                    } else {
                        baseErr
                    }
                }
                _isBusy.value = false
            }.onFailure { err ->
                _isBusy.value = false
                _loadingMessage.value = null
                _errorMessage.value = err.localizedMessage
                    ?: "Couldn't load pack '${cfg.selectedPack.title}' from CDN. Try another pack or retry."
            }
        }
    }

    fun guestLoadAndVerifyPassage(room: MultiplayerRoomDoc) {
        val uid = currentUid ?: return
        val spec = room.passage ?: return
        if (loadingGuestPassage) return
        val targetHash = room.passageHash.ifBlank { spec.sha256Hint }
        if (loadedPassageHash == targetHash && builtPassage != null && (!room.isTvT || room.roomId in lockedStakeRoomIds)) return

        loadingGuestPassage = true
        _errorMessage.value = null
        _loadingMessage.value = "Downloading & verifying ${spec.targetWordCount / 1000}k-word passage…"

        scope.launch {
            if (!ensureStakeLockedForRoom(room)) {
                loadingGuestPassage = false
                _loadingMessage.value = null
                runCatching {
                    repository.markPlayerReady(
                        roomId = room.roomId,
                        uid = uid,
                        totalWords = 0,
                        hashVerified = false
                    )
                }
                return@launch
            }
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
                _loadingMessage.value = if (room.isTvT) {
                    "Stake locked & passage verified ✓ Waiting for all players…"
                } else {
                    "Passage verified ✓ Waiting for countdown…"
                }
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

    fun pushLocalProgress(
        foundCount: Int,
        totalWords: Int,
        accuracyPct: Int,
        hintsUsed: Int,
        elapsedSeconds: Int,
        finished: Boolean,
        forfeited: Boolean = false
    ) {
        val room = _activeRoom.value ?: return
        val uid = currentUid ?: return
        val targetWords = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount
        val diffLevel = room.passage?.difficultyLevel ?: _roomConfig.value.difficultyLevel
        val score = MultiplayerScoring.calculatePlayerPoints(
            targetWordCount = targetWords,
            difficultyLevel = diffLevel,
            foundWords = foundCount,
            totalTargetWords = totalWords.coerceAtLeast(1),
            accuracyPct = accuracyPct,
            hintsUsed = hintsUsed
        )
        lastMyScore = score
        lastMyFound = foundCount
        lastMyTotal = totalWords
        lastMyAccuracy = accuracyPct
        lastMyHints = hintsUsed
        lastMyElapsed = elapsedSeconds
        refreshLiveHud(room, _activeRoomPlayers.value)

        scope.launch {
            repository.updatePlayerProgress(
                roomId = room.roomId,
                uid = uid,
                foundCount = foundCount,
                totalWords = totalWords,
                score = score,
                accuracyPct = accuracyPct,
                hintsUsed = hintsUsed,
                elapsedSeconds = elapsedSeconds,
                finished = finished,
                forfeited = forfeited
            )
            if (finished || forfeited) {
                onMatchFinishedCleanup()
                _navigationEvent.value = ROUTE_MP_RESULT
                evaluateAndSettleIfReady(room, _activeRoomPlayers.value, forceLocalFinished = true, localForfeited = forfeited)
            }
        }
    }

    fun forfeitActiveMatch() {
        pushLocalProgress(
            foundCount = lastMyFound,
            totalWords = lastMyTotal,
            accuracyPct = lastMyAccuracy,
            hintsUsed = lastMyHints,
            elapsedSeconds = lastMyElapsed,
            finished = true,
            forfeited = true
        )
    }

    fun leaveOrCancelRoom() {
        val room = _activeRoom.value
        val uid = currentUid
        if (room != null && uid != null) {
            if (room.status == MultiplayerRoomStatus.LOBBY || room.status == MultiplayerRoomStatus.LOADING) {
                scope.launch {
                    refundLockedStakeIfNeeded(room)
                    repository.cancelRoom(room.roomId, room.roomCode, isHost = room.hostUid == uid)
                }
            } else if (room.status == MultiplayerRoomStatus.IN_PROGRESS) {
                forfeitActiveMatch()
                return
            }
        }
        detachRoomListeners(clearResult = true)
    }

    fun requestRematch(myUsername: String, myDisplayName: String) {
        val prevRoom = _activeRoom.value
        val prevStake = prevRoom?.stakeCoins ?: _roomConfig.value.stakeCoins
        val wasTvT = prevRoom?.isTvT == true || _roomConfig.value.isTvT
        val opponent = lastOpponentForRematch
        detachRoomListeners(clearResult = true)
        if (wasTvT && com.example.domain.model.MultiplayerSpec.isValidTvTStake(prevStake)) {
            create2v2Room(prevStake, myUsername, myDisplayName)
        } else {
            create1v1Room(
                hostUsername = myUsername,
                hostDisplayName = myDisplayName,
                autoInviteFriend = opponent
            )
        }
    }

    fun exitResultsToOnline() {
        detachRoomListeners(clearResult = true)
    }

    private fun attachToRoom(roomId: String, initialRoom: MultiplayerRoomDoc? = null) {
        detachRoomListeners(clearResult = true)
        _activeRoom.value = initialRoom
        _errorMessage.value = null
        _loadingMessage.value = null

        roomJob = scope.launch {
            repository.observeRoom(roomId)
                .catch { err ->
                    _errorMessage.value = err.localizedMessage ?: "Lost connection to duel room."
                }
                .collect { room ->
                    if (room == null) return@collect
                    _activeRoom.value = room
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
                startHeartbeatMonitorIfNeeded(room)
                refreshLiveHud(room, players)
            }
            MultiplayerRoomStatus.COMPLETED -> {
                heartbeatJob?.cancel()
                countdownJob?.cancel()
                _countdownSeconds.value = null
                evaluateAndSettleIfReady(room, players, forceLocalFinished = false, localForfeited = false)
            }
            MultiplayerRoomStatus.CANCELLED -> {
                heartbeatJob?.cancel()
                countdownJob?.cancel()
                _countdownSeconds.value = null
                _loadingMessage.value = null
                scope.launch { refundLockedStakeIfNeeded(room) }
                val meLocked = room.roomId in lockedStakeRoomIds ||
                    players.firstOrNull { it.uid == uid }?.stakeLocked == true
                if (launchedMatchRoomId == null && _resultSummary.value == null) {
                    _errorMessage.value = if (room.isTvT && meLocked) {
                        "Match cancelled — your ${room.stakeCoins} Coins stake has been refunded."
                    } else {
                        "This room was cancelled."
                    }
                }
            }
        }
    }

    private fun handlePlayersUpdate(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        val opponent = players.firstOrNull { it.uid != uid }
        if (opponent != null) {
            lastOpponentForRematch = UsernameSearchResult(
                uid = opponent.uid,
                username = opponent.username,
                displayName = opponent.displayName
            )
        }
        if (room.status == MultiplayerRoomStatus.LOADING) {
            maybeHostStartCountdown(room, players)
        }
        if (room.status == MultiplayerRoomStatus.CANCELLED) {
            scope.launch { refundLockedStakeIfNeeded(room) }
        }
        if (room.status == MultiplayerRoomStatus.IN_PROGRESS || room.status == MultiplayerRoomStatus.COMPLETED) {
            refreshLiveHud(room, players)
            evaluateAndSettleIfReady(room, players, forceLocalFinished = false, localForfeited = false)
        }
    }

    private fun maybeHostStartCountdown(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        if (room.hostUid != uid || room.status != MultiplayerRoomStatus.LOADING) return
        if (players.size < room.requiredPlayers) return
        val allReady = players.all { p ->
            p.ready && p.passageHashVerified && (!room.isTvT || p.stakeLocked)
        }
        if (allReady) {
            scope.launch {
                repository.startCountdown(
                    roomId = room.roomId,
                    roomCode = room.roomCode,
                    isHost = true,
                    targetWordCount = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount
                )
            }
        }
    }

    private fun startCountdownBarrierIfNeeded(room: MultiplayerRoomDoc) {
        if (countdownRoomId == room.roomId) return
        val passage = builtPassage ?: return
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
            lastMyScore = 0
            lastMyFound = 0
            lastMyTotal = passage.session.targetWords.size
            lastMyAccuracy = 100
            lastMyHints = 0
            lastMyElapsed = 0
            launchMatchIfNeeded(room)
            startHeartbeatMonitorIfNeeded(room)
        }
    }

    private fun launchMatchIfNeeded(room: MultiplayerRoomDoc) {
        if (launchedMatchRoomId == room.roomId) return
        val passage = builtPassage ?: return
        launchedMatchRoomId = room.roomId
        matchStartedAtMs = System.currentTimeMillis()
        refreshLiveHud(room, _activeRoomPlayers.value)
        onStartMatchSession(passage.session)
        _navigationEvent.value = ROUTE_GAME
    }

    private fun startHeartbeatMonitorIfNeeded(room: MultiplayerRoomDoc) {
        if (heartbeatJob?.isActive == true) return
        val uid = currentUid ?: return
        heartbeatJob = scope.launch {
            var lastHeartbeatSentMs = 0L
            while (true) {
                val currentRoom = _activeRoom.value ?: break
                if (currentRoom.status != MultiplayerRoomStatus.IN_PROGRESS) break
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastHeartbeatSentMs >= MultiplayerConstants.HEARTBEAT_INTERVAL_MS) {
                    lastHeartbeatSentMs = nowMs
                    repository.sendHeartbeat(currentRoom.roomId, uid)
                }
                val players = _activeRoomPlayers.value
                refreshLiveHud(currentRoom, players)

                // Check enemy disconnect grace timeout (90s)
                val myTeam = currentRoom.teamOf(uid)
                val enemies = players.filter { currentRoom.teamOf(it.uid) != myTeam }
                val allEnemiesAbandoned = enemies.isNotEmpty() && enemies.all { opp ->
                    opp.forfeited || (
                        !opp.finished &&
                            opp.lastHeartbeatMs > 0L &&
                            matchStartedAtMs > 0L &&
                            nowMs - matchStartedAtMs > MultiplayerConstants.RECONNECT_FORFEIT_THRESHOLD_MS &&
                            nowMs - opp.lastHeartbeatMs > MultiplayerConstants.RECONNECT_FORFEIT_THRESHOLD_MS
                        )
                }
                if (allEnemiesAbandoned) {
                    if (currentRoom.roomId !in settledRoomIds) {
                        val settled = repository.settleRoom(
                            roomId = currentRoom.roomId,
                            roomCode = currentRoom.roomCode,
                            isHost = currentRoom.hostUid == uid,
                            winnerTeam = myTeam
                        )
                        if (settled.isSuccess) {
                            settledRoomIds.add(currentRoom.roomId)
                            val completedRoom = currentRoom.copy(
                                status = MultiplayerRoomStatus.COMPLETED,
                                winnerTeam = myTeam
                            )
                            onMatchFinishedCleanup()
                            evaluateAndSettleIfReady(
                                completedRoom,
                                players,
                                forceLocalFinished = true,
                                localForfeited = false
                            )
                            _navigationEvent.value = ROUTE_MP_RESULT
                            break
                        }
                    } else {
                        break
                    }
                }
                delay(2_000L)
            }
        }
    }

    private fun refreshLiveHud(room: MultiplayerRoomDoc, players: List<MultiplayerPlayerDoc>) {
        val uid = currentUid ?: return
        val myTeam = room.teamOf(uid)
        val opp = players.firstOrNull { room.teamOf(it.uid) != myTeam }
        val teammate = players.firstOrNull { it.uid != uid && room.teamOf(it.uid) == myTeam }
        val nowMs = System.currentTimeMillis()
        val oppStale = players.any { p ->
            room.teamOf(p.uid) != myTeam && !p.finished && !p.forfeited &&
                p.lastHeartbeatMs > 0L &&
                (nowMs - p.lastHeartbeatMs) > MultiplayerConstants.RECONNECT_BANNER_THRESHOLD_MS
        }
        val mateStale = teammate != null && !teammate.finished && !teammate.forfeited &&
            teammate.lastHeartbeatMs > 0L &&
            (nowMs - teammate.lastHeartbeatMs) > MultiplayerConstants.RECONNECT_BANNER_THRESHOLD_MS

        val teamAScore = players.filter { room.teamOf(it.uid) == "A" }
            .sumOf { if (it.uid == uid) lastMyScore else it.score }
        val teamBScore = players.filter { room.teamOf(it.uid) == "B" }
            .sumOf { if (it.uid == uid) lastMyScore else it.score }

        val remainingSec = if (room.endsAtMs > 0L) {
            ((room.endsAtMs - nowMs) / 1_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }
        _liveHud.value = MultiplayerLiveHudState(
            roomId = room.roomId,
            roomCode = room.roomCode,
            targetWordCount = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount,
            difficultyLevel = room.passage?.difficultyLevel ?: _roomConfig.value.difficultyLevel,
            myScore = lastMyScore,
            myFound = lastMyFound,
            myTotal = lastMyTotal,
            opponentName = opp?.let { "@${it.username}" } ?: "Opponent",
            opponentScore = opp?.score ?: 0,
            opponentFound = opp?.foundCount ?: 0,
            opponentTotal = opp?.totalWords?.takeIf { it > 0 } ?: lastMyTotal,
            opponentReconnecting = oppStale,
            opponentForfeited = opp?.forfeited == true,
            opponentFinished = opp?.finished == true,
            remainingSeconds = remainingSec,
            isTvT = room.isTvT,
            stakeCoins = room.stakeCoins,
            myTeam = myTeam,
            teamAScore = teamAScore,
            teamBScore = teamBScore,
            teammateStatus = teammate?.let { "@${it.username}: ${it.foundCount}/${it.totalWords.takeIf { t -> t > 0 } ?: lastMyTotal} · ${it.score} pts" }.orEmpty(),
            teammateReconnecting = mateStale
        )
    }

    private fun evaluateAndSettleIfReady(
        room: MultiplayerRoomDoc,
        players: List<MultiplayerPlayerDoc>,
        forceLocalFinished: Boolean,
        localForfeited: Boolean
    ) {
        val uid = currentUid ?: return
        if (room.isTvT) {
            evaluateAndSettleTvT(room, players, forceLocalFinished, localForfeited)
            return
        }
        val meDoc = players.firstOrNull { it.uid == uid }
        val oppDoc = players.firstOrNull { it.uid != uid }
        val localFinished = forceLocalFinished || meDoc?.finished == true || localForfeited
        val oppFinished = oppDoc?.finished == true || oppDoc?.forfeited == true
        val roomCompleted = room.status == MultiplayerRoomStatus.COMPLETED

        if (!localFinished && !roomCompleted && !(oppDoc?.forfeited == true)) {
            return
        }

        val targetWords = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount
        val diffLevel = room.passage?.difficultyLevel ?: _roomConfig.value.difficultyLevel

        val myFound = if (forceLocalFinished) lastMyFound else (meDoc?.foundCount ?: lastMyFound)
        val myTotal = (if (forceLocalFinished) lastMyTotal else (meDoc?.totalWords ?: lastMyTotal)).coerceAtLeast(1)
        val myAcc = if (forceLocalFinished) lastMyAccuracy else (meDoc?.accuracyPct ?: lastMyAccuracy)
        val myHints = if (forceLocalFinished) lastMyHints else (meDoc?.hintsUsed ?: lastMyHints)
        val myElapsed = if (forceLocalFinished) lastMyElapsed else (meDoc?.elapsedSeconds ?: lastMyElapsed)
        val myForfeit = localForfeited || meDoc?.forfeited == true

        val myBreakdown = MultiplayerScoring.calculateScoreBreakdown(
            targetWordCount = targetWords,
            difficultyLevel = diffLevel,
            foundWords = myFound,
            totalTargetWords = myTotal,
            accuracyPct = myAcc,
            hintsUsed = myHints
        )
        val myEval = MultiplayerScoring.evaluatePlayer(
            MultiplayerPlayerScoreInput(
                uid = uid,
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                foundWords = myFound,
                totalTargetWords = myTotal,
                accuracyPct = myAcc,
                hintsUsed = myHints,
                elapsedSeconds = myElapsed
            ),
            forfeited = myForfeit
        )
        val myCard = MultiplayerPlayerResultCard(
            uid = uid,
            displayName = meDoc?.displayName ?: "You",
            username = meDoc?.username ?: "",
            isMe = true,
            team = room.teamOf(uid),
            foundWords = myFound,
            totalWords = myTotal,
            accuracyPct = myAcc,
            hintsUsed = myHints,
            elapsedSeconds = myElapsed,
            forfeited = myForfeit,
            breakdown = myBreakdown
        )

        val oppCard = oppDoc?.let { opp ->
            val oppBreakdown = MultiplayerScoring.calculateScoreBreakdown(
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                foundWords = opp.foundCount,
                totalTargetWords = opp.totalWords.coerceAtLeast(myTotal),
                accuracyPct = opp.accuracyPct,
                hintsUsed = opp.hintsUsed
            )
            MultiplayerPlayerResultCard(
                uid = opp.uid,
                displayName = opp.displayName,
                username = opp.username,
                isMe = false,
                team = room.teamOf(opp.uid),
                foundWords = opp.foundCount,
                totalWords = opp.totalWords.coerceAtLeast(myTotal),
                accuracyPct = opp.accuracyPct,
                hintsUsed = opp.hintsUsed,
                elapsedSeconds = opp.elapsedSeconds,
                forfeited = opp.forfeited,
                breakdown = oppBreakdown
            )
        }

        val waitingForOpponent = !roomCompleted && !oppFinished && !myForfeit && !(oppDoc?.forfeited == true)
        if (waitingForOpponent) {
            _resultSummary.value = MultiplayerMatchResultSummary(
                roomId = room.roomId,
                roomCode = room.roomCode,
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                winnerLabel = "Waiting for ${oppDoc?.let { "@${it.username}" } ?: "opponent"}…",
                iWon = false,
                isDraw = false,
                tieBreakReason = "",
                me = myCard,
                opponent = oppCard,
                winnerCoinsAwarded = 0,
                waitingForOpponent = true,
                dailyRewardsRemaining = 0
            )
            return
        }

        val oppEval = oppDoc?.let { opp ->
            MultiplayerScoring.evaluatePlayer(
                MultiplayerPlayerScoreInput(
                    uid = opp.uid,
                    targetWordCount = targetWords,
                    difficultyLevel = diffLevel,
                    foundWords = opp.foundCount,
                    totalTargetWords = opp.totalWords.coerceAtLeast(myTotal),
                    accuracyPct = opp.accuracyPct,
                    hintsUsed = opp.hintsUsed,
                    elapsedSeconds = opp.elapsedSeconds
                ),
                forfeited = opp.forfeited
            )
        }

        val (iWon, isDraw, reason) = if (oppEval != null) {
            val outcome = MultiplayerScoring.resolveDuelOutcome(myEval, oppEval)
            val tieReason = when {
                myEval.forfeited != oppEval.forfeited -> if (myEval.forfeited) "You forfeited" else "Opponent forfeited"
                myEval.finalPoints != oppEval.finalPoints -> "Higher total points"
                myEval.accuracyPct != oppEval.accuracyPct -> "Accuracy tie-breaker"
                myEval.hintsUsed != oppEval.hintsUsed -> "Fewer hints tie-breaker"
                myEval.elapsedSeconds != oppEval.elapsedSeconds -> "Faster time tie-breaker"
                else -> "Exact draw"
            }
            Triple(
                outcome == MultiplayerMatchWinner.SIDE_A,
                outcome == MultiplayerMatchWinner.DRAW,
                tieReason
            )
        } else {
            val myTeam = room.teamOf(uid)
            val winTeam = room.winnerTeam
            Triple(winTeam == myTeam, winTeam == "DRAW" || winTeam == null, if (winTeam == myTeam) "Opponent disconnected" else "Match settled")
        }

        val winnerTeam = when {
            isDraw -> "DRAW"
            iWon -> room.teamOf(uid)
            else -> if (room.teamOf(uid) == "A") "B" else "A"
        }

        if (!roomCompleted && room.roomId !in settledRoomIds) {
            settledRoomIds.add(room.roomId)
            scope.launch {
                repository.settleRoom(
                    roomId = room.roomId,
                    roomCode = room.roomCode,
                    isHost = room.hostUid == uid,
                    winnerTeam = winnerTeam
                )
            }
        }

        val winnerLabel = when {
            isDraw -> "It's a Draw!"
            iWon -> "Victory!"
            else -> "${oppDoc?.let { "@${it.username}" } ?: "Opponent"} Wins"
        }

        val qualifiesForBonus = iWon && !myForfeit && oppDoc != null && myFound > 0
        scope.launch {
            val dateKey = todayDateKey()
            var coinsAwarded = 0
            val alreadyRewarded = room.roomId in rewardedRoomIds
            val usedToday = prefsRepository.getDailyFreeDuelRewardsCount(dateKey)
            val remaining = if (qualifiesForBonus && !alreadyRewarded) {
                val candidate = MultiplayerScoring.freeDuelWinnerCoins(
                    targetWordCount = targetWords,
                    rewardedTodayCount = usedToday,
                    qualifiesForReward = true
                )
                rewardedRoomIds.add(room.roomId)
                if (candidate > 0) {
                    coinsAwarded = candidate
                    val rem = prefsRepository.recordFreeDuelReward(dateKey, candidate)
                    onCloudSyncNeeded()
                    rem
                } else {
                    (com.example.domain.model.MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY - usedToday).coerceAtLeast(0)
                }
            } else {
                (com.example.domain.model.MultiplayerSpec.MAX_REWARDED_FREE_DUELS_PER_DAY - usedToday).coerceAtLeast(0)
            }

            _resultSummary.value = MultiplayerMatchResultSummary(
                roomId = room.roomId,
                roomCode = room.roomCode,
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                winnerLabel = winnerLabel,
                iWon = iWon,
                isDraw = isDraw,
                tieBreakReason = reason,
                me = myCard,
                opponent = oppCard,
                winnerCoinsAwarded = coinsAwarded,
                waitingForOpponent = false,
                dailyRewardsRemaining = remaining
            )
            _liveHud.value = null
            if (_navigationEvent.value == null && launchedMatchRoomId == room.roomId) {
                _navigationEvent.value = ROUTE_MP_RESULT
            }
        }
    }

    private fun evaluateAndSettleTvT(
        room: MultiplayerRoomDoc,
        players: List<MultiplayerPlayerDoc>,
        forceLocalFinished: Boolean,
        localForfeited: Boolean
    ) {
        val uid = currentUid ?: return
        val myTeam = room.teamOf(uid)
        val meDoc = players.firstOrNull { it.uid == uid }
        val localFinished = forceLocalFinished || meDoc?.finished == true || localForfeited
        val roomCompleted = room.status == MultiplayerRoomStatus.COMPLETED
        val allFinished = players.size >= 4 && players.all { it.finished || it.forfeited }

        val targetWords = room.passage?.targetWordCount ?: _roomConfig.value.targetWordCount
        val diffLevel = room.passage?.difficultyLevel ?: _roomConfig.value.difficultyLevel

        val evals = mutableListOf<Pair<String, MultiplayerPlayerResult>>()
        val cards = mutableListOf<MultiplayerPlayerResultCard>()

        players.forEach { p ->
            val isMe = p.uid == uid
            val found = if (isMe && forceLocalFinished) lastMyFound else p.foundCount
            val total = (if (isMe && forceLocalFinished) lastMyTotal else p.totalWords).coerceAtLeast(1)
            val acc = if (isMe && forceLocalFinished) lastMyAccuracy else p.accuracyPct
            val hints = if (isMe && forceLocalFinished) lastMyHints else p.hintsUsed
            val elapsed = if (isMe && forceLocalFinished) lastMyElapsed else p.elapsedSeconds
            val forfeit = (isMe && localForfeited) || p.forfeited
            val team = room.teamOf(p.uid)
            val breakdown = MultiplayerScoring.calculateScoreBreakdown(
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                foundWords = found,
                totalTargetWords = total,
                accuracyPct = acc,
                hintsUsed = hints
            )
            val eval = MultiplayerScoring.evaluatePlayer(
                MultiplayerPlayerScoreInput(
                    uid = p.uid,
                    targetWordCount = targetWords,
                    difficultyLevel = diffLevel,
                    foundWords = found,
                    totalTargetWords = total,
                    accuracyPct = acc,
                    hintsUsed = hints,
                    elapsedSeconds = elapsed
                ),
                forfeited = forfeit
            )
            evals.add(team to eval)
            cards.add(
                MultiplayerPlayerResultCard(
                    uid = p.uid,
                    displayName = p.displayName,
                    username = p.username,
                    isMe = isMe,
                    team = team,
                    foundWords = found,
                    totalWords = total,
                    accuracyPct = acc,
                    hintsUsed = hints,
                    elapsedSeconds = elapsed,
                    forfeited = forfeit,
                    breakdown = breakdown
                )
            )
        }

        val myCard = cards.firstOrNull { it.isMe } ?: return
        val teamACards = cards.filter { it.team == "A" }
        val teamBCards = cards.filter { it.team == "B" }
        val teamAEvals = evals.filter { it.first == "A" }.map { it.second }
        val teamBEvals = evals.filter { it.first == "B" }.map { it.second }

        val teamAAllForfeited = teamAEvals.size >= 2 && teamAEvals.all { it.forfeited }
        val teamBAllForfeited = teamBEvals.size >= 2 && teamBEvals.all { it.forfeited }

        val waiting = !roomCompleted && !allFinished && !teamAAllForfeited && !teamBAllForfeited
        if (waiting && !localFinished) return

        val teamOutcome = MultiplayerScoring.resolveTeamOutcome(teamAEvals, teamBEvals)
        if (waiting) {
            val finishedCount = players.count { it.finished || it.forfeited }
            _resultSummary.value = MultiplayerMatchResultSummary(
                roomId = room.roomId,
                roomCode = room.roomCode,
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                winnerLabel = "Waiting for teammates & opponents ($finishedCount/4)…",
                iWon = false,
                isDraw = false,
                tieBreakReason = "",
                me = myCard,
                opponent = teamBCards.firstOrNull() ?: teamACards.firstOrNull { !it.isMe },
                winnerCoinsAwarded = 0,
                waitingForOpponent = true,
                dailyRewardsRemaining = 0,
                isTvT = true,
                stakeCoins = room.stakeCoins,
                rakePercent = room.rakePercent,
                teamASummary = teamOutcome.teamA,
                teamBSummary = teamOutcome.teamB,
                teamAPlayers = teamACards,
                teamBPlayers = teamBCards
            )
            return
        }

        val winningTeam = when (teamOutcome.winner) {
            MultiplayerMatchWinner.SIDE_A -> "A"
            MultiplayerMatchWinner.SIDE_B -> "B"
            MultiplayerMatchWinner.DRAW -> "DRAW"
        }
        val isDraw = winningTeam == "DRAW"
        val iWon = !isDraw && winningTeam == myTeam
        val payout = MultiplayerScoring.calculateTvTPayout(
            stakePerPlayer = room.stakeCoins,
            playerCount = 4,
            winnersCount = 2,
            isDrawOrCancelled = isDraw
        )

        if (!roomCompleted && room.roomId !in settledRoomIds) {
            settledRoomIds.add(room.roomId)
            scope.launch {
                repository.settleRoom(
                    roomId = room.roomId,
                    roomCode = room.roomCode,
                    isHost = room.hostUid == uid,
                    winnerTeam = winningTeam
                )
            }
        }

        val reasonText = when (teamOutcome.reason) {
            "forfeit" -> "Winning by forfeit"
            "points" -> "Higher combined team points"
            "accuracy_tiebreak" -> "Combined accuracy tie-breaker"
            "hints_tiebreak" -> "Fewer team hints tie-breaker"
            "speed_tiebreak" -> "Faster team finish tie-breaker"
            else -> "Exact draw — full stake refunded"
        }

        val netDelta = when {
            isDraw -> 0
            iWon -> payout.payoutPerWinner - room.stakeCoins
            else -> -room.stakeCoins
        }

        scope.launch {
            val alreadySettled = room.roomId in settledStakeRoomIds || meDoc?.stakeSettled == true
            if (alreadySettled) {
                settledStakeRoomIds.add(room.roomId)
            } else if (settlingStakeRoomIds.add(room.roomId)) {
                try {
                    when {
                        isDraw -> {
                            val res = repository.recordStakeLedgerIdempotent(
                                roomId = room.roomId,
                                txType = "REFUND",
                                amountCoins = payout.refundPerPlayer,
                                markPlayerSettled = true
                            )
                            res.onSuccess { createdNew ->
                                settledStakeRoomIds.add(room.roomId)
                                if (createdNew && payout.refundPerPlayer > 0) {
                                    prefsRepository.creditCoins(payout.refundPerPlayer)
                                    onCloudSyncNeeded()
                                }
                            }
                        }
                        iWon -> {
                            val res = repository.recordStakeLedgerIdempotent(
                                roomId = room.roomId,
                                txType = "PAYOUT",
                                amountCoins = payout.payoutPerWinner,
                                markPlayerSettled = true
                            )
                            res.onSuccess { createdNew ->
                                settledStakeRoomIds.add(room.roomId)
                                if (createdNew && payout.payoutPerWinner > 0) {
                                    prefsRepository.creditCoins(payout.payoutPerWinner)
                                    onCloudSyncNeeded()
                                }
                            }
                        }
                        else -> {
                            val res = repository.markPlayerStakeSettled(room.roomId, uid)
                            if (res.isSuccess) {
                                settledStakeRoomIds.add(room.roomId)
                            }
                        }
                    }
                } finally {
                    settlingStakeRoomIds.remove(room.roomId)
                }
            }

            val winnerLabel = when {
                isDraw -> "Draw! Stakes Refunded"
                iWon -> "Team $myTeam Wins!"
                else -> "Team $winningTeam Wins"
            }

            _resultSummary.value = MultiplayerMatchResultSummary(
                roomId = room.roomId,
                roomCode = room.roomCode,
                targetWordCount = targetWords,
                difficultyLevel = diffLevel,
                winnerLabel = winnerLabel,
                iWon = iWon,
                isDraw = isDraw,
                tieBreakReason = reasonText,
                me = myCard,
                opponent = null,
                winnerCoinsAwarded = 0,
                waitingForOpponent = false,
                dailyRewardsRemaining = 0,
                isTvT = true,
                stakeCoins = room.stakeCoins,
                rakePercent = room.rakePercent,
                netCoinDelta = netDelta,
                tvtPayout = payout,
                teamASummary = teamOutcome.teamA,
                teamBSummary = teamOutcome.teamB,
                teamAPlayers = teamACards,
                teamBPlayers = teamBCards
            )
            _liveHud.value = null
            if (_navigationEvent.value == null && launchedMatchRoomId == room.roomId) {
                _navigationEvent.value = ROUTE_MP_RESULT
            }
        }
    }

    private fun detachRoomListeners(clearResult: Boolean) {
        roomJob?.cancel()
        playersJob?.cancel()
        countdownJob?.cancel()
        heartbeatJob?.cancel()
        roomJob = null
        playersJob = null
        countdownJob = null
        heartbeatJob = null
        builtPassage = null
        loadedPassageHash = null
        loadingGuestPassage = false
        launchedMatchRoomId = null
        countdownRoomId = null
        matchStartedAtMs = 0L
        _activeRoom.value = null
        _activeRoomPlayers.value = emptyList()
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
        detachRoomListeners(clearResult = true)
    }

    companion object {
        val availablePacks = MultiplayerPackCatalog.options
    }
}
