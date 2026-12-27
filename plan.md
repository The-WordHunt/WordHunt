# Plan — Topics CDN Caching & High-Level Passage Sizing

> Scope: Locked **Topics** improvements only (cache-first pack loading, high-level word-budget sizing/stitching, recent-ID tracking & smooth wrap-around, and unit tests).
> Do **not** modify `applicationId`, `namespace`, Firebase config (`app/google-services.json`, project `gen-lang-client-0530616075`), signing configs, `Hunt LV 0–10` Coin ranges (`20–60c` → `100–300c`), Settings `+10,000c / +20💎` testing currency boost, or internal enum names / DataStore keys. Do **not** bump release version numbers.

---

## Baseline Facts (Verified on Disk)
- `CdnPackManager.resolveTopicPackInfo()` (`app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt:772–796`) calls `refreshManifest(force = false)` whenever `allowNetwork && baseUrl.isNotBlank()`, even if `hasVerifiedDiskPack(packId, localFile)` is already `true` (`:767–770`).
- `CdnPackManager.getOrFetchTopicPassage()` (`:803–835`) calls `selectFeedArticleDocument(..., isNewsPack = false, allowNewsDigest = false)`.
- `CdnPackManager.selectFeedArticleDocument()` (`:1450–1562`):
  - Filters `title.isNotBlank() && body.isNotBlank()`, excludes immediate `excludeDocumentId`, then excludes `excludeDocumentIds` (falling back if exhausted).
  - For `safeMaxWords >= 600`, sorts `unseenCandidates` by `publishedDate desc, wordCount desc` (`:1484–1491`).
  - `mapFeedArticleToDocument()` skips articles under `110` words (`:1578`).
  - Because `allowNewsDigest = false`, mid/high Hunt levels (`1,500–5,000w`) never combine shorter articles when no single long article fills the budget.
- `PassageRepository.fetchForHuntTopic()` (`app/src/main/java/com/example/data/repository/PassageRepository.kt:310–370`) delegates to `manager.getOrFetchTopicPassage(...)` and handles `surprise_mix` offline pool filtering.
- `PreferencesRepository.getRecentTopicArticleIds()` / `recordRecentTopicArticle()` (`app/src/main/java/com/example/data/local/PreferencesRepository.kt:1016–1045`) stores up to `160` recent IDs per topic (`maxPerTopic = 160`, shared across Hunt levels).
- `LexiHuntViewModel.kt:1318–1329` reads `recentTopicIds`, calls `fetchForHuntTopic(...)`, and records only `fetched.document.id`.
- `tools/cdn_builder/sync_news_topics.py` builds topic packs with `DEFAULT_PER_TOPIC = 150`.

---

## Stepwise Implementation Plan

- [x] **Step 1 — Cache-First Topic Pack Loading (No Blocking Manifest Wait)**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`resolveTopicPackInfo`, `getOrFetchTopicPassage`, `ensureAndReadFeedPack`)
    - `app/src/main/java/com/example/data/repository/PassageRepository.kt` (`fetchForHuntTopic`)
  - **Changes:**
    - When `resolveTopicPackInfo()` resolves a topic pack that already passes `hasVerifiedDiskPack(packId, localFile)` (or cached manifest descriptor points to a verified local file), return it immediately without blocking on `refreshManifest(force = false)` even after the 6h manifest TTL expires.
    - Keep manifest/SHA-256 refresh for uncached packs, missing/corrupt files, or optional non-blocking background update checks (so new packs can still roll out without adding latency to tapping Play).
    - Preserve existing `allowNetwork = false` offline fallback behavior and `surprise_mix` cached pool selection in `PassageRepository.fetchForHuntTopic()`.
  - **Acceptance:** A topic pack already verified on disk opens immediately from RAM/disk with zero blocking HTTP request to `manifest.json`.

