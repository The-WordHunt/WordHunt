# WordHunt — 3-Layer Hybrid Architecture & Cloudflare R2 CDN Implementation Plan

> **For Next AI Studio / Workspace:** Read this file completely before writing any code. Execute **ONLY the first unchecked `[ ]` step** per turn (unless explicitly asked otherwise), keep all builds green (`compile_applet` + `./gradlew :app:testDebugUnitTest`), preserve existing contracts, mark completed checkboxes `[x]`, and append a factual entry to the **Progress Log** before handing off.

---

## 1. Why We Are Building This (Full Context & Decisions Made)

WordHunt (`namespace = "com.example"`, `applicationId = "com.aistudio.lexihunt.kmpqrz"`) serves two data-heavy features:
1. **Long-Press Dictionary (`WordMeaningDialog`)**: Detailed multi-part-of-speech definitions, phonetics, numbered senses, usage examples, synonyms, and antonyms when a player long-presses any word in a passage.
2. **10,000-Level Offline/Sync Campaign (`Levels` tab)**: Word-search editorial passages scaling from **1,000 words (Level 1)** up to **20,000 words (Level 10,000)** organized in batches of 100 levels (`LevelSpec.BATCH_SIZE = 100`).

### Why Not Live APIs Alone, and Why Not Full APK Bundling?
- **Live API bottleneck at scale:** Calling `dictionaryapi.dev` / Datamuse / Wikipedia directly on every lookup fails when offline and hits API rate-limits (`429`) or latency spikes if the app reaches lakhs of installs.
- **APK size limit:** Bundling 10,000 rich passages + 100,000+ full multi-sense dictionary entries inside the APK would exceed store/download limits.
- **Chosen Architecture — 3-Layer Hybrid Model backed by Cloudflare R2:**
  - **Layer 1 — Bundled Offline Base (Already Implemented in APK):**
    - Lightweight binary assets in `app/src/main/assets/`: `wordnet_lexicon.bin` (68,810 concise single-sense entries), `cmudict_rhyme.bin`, `word_freq.bin`, `CuratedPassages.kt`, and `OfflineLevelsSource` asset/deterministic generator fallback.
    - Guarantees zero-wait offline play even on first launch with no internet.
  - **Layer 2 — Static CDN Batch Packs on Cloudflare R2 (To Build Next):**
    - Pre-built, gzipped JSON packs (`.json.gz`) + a root `manifest.json` hosted as static objects on **Cloudflare R2** (zero egress fees, global edge cache).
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

## 2. Exact Cloudflare R2 CDN File Layout & JSON Contracts

Hosted root base URL (configured via `.env` / `.env.example` as `CDN_BASE_URL`, e.g. `https://pub-xxxxxxxx.r2.dev` or `https://cdn.yourdomain.com`, exposed as `BuildConfig.CDN_BASE_URL`):

```text
<CDN_BASE_URL>/
├── manifest.json
├── dict/
│   ├── dict_a.json.gz
│   ├── dict_b.json.gz
│   ├── ...
│   ├── dict_z.json.gz
│   └── dict_other.json.gz
└── levels/
    ├── levels_0001_0100.json.gz
    ├── levels_0101_0200.json.gz
    └── ... (up to levels_9901_10000.json.gz)
```

