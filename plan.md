# WordHunt — 3-Layer Hybrid Architecture & GitHub + jsDelivr CDN Implementation Plan

> **For Next AI Studio / Workspace:** Read this file completely before writing any code. Execute **ONLY the first unchecked `[ ]` step** per turn (unless explicitly asked otherwise), keep all builds green (`compile_applet` + `./gradlew :app:testDebugUnitTest`), preserve existing contracts, mark completed checkboxes `[x]`, and append a factual entry to the **Progress Log** before handing off.

---

## 1. Why We Are Building This (Full Context & Decisions Made)

WordHunt (`namespace = "com.example"`, `applicationId = "com.aistudio.lexihunt.kmpqrz"`) serves two data-heavy features:
1. **Long-Press Dictionary (`WordMeaningDialog`)**: Detailed multi-part-of-speech definitions, phonetics, numbered senses, usage examples, synonyms, and antonyms when a player long-presses any word in a passage.
2. **10,000-Level Offline/Sync Campaign (`Levels` tab)**: Word-search editorial passages scaling from **1,000 words (Level 1)** up to **20,000 words (Level 10,000)** organized in batches of 100 levels (`LevelSpec.BATCH_SIZE = 100`).

### Why Not Live APIs Alone, and Why Not Full APK Bundling?
- **Live API bottleneck at scale:** Calling `dictionaryapi.dev` / Datamuse / Wikipedia directly on every lookup fails when offline and hits API rate-limits (`429`) or latency spikes if the app reaches lakhs of installs.
- **APK size limit:** Bundling 10,000 rich passages + 100,000+ full multi-sense dictionary entries inside the APK would exceed store/download limits.
- **Chosen Architecture — 3-Layer Hybrid Model backed by a Dedicated GitHub Data Repo + jsDelivr CDN (Zero Credit Card Required):**
  - **Layer 1 — Bundled Offline Base (Already Implemented in APK):**
    - Lightweight binary assets in `app/src/main/assets/`: `wordnet_lexicon.bin` (68,810 concise single-sense entries), `cmudict_rhyme.bin`, `word_freq.bin`, `CuratedPassages.kt`, and `OfflineLevelsSource` asset/deterministic generator fallback.
    - Guarantees zero-wait offline play even on first launch with no internet.
  - **Layer 2 — Static CDN Batch Packs on GitHub + jsDelivr / GitHub Pages (To Build Next):**
    - Pre-built, gzipped JSON packs (`.json.gz`, each kept well under jsDelivr's 50 MB / GitHub's 100 MB file cap — typically 0.5–4 MB each) + a root `manifest.json` hosted in a **separate dedicated public GitHub repo** (e.g., `wordhunt-cdn-data`, kept separate from the Android app source repo so app git pulls stay fast!).
    - Served globally via **jsDelivr CDN** (`https://cdn.jsdelivr.net/gh/<user>/wordhunt-cdn-data@main`) or **GitHub Pages** (`https://<user>.github.io/wordhunt-cdn-data`) — zero card required, zero server bills.
    - **Dictionary packs** sharded by starting letter (`dict/dict_a.json.gz` … `dict/dict_z.json.gz`, `dict/dict_other.json.gz`).
    - **Campaign level packs** batched 100 levels per file (`levels/levels_0001_0100.json.gz` … `levels/levels_9901_10000.json.gz`).
    - Downloaded lazily/in background, verified via SHA-256 checksum from `manifest.json`, and cached locally (Room + `filesDir/cdn_packs/`) so subsequent lookups and gameplay work **100% offline** with zero server cost.
  - **Layer 3 — Live API Fallback (Already Implemented — Rare Cache Miss Only):**
    - `WordClueEnricher` (`dictionaryapi.dev` → `datamuse.com`) and `PassageRepository` remote sources (Wikipedia, Gutendex, OpenAlex, RSS) are called **only** when an entry is missing from Layer 1 + downloaded Layer 2 CDN packs. Any live dictionary hit is persisted into Room (`cached_word_meanings`).

### Critical Design Rules (Do NOT Break)
1. **Keep In-Game `DEF` Clue Pills Concise & Anti-Spoiler:**
   - Do **NOT** alter `WordClueEnricher.fetchDictionaryDefinition` or `OfflineLexicon` concise `DEF` clue formatting (`12..85` chars, root-checked).
   - Detailed multi-sense entries belong strictly to **Long-Press Dictionary (`WordMeaningDialog`)** and **`observeWordMeaning`**.
2. **Preserve Already-Completed Baseline:**
   - `LexiHuntDatabase` (`PassageCacheDatabase.kt`) is currently at **version 3** with `cached_passages` and `cached_word_meanings` (`WordMeaningCacheDao`, max 600 cached entries). Do not break `MIGRATION_2_3` or downgrade schema.
   - `WordClueEnricher` uses **Moshi** (`Moshi.Builder().build()` + `Types.newParameterizedType`) instead of `org.json.*` so JSON parsing/serialization runs identically on both Android and JVM unit tests (`PuzzleEngineTest`). Maintain this pattern for CDN parsing too.
   - `WordClueEnricher.lookupWordMeaning(rawWord)` MUST remain offline-first (Layer 1 before network) so existing test `wordClueEnricher_resolvesArmHydrogenGravityOffline` continues to pass.
   - Never run Robolectric tests that require network Maven downloads in CI/sandbox (`ExampleRobolectricTest` fails offline on `MavenArtifactFetcher`). Keep new tests pure JVM (`PuzzleEngineTest.kt` / `CdnPackManagerTest.kt`) using `kotlinx.coroutines.runBlocking` + OkHttp mock interceptors + temp directories.

---

## 2. Exact GitHub CDN File Layout & JSON Contracts

Hosted root base URL (user chose **GitHub + jsDelivr / GitHub Pages**, e.g. `https://cdn.jsdelivr.net/gh/<github-user>/wordhunt-cdn-data@main` or `https://<github-user>.github.io/wordhunt-cdn-data`; remains host-agnostic via `CDN_BASE_URL` in `.env` / `.env.example` exposed as `BuildConfig.CDN_BASE_URL`):

```text
<CDN_BASE_URL>/
├── manifest.json
├── dict/
│   ├── dict_a.json.gz
│   ├── dict_b.json.gz
│   ├── ...
│   ├── dict_z.json.gz
│   └── dict_other.json.gz
├── news/
│   ├── daily_edition.json.gz
│   ├── news_top_headlines.json.gz
│   └── ... (1 rolling pack per HuntNewsCatalog beat, strictly trimmed to last 15 days)
├── topics/
│   ├── topic_astronomy_cosmos.json.gz
│   └── ... (1 evergreen curated pack per HuntTopicsCatalog topic)
└── levels/
    ├── levels_0001_0100.json.gz
    ├── levels_0101_0200.json.gz
    └── ... (up to levels_9901_10000.json.gz)
```

### 2.1 `manifest.json` Schema (Backward-Compatible Extension)
All new fields MUST have safe defaults in Kotlin/Moshi (`""`, `15`, `emptyList()`) so existing `dictionaryPacks` and `levelBatches` parsing never breaks:
```json
{
  "schemaVersion": 1,
  "contentVersion": "2026.12.17.1",
  "generatedAtUtc": "2026-12-17T08:00:00Z",
  "newsUpdatedAtUtc": "2026-12-17T08:00:00Z",
  "newsRetentionDays": 15,
  "dictionaryPacks": [
    {
      "id": "dict_a",
      "bucket": "a",
      "path": "dict/dict_a.json.gz",
      "sha256": "<hex>",
      "compressedBytes": 184320,
      "entryCount": 5240
    }
  ],
  "newsPacks": [
    {
      "id": "news_top_headlines",
      "categoryId": "news_top_headlines",
      "path": "news/news_top_headlines.json.gz",
      "sha256": "<hex>",
      "compressedBytes": 84210,
      "articleCount": 42,
      "latestPublishedDate": "2026-12-17"
    }
  ],
  "topicPacks": [
    {
      "id": "topic_astronomy_cosmos",
      "categoryId": "astronomy_cosmos",
      "path": "topics/topic_astronomy_cosmos.json.gz",
      "sha256": "<hex>",
      "compressedBytes": 142600,
      "articleCount": 28,
      "latestPublishedDate": "2026-12-17"
    }
  ],
  "levelBatches": [
    {
      "id": "levels_0001_0100",
      "batchIndex": 0,
      "startLevel": 1,
      "endLevel": 100,
      "path": "levels/levels_0001_0100.json.gz",
      "sha256": "<hex>",
      "compressedBytes": 312450,
      "levelCount": 100
    }
  ]
}
```

### 2.2 `dict/dict_<bucket>.json.gz` Schema (Uncompressed JSON)
Map keyed by lowercase normalized word (`PuzzleGenerator.normalizeWord`) for O(1) lookup, or list + map. **Use top-level object map keyed by normalized word** for fastest lookup after gzip decompression:
```json
{
  "aurora": {
    "word": "Aurora",
    "phonetic": "/ɔːˈɹɔːɹə/",
    "meanings": [
      {
        "partOfSpeech": "Noun",
        "synonyms": ["Polar lights", "Dawn"],
        "antonyms": ["Darkness"],
        "senses": [
          {
            "definition": "A natural electrical phenomenon creating streamers of reddish or greenish light in the sky.",
            "example": "The green aurora rippled above the snowfields.",
            "synonyms": ["Northern lights"],
            "antonyms": []
          }
        ]
      }
    ],
    "synonyms": ["Polar lights", "Dawn", "Northern lights"],
    "antonyms": ["Darkness"]
  }
}
```

