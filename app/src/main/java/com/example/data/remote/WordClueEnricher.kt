package com.example.data.remote

import com.example.data.local.CachedWordMeaningEntity
import com.example.data.local.WordMeaningCacheDao
import com.example.data.remote.cdn.CdnPackManager
import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.LinkedHashMap
import java.util.Locale

data class WordMeaningSense(
    val definition: String,
    val example: String? = null,
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList()
)

data class WordMeaningGroup(
    val partOfSpeech: String,
    val senses: List<WordMeaningSense>,
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList()
)

sealed interface WordMeaningState {
    val word: String

    data class Loading(override val word: String) : WordMeaningState

    data class Ready(
        override val word: String,
        val partOfSpeech: String? = null,
        val definition: String,
        val synonym: String? = null,
        val antonym: String? = null,
        val isOffline: Boolean = false,
        val phonetic: String? = null,
        val meanings: List<WordMeaningGroup> = emptyList(),
        val synonyms: List<String> = listOfNotNull(synonym),
        val antonyms: List<String> = listOfNotNull(antonym),
        val sourceLabel: String = if (isOffline) "OFFLINE" else "DICTIONARY",
        val isRefreshingDetails: Boolean = false
    ) : WordMeaningState

    data class NotFound(
        override val word: String,
        val isOffline: Boolean = false,
        val isLikelyProperNoun: Boolean = false,
        val articleTitle: String? = null,
        val sourceUrl: String? = null
    ) : WordMeaningState
}

