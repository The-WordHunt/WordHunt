package com.example.data.remote

import com.example.domain.engine.TextCleaner
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.TreeMap
import java.util.concurrent.TimeUnit

object NetworkClient {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "WordHuntAndroid/1.0 (https://github.com/chaptain-chamerica/WordHunt)")
                    .header("Accept", "application/json, text/plain, application/xml")
                    .build()
                chain.proceed(req)
            }
            .build()
    }
}

class WikiRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchRandomPassage(
        isNews: Boolean = false,
        simpleEnglish: Boolean = false,
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400
    ): PassageDocument = withContext(Dispatchers.IO) {
        val host = when {
            isNews -> "en.wikinews.org"
            simpleEnglish -> "simple.wikipedia.org"
            else -> "en.wikipedia.org"
        }
        val sourceType = if (isNews) PassageSource.NEWS else PassageSource.WIKIPEDIA
        val subtitlePrefix = if (isNews) "Current Dispatch" else theme.shortLabel

        repeat(3) {
            val url = "https://$host/w/api.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "query")
                .addQueryParameter("generator", "random")
                .addQueryParameter("grnnamespace", "0")
                .addQueryParameter("grnlimit", "8")
                .addQueryParameter("prop", "extracts|info")
                .addQueryParameter("explaintext", "1")
                .addQueryParameter("exsectionformat", "plain")
                .addQueryParameter("inprop", "url")
                .addQueryParameter("format", "json")
                .build()

            val body = executeGet(url.toString())
            val candidate = parseMediaWikiPages(body, sourceType, theme, subtitlePrefix, maxWords)
            if (candidate != null) return@withContext candidate
        }
        error("No sufficiently long ${sourceType.label} passage returned.")
    }

    suspend fun searchTopicPassage(
        query: String,
        isNews: Boolean = false,
        simpleEnglish: Boolean = false,
        theme: PassageTheme = PassageTheme.MIXED,
        maxWords: Int = 1_400
    ): PassageDocument = withContext(Dispatchers.IO) {
        val host = when {
            isNews -> "en.wikinews.org"
            simpleEnglish -> "simple.wikipedia.org"
            else -> "en.wikipedia.org"
        }
        val sourceType = if (isNews) PassageSource.NEWS else PassageSource.WIKIPEDIA

        val url = "https://$host/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("generator", "search")
            .addQueryParameter("gsrsearch", query.trim())
            .addQueryParameter("gsrlimit", "8")
            .addQueryParameter("prop", "extracts|info")
            .addQueryParameter("explaintext", "1")
            .addQueryParameter("exsectionformat", "plain")
            .addQueryParameter("inprop", "url")
            .addQueryParameter("format", "json")
            .build()

        val body = executeGet(url.toString())
        parseMediaWikiPages(body, sourceType, theme, theme.shortLabel, maxWords)
            ?: error("Could not find a passage for \"$query\".")
    }

    private fun parseMediaWikiPages(
        jsonRaw: String,
        sourceType: PassageSource,
        theme: PassageTheme,
        subtitlePrefix: String,
        maxWords: Int
    ): PassageDocument? {
        val root = JSONObject(jsonRaw)
        val queryObj = root.optJSONObject("query") ?: return null
        val pagesObj = queryObj.optJSONObject("pages") ?: return null

        val safeMaxWords = maxWords.coerceIn(300, 5_000)
        val keys = pagesObj.keys()
        val candidates = mutableListOf<PassageDocument>()
        while (keys.hasNext()) {
            val key = keys.next()
            val page = pagesObj.optJSONObject(key) ?: continue
            val title = page.optString("title").trim()
            val extract = page.optString("extract").trim()
            val fullUrl = page.optString("fullurl").takeIf { it.isNotBlank() }
            if (title.isBlank() || extract.isBlank()) continue

            val cleaned = TextCleaner.cleanWikiExtract(extract, maxWords = safeMaxWords)
            val wordCount = TextCleaner.countWords(cleaned)
            if (wordCount >= 220) {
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
        val minPreferred = (safeMaxWords * 0.6f).toInt().coerceAtMost(900)
        val substantial = candidates.filter { it.wordCount >= minPreferred }
        val pool = if (substantial.isNotEmpty()) substantial else candidates
        return pool.sortedByDescending { it.wordCount }.take(3).randomOrNull()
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
        for (idx in indices.take(5)) {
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
        theme: PassageTheme
    ): PassageDocument = withContext(Dispatchers.IO) {
        val url = "https://api.openalex.org/works".toHttpUrl().newBuilder()
            .addQueryParameter("search", topic)
            .addQueryParameter("filter", "is_oa:true,has_abstract:true,language:en")
            .addQueryParameter("per-page", "10")
            .build()

        val req = Request.Builder().url(url).build()
        val jsonRaw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty OpenAlex response")
        }

        val root = JSONObject(jsonRaw)
        val results = root.optJSONArray("results") ?: error("No OpenAlex results")
        val indices = (0 until results.length()).shuffled()

        for (i in indices) {
            val work = results.optJSONObject(i) ?: continue
            val title = work.optString("title").trim()
            val inverted = work.optJSONObject("abstract_inverted_index") ?: continue
            val reconstructed = reconstructAbstract(inverted)
            val cleaned = TextCleaner.cleanArxivAbstract(reconstructed)
            val wordCount = TextCleaner.countWords(cleaned)
            if (title.isNotBlank() && wordCount in 180..620) {
                return@withContext PassageDocument(
                    id = "oa_${work.optString("id").hashCode()}_${System.currentTimeMillis()}",
                    title = title,
                    subtitle = "${theme.shortLabel} Research • $wordCount words",
                    source = PassageSource.RESEARCH,
                    theme = theme,
                    cleanedBody = cleaned,
                    wordCount = wordCount,
                    sourceUrl = work.optString("id").takeIf { it.startsWith("http") }
                )
            }
        }
        error("No suitable OpenAlex abstract found.")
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
        theme: PassageTheme = PassageTheme.MIXED
    ): PassageDocument = withContext(Dispatchers.IO) {
        val searchQuery = if (query.isNullOrBlank()) {
            defaultTopics.random()
        } else {
            "all:${query.trim()}"
        }
        val startOffset = if (query.isNullOrBlank()) (0..15).random() else 0

        val url = "https://export.arxiv.org/api/query".toHttpUrl().newBuilder()
            .addQueryParameter("search_query", searchQuery)
            .addQueryParameter("start", startOffset.toString())
            .addQueryParameter("max_results", "8")
            .addQueryParameter("sortBy", "submittedDate")
            .addQueryParameter("sortOrder", "descending")
            .build()

        val req = Request.Builder().url(url).build()
        val xml = client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response")
        }

        val entries = parseAtomEntries(xml)
        val eligible = entries.filter { TextCleaner.countWords(it.abstractText) >= 180 }
        val chosen = eligible.randomOrNull() ?: entries.maxByOrNull { TextCleaner.countWords(it.abstractText) }
            ?: error("No arXiv abstracts found.")

        val cleaned = TextCleaner.cleanArxivAbstract(chosen.abstractText)
        val wordCount = TextCleaner.countWords(cleaned)
        PassageDocument(
            id = "arxiv_${chosen.id.hashCode()}_${System.currentTimeMillis()}",
            title = chosen.title,
            subtitle = "${chosen.firstAuthor} • ${theme.shortLabel}",
            source = PassageSource.RESEARCH,
            theme = theme,
            cleanedBody = cleaned,
            wordCount = wordCount,
            sourceUrl = chosen.id.takeIf { it.startsWith("http") }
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