### 2.3 `levels/levels_<start>_<end>.json.gz` Schema (Uncompressed JSON)
```json
{
  "batchIndex": 0,
  "startLevel": 1,
  "endLevel": 100,
  "levels": [
    {
      "level": 1,
      "title": "The Observatory on the Ridge",
      "theme": "SCIENCE",
      "wordCount": 1012,
      "body": "Paragraph one...\n\nParagraph two...",
      "handcraftedClues": {}
    }
  ]
}
```

### 2.4 `news/<beat>.json.gz` & `topics/topic_<id>.json.gz` Schema (Uncompressed JSON)
```json
{
  "categoryId": "news_top_headlines",
  "updatedAtUtc": "2026-12-17T08:00:00Z",
  "retentionDays": 15,
  "articles": [
    {
      "id": "rss_9f2a1c4b8e10",
      "title": "Global Summit Reaches Ocean Conservation Accord",
      "subtitle": "The Guardian · 2026-12-17",
      "sourceName": "The Guardian",
      "publishedDate": "2026-12-17",
      "theme": "WORLD",
      "wordCount": 940,
      "body": "Paragraph one...\n\nParagraph two...",
      "sourceUrl": "https://www.theguardian.com/..."
    }
  ]
}
```

---

## 3. Stepwise Execution Checklist

### [x] Step 1 — CDN Config, Data Contracts, and Sync State Store
**Goal:** Establish the Kotlin data models, DataStore sync metadata, and configurable `BuildConfig.CDN_BASE_URL` without changing runtime behavior yet.
- **Files to edit/create:**
  - `/.env.example`: Add uncommented empty/placeholder `CDN_BASE_URL=` so Secrets/env injection works without hardcoding URLs in source.
  - `/app/build.gradle.kts`: Ensure `defaultConfig` exposes `buildConfigField("String", "CDN_BASE_URL", "\"${project.findProperty("CDN_BASE_URL") ?: System.getenv("CDN_BASE_URL") ?: ""}\"")` (or verify Secrets plugin populates `BuildConfig.CDN_BASE_URL` cleanly with a safe `""` default when unset). **Do NOT alter `signingConfigs`, `namespace`, `applicationId`, or SDK versions.**
  - `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt`: Create `@Immutable` / data classes for `CdnManifest`, `DictPackDescriptor`, `LevelBatchDescriptor`, `CdnDictionaryEntry`, `CdnMeaningGroup`, `CdnMeaningSense`, `CdnLevelBatchPayload`, `CdnLevelEntry`, plus pure Moshi adapters/parsers (`parseManifestJson`, `parseDictPackJson`, `parseLevelBatchJson`) using `Moshi.Builder().build()` + `Types`.
  - `/app/src/main/java/com/example/data/local/CdnStateStore.kt`: Lightweight DataStore (`wordhunt_cdn_prefs`) storing `manifest_json_cached`, `manifest_etag`, `manifest_last_checked_ms`, and installed pack checksums (`pack_sha_<packId>`), plus optional runtime override URL for QA/testing.
- **Acceptance Criteria:**
  - `compile_applet` passes with `BuildConfig.CDN_BASE_URL` safely defaulting to `""` when unconfigured.
  - Pure JVM unit test in `PuzzleEngineTest.kt` verifies `CdnModels` Moshi parsing of sample `manifest.json`, dictionary pack JSON, and level batch JSON.

---

