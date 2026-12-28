#!/usr/bin/env python3
"""
WordHunt CDN Data-Pack Builder & Validator
==========================================

Builds static, gzipped JSON packs and a SHA-256 verified `manifest.json`
ready to host in a public GitHub data repo served via jsDelivr CDN or GitHub Pages.

Stdlib-only for core packing (`json`, `gzip`, `hashlib`, `urllib.request`, `re`, `pathlib`).

Usage examples:
  # Quick sample dataset in /tmp/cdn_test
  python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test

  # Production dictionary-only build (downloads Kaikki, filters noise, preserves existing levels/)
  python3 tools/cdn_builder/build_cdn_packs.py \
      --download-kaikki \
      --preserve-manifest ./wordhunt-cdn-data/manifest.json \
      --out ./wordhunt-cdn-data
"""

from __future__ import annotations

import argparse
import datetime as dt
import gzip
import hashlib
import io
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
from pathlib import Path
from typing import Any, Dict, Iterable, Iterator, List, Optional, Set, Tuple

KAIKKI_ENGLISH_URL = "https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl"

MAX_PACK_BYTES = 45 * 1024 * 1024  # 45 MiB guard (safely below jsDelivr 50 MB / GitHub 100 MB cap)
DEFAULT_MAX_DICT_COMPRESSED_BYTES = 4 * 1024 * 1024  # 4 MiB compressed cap per dict pack
DEFAULT_MAX_DICT_UNCOMPRESSED_BYTES = 15 * 1024 * 1024  # 15 MiB uncompressed JSON cap (mobile RAM safe)

MAX_CAMPAIGN_LEVEL = 10_000
BATCH_SIZE = 100
MIN_PASSAGE_WORDS = 1_000
MAX_PASSAGE_WORDS = 20_000

MAX_SENSES_PER_POS = 5
MAX_SYNONYMS = 8
MAX_ANTONYMS = 8

WORD_KEY_RE = re.compile(r"^[a-z]+$")
LEVEL_FILE_RE = re.compile(r"^level_(\d+)\.txt(?:\.gz)?$", re.IGNORECASE)
WHITESPACE_RE = re.compile(r"\s+")
WIKILINK_PIPE_RE = re.compile(r"\[\[[^\]|]+\|([^\]]+)\]\]")
WIKILINK_PLAIN_RE = re.compile(r"\[\[([^\]]+)\]\]")
TEMPLATE_BRACES_RE = re.compile(r"\{\{[^{}]*\}\}")
HTML_TAG_RE = re.compile(r"<[^>]+>")

NOISE_TAGS = frozenset({
    "form-of",
    "alt-of",
    "obsolete",
    "archaic",
    "misspelling",
    "eye-dialect",
    "rare-dialect",
    "nonstandard",
})

STUB_GLOSS_PREFIXES = (
    "plural of ",
    "alternative form of ",
    "alternative spelling of ",
    "obsolete form of ",
    "obsolete spelling of ",
    "archaic form of ",
    "archaic spelling of ",
    "misspelling of ",
    "eye dialect spelling of ",
    "pronunciation spelling of ",
)

POS_DISPLAY_MAP = {
    "n": "Noun",
    "noun": "Noun",
    "v": "Verb",
    "verb": "Verb",
    "adj": "Adjective",
    "adjective": "Adjective",
    "adv": "Adverb",
    "adverb": "Adverb",
    "prep": "Preposition",
    "preposition": "Preposition",
    "conj": "Conjunction",
    "conjunction": "Conjunction",
    "pron": "Pronoun",
    "pronoun": "Pronoun",
    "interj": "Interjection",
    "intj": "Interjection",
    "interjection": "Interjection",
    "det": "Determiner",
    "determiner": "Determiner",
    "num": "Numeral",
    "numeral": "Numeral",
    "part": "Particle",
    "particle": "Particle",
}


def offline_campaign_word_count(level: int) -> int:
    """Mirrors LevelSpec.offlineCampaignWordCount in GameModels.kt."""
    safe_level = max(1, min(MAX_CAMPAIGN_LEVEL, level))
    if safe_level == 1:
        return MIN_PASSAGE_WORDS
    if safe_level == MAX_CAMPAIGN_LEVEL:
        return MAX_PASSAGE_WORDS
    progress = (safe_level - 1) / float(MAX_CAMPAIGN_LEVEL - 1)
    value = round(MIN_PASSAGE_WORDS + (MAX_PASSAGE_WORDS - MIN_PASSAGE_WORDS) * (progress ** 3))
    return max(MIN_PASSAGE_WORDS, min(MAX_PASSAGE_WORDS, int(value)))


def normalize_word_key(raw: str) -> str:
    cleaned = re.sub(r"[^a-zA-Z]", "", raw or "").lower()
    return cleaned if WORD_KEY_RE.match(cleaned) else ""


def bucket_for_word(norm_word: str) -> str:
    if norm_word and "a" <= norm_word[0] <= "z":
        return norm_word[0]
    return "other"


def format_pos(raw_pos: Optional[str]) -> str:
    if not raw_pos:
        return "Meaning"
    key = raw_pos.strip().lower()
    if key in POS_DISPLAY_MAP:
        return POS_DISPLAY_MAP[key]
    return key[:1].upper() + key[1:] if key else "Meaning"


def capitalize_first(text: str) -> str:
    s = (text or "").strip()
    if not s:
        return ""
    return s[0].upper() + s[1:]


def clean_wiktionary_text(text: Optional[str]) -> str:
    """Strips [[target|label]] / [[word]] wikilinks, HTML tags, and stray template noise."""
    if not text:
        return ""
    cleaned = str(text)
    cleaned = WIKILINK_PIPE_RE.sub(r"\1", cleaned)
    cleaned = WIKILINK_PLAIN_RE.sub(r"\1", cleaned)
    # Strip any remaining raw brackets if malformed
    cleaned = cleaned.replace("[[", "").replace("]]", "")
    # Iteratively strip simple {{...}} template tokens
    for _ in range(3):
        next_cleaned = TEMPLATE_BRACES_RE.sub("", cleaned)
        if next_cleaned == cleaned:
            break
        cleaned = next_cleaned
    cleaned = HTML_TAG_RE.sub("", cleaned)
    cleaned = WHITESPACE_RE.sub(" ", cleaned).strip()
    return cleaned


def is_stub_gloss(defn: str) -> bool:
    low = defn.strip().lower()
    return any(low.startswith(prefix) for prefix in STUB_GLOSS_PREFIXES)


def has_noise_tag(tags: Any) -> bool:
    if not isinstance(tags, list):
        return False
    for t in tags:
        if isinstance(t, str) and t.strip().lower() in NOISE_TAGS:
            return True
    return False


def dedupe_preserve_order(items: Iterable[str], limit: int, exclude_lower: Optional[str] = None) -> List[str]:
    seen = set()
    out: List[str] = []
    for item in items:
        clean = capitalize_first(clean_wiktionary_text(item))
        if not clean or len(clean) > 40 or "{{" in clean or "}}" in clean:
            continue
        low = clean.lower()
        if exclude_lower and low == exclude_lower:
            continue
        if low in seen:
            continue
        seen.add(low)
        out.append(clean)
        if len(out) >= limit:
            break
    return out


def count_words(text: str) -> int:
    return len([w for w in WHITESPACE_RE.split(text.strip()) if w])


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def gzip_deterministic(raw_bytes: bytes) -> bytes:
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", compresslevel=9, mtime=0) as gz:
        gz.write(raw_bytes)
    return buf.getvalue()


