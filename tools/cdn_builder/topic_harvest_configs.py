#!/usr/bin/env python3
"""
v2 Curated Wikipedia Harvest Configs for ALL 100 Campaign Batches (1..100)
===========================================================================

Each entry in `TOPIC_HARVEST_CONFIGS` matches `curated_batches/topics_index.json`
verbatim and supplies real English Wikipedia Categories and focused search
queries so both Engine 1 (Parquet streaming) and Engine 2 (hardened API) harvest
100% on-topic, non-stub prose with ZERO random Project Gutenberg fallback.

Backward-compatible primary schema:
  TOPIC_HARVEST_CONFIGS[batchNumber] = (heading, theme, categories, queries)

Optional v2 metadata dictionaries (consumed by Step 31 pipeline upgrades):
  MUST_HAVE_TITLES[batchNumber]   = iconic curated article titles to prioritize
  SOURCE_PREFERENCES[batchNumber] = "simple_wiki_first" (Tier 1) | "en_wiki"
  CONTENT_RULES[batchNumber]      = "overview_only_no_copyrighted_book_text" | "clean_prose"
  SIBLING_EXCLUSION_GROUPS        = tuple groups sharing close domains for strict dedup
"""

from __future__ import annotations

import hashlib
import re
from typing import Dict, List, Tuple

HarvestConfig = Tuple[str, str, List[str], List[str]]