### [x] Step 2 — Python CDN Data-Pack Builder & Validator Script (`tools/cdn_builder/`)
**Goal:** Provide a reproducible, documented CLI script the developer can run locally or in Google Colab to stream public-domain dictionary dumps + level text files into GitHub/jsDelivr-ready `manifest.json` + `.json.gz` packs (strictly keeping every individual `.json.gz` < 25 MB, well under jsDelivr's 50 MB limit).
> **User Agreement Note:** Build the builder script + `--sample` test packs first. Before actually downloading/generating the **full 10,000 production level paragraphs**, discuss the source mix (Project Gutenberg books vs Wikipedia topics, reading tone, and word-count curve) with the user first!
- **Files to create:**
  - `/tools/cdn_builder/build_cdn_packs.py` (Python 3, stdlib-first streaming; supports streaming Kaikki's single combined English dump `kaikki.org-dictionary-English.jsonl` / `.jsonl.gz` line-by-line without needing to download dozens of sub-pages manually, plus optional Gutenberg/Wikipedia level fetcher & local folder ingestion).
    - **Features required:**
      1. `--dict-input <path|url>`: Streams Kaikki/Wiktionary combined English `.jsonl`/`.jsonl.gz` line-by-line (filtering to clean modern English entries), normalizes keys (`[a-z]+`), extracts `phonetic`, grouped `meanings` (max 5 senses per POS), `example`, `synonyms` (max 8), `antonyms` (max 8), and merges `app/src/main/assets/wordnet_lexicon.bin` as baseline so every bundled word is covered. Verifies every generated `dict_<letter>.json.gz` is well under 50 MB (jsDelivr limit).
      2. `--levels-input <dir>`: Reads `level_0001.txt`..`level_10000.txt` (or `.txt.gz`), splits title + body, validates minimum word count matching `LevelSpec.offlineCampaignWordCount`, groups into batches of 100 (`levels_0001_0100.json.gz`..`levels_9901_10000.json.gz`).
      3. `--sample`: Generates a complete small valid test dataset (`manifest.json`, `dict/dict_a.json.gz`..`dict_z.json.gz`, and `levels/levels_0001_0100.json.gz`) in `./dist_cdn/` with real gzip + SHA-256 checksums so GitHub repo upload + jsDelivr/GitHub Pages can be tested immediately before full 10,000-level curation.
      4. `--out <dir>`: Outputs `manifest.json`, `dict/*.json.gz`, `levels/*.json.gz` with deterministic `sha256`, `compressedBytes`, `entryCount`/`levelCount`, plus an automatic file-size assertion (`<= 45 MB` per pack).
  - `/tools/cdn_builder/README.md`: Step-by-step usage guide (which single Kaikki URL to use instead of the many index links, `--sample` quick test, Colab/PC execution, and exact `git` push commands for the separate `wordhunt-cdn-data` GitHub repo + enabling jsDelivr/GitHub Pages + jsDelivr cache-purge/tag-bump tips).
- **Acceptance Criteria:**
  - Running `python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test` exits `0` and produces valid gzipped packs + `manifest.json` whose SHA-256 hashes match the generated `.json.gz` files.

---

### [x] Step 3 — Android `CdnPackManager` (Download, SHA-256 Verify, Atomic Disk Cache)
**Goal:** Build the Android client layer that safely fetches `manifest.json` and on-demand `.json.gz` packs from GitHub/jsDelivr CDN and persists them in internal app storage.
- **Files to create:**
  - `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt`
- **Requirements:**
  - Constructor accepts `context: Context`, `client: OkHttpClient = NetworkClient.okHttpClient`, `cdnStateStore: CdnStateStore`, `baseUrlProvider: () -> String = { BuildConfig.CDN_BASE_URL.trim().trimEnd('/') }`.
  - Uses a mutex (`Mutex`) per pack ID / manifest refresh so concurrent word taps or scroll events never trigger duplicate downloads.
  - **CRITICAL `.json.gz` OkHttp / CDN Guard:** When downloading `.json.gz` files from jsDelivr / GitHub Pages / GitHub Raw, explicitly pass `.header("Accept-Encoding", "identity")` on the request so OkHttp does NOT auto-inject `Accept-Encoding: gzip` and transparently strip/decompress the stream before SHA-256 hashing; and when reading local/downloaded bytes, verify GZIP magic bytes (`0x1f, 0x8b`) before wrapping in `GZIPInputStream` (if already plain JSON `{...}` due to an upstream proxy, gracefully hash/read appropriately).
  - **If `baseUrl` is blank:** returns cleanly (`null`/no-op) with zero exceptions so offline/local builds work identically.
  - **`refreshManifest(force: Boolean = false): CdnManifest?`:**
    - Throttles network manifest checks (e.g. skip if checked < 6 hours ago unless `force = true`, returning cached manifest from `CdnStateStore`).
    - Supports `If-None-Match` (`ETag`) → on `304 Not Modified`, updates `lastCheckedMs` and keeps cached manifest.
  - **`getOrFetchDictPackEntry(normalizedWord: String): WordMeaningState.Ready?`:**
    - Computes bucket from first ASCII char (`'a'..'z'`, else `"other"`).
    - Checks `filesDir/cdn_packs/dict/dict_<bucket>.json.gz` on disk first; if missing or `sha256` mismatches current manifest AND network is available, downloads `dict/dict_<bucket>.json.gz` atomically (`.tmp` → verify SHA-256 → move to final path → record SHA-256 in `CdnStateStore`).
    - Looks up `normalizedWord` (and `OfflineLexicon.candidateLemmas(normalizedWord)`), converts to `WordMeaningState.Ready` with `sourceLabel = "CDN"`, `isOffline = false`.
  - **`getOrFetchCampaignLevel(level: Int): PassageDocument?`:**
    - Computes `batchIndex = (level - 1) / LevelSpec.BATCH_SIZE`.
    - Checks `filesDir/cdn_packs/levels/levels_<start>_<end>.json.gz` on disk first; if missing or outdated vs manifest AND network is available, downloads & SHA-256 verifies atomically.
    - Extracts matching `level` into `PassageDocument(id = "cdn_lv_$level", source = PassageSource.OFFLINE_LEVEL, ...)`.
- **Acceptance Criteria:**
  - `compile_applet` succeeds.
  - Pure JVM unit tests with OkHttp mock interceptor + `Files.createTempDirectory` verify manifest ETag caching, SHA-256 mismatch rejection (corrupted download is discarded), `Accept-Encoding: identity` header presence, atomic pack caching, and offline reading of already-downloaded `.json.gz` packs.

---

### [x] Step 4 — Wire 3-Layer Resolution into `WordClueEnricher`, `OfflineLevelsSource`, `PassageRepository`, & `LexiHuntViewModel`
**Goal:** Connect Layer 2 (`CdnPackManager`) seamlessly between Layer 1 (Bundled Offline Assets) and Layer 3 (Live Fallback APIs).
- **Files to edit:**
  - `/app/src/main/java/com/example/data/remote/WordClueEnricher.kt`:
    - Add optional `cdnPackManager: CdnPackManager? = null` constructor parameter.
    - Update `observeWordMeaning(rawWord)`:
      1. In-memory rich cache (`meaningCache[norm]`)
      2. Room `WordMeaningCacheDao` (`sourceLabel = "CACHED"`)
      3. Emit Layer 1 `OfflineLexicon` preview (`sourceLabel = "OFFLINE"`, `isRefreshingDetails = true`) OR `Loading`
      4. Query **Layer 2 (`cdnPackManager.getOrFetchDictPackEntry(norm)`)**: if found, merge offline synonyms/antonyms, persist to Room `WordMeaningCacheDao`, cache in memory, emit (`sourceLabel = "CDN"`, `isRefreshingDetails = false`), and **return** (never hits Layer 3 API!).
      5. Only on Layer 2 miss (or CDN unconfigured): query **Layer 3 (`fetchRichMeaningOnline`)**, merge, persist to Room (`sourceLabel = "DICTIONARY"`), emit.
      6. If both fail offline: finalize with Layer 1 (`"OFFLINE"`, `isRefreshingDetails = false`) or `NotFound`.
    - **Keep `lookupWordMeaning` offline-first** and **do NOT modify `fetchDictionaryDefinition`** (gameplay `DEF` clues remain short & anti-spoiler).
  - `/app/src/main/java/com/example/domain/engine/OfflineLevelsSource.kt` & `/app/src/main/java/com/example/data/repository/PassageRepository.kt`:
    - Update `fetchOfflineCampaignLevel(level)`:
      1. Check bundled APK `assets/levels/` (Layer 1) — preserve priority for bundled levels.
      2. Else check **Layer 2 (`cdnPackManager.getOrFetchCampaignLevel(level)`)** (local CDN pack or online batch download).
      3. Else fall back cleanly to `OfflineLevelsSource.generateDummyOfflinePassage(level, targetWordCount)` (Layer 1 guarantee).
  - `/app/src/main/java/com/example/ui/LexiHuntViewModel.kt`:
    - Instantiate `CdnStateStore` and `CdnPackManager` inside `LexiHuntViewModel`, pass `cdnPackManager` into `PassageRepository` and `WordClueEnricher`.
    - In `init {}` (background coroutine on `Dispatchers.IO`), call `cdnPackManager.refreshManifest(force = false)` and quietly pre-warm the user's current campaign batch (`(journeyLevel - 1) / LevelSpec.BATCH_SIZE`) if network & `CDN_BASE_URL` are active—never blocking splash/home UI.
  - `/app/src/main/java/com/example/ui/screens/GameScreen.kt`:
    - In `WordMeaningDialog`, map `sourceLabel == "CDN"` badge styling cleanly (e.g. `ClayGreenContainer` or `ClayBlueContainer` / distinct `"CDN PACK"` or `"CDN"` badge) alongside `"OFFLINE"`, `"CACHED"`, and `"DICTIONARY"`.
- **Acceptance Criteria:**
  - `compile_applet` succeeds.
  - `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest"` passes all existing 33 tests + new 3-layer priority tests (verifying Layer 2 CDN hit skips `dictionaryapi.dev`, Layer 2 miss triggers `dictionaryapi.dev`, and offline falls back cleanly to Layer 1).

---

### [x] Step 5 — End-to-End GitHub + jsDelivr CDN Smoke Test & Release Readiness Verification
**Goal:** Validate real GitHub public data repo (`https://cdn.jsdelivr.net/gh/<user>/wordhunt-cdn-data@main` or GitHub Pages) hosting with generated sample packs and confirm zero regressions.
- **Tasks:**
  1. Verify generated `manifest.json` + sample `dict_*.json.gz` + `levels_0001_0100.json.gz` pushed to the separate GitHub data repo resolve cleanly over HTTPS via jsDelivr (`cdn.jsdelivr.net`) / GitHub Pages with valid gzip integrity (SHA-256 matches `manifest.json` and `GZIPInputStream` decompresses reliably).
  2. Add a unit test verifying `GZIPInputStream` + SHA-256 flow against real `.json.gz` output from `build_cdn_packs.py --sample`.
  3. Update `.env.example` documentation if needed, run full `compile_applet` and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest"`.

---

## 3B. Phase 2 — Production Data Rollout (User-Ordered: Dictionary First, 10,000 Levels Last)

> **User Priority & Workflow Constraints:**
> - **Order:** First verify sample CDN in app → then upgrade **Dictionary Packs (`dict/`)** to full Kaikki English + WordNet → **lastly** build the **10,000 Campaign Levels (`levels/`)**.
> - **Device Constraint:** User runs builds from an **Android phone via Google Colab** (no PC CLI). Any Colab helper snippets or scripts MUST avoid fragile multi-line indentation issues and run cleanly in Colab.
> - **Mandatory Discussion Gate:** Before generating/fetching the full **10,000 levels**, discuss the exact corpus mix (Project Gutenberg vs Wikipedia, topics, difficulty/reading curve) with the user first.

### [x] Step 6 — Production Dictionary Filtering, RAM Safety & `--preserve-manifest` (`tools/cdn_builder/`)
**Goal:** Prepare `build_cdn_packs.py` (and a clean Colab-friendly runner) so full Kaikki English + WordNet dictionary packs stay compact, fast on low-RAM Android devices, and never erase existing `levelBatches` in `manifest.json`.
- **Why this is needed before full Kaikki upload:**
  - Raw `kaikki.org-dictionary-English.jsonl` (~2.5 GB, ~1.4M records) includes obscure botanical Latin, archaic spellings, and `"form-of"`/`"alt-of"` stub entries. Loading a 35–40 MB uncompressed `dict_s.json` map into RAM on a 2–3 GB RAM Android phone risks `OutOfMemoryError`.
- **Tasks (`tools/cdn_builder/build_cdn_packs.py` + `tools/cdn_builder/README.md`):**
  1. **Kaikki Quality Filter:** Skip pure `"form-of"` / `"alt-of"` / `"obsolete"` / `"archaic"` / Wiktionary markup noise unless the word already exists in `wordnet_lexicon.bin` / `word_freq.bin` / `cmudict_rhyme.bin`; clean `[[]]` / wikilink brackets; cap each letter pack sensibly (keeping every `dict_<bucket>.json.gz` **<= 4 MiB compressed / <= 15 MiB uncompressed** so mobile parsing is < 50 ms and OOM-safe).
  2. **Incremental Manifest Preservation (`--preserve-manifest <path>`):** Add `--preserve-manifest` so rebuilding **only `dict/`** merges/keeps the existing `levelBatches` array from the current `manifest.json` (and rebuilding **only `levels/`** later preserves existing `dictionaryPacks`).
  3. **Zero-Indentation Colab Runner Helper:** Add `tools/cdn_builder/colab_publish_dict.py` (or clean `--download-kaikki` flag directly inside `build_cdn_packs.py`) so the user on an Android phone can run a 1-command Colab cell that downloads Kaikki, merges `wordnet_lexicon.bin`, preserves existing `levels/` in their `wordhunt-cdn-data` repo, builds `dict/*.json.gz` + updated `manifest.json`, and pushes to GitHub + prints the jsDelivr purge link.
  4. **Android Runtime Guard (`CdnPackManager.kt`):** Verify streaming/buffered `GZIPInputStream` → `Moshi` `JsonReader` (or verify `parsedDictCache` memory footprint) handles ~15 MB uncompressed letter packs smoothly without keeping multiple large letter maps pinned simultaneously (`MAX_CACHED_DICT_BUCKETS = 2` or lightweight LRU cache after persisting matched words to Room `WordMeaningCacheDao`).
- **Acceptance Criteria:**
  - `python3 tools/cdn_builder/build_cdn_packs.py` unit/CLI test passes with `--preserve-manifest` (preserving existing `levelBatches` when building dict-only).
  - `compile_applet` and all unit tests in `PuzzleEngineTest` & `CdnPackManagerTest` pass.

---

### [x] Step 7 — Live Sample + Full Production Dictionary Verification (User Colab Execution & App QA)
**Goal:** Confirm end-to-end sample CDN works in the app first, then roll out full Kaikki English dictionary packs to the user's `wordhunt-cdn-data` GitHub repo.
- **Tasks:**
  1. ~~Guide user to verify sample CDN in app~~ **(Done by user in GitHub Actions APK: `CDN PACK` & `DICTIONARY` badges confirmed live).**
  2. ~~Provide mobile-safe **zero-indentation** Colab script for the user (Android phone workflow) to build & push **full Kaikki + WordNet dictionary packs** (`dict_a..dict_z` + `manifest.json` with preserved `levels_0001_0100.json.gz`), purge jsDelivr cache (`purge.jsdelivr.net`), and verify random everyday + rare + inflected words in the app (including offline `CACHED` re-tap).~~ **(Done & verified by user.)**
  3. ~~Confirm `DEF` in-game clue pills remain concise & anti-spoiler while Long-Press `WordMeaningDialog` shows rich multi-POS senses, phonetics, examples, and wrapping synonyms/antonyms.~~ **(Verified by user.)**
- **Acceptance Criteria:**
  - Live `https://cdn.jsdelivr.net/gh/<user>/<data-repo>@main/manifest.json` serves full `dict_a..dict_z` checksums + preserved levels batch, and app displays `CDN PACK` → `CACHED` cleanly across arbitrary English words.

---

## 3C. Phase 2B — Broad Topics & 15-Day Rolling Daily News CDN Sync (Steps 8–11)

> **User Priority & Design Goals:**
> - **Scale Protection:** Complete Daily News & Topics CDN sync **before** generating the 10,000 campaign levels so lakhs of concurrent players hit jsDelivr CDN packs (`news/` & `topics/`) instead of hammering third-party RSS/Wikipedia/OpenAlex APIs.
> - **15-Day Rolling Retention for News:** Daily News CDN packs keep only the **latest 15 days** of articles per beat/category (on Day 16, Day 1 articles are automatically pruned/deleted).
> - **Preserve Online Access Rule:** Keep `LexiHuntApp.kt` internet gating (`viewModel.isOnline()`) intact for **Topics** and **Daily News** cards as requested by the user (`WordSwarm`, `Lorem Ipsum`, `Gibberish`, `Paste Your Own Text`, `Featured Archive`, and `Levels` remain playable offline).

### [x] Step 8 — Broaden `HuntTopicsCatalog`, `HuntNewsCatalog`, & `RssNewsRemoteSource` Categories
**Goal:** Expand Topic & News variety significantly so players get dozens of rich choices across global regions, science, tech, culture, society, nature, law, sports, books, and daily life.
- **Files to edit:**
  - `/app/src/main/java/com/example/data/remote/NewsAndScienceSources.kt`:
    - Expand `RssTopicCategory` & `feedsByCategory` beyond the current 10 categories by adding reliable, keyless RSS feeds (e.g., `INDIA_ASIA_NEWS`, `FINANCE_MARKETS`, `EDUCATION_CAREER`, `BOOKS_IDEAS`, `FOOD_AGRICULTURE`, `LAW_POLICY`, `GAMING_DIGITAL`, `TRAVEL_CITIES`, `ENERGY_SUSTAINABILITY`) using dependable public feeds (The Guardian, BBC, NPR, ScienceDaily, NASA, MIT News, Ars Technica, UN News, Phys.org, Mongabay, Smithsonian, etc.).
  - `/app/src/main/java/com/example/domain/engine/HuntNewsCatalog.kt`:
    - Expand `HuntNewsCatalog.all` from 12 beats → **24+ broad news beats** organized into clean `category` sections (e.g., *Breaking & Global*, *India & Asia*, *Tech, AI & Cyber*, *Space & Physics*, *Business, Markets & Careers*, *Health, Earth & Energy*, *Culture, Cinema & Books*, *History, Law & Society*, *Sports & Gaming*). Preserve all existing 12 `id` strings so bookmarks/state stay backward-compatible.
  - `/app/src/main/java/com/example/domain/engine/HuntTopicsCatalog.kt`:
    - Expand `HuntTopicsCatalog.all` from 24 topics → **48+ broad knowledge topics** across rich categories (adding e.g. *Mathematics & Cryptography*, *Robotics & Engineering*, *Cybersecurity & Privacy*, *Renewable Energy & Grids*, *Neuroscience & Brain*, *Dinosaurs & Paleontology*, *Polar & Deep Sea*, *Indian & Asian Heritage*, *World Geography & Wonders*, *Law, Civics & Diplomacy*, *Linguistics & Writing*, *Photography & Design*, *Sports History & Olympics*, *Maritime & Aviation Pioneers*, *Inventions & Makers*, *Horticulture & Fungi*, *Finance & Monetary History*, *Journalism & Print*, *Cinema & Stagecraft*, *World Mythology & Epics*, *Sociology & Cities*, *Space Telescopes & Probes*, *Behavioral Science*, *Conservation & Forests*). Keep all existing 24 `id` strings unchanged.
  - `/app/src/main/java/com/example/ui/screens/TopicsScreen.kt`, `/app/src/main/java/com/example/ui/screens/NewsTopicsScreen.kt`, & `/app/src/main/java/com/example/ui/screens/HomeScreen.kt`:
    - Verify dynamic category grouping, search bar filtering, and card subtitles (`${HuntNewsCatalog.all.size}` / `${HuntTopicsCatalog.all.size}`) handle 48+ topics & 24+ news beats smoothly (add category quick-filter chips or jump pills if scrolling gets long).
- **Acceptance Criteria:**
  - `HuntTopicsCatalog.all` has >= 45 unique IDs with non-empty keywords; `HuntNewsCatalog.all` has >= 22 unique IDs mapped to valid `RssTopicCategory` entries.
  - Add pure JVM catalog integrity unit tests in `PuzzleEngineTest.kt` checking unique IDs, non-empty keywords, and valid `RssTopicCategory` feed mappings.
  - `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` pass.

---

### [x] Step 9 — Extend CDN Models, `CdnPackManager` (`news/` & `topics/`), & Layer-2 Routing in `PassageRepository`
**Goal:** Enable Android to load `topics/topic_<id>.json.gz`, `news/news_<beatId>.json.gz`, and `news/daily_edition.json.gz` from Layer 2 CDN first, falling back cleanly to Layer 3 live APIs on cache miss.
- **Files to edit:**
  - `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt`:
    - Extend `CdnManifest` with `newsUpdatedAtUtc: String = ""`, `newsRetentionDays: Int = 15`, `newsPacks: List<FeedPackDescriptor> = emptyList()`, `topicPacks: List<FeedPackDescriptor> = emptyList()`.
    - Add `@Immutable @JsonClass(generateAdapter = true)` `FeedPackDescriptor`, `CdnFeedPackPayload`, and `CdnFeedArticle`, plus streaming Moshi `JsonReader` parser `parseFeedPackSource(source: BufferedSource)` and `parseFeedPackJson(rawJson: String)`.
  - `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt`:
    - Store downloaded packs in `filesDir/cdn_packs/news/` and `filesDir/cdn_packs/topics/` with atomic `.tmp` → SHA-256 check → `Files.move`, per-pack `Mutex`, `Accept-Encoding: identity`, and bounded LRU cache (`MAX_CACHED_FEED_PACKS = 3`).
    - Add `refreshManifestForNews()`: uses a tighter news freshness TTL (e.g., `15 minutes` + `If-None-Match` `ETag` `304` conditional check) so Daily News & Daily Edition stay same-day fresh without redundant transfers.
    - Add `getOrFetchTopicPassage(topicId: String, attemptIndex: Int, maxWords: Int, excludeDocumentId: String? = null): PassageDocument?` and `getOrFetchNewsPassage(beatId: String, attemptIndex: Int, maxWords: Int, excludeDocumentId: String? = null): PassageDocument?` and `getOrFetchDailyEdition(dateKey: String, maxWords: Int): PassageDocument?`. Scale body cleanly via `TextCleaner.cleanCustomText(..., maxWords = maxWords)` and return valid `PassageDocument` (`>= 110` words).
  - `/app/src/main/java/com/example/data/repository/PassageRepository.kt`:
    - Wire Layer 2 CDN before Layer 3 live APIs in:
      1. `fetchDailyChallenge`: try `cdnPackManager.getOrFetchDailyEdition(dateKey, levelSpec.maxPassageWords)` (after `refreshManifestForNews()`) → fallback to existing live Wikipedia/RSS chain → offline `CuratedPassages` fallback.
      2. `fetchForHuntTopic`: for non-`"surprise_mix"` (and resolved `"surprise_mix"` topic), try `cdnPackManager.getOrFetchTopicPassage(...)` first → fallback to existing `buildFailoverAttemptsForTopic` live APIs → `loadLocalFallback`.
      3. `fetchForNewsTopic`: try `cdnPackManager.getOrFetchNewsPassage(...)` first (after `refreshManifestForNews()`) → fallback to existing live RSS/Spaceflight/Wiki chain → `loadLocalFallback`.
    - **Preserve existing rules:** Keep `LexiHuntApp.kt` `viewModel.isOnline()` gate on Topics/Daily News intact, keep `cacheDao` passage-history disabled, and keep `fetchOfflineCampaignLevel` / `WordSwarm` / `Lorem` / `Gibberish` untouched.
- **Acceptance Criteria:**
  - `CdnPackManagerTest.kt` tests backward-compatible parsing of old `manifest.json` without `newsPacks`/`topicPacks`, SHA-256 verification of `.json.gz` feed packs, and ETag `304` news manifest refresh.
  - `PuzzleEngineTest.kt` tests verify `PassageRepository` picks CDN `topic_`/`news_` pack first when present (skipping live RSS/Wiki HTTP calls) and falls back cleanly to Layer 3 HTTP sources on CDN miss.
  - `compile_applet` + pure JVM tests pass.

---

### [x] Step 10 — Python Feed Builders (`sync_news_topics.py`) with 15-Day Rolling Prune & `--preserve-manifest`
**Goal:** Build a stdlib-only Python CLI in `tools/cdn_builder/` that builds `topics/topic_<id>.json.gz` and rolling 15-day `news/news_<beatId>.json.gz` + `news/daily_edition.json.gz`, while strictly preserving `dictionaryPacks` and `levelBatches` in `manifest.json`.
- **Files to create/edit:**
  - `/tools/cdn_builder/build_cdn_packs.py`:
    - Ensure `merge_preserved_manifest` / `--preserve-manifest` preserves all 4 manifest sections (`dictionaryPacks`, `levelBatches`, `newsPacks`, `topicPacks`, plus `newsUpdatedAtUtc`/`newsRetentionDays`) cleanly whenever only one domain is rebuilt.
  - `/tools/cdn_builder/sync_news_topics.py` (Python 3, stdlib-only: `urllib.request`, `xml.etree.ElementTree`, `json`, `gzip`, `hashlib`, `datetime`, `re`):
    - **News Mode (`--build-news --days 15`):**
      - Fetches articles across all `HuntNewsCatalog` beats (using the exact same RSS feed list as `RssNewsRemoteSource.kt` + Spaceflight API + Wikimedia Featured/Wikinews), strips HTML/boilerplate cleanly, merges consecutive feed dispatches cleanly when a single snippet is under ~250 words so every round has rich `>= 250–1,400` words prose.
      - Reads existing `out/news/news_<beatId>.json.gz` (if present), merges new articles up front, deduplicates by normalized `sourceUrl` or title hash, and **deletes every article whose `publishedDate` is older than `today - retention_days` (`15 days`)** — guarantees Day 16 automatically drops Day 1!
      - Builds `news/daily_edition.json.gz` with curated daily dispatches for the active 15-day window.
      - Enforces `<= 5 MiB` per compressed `.json.gz` pack and updates `manifest.json` (`newsPacks`, `newsUpdatedAtUtc`, `newsRetentionDays = 15`) while preserving `dictionaryPacks`, `topicPacks`, and `levelBatches`.
    - **Topics Mode (`--build-topics --per-topic 25`):**
      - Fetches 20–30 diverse evergreen articles per `HuntTopicsCatalog` topic from Wikipedia / Simple Wiki / Wikisource / Wikivoyage / OpenAlex / ArXiv / Gutendex (with polite `User-Agent`, retry/backoff, and resumable JSON checkpoint `--checkpoint` so Colab/CI runs never lose progress), sizes each passage cleanly (`900–4,500` words), writes `topics/topic_<id>.json.gz`, and updates `manifest.json` (`topicPacks`) preserving all other packs.
    - **Sample Mode (`--sample`):**
      - Generates valid offline sample `news/` (including multi-day timestamps to exercise 15-day pruning) and `topics/` `.json.gz` packs + `manifest.json` with zero network calls for tests.
  - `/tools/cdn_builder/test_build_cdn_packs.py`:
    - Add unit tests verifying:
      1. **15-day rolling purge:** Feeding articles dated `0..20` days old drops `> 15` day old records and retains `0..15` day old records.
      2. **Manifest preservation:** Syncing `--build-news --sample --preserve-manifest` keeps existing `dictionaryPacks` and `levelBatches` intact.
- **Acceptance Criteria:**
  - `python3 -m unittest discover -s tools/cdn_builder -v` passes all tests.
  - `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` pass.

---

### [x] Step 11 — GitHub Actions Daily Cron Workflow, Mobile Colab Topics Runner, & End-to-End Verification
**Goal:** Automate daily 15-day rolling news updates inside the user's `wordhunt-cdn-data` GitHub repo (free GitHub Actions), provide zero-indentation Colab upload for initial `topics/` packs, and verify end-to-end in tests.
- **Files to create/edit:**
  - `/tools/cdn_builder/cdn_repo_workflows/sync-daily-news.yml`:
    - Copy-ready GitHub Actions workflow for `wordhunt-cdn-data/.github/workflows/sync-daily-news.yml` with `schedule: - cron: '30 1 * * *'` (daily UTC run) + `workflow_dispatch` manual trigger.
    - Runs `sync_news_topics.py --build-news --days 15 --preserve-manifest manifest.json --out .`, commits & pushes updated `news/*.json.gz` + `manifest.json` (with `git diff --cached --quiet` guard so empty runs don't create empty commits), and pings `https://purge.jsdelivr.net/gh/${{ github.repository }}@main/manifest.json` + updated `news/*.json.gz` paths.
    - Includes a documented optional monthly history-compaction / shallow-orphan step (or separate manual cleanup workflow `/tools/cdn_builder/cdn_repo_workflows/compact-git-history.yml` gated behind `workflow_dispatch` confirmation) so `.git` object history never balloons even after years of daily news updates.
  - `/tools/cdn_builder/colab_publish_topics.py`:
    - Zero-indentation Android-phone Colab runner (same ergonomic pattern as `colab_publish_dict.py`) to build & push initial full `topics/topic_*.json.gz` + sample/initial `news/*.json.gz` to `wordhunt-cdn-data` preserving `dict/` and `levels/`.
  - `/tools/cdn_builder/README.md`:
    - Document one-time setup for copying `sync-daily-news.yml` into `wordhunt-cdn-data/.github/workflows/` + running `colab_publish_topics.py` from Colab.
  - `/app/src/test/java/com/example/PuzzleEngineTest.kt`:
    - Add end-to-end JVM integration test executing `python3 tools/cdn_builder/sync_news_topics.py --sample`, serving generated `manifest.json`, `news/*.json.gz`, and `topics/*.json.gz` over a local `HttpServer`, and verifying `CdnPackManager` + `PassageRepository` return verified CDN Topic, Daily News, and Daily Edition passages cleanly.
- **Acceptance Criteria:**
  - `python3 -m unittest discover -s tools/cdn_builder -v` passes.
  - `compile_applet` and all JVM tests in `PuzzleEngineTest` + `CdnPackManagerTest` pass.
  - User verifies live `news/` & `topics/` packs in `wordhunt-cdn-data` + GitHub Actions daily workflow before proceeding to **Step 12 (10,000-Level Corpus)**.

---

## 3D. Phase 2C — 10,000-Level Production Corpus & Finalization (Steps 12–13)

### [x] Step 12 — Discuss & Build 10,000-Level Production Corpus Generator (`tools/cdn_builder/fetch_levels_corpus.py`)
**Goal:** After dictionary, topics, and 15-day daily news CDN rollout are verified, discuss the 10,000-level reading corpus with the user, then build the Colab-ready fetcher/packer for `levels_0001_0100.json.gz` … `levels_9901_10000.json.gz`.
> **MANDATORY USER GATE:** Confirmed with user:
> - **Per-batch + inside-batch 2D Reading Maturity Progression** across 100 batches (cycling 20 domains so players never wait 1,000 levels for a new mood, while scoring & sorting Slots `1..100` inside *every* batch from simplest → richest via `word_freq.bin` + sentence/word complexity).
> - **Full Batch 1 (`1..100`) bundled in APK (`app/src/main/assets/levels/`)** using gzipped `.txt.gz` (~326 KB total) for instant zero-network first launch, plus background next-batch pre-warming in `LexiHuntViewModel` so Batches 2..100 cache locally for offline play.
- **Tasks:**
  1. Discuss & lock corpus preferences with the user.
  2. Build `tools/cdn_builder/fetch_levels_corpus.py` (supports resumable checkpoints so Colab timeouts never lose progress, cleans boilerplate/HTML/citations matching Android `TextCleaner` rules, slices/assembles exact word counts matching `LevelSpec.offlineCampaignWordCount(1..10000)` from `1,000` words at Level 1 to `20,000` words at Level 10,000, deduplicates passages, stitches thematic anthology chapters for high-word-count batches, and enforces `<= 45 MiB` per `.json.gz` batch pack).
  3. Integrate with `build_cdn_packs.py --preserve-manifest ...` so existing `dictionaryPacks`, `newsPacks`, and `topicPacks` stay intact in `manifest.json`.
  4. Provide zero-indentation Colab runner (`tools/cdn_builder/colab_publish_levels.py`) for the user to generate & push the 100 level batch packs (`levels_0001_0100.json.gz` … `levels_9901_10000.json.gz`) in chunked Colab runs to `wordhunt-cdn-data`.
- **Acceptance Criteria:**
  - Resumable smoke test builds clean batches respecting exact `LevelSpec.offlineCampaignWordCount`, `build_cdn_packs.py` validator passes, Batch 1 APK assets validate cleanly, and `compile_applet` + unit tests stay green.

---

### [ ] Step 13 — Offline/CDN Finalization Check (Before Phase 3 Multiplayer)
**Goal:** Confirm all offline, Room cache, Kaikki dictionary, Topics, 15-day rolling Daily News, and 10,000 level packs are rock-solid in debug builds (**HOLD Play Store release/version bump** — Multiplayer Phase 3 comes next before release!).
- **Tasks:**
  1. **Tag Versioning & Cache Check:** Keep live `@main` for rolling `news/` while pinning or verifying stable cache behavior (`ETag` + SHA-256) across dictionary, topics, news, and 10,000 levels.
  2. **Open-Data Attribution (Draft for Settings):** Keep open-data credits list ready (`Wiktionary/Kaikki CC BY-SA 4.0`, `WordNet`, `CMUdict`, `Project Gutenberg`, `Wikipedia`, plus RSS/News outlet attributions) — final Play Store release & `minifyEnabled` hardening will happen ONLY after Multiplayer is completed.
  3. **Stop Gate:** Run full `compile_applet` + `./gradlew :app:testDebugUnitTest` and verify single-player + CDN baseline is 100% green before starting Phase 3 Multiplayer.

---

## 3E. Phase 3 — Multiplayer Mode (High Priority — Design Discussion Pending)

> **User Priority:** Multiplayer is the most important upcoming feature and will be built **right after** all offline + CDN data work (Steps 8–13) finishes. Do **NOT** bump release version or finalize Play Store release until Phase 3 Multiplayer is designed and implemented.
- **Pending Design Decisions (Discuss with User before writing Step 14+):**
  - Mode type: **1v1 Real-Time Race** (same passage, first/highest score wins), **Turn-Based / Co-op Word Hunt**, and/or **Shared Room / Private Room Code + Random Matchmaking**?
  - Win condition: **Shared target words race** (each hunted word claimed/locked globally vs independent progress racing the clock) + **WordSwarm vs Editorial/Topics**?
  - Backend: **Firebase Firestore + Google Sign-In (`CredentialManager`)** (per platform rules: real-time snapshot rooms, zero anonymous auth) or **Async Challenges / Daily Leaderboard**?
  - Exact Phase 3 implementation steps (`Step 14+`) will be written here once the user locks the multiplayer mechanics.

---

## 4. Progress Log
- **2026-12-17 (Baseline Verified Before Step 1):**
  - Completed Long-Press Rich Dictionary UI (`WordMeaningDialog` in `GameScreen.kt`), Room `cached_word_meanings` cache (`LexiHuntDatabase` v3 in `PassageCacheDatabase.kt`), and Moshi multi-sense parsing (`WordClueEnricher.kt`).
  - Fixed high-difficulty custom paragraph clue fallback (`PuzzleGenerator.kt`), `NativeLevelsGrid.kt` 4-column grid jitter, and `FloatingNewspaperDock` hold-and-drag scrubbing (`TactileComponents.kt` + `HomeScreen.kt`).
  - Fixed root `/.gitignore` to ignore `**/build/`, `.build-outputs/`, `*.apk`, `*.aab`, and `*.ap_`.
  - Verified `compile_applet` succeeded and `PuzzleEngineTest` passed **33/33** tests.
  - Updated `/plan.md` to use **GitHub public data repo + jsDelivr CDN / GitHub Pages** (zero card required); ready for **Step 1**.
- **2026-12-17 (Step 1 Complete):**
  - Added `CDN_BASE_URL=` to `/.env.example` and configured `/app/build.gradle.kts` (`defaultConfig` + `secrets.ignoreList`) so `BuildConfig.CDN_BASE_URL` reads `.env` / Gradle property / env var and safely defaults to `""` without altering `signingConfigs`, `namespace`, `applicationId`, or SDK versions.
  - Created `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt` with `@Immutable` `@JsonClass(generateAdapter = true)` models (`CdnManifest`, `DictPackDescriptor`, `LevelBatchDescriptor`, `CdnDictionaryEntry`, `CdnMeaningGroup`, `CdnMeaningSense`, `CdnLevelBatchPayload`, `CdnLevelEntry`) and pure Moshi adapters (`parseManifestJson`, `serializeManifestJson`, `parseDictPackJson`, `parseLevelBatchJson`).
  - Created `/app/src/main/java/com/example/data/local/CdnStateStore.kt` backed by DataStore (`wordhunt_cdn_prefs`) for `manifest_json_cached`, `manifest_etag`, `manifest_last_checked_ms`, `pack_sha_<packId>`, and optional `override_base_url`.
  - Added pure JVM unit tests (`cdnModels_parsesManifestDictPackAndLevelBatchWithMoshi` and `cdnStateStore_persistsManifestEtagChecksumsAndOverrideUrl`) in `/app/src/test/java/com/example/PuzzleEngineTest.kt`.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest"` passed **35/35** tests; ready for **Step 2**.
- **2026-12-17 (Step 2 Complete):**
  - Created `/tools/cdn_builder/build_cdn_packs.py` (Python 3 stdlib-only streaming builder & validator) supporting `--sample`, `--dict-input` (Kaikki English `.jsonl`/`.jsonl.gz` + FreeDictionary/custom JSON), `--wordnet-bin` (`app/src/main/assets/wordnet_lexicon.bin` baseline merge), `--levels-input` (`level_0001.txt`..`level_10000.txt(.gz)` with `LevelSpec.offlineCampaignWordCount` validation & 100-level batching), deterministic gzip (`mtime=0`), SHA-256 checksum generation, `<= 45 MiB` pack-size guard, and post-build output validation.
  - Created `/tools/cdn_builder/README.md` with `--sample` smoke test commands, single combined Kaikki English URL instructions, Colab/local usage, `wordhunt-cdn-data` GitHub push commands, and jsDelivr/GitHub Pages + cache-purge instructions.
  - Verified `python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test` exited `0` (26 dict packs `a`..`z` + `levels_0001_0100.json.gz` + `manifest.json` with matching SHA-256 checksums) and verified Kaikki JSONL + 68,809-entry WordNet merge + level ingestion; ready for **Step 3**.
- **2026-12-17 (Step 3 Complete):**
  - Created `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` with per-pack & manifest `Mutex` deduplication, `Accept-Encoding: identity` header guard on `.json.gz` downloads, GZIP magic-byte (`0x1f, 0x8b`) verification, atomic `.tmp` → SHA-256 check → `Files.move` caching into `filesDir/cdn_packs/`, 6-hour manifest throttling + `If-None-Match` (`ETag`) `304` support, blank-URL no-op handling, lemma fallback via `OfflineLexicon.candidateLemmas`, and `PassageDocument(id = "cdn_lv_$level", source = PassageSource.OFFLINE_LEVEL)` mapping.
  - Created pure JVM test suite `/app/src/test/java/com/example/CdnPackManagerTest.kt` verifying blank `baseUrl`, 6-hour throttling + `ETag`/`304`, `Accept-Encoding: identity` header, SHA-256 mismatch rejection & `.tmp` cleanup, concurrent `Mutex` deduplication, and offline reading of cached `.json.gz` packs.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**35/35** + **4/4** = **39/39** tests); ready for **Step 4**.
- **2026-12-17 (Step 4 Complete):**
  - Updated `/app/src/main/java/com/example/data/remote/WordClueEnricher.kt` with optional `cdnPackManager: CdnPackManager? = null`, wiring Layer 2 (`getOrFetchDictPackEntry`) between Layer 1 offline preview/Room cache and Layer 3 (`fetchRichMeaningOnline`), persisting CDN hits to `WordMeaningCacheDao` with `sourceLabel = "CDN"` while keeping `lookupWordMeaning` offline-first and `fetchDictionaryDefinition` untouched.
  - Updated `/app/src/main/java/com/example/domain/engine/OfflineLevelsSource.kt` and `/app/src/main/java/com/example/data/repository/PassageRepository.kt` so `fetchOfflineCampaignLevel` resolves Layer 1 (`assets/levels/`) → Layer 2 (`cdnPackManager.getOrFetchCampaignLevel`) → Layer 1 (`generateDummyOfflinePassage`).
  - Updated `/app/src/main/java/com/example/ui/LexiHuntViewModel.kt` to instantiate `CdnStateStore` and `CdnPackManager`, pass `cdnPackManager` into `PassageRepository`, and refresh manifest + quietly pre-warm the active campaign batch on `Dispatchers.IO` inside `init {}`.
  - Updated `/app/src/main/java/com/example/ui/screens/GameScreen.kt` (`WordMeaningDialog`) to render `"CDN"` as a distinct `"CDN PACK"` pill badge (`ClaySoftTray` / `OnClayBlueContainer`).
  - Added 3-layer priority tests (`wordClueEnricher_threeLayerPriority_cdnHitSkipsLiveApi_missTriggersLiveApi_offlineFallsBackToLayer1` and `offlineLevelsSource_prefersLayer2CdnBatchAndFallsBackToDeterministicDummy`) to `/app/src/test/java/com/example/PuzzleEngineTest.kt`.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**37/37** + **4/4** = **41/41** tests); ready for **Step 5**.
- **2026-12-17 (Step 5 Complete):**
  - Updated `/.env.example` with clear documentation explaining `CDN_BASE_URL` (jsDelivr `@main` and GitHub Pages URL examples vs leaving blank for pure Layer 1 + Layer 3 mode) and fixed a minor docstring typo (`kaikki`) in `/tools/cdn_builder/build_cdn_packs.py`.
  - Added end-to-end test `endToEnd_pythonSamplePacks_servedOverRealHttp_verifySha256AndGzipDecompression` to `/app/src/test/java/com/example/PuzzleEngineTest.kt`, running `python3 tools/cdn_builder/build_cdn_packs.py --sample`, serving `manifest.json`, `dict_*.json.gz`, and `levels_0001_0100.json.gz` over a live local `HttpServer` (`Accept-Encoding: identity`), and verifying real `OkHttpClient` + `CdnPackManager` + `GZIPInputStream` decompression, SHA-256 verification, `WordClueEnricher` multi-sense lookup (`beacon`, `aurora`), `OfflineLevelsSource` level 1 & 42 loading, and subsequent offline disk cache serving.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**38/38** + **4/4** = **42/42** tests, 0 failures, 0 skipped).
  - External GitHub/jsDelivr live URL verification awaits user action to push `dist_cdn` packs to a separate public `wordhunt-cdn-data` repository and set `CDN_BASE_URL` in `.env` / AI Studio Secrets (and finalize the 10,000-level production corpus source mix before generating production level packs).
