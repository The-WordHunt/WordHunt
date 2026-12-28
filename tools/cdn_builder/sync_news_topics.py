#!/usr/bin/env python3
"""
WordHunt Topics & Rolling 15-Day News CDN Pack Builder
======================================================

Stdlib-only Python 3 CLI that builds:
  1. `news/news_<beatId>.json.gz` + `news/daily_edition.json.gz` (rolling 15-day retention)
  2. `topics/topic_<id>.json.gz` (evergreen encyclopedic, research & classic literature corpus)
  3. Updated `manifest.json` via `--preserve-manifest` preserving `dictionaryPacks` & `levelBatches`.

Usage examples:
  # Offline self-contained sample packs (topics + 15-day rolling news + daily edition)
  python3 tools/cdn_builder/sync_news_topics.py --sample --out /tmp/cdn_feeds

  # Live rolling 15-day news sync preserving dict/, levels/, and topics/
  python3 tools/cdn_builder/sync_news_topics.py --build-news --days 15 \
      --preserve-manifest ./wordhunt-cdn-data/manifest.json --out ./wordhunt-cdn-data

  # Live topics build with resumable checkpoint
  python3 tools/cdn_builder/sync_news_topics.py --build-topics --per-topic 25 \
      --checkpoint /tmp/topics_checkpoint.json \
      --preserve-manifest ./wordhunt-cdn-data/manifest.json --out ./wordhunt-cdn-data
"""

from __future__ import annotations

import argparse
import datetime as dt
import email.utils
import gzip
import hashlib
import html
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence, Tuple

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

import build_cdn_packs as cdn_base

MAX_FEED_PACK_BYTES = 5 * 1024 * 1024  # 5 MiB strict cap per compressed feed .json.gz
TOPIC_PACK_MAX_BYTES = 2 * 1024 * 1024  # 2 MiB practical mobile-friendly cap per topic pack
DAILY_ENCYCLOPEDIA_PACK_ID = "daily_encyclopedia"
DAILY_ENCYCLOPEDIA_REL_PATH = "daily/daily_encyclopedia.json.gz"
DAILY_ENCYCLOPEDIA_MAX_BYTES = 4 * 1024 * 1024  # 4 MiB cap for rolling encyclopedic daily pack
DAILY_ENCYCLOPEDIA_TARGET_WORDS = 20_000
DEFAULT_RETENTION_DAYS = 15
DEFAULT_PER_TOPIC = 150
DEFAULT_MAX_ADD_PER_TOPIC = 25
USER_AGENT = "WordHuntCdnBuilder/1.0 (https://github.com/The-WordHunt/WordHunt)"

WHITESPACE_RE = re.compile(r"\s+")
HTML_SCRIPT_STYLE_RE = re.compile(r"<(script|style|figure|figcaption)[^>]*>.*?</\1>", re.IGNORECASE | re.DOTALL)
HTML_TAG_RE = re.compile(r"<[^>]+>")
URL_RE = re.compile(r"https?://\S+|www\.\S+", re.IGNORECASE)
WIKI_HEADING_RE = re.compile(r"^=+\s*.*?\s*=+$", re.MULTILINE)
CITATION_RE = re.compile(r"\[(?:\d+|[a-z]|citation needed|note \d+|clarification needed)\]", re.IGNORECASE)
SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?])\s+")

PAREN_PHOTO_CREDIT_RE = re.compile(
    r"\s*[\[(]\s*(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic|video|credit|courtesy(?:\s+of)?)"
    r"(?:\s+(?:by|credit|courtesy))?\s*[:/\-\u2013\u2014]\s*[^\])\n]{2,120}\s*[\])]",
    re.IGNORECASE,
)
AGENCY_TOKEN_PAT = (
    r"(?:Getty(?:\s+Images)?|AP(?:\s+Photo)?|Reuters|AFP|CNN|BBC|NPR|EPA|Shutterstock|Alamy|PA(?:\s+Media)?|"
    r"Corbis|Anadolu|File(?:\s+photo)?|Handout|Staff)"
)
INLINE_SLASH_CREDIT_RE = re.compile(
    r"(?:^|(?<=\s)|(?<=[.!?]\s))(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic)"
    r"\s*/\s*[^.!?\n,;]{2,80}?(?=\s+[A-Z][a-z]|\s*$|\s*[.!?])",
    re.IGNORECASE,
)
LEADING_PHOTO_CREDIT_RE = re.compile(
    r"^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic)"
    r"(?:\s+credit|\s+by\s+[A-Za-z .'\-]{2,45}|\s*[:/\-\u2013\u2014])\s*|"
    r"(?:credit|courtesy(?:\s+of)?)\s*[:/\-\u2013\u2014]\s*)(?:[^.!?\n]{1,100}?)(?:\.(?=\s|$)|$)",
    re.IGNORECASE,
)
LEADING_SHORT_CREDIT_RE = re.compile(
    rf"^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration)\s*[:/]\s*[A-Za-z0-9 .,'&/\-]{{2,60}}|"
    rf"{AGENCY_TOKEN_PAT}\s*/\s*(?:{AGENCY_TOKEN_PAT}|[A-Za-z .'\-]{{2,35}}))(?:\s+|$)",
    re.IGNORECASE,
)
TRAILING_PHOTO_CREDIT_RE = re.compile(
    r"(?:\s*(?:\u2014|\u2013|-|\||\u2022|\u00b7)\s*|\s+)(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration)"
    r"(?:\s+credit|\s+by)?\s*[:/\-\u2013\u2014]\s*[^.!?\n]{2,100}|courtesy(?:\s+of)?\s+[^.!?\n]{2,80}|"
    r"(?:AP\s+Photo|Getty\s+Images|AFP/Getty(?:\s+Images)?|Reuters/File|CNN/File)(?:\s*/\s*[^.!?\n]{2,40})?)\.?$",
    re.IGNORECASE,
)
STANDALONE_PHOTO_CREDIT_RE = re.compile(
    r"^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic|video|credit|courtesy(?:\s+of)?)"
    r"(?:\s+by|\s+credit)?\s*[:/\-\u2013\u2014]\s*[^.!?\n]{1,100}\.?|"
    r"(?:AP\s+Photo|Getty\s+Images|Reuters|AFP|CNN|BBC|NPR|Shutterstock|Alamy)"
    r"(?:\s*[/\-\u2013\u2014]\s*[A-Za-z0-9 .,'&/\-]+)+\.?)\s*$",
    re.IGNORECASE,
)
EMPTY_PARENS_RE = re.compile(r"\(\s*[,;:.\-]*\s*\)|\[\s*[,;:.\-]*\s*\]")
SPACE_BEFORE_PUNCT_RE = re.compile(r"\s+([,.;:!?])")

NEWS_CLUSTER_STOPWORDS = frozenset({
    "the", "and", "for", "with", "from", "that", "this", "these", "those", "into", "over", "under", "amid",
    "after", "before", "about", "more", "than", "been", "were", "have", "has", "had", "will", "would", "could",
    "should", "may", "might", "also", "just", "only", "still", "even", "now", "new", "news", "says", "said",
    "say", "tell", "tells", "told", "report", "reports", "reported", "according", "announced", "announce",
    "latest", "update", "updates", "breaking", "watch", "live", "explained", "opinion", "analysis", "review",
    "how", "why", "what", "who", "where", "when", "out", "off", "back", "down", "high", "low", "big", "top",
    "first", "second", "third", "last", "next", "year", "years", "month", "months", "week", "weeks", "day",
    "days", "today", "yesterday", "tomorrow", "time", "times", "world", "global", "international", "national",
    "country", "countries", "state", "states", "city", "cities", "government", "official", "officials",
    "minister", "president", "leader", "leaders", "people", "public", "group", "team", "company", "companies",
    "firm", "firms", "market", "markets", "economy", "economic", "business", "trade", "deal", "deals", "plan",
    "plans", "talk", "talks", "policy", "court", "law", "case", "cases", "work", "life", "home", "part", "way",
    "make", "makes", "made", "take", "takes", "took", "give", "gives", "gave", "find", "finds", "found", "show",
    "shows", "shown", "help", "helps", "call", "calls", "warn", "warns", "face", "faces", "rise", "rises",
    "fall", "falls", "hit", "hits", "keep", "keeps", "leave", "leaves", "need", "needs", "move", "moves",
    "study", "studies", "research", "researchers", "scientist", "scientists", "data", "million", "billion",
    "percent", "major", "india", "indian", "asia", "asian", "china", "chinese", "europe", "european",
    "america", "american", "britain", "british", "technology", "climate", "health", "energy", "space",
    "science", "power", "free", "open", "against", "between", "during", "since", "while", "through", "because",
    "including", "across", "near", "around", "both", "each", "many", "most", "some", "other", "such", "much",
    "very", "being", "their", "there", "they", "them", "its", "his", "her", "our", "your", "not", "but", "all",
    "can", "get", "gets", "got", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
    "launch", "launches", "launched",
})

BOILERPLATE_SUBSTRINGS = (
    "continue reading",
    "read more",
    "subscribe now",
    "sign up for",
    "all rights reserved",
    "cookie policy",
    "privacy policy",
    "advertisement",
    "supported by",
    "follow us on",
    "click here",
)