def serialize_compact_json_bytes(payload: Any) -> bytes:
    return json.dumps(payload, ensure_ascii=False, separators=(",", ":"), sort_keys=False).encode("utf-8")


def write_gzip_json(
    path: Path,
    payload: Any,
    max_compressed_bytes: int = MAX_PACK_BYTES,
    max_uncompressed_bytes: Optional[int] = None,
) -> Tuple[str, int, int]:
    path.parent.mkdir(parents=True, exist_ok=True)
    raw_json = serialize_compact_json_bytes(payload)
    if max_uncompressed_bytes is not None and len(raw_json) > max_uncompressed_bytes:
        raise ValueError(
            f"Pack {path.name} uncompressed size is {len(raw_json)} bytes, "
            f"exceeding safety limit of {max_uncompressed_bytes} bytes."
        )
    compressed = gzip_deterministic(raw_json)
    if len(compressed) > max_compressed_bytes:
        raise ValueError(
            f"Pack {path.name} compressed size is {len(compressed)} bytes, "
            f"exceeding safety limit of {max_compressed_bytes} bytes."
        )
    path.write_bytes(compressed)
    return sha256_bytes(compressed), len(compressed), len(raw_json)


def open_text_stream(source: str) -> io.TextIOBase:
    """Opens a local file or HTTP(S) URL (plain or .gz) as a UTF-8 text stream."""
    is_url = source.startswith("http://") or source.startswith("https://")
    if is_url:
        req = urllib.request.Request(
            source,
            headers={"User-Agent": "WordHunt-CdnBuilder/1.0 (+https://github.com/The-WordHunt/WordHunt)"},
        )
        raw_stream = urllib.request.urlopen(req, timeout=60)
    else:
        raw_stream = open(source, "rb")

    buffered = io.BufferedReader(raw_stream)
    magic = buffered.peek(2)[:2]
    if magic == b"\x1f\x8b" or source.lower().endswith(".gz"):
        gz_stream = gzip.GzipFile(fileobj=buffered, mode="rb")
        return io.TextIOWrapper(gz_stream, encoding="utf-8", errors="replace")
    return io.TextIOWrapper(buffered, encoding="utf-8", errors="replace")


def download_kaikki_dump(
    url: str,
    dest_path: Path,
    force: bool = False,
) -> Path:
    """Downloads the combined Kaikki English JSONL dump with resume support."""
    dest_path.parent.mkdir(parents=True, exist_ok=True)
    if dest_path.is_file() and dest_path.stat().st_size > 100_000_000 and not force:
        print(f"[kaikki] Reusing cached dump at {dest_path} ({dest_path.stat().st_size / (1024 * 1024):.1f} MiB)")
        return dest_path

    print(f"[kaikki] Downloading combined English dump from {url} -> {dest_path} ...")
    curl_bin = shutil.which("curl")
    if curl_bin:
        cmd = [
            curl_bin,
            "-fL",
            "--retry",
            "3",
            "--retry-delay",
            "3",
        ]
        if not force and dest_path.is_file():
            cmd.extend(["-C", "-"])
        cmd.extend(["-o", str(dest_path), url])
        subprocess.run(cmd, check=True)
        return dest_path

    tmp_path = dest_path.with_suffix(dest_path.suffix + ".part")
    req = urllib.request.Request(
        url,
        headers={"User-Agent": "WordHunt-CdnBuilder/1.0 (+https://github.com/The-WordHunt/WordHunt)"},
    )
    downloaded = 0
    with urllib.request.urlopen(req, timeout=120) as resp, open(tmp_path, "wb") as out_fh:
        while True:
            chunk = resp.read(1024 * 1024)
            if not chunk:
                break
            out_fh.write(chunk)
            downloaded += len(chunk)
            if downloaded % (128 * 1024 * 1024) == 0:
                print(f"[kaikki] Downloaded {downloaded / (1024 * 1024):.0f} MiB...")
    tmp_path.replace(dest_path)
    return dest_path


def load_baseline_vocab(
    wordnet_path: Optional[Path],
    wordfreq_path: Optional[Path],
    cmudict_path: Optional[Path],
) -> Tuple[Set[str], Dict[str, int]]:
    """Loads baseline vocabulary sets + frequency rank map from bundled Android binary assets."""
    baseline: Set[str] = set()
    freq_ranks: Dict[str, int] = {}

    if wordnet_path and wordnet_path.is_file():
        with open_text_stream(str(wordnet_path)) as fh:
            for line in fh:
                tab = line.find("\t")
                if tab > 0:
                    norm = normalize_word_key(line[:tab])
                    if norm:
                        baseline.add(norm)

    if wordfreq_path and wordfreq_path.is_file():
        rank = 0
        with open_text_stream(str(wordfreq_path)) as fh:
            for line in fh:
                norm = normalize_word_key(line.strip())
                if norm:
                    baseline.add(norm)
                    if norm not in freq_ranks:
                        freq_ranks[norm] = rank
                    rank += 1

    if cmudict_path and cmudict_path.is_file():
        with open_text_stream(str(cmudict_path)) as fh:
            for line in fh:
                tab = line.find("\t")
                if tab > 0:
                    for token in line[tab + 1 :].strip().split(" "):
                        norm = normalize_word_key(token)
                        if norm:
                            baseline.add(norm)

    return baseline, freq_ranks


def merge_dict_entry(
    store: Dict[str, Dict[str, Any]],
    norm_word: str,
    display_word: str,
    phonetic: Optional[str],
    pos: str,
    senses: List[Dict[str, Any]],
    pos_synonyms: List[str],
    pos_antonyms: List[str],
) -> None:
    if not norm_word or not senses:
        return

    entry = store.get(norm_word)
    clean_phonetic = clean_wiktionary_text(phonetic) if phonetic else None
    if clean_phonetic == "":
        clean_phonetic = None

    if entry is None:
        entry = {
            "word": capitalize_first(display_word or norm_word),
            "phonetic": clean_phonetic,
            "meanings": [],
            "synonyms": [],
            "antonyms": [],
        }
        store[norm_word] = entry
    elif not entry.get("phonetic") and clean_phonetic:
        entry["phonetic"] = clean_phonetic

    # Find or create POS group
    group = next((g for g in entry["meanings"] if g["partOfSpeech"].lower() == pos.lower()), None)
    if group is None:
        group = {
            "partOfSpeech": pos,
            "synonyms": [],
            "antonyms": [],
            "senses": [],
        }
        entry["meanings"].append(group)

    existing_defs = {s["definition"].lower() for s in group["senses"]}
    for sense in senses:
        if len(group["senses"]) >= MAX_SENSES_PER_POS:
            break
        clean_def = capitalize_first(clean_wiktionary_text(sense.get("definition", "")))
        if len(clean_def) < 4 or "{{" in clean_def or "}}" in clean_def:
            continue
        if clean_def.lower() in existing_defs:
            continue
        existing_defs.add(clean_def.lower())
        clean_ex = capitalize_first(clean_wiktionary_text(sense.get("example") or ""))
        if "{{" in clean_ex or "}}" in clean_ex:
            clean_ex = ""
        s_syns = dedupe_preserve_order(sense.get("synonyms", []), 4, exclude_lower=norm_word)
        s_ants = dedupe_preserve_order(sense.get("antonyms", []), 4, exclude_lower=norm_word)
        group["senses"].append(
            {
                "definition": clean_def,
                "example": clean_ex if clean_ex else None,
                "synonyms": s_syns,
                "antonyms": s_ants,
            }
        )

    if not group["senses"]:
        if group in entry["meanings"] and not group["senses"]:
            entry["meanings"].remove(group)
        if not entry["meanings"]:
            store.pop(norm_word, None)
        return

    group["synonyms"] = dedupe_preserve_order(group["synonyms"] + pos_synonyms, 6, exclude_lower=norm_word)
    group["antonyms"] = dedupe_preserve_order(group["antonyms"] + pos_antonyms, 6, exclude_lower=norm_word)
    entry["synonyms"] = dedupe_preserve_order(
        entry["synonyms"] + group["synonyms"] + [s for sn in group["senses"] for s in sn["synonyms"]],
        MAX_SYNONYMS,
        exclude_lower=norm_word,
    )
    entry["antonyms"] = dedupe_preserve_order(
        entry["antonyms"] + group["antonyms"] + [a for sn in group["senses"] for a in sn["antonyms"]],
        MAX_ANTONYMS,
        exclude_lower=norm_word,
    )


