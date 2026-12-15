package com.example.data.repository

import android.content.Context
import com.example.data.local.CachedPassageEntity
import com.example.data.local.CuratedPassages
import com.example.data.local.PassageCacheDao
import com.example.data.remote.GutendexRemoteSource
import com.example.data.remote.OpenAlexRemoteSource
import com.example.data.remote.WikiRemoteSource
import com.example.data.remote.WordClueEnricher
import com.example.data.remote.WordMeaningState
import com.example.domain.engine.HuntTopic
import com.example.domain.engine.HuntTopicsCatalog
import com.example.domain.engine.LoremScrambleGenerator
import com.example.domain.engine.OfflineLevelsSource
import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.TextCleaner
import com.example.domain.engine.TopicSourceBias
import com.example.domain.engine.WordSwarmGenerator
import com.example.domain.model.GameMode
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.abs

data class FetchResult(
    val document: PassageDocument,
    val usedFallback: Boolean = false,
    val statusNote: String? = null
)

class PassageRepository(
    context: Context,
    private val cacheDao: PassageCacheDao,
    private val wikiSource: WikiRemoteSource = WikiRemoteSource(),
    private val gutendexSource: GutendexRemoteSource = GutendexRemoteSource(),
    private val openAlexSource: OpenAlexRemoteSource = OpenAlexRemoteSource(),
    private val clueEnricher: WordClueEnricher = WordClueEnricher()
) {
    private val appContext = context.applicationContext
    private val offlineLevelsSource = OfflineLevelsSource(appContext)
    private val wordSwarmGenerator = WordSwarmGenerator(appContext)

    suspend fun lookupWordMeaning(word: String): WordMeaningState {
        OfflineLexicon.ensureLoaded(appContext)
        return clueEnricher.lookupWordMeaning(word)
    }

    val recentCachedPassages: Flow<List<PassageDocument>> =
        cacheDao.observeRecentPassages().map { list -> list.map { it.toDomain() } }

    fun getCuratedPassages(): List<PassageDocument> = CuratedPassages.all

    /**
     * 100% offline level loader for Levels mode (1..10,000).
     */
    suspend fun fetchOfflineCampaignLevel(level: Int): FetchResult {
        val doc = offlineLevelsSource.loadLevelPassage(level)
        return FetchResult(document = doc)
    }

    /**
     * Deterministic Daily Edition passage for a given date key (YYYY-MM-DD).
     */
    suspend fun fetchDailyChallenge(dateKey: String, levelSpec: LevelSpec): FetchResult {
        val seed = abs(dateKey.hashCode())
        val themePool = PassageTheme.entries.filter {
            it != PassageTheme.MIXED &&
                it != PassageTheme.GIBBERISH &&
                it != PassageTheme.LOREM_IPSUM &&
                it != PassageTheme.WORD_SWARM
        }
        val dailyTheme = themePool[seed % themePool.size]
        val keyword = dailyTheme.keywords[seed % dailyTheme.keywords.size]

        val remoteAttempt = runCatching {
            wikiSource.searchTopicPassage(
                query = keyword,
                simpleEnglish = false,
                theme = dailyTheme
            )
        }
        remoteAttempt.onSuccess { doc ->
            val dailyDoc = doc.copy(
                id = "daily_${dateKey}_${doc.id}",
                subtitle = "Daily Edition · $dateKey · ${doc.wordCount} words"
            )
            cacheDao.upsertPassage(CachedPassageEntity.fromDomain(dailyDoc))
            return FetchResult(document = dailyDoc)
        }

        // Offline deterministic fallback using date seed
        val curated = CuratedPassages.all[seed % CuratedPassages.all.size]
        val dummySupplement = OfflineLevelsSource.generateDummyOfflinePassage(
            level = (seed % 50) + 1,
            targetWords = 1_100
        )
        val combinedBody = "${curated.cleanedBody}\n\n${dummySupplement.cleanedBody}"
        val cleaned = TextCleaner.cleanCustomText(combinedBody, maxWords = levelSpec.maxPassageWords)
        return FetchResult(
            document = curated.copy(
                id = "daily_offline_$dateKey",
                subtitle = "Daily Offline Edition · $dateKey · ${TextCleaner.countWords(cleaned)} words",
                cleanedBody = cleaned,
                wordCount = TextCleaner.countWords(cleaned)
            ),
            usedFallback = true,
            statusNote = "Offline mode — loaded today's Daily Edition."
        )
    }

    suspend fun fetchForThemeAndLevel(
        theme: PassageTheme,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null,
        attemptIndex: Int = 0
    ): FetchResult {
        if (theme == PassageTheme.LOREM_IPSUM) {
            return FetchResult(LoremScrambleGenerator.generateLoremDocument(levelSpec))
        }
        if (theme == PassageTheme.GIBBERISH) {
            return FetchResult(LoremScrambleGenerator.generateGibberishDocument(levelSpec))
        }
        if (theme == PassageTheme.WORD_SWARM) {
            return FetchResult(wordSwarmGenerator.generateDocument(levelSpec, attemptIndex))
        }

        val effectiveTheme = if (theme == PassageTheme.MIXED) {
            PassageTheme.entries.filter {
                it != PassageTheme.MIXED &&
                    it != PassageTheme.GIBBERISH &&
                    it != PassageTheme.LOREM_IPSUM &&
                    it != PassageTheme.WORD_SWARM
            }.random()
        } else {
            theme
        }

        val keyword = effectiveTheme.keywords.random()
        val wordCap = levelSpec.maxPassageWords
        val remoteAttempt = runCatching {
            when (effectiveTheme) {
                PassageTheme.LITERATURE -> {
                    if (levelSpec.levelNumber % 2 == 0) {
                        gutendexSource.fetchClassicExcerpt(keyword, effectiveTheme, maxWords = wordCap)
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap)
                    }
                }
                PassageTheme.ASTRONOMY, PassageTheme.BIOLOGY, PassageTheme.TECHNOLOGY -> {
                    if (levelSpec.targetWordCount >= 8 && levelSpec.levelNumber % 4 == 0) {
                        runCatching { openAlexSource.fetchOpenAccessAbstract(keyword, effectiveTheme) }
                            .getOrElse { wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap) }
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap)
                    }
                }
                PassageTheme.HISTORY -> {
                    wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap)
                }
                PassageTheme.WORLD -> {
                    if (levelSpec.levelNumber % 3 == 0) {
                        runCatching { wikiSource.fetchRandomPassage(isNews = true, theme = effectiveTheme, maxWords = wordCap) }
                            .getOrElse { wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap) }
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap)
                    }
                }
                PassageTheme.MIXED -> {
                    wikiSource.fetchRandomPassage(simpleEnglish = false, theme = effectiveTheme, maxWords = wordCap)
                }
                PassageTheme.WORD_SWARM -> {
                    wordSwarmGenerator.generateDocument(levelSpec, attemptIndex)
                }
                PassageTheme.LOREM_IPSUM -> {
                    LoremScrambleGenerator.generateLoremDocument(levelSpec)
                }
                PassageTheme.GIBBERISH -> {
                    LoremScrambleGenerator.generateGibberishDocument(levelSpec)
                }
            }
        }

        remoteAttempt.onSuccess { doc ->
            cacheDao.upsertPassage(CachedPassageEntity.fromDomain(doc))
            return FetchResult(doc)
        }

        val cached = cacheDao.getLatestByTheme(effectiveTheme.name)?.toDomain()
            ?.takeIf { it.id != excludeDocumentId }
        if (cached != null) {
            return FetchResult(
                document = cached,
                usedFallback = true,
                statusNote = "Offline mode — loaded a saved ${effectiveTheme.shortLabel} passage."
            )
        }

        val curatedPool = CuratedPassages.all.filter { it.id != excludeDocumentId }
        val themeMatch = curatedPool.filter { it.theme == effectiveTheme }.randomOrNull()
            ?: curatedPool.randomOrNull()
            ?: CuratedPassages.all.first()

        return FetchResult(
            document = themeMatch,
            usedFallback = true,
            statusNote = "Offline mode — loaded a curated ${themeMatch.theme.shortLabel} passage."
        )
    }

    suspend fun fetchForHuntTopic(
        topic: HuntTopic,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null
    ): FetchResult {
        val activeTopic = if (topic.id == "surprise_mix") {
            HuntTopicsCatalog.all.filter { it.id != "surprise_mix" }.random()
        } else {
            topic
        }
        val keyword = activeTopic.keywords.random()
        val theme = activeTopic.fallbackTheme

        val wordCap = levelSpec.maxPassageWords
        val remoteAttempt = runCatching {
            when (activeTopic.sourceBias) {
                TopicSourceBias.LITERATURE -> {
                    if (levelSpec.levelNumber % 2 == 0) {
                        gutendexSource.fetchClassicExcerpt(keyword, theme, maxWords = wordCap)
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = theme, maxWords = wordCap)
                    }
                }
                TopicSourceBias.RESEARCH -> {
                    if (levelSpec.levelNumber >= 5) {
                        runCatching { openAlexSource.fetchOpenAccessAbstract(keyword, theme) }
                            .getOrElse { wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = theme, maxWords = wordCap) }
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = theme, maxWords = wordCap)
                    }
                }
                TopicSourceBias.NEWS -> {
                    runCatching { wikiSource.fetchRandomPassage(isNews = true, theme = theme, maxWords = wordCap) }
                        .getOrElse { wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = theme, maxWords = wordCap) }
                }
                TopicSourceBias.WIKI, TopicSourceBias.MIXED -> {
                    wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = theme, maxWords = wordCap)
                }
            }
        }

        remoteAttempt.onSuccess { doc ->
            val taggedDoc = doc.copy(
                subtitle = "${activeTopic.title} · ${doc.wordCount} words"
            )
            cacheDao.upsertPassage(CachedPassageEntity.fromDomain(taggedDoc))
            return FetchResult(taggedDoc)
        }

        val cached = cacheDao.getLatestByTheme(theme.name)?.toDomain()
            ?.takeIf { it.id != excludeDocumentId }
        if (cached != null) {
            return FetchResult(
                document = cached,
                usedFallback = true,
                statusNote = "Offline mode — loaded a saved ${activeTopic.title} passage."
            )
        }

        val curatedPool = CuratedPassages.all.filter { it.id != excludeDocumentId }
        val themeMatch = curatedPool.filter { it.theme == theme }.randomOrNull()
            ?: curatedPool.randomOrNull()
            ?: CuratedPassages.all.first()

        return FetchResult(
            document = themeMatch,
            usedFallback = true,
            statusNote = "Offline mode — loaded a curated ${activeTopic.title} passage."
        )
    }

    suspend fun buildEnrichedSession(
        document: PassageDocument,
        levelSpec: LevelSpec,
        isJourneyMode: Boolean,
        gameMode: GameMode = if (isJourneyMode) GameMode.LEVELS else GameMode.HUNT,
        attemptIndex: Int = 0
    ): PuzzleSession {
        OfflineLexicon.ensureLoaded(appContext)
        val baseSession = PuzzleGenerator.buildSession(
            document = document,
            levelSpec = levelSpec,
            isJourneyMode = isJourneyMode,
            gameMode = gameMode,
            attemptIndex = attemptIndex
        )
        val enrichedTargets = clueEnricher.enrichTargets(
            targets = baseSession.targetWords,
            handcraftedClues = document.handcraftedClues,
            allowNetworkLookup = gameMode != GameMode.LEVELS
        )
        return baseSession.copy(targetWords = enrichedTargets)
    }

    fun createCustomDocument(titleInput: String, rawBody: String): PassageDocument {
        val cleaned = TextCleaner.cleanCustomText(
            rawBody,
            maxWords = com.example.domain.engine.HuntDifficultyCatalog.CUSTOM_PARAGRAPH_WORD_LIMIT
        )
        val count = TextCleaner.countWords(cleaned)
        val cleanTitle = titleInput.trim().ifBlank { "Reader Submission" }
        return PassageDocument(
            id = "custom_${System.currentTimeMillis()}",
            title = cleanTitle,
            subtitle = "Custom Dispatch • $count words",
            source = PassageSource.CUSTOM,
            theme = PassageTheme.MIXED,
            cleanedBody = cleaned,
            wordCount = count
        )
    }
}
