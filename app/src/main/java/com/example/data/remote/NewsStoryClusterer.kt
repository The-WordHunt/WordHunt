package com.example.data.remote

import com.example.domain.engine.TextCleaner
import java.util.Locale

internal data class RawNewsClusterItem(
    val title: String,
    val body: String,
    val link: String?,
    val outlet: String,
    val epochDay: Long? = null
)

internal data class ClusteredNewsStory(
    val idKey: String,
    val title: String,
    val body: String,
    val outlets: List<String>,
    val link: String?,
    val wordCount: Int
)

/**
 * Strictly groups coverage of the exact same news event across distinct outlets
 * into clean multi-paragraph reads with sentence-level deduplication and zero inline
 * outlet prefixes. Unmatched stories remain standalone single articles.
 */
internal object NewsStoryClusterer {

    private val sentenceSplitRegex = Regex("""(?<=[.!?])\s+""")
    private val alphaTokenRegex = Regex("""[A-Za-z]{3,}""")
    private val wordTokenRegex = Regex("""[A-Za-z0-9]{2,}""")
    private val nonAlnumRegex = Regex("""[^a-z0-9]+""")

    private val stopwords = setOf(
        "the", "and", "for", "with", "from", "that", "this", "these", "those", "into", "over", "under", "amid",
        "after", "before", "about", "more", "than", "been", "were", "have", "has", "had", "will", "would", "could",
        "should", "may", "might", "also", "just", "only", "still", "even", "now", "new", "news", "says", "said",
        "say", "tell", "tells", "told", "report", "reports", "reported", "according", "announced", "announce",
        "latest", "update", "updates", "breaking", "watch", "live", "explained", "opinion", "analysis", "review",
        "how", "why", "what", "who", "where", "when", "out", "off", "back", "down", "high", "low", "big", "top",
        "first", "second", "third", "last", "next", "year", "years", "month", "months", "week", "weeks", "day",
        "days", "today", "yesterday", "tomorrow", "time", "times", "world", "global", "international", "national",
        "country", "countries", "state", "states", "city", "cities", "government", "official", "officials",
        "minister", "president", "leader", "leaders", "people", "public", "group", "team", "company", "companies",
        "firm", "firms", "market", "markets", "economy", "economic", "business", "trade", "deal", "deals", "plan",
        "plans", "talk", "talks", "policy", "court", "law", "case", "cases", "work", "life", "home", "part", "way",
        "make", "makes", "made", "take", "takes", "took", "give", "gives", "gave", "find", "finds", "found", "show",
        "shows", "shown", "help", "helps", "call", "calls", "warn", "warns", "face", "faces", "rise", "rises",
        "fall", "falls", "hit", "hits", "keep", "keeps", "leave", "leaves", "need", "needs", "move", "moves",
        "study", "studies", "research", "researchers", "scientist", "scientists", "data", "million", "billion",
        "percent", "major", "india", "indian", "asia", "asian", "china", "chinese", "europe", "european",
        "america", "american", "britain", "british", "technology", "climate", "health", "energy", "space",
        "science", "power", "free", "open", "against", "between", "during", "since", "while", "through", "because",
        "including", "across", "near", "around", "both", "each", "many", "most", "some", "other", "such", "much",
        "very", "being", "their", "there", "they", "them", "its", "his", "her", "our", "your", "not", "but", "all",
        "can", "get", "gets", "got", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "launch", "launches", "launched"
    )

    private data class PreparedItem(
        val raw: RawNewsClusterItem,
        val cleanedBody: String,
        val wordCount: Int,
        val family: String,
        val titleTokens: Set<String>,
        val contextTokens: Set<String>
    )

    fun clusterStories(
        items: List<RawNewsClusterItem>,
        maxWords: Int = 1_400
    ): List<ClusteredNewsStory> {
        if (items.isEmpty()) return emptyList()

        val seenKeys = HashSet<String>()
        val prepared = mutableListOf<PreparedItem>()

        for (item in items) {
            val title = item.title.trim()
            val cleanedBody = TextCleaner.stripPhotoCredits(item.body)
            val wc = TextCleaner.countWords(cleanedBody)
            if (title.isBlank() || wc < 35) continue

            val family = outletFamily(item.outlet)
            val normTitle = title.lowercase(Locale.ROOT).replace(nonAlnumRegex, " ").trim()
            val dedupKey = "$family:$normTitle"
            if (!seenKeys.add(dedupKey)) continue

            val leadSentence = sentenceSplitRegex.split(cleanedBody).firstOrNull().orEmpty()
            prepared.add(
                PreparedItem(
                    raw = item,
                    cleanedBody = cleanedBody,
                    wordCount = wc,
                    family = family,
                    titleTokens = specificTokens(title),
                    contextTokens = specificTokens("$title $leadSentence")
                )
            )
        }

        // Start from the richest item so the lead headline & opening prose come from the fullest source
        prepared.sortByDescending { it.wordCount }

        val used = BooleanArray(prepared.size)
        val clusters = mutableListOf<List<PreparedItem>>()

        for (i in prepared.indices) {
            if (used[i]) continue
            used[i] = true
            val seed = prepared[i]
            val group = mutableListOf(seed)
            val families = mutableSetOf(seed.family)
            var runningWords = seed.wordCount

            for (j in i + 1 until prepared.size) {
                if (used[j] || group.size >= 3 || runningWords >= 950) continue
                val cand = prepared[j]
                if (cand.family in families) continue
                if (isSameStory(seed, cand)) {
                    used[j] = true
                    group.add(cand)
                    families.add(cand.family)
                    runningWords += cand.wordCount
                }
            }
            clusters.add(group)
        }

        val stories = mutableListOf<ClusteredNewsStory>()
        for (group in clusters) {
            val ordered = group.sortedByDescending { it.wordCount }
            val lead = ordered.first()
            val mergedBody = mergeUniqueBodies(ordered, maxWords)
            val wc = TextCleaner.countWords(mergedBody)
            if (wc < 110) continue

            val outlets = ordered.map { it.raw.outlet }.distinct().take(3)
            val idKey = lead.raw.title.lowercase(Locale.ROOT)
                .replace(nonAlnumRegex, "_")
                .trim('_')
                .take(48)
            stories.add(
                ClusteredNewsStory(
                    idKey = idKey,
                    title = lead.raw.title.trim(),
                    body = mergedBody,
                    outlets = outlets,
                    link = lead.raw.link,
                    wordCount = wc
                )
            )
        }

        // Prefer multi-source same-story reads first, then fuller word counts
        return stories.sortedWith(
            compareByDescending<ClusteredNewsStory> { it.outlets.size > 1 }
                .thenByDescending { it.wordCount }
        )
    }