def ingest_wordnet_baseline(wordnet_path: Path, store: Dict[str, Dict[str, Any]]) -> int:
    if not wordnet_path.is_file():
        return 0
    added = 0
    with open_text_stream(str(wordnet_path)) as fh:
        for line in fh:
            line = line.rstrip("\r\n")
            if not line:
                continue
            parts = line.split("\t")
            if len(parts) < 5:
                continue
            raw_word, pos, syn, ant, definition = parts[0], parts[1], parts[2], parts[3], parts[4]
            norm = normalize_word_key(raw_word)
            if not norm or not definition.strip():
                continue

            existing = store.get(norm)
            if existing and existing.get("meanings"):
                # Enrich empty synonyms/antonyms, and if Kaikki only gave a form-of stub, enrich definition too
                all_defs = [
                    sn["definition"]
                    for grp in existing["meanings"]
                    for sn in grp.get("senses", [])
                ]
                only_stubs = bool(all_defs) and all(is_stub_gloss(d) for d in all_defs)
                if not only_stubs:
                    if syn and not existing["synonyms"]:
                        existing["synonyms"] = dedupe_preserve_order([syn], MAX_SYNONYMS, exclude_lower=norm)
                    if ant and not existing["antonyms"]:
                        existing["antonyms"] = dedupe_preserve_order([ant], MAX_ANTONYMS, exclude_lower=norm)
                    continue

            syns = [s.strip() for s in syn.split(",") if s.strip()] if syn else []
            ants = [a.strip() for a in ant.split(",") if a.strip()] if ant else []
            merge_dict_entry(
                store=store,
                norm_word=norm,
                display_word=raw_word,
                phonetic=None,
                pos=format_pos(pos),
                senses=[{"definition": definition.strip(), "example": None, "synonyms": syns, "antonyms": ants}],
                pos_synonyms=syns,
                pos_antonyms=ants,
            )
            added += 1
    return added


def ingest_kaikki_or_json(
    dict_source: str,
    store: Dict[str, Dict[str, Any]],
    baseline_vocab: Optional[Set[str]] = None,
) -> int:
    """Streams Kaikki JSONL(.gz) or parses FreeDictionary/custom JSON(.gz) into `store`."""
    vocab_guard = baseline_vocab or set()
    count = 0
    lines_seen = 0
    with open_text_stream(dict_source) as fh:
        first_char = ""
        buffered_lines: List[str] = []
        for line in fh:
            stripped = line.lstrip()
            if stripped:
                first_char = stripped[0]
                buffered_lines.append(line)
                break

        if not buffered_lines:
            return 0

        # Case A: Standard JSON array or object (FreeDictionary or custom dict export)
        if first_char == "[" or (first_char == "{" and _looks_like_pretty_or_single_json(buffered_lines[0], fh)):
            full_text = "".join(buffered_lines) + fh.read()
            payload = json.loads(full_text)
            if isinstance(payload, dict):
                for k, v in payload.items():
                    if isinstance(v, dict):
                        count += _ingest_single_dict_object(v, store, vocab_guard, fallback_word=k)
                return count
            if isinstance(payload, list):
                for item in payload:
                    if isinstance(item, dict):
                        count += _ingest_single_dict_object(item, store, vocab_guard)
                return count
            return 0

        # Case B: JSON Lines (Kaikki / Wiktionary dump)
        def iter_lines() -> Iterator[str]:
            yield from buffered_lines
            yield from fh

        for raw_line in iter_lines():
            line = raw_line.strip()
            if not line:
                continue
            lines_seen += 1
            if lines_seen % 250_000 == 0:
                print(f"[dict] Processed {lines_seen:,} JSONL lines ({len(store):,} unique words kept)...")
            try:
                obj = json.loads(line)
            except json.JSONDecodeError:
                continue
            if not isinstance(obj, dict):
                continue
            # Filter Kaikki entries to English only when lang metadata is present
            lang_code = (obj.get("lang_code") or "").lower()
            lang_name = (obj.get("lang") or "").lower()
            if lang_code and lang_code != "en":
                continue
            if not lang_code and lang_name and lang_name != "english":
                continue
            count += _ingest_single_dict_object(obj, store, vocab_guard)
    return count


def _looks_like_pretty_or_single_json(first_line: str, fh: io.TextIOBase) -> bool:
    """Distinguishes single-line JSONL object from a multi-line pretty JSON object."""
    try:
        obj = json.loads(first_line)
        if isinstance(obj, dict) and ("word" in obj or "senses" in obj or "meanings" in obj):
            return False
        return True
    except json.JSONDecodeError:
        return True


def _extract_phonetic(obj: Dict[str, Any]) -> Optional[str]:
    direct = obj.get("phonetic")
    if isinstance(direct, str) and direct.strip():
        return clean_wiktionary_text(direct)
    for arr_key in ("sounds", "phonetics"):
        arr = obj.get(arr_key)
        if isinstance(arr, list):
            for item in arr:
                if not isinstance(item, dict):
                    continue
                val = item.get("ipa") or item.get("text")
                if isinstance(val, str) and val.strip():
                    cleaned = clean_wiktionary_text(val)
                    if cleaned:
                        return cleaned
    return None


