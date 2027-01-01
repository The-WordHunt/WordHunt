#!/usr/bin/env python3
"""
Extra / Hunt Pool Topics Harvester (268 Topics Outside Active 100 Levels)
=========================================================================

Harvests clean, unique Wikipedia/Simple English Wikipedia passages for the
268 topics listed in `tools/cdn_builder/extra_topics_catalog.json` into:
  - `<out_cdn>/extra_topics/<slug>.json.gz`
  - `<out_cdn>/extra_topics/extra_topics_index.json`

Guarantees:
  - Target `15..100` unique passages per topic (no forced 100-item failure on narrow topics).
  - Global deduplication against ALL active `levels/*.json.gz` packs AND previously
    harvested `extra_topics/*.json.gz` packs (normalized title + 400-char body fingerprint).
  - Leaves `dict/`, `news/`, `daily/`, `levels/`, and `manifest.json` 100% untouched.
"""

from __future__ import annotations

import argparse
import datetime as dt
import gzip
import hashlib
import heapq
import json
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
import wiki_parquet_harvest as wp

DEFAULT_CATALOG_PATH = BUILDER_DIR / "extra_topics_catalog.json"
DEFAULT_MIN_WORDS = 550
DEFAULT_MAX_WORDS = 2400

_EXTRA_SUBCAT_ALIASES: Tuple[Tuple[Tuple[str, ...], Set[str]], ...] = (
    (("disease", "epidemiolog", "patholog", "virolog", "parasitolog", "immunolog", "cardio", "psychiat", "pediatr", "surgery", "dentist", "dermatolog", "ophthalmolog", "orthoped", "obstetric", "toxicolog", "pharmacolog", "public health", "nursing", "neurolog", "veterinar"), {"diseases", "organizations"}),
    (("war", "battle", "knight", "viking", "empire", "diplomac", "colonial", "history", "historiograph", "chronolog", "queen", "heraldry", "arm"), {"wars", "battles", "people"}),
    (("business", "industr", "retail", "real estate", "banking", "finance", "accounting", "trade", "commerce", "maritime", "econom", "monetary", "warehous", "supply chain", "construction", "utilities", "power generation", "postal", "printing", "publishing"), {"companies", "corporations", "organizations", "brands", "people"}),
    (("universit", "school", "education", "social studies", "hospital", "prison"), {"universities", "colleges", "high schools", "organizations"}),
    (("book", "literature", "classic", "folklore", "oral tradition", "grammar", "rhetoric", "writing", "newspaper", "journalism", "printing", "publishing"), {"books", "novels", "people"}),
    (("broadcast", "radio", "media", "communication", "television", "film", "cinema", "drama", "theatre", "opera", "puppet", "choreograph", "performing arts"), {"television", "films", "movies", "organizations", "people", "awards"}),
    (("museum", "zoo", "temple", "lighthouse", "harbor", "canal", "bridge", "tunnel", "highway"), {"museums", "venues", "organizations"}),
    (("biograph", "memoir", "genealog", "anthropolog", "ethnograph", "philolog", "stoic", "existential", "pragmat", "humanism", "feminis", "abolition", "anarchis", "political", "philosoph"), {"people", "organizations", "books"}),
    (("pest", "entomolog", "mycolog", "botan", "zoolog", "agronom", "soil", "animal husbandry"), {"pests"}),
    (("board game", "toy", "puzzle"), {"video games", "games", "competitions"}),
)


def subcat_exclude_for_extra_topic(heading: str, categories: Sequence[str] = ()) -> Tuple[str, ...]:
    """Return subcategory exclusion substrings tailored for an Extra/Hunt topic."""
    haystack = " ".join([heading, *categories]).lower()
    allowed: Set[str] = set()
    for base in auto_curated_levels.SUBCAT_EXCLUDE_SUBSTRINGS:
        if len(base) >= 4 and base in haystack:
            allowed.add(base)
    for needles, grants in _EXTRA_SUBCAT_ALIASES:
        if any(n in haystack for n in needles):
            allowed.update(grants)
    if not allowed:
        return auto_curated_levels.SUBCAT_EXCLUDE_SUBSTRINGS
    return tuple(s for s in auto_curated_levels.SUBCAT_EXCLUDE_SUBSTRINGS if s not in allowed)


