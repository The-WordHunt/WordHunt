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
        // Breaking & Global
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
            id = "news_global_summits",
            title = "Global Summits & UN",
            subtitle = "Humanitarian aid, accords & multilateral talks",
            category = "Breaking & Global",
            rssCategory = RssTopicCategory.WORLD_NEWS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("united nations", "international treaty", "humanitarian relief"),
            colorSlot = 2,
            feedOffset = 3
        ),

        // India & Asia
        HuntNewsTopic(
            id = "news_india_dispatches",
            title = "India Dispatches",
            subtitle = "Policy, cities, science & heritage across India",
            category = "India & Asia",
            rssCategory = RssTopicCategory.INDIA_ASIA_NEWS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("india economy", "isro space mission", "new delhi"),
            colorSlot = 2,
            feedOffset = 1
        ),
        HuntNewsTopic(
            id = "news_asia_pacific",
            title = "Asia-Pacific Desk",
            subtitle = "Trade corridors, tech hubs & regional updates",
            category = "India & Asia",
            rssCategory = RssTopicCategory.INDIA_ASIA_NEWS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("asia pacific", "maritime trade", "east asia"),
            colorSlot = 0,
            feedOffset = 0
        ),

        // Tech, AI & Cyber
        HuntNewsTopic(
            id = "news_tech_ai",
            title = "Tech & AI News",
            subtitle = "Artificial intelligence, models & labs",
            category = "Tech, AI & Cyber",
            rssCategory = RssTopicCategory.TECH_AI,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("artificial intelligence", "computing", "neural network"),
            colorSlot = 0,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_cyber_hardware",
            title = "Chips, Cloud & Cyber",
            subtitle = "Semiconductors, privacy & security breaches",
            category = "Tech, AI & Cyber",
            rssCategory = RssTopicCategory.TECH_AI,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("cybersecurity", "semiconductor", "cryptography"),
            colorSlot = 1,
            feedOffset = 1
        ),
        HuntNewsTopic(
            id = "news_digital_culture",
            title = "Software & Web",
            subtitle = "Open source, mobile ecosystems & internet craft",
            category = "Tech, AI & Cyber",
            rssCategory = RssTopicCategory.TECH_AI,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("open source software", "computer science", "internet history"),
            colorSlot = 3,
            feedOffset = 3
        ),

        // Space & Physics
        HuntNewsTopic(
            id = "news_space_missions",
            title = "Space & Missions",
            subtitle = "Launches, NASA telescopes & planetary probes",
            category = "Space & Physics",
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
            subtitle = "Breakthrough studies & frontier experiments",
            category = "Space & Physics",
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            fallbackTheme = PassageTheme.ASTRONOMY,
            fallbackKeywords = listOf("scientific discovery", "exoplanet", "laboratory research"),
            colorSlot = 3,
            feedOffset = 3
        ),
        HuntNewsTopic(
            id = "news_physics_materials",
            title = "Physics & Materials",
            subtitle = "Particle labs, photonics & superconductivity",
            category = "Space & Physics",
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            fallbackTheme = PassageTheme.ASTRONOMY,
            fallbackKeywords = listOf("particle physics", "optics", "superconductor"),
            colorSlot = 0,
            feedOffset = 2
        ),

        // Business, Markets & Careers
        HuntNewsTopic(
            id = "news_business_economy",
            title = "Business & Economy",
            subtitle = "Global trade, supply chains & industry shifts",
            category = "Business, Markets & Careers",
            rssCategory = RssTopicCategory.ECONOMICS_BUSINESS,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("global trade", "macroeconomics", "industrial policy"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_markets_finance",
            title = "Markets & Finance",
            subtitle = "Central banks, inflation & currency trends",
            category = "Business, Markets & Careers",
            rssCategory = RssTopicCategory.FINANCE_MARKETS,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("central banking", "financial market", "monetary policy"),
            colorSlot = 0,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_education_careers",
            title = "Education & Careers",
            subtitle = "Universities, research fellowships & skills",
            category = "Business, Markets & Careers",
            rssCategory = RssTopicCategory.EDUCATION_CAREER,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("higher education", "literacy", "university research"),
            colorSlot = 3,
            feedOffset = 0
        ),

        // Health, Earth & Energy
        HuntNewsTopic(
            id = "news_health_medicine",
            title = "Health & Medicine",
            subtitle = "Clinical trials, vaccines & public health",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("public health", "medical research", "immunology"),
            colorSlot = 1,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_brain_wellness",
            title = "Brain & Neuroscience",
            subtitle = "Sleep, memory studies & mental health reports",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("neuroscience", "memory consolidation", "circadian rhythm"),
            colorSlot = 0,
            feedOffset = 1
        ),
        HuntNewsTopic(
            id = "news_climate_energy",
            title = "Climate & Weather",
            subtitle = "Storms, oceans, glaciers & climate reports",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("climate science", "meteorology", "glacial melt"),
            colorSlot = 3,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_clean_energy",
            title = "Clean Energy & Grids",
            subtitle = "Solar, battery storage, fusion & power grids",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.ENERGY_SUSTAINABILITY,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("renewable energy", "battery storage", "solar power"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_nature_wildlife",
            title = "Nature & Wildlife",
            subtitle = "Forests, oceans, biodiversity & conservation",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("wildlife conservation", "marine ecology", "biodiversity"),
            colorSlot = 3,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_food_harvest",
            title = "Food & Agriculture",
            subtitle = "Crops, soil science & global food systems",
            category = "Health, Earth & Energy",
            rssCategory = RssTopicCategory.FOOD_AGRICULTURE,
            fallbackTheme = PassageTheme.BIOLOGY,
            fallbackKeywords = listOf("agronomy", "fermentation", "crop diversity"),
            colorSlot = 2,
            feedOffset = 0
        ),

        // Culture, Cinema & Books
        HuntNewsTopic(
            id = "news_culture_arts",
            title = "Culture, Film & Music",
            subtitle = "Cinema, exhibitions, stage & music news",
            category = "Culture, Cinema & Books",
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            fallbackTheme = PassageTheme.LITERATURE,
            fallbackKeywords = listOf("cinema", "contemporary art", "music festival"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_books_ideas",
            title = "Books & Literary Essays",
            subtitle = "Author interviews, reviews & publishing news",
            category = "Culture, Cinema & Books",
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            fallbackTheme = PassageTheme.LITERATURE,
            fallbackKeywords = listOf("literary criticism", "publishing history", "novel"),
            colorSlot = 1,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_travel_cities",
            title = "Cities, Transit & Travel",
            subtitle = "Urban design, rail corridors & architecture",
            category = "Culture, Cinema & Books",
            rssCategory = RssTopicCategory.TRAVEL_CITIES,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("urban planning", "high speed rail", "historic architecture"),
            colorSlot = 0,
            feedOffset = 0
        ),

        // History, Law & Society
        HuntNewsTopic(
            id = "news_archaeology_finds",
            title = "Archaeology & Finds",
            subtitle = "New excavations, fossils & ancient discoveries",
            category = "History, Law & Society",
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("archaeology", "fossil discovery", "ancient ruins"),
            colorSlot = 2,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_law_policy",
            title = "Law, Courts & Policy",
            subtitle = "Constitutions, digital rights & civic rulings",
            category = "History, Law & Society",
            rssCategory = RssTopicCategory.LAW_POLICY,
            fallbackTheme = PassageTheme.HISTORY,
            fallbackKeywords = listOf("constitutional law", "international court", "civic governance"),
            colorSlot = 1,
            feedOffset = 0
        ),

        // Sports & Gaming
        HuntNewsTopic(
            id = "news_sports_world",
            title = "Sports & Tournaments",
            subtitle = "Global championships, cricket, football & track",
            category = "Sports & Gaming",
            rssCategory = RssTopicCategory.SPORTS,
            fallbackTheme = PassageTheme.WORLD,
            fallbackKeywords = listOf("olympic games", "world championship", "athletics"),
            colorSlot = 0,
            feedOffset = 0
        ),
        HuntNewsTopic(
            id = "news_gaming_esports",
            title = "Gaming & Interactive Tech",
            subtitle = "Game engines, indie releases & graphics tech",
            category = "Sports & Gaming",
            rssCategory = RssTopicCategory.GAMING_DIGITAL,
            fallbackTheme = PassageTheme.TECHNOLOGY,
            fallbackKeywords = listOf("video game design", "computer graphics", "interactive media"),
            colorSlot = 3,
            feedOffset = 0
        )
    )

    fun byId(id: String): HuntNewsTopic = all.firstOrNull { it.id == id } ?: all.first()
}
