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

enum class RssTopicCategory(val label: String) {
    WORLD_NEWS("World News"),
    INDIA_ASIA_NEWS("India & Asia"),
    SPACE_SCIENCE("Space & Science"),
    TECH_AI("Tech & AI"),
    BIOLOGY_NATURE("Nature & Wildlife"),
    CLIMATE_EARTH("Earth & Climate"),
    ENERGY_SUSTAINABILITY("Energy & Renewables"),
    MEDICINE_HEALTH("Health & Medicine"),
    ECONOMICS_BUSINESS("Economy & Trade"),
    FINANCE_MARKETS("Finance & Markets"),
    EDUCATION_CAREER("Education & Career"),
    CULTURE_ARTS("Culture & Arts"),
    BOOKS_IDEAS("Books & Ideas"),
    ARCHAEOLOGY_HISTORY("History & Discovery"),
    FOOD_AGRICULTURE("Food & Agriculture"),
    LAW_POLICY("Law & Policy"),
    TRAVEL_CITIES("Travel & Cities"),
    GAMING_DIGITAL("Gaming & Digital"),
    SPORTS("Sports")
}

private data class RssFeedSpec(
    val outlet: String,
    val url: String
)

private data class ParsedFeedArticle(
    val title: String,
    val body: String,
    val link: String?,
    val outlet: String
)

/**
 * Keyless RSS / Atom daily news & topic-dispatch source.
 * Combines fresh dispatches cleanly into multi-paragraph prose when higher word budgets are requested.
 */
class RssNewsRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    private val feedsByCategory: Map<RssTopicCategory, List<RssFeedSpec>> = mapOf(
        RssTopicCategory.WORLD_NEWS to listOf(
            RssFeedSpec("The Guardian", "https://www.theguardian.com/world/rss"),
            RssFeedSpec("NPR News", "https://feeds.npr.org/1001/rss.xml"),
            RssFeedSpec("BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
            RssFeedSpec("UN News", "https://news.un.org/feed/subscribe/en/news/all/rss.xml")
        ),
        RssTopicCategory.INDIA_ASIA_NEWS to listOf(
            RssFeedSpec("BBC Asia", "https://feeds.bbci.co.uk/news/world/asia/rss.xml"),
            RssFeedSpec("The Guardian India", "https://www.theguardian.com/world/india/rss"),
            RssFeedSpec("BBC India", "https://feeds.bbci.co.uk/news/world/asia/india/rss.xml"),
            RssFeedSpec("The Guardian Asia", "https://www.theguardian.com/world/asia-pacific/rss")
        ),
        RssTopicCategory.SPACE_SCIENCE to listOf(
            RssFeedSpec("ScienceDaily Space", "https://www.sciencedaily.com/rss/space_time.xml"),
            RssFeedSpec("NASA News", "https://www.nasa.gov/news-release/feed/"),
            RssFeedSpec("Phys.org Physics", "https://phys.org/rss-feed/physics-news/"),
            RssFeedSpec("The Guardian Science", "https://www.theguardian.com/science/rss")
        ),
        RssTopicCategory.TECH_AI to listOf(
            RssFeedSpec("The Guardian Tech", "https://www.theguardian.com/uk/technology/rss"),
            RssFeedSpec("Ars Technica", "https://feeds.arstechnica.com/arstechnica/technology-lab"),
            RssFeedSpec("MIT News AI", "https://news.mit.edu/topic/mitartificial-intelligence2-rss.xml"),
            RssFeedSpec("ScienceDaily CS", "https://www.sciencedaily.com/rss/computers_math/computer_science.xml"),
            RssFeedSpec("BBC Tech", "https://feeds.bbci.co.uk/news/technology/rss.xml")
        ),
        RssTopicCategory.BIOLOGY_NATURE to listOf(
            RssFeedSpec("ScienceDaily Nature", "https://www.sciencedaily.com/rss/plants_animals.xml"),
            RssFeedSpec("Mongabay", "https://news.mongabay.com/feed/"),
            RssFeedSpec("The Guardian Environment", "https://www.theguardian.com/environment/rss"),
            RssFeedSpec("ScienceDaily Top", "https://www.sciencedaily.com/rss/top/science.xml")
        ),
        RssTopicCategory.CLIMATE_EARTH to listOf(
            RssFeedSpec("The Guardian Climate", "https://www.theguardian.com/environment/climate-crisis/rss"),
            RssFeedSpec("ScienceDaily Earth", "https://www.sciencedaily.com/rss/earth_climate.xml"),
            RssFeedSpec("BBC Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml")
        ),
        RssTopicCategory.ENERGY_SUSTAINABILITY to listOf(
            RssFeedSpec("The Guardian Energy", "https://www.theguardian.com/environment/energy/rss"),
            RssFeedSpec("ScienceDaily Energy", "https://www.sciencedaily.com/rss/matter_energy/energy_technology.xml"),
            RssFeedSpec("Mongabay Forests", "https://news.mongabay.com/feed/")
        ),
        RssTopicCategory.MEDICINE_HEALTH to listOf(
            RssFeedSpec("ScienceDaily Health", "https://www.sciencedaily.com/rss/health_medicine.xml"),
            RssFeedSpec("ScienceDaily Brain", "https://www.sciencedaily.com/rss/mind_brain.xml"),
            RssFeedSpec("NPR Health", "https://feeds.npr.org/1128/rss.xml"),
            RssFeedSpec("BBC Health", "https://feeds.bbci.co.uk/news/health/rss.xml")
        ),
        RssTopicCategory.ECONOMICS_BUSINESS to listOf(
            RssFeedSpec("The Guardian Business", "https://www.theguardian.com/uk/business/rss"),
            RssFeedSpec("NPR Economy", "https://feeds.npr.org/1017/rss.xml"),
            RssFeedSpec("BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml")
        ),
        RssTopicCategory.FINANCE_MARKETS to listOf(
            RssFeedSpec("The Guardian Economics", "https://www.theguardian.com/business/economics/rss"),
            RssFeedSpec("BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml"),
            RssFeedSpec("NPR Business", "https://feeds.npr.org/1006/rss.xml")
        ),
        RssTopicCategory.EDUCATION_CAREER to listOf(
            RssFeedSpec("The Guardian Education", "https://www.theguardian.com/education/rss"),
            RssFeedSpec("NPR Education", "https://feeds.npr.org/1013/rss.xml"),
            RssFeedSpec("BBC Education", "https://feeds.bbci.co.uk/news/education/rss.xml")
        ),
        RssTopicCategory.CULTURE_ARTS to listOf(
            RssFeedSpec("The Guardian Culture", "https://www.theguardian.com/culture/rss"),
            RssFeedSpec("NPR Arts", "https://feeds.npr.org/1008/rss.xml"),
            RssFeedSpec("BBC Arts", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml")
        ),
        RssTopicCategory.BOOKS_IDEAS to listOf(
            RssFeedSpec("The Guardian Books", "https://www.theguardian.com/books/rss"),
            RssFeedSpec("NPR Books", "https://feeds.npr.org/1032/rss.xml"),
            RssFeedSpec("Smithsonian Mag", "https://www.smithsonianmag.com/rss/latest_articles/")
        ),
        RssTopicCategory.ARCHAEOLOGY_HISTORY to listOf(
            RssFeedSpec("ScienceDaily Ruins", "https://www.sciencedaily.com/rss/fossils_ruins/ancient_civilizations.xml"),
            RssFeedSpec("Smithsonian History", "https://www.smithsonianmag.com/rss/history/"),
            RssFeedSpec("The Guardian Science", "https://www.theguardian.com/science/rss")
        ),
        RssTopicCategory.FOOD_AGRICULTURE to listOf(
            RssFeedSpec("The Guardian Food", "https://www.theguardian.com/food/rss"),
            RssFeedSpec("NPR Food", "https://feeds.npr.org/1053/rss.xml"),
            RssFeedSpec("Mongabay Dispatch", "https://news.mongabay.com/feed/")
        ),
        RssTopicCategory.LAW_POLICY to listOf(
            RssFeedSpec("The Guardian Law", "https://www.theguardian.com/law/rss"),
            RssFeedSpec("NPR Politics", "https://feeds.npr.org/1014/rss.xml"),
            RssFeedSpec("UN News", "https://news.un.org/feed/subscribe/en/news/all/rss.xml")
        ),
        RssTopicCategory.TRAVEL_CITIES to listOf(
            RssFeedSpec("The Guardian Cities", "https://www.theguardian.com/cities/rss"),
            RssFeedSpec("The Guardian Travel", "https://www.theguardian.com/travel/rss"),
            RssFeedSpec("Smithsonian Travel", "https://www.smithsonianmag.com/rss/travel/")
        ),
        RssTopicCategory.GAMING_DIGITAL to listOf(
            RssFeedSpec("The Guardian Games", "https://www.theguardian.com/games/rss"),
            RssFeedSpec("Ars Technica Gaming", "https://feeds.arstechnica.com/arstechnica/gaming"),
            RssFeedSpec("Ars Technica Tech", "https://feeds.arstechnica.com/arstechnica/technology-lab")
        ),
        RssTopicCategory.SPORTS to listOf(
            RssFeedSpec("The Guardian Sport", "https://www.theguardian.com/sport/rss"),
            RssFeedSpec("BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml")
        )
    )

    fun configuredFeeds(category: RssTopicCategory): List<String> =
        feedsByCategory[category].orEmpty().map { it.url }

    suspend fun fetchCategoryNews(
        category: RssTopicCategory,
        theme: PassageTheme,
        maxWords: Int = 1_400,
        attemptIndex: Int = 0,
        excludeDocumentIds: Set<String> = emptySet()
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val specs = feedsByCategory[category].orEmpty()
        if (specs.isEmpty()) error("No RSS feeds configured for $category")

        val collectedRaw = mutableListOf<RawNewsClusterItem>()
        val seenKeys = HashSet<String>()

        // Scan every configured feed in the category so multi-source matching and rich single articles are found
        for (spec in specs) {
            val xml = runCatching { executeGet(spec.url) }.getOrNull() ?: continue
            val parsed = runCatching { parseFeedXml(xml, spec.outlet) }.getOrNull().orEmpty()
            for (article in parsed) {
                val key = "${spec.outlet.lowercase()}:${article.title.lowercase()}"
                if (key !in seenKeys && TextCleaner.countWords(article.body) >= 35) {
                    seenKeys.add(key)
                    collectedRaw.add(
                        RawNewsClusterItem(
                            title = article.title,
                            body = article.body,
                            link = article.link,
                            outlet = article.outlet
                        )
                    )
                }
            }
        }

        if (collectedRaw.isEmpty()) {
            error("No readable RSS news items returned for $category")
        }

        val stories = NewsStoryClusterer.clusterStories(collectedRaw, maxWords = safeMaxWords)
        if (stories.isEmpty()) {
            error("No standalone or matched RSS news stories met minimum length for $category")
        }

        val unseenStories = if (excludeDocumentIds.isNotEmpty()) {
            stories.filter { story ->
                val storyDocId = "rss_${category.name.lowercase()}_${story.idKey}"
                storyDocId !in excludeDocumentIds
            }.ifEmpty { stories }
        } else {
            stories
        }

        val picked = unseenStories[attemptIndex.coerceAtLeast(0) % unseenStories.size]
        val finalDocId = "rss_${category.name.lowercase()}_${picked.idKey}"
        val remainingBudget = safeMaxWords - picked.wordCount
        if (remainingBudget < 90 || stories.size <= 1) {
            val outletSummary = picked.outlets.joinToString(" & ")
            val kindLabel = if (picked.outlets.size > 1) "${picked.outlets.size} Sources" else category.label
            return@withContext PassageDocument(
                id = finalDocId,
                title = picked.title,
                subtitle = "$outletSummary • $kindLabel • ${picked.wordCount} words",
                source = PassageSource.NEWS,
                theme = theme,
                cleanedBody = picked.body,
                wordCount = picked.wordCount,
                sourceUrl = picked.link
            )
        }

        // News Digest mode: combine additional stories from the same beat cleanly with clear dividers
        val bodyBuilder = StringBuilder(picked.body.trim())
        val usedOutlets = LinkedHashSet<String>().apply { addAll(picked.outlets) }
        val usedIds = HashSet<String>().apply { add(picked.idKey) }
        var totalWords = picked.wordCount
        var usedCount = 1

        val orderedExtras = buildList {
            for (story in unseenStories) {
                if (story.idKey !in usedIds) add(story)
            }
            for (story in stories) {
                if (story.idKey !in usedIds && none { it.idKey == story.idKey }) add(story)
            }
        }

        for (extra in orderedExtras) {
            val budgetLeft = safeMaxWords - totalWords
            if (budgetLeft < 90) break
            val extraTitle = extra.title.trim()
            val titleWords = TextCleaner.countWords(extraTitle)
            if (budgetLeft - titleWords < 60) continue
            val trimmedExtra = TextCleaner.capToCompleteSentences(extra.body.trim(), maxWords = budgetLeft - titleWords)
            val extraWords = TextCleaner.countWords(trimmedExtra)
            if (extraWords < 60 || trimmedExtra.isBlank()) continue
            bodyBuilder.append("\n\n———\n\n")
            if (extraTitle.isNotBlank()) {
                bodyBuilder.append(extraTitle).append("\n\n")
            }
            bodyBuilder.append(trimmedExtra)
            usedIds.add(extra.idKey)
            usedOutlets.addAll(extra.outlets)
            totalWords += titleWords + extraWords
            usedCount += 1
        }

        val finalBody = bodyBuilder.toString().trim()
        val finalWords = TextCleaner.countWords(finalBody)
        val outletSummary = usedOutlets.take(3).joinToString(" & ")
        val subtitle = if (usedCount > 1) {
            "$outletSummary • Digest ($usedCount stories) • $finalWords words"
        } else {
            val kindLabel = if (picked.outlets.size > 1) "${picked.outlets.size} Sources" else category.label
            "$outletSummary • $kindLabel • $finalWords words"
        }

        return@withContext PassageDocument(
            id = finalDocId,
            title = picked.title,
            subtitle = subtitle,
            source = PassageSource.NEWS,
            theme = theme,
            cleanedBody = finalBody,
            wordCount = finalWords,
            sourceUrl = picked.link
        )
    }

    private fun parseFeedXml(xml: String, outlet: String): List<ParsedFeedArticle> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val results = mutableListOf<ParsedFeedArticle>()
        var inItem = false
        var currentTag = ""
        var title = ""
        var description = ""
        var encodedContent = ""
        var summary = ""
        var link = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase()
                    if (currentTag == "item" || currentTag == "entry") {
                        inItem = true
                        title = ""
                        description = ""
                        encodedContent = ""
                        summary = ""
                        link = ""
                    } else if (inItem && currentTag == "link") {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank() && link.isBlank()) {
                            link = href.trim()
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inItem) {
                        val text = parser.text ?: ""
                        when (currentTag) {
                            "title" -> title += text
                            "description" -> description += text
                            "content:encoded", "encoded", "content" -> encodedContent += text
                            "summary" -> summary += text
                            "link" -> if (link.isBlank()) link += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val endTag = parser.name.lowercase()
                    if ((endTag == "item" || endTag == "entry") && inItem) {
                        inItem = false
                        val rawBestBody = listOf(encodedContent, description, summary)
                            .maxByOrNull { it.length }
                            .orEmpty()
                        val cleanedTitle = TextCleaner.stripHtmlToPlainText(title)
                            .replace(Regex("""\s+"""), " ")
                            .trim()
                        val cleanedBody = TextCleaner.cleanNewsSummaryOrArticle(rawBestBody, maxWords = 2_400)
                        if (cleanedTitle.isNotBlank() && cleanedBody.isNotBlank()) {
                            results.add(
                                ParsedFeedArticle(
                                    title = cleanedTitle,
                                    body = cleanedBody,
                                    link = link.trim().takeIf { it.startsWith("http") },
                                    outlet = outlet
                                )
                            )
                        }
                        if (results.size >= 16) return results
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun executeGet(url: String): String {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body?.string() ?: error("Empty RSS response")
        }
    }
}

/**
 * Keyless Spaceflight News API v4 (daily aerospace, astronomy, rocket & satellite journalism).
 */
class SpaceflightNewsSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchLatestDispatches(
        query: String? = null,
        theme: PassageTheme = PassageTheme.ASTRONOMY,
        maxWords: Int = 1_200,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val urlBuilder = "https://api.spaceflightnewsapi.net/v4/articles/".toHttpUrl().newBuilder()
            .addQueryParameter("limit", "14")
        if (!query.isNullOrBlank()) {
            urlBuilder.addQueryParameter("search", query.trim())
        }

        val req = Request.Builder().url(urlBuilder.build()).build()
        val jsonRaw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty Spaceflight News response")
        }

        val results = JSONObject(jsonRaw).optJSONArray("results") ?: error("No spaceflight articles")
        if (results.length() == 0) error("Empty spaceflight articles array")

        val items = mutableListOf<Triple<String, String, String?>>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val summary = TextCleaner.cleanNewsSummaryOrArticle(obj.optString("summary"), maxWords = 600)
            val link = obj.optString("url").takeIf { it.startsWith("http") }
            if (title.isNotBlank() && TextCleaner.countWords(summary) >= 25) {
                items.add(Triple(title, summary, link))
            }
        }
        if (items.isEmpty()) error("No readable spaceflight summaries")

        val startIdx = attemptIndex.coerceAtLeast(0) % items.size
        val rotated = items.indices.map { idx -> items[(startIdx + idx) % items.size] }
        val paragraphs = mutableListOf<String>()
        var words = 0
        for ((_, summary, _) in rotated) {
            paragraphs.add(summary)
            words += TextCleaner.countWords(summary)
            if (words >= safeMaxWords || (safeMaxWords <= 400 && words >= 180)) break
        }
        val combined = TextCleaner.capToCompleteSentences(paragraphs.joinToString("\n\n"), safeMaxWords)
        val finalCount = TextCleaner.countWords(combined)
        if (finalCount < 110) error("Spaceflight dispatch too short")

        PassageDocument(
            id = "spaceflight_${System.currentTimeMillis()}",
            title = rotated.first().first,
            subtitle = "Spaceflight News • $finalCount words",
            source = PassageSource.NEWS,
            theme = theme,
            cleanedBody = combined,
            wordCount = finalCount,
            sourceUrl = rotated.first().third
        )
    }
}

