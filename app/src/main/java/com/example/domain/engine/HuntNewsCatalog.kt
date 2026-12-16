package com.example.domain.engine

import com.example.data.remote.RssTopicCategory
import com.example.domain.model.PassageTheme

data class HuntNewsTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val rssCategory: RssTopicCategory,
    val fallbackTheme: PassageTheme,
    val fallbackKeywords: List<String>,
    val colorSlot: Int = 1, // 0=Blue, 1=Red, 2=Yellow, 3=Green
    val feedOffset: Int = 0,
    val preferSpaceflightApi: Boolean = false
)

object HuntNewsCatalog {

    val all: List<HuntNewsTopic> = listOf(
        HuntNewsTopic(
            id = "news_top_headlines",
            title = "Top Headlines",
            subtitle = "Breaking world stories & major dispatches",
            category = "Breaking & Global",
            rssCategory = RssTopicCategory.WORLD_NEWS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("international affairs", "global summit", "public policy"),
            colorSlot = 1,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_world_affairs",
            title = "World Affairs",
            subtitle = "Diplomacy, global treaties & international news",
            category = "Breaking & Global",
            rssCategory = RssTopicCategory.WORLD_NEWS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("diplomacy", "united nations", "global governance"),
            colorSlot = 0,
            feedOffset = 1
        ),
        HuntNewsTopic(
            id = "news_tech_ai",
            title = "Tech & AI News",
            subtitle = "Artificial intelligence, chips, apps & cyber",
            category = "Tech, Science & Space",
            rssCategory = RssTopicCategory.TECH_AI,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("artificial intelligence", "computing", "cybersecurity"),
            colorSlot = 0,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_space_missions",
            title = "Space & Missions",
            subtitle = "Launches, NASA telescopes & planetary probes",
            category = "Tech, Science & Space",
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            fallbackTheme = PassageTheme.ASTRONOMY,
            fallbackKeywords = listOf("space exploration", "james webb telescope", "mars rover"),
            colorSlot = 1,
            feedOffset = 1,
            preferSpaceflightApi = true
        ),
        HuntNewsTopic(
            id = "news_science_discoveries",
            title = "Science Discoveries",
            subtitle = "Physics labs, materials & new research",
            category = "Tech, Science & Space",
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            fallbackTheme = PassageTheme.ASTRONOMY,
            fallbackKeywords = listOf("scientific discovery", "particle physics", "optics"),
            colorSlot = 3,
            feedOffset = 2
        ),
        HuntNewsTopic(
            id = "news_business_economy",
            title = "Business & Economy",
            subtitle = "Markets, central banks, trade & industry",
            category = "Economy & Society",
            rssCategory = RssTopicCategory.ECONOMICS_BUSINESS,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("global trade", "macroeconomics", "central banking"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_health_medicine",
            title = "Health & Medicine",
            subtitle = "Clinical trials, public health & neuroscience",
            category = "Health, Earth & Climate",
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("public health", "medical research", "immunology"),
            colorSlot = 1,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_climate_energy",
            title = "Climate & Energy",
            subtitle = "Weather extremes, renewables & earth reports",
            category = "Health, Earth & Climate",
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("climate science", "renewable energy", "meteorology"),
            colorSlot = 3,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_nature_wildlife",
            title = "Nature & Wildlife",
            subtitle = "Oceans, biodiversity, forests & conservation",
            category = "Health, Earth & Climate",
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("wildlife conservation", "marine ecology", "biodiversity"),
            colorSlot = 3,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_culture_arts",
            title = "Culture, Film & Music",
            subtitle = "Cinema, books, exhibitions & music news",
            category = "Culture, History & Sport",
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            fallbackTheme = PassageTheme.LITERATURE,
            fallbackKeywords = listOf("cinema", "contemporary art", "music festival"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_archaeology_finds",
            title = "Archaeology & Finds",
            subtitle = "New excavations, fossils & ancient discoveries",
            category = "Culture, History & Sport",
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("archaeology", "fossil discovery", "ancient ruins"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_sports_world",
            title = "Sports & Tournaments",
            subtitle = "Global championships, matches & athletics",
            category = "Culture, History & Sport",
            rssCategory = RssTopicCategory.SPORTS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("olympic games", "world championship", "athletics"),
            colorSlot = 0,
            feedOffset = 0
        )
    )

    fun byId(id: String): HuntNewsTopic = all.firstOrNull { it.id == id } ?: all.first()
}
