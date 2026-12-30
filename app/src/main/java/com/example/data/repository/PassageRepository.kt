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
import com.example.data.remote.cdn.OfflineDictStatus
import com.example.domain.engine.GlobalChallengeSpec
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
    val statusNote: String? = null,
    val includedDocumentIds: List<String> = listOf(document.id)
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

    /** Releases transient in-memory caches; Room cache and verified CDN disk files stay intact. */
    fun clearMemoryCaches() {
        clueEnricher.clearMemoryCache()
        wordSwarmGenerator.clearMemoryCache()
        cdnPackManager?.clearMemoryCaches()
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
     * Deterministic Daily Challenge passage for the player's local date key (YYYY-MM-DD,
     * unlocking at 00:00 in the player's timezone).
     * Serves evergreen encyclopedic prose (never news):
     * 1. Dedicated CDN `daily/daily_encyclopedia.json.gz` (`manifest.dailyPacks`)
     * 2. Deterministic evergreen `topics/` CDN pack rotated by local day seed (if daily pack not yet published)
     * 3. Offline curated/procedural fallback keyed on local day seed
     */
    suspend fun fetchDailyChallenge(dateKey: String, levelSpec: LevelSpec): FetchResult =
        withContext(Dispatchers.Default) {
            val targetWords = levelSpec.maxPassageWords
                .coerceIn(1_200, GlobalChallengeSpec.TARGET_WORDS)
            val seed = GlobalChallengeSpec.utcDaySeed(dateKey)

            var cdnDailyDoc = cdnPackManager?.let { manager ->
                runCatching {
                    manager.refreshManifestForNews(force = false)
                    manager.getOrFetchDailyEncyclopedia(
                        dateKey = dateKey,
                        maxWords = targetWords
                    )
                }.getOrNull()
            }

            if (cdnDailyDoc == null && cdnPackManager != null) {
                val evergreenTopics = HuntTopicsCatalog.all
                    .filter { it.id != "surprise_mix" }
                    .sortedBy { it.id }
                if (evergreenTopics.isNotEmpty()) {
                    for (probe in 0 until minOf(3, evergreenTopics.size)) {
                        val topic = evergreenTopics[(seed + probe * 7) % evergreenTopics.size]
                        val topicDoc = runCatching {
                            cdnPackManager.getOrFetchTopicPassageSelection(
                                topicId = topic.id,
                                attemptIndex = seed + probe,
                                maxWords = targetWords,
                                allowNetwork = true,
                                allowTopicStitching = true
                            )?.document
                        }.getOrNull()
                        if (topicDoc != null && topicDoc.cleanedBody.isNotBlank()) {
                            val cleanTopicId = topicDoc.id.ifBlank { topic.id }
                            cdnDailyDoc = topicDoc.copy(
                                id = "daily_topic_${dateKey}_$cleanTopicId",
                                source = PassageSource.WIKIPEDIA,
                                subtitle = "Daily Challenge · ${topic.title} · $dateKey · ${topicDoc.wordCount} words"
                            )
                            break
                        }
                    }
                }
            }

            if (cdnDailyDoc != null &&
                cdnDailyDoc.wordCount >= targetWords - 200 &&
                cdnDailyDoc.cleanedBody.isNotBlank()
            ) {
                return@withContext FetchResult(
                    document = cdnDailyDoc.copy(
                        subtitle = "Daily Challenge · $dateKey · ${cdnDailyDoc.wordCount} words"
                    )
                )
            }

            // Deterministically stitch a 20,000-word edition keyed solely on UTC dateKey seed
            // so all players across every timezone get identical content.
            val parts = mutableListOf<String>()
            val baseTitle: String
            val baseDoc: PassageDocument
            var currentWords = 0

            if (cdnDailyDoc != null && cdnDailyDoc.cleanedBody.isNotBlank()) {
                baseDoc = cdnDailyDoc
                baseTitle = cdnDailyDoc.title
                parts.add(cdnDailyDoc.cleanedBody)
                currentWords += cdnDailyDoc.wordCount
            } else {
                val curated = CuratedPassages.all[seed % CuratedPassages.all.size]
                baseDoc = curated
                baseTitle = curated.title
                parts.add(curated.cleanedBody)
                currentWords += TextCleaner.countWords(curated.cleanedBody)
            }

            var partIndex = 0
            while (currentWords < targetWords && partIndex < 8) {
                val remaining = (targetWords - currentWords + 120).coerceAtLeast(1_000)
                val levelForPart = ((seed + partIndex * 997) % LevelSpec.MAX_CAMPAIGN_LEVEL) + 1
                val chunk = OfflineLevelsSource.generateDummyOfflinePassage(
                    level = levelForPart,
                    targetWords = remaining.coerceAtMost(7_500)
                )
                parts.add(chunk.cleanedBody)
                currentWords += TextCleaner.countWords(chunk.cleanedBody)
                partIndex++
            }

            val cleaned = TextCleaner.cleanCustomText(
                rawText = parts.joinToString("\n\n"),
                maxWords = targetWords
            )
            val finalWordCount = TextCleaner.countWords(cleaned)
            val usedOfflineFallback = cdnDailyDoc == null
            FetchResult(
                document = baseDoc.copy(
                    id = if (cdnDailyDoc != null) cdnDailyDoc.id else "daily_offline_$dateKey",
                    title = baseTitle,
                    subtitle = "Daily Challenge · $dateKey · $finalWordCount words",
                    cleanedBody = cleaned,
                    wordCount = finalWordCount
                ),
                usedFallback = usedOfflineFallback,
                statusNote = if (usedOfflineFallback) {
                    "Daily Challenge ($dateKey) · $finalWordCount words ready offline."
                } else {
                    null
                }
            )
        }

    suspend fun fetchForThemeAndLevel(
        theme: PassageTheme,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null,
        attemptIndex: Int = 0,
        randomSeed: Long? = null,
        excludeRecentWords: Set<String> = emptySet(),
        onDictSyncProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> }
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
            val cdn = cdnPackManager
            if (cdn != null && !wordSwarmGenerator.hasCdnWords) {
                val cachedWords = runCatching { cdn.loadCachedWordlistOnly() }.getOrDefault(emptyList())
                if (cachedWords.isNotEmpty()) {
                    wordSwarmGenerator.setCdnWords(cachedWords)
                }
            }
            return withContext(Dispatchers.Default) {
                FetchResult(
                    document = wordSwarmGenerator.generateDocument(
                        levelSpec = levelSpec,
                        attemptIndex = attemptIndex,
                        randomSeed = randomSeed,
                        excludeRecentWords = excludeRecentWords
                    )
                )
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

    /**
     * Checks whether a cached topic pack has a newer manifest SHA-256 and updates it
     * without blocking [fetchForHuntTopic] (which stays cache-first for verified packs).
     */
    suspend fun refreshTopicPackIfStale(topicId: String): Boolean =
        cdnPackManager?.refreshTopicPackIfStale(topicId) ?: false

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

        val cdnTopicSelection = cdnPackManager?.let { manager ->
            runCatching {
                manager.getOrFetchTopicPassageSelection(
                    topicId = activeTopic.id,
                    attemptIndex = attemptIndex,
                    maxWords = wordCap,
                    excludeDocumentId = excludeDocumentId,
                    excludeDocumentIds = combinedExcludes,
                    allowNetwork = allowNetwork,
                    allowTopicStitching = true
                )
            }.getOrNull()
        }
        val cdnTopicDoc = cdnTopicSelection?.document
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
                statusNote = if (!allowNetwork) "Offline mode — playing cached ${activeTopic.title}." else null,
                includedDocumentIds = cdnTopicSelection.includedDocumentIds.ifEmpty { listOf(cdnTopicDoc.id) }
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
        allowNetworkLookup: Boolean = gameMode != GameMode.LEVELS,
        deterministicSeed: Long? = null
    ): PuzzleSession {
        OfflineLexicon.ensureLoaded(appContext)
        val baseSession = withContext(Dispatchers.Default) {
            PuzzleGenerator.buildSession(
                document = document,
                levelSpec = levelSpec,
                isJourneyMode = isJourneyMode,
                gameMode = gameMode,
                attemptIndex = attemptIndex,
                deterministicSeed = deterministicSeed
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

    suspend fun getOfflineDictStatus(allowManifestRefresh: Boolean = false): OfflineDictStatus {
        val cdn = cdnPackManager ?: return OfflineDictStatus()
        return runCatching {
            cdn.getOfflineDictStatus(allowManifestRefresh = allowManifestRefresh)
        }.getOrDefault(OfflineDictStatus())
    }

    suspend fun downloadOfflineDictionaryPacks(
        onProgress: (OfflineDictStatus) -> Unit = {}
    ): Result<OfflineDictStatus> {
        val cdn = cdnPackManager
            ?: return Result.failure(IllegalStateException("Offline dictionary is not configured."))
        return cdn.downloadAllDictionaryPacks(onProgress = onProgress)
    }

    fun cancelOfflineDictionaryDownload() {
        cdnPackManager?.cancelActiveDictDownload()
    }

    suspend fun resetOfflineDictionaryDownload(): OfflineDictStatus {
        val cdn = cdnPackManager ?: return OfflineDictStatus(isStatusLoaded = true)
        return runCatching {
            cdn.clearPartialDictionaryPacks()
        }.getOrDefault(OfflineDictStatus(isStatusLoaded = true))
    }

    suspend fun reloadCachedSwarmWordlist() {
        val cdn = cdnPackManager ?: return
        val cached = runCatching { cdn.loadCachedWordlistOnly() }.getOrDefault(emptyList())
        if (cached.isNotEmpty()) {
            wordSwarmGenerator.setCdnWords(cached)
        }
    }
}
