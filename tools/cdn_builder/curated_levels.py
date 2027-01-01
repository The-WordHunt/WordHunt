#!/usr/bin/env python3
"""
Strict 1-to-1 Curated Batch Builder & Quality Audit Gate for WordHunt Levels
============================================================================

Reads exact 100-entry batch definitions (`batch_001.json` .. `batch_100.json`)
from a curated directory (e.g. `tools/cdn_builder/curated_batches/`).

Key guarantees:
  - ZERO broad or random fallback searches (never dumps unrelated Gutenberg books).
  - Exact source support: `en_wiki`, `simple_wiki`, `wikivoyage`, `wikisource`,
    and exact numeric Project Gutenberg IDs (`gutenberg`).
  - Explicit `companions` stitching ONLY when authored in the batch JSON for
    longer Tier 4-5 passages matching the fixed 1,000 -> 20,000 word curve.
  - Per-slot Quality Gate checks (missing page, disambiguation, min/max words,
    symbol/formula clutter, English letter ratio, stub prose, duplicate title/body).
  - Writes `audit_batch_XXX.json` outside the public `levels/` directory and
    refuses to emit a broken batch unless every slot passes.
"""

from __future__ import annotations

import concurrent.futures
import hashlib
import json
import re
import urllib.parse
from pathlib import Path
from typing import Any, Callable, Dict, List, Optional, Sequence, Set, Tuple

import build_cdn_packs as cdn_base

BATCH_SIZE = 100
MIN_PASSAGE_WORDS = 1_000
MAX_PASSAGE_WORDS = 20_000
MAX_CAMPAIGN_LEVEL = 10_000

VALID_SOURCES = {
    "en_wiki": "en.wikipedia.org",
    "simple_wiki": "simple.wikipedia.org",
    "wikivoyage": "en.wikivoyage.org",
    "wikisource": "en.wikisource.org",
    "gutenberg": "",
}

SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?])\s+")
DISAMBIG_RE = re.compile(r"\b(?:may refer to|can refer to|commonly refers to)\s*:", re.IGNORECASE)
STD_PUNCT = set(".,;:'\"?!-()[]/\n\r\t ")
MATH_SYMBOL_CHARS = set("=+*/^~<>|\\{}∑∫√≈≠≤≥∞∂Δπθλμσφω")
ALPHA_RE = re.compile(r"[A-Za-z]")
NORM_TITLE_RE = re.compile(r"[^a-z0-9]+")
BOOK_FULL_TEXT_TITLE_RE = re.compile(r"\b(?:full text|unabridged|complete text|gutenberg\s*#)\b", re.IGNORECASE)
BOOK_COPYRIGHT_BOILERPLATE_RE = re.compile(
    r"(?:project gutenberg|all rights reserved|transcribed from|printed in the united states|"
    r"permission to reproduce|no part of this book may be reproduced|copyright\s*(?:\(c\)|©)\s*\d{4})",
    re.IGNORECASE,
)
BOOK_CHAPTER_HEADING_RE = re.compile(r"(?im)^\s*(?:chapter|act|book|part)\s+(?:\d+|[ivxlcdm]+)\b")


def is_book_full_text_risk(title: str, body: str) -> bool:
    """
    Returns True if a candidate looks like raw/full book text rather than an
    encyclopedic overview/info essay (used for Batch 21 "Books" copyright rule).
    """
    if BOOK_FULL_TEXT_TITLE_RE.search(title or ""):
        return True
    sample = (body or "")[:6000]
    if BOOK_COPYRIGHT_BOILERPLATE_RE.search(sample):
        return True
    # Multiple standalone chapter headings signify a full-text dump instead of a plot/info overview.
    if len(BOOK_CHAPTER_HEADING_RE.findall(body or "")) >= 3:
        return True
    return False