TOPIC_HARVEST_CONFIGS: Dict[int, HarvestConfig] = {
    # --- Tier 1: Batches 1..20 (Everyday Nature, Food & Fun; readable & iconic) ---
    1: (
        "Animals", "BIOLOGY",
        [
            "Category:Mammals", "Category:Carnivorans", "Category:Primates",
            "Category:Rodents", "Category:Ungulates", "Category:Marsupials",
            "Category:Reptiles", "Category:Amphibians", "Category:Domesticated animals",
        ],
        [
            "wild mammal species", "big cat carnivore", "herbivore savanna animal",
            "primate monkey ape", "bear wolf fox", "reptile lizard snake turtle",
            "amphibian frog salamander", "marsupial kangaroo koala",
            "farm domestic animal", "small mammal rodent rabbit",
        ],
    ),
    2: (
        "Birds", "BIOLOGY",
        [
            "Category:Birds", "Category:Birds of prey", "Category:Waterfowl",
            "Category:Parrots", "Category:Owls", "Category:Songbirds",
            "Category:Seabirds", "Category:Flightless birds",
        ],
        [
            "bird species habitat", "eagle hawk falcon raptor", "owl nocturnal bird",
            "parrot macaw cockatoo", "penguin flightless bird", "duck swan goose waterfowl",
            "songbird sparrow robin", "tropical colorful bird",
        ],
    ),
    3: (
        "Insects", "BIOLOGY",
        [
            "Category:Insects", "Category:Beetles", "Category:Butterflies",
            "Category:Moths", "Category:Ants", "Category:Bees",
            "Category:Dragonflies", "Category:Orthoptera",
        ],
        [
            "insect species biology", "butterfly moth lepidoptera", "honey bee bumblebee",
            "ant colony species", "beetle coleoptera", "dragonfly damselfly",
            "grasshopper cricket locust", "wasp hornet pollinator",
        ],
    ),
    4: (
        "Marine Life", "BIOLOGY",
        [
            "Category:Marine life", "Category:Marine mammals", "Category:Sharks",
            "Category:Cetaceans", "Category:Coral reefs", "Category:Cephalopods",
            "Category:Crustaceans", "Category:Marine fish",
        ],
        [
            "whale dolphin cetacean", "shark ray marine fish", "octopus squid cephalopod",
            "coral reef sea anemone", "sea turtle marine reptile", "jellyfish starfish echinoderm",
            "crab lobster crustacean", "ocean kelp deep sea creature",
        ],
    ),
    5: (
        "Trees", "BIOLOGY",
        [
            "Category:Trees", "Category:Conifers", "Category:Deciduous trees",
            "Category:Palms", "Category:Oaks", "Category:Pines",
            "Category:Tropical trees", "Category:Fruit trees",
        ],
        [
            "oak maple birch tree", "pine spruce cedar conifer", "banyan fig acacia tree",
            "palm coconut date tree", "redwood sequoia giant tree", "willow elm beech tree",
            "eucalyptus bamboo teak tree", "magnolia cherry blossom tree",
        ],
    ),
    6: (
        "Flowers", "BIOLOGY",
        [
            "Category:Flowers", "Category:Garden plants", "Category:Ornamental plants",
            "Category:Orchids", "Category:Roses", "Category:Asteraceae",
            "Category:Lilies", "Category:Flowering vines",
        ],
        [
            "rose tulip lily flower", "orchid lotus hibiscus flower", "sunflower daisy marigold",
            "jasmine lavender garden flower", "daffodil iris peony flower", "chrysanthemum dahlia bloom",
            "poppy violet primrose", "wildflower pollination nectar",
        ],
    ),
    7: (
        "Fruits and Vegetables", "BIOLOGY",
        [
            "Category:Fruits", "Category:Vegetables", "Category:Root vegetables",
            "Category:Leaf vegetables", "Category:Citrus", "Category:Berries",
            "Category:Tropical fruit", "Category:Edible legumes",
        ],
        [
            "apple mango banana orange fruit", "berry strawberry blueberry grape",
            "melon watermelon papaya fruit", "tomato potato carrot vegetable",
            "spinach cabbage lettuce leafy green", "broccoli cauliflower cucumber gourd",
            "onion garlic ginger spice vegetable", "pea bean lentil edible pod",
        ],
    ),
    8: (
        "Gardens", "BIOLOGY",
        [
            "Category:Gardens", "Category:Types of garden", "Category:Botanical gardens",
            "Category:Gardening", "Category:Landscape design", "Category:Greenhouses",
            "Category:Horticulture",
        ],
        [
            "botanical garden conservatory", "Japanese zen rock garden", "kitchen vegetable garden",
            "rose formal garden design", "composting soil mulching gardening", "greenhouse glasshouse plants",
            "bonsai terrarium indoor garden", "historic palace public garden",
        ],
    ),
    9: (
        "Forests", "BIOLOGY",
        [
            "Category:Forests", "Category:Rainforests", "Category:Temperate forests",
            "Category:Boreal forests", "Category:Mangroves", "Category:Cloud forests",
            "Category:Old-growth forests",
        ],
        [
            "tropical rainforest canopy", "Amazon Congo basin forest", "boreal taiga conifer forest",
            "temperate broadleaf woodland", "mangrove coastal forest", "bamboo cloud forest",
            "redwood national forest", "old growth forest ecosystem",
        ],
    ),
    10: (
        "Mountains", "WORLD",
        [
            "Category:Mountains", "Category:Mountain ranges", "Category:Seven Summits",
            "Category:Himalayas", "Category:Alps", "Category:Andes",
            "Category:Rocky Mountains", "Category:Glaciated peaks",
        ],
        [
            "Mount Everest K2 peak", "Himalayas Andes Alps range", "Rocky Mountains Appalachian",
            "alpine peak summit elevation", "mountain pass valley ridge", "glacier mountain climbing",
            "Kilimanjaro Denali Matterhorn", "famous mountain range geography",
        ],
    ),
    11: (
        "Rivers", "WORLD",
        [
            "Category:Rivers", "Category:Major rivers", "Category:Rivers of Asia",
            "Category:Rivers of Europe", "Category:Rivers of Africa", "Category:Rivers of the Americas",
            "Category:River deltas",
        ],
        [
            "Nile Amazon Yangtze river", "Ganges Indus Brahmaputra river", "Mississippi Danube Rhine river",
            "Congo Niger Zambezi river", "river delta tributary estuary", "waterfall canyon gorge river",
            "Mekong Tigris Euphrates river", "river basin floodplain",
        ],
    ),
    12: (
        "Lakes", "WORLD",
        [
            "Category:Lakes", "Category:Great Lakes", "Category:African Great Lakes",
            "Category:Crater lakes", "Category:Salt lakes", "Category:Alpine lakes",
            "Category:Lakes of Asia",
        ],
        [
            "Lake Baikal Superior Victoria", "Tanganyika Malawi Huron lake", "Caspian Dead Sea salt lake",
            "crater glacial alpine lake", "Lake Como Geneva Titicaca", "Dal Chilika Pangong lake",
            "freshwater lagoon reservoir", "lake ecosystem shoreline",
        ],
    ),
    13: (
        "Oceans", "WORLD",
        [
            "Category:Oceans", "Category:Seas", "Category:Ocean currents",
            "Category:Abyssal plains", "Category:Ocean trenches", "Category:Straits",
            "Category:Bays",
        ],
        [
            "Pacific Atlantic Indian ocean", "Arctic Southern polar ocean", "Mediterranean Caribbean Red Sea",
            "Gulf Stream ocean current", "Mariana Trench mid-ocean ridge", "tide wave tsunami ocean",
            "strait canal bay archipelago sea", "continental shelf oceanography",
        ],
    ),
    14: (
        "Islands", "WORLD",
        [
            "Category:Islands", "Category:Archipelagos", "Category:Volcanic islands",
            "Category:Coral islands", "Category:Atolls", "Category:Islands of the Pacific",
            "Category:Islands of the Mediterranean",
        ],
        [
            "Greenland Madagascar Borneo island", "Hawaii Galapagos Iceland island",
            "Bali Maldives Tahiti atoll", "archipelago volcanic coral island",
            "Sicily Crete Cyprus island", "Andaman Sri Lanka Java island",
            "Tasmania Newfoundland Ireland", "barrier tidal island",
        ],
    ),
    15: (
        "Deserts", "WORLD",
        [
            "Category:Deserts", "Category:Hot deserts", "Category:Cold deserts",
            "Category:Sand dunes", "Category:Oases", "Category:Deserts of Asia",
            "Category:Deserts of Africa",
        ],
        [
            "Sahara Arabian Gobi desert", "Kalahari Namib Atacama desert", "Thar Mojave Sonoran desert",
            "sand dune oasis mirage", "desert canyon mesa plateau", "arid steppe dryland biome",
            "desert adaptation cactus camel", "Antarctic polar desert",
        ],
    ),
    16: (
        "Volcanoes", "WORLD",
        [
            "Category:Volcanoes", "Category:Stratovolcanoes", "Category:Shield volcanoes",
            "Category:Calderas", "Category:Volcanic landforms", "Category:Active volcanoes",
            "Category:Geysers",
        ],
        [
            "Mount Vesuvius Fuji Etna volcano", "Krakatoa Kilauea Stromboli", "shield stratovolcano caldera",
            "lava magma crater ash", "geyser hot spring fumarole", "Yellowstone supervolcano",
            "Ring of Fire volcanic arc", "Pompeii volcanic eruption",
        ],
    ),
    17: (
        "Weather", "WORLD",
        [
            "Category:Weather", "Category:Clouds", "Category:Precipitation",
            "Category:Wind", "Category:Seasons", "Category:Optical atmospheric phenomena",
            "Category:Weather instruments",
        ],
        [
            "rain snow hail sleet precipitation", "cumulus cirrus stratus cloud", "rainbow aurora halo lightning",
            "monsoon trade wind breeze", "barometer thermometer anemometer", "fog mist dew frost humidity",
            "seasons summer winter autumn spring", "weather forecasting front",
        ],
    ),
    18: (
        "Natural Disasters", "WORLD",
        [
            "Category:Natural disasters", "Category:Earthquakes", "Category:Tropical cyclones",
            "Category:Tsunamis", "Category:Floods", "Category:Wildfires",
            "Category:Tornadoes", "Category:Landslides",
        ],
        [
            "earthquake seismic fault Richter", "hurricane typhoon cyclone storm", "tsunami ocean wave disaster",
            "tornado waterspout whirlwind", "flood flash flood drought famine", "wildfire forest fire",
            "avalanche landslide mudslide", "blizzard heat wave hailstorm",
        ],
    ),
    19: (
        "Everyday Tools", "TECHNOLOGY",
        [
            "Category:Hand tools", "Category:Woodworking tools", "Category:Gardening tools",
            "Category:Cutting tools", "Category:Measuring instruments", "Category:Fasteners",
            "Category:Power tools", "Category:Kitchen utensils",
        ],
        [
            "hammer screwdriver wrench pliers", "hand saw chisel plane file", "scissors knife blade axe",
            "tape measure ruler spirit level", "shovel rake hoe wheelbarrow", "drill clamp vise crowbar",
            "broom mop bucket household tool", "ladder pulley lever nail screw",
        ],
    ),
    20: (
        "Sports and Athletics", "WORLD",
        [
            "Category:Sports", "Category:Olympic sports", "Category:Ball games",
            "Category:Track and field", "Category:Racket sports", "Category:Water sports",
            "Category:Combat sports", "Category:Winter sports",
        ],
        [
            "cricket football hockey basketball", "tennis badminton table tennis",
            "swimming diving rowing sailing", "track and field running jumping",
            "boxing wrestling judo karate", "cycling gymnastics archery fencing",
            "baseball volleyball rugby golf", "skiing skating Olympic games",
        ],
    ),

    # --- Tier 2: Batches 21..40 (Stories, Arts, People & Places) ---
    21: (
        # IMPORTANT: Overview/info articles about famous books ONLY — zero copyrighted full text.
        "Books", "LITERATURE",
        [
            "Category:Books", "Category:Types of books", "Category:Bookbinding",
            "Category:Classic novels", "Category:Children's books", "Category:Reference works",
            "Category:Novels by genre", "Category:History of books",
        ],
        [
            "classic novel summary history", "encyclopedia dictionary atlas book",
            "children's literature famous book", "history of book printing binding",
            "science fiction fantasy novel overview", "mystery detective novel classic",
            "Pulitzer Booker prize winning novel", "world famous book cultural impact",
        ],
    ),
    22: (
        "Music", "LITERATURE",
        [
            "Category:Music", "Category:Musical genres", "Category:Classical music",
            "Category:Music theory", "Category:Singing", "Category:Choral music",
            "Category:Folk music", "Category:Popular music",
        ],
        [
            "classical symphony orchestra music", "jazz blues rock pop music genre",
            "music theory melody harmony rhythm", "folk traditional world music",
            "Hindustani Carnatic Indian music", "opera choir singing vocal music",
            "electronic hip hop reggae music", "musical notation tempo scale",
        ],
    ),
    23: (
        "Dance Forms", "LITERATURE",
        [
            "Category:Dance", "Category:Folk dances", "Category:Classical dance",
            "Category:Ballroom dance", "Category:Indian classical dance", "Category:Ballet",
            "Category:Latin dances", "Category:Street dance",
        ],
        [
            "ballet contemporary modern dance", "Bharatanatyam Kathak Odissi dance",
            "salsa tango waltz ballroom dance", "traditional folk ceremonial dance",
            "hip hop breakdance street dance", "flamenco tap Irish stepdance",
            "kabuki lion dragon traditional dance", "choreography social dance form",
        ],
    ),
    24: (
        "Musical Instruments", "LITERATURE",
        [
            "Category:Musical instruments", "Category:String instruments", "Category:Woodwind instruments",
            "Category:Brass instruments", "Category:Percussion instruments", "Category:Keyboard instruments",
            "Category:Indian musical instruments",
        ],
        [
            "piano organ harpsichord keyboard", "violin cello guitar sitar string",
            "flute clarinet saxophone oboe", "trumpet trombone French horn brass",
            "drum tabla timpani xylophone", "harp banjo ukulele mandolin",
            "accordion harmonica bagpipe", "synthesizer electric musical instrument",
        ],
    ),
    25: (
        "Painting and Visual Arts", "LITERATURE",
        [
            "Category:Painting", "Category:Art movements", "Category:Painting techniques",
            "Category:Renaissance painting", "Category:Impressionism", "Category:Printmaking",
            "Category:Drawing", "Category:Muralism",
        ],
        [
            "oil watercolor acrylic painting", "Renaissance Baroque painting art",
            "Impressionism Cubism Surrealism", "portrait landscape still life painting",
            "fresco mural charcoal pastel drawing", "woodcut etching engraving printmaking",
            "color theory brushwork canvas", "famous painting museum masterpiece",
        ],
    ),
    26: (
        "Sculptures", "LITERATURE",
        [
            "Category:Sculpture", "Category:Sculpture techniques", "Category:Statues",
            "Category:Ancient Greek sculptures", "Category:Carving", "Category:Monumental sculptures",
            "Category:Bronze sculptures",
        ],
        [
            "marble bronze stone sculpture", "ancient Greek Roman statue",
            "relief carving bust monument", "Statue of Liberty David sculpture",
            "Terracotta Army colossal statue", "wood ivory clay sculpting",
            "kinetic abstract modern sculpture", "lost-wax casting sculpting",
        ],
    ),
    27: (
        "Cinema and Filmmaking", "LITERATURE",
        [
            "Category:Filmmaking", "Category:Film genres", "Category:Cinematography",
            "Category:Film history", "Category:Film editing", "Category:Film production",
            "Category:Silent film",
        ],
        [
            "cinema filmmaking movie production", "cinematography camera lighting lens",
            "film editing montage sound design", "silent film golden age Hollywood",
            "documentary drama thriller film genre", "screenwriting directing storyboarding",
            "Academy Awards Cannes film festival", "special visual effects cinema",
        ],
    ),
    28: (
        "Animation and Comics", "LITERATURE",
        [
            "Category:Animation", "Category:Animation techniques", "Category:Comics",
            "Category:Manga", "Category:Comic strips", "Category:Graphic novels",
            "Category:Anime",
        ],
        [
            "hand-drawn cel stop motion animation", "computer CGI 3D animation",
            "comic book superhero strip history", "manga anime Japanese animation",
            "graphic novel storyboard cartoon", "claymation puppet animation",
            "flipbook rotoscoping keyframe", "comic artist ink lettering panel",
        ],
    ),
    29: (
        "Festivals and Celebrations", "WORLD",
        [
            "Category:Festivals", "Category:Cultural festivals", "Category:Harvest festivals",
            "Category:Religious festivals", "Category:New Year celebrations", "Category:Carnivals",
            "Category:Spring festivals",
        ],
        [
            "Diwali Holi Eid Christmas festival", "New Year Lunar Thanksgiving harvest",
            "Carnival Mardi Gras Rio Venice", "lantern music film cultural festival",
            "Easter Halloween Hanukkah holiday", "Oktoberfest Songkran Navaratri",
            "solstice spring autumn celebration", "traditional parade fireworks festival",
        ],
    ),
    30: (
        "Culture and Traditions", "WORLD",
        [
            "Category:Culture", "Category:Traditions", "Category:Etiquette",
            "Category:Customs", "Category:Rites of passage", "Category:Tea culture",
            "Category:Intangible Cultural Heritage of Humanity",
        ],
        [
            "cultural tradition custom heritage", "social etiquette greeting hospitality",
            "wedding marriage ceremony tradition", "tea ceremony coffee culture",
            "coming of age rite of passage", "folk custom naming tradition",
            "cultural clothing headgear custom", "UNESCO intangible heritage",
        ],
    ),
    31: (
        "Handicrafts and Folk Art", "LITERATURE",
        [
            "Category:Handicrafts", "Category:Folk art", "Category:Pottery",
            "Category:Basket weaving", "Category:Embroidery", "Category:Glassblowing",
            "Category:Origami", "Category:Quilting",
        ],
        [
            "pottery ceramic porcelain craft", "embroidery weaving tapestry textile",
            "basket weaving bamboo rattan craft", "woodcarving inlay lacquerware",
            "glassblowing stained glass beadwork", "origami paper folding calligraphy",
            "quilting knitting crochet lacework", "traditional artisan folk craft",
        ],
    ),
    32: (
        "Biographies", "HISTORY",
        [
            "Category:Scientists", "Category:Inventors", "Category:Writers",
            "Category:Composers", "Category:Artists", "Category:Philosophers",
            "Category:Physicists", "Category:Mathematicians",
        ],
        [
            "Albert Einstein Marie Curie Isaac Newton", "Leonardo da Vinci Galileo Galilei",
            "William Shakespeare Charles Dickens", "Mozart Beethoven Bach composer",
            "Nikola Tesla Thomas Edison inventor", "Ada Lovelace Alan Turing scientist",
            "Mahatma Gandhi Nelson Mandela leader", "Florence Nightingale Rosalind Franklin",
        ],
    ),
    33: (
        "Exploration", "HISTORY",
        [
            "Category:Exploration", "Category:Explorers", "Category:Age of Discovery",
            "Category:Polar exploration", "Category:Expeditions", "Category:Underwater exploration",
            "Category:Mountaineering",
        ],
        [
            "Age of Discovery sea voyage", "Arctic Antarctic polar expedition",
            "Marco Polo Ibn Battuta traveler", "Magellan Vasco da Gama Columbus",
            "Roald Amundsen Shackleton polar", "Silk Road overland exploration",
            "deep sea submersible expedition", "cartography navigation explorer",
        ],
    ),
    34: (
        "Inventions", "TECHNOLOGY",
        [
            "Category:Inventions", "Category:Ancient inventions", "Category:19th-century inventions",
            "Category:20th-century inventions", "Category:Writing implements", "Category:Optical instruments",
            "Category:Communication devices",
        ],
        [
            "printing press compass wheel paper", "steam engine telegraph telephone",
            "light bulb radio television camera", "bicycle airplane automobile invention",
            "microscope telescope barometer clock", "zipper refrigerator washing machine",
            "battery transistor microchip laser", "sewing machine typewriter pen",
        ],
    ),
    35: (
        "Journalism and Mass Media", "WORLD",
        [
            "Category:Journalism", "Category:Mass media", "Category:Newspapers",
            "Category:Radio broadcasting", "Category:Television news", "Category:Photojournalism",
            "Category:Magazines",
        ],
        [
            "journalism news reporting press", "newspaper magazine publishing",
            "radio television broadcast media", "investigative photojournalism",
            "editorial column interview ethics", "freedom of the press media",
            "news agency wire service", "digital podcast online journalism",
        ],
    ),
    36: (
        "Advertising and Marketing", "WORLD",
        [
            "Category:Advertising", "Category:Marketing", "Category:Branding",
            "Category:Public relations", "Category:Market research", "Category:Digital marketing",
            "Category:Consumer behavior",
        ],
        [
            "advertising campaign billboard poster", "brand identity logo trademark",
            "marketing strategy market research", "public relations media communication",
            "consumer behavior retail promotion", "digital social media marketing",
            "packaging product placement", "slogan jingle commercial",
        ],
    ),
    37: (
        "Libraries", "HISTORY",
        [
            "Category:Libraries", "Category:National libraries", "Category:Ancient libraries",
            "Category:Public libraries", "Category:Academic libraries", "Category:Library science",
            "Category:Archives",
        ],
        [
            "Library of Alexandria ancient library", "British Library Congress national",
            "public university research library", "Dewey Decimal cataloging classification",
            "manuscript archive rare books", "digital library open access",
            "Bodleian Vatican New York Library", "librarianship preservation",
        ],
    ),
    38: (
        "Museums", "HISTORY",
        [
            "Category:Museums", "Category:Art museums and galleries", "Category:National museums",
            "Category:Natural history museums", "Category:Science museums", "Category:History museums",
            "Category:Museology",
        ],
        [
            "Louvre British Museum Metropolitan", "natural history science museum",
            "Smithsonian Prado Uffizi gallery", "archaeology maritime museum",
            "museum curation exhibition conservation", "open air living history museum",
            "planetarium botanical conservatory", "national heritage museum",
        ],
    ),
    39: (
        "National Parks", "WORLD",
        [
            "Category:National parks", "Category:National parks of the United States",
            "Category:National parks of India", "Category:National parks of Africa",
            "Category:Biosphere reserves", "Category:World Heritage Sites", "Category:Marine protected areas",
        ],
        [
            "Yellowstone Yosemite Grand Canyon park", "Serengeti Kruger Masai Mara",
            "Jim Corbett Kaziranga Sundarbans", "Galapagos Banf Fiordland park",
            "biosphere reserve wildlife sanctuary", "UNESCO natural heritage site",
            "protected wilderness conservation park", "Great Barrier Reef marine park",
        ],
    ),
    40: (
        "Cities", "WORLD",
        [
            "Category:Cities", "Category:Capital cities", "Category:World cities",
            "Category:Megacities", "Category:Ancient cities", "Category:Port cities",
            "Category:Urban districts",
        ],
        [
            "London Paris Tokyo New York city", "Rome Athens Istanbul Cairo city",
            "Mumbai Delhi Singapore Sydney", "capital megacity metropolitan area",
            "Venice Amsterdam Kyoto Prague", "Rio Buenos Aires Cape Town",
            "historic walled port city", "urban skyline neighborhood plaza",
        ],
    ),

    # --- Tier 3: Batches 41..60 (World, Heritage, Society & Body) ---
    41: (
        "Railways", "TECHNOLOGY",
        [
            "Category:Rail transport", "Category:Locomotives", "Category:High-speed rail",
            "Category:Rapid transit", "Category:Famous trains", "Category:Railway stations",
            "Category:History of rail transport",
        ],
        [
            "steam diesel electric locomotive", "high-speed rail Shinkansen TGV",
            "subway metro underground transit", "Trans-Siberian Orient Express train",
            "railroad track gauge signaling", "railway bridge tunnel viaduct",
            "historic railway station terminal", "maglev monorail tramway",
        ],
    ),
    42: (
        "Tourism and Hospitality", "WORLD",
        [
            "Category:Tourism", "Category:Types of tourism", "Category:Hospitality industry",
            "Category:Hotels", "Category:Ecotourism", "Category:Tourist attractions",
            "Category:Travel",
        ],
        [
            "tourism hospitality hotel resort", "ecotourism sustainable travel",
            "cultural heritage pilgrimage tourism", "backpacking hostel adventure travel",
            "cruise ship aviation tourism", "national landmark tourist destination",
            "culinary wellness medical tourism", "travel guide agency hospitality",
        ],
    ),
    43: (
        "Space", "ASTRONOMY",
        [
            "Category:Outer space", "Category:Solar System", "Category:Planets",
            "Category:Stars", "Category:Galaxies", "Category:Space exploration",
            "Category:Spacecraft", "Category:Astronomical phenomena",
        ],
        [
            "Solar System Sun planet moon", "Mars Jupiter Saturn Venus Mercury",
            "galaxy Milky Way nebula star", "black hole supernova pulsar",
            "Apollo ISS Hubble James Webb", "rocket spacecraft satellite orbit",
            "asteroid comet meteor eclipse", "astronaut spacewalk exoplanet",
        ],
    ),
    44: (
        "Architecture and Landmarks", "HISTORY",
        [
            "Category:Architectural styles", "Category:Monuments and memorials", "Category:Skyscrapers",
            "Category:Cathedrals", "Category:Palaces", "Category:Ancient architecture",
            "Category:Architectural elements",
        ],
        [
            "Taj Mahal Eiffel Tower Colosseum", "Gothic Baroque Classical architecture",
            "Parthenon Angkor Wat Petra", "dome arch vault column facade",
            "skyscraper modernist brutalist", "Mughal Islamic Byzantine architecture",
            "cathedral mosque temple pagoda", "Great Wall Machu Picchu landmark",
        ],
    ),
    45: (
        "Castles and Fortifications", "HISTORY",
        [
            "Category:Castles", "Category:Fortifications", "Category:Hill forts",
            "Category:Citadels", "Category:Forts in India", "Category:Defensive walls",
            "Category:Medieval castles", "Category:Castles in England",
            "Category:Castles in Scotland", "Category:Castles in France",
            "Category:Castles in Germany", "Category:Castles in Spain",
            "Category:Castles in Japan", "Category:Castles in Ireland",
            "Category:Castles in Italy", "Category:Bastion forts",
            "Category:Forts in the United States", "Category:Kremlins",
        ],
        [
            "medieval stone castle keep moat", "fortress citadel bastion rampart",
            "Mehrangarh Amber Golconda fort", "Windsor Edinburgh Neuschwanstein",
            "star fort bunker city wall", "hill fort drawbridge battlement",
            "siege warfare castle architecture", "Crusader castle tower",
            "Japanese castle Himeji Osaka", "French chateau fortress Loire",
            "Spanish alcazar moorish castle", "coastal fort military fortification",
        ],
    ),
    46: (
        "Prehistory and Stone Age", "HISTORY",
        [
            "Category:Prehistory", "Category:Stone Age", "Category:Paleolithic",
            "Category:Neolithic", "Category:Mesolithic", "Category:Prehistoric art",
            "Category:Megalithic monuments", "Category:Bronze Age",
        ],
        [
            "Paleolithic Mesolithic Neolithic", "Stone Age flint tool fire",
            "cave painting Lascaux Altamira", "hunter-gatherer early farming",
            "Stonehenge megalith dolmen", "Bronze Age Iron Age transition",
            "Neolithic Revolution settlement", "human evolution prehistory",
        ],
    ),
    47: (
        "Education and Pedagogy", "HISTORY",
        [
            "Category:Education", "Category:Pedagogy", "Category:Universities",
            "Category:Educational psychology", "Category:Curriculum", "Category:Literacy",
            "Category:Educational technology",
        ],
        [
            "pedagogy teaching learning method", "primary secondary higher education",
            "curriculum assessment literacy", "Montessori Socratic experiential learning",
            "university academy school history", "distance online e-learning",
            "special vocational education", "educational philosophy psychology",
        ],
    ),
    48: (
        "Civics and Citizenship", "HISTORY",
        [
            "Category:Civics", "Category:Citizenship", "Category:Democracy",
            "Category:Elections", "Category:Local government", "Category:Public participation",
            "Category:Constitutions",
        ],
        [
            "citizenship civic duty voting", "democracy election suffrage ballot",
            "local municipal civic government", "constitution rule of law rights",
            "civic education public service", "parliamentary presidential system",
            "civil society volunteerism", "taxation public goods governance",
        ],
    ),
    49: (
        "Human Rights", "HISTORY",
        [
            "Category:Human rights", "Category:Civil rights and liberties", "Category:Human rights treaties",
            "Category:Freedom of speech", "Category:Children's rights", "Category:Workers' rights",
            "Category:Human rights activists",
        ],
        [
            "Universal Declaration Human Rights", "civil liberties freedom speech",
            "gender equality voting rights", "children's labor refugee rights",
            "Geneva Convention humanitarian law", "anti-discrimination social justice",
            "right to education privacy", "human rights movement treaty",
        ],
    ),
    50: (
        "Ecosystems", "BIOLOGY",
        [
            "Category:Ecosystems", "Category:Biomes", "Category:Food chains",
            "Category:Ecological processes", "Category:Habitats", "Category:Wetlands",
            "Category:Grasslands",
        ],
        [
            "ecosystem food web trophic level", "savanna tundra steppe grassland",
            "wetland marsh swamp estuary biome", "biodiversity keystone species niche",
            "symbiosis mutualism predation", "ecological succession nutrient cycle",
            "carbon nitrogen water cycle", "freshwater alpine desert biome",
        ],
    ),
    51: (
        "Environmental Conservation", "BIOLOGY",
        [
            "Category:Environmental conservation", "Category:Wildlife conservation", "Category:Endangered species",
            "Category:Pollution", "Category:Sustainability", "Category:Habitat restoration",
            "Category:Climate change mitigation",
        ],
        [
            "wildlife habitat conservation", "endangered species protection",
            "reforestation afforestation restoration", "sustainability circular economy recycling",
            "air water plastic pollution control", "climate change mitigation carbon",
            "wetland coral reef conservation", "biodiversity reserve corridor",
        ],
    ),
    52: (
        "Agriculture and Agronomy", "BIOLOGY",
        [
            "Category:Agriculture", "Category:Agronomy", "Category:Crops",
            "Category:Irrigation", "Category:Soil science", "Category:Organic farming",
            "Category:Plant breeding",
        ],
        [
            "crop rotation tillage agronomy", "rice wheat maize grain farming",
            "irrigation drip canal agriculture", "soil fertility compost fertilizer",
            "organic sustainable permaculture", "Green Revolution plant breeding",
            "hydroponics greenhouse agriculture", "pest management agroforestry",
        ],
    ),
    53: (
        "Geography", "WORLD",
        [
            "Category:Geography", "Category:Physical geography", "Category:Human geography",
            "Category:Landforms", "Category:Cartography", "Category:Continents",
            "Category:Geopolitics", "Category:Climate zones",
        ],
        [
            "physical human geography landform", "continent peninsula plateau canyon",
            "cartography map projection atlas", "latitude longitude time zone",
            "climate zone equatorial temperate", "watershed basin strait isthmus",
            "population migration settlement", "regional geography borders",
        ],
    ),
    54: (
        "Geology and Earth Science", "WORLD",
        [
            "Category:Geology", "Category:Earth sciences", "Category:Plate tectonics",
            "Category:Minerals", "Category:Rocks", "Category:Stratigraphy",
            "Category:Geomorphology",
        ],
        [
            "plate tectonics continental drift", "igneous sedimentary metamorphic rock",
            "mineral crystal quartz granite", "erosion weathering glaciation",
            "stratigraphy geological timescale", "fossilization paleontology earth",
            "seismology mantle crust core", "karst cave canyon landform",
        ],
    ),
    55: (
        "Human Anatomy", "BIOLOGY",
        [
            "Category:Human anatomy", "Category:Human organs", "Category:Skeletal system",
            "Category:Muscular system", "Category:Circulatory system", "Category:Respiratory system",
            "Category:Digestive system",
        ],
        [
            "heart lung liver kidney organ", "human skeleton bone joint skull",
            "muscle tendon ligament anatomy", "artery vein blood circulation",
            "digestive stomach intestine pancreas", "skin sensory eye ear anatomy",
            "endocrine thyroid adrenal gland", "respiratory trachea diaphragm",
        ],
    ),
    56: (
        "Medicine and Healthcare", "BIOLOGY",
        [
            "Category:Medicine", "Category:Healthcare", "Category:Medical specialties",
            "Category:Medical diagnosis", "Category:Surgery", "Category:Vaccines",
            "Category:Public health",
        ],
        [
            "clinical medicine diagnosis therapy", "surgery anesthesia medical device",
            "vaccine antibiotic immunization", "cardiology oncology pediatrics",
            "hospital nursing primary healthcare", "epidemiology public health sanitation",
            "radiology MRI ultrasound imaging", "history of medicine Hippocrates",
        ],
    ),
    57: (
        "Neuroscience", "BIOLOGY",
        [
            "Category:Neuroscience", "Category:Brain", "Category:Neuroanatomy",
            "Category:Neurotransmitters", "Category:Cognitive neuroscience", "Category:Sensory systems",
            "Category:Memory",
        ],
        [
            "neuron synapse action potential", "cerebral cortex hippocampus amygdala",
            "dopamine serotonin neurotransmitter", "neuroplasticity memory learning",
            "sleep circadian rhythm brain", "visual auditory sensory cortex",
            "brainstem cerebellum nervous system", "cognitive neuroscience EEG MRI",
        ],
    ),
    58: (
        "Psychology and Human Behavior", "BIOLOGY",
        [
            "Category:Psychology", "Category:Cognitive psychology", "Category:Social psychology",
            "Category:Developmental psychology", "Category:Personality", "Category:Emotion",
            "Category:Motivation",
        ],
        [
            "cognitive bias perception attention", "memory conditioning behaviorism",
            "social psychology conformity empathy", "child developmental attachment",
            "personality traits emotion regulation", "motivation habit formation",
            "psychotherapy counseling mental health", "consciousness decision making",
        ],
    ),
    59: (
        "Sociology and Social Structures", "HISTORY",
        [
            "Category:Sociology", "Category:Social institutions", "Category:Social stratification",
            "Category:Sociological theories", "Category:Community", "Category:Cultural sociology",
            "Category:Family",
        ],
        [
            "social structure institution norm", "class stratification mobility society",
            "family kinship marriage sociology", "urbanization community social capital",
            "Durkheim Weber Marx sociology", "social movement collective behavior",
            "deviance socialization identity", "demographic transition inequality",
        ],
    ),
    60: (
        "Indian History", "HISTORY",
        [
            "Category:History of India", "Category:Ancient India", "Category:Medieval India",
            "Category:Indus Valley Civilization", "Category:Mughal Empire", "Category:Indian independence movement",
            "Category:Dynasties of India",
        ],
        [
            "Indus Valley Harappa Mohenjo-daro", "Maurya Gupta Chola Empire",
            "Ashoka Chandragupta Akbar Shivaji", "Mughal Delhi Sultanate Maratha",
            "Vijayanagara Pallava Rajputs", "Indian independence movement 1857",
            "Vedic period Sangam literature", "British Raj partition India",
        ],
    ),

    # --- Tier 4: Batches 61..80 (History, Law, Economy & Engineering) ---
    61: (
        "World History", "HISTORY",
        [
            "Category:World history", "Category:Empires", "Category:Historical eras",
            "Category:Trade routes", "Category:Revolutions", "Category:History by continent",
            "Category:Global trade",
        ],
        [
            "Silk Road maritime trade history", "empire dynasty global history",
            "Renaissance Enlightenment revolution", "colonialism decolonization era",
            "world historical turning point", "pandemic plague historical impact",
            "migration settlement civilization", "diplomacy treaty world order",
        ],
    ),
    62: (
        "Ancient Civilizations", "HISTORY",
        [
            "Category:Ancient civilizations", "Category:Ancient Egypt", "Category:Mesopotamia",
            "Category:Ancient Greece", "Category:Ancient Rome", "Category:Ancient China",
            "Category:Maya civilization",
        ],
        [
            "Ancient Egypt pharaoh pyramid", "Mesopotamia Sumer Babylon Assyria",
            "Ancient Greece Athens Sparta", "Roman Republic Empire senator",
            "Han Shang Zhou Ancient China", "Maya Inca Aztec civilization",
            "Phoenicia Carthage Persia", "cuneiform hieroglyphics ancient",
        ],
    ),
    63: (
        "Medieval History", "HISTORY",
        [
            "Category:Middle Ages", "Category:Byzantine Empire", "Category:Islamic Golden Age",
            "Category:Crusades", "Category:Feudalism", "Category:Vikings",
            "Category:Mongol Empire",
        ],
        [
            "Byzantine Constantinople Justinian", "feudalism knight chivalry manor",
            "Islamic Golden Age Baghdad Cordoba", "Viking Norse expansion raid",
            "Mongol Empire Genghis Khan", "Crusades Magna Carta guild",
            "Black Death medieval Europe", "Song Tang dynasty medieval",
        ],
    ),
    64: (
        "Modern History", "HISTORY",
        [
            "Category:Modern history", "Category:Age of Enlightenment", "Category:French Revolution",
            "Category:American Revolution", "Category:19th-century history", "Category:World War I",
            "Category:World War II",
        ],
        [
            "Enlightenment scientific revolution", "French American Revolution republic",
            "Napoleonic Wars Congress Vienna", "Meiji Restoration unification",
            "World War I trench diplomacy", "World War II Allied Axis",
            "United Nations decolonization", "20th century social transformation",
        ],
    ),
    65: (
        "Industrial Revolution and Modernization", "HISTORY",
        [
            "Category:Industrial Revolution", "Category:Industrial history", "Category:Steam power",
            "Category:Textile industry history", "Category:Factory system", "Category:Modernization",
            "Category:Economic history", "Category:Technological change",
        ],
        [
            "Industrial Revolution steam engine", "spinning jenny power loom textile",
            "factory system assembly line", "coal iron steel Bessemer",
            "canal railway urbanization boom", "telegraph electrification Second Industrial",
            "labor union factory reform", "economic modernization industrialization",
        ],
    ),
    66: (
        "Cold War and Geopolitics", "HISTORY",
        [
            "Category:Cold War", "Category:Geopolitics", "Category:Space Race",
            "Category:Nuclear proliferation", "Category:NATO", "Category:Diplomatic history",
            "Category:Proxy wars", "Category:International security",
        ],
        [
            "Cold War Iron Curtain Berlin Wall", "NATO Warsaw Pact bipolarity",
            "Space Race Sputnik Apollo", "Cuban Missile Crisis detente",
            "nuclear deterrence arms control", "Non-Aligned Movement diplomacy",
            "Marshall Plan containment doctrine", "geopolitics sovereignty strategy",
        ],
    ),
    67: (
        "Military History and Strategy", "HISTORY",
        [
            "Category:Military history", "Category:Military strategy", "Category:Military tactics",
            "Category:Naval history", "Category:Ancient warfare", "Category:Military theory",
            "Category:Sieges",
        ],
        [
            "military strategy tactics doctrine", "Sun Tzu Clausewitz warfare",
            "ancient naval galley trireme", "logistics intelligence espionage",
            "siege fortification artillery", "cavalry infantry formation",
            "aviation radar naval carrier", "decisive battle military campaign",
        ],
    ),
    68: (
        "Politics and Government", "HISTORY",
        [
            "Category:Politics", "Category:Political science", "Category:Forms of government",
            "Category:Political ideologies", "Category:Legislatures", "Category:Executive branches",
            "Category:Public administration",
        ],
        [
            "political science governance state", "democracy republic monarchy",
            "parliament cabinet legislature", "federalism separation of powers",
            "political ideology liberalism", "bureaucracy public administration",
            "electoral system coalition party", "foreign policy diplomacy",
        ],
    ),
    69: (
        "Law and Legal Systems", "HISTORY",
        [
            "Category:Law", "Category:Legal systems", "Category:Constitutional law",
            "Category:Criminal law", "Category:Contract law", "Category:International law",
            "Category:Jurisprudence",
        ],
        [
            "common law civil law legal system", "constitutional judicial review court",
            "criminal procedure evidence trial", "contract tort property law",
            "intellectual property patent copyright", "international treaty law sea",
            "jurisprudence rule of law ethics", "supreme court precedent verdict",
        ],
    ),
    70: (
        "Economics", "HISTORY",
        [
            "Category:Economics", "Category:Macroeconomics", "Category:Microeconomics",
            "Category:Monetary economics", "Category:International trade", "Category:Economic theories",
            "Category:Finance",
        ],
        [
            "supply demand market equilibrium", "GDP inflation unemployment fiscal",
            "central bank monetary policy", "international trade tariff currency",
            "Keynesian classical behavioral economics", "game theory monopoly competition",
            "banking credit stock market", "development poverty inequality",
        ],
    ),
    71: (
        "Manufacturing and Materials Science", "TECHNOLOGY",
        [
            "Category:Materials science", "Category:Manufacturing", "Category:Alloys",
            "Category:Polymers", "Category:Ceramics", "Category:Composite materials",
            "Category:Industrial processes", "Category:Semiconductor fabrication",
        ],
        [
            "steel aluminum titanium alloy", "polymer plastic elastomer composite",
            "casting forging welding machining", "injection molding additive manufacturing",
            "glass ceramic refractory material", "fatigue corrosion tensile strength",
            "lean manufacturing quality control", "carbon fiber superconducting material",
        ],
    ),
    72: (
        "Mining and Metallurgy", "TECHNOLOGY",
        [
            "Category:Mining", "Category:Metallurgy", "Category:Ores",
            "Category:Smelting", "Category:Mineral processing", "Category:Coal mining",
            "Category:Extractive metallurgy", "Category:Metalworking",
        ],
        [
            "iron copper gold silver ore", "smelting blast furnace refining",
            "open-pit underground shaft mining", "hydrometallurgy electrolysis ore",
            "heat treatment annealing quenching", "rare earth lithium mining",
            "flotation leaching mineral processing", "metallurgy bronze iron steel",
        ],
    ),
    73: (
        "History of Technology and Engineering", "TECHNOLOGY",
        [
            "Category:History of technology", "Category:History of engineering", "Category:History of computing",
            "Category:History of electricity", "Category:History of aviation", "Category:History of telecommunications",
            "Category:Ancient engineering", "Category:History of science and technology",
        ],
        [
            "history of engineering aqueduct arch", "history of electricity dynamo grid",
            "history of computing Babbage ENIAC", "printing telegraph radio evolution",
            "Wright brothers aviation history", "industrial automation transistor",
            "maritime compass navigation history", "ancient Roman Chinese engineering",
        ],
    ),
    74: (
        "Telecommunications and Internet", "TECHNOLOGY",
        [
            "Category:Telecommunications", "Category:Internet", "Category:Computer networks",
            "Category:Wireless networking", "Category:Optical fiber", "Category:Satellite communications",
            "Category:Network protocols",
        ],
        [
            "Internet TCP IP DNS HTTP protocol", "optical fiber submarine cable",
            "cellular 4G 5G wireless network", "Wi-Fi Bluetooth radio frequency",
            "satellite communication transponder", "routing switching packet network",
            "telephony VoIP broadband modem", "broadcast modulation antenna",
        ],
    ),
    75: (
        "Renewable Energy", "TECHNOLOGY",
        [
            "Category:Renewable energy", "Category:Solar energy", "Category:Wind power",
            "Category:Hydroelectricity", "Category:Geothermal energy", "Category:Bioenergy",
            "Category:Energy storage",
        ],
        [
            "solar photovoltaic concentrated thermal", "wind turbine offshore onshore",
            "hydroelectric dam pumped storage", "geothermal binary power plant",
            "tidal wave marine energy", "biomass biogas biofuel energy",
            "battery grid energy storage", "hydrogen fuel cell green energy",
        ],
    ),
    76: (
        "Civil Engineering", "TECHNOLOGY",
        [
            "Category:Civil engineering", "Category:Structural engineering", "Category:Geotechnical engineering",
            "Category:Water resources engineering", "Category:Transportation engineering", "Category:Concrete",
            "Category:Foundations (engineering)", "Category:Bridges",
        ],
        [
            "structural load beam truss arch", "reinforced prestressed concrete",
            "geotechnical soil foundation piling", "dam levee canal spillway design",
            "highway pavement traffic engineering", "earthquake seismic building design",
            "suspension cable-stayed bridge", "tunnel boring urban drainage",
        ],
    ),
    77: (
        "Mechanical Engineering", "TECHNOLOGY",
        [
            "Category:Mechanical engineering", "Category:Thermodynamics", "Category:Mechanisms (engineering)",
            "Category:Engines", "Category:Turbines", "Category:Robotics",
            "Category:Machine elements", "Category:Heat transfer",
        ],
        [
            "internal combustion diesel engine", "steam gas turbine jet propulsion",
            "gear bearing shaft cam linkage", "thermodynamics heat engine cycle",
            "HVAC refrigeration compressor", "finite element stress vibration",
            "hydraulic pneumatic actuator", "tribology lubrication CNC",
        ],
    ),
    78: (
        "Electrical Engineering", "TECHNOLOGY",
        [
            "Category:Electrical engineering", "Category:Electric power", "Category:Electronics",
            "Category:Signal processing", "Category:Control theory", "Category:Electric motors",
            "Category:Integrated circuits", "Category:Power transmission",
        ],
        [
            "electric motor generator transformer", "alternating direct current circuit",
            "amplifier transistor diode MOSFET", "operational amplifier analog filter",
            "digital logic FPGA microcontroller", "power grid transmission substation",
            "control system PID feedback", "digital signal processing Fourier",
        ],
    ),
    79: (
        "Chemical Engineering", "TECHNOLOGY",
        [
            "Category:Chemical engineering", "Category:Chemical processes", "Category:Separation processes",
            "Category:Chemical reactors", "Category:Catalysis", "Category:Petrochemistry",
            "Category:Transport phenomena", "Category:Process control",
        ],
        [
            "distillation absorption extraction", "chemical reactor kinetics catalysis",
            "heat exchanger mass transfer", "Haber Bosch ammonia process",
            "polymerization petrochemical refining", "membrane filtration reverse osmosis",
            "biochemical fermentation process", "process safety control engineering",
        ],
    ),
    80: (
        "Aerospace and Aviation", "TECHNOLOGY",
        [
            "Category:Aerospace engineering", "Category:Aviation", "Category:Aircraft",
            "Category:Aerodynamics", "Category:Rocketry", "Category:Jet engines",
            "Category:Avionics", "Category:Spaceflight",
        ],
        [
            "aerodynamics lift drag airfoil", "turbofan turbojet rocket engine",
            "fixed-wing helicopter glider aircraft", "avionics autopilot radar flight",
            "supersonic hypersonic wind tunnel", "orbital mechanics spacecraft launch",
            "air traffic control safety", "composite fuselage aircraft design",
        ],
    ),

    # --- Tier 5: Batches 81..100 (Tech, Humanities, Bio, Physics & Math; extra-broad for 11k–20k stitching) ---
    81: (
        "Robotics and Automation", "TECHNOLOGY",
        [
            "Category:Robotics", "Category:Automation", "Category:Industrial robots",
            "Category:Control engineering", "Category:Autonomous robots", "Category:Mechatronics",
            "Category:Sensors", "Category:Motion planning", "Category:Human–robot interaction",
        ],
        [
            "industrial robotic arm manipulator", "autonomous mobile robot SLAM",
            "kinematics inverse motion planning", "lidar sonar IMU sensor fusion",
            "PID optimal adaptive control", "mechatronics servo actuator",
            "humanoid soft swarm robotics", "PLC SCADA factory automation",
            "unmanned aerial vehicle drone", "surgical exoskeleton robot",
        ],
    ),
    82: (
        "Computer Science", "TECHNOLOGY",
        [
            "Category:Computer science", "Category:Algorithms", "Category:Data structures",
            "Category:Computer architecture", "Category:Operating systems", "Category:Programming languages",
            "Category:Computational complexity theory", "Category:Databases", "Category:Compilers",
        ],
        [
            "algorithm sorting graph dynamic programming", "data structure tree hash heap",
            "operating system kernel virtual memory", "CPU cache pipeline architecture",
            "compiler parser type system", "relational database SQL transaction",
            "Turing machine automata complexity", "distributed consensus concurrency",
            "object oriented functional programming", "computer graphics rendering",
        ],
    ),
    83: (
        "Software Engineering", "TECHNOLOGY",
        [
            "Category:Software engineering", "Category:Software architecture", "Category:Software design patterns",
            "Category:Software testing", "Category:Software development process", "Category:Version control",
            "Category:DevOps", "Category:Agile software development", "Category:Continuous integration",
        ],
        [
            "software architecture microservices", "design pattern singleton observer",
            "agile scrum kanban development", "unit integration automated testing",
            "continuous integration delivery CI", "Git version control branching",
            "refactoring technical debt code review", "requirements modeling UML",
            "API REST GraphQL design", "reliability observability SRE",
        ],
    ),
    84: (
        "Cybersecurity and Privacy", "TECHNOLOGY",
        [
            "Category:Computer security", "Category:Cryptography", "Category:Network security",
            "Category:Information privacy", "Category:Authentication", "Category:Malware",
            "Category:Security vulnerabilities", "Category:Public-key cryptography", "Category:Access control",
        ],
        [
            "cryptography RSA AES encryption", "TLS HTTPS digital signature PKI",
            "firewall intrusion detection zero trust", "authentication OAuth MFA biometrics",
            "malware ransomware phishing defense", "SQL injection XSS buffer overflow",
            "differential privacy anonymity Tor", "penetration testing threat modeling",
            "blockchain hash function security", "identity access management RBAC",
        ],
    ),
    85: (
        "Data Science and Analytics", "TECHNOLOGY",
        [
            "Category:Data science", "Category:Statistical analysis", "Category:Data mining",
            "Category:Machine learning", "Category:Data visualization", "Category:Big data",
            "Category:Regression analysis", "Category:Time series", "Category:Experimental design",
        ],
        [
            "data mining clustering classification", "linear logistic regression analysis",
            "Bayesian inference hypothesis testing", "principal component dimensionality",
            "time series forecasting ARIMA", "Hadoop Spark distributed data pipeline",
            "data visualization chart dashboard", "feature engineering ETL warehouse",
            "A/B testing causal inference", "anomaly detection recommender",
        ],
    ),
    86: (
        "Artificial Intelligence", "TECHNOLOGY",
        [
            "Category:Artificial intelligence", "Category:Machine learning", "Category:Deep learning",
            "Category:Natural language processing", "Category:Computer vision", "Category:Reinforcement learning",
            "Category:Artificial neural networks", "Category:Search algorithms", "Category:AI ethics",
        ],
        [
            "deep learning neural network backpropagation", "transformer attention language model",
            "convolutional computer vision detection", "reinforcement learning Q-learning MDP",
            "natural language processing parsing", "decision tree random forest SVM",
            "knowledge representation planning search", "generative adversarial diffusion model",
            "AI alignment fairness explainability", "expert system Bayesian network",
        ],
    ),
    87: (
        "World Literature", "LITERATURE",
        [
            "Category:World literature", "Category:Literary movements", "Category:Literary genres",
            "Category:Literary theory", "Category:Ancient literature", "Category:Comparative literature",
            "Category:Epic poems", "Category:Modernist literature", "Category:Dramatists and playwrights",
        ],
        [
            "epic literature Homer Virgil Vyasa", "Renaissance Romanticism Realism",
            "Modernism Postmodernism literature", "Russian French German Japanese novel",
            "Latin American magical realism", "African Asian postcolonial literature",
            "literary criticism narratology genre", "Greek tragedy Elizabethan drama",
            "short story novella essay tradition", "classical Arabic Persian literature",
        ],
    ),
    88: (
        "Poetry and Poetics", "LITERATURE",
        [
            "Category:Poetry", "Category:Poetic forms", "Category:Poetics",
            "Category:Poetic devices", "Category:Metre (poetry)", "Category:Epic poetry",
            "Category:Lyric poetry", "Category:Poets", "Category:Rhetoric",
        ],
        [
            "sonnet haiku ghazal ode elegy", "epic narrative lyric poetry form",
            "iambic pentameter meter rhythm rhyme", "metaphor simile imagery symbolism",
            "blank verse free verse stanza", "Romantic metaphysical Victorian poets",
            "oral bardic troubadour poetry", "poetics prosody scansion aesthetics",
            "ballad villanelle sestina quatrain", "world classical poetic traditions",
        ],
    ),
    89: (
        "Mythology", "LITERATURE",
        [
            "Category:Mythology", "Category:Greek mythology", "Category:Norse mythology",
            "Category:Egyptian mythology", "Category:Hindu mythology", "Category:Mesopotamian mythology",
            "Category:Celtic mythology", "Category:Japanese mythology", "Category:Comparative mythology",
        ],
        [
            "Greek Olympian Titan hero myth", "Norse Odin Thor Ragnarok Edda",
            "Egyptian Osiris Isis Horus Ra", "Mesopotamian Gilgamesh Enkidu myth",
            "Hindu Vedic Puranic epic myth", "Japanese Shinto Amaterasu myth",
            "Celtic Arthurian Tuatha De Danann", "Aztec Inca Mayan creation myth",
            "comparative mythology archetype flood", "folklore legend mythical creature",
        ],
    ),
    90: (
        "World Religions and Beliefs", "HISTORY",
        [
            "Category:World religions", "Category:Comparative religion", "Category:Hinduism",
            "Category:Buddhism", "Category:Christianity", "Category:Islam",
            "Category:Judaism", "Category:Sikhism", "Category:East Asian religions",
        ],
        [
            "Hinduism Vedas Upanishads Vedanta", "Buddhism Theravada Mahayana Zen",
            "Christianity theology history church", "Islam Quran Sufism jurisprudence",
            "Judaism Torah Talmud Kabbalah", "Sikhism Jainism Zoroastrianism",
            "Taoism Confucianism Shinto religion", "comparative religion ritual scripture",
            "monasticism pilgrimage meditation", "interfaith theology religious ethics",
        ],
    ),
    91: (
        "Philosophy", "LITERATURE",
        [
            "Category:Philosophy", "Category:Epistemology", "Category:Metaphysics",
            "Category:Ethics", "Category:Logic", "Category:History of philosophy",
            "Category:Political philosophy", "Category:Philosophy of mind", "Category:Eastern philosophy",
        ],
        [
            "epistemology knowledge skepticism truth", "metaphysics ontology free will",
            "ethics utilitarianism deontology virtue", "formal symbolic philosophical logic",
            "Plato Aristotle Kant Hegel Descartes", "existentialism phenomenology pragmatism",
            "stoicism empiricism rationalism", "Indian Buddhist Chinese philosophy",
            "philosophy of mind consciousness", "political social philosophy justice",
        ],
    ),
    92: (
        "Cell Biology and Histology", "BIOLOGY",
        [
            "Category:Cell biology", "Category:Histology", "Category:Organelles",
            "Category:Cell cycle", "Category:Cell signaling", "Category:Biological membranes",
            "Category:Tissues (biology)", "Category:Stem cells", "Category:Cytoskeleton",
            "Category:Microscopy", "Category:Programmed cell death", "Category:Extracellular matrix",
        ],
        [
            "mitochondria chloroplast nucleus organelle", "cell membrane phospholipid bilayer transport",
            "mitosis meiosis cell cycle regulation", "apoptosis autophagy cellular senescence",
            "signal transduction receptor kinase", "cytoskeleton actin microtubule myosin",
            "epithelial connective muscle nervous tissue", "histology staining microscopy biopsy",
            "stem cell differentiation regeneration", "ribosome endoplasmic reticulum Golgi",
            "extracellular matrix collagen integrin", "endocytosis exocytosis vesicle trafficking",
        ],
    ),
    93: (
        "Microbiology and Viruses", "BIOLOGY",
        [
            "Category:Microbiology", "Category:Virology", "Category:Bacteria",
            "Category:Archaea", "Category:Fungi", "Category:Protists",
            "Category:Immunology", "Category:Infectious diseases", "Category:Antibiotics",
            "Category:Microbial ecology", "Category:Bacteriophages", "Category:Mycology",
        ],
        [
            "bacteria archaea prokaryotic metabolism", "virus capsid retrovirus bacteriophage",
            "fungus yeast mold hyphae mycology", "protozoa algae protist parasite",
            "antibiotic resistance biofilm quorum", "Gram staining bacterial cell wall",
            "microbiome symbiosis fermentation", "viral replication vaccine immunity",
            "extremophile thermophile halophile", "pathogen toxin epidemiology host",
            "epidemic infectious disease vector", "pasteurization sterilization culture",
        ],
    ),
    94: (
        "Genetics and Heredity", "BIOLOGY",
        [
            "Category:Genetics", "Category:Molecular genetics", "Category:Epigenetics",
            "Category:Chromosomes", "Category:DNA", "Category:RNA",
            "Category:Population genetics", "Category:Genetic disorders", "Category:Genomics",
            "Category:Mendelian genetics", "Category:Evolutionary biology", "Category:Gene expression",
        ],
        [
            "DNA double helix replication repair", "RNA transcription translation splicing",
            "Mendelian heredity allele genotype", "chromosome meiosis recombination linkage",
            "epigenetics methylation histone chromatin", "mutation polymorphism genetic variation",
            "population genetics Hardy Weinberg drift", "gene regulation operon promoter",
            "human genome sequencing GWAS", "genetic disorder hereditary syndrome",
            "natural selection speciation evolution", "CRISPR transgenic model organism",
        ],
    ),
    95: (
        "Biotechnology", "BIOLOGY",
        [
            "Category:Biotechnology", "Category:Genetic engineering", "Category:Bioinformatics",
            "Category:Biomedical engineering", "Category:Tissue engineering", "Category:Synthetic biology",
            "Category:Proteomics", "Category:Bioprocess engineering", "Category:Monoclonal antibodies",
            "Category:PCR", "Category:Gene therapy", "Category:Biomaterials",
        ],
        [
            "recombinant DNA cloning plasmid", "PCR sequencing CRISPR gene editing",
            "monoclonal antibody biologic vaccine", "bioinformatics sequence alignment protein",
            "synthetic biology metabolic engineering", "tissue engineering scaffold organoid",
            "bioreactor fermentation bioprocessing", "gene therapy viral vector delivery",
            "genetically modified crop agriculture", "proteomics mass spectrometry assay",
            "biosensor lab-on-a-chip diagnostics", "biomaterial implant drug delivery",
        ],
    ),
    96: (
        "Fluid Mechanics and Hydraulics", "ASTRONOMY",
        [
            "Category:Fluid mechanics", "Category:Fluid dynamics", "Category:Hydraulics",
            "Category:Aerodynamics", "Category:Hydrodynamics", "Category:Turbulence",
            "Category:Rheology", "Category:Boundary layers", "Category:Multiphase flow",
            "Category:Vortices", "Category:Fluid statics", "Category:Pipe flow",
            "Category:Open-channel flow", "Category:Magnetohydrodynamics",
        ],
        [
            "Navier-Stokes equation fluid flow", "Bernoulli Euler continuity equation",
            "laminar turbulent Reynolds number", "boundary layer separation drag lift",
            "hydraulic jump pipe pressure head", "vortex cavitation shock wave flow",
            "non-Newtonian viscosity rheology", "open channel weir spillway hydraulics",
            "compressible supersonic nozzle flow", "buoyancy Archimedes hydrostatics",
            "hydraulic press pump turbine valve", "Stokes Darcy porous media flow",
            "surface tension capillary Marangoni", "magnetohydrodynamics plasma flow",
        ],
    ),
    97: (
        "Physics", "ASTRONOMY",
        [
            "Category:Physics", "Category:Classical mechanics", "Category:Electromagnetism",
            "Category:Thermodynamics", "Category:Optics", "Category:Acoustics",
            "Category:Special relativity", "Category:General relativity", "Category:Nuclear physics",
            "Category:Particle physics", "Category:Condensed matter physics", "Category:Plasma physics",
            "Category:Statistical mechanics",
        ],
        [
            "Newtonian Lagrangian Hamiltonian mechanics", "Maxwell equations electromagnetic wave",
            "thermodynamics entropy Carnot cycle", "optics diffraction interference laser",
            "special general relativity spacetime", "nuclear fission fusion radioactivity",
            "Standard Model quark boson neutrino", "superconductivity semiconductor solid state",
            "acoustics wave resonance Doppler", "statistical mechanics Boltzmann partition",
            "gravity orbital Kepler oscillation", "plasma physics fusion tokamak",
            "conservation laws symmetry Noether",
        ],
    ),
    98: (
        "Chemistry", "ASTRONOMY",
        [
            "Category:Chemistry", "Category:Organic chemistry", "Category:Inorganic chemistry",
            "Category:Physical chemistry", "Category:Analytical chemistry", "Category:Chemical bonding",
            "Category:Electrochemistry", "Category:Thermochemistry", "Category:Chemical kinetics",
            "Category:Coordination chemistry", "Category:Spectroscopy", "Category:Supramolecular chemistry",
            "Category:Surface chemistry", "Category:Polymer chemistry", "Category:Colloid chemistry",
        ],
        [
            "atomic orbital periodic table bonding", "organic synthesis functional group",
            "reaction kinetics equilibrium catalysis", "acid base titration redox electrochemistry",
            "spectroscopy NMR infrared mass spec", "thermochemistry enthalpy Gibbs entropy",
            "inorganic coordination ligand complex", "chromatography analytical chemistry",
            "polymerization macromolecule plastic", "colloid emulsion surface adsorption",
            "aromatic stereochemistry isomerism", "solid state crystal lattice chemistry",
            "photochemistry radical mechanism", "organometallic transition metal",
        ],
    ),
    99: (
        "Calculus", "ASTRONOMY",
        [
            "Category:Calculus", "Category:Differential calculus", "Category:Integral calculus",
            "Category:Differential equations", "Category:Vector calculus", "Category:Real analysis",
            "Category:Complex analysis", "Category:Multivariable calculus", "Category:Calculus of variations",
            "Category:Mathematical analysis", "Category:Functional analysis", "Category:Harmonic analysis",
            "Category:Series (mathematics)", "Category:History of calculus", "Category:Numerical analysis",
            "Category:Differential geometry", "Category:Dynamical systems",
            "Category:Partial differential equations", "Category:Ordinary differential equations",
            "Category:Measure theory", "Category:Fourier analysis", "Category:Mathematical optimization",
            "Category:Integral transforms", "Category:Special functions", "Category:Tensor calculus",
        ],
        [
            "derivative integral fundamental theorem", "limit continuity convergence series",
            "Taylor Fourier Laplace transform", "ordinary partial differential equation",
            "gradient divergence curl Stokes theorem", "Green Gauss divergence theorem",
            "complex holomorphic Cauchy residue", "Lebesgue measure integration theory",
            "Euler-Lagrange calculus of variations", "manifold differential form tensor",
            "Banach Hilbert space operator", "asymptotic perturbation numeric quadrature",
            "multivariable Jacobian Hessian optimization", "history of calculus Newton Leibniz",
            "dynamical system chaos differential geometry", "numerical integration Runge Kutta",
        ],
    ),
    100: (
        "Quantum Mechanics", "ASTRONOMY",
        [
            "Category:Quantum mechanics", "Category:Quantum field theory", "Category:Quantum information science",
            "Category:Quantum optics", "Category:Quantum chemistry", "Category:Interpretations of quantum mechanics",
            "Category:Wave mechanics", "Category:Quantum entanglement", "Category:Quantum computing",
            "Category:Atomic physics", "Category:Quantum gravity", "Category:Many-body physics",
            "Category:Path integral formulation",
        ],
        [
            "Schrodinger equation wave function", "Heisenberg uncertainty superposition",
            "quantum entanglement Bell inequality", "Dirac equation spin angular momentum",
            "quantum tunneling harmonic oscillator", "quantum electrodynamics Feynman diagram",
            "quantum field theory renormalization", "quantum computing qubit Shor Grover",
            "quantum optics photon cavity squeezing", "density functional quantum chemistry",
            "Copenhagen many-worlds interpretation", "Bose-Einstein condensate Fermi gas",
            "decoherence measurement von Neumann", "quantum Hall topological insulator",
        ],
    ),
}

