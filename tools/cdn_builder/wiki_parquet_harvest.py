#!/usr/bin/env python3
"""
Engine 1: Zero-API-Limit Clean Wikipedia Parquet Harvester (Batches 1..100)
===========================================================================

Streams Hugging Face `wikimedia/wikipedia` (`20231101.simple` optionally for
Tier 1 readability, then `20231101.en`) Parquet shards ONE at a time (deleting
each shard right after scanning so peak disk stays < 1 GB), prioritizes iconic
`mustHaveTitles`, scores every clean plain-text article against
`topic_harvest_configs.py` in a single pass, enforces the exact same Quality
Gate as `curated_levels.py` (including Batch 21 Books overview-only rule),
stitches distinct same-topic articles for long Tier 4-5 targets (`5k -> 20k`),
orders each batch by 2D reading maturity (`word_freq.bin`), and packs directly
into `levels/levels_XXXX_YYYY.json.gz` + `manifest.json` (`--preserve-manifest`).

ZERO HTTP 429 rate limits. ZERO `MISSING_PAGE` drops. ZERO random Gutenberg junk.
Requires `pyarrow` and `huggingface_hub` (installed automatically in GitHub Actions).
"""

from __future__ import annotations

import argparse
import datetime as dt
import heapq
import json
import os
import re
import sys
import time
from pathlib import Path
from typing import Any, Callable, Dict, Iterable, List, Optional, Sequence, Set, Tuple

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

import auto_curated_levels
import build_cdn_packs as cdn_base
import curated_levels
import fetch_levels_corpus as levels_fetcher
import topic_harvest_configs

HF_DATASET_REPO = "wikimedia/wikipedia"
HF_SUBDIR = "20231101.en"
HF_SIMPLE_SUBDIR = "20231101.simple"
TOTAL_SHARDS = 41
TOTAL_SIMPLE_SHARDS = 1

TOKEN_RE = re.compile(r"[a-z]{3,}")
STOPWORDS: Set[str] = {
    "the", "and", "for", "with", "from", "into", "about", "over", "under", "that", "this",
    "these", "those", "history", "types", "list", "lists", "outline", "index", "general",
    "modern", "ancient", "world", "human", "social", "public", "national", "international",
    "system", "systems", "theory", "theories", "science", "sciences", "studies", "study",
    "forms", "form", "arts", "art", "basic", "basics", "new", "by", "of", "in", "on", "to",
    "life", "work", "works", "use", "used", "using", "based", "related", "major", "early",
    "late", "century", "era", "age", "famous", "popular", "traditional", "classical",
    "india", "indian", "europe", "european", "american", "english", "chinese", "japanese",
    "greek", "roman", "french", "german", "british", "persian", "islamic", "asian",
    "category", "concepts", "methods", "techniques", "technique", "process", "processes",
    "design", "movement", "movements", "industry", "structures", "structure", "management",
    "analysis", "development", "control", "engineering", "technology", "applied", "pure",
    # Ambiguous generic adjectives & homonym-magnet words
    "big", "small", "great", "good", "bad", "green", "blue", "red", "black", "white",
    "brown", "gold", "silver", "long", "short", "high", "low", "deep", "wide", "dry",
    "wet", "hot", "cold", "fast", "slow", "hard", "soft", "light", "dark", "open",
    "everyday", "hand", "foot", "head", "body", "home", "house", "household", "room",
    "farm", "wild", "field", "games", "game", "play", "ball", "line", "point", "area",
    "zone", "site", "place", "part", "unit", "item", "piece", "file", "level", "power",
    "time", "year", "day", "night", "cut", "cutting", "measure", "measuring",
    "instruments", "domestic", "domesticated", "common", "minor", "fasteners",
    "tropical", "edible", "natural", "physical", "chemical", "biological",
}