/**
 * Keyless EuropePMC Open-Access biomedical & life-sciences research abstracts.
 */
class EuropePmcRemoteSource(
    private val client: OkHttpClient = NetworkClient.okHttpClient
) {
    suspend fun fetchOpenAccessAbstract(
        topic: String,
        theme: PassageTheme,
        maxWords: Int = 1_200,
        attemptIndex: Int = 0
    ): PassageDocument = withContext(Dispatchers.IO) {
        val safeMaxWords = maxWords.coerceIn(250, 5_000)
        val url = "https://www.ebi.ac.uk/europepmc/webservices/rest/search".toHttpUrl().newBuilder()
            .addQueryParameter("query", "${topic.trim()} AND OPEN_ACCESS:y AND HAS_ABSTRACT:y")
            .addQueryParameter("resultType", "core")
            .addQueryParameter("format", "json")
            .addQueryParameter("pageSize", "10")
            .build()

        val req = Request.Builder().url(url).build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("Empty EuropePMC response")
        }

        val resultList = JSONObject(raw)
            .optJSONObject("resultList")
            ?.optJSONArray("result")
            ?: error("No EuropePMC results")

        val candidates = mutableListOf<Triple<String, String, String?>>()
        for (i in 0 until resultList.length()) {
            val item = resultList.optJSONObject(i) ?: continue
            val title = TextCleaner.stripHtmlToPlainText(item.optString("title"))
            val abstractText = TextCleaner.cleanNewsSummaryOrArticle(item.optString("abstractText"), maxWords = 900)
            val pmcid = item.optString("pmcid").takeIf { it.isNotBlank() }
            val link = pmcid?.let { "https://europepmc.org/article/PMC/$it" }
            if (title.isNotBlank() && TextCleaner.countWords(abstractText) >= 120) {
                candidates.add(Triple(title, abstractText, link))
            }
        }
        if (candidates.isEmpty()) error("No suitable EuropePMC abstracts")

        val start = attemptIndex.coerceAtLeast(0) % candidates.size
        val picked = candidates[start]
        val body = TextCleaner.capToCompleteSentences(picked.second, safeMaxWords)
        val wc = TextCleaner.countWords(body)
        PassageDocument(
            id = "epmc_${picked.first.hashCode()}_${System.currentTimeMillis()}",
            title = picked.first,
            subtitle = "${theme.shortLabel} Open Research • $wc words",
            source = PassageSource.RESEARCH,
            theme = theme,
            cleanedBody = body,
            wordCount = wc,
            sourceUrl = picked.third
        )
    }
}