- **2026-12-17 (Sample CDN Live & Phase 2 Plan Added):**
  - User confirmed `manifest.json` from the sample build is now live on their public GitHub + jsDelivr CDN (`CDN_BASE_URL` configured in AI Studio Secrets and GitHub Actions Secrets; `.github/workflows/build-debug-apk.yml` updated to forward `CDN_BASE_URL`).
  - Added Phase 2 production rollout (**Steps 6–9**) following user's strict order: (1) verify sample CDN in app, (2) optimize & upload full Kaikki + WordNet dictionary packs first via mobile-safe Google Colab flow (`--preserve-manifest` + RAM guard), (3) discuss & build 10,000-level production corpus last, and (4) production attribution/release hardening. Ready for **Step 6**.
- **2026-12-17 (Release Held — Phase 3 Multiplayer Prioritized):**
  - Updated Step 9 to hold Play Store release until after **Phase 3 Multiplayer** is designed and implemented. Added Phase 3 Multiplayer placeholder pending design discussion with the user.
- **2026-12-17 (Handoff Ready — Sample CDN APK Verified by User):**
  - User built the Debug APK via GitHub Actions and confirmed live sample CDN + dictionary lookups work (`CDN PACK` and `DICTIONARY` badges verified in app).
  - **Next Studio Start Here:** Execute **`[ ] Step 6`** first (Kaikki quality filtering, `--preserve-manifest`, `CdnPackManager` low-RAM guard, and zero-indentation Colab runner), then guide user through **`[ ] Step 7`** (full dictionary upload via Android-phone Colab), then **`[ ] Step 8`** (discuss 10,000-level corpus mix with user first), **`[ ] Step 9`**, and finally **Phase 3 Multiplayer** discussion & build (user deferred Multiplayer discussion until after offline/CDN work or when ready). No Kotlin/Gradle files were modified after the last green `compile_applet` + 42/42 JVM tests (`PuzzleEngineTest` + `CdnPackManagerTest`).