# Iconic curated Wikipedia titles prioritized during Step 31 harvesting (especially Tier 1–2).
# NOTE: Batch 21 ("Books") contains encyclopedic OVERVIEW articles ONLY — zero copyrighted full text.
MUST_HAVE_TITLES: Dict[int, List[str]] = {
    1: [
        "Dog", "Cat", "Lion", "Tiger", "Elephant", "Giraffe", "Horse", "Bear", "Wolf",
        "Fox", "Giant panda", "Kangaroo", "Cheetah", "Zebra", "Camel", "Hippopotamus",
        "Rhinoceros", "Gorilla", "Chimpanzee", "Rabbit", "Squirrel", "Crocodile", "Frog",
        "Koala", "Sloth", "Polar bear", "Red panda", "Hedgehog", "Deer", "Capybara",
    ],
    2: [
        "Eagle", "Owl", "Penguin", "Flamingo", "Peafowl", "Parrot", "House sparrow",
        "Peregrine falcon", "Swan", "Hummingbird", "Crow", "Kingfisher", "Woodpecker",
        "Toucan", "Common ostrich", "Stork", "Domestic pigeon", "Albatross", "Pelican",
        "Robin", "Duck", "Goose", "Snowy owl", "Cockatoo", "Macaw",
    ],
    3: [
        "Honey bee", "Ant", "Butterfly", "Beetle", "Dragonfly", "Mosquito", "Grasshopper",
        "Mantis", "Coccinellidae", "Firefly", "Wasp", "Termite", "Moth", "Cicada",
        "Bombyx mori", "Locust", "Bumblebee", "Cockroach", "Fly", "Aphid",
    ],
    4: [
        "Blue whale", "Bottlenose dolphin", "Great white shark", "Octopus", "Sea turtle",
        "Coral reef", "Jellyfish", "Seahorse", "Starfish", "Clownfish", "Manta ray",
        "Orca", "Squid", "Crab", "Lobster", "Giant clam", "Walrus", "Sea otter",
        "Narwhal", "Beluga whale", "Hammerhead shark", "Manatee",
    ],
    5: [
        "Oak", "Maple", "Pine", "Banyan", "Coconut", "Redwood", "Willow", "Birch",
        "Cedar", "Eucalyptus", "Bamboo", "Teak", "Baobab", "Cherry blossom", "Mangrove",
        "Olive", "Fig", "Date palm", "Cypress", "Sequoia",
    ],
    6: [
        "Rose", "Tulip", "Sunflower", "Nelumbo nucifera", "Hibiscus", "Orchid",
        "Jasmine", "Lavender", "Daffodil", "Chrysanthemum", "Daisy", "Peony",
        "Iris (plant)", "Marigold", "Dahlia", "Poppy", "Lilium", "Bougainvillea",
    ],
    7: [
        "Apple", "Mango", "Banana", "Orange (fruit)", "Strawberry", "Grape",
        "Watermelon", "Pineapple", "Papaya", "Pomegranate", "Guava", "Lychee",
        "Tomato", "Potato", "Carrot", "Broccoli", "Spinach", "Onion", "Garlic",
        "Cucumber", "Pumpkin", "Cauliflower", "Cabbage", "Eggplant", "Pea",
    ],
    8: [
        "Garden", "Botanical garden", "Japanese garden", "Kew Gardens", "Greenhouse",
        "Bonsai", "Terrarium", "Kitchen garden", "Rose garden", "Gardens of Versailles",
        "Compost", "Terrace (earthworks)", "Hanging Gardens of Babylon", "Community garden",
    ],
    9: [
        "Forest", "Amazon rainforest", "Rainforest", "Taiga", "Congo Basin",
        "Temperate broadleaf and mixed forests", "Cloud forest", "Sundarbans",
        "Black Forest", "Daintree Rainforest", "Białowieża Forest", "Tongass National Forest",
    ],
    10: [
        "Mount Everest", "K2", "Himalayas", "Andes", "Alps", "Rocky Mountains",
        "Mount Kilimanjaro", "Denali", "Matterhorn", "Mount Fuji", "Mont Blanc",
        "Aconcagua", "Kangchenjunga", "Mount Rainier", "Appalachian Mountains",
    ],
    11: [
        "Nile", "Amazon River", "Yangtze", "Ganges", "Mississippi River", "Danube",
        "Rhine", "Congo River", "Indus River", "Brahmaputra", "Mekong", "Zambezi",
        "Thames", "Volga", "Tigris", "Euphrates", "Colorado River", "Niger River",
    ],
    12: [
        "Lake Baikal", "Lake Superior", "Lake Victoria", "Lake Tanganyika", "Caspian Sea",
        "Dead Sea", "Lake Titicaca", "Lake Geneva", "Lake Como", "Lake Huron",
        "Lake Michigan", "Lake Malawi", "Crater Lake", "Dal Lake", "Aral Sea",
    ],
    13: [
        "Pacific Ocean", "Atlantic Ocean", "Indian Ocean", "Arctic Ocean", "Southern Ocean",
        "Mediterranean Sea", "Caribbean Sea", "Red Sea", "Gulf Stream", "Mariana Trench",
        "Sargasso Sea", "Bering Sea", "Bay of Bengal", "Arabian Sea", "Tide",
    ],
    14: [
        "Greenland", "Madagascar", "Borneo", "Iceland", "Hawaii", "Galápagos Islands",
        "Bali", "Maldives", "Sri Lanka", "Sicily", "Crete", "Tasmania", "Ireland",
        "Java", "Sumatra", "Great Britain", "Cuba", "Cyprus", "Tahiti",
    ],
    15: [
        "Sahara", "Arabian Desert", "Gobi Desert", "Kalahari Desert", "Atacama Desert",
        "Thar Desert", "Mojave Desert", "Namib", "Sonoran Desert", "Oasis", "Dune",
        "Antarctica", "Patagonian Desert", "Taklamakan Desert", "Great Victoria Desert",
    ],
    16: [
        "Volcano", "Mount Vesuvius", "Mount Etna", "Krakatoa", "Kīlauea", "Stromboli",
        "Mount St. Helens", "Mauna Loa", "Yellowstone Caldera", "Old Faithful",
        "Pompeii", "Ring of Fire", "Geyser", "Lava", "Magma",
    ],
    17: [
        "Weather", "Rain", "Snow", "Cloud", "Lightning", "Rainbow", "Aurora",
        "Monsoon", "Wind", "Fog", "Hail", "Barometer", "Thermometer", "Season",
        "Thunderstorm", "Humidity", "Frost",
    ],
    18: [
        "Earthquake", "Tsunami", "Tropical cyclone", "Tornado", "Flood", "Wildfire",
        "Drought", "Avalanche", "Landslide", "Blizzard", "Volcanic eruption",
        "Heat wave", "Famine", "Dust storm", "Storm surge",
    ],
    19: [
        "Hammer", "Screwdriver", "Wrench", "Pliers", "Saw", "Chisel", "Drill",
        "Scissors", "Tape measure", "Spirit level", "Axe", "Shovel", "Rake (tool)",
        "Wheelbarrow", "Broom", "Ladder", "Crowbar", "Clamp (tool)", "File (tool)",
        "Trowel", "Plane (tool)", "Vise", "Allen key", "Utility knife",
    ],
    20: [
        "Cricket", "Association football", "Field hockey", "Basketball", "Tennis",
        "Swimming (sport)", "Athletics (sport)", "Badminton", "Boxing", "Cycling",
        "Volleyball", "Table tennis", "Baseball", "Rugby union", "Chess", "Gymnastics",
        "Archery", "Wrestling", "Golf", "Rowing (sport)", "Judo", "Karate",
        "Figure skating", "Alpine skiing", "Kabaddi",
    ],
    21: [
        # Encyclopedic overview/info articles ONLY — zero copyrighted full book text.
        "Book", "Novel", "Encyclopedia", "Dictionary", "Atlas", "To Kill a Mockingbird",
        "Pride and Prejudice", "The Great Gatsby", "Nineteen Eighty-Four", "Moby-Dick",
        "Don Quixote", "The Little Prince", "Alice's Adventures in Wonderland",
        "The Hobbit", "Treasure Island", "Oliver Twist", "Jane Eyre",
        "Crime and Punishment", "The Catcher in the Rye", "One Hundred Years of Solitude",
        "The Odyssey", "War and Peace", "Frankenstein", "Dracula",
    ],
    22: ["Music", "Classical music", "Jazz", "Rock music", "Blues", "Symphony", "Orchestra", "Opera", "Singing", "Folk music"],
    23: ["Dance", "Ballet", "Bharatanatyam", "Kathak", "Odissi", "Salsa (dance)", "Tango", "Waltz", "Flamenco", "Breakdancing"],
    24: ["Piano", "Violin", "Guitar", "Sitar", "Tabla", "Flute", "Cello", "Trumpet", "Saxophone", "Harp", "Drum", "Accordion"],
    25: ["Painting", "Oil painting", "Watercolor painting", "Fresco", "Impressionism", "Renaissance art", "Cubism", "Surrealism", "Mona Lisa", "The Starry Night"],
    26: ["Sculpture", "Statue of Liberty", "David (Michelangelo)", "Terracotta Army", "Venus de Milo", "The Thinker", "Moai", "Mount Rushmore"],
    27: ["Film", "Filmmaking", "Cinematography", "Film editing", "Silent film", "Documentary film", "Hollywood", "Academy Awards"],
    28: ["Animation", "Stop motion", "Computer animation", "Comics", "Manga", "Anime", "Graphic novel", "Comic strip"],
    29: ["Diwali", "Holi", "Christmas", "Eid al-Fitr", "Halloween", "Easter", "Thanksgiving", "Carnival", "Chinese New Year", "Hanukkah"],
    30: ["Culture", "Tradition", "Etiquette", "Tea ceremony", "Wedding", "Hospitality", "Folklore", "Rite of passage"],
    31: ["Pottery", "Embroidery", "Origami", "Quilting", "Glassblowing", "Basket weaving", "Calligraphy", "Porcelain", "Tapestry"],
    32: ["Albert Einstein", "Marie Curie", "Isaac Newton", "Leonardo da Vinci", "Galileo Galilei", "William Shakespeare", "Nikola Tesla", "Ada Lovelace", "Alan Turing", "Florence Nightingale"],
    33: ["Age of Discovery", "Marco Polo", "Ibn Battuta", "Ferdinand Magellan", "Vasco da Gama", "Roald Amundsen", "Ernest Shackleton", "James Cook"],
    34: ["Printing press", "Compass", "Wheel", "Steam engine", "Telephone", "Incandescent light bulb", "Microscope", "Telescope", "Bicycle", "Transistor"],
    35: ["Journalism", "Newspaper", "Magazine", "Radio", "Television", "Photojournalism", "Freedom of the press", "Podcast"],
    36: ["Advertising", "Marketing", "Brand", "Public relations", "Market research", "Digital marketing", "Consumer behaviour", "Billboard"],
    37: ["Library", "Library of Alexandria", "British Library", "Library of Congress", "Public library", "Dewey Decimal Classification", "Archive"],
    38: ["Museum", "Louvre", "British Museum", "Metropolitan Museum of Art", "Smithsonian Institution", "Prado Museum", "Natural history museum"],
    39: ["National park", "Yellowstone National Park", "Yosemite National Park", "Grand Canyon National Park", "Serengeti National Park", "Kaziranga National Park", "Kruger National Park"],
    40: ["Tokyo", "London", "Paris", "New York City", "Rome", "Istanbul", "Mumbai", "Cairo", "Singapore", "Kyoto", "Venice", "Sydney"],
    43: ["Outer space", "Solar System", "Mars", "Jupiter", "Saturn", "Milky Way", "Black hole", "Apollo 11", "International Space Station", "Hubble Space Telescope"],
    44: ["Taj Mahal", "Eiffel Tower", "Colosseum", "Parthenon", "Angkor Wat", "Machu Picchu", "Great Wall of China", "Petra"],
    46: ["Prehistory", "Stone Age", "Paleolithic", "Neolithic", "Mesolithic", "Stonehenge", "Lascaux", "Bronze Age"],
    53: ["Geography", "Cartography", "Continent", "Equator", "Latitude", "Longitude", "Time zone", "Plate tectonics"],
    60: ["History of India", "Indus Valley Civilisation", "Maurya Empire", "Gupta Empire", "Chola dynasty", "Mughal Empire", "Ashoka", "Indian independence movement"],
    65: ["Industrial Revolution", "Second Industrial Revolution", "Power loom", "Bessemer process", "Spinning jenny", "Factory system"],
    66: ["Cold War", "Geopolitics", "Space Race", "Berlin Wall", "NATO", "Cuban Missile Crisis", "Marshall Plan"],
    73: ["History of technology", "History of computing hardware", "History of the internet", "History of aviation", "History of steam road vehicles", "History of printing"],
    92: ["Cell (biology)", "Histology", "Mitochondrion", "Cell nucleus", "Cell membrane", "Mitosis", "Meiosis", "Apoptosis", "Stem cell"],
    96: ["Fluid mechanics", "Fluid dynamics", "Hydraulics", "Navier–Stokes equations", "Bernoulli's principle", "Turbulence", "Reynolds number", "Boundary layer"],
    97: ["Physics", "Classical mechanics", "Electromagnetism", "Thermodynamics", "General relativity", "Special relativity", "Optics", "Nuclear physics"],
    98: ["Chemistry", "Organic chemistry", "Inorganic chemistry", "Physical chemistry", "Analytical chemistry", "Periodic table", "Chemical bond", "Electrochemistry"],
    99: ["Calculus", "Differential calculus", "Integral", "Fundamental theorem of calculus", "Differential equation", "Vector calculus", "Real analysis", "Complex analysis"],
    100: ["Quantum mechanics", "Schrödinger equation", "Quantum entanglement", "Quantum field theory", "Quantum computing", "Uncertainty principle", "Quantum electrodynamics"],
}