def campaign_target_word_count(level: int) -> int:
    """Exact mirror of `LevelSpec.offlineCampaignWordCount` in GameModels.kt."""
    safe = max(1, min(MAX_CAMPAIGN_LEVEL, int(level)))
    if safe == 1:
        return MIN_PASSAGE_WORDS
    if safe == MAX_CAMPAIGN_LEVEL:
        return MAX_PASSAGE_WORDS
    progress = (safe - 1) / float(MAX_CAMPAIGN_LEVEL - 1)
    return max(
        MIN_PASSAGE_WORDS,
        min(MAX_PASSAGE_WORDS, int(round(MIN_PASSAGE_WORDS + (MAX_PASSAGE_WORDS - MIN_PASSAGE_WORDS) * (progress ** 3.0)))),
    )


def normalize_title_key(title: str) -> str:
    return f"t:{NORM_TITLE_RE.sub(' ', title.lower()).strip()}"


def body_fingerprint(body: str) -> str:
    return f"b:{hashlib.sha1(body[:400].encode('utf-8')).hexdigest()[:12]}"


def load_curated_batch_file(path: Path, expected_batch_number: Optional[int] = None) -> Dict[str, Any]:
    """Load and structurally validate a single `batch_XXX.json` definition."""
    if not path.is_file():
        raise FileNotFoundError(f"Curated batch file not found: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        raise ValueError(f"{path}: root must be a JSON object")

    batch_num = int(data.get("batchNumber") or 0)
    if not (1 <= batch_num <= 100):
        raise ValueError(f"{path}: batchNumber must be in 1..100, got {batch_num}")
    if expected_batch_number is not None and batch_num != expected_batch_number:
        raise ValueError(f"{path}: expected batchNumber={expected_batch_number}, got {batch_num}")

    heading = str(data.get("heading") or "").strip()
    theme = str(data.get("theme") or "MIXED").strip().upper()
    if not heading:
        raise ValueError(f"{path}: heading is required")

    entries = data.get("entries")
    if not isinstance(entries, list) or len(entries) != BATCH_SIZE:
        actual = len(entries) if isinstance(entries, list) else -1
        raise ValueError(f"{path}: entries must contain exactly {BATCH_SIZE} items, got {actual}")

    seen_slots: Set[int] = set()
    normalized_entries: List[Dict[str, Any]] = []
    for raw in entries:
        if not isinstance(raw, dict):
            raise ValueError(f"{path}: every entry must be an object")
        slot = int(raw.get("slot") or 0)
        if not (1 <= slot <= BATCH_SIZE) or slot in seen_slots:
            raise ValueError(f"{path}: invalid or duplicate slot={slot}")
        seen_slots.add(slot)

        title = str(raw.get("title") or "").strip()
        source = str(raw.get("source") or "").strip().lower()
        page = str(raw.get("page") or title).strip()
        if not title:
            raise ValueError(f"{path}: slot {slot} missing title")
        if source not in VALID_SOURCES:
            raise ValueError(f"{path}: slot {slot} has unsupported source '{source}' (allowed: {sorted(VALID_SOURCES)})")
        if not page:
            raise ValueError(f"{path}: slot {slot} missing page")
        if source == "gutenberg" and not page.isdigit():
            raise ValueError(f"{path}: slot {slot} gutenberg source requires numeric ebook ID, got '{page}'")

        companions_out: List[Dict[str, str]] = []
        raw_companions = raw.get("companions") or []
        if not isinstance(raw_companions, list):
            raise ValueError(f"{path}: slot {slot} companions must be a list")
        for comp in raw_companions:
            if not isinstance(comp, dict):
                raise ValueError(f"{path}: slot {slot} companion must be an object")
            c_src = str(comp.get("source") or "").strip().lower()
            c_page = str(comp.get("page") or "").strip()
            if c_src not in VALID_SOURCES or not c_page:
                raise ValueError(f"{path}: slot {slot} has invalid companion {comp}")
            if c_src == "gutenberg" and not c_page.isdigit():
                raise ValueError(f"{path}: slot {slot} gutenberg companion requires numeric ID, got '{c_page}'")
            companions_out.append({"source": c_src, "page": c_page})

        normalized_entries.append({
            "slot": slot,
            "title": title,
            "source": source,
            "page": page,
            "companions": companions_out,
        })

    normalized_entries.sort(key=lambda x: x["slot"])
    return {
        "batchNumber": batch_num,
        "heading": heading,
        "theme": theme,
        "startLevel": (batch_num - 1) * BATCH_SIZE + 1,
        "endLevel": batch_num * BATCH_SIZE,
        "entries": normalized_entries,
    }


def _compute_text_quality_metrics(text: str) -> Dict[str, Any]:
    non_ws = [ch for ch in text if not ch.isspace()]
    total_non_ws = max(1, len(non_ws))
    alpha_count = len(ALPHA_RE.findall(text))
    alpha_ratio = alpha_count / float(total_non_ws)
    symbol_count = sum(1 for ch in text if ch in MATH_SYMBOL_CHARS)
    symbol_ratio = symbol_count / float(total_non_ws)
    sentences = [s.strip() for s in SENTENCE_SPLIT_RE.split(text.strip()) if len(s.strip()) >= 12]
    lines = [ln.strip() for ln in text.splitlines() if ln.strip()]
    short_line_ratio = (
        sum(1 for ln in lines if len(ln.split()) < 6) / float(len(lines))
        if lines else 1.0
    )
    return {
        "alphaRatio": round(alpha_ratio, 4),
        "symbolRatio": round(symbol_ratio, 4),
        "sentenceCount": len(sentences),
        "shortLineRatio": round(short_line_ratio, 4),
    }


def audit_curated_text(
    title: str,
    body: str,
    target_words: int,
    seen_title_keys: Set[str],
    seen_body_fps: Set[str],
    min_word_ratio: float = 0.95,
    max_word_ratio: float = 1.25,
    max_symbol_ratio: float = 0.025,
    min_alpha_ratio: float = 0.72,
    trim_fn: Optional[Callable[[str, int, int], str]] = None,
    content_rule: str = "clean_prose",
) -> Tuple[bool, str, str, int, Dict[str, Any]]:
    """
    Validate & optionally trim one curated passage against the Quality Gate.

    Returns: `(passed, reason, final_body, final_word_count, metrics)`.
    """
    clean_body = (body or "").strip()
    if not clean_body:
        return False, "MISSING_PAGE", "", 0, {}

    lead = clean_body[:260]
    if DISAMBIG_RE.search(lead):
        return False, "DISAMBIGUATION", clean_body, cdn_base.count_words(clean_body), {}

    if content_rule == "overview_only_no_copyrighted_book_text" and is_book_full_text_risk(title, clean_body):
        return False, "COPYRIGHT_RISK_FULL_TEXT", clean_body, cdn_base.count_words(clean_body), {}

    t_key = normalize_title_key(title)
    if t_key in seen_title_keys:
        return False, f"DUPLICATE_TITLE ({title})", clean_body, cdn_base.count_words(clean_body), {}

    min_allowed = max(100, int(round(target_words * min_word_ratio)))
    max_allowed = max(min_allowed, int(round(target_words * max_word_ratio)))

    wc = cdn_base.count_words(clean_body)
    if wc < min_allowed:
        metrics = _compute_text_quality_metrics(clean_body)
        return False, f"TOO_SHORT ({wc} < {min_allowed} words; target {target_words})", clean_body, wc, metrics

    final_body = clean_body
    if wc > max_allowed and trim_fn is not None:
        trimmed = trim_fn(clean_body, min_allowed, max_allowed).strip()
        if trimmed:
            final_body = trimmed
            wc = cdn_base.count_words(final_body)

    if wc < min_allowed:
        metrics = _compute_text_quality_metrics(final_body)
        return False, f"TOO_SHORT_AFTER_TRIM ({wc} < {min_allowed} words)", final_body, wc, metrics

    metrics = _compute_text_quality_metrics(final_body)
    if metrics["sentenceCount"] < 5:
        return False, f"STUB_PROSE ({metrics['sentenceCount']} sentences)", final_body, wc, metrics
    if metrics["alphaRatio"] < min_alpha_ratio:
        return False, f"LOW_ALPHA_RATIO ({metrics['alphaRatio']:.2f} < {min_alpha_ratio:.2f})", final_body, wc, metrics
    if metrics["symbolRatio"] > max_symbol_ratio:
        return False, f"HIGH_SYMBOL_DENSITY ({metrics['symbolRatio']:.3f} > {max_symbol_ratio:.3f})", final_body, wc, metrics

    b_fp = body_fingerprint(final_body)
    if b_fp in seen_body_fps:
        return False, "DUPLICATE_BODY", final_body, wc, metrics

    return True, "PASS", final_body, wc, metrics


def _default_fetch_raw_page(
    source: str,
    page: str,
    http_get_json: Callable[..., Optional[Dict[str, Any]]],
    http_get_text: Callable[..., Optional[str]],
    clean_prose_fn: Callable[[str, bool], str],
) -> Optional[Tuple[str, str, str]]:
    """
    Fetch one exact page without any search fallback.
    Returns `(resolved_title, cleaned_body, source_url)` or `None`.
    """
    if source == "gutenberg":
        ebook_id = page.strip()
        url = f"https://www.gutenberg.org/cache/epub/{ebook_id}/pg{ebook_id}.txt"
        raw = http_get_text(url, timeout=22)
        if not raw:
            return None
        cleaned = clean_prose_fn(raw, True).strip()
        if not cleaned:
            return None
        return (f"Gutenberg #{ebook_id}", cleaned, f"https://www.gutenberg.org/ebooks/{ebook_id}")

    host = VALID_SOURCES.get(source, "")
    if not host:
        return None

    params = urllib.parse.urlencode({
        "action": "query",
        "titles": page.strip(),
        "redirects": "1",
        "prop": "extracts|info",
        "explaintext": "1",
        "exsectionformat": "wiki",
        "inprop": "url",
        "format": "json",
    })
    data = http_get_json(f"https://{host}/w/api.php?{params}", timeout=15, retries=2)
    if not data:
        return None
    pages = data.get("query", {}).get("pages", {})
    if not isinstance(pages, dict):
        return None
    for page_obj in pages.values():
        if not isinstance(page_obj, dict) or page_obj.get("missing") is not None:
            continue
        p_title = str(page_obj.get("title") or "").strip()
        extract = str(page_obj.get("extract") or "").strip()
        if not p_title or not extract:
            continue
        cleaned = clean_prose_fn(extract, False).strip()
        if not cleaned:
            continue
        src_url = str(page_obj.get("fullurl") or f"https://{host}/wiki/{urllib.parse.quote(p_title)}")
        return (p_title, cleaned, src_url)
    return None


def fetch_and_audit_curated_batch(
    batch_def: Dict[str, Any],
    seen_dedup_keys: Set[str],
    fetch_page_fn: Callable[[str, str], Optional[Tuple[str, str, str]]],
    trim_fn: Callable[[str, int, int], str],
    max_workers: int = 4,
    min_word_ratio: float = 0.95,
    max_word_ratio: float = 1.25,
) -> Tuple[Dict[int, Dict[str, Any]], Dict[str, Any]]:
    """
    Fetch all 100 exact entries for one curated batch and run the Quality Gate.

    Returns `(assigned_levels_by_num, audit_report)`.
    `seen_dedup_keys` is only updated for passing entries when all 100 pass
    (callers can still read `audit_report["failures"]` to fix specific slots).
    """
    start_lvl = int(batch_def["startLevel"])
    theme = str(batch_def["theme"])
    entries: List[Dict[str, Any]] = list(batch_def["entries"])

    def _fetch_entry_bundle(entry: Dict[str, Any]) -> Tuple[int, Optional[str], List[str]]:
        parts: List[str] = []
        source_urls: List[str] = []
        primary = fetch_page_fn(entry["source"], entry["page"])
        if primary is None:
            return entry["slot"], None, []
        _, p_body, p_url = primary
        parts.append(p_body)
        if p_url:
            source_urls.append(p_url)

        for comp in entry.get("companions", []):
            c_res = fetch_page_fn(comp["source"], comp["page"])
            if c_res is None:
                continue
            _, c_body, c_url = c_res
            if c_body and c_body != p_body:
                parts.append(c_body)
                if c_url:
                    source_urls.append(c_url)

        combined = "\n\n".join(parts).strip()
        return entry["slot"], combined, source_urls

    fetched_by_slot: Dict[int, Tuple[Optional[str], List[str]]] = {}
    if max_workers <= 1:
        for entry in entries:
            slot, combined, urls = _fetch_entry_bundle(entry)
            fetched_by_slot[slot] = (combined, urls)
    else:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as executor:
            futures = [executor.submit(_fetch_entry_bundle, entry) for entry in entries]
            for fut in concurrent.futures.as_completed(futures):
                slot, combined, urls = fut.result()
                fetched_by_slot[slot] = (combined, urls)

    local_title_keys = {k for k in seen_dedup_keys if k.startswith("t:")}
    local_body_fps = {k for k in seen_dedup_keys if k.startswith("b:")}

    assigned: Dict[int, Dict[str, Any]] = {}
    slot_results: List[Dict[str, Any]] = []
    failures: List[Dict[str, Any]] = []

    for entry in entries:
        slot = int(entry["slot"])
        level_num = start_lvl + slot - 1
        target_words = campaign_target_word_count(level_num)
        combined_body, source_urls = fetched_by_slot.get(slot, (None, []))

        passed, reason, final_body, final_wc, metrics = audit_curated_text(
            title=entry["title"],
            body=combined_body or "",
            target_words=target_words,
            seen_title_keys=local_title_keys,
            seen_body_fps=local_body_fps,
            min_word_ratio=min_word_ratio,
            max_word_ratio=max_word_ratio,
            trim_fn=trim_fn,
        )
        row = {
            "slot": slot,
            "level": level_num,
            "title": entry["title"],
            "source": entry["source"],
            "page": entry["page"],
            "targetWords": target_words,
            "actualWords": final_wc,
            "status": "PASS" if passed else "FAIL",
            "reason": reason,
            "sourceUrls": source_urls,
            "metrics": metrics,
        }
        slot_results.append(row)

        if passed:
            local_title_keys.add(normalize_title_key(entry["title"]))
            local_body_fps.add(body_fingerprint(final_body))
            assigned[level_num] = {
                "level": level_num,
                "title": entry["title"],
                "theme": theme,
                "wordCount": final_wc,
                "body": final_body,
                "handcraftedClues": {},
                "maturityScore": round(float(slot) / 100.0, 4),
            }
        else:
            failures.append(row)

    audit_report = {
        "batchNumber": int(batch_def["batchNumber"]),
        "heading": str(batch_def["heading"]),
        "theme": theme,
        "startLevel": start_lvl,
        "endLevel": int(batch_def["endLevel"]),
        "passedCount": len(assigned),
        "failedCount": len(failures),
        "totalCount": len(entries),
        "allPassed": len(failures) == 0,
        "failures": failures,
        "slots": slot_results,
    }
    if not failures:
        seen_dedup_keys.update(local_title_keys)
        seen_dedup_keys.update(local_body_fps)
    return assigned, audit_report


def print_audit_summary(report: Dict[str, Any]) -> None:
    bnum = int(report["batchNumber"])
    passed = int(report["passedCount"])
    failed = int(report["failedCount"])
    total = int(report["totalCount"])
    print(f"[audit batch {bnum:03d}] {report['heading']} -> PASS: {passed}/{total} | FAIL: {failed}/{total}")
    for row in report.get("failures", []):
        print(
            f"  [FAIL] slot {int(row['slot']):03d} (level {int(row['level'])}) | "
            f"\"{row['title']}\" [{row['source']}:{row['page']}] -> {row['reason']}"
        )


def write_audit_report(report: Dict[str, Any], audit_dir: Path) -> Path:
    audit_dir.mkdir(parents=True, exist_ok=True)
    out_file = audit_dir / f"audit_batch_{int(report['batchNumber']):03d}.json"
    out_file.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return out_file