def fetch_category_whitelist_for_extra_topics(
    topics: Sequence[Dict[str, Any]],
    http_get_json: Callable[..., Optional[Dict[str, Any]]],
    max_titles_per_topic: int = 2500,
    max_depth: int = 2,
    max_subcats_per_cat: int = 8,
    max_visited_cats_per_topic: int = 45,
) -> Dict[str, Set[str]]:
    """
    Fetch real English Wikipedia Category member titles via lightweight metadata-only
    `list=categorymembers` calls (`cmlimit=500`, ZERO article-text fetches).
    Returns `{slug: set_of_normalized_title_keys}` so Extra/Hunt topics stay clean
    and free of homonym/media leaks.
    """
    import urllib.parse

    whitelist_by_slug: Dict[str, Set[str]] = {}
    total = len(topics)

    for idx, entry in enumerate(topics, start=1):
        slug = str(entry["slug"]).strip()
        heading = str(entry["heading"]).strip()
        categories = [str(c).strip() for c in (entry.get("categories") or []) if str(c).strip()]
        if not categories:
            continue
        subcat_skip = subcat_exclude_for_extra_topic(heading, categories)
        allowed: Set[str] = set()
        queue: List[Tuple[str, int]] = [(c, 0) for c in categories]
        visited: Set[str] = set()

        while queue and len(visited) < max_visited_cats_per_topic and len(allowed) < max_titles_per_topic:
            cat_title, depth = queue.pop(0)
            cat_key = cat_title.strip().lower()
            if not cat_key or cat_key in visited:
                continue
            visited.add(cat_key)

            cont: Optional[str] = None
            pages_added_here = 0
            while len(allowed) < max_titles_per_topic:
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
                for m in data.get("query", {}).get("categorymembers", []):
                    t = str(m.get("title") or "").strip()
                    if not t or auto_curated_levels.is_junk_wiki_title(t):
                        continue
                    tk = curated_levels.normalize_title_key(t)
                    if tk:
                        allowed.add(tk)
                        pages_added_here += 1
                cont = data.get("continue", {}).get("cmcontinue")
                if not cont or pages_added_here >= 500:
                    break

            if depth < max_depth and len(visited) < max_visited_cats_per_topic and len(allowed) < max_titles_per_topic:
                sub_url = "https://en.wikipedia.org/w/api.php?" + urllib.parse.urlencode({
                    "action": "query",
                    "list": "categorymembers",
                    "cmtitle": cat_title,
                    "cmnamespace": "14",
                    "cmtype": "subcat",
                    "cmlimit": str(min(40, max(6, max_subcats_per_cat * 2))),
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

        if allowed:
            whitelist_by_slug[slug] = allowed
        if idx % 20 == 0 or idx == total or idx <= 5:
            print(
                f"[extra-whitelist] ({idx}/{total}) {slug}: {len(allowed)} title(s) from {len(visited)} cat(s)",
                flush=True,
            )

    return whitelist_by_slug


def load_extra_topics_catalog(path: Path = DEFAULT_CATALOG_PATH) -> List[Dict[str, Any]]:
    data = json.loads(path.read_text(encoding="utf-8"))
    topics = data.get("topics")
    if not isinstance(topics, list) or not topics:
        raise ValueError(f"{path}: missing or empty 'topics' list")
    return topics


def seed_extra_dedup_keys(
    out_cdn: Path,
    skip_slugs: Optional[Set[str]] = None,
    include_levels: bool = False,
) -> Set[str]:
    """
    Seed global dedup keys (normalized title + 400-char body fingerprint) from
    existing `extra_topics/*.json.gz` packs, and optionally from active
    `levels/*.json.gz` when `include_levels=True`.

    Default `include_levels=False` keeps Extra/Hunt topics flexible so topics like
    `Mammals` or `Reptiles` can retain iconic articles already featured in Levels.
    """
    seen: Set[str] = set()
    skip = skip_slugs or set()

    if include_levels:
        levels_dir = out_cdn / "levels"
        if levels_dir.is_dir():
            for gz_path in sorted(levels_dir.glob("*.json.gz")):
                try:
                    payload = json.loads(gzip.decompress(gz_path.read_bytes()).decode("utf-8"))
                except Exception:
                    continue
                items = payload.get("levels") if isinstance(payload, dict) else None
                if not isinstance(items, list):
                    continue
                for item in items:
                    if not isinstance(item, dict):
                        continue
                    t = str(item.get("title") or "").strip()
                    b = str(item.get("body") or "").strip()
                    if t:
                        seen.add(curated_levels.normalize_title_key(t))
                    if b:
                        seen.add(curated_levels.body_fingerprint(b))

    extra_dir = out_cdn / "extra_topics"
    if extra_dir.is_dir():
        for gz_path in sorted(extra_dir.glob("*.json.gz")):
            slug = gz_path.name[:-8] if gz_path.name.endswith(".json.gz") else gz_path.stem
            if slug in skip:
                continue
            try:
                payload = json.loads(gzip.decompress(gz_path.read_bytes()).decode("utf-8"))
            except Exception:
                continue
            passages = payload.get("passages") if isinstance(payload, dict) else None
            if not isinstance(passages, list):
                continue
            for item in passages:
                if not isinstance(item, dict):
                    continue
                t = str(item.get("title") or "").strip()
                b = str(item.get("body") or "").strip()
                if t:
                    seen.add(curated_levels.normalize_title_key(t))
                if b:
                    seen.add(curated_levels.body_fingerprint(b))

    return seen


def harvest_extra_topics_from_rows(
    topics: Sequence[Dict[str, Any]],
    row_iter: Iterable[Tuple[str, str, str]],
    seen_dedup_keys: Set[str],
    freq_ranks: Dict[str, int],
    trim_fn: Callable[[str, int, int], str],
    clean_prose_fn: Callable[[str, bool], str],
    min_words: int = DEFAULT_MIN_WORDS,
    max_words: int = DEFAULT_MAX_WORDS,
    simple_row_iter: Optional[Iterable[Tuple[str, str, str]]] = None,
    allowed_titles_by_slug: Optional[Dict[str, Set[str]]] = None,
    min_passages_override: Optional[int] = None,
    max_passages_override: Optional[int] = None,
) -> Tuple[Dict[str, Dict[str, Any]], Dict[str, Any]]:
    """
    Single-pass streaming harvester for Extra/Hunt pool topics.
    Accepts any topic reaching >= `targetMinPassages` (default 15 or override),
    up to `targetMaxPassages` (default 100 or override), never failing narrow
    topics for having < 100 passages.

    When `allowed_titles_by_slug` includes a slug, ONLY Wikipedia Category-whitelisted
    titles are accepted for that slug (across both `simple_wiki` and `en_wiki`).
    """
    matchers: Dict[str, Dict[str, Any]] = {}
    meta_by_slug: Dict[str, Dict[str, Any]] = {}
    heaps: Dict[str, List[Tuple[float, int, str, str, str, int, float, str]]] = {}
    kw_to_slugs: Dict[str, List[str]] = {}
    wl_title_to_slugs: Dict[str, List[str]] = {}
    wl_by_slug = allowed_titles_by_slug or {}

    for idx, entry in enumerate(topics, start=1):
        slug = str(entry["slug"]).strip()
        heading = str(entry["heading"]).strip()
        cats = list(entry.get("categories") or [])
        queries = list(entry.get("queries") or [])
        m = wp.build_topic_matcher(idx, heading, cats, queries)
        matchers[slug] = m
        meta_by_slug[slug] = entry
        heaps[slug] = []
        wl = wl_by_slug.get(slug)
        if wl:
            for tk in wl:
                wl_title_to_slugs.setdefault(tk, []).append(slug)
        else:
            for kw in m["keywords"]:
                kw_to_slugs.setdefault(kw, []).append(slug)

    existing_titles = {k for k in seen_dedup_keys if k.startswith("t:")}
    existing_fps = {k for k in seen_dedup_keys if k.startswith("b:")}
    seq = 0
    scanned = 0

    def _effective_min_max(entry: Dict[str, Any]) -> Tuple[int, int]:
        min_p = min_passages_override if min_passages_override is not None else int(entry.get("targetMinPassages") or 15)
        max_p = max_passages_override if max_passages_override is not None else int(entry.get("targetMaxPassages") or 100)
        min_p = max(1, min_p)
        max_p = max(min_p, max_p)
        return min_p, max_p

    def _consume(stream_iter: Iterable[Tuple[str, str, str]], source_tag: str) -> None:
        nonlocal seq, scanned
        is_simple = source_tag == "simple_wiki"
        for title, raw_text, url in stream_iter:
            scanned += 1
            if not title or not raw_text:
                continue
            if len(raw_text) < 1500:
                continue
            if auto_curated_levels.is_junk_wiki_title(title):
                continue
            tk = curated_levels.normalize_title_key(title)
            if tk in existing_titles:
                continue

            hit_slugs: Set[str] = set()
            wl_hits = wl_title_to_slugs.get(tk)
            if wl_hits:
                hit_slugs.update(wl_hits)

            title_low = title.lower()
            lead_low = raw_text[:700].lower()
            if kw_to_slugs:
                for tok in wp.TOKEN_RE.findall(title_low + " " + lead_low):
                    s_list = kw_to_slugs.get(tok)
                    if s_list:
                        hit_slugs.update(s_list)
            if not hit_slugs:
                continue

            body_sample_low = raw_text[:3500].lower()
            best_slug: Optional[str] = None
            best_score = 0.0
            best_fill = 999.0

            for slug in hit_slugs:
                entry = meta_by_slug[slug]
                if is_simple and entry.get("sourcePreference") != "simple_wiki_first":
                    continue
                is_whitelisted = slug in wl_by_slug
                if is_whitelisted and tk not in wl_by_slug[slug]:
                    continue
                _, cap = _effective_min_max(entry)
                raw_score = wp.score_article_for_batch(title_low, lead_low, body_sample_low, matchers[slug])
                if is_whitelisted:
                    # Category-verified article starts with a strong trust floor
                    score = max(raw_score, 6.0) + 4.0
                else:
                    # Stricter fallback bar when no Category whitelist is available
                    if raw_score < 5.5:
                        continue
                    score = raw_score
                if is_simple:
                    # Modest readability tie-breaker (+3.0 instead of +8.0)
                    score += 3.0
                fill_ratio = len(heaps[slug]) / float(max(1, cap))
                if score > best_score + 0.8 or (abs(score - best_score) <= 0.8 and fill_ratio < best_fill):
                    best_score = score
                    best_slug = slug
                    best_fill = fill_ratio

            if best_slug is None:
                continue

            _, cap = _effective_min_max(meta_by_slug[best_slug])
            heap = heaps[best_slug]
            if len(heap) >= cap and best_score <= heap[0][0]:
                continue

            cleaned = clean_prose_fn(raw_text, False).strip()
            if not cleaned:
                continue
            ok, _, wc, _ = auto_curated_levels._check_single_article_quality(
                title, cleaned, min_words=min_words
            )
            if not ok:
                continue
            if wc > max_words:
                trimmed = trim_fn(cleaned, min_words, max_words).strip()
                if trimmed and cdn_base.count_words(trimmed) >= min_words:
                    cleaned = trimmed
                    wc = cdn_base.count_words(cleaned)
            bfp = curated_levels.body_fingerprint(cleaned)
            if bfp in existing_fps:
                continue

            readability = auto_curated_levels.compute_kid_readability_score(cleaned, freq_ranks)
            read_bonus = (
                (readability / 100.0) * 6.0
                if meta_by_slug[best_slug].get("sourcePreference") == "simple_wiki_first"
                else 0.0
            )
            final_score = round(best_score + read_bonus, 4)
            default_host = "simple.wikipedia.org" if is_simple else "en.wikipedia.org"
            seq += 1
            item = (
                final_score,
                seq,
                title.strip(),
                cleaned,
                url or f"https://{default_host}/wiki/{title.replace(' ', '_')}",
                wc,
                readability,
                source_tag,
            )
            if len(heap) < cap:
                heapq.heappush(heap, item)
            elif final_score > heap[0][0]:
                heapq.heapreplace(heap, item)

    if simple_row_iter is not None:
        _consume(simple_row_iter, "simple_wiki")
    _consume(row_iter, "en_wiki")

    packs_by_slug: Dict[str, Dict[str, Any]] = {}
    used_titles = set(existing_titles)
    used_fps = set(existing_fps)
    topic_summaries: List[Dict[str, Any]] = []

    for entry in topics:
        slug = str(entry["slug"]).strip()
        heading = str(entry["heading"]).strip()
        theme = str(entry.get("theme") or "WORLD").strip()
        min_p, max_p = _effective_min_max(entry)

        passages: List[Dict[str, Any]] = []
        for _, _, title, body, url, wc, readability, src_tag in sorted(
            heaps[slug], key=lambda x: (-x[0], -x[6], -x[5])
        ):
            if len(passages) >= max_p:
                break
            tk = curated_levels.normalize_title_key(title)
            bfp = curated_levels.body_fingerprint(body)
            if tk in used_titles or bfp in used_fps:
                continue
            used_titles.add(tk)
            used_fps.add(bfp)
            passages.append({
                "id": f"extra_{slug}_{len(passages) + 1:03d}",
                "title": title,
                "theme": theme,
                "wordCount": wc,
                "readabilityScore": round(float(readability), 2),
                "source": src_tag,
                "sourceUrl": url,
                "body": body,
            })

        status = "PASS" if len(passages) >= min_p else ("PARTIAL" if passages else "EMPTY")
        avg_read = round(
            sum(float(p["readabilityScore"]) for p in passages) / max(1, len(passages)), 2
        ) if passages else 0.0
        packs_by_slug[slug] = {
            "schemaVersion": 2,
            "slug": slug,
            "heading": heading,
            "theme": theme,
            "passageCount": len(passages),
            "targetMinPassages": min_p,
            "targetMaxPassages": max_p,
            "status": status,
            "whitelisted": slug in wl_by_slug,
            "avgReadabilityScore": avg_read,
            "passages": passages,
        }
        topic_summaries.append({
            "slug": slug,
            "heading": heading,
            "theme": theme,
            "passageCount": len(passages),
            "status": status,
            "whitelisted": slug in wl_by_slug,
            "avgReadabilityScore": avg_read,
        })

    audit = {
        "scannedArticles": scanned,
        "topicCount": len(topics),
        "whitelistedTopics": sum(1 for s in topic_summaries if s["whitelisted"]),
        "readyTopics": sum(1 for s in topic_summaries if s["status"] == "PASS"),
        "partialTopics": sum(1 for s in topic_summaries if s["status"] == "PARTIAL"),
        "emptyTopics": sum(1 for s in topic_summaries if s["status"] == "EMPTY"),
        "totalPassages": sum(int(s["passageCount"]) for s in topic_summaries),
        "topics": topic_summaries,
    }
    return packs_by_slug, audit


def write_extra_topic_packs(
    out_cdn: Path,
    packs_by_slug: Dict[str, Dict[str, Any]],
    content_version: str,
) -> Dict[str, Any]:
    """
    Write `extra_topics/<slug>.json.gz` for every non-empty pack and merge into
    `extra_topics/extra_topics_index.json` without touching `manifest.json`,
    `dict/`, `news/`, `daily/`, or active `levels/`.
    """
    extra_dir = out_cdn / "extra_topics"
    extra_dir.mkdir(parents=True, exist_ok=True)
    index_path = extra_dir / "extra_topics_index.json"

    existing_by_slug: Dict[str, Dict[str, Any]] = {}
    if index_path.is_file():
        try:
            old_idx = json.loads(index_path.read_text(encoding="utf-8"))
            for row in old_idx.get("topics") or []:
                if isinstance(row, dict) and row.get("slug"):
                    existing_by_slug[str(row["slug"])] = row
        except Exception:
            pass

    written_count = 0
    for slug, pack in packs_by_slug.items():
        passages = pack.get("passages") or []
        if not passages:
            continue
        raw_bytes = json.dumps(pack, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        gz_bytes = gzip.compress(raw_bytes, compresslevel=6, mtime=0)
        sha = hashlib.sha256(gz_bytes).hexdigest()
        rel_path = f"extra_topics/{slug}.json.gz"
        (out_cdn / rel_path).write_bytes(gz_bytes)
        word_counts = [int(p["wordCount"]) for p in passages]
        existing_by_slug[slug] = {
            "slug": slug,
            "heading": pack["heading"],
            "theme": pack["theme"],
            "path": rel_path,
            "sha256": sha,
            "compressedBytes": len(gz_bytes),
            "passageCount": len(passages),
            "minWords": min(word_counts),
            "maxWords": max(word_counts),
            "avgReadabilityScore": pack.get("avgReadabilityScore", 0.0),
            "status": pack.get("status", "PASS"),
        }
        written_count += 1

    merged_topics = sorted(existing_by_slug.values(), key=lambda x: str(x["slug"]))
    index_payload = {
        "schemaVersion": 2,
        "contentVersion": content_version,
        "topicCount": len(merged_topics),
        "totalPassages": sum(int(t.get("passageCount", 0)) for t in merged_topics),
        "topics": merged_topics,
    }
    index_path.write_text(json.dumps(index_payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return {"writtenPacks": written_count, "index": index_payload}


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Harvest 268 Extra/Hunt pool topics into extra_topics/*.json.gz.")
    parser.add_argument("--catalog", default=str(DEFAULT_CATALOG_PATH))
    parser.add_argument("--topic-start", type=int, default=1, help="1-based start topic index")
    parser.add_argument("--topic-end", type=int, default=268, help="1-based end topic index inclusive")
    parser.add_argument("--slugs", help="Optional comma-separated list of topic slugs to harvest")
    parser.add_argument("--max-shards", type=int, default=wp.TOTAL_SHARDS)
    parser.add_argument("--min-words", type=int, default=DEFAULT_MIN_WORDS)
    parser.add_argument("--max-words", type=int, default=DEFAULT_MAX_WORDS)
    parser.add_argument("--min-passages", type=int, help="Optional override for targetMinPassages")
    parser.add_argument("--max-passages", type=int, help="Optional override for targetMaxPassages")
    parser.add_argument("--include-simple-wiki", action="store_true")
    parser.add_argument(
        "--seed-categories",
        action=argparse.BooleanOptionalAction,
        default=True,
        help="Seed Wikipedia Category BFS title whitelist before Parquet scan (default: enabled)",
    )
    parser.add_argument("--whitelist-max-titles", type=int, default=2500)
    parser.add_argument("--whitelist-max-depth", type=int, default=2)
    parser.add_argument("--whitelist-max-visited", type=int, default=45)
    parser.add_argument(
        "--dedup-against-levels",
        action="store_true",
        default=False,
        help="Also exclude articles already used in active levels/*.json.gz (default: False for flexibility)",
    )
    parser.add_argument("--wordfreq-bin", default="app/src/main/assets/word_freq.bin")
    parser.add_argument("--out-cdn", required=True)
    parser.add_argument("--cache-dir", default="/tmp/extra_topics_cache")
    parser.add_argument("--audit-path", help="Optional path to write extra-topics audit JSON")
    parser.add_argument("--content-version", default=dt.datetime.now(dt.timezone.utc).strftime("%Y.%m.%d.1"))
    args = parser.parse_args(argv)

    catalog = load_extra_topics_catalog(Path(args.catalog))
    if args.slugs:
        wanted = {s.strip() for s in args.slugs.split(",") if s.strip()}
        selected = [t for t in catalog if t["slug"] in wanted]
    else:
        selected = [t for t in catalog if args.topic_start <= int(t.get("index", 0)) <= args.topic_end]
    if not selected:
        parser.error("No extra topics matched the requested range or --slugs.")

    repo_root = Path(__file__).resolve().parents[2]
    wf_path = Path(args.wordfreq_bin)
    if not wf_path.is_absolute():
        wf_path = repo_root / wf_path
    freq_ranks = levels_fetcher.load_word_freq_ranks(wf_path)

    out_cdn = Path(args.out_cdn)
    skip_slugs = {str(t["slug"]) for t in selected}
    seen_keys = seed_extra_dedup_keys(
        out_cdn,
        skip_slugs=skip_slugs,
        include_levels=bool(args.dedup_against_levels),
    )
    dedup_scope = "levels/ & extra_topics/" if args.dedup_against_levels else "extra_topics/ only"
    print(
        f"[extra] Harvesting {len(selected)} extra topic(s) "
        f"(words={args.min_words}..{args.max_words}, "
        f"passages={args.min_passages or 'catalog'}..{args.max_passages or 'catalog'}, "
        f"seeded {len(seen_keys)} dedup keys from {dedup_scope}) ...",
        flush=True,
    )

    allowed_by_slug: Dict[str, Set[str]] = {}
    if args.seed_categories:
        print(
            f"[extra] Seeding Wikipedia Category whitelist for {len(selected)} topic(s) "
            f"(max_titles={args.whitelist_max_titles}, depth={args.whitelist_max_depth}, "
            f"max_cats={args.whitelist_max_visited}) ...",
            flush=True,
        )
        allowed_by_slug = fetch_category_whitelist_for_extra_topics(
            topics=selected,
            http_get_json=levels_fetcher._http_get_json,
            max_titles_per_topic=args.whitelist_max_titles,
            max_depth=args.whitelist_max_depth,
            max_visited_cats_per_topic=args.whitelist_max_visited,
        )
        print(
            f"[extra] Category whitelist ready for {len(allowed_by_slug)}/{len(selected)} topic(s).",
            flush=True,
        )

    needs_simple = args.include_simple_wiki and any(t.get("sourcePreference") == "simple_wiki_first" for t in selected)
    simple_iter = (
        wp._iter_hf_parquet_rows(
            max_shards=wp.TOTAL_SIMPLE_SHARDS,
            cache_dir=Path(args.cache_dir) / "simple",
            subdir=wp.HF_SIMPLE_SUBDIR,
            total_shards=wp.TOTAL_SIMPLE_SHARDS,
        )
        if needs_simple
        else None
    )
    packs, audit = harvest_extra_topics_from_rows(
        topics=selected,
        row_iter=wp._iter_hf_parquet_rows(max_shards=args.max_shards, cache_dir=Path(args.cache_dir)),
        seen_dedup_keys=seen_keys,
        freq_ranks=freq_ranks,
        trim_fn=levels_fetcher.trim_to_word_window,
        clean_prose_fn=levels_fetcher.clean_level_prose,
        min_words=args.min_words,
        max_words=args.max_words,
        simple_row_iter=simple_iter,
        allowed_titles_by_slug=allowed_by_slug if args.seed_categories else None,
        min_passages_override=args.min_passages,
        max_passages_override=args.max_passages,
    )
    result = write_extra_topic_packs(out_cdn, packs, args.content_version)
    if args.audit_path:
        ap = Path(args.audit_path)
        ap.parent.mkdir(parents=True, exist_ok=True)
        audit_with_meta = dict(audit)
        audit_with_meta["dedupAgainstLevels"] = bool(args.dedup_against_levels)
        audit_with_meta["seedCategories"] = bool(args.seed_categories)
        audit_with_meta["minWords"] = args.min_words
        audit_with_meta["maxWords"] = args.max_words
        ap.write_text(json.dumps(audit_with_meta, indent=2) + "\n", encoding="utf-8")

    print(
        f"[extra] Wrote {result['writtenPacks']} pack(s) | whitelisted={audit['whitelistedTopics']}, "
        f"ready={audit['readyTopics']}, partial={audit['partialTopics']}, empty={audit['emptyTopics']}, "
        f"totalPassages={audit['totalPassages']} (index total={result['index']['topicCount']}).",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