    internal fun outletFamily(outlet: String): String {
        val low = outlet.trim().lowercase(Locale.ROOT)
        val families = listOf(
            "the guardian" to "guardian",
            "guardian" to "guardian",
            "bbc" to "bbc",
            "npr" to "npr",
            "sciencedaily" to "sciencedaily",
            "ars technica" to "arstechnica",
            "smithsonian" to "smithsonian",
            "mongabay" to "mongabay",
            "un news" to "unnews",
            "nasa" to "nasa",
            "mit news" to "mitnews",
            "phys.org" to "physorg",
            "spaceflight" to "spaceflight"
        )
        for ((needle, family) in families) {
            if (low.startsWith(needle) || low.contains(needle)) return family
        }
        return low.replace(nonAlnumRegex, "").ifEmpty { "unknown" }
    }

    private fun isSameStory(lead: PreparedItem, candidate: PreparedItem): Boolean {
        if (lead.family == candidate.family) return false
        val leadDay = lead.raw.epochDay
        val candDay = candidate.raw.epochDay
        if (leadDay != null && candDay != null && kotlin.math.abs(leadDay - candDay) > 2L) {
            return false
        }
        if (lead.titleTokens.isEmpty() || candidate.titleTokens.isEmpty()) return false

        val sharedTitle = lead.titleTokens.intersect(candidate.titleTokens)
        val titleUnion = lead.titleTokens.union(candidate.titleTokens)
        val overlapRatio = sharedTitle.size.toDouble() / minOf(lead.titleTokens.size, candidate.titleTokens.size).coerceAtLeast(1)
        val jaccard = sharedTitle.size.toDouble() / titleUnion.size.coerceAtLeast(1)

        if (sharedTitle.size >= 3 && (jaccard >= 0.30 || overlapRatio >= 0.50)) {
            return true
        }
        if (sharedTitle.size >= 2 && overlapRatio >= 0.40 && sharedTitle.any { it.length >= 5 }) {
            val sharedContext = lead.contextTokens.intersect(candidate.contextTokens)
            if (sharedContext.size >= 5) return true
        }
        return false
    }

    private fun mergeUniqueBodies(items: List<PreparedItem>, maxWords: Int): String {
        val keptParagraphs = mutableListOf<String>()
        val seenSentenceSets = mutableListOf<Set<String>>()

        for (item in items) {
            for (rawPara in item.cleanedBody.split(Regex("""\n{2,}"""))) {
                val para = rawPara.trim()
                if (para.isEmpty()) continue
                val sentences = sentenceSplitRegex.split(para)
                val keptSentences = mutableListOf<String>()

                for (sentence in sentences) {
                    val trimmed = sentence.trim()
                    if (trimmed.isEmpty()) continue
                    val wordSet = wordTokenRegex.findAll(trimmed.lowercase(Locale.ROOT))
                        .map { it.value }
                        .toSet()
                    val isDup = if (wordSet.size >= 6) {
                        seenSentenceSets.any { prev ->
                            if (prev.size < 6) {
                                false
                            } else {
                                val inter = wordSet.intersect(prev).size
                                val union = wordSet.union(prev).size
                                union > 0 && (inter.toDouble() / union.toDouble()) >= 0.72
                            }
                        }
                    } else {
                        false
                    }
                    if (!isDup) {
                        keptSentences.add(trimmed)
                        if (wordSet.size >= 6) {
                            seenSentenceSets.add(wordSet)
                        }
                    }
                }
                if (keptSentences.isNotEmpty()) {
                    keptParagraphs.add(keptSentences.joinToString(" "))
                }
            }
        }
        return TextCleaner.capToCompleteSentences(keptParagraphs.joinToString("\n\n"), maxWords)
    }

    private fun specificTokens(text: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (match in alphaTokenRegex.findAll(text)) {
            val low = match.value.lowercase(Locale.ROOT)
            if (low in stopwords) continue
            val stem = stemSimple(low)
            if (stem.length >= 3 && stem !in stopwords) {
                out.add(stem)
            }
        }
        return out
    }

    private fun stemSimple(word: String): String = when {
        word.length >= 6 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length >= 6 && word.endsWith("ing") -> word.dropLast(3)
        word.length >= 5 && word.endsWith("ed") -> word.dropLast(2)
        word.length >= 5 && word.endsWith("es") && !word.endsWith("ses") && !word.endsWith("xes") && !word.endsWith("zes") -> word.dropLast(2)
        word.length >= 4 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
}
