#!/usr/bin/env python3
"""
Automated Topic-Anchored Wikipedia Harvester for WordHunt Batches 1..100
========================================================================

Replaces blind manual 100-title JSON guessing with fast, live Wikipedia
Category + Search harvesting (supporting Simple English Wikipedia first for
Tier 1 readability and iconic `mustHaveTitles` priority) backed by the exact
same strict Quality Gate as `curated_levels.py`:

  1. Phase 1 (fast metadata discovery): fetches 300-600 candidate titles +
     live article byte-lengths / word counts via MediaWiki `categorymembers`
     and `list=search` APIs (50 items per request).
  2. Strict pre-filter: rejects `List of`, `Outline of`, `Index of`,
     `Timeline of`, `Glossary of`, disambiguations, stubs, year pages, and
     anything already used in earlier batches.
  3. Phase 2 (parallel fetch + prose Quality Gate): cleans prose, verifies
     alpha ratio, symbol/formula density, sentence count, and body hash.
  4. Same-topic stitching (only for long Tier 4-5 targets or rare short
     pools): combines distinct passing articles from the EXACT SAME batch
     category pool to match the fixed 1,000 -> 20,000 word curve. ZERO
     random Project Gutenberg fallback!
  5. 2D reading maturity sort: orders the final 100 levels so slot 1 is the
     smoothest read and slot 100 is the richest read.
"""

from __future__ import annotations

import concurrent.futures
import re
import time
import urllib.parse
from pathlib import Path
from typing import Any, Callable, Dict, List, Optional, Sequence, Set, Tuple

import build_cdn_packs as cdn_base
import curated_levels

WIKI_HOST = "en.wikipedia.org"

BAD_TITLE_PREFIX_RE = re.compile(
    r"^(?:list of|lists of|index of|outline of|timeline of|glossary of|bibliography of|"
    r"portal:|category:|template:|wikipedia:|file:|help:|draft:|module:|book:|"
    r"comparison of|table of|summary of|draft of|chronology of)\b",
    re.IGNORECASE,
)
BAD_TITLE_SUBSTR_RE = re.compile(
    r"(?:\(disambiguation\)|\(list\)|\bseason\b|\bchampionships\s+\d{4}\b|\b\d{4}\s+in\b|"
    r"\bat the \d{4}\s+(?:summer|winter)\s+olympics\b|\bairlines\s+flight\s+\d+\b|\bflight\s+\d{2,4}\b|"
    r"\bnew year honours\b|\bbirthday honours\b|\bhonours list\b)",
    re.IGNORECASE,
)
MEDIA_PAREN_RE = re.compile(
    r"\((?:[^)]*\b(?:film|movie|tv series|television series|tv show|television|miniseries|animated series|"
    r"sitcom|soap opera|song|album|single|ep|soundtrack|band|musician|singer|rapper|composer|actor|actress|"
    r"wrestler|footballer|opera|musical|play|novel|book|short story|poem|video game|board game|card game|"
    r"role-playing game|comics?|manga|anime|episode|character|doctor who|middle-earth|star wars|marvel|"
    r"dc comics|franchise|company|corporation|brand|record label|magazine|newspaper|radio station|tv channel|"
    r"website|software|app|classification|sports club|club|high school|school|university|college|conf)\b[^)]*)\)$",
    re.IGNORECASE,
)
CORP_NOISE_RE = re.compile(
    r"(?:\b(?:inc\.|ltd\.|corp\.|llc\b|corporation\b|recording company\b|group limited\b|holdings\b|broadcasting\b|"
    r"television networks?\b|high school\b|intercollegiate conference\b|athletic conference\b|video game\b))(?=\s|$|[),:])",
    re.IGNORECASE,
)
WAR_BATTLE_PREFIX_RE = re.compile(
    r"^(?:battle of|siege of|wars of|war of|treaty of|massacre of|bombing of|shooting of|murder of|assassination of)\s+",
    re.IGNORECASE,
)
YEAR_ONLY_RE = re.compile(r"^\d{3,4}s?(?:\s+(?:BC|AD|BCE|CE))?$", re.IGNORECASE)
DISAMBIG_RE = re.compile(r"\b(?:may refer to|can refer to|commonly refers to)\s*:", re.IGNORECASE)

# Batches where media/corporate/history titles are legitimately part of the topic
_MEDIA_ALLOWED_BATCHES: Set[int] = {21, 22, 27, 28, 35, 36, 87, 88}
_CORP_ALLOWED_BATCHES: Set[int] = {35, 36, 70, 71, 74}
_WAR_ALLOWED_BATCHES: Set[int] = {60, 61, 62, 63, 64, 65, 66, 67}

# Kid-safety blocklist for Tier 1 (Batches 1..20)
_TIER1_SENSITIVE_RE = re.compile(
    r"\b(?:genital mutilation|sexual abuse|sexual assault|rape|torture|suicide|homicide|murder|"
    r"massacre|genocide|slavery|slave power|slave trade|abortion|terrorism|terrorist|pornography|"
    r"prostitution|drug trafficking|assault rifle|submachine gun|machine gun|battle rifle|"
    r"nuclear weapon|execution|beheading|lynching|pedophil|incest|holocaust)\b",
    re.IGNORECASE,
)

# Off-topic lead descriptions that disqualify an article from Tier 1 (1..20)
_TIER1_OFFTOPIC_LEAD_RE = re.compile(
    r"\b(?:is an? (?:19|20)\d{2}\s+(?:\w+\s+){0,4}(?:film|movie|novel|video game|song|album|book|opera|musical|play|television|tv)|"
    r"is an? (?:\w+\s+){0,3}(?:television series|tv series|animated series|sitcom|reality television|rock band|pop band|hip hop group|"
    r"video game|action-adventure game|first-person shooter|role-playing game|rhythm game|fictional character|"
    r"multinational technology company|automotive company|car manufacturer|company|corporation|portable media player|"
    r"record label|recording company|comic book|manga series|anime series|athletic conference|intercollegiate|public research university|"
    r"high school|sports club|athletics program|college football|airline flight|scheduled passenger flight|weapon|battle rifle|assault rifle|"
    r"military conflict|naval battle|armed conflict)|"
    r"was an? (?:\w+\s+){0,4}(?:film|movie|television series|tv series|rock band|fictional character|canadian athlete|english king|"
    r"king of england|queen of england|monarch|roman emperor|politician|prime minister|president|dictator|actor|actress|singer|rapper|"
    r"songwriter|musician|wrestler|serial killer|general|commander|scheduled passenger flight|naval battle|military operation))\b",
    re.IGNORECASE,
)

