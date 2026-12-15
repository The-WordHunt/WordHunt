package com.example.domain.engine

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
    val colorSlot: Int = 0 // 0=Blue, 1=Red, 2=Yellow, 3=Green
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
            colorSlot = 0
        ),
        HuntTopic(
            id = "astronomy_cosmos",
            title = "Astronomy & Cosmos",
            subtitle = "Exoplanets, nebulae & deep space",
            category = "Space & Physics",
            keywords = listOf("exoplanet", "nebula", "supernova", "galaxy", "james webb telescope", "mars exploration"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1
        ),
        HuntTopic(
            id = "quantum_physics",
            title = "Quantum & Physics",
            subtitle = "Relativity, optics & particle mysteries",
            category = "Space & Physics",
            keywords = listOf("quantum mechanics", "general relativity", "optics", "electromagnetism", "thermodynamics"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0
        ),
        HuntTopic(
            id = "aviation_flight",
            title = "Aviation & Spaceflight",
            subtitle = "Jet propulsion, balloons & rockets",
            category = "Space & Physics",
            keywords = listOf("aerodynamics", "apollo program", "Wright brothers", "supersonic flight", "orbital mechanics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2
        ),
        HuntTopic(
            id = "deep_oceans",
            title = "Marine & Oceans",
            subtitle = "Coral reefs, abyssal trenches & whales",
            category = "Earth & Nature",
            keywords = listOf("marine biology", "bioluminescence", "coral reef", "hydrothermal vent", "oceanography"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3
        ),
        HuntTopic(
            id = "biology_genetics",
            title = "Biology & Genetics",
            subtitle = "DNA, evolution & cellular wonders",
            category = "Earth & Nature",
            keywords = listOf("genetics", "evolution", "cellular respiration", "crispr", "microbiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0
        ),
        HuntTopic(
            id = "botany_forests",
            title = "Botany & Forests",
            subtitle = "Ancient redwoods, fungi & pollination",
            category = "Earth & Nature",
            keywords = listOf("photosynthesis", "mycorrhizal network", "sequoia", "rainforest ecology", "botany"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3
        ),
        HuntTopic(
            id = "wildlife_safari",
            title = "Wildlife & Migration",
            subtitle = "Arctic terns, savannahs & instincts",
            category = "Earth & Nature",
            keywords = listOf("bird migration", "savanna ecology", "echolocation", "animal navigation", "monarch butterfly"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2
        ),
        HuntTopic(
            id = "volcanoes_earth",
            title = "Earth & Volcanoes",
            subtitle = "Plate tectonics, glaciers & minerals",
            category = "Earth & Nature",
            keywords = listOf("plate tectonics", "volcanology", "glacier", "mineralogy", "geothermal energy"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1
        ),
        HuntTopic(
            id = "climate_weather",
            title = "Climate & Storms",
            subtitle = "Monsoons, jet streams & aurora",
            category = "Earth & Nature",
            keywords = listOf("meteorology", "monsoon", "jet stream", "aurora borealis", "paleoclimatology"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0
        ),
        HuntTopic(
            id = "ancient_history",
            title = "Ancient Civilizations",
            subtitle = "Silk Road, Mesopotamia & empires",
            category = "History & Culture",
            keywords = listOf("ancient civilization", "silk road", "mesopotamia", "printing press", "maritime history"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2
        ),
        HuntTopic(
            id = "archaeology_ruins",
            title = "Archaeology & Ruins",
            subtitle = "Lost cities, scrolls & excavations",
            category = "History & Culture",
            keywords = listOf("archaeology", "rosetta stone", "pompeii", "machu picchu", "dead sea scrolls"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1
        ),
        HuntTopic(
            id = "mythology_folklore",
            title = "Mythology & Legends",
            subtitle = "Epics, constellations & oral lore",
            category = "History & Culture",
            keywords = listOf("greek mythology", "norse mythology", "folklore", "odyssey", "arthurian legend"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3
        ),
        HuntTopic(
            id = "classic_literature",
            title = "Classic Literature",
            subtitle = "Novels, voyages & timeless prose",
            category = "Literature & Arts",
            keywords = listOf("voyage", "library", "adventure", "nineteenth century novel", "romanticism"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.LITERATURE,
            colorSlot = 0
        ),
        HuntTopic(
            id = "mystery_detective",
            title = "Mystery & Detective",
            subtitle = "Whodunits, ciphers & suspense tales",
            category = "Literature & Arts",
            keywords = listOf("detective fiction", "sherlock", "mystery", "cryptogram", "locked room"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.LITERATURE,
            colorSlot = 1
        ),
        HuntTopic(
            id = "art_cinema",
            title = "Art & Cinema",
            subtitle = "Renaissance brushwork & film craft",
            category = "Literature & Arts",
            keywords = listOf("renaissance art", "impressionism", "cinematography", "sculpture", "silent film"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2
        ),
        HuntTopic(
            id = "music_rhythm",
            title = "Music & Acoustics",
            subtitle = "Symphonies, harmonics & instruments",
            category = "Literature & Arts",
            keywords = listOf("acoustics", "classical symphony", "jazz history", "musical notation", "luthier"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3
        ),
        HuntTopic(
            id = "ai_computing",
            title = "AI & Computing",
            subtitle = "Neural nets, compilers & cryptography",
            category = "Tech & Mind",
            keywords = listOf("neural network", "cryptography", "algorithm", "alan turing", "robotics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 3
        ),
        HuntTopic(
            id = "architecture_cities",
            title = "Architecture & Cities",
            subtitle = "Bridges, domes & urban transit",
            category = "Tech & Mind",
            keywords = listOf("architecture", "suspension bridge", "gothic cathedral", "urban planning", "typography"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0
        ),
        HuntTopic(
            id = "medicine_anatomy",
            title = "Medicine & Anatomy",
            subtitle = "Vaccines, neurons & surgical leaps",
            category = "Tech & Mind",
            keywords = listOf("neuroscience", "immunology", "history of medicine", "penicillin", "cardiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1
        ),
        HuntTopic(
            id = "psychology_mind",
            title = "Psychology & Mind",
            subtitle = "Memory, perception & human habits",
            category = "Tech & Mind",
            keywords = listOf("cognitive psychology", "memory consolidation", "optical illusion", "sleep cycle", "linguistics"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2
        ),
        HuntTopic(
            id = "philosophy_ethics",
            title = "Philosophy & Ethics",
            subtitle = "Stoicism, logic & thought experiments",
            category = "Society & World",
            keywords = listOf("stoicism", "epistemology", "formal logic", "renaissance humanism", "socratic method"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0
        ),
        HuntTopic(
            id = "economics_trade",
            title = "Economics & Trade",
            subtitle = "Currencies, ports & global markets",
            category = "Society & World",
            keywords = listOf("economic history", "spice trade", "central banking", "industrial revolution", "maritime trade"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.NEWS,
            colorSlot = 3
        ),
        HuntTopic(
            id = "culinary_spices",
            title = "Culinary & Spices",
            subtitle = "Fermentation, coffee & global kitchens",
            category = "Society & World",
            keywords = listOf("history of coffee", "fermentation", "saffron", "cacao", "artisan baking"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1
        )
    )

    fun byId(id: String): HuntTopic = all.firstOrNull { it.id == id } ?: all.first()
}
