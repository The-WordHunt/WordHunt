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

- [ ] **Step 1 — Cache-First Topic Pack Loading (No Blocking Manifest Wait)**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`resolveTopicPackInfo`, `getOrFetchTopicPassage`, `ensureAndReadFeedPack`)
    - `app/src/main/java/com/example/data/repository/PassageRepository.kt` (`fetchForHuntTopic`)
  - **Changes:**
    - When `resolveTopicPackInfo()` resolves a topic pack that already passes `hasVerifiedDiskPack(packId, localFile)` (or cached manifest descriptor points to a verified local file), return it immediately without blocking on `refreshManifest(force = false)` even after the 6h manifest TTL expires.
    - Keep manifest/SHA-256 refresh for uncached packs, missing/corrupt files, or optional non-blocking background update checks (so new packs can still roll out without adding latency to tapping Play).
    - Preserve existing `allowNetwork = false` offline fallback behavior and `surprise_mix` cached pool selection in `PassageRepository.fetchForHuntTopic()`.
  - **Acceptance:** A topic pack already verified on disk opens immediately from RAM/disk with zero blocking HTTP request to `manifest.json`.

- [ ] **Step 2 — High-Level Topic Word-Budget Sizing & Multi-Article Combining**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`getOrFetchTopicPassage`, `selectFeedArticleDocument`)
    - `app/src/main/java/com/example/data/repository/PassageRepository.kt` (`fetchForHuntTopic`, `FetchResult` if needed)
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt` (`:1318–1329`)
  - **Changes:**
    - For mid/high Hunt levels (`safeMaxWords >= 600`), keep preferring a single cohesive unseen article that meets a sensible word-count floor first.
    - When the lead unseen article is substantially shorter than `safeMaxWords` (e.g., short-article topic packs), cleanly stitch additional unseen articles from the same topic pack using `———` headline dividers up to `safeMaxWords` (reusing the existing digest builder logic in `selectFeedArticleDocument()` behind a topic-safe flag or helper, while keeping `isNewsPack = false` credit rules intact).
    - Surface all included article IDs alongside the returned passage so `LexiHuntViewModel` calls `recordRecentTopicArticle` for **every** stitched article (not just the lead article), preventing stitched stories from immediately repeating on the next run.
  - **Acceptance:** Mid/high Hunt level topic runs fill closer to the level's word budget without exceeding `maxWords`, contain zero duplicate articles within a single passage, and record every included article ID.

- [ ] **Step 3 — Smooth Exhaustion & Wrap-Around Rotation**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`selectFeedArticleDocument`)
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt` (`recordRecentTopicArticle` — verify signature/limits only if needed)
  - **Changes:**
    - When all ~150 articles in a topic pack are in `excludeDocumentIds` (`maxPerTopic = 160`), verify wrap-around cleanly falls back to `excludeImmediate` (excluding only the immediately previous article) instead of returning `null` or repeating the exact last passage.
    - Confirm stitched extra-article selection also avoids duplicates (`usedIds`) and prefers unseen articles before wrapping into previously played ones.
    - Preserve existing DataStore keys and backward compatibility for stored `TOPIC_RECENT_ARTICLES` entries.
  - **Acceptance:** Exhausting a topic pack wraps smoothly without crashes, nulls, duplicate stitched sections, or immediate back-to-back repeats.

- [ ] **Step 4 — Unit Tests & Build Verification**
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

## Progress Log
- `2026-12-27`: Created `plan.md` capturing the locked stepwise Topics CDN cache-first loading, high-level word-budget sizing/stitching, wrap-around rotation, and test plan (no code changes yet).