# Tier 1 (Batches 1..20) prioritizes Simple English Wikipedia + plain readable en_wiki first.
SOURCE_PREFERENCES: Dict[int, str] = {
    b: ("simple_wiki_first" if b <= 20 else "en_wiki") for b in range(1, 101)
}

# Strict content rules (Batch 21 MUST never include full copyrighted book text).
CONTENT_RULES: Dict[int, str] = {
    b: ("overview_only_no_copyrighted_book_text" if b == 21 else "clean_prose")
    for b in range(1, 101)
}

# Sibling groups whose close themes require extra vigilance against cross-batch duplication.
SIBLING_EXCLUSION_GROUPS: Dict[str, Tuple[int, ...]] = {
    "living_creatures": (1, 2, 3, 4),
    "plants_and_greens": (5, 6, 7, 8, 9),
    "earth_waterforms": (10, 11, 12, 13, 14, 15, 16),
    "atmosphere_hazards": (17, 18),
    "tools_and_inventions": (19, 34),
    "arts_and_crafts": (22, 23, 24, 25, 26, 27, 28, 31),
    "heritage_and_places": (37, 38, 39, 40, 44, 45),
    "earth_and_bio": (50, 51, 52, 53, 54, 55, 56, 57, 92, 93, 94, 95),
    "history_eras": (46, 60, 61, 62, 63, 64, 65, 66, 67, 73),
    "engineering_stack": (71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81),
    "computing_stack": (82, 83, 84, 85, 86),
    "humanities_stack": (21, 87, 88, 89, 90, 91),
    "physics_math_stack": (96, 97, 98, 99, 100),
}

