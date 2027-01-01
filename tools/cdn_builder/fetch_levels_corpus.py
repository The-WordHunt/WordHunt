#!/usr/bin/env python3
"""
WordHunt 10,000-Level Corpus Fetcher & 2D Reading Maturity Packer
=================================================================

Builds 100 campaign batches (Levels 1..10,000, 100 levels per batch) with
2-Dimensional Reading Maturity Progression:
  1. Macro progression across batches (Batch 01 -> Batch 100), scaling from
     accessible everyday wonders (~1,000 words) to grand classics & treatises (~20,000 words).
  2. Micro progression inside EVERY batch (Slot 1 -> Slot 100), scoring every
     passage with `word_freq.bin` lexical rarity, sentence length, word length,
     and source tier so Position 1 is always the smoothest read and Position 100
     is the richest/deepest read in that batch.

Stdlib-only Python 3 CLI with resumable checkpoints for mobile Google Colab.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import datetime as dt
import gzip
import hashlib
import html
import http.client
import json
import math
import re
import sys
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import zlib
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence, Set, Tuple

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

import auto_curated_levels
import build_cdn_packs as cdn_base
import curated_levels
import topic_harvest_configs

USER_AGENT = "WordHuntCdnBuilder/1.0 (https://github.com/The-WordHunt/WordHunt)"
MAX_BATCHES = 100
BATCH_SIZE = 100

WHITESPACE_RE = re.compile(r"\s+")
SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?])\s+")
WORD_ALPHA_RE = re.compile(r"[A-Za-z]+")
WIKI_HEADING_RE = re.compile(r"^={2,6}\s*(.*?)\s*={2,6}$")
CITATION_RE = re.compile(
    r"\[(?:\d+|[a-z]|citation needed|note \d+|update|clarification needed|edit|dead link)\]",
    re.IGNORECASE,
)
URL_RE = re.compile(r"https?://\S+|www\.\S+", re.IGNORECASE)
DROPPED_WIKI_SECTION_RE = re.compile(
    r"^(?:see also|references|external links|further reading|further information|notes|sources|footnotes|citations|bibliography|works|selected works|filmography|discography|track listing|cast|awards|gallery|explanatory notes|citations and notes)$",
    re.IGNORECASE,
)
BULLET_OR_NUM_LINE_RE = re.compile(r"^\s*(?:[-*•·▪◦]|(?:\d{1,3}[.)]))\s+")
CHAPTER_HEADING_RE = re.compile(
    r"^(?:CHAPTER|BOOK|PART|LETTER|ACT|CANTO|SECTION)\s+(?:[IVXLCDM]+|\d+)\b.*$",
    re.IGNORECASE,
)
GUTENBERG_END_MARKERS = (
    "*** END OF THE PROJECT GUTENBERG",
    "*** END OF THIS PROJECT GUTENBERG",
    "***END OF THE PROJECT GUTENBERG",
    "End of the Project Gutenberg",
    "End of Project Gutenberg",
)
GUTENBERG_START_MARKERS = (
    "*** START OF THE PROJECT GUTENBERG",
    "*** START OF THIS PROJECT GUTENBERG",
    "***START OF THE PROJECT GUTENBERG",
)

# 100 unique, maturity-progressed reading topics (Batches 01..100).
# Every single batch has its own distinct topic & fresh queries tailored to its reading maturity
# tier so adjacent batches feel varied and later batches never waste time deduplicating earlier queries.
# Tuple format: (title, theme, queries_list)
BATCH_TOPICS_100: List[Tuple[str, str, List[str]]] = [
    # --- Tier 1: Batches 01..20 (Levels 1..2000 | ~1,000..1,148 words | Accessible Everyday Curiosity) ---
    ("Geography", "WORLD", ["Grand Canyon", "Amazon River", "Sahara", "Mount Everest", "Great Barrier Reef", "Victoria Falls", "Galápagos Islands", "Iceland", "Nile", "Mount Fuji", "Salar de Uyuni", "Ha Long Bay"]),
    ("Backyard Birds & Garden Pollinators", "BIOLOGY", ["honey bee", "hummingbird", "monarch butterfly", "bumblebee", "robin", "dragonfly", "ladybug", "firefly", "woodpecker", "sparrow", "swallow migration", "nectar"]),
    ("Aesop, Folk Tales & Talking Animals", "LITERATURE", ["Aesop's Fables", "Panchatantra", "Brothers Grimm", "fairy tale", "folklore", "trickster", "fable", "Hans Christian Andersen", "oral tradition", "allegory", "proverb", "storytelling"]),
    ("Sun, Moon & Solar System Neighbors", "ASTRONOMY", ["Solar System", "Moon", "Mars", "Saturn", "Jupiter", "solar eclipse", "comet", "meteor shower", "Mercury planet", "Venus", "Neptune", "asteroid belt"]),
    ("Kitchen Origins: Tea, Spice & Bread", "WORLD", ["tea", "chocolate", "cinnamon", "saffron", "salt", "olive oil", "vanilla", "bread", "coffee", "sugar", "black pepper", "rice"]),
    ("Simple Machines & Early Crafts", "TECHNOLOGY", ["lever", "pulley", "wheel", "windmill", "pottery", "weaving", "candle", "rope", "arch", "brick", "sail", "anchor"]),
    ("Ocean Giants & Coral Reefs", "BIOLOGY", ["coral reef", "sea turtle", "blue whale", "octopus", "penguin", "dolphin", "sea otter", "clownfish", "kelp forest", "jellyfish", "seahorse", "manatee"]),
    ("Clouds, Rain & Everyday Weather", "WORLD", ["cloud", "rainbow", "thunderstorm", "monsoon", "snow", "dew", "fog", "wind", "frost", "hail", "lightning", "barometric pressure"]),
    ("Ancient Monuments & Stone Wonders", "HISTORY", ["Great Pyramid of Giza", "Stonehenge", "Colosseum", "Petra", "Taj Mahal", "Machu Picchu", "Great Wall of China", "Angkor Wat", "Easter Island", "Acropolis", "Chichen Itza", "Parthenon"]),
    ("Human Senses & Healthy Habits", "BIOLOGY", ["human eye", "human ear", "sleep", "taste", "smell", "skin", "skeleton", "human heart", "lungs", "nutrition", "hydration", "vitamin"]),
    ("Musical Instruments & Rhythm", "LITERATURE", ["piano", "violin", "flute", "drum", "guitar", "cello", "trumpet", "harp", "tabla", "clarinet", "xylophone", "percussion"]),
    ("Rivers, Waterfalls & Islands", "WORLD", ["Amazon River", "Nile", "Ganges", "Niagara Falls", "Victoria Falls", "island", "river delta", "estuary", "lake", "waterfall", "oasis", "lagoon"]),
    ("Forest Trees & Desert Plants", "BIOLOGY", ["oak", "bamboo", "cactus", "redwood", "maple", "banyan", "pine", "palm tree", "fern", "orchid", "moss", "willow"]),
    ("Gems, Crystals & Useful Metals", "TECHNOLOGY", ["quartz", "diamond", "amber", "copper", "iron", "gold", "silver", "bronze", "jade", "granite", "marble", "obsidian"]),
    ("Trains, Ships & Early Travel", "HISTORY", ["steam locomotive", "clipper ship", "steamboat", "hot air balloon", "canoe", "stagecoach", "carriage", "tram", "ferry", "harbor", "railroad", "canal"]),
    ("Stars, Constellations & Night Sky", "ASTRONOMY", ["constellation", "Milky Way", "Polaris", "Orion constellation", "aurora", "star", "Andromeda Galaxy", "nebula", "lunar phase", "zodiac", "stargazing", "observatory"]),
    ("Wild Cats, Bears & Savanna Herds", "BIOLOGY", ["cheetah", "African elephant", "giant panda", "polar bear", "wolf", "giraffe", "kangaroo", "beaver", "arctic fox", "snow leopard", "zebra", "flamingo"]),
    ("World Sports & Traditional Games", "WORLD", ["Olympic Games", "chess", "archery", "cricket", "marathon", "badminton", "tennis", "swimming", "rowing", "go game", "gymnastics", "cycling"]),
    ("Myths of Greece, Norse & India", "LITERATURE", ["Greek mythology", "Norse mythology", "Odysseus", "Heracles", "King Arthur", "Robin Hood", "Beowulf", "Pegasus", "valkyrie", "Ramayana", "Mahabharata", "Sindbad"]),
    ("Maps, Globes & Early Explorers", "HISTORY", ["cartography", "globe", "Marco Polo", "Ferdinand Magellan", "James Cook", "Zheng He", "Vasco da Gama", "atlas", "equator", "latitude", "longitude", "Polynesian navigation"]),

    # --- Tier 2: Batches 21..40 (Levels 2001..4000 | ~1,150..1,860 words | Curious Explorer & World Chronicles) ---
    ("Volcanoes, Geysers & Caves", "WORLD", ["volcano", "geyser", "lava", "caldera", "karst", "stalactite", "Mount Vesuvius", "Pompeii", "Yellowstone", "hot spring", "magma", "basalt"]),
    ("Telescopes & Space Voyages", "ASTRONOMY", ["Apollo 11", "Voyager program", "Hubble Space Telescope", "International Space Station", "Mars rover", "Cassini", "Galileo Galilei", "Sputnik", "spacewalk", "lunar lander", "probe", "rocket"]),
    ("Memory, Dreams & the Human Brain", "BIOLOGY", ["human brain", "memory", "dream", "circadian rhythm", "reflex", "neuron", "optical illusion", "attention", "habit", "learning", "cerebellum", "sleep cycle"]),
    ("Silk Road & Ancient Trade Cities", "HISTORY", ["Silk Road", "Samarkand", "Bukhara", "Alexandria", "Babylon", "Timbuktu", "Petra trade", "caravanserai", "incense route", "Persepolis", "Palmyra", "Damascus"]),
    ("Adventure Novels & Sea Voyages", "LITERATURE", ["Treasure Island", "Robinson Crusoe", "The Jungle Book", "Around the World in Eighty Days", "Gulliver's Travels", "Swiss Family Robinson", "Kidnapped", "Call of the Wild", "White Fang", "Black Beauty", "Heidi", "Peter Pan"]),
    ("Electricity, Batteries & Lighting", "TECHNOLOGY", ["electricity", "battery", "electric motor", "incandescent light bulb", "Michael Faraday", "Nikola Tesla", "Thomas Edison", "dynamo", "electromagnet", "lightning rod", "generator", "arc lamp"]),
    ("Rainforest Canopies & Wetlands", "BIOLOGY", ["tropical rainforest", "mangrove", "wetland", "peatland", "epiphyte", "sloth", "toucan", "poison dart frog", "biodiversity", "canopy", "marsh", "swamp"]),
    ("Indian Heritage, Temples & Stepwells", "HISTORY", ["Nalanda", "Ajanta Caves", "Ellora Caves", "Jantar Mantar", "Konark Sun Temple", "Hampi", "Sanchi", "stepwell", "Chola dynasty", "Vijayanagara", "Varanasi", "Takshashila"]),
    ("Bridges, Tunnels & Great Canals", "TECHNOLOGY", ["Panama Canal", "Suez Canal", "Golden Gate Bridge", "Brooklyn Bridge", "arch bridge", "aqueduct", "viaduct", "tunnel", "canal lock", "cantilever bridge", "dam", "breakwater"]),
    ("Glaciers, Icebergs & Polar Seas", "WORLD", ["glacier", "iceberg", "Antarctica", "Arctic", "fjord", "permafrost", "Ernest Shackleton", "Roald Amundsen", "tundra", "ice sheet", "moraine", "pack ice"]),
    ("Photography, Lenses & Early Cinema", "TECHNOLOGY", ["camera obscura", "daguerreotype", "photography", "silent film", "animation", "lens", "microscope", "prism", "projector", "cinematography", "pinhole camera", "darkroom"]),
    ("Vaccines, Hygiene & Medical Milestones", "BIOLOGY", ["vaccine", "penicillin", "Louis Pasteur", "Alexander Fleming", "antiseptic", "Edward Jenner", "antibiotic", "red blood cell", "immune system", "stethoscope", "quarantine", "first aid"]),
    ("Alphabet, Ink & Paper History", "HISTORY", ["alphabet", "papyrus", "parchment", "ink", "Rosetta Stone", "hieroglyphs", "cuneiform", "calligraphy", "movable type", "Johannes Gutenberg", "bookbinding", "braille"]),
    ("Animal Migration & Echolocation", "BIOLOGY", ["bird migration", "echolocation", "bioluminescence", "salmon", "albatross", "bat", "arctic tern", "magnetic sense", "hibernation", "camouflage", "mimicry", "symbiosis"]),
    ("Domes, Cathedrals & Skyscrapers", "WORLD", ["dome", "cathedral", "skyscraper", "Gothic architecture", "Pantheon", "Hagia Sophia", "stained glass", "minaret", "bell tower", "vault", "pagoda", "masonry"]),
    ("Earthquakes, Tsunamis & Storms", "WORLD", ["earthquake", "tsunami", "hurricane", "tornado", "plate tectonics", "seismometer", "fault line", "trade winds", "jet stream", "cyclone", "floodplain", "erosion"]),
    ("Sound, Acoustics & Radio Waves", "TECHNOLOGY", ["sound", "acoustics", "radio", "phonograph", "telegraph", "Morse code", "echo", "resonance", "ultrasonics", "microphone", "loudspeaker", "Guglielmo Marconi"]),
    ("Carnivorous Plants, Fungi & Seeds", "BIOLOGY", ["carnivorous plant", "Venus flytrap", "mushroom", "mycorrhiza", "lichen", "seed dispersal", "pollination", "photosynthesis", "spore", "sequoia", "cactus", "germination"]),
    ("World Calendars, Clocks & Navigation", "HISTORY", ["calendar", "sundial", "hourglass", "water clock", "marine chronometer", "astrolabe", "sextant", "leap year", "time zone", "Gregorian calendar", "horology", "John Harrison"]),
    ("Pioneers of Flight & Soaring Craft", "TECHNOLOGY", ["Wright brothers", "glider", "airship", "parachute", "helicopter", "jet engine", "aerodynamics", "kite", "Montgolfier", "propeller", "wind tunnel", "seaplane"]),

    # --- Tier 3: Batches 41..60 (Levels 4001..6000 | ~1,865..4,274 words | Deep Storytelling, Discovery & History) ---
    ("Sherlock Holmes & Detective Lore", "LITERATURE", ["Sherlock Holmes", "Arthur Conan Doyle", "A Study in Scarlet", "Hound of the Baskervilles", "Edgar Allan Poe", "C. Auguste Dupin", "Wilkie Collins", "The Moonstone", "Father Brown", "G. K. Chesterton", "detective fiction", "locked-room mystery"]),
    ("Transistors, Computing & Codebreakers", "TECHNOLOGY", ["Alan Turing", "Enigma machine", "transistor", "Bletchley Park", "Charles Babbage", "Ada Lovelace", "cryptography", "algorithm", "microprocessor", "fiber optics", "laser", "integrated circuit"]),
    ("Galapagos, Evolution & Naturalists", "BIOLOGY", ["Charles Darwin", "Galapagos Islands", "Voyage of the Beagle", "natural selection", "Alfred Russel Wallace", "adaptive radiation", "fossil", "speciation", "coral atoll", "finches", "giant tortoise", "biodiversity"]),
    ("Mesopotamia, Indus & Bronze Age", "HISTORY", ["Mesopotamia", "Indus Valley Civilization", "Sumer", "Phoenicia", "Carthage", "Bronze Age", "Hammurabi", "Mohenjo-daro", "Harappa", "ziggurat", "Ur", "Assyria"]),
    ("Early Science Fiction & Verne Classics", "LITERATURE", ["Jules Verne", "H. G. Wells", "Twenty Thousand Leagues Under the Seas", "The Time Machine", "The War of the Worlds", "Journey to the Center of the Earth", "From the Earth to the Moon", "The Invisible Man", "The Lost World", "Frankenstein", "scientific romance", "speculative fiction"]),
    ("Exoplanets, Pulsars & Supernovae", "ASTRONOMY", ["exoplanet", "supernova", "pulsar", "James Webb Space Telescope", "Kepler space telescope", "red giant", "white dwarf", "neutron star", "habitable zone", "globular cluster", "solar wind", "brown dwarf"]),
    ("Renaissance Art, Fresco & Sculpture", "LITERATURE", ["Renaissance art", "Leonardo da Vinci", "Michelangelo", "Raphael", "fresco", "chiaroscuro", "oil painting", "printmaking", "woodcut", "marble sculpture", "perspective", "Florence"]),
    ("Monsoons, Ocean Currents & El Nino", "WORLD", ["ocean current", "Gulf Stream", "El Nino", "climate", "atmosphere", "stratosphere", "albedo", "carbon cycle", "thermohaline circulation", "upwelling", "watershed", "rain shadow"]),
    ("Engines, Steam & Thermodynamics", "TECHNOLOGY", ["steam engine", "James Watt", "thermodynamics", "turbine", "heat engine", "internal combustion", "refrigeration", "hydraulics", "gearbox", "foundry", "metallurgy", "Bessemer process"]),
    ("Botany, Spices & Agricultural Exchange", "BIOLOGY", ["Columbian exchange", "agronomy", "irrigation", "terrace farming", "horticulture", "fermentation", "yeast", "wheat", "maize", "botanical garden", "grafting", "nitrogen fixation"]),
    ("Medieval Guilds, Universities & Libraries", "HISTORY", ["university", "medieval guild", "Library of Alexandria", "Bodleian Library", "Magna Carta", "printing", "scriptorium", "Hanseatic League", "scholasticism", "charter", "manuscript", "illuminated manuscript"]),
    ("Symphony, Opera & Musical Craft", "LITERATURE", ["symphony", "orchestra", "opera", "baroque music", "Ludwig van Beethoven", "Wolfgang Amadeus Mozart", "Johann Sebastian Bach", "jazz", "counterpoint", "string quartet", "concerto", "conductor"]),
    ("Gravity, Light & Quantum Pioneers", "ASTRONOMY", ["gravity", "Isaac Newton", "Albert Einstein", "general relativity", "optics", "refraction", "spectroscopy", "diffraction", "electromagnetic spectrum", "speed of light", "Marie Curie", "radioactivity"]),
    ("Byzantine, Ottoman & Silk Empires", "HISTORY", ["Byzantine Empire", "Constantinople", "Justinian", "Achaemenid Empire", "Maurya Empire", "Gupta Empire", "Tang dynasty", "Han dynasty", "Abassid Caliphate", "Mughal architecture", "Baghdad", "Kyoto"]),
    ("Marine Biology & Abyssal Trenches", "BIOLOGY", ["hydrothermal vent", "cephalopod", "cetacean", "Mariana Trench", "benthic zone", "pelagic zone", "plankton", "giant squid", "nautilus", "deep sea", "oceanography", "ichthyology"]),
    ("Gothic Fiction & Classic Mystery", "LITERATURE", ["Gothic fiction", "Mary Shelley", "Dr. Jekyll and Mr. Hyde", "A Christmas Carol", "Woman in White", "Shirley Jackson", "The Thirty-Nine Steps", "Riddle of the Sands", "mystery", "frame story", "epistolary novel", "ghost story"]),
    ("Himalayas, Andes & Alpine Cultures", "WORLD", ["Himalayas", "Andes", "Tibetan Plateau", "Alps", "Sherpa", "mountaineering", "altitude", "snow line", "pass", "terrace agriculture", "yak", "condor"]),
    ("Laws, Treaties & Civic Constitutions", "HISTORY", ["constitution", "treaty", "democracy", "parliament", "international law", "diplomacy", "postal union", "patent", "central bank", "currency", "double-entry bookkeeping", "civic governance"]),
    ("Microbiology, Cells & Physiology", "BIOLOGY", ["cell biology", "DNA", "enzyme", "metabolism", "nervous system", "synapse", "cardiology", "microbiome", "immunity", "antibody", "mitochondria", "genetics"]),
    ("Linguistics, Writing Systems & Braille", "WORLD", ["linguistics", "etymology", "phonetics", "sign language", "lexicography", "Sanskrit", "orthography", "bilingualism", "decipherment", "Linear B", "semantics", "translation"]),

    # --- Tier 4: Batches 61..80 (Levels 6001..8000 | ~4,278..9,356 words | Analytical Prose, Classics & Scientific Foundations) ---
    ("Epics of Antiquity: Iliad & Odyssey", "LITERATURE", ["Iliad", "Odyssey", "Aeneid", "Homer", "Virgil", "epic poetry", "Trojan War", "Greek tragedy", "Sophocles", "Aristophanes", "classical antiquity", "hexameter"]),
    ("Quantum Mechanics & Particle Physics", "ASTRONOMY", ["quantum mechanics", "Niels Bohr", "Max Planck", "Werner Heisenberg", "Erwin Schrodinger", "particle physics", "photon", "standard model", "superconductivity", "wave-particle duality", "nuclear fusion", "synchrotron"]),
    ("Victorian Panorama: Dickens & Austen", "LITERATURE", ["Charles Dickens", "Great Expectations", "David Copperfield", "Oliver Twist", "Jane Austen", "Pride and Prejudice", "Emma", "Sense and Sensibility", "Charlotte Bronte", "Jane Eyre", "Emily Bronte", "Wuthering Heights"]),
    ("Paleoclimatology, Strata & Deep Time", "WORLD", ["paleoclimatology", "stratigraphy", "geological time scale", "ice core", "Cambrian", "Cretaceous", "sedimentary rock", "orogeny", "continental drift", "paleontology", "radiometric dating", "mineralogy"]),
    ("Neuroscience, Cognition & Perception", "BIOLOGY", ["neuroscience", "hippocampus", "cognitive bias", "consciousness", "metacognition", "visual cortex", "neuroplasticity", "psychophysics", "spatial memory", "mirror neuron", "language acquisition", "perception"]),
    ("Maritime Empires & Oceanic Hydrography", "HISTORY", ["Age of Discovery", "hydrography", "nautical chart", "trade map", "East India Company", "caravel", "galleon", "chronometer", "Arctic exploration", "Northwest Passage", "circumnavigation", "harbor engineering"]),
    ("Black Holes, Cosmology & Dark Matter", "ASTRONOMY", ["black hole", "cosmology", "Big Bang", "gravitational wave", "cosmic microwave background", "dark matter", "dark energy", "Edwin Hubble", "quasar", "accretion disk", "interferometry", "astrophysics"]),
    ("Stoicism, Ethics & Classical Philosophy", "HISTORY", ["Stoicism", "Marcus Aurelius", "Meditations", "Plato", "The Republic", "Aristotle", "Seneca", "Epictetus", "virtue ethics", "Socratic method", "natural philosophy", "civic virtue"]),
    ("Information Theory & Computing Foundations", "TECHNOLOGY", ["information theory", "Claude Shannon", "Boolean algebra", "compiler", "operating system", "public-key cryptography", "distributed computing", "automata theory", "error correction", "graph theory", "packet switching", "computer architecture"]),
    ("Forest Ecology, Mycology & Biomes", "BIOLOGY", ["mycology", "plant physiology", "forest ecology", "biome", "ecological succession", "keystone species", "food web", "dendrology", "palynology", "boreal forest", "savanna", "trophic cascade"]),
    ("American & French Romantic Classics", "LITERATURE", ["Herman Melville", "Moby-Dick", "Mark Twain", "Adventures of Huckleberry Finn", "Nathaniel Hawthorne", "The Scarlet Letter", "Alexandre Dumas", "The Count of Monte Cristo", "The Three Musketeers", "Louisa May Alcott", "Little Women", "Victor Hugo"]),
    ("Monetary History & Global Economics", "HISTORY", ["monetary history", "macroeconomics", "gold standard", "guild system", "maritime insurance", "mercantilism", "industrial revolution", "economic history", "agricultural revolution", "supply chain", "clearinghouse", "trade treaty"]),
    ("Structural Engineering & Megastructures", "TECHNOLOGY", ["structural engineering", "reinforced concrete", "geodesic dome", "suspension cable", "wind engineering", "earthquake engineering", "materials science", "composite material", "hydraulic engineering", "urban transit", "port infrastructure", "aerospace structures"]),
    ("Epidemiology, Immunology & Pharmacology", "BIOLOGY", ["epidemiology", "immunology", "pharmacology", "pathology", "biochemistry", "virology", "clinical trial", "public health", "toxins", "vaccine development", "homeostasis", "endocrinology"]),
    ("Naturalists: Humboldt, Muir & Thoreau", "BIOLOGY", ["Alexander von Humboldt", "John Muir", "Henry David Thoreau", "Walden", "Gilbert White", "Rachel Carson", "natural history", "biogeography", "conservation", "national park", "alpine ecology", "watershed conservation"]),
    ("Archaeology, Epigraphy & Lost Archives", "HISTORY", ["archaeology", "epigraphy", "numismatics", "stratigraphic excavation", "Dendrochronology", "Dead Sea Scrolls", "Dunhuang manuscripts", "Palimpsest", "palaeography", "clay tablet", "obsidian trade", "archaeoastronomy"]),
    ("Electromagnetism, Maxwell & Photonics", "TECHNOLOGY", ["electromagnetism", "James Clerk Maxwell", "Maxwell's equations", "photonics", "waveguide", "semiconductor physics", "hall effect", "plasma physics", "radar engineering", "antenna theory", "supercapacitor", "cryogenics"]),
    ("Comparative Literature, Essays & Letters", "LITERATURE", ["Michel de Montaigne", "Francis Bacon", "Plutarch", "Parallel Lives", "Herodotus", "Thucydides", "essay", "biography", "literary criticism", "rhetoric", "satire", "dramaturgy"]),
    ("Urbanism, Waterworks & Sacred Spaces", "WORLD", ["urban planning", "vernacular architecture", "acoustic architecture", "ancient Roman architecture", "stepwell architecture", "temple architecture", "canal city", "garden city", "sustainable architecture", "fortification", "citadel", "amphitheater"]),
    ("Semantics, Pragmatics & Decision Theory", "WORLD", ["pragmatics", "semiotics", "epistemology", "decision theory", "behavioral economics", "game theory", "rationality", "formal logic", "philosophy of language", "historiography", "hermeneutics", "philology"]),

    # --- Tier 5: Batches 81..100 (Levels 8001..10000 | ~9,362..20,000 words | Grand Treatises, Epics & Long-Form Classics) ---
    ("Origin of Species & Evolutionary Theory", "BIOLOGY", ["On the Origin of Species", "evolutionary biology", "phylogenetics", "paleobiology", "molecular evolution", "embryology", "comparative anatomy", "island biogeography", "taxonomy", "genetics history"]),
    ("The Odyssey & Mediterranean Epics", "LITERATURE", ["Odyssey", "Iliad", "Argonautica", "Metamorphoses", "Greek mythology", "Mediterranean history", "epic tradition", "mythography", "archaic Greece", "classical literature"]),
    ("Statecraft: The Prince & Art of War", "HISTORY", ["Niccolo Machiavelli", "The Prince", "The Art of War", "Sun Tzu", "political philosophy", "Renaissance humanism", "civic republicanism", "diplomatic history", "jurisprudence", "social contract"]),
    ("Naturalist Expeditions: Beagle & Amazon", "BIOLOGY", ["Voyage of the Beagle", "Henry Walter Bates", "Amazon basin", "botanical expedition", "ornithology", "entomology", "marine survey", "naturalist", "fauna", "flora"]),
    ("Grand Maritime Chronicles: Moby-Dick", "LITERATURE", ["Moby-Dick", "whaling history", "maritime literature", "Pacific navigation", "sea shanty", "tall ship", "lighthouse engineering", "nautical meteorology", "Cape Horn", "harbor history"]),
    ("World Chronicles: Herodotus to Ibn Khaldun", "HISTORY", ["Herodotus", "Ibn Khaldun", "Sima Qian", "Livy", "Tacitus", "Polybius", "chronicle", "comparative history", "world history", "annals"]),
    ("Astrophysics & Celestial Mechanics", "ASTRONOMY", ["celestial mechanics", "Johannes Kepler", "orbital mechanics", "Lagrange point", "heliophysics", "galactic dynamics", "stellar nucleosynthesis", "radiotelescope", "cosmological principle", "relativity"]),
    ("Victorian Social Panoramas & Realism", "LITERATURE", ["Leo Tolstoy", "War and Peace", "Middlemarch", "Bleak House", "Vanity Fair", "literary realism", "nineteenth-century literature", "Anthony Trollope", "Thomas Hardy", "Far from the Madding Crowd"]),
    ("Earth Systems, Tectonics & Geochemistry", "WORLD", ["geochemistry", "mantle convection", "subduction", "metamorphic rock", "hydrology", "glaciology", "geomagnetism", "volcanology", "biosphere", "mineral deposits"]),
    ("Aesthetics, Counterpoint & Polyphony", "LITERATURE", ["aesthetics", "polyphony", "musicology", "baroque architecture", "art history", "mannerism", "impressionism", "modernist architecture", "sculpture history", "theater history"]),
    ("Constitutional Thought & World Law", "HISTORY", ["natural law", "constitutional law", "habeas corpus", "Bill of Rights", "Roman law", "common law", "federation", "arbitration", "maritime law", "treaty system"]),
    ("Scientific Revolutions & Principia", "ASTRONOMY", ["Scientific Revolution", "Philosophiae Naturalis Principia Mathematica", "Robert Boyle", "Antoine Lavoisier", "Robert Hooke", "Royal Society", "history of chemistry", "history of physics", "empiricism", "thermodynamic laws"]),
    ("Speculative Worlds & Utopian Prose", "LITERATURE", ["utopian fiction", "Thomas More", "Flatland", "Looking Backward", "Erewhon", "Samuel Butler", "cybernetics", "automaton", "futurism", "science fiction history"]),
    ("Ancient Asian Science & Manuscript Lore", "HISTORY", ["Aryabhata", "Sushruta Samhita", "Charaka", "Indian astronomy", "history of mathematics", "Islamic Golden Age", "House of Wisdom", "Al-Khwarizmi", "Ibn Sina", "Al-Biruni"]),
    ("Global Biospheres & Conservation Science", "BIOLOGY", ["conservation biology", "restoration ecology", "wetland ecology", "coral ecology", "pollination biology", "migratory corridors", "seed bank", "forest hydrology", "climate adaptation", "ecosystem services"]),
    ("Philology, Dictionaries & World Scripts", "WORLD", ["Samuel Johnson", "Oxford English Dictionary", "comparative philology", "Indo-European languages", "etymological dictionary", "writing systems", "syllabary", "logogram", "printing history", "typography"]),
    ("Autobiographies, Memoirs & Essays", "LITERATURE", ["Autobiography of Benjamin Franklin", "John Stuart Mill", "Ralph Waldo Emerson", "transcendentalism", "confessions", "belles-lettres", "epistolary collection", "memoir", "travelogue", "journal"]),
    ("Industrial Systems, Rail & Metallurgy", "TECHNOLOGY", ["railway engineering", "civil engineering", "telecommunications", "power grid", "chemical engineering", "precision manufacturing", "mass production", "metrology", "aviation history", "marine engineering"]),
    ("Classical Antiquity & Mediterranean Synthesis", "HISTORY", ["Roman Republic", "Roman Empire", "Hellenistic period", "Athenian democracy", "Sparta", "Persian Empire", "Ptolemaic Kingdom", "ancient trade", "classical sculpture", "archaeological site"]),
    ("Grand Anthology of Human Knowledge", "LITERATURE", ["encyclopedia", "natural history", "philosophy of science", "world literature", "humanism", "Enlightenment", "universal history", "comparative mythology", "scientific method", "library history"]),
]

# Curated starter list for Batch 1 ("Geography") so offline APK levels 1..100 feature vivid landscapes
BATCH_1_TITLES: List[str] = [
    "Grand Canyon", "Niagara Falls", "Mount Fuji", "Great Barrier Reef", "Amazon River",
    "Sahara", "Nile", "Victoria Falls", "Iguazu Falls", "Angel Falls",
    "Mount Everest", "Mount Kilimanjaro", "Matterhorn", "Mont Blanc", "Denali",
    "Mount Vesuvius", "Mount Etna", "Kīlauea", "Krakatoa", "Santorini",
    "Galápagos Islands", "Iceland", "Madagascar", "Greenland", "Borneo",
    "Bora Bora", "Maldives", "Seychelles", "Tasmania", "Sicily",
    "Ha Long Bay", "Milford Sound", "Geirangerfjord", "Bay of Fundy", "Great Blue Hole",
    "Atacama Desert", "Gobi Desert", "Namib", "Mojave Desert", "Wadi Rum",
    "Salar de Uyuni", "Thar Desert", "Kalahari Desert", "Sonoran Desert", "Danakil Depression",
    "Monument Valley", "Antelope Canyon", "Bryce Canyon National Park", "Zion Canyon", "Uluru",
    "Giant's Causeway", "Cliffs of Moher", "Table Mountain", "Cappadocia", "Zhangjiajie",
    "Ganges", "Yangtze", "Mekong", "Danube", "Rhine",
    "Colorado River", "Zambezi", "Mississippi River", "Brahmaputra", "Euphrates",
    "Volga", "River Thames", "Seine", "Okavango Delta", "Sundarbans",
    "Lake Baikal", "Lake Titicaca", "Lake Victoria", "Crater Lake", "Dead Sea",
    "Red Sea", "Lake Como", "Lake Louise (Alberta)", "Plitvice Lakes National Park", "Loch Ness",
    "Yellowstone Caldera", "Old Faithful", "Grand Prismatic Spring", "Mauna Loa", "Stromboli",
    "Mount St. Helens", "Mount Rainier", "Mount Pinatubo", "Eyjafjallajökull", "Teide",
    "Patagonia", "Dolomites", "K2", "Aconcagua", "Drakensberg",
    "Socotra", "Faroe Islands", "Azores", "Palau", "Isle of Skye",
]


def load_word_freq_ranks(path: Optional[Path]) -> Dict[str, int]:
    """Loads 1-based frequency rank from app/src/main/assets/word_freq.bin."""
    ranks: Dict[str, int] = {}
    if not path or not path.is_file():
        return ranks
    rank = 1
    with cdn_base.open_text_stream(str(path)) as fh:
        for line in fh:
            w = cdn_base.normalize_word_key(line.strip())
            if w and w not in ranks:
                ranks[w] = rank
                rank += 1
    return ranks


def strip_gutenberg_boilerplate(raw_text: str) -> str:
    text = raw_text.replace("\r\n", "\n")
    for marker in GUTENBERG_START_MARKERS:
        idx = text.find(marker)
        if idx != -1:
            nl = text.find("\n", idx)
            if nl != -1:
                text = text[nl + 1 :]
            break
    for marker in GUTENBERG_END_MARKERS:
        idx = text.find(marker)
        if idx != -1:
            text = text[:idx]
            break
    return text.strip()


def clean_level_prose(raw_text: str, is_gutenberg: bool = False) -> str:
    """
    Mirrors Android TextCleaner.cleanWikiExtract + cleanLevelPassage:
    strips MediaWiki headings, reference sections, citations, URLs, bullet fragments,
    and merges short lines into clean paragraphs.
    """
    if not raw_text:
        return ""
    text = strip_gutenberg_boilerplate(raw_text) if is_gutenberg else raw_text.replace("\r\n", "\n")
    text = html.unescape(text)

    if is_gutenberg:
        # Unwrap hard-wrapped 72-column Gutenberg prose while preserving blank-line paragraph breaks
        raw_paras = re.split(r"\n\s*\n", text)
        unwrapped_paras: List[str] = []
        for rp in raw_paras:
            lines = [ln.strip() for ln in rp.splitlines() if ln.strip()]
            if not lines:
                continue
            joined = " ".join(lines)
            if CHAPTER_HEADING_RE.match(joined) and len(joined.split()) <= 16:
                continue
            if joined.upper() in ("CONTENTS", "TABLE OF CONTENTS", "ILLUSTRATIONS", "PREFACE", "INTRODUCTION"):
                continue
            unwrapped_paras.append(joined)
        text = "\n\n".join(unwrapped_paras)

    kept_lines: List[str] = []
    skipping_section = False
    for raw_line in text.splitlines():
        trimmed = raw_line.strip()
        if not trimmed:
            if not skipping_section and kept_lines and kept_lines[-1] != "":
                kept_lines.append("")
            continue
        m = WIKI_HEADING_RE.match(trimmed)
        if m:
            sec_title = m.group(1).strip()
            skipping_section = bool(DROPPED_WIKI_SECTION_RE.match(sec_title))
            if not skipping_section and kept_lines and kept_lines[-1] != "":
                kept_lines.append("")
            continue
        if skipping_section:
            continue
        if BULLET_OR_NUM_LINE_RE.match(trimmed):
            continue
        if DROPPED_WIKI_SECTION_RE.match(trimmed.rstrip(":")):
            skipping_section = True
            continue
        kept_lines.append(trimmed)

    cleaned = "\n".join(kept_lines)
    cleaned = CITATION_RE.sub("", cleaned)
    cleaned = URL_RE.sub("", cleaned)
    cleaned = re.sub(r"\(\s*[,;:.\-]*\s*\)|\[\s*[,;:.\-]*\s*]", "", cleaned)
    cleaned = re.sub(r"\s+([,.;:!?])", r"\1", cleaned)

    raw_paragraphs = re.split(r"\n\s*\n", cleaned)
    good_paras: List[str] = []
    buffer_para: List[str] = []
    buffer_words = 0

    for rp in raw_paragraphs:
        para = WHITESPACE_RE.sub(" ", rp).strip()
        wc = cdn_base.count_words(para)
        if wc < 8:
            continue
        # Require sentence-like prose (avoid pure table rows / metadata headers)
        if not any(ch in para for ch in (".", "!", "?")):
            continue
        buffer_para.append(para)
        buffer_words += wc
        if buffer_words >= 42:
            good_paras.append(" ".join(buffer_para))
            buffer_para = []
            buffer_words = 0

    if buffer_para and buffer_words >= 20:
        if good_paras:
            good_paras[-1] = f"{good_paras[-1]} {' '.join(buffer_para)}"
        else:
            good_paras.append(" ".join(buffer_para))

    return "\n\n".join(good_paras).strip()


def trim_to_word_window(text: str, min_words: int, max_words: int) -> str:
    """
    Caps prose cleanly on complete sentence boundaries between [min_words, max_words]
    whenever source text is long enough.
    """
    if not text:
        return ""
    total = cdn_base.count_words(text)
    if total <= max_words:
        return text

    paras = [p.strip() for p in text.split("\n\n") if p.strip()]
    out_paras: List[str] = []
    accum = 0

    for para in paras:
        pwc = cdn_base.count_words(para)
        if accum + pwc <= max_words:
            out_paras.append(para)
            accum += pwc
            if accum >= min_words and accum >= int(max_words * 0.94):
                break
            continue

        sentences = [s.strip() for s in SENTENCE_SPLIT_RE.split(para) if s.strip()]
        partial: List[str] = []
        for s in sentences:
            swc = cdn_base.count_words(s)
            if accum + swc <= max_words:
                partial.append(s)
                accum += swc
            elif accum < min_words:
                # Include one more complete sentence so we never fall below min_words
                partial.append(s)
                accum += swc
                break
            else:
                break
        if partial:
            out_paras.append(" ".join(partial))
        break

    result = "\n\n".join(out_paras).strip()
    if cdn_base.count_words(result) < min_words and total >= min_words:
        # Fallback: take paragraphs sequentially until >= min_words
        out_paras = []
        accum = 0
        for para in paras:
            out_paras.append(para)
            accum += cdn_base.count_words(para)
            if accum >= min_words:
                break
        result = "\n\n".join(out_paras).strip()
    return result


def compute_reading_maturity(
    text: str,
    freq_ranks: Dict[str, int],
    source_tier_weight: float = 0.25,
) -> float:
    """
    Scores passage reading maturity on a ~0..100 scale using:
      1. Lexical rarity (fraction of >=4-letter words outside top-6,000 + mean log rank in word_freq.bin)
      2. Average sentence length (words per sentence)
      3. Average word length (characters per alpha token)
      4. Source stylistic tier weight (Simple Wiki < En Wiki < Wikisource/Gutenberg)
    """
    tokens = WORD_ALPHA_RE.findall(text.lower())
    if not tokens:
        return 0.0

    # Sample up to 3,500 tokens evenly across passage for O(1) fast scoring on 20k-word texts
    step = max(1, len(tokens) // 3500)
    sampled = tokens[::step]

    content_words = [w for w in sampled if len(w) >= 4] or sampled
    avg_word_len = sum(len(w) for w in sampled) / float(len(sampled))

    rare_count = 0
    rank_scores: List[float] = []
    max_rank = max(len(freq_ranks), 50_000)
    for w in content_words:
        r = freq_ranks.get(w)
        if r is None or r > 6_000:
            rare_count += 1
        eff_rank = r if r is not None else max_rank
        rank_scores.append(math.log10(max(1, eff_rank)) / math.log10(max_rank))

    rare_ratio = rare_count / float(len(content_words))
    mean_rank_norm = sum(rank_scores) / float(len(rank_scores))

    sentences = [s for s in SENTENCE_SPLIT_RE.split(text[:40_000]) if cdn_base.count_words(s) >= 3]
    if sentences:
        avg_sent_len = sum(cdn_base.count_words(s) for s in sentences) / float(len(sentences))
    else:
        avg_sent_len = 16.0

    sent_norm = max(0.0, min(1.0, (avg_sent_len - 9.0) / 22.0))
    word_len_norm = max(0.0, min(1.0, (avg_word_len - 3.8) / 2.2))

    score = (
        0.38 * mean_rank_norm
        + 0.24 * rare_ratio
        + 0.20 * sent_norm
        + 0.12 * word_len_norm
        + 0.06 * max(0.0, min(1.0, source_tier_weight))
    ) * 100.0
    return round(score, 3)


def build_batch_spec(batch_index: int) -> Dict[str, Any]:
    """
    Deterministic 100-batch specification (`batch_index` 0..99).
    Every single batch receives its own unique topic & fresh query set from `BATCH_TOPICS_100`
    aligned with its reading maturity tier, while word counts scale from ~1,000 -> ~20,000 words.
    """
    safe_idx = max(0, min(MAX_BATCHES - 1, batch_index))
    topic_title, theme, base_queries = BATCH_TOPICS_100[safe_idx]
    start_level = safe_idx * BATCH_SIZE + 1
    end_level = (safe_idx + 1) * BATCH_SIZE
    min_words_start = cdn_base.offline_campaign_word_count(start_level)
    max_words_end = cdn_base.offline_campaign_word_count(end_level)

    if safe_idx < 20:
        sources = ["simple_wiki", "en_wiki", "gutenberg_short"]
    elif safe_idx < 50:
        sources = ["en_wiki", "wikivoyage", "gutenberg"]
    elif safe_idx < 75:
        sources = ["en_wiki", "wikisource", "gutenberg"]
    else:
        sources = ["gutenberg", "wikisource", "en_wiki"]

    queries = list(base_queries)
    if safe_idx == 0:
        queries = BATCH_1_TITLES + queries

    return {
        "batchIndex": safe_idx,
        "startLevel": start_level,
        "endLevel": end_level,
        "title": topic_title,
        "theme": theme,
        "minWordsStart": min_words_start,
        "maxWordsEnd": max_words_end,
        "sources": sources,
        "queries": queries,
    }


def _http_get_json(url: str, timeout: int = 20, retries: int = 2) -> Optional[Dict[str, Any]]:
    raw = _http_get_text(url, timeout=timeout, max_bytes=4_000_000, retries=retries)
    if not raw:
        return None
    try:
        data = json.loads(raw)
        return data if isinstance(data, dict) else None
    except Exception:
        return None


_TLS_HTTP = threading.local()
_WIKI_RATE_LOCK = threading.Lock()
_WIKI_LAST_REQ_TS = 0.0
_WIKI_MIN_INTERVAL_S = 0.32


def _polite_wiki_wait(host: str) -> None:
    """Keep Wikimedia API requests polite on shared cloud/CI IPs to avoid HTTP 429 blocks."""
    global _WIKI_LAST_REQ_TS
    low = host.lower()
    if not ("wikipedia.org" in low or "wikivoyage.org" in low or "wikisource.org" in low or "wikimedia.org" in low):
        return
    with _WIKI_RATE_LOCK:
        now = time.monotonic()
        wait = _WIKI_MIN_INTERVAL_S - (now - _WIKI_LAST_REQ_TS)
        if wait > 0:
            time.sleep(wait)
        _WIKI_LAST_REQ_TS = time.monotonic()


def _http_get_text(url: str, timeout: int = 20, max_bytes: int = 3_500_000, retries: int = 3) -> Optional[str]:
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme == "https" and parsed.netloc and not parsed.username:
        host = parsed.netloc
        path = parsed.path or "/"
        if parsed.query:
            path = f"{path}?{parsed.query}"
        conns = getattr(_TLS_HTTP, "conns", None)
        if conns is None:
            conns = {}
            _TLS_HTTP.conns = conns

        for attempt in range(retries + 1):
            _polite_wiki_wait(host)
            conn = conns.get(host)
            if conn is None:
                conn = http.client.HTTPSConnection(host, timeout=timeout)
                conns[host] = conn
            else:
                conn.timeout = timeout
            try:
                conn.request(
                    "GET",
                    path,
                    headers={
                        "User-Agent": USER_AGENT,
                        "Accept": "application/json, text/plain, */*",
                        "Accept-Encoding": "gzip",
                        "Connection": "keep-alive",
                    },
                )
                resp = conn.getresponse()
                raw = resp.read(max_bytes + 1)
                if resp.status in (301, 302, 303, 307, 308):
                    loc = resp.getheader("Location")
                    if loc:
                        url = urllib.parse.urljoin(url, loc)
                        break  # Fall through to urllib redirect handler
                if resp.status in (429, 500, 502, 503, 504):
                    if attempt < retries:
                        ra = resp.getheader("Retry-After")
                        delay = float(ra) if ra and ra.isdigit() else 1.2 * (2 ** attempt)
                        time.sleep(min(20.0, max(1.0, delay)))
                        continue
                    return None
                if resp.status != 200:
                    return None
                if len(raw) > max_bytes:
                    raw = raw[:max_bytes]
                if "gzip" in str(resp.getheader("Content-Encoding") or "").lower():
                    try:
                        raw = zlib.decompress(raw, 16 + zlib.MAX_WBITS)
                    except Exception:
                        pass
                return raw.decode("utf-8", errors="replace")
            except Exception:
                try:
                    conn.close()
                except Exception:
                    pass
                conns.pop(host, None)
                if attempt < retries:
                    time.sleep(0.8 * (attempt + 1))
                    continue
                return None

    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "application/json, text/plain, */*",
        },
    )
    for attempt in range(retries + 1):
        _polite_wiki_wait(urllib.parse.urlsplit(url).netloc)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw = resp.read(max_bytes + 1)
                if len(raw) > max_bytes:
                    raw = raw[:max_bytes]
                return raw.decode("utf-8", errors="replace")
        except urllib.error.HTTPError as exc:
            if exc.code in (429, 500, 502, 503, 504) and attempt < retries:
                ra = exc.headers.get("Retry-After") if exc.headers else None
                delay = float(ra) if ra and ra.isdigit() else 1.2 * (2 ** attempt)
                time.sleep(min(20.0, max(1.0, delay)))
                continue
            return None
        except Exception:
            if attempt < retries:
                time.sleep(0.5 * (attempt + 1))
                continue
            return None
    return None


def _fetch_single_wiki_extract(
    title: str,
    host: str,
    theme: str,
    source_tier_weight: float,
    min_words: int,
) -> Optional[Dict[str, Any]]:
    params = urllib.parse.urlencode({
        "action": "query",
        "titles": title.strip(),
        "redirects": "1",
        "prop": "extracts|info",
        "explaintext": "1",
        "exsectionformat": "wiki",
        "inprop": "url",
        "format": "json",
    })
    data = _http_get_json(f"https://{host}/w/api.php?{params}", timeout=10, retries=1)
    if not data:
        return None
    pages = data.get("query", {}).get("pages", {})
    if not isinstance(pages, dict):
        return None
    for page in pages.values():
        if not isinstance(page, dict) or page.get("missing") is not None:
            continue
        p_title = str(page.get("title") or "").strip()
        extract = str(page.get("extract") or "").strip()
        if not p_title or not extract:
            continue
        cleaned = clean_level_prose(extract, is_gutenberg=False)
        wc = cdn_base.count_words(cleaned)
        if wc < min_words:
            continue
        return {
            "title": p_title,
            "theme": theme,
            "body": cleaned,
            "wordCount": wc,
            "sourceUrl": str(page.get("fullurl") or f"https://{host}/wiki/{urllib.parse.quote(p_title)}"),
            "sourceTierWeight": source_tier_weight,
        }
    return None


def fetch_wiki_extracts_by_titles(
    titles: Sequence[str],
    host: str,
    theme: str,
    source_tier_weight: float,
    min_words: int,
    max_workers: int = 8,
    target_count: Optional[int] = None,
) -> List[Dict[str, Any]]:
    clean_titles = [t.strip() for t in titles if t and t.strip()]
    if not clean_titles:
        return []
    out: List[Dict[str, Any]] = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as pool:
        futs = [
            pool.submit(_fetch_single_wiki_extract, t, host, theme, source_tier_weight, min_words)
            for t in clean_titles
        ]
        for fut in concurrent.futures.as_completed(futs):
            try:
                res = fut.result()
                if res is not None:
                    out.append(res)
                    if target_count is not None and len(out) >= target_count:
                        for rem in futs:
                            rem.cancel()
                        break
            except Exception:
                pass
    return out


def fetch_wiki_search_titles(query: str, host: str, limit: int = 15, offset: int = 0) -> List[str]:
    params = urllib.parse.urlencode({
        "action": "query",
        "list": "search",
        "srsearch": query.strip(),
        "srlimit": str(min(25, max(5, limit))),
        "sroffset": str(max(0, offset)),
        "format": "json",
    })
    data = _http_get_json(f"https://{host}/w/api.php?{params}", timeout=10, retries=1)
    if not data:
        return []
    hits = data.get("query", {}).get("search", [])
    return [str(h.get("title") or "").strip() for h in hits if isinstance(h, dict) and h.get("title")]


def fetch_wiki_search_extracts(
    query: str,
    host: str,
    theme: str,
    source_tier_weight: float,
    min_words: int,
    limit: int = 12,
) -> List[Dict[str, Any]]:
    titles = fetch_wiki_search_titles(query, host, limit=limit)
    return fetch_wiki_extracts_by_titles(
        titles=titles,
        host=host,
        theme=theme,
        source_tier_weight=source_tier_weight,
        min_words=min_words,
        max_workers=6,
    )


def split_gutenberg_book_into_passages(
    book_title: str,
    raw_text: str,
    theme: str,
    source_url: str,
    min_words: int,
    max_words_cap: int,
) -> List[Dict[str, Any]]:
    """
    Splits a single public-domain book into distinct chapter-sized or multi-chapter
    passages meeting `min_words` without repeating any text.
    """
    cleaned = clean_level_prose(raw_text, is_gutenberg=True)
    if not cleaned:
        return []
    paras = [p.strip() for p in cleaned.split("\n\n") if p.strip()]
    out: List[Dict[str, Any]] = []
    cur_paras: List[str] = []
    cur_words = 0
    part_idx = 1

    for p in paras:
        pwc = cdn_base.count_words(p)
        cur_paras.append(p)
        cur_words += pwc
        if cur_words >= min_words:
            body = trim_to_word_window("\n\n".join(cur_paras), min_words=min_words, max_words=max_words_cap)
            wc = cdn_base.count_words(body)
            if wc >= min_words:
                out.append({
                    "title": f"{book_title} — Folio {part_idx}",
                    "theme": theme,
                    "body": body,
                    "wordCount": wc,
                    "sourceUrl": f"{source_url}#part={part_idx}",
                    "sourceTierWeight": 0.65,
                })
                part_idx += 1
            cur_paras = []
            cur_words = 0
    return out


GUTENBERG_CURATED_CATALOG: List[Tuple[int, str, str]] = [
    # --- Literature, Epics & Fiction ---
    (21, "Aesop's Fables", "LITERATURE"),
    (2591, "Grimms' Fairy Tales", "LITERATURE"),
    (1597, "Andersen's Fairy Tales", "LITERATURE"),
    (120, "Treasure Island", "LITERATURE"),
    (236, "The Jungle Book", "LITERATURE"),
    (103, "Around the World in Eighty Days", "LITERATURE"),
    (1661, "The Adventures of Sherlock Holmes", "LITERATURE"),
    (2852, "The Hound of the Baskervilles", "LITERATURE"),
    (244, "A Study in Scarlet", "LITERATURE"),
    (2097, "The Sign of the Four", "LITERATURE"),
    (108, "The Return of Sherlock Holmes", "LITERATURE"),
    (164, "Twenty Thousand Leagues Under the Sea", "LITERATURE"),
    (18857, "A Journey to the Center of the Earth", "LITERATURE"),
    (35, "The Time Machine", "LITERATURE"),
    (36, "The War of the Worlds", "LITERATURE"),
    (84, "Frankenstein", "LITERATURE"),
    (43, "Dr. Jekyll and Mr. Hyde", "LITERATURE"),
    (46, "A Christmas Carol", "LITERATURE"),
    (2147, "Works of Edgar Allan Poe Vol 1", "LITERATURE"),
    (2148, "Works of Edgar Allan Poe Vol 2", "LITERATURE"),
    (1727, "The Odyssey", "LITERATURE"),
    (6130, "The Iliad", "LITERATURE"),
    (1342, "Pride and Prejudice", "LITERATURE"),
    (2701, "Moby-Dick", "LITERATURE"),
    (766, "David Copperfield", "LITERATURE"),
    (1184, "The Count of Monte Cristo", "LITERATURE"),
    (2600, "War and Peace", "LITERATURE"),
    (135, "Les Misérables", "LITERATURE"),
    (996, "Don Quixote", "LITERATURE"),
    (1399, "Anna Karenina", "LITERATURE"),
    (28054, "The Brothers Karamazov", "LITERATURE"),
    (2554, "Crime and Punishment", "LITERATURE"),
    (2638, "The Idiot", "LITERATURE"),
    (145, "Middlemarch", "LITERATURE"),
    (1023, "Bleak House", "LITERATURE"),
    (98, "A Tale of Two Cities", "LITERATURE"),
    (580, "The Pickwick Papers", "LITERATURE"),
    (76, "Adventures of Huckleberry Finn", "LITERATURE"),
    (74, "The Adventures of Tom Sawyer", "LITERATURE"),
    (3200, "Complete Works of Mark Twain", "LITERATURE"),
    (514, "Little Women", "LITERATURE"),
    (829, "Gulliver's Travels", "LITERATURE"),
    (521, "Robinson Crusoe", "LITERATURE"),
    (1257, "The Three Musketeers", "LITERATURE"),
    (1259, "Twenty Years After", "LITERATURE"),
    (1260, "Jane Eyre", "LITERATURE"),
    (768, "Wuthering Heights", "LITERATURE"),
    (1400, "Great Expectations", "LITERATURE"),
    (730, "Oliver Twist", "LITERATURE"),
    (25344, "The Scarlet Letter", "LITERATURE"),
    (158, "Emma", "LITERATURE"),
    (161, "Sense and Sensibility", "LITERATURE"),
    (105, "Persuasion", "LITERATURE"),
    (141, "Mansfield Park", "LITERATURE"),
    (121, "Northanger Abbey", "LITERATURE"),
    (155, "The Moonstone", "LITERATURE"),
    (583, "The Woman in White", "LITERATURE"),
    (204, "The Innocence of Father Brown", "LITERATURE"),
    (2226, "Kim", "LITERATURE"),
    (11, "Alice's Adventures in Wonderland", "LITERATURE"),
    (12, "Through the Looking-Glass", "LITERATURE"),
    (174, "The Picture of Dorian Gray", "LITERATURE"),
    (345, "Dracula", "LITERATURE"),
    (4300, "Ulysses", "LITERATURE"),
    (2413, "Madame Bovary", "LITERATURE"),
    (110, "Tess of the d'Urbervilles", "LITERATURE"),
    (6593, "History of Tom Jones", "LITERATURE"),
    (2160, "Expedition of Humphry Clinker", "LITERATURE"),
    (4085, "Adventures of Roderick Random", "LITERATURE"),
    (6761, "Ferdinand Count Fathom", "LITERATURE"),
    (3090, "Short Stories of Guy de Maupassant", "LITERATURE"),
    (57333, "Short Stories by Anton Chekhov", "LITERATURE"),
    (128, "Arabian Nights Entertainments", "LITERATURE"),
    (24869, "The Ramayana of Valmiki", "LITERATURE"),
    (15476, "The Mahabharata Vol 3", "LITERATURE"),
    (8800, "The Divine Comedy", "LITERATURE"),
    (26, "Paradise Lost", "LITERATURE"),
    (16328, "Beowulf", "LITERATURE"),
    (203, "Uncle Tom's Cabin", "LITERATURE"),
    (219, "Heart of Darkness", "LITERATURE"),
    (215, "The Call of the Wild", "LITERATURE"),
    (45, "Anne of Green Gables", "LITERATURE"),
    (113, "The Secret Garden", "LITERATURE"),
    (289, "The Wind in the Willows", "LITERATURE"),
    (3600, "Essays of Michel de Montaigne", "LITERATURE"),
    (16643, "Essays by Ralph Waldo Emerson", "LITERATURE"),
    (2944, "Emerson Essays First Series", "LITERATURE"),
    (56463, "Bacon's Essays and Wisdom", "LITERATURE"),
    (4500, "Complete Works of George Meredith", "LITERATURE"),
    (3254, "Complete Works of John Galsworthy", "LITERATURE"),
    (175, "The Phantom of the Opera", "LITERATURE"),
    (3176, "The Innocents Abroad", "LITERATURE"),

    # --- Astronomy, Physics, Chemistry & Technology ---
    (28247, "Popular History of Astronomy in the 19th Century", "ASTRONOMY"),
    (27378, "The Story of the Heavens", "ASTRONOMY"),
    (46036, "The Sidereal Messenger of Galileo Galilei", "ASTRONOMY"),
    (53740, "The Telescope", "ASTRONOMY"),
    (57320, "Telescopic Work for Starlight Evenings", "ASTRONOMY"),
    (4065, "Side-Lights on Astronomy", "ASTRONOMY"),
    (16767, "Half-hours with the Telescope", "ASTRONOMY"),
    (15620, "Recreations in Astronomy", "ASTRONOMY"),
    (53172, "Stargazing Past and Present", "ASTRONOMY"),
    (40240, "Letters on Astronomy", "ASTRONOMY"),
    (39866, "Terrestrial and Celestial Globes Vol 1", "ASTRONOMY"),
    (39867, "Terrestrial and Celestial Globes Vol 2", "ASTRONOMY"),
    (33504, "Opticks by Isaac Newton", "ASTRONOMY"),
    (52709, "Popular Scientific Recreations", "ASTRONOMY"),
    (55390, "Triumphs and Wonders of the 19th Century", "TECHNOLOGY"),
    (48151, "History of Inventions, Discoveries and Origins", "TECHNOLOGY"),
    (41538, "Progress of Invention in the 19th Century", "TECHNOLOGY"),
    (41160, "The Romance of Modern Invention", "TECHNOLOGY"),
    (28553, "How it Works", "TECHNOLOGY"),
    (14986, "Experimental Researches in Electricity Vol 1", "TECHNOLOGY"),
    (39225, "Modern Machine-Shop Practice Vol I and II", "TECHNOLOGY"),
    (14474, "The Chemical History of a Candle", "TECHNOLOGY"),
    (51326, "The Principles of Chemistry Vol I", "TECHNOLOGY"),
    (54210, "The Principles of Chemistry Vol II", "TECHNOLOGY"),
    (30775, "Elements of Chemistry by Lavoisier", "TECHNOLOGY"),
    (33283, "Calculus Made Easy", "TECHNOLOGY"),
    (53143, "Henley's 20th Century Formulas and Processes", "TECHNOLOGY"),
    (39733, "Cooley's Cyclopaedia of Practical Receipts Vol 1", "TECHNOLOGY"),
    (41957, "Cooley's Cyclopaedia of Practical Receipts Vol 2", "TECHNOLOGY"),
    (5000, "Notebooks of Leonardo da Vinci", "TECHNOLOGY"),

    # --- Biology, Geology, Botany & Medicine ---
    (944, "The Voyage of the Beagle", "BIOLOGY"),
    (3704, "Journal of Researches in Natural History and Geology", "BIOLOGY"),
    (1228, "On the Origin of Species", "BIOLOGY"),
    (2009, "The Origin of Species 6th Edition", "BIOLOGY"),
    (2300, "The Descent of Man", "BIOLOGY"),
    (205, "Walden", "BIOLOGY"),
    (326, "Steep Trails by John Muir", "BIOLOGY"),
    (55264, "On Growth and Form", "BIOLOGY"),
    (33224, "Principles of Geology", "WORLD"),
    (34350, "Manual of Elementary Geology", "WORLD"),
    (27842, "Economic Aspect of Geology", "WORLD"),
    (54889, "Observations of a Naturalist in the Pacific Vol 1", "BIOLOGY"),
    (49572, "Observations of a Naturalist in the Pacific Vol 2", "BIOLOGY"),
    (59131, "Natural History of Pliny Vol 3", "BIOLOGY"),
    (60230, "Natural History of Pliny Vol 2", "BIOLOGY"),
    (61113, "Natural History of Pliny Vol 4", "BIOLOGY"),
    (62704, "Natural History of Pliny Vol 6", "BIOLOGY"),
    (39423, "Manual of Botany of the Northern United States", "BIOLOGY"),
    (33757, "Elements of Botany", "BIOLOGY"),
    (45917, "Origin of Cultivated Plants", "BIOLOGY"),
    (15191, "Commercial Products of the Vegetable Kingdom", "BIOLOGY"),
    (45313, "System of Practical Medicine Vol 2", "BIOLOGY"),
    (53305, "System of Practical Medicine Vol 3", "BIOLOGY"),
    (57628, "Principles of Psychology Vol 1", "BIOLOGY"),
    (26163, "Creative Evolution", "BIOLOGY"),
    (42537, "Avifauna of Micronesia Evolution and Distribution", "BIOLOGY"),

    # --- History, Philosophy, Voyages, Architecture, Music & World ---
    (25717, "Decline and Fall of the Roman Empire Complete", "HISTORY"),
    (4200, "The Diary of Samuel Pepys Complete", "HISTORY"),
    (1301, "The French Revolution: A History", "HISTORY"),
    (7142, "History of the Peloponnesian War", "HISTORY"),
    (2707, "The History of Herodotus Vol 1", "HISTORY"),
    (2848, "Antiquities of the Jews", "HISTORY"),
    (34122, "Roman Society from Nero to Marcus Aurelius", "HISTORY"),
    (38326, "Bede's Ecclesiastical History of England", "HISTORY"),
    (50883, "Narrative and Critical History of America Vol 2", "HISTORY"),
    (44608, "The Babur-nama in English", "HISTORY"),
    (53092, "Ancient Bronze Implements of Great Britain", "HISTORY"),
    (42715, "Pompeii: Its Life and Art", "HISTORY"),
    (45950, "Ancient Society by Lewis H. Morgan", "HISTORY"),
    (2680, "Meditations by Marcus Aurelius", "HISTORY"),
    (1497, "The Republic by Plato", "HISTORY"),
    (8438, "Nicomachean Ethics of Aristotle", "HISTORY"),
    (1232, "The Prince", "HISTORY"),
    (132, "The Art of War", "HISTORY"),
    (20203, "Autobiography of Benjamin Franklin", "HISTORY"),
    (3300, "The Wealth of Nations", "HISTORY"),
    (3207, "Leviathan by Thomas Hobbes", "HISTORY"),
    (7370, "Second Treatise of Government", "HISTORY"),
    (815, "Democracy in America Vol 1", "HISTORY"),
    (34901, "On Liberty by John Stuart Mill", "HISTORY"),
    (852, "Democracy and Education", "HISTORY"),
    (4280, "Critique of Pure Reason", "HISTORY"),
    (45988, "Novum Organum by Francis Bacon", "HISTORY"),
    (5827, "The Problems of Philosophy", "HISTORY"),
    (1998, "Thus Spake Zarathustra", "HISTORY"),
    (4363, "Beyond Good and Evil", "HISTORY"),
    (52319, "Genealogy of Morals", "HISTORY"),
    (3296, "Confessions of St. Augustine", "HISTORY"),
    (18269, "Pascal's Pensées", "HISTORY"),
    (10800, "The Anatomy of Melancholy", "WORLD"),
    (3623, "The Golden Bough", "WORLD"),
    (41360, "Elementary Forms of the Religious Life", "WORLD"),
    (28496, "Introduction to the Science of Sociology", "WORLD"),
    (44884, "Geography of Strabo Vol 1", "WORLD"),
    (8419, "Journals of Lewis and Clark", "WORLD"),
    (10636, "Travels of Marco Polo Vol 1", "WORLD"),
    (12410, "Travels of Marco Polo Vol 2", "WORLD"),
    (64257, "Three Voyages of William Barents to the Arctic", "WORLD"),
    (9815, "Hakluyt's Principal Navigations Vol 1", "WORLD"),
    (25645, "Hakluyt's Principal Navigations Vol 2", "WORLD"),
    (7466, "Hakluyt's Principal Navigations Vol 3", "WORLD"),
    (8107, "Hakluyt's Principal Navigations Vol 4", "WORLD"),
    (28500, "All About Coffee", "WORLD"),
    (20239, "Ten Books on Architecture by Vitruvius", "WORLD"),
    (41687, "How France Built Her Cathedrals", "WORLD"),
    (35898, "The Seven Lamps of Architecture", "WORLD"),
    (48602, "Early Norman Castles of the British Isles", "WORLD"),
    (60518, "Military Architecture in England", "WORLD"),
    (33900, "Principles of Orchestration", "LITERATURE"),
    (40540, "The Complete Opera Book", "LITERATURE"),
    (45259, "Life and Letters of Tchaikovsky", "LITERATURE"),
    (43412, "Life of Mozart Vol 2", "LITERATURE"),
    (5197, "My Life Vol 1 by Richard Wagner", "LITERATURE"),
    (51356, "The Birth of Tragedy", "LITERATURE"),
]

_GUTENBERG_TEXT_CACHE: Dict[str, str] = {}
_GUTENBERG_EXHAUSTED_IDS: Set[int] = set()
_GUTENBERG_CACHE_LOCK = threading.Lock()


def _get_gutenberg_text_cached(text_url: str, timeout: int = 18) -> Optional[str]:
    with _GUTENBERG_CACHE_LOCK:
        cached = _GUTENBERG_TEXT_CACHE.get(text_url)
    if cached is not None:
        return cached
    raw = _http_get_text(text_url, timeout=timeout, max_bytes=12_000_000, retries=1)
    if raw:
        with _GUTENBERG_CACHE_LOCK:
            if len(_GUTENBERG_TEXT_CACHE) >= 80:
                oldest_key = next(iter(_GUTENBERG_TEXT_CACHE))
                _GUTENBERG_TEXT_CACHE.pop(oldest_key, None)
            _GUTENBERG_TEXT_CACHE[text_url] = raw
    return raw


def _search_gutenberg_org_books(
    query: str = "",
    start_index: int = 1,
    max_items: int = 25,
    exclude_ids: Optional[Set[int]] = None,
    sort_order: str = "downloads",
) -> List[Tuple[int, str]]:
    """Fast direct HTML English discovery on gutenberg.org (clamped to Gutenberg's 5000-item search window)."""
    clean_q = query.strip()
    effective_q = f"{clean_q} l.en" if clean_q else "l.en"
    q = urllib.parse.quote(effective_q)
    safe_sort = sort_order if sort_order in ("downloads", "release_date", "title") else "downloads"
    clamped_start = max(1, min(4975, int(start_index)))
    url = f"https://www.gutenberg.org/ebooks/search/?query={q}&sort_order={safe_sort}&start_index={clamped_start}"
    page_html = _http_get_text(url, timeout=14, max_bytes=800_000, retries=1)
    if not page_html:
        return []
    found: List[Tuple[int, str]] = []
    seen_ids: Set[int] = set(exclude_ids or ())
    non_en_or_noise = (
        "(chinese)", "(spanish)", "(french)", "(german)", "(latin)", "(esperanto)",
        "(dutch)", "(italian)", "(portuguese)", "(russian)", "(greek)", "(polish)",
        "(swedish)", "(danish)", "(norwegian)", "(hungarian)", "(finnish)", "(czech)",
        "(tagalog)", "dictionary", "romance of lust", "copyright entries",
        "factbook", "census", "index of ",
    )
    for m in re.finditer(r'href="/ebooks/(\d+)".*?<span class="title">(.*?)</span>', page_html, re.S):
        bid = int(m.group(1))
        if bid in seen_ids:
            continue
        title = html.unescape(WHITESPACE_RE.sub(" ", re.sub(r"<[^>]+>", " ", m.group(2)))).strip()[:85]
        low = title.lower()
        if any(bad in low for bad in non_en_or_noise):
            continue
        seen_ids.add(bid)
        found.append((bid, title))
        if len(found) >= max_items:
            break
    return found


def _filter_unseen_parts(
    parts: List[Dict[str, Any]],
    seen_dedup_keys: Optional[Set[str]],
) -> List[Dict[str, Any]]:
    if not seen_dedup_keys:
        return parts
    kept: List[Dict[str, Any]] = []
    for p in parts:
        url_key = f"u:{str(p.get('sourceUrl') or '').strip().lower()}"
        fp = f"b:{hashlib.sha1(str(p.get('body') or '')[:400].encode('utf-8')).hexdigest()[:12]}"
        if url_key in seen_dedup_keys or fp in seen_dedup_keys:
            continue
        kept.append(p)
    return kept


def fetch_gutenberg_candidates(
    query: str,
    theme: str,
    min_words: int,
    max_words_cap: int,
    max_books: int = 3,
    batch_index: int = 0,
    seen_dedup_keys: Optional[Set[str]] = None,
    needed_count: int = 12,
    needed_words: int = 0,
    allow_search_fallback: bool = True,
    attempted_ids: Optional[Set[int]] = None,
) -> List[Dict[str, Any]]:
    out: List[Dict[str, Any]] = []
    out_words = 0
    local_attempted = attempted_ids if attempted_ids is not None else set()
    with _GUTENBERG_CACHE_LOCK:
        exhausted_snapshot = set(_GUTENBERG_EXHAUSTED_IDS)
    skip_ids = exhausted_snapshot | local_attempted

    q_words = {w.lower() for w in WORD_ALPHA_RE.findall(query) if len(w) >= 3}
    matched = [
        entry for entry in GUTENBERG_CURATED_CATALOG
        if entry[0] not in skip_ids and any(qw in entry[1].lower() for qw in q_words)
    ]
    start = (batch_index * max(1, max_books)) % len(GUTENBERG_CURATED_CATALOG)
    rotated_catalog = [
        GUTENBERG_CURATED_CATALOG[(start + i) % len(GUTENBERG_CURATED_CATALOG)]
        for i in range(len(GUTENBERG_CURATED_CATALOG))
    ]
    seen_ids = {e[0] for e in matched} | skip_ids
    ordered_books = matched + [e for e in rotated_catalog if e[0] not in seen_ids]
    # For very deep batches (86..100), cap curated re-scans to 28 books before jumping to deep uncurated Gutenberg pages
    if batch_index >= 85 and len(ordered_books) > 28:
        ordered_books = ordered_books[:28]

    def _load_one_book(entry: Tuple[int, str, str]) -> List[Dict[str, Any]]:
        ebook_id, book_title, book_theme = entry
        with _GUTENBERG_CACHE_LOCK:
            local_attempted.add(ebook_id)
        text_url = f"https://www.gutenberg.org/cache/epub/{ebook_id}/pg{ebook_id}.txt"
        raw = _get_gutenberg_text_cached(text_url, timeout=18)
        if not raw:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(ebook_id)
            return []
        parts = split_gutenberg_book_into_passages(
            book_title=book_title,
            raw_text=raw,
            theme=theme or book_theme,
            source_url=text_url,
            min_words=min_words,
            max_words_cap=max_words_cap,
        )
        if not parts:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(ebook_id)
            return []
        unseen = _filter_unseen_parts(parts, seen_dedup_keys)
        if not unseen:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(ebook_id)
        return unseen

    # Scan curated catalog in small concurrent waves until volume/count & contributing books satisfied
    productive_books = 0
    wave_size = 4
    for idx in range(0, len(ordered_books), wave_size):
        chunk = ordered_books[idx : idx + wave_size]
        with concurrent.futures.ThreadPoolExecutor(max_workers=wave_size) as pool:
            for unseen_parts in pool.map(_load_one_book, chunk):
                if unseen_parts:
                    productive_books += 1
                    out.extend(unseen_parts)
                    out_words += sum(int(p.get("wordCount", 0)) for p in unseen_parts)
        if len(out) >= needed_count and out_words >= needed_words:
            return out
        if productive_books >= max_books and len(out) >= needed_count and needed_words <= 0:
            return out
        if idx >= max_books * 3 and out_words >= needed_words and len(out) >= needed_count:
            return out

    if not allow_search_fallback:
        return out

    # Multi-page deep English gutenberg.org search fallback (stays inside Gutenberg's 1..4975 window across sort orders)
    base_start = 201 + ((batch_index * 75) % 4500) if batch_index >= 50 else 1 + ((batch_index * 25) % 400)
    existing_catalog_ids = {e[0] for e in GUTENBERG_CURATED_CATALOG}
    search_pages = [
        (query.split()[0] if query.strip() else "", 1, "downloads"),
        ("", 1 + ((base_start - 1) % 4700), "downloads"),
        ("", 1 + ((base_start + 24) % 4700), "downloads"),
        ("", 1 + ((base_start + 49) % 4700), "downloads"),
        ("", 1 + ((base_start - 1) % 4700), "release_date"),
        ("", 1 + ((base_start + 24) % 4700), "release_date"),
        ("", 1 + ((base_start - 1) % 4700), "title"),
    ]
    for s_query, s_idx, s_sort in search_pages:
        with _GUTENBERG_CACHE_LOCK:
            cur_skip = existing_catalog_ids | _GUTENBERG_EXHAUSTED_IDS | local_attempted
        discovered_books = _search_gutenberg_org_books(
            query=s_query,
            start_index=s_idx,
            max_items=25,
            exclude_ids=cur_skip,
            sort_order=s_sort,
        )
        extra_entries = [(bid, btitle, theme) for bid, btitle in discovered_books if bid not in cur_skip]
        for idx in range(0, len(extra_entries), wave_size):
            chunk = extra_entries[idx : idx + wave_size]
            with concurrent.futures.ThreadPoolExecutor(max_workers=wave_size) as pool:
                for unseen_parts in pool.map(_load_one_book, chunk):
                    if unseen_parts:
                        out.extend(unseen_parts)
                        out_words += sum(int(p.get("wordCount", 0)) for p in unseen_parts)
            if len(out) >= needed_count and out_words >= needed_words:
                return out
    return out


def assign_batch_levels_with_2d_maturity(
    batch_spec: Dict[str, Any],
    candidates: Sequence[Dict[str, Any]],
    freq_ranks: Dict[str, int],
    seen_dedup_keys: Set[str],
) -> Dict[int, Dict[str, Any]]:
    """
    Deduplicates candidates globally, scores every passage with `compute_reading_maturity`,
    and assigns 100 passages to `startLevel..endLevel` sorted in ascending reading maturity
    (Slot 1 easiest in batch -> Slot 100 deepest in batch), while guaranteeing every level
    meets `offlineCampaignWordCount(level)`.
    """
    start_lvl = int(batch_spec["startLevel"])
    end_lvl = int(batch_spec["endLevel"])
    required_counts = {lvl: cdn_base.offline_campaign_word_count(lvl) for lvl in range(start_lvl, end_lvl + 1)}
    min_req = required_counts[start_lvl]

    unique_scored: List[Dict[str, Any]] = []
    for cand in candidates:
        title = str(cand.get("title") or "").strip()
        body = str(cand.get("body") or "").strip()
        if not title or not body:
            continue
        wc = cdn_base.count_words(body)
        if wc < min_req:
            continue
        url_key = str(cand.get("sourceUrl") or "").strip().lower()
        title_norm = re.sub(r"[^a-z0-9]+", " ", title.lower()).strip()
        body_fp = hashlib.sha1(body[:400].encode("utf-8")).hexdigest()[:12]
        dedup_key = f"u:{url_key}" if url_key else f"t:{title_norm}"
        if dedup_key in seen_dedup_keys or f"b:{body_fp}" in seen_dedup_keys:
            continue
        seen_dedup_keys.add(dedup_key)
        seen_dedup_keys.add(f"b:{body_fp}")

        maturity = compute_reading_maturity(
            body,
            freq_ranks=freq_ranks,
            source_tier_weight=float(cand.get("sourceTierWeight", 0.25)),
        )
        item = dict(cand)
        item["wordCount"] = wc
        item["maturityScore"] = maturity
        unique_scored.append(item)

    if len(unique_scored) < BATCH_SIZE:
        raise ValueError(
            f"Batch {batch_spec['batchIndex'] + 1} collected {len(unique_scored)} unique eligible passages, "
            f"need {BATCH_SIZE}."
        )

    # First reserve passages tall enough for the longest levels (backwards from end_lvl -> start_lvl),
    # then sort assigned items by maturityScore ascending while respecting each slot's minimum wordCount!
    pool = sorted(unique_scored, key=lambda x: (x["maturityScore"], x["wordCount"]))
    assigned_by_slot: List[Optional[Dict[str, Any]]] = [None] * BATCH_SIZE

    # Assign heaviest word-count slots first from eligible candidates having lowest maturity?
    # Better: assign longest-required slots first from eligible candidates in descending maturity bias
    # so higher slots naturally get both longer AND higher-maturity passages!
    remaining = list(pool)
    for slot_idx in range(BATCH_SIZE - 1, -1, -1):
        lvl = start_lvl + slot_idx
        req_wc = required_counts[lvl]
        eligible_indices = [i for i, c in enumerate(remaining) if c["wordCount"] >= req_wc]
        if not eligible_indices:
            raise ValueError(
                f"Batch {batch_spec['batchIndex'] + 1} slot {lvl} requires >= {req_wc} words, "
                f"no remaining candidate meets this length."
            )
        # Pick highest-maturity eligible candidate for high slots, lowest for low slots
        chosen_idx = eligible_indices[-1]
        assigned_by_slot[slot_idx] = remaining.pop(chosen_idx)

    # Fine-grained bubble/pairwise swap pass: whenever slot i < j and both satisfy each other's
    # wordCount requirement AND maturity[i] > maturity[j], swap them so 1..100 is strictly ascending!
    slots = [x for x in assigned_by_slot if x is not None]
    for _ in range(BATCH_SIZE):
        swapped = False
        for i in range(BATCH_SIZE - 1):
            lvl_i = start_lvl + i
            lvl_j = start_lvl + i + 1
            if slots[i]["maturityScore"] > slots[i + 1]["maturityScore"]:
                if (
                    slots[i + 1]["wordCount"] >= required_counts[lvl_i]
                    and slots[i]["wordCount"] >= required_counts[lvl_j]
                ):
                    slots[i], slots[i + 1] = slots[i + 1], slots[i]
                    swapped = True
        if not swapped:
            break

    levels_out: Dict[int, Dict[str, Any]] = {}
    for offset, cand in enumerate(slots):
        lvl = start_lvl + offset
        req_wc = required_counts[lvl]
        cap_wc = max(req_wc + 120, int(req_wc * 1.12))
        trimmed_body = trim_to_word_window(cand["body"], min_words=req_wc, max_words=cap_wc)
        actual_wc = cdn_base.count_words(trimmed_body)
        if actual_wc < req_wc:
            trimmed_body = cand["body"]
            actual_wc = cdn_base.count_words(trimmed_body)

        levels_out[lvl] = {
            "level": lvl,
            "title": cand["title"],
            "theme": cand.get("theme") or batch_spec["theme"],
            "wordCount": actual_wc,
            "maturityScore": cand["maturityScore"],
            "body": trimmed_body,
            "handcraftedClues": {},
        }
    return levels_out


def fetch_candidates_for_batch(
    batch_spec: Dict[str, Any],
    seen_dedup_keys: Optional[Set[str]] = None,
) -> List[Dict[str, Any]]:
    """
    Fetches >= 110 unique candidate passages for one 100-level batch from open-data sources
    (`simple.wikipedia.org`, `en.wikipedia.org`, `en.wikisource.org`, `gutendex.com`).
    If individual articles are shorter than high-word-count batch targets (e.g. Batches 55..100),
    merges thematically matched articles cleanly into longer folio chapters without repetition.
    """
    min_words = int(batch_spec["minWordsStart"])
    max_words_end = int(batch_spec["maxWordsEnd"])
    theme = str(batch_spec["theme"])
    queries = list(batch_spec["queries"])
    sources = list(batch_spec["sources"])
    global_seen = seen_dedup_keys or set()

    # Fetch raw articles at a generous floor; shorter wiki extracts can be stitched into multi-section folios for deep batches
    raw_floor = 450 if max_words_end <= 1_800 else 650
    raw_candidates: List[Dict[str, Any]] = []

    def _dedup_pool(items: Sequence[Dict[str, Any]]) -> List[Dict[str, Any]]:
        deduped_out: List[Dict[str, Any]] = []
        local_titles: Set[str] = set()
        local_urls: Set[str] = set()
        local_fps: Set[str] = set()
        for c in items:
            title_raw = str(c.get("title") or "").strip()
            body_raw = str(c.get("body") or "").strip()
            title_key = title_raw.lower()
            title_norm = re.sub(r"[^a-z0-9]+", " ", title_key).strip()
            url_raw = str(c.get("sourceUrl") or "").strip().lower()
            url_key = f"u:{url_raw}" if url_raw else ""
            fp = f"b:{hashlib.sha1(body_raw[:400].encode('utf-8')).hexdigest()[:12]}"
            global_key = url_key if url_key else f"t:{title_norm}"
            if (
                not title_key
                or not body_raw
                or title_key in local_titles
                or (url_key and url_key in local_urls)
                or fp in local_fps
                or global_key in global_seen
                or fp in global_seen
            ):
                continue
            local_titles.add(title_key)
            if url_key:
                local_urls.add(url_key)
            local_fps.add(fp)
            deduped_out.append(c)
        return deduped_out

    if batch_spec["batchIndex"] == 0 and "simple_wiki" in sources:
        # Direct curated title fetch on Simple + En Wiki for crisp Batch 1 starter levels
        raw_candidates.extend(
            fetch_wiki_extracts_by_titles(
                BATCH_1_TITLES[:50],
                host="simple.wikipedia.org",
                theme=theme,
                source_tier_weight=0.05,
                min_words=min_words,
                max_workers=6,
            )
        )
        raw_candidates.extend(
            fetch_wiki_extracts_by_titles(
                BATCH_1_TITLES,
                host="en.wikipedia.org",
                theme=theme,
                source_tier_weight=0.25,
                min_words=min_words,
                max_workers=6,
            )
        )

    start_lvl = int(batch_spec["startLevel"])
    end_lvl = int(batch_spec["endLevel"])
    required_total_words = sum(
        cdn_base.offline_campaign_word_count(lvl) for lvl in range(start_lvl, end_lvl + 1)
    )
    batch_idx = int(batch_spec["batchIndex"])
    target_word_budget = int(required_total_words * (1.35 if batch_idx >= 75 else 1.30))

    # Collect candidate titles via fast search, checking UNIQUE deduplicated count (not raw count)
    attempted_book_ids: Set[int] = set()
    if len(_dedup_pool(raw_candidates)) < 130:
        discovered_titles: List[Tuple[str, str, float]] = []
        seen_t: Set[str] = {str(c.get("title") or "").strip().lower() for c in raw_candidates}

        def _search_q(q: str) -> List[Tuple[str, str, float]]:
            found: List[Tuple[str, str, float]] = []
            if "simple_wiki" in sources:
                for t in fetch_wiki_search_titles(q, "simple.wikipedia.org", limit=10, offset=0):
                    found.append((t, "simple.wikipedia.org", 0.05))
            if "en_wiki" in sources:
                for t in fetch_wiki_search_titles(q, "en.wikipedia.org", limit=24, offset=0):
                    found.append((t, "en.wikipedia.org", 0.25))
            if "wikivoyage" in sources:
                for t in fetch_wiki_search_titles(q, "en.wikivoyage.org", limit=8, offset=0):
                    found.append((t, "en.wikivoyage.org", 0.20))
            if "wikisource" in sources:
                for t in fetch_wiki_search_titles(q, "en.wikisource.org", limit=10, offset=0):
                    found.append((t, "en.wikisource.org", 0.50))
            return found

        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            for fut in concurrent.futures.as_completed([pool.submit(_search_q, q) for q in queries[:14]]):
                try:
                    for t, host, tier_w in fut.result():
                        kl = t.lower()
                        if kl not in seen_t and f"t:{re.sub(r'[^a-z0-9]+', ' ', kl).strip()}" not in global_seen:
                            seen_t.add(kl)
                            discovered_titles.append((t, host, tier_w))
                except Exception:
                    pass

        unique_titles_fetched: Set[str] = {str(c.get("title") or "").strip().lower() for c in raw_candidates}
        running_words = sum(int(c.get("wordCount", 0)) for c in _dedup_pool(raw_candidates))
        # For high-word-count batches (>= 76), pull ~110 focused topic Wikipedia extracts fast, then bulk long-form Gutenberg volumes
        wiki_title_cap = 110 if batch_idx >= 75 else 320
        wiki_early_stop_count = 75 if batch_idx >= 75 else 150
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            futs = [
                pool.submit(_fetch_single_wiki_extract, t, host, theme, tier_w, raw_floor)
                for (t, host, tier_w) in discovered_titles[:wiki_title_cap]
            ]
            for fut in concurrent.futures.as_completed(futs):
                try:
                    res = fut.result()
                    if res is not None:
                        t_key = str(res.get("title") or "").strip().lower()
                        raw_candidates.append(res)
                        if t_key and t_key not in unique_titles_fetched:
                            unique_titles_fetched.add(t_key)
                            running_words += int(res.get("wordCount", 0))
                        if len(unique_titles_fetched) >= wiki_early_stop_count and (
                            batch_idx >= 75 or running_words >= target_word_budget
                        ):
                            for rem in futs:
                                rem.cancel()
                            break
                except Exception:
                    pass

    deduped = _dedup_pool(raw_candidates)
    total_unique_words = sum(int(c.get("wordCount", 0)) for c in deduped)

    # Pull Gutenberg books concurrently when word budget / article count needs boosting (and always for Batches 51..100)
    need_more_volume = len(deduped) < 120 or total_unique_words < target_word_budget
    if need_more_volume or ("gutenberg" in sources and batch_idx >= 50):
        words_deficit = max(0, target_word_budget - total_unique_words)
        if batch_idx >= 75:
            # Split long books into ~3.8k-5.6k word chunks so 3-4 chunks pack tightly toward 10k-20k folios with minimal overshoot
            gb_split_min = max(3_400, (max_words_end // 4) + 150)
            gb_split_max = max(5_200, (max_words_end // 3) + 450)
            gb_max_books = 18
            gb_needed = 180
        else:
            gb_split_min = min_words
            gb_split_max = max(max_words_end + 300, 2_000)
            gb_max_books = 6 if max_words_end >= 5_000 else (3 if need_more_volume else 1)
            gb_needed = 65 if max_words_end >= 5_000 else 30

        added = fetch_gutenberg_candidates(
            " ".join(queries[:4]),
            theme=theme,
            min_words=gb_split_min,
            max_words_cap=gb_split_max,
            max_books=gb_max_books,
            batch_index=batch_idx,
            seen_dedup_keys=global_seen,
            needed_count=gb_needed,
            needed_words=words_deficit,
            allow_search_fallback=need_more_volume,
            attempted_ids=attempted_book_ids,
        )
        raw_candidates.extend(added)
        deduped = _dedup_pool(raw_candidates)

    stitched = stitch_candidates_for_batch(batch_spec=batch_spec, candidates=deduped)

    # Extra safety sweep: deep English gutenberg.org search + Wikipedia offset sweep until all 100 slots pass with cushion
    extra_page = 201 + ((batch_idx * 75) % 4500) if batch_idx >= 50 else 1 + ((batch_idx * 25) % 450)
    sweeps = 0
    broad_queries = queries + ["science", "history", "invention", "engineering", "geography", "nature", "philosophy"]
    gb_split_min = max(3_400, (max_words_end // 4) + 150) if batch_idx >= 75 else min_words
    gb_split_max = max(5_200, (max_words_end // 3) + 450) if batch_idx >= 75 else max(max_words_end + 300, 2_000)

    def _fetch_extra_gb(item: Tuple[int, str]) -> List[Dict[str, Any]]:
        bid, btitle = item
        with _GUTENBERG_CACHE_LOCK:
            attempted_book_ids.add(bid)
        text_url = f"https://www.gutenberg.org/cache/epub/{bid}/pg{bid}.txt"
        raw = _get_gutenberg_text_cached(text_url, timeout=16)
        if not raw:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(bid)
            return []
        parts = split_gutenberg_book_into_passages(
            book_title=btitle,
            raw_text=raw,
            theme=theme,
            source_url=text_url,
            min_words=gb_split_min,
            max_words_cap=gb_split_max,
        )
        if not parts:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(bid)
            return []
        unseen = _filter_unseen_parts(parts, global_seen)
        if not unseen:
            with _GUTENBERG_CACHE_LOCK:
                _GUTENBERG_EXHAUSTED_IDS.add(bid)
        return unseen

    gb_sweep_keywords = [
        "", "", "", "",
        "volume", "memoirs", "letters", "chronicles",
        "expedition", "complete works", "philosophy", "essays",
    ]
    sort_modes = ("downloads", "release_date", "title")
    while (not _slots_feasible(batch_spec, stitched) or len(stitched) < BATCH_SIZE + 5) and sweeps < 24:
        sweeps += 1
        # 1. Deep multi-sort English gutenberg.org search (scans up to 6 pages per sweep if earlier IDs were already consumed)
        with _GUTENBERG_CACHE_LOCK:
            cur_skip = _GUTENBERG_EXHAUSTED_IDS | attempted_book_ids
        discovered_books: List[Tuple[int, str]] = []
        sort_mode = sort_modes[(sweeps - 1) // 4 % len(sort_modes)]
        kw_idx = (sweeps - 1) % len(gb_sweep_keywords)
        for page_hop in range(6):
            if sweeps == 1 and page_hop == 0:
                q_sweep = broad_queries[0]
                s_idx = 1
            elif sweeps > 12:
                q_sweep = gb_sweep_keywords[4 + ((sweeps + page_hop) % (len(gb_sweep_keywords) - 4))]
                s_idx = 1 + ((page_hop * 25) % 4700)
            else:
                q_sweep = ""
                s_idx = 1 + ((extra_page + (sweeps - 1) * 75 + page_hop * 25 - 1) % 4700)
            discovered_books.extend(
                _search_gutenberg_org_books(
                    query=q_sweep,
                    start_index=s_idx,
                    max_items=25,
                    exclude_ids=cur_skip | {b[0] for b in discovered_books},
                    sort_order=sort_mode,
                )
            )
            if len(discovered_books) >= 14:
                break

        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            for extra_parts in pool.map(_fetch_extra_gb, discovered_books[:14]):
                raw_candidates.extend(extra_parts)

        deduped = _dedup_pool(raw_candidates)
        stitched = stitch_candidates_for_batch(batch_spec=batch_spec, candidates=deduped)
        if _slots_feasible(batch_spec, stitched) and len(stitched) >= BATCH_SIZE + 5:
            break

        # 2. Broad Wikipedia search at fresh sroffset
        q_idx = (sweeps - 1) % len(broad_queries)
        extra_titles: List[str] = []
        seen_t_extra = {str(c.get("title") or "").strip().lower() for c in raw_candidates}
        for q_probe in broad_queries[q_idx : q_idx + 4]:
            for t in fetch_wiki_search_titles(q_probe, "en.wikipedia.org", limit=20, offset=20 * sweeps):
                kl = t.lower()
                if kl not in seen_t_extra and f"t:{re.sub(r'[^a-z0-9]+', ' ', kl).strip()}" not in global_seen:
                    seen_t_extra.add(kl)
                    extra_titles.append(t)
        if extra_titles:
            raw_candidates.extend(
                fetch_wiki_extracts_by_titles(
                    extra_titles[:100],
                    host="en.wikipedia.org",
                    theme=theme,
                    source_tier_weight=0.25,
                    min_words=raw_floor,
                    max_workers=4,
                )
            )
        deduped = _dedup_pool(raw_candidates)
        stitched = stitch_candidates_for_batch(batch_spec=batch_spec, candidates=deduped)

    return stitched


def _slots_feasible(batch_spec: Dict[str, Any], pool: Sequence[Dict[str, Any]]) -> bool:
    start_lvl = int(batch_spec["startLevel"])
    end_lvl = int(batch_spec["endLevel"])
    req_desc = sorted(
        (cdn_base.offline_campaign_word_count(lvl) for lvl in range(start_lvl, end_lvl + 1)),
        reverse=True,
    )
    avail_desc = sorted((int(c["wordCount"]) for c in pool), reverse=True)
    if len(avail_desc) < len(req_desc):
        return False
    return all(avail_desc[i] >= req_desc[i] for i in range(len(req_desc)))


def stitch_candidates_for_batch(
    batch_spec: Dict[str, Any],
    candidates: Sequence[Dict[str, Any]],
) -> List[Dict[str, Any]]:
    """
    Ensures every batch has >= 100 passages whose sorted word counts satisfy every slot
    in `[startLevel..endLevel]` (`offlineCampaignWordCount(lvl)`). If raw extracts are
    shorter than high-level thresholds (e.g., 5,000..20,000 words), weaves consecutive
    unused extracts into cohesive thematic anthology chapters without repeating text.
    """
    min_words = int(batch_spec["minWordsStart"])
    max_words_end = int(batch_spec["maxWordsEnd"])
    theme = str(batch_spec["theme"])

    if max_words_end <= min_words + 150:
        eligible = [c for c in candidates if int(c["wordCount"]) >= min_words]
        if len(eligible) >= BATCH_SIZE + 5 and _slots_feasible(batch_spec, eligible):
            return eligible

    ready: List[Dict[str, Any]] = [c for c in candidates if int(c["wordCount"]) >= max_words_end]
    mid_len = [c for c in candidates if min_words <= int(c["wordCount"]) < max_words_end]
    shorter = [c for c in candidates if int(c["wordCount"]) < min_words]

    # Combine sub-min_words extracts first toward max_words_end (or min_words if needed)
    def _combine_pool(pool_items: List[Dict[str, Any]], target_wc: int) -> Tuple[List[Dict[str, Any]], List[Dict[str, Any]]]:
        built: List[Dict[str, Any]] = []
        acc_items: List[Dict[str, Any]] = []
        acc_wc = 0
        acc_weight = 0.0
        for c in pool_items:
            acc_items.append(c)
            acc_wc += int(c["wordCount"])
            acc_weight = max(acc_weight, float(c.get("sourceTierWeight", 0.3)))
            if acc_wc >= target_wc:
                combined_body = "\n\n".join(str(x["body"]) for x in acc_items)
                acc_titles = [str(x["title"]) for x in acc_items]
                lead = acc_titles[0]
                built.append({
                    "title": f"{lead} & Companion Chronicles",
                    "theme": c.get("theme") or theme,
                    "body": combined_body,
                    "wordCount": cdn_base.count_words(combined_body),
                    "sourceUrl": f"combo://{hashlib.sha1('|'.join(acc_titles).encode('utf-8')).hexdigest()[:12]}",
                    "sourceTierWeight": acc_weight,
                })
                acc_items = []
                acc_wc = 0
                acc_weight = 0.0
        return built, list(acc_items)

    if shorter:
        built_short, leftover_short = _combine_pool(shorter, target_wc=max(max_words_end, min_words) + 120)
        ready.extend(built_short)
        if leftover_short:
            leftover_wc = sum(int(x["wordCount"]) for x in leftover_short)
            if leftover_wc >= min_words:
                combined_body = "\n\n".join(str(x["body"]) for x in leftover_short)
                acc_titles = [str(x["title"]) for x in leftover_short]
                ready.append({
                    "title": f"{acc_titles[0]} & Companion Chronicles",
                    "theme": leftover_short[0].get("theme") or theme,
                    "body": combined_body,
                    "wordCount": cdn_base.count_words(combined_body),
                    "sourceUrl": f"combo://{hashlib.sha1('|'.join(acc_titles).encode('utf-8')).hexdigest()[:12]}",
                    "sourceTierWeight": max(float(x.get("sourceTierWeight", 0.3)) for x in leftover_short),
                })

    ready.extend(mid_len)

    # If the top slots of a batch still lack enough max_words_end passages AND we have > BATCH_SIZE total items,
    # upgrade only surplus shortest mid-length items pairwise so total count never drops below BATCH_SIZE.
    if not _slots_feasible(batch_spec, ready) and len(ready) > BATCH_SIZE:
        tall_ready = [c for c in ready if int(c["wordCount"]) >= max_words_end]
        short_ready = sorted([c for c in ready if int(c["wordCount"]) < max_words_end], key=lambda x: int(x["wordCount"]))
        surplus = (len(tall_ready) + len(short_ready)) - BATCH_SIZE
        max_pairs = min(len(short_ready) // 2, surplus)
        if max_pairs >= 1:
            stitch_count = max_pairs * 2
            to_stitch = short_ready[:stitch_count]
            to_preserve = short_ready[stitch_count:]
            built_tall, leftover_tall = _combine_pool(to_stitch, target_wc=max_words_end + 80)
            candidate_ready = tall_ready + built_tall + leftover_tall + to_preserve
            if len(candidate_ready) >= BATCH_SIZE:
                ready = candidate_ready

    return ready


def generate_sample_batch_candidates(batch_spec: Dict[str, Any]) -> List[Dict[str, Any]]:
    """
    Offline self-contained candidate generator for `--sample` smoke tests.
    Produces 120 distinct passages spanning varied sentence/vocabulary complexity
    so 2D reading maturity sorting (Position 1 -> Position 100) is genuinely exercised.
    """
    simple_words = [
        "sun", "water", "tree", "bird", "ship", "wind", "stone", "road", "city", "book",
        "clock", "glass", "river", "cloud", "star", "moon", "earth", "seed", "rain", "boat",
    ]
    medium_words = [
        "observatory", "harbor", "compass", "lantern", "glacier", "chronicle", "horizon",
        "mountain", "voyage", "expedition", "manuscript", "architect", "maritime", "continent",
    ]
    advanced_words = [
        "interferometry", "bioluminescence", "stratigraphy", "epistemology", "historiography",
        "paleoclimatology", "cryptography", "spectroscopy", "circumnavigation", "lexicography",
        "thermodiffusion", "geosyncline", "photolithography", "magnetosphere",
    ]

    batch_idx = int(batch_spec["batchIndex"])
    min_req = int(batch_spec["minWordsStart"])
    max_req = int(batch_spec["maxWordsEnd"])
    theme = str(batch_spec["theme"])
    title_base = str(batch_spec["title"])
    candidates: List[Dict[str, Any]] = []

    for idx in range(120):
        tier = idx % 4
        target_wc = max(min_req, max_req) + 80
        paras: List[str] = []
        wc = 0
        p_i = 0
        while wc < target_wc:
            tag = f"Folio {idx + 1} of edition {batch_idx + 1}" if p_i == 0 else f"Note {p_i + 1}"
            if tier == 0:
                w1 = simple_words[(idx + p_i) % len(simple_words)]
                w2 = simple_words[(idx * 3 + p_i + 3) % len(simple_words)]
                para = (
                    f"{tag} shows how a clear {w1} stood near the {w2}. People walked down the old road every day. "
                    f"They saw the bright {w1} shine over the clean water and quiet trees. "
                    f"Each small {w2} helped travelers find their way home before dark."
                )
            elif tier == 1:
                w1 = medium_words[(idx + p_i) % len(medium_words)]
                w2 = simple_words[(idx * 5 + p_i + 2) % len(simple_words)]
                para = (
                    f"{tag} reports that during the early survey near the {w1}, observers measured how the {w2} shaped local routes across the valley. "
                    f"Written journals from coastal stations described steady winds, clear skies, and reliable instruments along the {w1}."
                )
            elif tier == 2:
                w1 = medium_words[(idx + p_i) % len(medium_words)]
                w2 = advanced_words[(idx * 3 + p_i) % len(advanced_words)]
                para = (
                    f"{tag} documents systematic analysis of {w2} within the historic {w1}, illuminating intricate relationships across regional archives "
                    f"and combining empirical observation with comparative scholarship to trace enduring transformations over successive generations."
                )
            else:
                w1 = advanced_words[(idx + p_i) % len(advanced_words)]
                w2 = advanced_words[(idx * 7 + p_i + 5) % len(advanced_words)]
                para = (
                    f"{tag} synthesizes nineteenth-century naturalists bridging {w1} and {w2} who articulated "
                    f"comprehensive epistemological frameworks that reconciled disparate empirical anomalies across oceanic basins, "
                    f"celestial mechanics, and philological treatises preserved inside monumental metropolitan repositories."
                )
            paras.append(para)
            wc += cdn_base.count_words(para)
            p_i += 1

        body = "\n\n".join(paras)
        candidates.append({
            "title": f"{title_base} — Folio {idx + 1}",
            "theme": theme,
            "body": body,
            "wordCount": cdn_base.count_words(body),
            "sourceUrl": f"sample://batch/{batch_idx}/{idx + 1}",
            "sourceTierWeight": tier * 0.2,
        })
    return candidates


def export_levels_to_txt_dir(
    levels_by_num: Dict[int, Dict[str, Any]],
    out_dir: Path,
    gzip_all_except_level1: bool = False,
    gzip_all: bool = False,
) -> int:
    out_dir.mkdir(parents=True, exist_ok=True)
    written = 0
    for lvl in sorted(levels_by_num.keys()):
        item = levels_by_num[lvl]
        title = str(item.get("title") or f"Edition No. {lvl}").replace("\n", " ").strip()
        # Ensure headline passes OfflineLevelsSource headline rule (<= 14 words, no trailing punctuation)
        words = title.split()
        if len(words) > 12:
            title = " ".join(words[:12])
        title = title.rstrip(".!?")
        body = str(item["body"]).strip()
        content = f"{title}\n\n{body}\n".encode("utf-8")

        use_gz = gzip_all or (gzip_all_except_level1 and lvl > 1)
        if use_gz:
            target = out_dir / f"level_{lvl:04d}.txt.gz"
            target.write_bytes(cdn_base.gzip_deterministic(content))
            # Remove stale plain file if switching to gz
            plain_alt = out_dir / f"level_{lvl:04d}.txt"
            if plain_alt.is_file():
                plain_alt.unlink()
        else:
            target = out_dir / f"level_{lvl:04d}.txt"
            target.write_bytes(content)
            gz_alt = out_dir / f"level_{lvl:04d}.txt.gz"
            if gz_alt.is_file():
                gz_alt.unlink()
        written += 1
    return written


def load_checkpoint(path: Optional[Path]) -> Tuple[Dict[int, Dict[str, Any]], Set[str]]:
    if not path or not path.is_file():
        return {}, set()
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        levels_raw = data.get("levels", {})
        levels: Dict[int, Dict[str, Any]] = {int(k): v for k, v in levels_raw.items()}
        seen = set(data.get("seenDedupKeys", []))
        return levels, seen
    except Exception:
        return {}, set()


def save_checkpoint(
    path: Optional[Path],
    levels_by_num: Dict[int, Dict[str, Any]],
    seen_dedup_keys: Set[str],
) -> None:
    if not path:
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "savedAtUtc": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "levels": {str(k): v for k, v in sorted(levels_by_num.items())},
        "seenDedupKeys": sorted(seen_dedup_keys),
    }
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    tmp.replace(path)


def seed_seen_keys_from_existing_batches(
    cdn_dir: Optional[Path],
    seen_dedup_keys: Set[str],
    skip_level_range: Optional[Tuple[int, int]] = None,
) -> int:
    if not cdn_dir:
        return 0
    levels_dir = cdn_dir / "levels"
    if not levels_dir.is_dir():
        return 0
    seeded = 0
    for pack_file in sorted(levels_dir.glob("levels_*.json.gz")):
        try:
            payload = json.loads(gzip.decompress(pack_file.read_bytes()).decode("utf-8"))
            for item in payload.get("levels", []):
                lvl_num = int(item.get("level") or 0)
                if skip_level_range and skip_level_range[0] <= lvl_num <= skip_level_range[1]:
                    continue
                title = str(item.get("title") or "").strip()
                body = str(item.get("body") or "").strip()
                if title:
                    title_norm = re.sub(r"[^a-z0-9]+", " ", title.lower()).strip()
                    seen_dedup_keys.add(f"t:{title_norm}")
                if body:
                    fp = hashlib.sha1(body[:400].encode("utf-8")).hexdigest()[:12]
                    seen_dedup_keys.add(f"b:{fp}")
                seeded += 1
        except Exception:
            pass
    return seeded


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Fetch & assemble 10,000-level WordHunt corpus with 2D reading maturity progression."
    )
    parser.add_argument("--batch-start", type=int, default=1, help="1-based start batch (1..100, default: 1)")
    parser.add_argument("--batch-end", type=int, default=1, help="1-based end batch inclusive (1..100, default: 1)")
    parser.add_argument(
        "--wordfreq-bin",
        default="app/src/main/assets/word_freq.bin",
        help="Path to word_freq.bin for 2D reading maturity scoring",
    )
    parser.add_argument("--checkpoint", help="Optional resumable JSON checkpoint path")
    parser.add_argument(
        "--rebuild",
        action="store_true",
        help="Clear only [--batch-start..--batch-end] from checkpoint & re-seed dedup from other CDN batches",
    )
    parser.add_argument("--sample", action="store_true", help="Run offline deterministic smoke mode (no internet)")
    parser.add_argument("--out-levels-txt", help="Optional directory to export level_XXXX.txt(.gz) files")
    parser.add_argument(
        "--export-apk-batch1",
        action="store_true",
        help="Write level_0001.txt (plain) + level_0002..0100.txt.gz into --out-levels-txt (or app/src/main/assets/levels)",
    )
    parser.add_argument(
        "--preserve-level1",
        action="store_true",
        help="When exporting Batch 1 to APK assets, keep existing level_0001.txt untouched if present",
    )
    parser.add_argument("--out-cdn", help="Optional CDN directory to write levels/levels_XXXX_YYYY.json.gz + manifest.json")
    parser.add_argument("--preserve-manifest", help="Existing manifest.json path to preserve dictPacks/newsPacks/topicPacks/other batches")
    parser.add_argument(
        "--curated-dir",
        help="Directory holding strict 1-to-1 batch_XXX.json files (disables all random fallback searches)",
    )
    parser.add_argument(
        "--audit-dir",
        help="Optional directory to write audit_batch_XXX.json reports (defaults outside levels/)",
    )
    parser.add_argument(
        "--auto-harvest",
        action="store_true",
        help="Auto-discover & quality-gate 100 on-topic English Wikipedia articles per batch (Batches 3..100, zero Gutenberg fallback)",
    )
    parser.add_argument(
        "--print-titles",
        action="store_true",
        help="Print all 100 selected titles per harvested batch",
    )
    parser.add_argument(
        "--dedup-all-cdn",
        action="store_true",
        help="When rebuilding a single gap batch with --auto-harvest, seed dedup keys from ALL existing CDN batches outside the selected range (not just Batches 1-2)",
    )
    parser.add_argument(
        "--allow-partial-audit",
        action="store_true",
        help="Emit/continue even if some curated slots fail audit (for inspection only; do not use for live publish)",
    )
    parser.add_argument(
        "--content-version",
        default=dt.datetime.now(dt.timezone.utc).strftime("%Y.%m.%d.1"),
        help="Manifest contentVersion string",
    )
    args = parser.parse_args(argv)

    if not (1 <= args.batch_start <= args.batch_end <= MAX_BATCHES):
        parser.error("Require 1 <= --batch-start <= --batch-end <= 100")

    repo_root = Path(__file__).resolve().parents[2]
    wf_path = Path(args.wordfreq_bin)
    if not wf_path.is_absolute():
        wf_path = repo_root / wf_path
    freq_ranks = load_word_freq_ranks(wf_path)
    print(f"[maturity] Loaded {len(freq_ranks):,} frequency ranks from {wf_path}")

    ckpt_path = Path(args.checkpoint) if args.checkpoint else None
    levels_by_num, seen_dedup_keys = load_checkpoint(ckpt_path)

    sel_start = (args.batch_start - 1) * BATCH_SIZE + 1
    sel_end = args.batch_end * BATCH_SIZE
    if args.rebuild:
        removed = [lvl for lvl in list(levels_by_num.keys()) if sel_start <= lvl <= sel_end]
        for lvl in removed:
            levels_by_num.pop(lvl, None)
        # Recompute seen_dedup_keys cleanly from kept checkpoint levels outside [sel_start..sel_end]
        seen_dedup_keys = set()
        for item in levels_by_num.values():
            title = str(item.get("title") or "").strip()
            body = str(item.get("body") or "").strip()
            if title:
                seen_dedup_keys.add(f"t:{re.sub(r'[^a-z0-9]+', ' ', title.lower()).strip()}")
            if body:
                seen_dedup_keys.add(f"b:{hashlib.sha1(body[:400].encode('utf-8')).hexdigest()[:12]}")
        if removed:
            print(f"[rebuild] Cleared {len(removed)} checkpoint levels in {sel_start}..{sel_end}; kept {len(levels_by_num)} other levels.")

    if args.out_cdn and not args.curated_dir and not args.auto_harvest:
        skip_rng = (sel_start, sel_end) if args.rebuild else None
        seeded_cnt = seed_seen_keys_from_existing_batches(Path(args.out_cdn), seen_dedup_keys, skip_level_range=skip_rng)
        if seeded_cnt > 0:
            print(f"[dedup] Seeded {seeded_cnt} existing CDN level fingerprints from {args.out_cdn}")
    elif args.out_cdn and args.auto_harvest and args.dedup_all_cdn:
        # v2 unlocked Batch 1..2: only seed existing CDN batches when refilling a gap batch (`--dedup-all-cdn`).
        seeded_cnt = seed_seen_keys_from_existing_batches(Path(args.out_cdn), seen_dedup_keys, skip_level_range=(sel_start, sel_end))
        if seeded_cnt > 0:
            print(f"[dedup] Seeded {seeded_cnt} CDN fingerprints outside {sel_start}..{sel_end} from {args.out_cdn}")

    curated_dir = Path(args.curated_dir) if args.curated_dir else None
    if curated_dir is not None and not curated_dir.is_absolute():
        candidate_curated = repo_root / curated_dir
        if candidate_curated.is_dir():
            curated_dir = candidate_curated
    audit_dir: Optional[Path] = None
    if args.audit_dir:
        audit_dir = Path(args.audit_dir)
    elif curated_dir is not None:
        audit_dir = (Path(args.checkpoint).parent / "curated_audits") if ckpt_path else (curated_dir / "_audits")
    elif args.auto_harvest:
        audit_dir = (Path(args.checkpoint).parent / "curated_audits") if ckpt_path else (BUILDER_DIR / "curated_batches" / "_audits")

    curated_any_failed = False
    for b_one_based in range(args.batch_start, args.batch_end + 1):
        batch_idx = b_one_based - 1
        spec = build_batch_spec(batch_idx)
        start_lvl = spec["startLevel"]
        end_lvl = spec["endLevel"]
        already_have = all(lvl in levels_by_num for lvl in range(start_lvl, end_lvl + 1))
        if already_have and not ((curated_dir is not None or args.auto_harvest) and args.rebuild):
            print(f"[batch {b_one_based:03d}] Restored {start_lvl}..{end_lvl} from checkpoint.")
            continue

        if args.auto_harvest:
            cfg = topic_harvest_configs.TOPIC_HARVEST_CONFIGS.get(b_one_based)
            if cfg is None:
                print(
                    f"[error] No auto-harvest config for batch {b_one_based:03d} (supported: 1..100).",
                    file=sys.stderr,
                )
                curated_any_failed = True
                continue
            heading, theme, categories, queries = cfg
            meta = topic_harvest_configs.get_batch_harvest_meta(b_one_based)
            print(
                f"[harvest {b_one_based:03d}] Discovering Levels {start_lvl}..{end_lvl}: "
                f"{heading} ({theme}, source={meta['sourcePreference']}, rule={meta['contentRule']}) ..."
            )
            discover_fn = lambda categories, queries, target_pool_size, min_est_words: auto_curated_levels.discover_wiki_candidates(
                categories=categories,
                queries=queries,
                http_get_json=_http_get_json,
                target_pool_size=target_pool_size,
                min_est_words=min_est_words,
                must_have_titles=meta["mustHaveTitles"],
            )
            fetch_fn = lambda src, pg: curated_levels._default_fetch_raw_page(
                source=src,
                page=pg,
                http_get_json=_http_get_json,
                http_get_text=_http_get_text,
                clean_prose_fn=clean_level_prose,
            )
            batch_levels, report = auto_curated_levels.harvest_batch_100(
                batch_num=b_one_based,
                heading=heading,
                theme=theme,
                categories=categories,
                queries=queries,
                seen_dedup_keys=seen_dedup_keys,
                freq_ranks=freq_ranks,
                discover_fn=discover_fn,
                fetch_page_fn=fetch_fn,
                trim_fn=trim_to_word_window,
                score_maturity_fn=compute_reading_maturity,
                must_have_titles=meta["mustHaveTitles"],
                source_preference=str(meta["sourcePreference"]),
                content_rule=str(meta["contentRule"]),
            )
            auto_curated_levels.print_harvest_summary(report, print_all_titles=args.print_titles)
            if audit_dir is not None:
                report_path = curated_levels.write_audit_report(report, audit_dir)
                print(f"[audit batch {b_one_based:03d}] Wrote report -> {report_path}")
            if not report["allPassed"]:
                curated_any_failed = True
                if not args.allow_partial_audit:
                    print(
                        f"[error] Harvest batch {b_one_based:03d} achieved {report['passedCount']}/100; "
                        "skipping pack/push for safety.",
                        file=sys.stderr,
                    )
                    continue
            levels_by_num.update(batch_levels)
            save_checkpoint(ckpt_path, levels_by_num, seen_dedup_keys)
            continue

        if curated_dir is not None:
            batch_json = curated_dir / f"batch_{b_one_based:03d}.json"
            batch_def = curated_levels.load_curated_batch_file(batch_json, expected_batch_number=b_one_based)
            print(
                f"[curated {b_one_based:03d}] Fetching exact 100 entries for Levels {start_lvl}..{end_lvl}: "
                f"{batch_def['heading']} ({batch_def['theme']}) ..."
            )
            fetch_fn = lambda src, pg: curated_levels._default_fetch_raw_page(
                source=src,
                page=pg,
                http_get_json=_http_get_json,
                http_get_text=_http_get_text,
                clean_prose_fn=clean_level_prose,
            )
            batch_levels, report = curated_levels.fetch_and_audit_curated_batch(
                batch_def=batch_def,
                seen_dedup_keys=seen_dedup_keys,
                fetch_page_fn=fetch_fn,
                trim_fn=trim_to_word_window,
            )
            curated_levels.print_audit_summary(report)
            if audit_dir is not None:
                report_path = curated_levels.write_audit_report(report, audit_dir)
                print(f"[audit batch {b_one_based:03d}] Wrote report -> {report_path}")
            if not report["allPassed"]:
                curated_any_failed = True
                if not args.allow_partial_audit:
                    print(
                        f"[error] Curated batch {b_one_based:03d} had {report['failedCount']} failing slot(s); "
                        "skipping pack/push so no broken batch overwrites the CDN.",
                        file=sys.stderr,
                    )
                    continue
            levels_by_num.update(batch_levels)
            save_checkpoint(ckpt_path, levels_by_num, seen_dedup_keys)
            continue

        print(f"[batch {b_one_based:03d}] Building Levels {start_lvl}..{end_lvl}: {spec['title']} ({spec['theme']}) ...")
        if args.sample:
            candidates = generate_sample_batch_candidates(spec)
        else:
            candidates = fetch_candidates_for_batch(spec, seen_dedup_keys=seen_dedup_keys)

        batch_levels = assign_batch_levels_with_2d_maturity(
            batch_spec=spec,
            candidates=candidates,
            freq_ranks=freq_ranks,
            seen_dedup_keys=seen_dedup_keys,
        )
        levels_by_num.update(batch_levels)
        save_checkpoint(ckpt_path, levels_by_num, seen_dedup_keys)
        first_m = batch_levels[start_lvl]["maturityScore"]
        last_m = batch_levels[end_lvl]["maturityScore"]
        print(
            f"[batch {b_one_based:03d}] Assigned 100 levels | maturity {first_m:.2f} -> {last_m:.2f} | "
            f"words {batch_levels[start_lvl]['wordCount']} -> {batch_levels[end_lvl]['wordCount']}"
        )

    if curated_any_failed and not args.allow_partial_audit:
        return 1

    # Filter to requested range
    selected_levels = {
        lvl: item
        for lvl, item in levels_by_num.items()
        if (args.batch_start - 1) * BATCH_SIZE + 1 <= lvl <= args.batch_end * BATCH_SIZE
    }

    if args.export_apk_batch1:
        apk_dir = Path(args.out_levels_txt) if args.out_levels_txt else (repo_root / "app" / "src" / "main" / "assets" / "levels")
        batch1_only = {lvl: item for lvl, item in selected_levels.items() if 1 <= lvl <= 100}
        if args.preserve_level1 and (apk_dir / "level_0001.txt").is_file():
            batch1_only.pop(1, None)
        count = export_levels_to_txt_dir(batch1_only, apk_dir, gzip_all_except_level1=True)
        print(f"[apk] Exported {count} Batch-1 levels into {apk_dir}")
    elif args.out_levels_txt:
        count = export_levels_to_txt_dir(selected_levels, Path(args.out_levels_txt), gzip_all=True)
        print(f"[txt] Exported {count} level files into {args.out_levels_txt}")

    if args.out_cdn:
        out_cdn = Path(args.out_cdn)
        preserved_manifest: Optional[Dict[str, Any]] = None
        if args.preserve_manifest and Path(args.preserve_manifest).is_file():
            preserved_manifest = json.loads(Path(args.preserve_manifest).read_text(encoding="utf-8"))
        # Strip helper maturityScore key before writing compact level JSON
        clean_levels_for_cdn: Dict[int, Dict[str, Any]] = {}
        for lvl, item in selected_levels.items():
            clean_levels_for_cdn[lvl] = {
                "level": int(item["level"]),
                "title": str(item["title"]),
                "theme": str(item.get("theme") or "MIXED"),
                "wordCount": int(item["wordCount"]),
                "body": str(item["body"]),
                "handcraftedClues": dict(item.get("handcraftedClues") or {}),
            }
        manifest, _, written_ids = cdn_base.shard_and_write_packs(
            out_dir=out_cdn,
            dict_store={},
            levels_by_num=clean_levels_for_cdn,
            content_version=args.content_version,
            preserved_manifest=preserved_manifest,
        )
        cdn_base.validate_output_directory(out_cdn, written_level_ids=written_ids)
        print(f"[cdn] Packed {len(written_ids)} level batch(es) into {out_cdn} (total manifest batches={len(manifest['levelBatches'])})")

    return 0


if __name__ == "__main__":
    sys.exit(main())
