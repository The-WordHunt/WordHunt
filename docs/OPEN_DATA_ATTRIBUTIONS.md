# Open-Data Attributions & Licenses (Draft for Settings / About)

> **Status:** Draft prepared at **Step 13** (Offline/CDN Finalization Check). Wire into the app's Settings/About dialog and finalize Play Store release & `minifyEnabled` hardening **after Phase 3 Multiplayer** is complete.

---

## 1. Dictionary & Lexical Data
- **Wiktionary (via Kaikki.org)** — English dictionary definitions, pronunciations, examples, synonyms, and antonyms served via CDN packs (`dict/dict_a.json.gz` … `dict_z.json.gz`).
  - License: **Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)** / GFDL where applicable.
  - Sources: https://kaikki.org/dictionary/English/ · https://en.wiktionary.org/
- **Princeton WordNet 3.0** — Bundled offline lexical baseline (`wordnet_lexicon.bin`) and clue hints.
  - License: **WordNet 3.0 License** (Princeton University).
  - Source: https://wordnet.princeton.edu/
- **CMU Pronouncing Dictionary (`cmudict`)** — Bundled offline phonetic/rhyme index (`cmudict_rhyme.bin`).
  - License: **BSD-style Permissive License** (Carnegie Mellon University).
  - Source: http://www.speech.cs.cmu.edu/cgi-bin/cmudict
- **Free Dictionary API** — Optional Layer-3 online fallback lookup when a word is missing from bundled and CDN packs.
  - Source: https://dictionaryapi.dev/

## 2. Campaign Levels, Literature & Knowledge Topics
- **Project Gutenberg (via Gutendex)** — Public-domain literature passages across bundled Batch 1 (`app/src/main/assets/levels/`) and CDN campaign level batches (`levels/levels_*.json.gz`).
  - License: **Public Domain** (per Project Gutenberg terms; remove trademarks if redistributing outside app terms).
  - Sources: https://www.gutenberg.org/ · https://gutendex.com/
- **Wikipedia / Wikimedia Foundation** — Encyclopedia summaries for Knowledge Topics (`topics/topic_*.json.gz`) and Layer-3 topic lookups.
  - License: **CC BY-SA 4.0**.
  - Source: https://en.wikipedia.org/
- **Open-Access Research APIs** (Layer-3 fallback) — **arXiv**, **OpenAlex**, **Europe PMC** (each subject to its respective publisher/preprint license and citation guidelines).

## 3. Daily Edition & Rolling News Feeds (15-Day Window)
Headlines and short dispatch excerpts are attributed with source name and link (`sourceUrl`) inside each passage. Packs are refreshed daily from public RSS/API feeds and automatically pruned after **15 days**:
- BBC News
- The Guardian
- NPR
- ScienceDaily
- NASA
- MIT News
- Phys.org
- Mongabay
- Smithsonian Magazine
- Ars Technica
- UN News
- Spaceflight News API

## 4. CDN Versioning Policy
- Live rolling updates use **`@main`** (`https://cdn.jsdelivr.net/gh/<user>/wordhunt-cdn-data@main`) so daily `news/` refreshes reach players without app updates.
- App verifies `manifest.json` (`ETag` + `If-None-Match`, 6h TTL for dictionary/topics/levels, 15m TTL for news) and enforces **raw `.json.gz` SHA-256 verification** (`Accept-Encoding: identity`) before replacing cached files atomically.
- Stable `dict/` and `levels/` packs remain cached locally and are not re-downloaded unless their SHA-256 changes in `manifest.json`.
