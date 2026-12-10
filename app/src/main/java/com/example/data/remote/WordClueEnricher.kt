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

class WordClueEnricher(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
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
