#!/usr/bin/env python3
"""
Curated English Wikipedia Category + Search Seed Configs for Batches 3..100
===========================================================================

Each entry maps a campaign batch (matching `curated_batches/topics_index.json`
verbatim) to real English Wikipedia Categories and focused search queries so
`auto_curated_levels.py` harvests 100% on-topic, high-quality, non-stub prose
articles with ZERO random Project Gutenberg fallback.

Schema per batch:
  batchNumber: (heading, theme, categories, queries)
"""

from __future__ import annotations

from typing import Dict, List, Tuple

HarvestConfig = Tuple[str, str, List[str], List[str]]

TOPIC_HARVEST_CONFIGS: Dict[int, HarvestConfig] = {
    # --- Tier 1: Batches 3..20 ---
    3: (
        "Sports & Athletics", "WORLD",
        ["Category:Sports", "Category:Olympic sports", "Category:Ball games", "Category:Combat sports", "Category:Track and field", "Category:Winter sports"],
        ["Olympic sport", "team sport", "track and field athletics", "martial art sport", "water sport", "racket sport", "cycling sport", "equestrian sport"],
    ),
    4: (
        "Board Games & Puzzles", "WORLD",
        ["Category:Board games", "Category:Abstract strategy games", "Category:Mechanical puzzles", "Category:Card games", "Category:Word games", "Category:Chess"],
        ["board game", "abstract strategy game", "logic puzzle", "card game", "chess strategy", "Rubik's Cube puzzle", "German-style board game", "traditional board game"],
    ),
    5: (
        "Musical Instruments", "LITERATURE",
        ["Category:Musical instruments", "Category:String instruments", "Category:Woodwind instruments", "Category:Brass instruments", "Category:Percussion instruments", "Category:Keyboard instruments"],
        ["musical instrument", "string instrument", "woodwind instrument", "brass instrument", "percussion instrument", "Indian musical instrument", "keyboard instrument", "traditional musical instrument"],
    ),
    6: (
        "Dance Forms", "LITERATURE",
        ["Category:Dance", "Category:Dances", "Category:Folk dances", "Category:Classical dance", "Category:Ballroom dance", "Category:Indian classical dance"],
        ["traditional dance", "folk dance", "ballet dance", "Latin dance", "classical dance India", "street dance", "ballroom dance", "ceremonial dance"],
    ),
    7: (
        "Fashion & Textiles", "WORLD",
        ["Category:Textiles", "Category:Clothing", "Category:Fashion", "Category:Fabrics", "Category:Natural fibers", "Category:Weaving"],
        ["textile fabric", "traditional clothing", "fashion design", "natural fiber cloth", "weaving dyeing textile", "footwear garment", "haute couture fashion", "history of clothing"],
    ),
    8: (
        "Photography", "TECHNOLOGY",
        ["Category:Photography", "Category:Cameras", "Category:Photographic processes", "Category:Photographic techniques", "Category:Lenses", "Category:Genres of photography"],
        ["photography technique", "camera lens optics", "photographic process", "digital photography", "history of photography", "film photography darkroom", "portrait landscape photography", "photojournalism"],
    ),
    9: (
        "Handicrafts & Folk Art", "LITERATURE",
        ["Category:Handicrafts", "Category:Folk art", "Category:Pottery", "Category:Woodworking", "Category:Metalworking", "Category:Glassblowing"],
        ["handicraft artisan", "pottery ceramics", "folk art craft", "woodcarving craft", "metalwork craft", "basket weaving craft", "embroidery tapestry", "traditional craft"],
    ),
    10: (
        "Painting & Visual Arts", "LITERATURE",
        ["Category:Painting", "Category:Art movements", "Category:Painting techniques", "Category:Visual arts", "Category:Color", "Category:Printmaking"],
        ["painting art movement", "oil painting technique", "watercolor fresco", "printmaking engraving", "Renaissance painting", "Impressionism art", "abstract art", "famous painting"],
    ),
    11: (
        "Sculpture", "LITERATURE",
        ["Category:Sculpture", "Category:Sculpture techniques", "Category:Statues", "Category:Carving", "Category:Monumental sculptures", "Category:Ancient Greek sculptures"],
        ["sculpture technique", "marble bronze sculpture", "ancient statue", "relief carving", "kinetic sculpture", "Renaissance sculpture", "monumental statue", "terracotta sculpture"],
    ),
    12: (
        "Animation & Comics", "LITERATURE",
        ["Category:Animation", "Category:Animation techniques", "Category:Comics", "Category:Manga", "Category:Comic strips", "Category:Graphic novels"],
        ["animation technique", "stop motion animation", "computer animation", "comic book history", "manga graphic novel", "cel animation anime", "superhero comics", "cartoonist illustration"],
    ),
    13: (
        "Cinema & Filmmaking", "LITERATURE",
        ["Category:Filmmaking", "Category:Film theory", "Category:Film genres", "Category:Cinematography", "Category:Film history", "Category:Film production"],
        ["filmmaking production", "cinematography camera", "film editing", "film genre", "silent cinema history", "screenwriting directing", "sound design film", "documentary film"],
    ),
    14: (
        "Museums & Libraries", "HISTORY",
        ["Category:Museums", "Category:Libraries", "Category:National museums", "Category:Art museums and galleries", "Category:National libraries", "Category:History of libraries"],
        ["famous art museum", "national library", "ancient library archive", "natural history museum", "science museum", "library classification", "museum conservation", "UNESCO museum"],
    ),
    15: (
        "Tourism & Hospitality", "WORLD",
        ["Category:Tourism", "Category:Types of tourism", "Category:Hospitality industry", "Category:Hotels", "Category:World Heritage Sites", "Category:Tourist attractions"],
        ["tourism industry", "ecotourism sustainable", "hospitality hotel", "heritage tourism", "backpacking travel", "cruise tourism", "national park tourism", "aviation tourism"],
    ),
    16: (
        "Culinary Arts & Cuisines", "WORLD",
        ["Category:Cuisines", "Category:Cooking techniques", "Category:Baking", "Category:Spices", "Category:Fermented foods", "Category:Bread"],
        ["national cuisine", "cooking technique", "baking pastry", "culinary spice", "fermentation food", "cheese bread", "street food", "soup stew cuisine"],
    ),
    17: (
        "Culture & Traditions", "WORLD",
        ["Category:Culture", "Category:Traditions", "Category:Etiquette", "Category:Customs", "Category:Rites of passage", "Category:Intangible Cultural Heritage of Humanity"],
        ["cultural tradition", "social etiquette", "wedding customs", "tea ceremony tradition", "oral tradition", "naming customs", "hospitality custom", "folk tradition"],
    ),
    18: (
        "Architecture & Landmarks", "HISTORY",
        ["Category:Architectural styles", "Category:Ancient architecture", "Category:Castles", "Category:Cathedrals", "Category:Palaces", "Category:Skyscrapers"],
        ["architectural style", "Gothic Renaissance architecture", "ancient temple landmark", "historic castle palace", "modern architecture skyscraper", "Islamic Mughal architecture", "bridge aqueduct landmark", "dome arch vault"],
    ),
    19: (
        "Natural Disasters", "WORLD",
        ["Category:Natural disasters", "Category:Earthquakes", "Category:Volcanic eruptions", "Category:Tropical cyclones", "Category:Floods", "Category:Tsunamis"],
        ["earthquake seismic disaster", "volcanic eruption", "tsunami disaster", "tropical cyclone hurricane", "tornado severe storm", "flood landslide", "wildfire drought", "avalanche blizzard"],
    ),
    20: (
        "Animal Husbandry", "BIOLOGY",
        ["Category:Animal husbandry", "Category:Livestock", "Category:Domesticated animals", "Category:Dairy farming", "Category:Poultry farming", "Category:Beekeeping"],
        ["livestock farming", "domesticated animal breed", "dairy cattle farming", "sheep goat wool", "poultry farming", "beekeeping apiculture", "aquaculture fish farming", "horse breeding"],
    ),

    # --- Tier 2: Batches 21..40 ---
    21: (
        "Forestry & Horticulture", "BIOLOGY",
        ["Category:Forestry", "Category:Horticulture", "Category:Gardening", "Category:Silviculture", "Category:Trees", "Category:Botanical gardens"],
        ["forestry silviculture", "horticulture gardening", "arboriculture tree care", "bonsai pruning grafting", "botanical garden", "orchard greenhouse", "reforestation timber", "landscape gardening"],
    ),
    22: (
        "Agriculture & Agronomy", "BIOLOGY",
        ["Category:Agriculture", "Category:Agronomy", "Category:Crops", "Category:Irrigation", "Category:Soil science", "Category:Agricultural machinery"],
        ["agriculture crop farming", "irrigation drainage", "soil fertility", "organic farming", "crop rotation", "Green Revolution", "agricultural machinery", "hydroponics permaculture"],
    ),
    23: (
        "Botany", "BIOLOGY",
        ["Category:Botany", "Category:Plant physiology", "Category:Plant anatomy", "Category:Flowering plants", "Category:Gymnosperms", "Category:Ferns"],
        ["botany plant biology", "photosynthesis plant", "flowering plant species", "pollination seed dispersal", "plant anatomy leaf root", "fern moss bryophyte", "carnivorous plant", "plant hormone"],
    ),
    24: (
        "Zoology", "BIOLOGY",
        ["Category:Zoology", "Category:Mammals", "Category:Birds", "Category:Reptiles", "Category:Amphibians", "Category:Invertebrates"],
        ["zoology animal biology", "mammal species behavior", "bird ornithology", "reptile amphibian", "insect entomology", "animal migration", "hibernation camouflage", "animal evolution"],
    ),
    25: (
        "Transportation & Logistics", "TECHNOLOGY",
        ["Category:Transport", "Category:Rail transport", "Category:Maritime transport", "Category:Logistics", "Category:Freight transport", "Category:Public transport"],
        ["rail transport locomotive", "maritime shipping container", "logistics supply chain", "public transit metro", "highway road transport", "canal port harbor", "freight cargo", "bicycle urban transport"],
    ),
    26: (
        "Mythology & Folklore", "LITERATURE",
        ["Category:Mythology", "Category:Greek mythology", "Category:Norse mythology", "Category:Hindu mythology", "Category:Folklore", "Category:Mythological creatures"],
        ["Greek mythology", "Norse mythology", "Egyptian mythology", "Hindu mythology", "folklore legend", "mythological creature", "Japanese mythology", "Celtic mythology"],
    ),
    27: (
        "World Religions & Beliefs", "HISTORY",
        ["Category:Religions", "Category:Buddhism", "Category:Hinduism", "Category:Christianity", "Category:Islam", "Category:Sikhism"],
        ["world religion belief", "Buddhism philosophy", "Hinduism tradition", "Christianity history", "Islam tradition", "Judaism tradition", "Sikhism Jainism", "Shinto Taoism Confucianism"],
    ),
    28: (
        "Indian History", "HISTORY",
        ["Category:History of India", "Category:Ancient India", "Category:Empires and kingdoms of India", "Category:Medieval India", "Category:Indian independence movement", "Category:Mughal Empire"],
        ["ancient India empire", "Maurya Gupta dynasty", "Mughal Empire India", "Indian independence movement", "Maratha Vijayanagara", "Indus Valley Civilisation", "Chola dynasty", "British Raj India"],
    ),
    29: (
        "World History", "HISTORY",
        ["Category:World history", "Category:Historical eras", "Category:Revolutions", "Category:Empires", "Category:Age of Discovery", "Category:Industrial Revolution"],
        ["world history empire", "Industrial Revolution", "Age of Discovery", "French Revolution", "Silk Road trade", "Columbian exchange", "Renaissance Europe", "Cold War history"],
    ),
    30: (
        "Ancient Civilizations", "HISTORY",
        ["Category:Ancient history", "Category:Ancient Egypt", "Category:Ancient Greece", "Category:Ancient Rome", "Category:Mesopotamia", "Category:Mesoamerica"],
        ["Ancient Egypt pharaoh", "Ancient Greece Athens Sparta", "Ancient Rome Republic Empire", "Mesopotamia Sumer Babylon", "Maya Aztec Inca", "Phoenicia Carthage", "Achaemenid Persian Empire", "Shang Han dynasty China"],
    ),
    31: (
        "Medieval History", "HISTORY",
        ["Category:Middle Ages", "Category:Feudalism", "Category:Crusades", "Category:Byzantine Empire", "Category:Medieval Europe", "Category:Vikings"],
        ["Middle Ages Europe", "feudalism knight castle", "Byzantine Empire", "Viking Age", "Crusades medieval", "Islamic Golden Age", "Mongol Empire", "Black Death medieval"],
    ),
    32: (
        "Modern History", "HISTORY",
        ["Category:Modern history", "Category:Age of Enlightenment", "Category:Decolonization", "Category:19th century", "Category:20th century", "Category:Space Race"],
        ["Age of Enlightenment", "American Revolution", "Napoleonic era", "decolonization 20th century", "Space Race history", "civil rights movement", "globalization modern history", "digital revolution"],
    ),
    33: (
        "Archaeology", "HISTORY",
        ["Category:Archaeology", "Category:Archaeological sites", "Category:Archaeological methods", "Category:Ancient artifacts", "Category:Epigraphy", "Category:Archaeological cultures"],
        ["archaeology excavation", "archaeological site", "radiocarbon dating", "Rosetta Stone decipherment", "Pompeii Herculaneum", "Terracotta Army", "Dead Sea Scrolls", "underwater archaeology"],
    ),
    34: (
        "Anthropology", "HISTORY",
        ["Category:Anthropology", "Category:Cultural anthropology", "Category:Human evolution", "Category:Ethnography", "Category:Physical anthropology", "Category:Kinship"],
        ["cultural anthropology", "ethnography fieldwork", "human evolution hominin", "kinship social organization", "hunter-gatherer society", "linguistic anthropology", "paleoanthropology", "Neanderthal early humans"],
    ),
    35: (
        "Ecology & Ecosystems", "BIOLOGY",
        ["Category:Ecology", "Category:Ecosystems", "Category:Biomes", "Category:Conservation biology", "Category:Food webs", "Category:Biodiversity"],
        ["ecology ecosystem", "tropical rainforest biome", "coral reef ecosystem", "wetland mangrove", "food web trophic cascade", "ecological succession", "symbiosis mutualism", "biodiversity conservation"],
    ),
    36: (
        "Climate & Meteorology", "WORLD",
        ["Category:Meteorology", "Category:Climate", "Category:Atmospheric phenomena", "Category:Clouds", "Category:Winds", "Category:Weather"],
        ["meteorology weather", "climate classification", "cloud formation rain", "monsoon trade winds", "El Nino jet stream", "atmospheric pressure front", "aurora rainbow lightning", "climate change science"],
    ),
    37: (
        "Oceanography & Marine Life", "BIOLOGY",
        ["Category:Oceanography", "Category:Marine biology", "Category:Ocean currents", "Category:Deep sea", "Category:Cetaceans", "Category:Cephalopods"],
        ["oceanography ocean current", "marine biology", "deep sea hydrothermal vent", "coral atoll kelp forest", "whale dolphin cetacean", "octopus squid cephalopod", "shark ray fish", "plankton tide"],
    ),
    38: (
        "Geology & Earth Science", "WORLD",
        ["Category:Geology", "Category:Plate tectonics", "Category:Rocks", "Category:Minerals", "Category:Geomorphology", "Category:Volcanology"],
        ["geology plate tectonics", "igneous sedimentary metamorphic rock", "mineral crystal gemstone", "volcano caldera magma", "glacier fjord canyon", "erosion weathering", "stratigraphy Earth core", "geomorphology karst"],
    ),
    39: (
        "Paleontology & Fossils", "BIOLOGY",
        ["Category:Paleontology", "Category:Fossils", "Category:Dinosaurs", "Category:Geologic time scale", "Category:Extinction events", "Category:Prehistoric life"],
        ["paleontology fossil", "dinosaur species", "Cambrian explosion", "mass extinction event", "Jurassic Cretaceous period", "trilobite ammonite", "woolly mammoth ice age", "fossilization amber"],
    ),
    40: (
        "Nutrition & Food Science", "BIOLOGY",
        ["Category:Nutrition", "Category:Food science", "Category:Vitamins", "Category:Nutrients", "Category:Food preservation", "Category:Dietary minerals"],
        ["human nutrition nutrient", "vitamin mineral deficiency", "carbohydrate protein lipid", "food preservation canning", "pasteurization fermentation", "dietary fiber metabolism", "food safety microbiology", "balanced diet"],
    ),

    # --- Tier 3: Batches 41..60 ---
    41: (
        "Drama & Theatre", "LITERATURE",
        ["Category:Theatre", "Category:Drama", "Category:Theatrical genres", "Category:Stagecraft", "Category:Playwrights", "Category:Ancient Greek theatre"],
        ["theatre drama stagecraft", "Greek tragedy comedy", "Elizabethan Shakespeare theatre", "Kabuki Noh opera", "acting improvisation", "puppetry shadow play", "musical theatre Broadway", "dramaturgy stage design"],
    ),
    42: (
        "Poetry & Poetics", "LITERATURE",
        ["Category:Poetry", "Category:Poetic forms", "Category:Meter (poetry)", "Category:Epic poems", "Category:Poets", "Category:Literary devices"],
        ["poetic form sonnet haiku", "epic poetry", "meter rhyme prosody", "romantic poetry", "free verse lyric poetry", "metaphor allegory imagery", "classical Sanskrit poetry", "narrative ballad"],
    ),
    43: (
        "World Literature", "LITERATURE",
        ["Category:Literature", "Category:Literary genres", "Category:Novels", "Category:Literary movements", "Category:Classic novels", "Category:Short stories"],
        ["world literature novel", "literary movement realism", "science fiction fantasy", "mystery gothic fiction", "epic saga novel", "magical realism modernism", "comparative literature", "Nobel Prize literature"],
    ),
    44: (
        "Music Theory & Genres", "LITERATURE",
        ["Category:Music theory", "Category:Music genres", "Category:Musical forms", "Category:Classical music", "Category:Harmony", "Category:Rhythm"],
        ["music theory harmony", "musical genre jazz blues", "classical symphony concerto", "counterpoint fugue sonata", "scale chord rhythm", "opera baroque romantic", "rock electronic folk music", "Hindustani Carnatic music"],
    ),
    45: (
        "Graphic Design & Typography", "LITERATURE",
        ["Category:Graphic design", "Category:Typography", "Category:Typefaces", "Category:Calligraphy", "Category:Color theory", "Category:Posters"],
        ["graphic design visual", "typography typeface font", "calligraphy lettering", "color theory palette", "logo branding design", "editorial layout grid", "poster illustration art", "printing press typesetting"],
    ),
    46: (
        "Journalism & Mass Media", "WORLD",
        ["Category:Journalism", "Category:Mass media", "Category:Broadcasting", "Category:Newspapers", "Category:Media studies", "Category:Documentary"],
        ["journalism reporting ethics", "mass media broadcasting", "investigative journalism", "newspaper publishing", "radio television news", "freedom of the press", "photojournalism media", "digital journalism"],
    ),
    47: (
        "Advertising & Marketing", "WORLD",
        ["Category:Marketing", "Category:Advertising", "Category:Brand management", "Category:Public relations", "Category:Consumer behaviour", "Category:Market research"],
        ["marketing strategy brand", "advertising campaign", "consumer behavior psychology", "public relations media", "digital marketing SEO", "market research pricing", "brand identity loyalty", "direct retail marketing"],
    ),
    48: (
        "Education & Pedagogy", "HISTORY",
        ["Category:Education", "Category:Pedagogy", "Category:Educational psychology", "Category:Curriculum", "Category:Higher education", "Category:Educational technology"],
        ["education pedagogy teaching", "curriculum learning theory", "Montessori Socratic method", "educational psychology", "literacy schooling history", "university higher education", "distance online learning", "early childhood education"],
    ),
    49: (
        "Language & Linguistics", "LITERATURE",
        ["Category:Linguistics", "Category:Writing systems", "Category:Language families", "Category:Phonetics", "Category:Semantics", "Category:Syntax"],
        ["linguistics language family", "writing system alphabet", "phonetics phonology", "syntax morphology grammar", "semantics pragmatics", "etymology historical linguistics", "sign language", "decipherment translation"],
    ),
    50: (
        "History of Art & Aesthetics", "LITERATURE",
        ["Category:Art history", "Category:Aesthetics", "Category:Renaissance art", "Category:Baroque art", "Category:Modern art", "Category:Asian art"],
        ["art history aesthetics", "Renaissance Baroque art", "Romanticism Realism art", "Modernism Cubism Surrealism", "Islamic Persian art", "Japanese Chinese art", "Indian temple sculpture art", "philosophy of beauty art"],
    ),
    51: (
        "Civics & Citizenship", "HISTORY",
        ["Category:Citizenship", "Category:Civic engagement", "Category:Democracy", "Category:Elections", "Category:Local government", "Category:Constitutional law"],
        ["citizenship civic duty", "democracy representation", "voting election system", "local municipal government", "civil society participation", "separation of powers", "rule of law", "public referendum"],
    ),
    52: (
        "Human Rights", "HISTORY",
        ["Category:Human rights", "Category:Civil rights and liberties", "Category:Human rights instruments", "Category:International human rights law", "Category:Freedom of speech", "Category:Social justice"],
        ["human rights declaration", "civil liberties freedom", "freedom of speech expression", "women's suffrage rights", "labor child rights", "anti-discrimination equality", "refugee asylum law", "habeas corpus privacy right"],
    ),
    53: (
        "Rural Development", "WORLD",
        ["Category:Rural development", "Category:Sustainable agriculture", "Category:Microfinance", "Category:Cooperatives", "Category:Agrarian reform", "Category:Community development"],
        ["rural development community", "microfinance cooperative", "sustainable rural farming", "watershed irrigation village", "agrarian land reform", "rural electrification sanitation", "fair trade cooperative", "agribusiness village economy"],
    ),
    54: (
        "Urban Planning & Cities", "WORLD",
        ["Category:Urban planning", "Category:Urban geography", "Category:Public spaces", "Category:Zoning", "Category:Sustainable urban design", "Category:New towns"],
        ["urban planning city design", "garden city green belt", "public transit urbanism", "zoning land use", "smart city sustainable", "historic city center", "skyscraper urban density", "pedestrian plaza park"],
    ),
    55: (
        "Environmental Conservation", "BIOLOGY",
        ["Category:Environmental conservation", "Category:Protected areas", "Category:Wildlife conservation", "Category:Reforestation", "Category:Habitat conservation", "Category:Environmental movement"],
        ["environmental conservation", "wildlife sanctuary national park", "endangered species protection", "reforestation habitat restoration", "marine protected area", "wetland conservation", "sustainable forestry", "environmental movement"],
    ),
    56: (
        "Renewable Energy", "TECHNOLOGY",
        ["Category:Renewable energy", "Category:Solar power", "Category:Wind power", "Category:Hydroelectricity", "Category:Geothermal energy", "Category:Bioenergy"],
        ["renewable energy power", "solar photovoltaic power", "wind turbine farm", "hydroelectric dam power", "geothermal tidal energy", "biofuel biomass energy", "energy storage battery grid", "hydrogen fuel cell"],
    ),
    57: (
        "Demography & Population", "WORLD",
        ["Category:Demography", "Category:Population", "Category:Human migration", "Category:Urbanization", "Category:Census", "Category:Fertility"],
        ["demography population growth", "human migration diaspora", "urbanization megacity", "census vital statistics", "life expectancy aging", "demographic transition", "population density", "birth mortality rate"],
    ),
    58: (
        "Sociology & Social Structures", "HISTORY",
        ["Category:Sociology", "Category:Social concepts", "Category:Social institutions", "Category:Social stratification", "Category:Social movements", "Category:Sociological theories"],
        ["sociology social structure", "social stratification mobility", "family kinship institution", "social norm deviance", "social movement network", "urban rural sociology", "collective behavior", "bureaucracy social capital"],
    ),
    59: (
        "Psychology & Human Behavior", "BIOLOGY",
        ["Category:Psychology", "Category:Cognitive psychology", "Category:Social psychology", "Category:Developmental psychology", "Category:Emotion", "Category:Memory"],
        ["psychology human behavior", "cognitive bias perception", "memory attention learning", "developmental psychology", "social psychology conformity", "emotion motivation", "personality psychology", "sleep dream psychology"],
    ),
    60: (
        "Astronomy & Space Science", "ASTRONOMY",
        ["Category:Astronomy", "Category:Solar System", "Category:Stars", "Category:Galaxies", "Category:Spaceflight", "Category:Observational astronomy"],
        ["astronomy Solar System planet", "star nebula supernova", "galaxy Milky Way", "black hole pulsar", "space telescope observatory", "spacecraft mission Apollo", "exoplanet astrobiology", "eclipse comet asteroid"],
    ),

    # --- Tier 4: Batches 61..80 (longer 5k..10.7k word passages via same-topic stitching!) ---
    61: (
        "Politics & Government", "HISTORY",
        ["Category:Political science", "Category:Forms of government", "Category:Legislatures", "Category:Federalism", "Category:Political ideologies", "Category:Parliament"],
        ["political science government", "parliamentary presidential system", "federalism confederation", "political ideology", "cabinet legislature", "public governance", "election party system", "comparative politics"],
    ),
    62: (
        "Public Policy & Administration", "HISTORY",
        ["Category:Public policy", "Category:Public administration", "Category:Civil service", "Category:Regulation", "Category:Welfare economics", "Category:Urban policy"],
        ["public policy administration", "civil service bureaucracy", "health education policy", "regulatory governance", "fiscal policy budget", "welfare social policy", "policy analysis evaluation", "municipal administration"],
    ),
    63: (
        "International Relations", "HISTORY",
        ["Category:International relations", "Category:Diplomacy", "Category:International organizations", "Category:Treaties", "Category:United Nations", "Category:Geopolitics"],
        ["international relations theory", "diplomacy ambassador treaty", "United Nations peacekeeping", "geopolitics foreign policy", "European Union NATO", "international trade agreement", "sovereignty balance of power", "arms control diplomacy"],
    ),
    64: (
        "Military History & Strategy", "HISTORY",
        ["Category:Military history", "Category:Military strategy", "Category:Naval warfare", "Category:Sieges", "Category:Ancient warfare", "Category:Military technology"],
        ["military history strategy", "ancient classical warfare", "naval warfare fleet", "medieval siege fortification", "logistics military doctrine", "aviation warfare history", "historic decisive battle", "military theory Clausewitz"],
    ),
    65: (
        "Law & Legal Systems", "HISTORY",
        ["Category:Law", "Category:Legal systems", "Category:Common law", "Category:Civil law (legal system)", "Category:International law", "Category:Criminal law"],
        ["legal system jurisprudence", "common law civil law", "constitutional law court", "criminal contract tort law", "international maritime law", "intellectual property law", "evidence trial procedure", "Roman canon law"],
    ),
    66: (
        "Business & Entrepreneurship", "WORLD",
        ["Category:Business", "Category:Entrepreneurship", "Category:Strategic management", "Category:Corporate governance", "Category:Venture capital", "Category:Supply chain management"],
        ["business entrepreneurship startup", "strategic management", "corporate governance", "venture capital innovation", "supply chain operations", "business model ethics", "mergers acquisitions", "family business commerce"],
    ),
    67: (
        "Economics", "HISTORY",
        ["Category:Economics", "Category:Microeconomics", "Category:Economic history", "Category:Market (economics)", "Category:Economic theories", "Category:Behavioral economics"],
        ["economics supply demand", "microeconomics market structure", "behavioral economics", "game theory economics", "economic history", "classical Keynesian economics", "welfare elasticity", "monopoly competition"],
    ),
    68: (
        "Macroeconomics & Trade", "HISTORY",
        ["Category:Macroeconomics", "Category:International trade", "Category:Monetary policy", "Category:Central banks", "Category:Globalization", "Category:Economic crises"],
        ["macroeconomics GDP inflation", "international trade tariff", "central bank monetary policy", "fiscal policy debt", "exchange rate balance of payments", "recession depression crisis", "gold standard Bretton Woods", "globalization supply chain"],
    ),
    69: (
        "Ethics & Morality", "LITERATURE",
        ["Category:Ethics", "Category:Normative ethics", "Category:Applied ethics", "Category:Bioethics", "Category:Political philosophy", "Category:Moral psychology"],
        ["ethics moral philosophy", "utilitarianism deontology", "virtue ethics Stoicism", "bioethics medical ethics", "environmental ethics", "social contract justice", "applied business ethics", "moral relativism altruism"],
    ),
    70: (
        "Philosophy", "LITERATURE",
        ["Category:Philosophy", "Category:Branches of philosophy", "Category:Epistemology", "Category:Metaphysics", "Category:Eastern philosophy", "Category:Ancient Greek philosophy"],
        ["philosophy metaphysics epistemology", "ancient Greek philosophy", "Indian Buddhist Chinese philosophy", "rationalism empiricism", "existentialism phenomenology", "philosophy of mind", "philosophy of science", "aesthetics logic philosophy"],
    ),
    71: (
        "Biology", "BIOLOGY",
        ["Category:Biology", "Category:Cell biology", "Category:Evolutionary biology", "Category:Molecular biology", "Category:Developmental biology", "Category:Taxonomy (biology)"],
        ["biology cell theory", "evolutionary biology natural selection", "molecular biology protein", "developmental biology embryo", "taxonomy classification", "symbiosis homeostasis", "reproduction meiosis", "origin of life"],
    ),
    72: (
        "Chemistry", "ASTRONOMY",
        ["Category:Chemistry", "Category:Chemical elements", "Category:Chemical reactions", "Category:Organic chemistry", "Category:Inorganic chemistry", "Category:Periodic table"],
        ["chemistry periodic table", "chemical bond reaction", "acid base oxidation", "organic chemistry molecule", "inorganic metal crystal", "catalyst polymer", "electrochemistry thermodynamics", "history of chemistry"],
    ),
    73: (
        "Physics", "ASTRONOMY",
        ["Category:Physics", "Category:Classical mechanics", "Category:Electromagnetism", "Category:Thermodynamics", "Category:Optics", "Category:Condensed matter physics"],
        ["physics classical mechanics", "electromagnetism Maxwell light", "thermodynamics entropy heat", "optics wave refraction", "special general relativity", "fluid dynamics acoustics", "solid state physics", "history of physics"],
    ),
    74: (
        "Human Anatomy", "BIOLOGY",
        ["Category:Human anatomy", "Category:Skeletal system", "Category:Muscular system", "Category:Circulatory system", "Category:Nervous system", "Category:Digestive system"],
        ["human anatomy organ", "skeletal bone joint", "muscular system tendon", "heart circulatory vessel", "brain spinal cord anatomy", "respiratory lung anatomy", "digestive liver kidney", "eye ear sensory anatomy"],
    ),
    75: (
        "Human Physiology", "BIOLOGY",
        ["Category:Human physiology", "Category:Endocrinology", "Category:Cardiovascular physiology", "Category:Neurophysiology", "Category:Respiratory physiology", "Category:Metabolism"],
        ["human physiology homeostasis", "cardiac cycle blood pressure", "endocrine hormone gland", "metabolic respiration ATP", "renal kidney filtration", "synapse action potential", "thermoregulation circadian", "exercise muscle physiology"],
    ),
    76: (
        "Microbiology & Viruses", "BIOLOGY",
        ["Category:Microbiology", "Category:Bacteria", "Category:Viruses", "Category:Virology", "Category:Fungi", "Category:Protists"],
        ["microbiology bacteria cell", "virus virology capsid", "antibiotic resistance", "archaea extremophile", "bacteriophage microbiome", "fungus yeast mold", "protozoa parasite", "fermentation pathogen"],
    ),
    77: (
        "Medicine & Healthcare", "BIOLOGY",
        ["Category:Medicine", "Category:Medical specialties", "Category:Surgery", "Category:Public health", "Category:Epidemiology", "Category:History of medicine"],
        ["medicine healthcare system", "surgery anesthesia aseptic", "epidemiology infectious disease", "cardiology neurology oncology", "diagnostic imaging MRI", "vaccination public health", "history of medicine", "emergency medicine pediatrics"],
    ),
    78: (
        "Pharmacology & Medicines", "BIOLOGY",
        ["Category:Pharmacology", "Category:Drugs", "Category:Antibiotics", "Category:Vaccines", "Category:Pharmacokinetics", "Category:Toxicology"],
        ["pharmacology drug action", "antibiotic penicillin", "vaccine immunization", "analgesic anti-inflammatory", "pharmacokinetics metabolism", "toxicology antidote", "clinical trial medicine", "receptor agonist"],
    ),
    79: (
        "Biochemistry", "BIOLOGY",
        ["Category:Biochemistry", "Category:Proteins", "Category:Enzymes", "Category:Carbohydrates", "Category:Lipids", "Category:Nucleic acids"],
        ["biochemistry protein structure", "enzyme catalysis kinetics", "DNA RNA nucleic acid", "glycolysis Krebs cycle", "photosynthesis ATP synthesis", "lipid membrane bilayer", "amino acid peptide", "hemoglobin hormone biochemistry"],
    ),
    80: (
        "Genetics & Heredity", "BIOLOGY",
        ["Category:Genetics", "Category:DNA", "Category:Epigenetics", "Category:Genomics", "Category:Mutations", "Category:Population genetics"],
        ["genetics heredity Mendel", "DNA replication transcription", "gene expression mutation", "epigenetics chromatin", "chromosome genome project", "CRISPR genetic engineering", "population genetics drift", "genetic disorder inheritance"],
    ),

    # --- Tier 5: Batches 81..100 (long 10.7k..20k word passages via same-topic stitching!) ---
    81: (
        "Immunology", "BIOLOGY",
        ["Category:Immunology", "Category:Immune system", "Category:Antibodies", "Category:Vaccines", "Category:Autoimmune diseases", "Category:Cytokines"],
        ["immunology immune system", "antibody B cell T cell", "innate adaptive immunity", "vaccine immunology", "autoimmune allergy disease", "inflammation cytokine", "lymphatic organ spleen", "transplant immunology"],
    ),
    82: (
        "Neuroscience & Brain", "BIOLOGY",
        ["Category:Neuroscience", "Category:Brain", "Category:Cerebral cortex", "Category:Neurotransmitters", "Category:Cognitive neuroscience", "Category:Memory"],
        ["neuroscience human brain", "neuron synapse neurotransmitter", "cerebral cortex lobe", "hippocampus amygdala", "neuroplasticity learning", "consciousness sleep brain", "sensory visual cortex", "neurodegenerative disease"],
    ),
    83: (
        "Manufacturing & Materials Science", "TECHNOLOGY",
        ["Category:Materials science", "Category:Manufacturing", "Category:Alloys", "Category:Polymers", "Category:Ceramics", "Category:Composite materials"],
        ["materials science metallurgy", "manufacturing assembly line", "steel titanium alloy", "polymer composite ceramic", "semiconductor fabrication", "additive 3D printing", "heat treatment forging", "glass fiber carbon fiber"],
    ),
    84: (
        "Mining & Metallurgy", "TECHNOLOGY",
        ["Category:Metallurgy", "Category:Mining", "Category:Ores", "Category:Smelting", "Category:Steelmaking", "Category:Extractive metallurgy"],
        ["metallurgy smelting blast furnace", "mining mineral ore", "steelmaking Bessemer process", "copper bronze iron history", "gold silver extraction", "aluminum electrolysis", "coal underground mining", "metal casting welding"],
    ),
    85: (
        "Telecommunications & Internet", "TECHNOLOGY",
        ["Category:Telecommunications", "Category:Internet", "Category:Computer networking", "Category:Optical fiber", "Category:Wireless networking", "Category:Internet protocols"],
        ["telecommunications network", "Internet protocol TCP IP", "fiber optic submarine cable", "cellular 5G wireless", "radio satellite communication", "World Wide Web HTTP", "packet switching router", "telegraph telephone history"],
    ),
    86: (
        "Civil Engineering", "TECHNOLOGY",
        ["Category:Civil engineering", "Category:Structural engineering", "Category:Bridges", "Category:Dams", "Category:Tunnels", "Category:Geotechnical engineering"],
        ["civil structural engineering", "suspension arch bridge", "hydroelectric concrete dam", "tunnel boring engineering", "earthquake skyscraper engineering", "reinforced prestressed concrete", "water treatment aqueduct", "geotechnical foundation"],
    ),
    87: (
        "Mechanical Engineering", "TECHNOLOGY",
        ["Category:Mechanical engineering", "Category:Engines", "Category:Turbines", "Category:Fluid mechanics", "Category:Machine design", "Category:Thermodynamics"],
        ["mechanical engineering machine", "internal combustion steam engine", "gas steam turbine", "fluid mechanics aerodynamics", "gear bearing transmission", "HVAC refrigeration", "hydraulics pneumatics", "control system kinematics"],
    ),
    88: (
        "Electrical Engineering", "TECHNOLOGY",
        ["Category:Electrical engineering", "Category:Electric power", "Category:Electronics", "Category:Electrical circuits", "Category:Electric motors", "Category:Transformers"],
        ["electrical engineering power", "electric motor generator", "transformer substation grid", "alternating direct current", "semiconductor transistor diode", "analog digital circuit", "signal processing filter", "battery power electronics"],
    ),
    89: (
        "Chemical Engineering", "TECHNOLOGY",
        ["Category:Chemical engineering", "Category:Chemical processes", "Category:Distillation", "Category:Petrochemicals", "Category:Polymers", "Category:Catalysis"],
        ["chemical engineering process", "distillation filtration reactor", "Haber process ammonia", "catalysis petroleum refining", "polymer chemical synthesis", "electrolysis chlorine", "biochemical process plant", "heat exchanger mass transfer"],
    ),
    90: (
        "Environmental Engineering", "TECHNOLOGY",
        ["Category:Environmental engineering", "Category:Water treatment", "Category:Waste management", "Category:Air pollution control", "Category:Sustainability", "Category:Remediation"],
        ["environmental engineering", "wastewater water treatment", "air pollution scrubber", "recycling solid waste", "desalination drinking water", "soil bioremediation", "carbon capture storage", "green building sustainability"],
    ),
    91: (
        "Aerospace & Aviation", "TECHNOLOGY",
        ["Category:Aerospace engineering", "Category:Aviation", "Category:Aircraft", "Category:Spacecraft", "Category:Rocketry", "Category:Aerodynamics"],
        ["aerospace aviation aircraft", "aerodynamics lift airfoil", "jet rocket propulsion", "history of aviation Wright", "space shuttle satellite", "helicopter rotorcraft", "supersonic flight", "orbital mechanics launch"],
    ),
    92: (
        "Computer Science", "TECHNOLOGY",
        ["Category:Computer science", "Category:Algorithms", "Category:Computer architecture", "Category:Operating systems", "Category:Programming languages", "Category:Databases"],
        ["computer science algorithm", "operating system kernel", "computer architecture CPU", "programming language compiler", "relational database SQL", "data structure graph tree", "distributed computing cloud", "history of computing"],
    ),
    93: (
        "Software Engineering", "TECHNOLOGY",
        ["Category:Software engineering", "Category:Software development", "Category:Software testing", "Category:Version control", "Category:Software architecture", "Category:Agile software development"],
        ["software engineering architecture", "software testing debugging", "version control Git", "agile DevOps development", "object-oriented functional design", "open-source software", "software design pattern", "requirements lifecycle"],
    ),
    94: (
        "Cybersecurity & Privacy", "TECHNOLOGY",
        ["Category:Computer security", "Category:Cryptography", "Category:Network security", "Category:Malware", "Category:Privacy", "Category:Authentication"],
        ["cybersecurity computer security", "cryptography encryption key", "firewall intrusion detection", "malware ransomware phishing", "public-key RSA TLS", "authentication biometrics", "digital privacy anonymity", "vulnerability exploit"],
    ),
    95: (
        "Robotics & Automation", "TECHNOLOGY",
        ["Category:Robotics", "Category:Automation", "Category:Industrial robots", "Category:Control theory", "Category:Sensors", "Category:Autonomous vehicles"],
        ["robotics industrial robot", "automation control system", "autonomous vehicle drone", "humanoid surgical robot", "sensor actuator lidar", "computer vision SLAM", "mechatronics servo", "robot ethics future"],
    ),
    96: (
        "Data Science & Analytics", "TECHNOLOGY",
        ["Category:Data science", "Category:Data mining", "Category:Statistics", "Category:Big data", "Category:Data visualization", "Category:Information visualization"],
        ["data science analytics", "big data warehouse", "data mining clustering", "statistical inference probability", "data visualization chart", "business intelligence", "time series forecasting", "natural language processing"],
    ),
    97: (
        "Biotechnology", "BIOLOGY",
        ["Category:Biotechnology", "Category:Genetic engineering", "Category:Bioinformatics", "Category:Synthetic biology", "Category:Stem cells", "Category:Biomedical engineering"],
        ["biotechnology genetic engineering", "CRISPR gene therapy", "stem cell regenerative", "bioinformatics genomics", "synthetic biology cloning", "monoclonal antibody", "tissue engineering biomaterial", "GM crop agricultural biotech"],
    ),
    98: (
        "Nanotechnology", "TECHNOLOGY",
        [
            "Category:Nanotechnology", "Category:Nanomaterials", "Category:Carbon nanotubes",
            "Category:Graphene", "Category:Quantum dots", "Category:Molecular nanotechnology",
            "Category:Nanomedicine", "Category:Fullerenes", "Category:Molecular machines",
            "Category:Semiconductor device fabrication", "Category:Photolithography",
            "Category:Scanning probe microscopy", "Category:Colloid chemistry", "Category:Thin film",
            "Category:Surface chemistry",
        ],
        [
            "nanotechnology nanomaterial", "graphene carbon nanotube", "quantum dot nanoparticle",
            "nanomedicine drug delivery", "scanning tunneling microscope", "semiconductor lithography",
            "fullerene aerogel", "surface plasmon resonance", "atomic force microscopy",
            "molecular self-assembly", "chemical vapor deposition", "nanoelectronics memristor",
            "photolithography wafer fabrication", "gold nanoparticle colloid", "metamaterial photonic crystal",
            "thin film deposition",
        ],
    ),
    99: (
        "Artificial Intelligence", "TECHNOLOGY",
        ["Category:Artificial intelligence", "Category:Machine learning", "Category:Deep learning", "Category:Natural language processing", "Category:Computer vision", "Category:Neural networks"],
        ["artificial intelligence history", "machine learning neural network", "deep learning transformer", "natural language processing", "computer vision image recognition", "reinforcement learning", "expert system logic AI", "AI ethics safety"],
    ),
    100: (
        "Quantum Mechanics", "ASTRONOMY",
        ["Category:Quantum mechanics", "Category:Quantum physics", "Category:Quantum computing", "Category:Particle physics", "Category:Interpretations of quantum mechanics", "Category:Quantum field theory"],
        ["quantum mechanics physics", "wave function entanglement", "quantum computing qubit", "particle physics Standard Model", "superconductivity superfluidity", "photoelectric effect photon", "quantum field theory", "Heisenberg Schrodinger Bohr"],
    ),
}