# Positive domain lead cues for homonym-heavy Tier 1 batches
_TIER1_DOMAIN_LEAD_PATTERNS: Dict[int, re.Pattern[str]] = {
    1: re.compile(r"\b(?:species|mammal|animal|vertebrate|carnivore|herbivore|omnivore|amphibian|reptile|marsupial|primate|rodent|feline|canine|predator|wildlife|domesticated|genus|fauna|zoo|pet)\b", re.IGNORECASE),
    2: re.compile(r"\b(?:bird|avian|species of bird|passerine|raptor|waterfowl|plumage|wingspan|feathers?|flightless|ornitholog|parrot|eagle|hawk|owl|penguin|duck|swan|goose|songbird|seabird)\b", re.IGNORECASE),
    3: re.compile(r"\b(?:insect|arthropod|beetle|butterfly|moth|ant|bee|wasp|hornet|dragonfly|damselfly|grasshopper|cricket|locust|cicada|mosquito|larva|pollinator|entomolog|colony|hexapod)\b", re.IGNORECASE),
    4: re.compile(r"\b(?:marine|oceanic|aquatic|pelagic|species|fish|shark|whale|dolphin|cetacean|coral|reef|octopus|squid|cephalopod|crustacean|crab|lobster|shrimp|jellyfish|starfish|mollus[ck]|sea turtle|seal|walrus|kelp|sea)\b", re.IGNORECASE),
    5: re.compile(r"\b(?:tree|woody plant|conifer|deciduous|evergreen|shrub|bark|canopy|timber|forestry|oak|pine|maple|palm|birch|spruce|cedar|willow|redwood|sequoia|eucalyptus|bamboo|genus)\b", re.IGNORECASE),
    6: re.compile(r"\b(?:flower|flowering plant|blossom|petal|ornamental plant|perennial|annual plant|bulb|herbaceous|orchid|rose|lily|tulip|daisy|sunflower|iris|lotus|pollinat|botan|garden plant)\b", re.IGNORECASE),
    7: re.compile(r"\b(?:fruit|vegetable|edible|cultivar|berry|citrus|legume|tuber|root vegetable|leafy|melon|gourd|banana|apple|mango|orange|tomato|potato|carrot|onion|garlic|spinach|broccoli|cabbage|lettuce|cucumber|pea|bean|lentil|harvest|vitamin)\b", re.IGNORECASE),
    8: re.compile(r"\b(?:garden|gardening|horticultur|botanical|landscape|arboretum|bonsai|flowerbed|orchard|greenhouse|soil|compost|lawn|park|planter|shrub)\b", re.IGNORECASE),
    9: re.compile(r"\b(?:forest|rainforest|woodland|jungle|taiga|savanna|canopy|biodiversity|national forest|old-growth|deforestation|ecosystem|trees|timber|biome)\b", re.IGNORECASE),
    10: re.compile(r"\b(?:mountain|peak|summit|elevation|range|alps|himalaya|andes|volcanic|alpine|ridge|slope|glacier|terrain|metres|meters|feet above sea level)\b", re.IGNORECASE),
    11: re.compile(r"\b(?:river|tributary|drainage basin|watershed|estuary|delta|waterway|stream|flows|flowing|bank|confluence|hydropower|channel)\b", re.IGNORECASE),
    12: re.compile(r"\b(?:lake|freshwater|saltwater lake|reservoir|lagoon|basin|shoreline|surface area|depth|watershed|tributary|glacial lake|crater lake|inland)\b", re.IGNORECASE),
    13: re.compile(r"\b(?:ocean|sea|marine|current|tide|salinity|trench|abyssal|continental shelf|arctic|pacific|atlantic|indian ocean|southern ocean|gulf|strait|reef|sea ice)\b", re.IGNORECASE),
    14: re.compile(r"\b(?:island|archipelago|islet|atoll|coastline|surrounded by water|off the coast|volcanic island|coral island|isle|peninsula)\b", re.IGNORECASE),
    15: re.compile(r"\b(?:desert|arid|semi-arid|dunes?|sand|sahara|gobi|oasis|precipitation|rainfall|dry region|steppe|scrub|xerophyte|cactus)\b", re.IGNORECASE),
    16: re.compile(r"\b(?:volcano|volcanic|eruption|lava|magma|crater|caldera|pyroclastic|ash|stratovolcano|shield volcano|geyser|tectonic|seismic|geotherm)\b", re.IGNORECASE),
    17: re.compile(r"\b(?:weather|meteorolog|atmosphere|atmospheric|cloud|rain|rainfall|snow|wind|storm|thunderstorm|lightning|fog|humidity|temperature|front|pressure|forecast|precipitation|monsoon|breeze)\b", re.IGNORECASE),
    18: re.compile(r"\b(?:natural disaster|earthquake|tsunami|hurricane|typhoon|cyclone|tornado|flood|wildfire|drought|landslide|avalanche|blizzard|heat wave|eruption|famine|storm|tropical storm|magnitude)\b", re.IGNORECASE),
    19: re.compile(r"\b(?:hand tool|power tool|cutting tool|measuring tool|tool used|fastener|implement|utensil|hardware|workshop|carpentry|woodworking|wrench|hammer|screwdriver|pliers|chisel|saw|drill|scissors|ruler|tape measure|knife|broom|shovel|rake|axe|ladder|clamp|lever|plane)\b", re.IGNORECASE),
    20: re.compile(r"\b(?:sport|team sport|individual sport|olympic|athletic|track and field|martial art|racket|bat-and-ball|players|team|scoring|rules|ball|swimming|running|jumping|cycling|boxing|tennis|cricket|football|basketball|baseball|volleyball|hockey|golf|badminton|chess)\b", re.IGNORECASE),
}

