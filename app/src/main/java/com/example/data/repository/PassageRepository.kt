package com.example.data.repository

import android.content.Context
import com.example.data.local.CachedPassageEntity
import com.example.data.local.CuratedPassages
import com.example.data.local.PassageCacheDao
import com.example.data.local.WordMeaningCacheDao
import com.example.data.remote.ArxivRemoteSource
import com.example.data.remote.EuropePmcRemoteSource
import com.example.data.remote.GutendexRemoteSource
import com.example.data.remote.OpenAlexRemoteSource
import com.example.data.remote.RssNewsRemoteSource
import com.example.data.remote.RssTopicCategory
import com.example.data.remote.SpaceflightNewsSource
import com.example.data.remote.WikiFlavor
import com.example.data.remote.WikiRemoteSource
import com.example.data.remote.WordClueEnricher
import com.example.data.remote.WordMeaningState
import com.example.data.remote.cdn.CdnPackManager
import com.example.domain.engine.HuntNewsTopic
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

data class FetchResult(
    val document: PassageDocument,
    val usedFallback: Boolean = false,
    val statusNote: String? = null
)

class PassageRepository(
    context: Context? = null,
    @Suppress("unused")
    private val cacheDao: PassageCacheDao? = null,
    wordMeaningCacheDao: WordMeaningCacheDao? = null,
    private val cdnPackManager: CdnPackManager? = null,
    private val wikiSource: WikiRemoteSource = WikiRemoteSource(),
    private val gutendexSource: GutendexRemoteSource = GutendexRemoteSource(),
    private val openAlexSource: OpenAlexRemoteSource = OpenAlexRemoteSource(),
    private val rssNewsSource: RssNewsRemoteSource = RssNewsRemoteSource(),
    private val spaceflightSource: SpaceflightNewsSource = SpaceflightNewsSource(),
    private val europePmcSource: EuropePmcRemoteSource = EuropePmcRemoteSource(),
    private val arxivSource: ArxivRemoteSource = ArxivRemoteSource(),
    private val clueEnricher: WordClueEnricher = WordClueEnricher(
        wordMeaningCacheDao = wordMeaningCacheDao,
        cdnPackManager = cdnPackManager
    )
) {
    private val appContext = context?.applicationContext
    private val offlineLevelsSource = OfflineLevelsSource(appContext, cdnPackManager = cdnPackManager)
    private val wordSwarmGenerator = WordSwarmGenerator(appContext)

    fun observeWordMeaning(word: String): Flow<WordMeaningState> = kotlinx.coroutines.flow.flow {
        OfflineLexicon.ensureLoaded(appContext)
        clueEnricher.observeWordMeaning(word).collect { emit(it) }
    }

    suspend fun lookupWordMeaning(word: String): WordMeaningState {
        OfflineLexicon.ensureLoaded(appContext)
        return clueEnricher.lookupWordMeaning(word)
    }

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
        val cdnDailyDoc = cdnPackManager?.let { manager ->
            runCatching {
                manager.refreshManifestForNews(force = false)
                manager.getOrFetchDailyEdition(
                    dateKey = dateKey,
                    maxWords = levelSpec.maxPassageWords
                )
            }.getOrNull()
        }
        if (cdnDailyDoc != null && cdnDailyDoc.wordCount >= 110 && cdnDailyDoc.cleanedBody.isNotBlank()) {
            return FetchResult(document = cdnDailyDoc)
        }

        val seed = abs(dateKey.hashCode())
        val themePool = PassageTheme.entries.filter {
            it != PassageTheme.MIXED &&
                it != PassageTheme.GIBBERISH &&
                it != PassageTheme.LOREM_IPSUM &&
                it != PassageTheme.WORD_SWARM
        }
        val dailyTheme = themePool[seed % themePool.size]
        val keyword = dailyTheme.keywords[seed % dailyTheme.keywords.size]

        val remoteDoc = tryFailoverChain(
            listOf(
                {
                    wikiSource.searchTopicPassage(
                        query = keyword,
                        flavor = WikiFlavor.ENGLISH_WIKI,
                        theme = dailyTheme,
                        maxWords = levelSpec.maxPassageWords,
                        attemptIndex = seed % 4
                    )
                },
                {
                    wikiSource.fetchWikipediaFeaturedNewsOrToday(
                        theme = dailyTheme,
                        maxWords = levelSpec.maxPassageWords,
                        attemptIndex = seed % 5
                    )
                },
                {
                    rssNewsSource.fetchCategoryNews(
                        category = RssTopicCategory.WORLD_NEWS,
                        theme = dailyTheme,
                        maxWords = levelSpec.maxPassageWords,
                        attemptIndex = seed % 4
                    )
                }
            )
        )
        if (remoteDoc != null) {
            val dailyDoc = remoteDoc.copy(
                id = "daily_${dateKey}_${remoteDoc.id}",
                subtitle = "Daily Edition · $dateKey · ${remoteDoc.wordCount} words"
            )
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
            return withContext(Dispatchers.Default) {
                FetchResult(LoremScrambleGenerator.generateLoremDocument(levelSpec))
            }
        }
        if (theme == PassageTheme.GIBBERISH) {
            return withContext(Dispatchers.Default) {
                FetchResult(LoremScrambleGenerator.generateGibberishDocument(levelSpec))
            }
        }
        if (theme == PassageTheme.WORD_SWARM) {
            OfflineLexicon.ensureLoaded(appContext)
            return withContext(Dispatchers.Default) {
                FetchResult(wordSwarmGenerator.generateDocument(levelSpec, attemptIndex))
            }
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

        val keyword = effectiveTheme.keywords[attemptIndex.coerceAtLeast(0) % effectiveTheme.keywords.size]
        val wordCap = levelSpec.maxPassageWords
        val remoteDoc = when (effectiveTheme) {
            PassageTheme.LITERATURE -> tryFailoverChain(
                listOf(
                    {
                        if (levelSpec.levelNumber % 2 == 0) {
                            gutendexSource.fetchClassicExcerpt(keyword, effectiveTheme, maxWords = wordCap)
                        } else {
                            wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex)
                        }
                    },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.WIKISOURCE, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.SIMPLE_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
                )
            )
            PassageTheme.ASTRONOMY, PassageTheme.BIOLOGY, PassageTheme.TECHNOLOGY -> tryFailoverChain(
                listOf(
                    {
                        if (levelSpec.levelNumber >= 5 && attemptIndex % 2 == 1) {
                            openAlexSource.fetchOpenAccessAbstract(keyword, effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex)
                        } else {
                            wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex)
                        }
                    },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { arxivSource.fetchResearchAbstract(keyword, effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.SIMPLE_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
                )
            )
            PassageTheme.HISTORY -> tryFailoverChain(
                listOf(
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.WIKISOURCE, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.SIMPLE_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
                )
            )
            PassageTheme.WORLD -> tryFailoverChain(
                listOf(
                    {
                        if (levelSpec.levelNumber % 3 == 0) {
                            rssNewsSource.fetchCategoryNews(RssTopicCategory.WORLD_NEWS, effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex)
                        } else {
                            wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex)
                        }
                    },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.WIKIVOYAGE, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
                )
            )
            PassageTheme.MIXED -> tryFailoverChain(
                listOf(
                    { wikiSource.fetchWikipediaFeaturedNewsOrToday(effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) },
                    { wikiSource.fetchRandomPassage(flavor = WikiFlavor.ENGLISH_WIKI, theme = effectiveTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
                )
            )
            PassageTheme.WORD_SWARM -> wordSwarmGenerator.generateDocument(levelSpec, attemptIndex)
            PassageTheme.LOREM_IPSUM -> LoremScrambleGenerator.generateLoremDocument(levelSpec)
            PassageTheme.GIBBERISH -> LoremScrambleGenerator.generateGibberishDocument(levelSpec)
        }

        if (remoteDoc != null) {
            return FetchResult(remoteDoc)
        }

        return loadLocalFallback(
            theme = effectiveTheme,
            topicLabel = effectiveTheme.shortLabel,
            excludeDocumentId = excludeDocumentId
        )
    }

    suspend fun hasCachedTopicPack(topicId: String): Boolean {
        val manager = cdnPackManager ?: return false
        if (topicId == "surprise_mix") {
            return HuntTopicsCatalog.all.any { candidate ->
                candidate.id != "surprise_mix" &&
                    runCatching { manager.hasCachedTopicPack(candidate.id) }.getOrDefault(false)
            }
        }
        return runCatching { manager.hasCachedTopicPack(topicId) }.getOrDefault(false)
    }

    suspend fun hasCachedNewsPack(beatId: String): Boolean {
        val manager = cdnPackManager ?: return false
        return runCatching { manager.hasCachedNewsPack(beatId) }.getOrDefault(false)
    }

    suspend fun hasCachedDailyDeepRead(): Boolean {
        val manager = cdnPackManager ?: return false
        return runCatching { manager.hasCachedDailyDeepRead() }.getOrDefault(false)
    }

    suspend fun fetchForHuntTopic(
        topic: HuntTopic,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null,
        attemptIndex: Int = 0,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): FetchResult {
        val activeTopic = if (topic.id == "surprise_mix") {
            val pool = HuntTopicsCatalog.all.filter { it.id != "surprise_mix" }
            val manager = cdnPackManager
            if (!allowNetwork && manager != null) {
                val cachedPool = pool.filter { candidate ->
                    runCatching { manager.hasCachedTopicPack(candidate.id) }.getOrDefault(false)
                }
                if (cachedPool.isNotEmpty()) {
                    cachedPool[attemptIndex.coerceAtLeast(0) % cachedPool.size]
                } else {
                    pool[attemptIndex.coerceAtLeast(0) % pool.size]
                }
            } else {
                pool[attemptIndex.coerceAtLeast(0) % pool.size]
            }
        } else {
            topic
        }
        val keyword = activeTopic.keywords[attemptIndex.coerceAtLeast(0) % activeTopic.keywords.size]
        val secondaryKeyword = activeTopic.keywords[(attemptIndex + 1).coerceAtLeast(0) % activeTopic.keywords.size]
        val theme = activeTopic.fallbackTheme
        val wordCap = levelSpec.maxPassageWords
        val combinedExcludes = buildSet {
            addAll(excludeDocumentIds)
            if (!excludeDocumentId.isNullOrBlank()) add(excludeDocumentId)
        }

        val cdnTopicDoc = cdnPackManager?.let { manager ->
            runCatching {
                manager.getOrFetchTopicPassage(
                    topicId = activeTopic.id,
                    attemptIndex = attemptIndex,
                    maxWords = wordCap,
                    excludeDocumentId = excludeDocumentId,
                    excludeDocumentIds = combinedExcludes,
                    allowNetwork = allowNetwork
                )
            }.getOrNull()
        }
        if (cdnTopicDoc != null && cdnTopicDoc.wordCount >= 110 && cdnTopicDoc.cleanedBody.isNotBlank()) {
            val sourceTag = when (cdnTopicDoc.source) {
                PassageSource.NEWS -> "Fresh News"
                PassageSource.RESEARCH -> "Research"
                PassageSource.LITERATURE -> "Classic"
                else -> activeTopic.title
            }
            return FetchResult(
                document = cdnTopicDoc.copy(
                    subtitle = "${activeTopic.title} · $sourceTag · ${cdnTopicDoc.wordCount} words"
                ),
                statusNote = if (!allowNetwork) "Offline mode — playing cached ${activeTopic.title}." else null
            )
        }

        if (!allowNetwork) {
            return loadLocalFallback(
                theme = theme,
                topicLabel = activeTopic.title,
                excludeDocumentId = excludeDocumentId
            )
        }

        val attempts = buildFailoverAttemptsForTopic(
            topic = activeTopic,
            keyword = keyword,
            secondaryKeyword = secondaryKeyword,
            theme = theme,
            wordCap = wordCap,
            levelNumber = levelSpec.levelNumber,
            attemptIndex = attemptIndex
        )

        val remoteDoc = tryFailoverChain(attempts)
        if (remoteDoc != null) {
            val sourceTag = when (remoteDoc.source) {
                PassageSource.NEWS -> "Fresh News"
                PassageSource.RESEARCH -> "Research"
                PassageSource.LITERATURE -> "Classic"
                else -> activeTopic.title
            }
            val taggedDoc = remoteDoc.copy(
                subtitle = "${activeTopic.title} · $sourceTag · ${remoteDoc.wordCount} words"
            )
            return FetchResult(taggedDoc)
        }

        return loadLocalFallback(
            theme = theme,
            topicLabel = activeTopic.title,
            excludeDocumentId = excludeDocumentId
        )
    }

    suspend fun fetchForNewsTopic(
        newsTopic: HuntNewsTopic,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null,
        attemptIndex: Int = 0,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): FetchResult {
        val wordCap = levelSpec.maxPassageWords
        val combinedExcludes = buildSet {
            addAll(excludeDocumentIds)
            if (!excludeDocumentId.isNullOrBlank()) add(excludeDocumentId)
        }

        val cdnNewsDoc = cdnPackManager?.let { manager ->
            runCatching {
                if (allowNetwork) {
                    manager.refreshManifestForNews(force = false)
                }
                manager.getOrFetchNewsPassage(
                    beatId = newsTopic.id,
                    attemptIndex = attemptIndex,
                    maxWords = wordCap,
                    excludeDocumentId = excludeDocumentId,
                    excludeDocumentIds = combinedExcludes,
                    allowNetwork = allowNetwork
                )
            }.getOrNull()
        }
        if (cdnNewsDoc != null && cdnNewsDoc.wordCount >= 110 && cdnNewsDoc.cleanedBody.isNotBlank()) {
            val digestTag = Regex("""Digest \(\d+ stories\)""").find(cdnNewsDoc.subtitle)?.value
            val modeLabel = if (digestTag != null) "Live News · $digestTag" else "Live News"
            return FetchResult(
                document = cdnNewsDoc.copy(
                    subtitle = "${newsTopic.title} · $modeLabel · ${cdnNewsDoc.wordCount} words"
                ),
                statusNote = if (!allowNetwork) "Offline mode — playing cached ${newsTopic.title}." else null
            )
        }

        if (!allowNetwork) {
            return loadLocalFallback(
                theme = newsTopic.fallbackTheme,
                topicLabel = newsTopic.title,
                excludeDocumentId = excludeDocumentId
            )
        }

        val effectiveAttempt = attemptIndex + newsTopic.feedOffset
        val keyword = newsTopic.fallbackKeywords[attemptIndex.coerceAtLeast(0) % newsTopic.fallbackKeywords.size]
        val secondaryKeyword = newsTopic.fallbackKeywords[(attemptIndex + 1).coerceAtLeast(0) % newsTopic.fallbackKeywords.size]

        val attempts = mutableListOf<suspend () -> PassageDocument>()
        if (newsTopic.preferSpaceflightApi && attemptIndex % 2 == 1) {
            attempts += { spaceflightSource.fetchLatestDispatches(keyword, newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = effectiveAttempt) }
        }
        attempts += {
            rssNewsSource.fetchCategoryNews(
                category = newsTopic.rssCategory,
                theme = newsTopic.fallbackTheme,
                maxWords = wordCap,
                attemptIndex = effectiveAttempt,
                excludeDocumentIds = combinedExcludes
            )
        }
        if (newsTopic.preferSpaceflightApi) {
            attempts += { spaceflightSource.fetchLatestDispatches(null, newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = effectiveAttempt) }
        }
        attempts += { wikiSource.fetchWikipediaFeaturedNewsOrToday(newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = effectiveAttempt) }
        attempts += { wikiSource.fetchRandomPassage(flavor = WikiFlavor.WIKINEWS, theme = newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = effectiveAttempt) }
        attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = attemptIndex) }
        attempts += { wikiSource.searchTopicPassage(secondaryKeyword, flavor = WikiFlavor.SIMPLE_WIKI, theme = newsTopic.fallbackTheme, maxWords = wordCap, attemptIndex = attemptIndex) }

        val remoteDoc = tryFailoverChain(attempts)
        if (remoteDoc != null) {
            val digestTag = Regex("""Digest \(\d+ stories\)""").find(remoteDoc.subtitle)?.value
            val modeLabel = if (digestTag != null) "Live News · $digestTag" else "Live News"
            val taggedDoc = remoteDoc.copy(
                subtitle = "${newsTopic.title} · $modeLabel · ${remoteDoc.wordCount} words"
            )
            return FetchResult(taggedDoc)
        }

        return loadLocalFallback(
            theme = newsTopic.fallbackTheme,
            topicLabel = newsTopic.title,
            excludeDocumentId = excludeDocumentId
        )
    }

    /**
     * Long single-topic daily reads (1,000–5,000 words) powered by Wikipedia's
     * Featured Article, In The News, and On This Day extracts.
     */
    suspend fun fetchDailyDeepRead(
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null,
        attemptIndex: Int = 0,
        excludeDocumentIds: Set<String> = emptySet(),
        allowNetwork: Boolean = true
    ): FetchResult {
        val wordCap = levelSpec.maxPassageWords
        val combinedExcludes = buildSet {
            addAll(excludeDocumentIds)
            if (!excludeDocumentId.isNullOrBlank()) add(excludeDocumentId)
        }

        val cdnDoc = cdnPackManager?.let { manager ->
            runCatching {
                if (allowNetwork) {
                    manager.refreshManifestForNews(force = false)
                }
                manager.getOrFetchDailyDeepRead(
                    attemptIndex = attemptIndex,
                    maxWords = wordCap,
                    excludeDocumentId = excludeDocumentId,
                    excludeDocumentIds = combinedExcludes,
                    allowNetwork = allowNetwork
                )
            }.getOrNull()
        }
        if (cdnDoc != null && cdnDoc.wordCount >= 110 && cdnDoc.cleanedBody.isNotBlank()) {
            return FetchResult(
                document = cdnDoc.copy(
                    subtitle = "Today's Deep Read · ${cdnDoc.wordCount} words"
                ),
                statusNote = if (!allowNetwork) "Offline mode — playing cached Today's Deep Read." else null
            )
        }

        if (!allowNetwork) {
            return loadLocalFallback(
                theme = PassageTheme.MIXED,
                topicLabel = "Today's Deep Read",
                excludeDocumentId = excludeDocumentId
            )
        }

        val remoteDoc = tryFailoverChain(
            listOf(
                {
                    wikiSource.fetchWikipediaFeaturedNewsOrToday(
                        theme = PassageTheme.MIXED,
                        maxWords = wordCap,
                        attemptIndex = attemptIndex
                    )
                },
                {
                    wikiSource.fetchRandomPassage(
                        flavor = WikiFlavor.ENGLISH_WIKI,
                        theme = PassageTheme.MIXED,
                        maxWords = wordCap,
                        attemptIndex = attemptIndex
                    )
                }
            )
        )
        if (remoteDoc != null) {
            return FetchResult(
                remoteDoc.copy(
                    subtitle = "Today's Deep Read · ${remoteDoc.wordCount} words"
                )
            )
        }

        return loadLocalFallback(
            theme = PassageTheme.MIXED,
            topicLabel = "Today's Deep Read",
            excludeDocumentId = excludeDocumentId
        )
    }

    private fun buildFailoverAttemptsForTopic(
        topic: HuntTopic,
        keyword: String,
        secondaryKeyword: String,
        theme: PassageTheme,
        wordCap: Int,
        levelNumber: Int,
        attemptIndex: Int
    ): List<suspend () -> PassageDocument> {
        val attempts = mutableListOf<suspend () -> PassageDocument>()
        val rssCat = topic.rssCategory

        // Regular Knowledge Topics ALWAYS prioritize Wikipedia / Research / Literature first.
        // Live RSS news is only appended at the end as a resilient emergency fallback.
        when (topic.sourceBias) {
            TopicSourceBias.LITERATURE -> {
                if (levelNumber % 2 == 0) {
                    attempts += { gutendexSource.fetchClassicExcerpt(keyword, theme, maxWords = wordCap) }
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.WIKISOURCE, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                } else {
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.WIKISOURCE, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { gutendexSource.fetchClassicExcerpt(keyword, theme, maxWords = wordCap) }
                }
            }
            TopicSourceBias.RESEARCH -> {
                if (levelNumber >= 5 && attemptIndex % 2 == 1) {
                    if (topic.preferEuropePmc) {
                        attempts += { europePmcSource.fetchOpenAccessAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    }
                    attempts += { openAlexSource.fetchOpenAccessAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { arxivSource.fetchResearchAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                } else {
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    if (topic.preferEuropePmc) {
                        attempts += { europePmcSource.fetchOpenAccessAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    }
                    attempts += { openAlexSource.fetchOpenAccessAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                    attempts += { arxivSource.fetchResearchAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                }
            }
            TopicSourceBias.NEWS, TopicSourceBias.WIKI, TopicSourceBias.MIXED -> {
                if (levelNumber <= 1 && WikiFlavor.SIMPLE_WIKI in topic.secondaryWikis && attemptIndex % 2 == 1) {
                    attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.SIMPLE_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                }
                attempts += { wikiSource.searchTopicPassage(keyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                if (topic.preferEuropePmc) {
                    attempts += { europePmcSource.fetchOpenAccessAbstract(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
                }
            }
        }

        // Secondary Wikipedia keyword + all Wikimedia flavors (Wikivoyage, Wikisource, Wikibooks, SimpleWiki)
        attempts += { wikiSource.searchTopicPassage(secondaryKeyword, flavor = WikiFlavor.ENGLISH_WIKI, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
        for (secondaryFlavor in topic.secondaryWikis) {
            if (secondaryFlavor != WikiFlavor.ENGLISH_WIKI) {
                attempts += { wikiSource.searchTopicPassage(keyword, flavor = secondaryFlavor, theme = theme, maxWords = wordCap, attemptIndex = attemptIndex) }
            }
        }
        attempts += { wikiSource.fetchWikipediaFeaturedNewsOrToday(theme, maxWords = wordCap, attemptIndex = attemptIndex) }
        // Last-resort live failover to topic-matched RSS / Spaceflight if all Wikimedia/Research APIs fail
        if (rssCat != null) {
            attempts += { rssNewsSource.fetchCategoryNews(rssCat, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
        }
        if (topic.preferSpaceflightNews) {
            attempts += { spaceflightSource.fetchLatestDispatches(keyword, theme, maxWords = wordCap, attemptIndex = attemptIndex) }
        }
        return attempts
    }

    private suspend fun tryFailoverChain(
        attempts: List<suspend () -> PassageDocument>
    ): PassageDocument? {
        for (attempt in attempts) {
            val doc = runCatching { attempt() }.getOrNull()
            if (doc != null && doc.wordCount >= 110 && doc.cleanedBody.isNotBlank()) {
                return doc
            }
        }
        return null
    }

    private fun loadLocalFallback(
        theme: PassageTheme,
        topicLabel: String,
        excludeDocumentId: String?
    ): FetchResult {
        val curatedPool = CuratedPassages.all.filter { it.id != excludeDocumentId }
        val themeMatch = curatedPool.filter { it.theme == theme }.randomOrNull()
            ?: curatedPool.randomOrNull()
            ?: CuratedPassages.all.first()

        return FetchResult(
            document = themeMatch,
            usedFallback = true,
            statusNote = "Offline mode — loaded a curated $topicLabel passage."
        )
    }

    suspend fun buildEnrichedSession(
        document: PassageDocument,
        levelSpec: LevelSpec,
        isJourneyMode: Boolean,
        gameMode: GameMode = if (isJourneyMode) GameMode.LEVELS else GameMode.HUNT,
        attemptIndex: Int = 0,
        allowNetworkLookup: Boolean = gameMode != GameMode.LEVELS
    ): PuzzleSession {
        OfflineLexicon.ensureLoaded(appContext)
        val baseSession = withContext(Dispatchers.Default) {
            PuzzleGenerator.buildSession(
                document = document,
                levelSpec = levelSpec,
                isJourneyMode = isJourneyMode,
                gameMode = gameMode,
                attemptIndex = attemptIndex
            )
        }
        val enrichedTargets = clueEnricher.enrichTargets(
            targets = baseSession.targetWords,
            handcraftedClues = document.handcraftedClues,
            allowNetworkLookup = allowNetworkLookup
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
        val canonicalForHash = cleaned.lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ").trim()
        val digestBytes = MessageDigest.getInstance("SHA-256").digest(canonicalForHash.toByteArray(Charsets.UTF_8))
        val contentHash = digestBytes.take(8).joinToString("") { "%02x".format(it) }
        return PassageDocument(
            id = "custom_$contentHash",
            title = cleanTitle,
            subtitle = "Custom Dispatch • $count words",
            source = PassageSource.CUSTOM,
            theme = PassageTheme.MIXED,
            cleanedBody = cleaned,
            wordCount = count
        )
    }
}