- **2026-12-17 (Step 6 Complete):**
  - Updated `/tools/cdn_builder/build_cdn_packs.py` with Kaikki quality filtering (`form-of`/`alt-of`/`obsolete`/`archaic`/`misspelling` noise filter while preserving words in `wordnet_lexicon.bin`, `word_freq.bin`, and `cmudict_rhyme.bin`), Wiktionary `[[wikilink]]`/`{{template}}`/HTML cleanup, priority-ranked bucket capping (`<= 4 MiB compressed` / `<= 15 MiB uncompressed`), `--preserve-manifest` incremental manifest merging (preserving `levelBatches` when rebuilding `dict/`, or preserving `dictionaryPacks` + merging `levelBatches` by `id`), and `--download-kaikki` resumable download support.
  - Created zero-indentation mobile Colab helper `/tools/cdn_builder/colab_publish_dict.py` (supports Colab Secrets/`GITHUB_TOKEN`/`getpass`, clones `wordhunt-cdn-data`, runs Kaikki download + filtered dictionary build with `--preserve-manifest`, commits/pushes `manifest.json` + `dict/`, prints jsDelivr CDN + purge URLs) and updated `/tools/cdn_builder/README.md`.
  - Updated `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt` and `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` to stream `.json.gz` packs directly through `BufferedInputStream` → `GZIPInputStream` → Okio `BufferedSource` → Moshi `JsonReader` (`parseDictPackSource` / `parseLevelBatchSource`) without allocating giant intermediate `ByteArray`/`String` copies, and lowered LRU cache limits to `MAX_CACHED_DICT_BUCKETS = 2` and `MAX_CACHED_LEVEL_BATCHES = 1`.
  - Added Python test suite `/tools/cdn_builder/test_build_cdn_packs.py` (`python3 -m unittest discover -s tools/cdn_builder -v`: **2/2** tests passed) and streaming/LRU eviction test `streamingParser_handlesLargeDictBucketsAndEvictsOldBucketsSafely` in `/app/src/test/java/com/example/CdnPackManagerTest.kt`.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**38/38** + **5/5** = **43/43** tests, 0 failures, 0 skipped); ready for **Step 7**.