def build_topic_matcher(batch_num: int, heading: str, categories: Sequence[str], queries: Sequence[str]) -> Dict[str, Any]:
    """Build fast keyword & phrase scoring tables for one batch topic."""
    phrases: Set[str] = set()
    keywords: Set[str] = set()

    def _ingest_text(raw: str, is_heading: bool = False) -> None:
        cleaned = re.sub(r"^category:\s*", "", raw.strip(), flags=re.IGNORECASE)
        cleaned = re.sub(r"\([^)]*\)", " ", cleaned)
        cleaned = re.sub(r"[^a-zA-Z0-9\s\-]", " ", cleaned).lower()
        cleaned = re.sub(r"\s+", " ", cleaned).strip()
        if not cleaned:
            return
        toks = [t for t in TOKEN_RE.findall(cleaned) if t not in STOPWORDS]
        for t in toks:
            keywords.add(t)
        # Keep short meaningful multi-word phrases (2-3 words)
        raw_words = cleaned.split()
        if 2 <= len(raw_words) <= 3 and any(w not in STOPWORDS for w in raw_words):
            phrases.add(cleaned)
        if is_heading:
            for part in re.split(r"\s*[&/]\s*", raw.lower()):
                p_clean = re.sub(r"[^a-z0-9\s]", " ", part).strip()
                p_clean = re.sub(r"\s+", " ", p_clean)
                if 2 <= len(p_clean.split()) <= 3 and any(w not in STOPWORDS for w in p_clean.split()):
                    phrases.add(p_clean)

    _ingest_text(heading, is_heading=True)
    for cat in categories:
        _ingest_text(cat)
    for q in queries:
        _ingest_text(q)

    # Guard against empty keyword sets on broad headings
    if not keywords:
        for t in TOKEN_RE.findall(heading.lower()):
            if len(t) >= 3:
                keywords.add(t)

    # Precompute a single alternation regex for fast lead & title scanning
    phrase_list = sorted(phrases, key=len, reverse=True)
    return {
        "batchNum": batch_num,
        "heading": heading,
        "keywords": frozenset(keywords),
        "phrases": tuple(phrase_list),
        "phraseRe": re.compile(r"\b(?:" + "|".join(re.escape(p) for p in phrase_list) + r")\b") if phrase_list else None,
        "kwRe": re.compile(r"\b(?:" + "|".join(re.escape(k) for k in sorted(keywords, key=len, reverse=True)) + r")\b") if keywords else None,
    }


def score_article_for_batch(
    title_low: str,
    lead_low: str,
    body_sample_low: str,
    matcher: Dict[str, Any],
) -> float:
    """
    Returns `0.0` if article is not strongly relevant to the batch topic.
    Higher score = stronger exact title / phrase / lead match.
    """
    kw_re = matcher.get("kwRe")
    phrase_re = matcher.get("phraseRe")

    title_kw_hits = len(set(kw_re.findall(title_low))) if kw_re else 0
    lead_kw_hits = len(set(kw_re.findall(lead_low))) if kw_re else 0
    title_ph_hits = len(set(phrase_re.findall(title_low))) if phrase_re else 0
    lead_ph_hits = len(set(phrase_re.findall(lead_low))) if phrase_re else 0

    # Strict relevance gate (used only when Category whitelist is unavailable for a batch):
    # must match exact phrase in title/lead, a keyword in title, or >= 3 distinct domain keywords in lead!
    if title_ph_hits == 0 and title_kw_hits == 0 and lead_ph_hits == 0 and lead_kw_hits < 3:
        return 0.0

    body_kw_hits = min(10, len(set(kw_re.findall(body_sample_low)))) if kw_re else 0
    return (
        title_ph_hits * 12.0
        + title_kw_hits * 6.0
        + lead_ph_hits * 7.0
        + lead_kw_hits * 2.5
        + body_kw_hits * 0.45
    )


