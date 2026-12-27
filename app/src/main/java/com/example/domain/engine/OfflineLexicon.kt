package com.example.domain.engine

import android.content.Context
import com.example.domain.model.WordClueKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Arrays
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

enum class VocabRarity(val tier: Int, val label: String) {
    COMMON(1, "Common"),
    STANDARD(2, "Standard"),
    RARE_LITERARY(3, "Literary")
}

data class LexiconEntry(
    val word: String,
    val rarity: VocabRarity,
    val synonym: String? = null,
    val antonym: String? = null,
    val definition: String? = null,
    val rhyme: String? = null,
    val partOfSpeech: String? = null
)

/**
 * Compact 100% offline thesaurus, dictionary, rhyme, and vocabulary-rarity index.
 * Combines curated core entries with the bundled Open English WordNet 2026 asset (68,800+ words)
 * plus morphological root/lemma resolution so any English paragraph gets rich offline clues.
 */
object OfflineLexicon {

    private val wordNetAssetCandidates = listOf(
        "wordnet_lexicon.bin",
        "wordnet_lexicon.tsv",
        "wordnet_lexicon.tsv.gz"
    )
    private val wordFreqAssetCandidates = listOf(
        "word_freq.bin",
        "word_freq.txt",
        "word_freq.txt.gz"
    )
    private val rhymeAssetCandidates = listOf(
        "cmudict_rhyme.bin",
        "cmudict_rhyme.tsv",
        "cmudict_rhyme.tsv.gz"
    )

    private const val COMMON_FREQ_CUTOFF = 8_000
    private const val STANDARD_FREQ_CUTOFF = 28_000

    private data class RhymeBucket(
        val clueCount: Int,
        val words: Array<String>
    )

    private class FrequencyIndex(
        val words: Array<String>,
        val ranks: IntArray
    ) {
        val size: Int get() = words.size
        fun isNotEmpty(): Boolean = words.isNotEmpty()
        fun rankOf(word: String): Int {
            val idx = Arrays.binarySearch(words, word)
            return if (idx >= 0) ranks[idx] else -1
        }
        companion object {
            val EMPTY = FrequencyIndex(emptyArray(), IntArray(0))
        }
    }

    private val entries: Map<String, LexiconEntry> by lazy { buildEntries() }
    private val commonWordSet: Set<String> by lazy { buildCommonWordSet() }
    private val literaryWordSet: Set<String> by lazy { buildLiteraryWordSet() }
    private val wordNetRawMap = ConcurrentHashMap<String, String>(72_000)
    @Volatile
    private var freqIndex: FrequencyIndex = FrequencyIndex.EMPTY
    private val rhymeBuckets = ArrayList<RhymeBucket>(9_200)
    private val wordToRhymeBuckets = ConcurrentHashMap<String, IntArray>(92_000)

    @Volatile
    private var wordNetLoaded = false
    @Volatile
    private var freqLoaded = false
    @Volatile
    private var rhymeLoaded = false
    private val wordNetLock = Any()
    private val freqLock = Any()
    private val rhymeLock = Any()

    suspend fun ensureLoaded(context: Context? = null) {
        if (wordNetLoaded && freqLoaded && rhymeLoaded) return
        coroutineScope {
            if (!wordNetLoaded) {
                launch(Dispatchers.IO) { loadWordNetBlocking(context) }
            }
            if (!freqLoaded) {
                launch(Dispatchers.IO) { loadFreqBlocking(context) }
            }
            if (!rhymeLoaded) {
                launch(Dispatchers.IO) { ensureRhymeLoadedBlocking(context) }
            }
        }
    }

    suspend fun ensureCoreLoaded(context: Context? = null) {
        if (wordNetLoaded && freqLoaded) return
        coroutineScope {
            if (!wordNetLoaded) {
                launch(Dispatchers.IO) { loadWordNetBlocking(context) }
            }
            if (!freqLoaded) {
                launch(Dispatchers.IO) { loadFreqBlocking(context) }
            }
        }
    }

    suspend fun ensureRhymeLoaded(context: Context? = null) {
        if (rhymeLoaded) return
        withContext(Dispatchers.IO) {
            ensureRhymeLoadedBlocking(context)
        }
    }

    fun ensureLoadedBlocking(context: Context? = null) {
        ensureCoreLoadedBlocking(context)
        ensureRhymeLoadedBlocking(context)
    }

    fun ensureCoreLoadedBlocking(context: Context? = null) {
        loadWordNetBlocking(context)
        loadFreqBlocking(context)
    }

