package com.example.data.repository

import com.example.data.local.CachedPassageEntity
import com.example.data.local.CuratedPassages
import com.example.data.local.PassageCacheDao
import com.example.data.remote.ArxivRemoteSource
import com.example.data.remote.GutendexRemoteSource
import com.example.data.remote.OpenAlexRemoteSource
import com.example.data.remote.WikiRemoteSource
import com.example.data.remote.WordClueEnricher
import com.example.domain.engine.LoremScrambleGenerator
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.engine.TextCleaner
import com.example.domain.model.LevelSpec
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import com.example.domain.model.PuzzleSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class FetchResult(
    val document: PassageDocument,
    val usedFallback: Boolean = false,
    val statusNote: String? = null
)

class PassageRepository(
    private val cacheDao: PassageCacheDao,
    private val wikiSource: WikiRemoteSource = WikiRemoteSource(),
    private val gutendexSource: GutendexRemoteSource = GutendexRemoteSource(),
    private val openAlexSource: OpenAlexRemoteSource = OpenAlexRemoteSource(),
    private val arxivSource: ArxivRemoteSource = ArxivRemoteSource(),
    private val clueEnricher: WordClueEnricher = WordClueEnricher()
) {
    val recentCachedPassages: Flow<List<PassageDocument>> =
        cacheDao.observeRecentPassages().map { list -> list.map { it.toDomain() } }

    fun getCuratedPassages(): List<PassageDocument> = CuratedPassages.all

    /**
     * Silently selects and fetches an appropriate passage for the requested theme & level
     * without exposing API source names to the player.
     */
    suspend fun fetchForThemeAndLevel(
        theme: PassageTheme,
        levelSpec: LevelSpec,
        excludeDocumentId: String? = null
    ): FetchResult {
        if (theme == PassageTheme.GIBBERISH) {
            return FetchResult(LoremScrambleGenerator.generateDocument(levelSpec))
        }

        val effectiveTheme = if (theme == PassageTheme.MIXED) {
            PassageTheme.entries.filter { it != PassageTheme.MIXED && it != PassageTheme.GIBBERISH }.random()
        } else {
            theme
        }

        val keyword = effectiveTheme.keywords.random()
        val remoteAttempt = runCatching {
            when (effectiveTheme) {
                PassageTheme.LITERATURE -> {
                    if (levelSpec.levelNumber % 2 == 0) {
                        gutendexSource.fetchClassicExcerpt(keyword, effectiveTheme)
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = levelSpec.isSimpleLanguagePreferred, theme = effectiveTheme)
                    }
                }
                PassageTheme.ASTRONOMY, PassageTheme.BIOLOGY, PassageTheme.TECHNOLOGY -> {
                    when {
                        levelSpec.isSimpleLanguagePreferred -> {
                            wikiSource.searchTopicPassage(keyword, simpleEnglish = true, theme = effectiveTheme)
                        }
                        levelSpec.targetWordCount >= 8 && levelSpec.levelNumber % 3 == 0 -> {
                            runCatching { openAlexSource.fetchOpenAccessAbstract(keyword, effectiveTheme) }
                                .getOrElse {
                                    wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme)
                                }
                        }
                        else -> {
                            wikiSource.searchTopicPassage(keyword, simpleEnglish = false, theme = effectiveTheme)
                        }
                    }
                }
                PassageTheme.HISTORY -> {
                    wikiSource.searchTopicPassage(keyword, simpleEnglish = levelSpec.isSimpleLanguagePreferred, theme = effectiveTheme)
                }
                PassageTheme.WORLD -> {
                    if (levelSpec.levelNumber % 3 == 0) {
                        runCatching { wikiSource.fetchRandomPassage(isNews = true, theme = effectiveTheme) }
                            .getOrElse { wikiSource.searchTopicPassage(keyword, simpleEnglish = levelSpec.isSimpleLanguagePreferred, theme = effectiveTheme) }
                    } else {
                        wikiSource.searchTopicPassage(keyword, simpleEnglish = levelSpec.isSimpleLanguagePreferred, theme = effectiveTheme)
                    }
                }
                PassageTheme.MIXED -> {
                    wikiSource.fetchRandomPassage(simpleEnglish = levelSpec.isSimpleLanguagePreferred, theme = effectiveTheme)
                }
                PassageTheme.GIBBERISH -> {
                    LoremScrambleGenerator.generateDocument(levelSpec)
                }
            }
        }

        remoteAttempt.onSuccess { doc ->
            cacheDao.upsertPassage(CachedPassageEntity.fromDomain(doc))
            return FetchResult(doc)
        }

        // Offline fallback: prefer matching theme from cache or curated library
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

    suspend fun buildEnrichedSession(
        document: PassageDocument,
        levelSpec: LevelSpec,
        isJourneyMode: Boolean
    ): PuzzleSession {
        val baseSession = PuzzleGenerator.buildSession(
            document = document,
            levelSpec = levelSpec,
            isJourneyMode = isJourneyMode
        )
        val enrichedTargets = clueEnricher.enrichTargets(
            targets = baseSession.targetWords,
            handcraftedClues = document.handcraftedClues
        )
        return baseSession.copy(targetWords = enrichedTargets)
    }

    fun createCustomDocument(titleInput: String, rawBody: String): PassageDocument {
        val cleaned = TextCleaner.cleanCustomText(rawBody, maxWords = 650)
        val count = TextCleaner.countWords(cleaned)
        val cleanTitle = titleInput.trim().ifBlank { "Custom Passage" }
        return PassageDocument(
            id = "custom_${System.currentTimeMillis()}",
            title = cleanTitle,
            subtitle = "Pasted Passage • $count words",
            source = PassageSource.CUSTOM,
            theme = PassageTheme.MIXED,
            cleanedBody = cleaned,
            wordCount = count
        )
    }
}