- **2026-12-17 (Step 6 Complete):**
  - Updated `/tools/cdn_builder/build_cdn_packs.py` with Kaikki quality filtering (`form-of`/`alt-of`/`obsolete`/`archaic`/`misspelling` noise filter while preserving words in `wordnet_lexicon.bin`, `word_freq.bin`, and `cmudict_rhyme.bin`), Wiktionary `[[wikilink]]`/`{{template}}`/HTML cleanup, priority-ranked bucket capping (`<= 4 MiB compressed` / `<= 15 MiB uncompressed`), `--preserve-manifest` incremental manifest merging (preserving `levelBatches` when rebuilding `dict/`, or preserving `dictionaryPacks` + merging `levelBatches` by `id`), and `--download-kaikki` resumable download support.
  - Created zero-indentation mobile Colab helper `/tools/cdn_builder/colab_publish_dict.py` (supports Colab Secrets/`GITHUB_TOKEN`/`getpass`, clones `wordhunt-cdn-data`, runs Kaikki download + filtered dictionary build with `--preserve-manifest`, commits/pushes `manifest.json` + `dict/`, prints jsDelivr CDN + purge URLs) and updated `/tools/cdn_builder/README.md`.
  - Updated `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt` and `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` to stream `.json.gz` packs directly through `BufferedInputStream` → `GZIPInputStream` → Okio `BufferedSource` → Moshi `JsonReader` (`parseDictPackSource` / `parseLevelBatchSource`) without allocating giant intermediate `ByteArray`/`String` copies, and lowered LRU cache limits to `MAX_CACHED_DICT_BUCKETS = 2` and `MAX_CACHED_LEVEL_BATCHES = 1`.
  - Added Python test suite `/tools/cdn_builder/test_build_cdn_packs.py` (`python3 -m unittest discover -s tools/cdn_builder -v`: **2/2** tests passed) and streaming/LRU eviction test `streamingParser_handlesLargeDictBucketsAndEvictsOldBucketsSafely` in `/app/src/test/java/com/example/CdnPackManagerTest.kt`.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**38/38** + **5/5** = **43/43** tests, 0 failures, 0 skipped); ready for **Step 7**.