# Subcategory exclusion keywords so BFS expansion stays clean across all 100 batches
SUBCAT_EXCLUDE_SUBSTRINGS: Tuple[str, ...] = (
    "by country", "by year", "by century", "by decade", "by city", "by state",
    "by region", "by continent", "lists of", "stubs", "templates", "wikipedia",
    "organizations", "people", "associations", "federations", "films", "movies",
    "video games", "songs", "albums", "singles", "novels", "books", "comics",
    "manga", "anime", "television", "fictional", "characters", "in popular culture",
    "companies", "corporations", "brands", "teams", "clubs", "conferences",
    "seasons", "championships", "tournaments", "battles", "wars", "awards",
    "competitions", "venues", "stadiums", "high schools", "universities",
    "colleges", "diseases", "pests", "terminology", "occupations", "museums",
)

# Per-batch allowances so non-Tier-1 topics never prune their own subcategories
_SUBCAT_ALLOW_BY_BATCH: Dict[int, Set[str]] = {
    21: {"books", "novels"},
    22: {"songs", "albums", "singles"},
    27: {"films", "movies", "awards"},
    28: {"comics", "manga", "anime", "television", "characters", "fictional", "films"},
    32: {"people"},
    33: {"people"},
    34: {"people"},
    35: {"television", "books", "organizations"},
    36: {"companies", "corporations", "brands", "organizations", "television"},
    37: {"books", "organizations"},
    38: {"museums"},
    47: {"universities", "colleges", "high schools", "organizations"},
    56: {"diseases"},
    60: {"battles", "wars", "people"},
    61: {"battles", "wars", "people"},
    62: {"battles", "wars", "people"},
    63: {"battles", "wars", "people"},
    64: {"battles", "wars", "people"},
    65: {"battles", "wars", "companies", "organizations"},
    66: {"battles", "wars", "organizations", "people"},
    67: {"battles", "wars", "people"},
    68: {"organizations", "people"},
    70: {"companies", "corporations", "organizations", "brands"},
    71: {"companies", "corporations", "organizations"},
    74: {"companies", "corporations", "organizations"},
    87: {"books", "novels"},
    88: {"books"},
    89: {"fictional", "characters"},
    90: {"books", "people", "organizations"},
    91: {"people", "books"},
    93: {"diseases"},
}


def subcat_exclude_for_batch(batch_num: Optional[int]) -> Tuple[str, ...]:
    """Return subcategory exclusion substrings tailored for `batch_num`."""
    if batch_num is None:
        return SUBCAT_EXCLUDE_SUBSTRINGS
    allowed = _SUBCAT_ALLOW_BY_BATCH.get(batch_num)
    if not allowed:
        return SUBCAT_EXCLUDE_SUBSTRINGS
    return tuple(s for s in SUBCAT_EXCLUDE_SUBSTRINGS if s not in allowed)


def is_junk_wiki_title(title: str, batch_num: Optional[int] = None) -> bool:
    t = (title or "").strip()
    if not t or len(t) < 2 or len(t) > 100:
        return True
    if BAD_TITLE_PREFIX_RE.search(t):
        return True
    if BAD_TITLE_SUBSTR_RE.search(t):
        return True
    if YEAR_ONLY_RE.match(t):
        return True
    # Drop pure season/tournament-year titles like "2018 FIFA World Cup" or "1994 NBA Finals"
    if re.match(r"^(?:19|20)\d{2}[–\-]\d{2,4}\s+", t):
        return True
    if re.match(r"^(?:19|20)\d{2}\s+.{0,40}(?:tour|season|cup|games|election|olympics|championship|series|award|open|grand prix|eruption)$", t, re.IGNORECASE):
        return True
    if batch_num is not None and 1 <= batch_num <= 20:
        if re.match(r"^(?:18|19|20)\d{2}\s+(?!met(?:re|er)s\b)", t, re.IGNORECASE):
            return True
    if batch_num not in _MEDIA_ALLOWED_BATCHES and MEDIA_PAREN_RE.search(t):
        return True
    if batch_num not in _CORP_ALLOWED_BATCHES and CORP_NOISE_RE.search(t):
        return True
    if batch_num not in _WAR_ALLOWED_BATCHES and WAR_BATTLE_PREFIX_RE.search(t):
        return True
    if batch_num == 20 and re.search(r"\b(?:conference|gryphons|vikings|hokies|monarchs|hurricanes|jaspers|tigers)\b", t, re.IGNORECASE):
        return True
    return False


def is_off_topic_for_batch(title: str, lead_text: str, batch_num: Optional[int]) -> Tuple[bool, str]:
    """
    Secondary safety net catching homonyms, adult/sensitive topics, and media/
    biography/corporate leaks inside Tier 1 (Batches 1..20) kid-friendly packs.
    Returns `(is_off_topic, reason_tag)`.
    """
    if batch_num is None or not (1 <= batch_num <= 20):
        return False, ""
    head = f"{title or ''}\n{(lead_text or '')[:900]}"
    if _TIER1_SENSITIVE_RE.search(head):
        return True, "SENSITIVE_TIER1"
    if _TIER1_OFFTOPIC_LEAD_RE.search((lead_text or "")[:700]):
        return True, "OFFTOPIC_LEAD"
    pos_re = _TIER1_DOMAIN_LEAD_PATTERNS.get(batch_num)
    if pos_re is not None and not pos_re.search((lead_text or "")[:1200]):
        return True, "OFFTOPIC_DOMAIN"
    return False, ""


_WORD_TOKEN_RE = re.compile(r"[A-Za-z]+")
_SENT_SPLIT_RE = re.compile(r"[.!?]+(?:\s+|$)")