# Exact parity with RssNewsRemoteSource.kt
RSS_FEEDS_BY_CATEGORY: Dict[str, List[Tuple[str, str]]] = {
    "WORLD_NEWS": [
        ("The Guardian", "https://www.theguardian.com/world/rss"),
        ("NPR News", "https://feeds.npr.org/1001/rss.xml"),
        ("BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
        ("UN News", "https://news.un.org/feed/subscribe/en/news/all/rss.xml"),
    ],
    "INDIA_ASIA_NEWS": [
        ("BBC Asia", "https://feeds.bbci.co.uk/news/world/asia/rss.xml"),
        ("The Guardian India", "https://www.theguardian.com/world/india/rss"),
        ("BBC India", "https://feeds.bbci.co.uk/news/world/asia/india/rss.xml"),
        ("The Guardian Asia", "https://www.theguardian.com/world/asia-pacific/rss"),
    ],
    "SPACE_SCIENCE": [
        ("ScienceDaily Space", "https://www.sciencedaily.com/rss/space_time.xml"),
        ("NASA News", "https://www.nasa.gov/news-release/feed/"),
        ("Phys.org Physics", "https://phys.org/rss-feed/physics-news/"),
        ("The Guardian Science", "https://www.theguardian.com/science/rss"),
    ],
    "TECH_AI": [
        ("The Guardian Tech", "https://www.theguardian.com/uk/technology/rss"),
        ("Ars Technica", "https://feeds.arstechnica.com/arstechnica/technology-lab"),
        ("MIT News AI", "https://news.mit.edu/topic/mitartificial-intelligence2-rss.xml"),
        ("ScienceDaily CS", "https://www.sciencedaily.com/rss/computers_math/computer_science.xml"),
        ("BBC Tech", "https://feeds.bbci.co.uk/news/technology/rss.xml"),
    ],
    "BIOLOGY_NATURE": [
        ("ScienceDaily Nature", "https://www.sciencedaily.com/rss/plants_animals.xml"),
        ("Mongabay", "https://news.mongabay.com/feed/"),
        ("The Guardian Environment", "https://www.theguardian.com/environment/rss"),
        ("ScienceDaily Top", "https://www.sciencedaily.com/rss/top/science.xml"),
    ],
    "CLIMATE_EARTH": [
        ("The Guardian Climate", "https://www.theguardian.com/environment/climate-crisis/rss"),
        ("ScienceDaily Earth", "https://www.sciencedaily.com/rss/earth_climate.xml"),
        ("BBC Science", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"),
    ],
    "ENERGY_SUSTAINABILITY": [
        ("The Guardian Energy", "https://www.theguardian.com/environment/energy/rss"),
        ("ScienceDaily Energy", "https://www.sciencedaily.com/rss/matter_energy/energy_technology.xml"),
        ("Mongabay Forests", "https://news.mongabay.com/feed/"),
    ],
    "MEDICINE_HEALTH": [
        ("ScienceDaily Health", "https://www.sciencedaily.com/rss/health_medicine.xml"),
        ("ScienceDaily Brain", "https://www.sciencedaily.com/rss/mind_brain.xml"),
        ("NPR Health", "https://feeds.npr.org/1128/rss.xml"),
        ("BBC Health", "https://feeds.bbci.co.uk/news/health/rss.xml"),
    ],
    "ECONOMICS_BUSINESS": [
        ("The Guardian Business", "https://www.theguardian.com/uk/business/rss"),
        ("NPR Economy", "https://feeds.npr.org/1017/rss.xml"),
        ("BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml"),
    ],
    "FINANCE_MARKETS": [
        ("The Guardian Economics", "https://www.theguardian.com/business/economics/rss"),
        ("BBC Business", "https://feeds.bbci.co.uk/news/business/rss.xml"),
        ("NPR Business", "https://feeds.npr.org/1006/rss.xml"),
    ],
    "EDUCATION_CAREER": [
        ("The Guardian Education", "https://www.theguardian.com/education/rss"),
        ("NPR Education", "https://feeds.npr.org/1013/rss.xml"),
        ("BBC Education", "https://feeds.bbci.co.uk/news/education/rss.xml"),
    ],
    "CULTURE_ARTS": [
        ("The Guardian Culture", "https://www.theguardian.com/culture/rss"),
        ("NPR Arts", "https://feeds.npr.org/1008/rss.xml"),
        ("BBC Arts", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml"),
    ],
    "BOOKS_IDEAS": [
        ("The Guardian Books", "https://www.theguardian.com/books/rss"),
        ("NPR Books", "https://feeds.npr.org/1032/rss.xml"),
        ("Smithsonian Mag", "https://www.smithsonianmag.com/rss/latest_articles/"),
    ],
    "ARCHAEOLOGY_HISTORY": [
        ("ScienceDaily Ruins", "https://www.sciencedaily.com/rss/fossils_ruins/ancient_civilizations.xml"),
        ("Smithsonian History", "https://www.smithsonianmag.com/rss/history/"),
        ("The Guardian Science", "https://www.theguardian.com/science/rss"),
    ],
    "FOOD_AGRICULTURE": [
        ("The Guardian Food", "https://www.theguardian.com/food/rss"),
        ("NPR Food", "https://feeds.npr.org/1053/rss.xml"),
        ("Mongabay Dispatch", "https://news.mongabay.com/feed/"),
    ],
    "LAW_POLICY": [
        ("The Guardian Law", "https://www.theguardian.com/law/rss"),
        ("NPR Politics", "https://feeds.npr.org/1014/rss.xml"),
        ("UN News", "https://news.un.org/feed/subscribe/en/news/all/rss.xml"),
    ],
    "TRAVEL_CITIES": [
        ("The Guardian Cities", "https://www.theguardian.com/cities/rss"),
        ("The Guardian Travel", "https://www.theguardian.com/travel/rss"),
        ("Smithsonian Travel", "https://www.smithsonianmag.com/rss/travel/"),
    ],
    "GAMING_DIGITAL": [
        ("The Guardian Games", "https://www.theguardian.com/games/rss"),
        ("Ars Technica Gaming", "https://feeds.arstechnica.com/arstechnica/gaming"),
        ("Ars Technica Tech", "https://feeds.arstechnica.com/arstechnica/technology-lab"),
    ],
    "SPORTS": [
        ("The Guardian Sport", "https://www.theguardian.com/sport/rss"),
        ("BBC Sport", "https://feeds.bbci.co.uk/sport/rss.xml"),
    ],
}

# Exact parity with HuntNewsCatalog.kt (27 beats)
NEWS_BEATS: List[Dict[str, Any]] = [
    {"id": "news_top_headlines", "title": "Top Headlines", "rssCategory": "WORLD_NEWS", "theme": "WORLD", "keywords": ["international affairs", "global summit", "public policy"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_world_affairs", "title": "World Affairs", "rssCategory": "WORLD_NEWS", "theme": "WORLD", "keywords": ["diplomacy", "united nations", "global governance"], "feedOffset": 1, "preferSpaceflight": False},
    {"id": "news_global_summits", "title": "Global Summits & UN", "rssCategory": "WORLD_NEWS", "theme": "WORLD", "keywords": ["united nations", "international treaty", "humanitarian relief"], "feedOffset": 3, "preferSpaceflight": False},
    {"id": "news_india_dispatches", "title": "India Dispatches", "rssCategory": "INDIA_ASIA_NEWS", "theme": "WORLD", "keywords": ["india economy", "isro space mission", "new delhi"], "feedOffset": 1, "preferSpaceflight": False},
    {"id": "news_asia_pacific", "title": "Asia-Pacific Desk", "rssCategory": "INDIA_ASIA_NEWS", "theme": "WORLD", "keywords": ["asia pacific", "maritime trade", "east asia"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_tech_ai", "title": "Tech & AI News", "rssCategory": "TECH_AI", "theme": "TECHNOLOGY", "keywords": ["artificial intelligence", "computing", "neural network"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_cyber_hardware", "title": "Chips, Cloud & Cyber", "rssCategory": "TECH_AI", "theme": "TECHNOLOGY", "keywords": ["cybersecurity", "semiconductor", "cryptography"], "feedOffset": 1, "preferSpaceflight": False},
    {"id": "news_digital_culture", "title": "Software & Web", "rssCategory": "TECH_AI", "theme": "TECHNOLOGY", "keywords": ["open source software", "computer science", "internet history"], "feedOffset": 3, "preferSpaceflight": False},
    {"id": "news_space_missions", "title": "Space & Missions", "rssCategory": "SPACE_SCIENCE", "theme": "ASTRONOMY", "keywords": ["space exploration", "james webb telescope", "mars rover"], "feedOffset": 1, "preferSpaceflight": True},
    {"id": "news_science_discoveries", "title": "Science Discoveries", "rssCategory": "SPACE_SCIENCE", "theme": "ASTRONOMY", "keywords": ["scientific discovery", "exoplanet", "laboratory research"], "feedOffset": 3, "preferSpaceflight": False},
    {"id": "news_physics_materials", "title": "Physics & Materials", "rssCategory": "SPACE_SCIENCE", "theme": "ASTRONOMY", "keywords": ["particle physics", "optics", "superconductor"], "feedOffset": 2, "preferSpaceflight": False},
    {"id": "news_business_economy", "title": "Business & Economy", "rssCategory": "ECONOMICS_BUSINESS", "theme": "HISTORY", "keywords": ["global trade", "macroeconomics", "industrial policy"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_markets_finance", "title": "Markets & Finance", "rssCategory": "FINANCE_MARKETS", "theme": "HISTORY", "keywords": ["central banking", "financial market", "monetary policy"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_education_careers", "title": "Education & Careers", "rssCategory": "EDUCATION_CAREER", "theme": "WORLD", "keywords": ["higher education", "literacy", "university research"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_health_medicine", "title": "Health & Medicine", "rssCategory": "MEDICINE_HEALTH", "theme": "BIOLOGY", "keywords": ["public health", "medical research", "immunology"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_brain_wellness", "title": "Brain & Neuroscience", "rssCategory": "MEDICINE_HEALTH", "theme": "BIOLOGY", "keywords": ["neuroscience", "memory consolidation", "circadian rhythm"], "feedOffset": 1, "preferSpaceflight": False},
    {"id": "news_climate_energy", "title": "Climate & Weather", "rssCategory": "CLIMATE_EARTH", "theme": "WORLD", "keywords": ["climate science", "meteorology", "glacial melt"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_clean_energy", "title": "Clean Energy & Grids", "rssCategory": "ENERGY_SUSTAINABILITY", "theme": "TECHNOLOGY", "keywords": ["renewable energy", "battery storage", "solar power"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_nature_wildlife", "title": "Nature & Wildlife", "rssCategory": "BIOLOGY_NATURE", "theme": "BIOLOGY", "keywords": ["wildlife conservation", "marine ecology", "biodiversity"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_food_harvest", "title": "Food & Agriculture", "rssCategory": "FOOD_AGRICULTURE", "theme": "BIOLOGY", "keywords": ["agronomy", "fermentation", "crop diversity"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_culture_arts", "title": "Culture, Film & Music", "rssCategory": "CULTURE_ARTS", "theme": "LITERATURE", "keywords": ["cinema", "contemporary art", "music festival"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_books_ideas", "title": "Books & Literary Essays", "rssCategory": "BOOKS_IDEAS", "theme": "LITERATURE", "keywords": ["literary criticism", "publishing history", "novel"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_travel_cities", "title": "Cities, Transit & Travel", "rssCategory": "TRAVEL_CITIES", "theme": "WORLD", "keywords": ["urban planning", "high speed rail", "historic architecture"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_archaeology_finds", "title": "Archaeology & Finds", "rssCategory": "ARCHAEOLOGY_HISTORY", "theme": "HISTORY", "keywords": ["archaeology", "fossil discovery", "ancient ruins"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_law_policy", "title": "Law, Courts & Policy", "rssCategory": "LAW_POLICY", "theme": "HISTORY", "keywords": ["constitutional law", "international court", "civic governance"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_sports_world", "title": "Sports & Tournaments", "rssCategory": "SPORTS", "theme": "WORLD", "keywords": ["olympic games", "world championship", "athletics"], "feedOffset": 0, "preferSpaceflight": False},
    {"id": "news_gaming_esports", "title": "Gaming & Interactive Tech", "rssCategory": "GAMING_DIGITAL", "theme": "TECHNOLOGY", "keywords": ["video game design", "computer graphics", "interactive media"], "feedOffset": 0, "preferSpaceflight": False},
]

# Exact parity with HuntTopicsCatalog.kt (50 topics)
KNOWLEDGE_TOPICS: List[Dict[str, Any]] = [
    {"id": "surprise_mix", "title": "Surprise Mix", "theme": "MIXED", "bias": "MIXED", "keywords": ["science", "history", "cosmos", "literature", "nature", "invention"]},
    {"id": "astronomy_cosmos", "title": "Astronomy & Cosmos", "theme": "ASTRONOMY", "bias": "RESEARCH", "keywords": ["exoplanet", "nebula", "supernova", "galaxy", "astrophysics"]},
    {"id": "space_telescopes", "title": "Telescopes & Probes", "theme": "ASTRONOMY", "bias": "RESEARCH", "keywords": ["james webb space telescope", "voyager program", "mars rover", "hubble space telescope", "cassini"]},
    {"id": "quantum_physics", "title": "Quantum & Physics", "theme": "ASTRONOMY", "bias": "RESEARCH", "keywords": ["quantum mechanics", "general relativity", "optics", "electromagnetism", "thermodynamics"]},
    {"id": "aviation_flight", "title": "Aviation & Spaceflight", "theme": "TECHNOLOGY", "bias": "WIKI", "keywords": ["aerodynamics", "apollo program", "Wright brothers", "supersonic flight", "orbital mechanics"]},
    {"id": "deep_oceans", "title": "Marine & Oceans", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["marine biology", "bioluminescence", "coral reef", "hydrothermal vent", "oceanography"]},
    {"id": "polar_arctic", "title": "Polar & Deep Sea", "theme": "WORLD", "bias": "WIKI", "keywords": ["antarctica", "arctic ocean", "icebreaker", "permafrost", "mariana trench"]},
    {"id": "biology_genetics", "title": "Biology & Genetics", "theme": "BIOLOGY", "bias": "RESEARCH", "keywords": ["genetics", "evolution", "cellular respiration", "crispr", "microbiology"]},
    {"id": "dinosaurs_fossils", "title": "Dinosaurs & Paleontology", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["paleontology", "theropod", "cambrian explosion", "fossil record", "cretaceous"]},
    {"id": "botany_forests", "title": "Botany & Forests", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["photosynthesis", "rainforest ecology", "sequoia", "botany", "seed dispersal"]},
    {"id": "horticulture_fungi", "title": "Horticulture & Fungi", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["mycorrhizal network", "mycology", "horticulture", "lichen", "pollination"]},
    {"id": "wildlife_safari", "title": "Wildlife & Migration", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["bird migration", "savanna ecology", "echolocation", "animal navigation", "monarch butterfly"]},
    {"id": "conservation_forests", "title": "Conservation & Rewilding", "theme": "BIOLOGY", "bias": "WIKI", "keywords": ["rewilding", "biodiversity hotspot", "wetland conservation", "coral restoration", "biosphere reserve"]},
    {"id": "volcanoes_earth", "title": "Earth & Volcanoes", "theme": "WORLD", "bias": "WIKI", "keywords": ["plate tectonics", "volcanology", "glacier", "mineralogy", "geothermal energy"]},
    {"id": "climate_weather", "title": "Climate & Storms", "theme": "WORLD", "bias": "WIKI", "keywords": ["meteorology", "monsoon", "jet stream", "aurora borealis", "paleoclimatology"]},
    {"id": "ai_computing", "title": "AI & Computing", "theme": "TECHNOLOGY", "bias": "RESEARCH", "keywords": ["neural network", "algorithm", "alan turing", "compiler", "distributed computing"]},
    {"id": "mathematics_crypto", "title": "Mathematics & Ciphers", "theme": "TECHNOLOGY", "bias": "WIKI", "keywords": ["number theory", "cryptography", "prime number", "topology", "game theory"]},
    {"id": "robotics_engineering", "title": "Robotics & Engineering", "theme": "TECHNOLOGY", "bias": "RESEARCH", "keywords": ["robotics", "control theory", "biomechanics", "civil engineering", "mechatronics"]},
    {"id": "cybersecurity_privacy", "title": "Cybersecurity & Networks", "theme": "TECHNOLOGY", "bias": "WIKI", "keywords": ["computer security", "public key cryptography", "internet protocol", "firewall", "digital signature"]},
    {"id": "renewable_energy", "title": "Renewable Energy & Grids", "theme": "TECHNOLOGY", "bias": "RESEARCH", "keywords": ["photovoltaics", "smart grid", "lithium-ion battery", "hydroelectricity", "nuclear fusion"]},
    {"id": "inventions_makers", "title": "Inventions & Clockwork", "theme": "TECHNOLOGY", "bias": "WIKI", "keywords": ["marine chronometer", "steam engine", "telegraph", "printing press", "transistor"]},
    {"id": "architecture_cities", "title": "Architecture & Bridges", "theme": "WORLD", "bias": "WIKI", "keywords": ["architecture", "suspension bridge", "gothic cathedral", "urban planning", "aqueduct"]},
    {"id": "medicine_anatomy", "title": "Medicine & Anatomy", "theme": "BIOLOGY", "bias": "RESEARCH", "keywords": ["immunology", "history of medicine", "penicillin", "cardiology", "epidemiology"]},
    {"id": "neuroscience_brain", "title": "Neuroscience & Brain", "theme": "BIOLOGY", "bias": "RESEARCH", "keywords": ["neuroscience", "synaptic plasticity", "hippocampus", "circadian rhythm", "sensory cortex"]},
    {"id": "psychology_mind", "title": "Psychology & Mind", "theme": "WORLD", "bias": "WIKI", "keywords": ["cognitive psychology", "memory consolidation", "optical illusion", "sleep cycle", "metacognition"]},
    {"id": "behavioral_science", "title": "Behavioral Science", "theme": "WORLD", "bias": "RESEARCH", "keywords": ["behavioral economics", "cognitive bias", "decision theory", "social psychology", "attention"]},
    {"id": "nutrition_metabolism", "title": "Nutrition & Longevity", "theme": "BIOLOGY", "bias": "RESEARCH", "keywords": ["gut microbiota", "metabolism", "vitamin", "epidemiology", "biomarker"]},
    {"id": "ancient_history", "title": "Ancient Civilizations", "theme": "HISTORY", "bias": "WIKI", "keywords": ["ancient civilization", "silk road", "mesopotamia", "indus valley", "maritime history"]},
    {"id": "indian_asian_heritage", "title": "Indian & Asian Heritage", "theme": "HISTORY", "bias": "WIKI", "keywords": ["nalanda", "jantar mantar", "ajanta caves", "chola dynasty", "angkor wat"]},
    {"id": "archaeology_ruins", "title": "Archaeology & Ruins", "theme": "HISTORY", "bias": "WIKI", "keywords": ["archaeology", "rosetta stone", "pompeii", "machu picchu", "dead sea scrolls"]},
    {"id": "maritime_pioneers", "title": "Maritime & Navigation", "theme": "HISTORY", "bias": "WIKI", "keywords": ["polynesian navigation", "astrolabe", "age of sail", "cartography", "lighthouse"]},
    {"id": "world_geography", "title": "World Geography & Wonders", "theme": "WORLD", "bias": "WIKI", "keywords": ["himalayas", "amazon river", "great rift valley", "patagonia", "fjord"]},
    {"id": "mythology_folklore", "title": "Mythology & Legends", "theme": "LITERATURE", "bias": "WIKI", "keywords": ["greek mythology", "norse mythology", "folklore", "odyssey", "arthurian legend"]},
    {"id": "world_mythology_epics", "title": "World Epics & Folktales", "theme": "LITERATURE", "bias": "WIKI", "keywords": ["epic of gilgamesh", "mahabharata", "panchatantra", "prose edda", "beowulf"]},
    {"id": "classic_literature", "title": "Classic Literature", "theme": "LITERATURE", "bias": "LITERATURE", "keywords": ["voyage", "library", "adventure", "nineteenth century novel", "romanticism"]},
    {"id": "mystery_detective", "title": "Mystery & Detective", "theme": "LITERATURE", "bias": "LITERATURE", "keywords": ["detective fiction", "sherlock", "mystery", "cryptogram", "locked room"]},
    {"id": "linguistics_writing", "title": "Linguistics & Scripts", "theme": "LITERATURE", "bias": "WIKI", "keywords": ["etymology", "cuneiform", "phonetics", "historical linguistics", "lexicography"]},
    {"id": "journalism_print", "title": "Journalism & Print", "theme": "HISTORY", "bias": "WIKI", "keywords": ["history of journalism", "typography", "movable type", "editorial", "investigative journalism"]},
    {"id": "art_cinema", "title": "Art & Painting", "theme": "WORLD", "bias": "WIKI", "keywords": ["renaissance art", "impressionism", "watercolor", "sculpture", "chiaroscuro"]},
    {"id": "cinema_stagecraft", "title": "Cinema & Stagecraft", "theme": "WORLD", "bias": "WIKI", "keywords": ["cinematography", "silent film", "stop motion", "film score", "dramaturgy"]},
    {"id": "photography_design", "title": "Photography & Design", "theme": "WORLD", "bias": "WIKI", "keywords": ["history of photography", "daguerreotype", "bauhaus", "industrial design", "color theory"]},
    {"id": "music_rhythm", "title": "Music & Acoustics", "theme": "WORLD", "bias": "WIKI", "keywords": ["acoustics", "classical symphony", "jazz history", "musical notation", "luthier"]},
    {"id": "philosophy_ethics", "title": "Philosophy & Ethics", "theme": "HISTORY", "bias": "WIKI", "keywords": ["stoicism", "epistemology", "formal logic", "renaissance humanism", "socratic method"]},
    {"id": "law_civics_diplomacy", "title": "Law, Civics & Diplomacy", "theme": "HISTORY", "bias": "WIKI", "keywords": ["constitutional law", "international diplomacy", "magna carta", "treaty", "jurisprudence"]},
    {"id": "economics_trade", "title": "Economics & Trade", "theme": "HISTORY", "bias": "NEWS", "keywords": ["economic history", "spice trade", "industrial revolution", "maritime trade", "macroeconomics"]},
    {"id": "finance_monetary_history", "title": "Finance & Monetary History", "theme": "HISTORY", "bias": "WIKI", "keywords": ["central bank", "history of money", "double-entry bookkeeping", "gold standard", "bond market"]},
    {"id": "sociology_cities", "title": "Sociology & Urban Life", "theme": "WORLD", "bias": "WIKI", "keywords": ["urban sociology", "public transit", "metropolis", "garden city", "civic commons"]},
    {"id": "education_pedagogy", "title": "Education & Great Libraries", "theme": "WORLD", "bias": "WIKI", "keywords": ["history of education", "library of alexandria", "pedagogy", "encyclopedia", "montessori"]},
    {"id": "culinary_spices", "title": "Culinary & Spices", "theme": "WORLD", "bias": "WIKI", "keywords": ["history of coffee", "fermentation", "saffron", "cacao", "artisan baking"]},
    {"id": "sports_olympics", "title": "Sports History & Olympics", "theme": "WORLD", "bias": "WIKI", "keywords": ["ancient olympic games", "marathon", "history of chess", "cricket", "mountaineering"]},
]


def strip_photo_credits(text: str) -> str:
    if not text:
        return ""
    cleaned_paras: List[str] = []
    for raw_para in re.split(r"\n{2,}", str(text)):
        para = WHITESPACE_RE.sub(" ", raw_para.replace("\n", " ")).strip()
        if not para:
            continue
        if STANDALONE_PHOTO_CREDIT_RE.match(para) and cdn_base.count_words(para) <= 18:
            continue
        for _ in range(2):
            para = PAREN_PHOTO_CREDIT_RE.sub("", para)
            para = INLINE_SLASH_CREDIT_RE.sub("", para)
            para = LEADING_PHOTO_CREDIT_RE.sub("", para)
            para = LEADING_SHORT_CREDIT_RE.sub("", para)
            para = TRAILING_PHOTO_CREDIT_RE.sub("", para)
            para = EMPTY_PARENS_RE.sub("", para)
            para = re.sub(r"^\s*[,;:.|\u2022\-\u2013\u2014]+\s*", "", para)
            para = SPACE_BEFORE_PUNCT_RE.sub(r"\1", para)
            para = WHITESPACE_RE.sub(" ", para).strip()
        if not para:
            continue
        if STANDALONE_PHOTO_CREDIT_RE.match(para) and cdn_base.count_words(para) <= 18:
            continue
        cleaned_paras.append(para)
    return "\n\n".join(cleaned_paras).strip()


def strip_html_and_boilerplate(raw_text: str) -> str:
    if not raw_text:
        return ""
    cleaned = HTML_SCRIPT_STYLE_RE.sub(" ", str(raw_text))
    cleaned = re.sub(r"</?(?:p|br|div|li|h\d|blockquote)[^>]*>", "\n\n", cleaned, flags=re.IGNORECASE)
    cleaned = HTML_TAG_RE.sub(" ", cleaned)
    cleaned = html.unescape(cleaned)
    cleaned = URL_RE.sub("", cleaned)
    cleaned = CITATION_RE.sub("", cleaned)
    cleaned = WIKI_HEADING_RE.sub("", cleaned)

    paragraphs: List[str] = []
    for raw_para in re.split(r"\n{2,}", cleaned):
        lines = []
        for line in raw_para.splitlines():
            trimmed = WHITESPACE_RE.sub(" ", line).strip()
            if not trimmed:
                continue
            low = trimmed.lower()
            if low in {"see also", "references", "external links", "further reading", "notes", "bibliography"}:
                break
            if any(b in low for b in BOILERPLATE_SUBSTRINGS) and len(trimmed) < 160:
                continue
            if STANDALONE_PHOTO_CREDIT_RE.match(trimmed) and cdn_base.count_words(trimmed) <= 18:
                continue
            lines.append(trimmed)
        para = " ".join(lines).strip()
        para = WHITESPACE_RE.sub(" ", para)
        if para:
            paragraphs.append(para)

    return strip_photo_credits("\n\n".join(paragraphs))


def cap_to_complete_sentences(text: str, max_words: int) -> str:
    words = cdn_base.count_words(text)
    if words <= max_words:
        return text.strip()
    paragraphs = [p.strip() for p in re.split(r"\n{2,}", text.strip()) if p.strip()]
    out_paras: List[str] = []
    accumulated = 0
    for para in paragraphs:
        sentences = SENTENCE_SPLIT_RE.split(para)
        kept: List[str] = []
        for s in sentences:
            s_words = cdn_base.count_words(s)
            if accumulated > 0 and accumulated + s_words > max_words:
                break
            kept.append(s)
            accumulated += s_words
            if accumulated >= max_words:
                break
        if kept:
            out_paras.append(" ".join(kept))
        if accumulated >= max_words:
            break
    if not out_paras:
        tokens = text.split()[:max_words]
        return " ".join(tokens).strip()
    return "\n\n".join(out_paras).strip()


def clean_prose(raw_text: str, max_words: int = 1_400) -> str:
    stripped = strip_html_and_boilerplate(raw_text)
    return cap_to_complete_sentences(stripped, max_words=max_words)


def parse_date_yyyy_mm_dd(raw_date: Optional[str], fallback_date: dt.date) -> dt.date:
    if not raw_date or not str(raw_date).strip():
        return fallback_date
    text = str(raw_date).strip()
    # Fast path YYYY-MM-DD prefix (ISO-8601 / RFC-3339 / simple date)
    m = re.match(r"^(\d{4})-(\d{2})-(\d{2})", text)
    if m:
        try:
            return dt.date(int(m.group(1)), int(m.group(2)), int(m.group(3)))
        except ValueError:
            pass
    # RFC-2822 RSS pubDate
    try:
        parsed_dt = email.utils.parsedate_to_datetime(text)
        if parsed_dt is not None:
            if parsed_dt.tzinfo is not None:
                parsed_dt = parsed_dt.astimezone(dt.timezone.utc)
            return parsed_dt.date()
    except Exception:
        pass
    return fallback_date


def prune_articles_by_retention(
    articles: Sequence[Dict[str, Any]],
    reference_date: dt.date,
    retention_days: int = DEFAULT_RETENTION_DAYS,
) -> List[Dict[str, Any]]:
    """
    Deduplicates by normalized sourceUrl or normalized title hash, sorts newest first,
    and deletes every article strictly older than `retention_days` (keeps 0..retention_days inclusive).
    """
    safe_retention = max(1, int(retention_days))
    seen_keys: set[str] = set()
    kept: List[Dict[str, Any]] = []

    def dedup_key(art: Dict[str, Any]) -> str:
        url = str(art.get("sourceUrl") or "").strip().lower()
        if url:
            return f"u:{url.split('#')[0]}"
        title_norm = re.sub(r"[^a-z0-9]+", " ", str(art.get("title") or "").lower()).strip()
        h = hashlib.sha1(title_norm.encode("utf-8")).hexdigest()[:12]
        return f"t:{h}"

    for art in articles:
        if not isinstance(art, dict):
            continue
        title = str(art.get("title") or "").strip()
        body = str(art.get("body") or "").strip()
        if not title or not body:
            continue
        pub_raw = str(art.get("publishedDate") or "").strip()
        if not pub_raw:
            continue
        pub_date = parse_date_yyyy_mm_dd(pub_raw, reference_date)
        age_days = (reference_date - pub_date).days
        if age_days > safe_retention:
            continue
        k = dedup_key(art)
        if k in seen_keys:
            continue
        seen_keys.add(k)
        item = dict(art)
        item["publishedDate"] = pub_date.isoformat()
        item["wordCount"] = cdn_base.count_words(body)
        kept.append(item)

    kept.sort(key=lambda a: (str(a.get("publishedDate") or ""), str(a.get("id") or "")), reverse=True)
    return kept


def read_existing_feed_articles(path: Path) -> List[Dict[str, Any]]:
    if not path.is_file():
        return []
    try:
        raw = gzip.decompress(path.read_bytes()).decode("utf-8")
        payload = json.loads(raw)
        arts = payload.get("articles")
        return list(arts) if isinstance(arts, list) else []
    except Exception:
        return []


def write_feed_pack_with_cap(
    out_dir: Path,
    pack_id: str,
    category_id: str,
    rel_path: str,
    articles: List[Dict[str, Any]],
    updated_at_utc: str,
    retention_days: int,
    max_compressed_bytes: int = MAX_FEED_PACK_BYTES,
) -> Dict[str, Any]:
    """Writes a compressed CdnFeedPackPayload trimming oldest items cleanly if compressed size > 5 MiB."""
    working = list(articles)
    target_path = out_dir / rel_path
    while True:
        payload = {
            "categoryId": category_id,
            "updatedAtUtc": updated_at_utc,
            "retentionDays": int(retention_days),
            "articles": working,
        }
        try:
            sha, compressed_len, _ = cdn_base.write_gzip_json(
                target_path,
                payload,
                max_compressed_bytes=max_compressed_bytes,
                max_uncompressed_bytes=None,
            )
            latest_date = max((str(a.get("publishedDate") or "") for a in working), default="")
            return {
                "id": pack_id,
                "categoryId": category_id,
                "path": rel_path,
                "sha256": sha,
                "compressedBytes": compressed_len,
                "articleCount": len(working),
                "latestPublishedDate": latest_date,
            }
        except ValueError:
            if len(working) <= 1:
                raise
            # Drop the oldest trailing entry and retry
            working = working[:-1]


def http_get_text(
    url: str,
    timeout: int = 18,
    max_bytes: int = 2_500_000,
    retries: int = 2,
) -> Optional[str]:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "application/json, application/xml, text/xml, application/rss+xml, text/plain",
        },
    )
    for attempt in range(retries + 1):
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw = resp.read(max_bytes + 1)
                if len(raw) > max_bytes:
                    raw = raw[:max_bytes]
                return raw.decode("utf-8", errors="replace")
        except urllib.error.HTTPError as exc:
            if exc.code in (429, 500, 502, 503, 504) and attempt < retries:
                time.sleep(0.8 * (2 ** attempt))
                continue
            return None
        except Exception:
            if attempt < retries:
                time.sleep(0.6 * (attempt + 1))
                continue
            return None
    return None


def parse_rss_or_atom_entries(
    xml_text: str,
    outlet: str,
    fallback_date: dt.date,
) -> List[Dict[str, Any]]:
    if not xml_text or not xml_text.strip():
        return []
    try:
        root = ET.fromstring(xml_text.strip())
    except ET.ParseError:
        return []

    def local_name(tag: str) -> str:
        return tag.rsplit("}", 1)[-1].lower()

    parsed: List[Dict[str, Any]] = []
    for elem in root.iter():
        lname = local_name(elem.tag)
        if lname not in ("item", "entry"):
            continue
        title = ""
        link = ""
        pub_raw = ""
        chunks: List[str] = []
        for child in elem:
            cname = local_name(child.tag)
            ctext = (child.text or "").strip()
            if cname == "title" and not title:
                title = clean_prose(ctext, max_words=40).replace("\n", " ").strip()
            elif cname == "link":
                href = (child.attrib.get("href") or "").strip()
                if href:
                    link = href
                elif ctext and not link:
                    link = ctext
            elif cname in ("pubdate", "published", "updated", "date") and not pub_raw:
                pub_raw = ctext
            elif cname in ("encoded", "content", "summary", "description"):
                full_node_text = "".join(child.itertext()).strip() or ctext
                if full_node_text:
                    chunks.append(full_node_text)
        merged_raw = "\n\n".join(chunks)
        body = clean_prose(merged_raw, max_words=1_500)
        wc = cdn_base.count_words(body)
        if title and wc >= 35:
            pub_date = parse_date_yyyy_mm_dd(pub_raw, fallback_date)
            parsed.append({
                "title": title,
                "outlet": outlet,
                "sourceUrl": link or None,
                "publishedDate": pub_date.isoformat(),
                "body": body,
                "wordCount": wc,
            })
    return parsed


def _outlet_family(outlet: str) -> str:
    low = (outlet or "").strip().lower()
    for prefix, family in (
        ("the guardian", "guardian"),
        ("guardian", "guardian"),
        ("bbc", "bbc"),
        ("npr", "npr"),
        ("sciencedaily", "sciencedaily"),
        ("ars technica", "arstechnica"),
        ("smithsonian", "smithsonian"),
        ("mongabay", "mongabay"),
        ("un news", "unnews"),
        ("nasa", "nasa"),
        ("mit news", "mitnews"),
        ("phys.org", "physorg"),
        ("spaceflight", "spaceflight"),
    ):
        if low.startswith(prefix) or prefix in low:
            return family
    return re.sub(r"[^a-z0-9]+", "", low) or "unknown"


def _stem_simple(word: str) -> str:
    if len(word) >= 6 and word.endswith("ies"):
        return word[:-3] + "y"
    if len(word) >= 6 and word.endswith("ing"):
        return word[:-3]
    if len(word) >= 5 and word.endswith("ed"):
        return word[:-2]
    if len(word) >= 5 and word.endswith("es") and not word.endswith(("ses", "xes", "zes")):
        return word[:-2]
    if len(word) >= 4 and word.endswith("s") and not word.endswith("ss"):
        return word[:-1]
    return word


def _specific_tokens(text: str) -> set[str]:
    out: set[str] = set()
    for raw in re.findall(r"[A-Za-z]{3,}", text or ""):
        low = raw.lower()
        if low in NEWS_CLUSTER_STOPWORDS:
            continue
        stem = _stem_simple(low)
        if len(stem) >= 3 and stem not in NEWS_CLUSTER_STOPWORDS:
            out.add(stem)
    return out


def _sentence_word_set(sentence: str) -> set[str]:
    return {w.lower() for w in re.findall(r"[A-Za-z0-9]{2,}", sentence or "")}


def _merge_unique_story_bodies(items: Sequence[Dict[str, Any]], max_words: int = 1_400) -> str:
    """Joins multi-source coverage of the SAME story with clean paragraph breaks and removes near-duplicate wire sentences."""
    kept_paras: List[str] = []
    seen_sentence_sets: List[set[str]] = []

    for item in items:
        body = strip_photo_credits(str(item.get("body") or ""))
        if not body:
            continue
        for para in re.split(r"\n{2,}", body):
            p = para.strip()
            if not p:
                continue
            sents = SENTENCE_SPLIT_RE.split(p)
            kept_sents: List[str] = []
            for s in sents:
                s_clean = s.strip()
                if not s_clean:
                    continue
                ws = _sentence_word_set(s_clean)
                is_dup = False
                if len(ws) >= 6:
                    for prev_ws in seen_sentence_sets:
                        if len(prev_ws) < 6:
                            continue
                        inter = len(ws & prev_ws)
                        union = len(ws | prev_ws)
                        if union > 0 and (inter / union) >= 0.72:
                            is_dup = True
                            break
                if not is_dup:
                    kept_sents.append(s_clean)
                    if len(ws) >= 6:
                        seen_sentence_sets.append(ws)
            if kept_sents:
                kept_paras.append(" ".join(kept_sents))

    return cap_to_complete_sentences("\n\n".join(kept_paras), max_words=max_words)


def _is_same_story(lead: Dict[str, Any], candidate: Dict[str, Any]) -> bool:
    if lead["_family"] == candidate["_family"]:
        return False
    date_diff = abs((lead["_date"] - candidate["_date"]).days)
    if date_diff > 2:
        return False

    t_lead = lead["_title_tokens"]
    t_cand = candidate["_title_tokens"]
    if not t_lead or not t_cand:
        return False

    shared_title = t_lead & t_cand
    title_union = t_lead | t_cand
    title_overlap_ratio = len(shared_title) / max(1, min(len(t_lead), len(t_cand)))
    title_jaccard = len(shared_title) / max(1, len(title_union))

    if len(shared_title) >= 3 and (title_jaccard >= 0.30 or title_overlap_ratio >= 0.50):
        return True

    if len(shared_title) >= 2 and title_overlap_ratio >= 0.40 and any(len(tok) >= 5 for tok in shared_title):
        shared_context = lead["_context_tokens"] & candidate["_context_tokens"]
        if len(shared_context) >= 5:
            return True

    return False


def cluster_same_story_articles(
    raw_items: List[Dict[str, Any]],
    beat: Dict[str, Any],
    max_articles: int = 24,
) -> List[Dict[str, Any]]:
    """
    Groups ONLY strictly matched coverage of the exact same news event across distinct outlets
    (clean paragraph breaks, zero inline outlet prefixes, deduplicated sentences).
    Standalone stories that don't match another outlet remain clean single articles — never mixed
    with unrelated news.
    """
    if not raw_items:
        return []

    today = dt.date.today()
    prepared: List[Dict[str, Any]] = []
    seen_title_keys: set[str] = set()
    for item in raw_items:
        title = str(item.get("title") or "").strip()
        body = strip_photo_credits(str(item.get("body") or ""))
        wc = cdn_base.count_words(body)
        if not title or wc < 35:
            continue
        outlet = str(item.get("outlet") or "News").strip()
        family = _outlet_family(outlet)
        norm_title = f"{family}:{re.sub(r'[^a-z0-9]+', ' ', title.lower()).strip()}"
        if norm_title in seen_title_keys:
            continue
        seen_title_keys.add(norm_title)
        lead_sentence = SENTENCE_SPLIT_RE.split(body)[0] if body else ""
        prepared.append({
            **item,
            "body": body,
            "wordCount": wc,
            "_family": family,
            "_date": parse_date_yyyy_mm_dd(str(item.get("publishedDate") or ""), today),
            "_title_tokens": _specific_tokens(title),
            "_context_tokens": _specific_tokens(f"{title} {lead_sentence}"),
        })

    # Prefer richer articles first so the lead headline & opening prose come from the fullest source
    prepared.sort(key=lambda x: (x["publishedDate"], x["wordCount"]), reverse=True)

    used = [False] * len(prepared)
    clusters: List[List[Dict[str, Any]]] = []
    for i, seed in enumerate(prepared):
        if used[i]:
            continue
        used[i] = True
        group = [seed]
        group_families = {seed["_family"]}
        running_words = seed["wordCount"]

        for j in range(i + 1, len(prepared)):
            if used[j] or len(group) >= 3 or running_words >= 950:
                continue
            cand = prepared[j]
            if cand["_family"] in group_families:
                continue
            if _is_same_story(seed, cand):
                used[j] = True
                group.append(cand)
                group_families.add(cand["_family"])
                running_words += cand["wordCount"]
        clusters.append(group)

    theme = beat["theme"]
    beat_id = beat["id"]
    out: List[Dict[str, Any]] = []
    for group in clusters:
        group.sort(key=lambda x: x["wordCount"], reverse=True)
        lead = group[0]
        combined_body = _merge_unique_story_bodies(group, max_words=1_400)
        wc = cdn_base.count_words(combined_body)
        if wc < 110:
            continue
        outlets: List[str] = []
        for x in group:
            if x["outlet"] not in outlets:
                outlets.append(x["outlet"])
        outlets_label = " & ".join(outlets[:3])
        aid = hashlib.sha1(f"{beat_id}:v2:{lead['title']}:{lead['publishedDate']}".encode("utf-8")).hexdigest()[:12]
        out.append({
            "id": f"rss_{aid}",
            "title": lead["title"],
            "subtitle": f"{outlets_label} · {lead['publishedDate']}",
            "sourceName": outlets_label,
            "publishedDate": lead["publishedDate"],
            "theme": theme,
            "wordCount": wc,
            "body": combined_body,
            "sourceUrl": lead.get("sourceUrl"),
            "sourceCount": len(outlets),
            "storyClustered": True,
        })

    # Prioritize longer cohesive reads within each day (multi-source breaks ties)
    out.sort(
        key=lambda a: (a["publishedDate"], a["wordCount"], a.get("sourceCount", 1)),
        reverse=True,
    )
    return out[:max_articles]


def fetch_spaceflight_articles(query: Optional[str], limit: int, fallback_date: dt.date) -> List[Dict[str, Any]]:
    params = {"limit": str(max(5, limit))}
    if query:
        params["search"] = query
    url = f"https://api.spaceflightnewsapi.net/v4/articles/?{urllib.parse.urlencode(params)}"
    raw = http_get_text(url, timeout=15)
    if not raw:
        return []
    try:
        data = json.loads(raw)
    except Exception:
        return []
    results = data.get("results") or []
    out: List[Dict[str, Any]] = []
    for item in results:
        title = clean_prose(str(item.get("title") or ""), max_words=35)
        summary = clean_prose(str(item.get("summary") or ""), max_words=1_200)
        if not title or cdn_base.count_words(summary) < 25:
            continue
        pub_date = parse_date_yyyy_mm_dd(item.get("published_at"), fallback_date)
        out.append({
            "title": title,
            "outlet": str(item.get("news_site") or "Spaceflight News"),
            "sourceUrl": item.get("url"),
            "publishedDate": pub_date.isoformat(),
            "body": summary,
            "wordCount": cdn_base.count_words(summary),
        })
    return out


def fetch_wikipedia_topic_articles(
    query: str,
    host: str,
    theme: str,
    source_name: str,
    ref_date: str,
    limit: int = 8,
    min_words: int = 240,
    max_words: int = 4_200,
    offset: int = 0,
) -> List[Dict[str, Any]]:
    params = urllib.parse.urlencode({
        "action": "query",
        "generator": "search",
        "gsrsearch": query.strip(),
        "gsrlimit": str(min(12, max(4, limit))),
        "gsroffset": str(max(0, int(offset))),
        "prop": "extracts|info",
        "explaintext": "1",
        "exsectionformat": "wiki",
        "inprop": "url",
        "format": "json",
    })
    raw = http_get_text(f"https://{host}/w/api.php?{params}", timeout=20, max_bytes=3_000_000)
    if not raw:
        return []
    try:
        pages = json.loads(raw).get("query", {}).get("pages", {})
    except Exception:
        return []
    out: List[Dict[str, Any]] = []
    for page_id, page in pages.items():
        if not isinstance(page, dict):
            continue
        title = str(page.get("title") or "").strip()
        extract = str(page.get("extract") or "").strip()
        if not title or not extract:
            continue
        body = clean_prose(extract, max_words=max_words)
        wc = cdn_base.count_words(body)
        if wc < min_words:
            continue
        aid = hashlib.sha1(f"{host}:{page_id}:{title}".encode("utf-8")).hexdigest()[:12]
        out.append({
            "id": f"wiki_{aid}",
            "title": title,
            "subtitle": f"{source_name} · {wc} words",
            "sourceName": source_name,
            "publishedDate": ref_date,
            "theme": theme,
            "wordCount": wc,
            "body": body,
            "sourceUrl": page.get("fullurl"),
        })
    out.sort(key=lambda a: a["wordCount"], reverse=True)
    return out


def fetch_openalex_articles(
    query: str,
    theme: str,
    ref_date: str,
    limit: int = 5,
    page: int = 1,
) -> List[Dict[str, Any]]:
    params = urllib.parse.urlencode({
        "search": query.strip(),
        "filter": "has_abstract:true,language:en",
        "per-page": str(max(4, limit)),
        "page": str(max(1, int(page))),
    })
    raw = http_get_text(f"https://api.openalex.org/works?{params}", timeout=18)
    if not raw:
        return []
    try:
        works = json.loads(raw).get("results") or []
    except Exception:
        return []
    out: List[Dict[str, Any]] = []
    for w in works:
        inv = w.get("abstract_inverted_index") or {}
        if not isinstance(inv, dict) or not inv:
            continue
        pos_map: Dict[int, str] = {}
        for token, positions in inv.items():
            if isinstance(positions, list):
                for p in positions:
                    if isinstance(p, int):
                        pos_map[p] = str(token)
        if not pos_map:
            continue
        abstract = " ".join(pos_map[i] for i in sorted(pos_map.keys()))
        body = clean_prose(abstract, max_words=1_800)
        wc = cdn_base.count_words(body)
        title = clean_prose(str(w.get("title") or ""), max_words=35)
        if not title or wc < 130:
            continue
        aid = hashlib.sha1(f"oa:{w.get('id') or title}".encode("utf-8")).hexdigest()[:12]
        out.append({
            "id": f"oa_{aid}",
            "title": title,
            "subtitle": f"OpenAlex · {wc} words",
            "sourceName": "OpenAlex",
            "publishedDate": ref_date,
            "theme": theme,
            "wordCount": wc,
            "body": body,
            "sourceUrl": w.get("id"),
        })
    return out


def fetch_gutendex_articles(query: str, theme: str, ref_date: str, limit: int = 4) -> List[Dict[str, Any]]:
    params = urllib.parse.urlencode({"languages": "en", "mime_type": "text/plain", "search": query.strip()})
    raw = http_get_text(f"https://gutendex.com/books?{params}", timeout=20, max_bytes=400_000)
    if not raw:
        return []
    try:
        results = json.loads(raw).get("results") or []
    except Exception:
        return []
    out: List[Dict[str, Any]] = []
    for book in results[:max(1, limit)]:
        formats = book.get("formats") or {}
        text_url = None
        for k, v in formats.items():
            if "text/plain" in str(k).lower() and isinstance(v, str) and v.startswith("http"):
                text_url = v
                break
        if not text_url:
            continue
        excerpt = http_get_text(text_url, timeout=22, max_bytes=240_000, retries=1)
        if not excerpt:
            continue
        # Skip Gutenberg preamble if present
        start_marker = "*** START OF"
        idx = excerpt.find(start_marker)
        if idx != -1:
            nl = excerpt.find("\n", idx)
            if nl != -1:
                excerpt = excerpt[nl + 1:]
        body = clean_prose(excerpt[800:] if len(excerpt) > 2500 else excerpt, max_words=3_500)
        wc = cdn_base.count_words(body)
        title = clean_prose(str(book.get("title") or ""), max_words=30)
        if not title or wc < 280:
            continue
        authors = book.get("authors") or []
        author = str(authors[0].get("name") or "Public Domain") if authors and isinstance(authors[0], dict) else "Public Domain"
        aid = hashlib.sha1(f"gutendex:{book.get('id') or title}".encode("utf-8")).hexdigest()[:12]
        out.append({
            "id": f"lit_{aid}",
            "title": title,
            "subtitle": f"{author} · Public Domain",
            "sourceName": author,
            "publishedDate": ref_date,
            "theme": theme,
            "wordCount": wc,
            "body": body,
            "sourceUrl": text_url,
        })
    return out


def build_sample_news_articles_for_beat(beat: Dict[str, Any], ref_date: dt.date) -> List[Dict[str, Any]]:
    """
    Generates synthetic articles dated 0..20 days old so running the real retention pruner
    proves articles > retention_days are automatically dropped while 0..retention_days remain.
    """
    base_prose = (
        f"Correspondents reviewing {beat['title'].lower()} reported steady technical progress across research hubs, "
        f"observatories, and civic planning teams examining {', '.join(beat['keywords'])}. "
        "Engineers calibrated precision acoustic sensors, archived satellite records, and compared multi-season charts "
        "before submitting verified dispatches for morning publication. "
        "Regional coordinators emphasized transparent public data, resilient supply corridors, and collaborative testing "
        "across coastal stations, mountain passes, and metropolitan transit links."
    )
    rich_body = "\n\n".join(
        f"Dispatch paragraph {idx + 1} covering {beat['title']}: {base_prose}"
        for idx in range(6)
    )
    wc = cdn_base.count_words(rich_body)
    articles: List[Dict[str, Any]] = []
    # Seed 0..20 days old: Days 16..20 MUST be purged when retention=15!
    for days_ago in (0, 1, 5, 10, 15, 16, 18, 20):
        d = (ref_date - dt.timedelta(days=days_ago)).isoformat()
        articles.append({
            "id": f"sample_{beat['id']}_d{days_ago}",
            "title": f"{beat['title']} Dispatch ({d})",
            "subtitle": f"Sample Wire · {d}",
            "sourceName": "WordHunt Sample Wire",
            "publishedDate": d,
            "theme": beat["theme"],
            "wordCount": wc,
            "body": rich_body,
            "sourceUrl": f"https://example.org/news/{beat['id']}/{d}",
        })
    return articles


def build_sample_topic_articles(topic: Dict[str, Any], ref_date: dt.date, count: int = 3) -> List[Dict[str, Any]]:
    ref_str = ref_date.isoformat()
    out: List[Dict[str, Any]] = []
    kws = topic["keywords"]
    for idx in range(count):
        kw = kws[idx % len(kws)]
        paragraphs = [
            (
                f"Scholars studying {topic['title'].lower()} highlight {kw} as a central bridge between classic observation "
                "and modern instrumentation. Across botanical gardens, observatory domes, maritime archives, and computational labs, "
                "careful measurement has repeatedly illuminated hidden structure inside complex natural and cultural systems."
            )
            for _ in range(7)
        ]
        body = "\n\n".join(
            f"Section {p_i + 1} ({kw.title()}): {p}"
            for p_i, p in enumerate(paragraphs)
        )
        wc = cdn_base.count_words(body)
        out.append({
            "id": f"sample_topic_{topic['id']}_{idx + 1}",
            "title": f"{topic['title']}: {kw.title()} Guide",
            "subtitle": f"Sample Encyclopedia · {wc} words",
            "sourceName": "WordHunt Encyclopedia",
            "publishedDate": ref_str,
            "theme": topic["theme"],
            "wordCount": wc,
            "body": body,
            "sourceUrl": f"https://en.wikipedia.org/wiki/{urllib.parse.quote(kw.replace(' ', '_'))}",
        })
    return out


def build_news_packs(
    out_dir: Path,
    ref_date: dt.date,
    retention_days: int,
    updated_at_utc: str,
    sample_mode: bool,
    existing_news_descriptors: Optional[List[Dict[str, Any]]] = None,
) -> List[Dict[str, Any]]:
    descriptors: List[Dict[str, Any]] = []
    daily_pool: List[Dict[str, Any]] = []
    existing_by_id = {
        str(d.get("id")): d for d in (existing_news_descriptors or []) if isinstance(d, dict) and d.get("id")
    }
    raw_feed_cache: Dict[str, List[Dict[str, Any]]] = {}

    for beat in NEWS_BEATS:
        beat_id = beat["id"]
        rel_path = f"news/{beat_id}.json.gz"
        existing_articles = read_existing_feed_articles(out_dir / rel_path)

        if sample_mode:
            fresh_articles = build_sample_news_articles_for_beat(beat, ref_date)
        else:
            raw_items: List[Dict[str, Any]] = []
            rss_cat = beat["rssCategory"]
            specs = RSS_FEEDS_BY_CATEGORY.get(rss_cat, [])
            offset = int(beat.get("feedOffset", 0))
            if specs:
                rotated = [specs[(i + offset) % len(specs)] for i in range(len(specs))]
                for outlet, feed_url in rotated:
                    if feed_url not in raw_feed_cache:
                        xml_body = http_get_text(feed_url, timeout=16, retries=1)
                        raw_feed_cache[feed_url] = parse_rss_or_atom_entries(xml_body or "", outlet, ref_date)
                    raw_items.extend(raw_feed_cache[feed_url])
            if beat.get("preferSpaceflight"):
                raw_items.extend(fetch_spaceflight_articles(beat["keywords"][0], limit=10, fallback_date=ref_date))
            fresh_articles = cluster_same_story_articles(raw_items, beat, max_articles=24)

        retained_existing = (
            existing_articles
            if sample_mode
            else [a for a in existing_articles if isinstance(a, dict) and a.get("storyClustered") is True]
        )
        merged = prune_articles_by_retention(
            articles=list(fresh_articles) + list(retained_existing),
            reference_date=ref_date,
            retention_days=retention_days,
        )

        if merged:
            desc = write_feed_pack_with_cap(
                out_dir=out_dir,
                pack_id=beat_id,
                category_id=beat_id,
                rel_path=rel_path,
                articles=merged,
                updated_at_utc=updated_at_utc,
                retention_days=retention_days,
            )
            descriptors.append(desc)
            daily_pool.extend(merged[:2])
        elif beat_id in existing_by_id and not (out_dir / rel_path).is_file():
            # Preserve remote descriptor if running without local prior news clone and feed temporarily errored
            descriptors.append(existing_by_id[beat_id])

    # Build curated rolling 15-day daily_edition.json.gz
    daily_rel = "news/daily_edition.json.gz"
    existing_daily = read_existing_feed_articles(out_dir / daily_rel)
    merged_daily = prune_articles_by_retention(
        articles=daily_pool + existing_daily,
        reference_date=ref_date,
        retention_days=retention_days,
    )[:45]
    if merged_daily:
        daily_desc = write_feed_pack_with_cap(
            out_dir=out_dir,
            pack_id="daily_edition",
            category_id="daily_edition",
            rel_path=daily_rel,
            articles=merged_daily,
            updated_at_utc=updated_at_utc,
            retention_days=retention_days,
        )
        descriptors.append(daily_desc)
    elif "daily_edition" in existing_by_id and not (out_dir / daily_rel).is_file():
        descriptors.append(existing_by_id["daily_edition"])

    # Build daily_deep_read.json.gz (1,000-5,000w single-topic Wikipedia Featured / In The News / On This Day reads)
    deep_rel = "news/daily_deep_read.json.gz"
    existing_deep = read_existing_feed_articles(out_dir / deep_rel)
    if sample_mode:
        fresh_deep = build_sample_daily_deep_reads(ref_date)
    else:
        fresh_deep = fetch_wikipedia_daily_deep_reads(ref_date, max_articles=12)
    merged_deep = prune_articles_by_retention(
        articles=fresh_deep + existing_deep,
        reference_date=ref_date,
        retention_days=retention_days,
    )[:30]
    if merged_deep:
        deep_desc = write_feed_pack_with_cap(
            out_dir=out_dir,
            pack_id="daily_deep_read",
            category_id="daily_deep_read",
            rel_path=deep_rel,
            articles=merged_deep,
            updated_at_utc=updated_at_utc,
            retention_days=retention_days,
        )
        descriptors.append(deep_desc)
    elif "daily_deep_read" in existing_by_id and not (out_dir / deep_rel).is_file():
        descriptors.append(existing_by_id["daily_deep_read"])

    return descriptors


def _fetch_single_wiki_extract(title: str, source_label: str, pub_date: str, max_words: int = 5_000) -> Optional[Dict[str, Any]]:
    params = urllib.parse.urlencode({
        "action": "query",
        "titles": title,
        "prop": "extracts|info",
        "explaintext": "1",
        "exsectionformat": "wiki",
        "inprop": "url",
        "format": "json",
    })
    raw = http_get_text(f"https://en.wikipedia.org/w/api.php?{params}", timeout=18, retries=1)
    if not raw:
        return None
    try:
        pages = ((json.loads(raw).get("query") or {}).get("pages")) or {}
    except Exception:
        return None
    for page_id, page in pages.items():
        if str(page_id) == "-1" or not isinstance(page, dict):
            continue
        extract = str(page.get("extract") or "")
        body = clean_prose(extract, max_words=max_words)
        wc = cdn_base.count_words(body)
        if wc < 450:
            continue
        clean_title = str(page.get("title") or title).strip()
        aid = hashlib.sha1(f"deep:{pub_date}:{clean_title}".encode("utf-8")).hexdigest()[:12]
        return {
            "id": f"deep_{aid}",
            "title": clean_title,
            "subtitle": f"{source_label} · {pub_date}",
            "sourceName": source_label,
            "publishedDate": pub_date,
            "theme": "MIXED",
            "wordCount": wc,
            "body": body,
            "sourceUrl": page.get("fullurl"),
        }
    return None


def fetch_wikipedia_daily_deep_reads(ref_date: dt.date, max_articles: int = 12) -> List[Dict[str, Any]]:
    """
    Pulls today's Wikipedia Featured Article, In The News linked articles, and On This Day linked articles
    (long single-topic CC-licensed prose, zero paywalls, zero photo credits).
    """
    url = f"https://en.wikipedia.org/api/rest_v1/feed/featured/{ref_date.year:04d}/{ref_date.month:02d}/{ref_date.day:02d}"
    raw = http_get_text(url, timeout=18, retries=1)
    if not raw:
        return []
    try:
        feed = json.loads(raw)
    except Exception:
        return []

    candidates: List[Tuple[str, str]] = []
    tfa = feed.get("tfa")
    if isinstance(tfa, dict) and tfa.get("normalizedtitle"):
        candidates.append((str(tfa["normalizedtitle"]).strip(), "Featured Article"))

    for item in (feed.get("news") or [])[:6]:
        if not isinstance(item, dict):
            continue
        for link in (item.get("links") or [])[:2]:
            if isinstance(link, dict) and link.get("normalizedtitle"):
                candidates.append((str(link["normalizedtitle"]).strip(), "In The News"))

    for item in (feed.get("onthisday") or [])[:6]:
        if not isinstance(item, dict):
            continue
        for page in (item.get("pages") or [])[:1]:
            if isinstance(page, dict) and page.get("normalizedtitle"):
                candidates.append((str(page["normalizedtitle"]).strip(), "On This Day"))

    seen: set[str] = set()
    out: List[Dict[str, Any]] = []
    pub_str = ref_date.isoformat()
    for title, label in candidates:
        if len(out) >= max_articles:
            break
        key = title.lower()
        if not title or key in seen:
            continue
        seen.add(key)
        art = _fetch_single_wiki_extract(title, label, pub_str, max_words=5_000)
        if art is not None:
            out.append(art)
    return out


def build_sample_daily_deep_reads(ref_date: dt.date) -> List[Dict[str, Any]]:
    body_para = (
        "Astronomers, archivists, and marine cartographers collaborated for decades to turn raw field logs into "
        "coherent long-form records accessible to everyday readers. Each annual survey documented shifting currents, "
        "celestial transit timings, harbor soundings, and architectural repairs across coastal towns while preserving "
        "clear prose suited for deep reading and careful vocabulary study."
    )
    full_body = "\n\n".join(f"Section {i + 1}: {body_para}" for i in range(12))
    wc = cdn_base.count_words(full_body)
    items: List[Dict[str, Any]] = []
    for idx, label in enumerate(("Featured Article", "In The News", "On This Day")):
        d = (ref_date - dt.timedelta(days=idx)).isoformat()
        items.append({
            "id": f"deep_sample_{idx}_{d.replace('-', '')}",
            "title": f"Sample {label} — {d}",
            "subtitle": f"{label} · {d}",
            "sourceName": label,
            "publishedDate": d,
            "theme": "MIXED",
            "wordCount": wc,
            "body": full_body,
            "sourceUrl": f"https://en.wikipedia.org/wiki/Sample_Deep_Read_{idx}",
        })
    return items


def fetch_daily_encyclopedia_articles(
    ref_date: dt.date,
    target_words: int = DAILY_ENCYCLOPEDIA_TARGET_WORDS,
    max_articles: int = 10,
) -> List[Dict[str, Any]]:
    """
    Builds a zero-news evergreen encyclopedic Daily Challenge set for `ref_date`.
    Combines today's Wikipedia Featured Article (`tfa` only — never `news`) with
    rotated articles from `KNOWLEDGE_TOPICS[ref_date.toordinal() % len(KNOWLEDGE_TOPICS)]`
    until reaching `target_words` or `max_articles`.
    """
    pub_str = ref_date.isoformat()
    topic = KNOWLEDGE_TOPICS[ref_date.toordinal() % len(KNOWLEDGE_TOPICS)]
    topic_title = str(topic.get("title") or "Encyclopedia").strip()
    topic_theme = str(topic.get("theme") or "MIXED").strip()
    keywords = list(topic.get("keywords") or [])

    collected: List[Dict[str, Any]] = []
    seen_titles: set[str] = set()
    total_words = 0

    # 1. Try Wikipedia Featured Article only for today or past dates (ignores `news` and skips future dates)
    if ref_date <= dt.datetime.now(dt.timezone.utc).date():
        tfa_feed_url = (
            f"https://en.wikipedia.org/api/rest_v1/feed/featured/"
            f"{ref_date.year:04d}/{ref_date.month:02d}/{ref_date.day:02d}"
        )
        raw_tfa = http_get_text(tfa_feed_url, timeout=18, retries=1)
        if raw_tfa:
            try:
                tfa = (json.loads(raw_tfa) or {}).get("tfa")
                if isinstance(tfa, dict) and tfa.get("normalizedtitle"):
                    tfa_title = str(tfa["normalizedtitle"]).strip()
                    tfa_art = _fetch_single_wiki_extract(
                        tfa_title,
                        "Encyclopedia · Featured",
                        pub_str,
                        max_words=5_000,
                    )
                    if tfa_art is not None:
                        tfa_art["id"] = f"daily_enc_{pub_str.replace('-', '')}_{tfa_art['id']}"
                        tfa_art["theme"] = "MIXED"
                        collected.append(tfa_art)
                        seen_titles.add(tfa_art["title"].lower().strip())
                        total_words += int(tfa_art.get("wordCount") or 0)
            except Exception:
                pass

    # 2. Fill remaining words with rotated evergreen encyclopedic articles from today's topic
    base_offset = ((ref_date.toordinal() // max(1, len(KNOWLEDGE_TOPICS))) * 3) % 15
    for kw in keywords:
        if total_words >= target_words or len(collected) >= max_articles:
            break
        candidates = fetch_wikipedia_topic_articles(
            query=kw,
            host="en.wikipedia.org",
            theme=topic_theme,
            source_name=f"Encyclopedia · {topic_title}",
            ref_date=pub_str,
            limit=8,
            min_words=450,
            max_words=4_500,
            offset=base_offset,
        )
        for art in candidates:
            title_key = str(art.get("title") or "").lower().strip()
            if not title_key or title_key in seen_titles:
                continue
            seen_titles.add(title_key)
            aid = hashlib.sha1(f"daily_enc:{pub_str}:{title_key}".encode("utf-8")).hexdigest()[:12]
            item = dict(art)
            item["id"] = f"daily_enc_{aid}"
            item["subtitle"] = f"{topic_title} · {pub_str}"
            item["sourceName"] = f"Encyclopedia · {topic_title}"
            item["publishedDate"] = pub_str
            item["theme"] = topic_theme
            collected.append(item)
            total_words += int(item.get("wordCount") or 0)
            if total_words >= target_words or len(collected) >= max_articles:
                break
        time.sleep(0.15)

    return collected


def build_sample_daily_encyclopedia(ref_date: dt.date) -> List[Dict[str, Any]]:
    """Builds deterministic offline evergreen encyclopedic Daily Challenge entries covering UTC-12..UTC+14."""
    items: List[Dict[str, Any]] = []
    for day_offset in range(-2, 3):
        d = ref_date + dt.timedelta(days=day_offset)
        d_str = d.isoformat()
        topic = KNOWLEDGE_TOPICS[d.toordinal() % len(KNOWLEDGE_TOPICS)]
        topic_title = str(topic.get("title") or "Encyclopedia").strip()
        topic_theme = str(topic.get("theme") or "MIXED").strip()
        keywords = list(topic.get("keywords") or ["science"])
        for kw_idx in range(min(3, len(keywords))):
            kw = keywords[kw_idx]
            paragraphs = [
                (
                    f"Natural historians and scholars studying {topic_title.lower()} trace how {kw} evolved from "
                    "patient field observation into structured archival inquiry. Across botanical collections, "
                    "celestial atlases, geological surveys, and comparative libraries, clear documentation helped "
                    "generations test hypotheses, preserve precise terminology, and share verified discoveries "
                    "without relying on ephemeral headlines."
                )
                for _ in range(10)
            ]
            body = "\n\n".join(
                f"Chapter {p_i + 1} ({kw.title()}): {p}"
                for p_i, p in enumerate(paragraphs)
            )
            wc = cdn_base.count_words(body)
            items.append({
                "id": f"daily_enc_sample_{d_str.replace('-', '')}_{kw_idx}",
                "title": f"{topic_title}: {kw.title()}",
                "subtitle": f"{topic_title} · {d_str}",
                "sourceName": f"Encyclopedia · {topic_title}",
                "publishedDate": d_str,
                "theme": topic_theme,
                "wordCount": wc,
                "body": body,
                "sourceUrl": f"https://en.wikipedia.org/wiki/{urllib.parse.quote(kw.replace(' ', '_'))}",
            })
    return items


def build_daily_encyclopedia_pack(
    out_dir: Path,
    ref_date: dt.date,
    retention_days: int,
    updated_at_utc: str,
    sample_mode: bool,
    existing_daily_descriptors: Optional[Sequence[Dict[str, Any]]] = None,
) -> List[Dict[str, Any]]:
    existing_by_id: Dict[str, Dict[str, Any]] = {}
    for desc in existing_daily_descriptors or ():
        if isinstance(desc, dict) and desc.get("id"):
            existing_by_id[str(desc["id"])] = desc

    pack_path = out_dir / DAILY_ENCYCLOPEDIA_REL_PATH
    existing_articles = read_existing_feed_articles(pack_path)
    existing_dates = {
        str(a.get("publishedDate") or "").strip()
        for a in existing_articles
        if isinstance(a, dict)
    }

    if sample_mode:
        fresh_articles = build_sample_daily_encyclopedia(ref_date)
    else:
        # Pre-publish today + next 2 days so every timezone (UTC-12 to UTC+14) has its
        # own challenge ready right at 00:00 local midnight.
        fresh_articles = []
        for ahead in (0, 1, 2):
            target_date = ref_date + dt.timedelta(days=ahead)
            target_str = target_date.isoformat()
            if ahead > 0 and target_str in existing_dates:
                continue
            fresh_articles.extend(fetch_daily_encyclopedia_articles(target_date))

    merged = prune_articles_by_retention(
        articles=list(fresh_articles) + list(existing_articles),
        reference_date=ref_date,
        retention_days=retention_days,
    )[:120]

    descriptors: List[Dict[str, Any]] = []
    if merged:
        desc = write_feed_pack_with_cap(
            out_dir=out_dir,
            pack_id=DAILY_ENCYCLOPEDIA_PACK_ID,
            category_id=DAILY_ENCYCLOPEDIA_PACK_ID,
            rel_path=DAILY_ENCYCLOPEDIA_REL_PATH,
            articles=merged,
            updated_at_utc=updated_at_utc,
            retention_days=retention_days,
            max_compressed_bytes=DAILY_ENCYCLOPEDIA_MAX_BYTES,
        )
        descriptors.append(desc)
    elif DAILY_ENCYCLOPEDIA_PACK_ID in existing_by_id and not pack_path.is_file():
        descriptors.append(existing_by_id[DAILY_ENCYCLOPEDIA_PACK_ID])

    return descriptors


def merge_topic_articles(
    existing: Sequence[Dict[str, Any]],
    fresh: Sequence[Dict[str, Any]],
    max_articles: int = DEFAULT_PER_TOPIC,
) -> Tuple[List[Dict[str, Any]], int]:
    """Append unique new evergreen topic articles without overwriting existing subtopics."""
    safe_cap = max(1, int(max_articles))
    merged: List[Dict[str, Any]] = []
    seen_ids: set[str] = set()
    seen_titles: set[str] = set()

    for art in existing:
        if not isinstance(art, dict):
            continue
        aid = str(art.get("id") or "").strip()
        title_key = str(art.get("title") or "").lower().strip()
        if not title_key or title_key in seen_titles or (aid and aid in seen_ids):
            continue
        if aid:
            seen_ids.add(aid)
        seen_titles.add(title_key)
        merged.append(art)
        if len(merged) >= safe_cap:
            return merged, 0

    added = 0
    for art in fresh:
        if not isinstance(art, dict):
            continue
        aid = str(art.get("id") or "").strip()
        title_key = str(art.get("title") or "").lower().strip()
        if not title_key or title_key in seen_titles or (aid and aid in seen_ids):
            continue
        if aid:
            seen_ids.add(aid)
        seen_titles.add(title_key)
        merged.append(art)
        added += 1
        if len(merged) >= safe_cap:
            break

    return merged, added


def build_topic_packs(
    out_dir: Path,
    ref_date: dt.date,
    per_topic: int,
    updated_at_utc: str,
    sample_mode: bool,
    checkpoint_path: Optional[Path] = None,
    max_add_per_topic: int = DEFAULT_MAX_ADD_PER_TOPIC,
    existing_descriptors: Optional[Sequence[Dict[str, Any]]] = None,
) -> List[Dict[str, Any]]:
    completed_by_id: Dict[str, Dict[str, Any]] = {}
    if checkpoint_path and checkpoint_path.is_file():
        try:
            ck = json.loads(checkpoint_path.read_text(encoding="utf-8"))
            if isinstance(ck, dict) and isinstance(ck.get("descriptors"), dict):
                completed_by_id = dict(ck["descriptors"])
        except Exception:
            completed_by_id = {}

    existing_desc_by_id: Dict[str, Dict[str, Any]] = {}
    for desc in existing_descriptors or ():
        if isinstance(desc, dict) and desc.get("id"):
            existing_desc_by_id[str(desc["id"])] = desc

    ref_str = ref_date.isoformat()
    safe_cap = max(1, int(per_topic))
    safe_max_add = max(1, int(max_add_per_topic))
    descriptors: List[Dict[str, Any]] = []

    for topic in KNOWLEDGE_TOPICS:
        tid = topic["id"]
        pack_id = f"topic_{tid}"
        rel_path = f"topics/{pack_id}.json.gz"
        pack_file = out_dir / rel_path

        if tid in completed_by_id and pack_file.is_file():
            descriptors.append(completed_by_id[tid])
            continue

        existing_articles = read_existing_feed_articles(pack_file) if pack_file.is_file() else []
        if len(existing_articles) >= safe_cap:
            if pack_id in existing_desc_by_id:
                descriptors.append(existing_desc_by_id[pack_id])
            else:
                desc = write_feed_pack_with_cap(
                    out_dir=out_dir,
                    pack_id=pack_id,
                    category_id=tid,
                    rel_path=rel_path,
                    articles=existing_articles[:safe_cap],
                    updated_at_utc=updated_at_utc,
                    retention_days=3650,
                    max_compressed_bytes=TOPIC_PACK_MAX_BYTES,
                )
                descriptors.append(desc)
            continue

        remaining_slots = safe_cap - len(existing_articles)
        target_add = min(remaining_slots, safe_max_add)

        if sample_mode:
            fresh_articles = build_sample_topic_articles(topic, ref_date, count=min(3, max(1, target_add)))
            articles, added_count = merge_topic_articles(existing_articles, fresh_articles, max_articles=safe_cap)
        else:
            collected: List[Dict[str, Any]] = []
            existing_titles = {str(a.get("title") or "").lower().strip() for a in existing_articles if isinstance(a, dict)}
            seen_new_titles: set[str] = set()
            theme = topic["theme"]
            bias = topic["bias"]
            keywords = list(topic["keywords"])
            week_num = ref_date.isocalendar().week
            base_wiki_offset = (len(existing_articles) // max(1, len(keywords))) * 4 + (week_num % 4) * 5
            base_oa_page = 1 + (len(existing_articles) // 10) % 6

            for kw_idx, kw in enumerate(keywords):
                if len(collected) >= target_add:
                    break
                kw_offset = base_wiki_offset if kw_idx % 2 == 0 else max(0, (len(existing_articles) // max(1, len(keywords))) * 2)
                candidates: List[Dict[str, Any]] = []
                if bias == "LITERATURE":
                    candidates.extend(fetch_gutendex_articles(kw, theme, ref_str, limit=2))
                    candidates.extend(fetch_wikipedia_topic_articles(kw, "en.wikisource.org", theme, "Wikisource", ref_str, limit=6, offset=kw_offset))
                elif bias == "RESEARCH":
                    candidates.extend(fetch_wikipedia_topic_articles(kw, "en.wikipedia.org", theme, "Wikipedia", ref_str, limit=8, offset=kw_offset))
                    candidates.extend(fetch_openalex_articles(kw, theme, ref_str, limit=5, page=base_oa_page))
                else:
                    candidates.extend(fetch_wikipedia_topic_articles(kw, "en.wikipedia.org", theme, "Wikipedia", ref_str, limit=8, offset=kw_offset))
                    candidates.extend(fetch_wikipedia_topic_articles(kw, "simple.wikipedia.org", theme, "Simple Wikipedia", ref_str, limit=4, offset=kw_offset))

                for art in candidates:
                    key = str(art.get("title") or "").lower().strip()
                    if not key or key in existing_titles or key in seen_new_titles:
                        continue
                    seen_new_titles.add(key)
                    collected.append(art)
                    if len(collected) >= target_add:
                        break
                time.sleep(0.15)

            articles, added_count = merge_topic_articles(existing_articles, collected, max_articles=safe_cap)

        if added_count == 0 and existing_articles and pack_id in existing_desc_by_id:
            descriptors.append(existing_desc_by_id[pack_id])
            continue

        if articles:
            desc = write_feed_pack_with_cap(
                out_dir=out_dir,
                pack_id=pack_id,
                category_id=tid,
                rel_path=rel_path,
                articles=articles,
                updated_at_utc=updated_at_utc,
                retention_days=3650,
                max_compressed_bytes=TOPIC_PACK_MAX_BYTES,
            )
            descriptors.append(desc)
            completed_by_id[tid] = desc
            if checkpoint_path:
                checkpoint_path.parent.mkdir(parents=True, exist_ok=True)
                checkpoint_path.write_text(
                    json.dumps({"updatedAtUtc": updated_at_utc, "descriptors": completed_by_id}, indent=2),
                    encoding="utf-8",
                )
        elif pack_id in existing_desc_by_id and not pack_file.is_file():
            descriptors.append(existing_desc_by_id[pack_id])

    return descriptors


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Build WordHunt news/, topics/, and daily/ CDN packs safely.")
    parser.add_argument("--build-news", action="store_true", help="Build rolling news/*.json.gz & daily_edition.json.gz")
    parser.add_argument("--build-topics", action="store_true", help="Build topics/topic_<id>.json.gz packs")
    parser.add_argument("--build-daily", action="store_true", help="Build evergreen daily/daily_encyclopedia.json.gz pack")
    parser.add_argument("--sample", action="store_true", help="Generate offline sample news, topics & daily packs without network")
    parser.add_argument("--days", type=int, default=DEFAULT_RETENTION_DAYS, help="Rolling retention window in days (default: 15)")
    parser.add_argument("--per-topic", type=int, default=DEFAULT_PER_TOPIC, help="Max evergreen articles per topic pack (default: 150)")
    parser.add_argument("--max-add-per-topic", type=int, default=DEFAULT_MAX_ADD_PER_TOPIC, help="Max new articles to append per topic per run (default: 25)")
    parser.add_argument("--checkpoint", help="Optional JSON checkpoint file for resumable --build-topics runs")
    parser.add_argument("--reference-date", help="Override reference UTC date (YYYY-MM-DD) for deterministic pruning/testing")
    parser.add_argument("--preserve-manifest", help="Existing manifest.json path whose untouched sections are preserved")
    parser.add_argument("--out", default="./dist_cdn", help="Output CDN root directory (default: ./dist_cdn)")
    parser.add_argument(
        "--content-version",
        default=dt.datetime.now(dt.timezone.utc).strftime("%Y.%m.%d.1"),
        help="Manifest contentVersion string",
    )
    args = parser.parse_args(argv)

    if not args.sample and not args.build_news and not args.build_topics and not args.build_daily:
        parser.error("Specify --sample, --build-news, --build-topics, and/or --build-daily.")

    # When --sample is passed alone, build sample news, topics, and daily encyclopedia packs
    standalone_sample = args.sample and not args.build_news and not args.build_topics and not args.build_daily
    do_news = args.build_news or standalone_sample
    do_topics = args.build_topics or standalone_sample
    do_daily = args.build_daily or standalone_sample

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    ref_date = (
        parse_date_yyyy_mm_dd(args.reference_date, dt.datetime.now(dt.timezone.utc).date())
        if args.reference_date
        else dt.datetime.now(dt.timezone.utc).date()
    )
    updated_at_utc = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    preserved_manifest: Optional[Dict[str, Any]] = None
    if args.preserve_manifest:
        pm_path = Path(args.preserve_manifest)
        if pm_path.is_file():
            preserved_manifest = json.loads(pm_path.read_text(encoding="utf-8"))

    news_descriptors: Optional[List[Dict[str, Any]]] = None
    news_updated_str: Optional[str] = None
    retention_days_val: Optional[int] = None

    if do_news:
        news_descriptors = build_news_packs(
            out_dir=out_dir,
            ref_date=ref_date,
            retention_days=args.days,
            updated_at_utc=updated_at_utc,
            sample_mode=args.sample,
            existing_news_descriptors=preserved_manifest.get("newsPacks") if preserved_manifest else None,
        )
        news_updated_str = updated_at_utc
        retention_days_val = args.days

    topic_descriptors: Optional[List[Dict[str, Any]]] = None
    if do_topics:
        ck_path = Path(args.checkpoint) if args.checkpoint else None
        topic_descriptors = build_topic_packs(
            out_dir=out_dir,
            ref_date=ref_date,
            per_topic=args.per_topic,
            updated_at_utc=updated_at_utc,
            sample_mode=args.sample,
            checkpoint_path=ck_path,
            max_add_per_topic=args.max_add_per_topic,
            existing_descriptors=preserved_manifest.get("topicPacks") if preserved_manifest else None,
        )

    daily_descriptors: Optional[List[Dict[str, Any]]] = None
    if do_daily:
        daily_descriptors = build_daily_encyclopedia_pack(
            out_dir=out_dir,
            ref_date=ref_date,
            retention_days=args.days,
            updated_at_utc=updated_at_utc,
            sample_mode=args.sample,
            existing_daily_descriptors=preserved_manifest.get("dailyPacks") if preserved_manifest else None,
        )

    manifest = cdn_base.merge_preserved_manifest(
        content_version=args.content_version,
        preserved_manifest=preserved_manifest,
        news_packs=news_descriptors,
        topic_packs=topic_descriptors,
        daily_packs=daily_descriptors,
        news_updated_at_utc=news_updated_str,
        news_retention_days=retention_days_val,
    )
    (out_dir / "manifest.json").write_bytes(
        (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    )
    cdn_base.validate_output_directory(out_dir)

    print(
        f"[ok] Synced feed packs in {out_dir}: "
        f"newsPacks={len(manifest['newsPacks'])}, topicPacks={len(manifest['topicPacks'])}, "
        f"dailyPacks={len(manifest['dailyPacks'])}, "
        f"dictPacks={len(manifest['dictionaryPacks'])}, levelBatches={len(manifest['levelBatches'])}."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