def _ingest_single_dict_object(
    obj: Dict[str, Any],
    store: Dict[str, Dict[str, Any]],
    baseline_vocab: Set[str],
    fallback_word: Optional[str] = None,
) -> int:
    raw_word = str(obj.get("word") or fallback_word or "").strip()
    # Skip multi-word phrases, hyphenated compounds, and punctuation prefixes in raw Kaikki
    if " " in raw_word or "-" in raw_word or "'" in raw_word:
        return 0
    norm = normalize_word_key(raw_word)
    if not norm or len(norm) > 28:
        return 0
    in_baseline = norm in baseline_vocab
    if len(norm) < 2 and not in_baseline:
        return 0

    # Skip top-level obsolete/archaic/form-of entries unless present in bundled baseline vocab
    if not in_baseline and has_noise_tag(obj.get("tags")):
        return 0

    phonetic = _extract_phonetic(obj)
    ingested = 0

    # Format 1: FreeDictionary / already-grouped `meanings`
    meanings = obj.get("meanings")
    if isinstance(meanings, list):
        for m in meanings:
            if not isinstance(m, dict):
                continue
            pos = format_pos(m.get("partOfSpeech") or m.get("pos"))
            pos_syns = _extract_word_list(m.get("synonyms"))
            pos_ants = _extract_word_list(m.get("antonyms"))
            raw_senses = m.get("senses") or m.get("definitions") or []
            senses: List[Dict[str, Any]] = []
            for s in raw_senses:
                if not isinstance(s, dict):
                    continue
                defn = clean_wiktionary_text(str(s.get("definition") or ""))
                if not defn or len(defn) < 4:
                    continue
                if not in_baseline and (
                    has_noise_tag(s.get("tags"))
                    or is_stub_gloss(defn)
                    or s.get("form_of")
                    or s.get("alt_of")
                ):
                    continue
                senses.append(
                    {
                        "definition": defn,
                        "example": clean_wiktionary_text(s.get("example")) if s.get("example") else None,
                        "synonyms": _extract_word_list(s.get("synonyms")),
                        "antonyms": _extract_word_list(s.get("antonyms")),
                    }
                )
            if senses:
                merge_dict_entry(store, norm, raw_word, phonetic, pos, senses, pos_syns, pos_ants)
                ingested += 1

    # Format 2: Kaikki JSONL (`pos` + `senses`)
    kaikki_senses = obj.get("senses")
    if isinstance(kaikki_senses, list):
        pos = format_pos(obj.get("pos"))
        top_syns = _extract_word_list(obj.get("synonyms"))
        top_ants = _extract_word_list(obj.get("antonyms"))
        senses_out: List[Dict[str, Any]] = []
        for ks in kaikki_senses:
            if not isinstance(ks, dict):
                continue
            glosses = ks.get("glosses") or ks.get("raw_glosses") or []
            defn = ""
            if isinstance(glosses, list) and glosses:
                defn = clean_wiktionary_text(str(glosses[-1]))
            elif isinstance(ks.get("definition"), str):
                defn = clean_wiktionary_text(ks["definition"])
            if not defn or len(defn) < 4:
                continue
            if not in_baseline:
                if has_noise_tag(ks.get("tags")) or ks.get("form_of") or ks.get("alt_of") or is_stub_gloss(defn):
                    continue

            example_text = None
            examples = ks.get("examples")
            if isinstance(examples, list):
                for ex in examples:
                    raw_ex = None
                    if isinstance(ex, dict) and isinstance(ex.get("text"), str):
                        raw_ex = ex["text"]
                    elif isinstance(ex, str):
                        raw_ex = ex
                    if raw_ex:
                        cleaned_ex = clean_wiktionary_text(raw_ex)
                        if len(cleaned_ex) >= 6:
                            example_text = cleaned_ex
                            break

            senses_out.append(
                {
                    "definition": defn,
                    "example": example_text,
                    "synonyms": _extract_word_list(ks.get("synonyms")),
                    "antonyms": _extract_word_list(ks.get("antonyms")),
                }
            )
        if senses_out:
            merge_dict_entry(store, norm, raw_word, phonetic, pos, senses_out, top_syns, top_ants)
            ingested += 1

    return 1 if ingested > 0 else 0


def _extract_word_list(raw: Any) -> List[str]:
    if not isinstance(raw, list):
        return []
    out: List[str] = []
    for item in raw:
        if isinstance(item, str) and item.strip():
            out.append(item.strip())
        elif isinstance(item, dict):
            w = item.get("word") or item.get("text")
            if isinstance(w, str) and w.strip():
                out.append(w.strip())
    return out


def _cap_dict_bucket(
    bucket_name: str,
    bucket_map: Dict[str, Dict[str, Any]],
    baseline_vocab: Set[str],
    freq_ranks: Dict[str, int],
    max_compressed_bytes: int,
    max_uncompressed_bytes: int,
) -> Dict[str, Dict[str, Any]]:
    """Enforces <= 4 MiB compressed & <= 15 MiB uncompressed caps per bucket by pruning rarest entries first."""
    raw_bytes = serialize_compact_json_bytes(bucket_map)
    comp_bytes = gzip_deterministic(raw_bytes)
    if len(raw_bytes) <= max_uncompressed_bytes and len(comp_bytes) <= max_compressed_bytes:
        return bucket_map

    def priority_key(word: str) -> Tuple[int, int, int, int]:
        entry = bucket_map[word]
        in_base = 0 if word in baseline_vocab else 1
        rank = freq_ranks.get(word, 999_999)
        has_example = 0 if any(
            sn.get("example")
            for grp in entry.get("meanings", [])
            for sn in grp.get("senses", [])
        ) else 1
        return (in_base, rank, has_example, len(word))

    ranked_words = sorted(bucket_map.keys(), key=priority_key)
    lo = 1
    hi = len(ranked_words)
    best_count = 0

    while lo <= hi:
        mid = (lo + hi) // 2
        candidate_keys = sorted(ranked_words[:mid])
        candidate = {k: bucket_map[k] for k in candidate_keys}
        cand_raw = serialize_compact_json_bytes(candidate)
        if len(cand_raw) <= max_uncompressed_bytes:
            cand_comp = gzip_deterministic(cand_raw)
            fits = len(cand_comp) <= max_compressed_bytes
        else:
            fits = False

        if fits:
            best_count = mid
            lo = mid + 1
        else:
            hi = mid - 1

    if best_count == 0:
        raise ValueError(
            f"Bucket dict_{bucket_name} single top entry still exceeds size cap "
            f"(max_uncompressed={max_uncompressed_bytes}, max_compressed={max_compressed_bytes})."
        )

    kept_keys = sorted(ranked_words[:best_count])
    pruned = len(ranked_words) - best_count
    print(
        f"[cap] dict_{bucket_name}: trimmed {pruned:,} rare entries -> kept {best_count:,} "
        f"to satisfy <= {max_uncompressed_bytes // (1024 * 1024)} MiB raw / "
        f"<= {max_compressed_bytes // (1024 * 1024)} MiB gz."
    )
    return {k: bucket_map[k] for k in kept_keys}


def parse_level_text_file(path: Path, level_num: int) -> Dict[str, Any]:
    with open_text_stream(str(path)) as fh:
        raw_text = fh.read()

    lines = raw_text.replace("\r\n", "\n").splitlines()
    first_non_blank_idx = next((idx for idx, ln in enumerate(lines) if ln.strip()), -1)
    if first_non_blank_idx == -1:
        raise ValueError(f"Level file {path} is empty.")

    first_line = lines[first_non_blank_idx].strip()
    has_headline = (
        len(first_line.split()) <= 14
        and not first_line.endswith(".")
        and not first_line.endswith("!")
        and not first_line.endswith("?")
    )
    title = first_line if has_headline else f"Edition No. {level_num}"
    body_lines = lines[first_non_blank_idx + 1 :] if has_headline else lines
    body = "\n".join(body_lines).strip()
    wc = count_words(body)

    return {
        "level": level_num,
        "title": title,
        "theme": "MIXED",
        "wordCount": wc,
        "body": body,
        "handcraftedClues": {},
    }


def ingest_levels_dir(levels_dir: Path, allow_short_levels: bool) -> Dict[int, Dict[str, Any]]:
    if not levels_dir.is_dir():
        raise FileNotFoundError(f"Levels input directory not found: {levels_dir}")

    levels_by_num: Dict[int, Dict[str, Any]] = {}
    for entry in sorted(levels_dir.iterdir()):
        if not entry.is_file():
            continue
        m = LEVEL_FILE_RE.match(entry.name)
        if not m:
            continue
        lvl = int(m.group(1))
        if not (1 <= lvl <= MAX_CAMPAIGN_LEVEL):
            continue
        if lvl in levels_by_num:
            continue
        parsed = parse_level_text_file(entry, lvl)
        required_min = offline_campaign_word_count(lvl)
        if parsed["wordCount"] < required_min and not allow_short_levels:
            raise ValueError(
                f"Level {lvl} ({entry.name}) has {parsed['wordCount']} words, "
                f"below required minimum {required_min} (use --allow-short-levels to bypass)."
            )
        levels_by_num[lvl] = parsed
    return levels_by_num