def compute_kid_readability_score(text: str, freq_ranks: Optional[Dict[str, int]] = None) -> float:
    """
    Estimate how accessible & kid-friendly a passage is on a `0.0..100.0` scale
    (higher = easier, clearer everyday English prose).

    Uses `word_freq.bin` ranks (top-3,500 common word coverage) when available,
    blended with average sentence length and long-word (`>= 10` chars) ratio.
    """
    clean = (text or "").strip()
    if not clean:
        return 0.0
    words = _WORD_TOKEN_RE.findall(clean.lower())
    if not words:
        return 0.0
    sample = words[:600]
    n = len(sample)
    avg_word_len = sum(len(w) for w in sample) / float(n)
    long_word_ratio = sum(1 for w in sample if len(w) >= 10) / float(n)

    sentences = [s for s in _SENT_SPLIT_RE.split(clean[:4500]) if len(s.strip()) >= 8]
    sent_words = n if not sentences else max(1.0, len(_WORD_TOKEN_RE.findall(clean[:4500])) / float(len(sentences)))

    # Penalize overly long academic sentences (> 26 words avg) and heavy jargon words
    sent_score = max(0.0, min(1.0, 1.0 - max(0.0, sent_words - 13.0) / 22.0))
    word_len_score = max(0.0, min(1.0, 1.0 - max(0.0, avg_word_len - 4.3) / 3.2))
    long_score = max(0.0, min(1.0, 1.0 - long_word_ratio * 4.5))

    if freq_ranks:
        common_hits = 0
        rare_hits = 0
        for w in sample:
            r = freq_ranks.get(w)
            if r is not None and r <= 3500:
                common_hits += 1
            elif r is None or r > 20000:
                rare_hits += 1
        common_ratio = common_hits / float(n)
        rare_ratio = rare_hits / float(n)
        freq_score = max(0.0, min(1.0, common_ratio * 0.9 + (1.0 - rare_ratio) * 0.4 - 0.15))
        raw = freq_score * 0.50 + sent_score * 0.25 + word_len_score * 0.15 + long_score * 0.10
    else:
        raw = sent_score * 0.45 + word_len_score * 0.35 + long_score * 0.20

    return round(max(0.0, min(100.0, raw * 100.0)), 2)


def discover_wiki_candidates(
    categories: Sequence[str],
    queries: Sequence[str],
    http_get_json: Callable[..., Optional[Dict[str, Any]]],
    target_pool_size: int = 380,
    min_est_words: int = 850,
    expand_subcats: bool = True,
    max_subcats_per_cat: int = 4,
    must_have_titles: Optional[Sequence[str]] = None,
    batch_num: Optional[int] = None,
) -> List[Dict[str, Any]]:
    """
    Fast metadata-only discovery on English Wikipedia.
    Returns candidate dicts sorted by (iconic priority, relevance, rich length):
      `{"title": str, "estWords": int, "sourceKind": "must_have"|"cat"|"subcat"|"search", "rank": int}`
    """
    candidates_by_key: Dict[str, Dict[str, Any]] = {}
    discovered_subcats: List[str] = []

    def _add_candidate(title: str, est_words: int, kind: str, rank: int) -> None:
        if is_junk_wiki_title(title):
            return
        if est_words < min_est_words:
            return
        key = curated_levels.normalize_title_key(title)
        prev = candidates_by_key.get(key)
        if prev is None:
            candidates_by_key[key] = {
                "title": title.strip(),
                "estWords": int(est_words),
                "sourceKind": kind,
                "rank": int(rank),
            }
        else:
            # Prefer higher-priority source and keep the larger known size estimate
            prev["estWords"] = max(prev["estWords"], int(est_words))
            if kind == "cat" and prev["sourceKind"] != "cat":
                prev["sourceKind"] = kind
                prev["rank"] = min(prev["rank"], int(rank))

    def _fetch_category_pages(cat_title: str, kind: str, base_rank: int, limit: int = 50) -> None:
        params = urllib.parse.urlencode({
            "action": "query",
            "generator": "categorymembers",
            "gcmtitle": cat_title,
            "gcmnamespace": "0",
            "gcmtype": "page",
            "gcmlimit": str(min(50, max(10, limit))),
            "prop": "info",
            "format": "json",
        })
        data = http_get_json(f"https://{WIKI_HOST}/w/api.php?{params}", timeout=15, retries=2)
        if not data:
            return
        pages = data.get("query", {}).get("pages", {})
        if not isinstance(pages, dict):
            return
        for page_obj in pages.values():
            if not isinstance(page_obj, dict):
                continue
            title = str(page_obj.get("title") or "").strip()
            byte_len = int(page_obj.get("length") or 0)
            # Cleaned prose is typically ~10-12 bytes per clean word on Wikipedia (markup, tables & refs inflate size).
            est_words = int(byte_len / 11.0)
            _add_candidate(title, est_words, kind, base_rank)

    def _fetch_subcats(cat_title: str, limit: int) -> List[str]:
        params = urllib.parse.urlencode({
            "action": "query",
            "list": "categorymembers",
            "cmtitle": cat_title,
            "cmnamespace": "14",
            "cmtype": "subcat",
            "cmlimit": str(min(20, max(2, limit))),
            "format": "json",
        })
        data = http_get_json(f"https://{WIKI_HOST}/w/api.php?{params}", timeout=12, retries=1)
        if not data:
            return []
        members = data.get("query", {}).get("categorymembers", [])
        out: List[str] = []
        for m in members:
            st = str(m.get("title") or "").strip()
            if not st:
                continue
            low = st.lower()
            if any(bad in low for bad in subcat_exclude_for_batch(batch_num)):
                continue
            out.append(st)
        return out

    def _fetch_search_candidates(query: str, base_rank: int, limit: int = 50, offset: int = 0) -> None:
        params = urllib.parse.urlencode({
            "action": "query",
            "list": "search",
            "srsearch": query.strip(),
            "srnamespace": "0",
            "srlimit": str(min(50, max(10, limit))),
            "sroffset": str(max(0, offset)),
            "srprop": "wordcount|size",
            "format": "json",
        })
        data = http_get_json(f"https://{WIKI_HOST}/w/api.php?{params}", timeout=15, retries=2)
        if not data:
            return
        hits = data.get("query", {}).get("search", [])
        for idx, hit in enumerate(hits):
            if not isinstance(hit, dict):
                continue
            title = str(hit.get("title") or "").strip()
            # `wordcount` includes wikitext/refs/tables so apply ~0.48 factor for conservative clean-prose estimate.
            raw_wc = int(hit.get("wordcount") or 0)
            est_words = int(raw_wc * 0.48) if raw_wc > 0 else int(int(hit.get("size") or 0) / 11.5)
            _add_candidate(title, est_words, "search", base_rank + idx)

    # 1. Primary curated categories
    for idx, cat in enumerate(categories):
        _fetch_category_pages(cat, "cat", idx * 10, limit=50)
        if expand_subcats and len(discovered_subcats) < 24:
            for sc in _fetch_subcats(cat, max_subcats_per_cat):
                if sc not in discovered_subcats and sc not in categories:
                    discovered_subcats.append(sc)

    # 2. Focused topic search queries (50 results per call with live wordcount!)
    for idx, query in enumerate(queries):
        _fetch_search_candidates(query, idx * 20, limit=50, offset=0)

    # 3. Expand curated subcategories if we still want a richer candidate pool
    if expand_subcats and len(candidates_by_key) < target_pool_size:
        for idx, sc in enumerate(discovered_subcats):
            if len(candidates_by_key) >= target_pool_size + 120:
                break
            _fetch_category_pages(sc, "subcat", 100 + idx * 5, limit=50)

    # 4. Deeper search page (offset=50) if still below pool target
    if len(candidates_by_key) < target_pool_size:
        for idx, query in enumerate(queries[:6]):
            if len(candidates_by_key) >= target_pool_size + 100:
                break
            _fetch_search_candidates(query, 300 + idx * 20, limit=50, offset=50)

    # 0. Curated iconic openers get top priority regardless of discovery rank
    for idx, iconic in enumerate(must_have_titles or []):
        t = str(iconic or "").strip()
        if t and not is_junk_wiki_title(t):
            key = curated_levels.normalize_title_key(t)
            candidates_by_key[key] = {
                "title": t,
                "estWords": max(min_est_words, 2500),
                "sourceKind": "must_have",
                "rank": -1000 + idx,
                "iconic": True,
            }

    kind_weight = {"must_have": -1, "cat": 0, "search": 1, "subcat": 2}
    ordered = sorted(
        candidates_by_key.values(),
        key=lambda c: (
            kind_weight.get(c["sourceKind"], 3),
            # Prefer solid multi-thousand-word articles early so fetch success rate is near 95%
            0 if c["estWords"] >= 1400 else 1,
            c["rank"],
            -c["estWords"],
        ),
    )
    return ordered[: max(target_pool_size, 150)]


