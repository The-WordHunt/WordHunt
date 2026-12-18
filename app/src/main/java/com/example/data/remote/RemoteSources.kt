package com.example.data.remote

import com.example.domain.engine.TextCleaner
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.squareup.moshi.JsonReader
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.TreeMap
import java.util.concurrent.TimeUnit

object NetworkClient {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "WordHuntAndroid/1.0 (https://github.com/chaptain-chamerica/WordHunt)")
                    .header("Accept", "application/json, text/plain, application/xml, text/xml")
                    .build()
                chain.proceed(req)
            }
            .build()
    }
}

enum class WikiFlavor(
    val host: String,
    val sourceType: PassageSource,
    val label: String
) {
    ENGLISH_WIKI("en.wikipedia.org", PassageSource.WIKIPEDIA, "Wikipedia"),
    SIMPLE_WIKI("simple.wikipedia.org", PassageSource.WIKIPEDIA, "Simple Wikipedia"),
    WIKIVOYAGE("en.wikivoyage.org", PassageSource.WIKIPEDIA, "Wikivoyage"),
    WIKISOURCE("en.wikisource.org", PassageSource.LITERATURE, "Wikisource"),
    WIKIBOOKS("en.wikibooks.org", PassageSource.WIKIPEDIA, "Wikibooks"),
    WIKINEWS("en.wikinews.org", PassageSource.NEWS, "Wikinews")
}

class WikiRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchRandomPassage(
        isNews: Boolean = false,
        simpleEnglish: Boolean = false,
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400,
        flavor: WikiFlavor? = null,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val resolvedFlavor = flavor ?: when {
            isNews -> WikiFlavor.WIKINEWS
            simpleEnglish -> WikiFlavor.SIMPLE_WIKI
            else -> WikiFlavor.ENGLISH_WIKI
        }
        val subtitlePrefix = if (resolvedFlavor == WikiFlavor.WIKINEWS) "Current Dispatch" else theme.shortLabel

        repeat(3) { retryIdx ->
            val url = "https://${resolvedFlavor.host}/w/api.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "query")
                .addQueryParameter("generator", "random")
                .addQueryParameter("grnnamespace", "0")
                .addQueryParameter("grnlimit", "10")
                .addQueryParameter("prop", "extracts|info")
                .addQueryParameter("explaintext", "1")
                .addQueryParameter("exsectionformat", "wiki")
                .addQueryParameter("inprop", "url")
                .addQueryParameter("format", "json")
                .build()

            val body = executeGet(url.toString())
            val candidate = parseMediaWikiPages(
                jsonRaw = body,
                sourceType = resolvedFlavor.sourceType,
                theme = theme,
                subtitlePrefix = subtitlePrefix,
                maxWords = maxWords,
                attemptIndex = attemptIndex + retryIdx
            )
            if (candidate != null) return@withContext candidate
        }
        error("No sufficiently long ${resolvedFlavor.label} passage returned.")
    }

    suspend fun searchTopicPassage(
        query: String,
        isNews: Boolean = false,
        simpleEnglish: Boolean = false,
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400,
        flavor: WikiFlavor? = null,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val resolvedFlavor = flavor ?: when {
            isNews -> WikiFlavor.WIKINEWS
            simpleEnglish -> WikiFlavor.SIMPLE_WIKI
            else -> WikiFlavor.ENGLISH_WIKI
        }

        val url = "https://${resolvedFlavor.host}/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrsearch", query.trim())
            .addQueryParameter("gsrlimit", "10")
            .addQueryParameter("prop", "extracts|info")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exsectionformat", "wiki")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("format", "json")
            .build()

        val body = executeGet(url.toString())
        parseMediaWikiPages(
            jsonRaw = body,
            sourceType = resolvedFlavor.sourceType,
            theme = theme,
            subtitlePrefix = resolvedFlavor.label,
            maxWords = maxWords,
            attemptIndex = attemptIndex
        ) ?: error("Could not find a ${resolvedFlavor.label} passage for \"$query\".")
    }

    /**
     * Fetches Wikipedia REST v1 Featured / Current Events article extract for fresh daily content.
     */
    suspend fun fetchWikipediaFeaturedNewsOrToday(
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        val year = cal.get(java.util.Calendar.YEAR)
        val month = (cal.get(java.util.Calendar.MONTH) + 1).toString().padStart(2, '0')
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        val feedUrl = "https://en.wikipedia.org/api/rest_v1/feed/featured/$year/$month/$day"

        val feedJson = JSONObject(executeGet(feedUrl))
        val candidateTitles = mutableListOf<String>()

        feedJson.optJSONObject("tfa")?.optString("normalizedtitle")
            ?.takeIf { it.isNotBlank() }?.let { candidateTitles.add(it) }

        val newsArr = feedJson.optJSONArray("news")
        if (newsArr != null) {
            for (i in 0 until newsArr.length()) {
                val links = newsArr.optJSONObject(i)?.optJSONArray("links") ?: continue
                for (j in 0 until links.length()) {
                    val title = links.optJSONObject(j)?.optString("normalizedtitle").orEmpty().trim()
                    if (title.isNotBlank()) candidateTitles.add(title)
                }
            }
        }

        val distinctTitles = candidateTitles.distinct()
        if (distinctTitles.isEmpty()) error("No Wikipedia featured titles available.")

        val pickedTitle = distinctTitles[attemptIndex.coerceAtLeast(0) % distinctTitles.size]
        val extractUrl = "https://en.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", pickedTitle)
            .addQueryParameter("prop", "extracts|info")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exsectionformat", "wiki")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("format", "json")
            .build()

        val body = executeGet(extractUrl.toString())
        parseMediaWikiPages(
            jsonRaw = body,
            sourceType = PassageSource.WIKIPEDIA,
            theme = theme,
            subtitlePrefix = "Wikipedia Featured",
            maxWords = maxWords,
            attemptIndex = attemptIndex
        ) ?: error("Featured Wikipedia article prose too short.")
    }

    private fun parseMediaWikiPages(
        jsonRaw: String,
        sourceType: PassageSource,
        theme: PassageTheme,
        subtitlePrefix: String,
        maxWords: Int,
        attemptIndex: Int = 0
    ): PassageDocument? {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val candidates = mutableListOf<PassageDocument>()
        val reader = JsonReader.of(Buffer().writeUtf8(jsonRaw))
        reader.isLenient = true
        if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) return null
        reader.beginObject()
        while (reader.hasNext()) {
            if (reader.nextName() == "query" && reader.peek() == JsonReader.Token.BEGIN_OBJECT) {
                reader.beginObject()
                while (reader.hasNext()) {
                    if (reader.nextName() == "pages" && reader.peek() == JsonReader.Token.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val key = reader.nextName()
                            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                                reader.skipValue()
                                continue
                            }
                            var title = ""
                            var extract = ""
                            var fullUrl: String? = null
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "title" -> title = if (reader.peek() == JsonReader.Token.STRING) reader.nextString().trim() else {
                                        reader.skipValue()
                                        ""
                                    }
                                    "extract" -> extract = if (reader.peek() == JsonReader.Token.STRING) reader.nextString().trim() else {
                                        reader.skipValue()
                                        ""
                                    }
                                    "fullurl" -> fullUrl = if (reader.peek() == JsonReader.Token.STRING) {
                                        reader.nextString().takeIf { it.isNotBlank() }
                                    } else {
                                        reader.skipValue()
                                        null
                                    }
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()
                            if (title.isBlank() || extract.isBlank()) continue
                            val cleaned = TextCleaner.cleanWikiExtract(extract, maxWords = safeMaxWords)
                            val wordCount = TextCleaner.countWords(cleaned)
                            if (wordCount >= 140) {
                                candidates.add(
                                    PassageDocument(
                                        id = "${sourceType.name.lowercase()}_${key}_${System.currentTimeMillis()}",
                                        title = title,
                                        subtitle = "$subtitlePrefix • $wordCount words",
                                        source = sourceType,
                                        theme = theme,
                                        cleanedBody = cleaned,
                                        wordCount = wordCount,
                                        sourceUrl = fullUrl
                                    )
                                )
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endObject()
            } else {
                reader.skipValue()
            }
        }
        reader.endObject()
        if (candidates.isEmpty()) return null

        val minPreferred = (safeMaxWords * 0.58f).toInt().coerceIn(220, 1_100)
        val substantial = candidates
            .filter { it.wordCount >= minPreferred }
            .sortedByDescending { it.wordCount }
        if (substantial.isNotEmpty()) {
            val topPool = substantial.take(4)
            return topPool[attemptIndex.coerceAtLeast(0) % topPool.size]
        }

        // If individual articles are shorter than the requested level budget, combine 2-3 matching articles cleanly
        val sortedByLength = candidates.sortedByDescending { it.wordCount }
        if (safeMaxWords >= 650 && sortedByLength.size >= 2 && sortedByLength.first().wordCount < safeMaxWords * 0.5f) {
            val rotated = sortedByLength.indices.map { idx ->
                sortedByLength[(idx + attemptIndex.coerceAtLeast(0)) % sortedByLength.size]
            }
            val combinedParagraphs = mutableListOf<String>()
            var accumulated = 0
            for (doc in rotated.take(3)) {
                combinedParagraphs.add(doc.cleanedBody)
                accumulated += doc.wordCount
                if (accumulated >= safeMaxWords) break
            }
            val mergedBody = TextCleaner.capToCompleteSentences(combinedParagraphs.joinToString("\n\n"), safeMaxWords)
            val finalWords = TextCleaner.countWords(mergedBody)
            if (finalWords >= 200) {
                val lead = rotated.first()
                return lead.copy(
                    subtitle = "$subtitlePrefix • $finalWords words",
                    cleanedBody = mergedBody,
                    wordCount = finalWords
                )
            }
        }

        val fallbackPool = sortedByLength.filter { it.wordCount >= 180 }.ifEmpty { sortedByLength }
        return fallbackPool[attemptIndex.coerceAtLeast(0) % fallbackPool.size]
    }

    private fun executeGet(url: String): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string() ?: error("Empty response")
        }
    }
}

class GutendexRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchClassicExcerpt(
        topic: String? = null,
        theme: PassageTheme = PassageTheme.LITERATURE,
        maxWords: Int = 1_400
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(300, 5_000)
        val urlBuilder = "https://gutendex.com/books".toHttpUrl().newBuilder()
            .addQueryParameter("languages", "en")
            .addQueryParameter("mime_type", "text/plain")
        if (!topic.isNullOrBlank()) {
            urlBuilder.addQueryParameter("search", topic.trim())
        } else {
            urlBuilder.addQueryParameter("page", (1..8).random().toString())
        }

        val jsonStr = executeGetLimited(urlBuilder.build().toString(), maxBytes = 250_000)
        val root = JSONObject(jsonStr)
        val results = root.optJSONArray("results") ?: error("No books found")
        if (results.length() == 0) error("No classic books matched query")

        val indices = (0 until results.length()).shuffled()
        for (idx in indices.take(4)) {
            val book = results.optJSONObject(idx) ?: continue
            val title = book.optString("title").trim()
            val formats = book.optJSONObject("formats") ?: continue
            val textUrl = findPlainTextUrl(formats) ?: continue
            val authorsArr = book.optJSONArray("authors")
            val authorName = if (authorsArr != null && authorsArr.length() > 0) {
                authorsArr.optJSONObject(0)?.optString("name").orEmpty()
            } else {
                "Classic Fiction"
            }

            val rawChunk = runCatching {
                executeGetLimited(textUrl, maxBytes = if (safeMaxWords > 2_000) 320_000 else 160_000)
            }.getOrNull() ?: continue

            val cleaned = TextCleaner.cleanGutenbergExcerpt(rawChunk, maxWords = safeMaxWords)
            val wordCount = TextCleaner.countWords(cleaned)
            if (wordCount >= 260) {
                val bookId = book.optInt("id", idx)
                return@withContext PassageDocument(
                    id = "novel_${bookId}_${System.currentTimeMillis()}",
                    title = title,
                    subtitle = "${authorName.ifBlank { "Public Domain" }} • Public Domain",
                    source = PassageSource.LITERATURE,
                    theme = theme,
                    cleanedBody = cleaned,
                    wordCount = wordCount,
                    sourceUrl = null
                )
            }
        }
        error("Unable to extract readable excerpt.")
    }

    private fun findPlainTextUrl(formats: JSONObject): String? {
        val keys = formats.keys()
        var fallback: String? = null
        while (keys.hasNext()) {
            val k = keys.next()
            val value = formats.optString(k)
            if (!value.startsWith("http")) continue
            if (k.startsWith("text/plain") && k.contains("utf-8", ignoreCase = true) && !value.endsWith(".zip")) {
                return value
            }
            if (k.startsWith("text/plain") && !value.endsWith(".zip")) {
                fallback = value
            }
        }
        return fallback
    }

    private fun executeGetLimited(url: String, maxBytes: Int): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val source = response.body?.source() ?: error("Empty body")
            val buffer = okio.Buffer()
            var totalRead = 0L
            while (totalRead < maxBytes) {
                val read = source.read(buffer, (maxBytes - totalRead).coerceAtMost(8192L))
                if (read == -1L) break
                totalRead += read
            }
            return buffer.readUtf8()
        }
    }
}

class OpenAlexRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchOpenAccessAbstract(
        topic: String,
        theme: PassageTheme,
        maxWords: Int = 1_400,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val url = "https://api.openalex.org/works".toHttpUrl().newBuilder()
            .addQueryParameter("search", topic)
            .addQueryParameter("filter", "is_oa:true,has_abstract:true,language:en")
            .addQueryParameter("per-page", "12")
            .build()

        val req = Request.Builder().url(url).build()
        val jsonRaw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty OpenAlex response")
        }

        val root = JSONObject(jsonRaw)
        val results = root.optJSONArray("results") ?: error("No OpenAlex results")
        val collected = mutableListOf<Triple<String, String, String?>>()

        for (i in 0 until results.length()) {
            val work = results.optJSONObject(i) ?: continue
            val title = work.optString("title").trim()
            val inverted = work.optJSONObject("abstract_inverted_index") ?: continue
            val reconstructed = reconstructAbstract(inverted)
            val cleaned = TextCleaner.cleanArxivAbstract(reconstructed)
            val wordCount = TextCleaner.countWords(cleaned)
            if (title.isNotBlank() && wordCount in 140..700) {
                collected.add(Triple(title, cleaned, work.optString("id").takeIf { it.startsWith("http") }))
            }
        }
        if (collected.isEmpty()) error("No suitable OpenAlex abstract found.")

        val start = attemptIndex.coerceAtLeast(0) % collected.size
        val rotated = collected.indices.map { idx -> collected[(start + idx) % collected.size] }
        val paragraphs = mutableListOf<String>()
        var total = 0
        for ((_, body, _) in rotated) {
            paragraphs.add(body)
            total += TextCleaner.countWords(body)
            if (total >= safeMaxWords || (safeMaxWords <= 600 && total >= 180)) break
        }
        val finalBody = TextCleaner.capToCompleteSentences(paragraphs.joinToString("\n\n"), safeMaxWords)
        val finalWords = TextCleaner.countWords(finalBody)
        if (finalWords < 140) error("OpenAlex prose too short")

        PassageDocument(
            id = "oa_${rotated.first().first.hashCode()}_${System.currentTimeMillis()}",
            title = rotated.first().first,
            subtitle = "${theme.shortLabel} Research • $finalWords words",
            source = PassageSource.RESEARCH,
            theme = theme,
            cleanedBody = finalBody,
            wordCount = finalWords,
            sourceUrl = rotated.first().third
        )
    }

    private fun reconstructAbstract(invertedIndex: JSONObject): String {
        val orderedWords = TreeMap<Int, String>()
        val keys = invertedIndex.keys()
        while (keys.hasNext()) {
            val word = keys.next()
            val positions = invertedIndex.optJSONArray(word) ?: continue
            for (p in 0 until positions.length()) {
                orderedWords[positions.optInt(p)] = word
            }
        }
        return orderedWords.values.joinToString(" ")
    }
}

class ArxivRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    private val defaultTopics = listOf(
        "cat:cs.AI",
        "cat:astro-ph.EP",
        "cat:q-bio.NC",
        "cat:physics.pop-ph",
        "cat:cs.CL"
    )

    suspend fun fetchResearchAbstract(
        query: String? = null,
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val searchQuery = if (query.isNullOrBlank()) {
            defaultTopics[attemptIndex.coerceAtLeast(0) % defaultTopics.size]
        } else {
            "all:${query.trim()}"
        }
        val startOffset = if (query.isNullOrBlank()) (attemptIndex * 3) % 18 else 0

        val url = "https://export.arxiv.org/api/query".toHttpUrl().newBuilder()
            .addQueryParameter("search_query", searchQuery)
            .addQueryParameter("start", startOffset.toString())
            .addQueryParameter("max_results", "10")
            .addQueryParameter("sortBy", "submittedDate")
            .addQueryParameter("sortOrder", "descending")
            .build()

        val req = Request.Builder().url(url).build()
        val xml = client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response")
        }

        val entries = parseAtomEntries(xml)
        val eligible = entries.filter { TextCleaner.countWords(it.abstractText) >= 130 }
            .ifEmpty { entries }
        if (eligible.isEmpty()) error("No arXiv abstracts found.")

        val start = attemptIndex.coerceAtLeast(0) % eligible.size
        val rotated = eligible.indices.map { idx -> eligible[(start + idx) % eligible.size] }
        val paragraphs = mutableListOf<String>()
        var words = 0
        for (entry in rotated) {
            val cleaned = TextCleaner.cleanArxivAbstract(entry.abstractText)
            val wc = TextCleaner.countWords(cleaned)
            if (wc >= 90) {
                paragraphs.add(cleaned)
                words += wc
                if (words >= safeMaxWords || (safeMaxWords <= 600 && words >= 180)) break
            }
        }

        val merged = TextCleaner.capToCompleteSentences(paragraphs.joinToString("\n\n"), safeMaxWords)
        val finalCount = TextCleaner.countWords(merged)
        if (finalCount < 110) error("No sufficiently long arXiv prose found.")

        val lead = rotated.first()
        PassageDocument(
            id = "arxiv_${lead.id.hashCode()}_${System.currentTimeMillis()}",
            title = lead.title,
            subtitle = "${lead.firstAuthor} • ${theme.shortLabel} • $finalCount words",
            source = PassageSource.RESEARCH,
            theme = theme,
            cleanedBody = merged,
            wordCount = finalCount,
            sourceUrl = lead.id.takeIf { it.startsWith("http") }
        )
    }

    private data class ArxivEntry(
        val id: String,
        val title: String,
        val firstAuthor: String,
        val abstractText: String
    )

    private fun parseAtomEntries(xml: String): List<ArxivEntry> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val entries = mutableListOf<ArxivEntry>()
        var inEntry = false
        var inAuthor = false
        var currentTag = ""
        var id = ""
        var title = ""
        var firstAuthor = ""
        var summary = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "entry") {
                        inEntry = true
                        id = ""
                        title = ""
                        firstAuthor = ""
                        summary = ""
                    } else if (inEntry && currentTag == "author") {
                        inAuthor = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inEntry) {
                        val text = parser.text ?: ""
                        when {
                            inAuthor && currentTag == "name" && firstAuthor.isBlank() -> {
                                firstAuthor = text.trim()
                            }
                            currentTag == "id" -> id += text
                            currentTag == "title" -> title += text
                            currentTag == "summary" -> summary += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "author") inAuthor = false
                    if (parser.name == "entry" && inEntry) {
                        inEntry = false
                        val cleanTitle = title.replace(Regex("""\s+"""), " ").trim()
                        val cleanSummary = summary.trim()
                        if (cleanTitle.isNotBlank() && cleanSummary.isNotBlank()) {
                            entries.add(
                                ArxivEntry(
                                    id = id.trim(),
                                    title = cleanTitle,
                                    firstAuthor = firstAuthor.ifBlank { "Research Paper" },
                                    abstractText = cleanSummary
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return entries
    }
}
