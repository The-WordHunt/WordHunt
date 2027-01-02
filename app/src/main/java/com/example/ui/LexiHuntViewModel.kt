package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ads.AdIssueInfo
import com.example.data.ads.RewardedAdManager
import com.example.data.ads.RewardedAdState
import com.example.data.local.CdnStateStore
import com.example.data.local.LexiHuntDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.SavedHuntSnapshot
import com.example.data.local.SavedHuntStore
import com.example.data.local.SavedHuntSummary
import com.example.data.local.SavedLevelSnapshot
import com.example.data.local.SavedLevelSummary
import com.example.data.local.ThemePrefs
import com.example.data.local.UnfinishedLevelStore
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.remote.cdn.OfflineDictStatus
import kotlinx.coroutines.CancellationException
import com.example.data.remote.firebase.AuthRepository
import com.example.data.remote.firebase.AuthUser
import com.example.data.remote.firebase.CloudSyncRepository
import com.example.data.remote.firebase.DailyChallengeRepository
import com.example.data.remote.firebase.GlobalLeaderboardEntry
import com.example.data.remote.firebase.MultiplayerInviteDoc
import com.example.data.remote.firebase.MultiplayerLiveHudState
import com.example.data.remote.firebase.MultiplayerMatchResultSummary
import com.example.data.remote.firebase.MultiplayerPlayerDoc
import com.example.data.remote.firebase.MultiplayerRepository
import com.example.data.remote.firebase.MultiplayerRoomConfig
import com.example.data.remote.firebase.MultiplayerRoomDoc
import com.example.data.remote.firebase.MultiplayerRoundDoc
import com.example.data.remote.firebase.UsernameSearchResult
import com.example.data.repository.PassageRepository
import com.example.domain.engine.CloudSyncMerger
import com.example.domain.engine.GlobalAttemptAccess
import com.example.domain.engine.GlobalChallengeEngine
import com.example.domain.engine.GlobalChallengeSpec
import com.example.domain.engine.RankBadgeEngine
import com.example.domain.engine.RankBadgeInfo
import com.example.domain.engine.VsAssistCostQuote
import com.example.domain.engine.VsAssistType
import com.example.domain.engine.ClueHelperEngine
import com.example.domain.engine.HuntAdaptiveEngine
import com.example.domain.engine.HuntAssistQuota
import com.example.domain.engine.HuntDifficultyCatalog
import com.example.domain.engine.HuntMasteryBadge
import com.example.domain.engine.HuntMood
import com.example.domain.engine.MergeAction
import com.example.domain.engine.HuntRewardBreakdown
import com.example.domain.engine.HuntTopic
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.LevelMasteryTier
import com.example.domain.engine.LevelStarRating
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.engine.TextCleaner
import com.example.domain.model.DiamondBundle
import com.example.domain.model.GameMode
import com.example.domain.model.HighlighterPreferences
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.MonthlyCheckInSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PassageToken
import com.example.domain.model.PuzzleSession
import com.example.domain.model.ReadingFontOption
import com.example.domain.model.ReadingPaperTheme
import com.example.domain.model.ReadingPreferences
import com.example.domain.model.ShrinkLevel
import com.example.domain.model.TargetDisplayMode
import com.example.domain.model.WordClueKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

sealed interface GlobalLeaderboardUiState {
    data object Idle : GlobalLeaderboardUiState
    data class Loading(val requestedLimit: Int = GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT) : GlobalLeaderboardUiState
    data class Loaded(
        val utcDateKey: String,
        val entries: List<GlobalLeaderboardEntry>,
        val myEntry: GlobalLeaderboardEntry?,
        val myRank: Int?,
        val loadedLimit: Int = GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT,
        val canExpandToTop50: Boolean = false,
        val fetchedAtMs: Long = 0L
    ) : GlobalLeaderboardUiState
    data class Error(val message: String) : GlobalLeaderboardUiState
}

enum class CdnRefreshStatus { IDLE, REFRESHING, UPDATED, OFFLINE, ERROR }