- [x] **Step 2 — High-Level Topic Word-Budget Sizing & Multi-Article Combining**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`getOrFetchTopicPassage`, `selectFeedArticleDocument`)
    - `app/src/main/java/com/example/data/repository/PassageRepository.kt` (`fetchForHuntTopic`, `FetchResult` if needed)
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt` (`:1318–1329`)
  - **Changes:**
    - For mid/high Hunt levels (`safeMaxWords >= 600`), keep preferring a single cohesive unseen article that meets a sensible word-count floor first.
    - When the lead unseen article is substantially shorter than `safeMaxWords` (e.g., short-article topic packs), cleanly stitch additional unseen articles from the same topic pack using `———` headline dividers up to `safeMaxWords` (reusing the existing digest builder logic in `selectFeedArticleDocument()` behind a topic-safe flag or helper, while keeping `isNewsPack = false` credit rules intact).
    - Surface all included article IDs alongside the returned passage so `LexiHuntViewModel` calls `recordRecentTopicArticle` for **every** stitched article (not just the lead article), preventing stitched stories from immediately repeating on the next run.
  - **Acceptance:** Mid/high Hunt level topic runs fill closer to the level's word budget without exceeding `maxWords`, contain zero duplicate articles within a single passage, and record every included article ID.

- [x] **Step 3 — Smooth Exhaustion & Wrap-Around Rotation**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`selectFeedArticleDocument`)
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt` (`recordRecentTopicArticle` — verify signature/limits only if needed)
  - **Changes:**
    - When all ~150 articles in a topic pack are in `excludeDocumentIds` (`maxPerTopic = 160`), verify wrap-around cleanly falls back to `excludeImmediate` (excluding only the immediately previous article) instead of returning `null` or repeating the exact last passage.
    - Confirm stitched extra-article selection also avoids duplicates (`usedIds`) and prefers unseen articles before wrapping into previously played ones.
    - Preserve existing DataStore keys and backward compatibility for stored `TOPIC_RECENT_ARTICLES` entries.
  - **Acceptance:** Exhausting a topic pack wraps smoothly without crashes, nulls, duplicate stitched sections, or immediate back-to-back repeats.

- [x] **Step 4 — Unit Tests & Build Verification**
  - **Files:**
    - `app/src/test/java/com/example/...` (add focused tests in `PuzzleEngineTest.kt` or a dedicated `TopicsPackLoadingTest.kt`)
  - **Test cases:**
    1. Verified on-disk topic pack loads with zero HTTP call to `manifest.json` (even when cached manifest TTL is expired).
    2. High-level budget (`maxWords >= 600`) picks a cohesive long article when available, and stitches multiple unseen shorter articles cleanly within `maxWords` with no duplicate IDs when short.
    3. Every included article ID from a stitched passage is recorded and excluded from the subsequent run.
    4. Full exhaustion wraps around cleanly excluding only the immediately previous article.
  - **Verification:**
    - Run `./gradlew :app:testDebugUnitTest`
    - Run `compile_applet`

---

## Locked Upcoming Plan — Tier 1 RAM Optimization + `freqRankMap` Compaction *(Safe, Low-Risk)*

> Scope: Safe memory bounds, `onTrimMemory()` cleanup, duplicate-list elimination, and zero-API-change `freqRankMap` compaction (sorted `Array<String>` + parallel `IntArray`). The heavier SQLite/disk migration for WordNet & Rhyme stays parked in `discussion.md` Section 13.

- [x] **Step 5 — Bound `WordClueEnricher.meaningCache` with LRU**
  - **Files:** `app/src/main/java/com/example/data/remote/WordClueEnricher.kt`
  - **Changes:** Replace the unbounded `ConcurrentHashMap<String, WordMeaningState.Ready>` with a synchronized LRU `LinkedHashMap` capped at `180` entries and add `clearMemoryCache()` (Room cache & `OfflineLexicon` stay intact).

- [x] **Step 6 — Drop Duplicate `cdnWords` List in `WordSwarmGenerator`**
  - **Files:** `app/src/main/java/com/example/domain/engine/WordSwarmGenerator.kt`
  - **Changes:** After `cachedFullPool` is built, keep only a compact signature (`size + first/mid/last`) for change detection and release the duplicate raw `cdnWords` list reference; add `clearMemoryCache()` helper.

- [x] **Step 7 — Wire `onTrimMemory()` Across App Caches**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`clearMemoryCaches()`)
    - `app/src/main/java/com/example/MainActivity.kt` (`onTrimMemory(level)`)
  - **Changes:** Clear parsed CDN packs/dict buckets/level batch, `WordClueEnricher.meaningCache`, and `WordSwarmGenerator.cachedFullPool` on `TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_BACKGROUND` / `TRIM_MEMORY_RUNNING_LOW`. All disk/Room files remain safe and reload transparently.

- [x] **Step 8 — Compact `OfflineLexicon.freqRankMap` (Sorted Arrays + Binary Search)**
  - **Files:** `app/src/main/java/com/example/domain/engine/OfflineLexicon.kt`
  - **Changes:** Replace `ConcurrentHashMap<String, Int>` (`80,000` boxed `Int`s) with a sorted `Array<String>` + parallel `IntArray` looked up via `Arrays.binarySearch`, preserving identical `rarityOf()` / `allKnownWords()` / frequency behavior and zero-change public API.

- [x] **Step 9 — Unit Tests & Build Verification**
  - **Files:** `app/src/test/java/com/example/...`
  - **Test cases:** LRU eviction cap + `clearMemoryCache()` on `meaningCache`, `WordSwarmGenerator` signature dedup & reload safety, `CdnPackManager.clearMemoryCaches()` re-parsing from disk without network calls, and `OfflineLexicon` frequency/rarity parity after array compaction.
  - **Verification:** Run `./gradlew :app:testDebugUnitTest` and `compile_applet`.