def _check_single_article_quality(
    title: str,
    body: str,
    min_words: int,
    max_symbol_ratio: float = 0.025,
    min_alpha_ratio: float = 0.72,
    content_rule: str = "clean_prose",
) -> Tuple[bool, str, int, Dict[str, Any]]:
    clean = (body or "").strip()
    if not clean:
        return False, "EMPTY", 0, {}
    if DISAMBIG_RE.search(clean[:260]):
        return False, "DISAMBIGUATION", cdn_base.count_words(clean), {}
    if content_rule == "overview_only_no_copyrighted_book_text" and curated_levels.is_book_full_text_risk(title, clean):
        return False, "COPYRIGHT_RISK_FULL_TEXT", cdn_base.count_words(clean), {}
    wc = cdn_base.count_words(clean)
    if wc < min_words:
        return False, f"TOO_SHORT ({wc} < {min_words})", wc, {}
    metrics = curated_levels._compute_text_quality_metrics(clean)
    if metrics["sentenceCount"] < 5:
        return False, f"STUB_PROSE ({metrics['sentenceCount']})", wc, metrics
    if metrics["alphaRatio"] < min_alpha_ratio:
        return False, f"LOW_ALPHA ({metrics['alphaRatio']:.2f})", wc, metrics
    if metrics["symbolRatio"] > max_symbol_ratio:
        return False, f"HIGH_SYMBOL ({metrics['symbolRatio']:.3f})", wc, metrics
    return True, "PASS", wc, metrics


def _stitch_same_topic_bundle(
    primary: Dict[str, Any],
    spare_pool: List[Dict[str, Any]],
    target_min: int,
    target_max: int,
    trim_fn: Callable[[str, int, int], str],
    used_title_keys: Set[str],
    used_body_fps: Set[str],
) -> Optional[Dict[str, Any]]:
    """
    Combine `primary` with distinct verified same-batch articles from `spare_pool`
    until cleaned word count fits `[target_min, target_max]`. Marks consumed
    companions in `used_title_keys` / `used_body_fps` so zero text is ever reused.
    """
    parts: List[str] = [primary["body"]]
    urls: List[str] = list(primary.get("sourceUrls") or [])
    consumed: List[Dict[str, Any]] = [primary]
    total_wc = int(primary["wordCount"])

    # Consume largest/closest unused same-batch articles cleanly (max 20 parts for 18k-20k Tier 5 levels)
    while total_wc < target_min and len(consumed) < 20:
        needed = target_min - total_wc
        best_idx: Optional[int] = None
        best_score: Optional[Tuple[int, int]] = None
        for idx, cand in enumerate(spare_pool):
            tk = cand["titleKey"]
            bfp = cand["bodyFp"]
            if tk in used_title_keys or bfp in used_body_fps:
                continue
            cw = int(cand["wordCount"])
            # Prefer articles that bring us cleanly over `needed` without huge excess, else largest
            if cw >= needed:
                score = (0, cw - needed)
            else:
                score = (1, needed - cw)
            if best_score is None or score < best_score:
                best_score = score
                best_idx = idx
        if best_idx is None:
            break
        comp = spare_pool.pop(best_idx)
        consumed.append(comp)
        parts.append(f"{comp['title']}\n\n{comp['body']}")
        urls.extend(comp.get("sourceUrls") or [])
        total_wc += int(comp["wordCount"])

    if total_wc < target_min:
        # Restore popped companions back into spare_pool so later levels can reuse them
        for comp in consumed[1:]:
            spare_pool.append(comp)
        return None

    combined = "\n\n".join(parts).strip()
    final_wc = cdn_base.count_words(combined)
    if final_wc > target_max:
        trimmed = trim_fn(combined, target_min, target_max).strip()
        if trimmed:
            combined = trimmed
            final_wc = cdn_base.count_words(combined)

    if final_wc < target_min:
        for comp in consumed[1:]:
            spare_pool.append(comp)
        return None

    for item in consumed:
        used_title_keys.add(item["titleKey"])
        used_body_fps.add(item["bodyFp"])

    return {
        "title": primary["title"],
        "body": combined,
        "wordCount": final_wc,
        "sourceUrls": urls,
        "partsCount": len(consumed),
        "titleKey": primary["titleKey"],
        "bodyFp": curated_levels.body_fingerprint(combined),
    }


