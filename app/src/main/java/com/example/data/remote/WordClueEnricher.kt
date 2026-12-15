package com.example.data.remote

import com.example.domain.engine.OfflineLexicon
import com.example.domain.engine.PuzzleGenerator
import com.example.domain.model.TargetWord
import com.example.domain.model.WordClueKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

sealed interface WordMeaningState {
    val word: String

    data class Loading(override val word: String) : WordMeaningState

    data class Ready(
        override val word: String,
        val partOfSpeech: String? = null,
        val definition: String,
        val synonym: String? = null,
        val antonym: String? = null,
        val isOffline: Boolean = false
    ) : WordMeaningState

    data class NotFound(
        override val word: String,
        val isOffline: Boolean = false
    ) : WordMeaningState
}

class WordClueEnricher(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    private val meaningCache = ConcurrentHashMap<String, WordMeaningState.Ready>()

    suspend fun lookupWordMeaning(rawWord: String): WordMeaningState {
        val norm = PuzzleGenerator.normalizeWord(rawWord)
        val displayWord = rawWord.trim().ifBlank { norm }
            .replaceFirstChar { it.uppercaseChar() }
        if (norm.isBlank()) {
            return WordMeaningState.NotFound(displayWord)
        }

        meaningCache[norm]?.let { return it }

        val offlineEntry = OfflineLexicon.entryFor(norm)
        if (offlineEntry?.definition != null) {
            val ready = WordMeaningState.Ready(
                word = displayWord,
                partOfSpeech = offlineEntry.partOfSpeech,
                definition = offlineEntry.definition.replaceFirstChar { it.uppercaseChar() },
                synonym = offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() },
                antonym = offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() },
                isOffline = true
            )
            meaningCache[norm] = ready
            return ready
        }

        val remote = withTimeoutOrNull(3_200L) {
            fetchFullMeaningFromDictionaryApi(norm, displayWord)
                ?: fetchFullMeaningFromDatamuse(norm, displayWord)
        }

        if (remote != null) {
            val enriched = if (offlineEntry != null) {
                remote.copy(
                    synonym = remote.synonym ?: offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() },
                    antonym = remote.antonym ?: offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() }
                )
            } else {
                remote
            }
            meaningCache[norm] = enriched
            return enriched
        }

        if (offlineEntry != null && (offlineEntry.synonym != null || offlineEntry.antonym != null)) {
            val fallbackDef = buildString {
                offlineEntry.synonym?.let { append("Similar in meaning to \"$it\". ") }
                offlineEntry.antonym?.let { append("Opposite of \"$it\".") }
            }.trim()
            val ready = WordMeaningState.Ready(
                word = displayWord,
                partOfSpeech = offlineEntry.partOfSpeech,
                definition = fallbackDef,
                synonym = offlineEntry.synonym?.replaceFirstChar { it.uppercaseChar() },
                antonym = offlineEntry.antonym?.replaceFirstChar { it.uppercaseChar() },
                isOffline = true
            )
            meaningCache[norm] = ready
            return ready
        }

        return WordMeaningState.NotFound(
            word = displayWord,
            isOffline = true
        )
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
                val arr = JSONArray(resp.body?.string() ?: return@runCatching null)
                val firstEntry = arr.optJSONObject(0) ?: return@runCatching null
                val meanings = firstEntry.optJSONArray("meanings") ?: return@runCatching null
                var foundPos: String? = null
                var foundDef: String? = null
                var foundSyn: String? = null
                var foundAnt: String? = null

                for (m in 0 until meanings.length()) {
                    val meaning = meanings.optJSONObject(m) ?: continue
                    val pos = meaning.optString("partOfSpeech").takeIf { it.isNotBlank() }
                    if (foundSyn == null) {
                        val synArr = meaning.optJSONArray("synonyms")
                        if (synArr != null && synArr.length() > 0) {
                            foundSyn = synArr.optString(0).takeIf { it.isNotBlank() }
                        }
                    }
                    if (foundAnt == null) {
                        val antArr = meaning.optJSONArray("antonyms")
                        if (antArr != null && antArr.length() > 0) {
                            foundAnt = antArr.optString(0).takeIf { it.isNotBlank() }
                        }
                    }
                    if (foundDef == null) {
                        val defs = meaning.optJSONArray("definitions") ?: continue
                        for (d in 0 until defs.length()) {
                            val defObj = defs.optJSONObject(d) ?: continue
                            val rawDef = defObj.optString("definition").trim()
                            if (rawDef.length >= 6) {
                                foundPos = pos
                                foundDef = rawDef
                                break
                            }
                        }
                    }
                }

                val finalDef = foundDef ?: return@runCatching null
                WordMeaningState.Ready(
                    word = displayWord,
                    partOfSpeech = foundPos?.replaceFirstChar { it.uppercaseChar() },
                    definition = finalDef,
                    synonym = foundSyn?.replaceFirstChar { it.uppercaseChar() },
                    antonym = foundAnt?.replaceFirstChar { it.uppercaseChar() },
                    isOffline = false
                )
            }
        }.getOrNull()
    }

    private suspend fun fetchFullMeaningFromDatamuse(
        norm: String,
        displayWord: String
    ): WordMeaningState.Ready? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.datamuse.com/words".toHttpUrl().newBuilder()
                .addQueryParameter("sp", norm)
                .addQueryParameter("md", "dp")
                .addQueryParameter("max", "3")
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONArray(resp.body?.string() ?: return@runCatching null)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val word = obj.optString("word").lowercase(Locale.ROOT)
                    if (word != norm) continue
                    val defs = obj.optJSONArray("defs") ?: continue
                    if (defs.length() == 0) continue
                    val raw = defs.optString(0).trim()
                    val tabIdx = raw.indexOf('\t')
                    val pos = if (tabIdx > 0) raw.substring(0, tabIdx).trim() else null
                    val defText = (if (tabIdx >= 0) raw.substring(tabIdx + 1) else raw).trim()
                    if (defText.isBlank()) continue
                    val syn = fetchDatamuseWord(norm, "rel_syn")
                    return@runCatching WordMeaningState.Ready(
                        word = displayWord,
                        partOfSpeech = expandPosTag(pos),
                        definition = defText.replaceFirstChar { it.uppercaseChar() },
                        synonym = syn?.replaceFirstChar { it.uppercaseChar() },
                        isOffline = false
                    )
                }
                null
            }
        }.getOrNull()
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

        OfflineLexicon.resolveOfflineClue(target.normalizedWord, kind)?.let { (resolvedKind, display) ->
            return target.copy(clueKind = resolvedKind, clueDisplay = display)
        }

        val resolved: Pair<WordClueKind, String>? = if (!allowNetworkLookup) {
            null
        } else {
            withTimeoutOrNull(2_800L) {
            when (kind) {
                WordClueKind.SYNONYM -> {
                    fetchDatamuseWord(target.normalizedWord, "rel_syn")?.let {
                        WordClueKind.SYNONYM to "Similar to \"${it.replaceFirstChar(Char::uppercaseChar)}\" (${target.normalizedWord.length})"
                    } ?: fetchDictionaryDefinition(target.normalizedWord)?.let {
                        WordClueKind.DEFINITION to it
                    }
                }
                WordClueKind.ANTONYM -> {
                    fetchDatamuseWord(target.normalizedWord, "rel_ant")?.let {
                        WordClueKind.ANTONYM to "Opposite of \"${it.replaceFirstChar(Char::uppercaseChar)}\" (${target.normalizedWord.length})"
                    } ?: fetchDatamuseWord(target.normalizedWord, "rel_syn")?.let {
                        WordClueKind.SYNONYM to "Similar to \"${it.replaceFirstChar(Char::uppercaseChar)}\" (${target.normalizedWord.length})"
                    }
                }
                WordClueKind.RHYME -> {
                    fetchDatamuseWord(target.normalizedWord, "rel_rhy")?.let {
                        WordClueKind.RHYME to "Rhymes with \"${it.replaceFirstChar(Char::uppercaseChar)}\" (${target.normalizedWord.length})"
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

        return if (resolved != null) {
            target.copy(clueKind = resolved.first, clueDisplay = resolved.second)
        } else if (handcrafted != null) {
            target.copy(clueKind = WordClueKind.DEFINITION, clueDisplay = handcrafted)
        } else {
            // Deterministic fallback to Jumbled or Blanks when offline or API returns nothing
            val fallbackKind = if (target.normalizedWord.length >= 6) WordClueKind.JUMBLED else WordClueKind.BLANKS
            val fallbackText = if (fallbackKind == WordClueKind.JUMBLED) target.jumbledDisplay else target.blankedDisplay
            target.copy(clueKind = fallbackKind, clueDisplay = fallbackText)
        }
    }

    private suspend fun fetchDatamuseWord(word: String, relationParam: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.datamuse.com/words".toHttpUrl().newBuilder()
                .addQueryParameter(relationParam, word)
                .addQueryParameter("max", "8")
                .build()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONArray(resp.body?.string() ?: return@runCatching null)
                val targetRoot = PuzzleGenerator.canonicalRoot(word)
                for (i in 0 until arr.length()) {
                    val candidate = arr.optJSONObject(i)?.optString("word").orEmpty().trim()
                    if (candidate.isBlank() || candidate.contains(" ")) continue
                    val normCand = candidate.lowercase(Locale.ROOT)
                    if (normCand == word) continue
                    // Anti-spoiler check: never leak the target root inside the clue
                    if (normCand.contains(targetRoot) || word.contains(normCand)) continue
                    return@runCatching candidate
                }
                null
            }
        }.getOrNull()
    }

    private suspend fun fetchDictionaryDefinition(word: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$word"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONArray(resp.body?.string() ?: return@runCatching null)
                val targetRoot = PuzzleGenerator.canonicalRoot(word)
                val firstEntry = arr.optJSONObject(0) ?: return@runCatching null
                val meanings = firstEntry.optJSONArray("meanings") ?: return@runCatching null
                for (m in 0 until meanings.length()) {
                    val meaning = meanings.optJSONObject(m) ?: continue
                    val pos = meaning.optString("partOfSpeech")
                    val defs = meaning.optJSONArray("definitions") ?: continue
                    for (d in 0 until defs.length()) {
                        val rawDef = defs.optJSONObject(d)?.optString("definition").orEmpty().trim()
                        if (rawDef.length !in 12..85) continue
                        val lowerDef = rawDef.lowercase(Locale.ROOT)
                        // Anti-spoiler check: reject definitions that contain the target word or root
                        if (lowerDef.contains(word) || (targetRoot.length >= 4 && lowerDef.contains(targetRoot))) continue
                        val prefix = if (pos.isNotBlank()) "[${pos.take(4)}] " else ""
                        return@runCatching "$prefix$rawDef (${word.length})"
                    }
                }
                null
            }
        }.getOrNull()
    }
}