def build_sample_dictionary() -> Dict[str, Dict[str, Any]]:
    """Provides rich multi-sense entries spanning a..z for immediate CDN & UI verification."""
    samples: List[Tuple[str, str, str, str, str, Optional[str], List[str], List[str]]] = [
        ("aurora", "Aurora", "/ɔːˈɹɔːɹə/", "Noun", "A natural electrical phenomenon creating luminous streamers of reddish or greenish light in polar skies.", "The green aurora rippled above the snowfields.", ["Polar lights", "Dawn"], ["Darkness"]),
        ("beacon", "Beacon", "/ˈbiːkən/", "Noun", "A fire or bright light set in a high or prominent position as a warning or guiding signal.", "A distant harbor beacon pulsed through the fog.", ["Signal", "Lighthouse"], ["Shadow"]),
        ("chronometer", "Chronometer", "/kɹəˈnɒmɪtə/", "Noun", "An instrument for measuring time accurately, especially one used in navigation at sea.", "The captain checked the brass chronometer before noon.", ["Timepiece", "Clock"], []),
        ("deluge", "Deluge", "/ˈdɛljuːdʒ/", "Noun", "A severe flood or heavy downpour of rain.", "An overnight deluge filled the coastal reservoirs.", ["Flood", "Downpour"], ["Drought"]),
        ("ephemeral", "Ephemeral", "/ɪˈfɛməɹəl/", "Adjective", "Lasting for a very short time.", "Morning frost on the meadow proved ephemeral.", ["Fleeting", "Transient"], ["Permanent", "Enduring"]),
        ("fjord", "Fjord", "/fjɔːd/", "Noun", "A long, narrow, deep inlet of the sea between high cliffs, typically formed by submergence of a glaciated valley.", "Quiet ferries crossed the sunlit Norwegian fjord.", ["Inlet", "Sound"], []),
        ("gravity", "Gravity", "/ˈɡɹævɪti/", "Noun", "The force that attracts a body toward the center of the earth or any physical body having mass.", "Gravity keeps the planets in steady orbits.", ["Attraction", "Pull"], ["Weightlessness"]),
        ("horizon", "Horizon", "/həˈɹaɪzən/", "Noun", "The line at which the earth's surface and the sky appear to meet.", "Golden clouds gathered along the western horizon.", ["Skyline", "Vista"], []),
        ("interferometry", "Interferometry", "/ˌɪntəfɪəˈɹɒmɪtɹi/", "Noun", "A technique in which electromagnetic waves are superimposed to extract precise structural measurements.", "Radio interferometry revealed crisp rings around the young star.", ["Measurement"], []),
        ("journal", "Journal", "/ˈdʒɜːnəl/", "Noun", "A daily record of news, observations, and events of a personal or scholarly nature.", "Her botanical journal preserved sketches of alpine ferns.", ["Chronicle", "Ledger"], []),
        ("kiln", "Kiln", "/kɪln/", "Noun", "A furnace or oven for burning, baking, or drying pottery, bricks, or limestone.", "Earthenware bowls cooled overnight inside the brick kiln.", ["Furnace", "Oven"], []),
        ("luminous", "Luminous", "/ˈluːmɪnəs/", "Adjective", "Full of or shedding steady light; bright or shining, especially in the dark.", "Luminous algae traced the wake of the wooden skiff.", ["Radiant", "Glowing"], ["Dim", "Murky"]),
        ("meridian", "Meridian", "/məˈɹɪdiən/", "Noun", "A circle of constant longitude passing through a given place on the earth's surface and the terrestrial poles.", "Astronomers aligned the brass telescope with the local meridian.", ["Longitude"], []),
        ("nebula", "Nebula", "/ˈnɛbjʊlə/", "Noun", "A giant interstellar cloud of dust, hydrogen, helium, and ionized gases.", "Infrared detectors mapped filaments inside the Orion nebula.", ["Starcloud"], []),
        ("observatory", "Observatory", "/əbˈzɜːvətəɹi/", "Noun", "A room or building housing an astronomical telescope or other scientific equipment for studying natural phenomena.", "Snow dusted the copper dome of the mountain observatory.", ["Lookout", "Station"], []),
        ("parchment", "Parchment", "/ˈpɑːtʃmənt/", "Noun", "A stiff, flat, thin material made from prepared animal skin and used as a durable writing surface.", "Ink remained crisp on the medieval parchment folio.", ["Vellum", "Scroll"], []),
        ("quoin", "Quoin", "/kɔɪn/", "Noun", "A wedge or expandable metal block used by printers to lock type firmly inside a chase.", "The compositor tightened each steel quoin with a locking key.", ["Wedge", "Lock"], []),
        ("reservoir", "Reservoir", "/ˈɹɛzəvwɑː/", "Noun", "A large natural or artificial lake used as a source of water supply.", "Spring snowmelt replenished the valley reservoir.", ["Basin", "Cistern"], []),
        ("spectrometer", "Spectrometer", "/spɛkˈtɹɒmɪtə/", "Noun", "An apparatus used for recording and measuring spectra, especially as a method of analysis.", "A cooled spectrometer separated starlight into narrow emission lines.", ["Analyzer"], []),
        ("telescope", "Telescope", "/ˈtɛlɪskəʊp/", "Noun", "An optical instrument designed to make distant objects appear nearer.", "Through the refracting telescope, Saturn's rings appeared razor sharp.", ["Spyglass"], []),
        ("umbra", "Umbra", "/ˈʌmbɹə/", "Noun", "The fully shaded inner region of a shadow cast by an opaque object, especially during an eclipse.", "Observers waited inside the path of the lunar umbra.", ["Shadow"], ["Highlight"]),
        ("viaduct", "Viaduct", "/ˈvaɪədʌkt/", "Noun", "A long bridge-like structure, typically a series of arches, carrying a road or railway across a valley.", "Stone arches of the nineteenth-century viaduct spanned the gorge.", ["Bridge", "Span"], []),
        ("waterline", "Waterline", "/ˈwɔːtəlaɪn/", "Noun", "The level normally reached by the water on the side of a ship or coastal structure.", "Salt crystals dried along the wooden hull's waterline.", ["Tidemark"], []),
        ("xenon", "Xenon", "/ˈzɛnɒn/", "Noun", "A heavy, colorless, odorless noble gas used in specialized lamps and ion thrusters.", "Ion engines pulsed softly with faint blue xenon exhaust.", ["Noble gas"], []),
        ("yardarm", "Yardarm", "/ˈjɑːdɑːm/", "Noun", "Either end of a ship's yard from which signal flags or lanterns are hung.", "Signal lanterns swayed from the frigate's starboard yardarm.", ["Spar"], []),
        ("zenith", "Zenith", "/ˈzɛnɪθ/", "Noun", "The point in the sky or celestial sphere directly above an observer.", "The comet passed near the zenith shortly before dawn.", ["Peak", "Apex"], ["Nadir"]),
    ]

    store: Dict[str, Dict[str, Any]] = {}
    for norm, word, phonetic, pos, defn, ex, syns, ants in samples:
        merge_dict_entry(
            store=store,
            norm_word=norm,
            display_word=word,
            phonetic=phonetic,
            pos=pos,
            senses=[{"definition": defn, "example": ex, "synonyms": syns[:2], "antonyms": ants[:2]}],
            pos_synonyms=syns,
            pos_antonyms=ants,
        )
    merge_dict_entry(
        store=store,
        norm_word="aurora",
        display_word="Aurora",
        phonetic="/ɔːˈɹɔːɹə/",
        pos="Noun",
        senses=[{"definition": "The dawn or first light of morning.", "example": "Travelers set out at aurora.", "synonyms": ["Daybreak"], "antonyms": ["Dusk"]}],
        pos_synonyms=["Daybreak"],
        pos_antonyms=["Dusk"],
    )
    merge_dict_entry(
        store=store,
        norm_word="beacon",
        display_word="Beacon",
        phonetic="/ˈbiːkən/",
        pos="Verb",
        senses=[{"definition": "To shine like a guiding light or act as a signal.", "example": "Lanterns beaconed from the stone pier.", "synonyms": ["Guide", "Shine"], "antonyms": []}],
        pos_synonyms=["Guide", "Shine"],
        pos_antonyms=[],
    )
    return store