def harvest_batch_100(
    batch_num: int,
    heading: str,
    theme: str,
    categories: Sequence[str],
    queries: Sequence[str],
    seen_dedup_keys: Set[str],
    freq_ranks: Dict[str, int],
    discover_fn: Callable[..., List[Dict[str, Any]]],
    fetch_page_fn: Callable[[str, str], Optional[Tuple[str, str, str]]],
    trim_fn: Callable[[str, int, int], str],
    score_maturity_fn: Callable[[str, Dict[str, int], float], float],
    max_workers: int = 2,
    min_word_ratio: float = 0.95,
    max_word_ratio: float = 1.25,
    must_have_titles: Optional[Sequence[str]] = None,
    source_preference: str = "en_wiki",
    content_rule: str = "clean_prose",
) -> Tuple[Dict[int, Dict[str, Any]], Dict[str, Any]]:
    """
    Fully automated strict 100-level harvest for one campaign batch.
    Returns `(assigned_levels_by_num, audit_report)`.
    """
    t0 = time.time()
    start_lvl = (batch_num - 1) * curated_levels.BATCH_SIZE + 1
    end_lvl = batch_num * curated_levels.BATCH_SIZE
    targets = [curated_levels.campaign_target_word_count(lvl) for lvl in range(start_lvl, end_lvl + 1)]
    batch_min_target = min(targets)
    batch_max_target = max(targets)
    needs_stitching = batch_min_target >= 2_800

    # For single-article batches (B3..B52), prefer clean standalone articles >= 0.95 * min_target.
    # For long Tier 4-5 batches (B53..B100), harvest a rich pool of >= 650-word same-topic articles
    # and stitch distinct passing companions to reach exact 5,000 -> 20,000 word curve targets.
    min_component_words = (
        650 if needs_stitching
        else max(900, int(round(batch_min_target * min_word_ratio)))
    )
    desired_pool_count = (
        max(220, int(round(sum(targets) / 1500.0)) + 60)
        if needs_stitching
        else 145
    )
    # Scale discovery ceiling for high-word-count Tier 5 batches (up to 1,800 candidates)
    desired_discovery = (
        min(1800, max(900, desired_pool_count + 450))
        if needs_stitching
        else min(900, max(360, desired_pool_count * 2 + 80))
    )

    raw_candidates = discover_fn(
        categories=categories,
        queries=queries,
        target_pool_size=desired_discovery,
        min_est_words=max(550, int(min_component_words * 0.85)),
    )

    existing_title_keys = {k for k in seen_dedup_keys if k.startswith("t:")}
    existing_body_fps = {k for k in seen_dedup_keys if k.startswith("b:")}

    must_have_keys = {curated_levels.normalize_title_key(t) for t in (must_have_titles or []) if t}
    # Prepend iconic curated titles if discover_fn didn't return them at the front
    raw_by_key = {curated_levels.normalize_title_key(str(c.get("title") or "")): c for c in raw_candidates}
    merged_candidates: List[Dict[str, Any]] = []
    for t in (must_have_titles or []):
        t_clean = str(t or "").strip()
        tk = curated_levels.normalize_title_key(t_clean)
        if not t_clean or tk in raw_by_key:
            if tk in raw_by_key:
                c = dict(raw_by_key[tk])
                c["iconic"] = True
                merged_candidates.append(c)
            continue
        merged_candidates.append({
            "title": t_clean,
            "estWords": max(min_component_words, 2000),
            "sourceKind": "must_have",
            "rank": -1000,
            "iconic": True,
        })
    for c in raw_candidates:
        tk = curated_levels.normalize_title_key(str(c.get("title") or ""))
        if tk not in must_have_keys:
            merged_candidates.append(c)

    filtered_cands: List[Dict[str, Any]] = []
    seen_cand_keys: Set[str] = set()
    for c in merged_candidates:
        title = str(c.get("title") or "").strip()
        if not title or is_junk_wiki_title(title, batch_num=batch_num):
            continue
        tk = curated_levels.normalize_title_key(title)
        if tk in existing_title_keys or tk in seen_cand_keys:
            continue
        seen_cand_keys.add(tk)
        filtered_cands.append(c)

    # Fetch full text in waves until we have enough verified passing articles
    verified_pool: List[Dict[str, Any]] = []
    pool_title_keys: Set[str] = set()
    pool_body_fps: Set[str] = set()
    rejected_counts: Dict[str, int] = {}
    fetched_total = 0

    def _fetch_one(cand_title: str) -> Tuple[str, Optional[Tuple[str, str, str]], str]:
        try:
            if source_preference == "simple_wiki_first":
                simple_res = fetch_page_fn("simple_wiki", cand_title)
                if simple_res is not None:
                    s_title, s_body, _ = simple_res
                    s_ok, _, _, _ = _check_single_article_quality(
                        s_title, s_body, min_words=min_component_words, content_rule=content_rule
                    )
                    if s_ok:
                        return cand_title, simple_res, "simple_wiki"
            return cand_title, fetch_page_fn("en_wiki", cand_title), "en_wiki"
        except Exception:
            return cand_title, None, "en_wiki"

    total_words_in_pool = 0
    needed_total_words = int(sum(targets) * 1.18)

    cursor = 0
    wave_size = 48
    while cursor < len(filtered_cands):
        have_enough_count = len(verified_pool) >= desired_pool_count
        have_enough_words = (not needs_stitching) or (total_words_in_pool >= needed_total_words and len(verified_pool) >= 120)
        if have_enough_count and have_enough_words:
            break
        if (not needs_stitching) and len(verified_pool) >= 122:
            break

        wave = filtered_cands[cursor : cursor + wave_size]
        cursor += len(wave)
        fetched_total += len(wave)

        if max_workers <= 1:
            results = [_fetch_one(c["title"]) for c in wave]
        else:
            with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as pool:
                results = list(pool.map(lambda c: _fetch_one(c["title"]), wave))

        for orig_title, res, used_source in results:
            if res is None:
                rejected_counts["MISSING_PAGE"] = rejected_counts.get("MISSING_PAGE", 0) + 1
                continue
            resolved_title, cleaned_body, src_url = res
            if is_junk_wiki_title(resolved_title, batch_num=batch_num):
                rejected_counts["JUNK_TITLE"] = rejected_counts.get("JUNK_TITLE", 0) + 1
                continue
            off_topic, off_reason = is_off_topic_for_batch(resolved_title, cleaned_body, batch_num)
            if off_topic:
                rejected_counts[off_reason] = rejected_counts.get(off_reason, 0) + 1
                continue
            tk = curated_levels.normalize_title_key(resolved_title)
            if tk in existing_title_keys or tk in pool_title_keys:
                rejected_counts["DUPLICATE_TITLE"] = rejected_counts.get("DUPLICATE_TITLE", 0) + 1
                continue
            passed, reason, wc, metrics = _check_single_article_quality(
                resolved_title, cleaned_body, min_words=min_component_words, content_rule=content_rule
            )
            if not passed:
                tag = reason.split(" ", 1)[0]
                rejected_counts[tag] = rejected_counts.get(tag, 0) + 1
                continue
            bfp = curated_levels.body_fingerprint(cleaned_body)
            if bfp in existing_body_fps or bfp in pool_body_fps:
                rejected_counts["DUPLICATE_BODY"] = rejected_counts.get("DUPLICATE_BODY", 0) + 1
                continue

            orig_tk = curated_levels.normalize_title_key(orig_title)
            iconic_hit = (tk in must_have_keys) or (orig_tk in must_have_keys)
            readability = compute_kid_readability_score(cleaned_body, freq_ranks)

            pool_title_keys.add(tk)
            pool_body_fps.add(bfp)
            verified_pool.append({
                "title": resolved_title,
                "body": cleaned_body,
                "wordCount": wc,
                "sourceUrls": [src_url] if src_url else [],
                "titleKey": tk,
                "bodyFp": bfp,
                "metrics": metrics,
                "iconic": iconic_hit,
                "readabilityScore": readability,
                "source": used_source,
            })
            total_words_in_pool += wc

    # Second-chance smaller articles only if single-article pool < 100
    used_title_keys: Set[str] = set()
    used_body_fps: Set[str] = set()

    # Build 100 exact curve-matched bundles
    # Iconic `mustHaveTitles` and high-readability Tier 1 articles are always picked first.
    if needs_stitching:
        verified_pool.sort(key=lambda x: (0 if x.get("iconic") else 1, -x["wordCount"]))
    elif source_preference == "simple_wiki_first":
        verified_pool.sort(
            key=lambda x: (
                0 if x.get("iconic") else 1,
                0 if x.get("source") == "simple_wiki" else 1,
                0 if x["wordCount"] >= int(batch_max_target * min_word_ratio) else 1,
                -float(x.get("readabilityScore", 0.0)),
                -x["wordCount"],
            )
        )
    else:
        verified_pool.sort(
            key=lambda x: (
                0 if x.get("iconic") else 1,
                0 if x["wordCount"] >= int(batch_max_target * min_word_ratio) else 1,
                -x["wordCount"],
            )
        )

    working_pool = list(verified_pool)
    built_items: List[Dict[str, Any]] = []
    stitched_count = 0

    for idx in range(curated_levels.BATCH_SIZE):
        # All batches have max/min <= 1.045, so assembling around batch_max_target
        # guarantees every slot passes exact [min_allowed, max_allowed] after maturity sorting.
        target = batch_max_target
        min_allowed = max(100, int(round(target * min_word_ratio)))
        max_allowed = max(min_allowed, int(round(target * max_word_ratio)))

        # First try a single clean standalone article
        picked_idx: Optional[int] = None
        for p_idx, cand in enumerate(working_pool):
            if cand["titleKey"] in used_title_keys or cand["bodyFp"] in used_body_fps:
                continue
            if cand["wordCount"] >= min_allowed:
                # Prefer standalone articles closer to max_allowed (less aggressive trimming)
                picked_idx = p_idx
                if cand["wordCount"] <= max_allowed * 3:
                    break

        if picked_idx is not None:
            primary = working_pool.pop(picked_idx)
            final_body = primary["body"]
            final_wc = primary["wordCount"]
            if final_wc > max_allowed:
                trimmed = trim_fn(final_body, min_allowed, max_allowed).strip()
                if trimmed and cdn_base.count_words(trimmed) >= min_allowed:
                    final_body = trimmed
                    final_wc = cdn_base.count_words(final_body)
            used_title_keys.add(primary["titleKey"])
            used_body_fps.add(primary["bodyFp"])
            built_items.append({
                "title": primary["title"],
                "body": final_body,
                "wordCount": final_wc,
                "sourceUrls": primary["sourceUrls"],
                "partsCount": 1,
                "titleKey": primary["titleKey"],
                "bodyFp": curated_levels.body_fingerprint(final_body),
                "iconic": bool(primary.get("iconic", False)),
                "readabilityScore": float(primary.get("readabilityScore", 0.0)),
                "source": str(primary.get("source", "en_wiki")),
            })
            continue

        # Fallback inside the EXACT same topic pool: stitch distinct same-batch articles
        primary_idx: Optional[int] = None
        for p_idx, cand in enumerate(working_pool):
            if cand["titleKey"] not in used_title_keys and cand["bodyFp"] not in used_body_fps:
                primary_idx = p_idx
                break
        if primary_idx is None:
            break
        primary = working_pool.pop(primary_idx)
        bundle = _stitch_same_topic_bundle(
            primary=primary,
            spare_pool=working_pool,
            target_min=min_allowed,
            target_max=max_allowed,
            trim_fn=trim_fn,
            used_title_keys=used_title_keys,
            used_body_fps=used_body_fps,
        )
        if bundle is not None:
            stitched_count += 1
            built_items.append(bundle)

    # Order the 100 passing passages by 2D reading maturity (easiest -> richest)
    for item in built_items:
        item["maturityScore"] = score_maturity_fn(item["body"], freq_ranks, 0.25)
    built_items.sort(key=lambda x: (x["maturityScore"], x["wordCount"], x["title"].lower()))

    assigned: Dict[int, Dict[str, Any]] = {}
    slot_rows: List[Dict[str, Any]] = []
    for idx, item in enumerate(built_items[: curated_levels.BATCH_SIZE]):
        slot = idx + 1
        lvl_num = start_lvl + idx
        target = targets[idx]
        min_allowed = max(100, int(round(target * min_word_ratio)))
        max_allowed = max(min_allowed, int(round(target * max_word_ratio)))
        final_body = item["body"]
        final_wc = item["wordCount"]
        if final_wc > max_allowed:
            trimmed = trim_fn(final_body, min_allowed, max_allowed).strip()
            if trimmed and cdn_base.count_words(trimmed) >= min_allowed:
                final_body = trimmed
                final_wc = cdn_base.count_words(final_body)
        assigned[lvl_num] = {
            "level": lvl_num,
            "title": item["title"],
            "theme": theme,
            "wordCount": final_wc,
            "body": final_body,
            "handcraftedClues": {},
            "maturityScore": round(float(item["maturityScore"]), 3),
        }
        slot_rows.append({
            "slot": slot,
            "level": lvl_num,
            "title": item["title"],
            "targetWords": target,
            "actualWords": final_wc,
            "partsCount": item["partsCount"],
            "maturityScore": round(float(item["maturityScore"]), 3),
            "readabilityScore": round(float(item.get("readabilityScore", compute_kid_readability_score(final_body, freq_ranks))), 2),
            "iconic": bool(item.get("iconic", False)),
            "source": str(item.get("source", "en_wiki")),
            "status": "PASS",
            "sourceUrls": item["sourceUrls"],
        })

    all_passed = len(assigned) == curated_levels.BATCH_SIZE
    elapsed = round(time.time() - t0, 1)
    if all_passed:
        seen_dedup_keys.update(used_title_keys)
        seen_dedup_keys.update(used_body_fps)

    iconic_selected = sum(1 for s in slot_rows if s.get("iconic"))
    avg_readability = round(sum(float(s.get("readabilityScore", 0.0)) for s in slot_rows) / max(1, len(slot_rows)), 2) if slot_rows else 0.0
    simple_count = sum(1 for s in slot_rows if s.get("source") == "simple_wiki")

    audit_report = {
        "batchNumber": batch_num,
        "heading": heading,
        "theme": theme,
        "startLevel": start_lvl,
        "endLevel": end_lvl,
        "mode": "auto_harvest",
        "sourcePreference": source_preference,
        "contentRule": content_rule,
        "discoveredCandidates": len(raw_candidates),
        "fetchedCandidates": fetched_total,
        "verifiedPoolSize": len(verified_pool),
        "stitchedLevels": stitched_count,
        "iconicSelectedCount": iconic_selected,
        "simpleWikiCount": simple_count,
        "avgReadabilityScore": avg_readability,
        "rejectedCounts": rejected_counts,
        "passedCount": len(assigned),
        "failedCount": curated_levels.BATCH_SIZE - len(assigned),
        "totalCount": curated_levels.BATCH_SIZE,
        "allPassed": all_passed,
        "elapsedSeconds": elapsed,
        "slots": slot_rows,
    }
    return assigned, audit_report