- **2026-12-17 (UI & Startup Smoothness Pass Complete):**
  - Updated `/app/src/main/java/com/example/ui/components/TactileComponents.kt`, `/app/src/main/java/com/example/ui/screens/HomeScreen.kt`, and `/app/src/main/java/com/example/ui/screens/GameScreen.kt` to replace runtime `BlurMaskFilter` + `Path.Op.DIFFERENCE` clay shadows with cached GPU layered round-rects/gradients, use `graphicsLayer` transforms on press/dock sliding, set `beyondViewportPageCount = 0`, and pass a lambda `pagerProgressProvider` so tab swiping no longer recomposes `HomeScreen`.
  - Updated `/app/src/main/java/com/example/ui/screens/NativePaperReader.kt` to pre-index `tokenIdsByTargetNorm` once per passage for O(1) word-tap highlighting.
  - Updated `/app/src/main/java/com/example/domain/engine/OfflineLexicon.kt`, `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt`, and `/app/src/main/java/com/example/ui/LexiHuntViewModel.kt` to split `wordNetLock`/`freqLock`/`rhymeLock`, sequence background loading (`delay` -> core lexicon -> rhyme index -> manifest), and use `prewarmCampaignBatchFileOnly` (disk download only, no startup JSON parse).
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed cleanly. Next pending step remains **Step 7** / **Step 8** (user to confirm Step 7 full dictionary verification & whether to remove `Recently Played` passage history).
- **2026-12-17 (Hunt Online Split & Passage History Removal):**
  - Removed `Recently Played` UI from `/app/src/main/java/com/example/ui/screens/HomeScreen.kt`, removed `recentCachedPassages` Room Flow observation from `/app/src/main/java/com/example/ui/LexiHuntViewModel.kt`, and stopped reading/writing `cached_passages` in `/app/src/main/java/com/example/data/repository/PassageRepository.kt` (preserving Room schema v3 and `cached_word_meanings` dictionary cache).
  - Added `LexiHuntViewModel.isOnline()` (`ConnectivityManager` + `NET_CAPABILITY_INTERNET`) and gated **Topics** and **Daily News** in `/app/src/main/java/com/example/ui/LexiHuntApp.kt` behind an `"Internet Required"` dialog while keeping `WordSwarm`, `Lorem Ipsum`, `Gibberish`, `Paste Your Own Text`, `Featured Archive`, and `Levels` 100% playable offline.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed cleanly. Next pending step: **Step 7** confirmation / **Step 8** (10,000-level paragraph corpus discussion & generator).
- **2026-12-17 (Step 7 Complete):**
  - User confirmed current APK/CDN setup stays as-is and verified **Step 7** (full Kaikki dictionary CDN rollout + live verification) is complete.
  - Next unchecked step in `/plan.md` is **`[ ] Step 8`** (Discuss & Build 10,000-Level Production Corpus Generator — mandatory corpus mix discussion with user first).
- **2026-12-17 (Phase 2B Roadmap Added — Broad Topics & 15-Day Rolling Daily News CDN Sync):**
  - Per user request, added detailed **Phase 2B (`Steps 8–11`)** *before* the 10,000-level production rollout (shifted cleanly to **`Steps 12–13`**; Multiplayer remains **Phase 3**, `Step 14+`).
  - Defined backward-compatible `manifest.json` (`newsPacks`, `topicPacks`, `newsRetentionDays = 15`) and `news/*.json.gz` / `topics/*.json.gz` schemas in Section 2.
  - **Next Studio Start Here:** Execute **`[ ] Step 8`** first (broaden `RssNewsRemoteSource`, `HuntNewsCatalog` to 24+ beats, and `HuntTopicsCatalog` to 48+ topics), then **`[ ] Step 9`** (CDN models + `CdnPackManager` + `PassageRepository` Layer-2 routing), **`[ ] Step 10`** (`sync_news_topics.py` with 15-day rolling prune + `--preserve-manifest`), and **`[ ] Step 11`** (GitHub Actions daily cron workflow + mobile Colab Topics runner + E2E verification) before starting Step 12 user corpus discussion.