def build_sample_levels(repo_root: Path) -> Dict[int, Dict[str, Any]]:
    """Generates a valid sample batch (Levels 1..100) using bundled level_0001.txt plus deterministic editorial passages."""
    levels: Dict[int, Dict[str, Any]] = {}
    lv1_path = repo_root / "app" / "src" / "main" / "assets" / "levels" / "level_0001.txt"
    if lv1_path.is_file():
        levels[1] = parse_level_text_file(lv1_path, 1)
        levels[1]["theme"] = "HISTORY"

    themes = ["ASTRONOMY", "BIOLOGY", "HISTORY", "LITERATURE", "TECHNOLOGY", "WORLD"]
    sample_paragraphs = [
        (
            "Astronomers atop the high ridge aligned the brass meridian telescope before dusk settled across the valley. "
            "Cool mountain air steadied the shimmering starlight while spectrographs recorded crisp emission lines from distant nebulae. "
            "Each photographic glass plate preserved subtle filaments of glowing hydrogen and silicate dust swirling around newborn suns."
        ),
        (
            "Along the tidal sanctuary below the cliffs, field botanists catalogued luminescent algae and hardy coastal ferns in waterproof ledgers. "
            "Rising equinoctial tides carried mineral nutrients through mangrove roots, sustaining delicate shells and darting silver fry until morning. "
            "Careful transects revealed how seasonal currents reshaped sandbars across decades of shifting weather."
        ),
        (
            "Inside the harbor archive, restorers unrolled weathered maritime parchment charts inked during nineteenth-century voyages. "
            "Copper barometers, brass chronometers, and hand-stitched logbooks traced forgotten routes linking distant port cities through monsoon seasons. "
            "Every marginal note recorded wind bearings, lighthouse beacons, and soundings taken beside rocky breakwaters."
        ),
        (
            "Down in the composing hall, master punchcutters inspected steel matrices under amber lamps before locking broadsheet columns into iron chases. "
            "Fresh cotton-rag newsprint absorbed linseed ink cleanly as twin cylinders turned with rhythmic mechanical precision. "
            "Before daybreak, neatly folded editions reached railway platforms, quiet reading rooms, and bustling waterfront markets."
        ),
    ]

    for lvl in range(1, BATCH_SIZE + 1):
        if lvl in levels:
            continue
        target_words = offline_campaign_word_count(lvl)
        theme = themes[(lvl - 1) % len(themes)]
        paras: List[str] = []
        total = 0
        idx = 0
        while total < target_words:
            base = sample_paragraphs[(lvl + idx) % len(sample_paragraphs)]
            para = f"Dispatch section {idx + 1} for edition {lvl}: {base}"
            paras.append(para)
            total += count_words(para)
            idx += 1
        body = "\n\n".join(paras)
        levels[lvl] = {
            "level": lvl,
            "title": f"Sample Editorial Folio No. {lvl}",
            "theme": theme,
            "wordCount": count_words(body),
            "body": body,
            "handcraftedClues": {},
        }
    return levels


def _merge_level_batches(
    preserved: List[Dict[str, Any]],
    newly_written: List[Dict[str, Any]],
) -> List[Dict[str, Any]]:
    by_id: Dict[str, Dict[str, Any]] = {}
    for item in preserved:
        if isinstance(item, dict) and item.get("id"):
            by_id[str(item["id"])] = item
    for item in newly_written:
        by_id[str(item["id"])] = item
    return sorted(by_id.values(), key=lambda x: (int(x.get("batchIndex", 0)), str(x.get("id", ""))))


def merge_preserved_manifest(
    content_version: str,
    preserved_manifest: Optional[Dict[str, Any]] = None,
    dictionary_packs: Optional[List[Dict[str, Any]]] = None,
    level_batches: Optional[List[Dict[str, Any]]] = None,
    news_packs: Optional[List[Dict[str, Any]]] = None,
    topic_packs: Optional[List[Dict[str, Any]]] = None,
    daily_packs: Optional[List[Dict[str, Any]]] = None,
    news_updated_at_utc: Optional[str] = None,
    news_retention_days: Optional[int] = None,
) -> Dict[str, Any]:
    """
    Merges newly built CDN descriptors with an existing manifest.json so updating
    one domain (e.g. dict/, levels/, news/, topics/, or daily/) never wipes the others.
    """
    base = preserved_manifest if isinstance(preserved_manifest, dict) else {}

    resolved_dict = (
        list(dictionary_packs)
        if dictionary_packs is not None
        else list(base.get("dictionaryPacks", []))
    )

    preserved_levels = base.get("levelBatches") if isinstance(base.get("levelBatches"), list) else []
    if level_batches is not None:
        resolved_levels = (
            _merge_level_batches(preserved_levels, level_batches)
            if preserved_levels and level_batches
            else list(level_batches)
        )
    else:
        resolved_levels = list(preserved_levels)

    resolved_news = (
        list(news_packs)
        if news_packs is not None
        else list(base.get("newsPacks", []))
    )
    resolved_topics = (
        list(topic_packs)
        if topic_packs is not None
        else list(base.get("topicPacks", []))
    )
    resolved_daily = (
        list(daily_packs)
        if daily_packs is not None
        else list(base.get("dailyPacks", []))
    )
    resolved_news_updated = (
        news_updated_at_utc
        if news_updated_at_utc is not None
        else str(base.get("newsUpdatedAtUtc", "") or "")
    )
    resolved_news_retention = (
        int(news_retention_days)
        if news_retention_days is not None
        else int(base.get("newsRetentionDays", 15) or 15)
    )

    return {
        "schemaVersion": 1,
        "contentVersion": content_version,
        "generatedAtUtc": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "newsUpdatedAtUtc": resolved_news_updated,
        "newsRetentionDays": resolved_news_retention,
        "dictionaryPacks": resolved_dict,
        "newsPacks": resolved_news,
        "topicPacks": resolved_topics,
        "dailyPacks": resolved_daily,
        "levelBatches": resolved_levels,
    }


