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


def load_extra_topics_catalog(path: Path = DEFAULT_CATALOG_PATH) -> List[Dict[str, Any]]:
    data = json.loads(path.read_text(encoding="utf-8"))
    topics = data.get("topics")
    if not isinstance(topics, list) or not topics:
        raise ValueError(f"{path}: missing or empty 'topics' list")
    return topics


def seed_extra_dedup_keys(out_cdn: Path, skip_slugs: Optional[Set[str]] = None) -> Set[str]:
    """
    Seed global dedup keys (normalized title + 400-char body fingerprint) from
    ALL active `levels/*.json.gz` packs AND any existing `extra_topics/*.json.gz`.
    """
    seen: Set[str] = set()
    skip = skip_slugs or set()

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
) -> Tuple[Dict[str, Dict[str, Any]], Dict[str, Any]]:
    """
    Single-pass streaming harvester for Extra/Hunt pool topics.
    Accepts any topic reaching >= `targetMinPassages` (default 15), up to
    `targetMaxPassages` (default 100), never failing a narrow topic for < 100.
    """
    matchers: Dict[str, Dict[str, Any]] = {}
    meta_by_slug: Dict[str, Dict[str, Any]] = {}
    heaps: Dict[str, List[Tuple[float, int, str, str, str, int, float, str]]] = {}
    kw_to_slugs: Dict[str, List[str]] = {}

    for idx, entry in enumerate(topics, start=1):
        slug = str(entry["slug"]).strip()
        heading = str(entry["heading"]).strip()
        cats = list(entry.get("categories") or [])
        queries = list(entry.get("queries") or [])
        m = wp.build_topic_matcher(idx, heading, cats, queries)
        matchers[slug] = m
        meta_by_slug[slug] = entry
        heaps[slug] = []
        for kw in m["keywords"]:
            kw_to_slugs.setdefault(kw, []).append(slug)

    existing_titles = {k for k in seen_dedup_keys if k.startswith("t:")}
    existing_fps = {k for k in seen_dedup_keys if k.startswith("b:")}
    seq = 0
    scanned = 0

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

            title_low = title.lower()
            lead_low = raw_text[:700].lower()
            hit_slugs: Set[str] = set()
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
                cap = int(entry.get("targetMaxPassages") or 100)
                score = wp.score_article_for_batch(title_low, lead_low, body_sample_low, matchers[slug])
                if score < 4.5:
                    continue
                if is_simple:
                    score += 8.0
                fill_ratio = len(heaps[slug]) / float(max(1, cap))
                if score > best_score + 0.8 or (abs(score - best_score) <= 0.8 and fill_ratio < best_fill):
                    best_score = score
                    best_slug = slug
                    best_fill = fill_ratio

            if best_slug is None:
                continue

            cap = int(meta_by_slug[best_slug].get("targetMaxPassages") or 100)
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
            read_bonus = (readability / 100.0) * 6.0 if meta_by_slug[best_slug].get("sourcePreference") == "simple_wiki_first" else 0.0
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
        min_p = int(entry.get("targetMinPassages") or 15)
        max_p = int(entry.get("targetMaxPassages") or 100)

        passages: List[Dict[str, Any]] = []
        for final_score, _, title, body, url, wc, readability, src_tag in sorted(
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
            "avgReadabilityScore": avg_read,
            "passages": passages,
        }
        topic_summaries.append({
            "slug": slug,
            "heading": heading,
            "theme": theme,
            "passageCount": len(passages),
            "status": status,
            "avgReadabilityScore": avg_read,
        })

    audit = {
        "scannedArticles": scanned,
        "topicCount": len(topics),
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
    parser.add_argument("--include-simple-wiki", action="store_true")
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
    seen_keys = seed_extra_dedup_keys(out_cdn, skip_slugs=skip_slugs)
    print(
        f"[extra] Harvesting {len(selected)} extra topic(s) "
        f"(seeded {len(seen_keys)} global dedup keys from levels/ & extra_topics/) ...",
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
        simple_row_iter=simple_iter,
    )
    result = write_extra_topic_packs(out_cdn, packs, args.content_version)
    if args.audit_path:
        ap = Path(args.audit_path)
        ap.parent.mkdir(parents=True, exist_ok=True)
        ap.write_text(json.dumps(audit, indent=2) + "\n", encoding="utf-8")

    print(
        f"[extra] Wrote {result['writtenPacks']} pack(s) | ready={audit['readyTopics']}, "
        f"partial={audit['partialTopics']}, empty={audit['emptyTopics']}, "
        f"totalPassages={audit['totalPassages']} (index total={result['index']['topicCount']}).",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