- **2026-12-17 (Step 8 Complete):**
  - Expanded `/app/src/main/java/com/example/data/remote/NewsAndScienceSources.kt` (`RssTopicCategory`) from 10 to **19** categories (adding `INDIA_ASIA_NEWS`, `ENERGY_SUSTAINABILITY`, `FINANCE_MARKETS`, `EDUCATION_CAREER`, `BOOKS_IDEAS`, `FOOD_AGRICULTURE`, `LAW_POLICY`, `TRAVEL_CITIES`, and `GAMING_DIGITAL`) with reliable keyless HTTPS feeds (BBC, The Guardian, NPR, ScienceDaily, NASA, MIT News, Phys.org, Mongabay, Smithsonian, Ars Technica, UN News) and exposed `configuredFeeds(category)` for JVM test verification.
  - Expanded `/app/src/main/java/com/example/domain/engine/HuntNewsCatalog.kt` from 12 to **27** unique news beats across 9 clean categories while preserving all 12 legacy beat IDs.
  - Expanded `/app/src/main/java/com/example/domain/engine/HuntTopicsCatalog.kt` from 24 to **50** unique knowledge topics across 8 clean categories while preserving all 24 legacy topic IDs.
  - Updated `/app/src/main/java/com/example/ui/screens/TopicsScreen.kt` and `/app/src/main/java/com/example/ui/screens/NewsTopicsScreen.kt` with horizontal category quick-filter chips (48.dp minimum touch target, Compose `testTag`s), keyword-aware search filtering, dynamic topic/beat counters, and empty-state filter reset actions (while `/app/src/main/java/com/example/ui/screens/HomeScreen.kt` dynamically displays `${HuntNewsCatalog.all.size}` and `${HuntTopicsCatalog.all.size}`).
  - Added pure JVM catalog integrity test `broadCatalogs_haveUniqueIdsNonEmptyKeywordsAndValidRssFeeds` in `/app/src/test/java/com/example/PuzzleEngineTest.kt` and verified `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**39/39** + **5/5** = **44/44** tests, 0 failures, 0 skipped); ready for **Step 9**.
- **2026-12-17 (Step 9 Complete):**
  - Extended `/app/src/main/java/com/example/data/remote/cdn/CdnModels.kt` (`CdnManifest` fields `newsUpdatedAtUtc`, `newsRetentionDays`, `newsPacks`, `topicPacks`, plus `FeedPackDescriptor`, `CdnFeedPackPayload`, `CdnFeedArticle`, and streaming Moshi `JsonReader` `parseFeedPackSource` / `parseFeedPackJson`).
  - Extended `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` with `news/` & `topics/` atomic SHA-256 verified downloads, `Accept-Encoding: identity`, `MAX_CACHED_FEED_PACKS = 3` LRU caching, `refreshManifestForNews()` (15-min TTL + `If-None-Match` `304`), and `getOrFetchTopicPassage`, `getOrFetchNewsPassage`, `getOrFetchDailyEdition`.
  - Updated `/app/src/main/java/com/example/data/repository/PassageRepository.kt` to route `fetchDailyChallenge`, `fetchForHuntTopic`, and `fetchForNewsTopic` through Layer-2 CDN before Layer-3 HTTP APIs (preserving offline gating, disabled passage history, and offline campaign/WordSwarm/Lorem/Gibberish modes), and updated `/app/src/main/java/com/example/data/remote/RemoteSources.kt` (`WikiRemoteSource.parseMediaWikiPages`) to stream via Moshi `JsonReader` so Layer-3 MediaWiki failover is pure-JVM testable without `org.json` stubs.
  - Added backward-compatible manifest + 15-min `ETag` `304` + SHA-256 feed verification tests in `/app/src/test/java/com/example/CdnPackManagerTest.kt` and Layer-2 priority + Layer-3 fallback test `passageRepository_prefersLayer2CdnFeedPacks_andFallsBackToLayer3ApisOnMiss` in `/app/src/test/java/com/example/PuzzleEngineTest.kt`.
  - Verified `compile_applet` succeeded and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**40/40** + **7/7** = **47/47** tests, 0 failures, 0 skipped); ready for **Step 10**.
- **2026-12-17 (Step 10 Complete):**
  - Updated `/tools/cdn_builder/build_cdn_packs.py` with `merge_preserved_manifest` (preserving all 4 manifest domains: `dictionaryPacks`, `levelBatches`, `newsPacks`, `topicPacks`, plus `newsUpdatedAtUtc` and `newsRetentionDays`) and extended `validate_output_directory` to verify `newsPacks` and `topicPacks` SHA-256 checksums, byte lengths, and article counts.
  - Created stdlib-only `/tools/cdn_builder/sync_news_topics.py` covering all **19** `RssTopicCategory` feed lists, **27** `HuntNewsCatalog` beats (+ `daily_edition.json.gz`), and **50** `HuntTopicsCatalog` topics, implementing HTML/boilerplate stripping, multi-snippet dispatch weaving, `--build-news --days 15` rolling prune (`> 15` days dropped automatically), `--build-topics --per-topic 25` with resumable `--checkpoint`, `<= 5 MiB` compressed cap enforcement, `--sample` offline generation, and `--preserve-manifest`.
  - Updated `/tools/cdn_builder/test_build_cdn_packs.py` with `test_15_day_rolling_purge_drops_older_than_15_days_and_retains_window` and `test_sync_news_topics_sample_and_bidirectional_preserve_manifest`.
  - Verified `python3 -m unittest discover -s tools/cdn_builder -v` passed (**4/4** tests, 0 failures), `compile_applet` succeeded, and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**40/40** + **7/7** = **47/47** tests); ready for **Step 11**.
- **2026-12-17 (Step 11 Complete):**
  - Created copy-ready GitHub Actions workflows `/tools/cdn_builder/cdn_repo_workflows/sync-daily-news.yml` (daily `01:30 UTC` + manual `workflow_dispatch`, checks out `tools/cdn_builder` outside repo tree, runs `sync_news_topics.py --build-news --days 15 --preserve-manifest`, commits/pushes only changed `news/` + `manifest.json`, and purges jsDelivr cache) and `/tools/cdn_builder/cdn_repo_workflows/compact-git-history.yml` (explicit `COMPACT` confirmation-gated manual history squash).
  - Created zero-indentation mobile Google Colab publisher `/tools/cdn_builder/colab_publish_topics.py` (with checkpoint resume, `--preserve-manifest`, and jsDelivr CDN/purge link output) and updated `/tools/cdn_builder/README.md` with Colab + GitHub Actions setup steps.
  - Added `test_colab_publish_topics_dry_run_preserves_existing_manifest` to `/tools/cdn_builder/test_build_cdn_packs.py` and `endToEnd_pythonNewsTopicsSamplePacks_servedOverRealHttp_verifyCdnFirstAndOfflineCache` to `/app/src/test/java/com/example/PuzzleEngineTest.kt`.
  - Verified `python3 -m unittest discover -s tools/cdn_builder -v` passed (**5/5** tests), `compile_applet` succeeded, and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest"` passed (**41/41** + **7/7** = **48/48** tests, 0 failures, 0 skipped).
  - Next pending step in `/plan.md` is **`[ ] Step 12`** (Discuss 10,000-level reading corpus mix with user FIRST before building `fetch_levels_corpus.py`), after user runs `colab_publish_topics.py` and copies `sync-daily-news.yml` to `wordhunt-cdn-data`.
- **2026-12-18 (Topics & 15-Day Rolling News Live on CDN):**
  - User added `sync-daily-news.yml` and `compact-git-history.yml` to `abracadabluu/wordhunt-cdn-data`, enabled Actions Read & Write permissions, and completed the Colab `colab_publish_topics.py` upload (receiving live jsDelivr & purge URLs).
  - Ready for **`[ ] Step 12`** (mandatory discussion with user on 10,000-level paragraph corpus mix: Gutenberg vs Wikipedia ratio, topic balance, and Batch 1 APK bundling).
- **2026-12-18 (Step 12 Complete):**
  - Locked corpus architecture with user: **2D Reading Maturity Progression** (20 cycling reading domains across Batches `01..100` + `word_freq.bin`/syntax maturity sorting Slots `1..100` inside every batch) and **full Batch 1 (`1..100`) bundled in APK**.
  - Hardened `/tools/cdn_builder/fetch_levels_corpus.py` (47-book curated Gutenberg catalog + paginated Gutendex fallback with unseen-chapter filtering, `stitch_candidates_for_batch` verifying all 100 slot lengths up to `20,000` words, and `--preserve-level1` flag) alongside zero-indentation `/tools/cdn_builder/colab_publish_levels.py`.
  - Bundled curated 2D-maturity Batch 1 into `/app/src/main/assets/levels/` (`level_0001.txt` preserved + `level_0002.txt.gz`..`level_0100.txt.gz`, 326 KB total).
  - Updated `/app/src/main/java/com/example/ui/LexiHuntViewModel.kt` to pre-warm the upcoming batch (`nextBatchStart`) in background on `Dispatchers.IO` whenever the player is in Batch 1, reaches 70%+ of a batch, or unlocks a new batch.
  - Updated `/tools/cdn_builder/README.md`, `/tools/cdn_builder/test_build_cdn_packs.py` (high-batch 20k anthology stitching + bundled APK Batch 1 check), and `/app/src/test/java/com/example/PuzzleEngineTest.kt` (`bundledBatch1Assets_all100LevelsExistWithValidHeadlinesAndWordCounts` + `endToEnd_fetchLevelsCorpusSample_servedOverRealHttp_verify2dMaturityAndCdnLoad`).
  - Next pending step in `/plan.md` is **`[ ] Step 13`** (Offline/CDN Finalization Check before Phase 3 Multiplayer), while user runs chunked `colab_publish_levels.py` in Google Colab to populate Batches `1..100` on `wordhunt-cdn-data`.