    private fun loadWordNetBlocking(context: Context?) {
        if (wordNetLoaded) return
        synchronized(wordNetLock) {
            if (!wordNetLoaded) {
                openAssetStream(context, wordNetAssetCandidates)?.let { stream ->
                    runCatching {
                        openBufferedAssetReader(stream).use { reader ->
                            var line = reader.readLine()
                            while (line != null) {
                                val tabIdx = line.indexOf('\t')
                                if (tabIdx > 0) {
                                    val word = line.substring(0, tabIdx)
                                    val packed = line.substring(tabIdx + 1)
                                    wordNetRawMap[word] = packed
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                    if (wordNetRawMap.isNotEmpty()) {
                        wordNetLoaded = true
                    }
                }
            }
        }
    }

    private fun loadFreqBlocking(context: Context?) {
        if (freqLoaded) return
        synchronized(freqLock) {
            if (!freqLoaded) {
                openAssetStream(context, wordFreqAssetCandidates)?.let { stream ->
                    val tempMap = HashMap<String, Int>(85_000)
                    runCatching {
                        openBufferedAssetReader(stream).use { reader ->
                            var rank = 0
                            var line = reader.readLine()
                            while (line != null) {
                                val w = line.trim().lowercase(Locale.ROOT)
                                if (w.isNotEmpty()) {
                                    if (!tempMap.containsKey(w)) {
                                        tempMap[w] = rank
                                    }
                                    rank++
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                    if (tempMap.isNotEmpty()) {
                        val words = tempMap.keys.toTypedArray()
                        Arrays.sort(words)
                        val ranks = IntArray(words.size) { i -> tempMap[words[i]] ?: Int.MAX_VALUE }
                        freqIndex = FrequencyIndex(words, ranks)
                        freqLoaded = true
                    }
                }
            }
        }
    }

    fun ensureRhymeLoadedBlocking(context: Context? = null) {
        if (rhymeLoaded) return
        synchronized(rhymeLock) {
            if (!rhymeLoaded) {
                openAssetStream(context, rhymeAssetCandidates)?.let { stream ->
                    runCatching {
                        openBufferedAssetReader(stream).use { reader ->
                            var line = reader.readLine()
                            while (line != null) {
                                val tabIdx = line.indexOf('\t')
                                if (tabIdx > 0) {
                                    val clueCount = line.substring(0, tabIdx).toIntOrNull() ?: 0
                                    val wordsPart = line.substring(tabIdx + 1).trim()
                                    if (clueCount > 0 && wordsPart.isNotEmpty()) {
                                        val words = wordsPart.split(' ').filter { it.isNotEmpty() }.toTypedArray()
                                        if (words.size >= 2) {
                                            val bucketIdx = rhymeBuckets.size
                                            rhymeBuckets.add(RhymeBucket(clueCount.coerceAtMost(words.size), words))
                                            for (w in words) {
                                                val prev = wordToRhymeBuckets[w]
                                                wordToRhymeBuckets[w] = if (prev == null) {
                                                    intArrayOf(bucketIdx)
                                                } else {
                                                    prev + bucketIdx
                                                }
                                            }
                                        }
                                    }
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                    if (rhymeBuckets.isNotEmpty()) {
                        rhymeLoaded = true
                    }
                }
            }
        }
    }

    private fun openBufferedAssetReader(stream: InputStream): BufferedReader {
        val buffered = java.io.BufferedInputStream(stream, 16 * 1024)
        buffered.mark(4)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        val isGzip = (b1 == 0x1f && b2 == 0x8b)
        val dataStream: InputStream = if (isGzip) GZIPInputStream(buffered) else buffered
        return BufferedReader(InputStreamReader(dataStream, Charsets.UTF_8))
    }

    private fun openAssetStream(context: Context?, candidates: List<String>): InputStream? {
        if (context != null) {
            for (assetName in candidates) {
                runCatching { return context.assets.open(assetName) }
            }
        }
        val devPrefixes = listOf("app/src/main/assets/", "src/main/assets/")
        for (prefix in devPrefixes) {
            for (assetName in candidates) {
                val f = File(prefix + assetName)
                if (f.isFile) return f.inputStream()
            }
        }
        val cl = OfflineLexicon::class.java.classLoader
        if (cl != null) {
            for (assetName in candidates) {
                cl.getResourceAsStream(assetName)?.let { return it }
            }
        }
        return null
    }

    fun entryFor(normalizedWord: String): LexiconEntry? {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        if (norm.isBlank()) return null
        if (!wordNetLoaded || !freqLoaded) {
            ensureCoreLoadedBlocking(null)
        }
        lookupExactCombined(norm)?.let { return it }
        for (lemma in candidateLemmas(norm)) {
            lookupExactCombined(lemma)?.let { return it }
        }
        return null
    }

    private fun lookupExactCombined(norm: String): LexiconEntry? {
        val curated = entries[norm]
        val packed = wordNetRawMap[norm]
        if (curated == null && packed == null) return null
        if (curated != null && packed == null) return curated
        val wn = packed?.let { decodeWordNetEntry(norm, it) } ?: return curated
        if (curated == null) return wn
        return curated.copy(
            synonym = curated.synonym ?: wn.synonym,
            antonym = curated.antonym ?: wn.antonym,
            definition = curated.definition ?: wn.definition,
            rhyme = curated.rhyme ?: wn.rhyme,
            partOfSpeech = curated.partOfSpeech ?: wn.partOfSpeech
        )
    }

    private fun decodeWordNetEntry(word: String, packed: String): LexiconEntry? {
        val parts = packed.split('\t')
        if (parts.size < 4) return null
        val pos = parts[0].ifBlank { null }
        val syn = parts[1].ifBlank { null }
        val ant = parts[2].ifBlank { null }
        val def = parts[3].ifBlank { null }
        val rarity = inferWordNetRarity(word)
        return LexiconEntry(
            word = word,
            rarity = rarity,
            synonym = syn,
            antonym = ant,
            definition = def,
            rhyme = if (rhymeLoaded) findOfflineRhyme(word) else null,
            partOfSpeech = pos
        )
    }

    private fun inferWordNetRarity(norm: String): VocabRarity {
        if (!freqLoaded) ensureCoreLoadedBlocking(null)
        if (norm in commonWordSet) return VocabRarity.COMMON
        if (norm in literaryWordSet) return VocabRarity.RARE_LITERARY

        val freq = freqIndex
        if (freq.isNotEmpty()) {
            var bestRank = freq.rankOf(norm)
            if (bestRank < 0 || bestRank >= COMMON_FREQ_CUTOFF) {
                for (lemma in candidateLemmas(norm)) {
                    val lemmaRank = freq.rankOf(lemma)
                    if (lemmaRank >= 0 && (bestRank < 0 || lemmaRank < bestRank)) {
                        bestRank = lemmaRank
                    }
                }
            }
            return when {
                bestRank in 0 until COMMON_FREQ_CUTOFF -> VocabRarity.COMMON
                bestRank in 0 until STANDARD_FREQ_CUTOFF -> VocabRarity.STANDARD
                else -> VocabRarity.RARE_LITERARY
            }
        }

        return when {
            norm.length >= 10 -> VocabRarity.RARE_LITERARY
            norm.length <= 5 -> VocabRarity.COMMON
            else -> VocabRarity.STANDARD
        }
    }

    fun candidateLemmas(norm: String): List<String> {
        if (norm.length < 4) return emptyList()
        val out = LinkedHashSet<String>(8)
        if (norm.endsWith("ies") && norm.length >= 5) {
            out.add(norm.dropLast(3) + "y")
        }
        if (norm.endsWith("ied") && norm.length >= 5) {
            out.add(norm.dropLast(3) + "y")
        }
        if (norm.endsWith("es") && norm.length >= 4) {
            out.add(norm.dropLast(1))
            out.add(norm.dropLast(2))
        }
        if (norm.endsWith("s") && !norm.endsWith("ss") && !norm.endsWith("us") && !norm.endsWith("is") && norm.length >= 4) {
            out.add(norm.dropLast(1))
        }
        if (norm.endsWith("ed") && norm.length >= 5) {
            val stem = norm.dropLast(2)
            out.add(stem + "e")
            out.add(stem)
            if (stem.length >= 3 && stem[stem.lastIndex] == stem[stem.lastIndex - 1]) {
                out.add(stem.dropLast(1))
            }
        }
        if (norm.endsWith("ing") && norm.length >= 6) {
            val stem = norm.dropLast(3)
            out.add(stem + "e")
            out.add(stem)
            if (stem.length >= 3 && stem[stem.lastIndex] == stem[stem.lastIndex - 1]) {
                out.add(stem.dropLast(1))
            }
        }
        if (norm.endsWith("ier") && norm.length >= 5) out.add(norm.dropLast(3) + "y")
        if (norm.endsWith("iest") && norm.length >= 6) out.add(norm.dropLast(4) + "y")
        if (norm.endsWith("er") && norm.length >= 5) {
            out.add(norm.dropLast(1))
            out.add(norm.dropLast(2))
        }
        if (norm.endsWith("est") && norm.length >= 6) {
            out.add(norm.dropLast(2))
            out.add(norm.dropLast(3))
        }
        if (norm.endsWith("ily") && norm.length >= 5) out.add(norm.dropLast(3) + "y")
        if (norm.endsWith("ly") && norm.length >= 5) {
            val stem = norm.dropLast(2)
            out.add(stem)
            if (stem.endsWith("l")) out.add(stem + "e")
        }
        if (norm.endsWith("ness") && norm.length >= 7) out.add(norm.dropLast(4))
        if (norm.endsWith("ment") && norm.length >= 7) out.add(norm.dropLast(4))
        out.remove(norm)
        return out.toList()
    }

    fun allKnownWords(): List<String> {
        return (entries.keys + commonWordSet + literaryWordSet).distinct()
    }

    fun sampleWordNetSingleWords(limit: Int = 8_000): List<String> {
        if (!wordNetLoaded || !freqLoaded) ensureCoreLoadedBlocking(null)
        if (wordNetRawMap.isEmpty()) return emptyList()
        val ranked = ArrayList<Pair<Int, String>>(limit.coerceAtMost(wordNetRawMap.size))
        val unranked = ArrayList<String>(1_024)
        val freq = freqIndex
        for (word in wordNetRawMap.keys) {
            if (word.length in 3..12 && word.all { it in 'a'..'z' }) {
                val rank = freq.rankOf(word)
                if (rank >= 0) {
                    ranked.add(rank to word)
                } else if (unranked.size < limit) {
                    unranked.add(word)
                }
            }
        }
        ranked.sortBy { it.first }
        val result = ArrayList<String>(limit.coerceAtMost(ranked.size + unranked.size))
        for ((_, word) in ranked) {
            result.add(word)
            if (result.size >= limit) return result
        }
        for (word in unranked) {
            result.add(word)
            if (result.size >= limit) break
        }
        return result
    }

    /**
     * Zero-sort scan of clean single-word WordNet entries for large randomized pools (e.g. Word Swarm),
     * avoiding the overhead of sorting tens of thousands of frequency pairs when callers shuffle/stride.
     */
    fun wordNetSingleWordsUnordered(limit: Int = 70_000): List<String> {
        if (!wordNetLoaded) loadWordNetBlocking(null)
        if (wordNetRawMap.isEmpty() || limit <= 0) return emptyList()
        val result = ArrayList<String>(limit.coerceAtMost(wordNetRawMap.size))
        for (word in wordNetRawMap.keys) {
            if (word.length in 3..12 && isAsciiLower(word)) {
                result.add(word)
                if (result.size >= limit) break
            }
        }
        return result
    }

    private fun isAsciiLower(word: String): Boolean {
        for (ch in word) {
            if (ch !in 'a'..'z') return false
        }
        return true
    }

    fun wordNetSize(): Int {
        if (!wordNetLoaded) ensureCoreLoadedBlocking(null)
        return wordNetRawMap.size
    }

    fun rarityOf(normalizedWord: String): VocabRarity {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        entries[norm]?.let { return it.rarity }
        return inferWordNetRarity(norm)
    }

    fun rhymeIndexSize(): Int {
        if (!rhymeLoaded) ensureRhymeLoadedBlocking(null)
        return wordToRhymeBuckets.size
    }

    fun frequencyIndexSize(): Int {
        if (!freqLoaded) ensureCoreLoadedBlocking(null)
        return freqIndex.size
    }

    fun findOfflineRhyme(normalizedWord: String): String? {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        if (norm.isBlank()) return null
        if (!rhymeLoaded) ensureRhymeLoadedBlocking(null)

        entries[norm]?.rhyme?.let { curated ->
            safeClueCandidate(norm, curated, null)?.let { return it }
        }

        val bucketIndices = wordToRhymeBuckets[norm] ?: return null
        for (bucketIdx in bucketIndices) {
            val bucket = rhymeBuckets.getOrNull(bucketIdx) ?: continue
            val limit = bucket.clueCount.coerceAtMost(bucket.words.size)
            for (i in 0 until limit) {
                val cand = bucket.words[i]
                if (safeClueCandidate(norm, cand, null) != null) {
                    return cand
                }
            }
        }
        return null
    }

    fun supportsClueKindOffline(normalizedWord: String, kind: WordClueKind): Boolean {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        if (kind == WordClueKind.RHYME) {
            return findOfflineRhyme(norm) != null
        }
        val entry = entryFor(norm)
        return when (kind) {
            WordClueKind.DIRECT, WordClueKind.BLANKS, WordClueKind.JUMBLED, WordClueKind.CONTEXT -> true
            WordClueKind.SYNONYM -> safeClueCandidate(norm, entry?.synonym, entry?.word) != null
            WordClueKind.ANTONYM -> safeClueCandidate(norm, entry?.antonym, entry?.word) != null
            WordClueKind.DEFINITION -> safeDefinition(norm, entry?.definition, entry?.word) != null
            WordClueKind.RHYME -> false
        }
    }

    fun letterCountHint(normalizedWord: String): String {
        val len = normalizedWord.trim().length
        return if (len > 0) "($len)" else ""
    }

    private fun hasCuratedSynonym(normalizedWord: String, resolvedEntry: LexiconEntry): Boolean {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        val syn = resolvedEntry.synonym ?: return false
        entries[norm]?.synonym?.let { if (it.equals(syn, ignoreCase = true)) return true }
        for (lemma in candidateLemmas(norm)) {
            entries[lemma]?.synonym?.let { if (it.equals(syn, ignoreCase = true)) return true }
        }
        return false
    }

    fun resolveOfflineClue(
        normalizedWord: String,
        kind: WordClueKind,
        allowLooseSynonym: Boolean = true
    ): Pair<WordClueKind, String>? {
        val norm = normalizedWord.lowercase(Locale.ROOT)
        val lenHint = letterCountHint(norm)
        val safeRhyme = findOfflineRhyme(norm)
        if (kind == WordClueKind.RHYME && safeRhyme != null) {
            return WordClueKind.RHYME to "Rhymes with \"${safeRhyme.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
        }

        val entry = entryFor(norm) ?: return null
        val safeSyn = safeClueCandidate(norm, entry.synonym, entry.word)
        val safeAnt = safeClueCandidate(norm, entry.antonym, entry.word)
        val safeDef = safeDefinition(norm, entry.definition, entry.word)
        val isCuratedSyn = safeSyn != null && hasCuratedSynonym(norm, entry)
        val formattedDef = safeDef?.replaceFirstChar(Char::uppercaseChar)

        return when (kind) {
            WordClueKind.SYNONYM -> when {
                isCuratedSyn ->
                    WordClueKind.SYNONYM to "Similar to \"${safeSyn!!.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                formattedDef != null ->
                    WordClueKind.DEFINITION to "$formattedDef $lenHint".trim()
                allowLooseSynonym && safeSyn != null ->
                    WordClueKind.SYNONYM to "Similar to \"${safeSyn.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                else -> null
            }
            WordClueKind.ANTONYM -> when {
                safeAnt != null ->
                    WordClueKind.ANTONYM to "Opposite of \"${safeAnt.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                isCuratedSyn ->
                    WordClueKind.SYNONYM to "Similar to \"${safeSyn!!.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                formattedDef != null ->
                    WordClueKind.DEFINITION to "$formattedDef $lenHint".trim()
                allowLooseSynonym && safeSyn != null ->
                    WordClueKind.SYNONYM to "Similar to \"${safeSyn.replaceFirstChar(Char::uppercaseChar)}\" $lenHint".trim()
                else -> null
            }
            WordClueKind.DEFINITION -> formattedDef?.let {
                WordClueKind.DEFINITION to "$it $lenHint".trim()
            }
            WordClueKind.RHYME -> formattedDef?.let {
                WordClueKind.DEFINITION to "$it $lenHint".trim()
            }
            else -> null
        }
    }

    private fun safeClueCandidate(targetWord: String, candidate: String?, lemmaWord: String?): String? {
        val clean = candidate?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val tLow = targetWord.lowercase(Locale.ROOT)
        val cLow = clean.lowercase(Locale.ROOT)
        if (tLow == cLow) return null
        val tRoot = PuzzleGenerator.canonicalRoot(tLow)
        val cRoot = PuzzleGenerator.canonicalRoot(cLow)
        if (tRoot.length >= 4 && (cLow.contains(tRoot) || tLow.contains(cRoot))) return null
        if (lemmaWord != null && cLow == lemmaWord.lowercase(Locale.ROOT)) return null
        return clean
    }

    private fun safeDefinition(targetWord: String, definition: String?, lemmaWord: String?): String? {
        val clean = definition?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val dLow = clean.lowercase(Locale.ROOT)
        val tLow = targetWord.lowercase(Locale.ROOT)
        if (Regex("\\b${Regex.escape(tLow)}\\b").containsMatchIn(dLow)) return null
        val tRoot = PuzzleGenerator.canonicalRoot(tLow)
        if (tRoot.length >= 4 && dLow.contains(tRoot)) return null
        if (lemmaWord != null) {
            val lLow = lemmaWord.lowercase(Locale.ROOT)
            if (lLow.length >= 4 && Regex("\\b${Regex.escape(lLow)}\\b").containsMatchIn(dLow)) return null
        }
        return clean
    }

    private fun e(
        w: String,
        r: VocabRarity,
        syn: String? = null,
        ant: String? = null,
        def: String? = null,
        rhyme: String? = null
    ) = LexiconEntry(w, r, syn, ant, def, rhyme)

    private fun buildEntries(): Map<String, LexiconEntry> {
        val list = listOf(
            // Short Vivid 3-4 Letter Words (for Word Swarm & Dictionary Lookup)
            e("arid", VocabRarity.COMMON, "parched", "humid", "extremely dry with very little rain"),
            e("ash", VocabRarity.COMMON, "ember", null, "powdery gray residue left after burning", "flash"),
            e("balm", VocabRarity.STANDARD, "salve", "irritant", "soothing ointment or calming comfort", "calm"),
            e("bark", VocabRarity.COMMON, "husk", null, "tough outer protective layer of a tree trunk", "spark"),
            e("clay", VocabRarity.COMMON, "loam", null, "stiff sticky earth molded easily when wet", "play"),
            e("crux", VocabRarity.RARE_LITERARY, "core", "triviality", "decisive or most important central point"),
            e("dusk", VocabRarity.COMMON, "twilight", "dawn", "dim evening light just after sunset"),
            e("echo", VocabRarity.COMMON, "reverb", null, "sound reflected clearly back from a surface"),
            e("eddy", VocabRarity.STANDARD, "whirl", null, "small swirling current of water or air"),
            e("fawn", VocabRarity.COMMON, "deer", null, "young deer in its first year", "dawn"),
            e("fern", VocabRarity.COMMON, "frond", null, "flowerless leafy green woodland plant"),
            e("flax", VocabRarity.STANDARD, "linen", null, "blue-flowered plant grown for linen fiber"),
            e("fog", VocabRarity.COMMON, "mist", "clarity", "thick cloud of tiny water droplets near ground", "log"),
            e("gale", VocabRarity.COMMON, "squall", "calm", "very strong gusty wind at sea or land", "trail"),
            e("gem", VocabRarity.COMMON, "jewel", null, "precious cut stone prized for brilliance", "stem"),
            e("glib", VocabRarity.RARE_LITERARY, "slick", "sincere", "fluent in speech yet shallow or insincere"),
            e("glow", VocabRarity.COMMON, "gleam", "gloom", "steady warm light without fierce flames", "flow"),
            e("halo", VocabRarity.COMMON, "aura", null, "glowing ring of light around a moon or sun"),
            e("haze", VocabRarity.COMMON, "vapor", "clarity", "thin veil of mist, smoke, or heat in air", "gaze"),
            e("helm", VocabRarity.STANDARD, "tiller", null, "steering wheel or handle guiding a ship"),
            e("hub", VocabRarity.COMMON, "center", "edge", "central busy core of a wheel or network"),
            e("hymn", VocabRarity.COMMON, "chant", null, "solemn song of praise or reverence"),
            e("iris", VocabRarity.STANDARD, "bloom", null, "colored ring of the eye or tall spring flower"),
            e("ivy", VocabRarity.COMMON, "vine", null, "climbing evergreen plant clinging to walls"),
            e("jade", VocabRarity.COMMON, "emerald", null, "hard green stone carved into ornaments", "shade"),
            e("joy", VocabRarity.COMMON, "bliss", "sorrow", "deep feeling of great happiness and delight"),
            e("kiln", VocabRarity.STANDARD, "oven", null, "high-heat furnace for firing clay or brick"),
            e("lark", VocabRarity.STANDARD, "songbird", null, "small brown bird known for soaring morning song", "spark"),
            e("lens", VocabRarity.COMMON, "glass", null, "curved piece of clear glass focusing light rays"),
            e("loam", VocabRarity.STANDARD, "soil", null, "rich fertile soil mixing clay, sand, and humus", "roam"),
            e("lore", VocabRarity.STANDARD, "myth", null, "traditional wisdom and stories handed down", "core"),
            e("lush", VocabRarity.COMMON, "verdant", "barren", "growing thickly, richly, and vividly green"),
            e("lynx", VocabRarity.STANDARD, "wildcat", null, "spotted forest cat with tufted ears"),
            e("mist", VocabRarity.COMMON, "vapor", null, "fine cloud of tiny water droplets in cool air", "list"),
            e("myth", VocabRarity.COMMON, "legend", "fact", "traditional story explaining ancient beliefs"),
            e("oak", VocabRarity.COMMON, "timber", null, "sturdy long-lived tree bearing acorns"),
            e("oar", VocabRarity.COMMON, "paddle", null, "long wooden pole with flat blade used for rowing"),
            e("omen", VocabRarity.STANDARD, "portent", null, "sign believed to foretell a future event"),
            e("onyx", VocabRarity.STANDARD, "agate", null, "banded black mineral stone used in jewelry"),
            e("opal", VocabRarity.STANDARD, "gemstone", null, "milky stone flashing shifting rainbow colors"),
            e("orb", VocabRarity.STANDARD, "sphere", null, "perfectly round globe or celestial body"),
            e("owl", VocabRarity.COMMON, "raptor", null, "silent nocturnal bird of prey with round eyes"),
            e("peak", VocabRarity.COMMON, "summit", "valley", "sharp pointed top of a mountain", "seek"),
            e("peat", VocabRarity.STANDARD, "turf", null, "dark spongy soil formed from decayed moss"),
            e("pith", VocabRarity.RARE_LITERARY, "essence", "husk", "spongy core inside a stem or essential heart"),
            e("ploy", VocabRarity.STANDARD, "ruse", "candor", "clever tactic designed to gain advantage"),
            e("prow", VocabRarity.STANDARD, "bow", "stern", "pointed front tip of a sailing ship"),
            e("reed", VocabRarity.COMMON, "rush", null, "tall slender grass growing in shallow marshes", "seed"),
            e("reef", VocabRarity.COMMON, "shoal", null, "ridge of coral or rock just beneath sea waves"),
            e("rift", VocabRarity.STANDARD, "chasm", "union", "deep split or crack in rock or harmony", "drift"),
            e("rime", VocabRarity.RARE_LITERARY, "frost", "thaw", "rough white ice crust frozen from fog"),
            e("ruby", VocabRarity.COMMON, "crimson", null, "deep red precious gemstone"),
            e("rune", VocabRarity.STANDARD, "glyph", null, "carved letter from an ancient northern alphabet", "tune"),
            e("sage", VocabRarity.COMMON, "wise", "foolish", "deeply wise thinker or aromatic gray-green herb", "page"),
            e("silt", VocabRarity.STANDARD, "sediment", null, "fine sand and mud carried down by flowing water"),
            e("soar", VocabRarity.COMMON, "glide", "plunge", "fly or rise swiftly high into the sky"),
            e("span", VocabRarity.COMMON, "arch", null, "full distance across from one side to another"),
            e("spur", VocabRarity.COMMON, "ridge", null, "sharp projection or sudden incentive to act"),
            e("tact", VocabRarity.STANDARD, "diplomacy", "bluntness", "gentle skill in dealing with sensitive matters", "fact"),
            e("thaw", VocabRarity.COMMON, "melt", "freeze", "warm enough to turn ice and snow into water"),
            e("tide", VocabRarity.COMMON, "surge", null, "regular rise and fall of ocean waters", "glide"),
            e("toil", VocabRarity.STANDARD, "labor", "leisure", "hard tiring work kept up steadily"),
            e("trek", VocabRarity.COMMON, "hike", null, "long challenging journey made on foot"),
            e("trio", VocabRarity.COMMON, "threesome", null, "group of three matching people or things"),
            e("turf", VocabRarity.COMMON, "sod", null, "surface layer of earth bound by thick grass roots"),
            e("urn", VocabRarity.COMMON, "vase", null, "tall rounded vessel with a pedestal base"),
            e("vale", VocabRarity.STANDARD, "valley", "ridge", "quiet sheltered valley between rolling hills"),
            e("vane", VocabRarity.STANDARD, "blade", null, "pivoting pointer showing wind direction"),
            e("veil", VocabRarity.COMMON, "shroud", null, "sheer cloth or mist hiding what lies behind", "trail"),
            e("vial", VocabRarity.COMMON, "flask", null, "tiny cylindrical glass bottle for liquids"),
            e("void", VocabRarity.STANDARD, "vacuum", "plenum", "completely empty space devoid of matter"),
            e("vow", VocabRarity.COMMON, "oath", null, "solemn earnest promise"),
            e("wand", VocabRarity.COMMON, "rod", null, "slender baton or magic staff"),
            e("warp", VocabRarity.STANDARD, "twist", "align", "bend or twist out of flat true shape"),
            e("wax", VocabRarity.COMMON, "resin", null, "soft moldable substance used for candles and seals"),
            e("whim", VocabRarity.STANDARD, "caprice", "plan", "sudden playful wish or impulsive change of mind"),
            e("wick", VocabRarity.COMMON, "cord", null, "braided cotton thread drawing oil to a flame"),
            e("wisp", VocabRarity.STANDARD, "strand", null, "thin delicate tuft of smoke, hair, or cloud"),
            e("writ", VocabRarity.RARE_LITERARY, "decree", null, "formal written command issued by authority"),
            e("yarn", VocabRarity.COMMON, "thread", null, "spun fiber used for knitting or a long tale"),
            e("zeal", VocabRarity.STANDARD, "fervor", "apathy", "eager enthusiasm in pursuit of a goal"),
            e("zen", VocabRarity.COMMON, "calm", null, "peaceful mindful state of deep focus"),
            e("zest", VocabRarity.COMMON, "tang", "dullness", "lively eager enjoyment or bright citrus peel"),
            e("zinc", VocabRarity.COMMON, "metal", null, "bluish-white metal used to coat iron against rust"),

            // Common / Everyday Vocabulary (Tier 1)
            e("ancient", VocabRarity.COMMON, "archaic", "modern", "belonging to the very distant past"),
            e("bright", VocabRarity.COMMON, "radiant", "dim", "giving out or reflecting strong light", "flight"),
            e("careful", VocabRarity.COMMON, "cautious", "reckless", "making sure to avoid danger or error"),
            e("carefully", VocabRarity.COMMON, "cautiously", "carelessly", "in a deliberate way that avoids mistakes"),
            e("changed", VocabRarity.COMMON, "altered", "preserved", "made or became different over time", "arranged"),
            e("coastal", VocabRarity.COMMON, "littoral", "inland", "located along or near a sea shore"),
            e("compass", VocabRarity.COMMON, "guide", null, "magnetized needle device used for navigation"),
            e("created", VocabRarity.COMMON, "crafted", "destroyed", "brought something new into existence", "stated"),
            e("crystal", VocabRarity.COMMON, "quartz", null, "clear mineral solid with symmetrical faces"),
            e("darkness", VocabRarity.COMMON, "gloom", "brightness", "the partial or total absence of light"),
            e("decades", VocabRarity.COMMON, "eras", null, "periods lasting ten consecutive years"),
            e("desert", VocabRarity.COMMON, "wasteland", "oasis", "arid region receiving very little rainfall"),
            e("distant", VocabRarity.COMMON, "remote", "nearby", "far away in space or time"),
            e("hidden", VocabRarity.COMMON, "concealed", "visible", "kept out of sight or hard to notice"),
            e("garden", VocabRarity.COMMON, "orchard", null, "cultivated plot used to grow flowers or plants"),
            e("gentle", VocabRarity.COMMON, "mild", "harsh", "having a soft, calm, or tender quality"),
            e("glacier", VocabRarity.COMMON, "icefield", null, "slowly moving river of dense compressed ice"),
            e("golden", VocabRarity.COMMON, "gilded", null, "shining with the warm color of gold"),
            e("granite", VocabRarity.COMMON, "stone", null, "very hard speckled igneous rock"),
            e("harbor", VocabRarity.COMMON, "haven", null, "sheltered coastal waters where ships anchor"),
            e("harvest", VocabRarity.COMMON, "yield", "famine", "season or act of gathering ripe crops"),
            e("history", VocabRarity.COMMON, "chronicle", null, "record and study of past human events"),
            e("island", VocabRarity.COMMON, "atoll", "mainland", "tract of land surrounded completely by water"),
            e("journey", VocabRarity.COMMON, "voyage", null, "act of traveling from one place to another"),
            e("lantern", VocabRarity.COMMON, "beacon", null, "portable lamp inside a protective glass case"),
            e("library", VocabRarity.COMMON, "archive", null, "room or building holding books for reading"),
            e("machine", VocabRarity.COMMON, "engine", null, "apparatus using power to perform mechanical work"),
            e("meadow", VocabRarity.COMMON, "pasture", null, "open field covered chiefly in grass and wildflowers"),
            e("mirror", VocabRarity.COMMON, "glass", null, "polished surface reflecting a clear image"),
            e("mountain", VocabRarity.COMMON, "peak", "valley", "large natural elevation rising sharply above land"),
            e("mystery", VocabRarity.COMMON, "enigma", "clarity", "something puzzling that resists easy explanation"),
            e("narrow", VocabRarity.COMMON, "slender", "broad", "having small width compared to length", "arrow"),
            e("native", VocabRarity.COMMON, "indigenous", "foreign", "associated with a place by birth or origin"),
            e("natural", VocabRarity.COMMON, "organic", "artificial", "existing in nature rather than made by craft"),
            e("needle", VocabRarity.COMMON, "pointer", null, "slender pointed metal pin or indicator"),
            e("ocean", VocabRarity.COMMON, "sea", null, "vast expanse of salt water covering Earth"),
            e("palace", VocabRarity.COMMON, "citadel", "cottage", "grand official residence of a ruler"),
            e("patient", VocabRarity.COMMON, "tolerant", "impatient", "able to wait calmly without annoyance"),
            e("patiently", VocabRarity.COMMON, "calmly", "hastily", "enduring delay without losing composure"),
            e("pattern", VocabRarity.COMMON, "motif", "chaos", "repeated decorative or logical arrangement"),
            e("planet", VocabRarity.COMMON, "world", null, "large celestial body orbiting around a star"),
            e("protected", VocabRarity.COMMON, "guarded", "exposed", "kept safe from harm or damage"),
            e("quietly", VocabRarity.COMMON, "silently", "loudly", "making very little or no audible sound"),
            e("records", VocabRarity.COMMON, "archives", null, "written accounts preserved as evidence"),
            e("remain", VocabRarity.COMMON, "endure", "vanish", "continue to exist in the same state"),
            e("remained", VocabRarity.COMMON, "stayed", "departed", "continued to stay behind after change"),
            e("remote", VocabRarity.COMMON, "isolated", "central", "far removed from populated centers"),
            e("river", VocabRarity.COMMON, "stream", null, "large natural flowing watercourse", "shiver"),
            e("seasons", VocabRarity.COMMON, "quarters", null, "four yearly divisions marked by weather"),
            e("secret", VocabRarity.COMMON, "covert", "public", "kept deliberately hidden from others"),
            e("shadow", VocabRarity.COMMON, "shade", "glare", "dark area cast when light is blocked"),
            e("shelter", VocabRarity.COMMON, "refuge", "exposure", "structure giving protection from weather"),
            e("silent", VocabRarity.COMMON, "mute", "noisy", "free from any sound or noise"),
            e("silver", VocabRarity.COMMON, "argent", null, "shiny gray-white precious metal"),
            e("simple", VocabRarity.COMMON, "plain", "complex", "easily understood without difficulty"),
            e("steady", VocabRarity.COMMON, "constant", "erratic", "firmly fixed and not shaking or wavering", "ready"),
            e("steadily", VocabRarity.COMMON, "evenly", "fitfully", "in a regular and continuous manner"),
            e("stones", VocabRarity.COMMON, "boulders", null, "hard solid nonmetallic mineral matter", "bones"),
            e("storms", VocabRarity.COMMON, "tempests", "calms", "violent weather with strong wind and rain"),
            e("stream", VocabRarity.COMMON, "brook", null, "small narrow river flowing steadily", "dream"),
            e("summer", VocabRarity.COMMON, "midyear", "winter", "warmest season between spring and autumn"),
            e("surface", VocabRarity.COMMON, "exterior", "interior", "outermost or uppermost boundary layer"),
            e("temple", VocabRarity.COMMON, "shrine", null, "building devoted to sacred worship"),
            e("timber", VocabRarity.COMMON, "lumber", null, "wood prepared for building and carpentry"),
            e("tunnel", VocabRarity.COMMON, "passage", null, "underground passageway dug through earth"),
            e("valley", VocabRarity.COMMON, "basin", "ridge", "low land nestled between hills or mountains"),
            e("vessel", VocabRarity.COMMON, "craft", null, "large boat or hollow container"),
            e("village", VocabRarity.COMMON, "hamlet", "metropolis", "small rural settlement smaller than a town"),
            e("winter", VocabRarity.COMMON, "frosttime", "summer", "coldest season of the year"),
            e("wooden", VocabRarity.COMMON, "timbered", "metallic", "made wholly or partly from wood"),

            // Standard / Editorial Vocabulary (Tier 2)
            e("accurately", VocabRarity.STANDARD, "precisely", "falsely", "in an exact way free from error"),
            e("acoustic", VocabRarity.STANDARD, "auditory", "silent", "relating to sound or the sense of hearing"),
            e("almanac", VocabRarity.STANDARD, "calendar", null, "annual book listing tides, stars, and events"),
            e("alpine", VocabRarity.STANDARD, "montane", "lowland", "relating to high snow-capped mountains"),
            e("amber", VocabRarity.STANDARD, "ochre", null, "warm honey-colored fossilized tree resin"),
            e("archive", VocabRarity.STANDARD, "repository", null, "collection of historical documents or records"),
            e("archival", VocabRarity.STANDARD, "recorded", "ephemeral", "preserved as historical documentation"),
            e("arched", VocabRarity.STANDARD, "vaulted", "flat", "curved overhead like a bridge span"),
            e("arrived", VocabRarity.STANDARD, "reached", "departed", "came to the end of a journey"),
            e("austere", VocabRarity.STANDARD, "spartan", "ornate", "severe, plain, and free of luxury"),
            e("barometer", VocabRarity.STANDARD, "gauge", null, "instrument measuring atmospheric pressure"),
            e("beacon", VocabRarity.STANDARD, "lighthouse", null, "guiding signal fire or flashing coastal light"),
            e("botanical", VocabRarity.STANDARD, "floral", null, "relating to plants and plant science"),
            e("broadsheet", VocabRarity.STANDARD, "gazette", "tabloid", "large-format printed newspaper sheet"),
            e("calibrated", VocabRarity.STANDARD, "adjusted", "skewed", "measured and tuned against a standard scale"),
            e("caliper", VocabRarity.STANDARD, "divider", null, "hinged tool measuring narrow thickness or gap"),
            e("canopy", VocabRarity.STANDARD, "awning", null, "high leafy roof formed by forest treetops"),
            e("canyon", VocabRarity.STANDARD, "gorge", "plateau", "deep gorge carved by water between cliffs"),
            e("captured", VocabRarity.STANDARD, "seized", "released", "recorded or caught firmly"),
            e("carved", VocabRarity.STANDARD, "sculpted", null, "cut carefully to shape wood or stone"),
            e("catalogued", VocabRarity.STANDARD, "indexed", "scattered", "listed systematically in an ordered register"),
            e("celestial", VocabRarity.STANDARD, "astral", "terrestrial", "belonging to the sky or outer space"),
            e("charted", VocabRarity.STANDARD, "mapped", "unexplored", "plotted carefully onto a map or diagram"),
            e("chronicle", VocabRarity.STANDARD, "annal", null, "factual written account arranged in time order"),
            e("chronicles", VocabRarity.STANDARD, "annals", null, "historical records listed year by year"),
            e("citadel", VocabRarity.STANDARD, "fortress", "ruin", "elevated stronghold protecting a city"),
            e("collapse", VocabRarity.STANDARD, "caving", "ascent", "sudden falling inward or breaking down"),
            e("composed", VocabRarity.STANDARD, "crafted", "disordered", "calmly assembled or written"),
            e("confirm", VocabRarity.STANDARD, "verify", "disprove", "establish the truth or certainty of"),
            e("conserved", VocabRarity.STANDARD, "preserved", "wasted", "protected carefully from loss or decay"),
            e("constant", VocabRarity.STANDARD, "steady", "variable", "occurring continuously over a span of time"),
            e("corridors", VocabRarity.STANDARD, "hallways", null, "long narrow passages inside a building"),
            e("courtyard", VocabRarity.STANDARD, "quadrangle", null, "unroofed area enclosed by walls or wings"),
            e("curators", VocabRarity.STANDARD, "keepers", null, "custodians overseeing museum collections"),
            e("cylinder", VocabRarity.STANDARD, "drum", null, "solid figure with straight parallel sides and circular ends"),
            e("decipher", VocabRarity.STANDARD, "decode", "obscure", "succeed in interpreting unclear writing"),
            e("deliberately", VocabRarity.STANDARD, "intentionally", "accidentally", "done consciously and without haste"),
            e("detective", VocabRarity.STANDARD, "sleuth", null, "investigator who solves mysteries from clues"),
            e("discoveries", VocabRarity.STANDARD, "findings", null, "things learned or observed for the first time"),
            e("distinguished", VocabRarity.STANDARD, "eminent", "obscure", "commanding respect through excellence"),
            e("disturbing", VocabRarity.STANDARD, "unsettling", "soothing", "interfering with calm or orderly arrangement"),
            e("documented", VocabRarity.STANDARD, "recorded", "omitted", "supported and logged with written evidence"),
            e("drafting", VocabRarity.STANDARD, "sketching", null, "preparing detailed technical drawings"),
            e("ecological", VocabRarity.STANDARD, "environmental", null, "concerning relations between organisms and habitat"),
            e("editorial", VocabRarity.STANDARD, "journalistic", null, "relating to preparation of written publications"),
            e("elaborate", VocabRarity.STANDARD, "ornate", "simple", "involving many carefully arranged parts"),
            e("emerging", VocabRarity.STANDARD, "rising", "fading", "becoming visible or coming into prominence"),
            e("enduring", VocabRarity.STANDARD, "lasting", "fleeting", "continuing or surviving over a long period"),
            e("engraved", VocabRarity.STANDARD, "etched", null, "cut or carved neatly into a hard surface"),
            e("envelope", VocabRarity.STANDARD, "sleeve", null, "folded paper cover used to seal a letter"),
            e("examined", VocabRarity.STANDARD, "inspected", "ignored", "studied closely to inspect details"),
            e("exhibition", VocabRarity.STANDARD, "showcase", null, "public display of curated works or artifacts"),
            e("expedition", VocabRarity.STANDARD, "quest", null, "organized journey undertaken for exploration"),
            e("faint", VocabRarity.STANDARD, "dim", "vivid", "barely perceptible to sight or hearing", "paint"),
            e("filament", VocabRarity.STANDARD, "thread", null, "slender threadlike fiber or glowing strand"),
            e("fjord", VocabRarity.STANDARD, "inlet", null, "long narrow deep sea inlet bordered by steep cliffs"),
            e("forgotten", VocabRarity.STANDARD, "overlooked", "remembered", "no longer kept in memory or attention"),
            e("fossilized", VocabRarity.STANDARD, "petrified", "living", "turned into stone impressions over ages"),
            e("foundry", VocabRarity.STANDARD, "smeltery", null, "workshop where metal is melted and cast"),
            e("fragile", VocabRarity.STANDARD, "delicate", "sturdy", "easily broken, snapped, or damaged"),
            e("gallery", VocabRarity.STANDARD, "corridor", null, "long balcony or room exhibiting artworks"),
            e("generations", VocabRarity.STANDARD, "lineages", null, "successive waves of people born around the same era"),
            e("geological", VocabRarity.STANDARD, "earthbound", null, "relating to the structure and rocks of Earth"),
            e("handcrafted", VocabRarity.STANDARD, "artisan", "mass-made", "shaped skillfully by hand rather than factory"),
            e("harmonious", VocabRarity.STANDARD, "balanced", "discordant", "forming a pleasing and consistent whole"),
            e("horizon", VocabRarity.STANDARD, "skyline", null, "distant line where earth seems to meet the sky"),
            e("illuminated", VocabRarity.STANDARD, "lit", "darkened", "brightened with light or clear explanation"),
            e("infrared", VocabRarity.STANDARD, "thermal", null, "invisible heat radiation beyond red light"),
            e("inspections", VocabRarity.STANDARD, "audits", null, "careful checks of condition or quality"),
            e("instruments", VocabRarity.STANDARD, "devices", null, "precision tools used for scientific work"),
            e("intricate", VocabRarity.STANDARD, "complex", "plain", "very detailed with closely interwoven parts"),
            e("landscape", VocabRarity.STANDARD, "terrain", null, "visible features across an expanse of land"),
            e("lattice", VocabRarity.STANDARD, "grid", null, "crossed wooden or metal framework pattern"),
            e("ledger", VocabRarity.STANDARD, "register", null, "bound book of financial or archival entries"),
            e("lighthouse", VocabRarity.STANDARD, "beacon", null, "coastal tower guiding ships with a rotating beam"),
            e("limestone", VocabRarity.STANDARD, "chalkstone", null, "pale sedimentary rock rich in calcium"),
            e("luminous", VocabRarity.STANDARD, "glowing", "murky", "emitting steady soft light even in darkness"),
            e("mangrove", VocabRarity.STANDARD, "wetland", null, "tropical coastal tree rooted in salty tides"),
            e("manuscript", VocabRarity.STANDARD, "scroll", "print", "document written by hand before printing"),
            e("maritime", VocabRarity.STANDARD, "naval", "inland", "connected with seafaring and ocean trade"),
            e("masonry", VocabRarity.STANDARD, "brickwork", null, "stonework built carefully by skilled builders"),
            e("measured", VocabRarity.STANDARD, "steady", "hasty", "marked by careful restraint and exactness"),
            e("mechanical", VocabRarity.STANDARD, "geared", "manual", "operated by moving gears and linkages"),
            e("medallion", VocabRarity.STANDARD, "emblem", null, "round decorative metal plaque or pendant"),
            e("meridian", VocabRarity.STANDARD, "longitude", null, "imaginary north-south line across the globe"),
            e("methodically", VocabRarity.STANDARD, "orderly", "chaotically", "following a systematic step-by-step plan"),
            e("molecular", VocabRarity.STANDARD, "atomic", null, "relating to tiny bonded groups of atoms"),
            e("nautical", VocabRarity.STANDARD, "seafaring", "landlocked", "pertaining to sailors, ships, or navigation"),
            e("navigated", VocabRarity.STANDARD, "steered", "drifted", "planned and directed a safe course"),
            e("nebula", VocabRarity.STANDARD, "starcloud", null, "vast interstellar cloud of glowing dust and gas"),
            e("nectar", VocabRarity.STANDARD, "sap", null, "sweet liquid produced inside blossoms"),
            e("neglect", VocabRarity.STANDARD, "abandonment", "care", "state of being left uncared for"),
            e("notebook", VocabRarity.STANDARD, "journal", null, "bound pad of paper for jotting observations"),
            e("observatory", VocabRarity.STANDARD, "lookout", null, "domed building housing astronomical telescopes"),
            e("observers", VocabRarity.STANDARD, "watchers", null, "people watching and noting events carefully"),
            e("orbital", VocabRarity.STANDARD, "revolving", null, "following a curved path around a body"),
            e("parabolic", VocabRarity.STANDARD, "curved", "straight", "shaped like a symmetrical bowl focusing light"),
            e("parchment", VocabRarity.STANDARD, "vellum", null, "stiff prepared writing sheet used in antiquity"),
            e("pavilion", VocabRarity.STANDARD, "gazebo", null, "open airy building set in a courtyard or park"),
            e("planetary", VocabRarity.STANDARD, "cosmic", null, "pertaining to worlds orbiting a sun"),
            e("plateau", VocabRarity.STANDARD, "mesa", "trench", "broad flat area of elevated high ground"),
            e("precisely", VocabRarity.STANDARD, "exactly", "vaguely", "with exact accuracy and sharp attention"),
            e("precision", VocabRarity.STANDARD, "exactness", "sloppiness", "quality of being exact and repeatable"),
            e("preserved", VocabRarity.STANDARD, "kept", "ruined", "maintained intact in original condition"),
            e("radiant", VocabRarity.STANDARD, "shining", "dull", "sending out bright warmth or clear light"),
            e("rainforest", VocabRarity.STANDARD, "jungle", "tundra", "dense evergreen forest watered by heavy rain"),
            e("reconstructed", VocabRarity.STANDARD, "restored", "demolished", "built again from surviving clues and fragments"),
            e("remarkably", VocabRarity.STANDARD, "notably", "ordinarily", "in a striking way worthy of special notice"),
            e("resilient", VocabRarity.STANDARD, "tough", "brittle", "able to recover quickly from hardship or strain"),
            e("restraint", VocabRarity.STANDARD, "control", "excess", "calm self-control avoiding extremes"),
            e("ribbon", VocabRarity.STANDARD, "sash", null, "narrow woven strip used for binding or tying"),
            e("routes", VocabRarity.STANDARD, "paths", null, "established courses taken between destinations"),
            e("sanctuary", VocabRarity.STANDARD, "haven", "hazard", "protected place offering peace and safety"),
            e("scarlet", VocabRarity.STANDARD, "crimson", null, "brilliant bright red color"),
            e("scholars", VocabRarity.STANDARD, "academics", null, "specialists devoted to deep study"),
            e("seasonal", VocabRarity.STANDARD, "periodic", "perpetual", "varying regularly with times of the year"),
            e("sensitive", VocabRarity.STANDARD, "receptive", "numb", "capable of detecting subtle small changes"),
            e("shipyard", VocabRarity.STANDARD, "dockyard", null, "waterside yard where vessels are built or repaired"),
            e("solitary", VocabRarity.STANDARD, "lone", "crowded", "existing alone without companions"),
            e("specimen", VocabRarity.STANDARD, "sample", null, "individual example collected for scientific study"),
            e("spectra", VocabRarity.STANDARD, "rainbows", null, "bands of separated colors emitted by light"),
            e("starlight", VocabRarity.STANDARD, "gleam", null, "faint cool glow reaching Earth from distant stars"),
            e("stationery", VocabRarity.STANDARD, "paperware", null, "fine writing paper, ink, and envelopes"),
            e("stewards", VocabRarity.STANDARD, "wardens", null, "caretakers responsible for protecting property"),
            e("strengthened", VocabRarity.STANDARD, "fortified", "weakened", "made stronger and more durable"),
            e("successive", VocabRarity.STANDARD, "consecutive", "isolated", "following immediately one after another"),
            e("surviving", VocabRarity.STANDARD, "remaining", "extinct", "continuing to endure through long change"),
            e("systematically", VocabRarity.STANDARD, "orderly", "randomly", "done according to an organized method"),
            e("telescope", VocabRarity.STANDARD, "spyglass", null, "optical instrument magnifying distant celestial objects"),
            e("telescopic", VocabRarity.STANDARD, "zoomed", null, "able to reveal distant objects in fine detail"),
            e("telegram", VocabRarity.STANDARD, "cable", null, "urgent message sent rapidly over telegraph wire"),
            e("timeless", VocabRarity.STANDARD, "eternal", "dated", "unaffected by the passage of years"),
            e("transits", VocabRarity.STANDARD, "passages", null, "crossings of one body across another's face"),
            e("translated", VocabRarity.STANDARD, "rendered", null, "expressed the meaning of text in another tongue"),
            e("tripod", VocabRarity.STANDARD, "stand", null, "three-legged frame supporting a camera or scope"),
            e("uncovered", VocabRarity.STANDARD, "revealed", "buried", "brought hidden facts or artifacts to light"),
            e("unwavering", VocabRarity.STANDARD, "steadfast", "fickle", "steady, resolute, and never faltering"),
            e("verified", VocabRarity.STANDARD, "confirmed", "refuted", "checked and proven to be accurate"),
            e("verdant", VocabRarity.STANDARD, "lush", "barren", "green and rich with thriving vegetation"),
            e("voyage", VocabRarity.STANDARD, "crossing", null, "long journey made by sea or space"),
            e("weathered", VocabRarity.STANDARD, "worn", "pristine", "textured or faded by long exposure to air and rain"),

            // Rare & Literary Vocabulary (Tier 3)
            e("ambiguous", VocabRarity.RARE_LITERARY, "unclear", "explicit", "open to more than one possible interpretation"),
            e("amphora", VocabRarity.RARE_LITERARY, "urn", null, "tall two-handled ancient storage jar"),
            e("annex", VocabRarity.RARE_LITERARY, "wing", null, "smaller structure joined onto a main building"),
            e("astrolabe", VocabRarity.RARE_LITERARY, "sextant", null, "ancient brass disc used to measure star altitude"),
            e("bioluminescence", VocabRarity.RARE_LITERARY, "glow", null, "natural cold light produced by living organisms"),
            e("breakwater", VocabRarity.RARE_LITERARY, "seawall", null, "stone barrier sheltering a harbor from heavy waves"),
            e("cartographer", VocabRarity.RARE_LITERARY, "mapmaker", null, "specialist who draws accurate geographical charts"),
            e("cartographers", VocabRarity.RARE_LITERARY, "mapmakers", null, "craftspeople who survey and draw detailed maps"),
            e("cartography", VocabRarity.RARE_LITERARY, "mapping", null, "art and science of creating maps"),
            e("chronometer", VocabRarity.RARE_LITERARY, "timepiece", null, "precision clock built to keep time at sea"),
            e("clandestine", VocabRarity.RARE_LITERARY, "secretive", "open", "kept strictly secret or done covertly"),
            e("conservatory", VocabRarity.RARE_LITERARY, "greenhouse", null, "glass-roofed room sheltering delicate plants"),
            e("cryptography", VocabRarity.RARE_LITERARY, "ciphers", null, "art of writing and solving secret codes"),
            e("crystalline", VocabRarity.RARE_LITERARY, "glassy", "cloudy", "clear, faceted, and structured like quartz"),
            e("ephemeral", VocabRarity.RARE_LITERARY, "fleeting", "eternal", "lasting for only a very brief moment"),
            e("estuary", VocabRarity.RARE_LITERARY, "mouth", null, "tidal mouth where a freshwater river meets the sea"),
            e("exoplanet", VocabRarity.RARE_LITERARY, "world", null, "planet orbiting a star outside our solar system"),
            e("folio", VocabRarity.RARE_LITERARY, "volume", null, "large folded sheet or stately bound book"),
            e("galley", VocabRarity.RARE_LITERARY, "tray", null, "metal tray holding lines of handset printing type"),
            e("marginalia", VocabRarity.RARE_LITERARY, "annotations", null, "handwritten notes scribbled along book margins"),
            e("metropolis", VocabRarity.RARE_LITERARY, "city", "hamlet", "chief bustling capital city of a region"),
            e("optics", VocabRarity.RARE_LITERARY, "lenses", null, "branch of physics studying light and lenses"),
            e("phosphorescent", VocabRarity.RARE_LITERARY, "glowing", "dark", "emitting lingering light after absorbing energy"),
            e("photosynthesis", VocabRarity.RARE_LITERARY, "synthesis", null, "process by which plants turn sunlight into food"),
            e("punchcutters", VocabRarity.RARE_LITERARY, "engravers", null, "artisans carving steel letter dies for type"),
            e("quantum", VocabRarity.RARE_LITERARY, "discrete", null, "smallest indivisible packet of physical energy"),
            e("saltflat", VocabRarity.RARE_LITERARY, "playa", null, "level desert expanse crusted in evaporated salt"),
            e("silhouette", VocabRarity.RARE_LITERARY, "outline", null, "dark solid profile seen against bright light"),
            e("spectrometer", VocabRarity.RARE_LITERARY, "analyzer", null, "instrument measuring wavelengths across a spectrum"),
            e("stratum", VocabRarity.RARE_LITERARY, "layer", null, "horizontal band of sedimentary rock or soil"),
            e("subterranean", VocabRarity.RARE_LITERARY, "underground", "aerial", "existing or built beneath the earth's surface"),
            e("supernova", VocabRarity.RARE_LITERARY, "starburst", null, "cataclysmic bright explosion ending a massive star"),
            e("theodolite", VocabRarity.RARE_LITERARY, "transit", null, "precision surveying instrument for measuring angles"),
            e("typesetters", VocabRarity.RARE_LITERARY, "compositors", null, "specialists arranging metal or digital type on pages"),
            e("typography", VocabRarity.RARE_LITERARY, "lettering", null, "craft of arranging typefaces cleanly on a page"),
            e("vault", VocabRarity.RARE_LITERARY, "chamber", null, "arched stone ceiling or secure underground room"),
            e("viaduct", VocabRarity.RARE_LITERARY, "aqueduct", null, "long multi-arched bridge crossing a deep valley"),
            e("watermarked", VocabRarity.RARE_LITERARY, "stamped", "blank", "marked with a faint translucent pattern inside paper")
        )
        return list.associateBy { it.word }
    }

    private fun buildCommonWordSet(): Set<String> = setOf(
        "across", "after", "again", "against", "always", "animal", "answer", "around", "arrive",
        "autumn", "balance", "basket", "beauty", "become", "before", "behind", "believe", "beside",
        "beyond", "bigger", "border", "bottom", "branch", "breath", "bridge", "bright", "broken",
        "brother", "building", "button", "camera", "candle", "carpet", "castle", "center", "change",
        "circle", "clever", "climate", "coffee", "collect", "colors", "coming", "common", "compare",
        "control", "corner", "correct", "cotton", "country", "couple", "course", "create", "credit",
        "current", "custom", "danger", "decade", "decide", "deeply", "degree", "design", "detail",
        "direct", "doctor", "dollar", "double", "driver", "during", "earth", "easily", "eastern",
        "effect", "effort", "energy", "engine", "enough", "entire", "escape", "events", "every",
        "family", "famous", "father", "figure", "finger", "finish", "flight", "flower", "follow",
        "forest", "forget", "former", "friend", "future", "garden", "gather", "gentle", "glance",
        "global", "golden", "ground", "growth", "handle", "happen", "health", "height", "hidden",
        "higher", "honest", "horror", "hungry", "impact", "import", "income", "inside", "intend",
        "invent", "invest", "island", "jacket", "joined", "journal", "keeper", "kitchen", "knight",
        "ladder", "leader", "length", "lesson", "letter", "listen", "little", "living", "locked",
        "lonely", "lovely", "market", "master", "matter", "member", "memory", "mental", "method",
        "middle", "mirror", "mobile", "modern", "moment", "monkey", "mother", "motion", "moving",
        "museum", "narrow", "nation", "nature", "nearly", "needle", "normal", "notice", "number",
        "object", "office", "opened", "orange", "orders", "origin", "others", "output", "palace",
        "parent", "passed", "people", "period", "person", "phrase", "picked", "planet", "player",
        "please", "plenty", "pocket", "policy", "polite", "portal", "poster", "powder", "prefer",
        "pretty", "prince", "prison", "profit", "proper", "public", "purple", "puzzle", "quietly",
        "rather", "reader", "really", "reason", "record", "reduce", "reform", "regard", "region",
        "remain", "remove", "repair", "repeat", "report", "rescue", "result", "return", "reveal",
        "review", "reward", "rhythm", "ribbon", "rocket", "runner", "safety", "sample", "school",
        "screen", "search", "season", "second", "secret", "select", "senior", "series", "settle",
        "severe", "shadow", "shared", "sheets", "shield", "shining", "shower", "signal", "silent",
        "silver", "simple", "simply", "single", "sister", "sketch", "sleepy", "slowly", "smooth",
        "social", "source", "speech", "spirit", "spoken", "spread", "spring", "square", "stable",
        "stages", "stairs", "static", "status", "steady", "stolen", "stores", "stream", "street",
        "stress", "strict", "strike", "string", "strong", "struck", "studio", "submit", "sudden",
        "suffer", "summer", "supply", "surely", "survey", "switch", "symbol", "system", "tables",
        "talent", "target", "taught", "temple", "tender", "thanks", "theory", "things", "thread",
        "thrown", "ticket", "timber", "timing", "tissue", "toward", "tracks", "travel", "treaty",
        "trends", "trials", "tribes", "turned", "twelve", "unique", "united", "unless", "unlike",
        "update", "useful", "valley", "values", "varied", "vessel", "victim", "vision", "visits",
        "visual", "voices", "volume", "voters", "wander", "wanted", "warmth", "wealth", "weapon",
        "weekly", "weight", "whilst", "widely", "window", "winner", "winter", "within", "wonder",
        "wooden", "worker", "worthy", "writer", "yellow", "younger"
    )

    private fun buildLiteraryWordSet(): Set<String> = setOf(
        "aberration", "abyssal", "accolade", "acrimony", "admonish", "aesthetic", "alchemy",
        "allegory", "altruism", "amalgam", "ambergris", "ameliorate", "anachronism", "anomalous",
        "antiquity", "aperture", "aphelion", "apocrypha", "arcane", "archipelago", "arduous",
        "artifact", "ascetic", "asymmetry", "atrophy", "auspicious", "avarice", "azimuth",
        "bastion", "behemoth", "bellwether", "benevolent", "bifurcate", "blanching", "brevity",
        "bucolic", "burnished", "cadence", "calamity", "calligraphy", "candor", "capricious",
        "cascade", "cataclysm", "catalyst", "catharsis", "cavalcade", "celerity", "centrifugal",
        "chasm", "chiaroscuro", "chimera", "chivalry", "chromatic", "cipher", "circadian",
        "citadel", "clandestine", "clemency", "coalesce", "cogent", "colloquial", "compendium",
        "concentric", "conduit", "conjecture", "connoisseur", "constellation", "contemplation",
        "contraband", "convergence", "convoluted", "corollary", "corroborate", "cosmology",
        "covenant", "crepuscular", "cryptic", "culminate", "curvilinear", "cynicism", "dearth",
        "deciduous", "decorum", "deferential", "delineate", "demarcation", "denouement",
        "deposition", "desolation", "despotism", "detritus", "diaphanous", "dichotomy", "didactic",
        "diffident", "diligence", "diminutive", "disparate", "disseminate", "dissonance",
        "diurnal", "divergent", "dogmatic", "dormant", "dystopian", "ebullient", "eccentric",
        "eclectic", "edifice", "effervescent", "effigy", "egalitarian", "egregious", "elegiac",
        "elicit", "eloquence", "elucidate", "emanate", "embargo", "embroider", "eminent",
        "empirical", "emulate", "enclave", "encomium", "encroach", "endemic", "enervate",
        "engender", "enigma", "enmity", "ensemble", "entomology", "ephemeral", "epicurean",
        "epilogue", "epiphany", "equanimity", "equinox", "equivocal", "eradicate", "erudite",
        "esoteric", "ethereal", "etymology", "euphemism", "evanescent", "exacerbate", "excavate",
        "exemplar", "exhort", "exodus", "expedient", "explicit", "extant", "extrapolate",
        "facetious", "fallacy", "fastidious", "fathom", "fatuous", "feasible", "feigned",
        "felicity", "fervent", "fissure", "flamboyant", "fluctuate", "forbearance", "formidable",
        "fortuitous", "fractious", "frivolous", "frugality", "fulcrum", "furtive", "galleon",
        "garrulous", "genesis", "geomancy", "glacial", "grandeur", "gregarious", "halcyon",
        "harbinger", "haughty", "hegemony", "heraldic", "hermetic", "heterogeneous", "hierarchy",
        "hinterland", "homogeneous", "hyperbole", "iconoclast", "idiosyncrasy", "ignominious",
        "illicit", "immutable", "impartial", "impeccable", "impecunious", "impetuous",
        "implacable", "implicit", "impromptu", "impunity", "inadvertent", "incandescent",
        "incessant", "incipient", "incisive", "incongruous", "incorrigible", "incredulous",
        "indefatigable", "indigenous", "indigent", "indolent", "ineffable", "inevitable",
        "inexorable", "infallible", "ingenuous", "inherent", "inimical", "iniquity", "innocuous",
        "inscrutable", "insidious", "insipid", "insolent", "insular", "intangible", "interloper",
        "interminable", "intractable", "intransigent", "intrepid", "intrinsic", "inundate",
        "invective", "inveterate", "irascible", "iridescent", "irrefutable", "itinerant",
        "juxtapose", "kinetic", "labyrinth", "laconic", "lamentation", "languid", "latent",
        "laudable", "lethargy", "levity", "lexicon", "liminal", "loquacious", "lucid", "lugubrious",
        "luminary", "magnanimous", "malevolent", "malleable", "manifesto", "maritime", "mawkish",
        "melancholy", "mendacious", "mercurial", "meticulous", "miasma", "microcosm", "mirthful",
        "misanthrope", "mitigate", "mollify", "monolith", "moribund", "multifarious", "mundane",
        "munificent", "myriad", "nadir", "nascent", "nebulous", "nefarious", "neologism",
        "nocturnal", "nomadic", "nominal", "nonchalant", "nostalgia", "notorious", "nuance",
        "obdurate", "obfuscate", "oblique", "oblivion", "obscure", "obsequious", "obsolete",
        "obstinate", "obtuse", "odyssey", "olfactory", "ominous", "omnipotent", "onerous",
        "opaque", "opulent", "oracular", "ornate", "orthodox", "oscillate", "ostentatious",
        "palimpsest", "palliate", "palpable", "panacea", "paradigm", "paradox", "paragon",
        "pariah", "parsimony", "parochial", "partisan", "paucity", "pedantic", "pellucid",
        "penchant", "penultimate", "perennial", "perfidious", "perfunctory", "perimeter",
        "peripheral", "permeate", "pernicious", "perpetual", "perspicacious", "pertinent",
        "pervasive", "petulant", "philanthropy", "phlegmatic", "piety", "pinnacle", "piquant",
        "placate", "placid", "plaintive", "platitude", "plausible", "plethora", "poignant",
        "polemic", "polymath", "ponderous", "portent", "pragmatic", "precarious", "preclude",
        "precocious", "precursor", "predilection", "preeminent", "prescient", "presumptuous",
        "prevalent", "pristine", "proclivity", "prodigal", "prodigious", "profane", "profligate",
        "profuse", "proliferate", "prolific", "promulgate", "propensity", "propitious", "prosaic",
        "protagonist", "protean", "provincial", "provisional", "prudence", "pugnacious",
        "pulchritude", "punctilious", "pungent", "purport", "quagmire", "quandary", "quell",
        "querulous", "quiescent", "quintessential", "quixotic", "ramification", "rancor",
        "rapacious", "recalcitrant", "recant", "reclusive", "reconcile", "recondite", "rectitude",
        "redoubtable", "redundant", "refractory", "refulgent", "relegate", "relentless",
        "reminisce", "remonstrate", "renaissance", "repertoire", "replete", "reprehensible",
        "reprieve", "reproach", "repudiate", "rescind", "resilient", "resolute", "resonant",
        "resplendent", "reticent", "reverence", "rhetoric", "rigorous", "rudimentary", "ruminate",
        "rustic", "sacrosanct", "sagacious", "salient", "salubrious", "sanctimonious", "sanguine",
        "sardonic", "scintillating", "scrupulous", "scrutinize", "sedentary", "sempiternal",
        "serendipity", "serene", "servile", "sinuous", "skeptical", "soliloquy", "solstice",
        "somber", "somnolent", "sonorous", "sophistry", "soporific", "spurious", "squalid",
        "stagnant", "staid", "steadfast", "stoic", "strident", "stringent", "stymie", "subjugate",
        "sublime", "subterfuge", "succinct", "supercilious", "superfluous", "supplant",
        "surreptitious", "sycophant", "symmetry", "synthesis", "taciturn", "tangential",
        "tantamount", "tautology", "temerity", "temperance", "tenacious", "tenuous", "terse",
        "timorous", "tirade", "torpor", "tortuous", "tractable", "tranquil", "transcendent",
        "transient", "transmute", "trepidation", "trite", "truculent", "tumultuous", "turgid",
        "ubiquitous", "umbrage", "unanimous", "unbridled", "uncanny", "unctuous", "undulate",
        "unfettered", "unprecedented", "untenable", "urbane", "usurp", "utilitarian", "utopian",
        "vacillate", "vacuous", "vanguard", "vapid", "variegated", "vehement", "venal",
        "venerable", "veracity", "verbose", "verdant", "verisimilitude", "vernacular", "vestige",
        "vexation", "vicarious", "vicissitude", "vigilant", "vilify", "vindicate", "virulent",
        "visceral", "vitiate", "vitriol", "vivacious", "vociferous", "volatile", "volition",
        "voracious", "warranted", "whimsical", "wistful", "zealous", "zenith", "zephyr"
    )
}
