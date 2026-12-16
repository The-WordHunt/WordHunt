package com.example.domain.engine

import com.example.data.remote.RssTopicCategory
import com.example.data.remote.WikiFlavor
import com.example.domain.model.PassageTheme

enum class TopicSourceBias {
    WIKI,
    LITERATURE,
    RESEARCH,
    NEWS,
    MIXED
}

data class HuntTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val keywords: List<String>,
    val fallbackTheme: PassageTheme,
    val sourceBias: TopicSourceBias = TopicSourceBias.WIKI,
    val colorSlot: Int = 0, // 0=Blue, 1=Red, 2=Yellow, 3=Green
    val rssCategory: RssTopicCategory? = null,
    val secondaryWikis: List<WikiFlavor> = listOf(WikiFlavor.SIMPLE_WIKI),
    val preferSpaceflightNews: Boolean = false,
    val preferEuropePmc: Boolean = false
)

object HuntTopicsCatalog {

    val all: List<HuntTopic> = listOf(
        HuntTopic(
            id = "surprise_mix",
            title = "Surprise Mix",
            subtitle = "Random editorial topic every round",
            category = "Featured",
            keywords = listOf("science", "history", "cosmos", "literature", "nature", "invention"),
            fallbackTheme = PassageTheme.MIXED,
            sourceBias = TopicSourceBias.MIXED,
            colorSlot = 0,
            rssCategory = RssTopicCategory.WORLD_NEWS,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIVOYAGE)
        ),
        HuntTopic(
            id = "daily_world_news",
            title = "Daily World News",
            subtitle = "Today's fresh dispatches & global stories",
            category = "Featured",
            keywords = listOf("global summit", "international affairs", "scientific breakthrough", "public policy", "environmental report"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.NEWS,
            colorSlot = 1,
            rssCategory = RssTopicCategory.WORLD_NEWS,
            secondaryWikis = listOf(WikiFlavor.WIKINEWS, WikiFlavor.ENGLISH_WIKI, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "astronomy_cosmos",
            title = "Astronomy & Cosmos",
            subtitle = "Exoplanets, nebulae & deep space news",
            category = "Space & Physics",
            keywords = listOf("exoplanet", "nebula", "supernova", "galaxy", "james webb telescope", "mars exploration"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferSpaceflightNews = true
        ),
        HuntTopic(
            id = "quantum_physics",
            title = "Quantum & Physics",
            subtitle = "Relativity, optics & particle breakthroughs",
            category = "Space & Physics",
            keywords = listOf("quantum mechanics", "general relativity", "optics", "electromagnetism", "thermodynamics"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "aviation_flight",
            title = "Aviation & Spaceflight",
            subtitle = "Jet propulsion, missions & orbital news",
            category = "Space & Physics",
            keywords = listOf("aerodynamics", "apollo program", "Wright brothers", "supersonic flight", "orbital mechanics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIVOYAGE),
            preferSpaceflightNews = true
        ),
        HuntTopic(
            id = "deep_oceans",
            title = "Marine & Oceans",
            subtitle = "Coral reefs, abyssal trenches & ocean news",
            category = "Earth & Nature",
            keywords = listOf("marine biology", "bioluminescence", "coral reef", "hydrothermal vent", "oceanography"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "biology_genetics",
            title = "Biology & Genetics",
            subtitle = "DNA, evolution & life-science updates",
            category = "Earth & Nature",
            keywords = listOf("genetics", "evolution", "cellular respiration", "crispr", "microbiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "botany_forests",
            title = "Botany & Forests",
            subtitle = "Ancient redwoods, fungi & ecology news",
            category = "Earth & Nature",
            keywords = listOf("photosynthesis", "mycorrhizal network", "sequoia", "rainforest ecology", "botany"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "wildlife_safari",
            title = "Wildlife & Migration",
            subtitle = "Arctic terns, savannahs & conservation",
            category = "Earth & Nature",
            keywords = listOf("bird migration", "savanna ecology", "echolocation", "animal navigation", "monarch butterfly"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "volcanoes_earth",
            title = "Earth & Volcanoes",
            subtitle = "Plate tectonics, glaciers & earth science",
            category = "Earth & Nature",
            keywords = listOf("plate tectonics", "volcanology", "glacier", "mineralogy", "geothermal energy"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "climate_weather",
            title = "Climate & Storms",
            subtitle = "Monsoons, jet streams & climate reports",
            category = "Earth & Nature",
            keywords = listOf("meteorology", "monsoon", "jet stream", "aurora borealis", "paleoclimatology"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "ancient_history",
            title = "Ancient Civilizations",
            subtitle = "Silk Road, Mesopotamia & empires",
            category = "History & Culture",
            keywords = listOf("ancient civilization", "silk road", "mesopotamia", "printing press", "maritime history"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "archaeology_ruins",
            title = "Archaeology & Ruins",
            subtitle = "Lost cities, scrolls & new excavations",
            category = "History & Culture",
            keywords = listOf("archaeology", "rosetta stone", "pompeii", "machu picchu", "dead sea scrolls"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "mythology_folklore",
            title = "Mythology & Legends",
            subtitle = "Epics, constellations & oral lore",
            category = "History & Culture",
            keywords = listOf("greek mythology", "norse mythology", "folklore", "odyssey", "arthurian legend"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "classic_literature",
            title = "Classic Literature",
            subtitle = "Novels, voyages & timeless prose",
            category = "Literature & Arts",
            keywords = listOf("voyage", "library", "adventure", "nineteenth century novel", "romanticism"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.LITERATURE,
            colorSlot = 0,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "mystery_detective",
            title = "Mystery & Detective",
            subtitle = "Whodunits, ciphers & suspense tales",
            category = "Literature & Arts",
            keywords = listOf("detective fiction", "sherlock", "mystery", "cryptogram", "locked room"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.LITERATURE,
            colorSlot = 1,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "art_cinema",
            title = "Art & Cinema",
            subtitle = "Renaissance craft & culture updates",
            category = "Literature & Arts",
            keywords = listOf("renaissance art", "impressionism", "cinematography", "sculpture", "silent film"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "music_rhythm",
            title = "Music & Acoustics",
            subtitle = "Symphonies, harmonics & music news",
            category = "Literature & Arts",
            keywords = listOf("acoustics", "classical symphony", "jazz history", "musical notation", "luthier"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "ai_computing",
            title = "AI & Computing",
            subtitle = "Neural nets, cryptography & tech news",
            category = "Tech & Mind",
            keywords = listOf("neural network", "cryptography", "algorithm", "alan turing", "robotics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 3,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "architecture_cities",
            title = "Architecture & Cities",
            subtitle = "Bridges, domes & world city guides",
            category = "Tech & Mind",
            keywords = listOf("architecture", "suspension bridge", "gothic cathedral", "urban planning", "typography"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "medicine_anatomy",
            title = "Medicine & Anatomy",
            subtitle = "Vaccines, neurons & medical breakthroughs",
            category = "Tech & Mind",
            keywords = listOf("neuroscience", "immunology", "history of medicine", "penicillin", "cardiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "psychology_mind",
            title = "Psychology & Mind",
            subtitle = "Memory, perception & cognitive findings",
            category = "Tech & Mind",
            keywords = listOf("cognitive psychology", "memory consolidation", "optical illusion", "sleep cycle", "linguistics"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "philosophy_ethics",
            title = "Philosophy & Ethics",
            subtitle = "Stoicism, logic & thought experiments",
            category = "Society & World",
            keywords = listOf("stoicism", "epistemology", "formal logic", "renaissance humanism", "socratic method"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "economics_trade",
            title = "Economics & Trade",
            subtitle = "Markets, global trade & daily finance",
            category = "Society & World",
            keywords = listOf("economic history", "spice trade", "central banking", "industrial revolution", "maritime trade"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.NEWS,
            colorSlot = 3,
            rssCategory = RssTopicCategory.ECONOMICS_BUSINESS,
            secondaryWikis = listOf(WikiFlavor.WIKINEWS, WikiFlavor.ENGLISH_WIKI, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "culinary_spices",
            title = "Culinary & Spices",
            subtitle = "Fermentation, coffee & regional food lore",
            category = "Society & World",
            keywords = listOf("history of coffee", "fermentation", "saffron", "cacao", "artisan baking"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        )
    )

    fun byId(id: String): HuntTopic = all.firstOrNull { it.id == id } ?: all.first()
}
