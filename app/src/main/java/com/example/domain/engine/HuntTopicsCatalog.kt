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

@androidx.compose.runtime.Immutable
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
        // Featured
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

        // Space & Physics
        HuntTopic(
            id = "astronomy_cosmos",
            title = "Astronomy & Cosmos",
            subtitle = "Exoplanets, nebulae & deep space",
            category = "Space & Physics",
            keywords = listOf("exoplanet", "nebula", "supernova", "galaxy", "astrophysics"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferSpaceflightNews = true
        ),
        HuntTopic(
            id = "space_telescopes",
            title = "Telescopes & Probes",
            subtitle = "Voyager, JWST, rovers & orbital science",
            category = "Space & Physics",
            keywords = listOf("james webb space telescope", "voyager program", "mars rover", "hubble space telescope", "cassini"),
            fallbackTheme = PassageTheme.ASTRONOMY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS),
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
            colorSlot = 2,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "aviation_flight",
            title = "Aviation & Spaceflight",
            subtitle = "Jet propulsion, missions & orbital flight",
            category = "Space & Physics",
            keywords = listOf("aerodynamics", "apollo program", "Wright brothers", "supersonic flight", "orbital mechanics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.SPACE_SCIENCE,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIVOYAGE),
            preferSpaceflightNews = true
        ),

        // Earth & Nature
        HuntTopic(
            id = "deep_oceans",
            title = "Marine & Oceans",
            subtitle = "Coral reefs, abyssal trenches & oceanography",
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
            id = "polar_arctic",
            title = "Polar & Deep Sea",
            subtitle = "Antarctic ice shelves, tundras & submersibles",
            category = "Earth & Nature",
            keywords = listOf("antarctica", "arctic ocean", "icebreaker", "permafrost", "mariana trench"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "biology_genetics",
            title = "Biology & Genetics",
            subtitle = "DNA, evolution & life-science updates",
            category = "Earth & Nature",
            keywords = listOf("genetics", "evolution", "cellular respiration", "crispr", "microbiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "dinosaurs_fossils",
            title = "Dinosaurs & Paleontology",
            subtitle = "Mesozoic strata, fossils & mass extinctions",
            category = "Earth & Nature",
            keywords = listOf("paleontology", "theropod", "cambrian explosion", "fossil record", "cretaceous"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "botany_forests",
            title = "Botany & Forests",
            subtitle = "Ancient redwoods, canopies & forest ecology",
            category = "Earth & Nature",
            keywords = listOf("photosynthesis", "rainforest ecology", "sequoia", "botany", "seed dispersal"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "horticulture_fungi",
            title = "Horticulture & Fungi",
            subtitle = "Mycelium, orchards, lichens & pollination",
            category = "Earth & Nature",
            keywords = listOf("mycorrhizal network", "mycology", "horticulture", "lichen", "pollination"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.FOOD_AGRICULTURE,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "wildlife_safari",
            title = "Wildlife & Migration",
            subtitle = "Arctic terns, savannahs & animal instincts",
            category = "Earth & Nature",
            keywords = listOf("bird migration", "savanna ecology", "echolocation", "animal navigation", "monarch butterfly"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "conservation_forests",
            title = "Conservation & Rewilding",
            subtitle = "Protected corridors, wetlands & restoration",
            category = "Earth & Nature",
            keywords = listOf("rewilding", "biodiversity hotspot", "wetland conservation", "coral restoration", "biosphere reserve"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.BIOLOGY_NATURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "volcanoes_earth",
            title = "Earth & Volcanoes",
            subtitle = "Plate tectonics, glaciers & mineralogy",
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
            subtitle = "Monsoons, jet streams & atmospheric rivers",
            category = "Earth & Nature",
            keywords = listOf("meteorology", "monsoon", "jet stream", "aurora borealis", "paleoclimatology"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.CLIMATE_EARTH,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),

        // Tech & Engineering
        HuntTopic(
            id = "ai_computing",
            title = "AI & Computing",
            subtitle = "Neural nets, algorithms & machine reasoning",
            category = "Tech & Engineering",
            keywords = listOf("neural network", "algorithm", "alan turing", "compiler", "distributed computing"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "mathematics_crypto",
            title = "Mathematics & Ciphers",
            subtitle = "Number theory, prime patterns & encryption",
            category = "Tech & Engineering",
            keywords = listOf("number theory", "cryptography", "prime number", "topology", "game theory"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "robotics_engineering",
            title = "Robotics & Engineering",
            subtitle = "Autonomous machines, actuators & precision",
            category = "Tech & Engineering",
            keywords = listOf("robotics", "control theory", "biomechanics", "civil engineering", "mechatronics"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 3,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "cybersecurity_privacy",
            title = "Cybersecurity & Networks",
            subtitle = "Protocols, zero-trust, hardware & defense",
            category = "Tech & Engineering",
            keywords = listOf("computer security", "public key cryptography", "internet protocol", "firewall", "digital signature"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "renewable_energy",
            title = "Renewable Energy & Grids",
            subtitle = "Photovoltaics, wind turbines & fusion research",
            category = "Tech & Engineering",
            keywords = listOf("photovoltaics", "smart grid", "lithium-ion battery", "hydroelectricity", "nuclear fusion"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 3,
            rssCategory = RssTopicCategory.ENERGY_SUSTAINABILITY,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "inventions_makers",
            title = "Inventions & Clockwork",
            subtitle = "Chronometers, engines & workshop breakthroughs",
            category = "Tech & Engineering",
            keywords = listOf("marine chronometer", "steam engine", "telegraph", "printing press", "transistor"),
            fallbackTheme = PassageTheme.TECHNOLOGY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.TECH_AI,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "architecture_cities",
            title = "Architecture & Bridges",
            subtitle = "Domes, aqueducts, skyscrapers & urban form",
            category = "Tech & Engineering",
            keywords = listOf("architecture", "suspension bridge", "gothic cathedral", "urban planning", "aqueduct"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.TRAVEL_CITIES,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),

        // Mind & Medicine
        HuntTopic(
            id = "medicine_anatomy",
            title = "Medicine & Anatomy",
            subtitle = "Vaccines, organs & clinical breakthroughs",
            category = "Mind & Medicine",
            keywords = listOf("immunology", "history of medicine", "penicillin", "cardiology", "epidemiology"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "neuroscience_brain",
            title = "Neuroscience & Brain",
            subtitle = "Synapses, plasticity, vision & dreams",
            category = "Mind & Medicine",
            keywords = listOf("neuroscience", "synaptic plasticity", "hippocampus", "circadian rhythm", "sensory cortex"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 0,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "psychology_mind",
            title = "Psychology & Mind",
            subtitle = "Memory, perception & cognitive findings",
            category = "Mind & Medicine",
            keywords = listOf("cognitive psychology", "memory consolidation", "optical illusion", "sleep cycle", "metacognition"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),
        HuntTopic(
            id = "behavioral_science",
            title = "Behavioral Science",
            subtitle = "Habits, heuristics, trust & decision-making",
            category = "Mind & Medicine",
            keywords = listOf("behavioral economics", "cognitive bias", "decision theory", "social psychology", "attention"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 3,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "nutrition_metabolism",
            title = "Nutrition & Longevity",
            subtitle = "Microbiome, vitamins & cellular energy",
            category = "Mind & Medicine",
            keywords = listOf("gut microbiota", "metabolism", "vitamin", "epidemiology", "biomarker"),
            fallbackTheme = PassageTheme.BIOLOGY,
            sourceBias = TopicSourceBias.RESEARCH,
            colorSlot = 1,
            rssCategory = RssTopicCategory.MEDICINE_HEALTH,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI),
            preferEuropePmc = true
        ),

        // History & Heritage
        HuntTopic(
            id = "ancient_history",
            title = "Ancient Civilizations",
            subtitle = "Silk Road, Mesopotamia & early empires",
            category = "History & Heritage",
            keywords = listOf("ancient civilization", "silk road", "mesopotamia", "indus valley", "maritime history"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "indian_asian_heritage",
            title = "Indian & Asian Heritage",
            subtitle = "Stepwells, observatories, Nalanda & epics",
            category = "History & Heritage",
            keywords = listOf("nalanda", "jantar mantar", "ajanta caves", "chola dynasty", "angkor wat"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.INDIA_ASIA_NEWS,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "archaeology_ruins",
            title = "Archaeology & Ruins",
            subtitle = "Lost cities, scrolls & new excavations",
            category = "History & Heritage",
            keywords = listOf("archaeology", "rosetta stone", "pompeii", "machu picchu", "dead sea scrolls"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "maritime_pioneers",
            title = "Maritime & Navigation",
            subtitle = "Polynesian voyaging, lighthouses & compasses",
            category = "History & Heritage",
            keywords = listOf("polynesian navigation", "astrolabe", "age of sail", "cartography", "lighthouse"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.ARCHAEOLOGY_HISTORY,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "world_geography",
            title = "World Geography & Wonders",
            subtitle = "Rivers, fjords, deserts & mountain passes",
            category = "History & Heritage",
            keywords = listOf("himalayas", "amazon river", "great rift valley", "patagonia", "fjord"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.TRAVEL_CITIES,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "mythology_folklore",
            title = "Mythology & Legends",
            subtitle = "Constellations, fables & oral traditions",
            category = "History & Heritage",
            keywords = listOf("greek mythology", "norse mythology", "folklore", "odyssey", "arthurian legend"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "world_mythology_epics",
            title = "World Epics & Folktales",
            subtitle = "Gilgamesh, Ramayana, Beowulf & sagas",
            category = "History & Heritage",
            keywords = listOf("epic of gilgamesh", "mahabharata", "panchatantra", "prose edda", "beowulf"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),

        // Literature & Arts
        HuntTopic(
            id = "classic_literature",
            title = "Classic Literature",
            subtitle = "Novels, voyages & timeless prose",
            category = "Literature & Arts",
            keywords = listOf("voyage", "library", "adventure", "nineteenth century novel", "romanticism"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.LITERATURE,
            colorSlot = 0,
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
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
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "linguistics_writing",
            title = "Linguistics & Scripts",
            subtitle = "Alphabets, etymology & translation",
            category = "Literature & Arts",
            keywords = listOf("etymology", "cuneiform", "phonetics", "historical linguistics", "lexicography"),
            fallbackTheme = PassageTheme.LITERATURE,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "journalism_print",
            title = "Journalism & Print",
            subtitle = "Editorial craft, broadsheets & typography",
            category = "Literature & Arts",
            keywords = listOf("history of journalism", "typography", "movable type", "editorial", "investigative journalism"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "art_cinema",
            title = "Art & Painting",
            subtitle = "Frescoes, impressionism & museum craft",
            category = "Literature & Arts",
            keywords = listOf("renaissance art", "impressionism", "watercolor", "sculpture", "chiaroscuro"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "cinema_stagecraft",
            title = "Cinema & Stagecraft",
            subtitle = "Filmmaking, theater, animation & sound",
            category = "Literature & Arts",
            keywords = listOf("cinematography", "silent film", "stop motion", "film score", "dramaturgy"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "photography_design",
            title = "Photography & Design",
            subtitle = "Darkrooms, optics, Bauhaus & craft",
            category = "Literature & Arts",
            keywords = listOf("history of photography", "daguerreotype", "bauhaus", "industrial design", "color theory"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "music_rhythm",
            title = "Music & Acoustics",
            subtitle = "Symphonies, harmonics, jazz & ragas",
            category = "Literature & Arts",
            keywords = listOf("acoustics", "classical symphony", "jazz history", "musical notation", "luthier"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.CULTURE_ARTS,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),

        // Society & World
        HuntTopic(
            id = "philosophy_ethics",
            title = "Philosophy & Ethics",
            subtitle = "Stoicism, logic & thought experiments",
            category = "Society & World",
            keywords = listOf("stoicism", "epistemology", "formal logic", "renaissance humanism", "socratic method"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.BOOKS_IDEAS,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "law_civics_diplomacy",
            title = "Law, Civics & Diplomacy",
            subtitle = "Constitutions, courts & global accords",
            category = "Society & World",
            keywords = listOf("constitutional law", "international diplomacy", "magna carta", "treaty", "jurisprudence"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.LAW_POLICY,
            secondaryWikis = listOf(WikiFlavor.WIKISOURCE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "economics_trade",
            title = "Economics & Trade",
            subtitle = "Supply networks, industry & world trade",
            category = "Society & World",
            keywords = listOf("economic history", "spice trade", "industrial revolution", "maritime trade", "macroeconomics"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.NEWS,
            colorSlot = 3,
            rssCategory = RssTopicCategory.ECONOMICS_BUSINESS,
            secondaryWikis = listOf(WikiFlavor.WIKINEWS, WikiFlavor.ENGLISH_WIKI, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "finance_monetary_history",
            title = "Finance & Monetary History",
            subtitle = "Minting, ledgers, banks & gold standards",
            category = "Society & World",
            keywords = listOf("central bank", "history of money", "double-entry bookkeeping", "gold standard", "bond market"),
            fallbackTheme = PassageTheme.HISTORY,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.FINANCE_MARKETS,
            secondaryWikis = listOf(WikiFlavor.SIMPLE_WIKI, WikiFlavor.WIKIBOOKS)
        ),
        HuntTopic(
            id = "sociology_cities",
            title = "Sociology & Urban Life",
            subtitle = "Transit, public squares, parks & communities",
            category = "Society & World",
            keywords = listOf("urban sociology", "public transit", "metropolis", "garden city", "civic commons"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 0,
            rssCategory = RssTopicCategory.TRAVEL_CITIES,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "education_pedagogy",
            title = "Education & Great Libraries",
            subtitle = "Universities, observatories & open knowledge",
            category = "Society & World",
            keywords = listOf("history of education", "library of alexandria", "pedagogy", "encyclopedia", "montessori"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 2,
            rssCategory = RssTopicCategory.EDUCATION_CAREER,
            secondaryWikis = listOf(WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "culinary_spices",
            title = "Culinary & Spices",
            subtitle = "Fermentation, coffee, tea & regional cuisine",
            category = "Society & World",
            keywords = listOf("history of coffee", "fermentation", "saffron", "cacao", "artisan baking"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 1,
            rssCategory = RssTopicCategory.FOOD_AGRICULTURE,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.WIKIBOOKS, WikiFlavor.SIMPLE_WIKI)
        ),
        HuntTopic(
            id = "sports_olympics",
            title = "Sports History & Olympics",
            subtitle = "Stadia, marathons, chess & classic rivalries",
            category = "Society & World",
            keywords = listOf("ancient olympic games", "marathon", "history of chess", "cricket", "mountaineering"),
            fallbackTheme = PassageTheme.WORLD,
            sourceBias = TopicSourceBias.WIKI,
            colorSlot = 3,
            rssCategory = RssTopicCategory.SPORTS,
            secondaryWikis = listOf(WikiFlavor.WIKIVOYAGE, WikiFlavor.SIMPLE_WIKI)
        )
    )

    fun byId(id: String): HuntTopic = all.firstOrNull { it.id == id } ?: all.first()
}