def shard_and_write_packs(
    out_dir: Path,
    dict_store: Dict[str, Dict[str, Any]],
    levels_by_num: Dict[int, Dict[str, Any]],
    content_version: str,
    baseline_vocab: Optional[Set[str]] = None,
    freq_ranks: Optional[Dict[str, int]] = None,
    max_dict_compressed_bytes: int = DEFAULT_MAX_DICT_COMPRESSED_BYTES,
    max_dict_uncompressed_bytes: int = DEFAULT_MAX_DICT_UNCOMPRESSED_BYTES,
    preserved_manifest: Optional[Dict[str, Any]] = None,
) -> Tuple[Dict[str, Any], Set[str], Set[str]]:
    out_dir.mkdir(parents=True, exist_ok=True)
    dict_dir = out_dir / "dict"
    levels_dir = out_dir / "levels"
    vocab = baseline_vocab or set()
    ranks = freq_ranks or {}

    written_dict_ids: Set[str] = set()
    written_level_ids: Set[str] = set()

    # 1. Shard dictionary by starting letter a..z + other
    dict_descriptors: Optional[List[Dict[str, Any]]] = None
    if dict_store:
        dict_descriptors = []
        buckets: Dict[str, Dict[str, Dict[str, Any]]] = {}
        for norm_word in sorted(dict_store.keys()):
            b = bucket_for_word(norm_word)
            buckets.setdefault(b, {})[norm_word] = dict_store[norm_word]

        ordered_buckets = [chr(c) for c in range(ord("a"), ord("z") + 1)] + ["other"]
        for b in ordered_buckets:
            bucket_map = buckets.get(b)
            if not bucket_map:
                continue
            capped_map = _cap_dict_bucket(
                bucket_name=b,
                bucket_map=bucket_map,
                baseline_vocab=vocab,
                freq_ranks=ranks,
                max_compressed_bytes=max_dict_compressed_bytes,
                max_uncompressed_bytes=max_dict_uncompressed_bytes,
            )
            pack_id = f"dict_{b}"
            rel_path = f"dict/{pack_id}.json.gz"
            sha, byte_len, _ = write_gzip_json(
                dict_dir / f"{pack_id}.json.gz",
                capped_map,
                max_compressed_bytes=max_dict_compressed_bytes,
                max_uncompressed_bytes=max_dict_uncompressed_bytes,
            )
            written_dict_ids.add(pack_id)
            dict_descriptors.append(
                {
                    "id": pack_id,
                    "bucket": b,
                    "path": rel_path,
                    "sha256": sha,
                    "compressedBytes": byte_len,
                    "entryCount": len(capped_map),
                }
            )

    # 2. Group levels into batches of 100 (levels_0001_0100.json.gz .. levels_9901_10000.json.gz)
    newly_written_levels: Optional[List[Dict[str, Any]]] = None
    if levels_by_num:
        newly_written_levels = []
        batches: Dict[int, List[Dict[str, Any]]] = {}
        for lvl in sorted(levels_by_num.keys()):
            batch_idx = (lvl - 1) // BATCH_SIZE
            batches.setdefault(batch_idx, []).append(levels_by_num[lvl])

        for batch_idx in sorted(batches.keys()):
            start_lvl = batch_idx * BATCH_SIZE + 1
            end_lvl = (batch_idx + 1) * BATCH_SIZE
            batch_id = f"levels_{start_lvl:04d}_{end_lvl:04d}"
            rel_path = f"levels/{batch_id}.json.gz"
            payload = {
                "batchIndex": batch_idx,
                "startLevel": start_lvl,
                "endLevel": end_lvl,
                "levels": batches[batch_idx],
            }
            sha, byte_len, _ = write_gzip_json(
                levels_dir / f"{batch_id}.json.gz",
                payload,
                max_compressed_bytes=MAX_PACK_BYTES,
                max_uncompressed_bytes=None,
            )
            written_level_ids.add(batch_id)
            newly_written_levels.append(
                {
                    "id": batch_id,
                    "batchIndex": batch_idx,
                    "startLevel": start_lvl,
                    "endLevel": end_lvl,
                    "path": rel_path,
                    "sha256": sha,
                    "compressedBytes": byte_len,
                    "levelCount": len(batches[batch_idx]),
                }
            )

    manifest = merge_preserved_manifest(
        content_version=content_version,
        preserved_manifest=preserved_manifest,
        dictionary_packs=dict_descriptors,
        level_batches=newly_written_levels,
    )
    manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    (out_dir / "manifest.json").write_bytes(manifest_bytes)
    return manifest, written_dict_ids, written_level_ids