def fetch_category_whitelist_for_batches(
    batch_nums: Sequence[int],
    http_get_json: Callable[..., Optional[Dict[str, Any]]],
    max_titles_per_batch: int = 4500,
    max_depth: int = 2,
    max_subcats_per_cat: int = 10,
    max_visited_cats_per_batch: int = 70,
) -> Dict[int, Set[str]]:
    """
    Fetch real English Wikipedia Category member titles via lightweight metadata-only
    `list=categorymembers` calls (`cmlimit=500`, ZERO article-text fetches!).
    Returns `{batchNum: set_of_normalized_title_keys}` so Engine 1 Parquet can
    strictly accept genuinely on-topic Wikipedia articles (no homonym/media leaks).
    """
    import urllib.parse

    whitelist_by_batch: Dict[int, Set[str]] = {}

    for bnum in batch_nums:
        cfg = topic_harvest_configs.TOPIC_HARVEST_CONFIGS.get(bnum)
        if cfg is None:
            continue
        subcat_skip = auto_curated_levels.subcat_exclude_for_batch(bnum)
        # Tier 5 batches (10.7k -> 20k words/level) need much larger verified pools
        eff_max_titles = max(max_titles_per_batch, 9000) if bnum >= 81 else max_titles_per_batch
        eff_max_depth = max(max_depth, 3) if bnum >= 81 else max_depth
        eff_max_visited = max(max_visited_cats_per_batch, 130) if bnum >= 81 else max_visited_cats_per_batch
        heading, _, categories, _ = cfg
        allowed: Set[str] = {
            curated_levels.normalize_title_key(t)
            for t in topic_harvest_configs.MUST_HAVE_TITLES.get(bnum, [])
            if t
        }
        queue: List[Tuple[str, int]] = [(c, 0) for c in categories]
        visited: Set[str] = set()

        while queue and len(visited) < eff_max_visited and len(allowed) < eff_max_titles:
            cat_title, depth = queue.pop(0)
            cat_key = cat_title.strip().lower()
            if not cat_key or cat_key in visited:
                continue
            visited.add(cat_key)

            # 1. Fetch direct article pages (namespace 0)
            cont: Optional[str] = None
            pages_added_here = 0
            while len(allowed) < eff_max_titles:
                params_dict = {
                    "action": "query",
                    "list": "categorymembers",
                    "cmtitle": cat_title,
                    "cmnamespace": "0",
                    "cmtype": "page",
                    "cmlimit": "500",
                    "format": "json",
                }
                if cont:
                    params_dict["cmcontinue"] = cont
                url = f"https://en.wikipedia.org/w/api.php?{urllib.parse.urlencode(params_dict)}"
                data = http_get_json(url, timeout=15, retries=2)
                if not data:
                    break
                members = data.get("query", {}).get("categorymembers", [])
                for m in members:
                    t = str(m.get("title") or "").strip()
                    if not t or auto_curated_levels.is_junk_wiki_title(t, batch_num=bnum):
                        continue
                    tk = curated_levels.normalize_title_key(t)
                    if tk:
                        allowed.add(tk)
                        pages_added_here += 1
                cont = data.get("continue", {}).get("cmcontinue")
                if not cont or pages_added_here >= 500:
                    break

            # 2. Expand clean subcategories up to max_depth (crucial for umbrella categories like Category:Mammals)
            if depth < eff_max_depth and len(visited) < eff_max_visited and len(allowed) < eff_max_titles:
                sub_url = "https://en.wikipedia.org/w/api.php?" + urllib.parse.urlencode({
                    "action": "query",
                    "list": "categorymembers",
                    "cmtitle": cat_title,
                    "cmnamespace": "14",
                    "cmtype": "subcat",
                    "cmlimit": str(min(50, max(6, max_subcats_per_cat * 2))),
                    "format": "json",
                })
                sub_data = http_get_json(sub_url, timeout=12, retries=2)
                if sub_data:
                    added_sub = 0
                    for m in sub_data.get("query", {}).get("categorymembers", []):
                        st = str(m.get("title") or "").strip()
                        if not st:
                            continue
                        low = st.lower()
                        if any(bad in low for bad in subcat_skip):
                            continue
                        if low in visited:
                            continue
                        queue.append((st, depth + 1))
                        added_sub += 1
                        if added_sub >= max_subcats_per_cat:
                            break

        whitelist_by_batch[bnum] = allowed
        print(
            f"[cats] B{bnum:02d} [{heading}]: {len(allowed):,} whitelisted titles "
            f"(from {len(visited)} categories)",
            flush=True,
        )

    return whitelist_by_batch


