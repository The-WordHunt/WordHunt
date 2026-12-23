package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CdnStateStore
import com.example.data.local.LexiHuntDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.SavedHuntSnapshot
import com.example.data.local.SavedHuntStore
import com.example.data.local.SavedHuntSummary
import com.example.data.local.SavedLevelSnapshot
import com.example.data.local.SavedLevelSummary
import com.example.data.local.UnfinishedLevelStore
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.remote.firebase.AuthRepository
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.CloudSyncRepository
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerLiveHudState
import com.example.data.remote.firebase.MultiplayerMatchResultSummary
import com.example.data.remote.firebase.MultiplayerPlayerDoc
import com.example.data.remote.firebase.MultiplayerRepository
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.MultiplayerRoomDoc
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.data.repository.PassageRepository
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.MergeAction
import com.example.domain.engine.HuntNewsCatalog
import com.example.domain.engine.HuntNewsTopic
import com.example.domain.engine.HuntRewardBreakdown
import com.example.domain.engine.HuntTopic
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.engine.TextCleaner
import com.example.domain.model.GameMode
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetDisplayMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class GameUiState(
    val session: PuzzleSession? = null,
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val mistakes: Int = 0,
    val hintsUsed: Int = 0,
    val revealerCount: Int = 0,
    val shrinkCount: Int = 0,
    val peakShrinkPct: Int = 0,
    val activeHintZones: Map<String, Set<String>> = emptyMap(),
    val wrongTokenId: String? = null,
    val lastFoundWord: String? = null,
    val elapsedSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val statusBanner: String? = null,
    val isPureRead: Boolean = false,
    val diamondsEarned: Int = 0,
    val isReplayReward: Boolean = false,
    val unlockedNextLevel: Boolean = false,
    val unlockedNewBatch: Boolean = false,
    val completionAccuracyPct: Int = 100,
    val coinsEarned: Int = 0,
    val activeHuntTopicKey: String? = null,
    val activeHuntHiddenTier: Int = HuntAdaptiveEngine.DEFAULT_HIDDEN_TIER,
    val activeHuntMood: HuntMood = HuntMood.AUTO,
    val activeSavedHuntId: String? = null,
    val lastHuntRewardBreakdown: HuntRewardBreakdown? = null,
    val lastHuntMasteryBadge: HuntMasteryBadge? = null,
    val lastLevelStarsEarned: Int = 0,
    val lastLevelMasteryDiamonds: Int = 0,
    val lastLevelCappedByRevealer: Boolean = false
) {
    val activeHintTokenIds: Set<String>
        get() = if (activeHintZones.isEmpty()) emptySet() else activeHintZones.values.flatten().toSet()

    val hasActiveHint: Boolean
        get() = activeHintZones.isNotEmpty()

    val revealerUsed: Boolean
        get() = revealerCount > 0

    val nonRevealerAssistsUsed: Int
        get() = (hintsUsed - revealerCount).coerceAtLeast(0)
}

data class LoadingUiState(
    val isLoading: Boolean = false,
    val statusText: String = "Preparing edition..."
)

class LexiHuntViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LexiHuntDatabase.getInstance(application)
    private val cdnStateStore = CdnStateStore(application)
    private val cdnPackManager = CdnPackManager(
        context = application,
        cdnStateStore = cdnStateStore
    )
    private val passageRepository = PassageRepository(
        context = application,
        cacheDao = database.passageCacheDao(),
        wordMeaningCacheDao = database.wordMeaningCacheDao(),
        cdnPackManager = cdnPackManager
    )
    private val prefsRepository = PreferencesRepository(application)
    private val unfinishedLevelStore = UnfinishedLevelStore(application)
    private val savedHuntStore = SavedHuntStore(application)
    private val authRepository = AuthRepository()
    private val cloudSyncRepository = CloudSyncRepository(application)
    private val multiplayerRepository = MultiplayerRepository(application)

    private val multiplayerCoordinator = MultiplayerCoordinator(
        scope = viewModelScope,
        repository = multiplayerRepository,
        cdnPackManager = cdnPackManager,
        prefsRepository = prefsRepository,
        todayDateKey = { todayDateKey() },
        isOnline = { isOnline() },
        onStartMatchSession = { session ->
            activateSession(
                session = session,
                statusBanner = null
            )
        },
        onMatchFinishedCleanup = {
            timerJob?.cancel()
            _gameState.update { it.copy(isCompleted = true) }
        },
        onCloudSyncNeeded = { scheduleBackgroundCloudPush() }
    )

    val mpPendingInvites: StateFlow<List<MultiplayerInviteDoc>> = multiplayerCoordinator.pendingInvites
    val mpActiveRoom: StateFlow<MultiplayerRoomDoc?> = multiplayerCoordinator.activeRoom
    val mpActiveRoomPlayers: StateFlow<List<MultiplayerPlayerDoc>> = multiplayerCoordinator.activeRoomPlayers
    val mpRoomConfig: StateFlow<MultiplayerRoomConfig> = multiplayerCoordinator.roomConfig
    val mpLoadingMessage: StateFlow<String?> = multiplayerCoordinator.loadingMessage
    val mpErrorMessage: StateFlow<String?> = multiplayerCoordinator.errorMessage
    val mpCountdownSeconds: StateFlow<Int?> = multiplayerCoordinator.countdownSeconds
    val mpLiveHud: StateFlow<MultiplayerLiveHudState?> = multiplayerCoordinator.liveHud
    val mpResultSummary: StateFlow<MultiplayerMatchResultSummary?> = multiplayerCoordinator.resultSummary
    val mpIsBusy: StateFlow<Boolean> = multiplayerCoordinator.isBusy
    val mpInviteFeedback: StateFlow<String?> = multiplayerCoordinator.inviteFeedback
    val mpNavigationEvent: StateFlow<String?> = multiplayerCoordinator.navigationEvent

    val authUser: StateFlow<AuthUser?> = authRepository.currentUser

    private val _cloudSyncState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.SignedOut)
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    val readingPreferences: StateFlow<ReadingPreferences> = prefsRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReadingPreferences()
        )

    val curatedPassages: List<PassageDocument> = passageRepository.getCuratedPassages()

    fun isOnline(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _loadingState = MutableStateFlow(LoadingUiState())
    val loadingState: StateFlow<LoadingUiState> = _loadingState.asStateFlow()

    private val _wordMeaningState = MutableStateFlow<WordMeaningState?>(null)
    val wordMeaningState: StateFlow<WordMeaningState?> = _wordMeaningState.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _shopFeedbackMessage = MutableStateFlow<String?>(null)
    val shopFeedbackMessage: StateFlow<String?> = _shopFeedbackMessage.asStateFlow()

    private val _isSyncingNewsPacks = MutableStateFlow(false)
    val isSyncingNewsPacks: StateFlow<Boolean> = _isSyncingNewsPacks.asStateFlow()

    private val _savedHuntSummaries = MutableStateFlow<List<SavedHuntSummary>>(emptyList())
    val savedHuntSummaries: StateFlow<List<SavedHuntSummary>> = _savedHuntSummaries.asStateFlow()

    private val _friendSearchResults = MutableStateFlow<List<UsernameSearchResult>>(emptyList())
    val friendSearchResults: StateFlow<List<UsernameSearchResult>> = _friendSearchResults.asStateFlow()

    private val _isSearchingFriends = MutableStateFlow(false)
    val isSearchingFriends: StateFlow<Boolean> = _isSearchingFriends.asStateFlow()

    private val _friendSearchError = MutableStateFlow<String?>(null)
    val friendSearchError: StateFlow<String?> = _friendSearchError.asStateFlow()

    private var isProcessingPaidAction = false

    private enum class PlayKind { LEVELS, HUNT, TOPIC, NEWS_TOPIC, DEEP_READ, LOREM, DAILY }

    private var timerJob: Job? = null
    private var wrongFlashJob: Job? = null
    private var meaningLookupJob: Job? = null
    private var newsPrewarmJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var friendSearchJob: Job? = null
    private var lastSyncedUid: String? = null
    private var lastPlayKind: PlayKind = PlayKind.HUNT
    private var lastSelectedTopic: HuntTopic = HuntTopicsCatalog.all.first()
    private var lastSelectedNewsTopic: HuntNewsTopic = HuntNewsCatalog.all.first()
    private var activeCampaignLevel: Int = 1
    private var wordSwarmAttemptCount: Int = 0
    private var activeHuntAttemptKey: String? = null

    init {
        viewModelScope.launch {
            runCatching { prefsRepository.ensureWelcomeCoinsInitialized() }
            refreshSavedHunts()
        }
        viewModelScope.launch {
            authRepository.currentUser.collect { user ->
                multiplayerCoordinator.onAuthChanged(user)
                if (user == null) {
                    lastSyncedUid = null
                    _cloudSyncState.value = CloudSyncUiState.SignedOut
                } else if (lastSyncedUid != user.uid) {
                    lastSyncedUid = user.uid
                    val cachedName = runCatching { prefsRepository.getCachedUsername() }.getOrDefault("")
                    val lastMs = runCatching { prefsRepository.getLastCloudSyncedMs() }.getOrDefault(0L)
                    _cloudSyncState.value = CloudSyncUiState.Synced(username = cachedName, lastSyncedMs = lastMs)
                    if (isOnline()) {
                        syncCloudNow(force = true)
                    }
                }
            }
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            // 1. Let initial UI frames settle smoothly before loading assets
            delay(350L)
            com.example.domain.engine.OfflineLexicon.ensureCoreLoaded(application)

            // 2. Yield briefly, then load CMUdict rhyme index on its own lock
            delay(450L)
            com.example.domain.engine.OfflineLexicon.ensureRhymeLoaded(application)

            // 3. Lastly check manifest and cache active/upcoming batch .json.gz to disk without RAM parsing
            delay(500L)
            runCatching {
                val manifest = cdnPackManager.refreshManifest(force = false)
                if (manifest != null) {
                    val currentLevel = runCatching {
                        prefsRepository.preferences.first().nextRecommendedCampaignLevel
                    }.getOrDefault(1)
                    if (currentLevel > LevelSpec.BATCH_SIZE) {
                        cdnPackManager.prewarmCampaignBatchFileOnly(currentLevel)
                    }
                    val posInBatch = (currentLevel - 1) % LevelSpec.BATCH_SIZE
                    val nextBatchStart = (((currentLevel - 1) / LevelSpec.BATCH_SIZE) + 1) * LevelSpec.BATCH_SIZE + 1
                    if (nextBatchStart <= LevelSpec.MAX_CAMPAIGN_LEVEL &&
                        (currentLevel <= LevelSpec.BATCH_SIZE || posInBatch >= 70)
                    ) {
                        cdnPackManager.prewarmCampaignBatchFileOnly(nextBatchStart)
                    }
                }
            }
        }
    }

    fun todayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun openNewsTopics(
        onOpen: () -> Unit,
        onNeedsInternetToday: (hasPreviousCache: Boolean) -> Unit
    ) {
        if (isOnline()) {
            onOpen()
            syncDailyNewsIfNeeded()
            return
        }
        viewModelScope.launch {
            val syncedToday = cdnPackManager.hasSyncedNewsToday(todayDateKey())
            if (syncedToday) {
                onOpen()
            } else {
                val hasPreviousCache = cdnPackManager.hasAnyCachedNewsPack()
                onNeedsInternetToday(hasPreviousCache)
            }
        }
    }

    fun syncDailyNewsIfNeeded() {
        if (!isOnline()) return
        if (newsPrewarmJob?.isActive == true) return
        newsPrewarmJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isSyncingNewsPacks.value = true
            try {
                runCatching {
                    cdnPackManager.prewarmAllNewsPacksFileOnly(todayDateKey())
                }
            } finally {
                _isSyncingNewsPacks.value = false
            }
        }
    }

    private fun yesterdayDateKey(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(System.currentTimeMillis() - 86_400_000L))
    }

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepository.setFontSize(sizeSp) }
    }

    fun setCustomLevel(level: Int) {
        viewModelScope.launch { prefsRepository.setCustomLevel(level) }
    }

    fun setHuntMood(mood: HuntMood) {
        viewModelScope.launch { prefsRepository.setHuntMood(mood) }
    }

    fun refreshSavedHunts() {
        viewModelScope.launch {
            _savedHuntSummaries.value = runCatching { savedHuntStore.loadAllSummaries() }
                .getOrDefault(emptyList())
        }
    }

    fun deleteSavedHunt(id: String) {
        viewModelScope.launch {
            savedHuntStore.delete(id)
            refreshSavedHunts()
        }
    }

    fun clearShopFeedback() {
        _shopFeedbackMessage.value = null
    }

    fun attemptSilentGoogleSignIn(context: Context) {
        if (!isOnline()) return
        authRepository.attemptAutoSignIn(
            context = context,
            scope = viewModelScope,
            onAuthSuccess = { syncCloudNow(force = true) },
            onUnauthenticated = {}
        )
    }

    fun signInWithGoogle(
        context: Context,
        onError: (String) -> Unit = {},
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (!isOnline()) {
            val msg = "Connect to the internet to sign in with Google."
            _cloudSyncState.value = CloudSyncUiState.Error(msg)
            onError(msg)
            onComplete(false)
            return
        }
        _cloudSyncState.value = CloudSyncUiState.Syncing("Signing in with Google...")
        authRepository.signInWithGoogle(
            context = context,
            scope = viewModelScope,
            onAuthSuccess = {
                syncCloudNow(force = true)
                onComplete(true)
            },
            onAuthError = { msg ->
                _cloudSyncState.value = CloudSyncUiState.Error(msg)
                onError(msg)
                onComplete(false)
            },
            onAuthCancelled = {
                if (authRepository.currentUser.value == null) {
                    _cloudSyncState.value = CloudSyncUiState.SignedOut
                }
                onComplete(false)
            }
        )
    }

    fun signOutGoogle(context: Context) {
        authRepository.signOut(
            context = context,
            scope = viewModelScope,
            onBeforeSignOut = {
                cloudSyncJob?.cancel()
                friendSearchJob?.cancel()
            },
            onSignOutComplete = {
                lastSyncedUid = null
                _friendSearchResults.value = emptyList()
                _friendSearchError.value = null
                _isSearchingFriends.value = false
                _cloudSyncState.value = CloudSyncUiState.SignedOut
            }
        )
    }

    fun syncCloudNow(force: Boolean = false) {
        val user = authRepository.currentUser.value ?: run {
            _cloudSyncState.value = CloudSyncUiState.SignedOut
            return
        }
        if (!isOnline()) {
            val currentName = (_cloudSyncState.value as? CloudSyncUiState.Synced)?.username.orEmpty()
            _cloudSyncState.value = CloudSyncUiState.Error("Offline — changes saved locally.", currentName)
            return
        }
        if (cloudSyncJob?.isActive == true && !force) return
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing("Syncing progress...")
            val local = runCatching { prefsRepository.getLocalSyncState() }.getOrElse { err ->
                _cloudSyncState.value = CloudSyncUiState.Error(err.localizedMessage ?: "Failed to read local progress.")
                return@launch
            }
            if (!force && !local.isDirty) {
                val lastMs = prefsRepository.getLastCloudSyncedMs()
                _cloudSyncState.value = CloudSyncUiState.Synced(
                    username = local.cachedUsername,
                    lastSyncedMs = lastMs
                )
                return@launch
            }

            val fetchResult = cloudSyncRepository.fetchCloudProfile(user.uid)
            val cloud = fetchResult.getOrElse { err ->
                _cloudSyncState.value = CloudSyncUiState.Error(
                    message = err.localizedMessage ?: "Cloud sync failed.",
                    username = local.cachedUsername
                )
                return@launch
            }

            val mergeOutcome = CloudSyncMerger.merge(
                uid = user.uid,
                local = local,
                cloud = cloud,
                displayName = user.displayName,
                photoUrl = user.photoUrl
            )

            if (mergeOutcome.hasSubstantialConflict && cloud != null) {
                _cloudSyncState.value = CloudSyncUiState.Conflict(
                    summary = mergeOutcome.conflictSummary.orEmpty(),
                    localSnapshot = CloudSyncMerger.fromLocal(user.uid, local, user.displayName, user.photoUrl),
                    cloudSnapshot = cloud,
                    mergedBase = mergeOutcome.merged
                )
                return@launch
            }

            val nowMs = System.currentTimeMillis()
            val shouldPush = mergeOutcome.action == MergeAction.PUSH_LOCAL ||
                mergeOutcome.action == MergeAction.MERGED ||
                local.isDirty

            if (mergeOutcome.action == MergeAction.RESTORE_CLOUD || mergeOutcome.action == MergeAction.MERGED) {
                prefsRepository.applyCloudSnapshot(mergeOutcome.merged, syncedAtMs = nowMs)
            }

            if (shouldPush) {
                val pushResult = cloudSyncRepository.pushCloudProfile(
                    uid = user.uid,
                    email = user.email,
                    snapshot = mergeOutcome.merged,
                    isNewDoc = cloud == null
                )
                if (pushResult.isFailure) {
                    _cloudSyncState.value = CloudSyncUiState.Error(
                        message = pushResult.exceptionOrNull()?.localizedMessage ?: "Failed to upload progress.",
                        username = mergeOutcome.merged.username
                    )
                    return@launch
                }
            }

            prefsRepository.markCloudSynced(nowMs, mergeOutcome.merged.username)
            _cloudSyncState.value = CloudSyncUiState.Synced(
                username = mergeOutcome.merged.username,
                lastSyncedMs = nowMs,
                restoredFromCloud = mergeOutcome.action == MergeAction.RESTORE_CLOUD
            )
        }
    }

    fun resolveCloudConflict(useCloud: Boolean) {
        val user = authRepository.currentUser.value ?: return
        val conflict = _cloudSyncState.value as? CloudSyncUiState.Conflict ?: return
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing("Applying selected balance...")
            val chosen = if (useCloud) {
                conflict.mergedBase.copy(
                    coins = conflict.cloudSnapshot.coins,
                    diamonds = conflict.cloudSnapshot.diamonds
                )
            } else {
                conflict.mergedBase.copy(
                    coins = conflict.localSnapshot.coins,
                    diamonds = conflict.localSnapshot.diamonds
                )
            }
            val nowMs = System.currentTimeMillis()
            prefsRepository.applyCloudSnapshot(chosen, syncedAtMs = nowMs)
            val pushResult = cloudSyncRepository.pushCloudProfile(
                uid = user.uid,
                email = user.email,
                snapshot = chosen,
                isNewDoc = false
            )
            if (pushResult.isSuccess) {
                prefsRepository.markCloudSynced(nowMs, chosen.username)
                _cloudSyncState.value = CloudSyncUiState.Synced(
                    username = chosen.username,
                    lastSyncedMs = nowMs,
                    restoredFromCloud = useCloud
                )
            } else {
                _cloudSyncState.value = CloudSyncUiState.Error(
                    message = pushResult.exceptionOrNull()?.localizedMessage ?: "Failed to save conflict choice.",
                    username = chosen.username
                )
            }
        }
    }

    fun claimUsername(
        rawUsername: String,
        onResult: (Result<String>) -> Unit
    ) {
        val user = authRepository.currentUser.value ?: run {
            onResult(Result.failure(IllegalStateException("Sign in with Google first.")))
            return
        }
        if (!isOnline()) {
            onResult(Result.failure(IllegalStateException("Internet required to claim a @username.")))
            return
        }
        viewModelScope.launch {
            val result = cloudSyncRepository.claimUsername(
                uid = user.uid,
                rawUsername = rawUsername,
                displayName = user.displayName,
                email = user.email
            )
            result.onSuccess { claimed ->
                prefsRepository.setCachedUsername(claimed)
                val lastMs = prefsRepository.getLastCloudSyncedMs()
                _cloudSyncState.value = CloudSyncUiState.Synced(
                    username = claimed,
                    lastSyncedMs = maxOf(lastMs, System.currentTimeMillis())
                )
            }
            onResult(result)
        }
    }

    fun searchFriendsByUsername(rawQuery: String) {
        val cleaned = CloudSyncMerger.normalizeUsername(rawQuery)
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
        friendSearchJob?.cancel()
        if (cleaned.length < 2) {
            _friendSearchResults.value = emptyList()
            _friendSearchError.value = if (cleaned.isNotEmpty()) "Type at least 2 characters to search." else null
            _isSearchingFriends.value = false
            return
        }
        if (authRepository.currentUser.value == null) {
            _friendSearchResults.value = emptyList()
            _friendSearchError.value = "Sign in with Google to search friends."
            _isSearchingFriends.value = false
            return
        }
        if (!isOnline()) {
            _friendSearchResults.value = emptyList()
            _friendSearchError.value = "Connect to the internet to search @usernames."
            _isSearchingFriends.value = false
            return
        }
        friendSearchJob = viewModelScope.launch {
            _isSearchingFriends.value = true
            _friendSearchError.value = null
            val result = cloudSyncRepository.searchUsernames(cleaned, maxResults = 10L)
            result.onSuccess { list ->
                _friendSearchResults.value = list
                _friendSearchError.value = null
            }.onFailure { err ->
                _friendSearchResults.value = emptyList()
                _friendSearchError.value = err.localizedMessage ?: "Couldn't search right now."
            }
            _isSearchingFriends.value = false
        }
    }

    fun clearFriendSearch() {
        friendSearchJob?.cancel()
        _friendSearchResults.value = emptyList()
        _friendSearchError.value = null
        _isSearchingFriends.value = false
    }

    private fun scheduleBackgroundCloudPush() {
        if (authRepository.currentUser.value == null || !isOnline()) return
        syncCloudNow(force = false)
    }

    fun purchaseEarlyBatchUnlock() {
        _shopFeedbackMessage.value =
            "Earn ${LevelStarRating.BATCH_UNLOCK_STARS_THRESHOLD}★ in the current batch to unlock the next 100 levels. Batch unlocks cannot be bought."
    }

    fun purchaseDiamonds(diamondCount: Int) {
        viewModelScope.launch {
            val outcome = prefsRepository.purchaseDiamonds(diamondCount)
            _shopFeedbackMessage.value = when {
                outcome.success ->
                    "Bought +${outcome.diamondsPurchased} 💎! Weekly exchange used (resets next week)."
                outcome.weeklyLimitReached ->
                    "Weekly limit reached (max 1 💎/week). Earn more via Pure Reads & Check-In!"
                else ->
                    "Not enough Coins to buy Diamonds."
            }
            if (outcome.success) scheduleBackgroundCloudPush()
        }
    }

    fun claimDailyFreeCoins() {
        viewModelScope.launch {
            val outcome = prefsRepository.claimDailyFreeCoins()
            _shopFeedbackMessage.value = if (outcome.success) {
                val diamondSuffix = if (outcome.diamondsAwarded > 0) {
                    " +${outcome.diamondsAwarded} 💎"
                } else {
                    ""
                }
                "Day ${outcome.streakDay}/7 claimed: +${outcome.coinsAwarded} Coins$diamondSuffix!"
            } else {
                val totalMinutes = ((outcome.remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                val hours = totalMinutes / 60L
                val mins = totalMinutes % 60L
                "Already claimed. Next check-in in ${hours}h ${mins}m."
            }
            if (outcome.success) scheduleBackgroundCloudPush()
        }
    }

    fun setTheme(theme: PassageTheme) {
        viewModelScope.launch { prefsRepository.setTheme(theme) }
    }

    fun setDisplayMode(mode: TargetDisplayMode) {
        viewModelScope.launch { prefsRepository.setDisplayMode(mode) }
    }

    fun openCampaignLevel(
        level: Int = readingPreferences.value.nextRecommendedCampaignLevel,
        onHasSavedProgress: (SavedLevelSummary) -> Unit,
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val savedSummary = unfinishedLevelStore.loadSummary(safeLevel)
            if (savedSummary != null && savedSummary.totalCount > 0 && savedSummary.foundCount < savedSummary.totalCount) {
                onHasSavedProgress(savedSummary)
            } else {
                playCampaignLevel(safeLevel, onReady)
            }
        }
    }

    fun resumeCampaignLevel(level: Int, onReady: () -> Unit) {
        viewModelScope.launch {
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Resuming Level $safeLevel..."
            )
            val snapshot = unfinishedLevelStore.load(safeLevel)
            if (snapshot == null) {
                playCampaignLevel(safeLevel, onReady)
                return@launch
            }
            activeCampaignLevel = safeLevel
            lastPlayKind = PlayKind.LEVELS
            meaningLookupJob?.cancel()
            _wordMeaningState.value = null
            _elapsedSeconds.value = snapshot.elapsedSeconds
            _gameState.value = GameUiState(
                session = snapshot.session,
                score = snapshot.score,
                streak = snapshot.streak,
                bestStreak = snapshot.bestStreak,
                mistakes = snapshot.mistakes,
                hintsUsed = snapshot.hintsUsed,
                revealerCount = snapshot.revealerCount,
                shrinkCount = snapshot.shrinkCount,
                peakShrinkPct = snapshot.peakShrinkPct,
                activeHintZones = snapshot.activeHintZones,
                elapsedSeconds = snapshot.elapsedSeconds,
                statusBanner = "Resumed Level $safeLevel."
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            startTimer()
            onReady()
        }
    }

    fun restartCampaignLevel(level: Int, onReady: () -> Unit) {
        viewModelScope.launch {
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            unfinishedLevelStore.clear(safeLevel)
            playCampaignLevel(safeLevel, onReady)
        }
    }

    fun saveActiveUnfinishedLevelIfNeeded() {
        val state = _gameState.value
        val session = state.session ?: return
        if (state.isCompleted || session.gameMode != GameMode.LEVELS) return
        val hasProgress = session.targetWords.any { it.found } ||
            state.hintsUsed > 0 ||
            state.shrinkCount > 0 ||
            state.mistakes > 0 ||
            _elapsedSeconds.value >= 5
        if (!hasProgress) return

        val snapshot = SavedLevelSnapshot(
            levelNumber = session.levelSpec.levelNumber,
            session = session,
            score = state.score,
            streak = state.streak,
            bestStreak = state.bestStreak,
            mistakes = state.mistakes,
            hintsUsed = state.hintsUsed,
            revealerCount = state.revealerCount,
            shrinkCount = state.shrinkCount,
            peakShrinkPct = state.peakShrinkPct,
            activeHintZones = state.activeHintZones,
            elapsedSeconds = _elapsedSeconds.value
        )
        viewModelScope.launch {
            unfinishedLevelStore.save(snapshot)
        }
    }

    fun saveActiveHuntAndExit(onDone: () -> Unit) {
        val state = _gameState.value
        val session = state.session
        if (session == null || state.isCompleted || session.gameMode != GameMode.HUNT) {
            onDone()
            return
        }
        timerJob?.cancel()
        val snapshot = SavedHuntSnapshot(
            id = state.activeSavedHuntId ?: "hunt_${java.util.UUID.randomUUID()}",
            session = session,
            topicKey = state.activeHuntTopicKey ?: HuntAdaptiveEngine.topicKeyFor(session.document.source, session.document.theme),
            hiddenTier = state.activeHuntHiddenTier,
            mood = state.activeHuntMood,
            score = state.score,
            streak = state.streak,
            bestStreak = state.bestStreak,
            mistakes = state.mistakes,
            hintsUsed = state.hintsUsed,
            revealerCount = state.revealerCount,
            shrinkCount = state.shrinkCount,
            peakShrinkPct = state.peakShrinkPct,
            activeHintZones = state.activeHintZones,
            elapsedSeconds = _elapsedSeconds.value,
            savedAtMs = System.currentTimeMillis()
        )
        viewModelScope.launch {
            savedHuntStore.save(snapshot)
            refreshSavedHunts()
            onDone()
        }
    }

    /**
     * Intentional Give Up / Discard from mid-run Hunt dialog.
     * Applies -1 hidden tier adjustment only for non-custom Hunt runs and removes any saved checkpoint.
     */
    fun discardActiveHuntAndExit(onDone: () -> Unit) {
        val state = _gameState.value
        val session = state.session
        timerJob?.cancel()
        viewModelScope.launch {
            if (session != null && !state.isCompleted && session.gameMode == GameMode.HUNT) {
                val topicKey = state.activeHuntTopicKey
                if (session.document.source != PassageSource.CUSTOM && !topicKey.isNullOrBlank() && topicKey != "custom") {
                    val loweredTier = HuntAdaptiveEngine.adjustTier(
                        currentTier = state.activeHuntHiddenTier,
                        accuracyPct = 0,
                        assistsUsed = state.hintsUsed,
                        gaveUp = true
                    )
                    prefsRepository.updateHuntTopicTier(topicKey, loweredTier)
                }
                state.activeSavedHuntId?.let { savedHuntStore.delete(it) }
                refreshSavedHunts()
            }
            onDone()
        }
    }

    fun resumeSavedHunt(id: String, onReady: () -> Unit) {
        viewModelScope.launch {
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Resuming saved Hunt..."
            )
            val snapshot = savedHuntStore.load(id)
            if (snapshot == null) {
                _loadingState.value = LoadingUiState(isLoading = false)
                refreshSavedHunts()
                return@launch
            }
            lastPlayKind = PlayKind.HUNT
            activeHuntAttemptKey = snapshot.topicKey
            meaningLookupJob?.cancel()
            _wordMeaningState.value = null
            _elapsedSeconds.value = snapshot.elapsedSeconds
            _gameState.value = GameUiState(
                session = snapshot.session,
                score = snapshot.score,
                streak = snapshot.streak,
                bestStreak = snapshot.bestStreak,
                mistakes = snapshot.mistakes,
                hintsUsed = snapshot.hintsUsed,
                revealerCount = snapshot.revealerCount,
                shrinkCount = snapshot.shrinkCount,
                peakShrinkPct = snapshot.peakShrinkPct,
                activeHintZones = snapshot.activeHintZones,
                elapsedSeconds = snapshot.elapsedSeconds,
                activeHuntTopicKey = snapshot.topicKey,
                activeHuntHiddenTier = snapshot.hiddenTier,
                activeHuntMood = snapshot.mood,
                activeSavedHuntId = snapshot.id,
                statusBanner = "Resumed saved Hunt."
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            startTimer()
            onReady()
        }
    }

    fun playCampaignLevel(level: Int = readingPreferences.value.nextRecommendedCampaignLevel, onReady: () -> Unit) {
        viewModelScope.launch {
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val levelSpec = LevelSpec.forCampaignLevel(safeLevel)
            activeCampaignLevel = safeLevel
            lastPlayKind = PlayKind.LEVELS
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Opening Level $safeLevel..."
            )
            val fetched = passageRepository.fetchOfflineCampaignLevel(safeLevel)
            val attemptIndex = prefsRepository.consumeCampaignLevelAttempt(safeLevel)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = true,
                gameMode = GameMode.LEVELS,
                attemptIndex = attemptIndex
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playJourneyLevel(onReady: () -> Unit) {
        playCampaignLevel(readingPreferences.value.nextRecommendedCampaignLevel, onReady)
    }

    fun playDailyChallenge(onReady: () -> Unit) {
        viewModelScope.launch {
            val dateKey = todayDateKey()
            val daySeed = (System.currentTimeMillis() / 86_400_000L).toInt().coerceAtLeast(1)
            val levelSpec = LevelSpec.forDailyChallenge(daySeed)
            lastPlayKind = PlayKind.DAILY
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Setting Today's Daily Edition..."
            )
            val fetched = passageRepository.fetchDailyChallenge(dateKey, levelSpec)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.DAILY
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playCustomGame(onReady: () -> Unit) {
        playHuntMode(readingPreferences.value.selectedTheme, onReady)
    }

    private fun huntAttemptKeyFor(document: PassageDocument, level: Int): String {
        return "doc_${document.id}_lv_${level}"
    }

    fun playHuntMode(theme: PassageTheme, onReady: () -> Unit) {
        viewModelScope.launch {
            prefsRepository.setTheme(theme)
            val prefs = readingPreferences.value
            val topicKey = HuntAdaptiveEngine.topicKeyFor(PassageSource.CURATED, theme)
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier, mood)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = effectiveLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = theme,
                isCustomParagraph = false
            )
            lastPlayKind = if (theme == PassageTheme.GIBBERISH || theme == PassageTheme.LOREM_IPSUM) {
                PlayKind.LOREM
            } else {
                PlayKind.HUNT
            }
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Typesetting ${theme.label}..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val attemptKey = "mode_${theme.name}_lv_${effectiveLevel}"
            activeHuntAttemptKey = attemptKey
            val modeAttempt = if (theme == PassageTheme.WORD_SWARM) {
                wordSwarmAttemptCount++
            } else {
                prefsRepository.consumeHuntAttempt(attemptKey)
            }
            val fetched = passageRepository.fetchForThemeAndLevel(
                theme = theme,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = modeAttempt
            )
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = modeAttempt
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(
                session = session,
                statusBanner = fetched.statusNote,
                huntTopicKey = topicKey,
                huntHiddenTier = hiddenTier,
                huntMood = mood
            )
            onReady()
        }
    }

    fun playHuntTopic(
        topic: HuntTopic,
        onOfflineUnavailable: (String) -> Unit = {},
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            val online = isOnline()
            if (!online && !passageRepository.hasCachedTopicPack(topic.id)) {
                onOfflineUnavailable(topic.title)
                return@launch
            }
            lastSelectedTopic = topic
            lastPlayKind = PlayKind.TOPIC
            val prefs = readingPreferences.value
            val topicKey = HuntAdaptiveEngine.topicKeyFor(PassageSource.WIKIPEDIA, topic.fallbackTheme, "topic_${topic.id}")
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier, mood)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = effectiveLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = topic.fallbackTheme,
                isCustomParagraph = false
            )
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = if (online) "Fetching ${topic.title}..." else "Opening cached ${topic.title}..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val attemptKey = "topic_${topic.id}"
            activeHuntAttemptKey = attemptKey
            val topicAttempt = prefsRepository.consumeHuntAttempt(attemptKey)
            val recentTopicIds = prefsRepository.getRecentTopicArticleIds(topic.id)
            val fetched = passageRepository.fetchForHuntTopic(
                topic = topic,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = topicAttempt,
                excludeDocumentIds = recentTopicIds,
                allowNetwork = online
            )
            prefsRepository.recordRecentTopicArticle(topic.id, fetched.document.id)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = topicAttempt,
                allowNetworkLookup = online
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(
                session = session,
                statusBanner = fetched.statusNote,
                huntTopicKey = topicKey,
                huntHiddenTier = hiddenTier,
                huntMood = mood
            )
            onReady()
        }
    }

    fun playNewsTopic(
        newsTopic: HuntNewsTopic,
        onOfflineUnavailable: (String) -> Unit = {},
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            val online = isOnline()
            if (!online && !passageRepository.hasCachedNewsPack(newsTopic.id)) {
                onOfflineUnavailable(newsTopic.title)
                return@launch
            }
            lastSelectedNewsTopic = newsTopic
            lastPlayKind = PlayKind.NEWS_TOPIC
            val prefs = readingPreferences.value
            val topicKey = HuntAdaptiveEngine.topicKeyFor(PassageSource.NEWS, newsTopic.fallbackTheme, "news_${newsTopic.id}")
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier, mood)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = effectiveLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = newsTopic.fallbackTheme,
                isCustomParagraph = false
            )
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = if (online) "Fetching ${newsTopic.title}..." else "Opening cached ${newsTopic.title}..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val attemptKey = "news_${newsTopic.id}"
            activeHuntAttemptKey = attemptKey
            val newsAttempt = prefsRepository.consumeHuntAttempt(attemptKey)
            val recentNewsIds = prefsRepository.getRecentNewsArticleIds(newsTopic.id)
            val fetched = passageRepository.fetchForNewsTopic(
                newsTopic = newsTopic,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = newsAttempt,
                excludeDocumentIds = recentNewsIds,
                allowNetwork = online
            )
            prefsRepository.recordRecentNewsArticle(newsTopic.id, fetched.document.id)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = newsAttempt,
                allowNetworkLookup = online
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(
                session = session,
                statusBanner = fetched.statusNote,
                huntTopicKey = topicKey,
                huntHiddenTier = hiddenTier,
                huntMood = mood
            )
            onReady()
        }
    }

    fun playDailyDeepRead(
        onOfflineUnavailable: (String) -> Unit = {},
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            val online = isOnline()
            if (!online && !passageRepository.hasCachedDailyDeepRead()) {
                onOfflineUnavailable("Today's Deep Read")
                return@launch
            }
            lastPlayKind = PlayKind.DEEP_READ
            val prefs = readingPreferences.value
            val topicKey = "news_daily_deep_read"
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier, mood)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = effectiveLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = PassageTheme.MIXED,
                isCustomParagraph = false
            )
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = if (online) "Fetching Today's Deep Read..." else "Opening cached Deep Read..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val attemptKey = "news_daily_deep_read"
            activeHuntAttemptKey = attemptKey
            val attemptIndex = prefsRepository.consumeHuntAttempt(attemptKey)
            val recentIds = prefsRepository.getRecentNewsArticleIds("daily_deep_read")
            val fetched = passageRepository.fetchDailyDeepRead(
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = attemptIndex,
                excludeDocumentIds = recentIds,
                allowNetwork = online
            )
            prefsRepository.recordRecentNewsArticle("daily_deep_read", fetched.document.id)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = attemptIndex,
                allowNetworkLookup = online
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(
                session = session,
                statusBanner = fetched.statusNote,
                huntTopicKey = topicKey,
                huntHiddenTier = hiddenTier,
                huntMood = mood
            )
            onReady()
        }
    }

    fun playSpecificPassage(document: PassageDocument, onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val isCustom = document.source == com.example.domain.model.PassageSource.CUSTOM
            val topicKey = if (isCustom) {
                "custom"
            } else {
                HuntAdaptiveEngine.topicKeyFor(document.source, document.theme)
            }
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = if (isCustom) prefs.customLevel else HuntAdaptiveEngine.resolveEffectiveLevel(hiddenTier, mood)
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = effectiveLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = document.theme,
                isCustomParagraph = isCustom
            )
            lastPlayKind = PlayKind.HUNT
            val attemptKey = huntAttemptKeyFor(document, effectiveLevel)
            activeHuntAttemptKey = attemptKey
            val docAttempt = prefsRepository.consumeHuntAttempt(attemptKey)
            _loadingState.value = LoadingUiState(isLoading = true, statusText = "Building clues...")
            val session = passageRepository.buildEnrichedSession(
                document = document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = docAttempt
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(
                session = session,
                statusBanner = null,
                huntTopicKey = topicKey,
                huntHiddenTier = hiddenTier,
                huntMood = mood
            )
            onReady()
        }
    }

    fun startCustomTextPassage(
        title: String,
        rawText: String,
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        val wordCount = TextCleaner.countWords(rawText)
        if (wordCount < 40) {
            onError("Please paste at least 40 words so we can build a meaningful puzzle.")
            return
        }
        val doc = passageRepository.createCustomDocument(title, rawText)
        playSpecificPassage(doc, onReady)
    }

    fun loadNextPassage() {
        when (lastPlayKind) {
            PlayKind.LEVELS -> {
                val visibleEnd = readingPreferences.value.visibleCampaignLevelEnd
                val nextInBatch = activeCampaignLevel + 1
                val targetNext = if (_gameState.value.unlockedNextLevel && nextInBatch <= visibleEnd) {
                    nextInBatch
                } else {
                    readingPreferences.value.nextRecommendedCampaignLevel
                }
                playCampaignLevel(targetNext) {}
            }
            PlayKind.DAILY -> playDailyChallenge {}
            PlayKind.TOPIC -> playHuntTopic(lastSelectedTopic) {}
            PlayKind.NEWS_TOPIC -> playNewsTopic(lastSelectedNewsTopic) {}
            PlayKind.DEEP_READ -> playDailyDeepRead {}
            PlayKind.HUNT, PlayKind.LOREM -> playCustomGame {}
        }
    }

    fun replayCurrentPassage() {
        val session = _gameState.value.session ?: return
        viewModelScope.launch {
            val attemptIndex = when (session.gameMode) {
                GameMode.LEVELS -> prefsRepository.consumeCampaignLevelAttempt(session.levelSpec.levelNumber)
                GameMode.HUNT -> {
                    val key = activeHuntAttemptKey ?: huntAttemptKeyFor(session.document, session.levelSpec.levelNumber)
                    prefsRepository.consumeHuntAttempt(key)
                }
                GameMode.DAILY -> 0
            }
            val rebuilt = passageRepository.buildEnrichedSession(
                document = session.document,
                levelSpec = session.levelSpec,
                isJourneyMode = session.isJourneyMode,
                gameMode = session.gameMode,
                attemptIndex = attemptIndex
            )
            activateSession(
                session = rebuilt,
                statusBanner = null,
                huntTopicKey = _gameState.value.activeHuntTopicKey,
                huntHiddenTier = _gameState.value.activeHuntHiddenTier,
                huntMood = _gameState.value.activeHuntMood
            )
        }
    }

    private fun activateSession(
        session: PuzzleSession,
        statusBanner: String?,
        huntTopicKey: String? = null,
        huntHiddenTier: Int = readingPreferences.value.overallHuntTier,
        huntMood: HuntMood = readingPreferences.value.huntMood
    ) {
        meaningLookupJob?.cancel()
        _wordMeaningState.value = null
        _elapsedSeconds.value = 0
        _gameState.value = GameUiState(
            session = session,
            statusBanner = statusBanner,
            activeHuntTopicKey = huntTopicKey,
            activeHuntHiddenTier = HuntAdaptiveEngine.clampTier(huntHiddenTier),
            activeHuntMood = huntMood,
            activeSavedHuntId = null
        )
        startTimer()
    }

    /**
     * Long-press word dictionary meaning lookup.
     * Available in both Hunt and Levels modes and never penalizes accuracy.
     */
    fun onWordLongPressed(token: PassageToken) {
        if (!token.isWord) return
        val session = _gameState.value.session ?: return
        if (session.gameMode != GameMode.HUNT && session.gameMode != GameMode.LEVELS) return

        val displayWord = token.text.trim().ifBlank { token.normalizedWord }
            .replaceFirstChar { it.uppercaseChar() }
        meaningLookupJob?.cancel()
        _wordMeaningState.value = WordMeaningState.Loading(displayWord)
        meaningLookupJob = viewModelScope.launch {
            passageRepository.observeWordMeaning(token.text).collect { nextState ->
                _wordMeaningState.value = nextState
            }
        }
    }

    fun dismissWordMeaning() {
        meaningLookupJob?.cancel()
        _wordMeaningState.value = null
    }

    fun onWordTapped(token: PassageToken) {
        if (!token.isWord) return
        val currentState = _gameState.value
        if (currentState.isCompleted) return
        val session = currentState.session ?: return

        val tappedNorm = token.normalizedWord
        val matchingIndex = session.targetWords.indexOfFirst {
            !it.found && PuzzleGenerator.matchesTarget(it.normalizedWord, tappedNorm)
        }

        if (matchingIndex != -1) {
            val matchedTarget = session.targetWords[matchingIndex]
            val updatedTargets = session.targetWords.toMutableList()
            updatedTargets[matchingIndex] = matchedTarget.copy(
                found = true,
                foundTokenId = token.id
            )
            val newStreak = currentState.streak + 1
            val pointsEarned = 100 + (newStreak - 1) * 25
            val allDone = updatedTargets.all { it.found }

            val totalTaps = (updatedTargets.size + currentState.mistakes).coerceAtLeast(1)
            val accuracyPct = ((updatedTargets.size.toFloat() / totalTaps.toFloat()) * 100f).toInt().coerceIn(0, 100)
            val isPureRead = HuntCoinEconomy.isPureRead(
                hintsUsed = currentState.hintsUsed,
                accuracyPct = accuracyPct
            )
            val clearedCampaignLevel = session.gameMode == GameMode.LEVELS
            val isReplayOfCleared = clearedCampaignLevel &&
                session.levelSpec.levelNumber in readingPreferences.value.completedCampaignLevels
            val nextHintZones = currentState.activeHintZones - matchedTarget.id

            val finalElapsedSeconds = _elapsedSeconds.value
            val huntRewardBreakdown = if (allDone && session.gameMode == GameMode.HUNT) {
                HuntAdaptiveEngine.calculateHuntReward(
                    source = session.document.source,
                    hiddenTier = currentState.activeHuntHiddenTier,
                    mood = currentState.activeHuntMood,
                    accuracyPct = accuracyPct,
                    assistsUsed = currentState.hintsUsed,
                    mistakes = currentState.mistakes
                )
            } else {
                null
            }
            val levelStarOutcome = if (allDone && session.gameMode == GameMode.LEVELS) {
                LevelStarRating.calculate(
                    accuracyPct = accuracyPct,
                    nonRevealerAssistsUsed = currentState.nonRevealerAssistsUsed,
                    revealerUsed = currentState.revealerUsed,
                    fullWordCount = session.fullWordCount
                )
            } else {
                null
            }
            val coinsAwarded = if (allDone) {
                if (huntRewardBreakdown != null) {
                    huntRewardBreakdown.netCoins
                } else {
                    HuntCoinEconomy.rewardForCompletedSession(
                        gameMode = session.gameMode,
                        source = session.document.source,
                        customLevel = session.levelSpec.levelNumber,
                        fullWordCount = session.fullWordCount,
                        hintsUsed = currentState.hintsUsed,
                        accuracyPct = accuracyPct,
                        dailyStreak = readingPreferences.value.dailyStreak,
                        isReplayOfClearedLevel = isReplayOfCleared
                    )
                }
            } else {
                0
            }
            val nextHuntTier = if (allDone && session.gameMode == GameMode.HUNT && session.document.source != PassageSource.CUSTOM) {
                HuntAdaptiveEngine.adjustTier(
                    currentTier = currentState.activeHuntHiddenTier,
                    accuracyPct = accuracyPct,
                    assistsUsed = currentState.hintsUsed,
                    gaveUp = false
                )
            } else {
                currentState.activeHuntHiddenTier
            }
            val huntMasteryBadge = if (allDone && session.gameMode == GameMode.HUNT) {
                HuntAdaptiveEngine.masteryBadgeFor(nextHuntTier)
            } else {
                null
            }
            val updatedSession = session.copy(targetWords = updatedTargets)
            _gameState.update {
                it.copy(
                    session = updatedSession,
                    score = it.score + pointsEarned,
                    streak = newStreak,
                    bestStreak = maxOf(it.bestStreak, newStreak),
                    activeHintZones = nextHintZones,
                    lastFoundWord = matchedTarget.word,
                    elapsedSeconds = if (allDone) finalElapsedSeconds else it.elapsedSeconds,
                    isCompleted = allDone,
                    wrongTokenId = null,
                    isPureRead = if (allDone) isPureRead else it.isPureRead,
                    diamondsEarned = if (allDone) 0 else it.diamondsEarned,
                    isReplayReward = if (allDone) isReplayOfCleared else it.isReplayReward,
                    unlockedNextLevel = if (allDone) clearedCampaignLevel else it.unlockedNextLevel,
                    completionAccuracyPct = accuracyPct,
                    coinsEarned = if (allDone) coinsAwarded else 0,
                    activeHuntHiddenTier = if (allDone && session.gameMode == GameMode.HUNT) nextHuntTier else it.activeHuntHiddenTier,
                    lastHuntRewardBreakdown = if (allDone) huntRewardBreakdown else null,
                    lastHuntMasteryBadge = if (allDone) huntMasteryBadge else null,
                    lastLevelStarsEarned = if (allDone) (levelStarOutcome?.stars ?: 0) else 0,
                    lastLevelMasteryDiamonds = 0,
                    lastLevelCappedByRevealer = if (allDone) (levelStarOutcome?.cappedByRevealer ?: false) else false
                )
            }
            val isMultiplayer = multiplayerCoordinator.isInActiveMatch
            if (isMultiplayer) {
                val foundNow = updatedTargets.count { it.found }
                multiplayerCoordinator.pushLocalProgress(
                    foundCount = foundNow,
                    totalWords = updatedTargets.size,
                    accuracyPct = accuracyPct,
                    hintsUsed = currentState.hintsUsed,
                    elapsedSeconds = finalElapsedSeconds,
                    finished = allDone,
                    forfeited = false
                )
                if (allDone) {
                    timerJob?.cancel()
                }
            } else if (!allDone) {
                saveActiveUnfinishedLevelIfNeeded()
            } else {
                timerJob?.cancel()
                viewModelScope.launch {
                    when (session.gameMode) {
                        GameMode.LEVELS -> {
                            val playedLevel = session.levelSpec.levelNumber
                            unfinishedLevelStore.clear(playedLevel)
                            val outcome = prefsRepository.recordCampaignSolved(
                                playedLevel = playedLevel,
                                isPureRead = isPureRead,
                                coinsEarned = coinsAwarded,
                                starsEarned = levelStarOutcome?.stars ?: LevelStarRating.MAX_STARS,
                                masteryDiamondsCandidate = levelStarOutcome?.masteryDiamonds ?: 0
                            )
                            _gameState.update {
                                it.copy(
                                    unlockedNewBatch = it.unlockedNewBatch || outcome.unlockedNewBatch,
                                    diamondsEarned = outcome.diamondsAwarded,
                                    lastLevelStarsEarned = outcome.starsEarned,
                                    lastLevelMasteryDiamonds = outcome.masteryDiamondsAwarded
                                )
                            }
                            val posInBatch = (playedLevel - 1) % LevelSpec.BATCH_SIZE
                            val nextBatchStart = (((playedLevel - 1) / LevelSpec.BATCH_SIZE) + 1) * LevelSpec.BATCH_SIZE + 1
                            if (nextBatchStart <= LevelSpec.MAX_CAMPAIGN_LEVEL &&
                                (outcome.unlockedNewBatch || posInBatch >= 70)
                            ) {
                                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { cdnPackManager.prewarmCampaignBatchFileOnly(nextBatchStart) }
                                }
                            }
                        }
                        GameMode.DAILY -> {
                            val outcome = prefsRepository.recordDailySolved(
                                dateKey = todayDateKey(),
                                yesterdayKey = yesterdayDateKey(),
                                accuracyPct = accuracyPct,
                                elapsedSeconds = finalElapsedSeconds,
                                coinsEarned = coinsAwarded,
                                isPureRead = isPureRead
                            )
                            _gameState.update {
                                it.copy(diamondsEarned = outcome.diamondsAwarded)
                            }
                        }
                        GameMode.HUNT -> {
                            currentState.activeSavedHuntId?.let { savedId ->
                                savedHuntStore.delete(savedId)
                                refreshSavedHunts()
                            }
                            val outcome = prefsRepository.recordHuntSolved(
                                coinsEarned = coinsAwarded,
                                isPureRead = isPureRead,
                                topicKey = currentState.activeHuntTopicKey,
                                newHiddenTier = if (session.document.source == PassageSource.CUSTOM) null else nextHuntTier
                            )
                            _gameState.update {
                                it.copy(diamondsEarned = outcome.diamondsAwarded)
                            }
                        }
                    }
                    scheduleBackgroundCloudPush()
                }
            }
        } else {
            val alreadyFound = session.targetWords.any {
                it.found && PuzzleGenerator.matchesTarget(it.normalizedWord, tappedNorm)
            }
            if (alreadyFound) return

            wrongFlashJob?.cancel()
            _gameState.update {
                it.copy(
                    streak = 0,
                    mistakes = it.mistakes + 1,
                    wrongTokenId = token.id,
                    lastFoundWord = null
                )
            }
            wrongFlashJob = viewModelScope.launch {
                delay(850)
                _gameState.update { state ->
                    if (state.wrongTokenId == token.id) state.copy(wrongTokenId = null) else state
                }
            }
        }
    }

    fun onUseHint(onResult: (Boolean) -> Unit = {}) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        if (currentState.isCompleted || isProcessingPaidAction) {
            onResult(false)
            return
        }
        if (currentState.activeHintZones.isNotEmpty()) {
            _gameState.update {
                it.copy(statusBanner = "Find the highlighted word first before using another hint.")
            }
            onResult(false)
            return
        }

        val nextTarget = session.targetWords.firstOrNull { !it.found } ?: run {
            onResult(false)
            return
        }
        val cost = HuntCoinEconomy.nextHintCoinCost(currentState.hintsUsed)
        val seedKey = "${session.document.id}_${session.levelSpec.levelNumber}_${nextTarget.id}_${currentState.hintsUsed}"

        val applyHint: () -> Unit = {
            val latest = _gameState.value
            val latestSession = latest.session
            if (latestSession != null && !latest.isCompleted && latest.activeHintZones.isEmpty()) {
                val targetToHint = latestSession.targetWords.firstOrNull { it.id == nextTarget.id && !it.found }
                    ?: latestSession.targetWords.firstOrNull { !it.found }
                if (targetToHint != null) {
                    val hintWindowWords = if (latestSession.gameMode == GameMode.LEVELS) {
                        val batchNumber = (((latestSession.levelSpec.levelNumber - 1) / LevelSpec.BATCH_SIZE) + 1)
                            .coerceIn(1, LevelSpec.MAX_CAMPAIGN_BATCHES)
                        SmartShrinkEngine.hintWindowWordsForCampaignBatch(batchNumber)
                    } else {
                        SmartShrinkEngine.hintWindowWordsForPassage(latestSession.fullWordCount)
                    }
                    val zoneTokenIds = SmartShrinkEngine.buildHintWindowTokenIds(
                        visibleSentences = latestSession.visibleSentences,
                        targetNormalizedWord = targetToHint.normalizedWord,
                        windowWordCount = hintWindowWords,
                        seedKey = seedKey
                    )
                    _gameState.update {
                        it.copy(
                            activeHintZones = mapOf(targetToHint.id to zoneTokenIds),
                            hintsUsed = it.hintsUsed + 1,
                            score = (it.score - 20).coerceAtLeast(0),
                            statusBanner = if (cost > 0) {
                                "Hint active (-$cost coins). Find the highlighted word to unlock the next hint."
                            } else {
                                "Hint active — find the highlighted word to unlock the next hint."
                            }
                        )
                    }
                    if (multiplayerCoordinator.isInActiveMatch) {
                        val updated = _gameState.value
                        val foundNow = updated.session?.targetWords?.count { it.found } ?: 0
                        val totalNow = updated.session?.targetWords?.size ?: 1
                        val totalTaps = (foundNow + updated.mistakes).coerceAtLeast(1)
                        val accNow = ((foundNow.toFloat() / totalTaps.toFloat()) * 100f).toInt().coerceIn(0, 100)
                        multiplayerCoordinator.pushLocalProgress(
                            foundCount = foundNow,
                            totalWords = totalNow,
                            accuracyPct = accNow,
                            hintsUsed = updated.hintsUsed,
                            elapsedSeconds = _elapsedSeconds.value,
                            finished = false
                        )
                    } else {
                        saveActiveUnfinishedLevelIfNeeded()
                    }
                    onResult(true)
                } else {
                    onResult(false)
                }
            } else {
                onResult(false)
            }
        }

        if (cost <= 0) {
            applyHint()
            return
        }

        isProcessingPaidAction = true
        viewModelScope.launch {
            try {
                val outcome = prefsRepository.spendCoins(cost)
                if (!outcome.success) {
                    _gameState.update {
                        it.copy(
                            statusBanner = "Need $cost coins for the next hint (you have ${outcome.coinsRemaining})."
                        )
                    }
                    onResult(false)
                } else {
                    applyHint()
                }
            } finally {
                isProcessingPaidAction = false
            }
        }
    }

    fun onExactReveal(onResult: (Boolean) -> Unit = {}) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        if (currentState.isCompleted || isProcessingPaidAction) {
            onResult(false)
            return
        }
        if (session.gameMode == GameMode.LEVELS &&
            currentState.revealerCount >= LevelStarRating.MAX_REVEALERS_PER_LEVEL
        ) {
            _gameState.update {
                it.copy(statusBanner = "Max 1 Revealer per level in Campaign.")
            }
            onResult(false)
            return
        }

        val activeTargetId = currentState.activeHintZones.keys.firstOrNull()
        val targetToReveal = session.targetWords.firstOrNull { !it.found && it.id == activeTargetId }
            ?: session.targetWords.firstOrNull { !it.found }
            ?: run {
                onResult(false)
                return
            }

        val exactToken = session.visibleSentences
            .asSequence()
            .flatMap { it.tokens.asSequence() }
            .firstOrNull { it.isWord && PuzzleGenerator.matchesTarget(targetToReveal.normalizedWord, it.normalizedWord) }
            ?: run {
                onResult(false)
                return
            }

        val cost = HuntCoinEconomy.EXACT_REVEAL_DIAMOND_COST
        isProcessingPaidAction = true
        viewModelScope.launch {
            try {
                val outcome = prefsRepository.spendDiamonds(cost)
                if (!outcome.success) {
                    _gameState.update {
                        it.copy(
                            statusBanner = "Need $cost 💎 for Exact Reveal (you have ${outcome.diamondsRemaining})."
                        )
                    }
                    onResult(false)
                } else {
                    val latest = _gameState.value
                    if (latest.session != null && !latest.isCompleted) {
                        _gameState.update {
                            it.copy(
                                activeHintZones = mapOf(targetToReveal.id to setOf(exactToken.id)),
                                hintsUsed = it.hintsUsed + 1,
                                revealerCount = it.revealerCount + 1,
                                statusBanner = if (session.gameMode == GameMode.LEVELS) {
                                    "Exact word revealed (-$cost 💎). Max 2★ on this level."
                                } else {
                                    "Exact word revealed (-$cost 💎). Tap it to collect!"
                                }
                            )
                        }
                        if (multiplayerCoordinator.isInActiveMatch) {
                            val updated = _gameState.value
                            val foundNow = updated.session?.targetWords?.count { it.found } ?: 0
                            val totalNow = updated.session?.targetWords?.size ?: 1
                            val totalTaps = (foundNow + updated.mistakes).coerceAtLeast(1)
                            val accNow = ((foundNow.toFloat() / totalTaps.toFloat()) * 100f).toInt().coerceIn(0, 100)
                            multiplayerCoordinator.pushLocalProgress(
                                foundCount = foundNow,
                                totalWords = totalNow,
                                accuracyPct = accNow,
                                hintsUsed = updated.hintsUsed,
                                elapsedSeconds = _elapsedSeconds.value,
                                finished = false
                            )
                        } else {
                            saveActiveUnfinishedLevelIfNeeded()
                        }
                        onResult(true)
                    } else {
                        onResult(false)
                    }
                }
            } finally {
                isProcessingPaidAction = false
            }
        }
    }

    fun dismissBanner() {
        _gameState.update { it.copy(statusBanner = null) }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val state = _gameState.value
                if (!state.isCompleted && state.session != null) {
                    _elapsedSeconds.value = _elapsedSeconds.value + 1
                }
            }
        }
    }

    // --- Multiplayer (1v1 Free Duel & 2v2 Coin-Stake TvT) Public Actions ---

    private fun currentOnlineIdentity(): Pair<String, String> {
        val user = authUser.value
        val activeName = when (val s = cloudSyncState.value) {
            is CloudSyncUiState.Synced -> s.username
            is CloudSyncUiState.Error -> s.username
            else -> ""
        }
        val display = user?.displayName?.ifBlank { "Reader" } ?: "Reader"
        return activeName to display
    }

    fun consumeMpNavigationEvent() = multiplayerCoordinator.consumeNavigationEvent()
    fun clearMpError() = multiplayerCoordinator.clearError()
    fun clearMpInviteFeedback() = multiplayerCoordinator.clearInviteFeedback()

    fun create1v1DuelRoom(autoInviteFriend: UsernameSearchResult? = null) {
        val (username, display) = currentOnlineIdentity()
        multiplayerCoordinator.create1v1Room(username, display, autoInviteFriend)
    }

    fun create2v2TvTRoom(stakeCoins: Int) {
        val (username, display) = currentOnlineIdentity()
        multiplayerCoordinator.create2v2Room(stakeCoins, username, display)
    }

    fun swapMpPlayerTeam(targetUid: String, toTeam: String) {
        multiplayerCoordinator.swapPlayerTeam(targetUid, toTeam)
    }

    fun sendMpInvite(target: UsernameSearchResult, teamSlot: String = "B") {
        val (username, _) = currentOnlineIdentity()
        val activeRoom = mpActiveRoom.value
        if (activeRoom == null) {
            create1v1DuelRoom(autoInviteFriend = target)
        } else {
            multiplayerCoordinator.sendInvite(username, target, teamSlot)
        }
    }

    fun send1v1Invite(target: UsernameSearchResult) {
        sendMpInvite(target, teamSlot = "B")
    }

    fun accept1v1Invite(invite: MultiplayerInviteDoc) {
        val (username, display) = currentOnlineIdentity()
        multiplayerCoordinator.acceptInvite(invite, username, display)
    }

    fun decline1v1Invite(inviteId: String) = multiplayerCoordinator.declineInvite(inviteId)
    fun joinDuelRoomByCode(code: String) = multiplayerCoordinator.joinRoomByCode(code)
    fun updateMpRoomConfig(transform: (MultiplayerRoomConfig) -> MultiplayerRoomConfig) =
        multiplayerCoordinator.updateConfig(transform)
    fun hostStartLoadingMpPassage() = multiplayerCoordinator.hostStartLoadingPassage()
    fun retryGuestMpPassageLoad() = multiplayerCoordinator.retryGuestPassageLoad()
    fun leaveOrCancelMpRoom() = multiplayerCoordinator.leaveOrCancelRoom()
    fun forfeitActiveMultiplayerMatch() = multiplayerCoordinator.forfeitActiveMatch()
    fun requestMpRematch() {
        val (username, display) = currentOnlineIdentity()
        multiplayerCoordinator.requestRematch(username, display)
    }
    fun exitMpResults() = multiplayerCoordinator.exitResultsToOnline()

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        wrongFlashJob?.cancel()
        meaningLookupJob?.cancel()
        cloudSyncJob?.cancel()
        friendSearchJob?.cancel()
        multiplayerCoordinator.release()
        authRepository.release()
    }
}
