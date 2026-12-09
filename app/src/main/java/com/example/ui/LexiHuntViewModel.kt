package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LexiHuntDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.PassageRepository
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.SmartShrinkEngine
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageFontOption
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GameUiState(
    val session: PuzzleSession? = null,
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val mistakes: Int = 0,
    val hintsUsed: Int = 0,
    val shrinkCount: Int = 0,
    val hintedSentenceIndex: Int? = null,
    val wrongTokenId: String? = null,
    val lastFoundWord: String? = null,
    val elapsedSeconds: Int = 0,
    val isCompleted: Boolean = false,
    val statusBanner: String? = null
)

data class LoadingUiState(
    val isLoading: Boolean = false,
    val statusText: String = "Preparing passage..."
)

class LexiHuntViewModel(application: Application) : AndroidViewModel(application) {

    private val database = LexiHuntDatabase.getInstance(application)
    private val passageRepository = PassageRepository(database.passageCacheDao())
    private val prefsRepository = PreferencesRepository(application)

    val readingPreferences: StateFlow<ReadingPreferences> = prefsRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ReadingPreferences()
        )

    val curatedPassages: List<PassageDocument> = passageRepository.getCuratedPassages()

    val recentCachedPassages: StateFlow<List<PassageDocument>> = passageRepository.recentCachedPassages
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _loadingState = MutableStateFlow(LoadingUiState())
    val loadingState: StateFlow<LoadingUiState> = _loadingState.asStateFlow()

    private enum class PlayKind { JOURNEY, CUSTOM, LOREM }

    private var timerJob: Job? = null
    private var wrongFlashJob: Job? = null
    private var lastPlayKind: PlayKind = PlayKind.JOURNEY

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepository.setFontSize(sizeSp) }
    }

    fun setFontOption(option: PassageFontOption) {
        viewModelScope.launch { prefsRepository.setFontOption(option) }
    }

    fun setCustomLevel(level: Int) {
        viewModelScope.launch { prefsRepository.setCustomLevel(level) }
    }

    fun setTheme(theme: PassageTheme) {
        viewModelScope.launch { prefsRepository.setTheme(theme) }
    }

    fun setDisplayMode(mode: TargetDisplayMode) {
        viewModelScope.launch { prefsRepository.setDisplayMode(mode) }
    }

    fun playJourneyLevel(onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val levelSpec = LevelSpec.forJourneyLevel(prefs.journeyLevel)
            lastPlayKind = PlayKind.JOURNEY
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Preparing Level ${levelSpec.levelNumber}..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val fetched = passageRepository.fetchForThemeAndLevel(
                theme = PassageTheme.MIXED,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId
            )
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = true
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playCustomGame(onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val levelSpec = LevelSpec.forCustomDifficulty(prefs.customLevel, prefs.displayMode)
            lastPlayKind = PlayKind.CUSTOM
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Curating ${prefs.selectedTheme.shortLabel} passage..."
            )
            val currentDocId = _gameState.value.session?.document?.id
            val fetched = passageRepository.fetchForThemeAndLevel(
                theme = prefs.selectedTheme,
                levelSpec = levelSpec,
                excludeDocumentId = currentDocId
            )
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playLoremScramble(onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val levelSpec = LevelSpec.forCustomDifficulty(prefs.customLevel, TargetDisplayMode.JUMBLED)
            lastPlayKind = PlayKind.LOREM
            _loadingState.value = LoadingUiState(
                isLoading = true,
                statusText = "Mixing Lorem Scramble..."
            )
            val fetched = passageRepository.fetchForThemeAndLevel(
                theme = PassageTheme.GIBBERISH,
                levelSpec = levelSpec
            )
            val session = passageRepository.buildEnrichedSession(
                document = fetched.document,
                levelSpec = levelSpec,
                isJourneyMode = false
            )
            _loadingState.value = LoadingUiState(isLoading = false)
            activateSession(session, fetched.statusNote)
            onReady()
        }
    }

    fun playSpecificPassage(document: PassageDocument, onReady: () -> Unit) {
        viewModelScope.launch {
            val prefs = readingPreferences.value
            val levelSpec = LevelSpec.forCustomDifficulty(prefs.customLevel, prefs.displayMode)
            lastPlayKind = PlayKind.CUSTOM
            _loadingState.value = LoadingUiState(isLoading = true, statusText = "Building clues...")
            val session = passageRepository.buildEnrichedSession(
                document = document,
                levelSpec = levelSpec,
                isJourneyMode = false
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
            PlayKind.JOURNEY -> playJourneyLevel {}
            PlayKind.CUSTOM -> playCustomGame {}
            PlayKind.LOREM -> playLoremScramble {}
        }
    }

    fun replayCurrentPassage() {
        val session = _gameState.value.session ?: return
        viewModelScope.launch {
            val rebuilt = passageRepository.buildEnrichedSession(
                document = session.document,
                levelSpec = session.levelSpec,
                isJourneyMode = session.isJourneyMode
            )
            activateSession(rebuilt, null)
        }
    }

    private fun activateSession(session: PuzzleSession, statusBanner: String?) {
        _gameState.value = GameUiState(
            session = session,
            statusBanner = statusBanner
        )
        startTimer()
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

            val clearHint = currentState.hintedSentenceIndex != null &&
                currentState.hintedSentenceIndex in matchedTarget.sentenceIndices

            val updatedSession = session.copy(targetWords = updatedTargets)
            _gameState.update {
                it.copy(
                    session = updatedSession,
                    score = it.score + pointsEarned,
                    streak = newStreak,
                    bestStreak = maxOf(it.bestStreak, newStreak),
                    hintedSentenceIndex = if (clearHint) null else it.hintedSentenceIndex,
                    lastFoundWord = matchedTarget.word,
                    isCompleted = allDone,
                    wrongTokenId = null
                )
            }
            if (allDone) {
                timerJob?.cancel()
                viewModelScope.launch {
                    prefsRepository.recordPuzzleSolved(isJourneyMode = session.isJourneyMode)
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
                delay(650)
                _gameState.update { state ->
                    if (state.wrongTokenId == token.id) state.copy(wrongTokenId = null) else state
                }
            }
        }
    }

    fun onUseHint() {
        val currentState = _gameState.value
        val session = currentState.session ?: return
        if (currentState.isCompleted) return

        val nextTarget = session.targetWords.firstOrNull { !it.found } ?: return
        val visibleSentenceIds = session.visibleSentences.map { it.index }.toSet()
        val hintSentence = nextTarget.sentenceIndices.firstOrNull { it in visibleSentenceIds }
            ?: nextTarget.sentenceIndices.firstOrNull()

        _gameState.update {
            it.copy(
                hintedSentenceIndex = hintSentence,
                hintsUsed = it.hintsUsed + 1,
                score = (it.score - 20).coerceAtLeast(0)
            )
        }
    }

    fun onShrinkPassage() {
        val currentState = _gameState.value
        val session = currentState.session ?: return
        if (currentState.isCompleted || session.shrinkLevel == ShrinkLevel.FOCUSED) return

        val shrunkSession = SmartShrinkEngine.applyNextShrink(session)
        _gameState.update {
            it.copy(
                session = shrunkSession,
                shrinkCount = it.shrinkCount + 1,
                statusBanner = "Condensed to ${shrunkSession.visibleWordCount} words — all remaining targets preserved."
            )
        }
    }

    fun onRestoreFullText() {
        val currentState = _gameState.value
        val session = currentState.session ?: return
        if (session.shrinkLevel == ShrinkLevel.FULL) return

        val restored = SmartShrinkEngine.applyShrinkLevel(session, ShrinkLevel.FULL)
        _gameState.update {
            it.copy(
                session = restored,
                statusBanner = "Restored full ${restored.fullWordCount}-word passage."
            )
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
                _gameState.update { state ->
                    if (!state.isCompleted && state.session != null) {
                        state.copy(elapsedSeconds = state.elapsedSeconds + 1)
                    } else {
                        state
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        wrongFlashJob?.cancel()
    }
}