_NON_ALNUM_RE = re.compile(r"[^a-z0-9]+")


def normalize_title_key(title: str) -> str:
    """Normalized deduplication key for an article title."""
    cleaned = _NON_ALNUM_RE.sub(" ", (title or "").lower()).strip()
    return f"t:{cleaned}"


def body_fingerprint(text: str, prefix_chars: int = 400) -> str:
    """Normalized 400-char leading-body SHA-1 fingerprint for global cross-batch dedup."""
    normalized = _NON_ALNUM_RE.sub(" ", (text or "").lower()).strip()[:prefix_chars]
    digest = hashlib.sha1(normalized.encode("utf-8")).hexdigest()[:16]
    return f"b:{digest}"


def article_dedup_keys(title: str, body: str) -> Tuple[str, str]:
    """Returns `(title_key, body_fingerprint)` for global deduplication checks."""
    return normalize_title_key(title), body_fingerprint(body)


def get_batch_harvest_meta(batch_number: int) -> Dict[str, object]:
    """Returns full v2 harvest metadata for a batch (`1..100`)."""
    heading, theme, categories, queries = TOPIC_HARVEST_CONFIGS[batch_number]
    return {
        "batchNumber": batch_number,
        "heading": heading,
        "theme": theme,
        "categories": categories,
        "queries": queries,
        "mustHaveTitles": MUST_HAVE_TITLES.get(batch_number, []),
        "sourcePreference": SOURCE_PREFERENCES.get(batch_number, "en_wiki"),
        "contentRule": CONTENT_RULES.get(batch_number, "clean_prose"),
    }