### 2.1 `manifest.json` Schema
```json
{
  "schemaVersion": 1,
  "contentVersion": "2026.12.17.1",
  "generatedAtUtc": "2026-12-17T08:00:00Z",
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

---

## 3. Stepwise Execution Checklist

### [ ] Step 1 — CDN Config, Data Contracts, and Sync State Store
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

### [ ] Step 2 — Python CDN Data-Pack Builder & Validator Script (`tools/cdn_builder/`)
**Goal:** Provide a reproducible, documented CLI script the developer can run locally or in CI to convert raw dictionary dumps + level text files into Cloudflare R2-ready `manifest.json` + `.json.gz` packs.
- **Files to create:**
  - `/tools/cdn_builder/build_cdn_packs.py` (Python 3, zero mandatory non-stdlib dependencies for core packing; optional streaming support for Kaikki/Wiktionary JSONL + WordNet baseline + raw `level_XXXX.txt` folder).
    - **Features required:**
      1. `--dict-input <path>`: Accepts Kaikki/Wiktionary `.jsonl`/`.jsonl.gz` OR FreeDictionary/custom `.json` dump, normalizes keys (`[a-z]+`), extracts `phonetic`, grouped `meanings` (max 5 senses per POS), `example`, `synonyms` (max 8), `antonyms` (max 8), and optionally falls back/merges entries from `app/src/main/assets/wordnet_lexicon.bin` so every bundled word has an entry.
      2. `--levels-input <dir>`: Reads `level_0001.txt`..`level_10000.txt` (or `.txt.gz`), splits title + body, validates minimum word count, groups into batches of 100 (`levels_0001_0100.json.gz`, etc.).
      3. `--sample`: Generates a complete small valid test dataset (`manifest.json`, `dict/dict_a.json.gz`..`dict_z.json.gz` subset or populated sample words, and `levels/levels_0001_0100.json.gz`) in `./dist_cdn/` with real gzip + SHA-256 checksums so Cloudflare R2 upload can be tested immediately before full 10,000-level curation.
      4. `--out <dir>`: Outputs `manifest.json`, `dict/*.json.gz`, `levels/*.json.gz` with deterministic `sha256`, `compressedBytes`, `entryCount`/`levelCount`.
  - `/tools/cdn_builder/README.md`: Step-by-step usage guide (local dataset preparation, `--sample` quick test, full build command, and exact `wrangler r2 object put` / `rclone` commands with `Content-Type: application/json`, `Content-Encoding`/`Cache-Control` headers for Cloudflare R2).
- **Acceptance Criteria:**
  - Running `python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test` exits `0` and produces valid gzipped packs + `manifest.json` whose SHA-256 hashes match the generated `.json.gz` files.

---

### [ ] Step 3 — Android `CdnPackManager` (Download, SHA-256 Verify, Atomic Disk Cache)
**Goal:** Build the Android client layer that safely fetches `manifest.json` and on-demand `.json.gz` packs from Cloudflare R2 and persists them in internal app storage.
- **Files to create:**
  - `/app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt`
- **Requirements:**
  - Constructor accepts `context: Context`, `client: OkHttpClient = NetworkClient.okHttpClient`, `cdnStateStore: CdnStateStore`, `baseUrlProvider: () -> String = { BuildConfig.CDN_BASE_URL.trim().trimEnd('/') }`.
  - Uses a mutex (`Mutex`) per pack ID / manifest refresh so concurrent word taps or scroll events never trigger duplicate downloads.
  - **If `baseUrl` is blank:** returns cleanly (`null`/no-op) with zero exceptions so offline/local builds work identically.
  - **`refreshManifest(force: Boolean = false): CdnManifest?`:**
    - Throttles network manifest checks (e.g. skip if checked < 6 hours ago unless `force = true`, returning cached manifest from `CdnStateStore`).
    - Supports `If-None-Match` (`ETag`) → on `304 Not Modified`, updates `lastCheckedMs` and keeps cached manifest.
  - **`getOrFetchDictPackEntry(normalizedWord: String): WordMeaningState.Ready?`:**
    - Computes bucket from first ASCII char (`'a'..'z'`, else `"other"`).
    - Checks `filesDir/cdn_packs/dict/dict_<bucket>.json` (or `.json.gz`) on disk first; if missing or `sha256` mismatches current manifest AND network is available, downloads `dict/dict_<bucket>.json.gz` atomically (`.tmp` → verify SHA-256 → move to final path → record SHA-256 in `CdnStateStore`).
    - Looks up `normalizedWord` (and `OfflineLexicon.candidateLemmas(normalizedWord)`), converts to `WordMeaningState.Ready` with `sourceLabel = "CDN"`, `isOffline = false`.
  - **`getOrFetchCampaignLevel(level: Int): PassageDocument?`:**
    - Computes `batchIndex = (level - 1) / LevelSpec.BATCH_SIZE`.
    - Checks `filesDir/cdn_packs/levels/levels_<start>_<end>.json.gz` on disk first; if missing or outdated vs manifest AND network is available, downloads & SHA-256 verifies atomically.
    - Extracts matching `level` into `PassageDocument(id = "cdn_lv_$level", source = PassageSource.OFFLINE_LEVEL, ...)`.
- **Acceptance Criteria:**
  - `compile_applet` succeeds.
  - Pure JVM unit tests with OkHttp mock interceptor + `@TemporaryFolder` / `Files.createTempDirectory` verify manifest ETag caching, SHA-256 mismatch rejection (corrupted download is discarded), atomic pack caching, and offline reading of already-downloaded `.json.gz` packs.

---

### [ ] Step 4 — Wire 3-Layer Resolution into `WordClueEnricher`, `OfflineLevelsSource`, `PassageRepository`, & `LexiHuntViewModel`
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

### [ ] Step 5 — End-to-End Cloudflare R2 Smoke Test & Release Readiness Verification
**Goal:** Validate real Cloudflare R2 hosting (or live CDN URL) with generated sample packs and confirm zero regressions.
- **Tasks:**
  1. Verify generated `manifest.json` + sample `dict_*.json.gz` + `levels_0001_0100.json.gz` uploaded to Cloudflare R2 resolve cleanly over HTTPS with valid `Content-Type` / `gzip` integrity (no double-compression bugs—important: `.json.gz` served as raw binary `application/gzip` when app itself uses `GZIPInputStream`, OR ensure `OkHttp` doesn't auto-strip gzip without app knowing! **Explicitly document and verify this in `CdnPackManager`**: if R2 stores `.json.gz` with `Content-Type: application/gzip` and NO `Content-Encoding: gzip`, `OkHttp` delivers raw `.json.gz` bytes intact so SHA-256 matches `manifest.json` and `GZIPInputStream` decompresses reliably!).
  2. Add a unit test verifying `GZIPInputStream` + SHA-256 flow against real `.json.gz` output from `build_cdn_packs.py --sample`.
  3. Update `.env.example` documentation if needed, run full `compile_applet` and `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest"`.

---

## 4. Progress Log
- **2026-12-17 (Baseline Verified Before Step 1):**
  - Completed Long-Press Rich Dictionary UI (`WordMeaningDialog` in `GameScreen.kt`), Room `cached_word_meanings` cache (`LexiHuntDatabase` v3 in `PassageCacheDatabase.kt`), and Moshi multi-sense parsing (`WordClueEnricher.kt`).
  - Fixed high-difficulty custom paragraph clue fallback (`PuzzleGenerator.kt`), `NativeLevelsGrid.kt` 4-column grid jitter, and `FloatingNewspaperDock` hold-and-drag scrubbing (`TactileComponents.kt` + `HomeScreen.kt`).
  - Verified `compile_applet` succeeded and `PuzzleEngineTest` passed **33/33** tests.
  - Created `/plan.md` with full 3-layer Cloudflare R2 architecture & execution steps; ready for **Step 1**.