data class CdnRefreshUiState(
    val status: CdnRefreshStatus = CdnRefreshStatus.IDLE,
    val contentVersion: String? = null,
    val errorDetail: String? = null
) {
    val isRefreshing: Boolean get() = status == CdnRefreshStatus.REFRESHING
}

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
    val lastLevelCappedByRevealer: Boolean = false,
    val lastLevelMasteryTier: LevelMasteryTier = LevelMasteryTier.NONE,
    val lastLevelIsBestKept: Boolean = false,
    val lastLevelBestStars: Int = 0,
    val lastLevelBestAccuracyPct: Int = 0,
    val huntAssistQuota: HuntAssistQuota = HuntAssistQuota(0, 0, 0),
    val freeHintsUsed: Int = 0,
    val freeClueHelpersUsed: Int = 0,
    val freeRevealersUsed: Int = 0,
    val adAssistsUsed: Int = 0,
    val clueHelperCount: Int = 0,
    val clueHelperRevealedIds: Set<String> = emptySet()
) {
    val activeHintTokenIds: Set<String>
        get() = if (activeHintZones.isEmpty()) emptySet() else activeHintZones.values.flatten().toSet()

    val hasActiveHint: Boolean
        get() = activeHintZones.isNotEmpty()

    val revealerUsed: Boolean
        get() = revealerCount > 0

    val nonRevealerAssistsUsed: Int
        get() = (hintsUsed - revealerCount).coerceAtLeast(0)

    /** Independent Highlighter hint count used for Levels 20->40->80... doubling. */
    val highlighterCount: Int
        get() = (hintsUsed - clueHelperCount - revealerCount).coerceAtLeast(0)

    val remainingFreeHints: Int
        get() = (huntAssistQuota.hints - freeHintsUsed).coerceAtLeast(0)

    val remainingFreeClueHelpers: Int
        get() = (huntAssistQuota.clueHelpers - freeClueHelpersUsed).coerceAtLeast(0)

    val remainingFreeRevealers: Int
        get() = (huntAssistQuota.revealers - freeRevealersUsed).coerceAtLeast(0)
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
    private val isFirebaseInitialized: Boolean = runCatching {
        com.google.firebase.FirebaseApp.getApps(application).isNotEmpty()
    }.getOrDefault(false)
    private val cloudSyncRepository: CloudSyncRepository? = if (isFirebaseInitialized) {
        runCatching { CloudSyncRepository(application) }.getOrNull()
    } else {
        null
    }
    private val multiplayerRepository: MultiplayerRepository? = if (isFirebaseInitialized) {
        runCatching { MultiplayerRepository(application) }.getOrNull()
    } else {
        null
    }
    private val dailyChallengeRepository: DailyChallengeRepository? = if (isFirebaseInitialized) {
        runCatching { DailyChallengeRepository(application) }.getOrNull()
    } else {
        null
    }

    private val rewardedAdManager = RewardedAdManager(
        context = application,
        isOnline = { isOnline() }
    )
    val rewardedAdState: StateFlow<RewardedAdState> = rewardedAdManager.adState

    private val _adIssueDialog = MutableStateFlow<AdIssueInfo?>(null)
    val adIssueDialog: StateFlow<AdIssueInfo?> = _adIssueDialog.asStateFlow()

    private var pendingAdRetryAction: (() -> Unit)? = null

    fun dismissAdIssueDialog() {
        _adIssueDialog.value = null
        pendingAdRetryAction = null
    }

    fun retryPendingAdAction() {
        val action = pendingAdRetryAction
        _adIssueDialog.value = null
        pendingAdRetryAction = null
        rewardedAdManager.preload(force = true)
        action?.invoke()
    }

    fun preloadRewardedAd(force: Boolean = false) {
        rewardedAdManager.preload(force = force)
    }

    fun onWatchTestAdFromSettings(
        activity: Activity?,
        onFeedback: (String) -> Unit
    ) {
        rewardedAdManager.show(
            activity = activity,
            onRewardEarned = {
                onFeedback("Test ad completed! Reward callback verified.")
            },
            onClosedWithoutReward = {
                onFeedback("Test ad closed before finishing — no reward granted.")
            },
            onUnavailable = { issue ->
                pendingAdRetryAction = { onWatchTestAdFromSettings(activity, onFeedback) }
                _adIssueDialog.value = issue
            }
        )
    }

    private fun showAdIssueDialog(issue: AdIssueInfo, retryAction: () -> Unit) {
        pendingAdRetryAction = retryAction
        _adIssueDialog.value = issue
    }

    private val multiplayerCoordinator: MultiplayerCoordinator? = multiplayerRepository?.let { repo ->
        MultiplayerCoordinator(
            scope = viewModelScope,
            repository = repo,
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
            onRoundChanged = { nextRoundIndex ->
                _gameState.update { state ->
                    state.copy(
                        activeHintZones = emptyMap(),
                        wrongTokenId = null,
                        statusBanner = "Clue #${nextRoundIndex + 1} is live!"
                    )
                }
            },
            onRoundClaimFeedback = { message ->
                _gameState.update { it.copy(statusBanner = message) }
            },
            onMatchFinishedCleanup = {
                timerJob?.cancel()
                _gameState.update { it.copy(isCompleted = true) }
            },
            onCloudSyncNeeded = { scheduleBackgroundCloudPush() }
        )
    }

    private val emptyInvitesFlow = MutableStateFlow<List<MultiplayerInviteDoc>>(emptyList())
    private val emptyRoomFlow = MutableStateFlow<MultiplayerRoomDoc?>(null)
    private val emptyPlayersFlow = MutableStateFlow<List<MultiplayerPlayerDoc>>(emptyList())
    private val emptyRoundsFlow = MutableStateFlow<List<MultiplayerRoundDoc>>(emptyList())
    private val emptyRoomConfigFlow = MutableStateFlow(MultiplayerRoomConfig())
    private val emptyStringFlow = MutableStateFlow<String?>(null)
    private val emptyIntFlow = MutableStateFlow<Int?>(null)
    private val emptyHudFlow = MutableStateFlow<MultiplayerLiveHudState?>(null)
    private val emptyResultFlow = MutableStateFlow<MultiplayerMatchResultSummary?>(null)
    private val emptyBoolFlow = MutableStateFlow(false)
    private val _mpUnavailableError = MutableStateFlow<String?>(null)

    val mpPendingInvites: StateFlow<List<MultiplayerInviteDoc>> =
        multiplayerCoordinator?.pendingInvites ?: emptyInvitesFlow.asStateFlow()
    val mpActiveRoom: StateFlow<MultiplayerRoomDoc?> =
        multiplayerCoordinator?.activeRoom ?: emptyRoomFlow.asStateFlow()
    val mpActiveRoomPlayers: StateFlow<List<MultiplayerPlayerDoc>> =
        multiplayerCoordinator?.activeRoomPlayers ?: emptyPlayersFlow.asStateFlow()
    val mpActiveRoomRounds: StateFlow<List<MultiplayerRoundDoc>> =
        multiplayerCoordinator?.activeRoomRounds ?: emptyRoundsFlow.asStateFlow()
    val mpRoomConfig: StateFlow<MultiplayerRoomConfig> =
        multiplayerCoordinator?.roomConfig ?: emptyRoomConfigFlow.asStateFlow()
    val mpLoadingMessage: StateFlow<String?> =
        multiplayerCoordinator?.loadingMessage ?: emptyStringFlow.asStateFlow()
    val mpErrorMessage: StateFlow<String?> =
        multiplayerCoordinator?.errorMessage ?: _mpUnavailableError.asStateFlow()
    val mpCountdownSeconds: StateFlow<Int?> =
        multiplayerCoordinator?.countdownSeconds ?: emptyIntFlow.asStateFlow()
    val mpLiveHud: StateFlow<MultiplayerLiveHudState?> =
        multiplayerCoordinator?.liveHud ?: emptyHudFlow.asStateFlow()
    val mpResultSummary: StateFlow<MultiplayerMatchResultSummary?> =
        multiplayerCoordinator?.resultSummary ?: emptyResultFlow.asStateFlow()
    val mpIsBusy: StateFlow<Boolean> =
        multiplayerCoordinator?.isBusy ?: emptyBoolFlow.asStateFlow()
    val mpInviteFeedback: StateFlow<String?> =
        multiplayerCoordinator?.inviteFeedback ?: emptyStringFlow.asStateFlow()
    val mpNavigationEvent: StateFlow<String?> =
        multiplayerCoordinator?.navigationEvent ?: emptyStringFlow.asStateFlow()

    val authUser: StateFlow<AuthUser?> = authRepository.currentUser

    private val _cloudSyncState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.SignedOut)
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val _preferencesLoaded = MutableStateFlow(false)
    val preferencesLoaded: StateFlow<Boolean> = _preferencesLoaded.asStateFlow()

    @Volatile
    private var latestLoadedPreferences: ReadingPreferences? = null

    @Volatile
    private var suppressAutoSaveForActiveLevel = false
    private var suppressAutoSaveForActiveHunt = false

    @Volatile
    private var pendingDarkThemeOverride: Boolean? = null

    val readingPreferences: StateFlow<ReadingPreferences> = prefsRepository.preferences
        .onEach { loaded ->
            latestLoadedPreferences = loaded
            _preferencesLoaded.value = true
            val app = getApplication<Application>()
            val pending = pendingDarkThemeOverride
            if (pending == null) {
                ThemePrefs.setDarkThemeEnabled(app, loaded.darkThemeEnabled)
                ThemePrefs.applyAppNightMode(app, loaded.darkThemeEnabled)
            } else if (loaded.darkThemeEnabled == pending) {
                pendingDarkThemeOverride = null
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReadingPreferences(
                darkThemeEnabled = ThemePrefs.isDarkThemeEnabled(application)
            )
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
    private var activeLoadingJob: Job? = null
    private var loadingRequestToken: Long = 0L

    private fun launchSessionLoad(block: suspend (token: Long) -> Unit) {
        activeLoadingJob?.cancel()
        val token = ++loadingRequestToken
        val job = viewModelScope.launch {
            try {
                block(token)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (loadingRequestToken == token) {
                    _loadingState.value = LoadingUiState(isLoading = false)
                }
            }
        }
        activeLoadingJob = job
    }

    fun cancelPendingLoad() {
        loadingRequestToken++
        activeLoadingJob?.cancel()
        activeLoadingJob = null
        _loadingState.value = LoadingUiState(isLoading = false)
    }

    private val _wordMeaningState = MutableStateFlow<WordMeaningState?>(null)
    val wordMeaningState: StateFlow<WordMeaningState?> = _wordMeaningState.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val _shopFeedbackMessage = MutableStateFlow<String?>(null)
    val shopFeedbackMessage: StateFlow<String?> = _shopFeedbackMessage.asStateFlow()

    private val _savedHuntSummaries = MutableStateFlow<List<SavedHuntSummary>>(emptyList())
    val savedHuntSummaries: StateFlow<List<SavedHuntSummary>> = _savedHuntSummaries.asStateFlow()

    private val _friendSearchResults = MutableStateFlow<List<UsernameSearchResult>>(emptyList())
    val friendSearchResults: StateFlow<List<UsernameSearchResult>> = _friendSearchResults.asStateFlow()

    private val _isSearchingFriends = MutableStateFlow(false)
    val isSearchingFriends: StateFlow<Boolean> = _isSearchingFriends.asStateFlow()

    private val _friendSearchError = MutableStateFlow<String?>(null)
    val friendSearchError: StateFlow<String?> = _friendSearchError.asStateFlow()

    private val _offlineDictStatus = MutableStateFlow(OfflineDictStatus())
    val offlineDictStatus: StateFlow<OfflineDictStatus> = _offlineDictStatus.asStateFlow()

    private val _cdnRefreshState = MutableStateFlow(CdnRefreshUiState())
    val cdnRefreshState: StateFlow<CdnRefreshUiState> = _cdnRefreshState.asStateFlow()

    private val _globalLeaderboardState = MutableStateFlow<GlobalLeaderboardUiState>(GlobalLeaderboardUiState.Idle)
    val globalLeaderboardState: StateFlow<GlobalLeaderboardUiState> = _globalLeaderboardState.asStateFlow()

    private val _globalChallengeMessage = MutableStateFlow<String?>(null)
    val globalChallengeMessage: StateFlow<String?> = _globalChallengeMessage.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private var lastLeaderboardDateKey: String? = null
    private var lastLeaderboardLimit: Int = 0
    private var lastLeaderboardFetchedAtMs: Long = 0L
    private var isProcessingPaidAction = false

    private enum class PlayKind { LEVELS, HUNT, TOPIC, LOREM, DAILY }

    private var timerJob: Job? = null
    private var wrongFlashJob: Job? = null
    private var meaningLookupJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var autoSyncObserverJob: Job? = null
    private var friendSearchJob: Job? = null
    private var offlineDictJob: Job? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastSyncedUid: String? = null
    private var sessionVerifiedCloudUid: String? = null
    private var lastPlayKind: PlayKind = PlayKind.HUNT
    private var lastSelectedTopic: HuntTopic = HuntTopicsCatalog.all.first()
    private var activeCampaignLevel: Int = 1
    private val recentWordSwarmTargets = ArrayDeque<String>()
    private var activeHuntAttemptKey: String? = null

    init {
        viewModelScope.launch {
            runCatching { prefsRepository.ensureWelcomeCoinsInitialized() }
            runCatching { prefsRepository.ensureMonthlyCycleInitialized() }
            refreshSavedHunts()
        }
        runCatching { rewardedAdManager.initializeAndPreload() }
        viewModelScope.launch {
            authRepository.currentUser.collect { user ->
                if (user == null) {
                    multiplayerCoordinator?.onAuthChanged(null)
                    lastSyncedUid = null
                    sessionVerifiedCloudUid = null
                    lastLeaderboardDateKey = null
                    lastLeaderboardLimit = 0
                    lastLeaderboardFetchedAtMs = 0L
                    viewModelScope.launch { runCatching { prefsRepository.clearCachedGlobalLeaderboard() } }
                    _cloudSyncState.value = CloudSyncUiState.SignedOut
                    _globalLeaderboardState.value = GlobalLeaderboardUiState.Idle
                } else if (lastSyncedUid != user.uid) {
                    lastSyncedUid = user.uid
                    sessionVerifiedCloudUid = null
                    val local = runCatching { prefsRepository.getLocalSyncState() }.getOrNull()
                    val hasCachedAccount = local != null && canReuseCachedProfileDuringSync(
                        currentUid = user.uid,
                        lastSyncedUid = local.lastSyncedUid,
                        cachedUsername = local.cachedUsername,
                        isSessionVerified = false
                    )
                    if (isOnline()) {
                        _cloudSyncState.value = CloudSyncUiState.Syncing(
                            message = if (hasCachedAccount) "Syncing progress..." else "Checking account...",
                            isAccountVerified = hasCachedAccount,
                            username = if (hasCachedAccount) local!!.cachedUsername else ""
                        )
                        syncCloudNow(force = true)
                    } else {
                        if (hasCachedAccount) {
                            val lastMs = runCatching { prefsRepository.getLastCloudSyncedMs() }.getOrDefault(0L)
                            _cloudSyncState.value = CloudSyncUiState.Synced(
                                username = local!!.cachedUsername,
                                lastSyncedMs = lastMs,
                                needsUsernameSetup = false
                            )
                            multiplayerCoordinator?.onAuthChanged(user)
                        } else {
                            _cloudSyncState.value = CloudSyncUiState.NeedsUsernameSetup(
                                email = user.email,
                                displayName = user.displayName,
                                isNewCloudAccount = false,
                                pendingMergedSnapshot = null
                            )
                        }
                    }
                }
            }
        }
        autoSyncObserverJob = viewModelScope.launch {
            // Coalesce bursts (rapid spends/purchases/edits) while still backing up
            // every cloud-synced change automatically without requiring manual sync.
            prefsRepository.cloudDirtyVersion.collectLatest { version ->
                if (version <= 0L) return@collectLatest
                delay(15_000L)
                val state = _cloudSyncState.value
                if (!_isDeletingAccount.value &&
                    authRepository.currentUser.value != null &&
                    state !is CloudSyncUiState.NeedsUsernameSetup &&
                    isOnline()
                ) {
                    syncCloudNow(force = false, silentIfOffline = true)
                }
            }
        }
        registerNetworkReconnectCallback()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            // Dictionary/rhyme assets load lazily inside PassageRepository when a puzzle starts
            // to keep cold start and tab scrolling free of 250k-entry HashMap GC pauses.
            delay(1_500L)
            // Preload compact cached Word Swarm wordlist (disk-only, zero network/gzip) so first play is fast.
            runCatching { passageRepository.reloadCachedSwarmWordlist() }
            runCatching {
                val cachedStatus = passageRepository.getOfflineDictStatus(allowManifestRefresh = false)
                if (offlineDictJob?.isActive != true) {
                    _offlineDictStatus.value = cachedStatus
                }
            }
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

    fun todayDateKey(): String = GlobalChallengeSpec.localDateKey()

    private fun yesterdayDateKey(): String = GlobalChallengeSpec.yesterdayLocalDateKey()

    fun globalAttemptAccess(prefs: ReadingPreferences = readingPreferences.value): GlobalAttemptAccess {
        return GlobalChallengeEngine.evaluateAttemptAccess(
            storedDateKey = prefs.globalChallengeDate,
            currentUtcDateKey = todayDateKey(),
            storedAttemptsUsed = prefs.globalChallengeAttempts,
            storedCompleted = prefs.globalChallengeCompleted
        )
    }

    fun currentRankBadge(prefs: ReadingPreferences = readingPreferences.value): RankBadgeInfo {
        return RankBadgeEngine.resolveBadge(
            totalCampaignStars = prefs.campaignLevelStars.values.sum(),
            onlineWins = prefs.wins,
            onlinePoints = prefs.onlinePoints,
            dailyStreak = prefs.dailyStreak
        )
    }

    fun clearGlobalChallengeMessage() {
        _globalChallengeMessage.value = null
    }

    fun refreshGlobalLeaderboard(
        force: Boolean = false,
        requestedLimit: Int = GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT
    ) {
        val dateKey = todayDateKey()
        val safeLimit = if (requestedLimit >= GlobalChallengeSpec.LEADERBOARD_TOP_LIMIT) {
            GlobalChallengeSpec.LEADERBOARD_TOP_LIMIT
        } else {
            GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT
        }
        if (authRepository.currentUser.value == null) {
            _globalLeaderboardState.value = GlobalLeaderboardUiState.Idle
            return
        }
        val repo = dailyChallengeRepository ?: run {
            _globalLeaderboardState.value = GlobalLeaderboardUiState.Error("Leaderboard unavailable offline.")
            return
        }
        val nowMs = System.currentTimeMillis()
        if (!force &&
            lastLeaderboardDateKey == dateKey &&
            lastLeaderboardLimit >= safeLimit &&
            lastLeaderboardFetchedAtMs > 0L &&
            (nowMs - lastLeaderboardFetchedAtMs) < GlobalChallengeSpec.LEADERBOARD_CACHE_TTL_MS &&
            _globalLeaderboardState.value is GlobalLeaderboardUiState.Loaded
        ) {
            return
        }
        val existingState = _globalLeaderboardState.value as? GlobalLeaderboardUiState.Loaded
        if (existingState == null || existingState.utcDateKey != dateKey || existingState.loadedLimit < safeLimit || force) {
            _globalLeaderboardState.value = GlobalLeaderboardUiState.Loading(requestedLimit = safeLimit)
        }
        viewModelScope.launch {
            if (!force) {
                val cached = runCatching { prefsRepository.getCachedGlobalLeaderboard() }.getOrNull()
                val cachedFresh = cached != null &&
                    cached.dateKey == dateKey &&
                    cached.limit >= safeLimit &&
                    (System.currentTimeMillis() - cached.fetchedAtMs) < GlobalChallengeSpec.LEADERBOARD_CACHE_TTL_MS
                if (cachedFresh && cached != null) {
                    val decoded = com.example.data.remote.firebase.DailyChallengeRepository.decodeCacheJson(cached.payloadJson)
                    if (decoded != null) {
                        lastLeaderboardDateKey = dateKey
                        lastLeaderboardLimit = cached.limit
                        lastLeaderboardFetchedAtMs = cached.fetchedAtMs
                        _globalLeaderboardState.value = GlobalLeaderboardUiState.Loaded(
                            utcDateKey = decoded.utcDateKey,
                            entries = decoded.topEntries,
                            myEntry = decoded.myEntry,
                            myRank = decoded.myRank,
                            loadedLimit = cached.limit,
                            canExpandToTop50 = cached.limit < GlobalChallengeSpec.LEADERBOARD_TOP_LIMIT &&
                                decoded.topEntries.size >= cached.limit,
                            fetchedAtMs = cached.fetchedAtMs
                        )
                        return@launch
                    }
                }
            }
            if (!isOnline()) {
                _globalLeaderboardState.value = GlobalLeaderboardUiState.Error(
                    "Connect to internet to load today's Top $safeLimit."
                )
                return@launch
            }
            repo.fetchTopLeaderboard(dateKey, safeLimit)
                .onSuccess { res ->
                    val fetchedMs = System.currentTimeMillis()
                    lastLeaderboardDateKey = dateKey
                    lastLeaderboardLimit = safeLimit
                    lastLeaderboardFetchedAtMs = fetchedMs
                    val encoded = com.example.data.remote.firebase.DailyChallengeRepository.encodeCacheJson(res)
                    runCatching {
                        prefsRepository.saveCachedGlobalLeaderboard(
                            dateKey = res.utcDateKey,
                            limit = safeLimit,
                            fetchedAtMs = fetchedMs,
                            payloadJson = encoded
                        )
                    }
                    _globalLeaderboardState.value = GlobalLeaderboardUiState.Loaded(
                        utcDateKey = res.utcDateKey,
                        entries = res.topEntries,
                        myEntry = res.myEntry,
                        myRank = res.myRank,
                        loadedLimit = safeLimit,
                        canExpandToTop50 = safeLimit < GlobalChallengeSpec.LEADERBOARD_TOP_LIMIT &&
                            res.topEntries.size >= safeLimit,
                        fetchedAtMs = fetchedMs
                    )
                }
                .onFailure { err ->
                    _globalLeaderboardState.value = GlobalLeaderboardUiState.Error(
                        err.message ?: "Could not load leaderboard right now."
                    )
                }
        }
    }

    private fun syncComputedRankTierIfNeeded(prefs: ReadingPreferences = readingPreferences.value) {
        val badge = currentRankBadge(prefs)
        if (badge.tierName != prefs.rankTier) {
            viewModelScope.launch {
                runCatching { prefsRepository.setProfileRankTier(badge.tierName) }
            }
        }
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

    fun setDarkThemeEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        pendingDarkThemeOverride = enabled
        ThemePrefs.setDarkThemeEnabled(app, enabled)
        com.example.ui.theme.updateClayPalette(enabled)
        ThemePrefs.applyAppNightMode(app, enabled)
        viewModelScope.launch {
            prefsRepository.setDarkThemeEnabled(enabled)
        }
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
        _cloudSyncState.value = CloudSyncUiState.Syncing(
            message = "Signing in with Google...",
            isAccountVerified = false
        )
        authRepository.signInWithGoogle(
            context = context,
            scope = viewModelScope,
            onAuthSuccess = { user ->
                if (lastSyncedUid != user.uid) {
                    lastSyncedUid = user.uid
                    sessionVerifiedCloudUid = null
                    syncCloudNow(force = true)
                }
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

    /**
     * Cancels an incomplete sign-in before the user claims a username.
     * Deletes the brand-new Auth account if no Firestore `users/{uid}` doc existed yet,
     * clears Credential Manager state so all Google accounts appear again, and optionally
     * reopens the Google account chooser right away.
     */
    fun abandonPendingUsernameSetup(
        context: Context,
        reopenPicker: Boolean,
        onComplete: () -> Unit = {},
        onPickerComplete: (Boolean) -> Unit = {}
    ) {
        val pending = _cloudSyncState.value as? CloudSyncUiState.NeedsUsernameSetup
        val deleteAuthUser = pending?.isNewCloudAccount == true
        cloudSyncJob?.cancel()
        friendSearchJob?.cancel()
        multiplayerCoordinator?.onAuthChanged(null)
        viewModelScope.launch {
            authRepository.abandonPendingAccount(
                context = context,
                deleteAuthUser = deleteAuthUser
            )
            lastSyncedUid = null
            sessionVerifiedCloudUid = null
            _friendSearchResults.value = emptyList()
            _friendSearchError.value = null
            _isSearchingFriends.value = false
            runCatching { prefsRepository.setCachedUsername("") }
            _cloudSyncState.value = CloudSyncUiState.SignedOut
            onComplete()
            if (reopenPicker) {
                signInWithGoogle(
                    context = context,
                    onComplete = onPickerComplete
                )
            }
        }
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
                sessionVerifiedCloudUid = null
                _friendSearchResults.value = emptyList()
                _friendSearchError.value = null
                _isSearchingFriends.value = false
                _cloudSyncState.value = CloudSyncUiState.SignedOut
                viewModelScope.launch {
                    runCatching { prefsRepository.setCachedUsername("") }
                }
            }
        )
    }

    private fun registerNetworkReconnectCallback() {
        val cm = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch {
                    flushPendingCloudSync()
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            connectivityManager = cm
            networkCallback = callback
        }
    }

    fun onAppForegrounded() {
        multiplayerCoordinator?.onAppForegrounded()
        flushPendingCloudSync()
    }

    fun onAppBackgrounded() {
        multiplayerCoordinator?.onAppBackgrounded()
        flushPendingCloudSync()
    }

    fun flushPendingCloudSync() {
        if (authRepository.currentUser.value == null ||
            _cloudSyncState.value is CloudSyncUiState.NeedsUsernameSetup ||
            !isOnline()
        ) {
            return
        }
        syncCloudNow(force = false, silentIfOffline = true)
    }

    fun needsRecentLoginForAccountDelete(): Boolean = authRepository.needsRecentLogin()

    fun deleteAccountAndCloudData(
        context: Context,
        onResult: (Result<Unit>) -> Unit
    ) {
        if (_isDeletingAccount.value) return
        val user = authRepository.currentUser.value ?: run {
            onResult(Result.failure(IllegalStateException("You are not signed in.")))
            return
        }
        if (!isOnline()) {
            onResult(Result.failure(IllegalStateException("Internet connection is required to delete your cloud account.")))
            return
        }
        val syncRepo = cloudSyncRepository ?: run {
            onResult(Result.failure(IllegalStateException("Account deletion unavailable: Firebase isn't configured in this build.")))
            return
        }
        viewModelScope.launch {
            _isDeletingAccount.value = true
            cloudSyncJob?.cancel()
            friendSearchJob?.cancel()
            try {
                // Re-authenticate before deleting Firestore docs so cancelling the
                // Google prompt never leaves the user with wiped data & an active account.
                if (authRepository.needsRecentLogin()) {
                    val reauth = authRepository.reauthenticateWithGoogle(context)
                    if (reauth.isFailure) {
                        onResult(reauth)
                        return@launch
                    }
                }

                val prefs = readingPreferences.value
                val cachedUsername = runCatching { prefsRepository.getCachedUsername() }.getOrDefault("")
                val recentDateKeys = buildList {
                    val cal = java.util.Calendar.getInstance()
                    repeat(31) { offset ->
                        if (offset > 0) cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
                        add(GlobalChallengeSpec.localDateKey(cal.timeInMillis))
                    }
                    if (prefs.dailySolvedDate.isNotBlank()) add(prefs.dailySolvedDate)
                    if (prefs.globalChallengeDate.isNotBlank()) add(prefs.globalChallengeDate)
                }.distinct()

                // 1. Best-effort cleanup of finished/cancelled hosted rooms & roomCodes.
                runCatching {
                    multiplayerRepository?.cleanupStaleHostedRooms(
                        hostUid = user.uid,
                        minAgeMs = 0L,
                        maxPerStatus = 50L
                    )
                }

                // 2. Delete invites, recent Daily Challenge entries, @username & users/{uid}.
                val cloudDelete = syncRepo.deleteUserCloudData(
                    uid = user.uid,
                    cachedUsername = cachedUsername,
                    dailyDateKeysToCheck = recentDateKeys
                )
                if (cloudDelete.isFailure) {
                    onResult(cloudDelete)
                    return@launch
                }

                // 3. Delete Firebase Auth account & clear credential state.
                val authDelete = authRepository.deleteCurrentUser(context)
                if (authDelete.isFailure) {
                    onResult(authDelete)
                    return@launch
                }

                // 4. Option A: Clear cloud link only — keep all local offline progress intact.
                runCatching { prefsRepository.clearCloudSyncLink() }
                runCatching { prefsRepository.clearCachedGlobalLeaderboard() }
                runCatching { prefsRepository.setHasMaybeStaleHostedRoom(false) }
                lastSyncedUid = null
                sessionVerifiedCloudUid = null
                lastLeaderboardDateKey = null
                lastLeaderboardLimit = 0
                lastLeaderboardFetchedAtMs = 0L
                _friendSearchResults.value = emptyList()
                _friendSearchError.value = null
                _isSearchingFriends.value = false
                _globalLeaderboardState.value = GlobalLeaderboardUiState.Idle
                _cloudSyncState.value = CloudSyncUiState.SignedOut
                onResult(Result.success(Unit))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(Result.failure(e))
            } finally {
                _isDeletingAccount.value = false
            }
        }
    }

    fun syncCloudNow(force: Boolean = false, silentIfOffline: Boolean = false) {
        if (_isDeletingAccount.value) return
        val user = authRepository.currentUser.value ?: run {
            _cloudSyncState.value = CloudSyncUiState.SignedOut
            return
        }
        if (!isOnline()) {
            if (!silentIfOffline) {
                val currentName = when (val cs = _cloudSyncState.value) {
                    is CloudSyncUiState.Synced -> cs.username
                    is CloudSyncUiState.Syncing -> if (cs.isAccountVerified) cs.username else ""
                    else -> ""
                }
                _cloudSyncState.value = CloudSyncUiState.Error("Offline — changes saved locally.", currentName)
            }
            return
        }
        if (cloudSyncJob?.isActive == true && !force) return
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            var attempt = 0
            var requireFullFetch = false
            while (attempt < 3) {
                val forceThisPass = (force && attempt == 0) || requireFullFetch
                requireFullFetch = false
                attempt++
                val local = runCatching { prefsRepository.getLocalSyncState() }.getOrElse { err ->
                    _cloudSyncState.value = CloudSyncUiState.Error(err.localizedMessage ?: "Failed to read local progress.")
                    return@launch
                }
                if (!forceThisPass && !local.isDirty) {
                    if (attempt == 1 && !silentIfOffline) {
                        val lastMs = prefsRepository.getLastCloudSyncedMs()
                        _cloudSyncState.value = CloudSyncUiState.Synced(
                            username = local.cachedUsername,
                            lastSyncedMs = lastMs,
                            displayName = local.preferences.displayName.ifBlank { user.displayName },
                            avatarId = local.preferences.avatarId,
                            rankTier = local.preferences.rankTier
                        )
                    }
                    return@launch
                }

                val wasConflicted = _cloudSyncState.value is CloudSyncUiState.Conflict
                val isSessionVerified = sessionVerifiedCloudUid == user.uid &&
                    local.cachedUsername.isNotBlank() &&
                    (
                        _cloudSyncState.value is CloudSyncUiState.Synced ||
                            (_cloudSyncState.value as? CloudSyncUiState.Syncing)?.isAccountVerified == true
                    )
                val showCachedProfileWhileSyncing = canReuseCachedProfileDuringSync(
                    currentUid = user.uid,
                    lastSyncedUid = local.lastSyncedUid,
                    cachedUsername = local.cachedUsername,
                    isSessionVerified = isSessionVerified
                )
                _cloudSyncState.value = CloudSyncUiState.Syncing(
                    message = if (showCachedProfileWhileSyncing) "Syncing progress..." else "Checking account...",
                    isAccountVerified = showCachedProfileWhileSyncing,
                    username = if (showCachedProfileWhileSyncing) local.cachedUsername else ""
                )
                val repo = cloudSyncRepository ?: run {
                    _cloudSyncState.value = CloudSyncUiState.Error(
                        "Cloud sync unavailable: Firebase isn't configured in this build.",
                        if (showCachedProfileWhileSyncing) local.cachedUsername else ""
                    )
                    return@launch
                }

                val canFastPush = !forceThisPass &&
                    local.isDirty &&
                    local.cachedUsername.isNotBlank() &&
                    sessionVerifiedCloudUid == user.uid &&
                    local.lastSyncedUid == user.uid &&
                    local.lastSyncedMs > 0L &&
                    !wasConflicted

                if (canFastPush) {
                    val localSnapshot = CloudSyncMerger.fromLocal(user.uid, local, user.displayName)
                    val nowMs = System.currentTimeMillis()
                    val pushResult = repo.pushCloudProfile(
                        uid = user.uid,
                        email = user.email,
                        snapshot = localSnapshot,
                        isNewDoc = false
                    )
                    if (pushResult.isFailure) {
                        val err = pushResult.exceptionOrNull()
                        sessionVerifiedCloudUid = null
                        if (CloudSyncRepository.isNotFoundError(err) && attempt < 3) {
                            requireFullFetch = true
                            continue
                        }
                        _cloudSyncState.value = CloudSyncUiState.Error(
                            message = err?.localizedMessage ?: "Failed to upload progress.",
                            username = localSnapshot.username
                        )
                        return@launch
                    }
                    prefsRepository.markCloudSynced(
                        syncedAtMs = nowMs,
                        username = localSnapshot.username,
                        uid = user.uid,
                        expectedLocalUpdatedAtMs = local.localUpdatedAtMs
                    )
                    _cloudSyncState.value = CloudSyncUiState.Synced(
                        username = localSnapshot.username,
                        lastSyncedMs = nowMs,
                        restoredFromCloud = false,
                        displayName = localSnapshot.displayName,
                        avatarId = localSnapshot.avatarId,
                        rankTier = localSnapshot.rankTier,
                        needsUsernameSetup = localSnapshot.username.isBlank()
                    )
                    val postSync = runCatching { prefsRepository.getLocalSyncState() }.getOrNull()
                    if (postSync?.isDirty != true || authRepository.currentUser.value?.uid != user.uid || !isOnline()) {
                        return@launch
                    }
                    delay(250L)
                    continue
                }

                val fetchResult = repo.fetchCloudProfile(user.uid)
                val cloud = fetchResult.getOrElse { err ->
                    _cloudSyncState.value = CloudSyncUiState.Error(
                        message = err.localizedMessage ?: "Cloud sync failed.",
                        username = if (showCachedProfileWhileSyncing) local.cachedUsername else ""
                    )
                    return@launch
                }

                // If another local write (e.g. a coin/diamond spend) landed while we were
                // fetching cloud state, retry with the fresh local snapshot instead of
                // overwriting it with a stale merge.
                val latestBeforeMerge = runCatching { prefsRepository.getLocalSyncState() }.getOrNull()
                if (latestBeforeMerge != null && latestBeforeMerge.localUpdatedAtMs > local.localUpdatedAtMs) {
                    delay(200L)
                    continue
                }

                // Do NOT create a Firestore users/{uid} document until the user sets a username.
                if (cloud == null) {
                    val localSnapshot = CloudSyncMerger.fromLocal(user.uid, local, user.displayName)
                    sessionVerifiedCloudUid = null
                    multiplayerCoordinator?.onAuthChanged(null)
                    _cloudSyncState.value = CloudSyncUiState.NeedsUsernameSetup(
                        email = user.email,
                        displayName = localSnapshot.displayName,
                        isNewCloudAccount = true,
                        pendingMergedSnapshot = localSnapshot
                    )
                    return@launch
                }

                val mergeOutcome = CloudSyncMerger.merge(
                    uid = user.uid,
                    local = local,
                    cloud = cloud,
                    displayName = user.displayName
                )

                // Existing doc without a username yet: keep restoring/merging locally,
                // wait for username setup before pushing updates or starting multiplayer.
                if (mergeOutcome.merged.username.isBlank()) {
                    val nowMs = System.currentTimeMillis()
                    if (mergeOutcome.action == MergeAction.RESTORE_CLOUD ||
                        mergeOutcome.action == MergeAction.MERGED
                    ) {
                        prefsRepository.applyCloudSnapshot(
                            snapshot = mergeOutcome.merged,
                            syncedAtMs = nowMs,
                            preserveDirty = true
                        )
                    }
                    sessionVerifiedCloudUid = null
                    multiplayerCoordinator?.onAuthChanged(null)
                    _cloudSyncState.value = CloudSyncUiState.NeedsUsernameSetup(
                        email = user.email,
                        displayName = mergeOutcome.merged.displayName,
                        isNewCloudAccount = false,
                        pendingMergedSnapshot = mergeOutcome.merged
                    )
                    return@launch
                }

                if (mergeOutcome.hasSubstantialConflict) {
                    sessionVerifiedCloudUid = null
                    _cloudSyncState.value = CloudSyncUiState.Conflict(
                        summary = mergeOutcome.conflictSummary.orEmpty(),
                        localSnapshot = CloudSyncMerger.fromLocal(user.uid, local, user.displayName),
                        cloudSnapshot = cloud,
                        mergedBase = mergeOutcome.merged
                    )
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val shouldPush = mergeOutcome.action == MergeAction.PUSH_LOCAL ||
                    mergeOutcome.action == MergeAction.MERGED ||
                    local.isDirty

                val expectedUpdatedAt = if (
                    mergeOutcome.action == MergeAction.RESTORE_CLOUD ||
                    mergeOutcome.action == MergeAction.MERGED
                ) {
                    prefsRepository.applyCloudSnapshot(
                        snapshot = mergeOutcome.merged,
                        syncedAtMs = nowMs,
                        preserveDirty = shouldPush
                    )
                } else {
                    local.localUpdatedAtMs
                }

                if (shouldPush) {
                    val pushResult = repo.pushCloudProfile(
                        uid = user.uid,
                        email = user.email,
                        snapshot = mergeOutcome.merged,
                        isNewDoc = false
                    )
                    if (pushResult.isFailure) {
                        sessionVerifiedCloudUid = null
                        _cloudSyncState.value = CloudSyncUiState.Error(
                            message = pushResult.exceptionOrNull()?.localizedMessage ?: "Failed to upload progress.",
                            username = mergeOutcome.merged.username
                        )
                        return@launch
                    }
                }

                sessionVerifiedCloudUid = user.uid
                prefsRepository.markCloudSynced(
                    syncedAtMs = nowMs,
                    username = mergeOutcome.merged.username,
                    uid = user.uid,
                    expectedLocalUpdatedAtMs = expectedUpdatedAt
                )
                _cloudSyncState.value = CloudSyncUiState.Synced(
                    username = mergeOutcome.merged.username,
                    lastSyncedMs = nowMs,
                    restoredFromCloud = mergeOutcome.action == MergeAction.RESTORE_CLOUD,
                    displayName = mergeOutcome.merged.displayName,
                    avatarId = mergeOutcome.merged.avatarId,
                    rankTier = mergeOutcome.merged.rankTier,
                    needsUsernameSetup = false
                )
                multiplayerCoordinator?.onAuthChanged(user)

                val postSync = runCatching { prefsRepository.getLocalSyncState() }.getOrNull()
                if (postSync?.isDirty != true || authRepository.currentUser.value?.uid != user.uid || !isOnline()) {
                    return@launch
                }
                delay(250L)
            }
        }
    }

    fun resolveCloudConflict(useCloud: Boolean) {
        val user = authRepository.currentUser.value ?: return
        val conflict = _cloudSyncState.value as? CloudSyncUiState.Conflict ?: return
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncUiState.Syncing(
                message = "Applying selected balance...",
                isAccountVerified = conflict.mergedBase.username.isNotBlank(),
                username = conflict.mergedBase.username
            )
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
            val expectedUpdatedAt = prefsRepository.applyCloudSnapshot(
                snapshot = chosen,
                syncedAtMs = nowMs,
                preserveDirty = true
            )
            val repo = cloudSyncRepository ?: run {
                _cloudSyncState.value = CloudSyncUiState.Error("Cloud sync unavailable: Firebase isn't configured in this build.", chosen.username)
                return@launch
            }
            val pushResult = repo.pushCloudProfile(
                uid = user.uid,
                email = user.email,
                snapshot = chosen,
                isNewDoc = false
            )
            if (pushResult.isSuccess) {
                sessionVerifiedCloudUid = user.uid
                prefsRepository.markCloudSynced(
                    syncedAtMs = nowMs,
                    username = chosen.username,
                    uid = user.uid,
                    expectedLocalUpdatedAtMs = expectedUpdatedAt
                )
                if (chosen.username.isBlank()) {
                    _cloudSyncState.value = CloudSyncUiState.NeedsUsernameSetup(
                        email = user.email,
                        displayName = chosen.displayName,
                        isNewCloudAccount = false,
                        pendingMergedSnapshot = chosen
                    )
                } else {
                    _cloudSyncState.value = CloudSyncUiState.Synced(
                        username = chosen.username,
                        lastSyncedMs = nowMs,
                        restoredFromCloud = useCloud,
                        displayName = chosen.displayName,
                        avatarId = chosen.avatarId,
                        rankTier = chosen.rankTier,
                        needsUsernameSetup = false
                    )
                    multiplayerCoordinator?.onAuthChanged(user)
                }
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
            onResult(Result.failure(IllegalStateException("Internet required to save your @username.")))
            return
        }
        val repo = cloudSyncRepository ?: run {
            onResult(Result.failure(IllegalStateException("Cloud sync unavailable: Firebase isn't configured in this build.")))
            return
        }
        val pendingSetup = _cloudSyncState.value as? CloudSyncUiState.NeedsUsernameSetup
        viewModelScope.launch {
            val localBefore = runCatching { prefsRepository.getLocalSyncState() }.getOrNull()
            val prefs = localBefore?.preferences ?: readingPreferences.value
            val resolvedDisplayName = prefs.displayName.ifBlank { user.displayName }
            val initialSnapshot = if (pendingSetup != null) {
                pendingSetup.pendingMergedSnapshot
                    ?: localBefore?.let { CloudSyncMerger.fromLocal(user.uid, it, user.displayName) }
            } else {
                null
            }
            val result = repo.claimUsername(
                uid = user.uid,
                rawUsername = rawUsername,
                displayName = resolvedDisplayName,
                email = user.email,
                avatarId = prefs.avatarId,
                rankTier = prefs.rankTier,
                initialSnapshot = initialSnapshot
            )
            result.onSuccess { claimed ->
                val nowMs = System.currentTimeMillis()
                sessionVerifiedCloudUid = user.uid
                if (pendingSetup != null) {
                    prefsRepository.markCloudSynced(
                        syncedAtMs = nowMs,
                        username = claimed,
                        uid = user.uid,
                        expectedLocalUpdatedAtMs = localBefore?.localUpdatedAtMs
                    )
                } else {
                    prefsRepository.setCachedUsername(claimed)
                }
                val lastMs = prefsRepository.getLastCloudSyncedMs()
                _cloudSyncState.value = CloudSyncUiState.Synced(
                    username = claimed,
                    lastSyncedMs = maxOf(lastMs, nowMs),
                    displayName = resolvedDisplayName,
                    avatarId = prefs.avatarId,
                    rankTier = prefs.rankTier,
                    needsUsernameSetup = false
                )
                multiplayerCoordinator?.onAuthChanged(user)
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
        val repo = cloudSyncRepository ?: run {
            _friendSearchResults.value = emptyList()
            _friendSearchError.value = "Friend search unavailable: Firebase isn't configured in this build."
            _isSearchingFriends.value = false
            return
        }
        friendSearchJob = viewModelScope.launch {
            _isSearchingFriends.value = true
            _friendSearchError.value = null
            val result = repo.searchUsernames(cleaned, maxResults = 10L)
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
        flushPendingCloudSync()
    }

    fun purchaseEarlyBatchUnlock() {
        _shopFeedbackMessage.value =
            "Earn ${LevelStarRating.BATCH_UNLOCK_STARS_THRESHOLD}★ in the current batch to unlock the next 100 levels. Batch unlocks cannot be bought."
    }

    fun purchaseDiamondBundle(
        bundle: DiamondBundle,
        onPurchased: (bundle: DiamondBundle) -> Unit = {}
    ) {
        viewModelScope.launch {
            val outcome = prefsRepository.buyDiamondBundle(bundle)
            val costLabel = java.text.NumberFormat.getIntegerInstance(Locale.US).format(bundle.coinCost)
            if (outcome.success) {
                onPurchased(bundle)
                _shopFeedbackMessage.value =
                    "Bought +${bundle.diamonds} 💎 for $costLabel Coins!"
                scheduleBackgroundCloudPush()
            } else {
                _shopFeedbackMessage.value =
                    "Need $costLabel Coins to buy +${bundle.diamonds} 💎."
            }
        }
    }

    fun selectReadingTheme(theme: ReadingPaperTheme) {
        viewModelScope.launch {
            prefsRepository.selectReadingTheme(theme)
            scheduleBackgroundCloudPush()
        }
    }

    fun selectReadingFont(font: ReadingFontOption) {
        viewModelScope.launch {
            prefsRepository.selectReadingFont(font)
            scheduleBackgroundCloudPush()
        }
    }

    fun setHighlighterPreferences(next: HighlighterPreferences) {
        viewModelScope.launch {
            prefsRepository.setHighlighterPreferences(next)
        }
    }

    fun claimMonthlyCalendarDay(
        onClaimed: (coinsAwarded: Int, diamondsAwarded: Int) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val outcome = prefsRepository.claimMonthlyCalendarDay()
            if (outcome.success) {
                onClaimed(outcome.coinsAwarded, outcome.diamondsAwarded)
                val diamondSuffix = if (outcome.diamondsAwarded > 0) {
                    " +${outcome.diamondsAwarded} 💎"
                } else {
                    ""
                }
                _shopFeedbackMessage.value =
                    "Day ${outcome.day}/${MonthlyCheckInSpec.CYCLE_LENGTH_DAYS} claimed: +${outcome.coinsAwarded} Coins$diamondSuffix!"
                scheduleBackgroundCloudPush()
            } else {
                _shopFeedbackMessage.value =
                    "Day ${outcome.day}/${MonthlyCheckInSpec.CYCLE_LENGTH_DAYS} already claimed. Come back tomorrow!"
            }
        }
    }

    fun onMissedDayAdRecovery(
        day: Int,
        activity: Activity? = null,
        onRecovered: (coinsAwarded: Int, diamondsAwarded: Int) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val safeDay = day.coerceIn(1, MonthlyCheckInSpec.CYCLE_LENGTH_DAYS)
            val nowMs = System.currentTimeMillis()
            val localDate = todayDateKey()
            val prefs = latestLoadedPreferences ?: prefsRepository.preferences.first()
            val calendarState = prefs.monthlyCalendarState(nowMs)
            if (safeDay !in calendarState.missedDays) {
                _shopFeedbackMessage.value = if (safeDay in calendarState.claimedDays) {
                    "Day $safeDay is already claimed."
                } else {
                    "Day $safeDay is not eligible for recovery."
                }
                return@launch
            }
            val recoveryStatus = prefs.monthlyAdRecoveryStatus(
                nowMs = nowMs,
                currentLocalDateKey = localDate
            )
            if (!recoveryStatus.canRecover) {
                _shopFeedbackMessage.value = recoveryStatus.blockReason
                    ?: "Ad recovery limit reached."
                return@launch
            }
            if (activity == null) {
                _shopFeedbackMessage.value = "Unable to open test ad right now."
                return@launch
            }
            rewardedAdManager.show(
                activity = activity,
                onRewardEarned = {
                    viewModelScope.launch {
                        val outcome = prefsRepository.claimMissedCalendarDay(
                            day = safeDay,
                            adVerified = true,
                            nowMs = System.currentTimeMillis(),
                            localDateKey = todayDateKey()
                        )
                        if (outcome.success) {
                            onRecovered(outcome.coinsAwarded, outcome.diamondsAwarded)
                            val diamondSuffix = if (outcome.diamondsAwarded > 0) {
                                " +${outcome.diamondsAwarded} 💎"
                            } else {
                                ""
                            }
                            val nextTodayUsed = recoveryStatus.todayUsed + 1
                            val nextCycleUsed = recoveryStatus.cycleUsed + 1
                            _shopFeedbackMessage.value =
                                "Day $safeDay recovered: +${outcome.coinsAwarded} Coins$diamondSuffix! " +
                                    "(Today $nextTodayUsed/${MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_DAY} · " +
                                    "Cycle $nextCycleUsed/${MonthlyCheckInSpec.MAX_AD_RECOVERIES_PER_CYCLE})"
                            scheduleBackgroundCloudPush()
                        } else {
                            _shopFeedbackMessage.value = outcome.limitReachedReason
                                ?: if (outcome.alreadyClaimed) "Day $safeDay is already claimed."
                                else "Unable to recover Day $safeDay."
                        }
                    }
                },
                onClosedWithoutReward = {
                    _shopFeedbackMessage.value = "Watch the full test ad to recover Day $safeDay."
                },
                onUnavailable = { issue ->
                    showAdIssueDialog(issue) {
                        onMissedDayAdRecovery(safeDay, activity, onRecovered)
                    }
                }
            )
        }
    }

    fun grantTestCurrency(
        coins: Int = 10_000,
        diamonds: Int = 20,
        onGranted: (updatedCoins: Int, updatedDiamonds: Int) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val (updatedCoins, updatedDiamonds) = prefsRepository.creditTestCurrency(
                coins = coins,
                diamonds = diamonds
            )
            onGranted(updatedCoins, updatedDiamonds)
            scheduleBackgroundCloudPush()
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
        launchSessionLoad { token ->
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Resuming Level $safeLevel..."
            )
            val snapshot = unfinishedLevelStore.load(safeLevel)
            if (loadingRequestToken != token) return@launchSessionLoad
            if (snapshot == null) {
                playCampaignLevel(safeLevel, onReady)
                return@launchSessionLoad
            }
            activeCampaignLevel = safeLevel
            lastPlayKind = PlayKind.LEVELS
            suppressAutoSaveForActiveLevel = false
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
                clueHelperCount = snapshot.clueHelperCount,
                clueHelperRevealedIds = snapshot.clueHelperRevealedIds,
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

    private fun buildLevelSnapshot(state: GameUiState, session: PuzzleSession): SavedLevelSnapshot {
        return SavedLevelSnapshot(
            levelNumber = session.levelSpec.levelNumber,
            session = session,
            score = state.score,
            streak = state.streak,
            bestStreak = state.bestStreak,
            mistakes = state.mistakes,
            hintsUsed = state.hintsUsed,
            clueHelperCount = state.clueHelperCount,
            clueHelperRevealedIds = state.clueHelperRevealedIds,
            revealerCount = state.revealerCount,
            shrinkCount = state.shrinkCount,
            peakShrinkPct = state.peakShrinkPct,
            activeHintZones = state.activeHintZones,
            elapsedSeconds = _elapsedSeconds.value
        )
    }

    private fun buildHuntSnapshot(
        state: GameUiState,
        session: PuzzleSession,
        id: String
    ): SavedHuntSnapshot = SavedHuntSnapshot(
        id = id,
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
        savedAtMs = System.currentTimeMillis(),
        freeHintsUsed = state.freeHintsUsed,
        freeClueHelpersUsed = state.freeClueHelpersUsed,
        freeRevealersUsed = state.freeRevealersUsed,
        adAssistsUsed = state.adAssistsUsed,
        clueHelperRevealedIds = state.clueHelperRevealedIds
    )

    fun saveActiveUnfinishedLevelIfNeeded() {
        val state = _gameState.value
        val session = state.session ?: return
        if (state.isCompleted) return

        if (session.gameMode == GameMode.LEVELS) {
            if (suppressAutoSaveForActiveLevel) return
            val hasProgress = session.targetWords.any { it.found } ||
                state.hintsUsed > 0 ||
                state.clueHelperCount > 0 ||
                state.revealerCount > 0 ||
                state.shrinkCount > 0
            if (!hasProgress) return

            val snapshot = buildLevelSnapshot(state, session)
            viewModelScope.launch {
                unfinishedLevelStore.save(snapshot)
            }
            return
        }

        if (session.gameMode == GameMode.HUNT) {
            if (suppressAutoSaveForActiveHunt) return
            // Require meaningful progress so peeking at a Hunt passage doesn't clutter the 10-slot history.
            val hasProgress = session.targetWords.any { it.found } ||
                state.hintsUsed > 0 ||
                state.freeClueHelpersUsed > 0 ||
                state.revealerCount > 0 ||
                state.shrinkCount > 0
            if (!hasProgress) return

            val targetId = state.activeSavedHuntId ?: "hunt_${java.util.UUID.randomUUID()}".also { newId ->
                _gameState.update { cur ->
                    if (cur.session === session && cur.activeSavedHuntId == null && !cur.isCompleted) {
                        cur.copy(activeSavedHuntId = newId)
                    } else {
                        cur
                    }
                }
            }
            val snapshot = buildHuntSnapshot(state, session, targetId)
            viewModelScope.launch {
                savedHuntStore.save(snapshot)
                refreshSavedHunts()
            }
        }
    }

    fun saveActiveLevelAndExit(onDone: () -> Unit) {
        val state = _gameState.value
        val session = state.session
        if (session == null || state.isCompleted || session.gameMode != GameMode.LEVELS) {
            onDone()
            return
        }
        suppressAutoSaveForActiveLevel = false
        timerJob?.cancel()
        val snapshot = buildLevelSnapshot(state, session)
        viewModelScope.launch {
            unfinishedLevelStore.save(snapshot)
            onDone()
        }
    }

    fun discardActiveLevelAndExit(onDone: () -> Unit) {
        val state = _gameState.value
        val session = state.session
        suppressAutoSaveForActiveLevel = true
        timerJob?.cancel()
        viewModelScope.launch {
            if (session != null && !state.isCompleted && session.gameMode == GameMode.LEVELS) {
                unfinishedLevelStore.clear(session.levelSpec.levelNumber)
            }
            onDone()
        }
    }

    fun saveActiveHuntAndExit(onDone: () -> Unit) {
        val state = _gameState.value
        val session = state.session
        if (session == null || state.isCompleted || session.gameMode != GameMode.HUNT) {
            onDone()
            return
        }
        suppressAutoSaveForActiveHunt = false
        timerJob?.cancel()
        val targetId = state.activeSavedHuntId ?: "hunt_${java.util.UUID.randomUUID()}"
        val snapshot = buildHuntSnapshot(state, session, targetId)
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
        suppressAutoSaveForActiveHunt = true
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
        launchSessionLoad { token ->
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Resuming saved Hunt..."
            )
            val snapshot = savedHuntStore.load(id)
            if (loadingRequestToken != token) return@launchSessionLoad
            if (snapshot == null) {
                _loadingState.value = LoadingUiState(isLoading = false)
                refreshSavedHunts()
                return@launchSessionLoad
            }
            suppressAutoSaveForActiveHunt = false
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
                huntAssistQuota = HuntDifficultyCatalog.freeAssistQuotaFor(snapshot.session.levelSpec.levelNumber),
                freeHintsUsed = snapshot.freeHintsUsed,
                freeClueHelpersUsed = snapshot.freeClueHelpersUsed,
                freeRevealersUsed = snapshot.freeRevealersUsed,
                adAssistsUsed = snapshot.adAssistsUsed,
                clueHelperCount = snapshot.freeClueHelpersUsed,
                clueHelperRevealedIds = snapshot.clueHelperRevealedIds,
                statusBanner = "Resumed saved Hunt."
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            startTimer()
            onReady()
        }
    }

    fun playCampaignLevel(level: Int = readingPreferences.value.nextRecommendedCampaignLevel, onReady: () -> Unit) {
        launchSessionLoad { token ->
            val safeLevel = level.coerceIn(1, LevelSpec.MAX_CAMPAIGN_LEVEL)
            val levelSpec = LevelSpec.forCampaignLevel(safeLevel)
            activeCampaignLevel = safeLevel
            lastPlayKind = PlayKind.LEVELS
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Opening Level $safeLevel..."
            )
            val fetched = passageRepository.fetchOfflineCampaignLevel(safeLevel)
            if (loadingRequestToken != token) return@launchSessionLoad
            val attemptIndex = prefsRepository.consumeCampaignLevelAttempt(safeLevel)
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = true,
                gameMode = GameMode.LEVELS,
                attemptIndex = attemptIndex
            )
            if (loadingRequestToken != token) return@launchSessionLoad
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playJourneyLevel(onReady: () -> Unit) {
        playCampaignLevel(readingPreferences.value.nextRecommendedCampaignLevel, onReady)
    }

    fun playDailyChallenge(
        confirmDiamondSpend: Boolean = false,
        onReady: () -> Unit
    ) {
        if (isProcessingPaidAction) return
        val dateKey = todayDateKey()
        val prefs = readingPreferences.value
        val access = globalAttemptAccess(prefs)
        when {
            access.isAlreadyCompleted -> {
                _globalChallengeMessage.value = "You already completed today's Daily Challenge ($dateKey)."
                return
            }
            access.isLockedOut -> {
                val resetLabel = GlobalChallengeSpec.formatCountdownHhMm(
                    GlobalChallengeSpec.secondsUntilNextLocalMidnight()
                )
                _globalChallengeMessage.value = "No retries left today. Resets in $resetLabel (00:00 local time)."
                return
            }
            access.diamondCost > 0 && !confirmDiamondSpend -> {
                _globalChallengeMessage.value = "Confirm spending ${access.diamondCost} 💎 to start attempt #${access.nextAttemptNumber}."
                return
            }
        }

        _globalChallengeMessage.value = null
        isProcessingPaidAction = true
        viewModelScope.launch {
            val consume = try {
                prefsRepository.consumeGlobalChallengeAttempt(
                    utcDateKey = dateKey,
                    expectedDiamondCost = access.diamondCost
                )
            } finally {
                isProcessingPaidAction = false
            }
            if (!consume.allowed) {
                _globalChallengeMessage.value = consume.reason ?: "Unable to start today's Global Challenge."
                return@launch
            }
            if (access.diamondCost > 0) {
                scheduleBackgroundCloudPush()
            }
            launchSessionLoad { token ->
                val daySeed = GlobalChallengeSpec.utcDaySeed(dateKey)
                val levelSpec = LevelSpec.forDailyChallenge(daySeed)
                lastPlayKind = PlayKind.DAILY
                _loadingState.value = LoadingUiState(
                    isLoading = true,
                    statusText = "Preparing Daily Challenge (20,000 words)..."
                )
                val fetched = passageRepository.fetchDailyChallenge(dateKey, levelSpec)
                if (loadingRequestToken != token) return@launchSessionLoad
                val session = passageRepository.buildEnrichedSession(
                    document = fetched.document,
                    levelSpec = levelSpec,
                    isJourneyMode = false,
                    gameMode = GameMode.DAILY,
                    attemptIndex = consume.attemptNumber - 1
                )
                if (loadingRequestToken != token) return@launchSessionLoad
                _loadingState.value = LoadingUiState(isLoading = false)
                activateSession(session, fetched.statusNote)
                onReady()
            }
        }
    }

    fun playCustomGame(onReady: () -> Unit) {
        playHuntMode(readingPreferences.value.selectedTheme, onReady)
    }

    private fun huntAttemptKeyFor(document: PassageDocument, level: Int): String {
        return "doc_${document.id}_lv_${level}"
    }

    fun playHuntMode(theme: PassageTheme, onReady: () -> Unit) {
        launchSessionLoad { token ->
            prefsRepository.setTheme(theme)
            if (loadingRequestToken != token) return@launchSessionLoad
            val prefs = readingPreferences.value
            val topicKey = HuntAdaptiveEngine.topicKeyFor(PassageSource.CURATED, theme)
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntDifficultyCatalog.clampLevel(prefs.customLevel)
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
            val isSwarm = theme == PassageTheme.WORD_SWARM
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = if (isSwarm) "Building Real Words..." else "Typesetting ${theme.label}..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val attemptKey = "mode_${theme.name}_lv_${effectiveLevel}"
            activeHuntAttemptKey = attemptKey
            val modeAttempt = if (isSwarm) {
                prefsRepository.consumeHuntAttempt("mode_WORD_SWARM_global")
            } else {
                prefsRepository.consumeHuntAttempt(attemptKey)
            }
            if (loadingRequestToken != token) return@launchSessionLoad
            val swarmSeed = if (isSwarm) kotlin.random.Random.nextLong() else null
            val excludedSwarmWords = if (isSwarm) recentWordSwarmTargets.toSet() else emptySet()
            val fetched = passageRepository.fetchForThemeAndLevel(
                theme = theme,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = modeAttempt,
                randomSeed = swarmSeed,
                excludeRecentWords = excludedSwarmWords
            )
            if (loadingRequestToken != token) return@launchSessionLoad
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = modeAttempt,
                allowNetworkLookup = !isSwarm,
                deterministicSeed = swarmSeed
            )
            if (loadingRequestToken != token) return@launchSessionLoad
            if (isSwarm) {
                for (target in session.targetWords) {
                    val norm = target.normalizedWord
                    if (norm.isNotBlank()) {
                        recentWordSwarmTargets.remove(norm)
                        recentWordSwarmTargets.addLast(norm)
                    }
                }
                while (recentWordSwarmTargets.size > 80) {
                    recentWordSwarmTargets.removeFirst()
                }
            }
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
        launchSessionLoad { token ->
            val online = isOnline()
            if (!online && !passageRepository.hasCachedTopicPack(topic.id)) {
                if (loadingRequestToken == token) {
                    onOfflineUnavailable(topic.title)
                }
                return@launchSessionLoad
            }
            lastSelectedTopic = topic
            lastPlayKind = PlayKind.TOPIC
            val prefs = readingPreferences.value
            val topicKey = HuntAdaptiveEngine.topicKeyFor(PassageSource.WIKIPEDIA, topic.fallbackTheme, "topic_${topic.id}")
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntDifficultyCatalog.clampLevel(prefs.customLevel)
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
            if (loadingRequestToken != token) return@launchSessionLoad
            val fetched = passageRepository.fetchForHuntTopic(
                topic = topic,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId,
                attemptIndex = topicAttempt,
                excludeDocumentIds = recentTopicIds,
                allowNetwork = online
            )
            if (loadingRequestToken != token) return@launchSessionLoad
            val recordedIds = fetched.includedDocumentIds
                .ifEmpty { listOf(fetched.document.id) }
                .distinct()
            recordedIds.forEach { docId ->
                prefsRepository.recordRecentTopicArticle(topic.id, docId)
            }
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = topicAttempt,
                allowNetworkLookup = online
            )
            if (loadingRequestToken != token) return@launchSessionLoad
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
        launchSessionLoad { token ->
            val prefs = readingPreferences.value
            val isCustom = document.source == com.example.domain.model.PassageSource.CUSTOM
            val topicKey = if (isCustom) {
                "custom"
            } else {
                HuntAdaptiveEngine.topicKeyFor(document.source, document.theme)
            }
            val hiddenTier = prefs.hiddenTierForTopic(topicKey)
            val mood = prefs.huntMood
            val effectiveLevel = HuntDifficultyCatalog.clampLevel(prefs.customLevel)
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
            if (loadingRequestToken != token) return@launchSessionLoad
            _loadingState.value = LoadingUiState(isLoading = true, statusText = "Building clues...")
            val session = passageRepository.buildEnrichedSession(
                document = document,
                levelSpec = levelSpec,
                isJourneyMode = false,
                gameMode = GameMode.HUNT,
                attemptIndex = docAttempt
            )
            if (loadingRequestToken != token) return@launchSessionLoad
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
        val selectedLevel = HuntDifficultyCatalog.clampLevel(readingPreferences.value.customLevel)
        val minWords = HuntDifficultyCatalog.minCustomWordsFor(selectedLevel)
        val wordCount = TextCleaner.countWords(rawText)
        if (wordCount < minWords) {
            onError("Please paste at least $minWords words for LV $selectedLevel (currently $wordCount).")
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
                if (!_gameState.value.isCompleted) {
                    saveActiveUnfinishedLevelIfNeeded()
                }
                val targetNext = if (nextInBatch <= visibleEnd) {
                    nextInBatch
                } else {
                    readingPreferences.value.nextRecommendedCampaignLevel
                }
                playCampaignLevel(targetNext) {}
            }
            PlayKind.DAILY -> playDailyChallenge(confirmDiamondSpend = false) {}
            PlayKind.TOPIC -> playHuntTopic(lastSelectedTopic) {}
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
        suppressAutoSaveForActiveLevel = false
        suppressAutoSaveForActiveHunt = false
        meaningLookupJob?.cancel()
        _wordMeaningState.value = null
        _elapsedSeconds.value = 0
        _gameState.value = GameUiState(
            session = session,
            statusBanner = statusBanner,
            activeHuntTopicKey = huntTopicKey,
            activeHuntHiddenTier = HuntAdaptiveEngine.clampTier(huntHiddenTier),
            activeHuntMood = huntMood,
            activeSavedHuntId = null,
            huntAssistQuota = when (session.gameMode) {
                GameMode.HUNT -> HuntDifficultyCatalog.freeAssistQuotaFor(session.levelSpec.levelNumber)
                GameMode.DAILY -> GlobalChallengeSpec.freeAssistQuota()
                GameMode.LEVELS -> HuntAssistQuota(0, 0, 0)
            }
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
        val isLikelyProperNoun = isLikelyProperNounInSession(token.normalizedWord, session)
        val articleTitle = session.document.title.takeIf { it.isNotBlank() }
        val safeSourceUrl = session.document.sourceUrl?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        meaningLookupJob?.cancel()
        _wordMeaningState.value = WordMeaningState.Loading(displayWord)
        meaningLookupJob = viewModelScope.launch {
            passageRepository.observeWordMeaning(token.text).collect { nextState ->
                _wordMeaningState.value = if (nextState is WordMeaningState.NotFound) {
                    nextState.copy(
                        isLikelyProperNoun = isLikelyProperNoun,
                        articleTitle = articleTitle,
                        sourceUrl = safeSourceUrl
                    )
                } else {
                    nextState
                }
            }
        }
    }

    private fun isLikelyProperNounInSession(normalizedWord: String, session: PuzzleSession): Boolean {
        if (normalizedWord.isBlank()) return false
        var totalCount = 0
        var capCount = 0
        var midSentenceCapCount = 0
        for (sentence in session.visibleSentences) {
            var wordIndexInSentence = 0
            for (t in sentence.tokens) {
                if (!t.isWord) continue
                if (t.normalizedWord == normalizedWord) {
                    totalCount++
                    if (t.text.firstOrNull()?.isUpperCase() == true) {
                        capCount++
                        if (wordIndexInSentence > 0) {
                            midSentenceCapCount++
                        }
                    }
                }
                wordIndexInSentence++
            }
        }
        return totalCount > 0 && capCount == totalCount && midSentenceCapCount > 0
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
        val coordinator = multiplayerCoordinator
        if (coordinator?.isInActiveMatch == true) {
            if (coordinator.hasMyTeamLockedCurrentRound()) {
                _gameState.update {
                    it.copy(statusBanner = "Clue locked! Waiting for rival's bonus timer…")
                }
                return
            }
            val activeIdx = coordinator.currentRoundIndex()
                .coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
            val activeTarget = session.targetWords.getOrNull(activeIdx) ?: return
            if (PuzzleGenerator.matchesTarget(activeTarget.normalizedWord, tappedNorm)) {
                val updatedTargets = session.targetWords.toMutableList()
                updatedTargets[activeIdx] = activeTarget.copy(
                    found = true,
                    foundTokenId = token.id
                )
                val newStreak = currentState.streak + 1
                _gameState.update {
                    it.copy(
                        session = session.copy(targetWords = updatedTargets),
                        streak = newStreak,
                        bestStreak = maxOf(it.bestStreak, newStreak),
                        activeHintZones = emptyMap(),
                        lastFoundWord = activeTarget.word,
                        wrongTokenId = null
                    )
                }
                coordinator.submitCurrentClueFind()
            } else {
                val alreadyFound = session.targetWords.any {
                    it.found && PuzzleGenerator.matchesTarget(it.normalizedWord, tappedNorm)
                }
                if (alreadyFound) return
                coordinator.recordWrongTapOnCurrentClue()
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
            return
        }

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
            val clearedCampaignLevel = session.gameMode == GameMode.LEVELS
            val isReplayOfCleared = clearedCampaignLevel &&
                session.levelSpec.levelNumber in readingPreferences.value.completedCampaignLevels
            val nextHintZones = currentState.activeHintZones - matchedTarget.id

            val finalElapsedSeconds = _elapsedSeconds.value
            val huntRewardBreakdown = if (allDone && session.gameMode == GameMode.HUNT) {
                HuntAdaptiveEngine.calculateHuntReward(
                    source = session.document.source,
                    level = session.levelSpec.levelNumber,
                    accuracyPct = accuracyPct,
                    freeHintsUsed = currentState.freeHintsUsed,
                    freeClueHelpersUsed = currentState.freeClueHelpersUsed,
                    freeRevealersUsed = currentState.freeRevealersUsed,
                    adAssistsUsed = currentState.adAssistsUsed
                )
            } else {
                null
            }
            val levelStarOutcome = if (allDone && session.gameMode == GameMode.LEVELS) {
                LevelStarRating.calculate(
                    accuracyPct = accuracyPct,
                    nonRevealerAssistsUsed = currentState.nonRevealerAssistsUsed,
                    revealerUsed = currentState.revealerUsed,
                    fullWordCount = session.fullWordCount,
                    revealerCount = currentState.revealerCount,
                    batchNumber = LevelStarRating.batchNumberForLevel(session.levelSpec.levelNumber)
                )
            } else {
                null
            }
            val dailyGlobalScore = if (allDone && session.gameMode == GameMode.DAILY) {
                GlobalChallengeEngine.calculateScore(
                    accuracyPct = accuracyPct,
                    elapsedSeconds = finalElapsedSeconds,
                    hintsUsed = currentState.freeHintsUsed,
                    revealersUsed = currentState.freeRevealersUsed
                )
            } else {
                null
            }
            val dailyCoinsReward = dailyGlobalScore?.let { GlobalChallengeEngine.coinsRewardForScore(it) }
            val coinsAwarded = if (allDone) {
                when {
                    huntRewardBreakdown != null -> huntRewardBreakdown.netCoins
                    session.gameMode == GameMode.LEVELS -> 0 // Credited atomically via Option A mastery payout
                    dailyCoinsReward != null -> dailyCoinsReward
                    else -> HuntCoinEconomy.rewardForCompletedSession(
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
                    score = dailyGlobalScore ?: (it.score + pointsEarned),
                    streak = newStreak,
                    bestStreak = maxOf(it.bestStreak, newStreak),
                    activeHintZones = nextHintZones,
                    lastFoundWord = matchedTarget.word,
                    elapsedSeconds = if (allDone) finalElapsedSeconds else it.elapsedSeconds,
                    isCompleted = allDone,
                    wrongTokenId = null,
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
                    lastLevelCappedByRevealer = if (allDone) (levelStarOutcome?.cappedByRevealer ?: false) else false,
                    lastLevelMasteryTier = if (allDone) (levelStarOutcome?.masteryTier ?: LevelMasteryTier.NONE) else LevelMasteryTier.NONE,
                    lastLevelIsBestKept = false,
                    lastLevelBestStars = 0,
                    lastLevelBestAccuracyPct = 0
                )
            }
            val coordinator = multiplayerCoordinator
            val isMultiplayer = coordinator?.isInActiveMatch == true
            if (isMultiplayer) {
                // Active Vs-Mode matches are handled exclusively above via sticky single-clue claimRoundFind.
                return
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
                                coinsEarned = 0,
                                starsEarned = levelStarOutcome?.stars ?: LevelStarRating.MAX_STARS,
                                masteryDiamondsCandidate = levelStarOutcome?.masteryDiamonds ?: 0,
                                masteryTierEarned = levelStarOutcome?.masteryTier ?: LevelMasteryTier.NONE,
                                accuracyPct = accuracyPct,
                                assistsUsed = currentState.hintsUsed,
                                useOptionAMasteryPayout = true,
                                fullWordCount = session.fullWordCount
                            )
                            _gameState.update {
                                it.copy(
                                    unlockedNewBatch = it.unlockedNewBatch || outcome.unlockedNewBatch,
                                    coinsEarned = outcome.coinsAwarded,
                                    diamondsEarned = outcome.diamondsAwarded,
                                    lastLevelStarsEarned = outcome.starsEarned,
                                    lastLevelMasteryDiamonds = outcome.masteryDiamondsAwarded,
                                    lastLevelMasteryTier = outcome.masteryTierEarned,
                                    lastLevelIsBestKept = outcome.isBestKept,
                                    lastLevelBestStars = outcome.bestStars,
                                    lastLevelBestAccuracyPct = outcome.bestAccuracyPct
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
                            val utcKey = todayDateKey()
                            val yUtcKey = yesterdayDateKey()
                            val prefsNow = readingPreferences.value
                            val globalScore = dailyGlobalScore ?: GlobalChallengeEngine.calculateScore(
                                accuracyPct = accuracyPct,
                                elapsedSeconds = finalElapsedSeconds,
                                hintsUsed = currentState.freeHintsUsed,
                                revealersUsed = currentState.freeRevealersUsed
                            )
                            val rewardCoins = dailyCoinsReward ?: GlobalChallengeEngine.coinsRewardForScore(globalScore)
                            val nextStreakEstimate = when (prefsNow.dailySolvedDate) {
                                utcKey -> prefsNow.dailyStreak.coerceAtLeast(1)
                                yUtcKey -> prefsNow.dailyStreak + 1
                                else -> 1
                            }
                            val updatedBadge = RankBadgeEngine.resolveBadge(
                                totalCampaignStars = prefsNow.campaignLevelStars.values.sum(),
                                onlineWins = prefsNow.wins,
                                onlinePoints = prefsNow.onlinePoints + GlobalChallengeSpec.COMPLETION_ONLINE_POINTS,
                                dailyStreak = nextStreakEstimate
                            )
                            prefsRepository.recordGlobalChallengeCompleted(
                                utcDateKey = utcKey,
                                yesterdayUtcKey = yUtcKey,
                                score = globalScore,
                                accuracyPct = accuracyPct,
                                elapsedSeconds = finalElapsedSeconds,
                                coinsEarned = rewardCoins,
                                onlinePointsBonus = GlobalChallengeSpec.COMPLETION_ONLINE_POINTS,
                                newRankTier = updatedBadge.tierName
                            )
                            val signedInUser = authRepository.currentUser.value
                            val username = when (val cs = _cloudSyncState.value) {
                                is CloudSyncUiState.Synced -> cs.username
                                is CloudSyncUiState.Error -> cs.username
                                else -> runCatching { prefsRepository.getCachedUsername() }.getOrDefault("")
                            }.trim()
                            if (signedInUser != null && CloudSyncMerger.isValidUsername(username) && isOnline()) {
                                val safeDisplay = prefsNow.displayName
                                    .ifBlank { signedInUser.displayName.orEmpty() }
                                    .ifBlank { username }
                                dailyChallengeRepository?.submitEntry(
                                    utcDateKey = utcKey,
                                    username = username,
                                    displayName = safeDisplay,
                                    avatarId = prefsNow.avatarId,
                                    rankTier = updatedBadge.tierName,
                                    score = globalScore,
                                    accuracyPct = accuracyPct,
                                    hintsUsed = currentState.hintsUsed,
                                    elapsedSeconds = finalElapsedSeconds
                                )?.onSuccess {
                                    lastLeaderboardDateKey = null
                                    lastLeaderboardLimit = 0
                                    lastLeaderboardFetchedAtMs = 0L
                                    runCatching { prefsRepository.clearCachedGlobalLeaderboard() }
                                    if (_globalLeaderboardState.value is GlobalLeaderboardUiState.Loaded) {
                                        refreshGlobalLeaderboard(force = true)
                                    } else {
                                        _globalLeaderboardState.value = GlobalLeaderboardUiState.Idle
                                    }
                                }
                            }
                        }
                        GameMode.HUNT -> {
                            currentState.activeSavedHuntId?.let { savedId ->
                                savedHuntStore.delete(savedId)
                                refreshSavedHunts()
                            }
                            prefsRepository.recordHuntSolved(
                                coinsEarned = coinsAwarded,
                                topicKey = currentState.activeHuntTopicKey,
                                newHiddenTier = if (session.document.source == PassageSource.CUSTOM) null else nextHuntTier
                            )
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

        val coordinator = multiplayerCoordinator
        val isVsMatch = coordinator?.isInActiveMatch == true
        if (isVsMatch && coordinator != null) {
            if (coordinator.hasMyTeamLockedCurrentRound()) {
                _gameState.update {
                    it.copy(statusBanner = "Clue already locked! Wait for the next clue.")
                }
                onResult(false)
                return
            }
            val activeIdx = coordinator.currentRoundIndex()
                .coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
            val activeTarget = session.targetWords.getOrNull(activeIdx) ?: run {
                onResult(false)
                return
            }
            val quote = coordinator.quoteNextAssist(VsAssistType.HINT)
            val applyVsHint: () -> Unit = {
                val latest = _gameState.value
                val latestSession = latest.session
                if (latestSession != null && !latest.isCompleted && latest.activeHintZones.isEmpty()) {
                    val hintWindowWords = SmartShrinkEngine.hintWindowWordsForPassage(latestSession.fullWordCount)
                    val seedKey = "${latestSession.document.id}_vs_${activeIdx}_${activeTarget.id}_${latest.hintsUsed}"
                    val zoneTokenIds = SmartShrinkEngine.buildHintWindowTokenIds(
                        visibleSentences = latestSession.visibleSentences,
                        targetNormalizedWord = activeTarget.normalizedWord,
                        windowWordCount = hintWindowWords,
                        seedKey = seedKey
                    )
                    coordinator.recordAssistUsed(VsAssistType.HINT, usesFreeAllowance = quote.usesFreeAllowance)
                    _gameState.update {
                        it.copy(
                            activeHintZones = mapOf(activeTarget.id to zoneTokenIds),
                            hintsUsed = it.hintsUsed + 1,
                            freeHintsUsed = if (quote.usesFreeAllowance) it.freeHintsUsed + 1 else it.freeHintsUsed,
                            statusBanner = if (quote.usesFreeAllowance) {
                                "Private hint applied (free)."
                            } else {
                                "Private hint applied (-${quote.diamondCost} 💎)."
                            }
                        )
                    }
                    onResult(true)
                } else {
                    onResult(false)
                }
            }
            if (quote.usesFreeAllowance || quote.diamondCost <= 0) {
                applyVsHint()
            } else {
                isProcessingPaidAction = true
                viewModelScope.launch {
                    try {
                        val outcome = prefsRepository.spendDiamonds(quote.diamondCost)
                        if (!outcome.success) {
                            _gameState.update {
                                it.copy(
                                    statusBanner = "Need ${quote.diamondCost} 💎 for the next hint (you have ${outcome.diamondsRemaining})."
                                )
                            }
                            onResult(false)
                        } else {
                            applyVsHint()
                        }
                    } finally {
                        isProcessingPaidAction = false
                    }
                }
            }
            return
        }

        val nextTarget = session.targetWords.firstOrNull { !it.found } ?: run {
            onResult(false)
            return
        }
        val isHuntStyleAssists = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY
        if (isHuntStyleAssists && currentState.remainingFreeHints <= 0) {
            _gameState.update {
                it.copy(
                    statusBanner = if (session.gameMode == GameMode.DAILY &&
                        !GlobalChallengeSpec.canWatchAdAssist(true, currentState.adAssistsUsed)
                    ) {
                        "Daily ad cap reached (${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY})."
                    } else {
                        "No free Hints left. Tap Ad +1 Hint to earn one."
                    }
                )
            }
            onResult(false)
            return
        }

        val cost = when (session.gameMode) {
            GameMode.HUNT, GameMode.DAILY -> 0
            GameMode.LEVELS -> HuntCoinEconomy.nextLevelsHintCoinCost(currentState.highlighterCount)
        }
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
                            freeHintsUsed = if (isHuntStyleAssists) it.freeHintsUsed + 1 else it.freeHintsUsed,
                            score = (it.score - 20).coerceAtLeast(0),
                            statusBanner = "Find your word into highlighted words."
                        )
                    }
                    saveActiveUnfinishedLevelIfNeeded()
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

    /**
     * Progressive Clue Helper assist: works across Meaningful Words, Topics,
     * Lorem Ipsum, Gibberish, Custom pasted paragraphs, and Campaign Levels.
     * Hunt consumes free quota at 0c; Levels/Daily charge Coin doubling cost (40 -> 80 -> ...).
     */
    fun onUseClueHelper(onResult: (Boolean) -> Unit = {}) {
        onUseClueHelperForTarget(targetId = null, onResult = onResult)
    }

    fun onUseClueHelperForTarget(
        targetId: String?,
        onResult: (Boolean) -> Unit = {}
    ) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        if (currentState.isCompleted || isProcessingPaidAction) {
            onResult(false)
            return
        }
        val coordinator = multiplayerCoordinator
        if (coordinator?.isInActiveMatch == true) {
            if (coordinator.hasMyTeamLockedCurrentRound()) {
                _gameState.update {
                    it.copy(statusBanner = "Clue already locked! Wait for the next clue.")
                }
                onResult(false)
                return
            }
            val activeIdx = coordinator.currentRoundIndex()
                .coerceIn(0, (session.targetWords.size - 1).coerceAtLeast(0))
            val activeTarget = session.targetWords.getOrNull(activeIdx) ?: run {
                onResult(false)
                return
            }
            if (!ClueHelperEngine.isEligibleTarget(activeTarget, currentState.clueHelperRevealedIds)) {
                _gameState.update {
                    it.copy(
                        statusBanner = if (activeTarget.clueKind == WordClueKind.DIRECT) {
                            "Direct words are already shown."
                        } else {
                            "Clue Helper already solved this clue."
                        }
                    )
                }
                onResult(false)
                return
            }
            val quote = coordinator.quoteNextAssist(VsAssistType.CLUE_HELPER)
            val applyVsBoost: () -> Unit = {
                val latest = _gameState.value
                if (!latest.isCompleted && activeTarget.id !in latest.clueHelperRevealedIds) {
                    val solvedText = ClueHelperEngine.buildSolvedClueText(activeTarget)
                    coordinator.recordAssistUsed(VsAssistType.CLUE_HELPER, usesFreeAllowance = quote.usesFreeAllowance)
                    _gameState.update {
                        it.copy(
                            hintsUsed = it.hintsUsed + 1,
                            clueHelperCount = it.clueHelperCount + 1,
                            freeClueHelpersUsed = if (quote.usesFreeAllowance) it.freeClueHelpersUsed + 1 else it.freeClueHelpersUsed,
                            clueHelperRevealedIds = it.clueHelperRevealedIds + activeTarget.id,
                            statusBanner = solvedText
                        )
                    }
                    onResult(true)
                } else {
                    onResult(false)
                }
            }
            if (quote.usesFreeAllowance || quote.diamondCost <= 0) {
                applyVsBoost()
            } else {
                isProcessingPaidAction = true
                viewModelScope.launch {
                    try {
                        val outcome = prefsRepository.spendDiamonds(quote.diamondCost)
                        if (!outcome.success) {
                            _gameState.update {
                                it.copy(
                                    statusBanner = "Need ${quote.diamondCost} 💎 for Clue Helper (you have ${outcome.diamondsRemaining})."
                                )
                            }
                            onResult(false)
                        } else {
                            applyVsBoost()
                        }
                    } finally {
                        isProcessingPaidAction = false
                    }
                }
            }
            return
        }

        val isHuntStyleAssists = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY
        if (isHuntStyleAssists && currentState.huntAssistQuota.clueHelpers <= 0) {
            _gameState.update {
                it.copy(statusBanner = "Clue Helper unlocks at Hunt LV 1+.")
            }
            onResult(false)
            return
        }
        if (isHuntStyleAssists && currentState.remainingFreeClueHelpers <= 0) {
            _gameState.update {
                it.copy(
                    statusBanner = "No free Clue Helpers left. Tap Ad +1 Clue to earn one."
                )
            }
            onResult(false)
            return
        }

        val eligibleTargets = session.targetWords.filter {
            ClueHelperEngine.isEligibleTarget(it, currentState.clueHelperRevealedIds)
        }
        val target = if (targetId != null) {
            val requested = session.targetWords.firstOrNull { it.id == targetId }
            when {
                requested == null || requested.found -> {
                    onResult(false)
                    return
                }
                requested.clueKind == WordClueKind.DIRECT -> {
                    _gameState.update {
                        it.copy(statusBanner = "Direct words are already shown.")
                    }
                    onResult(false)
                    return
                }
                requested.id in currentState.clueHelperRevealedIds -> {
                    _gameState.update {
                        it.copy(statusBanner = "Clue Helper already solved this clue.")
                    }
                    onResult(false)
                    return
                }
                else -> requested
            }
        } else {
            val activeTargetId = currentState.activeHintZones.keys.firstOrNull()
            eligibleTargets.firstOrNull { it.id == activeTargetId }
                ?: eligibleTargets.firstOrNull()
                ?: run {
                    _gameState.update {
                        it.copy(statusBanner = "No remaining clues need Clue Helper.")
                    }
                    onResult(false)
                    return
                }
        }

        val cost = when (session.gameMode) {
            GameMode.HUNT, GameMode.DAILY -> 0
            GameMode.LEVELS -> HuntCoinEconomy.nextLevelsClueHelperCoinCost(currentState.clueHelperCount)
        }
        val applyBoost: () -> Unit = {
            val latest = _gameState.value
            val latestSession = latest.session
            if (latestSession != null && !latest.isCompleted && target.id !in latest.clueHelperRevealedIds) {
                val solvedText = ClueHelperEngine.buildSolvedClueText(target)
                _gameState.update {
                    it.copy(
                        hintsUsed = it.hintsUsed + 1,
                        clueHelperCount = it.clueHelperCount + 1,
                        freeClueHelpersUsed = if (isHuntStyleAssists) it.freeClueHelpersUsed + 1 else it.freeClueHelpersUsed,
                        clueHelperRevealedIds = it.clueHelperRevealedIds + target.id,
                        score = (it.score - 25).coerceAtLeast(0),
                        statusBanner = solvedText
                    )
                }
                saveActiveUnfinishedLevelIfNeeded()
                onResult(true)
            } else {
                onResult(false)
            }
        }

        if (cost <= 0) {
            applyBoost()
            return
        }

        isProcessingPaidAction = true
        viewModelScope.launch {
            try {
                val outcome = prefsRepository.spendCoins(cost)
                if (!outcome.success) {
                    _gameState.update {
                        it.copy(
                            statusBanner = "Need $cost coins for Clue Helper (you have ${outcome.coinsRemaining})."
                        )
                    }
                    onResult(false)
                } else {
                    applyBoost()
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
        if (multiplayerCoordinator?.isInActiveMatch == true) {
            _gameState.update {
                it.copy(statusBanner = "Revealer is disabled in Vs matches.")
            }
            onResult(false)
            return
        }
        if (currentState.activeHintZones.isNotEmpty()) {
            _gameState.update {
                it.copy(statusBanner = "Find the highlighted word first.")
            }
            onResult(false)
            return
        }
        val isHuntStyleAssists = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY
        if (isHuntStyleAssists) {
            if (currentState.huntAssistQuota.revealers <= 0) {
                _gameState.update {
                    it.copy(statusBanner = "Free Revealer unlocks at LV 5+.")
                }
                onResult(false)
                return
            }
            if (currentState.remainingFreeRevealers <= 0) {
                _gameState.update {
                    it.copy(
                        statusBanner = if (session.gameMode == GameMode.DAILY &&
                            !GlobalChallengeSpec.canWatchAdAssist(true, currentState.adAssistsUsed)
                        ) {
                            "Daily ad cap reached (${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY})."
                        } else {
                            "No free Revealers left. Tap Ad +1 Reveal to earn one."
                        }
                    )
                }
                onResult(false)
                return
            }
        }
        val targetToReveal = session.targetWords.firstOrNull { !it.found }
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

        if (isHuntStyleAssists) {
            val latest = _gameState.value
            if (latest.session != null && !latest.isCompleted) {
                _gameState.update {
                    it.copy(
                        activeHintZones = mapOf(targetToReveal.id to setOf(exactToken.id)),
                        hintsUsed = it.hintsUsed + 1,
                        revealerCount = it.revealerCount + 1,
                        freeRevealersUsed = it.freeRevealersUsed + 1,
                        statusBanner = "Word revealed, find and tap it."
                    )
                }
                saveActiveUnfinishedLevelIfNeeded()
                onResult(true)
            } else {
                onResult(false)
            }
            return
        }

        if (session.gameMode == GameMode.LEVELS) {
            val cost = HuntCoinEconomy.nextLevelsRevealerCoinCost(currentState.revealerCount)
            isProcessingPaidAction = true
            viewModelScope.launch {
                try {
                    val outcome = prefsRepository.spendCoins(cost)
                    if (!outcome.success) {
                        _gameState.update {
                            it.copy(
                                statusBanner = "Need $cost coins for Revealer (you have ${outcome.coinsRemaining})."
                            )
                        }
                        onResult(false)
                    } else {
                        val latest = _gameState.value
                        if (latest.session != null && !latest.isCompleted && latest.activeHintZones.isEmpty()) {
                            _gameState.update {
                                it.copy(
                                    activeHintZones = mapOf(targetToReveal.id to setOf(exactToken.id)),
                                    hintsUsed = it.hintsUsed + 1,
                                    revealerCount = it.revealerCount + 1,
                                    statusBanner = "Word revealed, find and tap it."
                                )
                            }
                            saveActiveUnfinishedLevelIfNeeded()
                            onResult(true)
                        } else {
                            onResult(false)
                        }
                    }
                } finally {
                    isProcessingPaidAction = false
                }
            }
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
                    if (latest.session != null && !latest.isCompleted && latest.activeHintZones.isEmpty()) {
                        _gameState.update {
                            it.copy(
                                activeHintZones = mapOf(targetToReveal.id to setOf(exactToken.id)),
                                hintsUsed = it.hintsUsed + 1,
                                revealerCount = it.revealerCount + 1,
                                statusBanner = "Word revealed, find and tap it."
                            )
                        }
                        saveActiveUnfinishedLevelIfNeeded()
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

    fun onWatchAdForHint(activity: Activity?, onResult: (Boolean) -> Unit = {}) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        val isHuntStyle = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY
        if (!isHuntStyle || currentState.isCompleted || multiplayerCoordinator?.isInActiveMatch == true) {
            onResult(false)
            return
        }
        if (currentState.remainingFreeHints > 0) {
            onUseHint(onResult)
            return
        }
        if (currentState.activeHintZones.isNotEmpty()) {
            _gameState.update { it.copy(statusBanner = "Find the highlighted word first.") }
            onResult(false)
            return
        }
        val isDaily = session.gameMode == GameMode.DAILY
        if (!GlobalChallengeSpec.canWatchAdAssist(isDaily, currentState.adAssistsUsed)) {
            _gameState.update {
                it.copy(
                    statusBanner = "Daily ad cap reached (${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY})."
                )
            }
            onResult(false)
            return
        }
        val nextTarget = session.targetWords.firstOrNull { !it.found } ?: run {
            onResult(false)
            return
        }
        val seedKey = "${session.document.id}_${session.levelSpec.levelNumber}_${nextTarget.id}_${currentState.hintsUsed}"
        rewardedAdManager.show(
            activity = activity,
            onRewardEarned = {
                val latest = _gameState.value
                val latestSession = latest.session
                if (latestSession != null && !latest.isCompleted && latest.activeHintZones.isEmpty()) {
                    val targetToHint = latestSession.targetWords.firstOrNull { it.id == nextTarget.id && !it.found }
                        ?: latestSession.targetWords.firstOrNull { !it.found }
                    if (targetToHint != null) {
                        val hintWindowWords = SmartShrinkEngine.hintWindowWordsForPassage(latestSession.fullWordCount)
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
                                adAssistsUsed = it.adAssistsUsed + 1,
                                score = (it.score - 20).coerceAtLeast(0),
                                statusBanner = "Ad reward: +1 Hint applied! Find your word."
                            )
                        }
                        saveActiveUnfinishedLevelIfNeeded()
                        onResult(true)
                        return@show
                    }
                }
                onResult(false)
            },
            onClosedWithoutReward = {
                _gameState.update { it.copy(statusBanner = "Watch the full test ad to earn +1 Hint.") }
                onResult(false)
            },
            onUnavailable = { issue ->
                showAdIssueDialog(issue) {
                    onWatchAdForHint(activity, onResult)
                }
                onResult(false)
            }
        )
    }

    fun onWatchAdForClueHelper(
        activity: Activity?,
        targetId: String?,
        onResult: (Boolean) -> Unit = {}
    ) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        if (session.gameMode != GameMode.HUNT || currentState.isCompleted || multiplayerCoordinator?.isInActiveMatch == true) {
            onResult(false)
            return
        }
        if (currentState.huntAssistQuota.clueHelpers <= 0) {
            _gameState.update { it.copy(statusBanner = "Clue Helper unlocks at Hunt LV 1+.") }
            onResult(false)
            return
        }
        if (currentState.remainingFreeClueHelpers > 0) {
            onUseClueHelperForTarget(targetId, onResult)
            return
        }
        val target = if (targetId != null) {
            session.targetWords.firstOrNull { it.id == targetId }
        } else {
            session.targetWords.firstOrNull {
                ClueHelperEngine.isEligibleTarget(it, currentState.clueHelperRevealedIds)
            }
        }
        if (target == null || !ClueHelperEngine.isEligibleTarget(target, currentState.clueHelperRevealedIds)) {
            _gameState.update {
                it.copy(statusBanner = "Tap an unsolved non-direct clue to earn +1 Clue Helper.")
            }
            onResult(false)
            return
        }
        rewardedAdManager.show(
            activity = activity,
            onRewardEarned = {
                val latest = _gameState.value
                if (latest.session != null && !latest.isCompleted && target.id !in latest.clueHelperRevealedIds) {
                    val solvedText = ClueHelperEngine.buildSolvedClueText(target)
                    _gameState.update {
                        it.copy(
                            hintsUsed = it.hintsUsed + 1,
                            clueHelperCount = it.clueHelperCount + 1,
                            adAssistsUsed = it.adAssistsUsed + 1,
                            clueHelperRevealedIds = it.clueHelperRevealedIds + target.id,
                            score = (it.score - 25).coerceAtLeast(0),
                            statusBanner = "Ad reward: $solvedText"
                        )
                    }
                    saveActiveUnfinishedLevelIfNeeded()
                    onResult(true)
                } else {
                    onResult(false)
                }
            },
            onClosedWithoutReward = {
                _gameState.update { it.copy(statusBanner = "Watch the full test ad to earn +1 Clue Helper.") }
                onResult(false)
            },
            onUnavailable = { issue ->
                showAdIssueDialog(issue) {
                    onWatchAdForClueHelper(activity, targetId, onResult)
                }
                onResult(false)
            }
        )
    }

    fun onWatchAdForExactReveal(activity: Activity?, onResult: (Boolean) -> Unit = {}) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        val isHuntStyle = session.gameMode == GameMode.HUNT || session.gameMode == GameMode.DAILY
        if (!isHuntStyle || currentState.isCompleted || multiplayerCoordinator?.isInActiveMatch == true) {
            onResult(false)
            return
        }
        if (currentState.huntAssistQuota.revealers <= 0) {
            _gameState.update { it.copy(statusBanner = "Free Revealer unlocks at LV 5+.") }
            onResult(false)
            return
        }
        if (currentState.remainingFreeRevealers > 0) {
            onExactReveal(onResult)
            return
        }
        if (currentState.activeHintZones.isNotEmpty()) {
            _gameState.update { it.copy(statusBanner = "Find the highlighted word first.") }
            onResult(false)
            return
        }
        val isDaily = session.gameMode == GameMode.DAILY
        if (!GlobalChallengeSpec.canWatchAdAssist(isDaily, currentState.adAssistsUsed)) {
            _gameState.update {
                it.copy(
                    statusBanner = "Daily ad cap reached (${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY}/${GlobalChallengeSpec.MAX_AD_ASSISTS_PER_DAY})."
                )
            }
            onResult(false)
            return
        }
        val targetToReveal = session.targetWords.firstOrNull { !it.found } ?: run {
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
        rewardedAdManager.show(
            activity = activity,
            onRewardEarned = {
                val latest = _gameState.value
                if (latest.session != null && !latest.isCompleted) {
                    _gameState.update {
                        it.copy(
                            activeHintZones = mapOf(targetToReveal.id to setOf(exactToken.id)),
                            hintsUsed = it.hintsUsed + 1,
                            revealerCount = it.revealerCount + 1,
                            adAssistsUsed = it.adAssistsUsed + 1,
                            statusBanner = "Ad reward: +1 Reveal applied! Tap the word."
                        )
                    }
                    saveActiveUnfinishedLevelIfNeeded()
                    onResult(true)
                } else {
                    onResult(false)
                }
            },
            onClosedWithoutReward = {
                _gameState.update { it.copy(statusBanner = "Watch the full test ad to earn +1 Reveal.") }
                onResult(false)
            },
            onUnavailable = { issue ->
                showAdIssueDialog(issue) {
                    onWatchAdForExactReveal(activity, onResult)
                }
                onResult(false)
            }
        )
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

    // --- Multiplayer (Unified Sticky Single-Clue PvP 1v1 & TvT 2v2) Public Actions ---

    private fun currentOnlineProfile(): Triple<String, String, String> {
        val user = authUser.value
        val prefs = readingPreferences.value
        val activeName = when (val s = cloudSyncState.value) {
            is CloudSyncUiState.Synced -> s.username
            is CloudSyncUiState.Error -> s.username
            else -> ""
        }
        val display = prefs.displayName.ifBlank { user?.displayName?.ifBlank { "Reader" } ?: "Reader" }
        return Triple(activeName, display, prefs.avatarId)
    }

    fun mpQuoteNextAssist(assistType: VsAssistType): VsAssistCostQuote? =
        multiplayerCoordinator?.takeIf { it.isInActiveMatch }?.quoteNextAssist(assistType)

    fun consumeMpNavigationEvent() { multiplayerCoordinator?.consumeNavigationEvent() }
    fun clearMpError() {
        _mpUnavailableError.value = null
        multiplayerCoordinator?.clearError()
    }
    fun clearMpInviteFeedback() { multiplayerCoordinator?.clearInviteFeedback() }

    private fun requireMpCoordinator(): MultiplayerCoordinator? =
        multiplayerCoordinator ?: run {
            _mpUnavailableError.value = "Multiplayer is unavailable because Firebase isn't configured in this build."
            null
        }

    fun create1v1DuelRoom(autoInviteFriend: UsernameSearchResult? = null) {
        val (username, display, avatarId) = currentOnlineProfile()
        requireMpCoordinator()?.create1v1Room(username, display, autoInviteFriend, hostAvatarId = avatarId)
    }

    fun create2v2TvTRoom(stakeCoins: Int = 0) {
        val (username, display, avatarId) = currentOnlineProfile()
        requireMpCoordinator()?.create2v2Room(stakeCoins, username, display, hostAvatarId = avatarId)
    }

    fun swapMpPlayerTeam(targetUid: String, toTeam: String) {
        requireMpCoordinator()?.swapPlayerTeam(targetUid, toTeam)
    }

    fun sendMpInvite(target: UsernameSearchResult, teamSlot: String = "B") {
        val (username, _, avatarId) = currentOnlineProfile()
        val activeRoom = mpActiveRoom.value
        if (activeRoom == null) {
            create1v1DuelRoom(autoInviteFriend = target)
        } else {
            requireMpCoordinator()?.sendInvite(username, target, teamSlot, fromAvatarId = avatarId)
        }
    }

    fun send1v1Invite(target: UsernameSearchResult) {
        sendMpInvite(target, teamSlot = "B")
    }

    fun accept1v1Invite(invite: MultiplayerInviteDoc) {
        val (username, display, avatarId) = currentOnlineProfile()
        requireMpCoordinator()?.acceptInvite(invite, username, display, myAvatarId = avatarId)
    }

    fun decline1v1Invite(inviteId: String) { multiplayerCoordinator?.declineInvite(inviteId) }
    fun joinDuelRoomByCode(code: String) { requireMpCoordinator()?.joinRoomByCode(code) }
    fun updateMpRoomConfig(transform: (MultiplayerRoomConfig) -> MultiplayerRoomConfig) {
        multiplayerCoordinator?.updateConfig(transform)
    }
    fun updateOnlineProfile(displayName: String, avatarId: String) {
        viewModelScope.launch {
            prefsRepository.setProfileDisplayName(displayName)
            prefsRepository.setProfileAvatarId(avatarId)
            scheduleBackgroundCloudPush()
        }
    }
    fun hostStartLoadingMpPassage() { requireMpCoordinator()?.hostStartLoadingPassage() }
    fun retryGuestMpPassageLoad() { requireMpCoordinator()?.retryGuestPassageLoad() }
    fun leaveOrCancelMpRoom() { multiplayerCoordinator?.leaveOrCancelRoom() }
    fun forfeitActiveMultiplayerMatch() { multiplayerCoordinator?.forfeitActiveMatch() }
    fun requestMpRematch() {
        val (username, display, avatarId) = currentOnlineProfile()
        requireMpCoordinator()?.requestRematch(username, display, myAvatarId = avatarId)
    }
    fun exitMpResults() { multiplayerCoordinator?.exitResultsToOnline() }

    fun refreshOfflineDictStatus(allowManifestRefresh: Boolean = true) {
        if (offlineDictJob?.isActive == true) return
        viewModelScope.launch {
            val status = passageRepository.getOfflineDictStatus(allowManifestRefresh = allowManifestRefresh)
            if (offlineDictJob?.isActive != true) {
                _offlineDictStatus.value = status
            }
        }
    }

    fun refreshCachedCdnVersion() {
        viewModelScope.launch {
            val version = cdnPackManager.getCachedManifestVersion()
            _cdnRefreshState.update { current ->
                if (current.contentVersion == version) current else current.copy(contentVersion = version)
            }
        }
    }

    fun refreshCdnDataFromSettings(onFeedback: (String) -> Unit = {}) {
        if (_cdnRefreshState.value.isRefreshing) return
        val app = getApplication<Application>()
        if (!isOnline()) {
            val msg = app.getString(com.example.R.string.settings_cdn_refresh_offline)
            _cdnRefreshState.update {
                it.copy(status = CdnRefreshStatus.OFFLINE, errorDetail = null)
            }
            onFeedback(msg)
            return
        }

        _cdnRefreshState.update {
            it.copy(status = CdnRefreshStatus.REFRESHING, errorDetail = null)
        }
        viewModelScope.launch {
            val result = cdnPackManager.forceRefreshManifestFromNetwork()
            result.onSuccess { manifest ->
                _cdnRefreshState.value = CdnRefreshUiState(
                    status = CdnRefreshStatus.UPDATED,
                    contentVersion = manifest.contentVersion,
                    errorDetail = null
                )
                refreshOfflineDictStatus(allowManifestRefresh = false)
                onFeedback(app.getString(com.example.R.string.settings_cdn_refresh_success, manifest.contentVersion))
            }.onFailure { err ->
                val detail = err.message?.takeIf { it.isNotBlank() } ?: "network error"
                val latestCached = cdnPackManager.getCachedManifestVersion()
                _cdnRefreshState.update {
                    it.copy(
                        status = CdnRefreshStatus.ERROR,
                        contentVersion = latestCached ?: it.contentVersion,
                        errorDetail = detail
                    )
                }
                onFeedback(app.getString(com.example.R.string.settings_cdn_refresh_failed, detail))
            }
        }
    }

    fun startOfflineDictionaryDownload() {
        if (offlineDictJob?.isActive == true) return
        if (!isOnline()) {
            _offlineDictStatus.update {
                it.copy(
                    isDownloading = false,
                    activePackLabel = null,
                    errorMessage = "No internet connection. Connect and try again."
                )
            }
            return
        }
        offlineDictJob = viewModelScope.launch {
            _offlineDictStatus.update {
                it.copy(isDownloading = true, activePackLabel = "manifest", errorMessage = null, isStatusLoaded = true)
            }
            try {
                val result = passageRepository.downloadOfflineDictionaryPacks { progress ->
                    if (offlineDictJob?.isActive == true || !progress.isDownloading) {
                        _offlineDictStatus.value = progress
                    }
                }
                result.onSuccess { finalStatus ->
                    _offlineDictStatus.value = finalStatus
                }.onFailure { err ->
                    val latest = passageRepository.getOfflineDictStatus(allowManifestRefresh = false)
                    _offlineDictStatus.value = latest.copy(
                        isDownloading = false,
                        activePackLabel = null,
                        errorMessage = err.message ?: "Download failed. Try again."
                    )
                }
                passageRepository.reloadCachedSwarmWordlist()
            } catch (_: CancellationException) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    val latest = passageRepository.getOfflineDictStatus(allowManifestRefresh = false)
                    _offlineDictStatus.value = latest.copy(
                        isDownloading = false,
                        activePackLabel = null,
                        errorMessage = null
                    )
                    passageRepository.reloadCachedSwarmWordlist()
                }
            } finally {
                offlineDictJob = null
            }
        }
    }

    fun stopOfflineDictionaryDownload() {
        passageRepository.cancelOfflineDictionaryDownload()
        offlineDictJob?.cancel()
        _offlineDictStatus.update {
            it.copy(
                isDownloading = false,
                activePackLabel = null,
                errorMessage = null,
                isStatusLoaded = true
            )
        }
    }

    fun cancelOfflineDictionaryDownload() {
        passageRepository.cancelOfflineDictionaryDownload()
        val prevJob = offlineDictJob
        offlineDictJob = null
        prevJob?.cancel()
        viewModelScope.launch {
            runCatching { prevJob?.join() }
            val resetStatus = passageRepository.resetOfflineDictionaryDownload()
            _offlineDictStatus.value = resetStatus.copy(
                isDownloading = false,
                activePackLabel = null,
                errorMessage = null,
                isStatusLoaded = true
            )
        }
    }

    fun clearMemoryCaches() {
        passageRepository.clearMemoryCaches()
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        wrongFlashJob?.cancel()
        meaningLookupJob?.cancel()
        cloudSyncJob?.cancel()
        autoSyncObserverJob?.cancel()
        networkCallback?.let { cb ->
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        connectivityManager = null
        friendSearchJob?.cancel()
        offlineDictJob?.cancel()
        multiplayerCoordinator?.release()
        rewardedAdManager.release()
        authRepository.release()
        passageRepository.clearMemoryCaches()
    }
}