---

## Progress Log
- `2026-12-27`: Created `plan.md` capturing the locked stepwise Topics CDN cache-first loading, high-level word-budget sizing/stitching, wrap-around rotation, and test plan (no code changes yet).
- `2026-12-27`: Completed **Step 1** — made `CdnPackManager.resolveTopicPackInfo()` & `getOrFetchTopicPassage()` cache-first so verified on-disk topic packs open immediately from RAM/disk with zero blocking HTTP call to `manifest.json` (even past the 6h TTL), kept manifest/SHA-256 fallback recovery for missing/corrupt/empty packs, added `refreshTopicPackIfStale()` helper across `CdnPackManager` & `PassageRepository`, and preserved `allowNetwork = false` offline fallback + `surprise_mix` cached pool selection. Also archived both RAM optimization fix tiers into `discussion.md` Section 13.
- `2026-12-27`: Completed **Step 2** — added `TopicPassageSelection`, `getOrFetchTopicPassageSelection()`, and `selectFeedArticleSelection()` in `CdnPackManager` so mid/high Hunt topic budgets (`>= 600w`) prefer cohesive unseen articles (`>= 70%` budget, min `450w`) first and stitch additional unique topic articles with `———` headline dividers without exceeding `maxWords`; surfaced `includedDocumentIds` through `FetchResult` (`PassageRepository`) and recorded every stitched article ID in `LexiHuntViewModel`.
- `2026-12-27`: Completed **Step 3** — hardened exhaustion wrap-around in `selectFeedArticleSelection()` (`eligible.distinctBy { it.id }`, lead fallback chain `rankedLeadPool → excludeImmediate → eligible`, and stitched extras strictly ordered `unseen (rotated) → excludeImmediate → eligible` without duplicates). Verified `PreferencesRepository.recordRecentTopicArticle()` (`maxPerTopic = 160`, max `60` topics, `TOPIC_RECENT_ARTICLES`) remains backward-compatible with zero schema edits.
- `2026-12-27`: Completed **Step 4** — added `app/src/test/java/com/example/TopicsPackLoadingTest.kt` (5 tests: cache-first zero-manifest-HTTP past 6h TTL + `refreshTopicPackIfStale`, cohesive-first & duplicate-safe high-level stitching within `maxWords`, recording/excluding all stitched IDs via `PassageRepository.fetchForHuntTopic`, exhaustion wrap-around + `< 110w` lead fallback, and corrupt pack recovery).
- `2026-12-27`: Locked **Tier 1 RAM Optimization (Steps 5–8)** into `plan.md` (not implemented yet). Tier 2 stays parked pending risk review.
- `2026-12-27`: Added **Step 8 (`OfflineLexicon.freqRankMap` compaction)** into `plan.md` (renumbered verification to **Step 9**) and completed **Step 5** — replaced unbounded `ConcurrentHashMap` in `WordClueEnricher` with synchronized access-ordered LRU `LinkedHashMap` (`MAX_MEANING_CACHE_ENTRIES = 180`), added `clearMemoryCache()` + `cachedMeaningCount()`.
- `2026-12-27`: Completed **Step 6** — replaced retained `cdnWords` list in `WordSwarmGenerator` with `pendingCdnWords` + compact `WordListSignature`, released `pendingCdnWords` immediately once `cachedFullPool` is built, kept `hasCdnWords` accurate via `cdnSignature`, and added `clearMemoryCache()` so `PassageRepository` reloads from disk transparently after trim.
- `2026-12-27`: Completed **Step 7** — added `clearMemoryCaches()` to `CdnPackManager`, `PassageRepository`, and `LexiHuntViewModel` (also called in `onCleared()`), and wired `MainActivity.onTrimMemory(level)` to release parsed CDN packs, dict buckets, level batch, `meaningCache`, and `WordSwarmGenerator` pool on `TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_BACKGROUND` / `TRIM_MEMORY_RUNNING_LOW` / `TRIM_MEMORY_RUNNING_CRITICAL`.
- `2026-12-27`: Completed **Step 8** — replaced `OfflineLexicon.freqRankMap` (`ConcurrentHashMap<String, Int>`, ~80k boxed `Int`s) with immutable `@Volatile FrequencyIndex` (`Array<String>` sorted + parallel primitive `IntArray` looked up via `Arrays.binarySearch`), keeping public API and rank semantics identical.
- `2026-12-27`: Completed **Step 9** — added `app/src/test/java/com/example/RamOptimizationTest.kt` (4 tests covering `meaningCache` LRU cap & clear, `WordSwarmGenerator` raw CDN list release & trim reset, `CdnPackManager.clearMemoryCaches()` zero-network disk reload, and `OfflineLexicon` compacted frequency parity).
