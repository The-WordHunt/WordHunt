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
import com.example.data.local.SavedLevelSnapshot
import com.example.data.local.SavedLevelSummary
import com.example.data.local.UnfinishedLevelStore
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
import com.example.data.repository.PassageRepository
import com.example.domain.engine.HuntNewsCatalog
import com.example.domain.engine.HuntNewsTopic
import com.example.domain.engine.HuntTopic
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.engine.StarRatingEngine
import com.example.domain.engine.TextCleaner
import com.example.domain.model.GameMode
import com.example.domain.model.HuntCoinEconomy
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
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
    val shrinkCount: Int = 0,
    val peakShrinkPct: Int = 0,
    val activeHintZones: Map<String, Set<String>> = emptyMap(),
    val wrongTokenId: String? = null,
    val lastFoundWord: String? = null,
    val elapsedSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val statusBanner: String? = null,
    val earnedStars: Int = 0,
    val unlockedNextLevel: Boolean = false,
    val unlockedNewBatch: Boolean = false,
    val completionAccuracyPct: Int = 100,
    val coinsEarned: Int = 0
) {
    val activeHintTokenIds: Set<String>
        get() = if (activeHintZones.isEmpty()) emptySet() else activeHintZones.values.flatten().toSet()

    val hasActiveHint: Boolean
        get() = activeHintZones.isNotEmpty()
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

    private var isProcessingPaidAction = false

    private enum class PlayKind { LEVELS, HUNT, TOPIC, NEWS_TOPIC, DEEP_READ, LOREM, DAILY }

    private var timerJob: Job? = null
    private var wrongFlashJob: Job? = null
    private var meaningLookupJob: Job? = null
    private var newsPrewarmJob: Job? = null
    private var lastPlayKind: PlayKind = PlayKind.HUNT
    private var lastSelectedTopic: HuntTopic = HuntTopicsCatalog.all.first()
    private var lastSelectedNewsTopic: HuntNewsTopic = HuntNewsCatalog.all.first()
    private var activeCampaignLevel: Int = 1
    private var wordSwarmAttemptCount: Int = 0
    private var activeHuntAttemptKey: String? = null

    init {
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

    fun buyBonusStars(starCount: Int = 1) {
        purchaseBonusStars(starCount)
    }

    fun clearShopFeedback() {
        _shopFeedbackMessage.value = null
    }

    fun purchaseBonusStars(starCount: Int) {
        viewModelScope.launch {
            val outcome = prefsRepository.purchaseBonusStars(starCount)
            if (outcome.success) {
                if (outcome.unlockedNewBatch) {
                    if (outcome.unlockedBatchEndLevel < LevelSpec.MAX_CAMPAIGN_LEVEL) {
                        val nextBatchStart = outcome.unlockedBatchEndLevel + 1
                        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching { cdnPackManager.prewarmCampaignBatchFileOnly(nextBatchStart) }
                        }
                    }
                    _shopFeedbackMessage.value =
                        "Bought +${outcome.starsPurchased} ★! Unlocked Levels up to ${outcome.unlockedBatchEndLevel}."
                } else {
                    _shopFeedbackMessage.value =
                        "Bought +${outcome.starsPurchased} ★! Batch progress: ${outcome.activeBatchStars}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} ★."
                }
            } else {
                _shopFeedbackMessage.value = "Not enough Coins or all levels are already unlocked."
            }
        }
    }

    fun purchaseDiamonds(diamondCount: Int) {
        viewModelScope.launch {
            val outcome = prefsRepository.purchaseDiamonds(diamondCount)
            _shopFeedbackMessage.value = if (outcome.success) {
                "Bought +${outcome.diamondsPurchased} 💎! Total Diamonds: ${outcome.totalDiamonds}."
            } else {
                "Not enough Coins to buy Diamonds."
            }
        }
    }

    fun claimDailyFreeCoins() {
        viewModelScope.launch {
            val outcome = prefsRepository.claimDailyFreeCoins()
            _shopFeedbackMessage.value = if (outcome.success) {
                "Claimed +${outcome.coinsAwarded} Coins! Come back in 24 hours."
            } else {
                val totalMinutes = ((outcome.remainingCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                val hours = totalMinutes / 60L
                val mins = totalMinutes % 60L
                "Already claimed. Next free Coins in ${hours}h ${mins}m."
            }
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
            shrinkCount = state.shrinkCount,
            peakShrinkPct = state.peakShrinkPct,
            activeHintZones = state.activeHintZones,
            elapsedSeconds = _elapsedSeconds.value
        )
        viewModelScope.launch {
            unfinishedLevelStore.save(snapshot)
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
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = prefs.customLevel,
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
            val attemptKey = "mode_${theme.name}_lv_${prefs.customLevel}"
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
            activateSession(session, fetched.statusNote)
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
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = prefs.customLevel,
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
            activateSession(session, fetched.statusNote)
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
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = prefs.customLevel,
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
            activateSession(session, fetched.statusNote)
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
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = prefs.customLevel,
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
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playSpecificPassage(document: PassageDocument, onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val isCustom = document.source == com.example.domain.model.PassageSource.CUSTOM
            val levelSpec = LevelSpec.forCustomDifficulty(
                customLevel = prefs.customLevel,
                displayMode = TargetDisplayMode.MIXED,
                theme = document.theme,
                isCustomParagraph = isCustom
            )
            lastPlayKind = PlayKind.HUNT
            val attemptKey = huntAttemptKeyFor(document, prefs.customLevel)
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
            activateSession(session, null)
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
            activateSession(rebuilt, null)
        }
    }

    private fun activateSession(session: PuzzleSession, statusBanner: String?) {
        meaningLookupJob?.cancel()
        _wordMeaningState.value = null
        _elapsedSeconds.value = 0
        _gameState.value = GameUiState(
            session = session,
            statusBanner = statusBanner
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
            val stars = StarRatingEngine.computeStars(
                accuracyPct = accuracyPct,
                hintsUsed = currentState.hintsUsed,
                shrinkCount = currentState.shrinkCount,
                peakShrinkPct = currentState.peakShrinkPct,
                levelDifficultyScore = session.levelSpec.difficultyProfile.difficultyScore
            )
            val clearedCampaignLevel = session.gameMode == GameMode.LEVELS
            val nextHintZones = currentState.activeHintZones - matchedTarget.id

            val finalElapsedSeconds = _elapsedSeconds.value
            val coinsAwarded = if (allDone) {
                HuntCoinEconomy.rewardForCompletedSession(
                    gameMode = session.gameMode,
                    source = session.document.source,
                    customLevel = session.levelSpec.levelNumber,
                    fullWordCount = session.fullWordCount,
                    hintsUsed = currentState.hintsUsed,
                    shrinkCount = currentState.shrinkCount
                )
            } else {
                0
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
                    earnedStars = if (allDone) stars else it.earnedStars,
                    unlockedNextLevel = if (allDone) clearedCampaignLevel else it.unlockedNextLevel,
                    completionAccuracyPct = accuracyPct,
                    coinsEarned = if (allDone) coinsAwarded else 0
                )
            }
            if (!allDone) {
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
                                earnedStars = stars,
                                coinsEarned = coinsAwarded
                            )
                            if (outcome.unlockedNewBatch) {
                                _gameState.update { it.copy(unlockedNewBatch = true) }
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
                            prefsRepository.recordDailySolved(
                                dateKey = todayDateKey(),
                                yesterdayKey = yesterdayDateKey(),
                                accuracyPct = accuracyPct,
                                elapsedSeconds = finalElapsedSeconds,
                                coinsEarned = coinsAwarded
                            )
                        }
                        GameMode.HUNT -> {
                            prefsRepository.recordHuntSolved(coinsEarned = coinsAwarded)
                        }
                    }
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
                            score = (it.score - 20).coerceAtLeast(0),
                            statusBanner = if (cost > 0) {
                                "Hint active (-$cost coins). Find the highlighted word to unlock the next hint."
                            } else {
                                "Hint active — find the highlighted word to unlock the next hint."
                            }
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

    fun onShrinkPassage(onResult: (Boolean) -> Unit = {}) {
        val currentState = _gameState.value
        val session = currentState.session ?: run {
            onResult(false)
            return
        }
        if (currentState.isCompleted || isProcessingPaidAction || !SmartShrinkEngine.canShrinkMore(session)) {
            onResult(false)
            return
        }

        val previewShrunk = SmartShrinkEngine.applyNextShrink(session, currentState.shrinkCount)
        if (previewShrunk.visibleSentences.size >= session.visibleSentences.size) {
            onResult(false)
            return
        }
        val cost = HuntCoinEconomy.nextShrinkCoinCost(currentState.shrinkCount, session.fullWordCount)

        val applyShrink: () -> Unit = {
            val latest = _gameState.value
            val latestSession = latest.session
            if (latestSession != null && !latest.isCompleted && SmartShrinkEngine.canShrinkMore(latestSession)) {
                val shrunkSession = SmartShrinkEngine.applyNextShrink(latestSession, latest.shrinkCount)
                if (shrunkSession.visibleSentences.size < latestSession.visibleSentences.size) {
                    val removedPct = if (shrunkSession.fullWordCount > 0) {
                        (((shrunkSession.fullWordCount - shrunkSession.visibleWordCount).toFloat() /
                            shrunkSession.fullWordCount.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    val visibleTokenIds = shrunkSession.visibleSentences
                        .flatMap { it.tokens }
                        .mapTo(HashSet()) { it.id }
                    val updatedHintZones = latest.activeHintZones.mapValues { (targetId, tokenIds) ->
                        if (tokenIds.all { it in visibleTokenIds }) {
                            tokenIds
                        } else {
                            val target = shrunkSession.targetWords.firstOrNull { it.id == targetId }
                            if (target != null) {
                                SmartShrinkEngine.buildHintWindowTokenIds(
                                    visibleSentences = shrunkSession.visibleSentences,
                                    targetNormalizedWord = target.normalizedWord,
                                    windowWordCount = SmartShrinkEngine.hintWindowWordsForPassage(shrunkSession.fullWordCount),
                                    seedKey = "${shrunkSession.document.id}_${shrunkSession.levelSpec.levelNumber}_${target.id}_${latest.hintsUsed}_${latest.shrinkCount + 1}"
                                )
                            } else {
                                emptySet()
                            }
                        }
                    }.filterValues { it.isNotEmpty() }

                    val cutPct = if (latest.shrinkCount < StarRatingEngine.MAX_LEVEL_SHRINKS) 20 else 10
                    _gameState.update {
                        it.copy(
                            session = shrunkSession,
                            activeHintZones = updatedHintZones,
                            shrinkCount = it.shrinkCount + 1,
                            peakShrinkPct = maxOf(it.peakShrinkPct, removedPct),
                            statusBanner = if (cost > 0) {
                                "Shrunk ~$cutPct% (-$cost coins) to ${shrunkSession.visibleWordCount} words."
                            } else {
                                "Shrunk ~$cutPct% to ${shrunkSession.visibleWordCount} words — all remaining targets preserved."
                            }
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
            applyShrink()
            return
        }

        isProcessingPaidAction = true
        viewModelScope.launch {
            try {
                val outcome = prefsRepository.spendCoins(cost)
                if (!outcome.success) {
                    _gameState.update {
                        it.copy(
                            statusBanner = "Need $cost coins to shrink (you have ${outcome.coinsRemaining})."
                        )
                    }
                    onResult(false)
                } else {
                    applyShrink()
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

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        wrongFlashJob?.cancel()
        meaningLookupJob?.cancel()
    }
}
