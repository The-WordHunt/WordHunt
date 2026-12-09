package com.example.data.repository

import com.example.data.local.CachedPassageEntity
import com.example.data.local.CuratedPassages
import com.example.data.local.PassageCacheDao
import com.example.data.remote.ArxivRemoteSource
import com.example.data.remote.GutendexRemoteSource
import com.example.data.remote.WikiRemoteSource
import com.example.domain.engine.TextCleaner
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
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
    private val arxivSource: ArxivRemoteSource = ArxivRemoteSource()
) {
    val recentCachedPassages: Flow<List<PassageDocument>> =
        cacheDao.observeRecentPassages().map { list -> list.map { it.toDomain() } }

    fun getCuratedPassages(): List<PassageDocument> = CuratedPassages.all

    fun getCuratedById(id: String): PassageDocument {
        return CuratedPassages.all.firstOrNull { it.id == id } ?: CuratedPassages.all.first()
    }

    suspend fun fetchFromSource(
        source: PassageSource,
        topicQuery: String? = null
    ): FetchResult {
        if (source == PassageSource.CURATED) {
            return FetchResult(CuratedPassages.all.random())
        }

        val remoteAttempt = runCatching {
            when (source) {
                PassageSource.WIKIPEDIA -> {
                    if (topicQuery.isNullOrBlank()) wikiSource.fetchRandomPassage(isNews = false)
                    else wikiSource.searchTopicPassage(topicQuery, isNews = false)
                }
                PassageSource.NEWS -> {
                    if (topicQuery.isNullOrBlank()) wikiSource.fetchRandomPassage(isNews = true)
                    else wikiSource.searchTopicPassage(topicQuery, isNews = true)
                }
                PassageSource.LITERATURE -> gutendexSource.fetchClassicExcerpt(topicQuery)
                PassageSource.RESEARCH -> arxivSource.fetchResearchAbstract(topicQuery)
                PassageSource.CURATED, PassageSource.CUSTOM -> CuratedPassages.all.random()
            }
        }

        remoteAttempt.onSuccess { doc ->
            cacheDao.upsertPassage(CachedPassageEntity.fromDomain(doc))
            return FetchResult(doc)
        }

        // Fallback to cached passage from the same source, then curated pack of matching type
        val cached = cacheDao.getLatestBySource(source.name)?.toDomain()
        if (cached != null) {
            return FetchResult(
                document = cached,
                usedFallback = true,
                statusNote = "Live fetch unavailable — loaded your cached ${source.label} passage."
            )
        }

        val curatedMatch = CuratedPassages.all
            .filter { it.source == source }
            .randomOrNull() ?: CuratedPassages.all.random()

        return FetchResult(
            document = curatedMatch,
            usedFallback = true,
            statusNote = "Network unavailable — loaded a curated ${source.label} passage."
        )
    }

    fun createCustomDocument(titleInput: String, rawBody: String): PassageDocument {
        val cleaned = TextCleaner.cleanCustomText(rawBody, maxWords = 650)
        val count = TextCleaner.countWords(cleaned)
        val cleanTitle = titleInput.trim().ifBlank { "Custom Passage" }
        return PassageDocument(
            id = "custom_${System.currentTimeMillis()}",
            title = cleanTitle,
            subtitle = "Pasted Text • $count words",
            source = PassageSource.CUSTOM,
            cleanedBody = cleaned,
            wordCount = count
        )
    }
}