class WordClueEnricher(
    private val client: OkHttpClient = NetworkClient.okHttpClient,
    private val wordMeaningCacheDao: WordMeaningCacheDao? = null,
    private val cdnPackManager: CdnPackManager? = null
) {
    private val meaningCacheLock = Any()
    private val meaningCache = object : LinkedHashMap<String, WordMeaningState.Ready>(
        64,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, WordMeaningState.Ready>?
        ): Boolean = size > MAX_MEANING_CACHE_ENTRIES
    }
    private val moshi = Moshi.Builder().build()
    private val jsonListAdapter = moshi.adapter<List<Any?>>(
        Types.newParameterizedType(List::class.java, Any::class.java)
    )

    private fun getCachedMeaning(norm: String): WordMeaningState.Ready? =
        synchronized(meaningCacheLock) { meaningCache[norm] }

    private fun putCachedMeaning(norm: String, value: WordMeaningState.Ready) {
        synchronized(meaningCacheLock) { meaningCache[norm] = value }
    }

    /** Clears only the in-memory LRU cache; Room cache and OfflineLexicon stay intact. */
    fun clearMemoryCache() {
        synchronized(meaningCacheLock) { meaningCache.clear() }
    }

    internal fun cachedMeaningCount(): Int =
        synchronized(meaningCacheLock) { meaningCache.size }

    fun observeWordMeaning(rawWord: String): Flow<WordMeaningState> = flow {
        val norm = PuzzleGenerator.normalizeWord(rawWord)
        val displayWord = rawWord.trim().ifBlank { norm }
            .replaceFirstChar { it.uppercaseChar() }
        if (norm.isBlank()) {
            emit(WordMeaningState.NotFound(displayWord))
            return@flow
        }

        // 1. In-memory rich cache hit (already upgraded or cached)
        getCachedMeaning(norm)?.let { cached ->
            if (!cached.isOffline || cached.meanings.size >= 2 || cached.sourceLabel == "CACHED" || cached.sourceLabel == "CDN") {
                emit(cached.copy(word = displayWord, isRefreshingDetails = false))
                return@flow
            }
        }

        // 2. Persistent Room cache hit (detailed entry fetched earlier, works 100% offline)
        val dbCached = readFromRoomCache(norm, displayWord)
        if (dbCached != null) {
            val mergedDb = mergeWithOfflineEntry(dbCached, OfflineLexicon.entryFor(norm))
                .copy(word = displayWord, isRefreshingDetails = false)
            putCachedMeaning(norm, mergedDb)
            emit(mergedDb)
            return@flow
        }

        val offlineEntry = OfflineLexicon.entryFor(norm)
        val offlinePreview = buildOfflinePreview(norm, displayWord)
        val cdnManager = cdnPackManager
        val hasLocalPack = cdnManager?.let {
            runCatching { it.hasCachedDictPack(norm) }.getOrDefault(false)
        } ?: false

        // 3. Check already-downloaded local CDN pack first (ZERO network, ZERO manifest refresh)
        if (hasLocalPack) {
            val localCdnEntry = runCatching { cdnManager.getCachedDictPackEntry(norm) }.getOrNull()
            if (localCdnEntry != null) {
                val merged = mergeWithOfflineEntry(localCdnEntry, offlineEntry)
                    .copy(
                        word = displayWord,
                        sourceLabel = "CDN",
                        isRefreshingDetails = false
                    )
                putCachedMeaning(norm, merged)
                emit(merged)
                return@flow
            }
            // Pack is already downloaded locally; if Offline WordNet has this word, stop immediately with zero network wait.
            if (offlinePreview != null) {
                val readyOffline = offlinePreview.copy(isRefreshingDetails = false)
                putCachedMeaning(norm, readyOffline)
                emit(readyOffline)
                return@flow
            }
        }

        // 4. Immediate offline preview while fetching missing pack / rare word online
        if (offlinePreview != null) {
            emit(offlinePreview.copy(isRefreshingDetails = true))
        } else {
            emit(WordMeaningState.Loading(displayWord))
        }

        // 5. Remote CDN pack fetch ONLY when this letter's pack is not yet downloaded on disk
        if (!hasLocalPack && cdnManager != null) {
            val cdnEntry = withTimeoutOrNull(8_000L) {
                runCatching { cdnManager.getOrFetchDictPackEntry(norm) }.getOrNull()
            }
            if (cdnEntry != null) {
                val enrichedCdn = mergeWithOfflineEntry(cdnEntry, offlineEntry)
                    .copy(
                        word = displayWord,
                        sourceLabel = "CDN",
                        isRefreshingDetails = false
                    )
                putCachedMeaning(norm, enrichedCdn)
                persistToRoomCache(norm, enrichedCdn)
                emit(enrichedCdn)
                return@flow
            }
        }

        // 6. Live API fallback (only when pack wasn't downloaded or word is missing from both Offline & local CDN)
        val remote = withTimeoutOrNull(3_800L) {
            fetchRichMeaningOnline(norm, displayWord)
        }

        if (remote != null) {
            val enriched = mergeWithOfflineEntry(remote, offlineEntry)
                .copy(word = displayWord, isRefreshingDetails = false)
            putCachedMeaning(norm, enriched)
            persistToRoomCache(norm, enriched)
            emit(enriched)
            return@flow
        }

        if (offlinePreview != null) {
            emit(offlinePreview.copy(isRefreshingDetails = false))
        } else {
            emit(buildOfflineRelationsFallback(norm, displayWord) ?: WordMeaningState.NotFound(displayWord, isOffline = true))
        }
    }

    suspend fun lookupWordMeaning(rawWord: String): WordMeaningState {
        val norm = PuzzleGenerator.normalizeWord(rawWord)
        val displayWord = rawWord.trim().ifBlank { norm }
            .replaceFirstChar { it.uppercaseChar() }
        if (norm.isBlank()) {
            return WordMeaningState.NotFound(displayWord)
        }

        getCachedMeaning(norm)?.let { return it.copy(word = displayWord, isRefreshingDetails = false) }

        val offlineEntry = OfflineLexicon.entryFor(norm)

        readFromRoomCache(norm, displayWord)?.let { dbCached ->
            val merged = mergeWithOfflineEntry(dbCached, offlineEntry)
                .copy(word = displayWord, isRefreshingDetails = false)
            putCachedMeaning(norm, merged)
            return merged
        }

        val cdnManager = cdnPackManager
        val hasLocalPack = cdnManager?.let {
            runCatching { it.hasCachedDictPack(norm) }.getOrDefault(false)
        } ?: false

        if (hasLocalPack) {
            val localCdn = runCatching { cdnManager.getCachedDictPackEntry(norm) }.getOrNull()
            if (localCdn != null) {
                val merged = mergeWithOfflineEntry(localCdn, offlineEntry)
                    .copy(word = displayWord, sourceLabel = "CDN", isRefreshingDetails = false)
                putCachedMeaning(norm, merged)
                return merged
            }
        }

        buildOfflinePreview(norm, displayWord)?.let { offline ->
            putCachedMeaning(norm, offline)
            return offline
        }

        if (!hasLocalPack && cdnManager != null) {
            val cdnEntry = withTimeoutOrNull(6_000L) {
                runCatching { cdnManager.getOrFetchDictPackEntry(norm) }.getOrNull()
            }
            if (cdnEntry != null) {
                val enrichedCdn = mergeWithOfflineEntry(cdnEntry, offlineEntry)
                    .copy(word = displayWord, sourceLabel = "CDN", isRefreshingDetails = false)
                putCachedMeaning(norm, enrichedCdn)
                persistToRoomCache(norm, enrichedCdn)
                return enrichedCdn
            }
        }

        val remote = withTimeoutOrNull(3_200L) {
            fetchRichMeaningOnline(norm, displayWord)
        }

        if (remote != null) {
            val enriched = mergeWithOfflineEntry(remote, offlineEntry)
                .copy(word = displayWord, isRefreshingDetails = false)
            putCachedMeaning(norm, enriched)
            persistToRoomCache(norm, enriched)
            return enriched
        }

        return buildOfflineRelationsFallback(norm, displayWord)
            ?: WordMeaningState.NotFound(word = displayWord, isOffline = true)
    }

    private fun buildOfflinePreview(norm: String, displayWord: String): WordMeaningState.Ready? {
        val offlineEntry = OfflineLexicon.entryFor(norm) ?: return null
        val def = offlineEntry.definition?.trim()?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercaseChar() }
            ?: return null
        val pos = offlineEntry.partOfSpeech?.replaceFirstChar { it.uppercaseChar() } ?: "Meaning"
        val syns = listOfNotNull(offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() })
        val ants = listOfNotNull(offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() })
        val group = WordMeaningGroup(
            partOfSpeech = pos,
            senses = listOf(WordMeaningSense(definition = def, synonyms = syns, antonyms = ants)),
            synonyms = syns,
            antonyms = ants
        )
        return WordMeaningState.Ready(
            word = displayWord,
            partOfSpeech = offlineEntry.partOfSpeech,
            definition = def,
            synonym = syns.firstOrNull(),
            antonym = ants.firstOrNull(),
            isOffline = true,
            meanings = listOf(group),
            synonyms = syns,
            antonyms = ants,
            sourceLabel = "OFFLINE",
            isRefreshingDetails = false
        )
    }

    private fun buildOfflineRelationsFallback(norm: String, displayWord: String): WordMeaningState.Ready? {
        val offlineEntry = OfflineLexicon.entryFor(norm) ?: return null
        if (offlineEntry.synonym == null && offlineEntry.antonym == null) return null
        val fallbackDef = buildString {
            offlineEntry.synonym?.let { append("Similar in meaning to \"$it\". ") }
            offlineEntry.antonym?.let { append("Opposite of \"$it\".") }
        }.trim()
        val syns = listOfNotNull(offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() })
        val ants = listOfNotNull(offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() })
        return WordMeaningState.Ready(
            word = displayWord,
            partOfSpeech = offlineEntry.partOfSpeech,
            definition = fallbackDef,
            synonym = syns.firstOrNull(),
            antonym = ants.firstOrNull(),
            isOffline = true,
            meanings = listOf(
                WordMeaningGroup(
                    partOfSpeech = offlineEntry.partOfSpeech ?: "Thesaurus",
                    senses = listOf(WordMeaningSense(definition = fallbackDef)),
                    synonyms = syns,
                    antonyms = ants
                )
            ),
            synonyms = syns,
            antonyms = ants,
            sourceLabel = "OFFLINE",
            isRefreshingDetails = false
        )
    }

    private fun mergeWithOfflineEntry(
        remote: WordMeaningState.Ready,
        offlineEntry: com.example.domain.engine.LexiconEntry?
    ): WordMeaningState.Ready {
        if (offlineEntry == null) return remote
        val offlineSyns = listOfNotNull(offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() })
        val offlineAnts = listOfNotNull(offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() })
        val mergedSyns = (remote.synonyms + offlineSyns)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(10)
        val mergedAnts = (remote.antonyms + offlineAnts)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(10)

        val offlineDef = offlineEntry.definition?.trim()?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercaseChar() }
        val mergedMeanings = if (offlineDef == null) {
            remote.meanings
        } else {
            val existingDefs = remote.meanings.flatMap { g -> g.senses.map { it.definition } }
                .ifEmpty { listOfNotNull(remote.definition.takeIf { it.isNotBlank() }) }
            val isDuplicate = existingDefs.any { isNearDuplicateDefinition(it, offlineDef) }
            if (isDuplicate) {
                remote.meanings
            } else {
                val offlinePos = expandPosTag(offlineEntry.partOfSpeech) ?: "Meaning"
                val offlineSense = WordMeaningSense(
                    definition = offlineDef,
                    synonyms = offlineSyns,
                    antonyms = offlineAnts
                )
                val baseGroups = if (remote.meanings.isNotEmpty()) {
                    remote.meanings
                } else {
                    listOf(
                        WordMeaningGroup(
                            partOfSpeech = expandPosTag(remote.partOfSpeech) ?: "Meaning",
                            senses = listOf(WordMeaningSense(definition = remote.definition)),
                            synonyms = remote.synonyms,
                            antonyms = remote.antonyms
                        )
                    )
                }
                val matchIdx = baseGroups.indexOfFirst { it.partOfSpeech.equals(offlinePos, ignoreCase = true) }
                if (matchIdx >= 0) {
                    baseGroups.mapIndexed { idx, group ->
                        if (idx == matchIdx) {
                            group.copy(
                                senses = group.senses + offlineSense,
                                synonyms = (group.synonyms + offlineSyns).distinctBy { it.lowercase(Locale.ROOT) },
                                antonyms = (group.antonyms + offlineAnts).distinctBy { it.lowercase(Locale.ROOT) }
                            )
                        } else {
                            group
                        }
                    }
                } else {
                    baseGroups + WordMeaningGroup(
                        partOfSpeech = offlinePos,
                        senses = listOf(offlineSense),
                        synonyms = offlineSyns,
                        antonyms = offlineAnts
                    )
                }
            }
        }

        return remote.copy(
            partOfSpeech = remote.partOfSpeech ?: expandPosTag(offlineEntry.partOfSpeech),
            definition = remote.definition.ifBlank { offlineDef.orEmpty() },
            synonym = remote.synonym ?: mergedSyns.firstOrNull(),
            antonym = remote.antonym ?: mergedAnts.firstOrNull(),
            meanings = mergedMeanings,
            synonyms = mergedSyns,
            antonyms = mergedAnts
        )
    }

    private fun isNearDuplicateDefinition(a: String, b: String): Boolean {
        val normA = normalizeDefText(a)
        val normB = normalizeDefText(b)
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB || normA.contains(normB) || normB.contains(normA)) return true

        val wordsA = normA.split(' ').filter { it.length >= 3 }.toSet()
        val wordsB = normB.split(' ').filter { it.length >= 3 }.toSet()
        if (wordsA.isEmpty() || wordsB.isEmpty()) return false
        val intersection = wordsA.count { it in wordsB }
        val union = (wordsA.size + wordsB.size) - intersection
        return union > 0 && (intersection.toFloat() / union.toFloat()) >= 0.78f
    }

    private fun normalizeDefText(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private suspend fun fetchRichMeaningOnline(
        norm: String,
        displayWord: String
    ): WordMeaningState.Ready? {
        fetchFullMeaningFromDictionaryApi(norm, displayWord)?.let { return it }
        for (lemma in OfflineLexicon.candidateLemmas(norm).take(2)) {
            fetchFullMeaningFromDictionaryApi(lemma, displayWord)?.let { return it }
        }
        return fetchFullMeaningFromDatamuse(norm, displayWord)
    }

    private suspend fun fetchFullMeaningFromDictionaryApi(
        norm: String,
        displayWord: String
    ): WordMeaningState.Ready? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$norm"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val rawJson = resp.body?.string() ?: return@runCatching null
                parseDictionaryApiJson(rawJson, displayWord)
            }
        }.getOrNull()
    }

    fun parseDictionaryApiJson(
        rawJson: String,
        displayWord: String
    ): WordMeaningState.Ready? {
        return runCatching {
            val arr = jsonListAdapter.fromJson(rawJson) ?: return null
            if (arr.isEmpty()) return null

            var resolvedPhonetic: String? = null
            val sensesByPos = linkedMapOf<String, MutableList<WordMeaningSense>>()
            val synsByPos = linkedMapOf<String, LinkedHashSet<String>>()
            val antsByPos = linkedMapOf<String, LinkedHashSet<String>>()
            val allSyns = LinkedHashSet<String>()
            val allAnts = LinkedHashSet<String>()

            for (rawEntry in arr) {
                val entry = rawEntry as? Map<*, *> ?: continue
                if (resolvedPhonetic == null) {
                    resolvedPhonetic = (entry["phonetic"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                }
                if (resolvedPhonetic == null) {
                    val phonetics = entry["phonetics"] as? List<*>
                    if (phonetics != null) {
                        for (rawP in phonetics) {
                            val text = ((rawP as? Map<*, *>)?.get("text") as? String)?.trim()
                            if (!text.isNullOrBlank()) {
                                resolvedPhonetic = text
                                break
                            }
                        }
                    }
                }

                val meanings = entry["meanings"] as? List<*> ?: continue
                for (rawMeaning in meanings) {
                    val meaning = rawMeaning as? Map<*, *> ?: continue
                    val pos = (meaning["partOfSpeech"] as? String)
                        .orEmpty()
                        .trim()
                        .replaceFirstChar { it.uppercaseChar() }
                        .ifBlank { "Meaning" }

                    val posSyns = synsByPos.getOrPut(pos) { LinkedHashSet() }
                    val posAnts = antsByPos.getOrPut(pos) { LinkedHashSet() }
                    collectWords(meaning["synonyms"] as? List<*>, posSyns, allSyns)
                    collectWords(meaning["antonyms"] as? List<*>, posAnts, allAnts)

                    val posSenses = sensesByPos.getOrPut(pos) { mutableListOf() }
                    val defs = meaning["definitions"] as? List<*> ?: continue
                    for (rawDefObj in defs) {
                        if (posSenses.size >= 5) break
                        val defObj = rawDefObj as? Map<*, *> ?: continue
                        val rawDef = (defObj["definition"] as? String).orEmpty().trim()
                        if (rawDef.length < 4) continue
                        val cleanDef = rawDef.replaceFirstChar { it.uppercaseChar() }
                        if (posSenses.any { it.definition.equals(cleanDef, ignoreCase = true) }) continue
                        val example = (defObj["example"] as? String)?.trim()?.takeIf { it.isNotBlank() }
                            ?.replaceFirstChar { it.uppercaseChar() }

                        val senseSyns = LinkedHashSet<String>()
                        val senseAnts = LinkedHashSet<String>()
                        collectWords(defObj["synonyms"] as? List<*>, senseSyns, posSyns, allSyns)
                        collectWords(defObj["antonyms"] as? List<*>, senseAnts, posAnts, allAnts)

                        posSenses.add(
                            WordMeaningSense(
                                definition = cleanDef,
                                example = example,
                                synonyms = senseSyns.take(4),
                                antonyms = senseAnts.take(4)
                            )
                        )
                    }
                }
            }

            val groups = sensesByPos.entries
                .filter { it.value.isNotEmpty() }
                .map { (pos, senses) ->
                    WordMeaningGroup(
                        partOfSpeech = pos,
                        senses = senses,
                        synonyms = synsByPos[pos]?.take(6).orEmpty(),
                        antonyms = antsByPos[pos]?.take(6).orEmpty()
                    )
                }
            if (groups.isEmpty()) return null

            val firstGroup = groups.first()
            val firstSense = firstGroup.senses.first()
            val mergedSyns = allSyns.take(8)
            val mergedAnts = allAnts.take(8)

            WordMeaningState.Ready(
                word = displayWord,
                partOfSpeech = firstGroup.partOfSpeech,
                definition = firstSense.definition,
                synonym = mergedSyns.firstOrNull(),
                antonym = mergedAnts.firstOrNull(),
                isOffline = false,
                phonetic = resolvedPhonetic,
                meanings = groups,
                synonyms = mergedSyns,
                antonyms = mergedAnts,
                sourceLabel = "DICTIONARY",
                isRefreshingDetails = false
            )
        }.getOrNull()
    }

    private fun collectWords(
        arr: List<*>?,
        vararg targets: MutableSet<String>
    ) {
        if (arr == null) return
        for (item in arr) {
            val w = (item as? String)?.trim().orEmpty()
            if (w.isBlank() || w.length > 32) continue
            val formatted = w.replaceFirstChar { it.uppercaseChar() }
            for (set in targets) {
                set.add(formatted)
            }
        }
    }

    private suspend fun fetchFullMeaningFromDatamuse(
        norm: String,
        displayWord: String
    ): WordMeaningState.Ready? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.datamuse.com/words".toHttpUrl().newBuilder()
                .addQueryParameter("sp", norm)
                .addQueryParameter("md", "dp")
                .addQueryParameter("max", "5")
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string() ?: return@runCatching null
                val arr = jsonListAdapter.fromJson(raw) ?: return@runCatching null
                val sensesByPos = linkedMapOf<String, MutableList<WordMeaningSense>>()
                for (rawObj in arr) {
                    val obj = rawObj as? Map<*, *> ?: continue
                    val word = (obj["word"] as? String).orEmpty().lowercase(Locale.ROOT)
                    if (word != norm) continue
                    val defs = obj["defs"] as? List<*> ?: continue
                    for (rawDef in defs) {
                        val rawItem = (rawDef as? String)?.trim().orEmpty()
                        val tabIdx = rawItem.indexOf('\t')
                        val posTag = if (tabIdx > 0) rawItem.substring(0, tabIdx).trim() else null
                        val pos = expandPosTag(posTag) ?: "Meaning"
                        val defText = (if (tabIdx >= 0) rawItem.substring(tabIdx + 1) else rawItem)
                            .trim()
                            .replaceFirstChar { it.uppercaseChar() }
                        if (defText.isBlank()) continue
                        val list = sensesByPos.getOrPut(pos) { mutableListOf() }
                        if (list.size < 4 && list.none { it.definition.equals(defText, ignoreCase = true) }) {
                            list.add(WordMeaningSense(definition = defText))
                        }
                    }
                }
                if (sensesByPos.isEmpty()) return@runCatching null

                val synList = fetchDatamuseWordList(norm, "rel_syn", limit = 6)
                val antList = fetchDatamuseWordList(norm, "rel_ant", limit = 6)
                val groups = sensesByPos.map { (pos, senses) ->
                    WordMeaningGroup(
                        partOfSpeech = pos,
                        senses = senses
                    )
                }
                val firstGroup = groups.first()
                WordMeaningState.Ready(
                    word = displayWord,
                    partOfSpeech = firstGroup.partOfSpeech,
                    definition = firstGroup.senses.first().definition,
                    synonym = synList.firstOrNull(),
                    antonym = antList.firstOrNull(),
                    isOffline = false,
                    meanings = groups,
                    synonyms = synList,
                    antonyms = antList,
                    sourceLabel = "DICTIONARY",
                    isRefreshingDetails = false
                )
            }
        }.getOrNull()
    }

    private suspend fun fetchDatamuseWordList(
        word: String,
        relationParam: String,
        limit: Int = 6
    ): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.datamuse.com/words".toHttpUrl().newBuilder()
                .addQueryParameter(relationParam, word)
                .addQueryParameter("max", "10")
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string() ?: return@runCatching emptyList()
                val arr = jsonListAdapter.fromJson(raw) ?: return@runCatching emptyList()
                val out = mutableListOf<String>()
                for (rawObj in arr) {
                    val obj = rawObj as? Map<*, *> ?: continue
                    val cand = (obj["word"] as? String).orEmpty().trim()
                    if (cand.isBlank() || cand.contains(' ')) continue
                    if (cand.equals(word, ignoreCase = true)) continue
                    out.add(cand.replaceFirstChar { it.uppercaseChar() })
                    if (out.size >= limit) break
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun readFromRoomCache(norm: String, displayWord: String): WordMeaningState.Ready? {
        val dao = wordMeaningCacheDao ?: return null
        val candidates = listOf(norm) + OfflineLexicon.candidateLemmas(norm).take(2)
        for (key in candidates) {
            val entity = runCatching { dao.getByWord(key) }.getOrNull() ?: continue
            val groups = deserializeMeaningGroups(entity.meaningsJson)
            val syns = entity.synonymsCsv.split('|').filter { it.isNotBlank() }
            val ants = entity.antonymsCsv.split('|').filter { it.isNotBlank() }
            return WordMeaningState.Ready(
                word = displayWord,
                partOfSpeech = entity.primaryPartOfSpeech,
                definition = entity.primaryDefinition,
                synonym = syns.firstOrNull(),
                antonym = ants.firstOrNull(),
                isOffline = true,
                phonetic = entity.phonetic,
                meanings = groups,
                synonyms = syns,
                antonyms = ants,
                sourceLabel = "CACHED",
                isRefreshingDetails = false
            )
        }
        return null
    }

    private suspend fun persistToRoomCache(norm: String, ready: WordMeaningState.Ready) {
        val dao = wordMeaningCacheDao ?: return
        runCatching {
            val entity = CachedWordMeaningEntity(
                normalizedWord = norm,
                displayWord = ready.word,
                phonetic = ready.phonetic,
                primaryPartOfSpeech = ready.partOfSpeech,
                primaryDefinition = ready.definition,
                meaningsJson = serializeMeaningGroups(ready.meanings),
                synonymsCsv = ready.synonyms.joinToString("|"),
                antonymsCsv = ready.antonyms.joinToString("|"),
                sourceLabel = ready.sourceLabel,
                cachedAtMillis = System.currentTimeMillis()
            )
            dao.upsertMeaning(entity)
            dao.pruneOldEntries()
        }
    }

    private fun serializeMeaningGroups(groups: List<WordMeaningGroup>): String {
        val rawGroups = groups.map { group ->
            mapOf(
                "pos" to group.partOfSpeech,
                "syns" to group.synonyms,
                "ants" to group.antonyms,
                "senses" to group.senses.map { sense ->
                    buildMap<String, Any> {
                        put("def", sense.definition)
                        if (!sense.example.isNullOrBlank()) put("ex", sense.example)
                        if (sense.synonyms.isNotEmpty()) put("syns", sense.synonyms)
                        if (sense.antonyms.isNotEmpty()) put("ants", sense.antonyms)
                    }
                }
            )
        }
        return jsonListAdapter.toJson(rawGroups)
    }

    private fun deserializeMeaningGroups(json: String): List<WordMeaningGroup> {
        return runCatching {
            val arr = jsonListAdapter.fromJson(json) ?: return emptyList()
            val groups = mutableListOf<WordMeaningGroup>()
            for (rawObj in arr) {
                val gObj = rawObj as? Map<*, *> ?: continue
                val pos = (gObj["pos"] as? String).orEmpty().ifBlank { "Meaning" }
                val gSyns = rawListToStrings(gObj["syns"] as? List<*>)
                val gAnts = rawListToStrings(gObj["ants"] as? List<*>)
                val sensesArr = gObj["senses"] as? List<*>
                val senses = mutableListOf<WordMeaningSense>()
                if (sensesArr != null) {
                    for (rawSense in sensesArr) {
                        val sObj = rawSense as? Map<*, *> ?: continue
                        val def = (sObj["def"] as? String).orEmpty().trim()
                        if (def.isBlank()) continue
                        senses.add(
                            WordMeaningSense(
                                definition = def,
                                example = (sObj["ex"] as? String)?.takeIf { it.isNotBlank() },
                                synonyms = rawListToStrings(sObj["syns"] as? List<*>),
                                antonyms = rawListToStrings(sObj["ants"] as? List<*>)
                            )
                        )
                    }
                }
                if (senses.isNotEmpty()) {
                    groups.add(WordMeaningGroup(pos, senses, gSyns, gAnts))
                }
            }
            groups
        }.getOrDefault(emptyList())
    }

    private fun rawListToStrings(arr: List<*>?): List<String> {
        if (arr == null) return emptyList()
        return buildList(arr.size) {
            for (item in arr) {
                val v = (item as? String)?.trim().orEmpty()
                if (v.isNotBlank()) add(v)
            }
        }
    }

    private fun expandPosTag(tag: String?): String? = when (tag?.lowercase(Locale.ROOT)) {
        "n" -> "Noun"
        "v" -> "Verb"
        "adj" -> "Adjective"
        "adv" -> "Adverb"
        else -> tag?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercaseChar() }
    }

    suspend fun enrichTargets(
        targets: List<TargetWord>,
        handcraftedClues: Map<String, String>,
        allowNetworkLookup: Boolean = true
    ): List<TargetWord> = coroutineScope {
        val needsLookup = targets.any {
            it.clueKind in setOf(
                WordClueKind.SYNONYM,
                WordClueKind.ANTONYM,
                WordClueKind.DEFINITION,
                WordClueKind.RHYME
            )
        }
        if (!needsLookup) return@coroutineScope targets

        targets.map { target ->
            async(Dispatchers.IO) {
                enrichSingleTarget(
                    target = target,
                    handcrafted = handcraftedClues[target.normalizedWord],
                    allowNetworkLookup = allowNetworkLookup
                )
            }
        }.awaitAll()
    }

    private suspend fun enrichSingleTarget(
        target: TargetWord,
        handcrafted: String?,
        allowNetworkLookup: Boolean = true
    ): TargetWord {
        val kind = target.clueKind
        if (kind == WordClueKind.DIRECT || kind == WordClueKind.BLANKS || kind == WordClueKind.JUMBLED || kind == WordClueKind.CONTEXT) {
            return target
        }

        if (handcrafted != null && (kind == WordClueKind.DEFINITION || kind == WordClueKind.CONTEXT)) {
            return target.copy(clueKind = WordClueKind.DEFINITION, clueDisplay = handcrafted)
        }

        OfflineLexicon.resolveOfflineClue(
            normalizedWord = target.normalizedWord,
            kind = kind,
            allowLooseSynonym = !allowNetworkLookup
        )?.let { (resolvedKind, display) ->
            return target.copy(clueKind = resolvedKind, clueDisplay = display)
        }

        // Check locally downloaded CDN dictionary packs (zero network wait) before hitting live APIs.
        resolveFromCachedCdnDict(target.normalizedWord, kind)?.let { (resolvedKind, display) ->
            return target.copy(clueKind = resolvedKind, clueDisplay = display)
        }

        val lenHint = OfflineLexicon.letterCountHint(target.normalizedWord)

        val resolved: Pair<WordClueKind, String>? = if (!allowNetworkLookup) {
            null
        } else {
            withTimeoutOrNull(2_800L) {
                when (kind) {
                    WordClueKind.SYNONYM -> {
                        val syns = fetchDatamuseWords(target.normalizedWord, "rel_syn", maxResults = 2, minScore = 100)
                        when {
                            syns.size >= 2 -> WordClueKind.SYNONYM to formatSynonymClue(syns, lenHint)
                            else -> fetchDictionaryDefinition(target.normalizedWord)?.let {
                                WordClueKind.DEFINITION to it
                            } ?: syns.firstOrNull()?.let {
                                WordClueKind.SYNONYM to formatSynonymClue(listOf(it), lenHint)
                            }
                        }
                    }
                    WordClueKind.ANTONYM -> {
                        fetchDatamuseWords(target.normalizedWord, "rel_ant", maxResults = 1, minScore = 0).firstOrNull()?.let {
                            WordClueKind.ANTONYM to "Opposite of \"${it.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                        } ?: fetchDictionaryDefinition(target.normalizedWord)?.let {
                            WordClueKind.DEFINITION to it
                        } ?: fetchDatamuseWords(target.normalizedWord, "rel_syn", maxResults = 2, minScore = 100)
                            .takeIf { it.isNotEmpty() }?.let {
                                WordClueKind.SYNONYM to formatSynonymClue(it, lenHint)
                            }
                    }
                    WordClueKind.RHYME -> {
                        fetchDatamuseWords(target.normalizedWord, "rel_rhy", maxResults = 1, minScore = 0).firstOrNull()?.let {
                            WordClueKind.RHYME to "Rhymes with \"${it.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                        } ?: fetchDictionaryDefinition(target.normalizedWord)?.let {
                            WordClueKind.DEFINITION to it
                        }
                    }
                    WordClueKind.DEFINITION -> {
                        val def = handcrafted ?: fetchDictionaryDefinition(target.normalizedWord)
                        def?.let { WordClueKind.DEFINITION to it }
                    }
                    else -> null
                }
            }
        }

        if (resolved != null) {
            return target.copy(clueKind = resolved.first, clueDisplay = resolved.second)
        }
        if (handcrafted != null) {
            return target.copy(clueKind = WordClueKind.DEFINITION, clueDisplay = handcrafted)
        }
        if (allowNetworkLookup) {
            OfflineLexicon.resolveOfflineClue(
                normalizedWord = target.normalizedWord,
                kind = kind,
                allowLooseSynonym = true
            )?.let { (resolvedKind, display) ->
                return target.copy(clueKind = resolvedKind, clueDisplay = display)
            }
        }
        // Deterministic hard fallback: Jumbled for longer words, Context for short words if available, else Blanks
        val fallbackKind = when {
            target.normalizedWord.length >= 6 -> WordClueKind.JUMBLED
            target.contextClue.contains("____") -> WordClueKind.CONTEXT
            else -> WordClueKind.BLANKS
        }
        val fallbackText = when (fallbackKind) {
            WordClueKind.JUMBLED -> target.jumbledDisplay
            WordClueKind.CONTEXT -> target.contextClue
            else -> target.blankedDisplay
        }
        return target.copy(clueKind = fallbackKind, clueDisplay = fallbackText)
    }

    private suspend fun resolveFromCachedCdnDict(
        word: String,
        kind: WordClueKind
    ): Pair<WordClueKind, String>? {
        val manager = cdnPackManager ?: return null
        val ready = runCatching { manager.getCachedDictPackEntry(word) }.getOrNull() ?: return null
        val targetRoot = PuzzleGenerator.canonicalRoot(word)
        val lenHint = OfflineLexicon.letterCountHint(word)

        fun isSafeClueWord(candidate: String): Boolean {
            val clean = candidate.trim()
            if (clean.isBlank() || clean.contains(' ')) return false
            val normCand = clean.lowercase(Locale.ROOT)
            if (normCand == word || normCand.contains(word) || word.contains(normCand)) return false
            if (targetRoot.length >= 4) {
                val candRoot = PuzzleGenerator.canonicalRoot(normCand)
                if (normCand.contains(targetRoot) || word.contains(candRoot)) return false
            }
            return true
        }

        fun pickSafeDefinition(): String? {
            for (group in ready.meanings) {
                val posPrefix = group.partOfSpeech.trim()
                    .takeIf { it.isNotBlank() && !it.equals("Meaning", ignoreCase = true) }
                    ?.let { "[${it.lowercase(Locale.ROOT).take(4)}] " }
                    .orEmpty()
                for (sense in group.senses) {
                    val rawDef = sense.definition.trim()
                    if (rawDef.length !in 12..110) continue
                    val lowerDef = rawDef.lowercase(Locale.ROOT)
                    if (lowerDef.contains(word) || (targetRoot.length >= 4 && lowerDef.contains(targetRoot))) continue
                    return "$posPrefix$rawDef $lenHint".trim()
                }
            }
            return null
        }

        val safeSyns = ready.synonyms.filter(::isSafeClueWord).take(2)
        val safeAnt = ready.antonyms.firstOrNull(::isSafeClueWord)

        return when (kind) {
            WordClueKind.SYNONYM -> when {
                safeSyns.isNotEmpty() -> WordClueKind.SYNONYM to formatSynonymClue(safeSyns, lenHint)
                else -> pickSafeDefinition()?.let { WordClueKind.DEFINITION to it }
            }
            WordClueKind.ANTONYM -> when {
                safeAnt != null ->
                    WordClueKind.ANTONYM to "Opposite of \"${safeAnt.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                safeSyns.isNotEmpty() -> WordClueKind.SYNONYM to formatSynonymClue(safeSyns, lenHint)
                else -> pickSafeDefinition()?.let { WordClueKind.DEFINITION to it }
            }
            WordClueKind.DEFINITION, WordClueKind.RHYME ->
                pickSafeDefinition()?.let { WordClueKind.DEFINITION to it }
            else -> null
        }
    }

    private fun formatSynonymClue(synonyms: List<String>, lenHint: String): String {
        val quoted = synonyms.take(2).joinToString(", ") { raw ->
            "\"${raw.replaceFirstChar(Char::uppercaseChar)}\""
        }
        return "Similar to $quoted $lenHint".trim()
    }

    private suspend fun fetchDatamuseWords(
        word: String,
        relationParam: String,
        maxResults: Int,
        minScore: Int
    ): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.datamuse.com/words".toHttpUrl().newBuilder()
                .addQueryParameter(relationParam, word)
                .addQueryParameter("max", "12")
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val raw = resp.body?.string() ?: return@runCatching emptyList()
                val arr = jsonListAdapter.fromJson(raw) ?: return@runCatching emptyList()
                val targetRoot = PuzzleGenerator.canonicalRoot(word)
                val out = ArrayList<String>(maxResults)
                val seen = HashSet<String>()
                for (rawObj in arr) {
                    val obj = rawObj as? Map<*, *> ?: continue
                    val scoreNum = (obj["score"] as? Number)?.toDouble()
                    if (minScore > 0 && scoreNum != null && scoreNum < minScore) continue
                    val candidate = (obj["word"] as? String).orEmpty().trim()
                    if (candidate.isBlank() || candidate.contains(" ")) continue
                    val normCand = candidate.lowercase(Locale.ROOT)
                    if (normCand == word || !seen.add(normCand)) continue
                    // Anti-spoiler check: never leak the target root inside the clue
                    if (normCand.contains(targetRoot) || word.contains(normCand)) continue
                    val candRoot = PuzzleGenerator.canonicalRoot(normCand)
                    if (targetRoot.length >= 4 && (normCand.contains(targetRoot) || word.contains(candRoot))) continue
                    out.add(candidate)
                    if (out.size >= maxResults) break
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchDictionaryDefinition(word: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$word"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string() ?: return@runCatching null
                val arr = jsonListAdapter.fromJson(raw) ?: return@runCatching null
                val targetRoot = PuzzleGenerator.canonicalRoot(word)
                val lenHint = OfflineLexicon.letterCountHint(word)
                val firstEntry = arr.firstOrNull() as? Map<*, *> ?: return@runCatching null
                val meanings = firstEntry["meanings"] as? List<*> ?: return@runCatching null
                for (rawMeaning in meanings) {
                    val meaning = rawMeaning as? Map<*, *> ?: continue
                    val pos = (meaning["partOfSpeech"] as? String).orEmpty()
                    val defs = meaning["definitions"] as? List<*> ?: continue
                    for (rawDefObj in defs) {
                        val defObj = rawDefObj as? Map<*, *> ?: continue
                        val rawDef = (defObj["definition"] as? String).orEmpty().trim()
                        if (rawDef.length !in 12..85) continue
                        val lowerDef = rawDef.lowercase(Locale.ROOT)
                        // Anti-spoiler check: reject definitions that contain the target word or root
                        if (lowerDef.contains(word) || (targetRoot.length >= 4 && lowerDef.contains(targetRoot))) continue
                        val prefix = if (pos.isNotBlank()) "[${pos.take(4)}] " else ""
                        return@runCatching "$prefix$rawDef $lenHint".trim()
                    }
                }
                null
            }
        }.getOrNull()
    }

    companion object {
        const val MAX_MEANING_CACHE_ENTRIES = 180
    }
}