def harvest_batches_from_rows(
    batch_nums: Sequence[int],
    row_iter: Iterable[Tuple[str, str, str]],
    seen_dedup_keys: Set[str],
    freq_ranks: Dict[str, int],
    trim_fn: Callable[[str, int, int], str],
    score_maturity_fn: Callable[[str, Dict[str, int], float], float],
    clean_prose_fn: Callable[[str, bool], str],
    min_word_ratio: float = 0.95,
    max_word_ratio: float = 1.25,
    max_articles_scanned: Optional[int] = None,
    simple_row_iter: Optional[Iterable[Tuple[str, str, str]]] = None,
    allowed_titles_by_batch: Optional[Dict[int, Set[str]]] = None,
) -> Tuple[Dict[int, Dict[str, Any]], Dict[int, Dict[str, Any]], Set[str]]:
    """
    Single-pass streaming harvester over `(title, text, url)` tuples.
    When `allowed_titles_by_batch` is supplied (from `fetch_category_whitelist_for_batches`),
    batches with a populated whitelist STRICTLY accept only Category-verified titles
    or `mustHaveTitles` (in both Simple Wiki and English Wiki).
    Returns `(all_levels_by_num, audit_reports_by_batch, updated_seen_dedup_keys)`.
    """
    matchers: Dict[int, Dict[str, Any]] = {}
    targets_by_batch: Dict[int, List[int]] = {}
    needs_stitch_by_batch: Dict[int, bool] = {}
    min_comp_words_by_batch: Dict[int, int] = {}
    heap_cap_by_batch: Dict[int, int] = {}
    source_pref_by_batch: Dict[int, str] = {}
    content_rule_by_batch: Dict[int, str] = {}
    must_have_by_batch: Dict[int, Set[str]] = {}
    must_have_title_to_batches: Dict[str, List[int]] = {}
    # (score, seq, title, body, url, wc, iconic, readability, source)
    heaps: Dict[int, List[Tuple[float, int, str, str, str, int, bool, float, str]]] = {}
    # Inverted index: keyword -> list of batchNums for blazing O(1) dispatch across 100 batches!
    kw_to_batches: Dict[str, List[int]] = {}

    for bnum in batch_nums:
        cfg = topic_harvest_configs.TOPIC_HARVEST_CONFIGS.get(bnum)
        if cfg is None:
            raise ValueError(f"No topic harvest config for batch {bnum} (valid: 1..100)")
        heading, theme, categories, queries = cfg
        m = build_topic_matcher(bnum, heading, categories, queries)
        matchers[bnum] = m
        start_lvl = (bnum - 1) * curated_levels.BATCH_SIZE + 1
        end_lvl = bnum * curated_levels.BATCH_SIZE
        tlist = [curated_levels.campaign_target_word_count(lvl) for lvl in range(start_lvl, end_lvl + 1)]
        targets_by_batch[bnum] = tlist
        needs_stitch = min(tlist) >= 2_800
        needs_stitch_by_batch[bnum] = needs_stitch
        min_comp = 650 if needs_stitch else max(900, int(round(min(tlist) * min_word_ratio)))
        min_comp_words_by_batch[bnum] = min_comp
        heap_cap_by_batch[bnum] = (
            max(420, int(round(sum(tlist) / 1200.0)) + 120)
            if needs_stitch
            else 180
        )
        source_pref_by_batch[bnum] = topic_harvest_configs.SOURCE_PREFERENCES.get(bnum, "en_wiki")
        content_rule_by_batch[bnum] = topic_harvest_configs.CONTENT_RULES.get(bnum, "clean_prose")
        mh_keys = {curated_levels.normalize_title_key(t) for t in topic_harvest_configs.MUST_HAVE_TITLES.get(bnum, [])}
        must_have_by_batch[bnum] = mh_keys
        for mk in mh_keys:
            must_have_title_to_batches.setdefault(mk, []).append(bnum)
        heaps[bnum] = []
        for kw in m["keywords"]:
            kw_to_batches.setdefault(kw, []).append(bnum)

    existing_title_keys = {k for k in seen_dedup_keys if k.startswith("t:")}
    existing_body_fps = {k for k in seen_dedup_keys if k.startswith("b:")}
    whitelist_active_batches: Set[int] = set()
    allowed_title_to_batches: Dict[str, List[int]] = {}
    fallback_kw_batches: Set[int] = set()
    for bnum in batch_nums:
        wl = (allowed_titles_by_batch or {}).get(bnum)
        if wl and len(wl) >= 20:
            whitelist_active_batches.add(bnum)
            for wt in wl:
                allowed_title_to_batches.setdefault(wt, []).append(bnum)
        else:
            fallback_kw_batches.add(bnum)
    simple_accepted_titles_by_batch: Dict[int, Set[str]] = {b: set() for b in batch_nums}
    seq = 0
    scanned = 0
    accepted_candidates = 0

    def _consume_stream(stream_iter: Iterable[Tuple[str, str, str]], source_tag: str) -> None:
        nonlocal seq, scanned, accepted_candidates
        is_simple = source_tag == "simple_wiki"
        for title, raw_text, url in stream_iter:
            scanned += 1
            if max_articles_scanned is not None and scanned > max_articles_scanned:
                break
            if not title or not raw_text:
                continue
            if len(raw_text) < 2800:
                continue
            if auto_curated_levels.is_junk_wiki_title(title):
                continue
            tk = curated_levels.normalize_title_key(title)
            if tk in existing_title_keys:
                continue

            iconic_batches = must_have_title_to_batches.get(tk) or []
            whitelisted_batches = allowed_title_to_batches.get(tk) or []
            title_low = title.lower()
            lead_low = raw_text[:700].lower()

            # Fast candidate batch pruning:
            # - Whitelisted batches accept ONLY exact Category-verified or iconic titles (ZERO homonym leaks!)
            # - Fallback batches (only when --no-seed-categories or < 20 titles) use inverted keyword index
            hit_batches: Set[int] = set(iconic_batches)
            hit_batches.update(whitelisted_batches)
            if fallback_kw_batches:
                for tok in TOKEN_RE.findall(title_low + " " + lead_low):
                    b_list = kw_to_batches.get(tok)
                    if b_list:
                        for b in b_list:
                            if b in fallback_kw_batches:
                                hit_batches.add(b)
            if not hit_batches:
                continue

            body_sample_low = raw_text[:3500].lower()
            best_batch: Optional[int] = None
            best_score = 0.0
            best_fill_ratio = 999.0
            best_is_iconic = False

            for bnum in hit_batches:
                # Simple English Wikipedia pass serves ONLY Tier 1 `simple_wiki_first` batches
                if is_simple and source_pref_by_batch[bnum] != "simple_wiki_first":
                    continue
                if not is_simple and tk in simple_accepted_titles_by_batch[bnum]:
                    continue
                if auto_curated_levels.is_junk_wiki_title(title, batch_num=bnum):
                    continue
                is_iconic = bnum in iconic_batches
                is_whitelisted = bnum in whitelisted_batches
                if bnum in whitelist_active_batches and not (is_iconic or is_whitelisted):
                    continue
                off_topic, _ = auto_curated_levels.is_off_topic_for_batch(title, raw_text[:1200], bnum)
                if off_topic:
                    continue
                score = score_article_for_batch(title_low, lead_low, body_sample_low, matchers[bnum])
                if is_iconic:
                    score = max(score, 12.0) + 40.0
                elif is_whitelisted:
                    # Category-verified articles start with a clean solid base score
                    score = max(score, 10.0) + 12.0
                elif score < 5.5:
                    continue
                if is_simple:
                    # Gentle tiebreaker (NOT +10.0!) so Simple Wiki wins for the same on-topic article
                    score += 3.0
                cap = heap_cap_by_batch[bnum]
                fill_ratio = len(heaps[bnum]) / float(cap)
                if (is_iconic and not best_is_iconic) or score > best_score + 0.8 or (
                    abs(score - best_score) <= 0.8 and fill_ratio < best_fill_ratio
                ):
                    best_score = score
                    best_batch = bnum
                    best_fill_ratio = fill_ratio
                    best_is_iconic = is_iconic

            if best_batch is None:
                continue

            cap = heap_cap_by_batch[best_batch]
            heap = heaps[best_batch]
            if len(heap) >= cap and best_score <= heap[0][0]:
                continue

            cleaned = clean_prose_fn(raw_text, False).strip()
            if not cleaned:
                continue
            off_topic_clean, _ = auto_curated_levels.is_off_topic_for_batch(title, cleaned[:1200], best_batch)
            if off_topic_clean:
                continue
            ok, _, wc, _ = auto_curated_levels._check_single_article_quality(
                title,
                cleaned,
                min_words=min_comp_words_by_batch[best_batch],
                content_rule=content_rule_by_batch[best_batch],
            )
            if not ok:
                continue
            bfp = curated_levels.body_fingerprint(cleaned)
            if bfp in existing_body_fps:
                continue

            readability = auto_curated_levels.compute_kid_readability_score(cleaned, freq_ranks)
            # Bonus points for readable prose (Tier 1) and solid length matching batch tier
            read_bonus = (readability / 100.0) * 8.0 if source_pref_by_batch[best_batch] == "simple_wiki_first" else 0.0
            len_bonus = (
                min(3.0, wc / 2500.0)
                if needs_stitch_by_batch[best_batch]
                else (1.5 if wc >= min_comp_words_by_batch[best_batch] * 1.15 else 0.0)
            )
            final_score = round(best_score + read_bonus + len_bonus, 4)
            default_host = "simple.wikipedia.org" if is_simple else "en.wikipedia.org"
            seq += 1
            item = (
                final_score,
                seq,
                title.strip(),
                cleaned,
                url or f"https://{default_host}/wiki/{title.replace(' ', '_')}",
                wc,
                best_is_iconic,
                readability,
                source_tag,
            )
            if len(heap) < cap:
                heapq.heappush(heap, item)
                accepted_candidates += 1
                if is_simple:
                    simple_accepted_titles_by_batch[best_batch].add(tk)
            elif final_score > heap[0][0]:
                heapq.heapreplace(heap, item)
                if is_simple:
                    simple_accepted_titles_by_batch[best_batch].add(tk)

    if simple_row_iter is not None:
        _consume_stream(simple_row_iter, "simple_wiki")
    _consume_stream(row_iter, "en_wiki")

    # Assemble each batch cleanly using exact same maturity sort + same-topic stitching as Engine 2!
    all_levels: Dict[int, Dict[str, Any]] = {}
    reports_by_batch: Dict[int, Dict[str, Any]] = {}
    used_titles = set(existing_title_keys)
    used_fps = set(existing_body_fps)

    for bnum in batch_nums:
        heading, theme, _, _ = topic_harvest_configs.TOPIC_HARVEST_CONFIGS[bnum]
        start_lvl = (bnum - 1) * curated_levels.BATCH_SIZE + 1
        end_lvl = bnum * curated_levels.BATCH_SIZE
        targets = targets_by_batch[bnum]
        batch_max_target = max(targets)

        pool_items: List[Dict[str, Any]] = []
        seen_local_t: Set[str] = set()
        seen_local_b: Set[str] = set()
        for final_score, _, title, body, url, wc, iconic, readability, src_tag in sorted(
            heaps[bnum], key=lambda x: (-int(x[6]), -x[0], -x[7], -x[5])
        ):
            tk = curated_levels.normalize_title_key(title)
            bfp = curated_levels.body_fingerprint(body)
            if tk in used_titles or tk in seen_local_t or bfp in used_fps or bfp in seen_local_b:
                continue
            seen_local_t.add(tk)
            seen_local_b.add(bfp)
            pool_items.append({
                "title": title,
                "body": body,
                "wordCount": wc,
                "sourceUrls": [url] if url else [],
                "titleKey": tk,
                "bodyFp": bfp,
                "relevanceScore": final_score,
                "iconic": bool(iconic),
                "readabilityScore": float(readability),
                "source": src_tag,
            })

        working_pool = list(pool_items)
        built_items: List[Dict[str, Any]] = []
        stitched_count = 0
        local_used_t: Set[str] = set()
        local_used_b: Set[str] = set()

        for _ in range(curated_levels.BATCH_SIZE):
            min_allowed = max(100, int(round(batch_max_target * min_word_ratio)))
            max_allowed = max(min_allowed, int(round(batch_max_target * max_word_ratio)))

            picked_idx: Optional[int] = None
            for p_idx, cand in enumerate(working_pool):
                if cand["titleKey"] in local_used_t or cand["bodyFp"] in local_used_b:
                    continue
                if cand["wordCount"] >= min_allowed:
                    picked_idx = p_idx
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
                local_used_t.add(primary["titleKey"])
                local_used_b.add(primary["bodyFp"])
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

            primary_idx: Optional[int] = None
            for p_idx, cand in enumerate(working_pool):
                if cand["titleKey"] not in local_used_t and cand["bodyFp"] not in local_used_b:
                    primary_idx = p_idx
                    break
            if primary_idx is None:
                break
            primary = working_pool.pop(primary_idx)
            bundle = auto_curated_levels._stitch_same_topic_bundle(
                primary=primary,
                spare_pool=working_pool,
                target_min=min_allowed,
                target_max=max_allowed,
                trim_fn=trim_fn,
                used_title_keys=local_used_t,
                used_body_fps=local_used_b,
            )
            if bundle is not None:
                bundle["iconic"] = bool(primary.get("iconic", False))
                bundle["readabilityScore"] = float(primary.get("readabilityScore", 0.0))
                bundle["source"] = str(primary.get("source", "en_wiki"))
                stitched_count += 1
                built_items.append(bundle)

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
                "readabilityScore": round(float(item.get("readabilityScore", 0.0)), 2),
                "iconic": bool(item.get("iconic", False)),
                "source": str(item.get("source", "en_wiki")),
                "status": "PASS",
                "sourceUrls": item["sourceUrls"],
            })

        all_passed = len(assigned) == curated_levels.BATCH_SIZE
        if all_passed:
            all_levels.update(assigned)
            used_titles.update(local_used_t)
            used_fps.update(local_used_b)

        iconic_selected = sum(1 for s in slot_rows if s.get("iconic"))
        simple_count = sum(1 for s in slot_rows if s.get("source") == "simple_wiki")
        avg_read = round(sum(float(s.get("readabilityScore", 0.0)) for s in slot_rows) / max(1, len(slot_rows)), 2) if slot_rows else 0.0

        reports_by_batch[bnum] = {
            "batchNumber": bnum,
            "heading": heading,
            "theme": theme,
            "startLevel": start_lvl,
            "endLevel": end_lvl,
            "mode": "parquet_harvest",
            "sourcePreference": source_pref_by_batch[bnum],
            "contentRule": content_rule_by_batch[bnum],
            "scannedArticles": scanned,
            "verifiedPoolSize": len(pool_items),
            "stitchedLevels": stitched_count,
            "iconicSelectedCount": iconic_selected,
            "simpleWikiCount": simple_count,
            "avgReadabilityScore": avg_read,
            "passedCount": len(assigned),
            "failedCount": curated_levels.BATCH_SIZE - len(assigned),
            "totalCount": curated_levels.BATCH_SIZE,
            "allPassed": all_passed,
            "slots": slot_rows,
        }

    return all_levels, reports_by_batch, used_titles | used_fps


