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
import com.example.domain.model.Difficulty
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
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
    val loadingSource: PassageSource? = null,
    val errorMessage: String? = null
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

    private var timerJob: Job? = null
    private var wrongFlashJob: Job? = null
    private var lastSourceUsed: PassageSource = PassageSource.CURATED
    private var lastTopicUsed: String? = null

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepository.setFontSize(sizeSp) }
    }

    fun setUseSerif(useSerif: Boolean) {
        viewModelScope.launch { prefsRepository.setUseSerif(useSerif) }
    }

    fun setDifficulty(difficulty: Difficulty) {
        viewModelScope.launch { prefsRepository.setDifficulty(difficulty) }
        val active = _gameState.value.session
        if (active != null && !_gameState.value.isCompleted && _gameState.value.mistakes == 0 && _gameState.value.score == 0) {
            startSessionWithDocument(active.document, difficulty = difficulty)
        }
    }

    fun setDisplayMode(mode: TargetDisplayMode) {
        viewModelScope.launch { prefsRepository.setDisplayMode(mode) }
        _gameState.update { state ->
            val currentSession = state.session ?: return@update state
            state.copy(session = currentSession.copy(displayMode = mode))
        }
    }

    fun startCuratedPassage(document: PassageDocument) {
        lastSourceUsed = document.source
        lastTopicUsed = null
        startSessionWithDocument(document)
    }

    fun fetchAndStartSource(
        source: PassageSource,
        topicQuery: String? = null,
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            lastSourceUsed = source
            lastTopicUsed = topicQuery?.takeIf { it.isNotBlank() }
            _loadingState.value = LoadingUiState(isLoading = true, loadingSource = source)
            val result = passageRepository.fetchFromSource(source, topicQuery)
            _loadingState.value = LoadingUiState(isLoading = false)
            startSessionWithDocument(
                document = result.document,
                statusBanner = result.statusNote
            )
            onReady()
        }
    }

    fun startCustomPassage(
        title: String,
        rawText: String,
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        val wordCount = TextCleaner.countWords(rawText)
        if (wordCount < 40) {
            onError("Please paste at least 40 words so we can pick enough target words.")
            return
        }
        val doc = passageRepository.createCustomDocument(title, rawText)
        lastSourceUsed = PassageSource.CUSTOM
        lastTopicUsed = null
        startSessionWithDocument(doc)
        onReady()
    }

    fun loadNextFromCurrentSource() {
        val currentDoc = _gameState.value.session?.document
        if (lastSourceUsed == PassageSource.CURATED || lastSourceUsed == PassageSource.CUSTOM) {
            val pool = curatedPassages.filter { it.id != currentDoc?.id }
            val next = pool.randomOrNull() ?: curatedPassages.first()
            startCuratedPassage(next)
        } else {
            fetchAndStartSource(lastSourceUsed, lastTopicUsed) {}
        }
    }

    fun replayCurrentPassage() {
        val doc = _gameState.value.session?.document ?: return
        startSessionWithDocument(doc)
    }

    private fun startSessionWithDocument(
        document: PassageDocument,
        difficulty: Difficulty = readingPreferences.value.difficulty,
        displayMode: TargetDisplayMode = readingPreferences.value.displayMode,
        statusBanner: String? = null
    ) {
        val session = PuzzleGenerator.buildSession(
            document = document,
            difficulty = difficulty,
            displayMode = displayMode
        )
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
            !it.found && it.normalizedWord == tappedNorm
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
            }
        } else {
            // Ignore accidental re-tap on an already found target word
            val alreadyFound = session.targetWords.any {
                it.found && it.normalizedWord == tappedNorm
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
        // Prefer a sentence currently visible in the passage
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
                statusBanner = "Condensed to ${shrunkSession.visibleWordCount} words — all remaining target words preserved."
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

    fun clearLoadingError() {
        _loadingState.update { it.copy(errorMessage = null) }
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