def validate_output_directory(
    out_dir: Path,
    written_dict_ids: Optional[Set[str]] = None,
    written_level_ids: Optional[Set[str]] = None,
    max_dict_compressed_bytes: int = DEFAULT_MAX_DICT_COMPRESSED_BYTES,
    max_dict_uncompressed_bytes: int = DEFAULT_MAX_DICT_UNCOMPRESSED_BYTES,
) -> None:
    manifest_path = out_dir / "manifest.json"
    if not manifest_path.is_file():
        raise AssertionError(f"Missing manifest.json in {out_dir}")

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    assert manifest.get("schemaVersion") == 1, "manifest schemaVersion must be 1"

    for desc in manifest.get("dictionaryPacks", []):
        pack_path = out_dir / desc["path"]
        must_exist = written_dict_ids is None or desc["id"] in written_dict_ids
        if not pack_path.is_file():
            if must_exist:
                raise AssertionError(f"Missing dictionary pack {pack_path}")
            # Preserved externally from another directory; verify descriptor shape cleanly
            assert desc.get("sha256") and desc.get("path"), f"Malformed preserved dict descriptor {desc}"
            continue
        raw_gz = pack_path.read_bytes()
        assert len(raw_gz) == desc["compressedBytes"], f"Byte mismatch for {desc['id']}"
        assert len(raw_gz) <= max_dict_compressed_bytes, (
            f"Pack {desc['id']} exceeds compressed cap {max_dict_compressed_bytes} bytes"
        )
        assert sha256_bytes(raw_gz) == desc["sha256"], f"SHA-256 mismatch for {desc['id']}"
        raw_json_bytes = gzip.decompress(raw_gz)
        assert len(raw_json_bytes) <= max_dict_uncompressed_bytes, (
            f"Pack {desc['id']} exceeds uncompressed RAM cap {max_dict_uncompressed_bytes} bytes"
        )
        unpacked = json.loads(raw_json_bytes.decode("utf-8"))
        assert isinstance(unpacked, dict) and len(unpacked) == desc["entryCount"], f"Entry count mismatch for {desc['id']}"

    for desc in manifest.get("levelBatches", []):
        batch_path = out_dir / desc["path"]
        must_exist = written_level_ids is None or desc["id"] in written_level_ids
        if not batch_path.is_file():
            if must_exist:
                raise AssertionError(f"Missing level batch {batch_path}")
            assert desc.get("sha256") and desc.get("path"), f"Malformed preserved level descriptor {desc}"
            continue
        raw_gz = batch_path.read_bytes()
        assert len(raw_gz) == desc["compressedBytes"], f"Byte mismatch for {desc['id']}"
        assert len(raw_gz) <= MAX_PACK_BYTES, f"Batch {desc['id']} exceeds {MAX_PACK_BYTES} bytes"
        assert sha256_bytes(raw_gz) == desc["sha256"], f"SHA-256 mismatch for {desc['id']}"
        unpacked = json.loads(gzip.decompress(raw_gz).decode("utf-8"))
        assert len(unpacked.get("levels", [])) == desc["levelCount"], f"Level count mismatch for {desc['id']}"

    for section_name in ("newsPacks", "topicPacks", "dailyPacks"):
        for desc in manifest.get(section_name, []):
            pack_path = out_dir / desc["path"]
            if not pack_path.is_file():
                assert desc.get("sha256") and desc.get("path"), f"Malformed preserved {section_name} descriptor {desc}"
                continue
            raw_gz = pack_path.read_bytes()
            assert len(raw_gz) == desc["compressedBytes"], f"Byte mismatch for {desc['id']}"
            assert sha256_bytes(raw_gz) == desc["sha256"], f"SHA-256 mismatch for {desc['id']}"
            unpacked = json.loads(gzip.decompress(raw_gz).decode("utf-8"))
            assert len(unpacked.get("articles", [])) == desc["articleCount"], f"Article count mismatch for {desc['id']}"


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Build & validate WordHunt static CDN packs for GitHub + jsDelivr.")
    parser.add_argument("--dict-input", help="Path or URL to Kaikki English .jsonl(.gz) or FreeDictionary/custom .json(.gz)")
    parser.add_argument(
        "--download-kaikki",
        action="store_true",
        help="Download the official combined Kaikki English JSONL dump first and use it as --dict-input",
    )
    parser.add_argument(
        "--kaikki-url",
        default=KAIKKI_ENGLISH_URL,
        help=f"Custom Kaikki English JSONL URL (default: {KAIKKI_ENGLISH_URL})",
    )
    parser.add_argument(
        "--kaikki-cache",
        default="/tmp/kaikki-en.jsonl",
        help="Local cache path when using --download-kaikki (default: /tmp/kaikki-en.jsonl)",
    )
    parser.add_argument(
        "--wordnet-bin",
        default="app/src/main/assets/wordnet_lexicon.bin",
        help="WordNet baseline asset to merge into dictionary packs (default: app/src/main/assets/wordnet_lexicon.bin)",
    )
    parser.add_argument(
        "--wordfreq-bin",
        default="app/src/main/assets/word_freq.bin",
        help="Bundled word frequency rank asset for Kaikki filtering & bucket priority (default: app/src/main/assets/word_freq.bin)",
    )
    parser.add_argument(
        "--cmudict-bin",
        default="app/src/main/assets/cmudict_rhyme.bin",
        help="Bundled CMUdict rhyme asset for Kaikki baseline retention (default: app/src/main/assets/cmudict_rhyme.bin)",
    )
    parser.add_argument("--no-wordnet", action="store_true", help="Skip merging wordnet_lexicon.bin baseline")
    parser.add_argument("--levels-input", help="Directory containing level_0001.txt(.gz) .. level_10000.txt(.gz)")
    parser.add_argument("--allow-short-levels", action="store_true", help="Allow level files shorter than LevelSpec word-count curve")
    parser.add_argument(
        "--preserve-manifest",
        help="Existing manifest.json path whose untouched sections (e.g. levelBatches during dict-only rebuilds) are preserved",
    )
    parser.add_argument(
        "--max-dict-compressed-mb",
        type=float,
        default=4.0,
        help="Max compressed MiB per dict_<letter>.json.gz pack (default: 4.0 MiB)",
    )
    parser.add_argument(
        "--max-dict-uncompressed-mb",
        type=float,
        default=15.0,
        help="Max uncompressed MiB per dict_<letter>.json for low-RAM Android devices (default: 15.0 MiB)",
    )
    parser.add_argument("--sample", action="store_true", help="Generate a valid self-contained sample dataset (a..z + batch 0001_0100)")
    parser.add_argument("--out", default="./dist_cdn", help="Output directory (default: ./dist_cdn)")
    parser.add_argument(
        "--content-version",
        default=dt.datetime.now(dt.timezone.utc).strftime("%Y.%m.%d.1"),
        help="Manifest contentVersion string (default: YYYY.MM.DD.1)",
    )
    args = parser.parse_args(argv)

    if not args.sample and not args.dict_input and not args.download_kaikki and not args.levels_input:
        parser.error("Provide --sample, --download-kaikki, --dict-input, and/or --levels-input.")

    repo_root = Path(__file__).resolve().parents[2]
    out_dir = Path(args.out)

    def resolve_asset(raw: Optional[str]) -> Optional[Path]:
        if not raw:
            return None
        p = Path(raw)
        return p if p.is_absolute() else (repo_root / p)

    wn_path = None if args.no_wordnet else resolve_asset(args.wordnet_bin)
    wf_path = resolve_asset(args.wordfreq_bin)
    cmu_path = resolve_asset(args.cmudict_bin)
    baseline_vocab, freq_ranks = load_baseline_vocab(wn_path, wf_path, cmu_path)
    if baseline_vocab:
        print(f"[vocab] Loaded {len(baseline_vocab):,} baseline words ({len(freq_ranks):,} ranked) from bundled assets.")

    preserved_manifest: Optional[Dict[str, Any]] = None
    if args.preserve_manifest:
        pm_path = Path(args.preserve_manifest)
        if pm_path.is_file():
            preserved_manifest = json.loads(pm_path.read_text(encoding="utf-8"))
            print(
                f"[manifest] Preserving untouched sections from {pm_path} "
                f"(dictPacks={len(preserved_manifest.get('dictionaryPacks', []))}, "
                f"levelBatches={len(preserved_manifest.get('levelBatches', []))}, "
                f"newsPacks={len(preserved_manifest.get('newsPacks', []))}, "
                f"topicPacks={len(preserved_manifest.get('topicPacks', []))})."
            )
        else:
            print(f"[manifest] Note: --preserve-manifest target {pm_path} not found yet; creating fresh manifest.")

    dict_store: Dict[str, Dict[str, Any]] = {}
    levels_by_num: Dict[int, Dict[str, Any]] = {}

    if args.sample:
        dict_store = build_sample_dictionary()
        levels_by_num = build_sample_levels(repo_root)

    dict_input = args.dict_input
    if args.download_kaikki and not dict_input:
        dict_input = str(download_kaikki_dump(args.kaikki_url, Path(args.kaikki_cache)))

    if dict_input:
        ingested = ingest_kaikki_or_json(dict_input, dict_store, baseline_vocab=baseline_vocab)
        print(f"[dict] Ingested {ingested:,} dictionary records from {dict_input} -> {len(dict_store):,} unique words")

    if not args.no_wordnet and not args.sample and (dict_input or not args.levels_input):
        if wn_path is not None:
            wn_added = ingest_wordnet_baseline(wn_path, dict_store)
            if wn_added:
                print(f"[dict] Merged {wn_added:,} baseline entries from {wn_path}")

    if args.levels_input:
        levels_dir = Path(args.levels_input)
        parsed_levels = ingest_levels_dir(levels_dir, allow_short_levels=args.allow_short_levels)
        levels_by_num.update(parsed_levels)
        print(f"[levels] Ingested {len(parsed_levels)} levels from {levels_dir}")

    max_comp_bytes = int(args.max_dict_compressed_mb * 1024 * 1024)
    max_raw_bytes = int(args.max_dict_uncompressed_mb * 1024 * 1024)

    manifest, written_dict_ids, written_level_ids = shard_and_write_packs(
        out_dir=out_dir,
        dict_store=dict_store,
        levels_by_num=levels_by_num,
        content_version=args.content_version,
        baseline_vocab=baseline_vocab,
        freq_ranks=freq_ranks,
        max_dict_compressed_bytes=max_comp_bytes,
        max_dict_uncompressed_bytes=max_raw_bytes,
        preserved_manifest=preserved_manifest,
    )
    validate_output_directory(
        out_dir,
        written_dict_ids=written_dict_ids,
        written_level_ids=written_level_ids,
        max_dict_compressed_bytes=max_comp_bytes,
        max_dict_uncompressed_bytes=max_raw_bytes,
    )

    total_dict_bytes = sum(p["compressedBytes"] for p in manifest["dictionaryPacks"])
    total_lvl_bytes = sum(p["compressedBytes"] for p in manifest["levelBatches"])
    print(
        f"[ok] Built & verified CDN output in {out_dir}: "
        f"{len(manifest['dictionaryPacks'])} dict packs ({total_dict_bytes} bytes), "
        f"{len(manifest['levelBatches'])} level batches ({total_lvl_bytes} bytes)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