def _iter_hf_parquet_rows(
    max_shards: int,
    cache_dir: Path,
    subdir: str = HF_SUBDIR,
    total_shards: int = TOTAL_SHARDS,
) -> Iterable[Tuple[str, str, str]]:
    """
    Download one `wikimedia/wikipedia` Parquet shard at a time,
    yield `(title, text, url)` rows, and delete the shard immediately afterward
    so runner disk stays well under 1 GB.
    """
    import pyarrow.parquet as pq  # type: ignore
    from huggingface_hub import hf_hub_download  # type: ignore

    cache_dir.mkdir(parents=True, exist_ok=True)
    count = max(1, min(total_shards, int(max_shards)))
    for idx in range(count):
        filename = f"{subdir}/train-{idx:05d}-of-{total_shards:05d}.parquet"
        t0 = time.time()
        print(f"[parquet] Downloading shard {idx + 1}/{count}: {filename} ...", flush=True)
        local_path = Path(
            hf_hub_download(
                repo_id=HF_DATASET_REPO,
                filename=filename,
                repo_type="dataset",
                local_dir=str(cache_dir),
            )
        )
        rows_in_shard = 0
        try:
            pf = pq.ParquetFile(local_path)
            for rg_batch in pf.iter_batches(batch_size=1024, columns=["title", "text", "url"]):
                titles = rg_batch.column("title").to_pylist()
                texts = rg_batch.column("text").to_pylist()
                urls = rg_batch.column("url").to_pylist()
                for t, txt, u in zip(titles, texts, urls):
                    rows_in_shard += 1
                    yield (str(t or ""), str(txt or ""), str(u or ""))
        finally:
            try:
                if local_path.is_file():
                    local_path.unlink()
                # Also remove HF local_dir symlink target if distinct
                real = local_path.resolve()
                if real.is_file() and str(real).startswith(str(cache_dir.resolve())):
                    real.unlink()
            except Exception:
                pass
        print(
            f"[parquet] Scanned shard {idx + 1}/{count} ({rows_in_shard:,} rows) in {time.time() - t0:.1f}s",
            flush=True,
        )


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Engine 1: Clean Wikipedia Parquet single-pass harvester (zero HTTP 429 rate limits)."
    )
    parser.add_argument("--batch-start", type=int, default=1, help="Start batch (1..100)")
    parser.add_argument("--batch-end", type=int, default=100, help="End batch inclusive (1..100)")
    parser.add_argument("--max-shards", type=int, default=TOTAL_SHARDS, help="Max Parquet shards to scan (1..41, default: 41)")
    parser.add_argument("--include-simple-wiki", action="store_true", help="Scan Simple English Wikipedia first for Tier 1 readability")
    parser.add_argument("--seed-categories", action="store_true", default=True, help="Fetch exact Wikipedia Category title whitelists before Parquet scan (default: on)")
    parser.add_argument("--no-seed-categories", action="store_true", help="Disable Category title whitelisting (use keyword fallback only)")
    parser.add_argument("--dedup-all-cdn", action="store_true", help="Seed dedup from all existing CDN batches outside batch_start..batch_end")
    parser.add_argument("--wordfreq-bin", default="app/src/main/assets/word_freq.bin")
    parser.add_argument("--out-cdn", required=True, help="CDN repo output directory")
    parser.add_argument("--preserve-manifest", help="Existing manifest.json to preserve dict/news/topics/daily/other batches")
    parser.add_argument("--audit-dir", help="Directory to write audit_batch_XXX.json reports (never committed to CDN)")
    parser.add_argument("--cache-dir", default="/tmp/wiki_parquet_cache", help="Temp directory for 1-shard-at-a-time streaming")
    parser.add_argument("--content-version", default=dt.datetime.now(dt.timezone.utc).strftime("%Y.%m.%d.1"))
    parser.add_argument("--print-titles", action="store_true")
    parser.add_argument("--allow-partial", action="store_true", help="Write passing batches even if some batches fall short")
    args = parser.parse_args(argv)

    if not (1 <= args.batch_start <= args.batch_end <= 100):
        parser.error("Require 1 <= --batch-start <= --batch-end <= 100")

    repo_root = Path(__file__).resolve().parents[2]
    wf_path = Path(args.wordfreq_bin)
    if not wf_path.is_absolute():
        wf_path = repo_root / wf_path
    freq_ranks = levels_fetcher.load_word_freq_ranks(wf_path)
    print(f"[parquet] Loaded {len(freq_ranks):,} frequency ranks from {wf_path}", flush=True)

    out_cdn = Path(args.out_cdn)
    seen_dedup_keys: Set[str] = set()
    sel_start = (args.batch_start - 1) * curated_levels.BATCH_SIZE + 1
    sel_end = args.batch_end * curated_levels.BATCH_SIZE
    # v2 unlocked Batch 1..2: only seed existing CDN batches when refilling a gap batch (`--dedup-all-cdn`).
    if args.dedup_all_cdn:
        seeded = levels_fetcher.seed_seen_keys_from_existing_batches(
            out_cdn, seen_dedup_keys, skip_level_range=(sel_start, sel_end)
        )
        if seeded:
            print(f"[parquet] Seeded {seeded} existing CDN fingerprints outside {sel_start}..{sel_end}", flush=True)

    batch_nums = list(range(args.batch_start, args.batch_end + 1))
    needs_simple = args.include_simple_wiki and any(
        topic_harvest_configs.SOURCE_PREFERENCES.get(b) == "simple_wiki_first" for b in batch_nums
    )
    print(
        f"[parquet] Harvesting {len(batch_nums)} batch(es) ({args.batch_start}..{args.batch_end}) "
        f"from {HF_DATASET_REPO}/{HF_SUBDIR} (max_shards={args.max_shards}, simple_wiki={needs_simple}) ...",
        flush=True,
    )

    simple_iter = (
        _iter_hf_parquet_rows(
            max_shards=TOTAL_SIMPLE_SHARDS,
            cache_dir=Path(args.cache_dir) / "simple",
            subdir=HF_SIMPLE_SUBDIR,
            total_shards=TOTAL_SIMPLE_SHARDS,
        )
        if needs_simple
        else None
    )

    allowed_titles_by_batch: Optional[Dict[int, Set[str]]] = None
    if args.seed_categories and not args.no_seed_categories:
        print(
            f"[cats] Building Wikipedia Category title whitelists for batches {args.batch_start}..{args.batch_end} "
            "(metadata only, zero article-text fetches) ...",
            flush=True,
        )
        allowed_titles_by_batch = fetch_category_whitelist_for_batches(
            batch_nums=batch_nums,
            http_get_json=levels_fetcher._http_get_json,
        )

    all_levels, reports, _ = harvest_batches_from_rows(
        batch_nums=batch_nums,
        row_iter=_iter_hf_parquet_rows(max_shards=args.max_shards, cache_dir=Path(args.cache_dir)),
        seen_dedup_keys=seen_dedup_keys,
        freq_ranks=freq_ranks,
        trim_fn=levels_fetcher.trim_to_word_window,
        score_maturity_fn=levels_fetcher.compute_reading_maturity,
        clean_prose_fn=levels_fetcher.clean_level_prose,
        simple_row_iter=simple_iter,
        allowed_titles_by_batch=allowed_titles_by_batch,
    )

    audit_dir = Path(args.audit_dir) if args.audit_dir else Path(args.cache_dir) / "audits"
    failed_batches: List[int] = []
    for bnum in batch_nums:
        rep = reports[bnum]
        auto_curated_levels.print_harvest_summary(rep, print_all_titles=args.print_titles)
        curated_levels.write_audit_report(rep, audit_dir)
        if not rep["allPassed"]:
            failed_batches.append(bnum)

    audit_dir.mkdir(parents=True, exist_ok=True)
    (audit_dir / "incomplete_batches.json").write_text(
        json.dumps({"incompleteBatches": failed_batches}, indent=2) + "\n",
        encoding="utf-8",
    )

    if failed_batches and not args.allow_partial:
        print(
            f"[error] Parquet harvest left {len(failed_batches)} incomplete batch(es): {failed_batches}. "
            "Use more shards or fallback to Engine 2 API.",
            file=sys.stderr,
        )
        return 1

    if not all_levels:
        print("[error] Zero complete batches harvested.", file=sys.stderr)
        return 1

    preserved_manifest: Optional[Dict[str, Any]] = None
    if args.preserve_manifest and Path(args.preserve_manifest).is_file():
        preserved_manifest = json.loads(Path(args.preserve_manifest).read_text(encoding="utf-8"))

    clean_levels_for_cdn = {
        lvl: {
            "level": int(item["level"]),
            "title": str(item["title"]),
            "theme": str(item.get("theme") or "MIXED"),
            "wordCount": int(item["wordCount"]),
            "body": str(item["body"]),
            "handcraftedClues": dict(item.get("handcraftedClues") or {}),
        }
        for lvl, item in all_levels.items()
    }
    manifest, _, written_ids = cdn_base.shard_and_write_packs(
        out_dir=out_cdn,
        dict_store={},
        levels_by_num=clean_levels_for_cdn,
        content_version=args.content_version,
        preserved_manifest=preserved_manifest,
    )
    cdn_base.validate_output_directory(out_cdn, written_level_ids=written_ids)
    print(
        f"[parquet] Packed {len(written_ids)} complete level batch(es) into {out_cdn} "
        f"(total manifest levelBatches={len(manifest['levelBatches'])}, incomplete={failed_batches})",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