def print_harvest_summary(report: Dict[str, Any], print_all_titles: bool = False) -> None:
    bnum = int(report["batchNumber"])
    passed = int(report["passedCount"])
    total = int(report["totalCount"])
    slots = report.get("slots", [])
    avg_w = int(round(sum(int(s["actualWords"]) for s in slots) / max(1, len(slots)))) if slots else 0
    iconic_cnt = int(report.get("iconicSelectedCount", 0))
    simple_cnt = int(report.get("simpleWikiCount", 0))
    avg_read = report.get("avgReadabilityScore")
    extra_meta = ""
    if iconic_cnt or simple_cnt or avg_read is not None:
        extra_meta = f" | iconic: {iconic_cnt} | simple_wiki: {simple_cnt}"
        if avg_read is not None:
            extra_meta += f" | read: {avg_read:.1f}"
    print(
        f"[harvest {bnum:03d}] {report['heading']} ({report['theme']}) -> "
        f"PASS: {passed}/{total} | avg {avg_w:,}w | stitched: {report.get('stitchedLevels', 0)} | "
        f"pool: {report.get('verifiedPoolSize', 0)}/{report.get('fetchedCandidates', 0)} fetched"
        f"{extra_meta} | {report.get('elapsedSeconds', 0)}s"
    )
    if report.get("rejectedCounts"):
        print(f"  [filtered] {report['rejectedCounts']}")
    if print_all_titles:
        titles = [f"{s['slot']}.{s['title']}" for s in slots]
        print("  [titles] " + " | ".join(titles))
    elif slots:
        head = [s["title"] for s in slots[:6]]
        tail = [s["title"] for s in slots[-4:]]
        print(f"  [sample] first={head} ... last={tail}")
