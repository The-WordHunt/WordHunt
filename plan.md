# Plan — Pure Economy, Cloud Sync & Friend Multiplayer (1v1 Free Duel + 2v2 Coin-Stake TvT)

> **Purpose:** Complete, self-contained implementation blueprint for **The WordHunt** so any AI Studio workspace/engineer can execute this cleanly step by step.
> **Status:** Complete — **Steps 1–10 verified**. Pending: manual 2-phone QA & release keystore SHA-1/SHA-256 setup in Firebase Console.

---

## 1. Locked Product Decisions (Confirmed by User)

1. **Remove ALL Gadgets, Upgrade Shards & Knockout Tickets:**
   - The 15-item collectible gadget vault, charge caps, recycling, Upgrade Shards, Knockout Tickets/pieces, 6-week seasonal vault preview, and economy stage banners are **removed** from code and UI.
   - Replace with a **clean Pure Economy**:
     - **Coins** (soft currency: Levels, Hunt, Daily Edition, 7-day check-in, 1v1 friendly win bonus, TvT stakes)
     - **Diamonds** (rare currency: Day-7 check-in, Pure Read milestones, full 100-level batch clears, weekly `1,000c → 1 💎` Shop exchange, Exact Word Reveal hint)
     - **Hints** (existing doubling Coin cost + optional `1 💎` Exact Word Reveal)
     - **Cosmetics** (optional future coin/diamond sink — out of scope for this plan)
2. **Multiplayer Match Length Range:** **`2,000` to `30,000` words** (`2k`–`30k`).
   - Host selects exact preset/slider inside `[2_000, 30_000]` (suggested presets: `2k`, `5k`, `10k`, `15k`, `20k`, `30k` + optional fine slider).
   - Host selects difficulty **`LV 0–10`**.
3. **Multiplayer Entry & Stake Rules:**
   - **1v1 Friend Duel (`PvP`):** **FREE (`0` stake)** — winner earns a small, anti-farm-capped bonus Coins reward (e.g., scaled by length `2k–30k`, capped per day/opponent pair so friends cannot endlessly farm).
   - **2v2 Team vs Team (`TvT`):** **COIN STAKE** — each player commits an equal Coin stake (recommended launch tiers: `50c` / `100c` / `200c`), winning team splits the pot (apply table rake / close-loss safeguard / idempotent ledger).
4. **Device Sync & Reinstall Restore ("Level 700 Scenario"):**
   - Example: Player reaches Level 700, uninstalls app, reinstalls later, signs in → **all progress, Levels, pure reads, Coins, Diamonds, streaks, daily bests, and `@username` restore immediately.**
   - **Important Technical Note (Play Games vs Firebase):**
     - Google Play Games **Real-Time Multiplayer (RTMP)** was **retired in 2020** and cannot run `@username` search, friend invites, or live rooms.
     - Therefore, use **Firebase Auth (Google Sign-In via Jetpack Credential Manager) + Cloud Firestore** as the **Single Source of Truth** for BOTH cloud restore AND live multiplayer rooms (zero split-brain / zero duplicate-coin desync).
     - **Google Play Games Services v2** (Achievements/Play Profile) is strictly optional and **out of scope** for this plan.
5. **Username Search & Friend Invites:**
   - On first sign-in, prompt player to claim a **unique `@username`** (lowercase, `a-z`, `0-9`, `_`, length `3–20`).
   - Host searches friend(s) by exact `@username` (or lowercase prefix search) → sends real-time invite → friend accepts/declines (auto-expires after `3–5 min`).
6. **Synchronized CDN Passage & Identical Clues:**
   - Passage comes from **CDN** (`BuildConfig.CDN_BASE_URL`, never hardcoded owner).
   - **ALL players in a room receive the EXACT SAME passage text (`2k–30k` words) AND the EXACT SAME clue list**, starting **simultaneously** after every player downloads & caches the passage and marks `Ready` (`3-2-1` countdown synchronized via server timestamp).
7. **Winner & Scoring Rule:**
   - Highest **Points** wins!
   - Points follow the **Levels scoring spirit** (word count/difficulty base + accuracy + hint discipline), upgraded to a **smooth tie-free formula** with a **completion-time tie-breaker** (so `99%` beats `91%` instead of tying at a flat `≥90%` step).
8. **3-Tab Structure & Offline Rules:**
   - **Hunt:** Requires internet **once** to load/sync CDN packs (then cached locally). Uses hidden adaptive **`tier (0..11)`** per topic + **`Relax / Auto / Intense`** 3-pill selector (replacing raw `0–10` slider), performance-based Coins (`3` free miss-tap slips before `-D` deduction with `D < E`, floor `0`), and mid-run **`Save & Exit` / `Saved Games`** list at bottom of `Hunt` tab. Keep **Daily News Desk** as-is (do NOT remove News in this plan). *(Note: **Daily 3-Tab Circuit** `1 Level + 1 Hunt + 1 Online = +100c` confirmed; **Day-1 full unlock** confirmed for `2k–30k` & `2v2` stakes.)*
   - **Levels:** **100% offline** (zero network required; syncs to cloud when back online). Uses **non-buyable `5★` rating** (`400★` per 100-level batch unlock), **`100w → 1,000w` Highlighter curve** across Batches `1 → 100`, relaxed `5★` criteria (`Revealer` caps at `2★`), and **first-time-only `+1 / +2 💎` over-performance bonus** (`0` assists + `≥95%` / `100%` or long `≥10k` mastery).
   - **Online:** **Always online** (Google Sign-In, `@username`, Invites, `1v1` Free Duel, `2v2` Coin-Stake TvT, Match History; planned follow-up: Daily Pure Challenge `0`-assist & 30-Day Streak).
9. **Explicitly OUT OF SCOPE (Do NOT Build Here):**
   - Ranked ladder / RP / Leagues / Seasonal pass / Knockout Cups (deferred).
   - Removing Daily News Desk (deferred).
   - Any gameplay gadgets, buffs, or sabotage mechanics.
   - Real-money Play Billing checkout (keep `"Coming Soon"` preview card if desired).

---

## 2. Hard Guardrails & Environment Rules

- **NEVER** modify `applicationId` (`com.english.thewordhunt`), `namespace` (`com.example`), `versionCode`, `versionName`, `signingConfigs`, `buildTypes.*.signingConfig`, `debug.keystore`, or `debug.keystore.base64`.
- **NEVER** create or edit `local.properties`.
- **NEVER** hardcode API keys, GitHub URLs, or `CDN_BASE_URL` in Kotlin code — always read `BuildConfig.CDN_BASE_URL` (set via AI Studio Secrets panel / `.env`: `https://cdn.jsdelivr.net/gh/The-WordHunt/wordhunt-cdn-data@main`).
- **Authentication Rule:** MUST use **Google Sign-In via Jetpack `CredentialManager`** (`GetSignInWithGoogleOption`). **Anonymous auth (`signInAnonymously()`) is unprovisioned and strictly prohibited.**
- **Before calling `set_up_firebase` / `rpc_action`:** Read skills `firebase-integration-android-rpc` and `firebase-firestore-android` first, and follow the required UI confirmation flow (`userConfirmedTermsAcceptedInUI: false` → wait for user acceptance → `true`). Never fabricate `google-services.json`.
- **Testing Constraint:** In the offline sandbox, **do NOT run `ExampleRobolectricTest`** (tries downloading SDK 36 `android-all`). Run pure JVM tests only:
  `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"` (+ any new pure JVM multiplayer tests).
- **Accessibility & UI:** Follow Claymorphism M3 theme (`Theme.kt`, no hardcoded hex in Composables), `>=48.dp` touch targets, `contentDescription`, `testTag` (`snake_case`), and `BackHandler` on all sub-screens.
- **No Dead-End UI:** Never leave non-functional buttons or placeholder rooms.

---

## 3. Existing Codebase Inventory (Verified)

### Files to Delete / Gut in Step 1 (Gadget Cleanup)
- `app/src/main/java/com/example/domain/model/MultiplayerEconomyModels.kt` — **Delete** (or replace strictly with minimal `isoWeekKey()` helper inside `HuntCoinEconomy` in `GameModels.kt` if weekly `1,000c → 1 💎` cap is kept).
- `app/src/main/java/com/example/ui/components/ShopVaultSections.kt` — **Delete** (contains `EconomyStageBannerCard`, `CollectibleResourcesRow`, `CollectibleGadgetVaultCard`, `MultiplayerFairPlayRulesCard`, `SeasonalEditionVaultCard`).

### Files to Update in Step 1 (Gadget Cleanup)
- `app/src/main/java/com/example/domain/model/GameModels.kt`
  - Lines `415–420`: Remove `upgradeShards`, `knockoutTickets`, `knockoutTicketPieces`, `gadgetCharges` from `ReadingPreferences` (keep `weeklyDiamondConversionsUsed` & `diamondConversionWeekKey` if keeping the `1 💎/week` Shop cap, OR drop them too — **default: keep weekly cap with `isoWeekKey()` moved into `HuntCoinEconomy`**).
  - Lines `450–466`: Remove `economyStage` & total gadget charge computed property.
- `app/src/main/java/com/example/data/local/PreferencesRepository.kt`
  - Lines referencing `upgradeShards`, `knockoutTicket`, `gadgetCharges`, `CollectibleDropOutcome`, `EconomyGuardrails` (around lines `14–15, 36, 41, 159–163, 189–194, 241–268, 333, 349, 553, 587, 783, 796, 869–881`).
  - **Backward Compatibility:** Do NOT crash on existing DataStore keys on disk — simply stop reading/writing the removed gadget/shard/ticket keys so existing users keep their `coins`, `diamonds`, `completedCampaignLevels`, `pureReadCampaignLevels`, `journeyLevel`, and streaks intact!
- `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
  - Lines `25, 74, 864, 889, 903`: Remove `CollectibleDropOutcome` import and `dropSummary` field/assignments.
- `app/src/main/java/com/example/ui/screens/GameScreen.kt`
  - Lines `1214–1232`: Remove `dropSummary` stat lines (`Upgrade Shards`, `Knockout Ticket`, `Ticket Piece`, `Collected (MP)`, `Cap Recycled`) from `VictoryDialog`.
- `app/src/main/java/com/example/ui/screens/ShopScreen.kt`
  - Lines `65, 71–77, 661, 669, 704–724`: Remove vault imports and `LazyColumn` items (`shop_economy_stage`, `shop_collectible_resources`, `shop_gadget_vault`, `shop_fair_play_rules`, `shop_seasonal_edition_vault`). Keep Balances, 7-Day Check-In, Batch Unlock, `1,000c → 1 💎` exchange (using `HuntCoinEconomy`), and optional `"Coming Soon"` Play Billing section.
- `app/src/main/res/values/strings.xml`
  - Lines `44–69`: Remove unused stage/shard/ticket/gadget/season/old-rules string resources (keep/update `shop_balance_diamonds_hint` and `shop_diamonds_rate`).
- `app/src/test/java/com/example/PuzzleEngineTest.kt`
  - Around line `2474`: Replace `economyGuardrails_gadgetCatalogChargeCapRecycleAndRules` with clean pure-economy & weekly-cap tests.
- `discussion.md`
  - Update status/content to reflect the locked pure-economy + cloud-sync + `1v1` Free / `2v2` Stake `2k–30k` CDN duel architecture.

### Files Relevant to `2k–30k` Word Range (Step 2)
- `app/src/main/java/com/example/domain/model/GameModels.kt` (`LevelSpec.MAX_PASSAGE_WORDS = 20_000` at line `127`) — **DO NOT break the offline Levels `1..10,000` curve (`1k → 20k`)!** Add a separate constant/spec for multiplayer, e.g.:
  `MultiplayerSpec.MIN_WORDS = 2_000`, `MultiplayerSpec.MAX_WORDS = 30_000`, presets `listOf(2_000, 5_000, 10_000, 15_000, 20_000, 30_000)`.
- `app/src/main/java/com/example/domain/engine/TextCleaner.kt` (lines `335, 344`: `maxWords` parameter defaults to `20_000` — pass `30_000` explicitly for multiplayer passages!).
- `app/src/main/java/com/example/data/remote/cdn/CdnPackManager.kt` (`refreshManifest`, `getOrFetchCampaignLevel`, `getOrFetchTopicPassage`, `getOrFetchNewsPassage`, `getOrFetchDailyDeepRead`, `getOrFetchDailyEdition`) — add deterministic multi-article concatenation helper for `2k–30k` multiplayer passages!
- `app/src/main/java/com/example/data/remote/cdn/CdnModels.kt` — already has `CdnManifest`, `FeedPackDescriptor`, `LevelBatchDescriptor`, `CdnFeedArticle`, `CdnLevelEntry`.

### Files Pre-Configured for Firebase (Step 4)
- `app/build.gradle.kts`:
  - `google-services` plugin already applied (line `9`).
  - `googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }` (line `98`).
  - Commented dependencies ready to uncomment together:
    - Line `104`: `implementation(platform(libs.firebase.bom))`
    - Line `130`: `implementation(libs.firebase.firestore)`
    - Lines `134–137`: `implementation(libs.firebase.auth)`, `implementation(libs.androidx.credentials)`, `implementation(libs.androidx.credentials.play.services)`, `implementation(libs.googleid)`

### Home Dock / Navigation (Step 6)
- `app/src/main/java/com/example/ui/screens/HomeScreen.kt`:
  - Lines `165–171`: Current 3 dock tabs are `Hunt (0)`, `Levels (1)`, `Daily (2)`.
  - Lines `213–237`: `HorizontalPager` switches between `HuntTabContent`, `LevelsTabContent`, `DailyTabContent`.
  - Lines `946–962`: Existing roadmap placeholder note (`Reader Accounts & Friend Multiplayer Rooms`) — remove once Online tab is live.
  - **Target 3-Tab Dock:** `Hunt (0)` *(contains Daily Edition card + Topics + News + Swarm + Gibberish + Custom)*, `Levels (1)` *(100% offline)*, `Online (2)` *(Account/Sync + Username + Invites + 1v1 Free Duel + 2v2 Stake TvT)*.

---

## 4. Technical Architecture Specification

### A. Tie-Free Levels-Style Multiplayer Scoring (`MultiplayerScoring.kt`)
Replace flat binary multipliers (`×1.25` at `≥90%`, `×1.5` at `0 hints`) with a smooth, deterministic formula inspired by Levels:

```text
wordCountFactor     = basePointsForWordCount(targetWordCount)      // smooth scale across 2,000..30,000
difficultyFactor    = 1.0 + (difficultyLevel * 0.12)               // LV 0 -> 1.00, LV 10 -> 2.20
baseScore           = round(wordCountFactor * difficultyFactor)

accuracyFactor      = 0.50 + 0.75 * (accuracyPct.coerceIn(0, 100) / 100.0)   // 0% -> 0.50, 90% -> 1.175, 100% -> 1.25
hintFactor          = if (hintsUsed == 0) 1.50 else max(0.60, 1.35 - 0.12 * hintsUsed)

progressRatio       = foundWords / totalTargetWords                // supports partial scores on disconnect/timeout
finalPoints         = round(baseScore * progressRatio * accuracyFactor * hintFactor)
```
- **Winner Determination (Deterministic Total Order):**
  1. Higher `finalPoints`
  2. Higher `accuracyPct`
  3. Fewer `hintsUsed`
  4. Lower `elapsedSeconds` (faster finish wins exact ties)
  5. Exact tie → `DRAW` (in 2v2 stake, full stake refund!)
- **Team Score (2v2 TvT):** Sum of both teammates' `finalPoints` (tie-break: combined `accuracyPct`, combined `hintsUsed`, max `elapsedSeconds` of finishing pair).
- **1v1 Free Duel Winner Coins:** Small anti-farm bonus (e.g., `25c` at `2k` → `120c` at `30k`), capped per day (e.g., max `5` rewarded friend duels/day) and only granted when both players complete ≥80% or winner finishes normally (no instant-quit farming).

### B. Synchronized `2k–30k` CDN Passage Descriptor
Firestore stores **ONLY compact metadata** (never the 30k-word body!):

```kotlin
data class MultiplayerPassageSpec(
    val sourceType: String,         // "TOPIC_PACK" | "LEVEL_BATCH" | "NEWS_PACK"
    val packId: String,             // e.g. "topic_history" or "levels_001_100"
    val segmentIds: List<String>,   // ordered article/level IDs concatenated to reach >= targetWordCount
    val targetWordCount: Int,       // 2_000..30_000
    val difficultyLevel: Int,       // 0..10
    val displayMode: String,        // "MIXED" | "SYNONYM" | "DEFINITION" | "CONTEXT"
    val seed: Long,                 // deterministic target selection seed
    val sha256Hint: String = "",    // optional content integrity verification
    val sharedClues: List<MultiplayerClueSpec> // exact shared targets & clue texts locked before start!
)
```
- **How `30,000` words works reliably:**
  - Single topic/news articles are often `500–5,000` words.
  - Host's device pulls articles from the chosen CDN pack in deterministic order (sorted by `id` + shuffled with `seed`) and concatenates clean prose blocks with paragraph dividers until `wordCount >= targetWordCount`, then trims cleanly at sentence/paragraph boundary to `targetWordCount` (via `TextCleaner.cleanLevelPassage(combined, maxWords = targetWordCount)`).
  - Alternatively, host can pick a Level batch entry (up to `20k` words) + a deterministic second entry to reach `30k` words.
  - **Pre-Load Verification:** Host saves `(sourceType, packId, segmentIds, contentHash)` in room doc. Every player downloads the exact same pack(s), builds the passage, **verifies `wordCount` & `contentHash` match**, and writes `ready = true` + `passageHashVerified = true`.
  - **Countdown Barrier:** Match moves to `COUNTDOWN` (`startsAtMs = now + 4_000L` using server offset) **ONLY when ALL players are `ready == true` and `passageHashVerified == true`**.

### C. Cloud Firestore Schema (Zero-Trust Oriented)

1. **`/users/{uid}`** *(private owner read/write + minimal public stats split if needed)*
   - `uid`, `email` *(private)*, `username` (lowercase), `displayName`, `photoUrl`
   - `createdAtMs`, `updatedAtMs`, `schemaVersion` (`1`)
   - **Progress / Restore Fields (mirrors `ReadingPreferences`):**
     `journeyLevel`, `completedCampaignLevels` (compact list/range-encoded or array), `pureReadCampaignLevels`, `campaignLevelAttempts` (map — consider storing as compact JSON string or chunked subcollection if >5,000 entries to stay well under Firestore's 1 MiB doc limit!), `unlockedCampaignBatches`, `coins`, `diamonds`, `lastDailyCoinsClaimMs`, `checkInStreakDay`, `pureReadCount`, `streakDays`, `lastPlayedEpochDay`, `totalSolved`, `dailySolvedDate`, `dailyStreak`, `dailyBestAccuracyPct`, `dailyBestSeconds`, `weeklyDiamondConversionsUsed`, `diamondConversionWeekKey`
   - `lastDeviceId` (optional), `dailyFreeDuelRewardsDate`, `dailyFreeDuelRewardsCount`
   - **1 MiB Doc Limit Guard:** Since a user can eventually clear up to `10,000` levels, encode `completedCampaignLevels` & `pureReadCampaignLevels` as **compressed Base64 bitsets** (only `~1.7 KB` for all 10,000 levels!) instead of huge integer arrays!

2. **`/usernames/{normalizedUsername}`** *(public lookup for signed-in users)*
   - `uid`, `username`, `displayName`, `createdAtMs`
   - Claimed via **Firestore Transaction** (read doc → if absent, create `/usernames/{name}` AND update `/users/{uid}.username` atomically).

3. **`/invites/{inviteId}`**
   - `roomId`, `fromUid`, `fromUsername`, `toUid`, `toUsername`, `mode` (`"PVP_1V1"` | `"TVT_2V2"`), `targetWordCount`, `difficultyLevel`, `stakeCoins` (`0` for 1v1, `50/100/200` for TvT), `teamSlot` (`"A"` | `"B"`), `status` (`"PENDING"` | `"ACCEPTED"` | `"DECLINED"` | `"EXPIRED"` | `"CANCELLED"`), `createdAtMs`, `expiresAtMs`.

4. **`/rooms/{roomId}`**
   - `roomCode` (6-char uppercase), `hostUid`, `mode` (`"PVP_1V1"` | `"TVT_2V2"`), `status` (`"LOBBY"` | `"LOADING"` | `"COUNTDOWN"` | `"IN_PROGRESS"` | `"COMPLETED"` | `"CANCELLED"`), `stakeCoins` (`0` for 1v1), `rakePercent` (`0` for `50c`, `5` for `100c–200c`), `memberUids` (`List<String>`), `teamA` (`List<String>`), `teamB` (`List<String>`), `passage` (`MultiplayerPassageSpec`), `passageHash`, `createdAtMs`, `startsAtMs`, `endsAtMs` (generous max duration scaled by word count), `winnerTeam` (`"A"` | `"B"` | `"DRAW"` | `null`), `settledAtMs`.

5. **`/rooms/{roomId}/players/{uid}`**
   - `uid`, `username`, `displayName`, `team` (`"A"` | `"B"`), `ready`, `passageHashVerified`, `foundCount`, `totalWords`, `score`, `accuracyPct`, `hintsUsed`, `elapsedSeconds`, `finished`, `finishedAtMs`, `lastHeartbeatMs`, `disconnected`, `forfeited`, `stakeLocked`, `stakeSettled`.

6. **`/stakeLedger/{txId}`** *(deterministic ID: `"${roomId}_${uid}_lock"` / `"${roomId}_${uid}_payout"`)*
   - Prevents double deductions or double payouts on retry/reinstall/network flicker.

### D. Offline-First Cloud Merge Strategy ("Level 700 Restore")
- On sign-in:
  - **Fresh install (local `totalSolved == 0 && coins <= WELCOME_COINS`):** Cloud **wins completely** — overwrite local DataStore from `/users/{uid}` → instant Level 700 restore!
  - **Both local and cloud have progress:** Union-merge sets (`completedCampaignLevels`, `pureReadCampaignLevels`), `max` for monotonic counters (`journeyLevel`, `unlockedCampaignBatches`, `totalSolved`, `pureReadCount`), keep newer timestamp for mutable balances/streaks (with a **clear conflict prompt** if both devices played substantially offline — avoid silently wiping Coins!).
- On campaign level / Hunt solve offline: save immediately to DataStore + mark `cloudSyncDirty = true`; auto-push on reconnect / app foreground / Online tab open.

### E. Security & Anti-Cheat Notes (`firestore.rules`)
- Default deny all.
- Require `request.auth != null` on all reads/writes.
- `/usernames/{name}`: `allow read: if request.auth != null;` `allow create: if request.auth != null && request.resource.data.uid == request.auth.uid && !exists(...)` (no overwrite/delete by another user; enforce regex `^[a-z0-9_]{3,20}$`).
- `/users/{uid}`: `allow read, write: if request.auth != null && request.auth.uid == uid;` (never allow one user to read/modify another user's private balance).
- `/invites/{inviteId}`: readable by `fromUid` or `toUid`; create only if `fromUid == request.auth.uid`; update status only by participants (`toUid` can accept/decline, `fromUid` can cancel).
- `/rooms/{roomId}` & `/players/{uid}`: readable/writable only by `request.auth.uid in room.memberUids` (plus invite acceptance join path); each player may ONLY update their own `/players/{uid}` telemetry doc.
- **Honest Client-Side Stake Risk Note:** Without server-side Cloud Functions, a modified client could theoretically tamper with its own reported score/Coins balance. For v1 on Firebase Spark/standard Firestore rules:
  1. Keep TvT stakes **modest & capped** (max `200c` per match, daily stake volume cap).
  2. Use idempotent `/stakeLedger` + `stakeLocked` checks inside Firestore transactions.
  3. Revisit server-authoritative Cloud Functions settlement if/when scaling to public high-stakes or Ranked play.

### F. Edge Cases Checklist
- **Mid-match disconnect / phone call:** `lastHeartbeatMs` updated every `10s`; if absent `>25s`, mark opponent UI `"Reconnecting…"`. Grace window **`90s`** before auto-forfeit (in 1v1 free duel, remaining player wins by forfeit if opponent never returns; in 2v2 stake, team continues with remaining member's live score + forfeit handling clearly shown).
- **CDN pack fetch failure for 1 player:** Stay in `LOADING` state with Retry button and Cancel Room (auto-refund locked stake in TvT!). Never start the timer until every player verifies `passageHash`.
- **Host leaves lobby before start:** Cancel room (refund any locks) or promote next player.
- **Username change / duplicate race:** Handle transaction collision cleanly with inline error `"@username already taken"`.
- **Existing app users upgrading:** Local DataStore ignores removed gadget/shard/ticket keys without wiping `coins`, `diamonds`, or campaign progress.
- **Doc size limit:** Bitset encoding for `completedCampaignLevels` & `pureReadCampaignLevels` keeps user doc tiny even at Level 10,000.

---

## 5. Step-by-Step Execution Checklist

- [x] **Step 1 — Remove Gadgets, Upgrade Shards & Knockout Tickets (Pure Economy Cleanup)**
  - Move `isoWeekKey(nowMs: Long)` (if keeping the `1,000c → 1 💎/week` Shop cap) into `HuntCoinEconomy` in `GameModels.kt`.
  - Delete `app/src/main/java/com/example/domain/model/MultiplayerEconomyModels.kt`.
  - Delete `app/src/main/java/com/example/ui/components/ShopVaultSections.kt`.
  - Clean references in `GameModels.kt`, `PreferencesRepository.kt`, `LexiHuntViewModel.kt`, `GameScreen.kt` (`VictoryDialog`), `ShopScreen.kt`, and `res/values/strings.xml`.
  - Replace gadget unit test in `PuzzleEngineTest.kt` (~line `2474`) with clean pure-economy & weekly-cap tests.
  - Update `discussion.md` to match the locked decisions in Section 1.
  - Verify `compile_applet` + pure JVM unit tests pass.

- [x] **Step 2 — Add `2k–30k` Multiplayer Spec (Preserve Existing Levels Curve)**
  - Add `MultiplayerSpec` (`MIN_WORDS = 2_000`, `MAX_WORDS = 30_000`, presets, stake tiers `listOf(50, 100, 200)` for TvT, `0` for PvP 1v1, `MAX_REWARDED_FREE_DUELS_PER_DAY = 5`).
  - Confirm `LevelSpec.MAX_PASSAGE_WORDS` (`20_000`) and `offlineCampaignWordCount(1..10_000)` remain untouched.
  - Confirm `TextCleaner.cleanLevelPassage(raw, maxWords = 30_000)` accepts `30_000` cleanly and add a pure JVM test checking `30,000`-word trimming.

- [x] **Step 2B — Upgrade `Hunt` Tab: Hidden Adaptive Tier (`0..11`), Performance Coins & `Saved Games`**
  - Replace the raw `LV 0–10` slider with compact 3-pill mood selector (**`Relax`** / **`Auto`** default / **`Intense`**).
  - Track per-topic state (`currentTier` clamped `0..11`, `playCount`, small `recentArticleIds` anti-repeat queue) with `O(1)` memory & bounded max length forever (`tier 11` freezes difficulty, serves fresh seeded passages every run). Hide raw tier numbers from UI (show subtle Bronze/Silver/Gold tint/badge instead).
  - Apply adaptive tier rules on run completion / intentional Give Up *(never on OS kill or phone call)*: `≥95%` & `0` assists → `+2`, `≥85%` → `+1`, `55–84%` → same, `<50%` or Give Up → `-1` (clamped `0..11`).
  - Switch `Hunt` payout to **performance-based Coins** scaled by hidden `tier`, accuracy, and assist discipline; enforce **`3` free miss-tap slips**, then `-D` Coins per wrong tap from tap 4 (`D < E` strictly, floor `0`). Keep `Custom Pasted Text` at `0c`.
  - Add mid-run **Exit Confirmation Dialog** in `Hunt`: **`Save & Exit`** | **`Discard & Exit`** | **`Keep Playing`**.
  - Persist up to `5` saved `Hunt` checkpoints in Room/local file cache (do NOT bloat DataStore) and render a **`Saved Games`** section at the bottom of `HuntTabContent` with **`Resume`** & **`Delete`** actions (plus cloud-sync topic `tier` map in Step 5).
  - Add pure JVM unit tests for adaptive tier transitions, `3` free slips + `D < E` floor `0`, and `Saved Games` cap (`5`).

- [x] **Step 2C — Upgrade `Levels` Tab: `5★` Rating, `400★` Batch Gate, `100w → 1,000w` Curve & Mastery `💎`**
  - Add pure-math `LevelStarRating` helper (no timer penalty in `Levels`):
    - Start `5★`, floor `1★`; Accuracy (`≥85%`: `0`, `70–84%`: `-1`, `<70%`: `-2`); `Highlighter`/`Clue Helper` (`0–1`: `0`, `2`: `-1`, `3+`: `-2`); `Revealer` used → cap `2★`.
  - Add **over-performance Diamond bonus** (for Multiplayer):
    - `0` assists + `≥95%` accuracy → **`5★` + `+1 💎`** (`< 10,000w`)
    - `0` assists + (`100%` accuracy OR `≥95%` on `≥ 10,000w`) → **`5★` + `+2 💎`**
    - **First-time only per level:** Track `masteryDiamondLevels` (store locally + compact Base64 bitset in Firestore Step 5) to prevent Level-1 Diamond farming.
  - Scale `Highlighter` highlight window smoothly by campaign batch: **`Batch 1 = 100w` → `Batch 100 = 1,000w`** (keep `Clue Helper` & `Revealer` constant across batches; `max 1 Revealer/level`).
  - Gate next 100-level batch unlock at **`400★`** (out of `500★` max, non-buyable; show clear Star progress + `"Replay to improve ★"` hint on Levels cards).
  - Sync per-level best Stars (`0..5`, compact encoded string/map) and `masteryDiamondLevels` bitset inside Step 5 cloud restore.
  - Add pure JVM unit tests for `LevelStarRating`, `400★` gate math, `100w → 1,000w` Highlighter curve, and first-time-only `+1/+2 💎` payouts.

- [x] **Step 3 — Implement Tie-Free Levels-Style Scoring Engine**
  - Create `app/src/main/java/com/example/domain/engine/MultiplayerScoring.kt` with:
    - `calculatePlayerPoints(targetWordCount, difficultyLevel, foundWords, totalTargetWords, accuracyPct, hintsUsed)`
    - `compareResults(a, b)` (total order: points → accuracy → hints → elapsed time)
    - `resolveTeamOutcome(teamA, teamB)` (summed points + tie-break + `DRAW`)
    - `freeDuelWinnerCoins(targetWordCount, rewardedTodayCount)` (with daily cap)
  - Create `app/src/test/java/com/example/MultiplayerScoringTest.kt` covering `99%` vs `91%` accuracy (no tie!), hint penalties, speed tie-breaker, partial disconnect scoring, 2v2 team sum, and daily free-duel coin cap.

- [x] **Step 4 — Provision Firebase Auth + Firestore & Security Rules** *(Provisioned project ID: `gen-lang-client-0530616075`; DB ID: `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`)*
  - Read skills `firebase-integration-android-rpc` and `firebase-firestore-android` completely first.
  - Run Firebase provisioning flow with **user UI confirmation** (`firestore` product; NO `ai_logic` needed unless asked).
  - Uncomment `firebase-bom`, `firebase-firestore`, `firebase-auth`, `androidx.credentials`, `androidx.credentials.play.services`, and `googleid` in `app/build.gradle.kts` (keep all existing signingConfigs intact!).
  - Author `firebase-blueprint.json`, `firestore.rules`, single-database `firebase.json`, and `firestore.test.js`; verify `7/7` JS emulator tests pass on port `8085` and deploy via `rpc_action` (`DeployRules`).
  - Verify `compile_applet` succeeds.

- [x] **Step 5 — Google Sign-In, Unique `@username` & Level 700 Cloud Sync / Restore**
  - Implement `AuthRepository` (Google Sign-In via Jetpack `CredentialManager` `GetSignInWithGoogleOption`, Sign-Out, reactive auth state).
  - Implement `LevelBitsetCodec` (compact Base64 bitset encode/decode for levels `1..10,000` + unit tests!).
  - Implement `CloudSyncRepository` (`/users/{uid}` read/write, offline-first dirty flag, reinstall restore, safe union/max merge, atomic `@username` transaction claim in `/usernames/{name}`).
  - Wire automatic background sync when online (app start, after level/hunt solve when signed in, and manual `"Sync Now"` button).
  - Unit-test bitset codec & merge logic (fresh install restore vs offline conflict merge).

- [x] **Step 6 — Update 3-Tab Dock (`Hunt` / `Levels` / `Online`) & Preserve Daily Edition**
  - Move `DailyTabContent` entry card cleanly into `HuntTabContent` (keep Daily Edition fully playable, streak visible, zero feature loss!).
  - Replace dock tab index `2` (`Daily`) with **`Online`** (`nav_tab_online`, ClayRed accent or cohesive accent) in `HomeScreen.kt`.
  - Remove obsolete roadmap card (`HomeScreen.kt` lines `946–962`).
  - Build `OnlineTabContent` / `OnlineScreen.kt` showing:
    - If signed out: clean Claymorphism Sign-In card explaining *"Restore Level 700+ progress, claim your `@username`, and duel friends"* + Sign in with Google button.
    - If signed in without username: `@username` picker with real-time validation & claim button.
    - If ready: Player profile/sync status card (`Synced ✓` + `Sync Now`), **Pending Invites** section, **Create 1v1 Free Duel**, **Create 2v2 Coin-Stake TvT**, **Join by Room Code** (handy fallback), **Search Friend by `@username`**, and **Recent Matches** list.
  - Keep News Desk untouched inside `Hunt`.

- [x] **Step 7 — Synchronized `2k–30k` CDN Passage Loader & Hash Verification**
  - Create `app/src/main/java/com/example/domain/engine/MultiplayerPassageBuilder.kt` (deterministic concatenation of CDN pack articles/levels using `seed` until `targetWordCount` in `2_000..30_000`, SHA-256 `passageHash` calculation, deterministic shared `MultiplayerClueSpec` generation via existing `PuzzleGenerator`).
  - Add helper in `CdnPackManager.kt` to fetch a specific `packId` + `segmentIds` deterministically (cache-first, network fallback, clear error message on failure).
  - Add pure JVM unit tests proving two calls with the same `(segments, targetWordCount, difficulty, seed)` produce **100% identical text, `passageHash`, and clue list** (including a `30,000`-word test case!).

- [x] **Step 8 — Live `1v1` Free Friend Duel (`PvP`) End-to-End**
  - Implement `MultiplayerRepository` (search `@username`, send/accept/decline/cancel invites, create/join room, ready/hash check, live snapshot listeners, heartbeat + `90s` reconnect grace, finish & settle).
  - Build `MultiplayerLobbyScreen.kt` (mode badge, `2k–30k` length selector, `LV 0–10` difficulty, CDN topic/pack picker, invite slot by `@username`, CDN download progress per player, Ready indicator, synchronized `3-2-1` countdown).
  - Build live race overlay inside `GameScreen.kt` (compact opponent live progress bar e.g. `Opponent: 5/12 · 420 pts`, `"Reconnecting…"` indicator if opponent drops, zero screen disruption).
  - Build `MultiplayerResultScreen.kt` (winner banner, side-by-side points breakdown: base / accuracy / hints / time, tie-breaker reason, free duel bonus Coins, Rematch / Back to Online).
  - Add `BackHandler` + leave-match confirmation dialog + `testTag`s on all interactive controls.

- [x] **Step 9 — Live `2v2` Coin-Stake `TvT` Mode**
  - Extend `MultiplayerLobbyScreen.kt` for `Team A (2)` vs `Team B (2)` slots, host invite up to 3 friends by `@username` (plus Team swap in lobby), and **Stake selector (`50c` / `100c` / `200c`)** with clear pot & rake breakdown.
  - Enforce balance check before Ready; lock stake atomically via Firestore transaction + idempotent `/stakeLedger/{roomId}_{uid}_lock` when countdown locks (auto-refund if room cancels during `LOADING`).
  - Live `GameScreen.kt` overlay shows Teammate score + Enemy Team combined score (`Team A 1,240 vs Team B 1,180`).
  - Settle pot idempotently on match completion (`DRAW` = full refund; winning team splits net pot; handle disconnects/forfeits cleanly; optional `20%` close-loss effort refund for `≥90%` accuracy losers if desired).

- [x] **Step 10 — Full Verification & Release Readiness Notes**
  - Verify `grep` returns 0 leftover references to `GadgetCatalog`, `upgradeShards`, `knockoutTicket`, `ShopVaultSections`, `MultiplayerEconomyModels`.
  - Verify `compile_applet` succeeds cleanly.
  - Run pure JVM tests:
    `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest" --tests "com.example.MultiplayerScoringTest"` (+ bitset/passage tests).
  - Remind user to test manually on **2 physical phones** with 2 Google accounts:
    1. Reinstall test: Clear app data → Sign in → confirm Levels, Coins, Diamonds & `@username` restore.
    2. `1v1` Free Duel: `@username` invite → `10k` & `30k` CDN pre-load → verify exact same clues → verify tie-free scoring & winner Coins.
    3. `2v2` Coin-Stake TvT: Stake lock → live team bars → pot payout / draw refund / cancel refund.
    4. Disconnect test: Airplane mode `30s` (reconnect works) vs `>90s` (forfeit works).
    5. Release APK reminder: Add **release keystore SHA-1 / SHA-256** in Firebase Console before distributing signed release builds.

---

## 6. Verification Commands Reference

```bash
# Pure JVM unit tests (NEVER run ExampleRobolectricTest in offline sandbox)
./gradlew :app:testDebugUnitTest \
  --tests "com.example.PuzzleEngineTest" \
  --tests "com.example.CdnPackManagerTest" \
  --tests "com.example.ExampleUnitTest" \
  --tests "com.example.MultiplayerScoringTest"

# Check leftover gadget references after Step 1
grep -rnIE "GadgetCatalog|CollectibleGadget|upgradeShards|knockoutTicket|gadgetCharges|ShopVaultSections|MultiplayerEconomyModels" app/src/ --include="*.kt" --include="*.xml"
```

---

## Progress Log
- **2026-12-21:** Created detailed `plan.md` locking user decisions: remove all 15 gadgets/shards/tickets, `2k–30k` multiplayer word range, `1v1` Free Duel + `2v2` Coin-Stake TvT, Google Sign-In (Credential Manager) + Firestore for reinstall restore (`Level 700`) and `@username` invite rooms, synchronized CDN passages & identical clues, tie-free Levels-style scoring, and keeping Daily News Desk untouched.
- **2026-12-21 (Step 1):** Removed all gadgets, Upgrade Shards, Knockout Tickets/pieces, economy stage banner, fair-play rules card, and seasonal vault (`MultiplayerEconomyModels.kt` and `ShopVaultSections.kt` deleted). Moved `MAX_WEEKLY_DIAMOND_CONVERSIONS` and `isoWeekKey()` into `HuntCoinEconomy`. Cleaned `GameModels.kt`, `PreferencesRepository.kt` (ignoring legacy DataStore keys), `LexiHuntViewModel.kt`, `GameScreen.kt`, `ShopScreen.kt`, `strings.xml`, `PuzzleEngineTest.kt`, and `discussion.md`. Next: **Step 2**.
- **2026-12-22 (`Hunt` Spec Update):** Locked `Hunt` tab design in `discussion.md` & `plan.md` (**Step 2B**): hidden adaptive `tier (0..11)` + `Relax / Auto / Intense` pills (no raw slider), `O(1)` capped parsing with `recentArticleIds` anti-repeat, performance-based Coins with `3` free miss-tap slips (`D < E`, floor `0`), and mid-run **`Save & Exit` → `Saved Games`** section at bottom of `Hunt` (max `5` local checkpoints). Also recorded confirmed `+100c` Daily 3-Tab Circuit & Day-1 full unlock. Next: **Step 2**.
- **2026-12-22 (`Levels` Spec Update):** Locked `Levels` tab rules in `discussion.md` & `plan.md` (**Step 2C**): **`400★`** non-buyable batch unlock gate, **`100w → 1,000w`** Highlighter curve (Batches `1 → 100`), relaxed **`5★`** rating (`≥85%` + `0–1` assist = `5★`; `Revealer` caps at `2★`; no timer), and **first-time-only `+1 / +2 💎`** over-performance bonus for Multiplayer (`0` assists + `≥95%` / `100%` or long `≥10k`). Next: **Step 2**.
- **2026-12-22 (Step 2):** Added `MultiplayerSpec` in `GameModels.kt` (`MIN_WORDS = 2_000`, `MAX_WORDS = 30_000`, presets `2k/5k/10k/15k/20k/30k`, `LV 0–10` bounds, `0c` 1v1 stake, `50/100/200c` TvT stakes + rake helper, `MAX_REWARDED_FREE_DUELS_PER_DAY = 5`, invite expiry & reconnect grace). Confirmed `LevelSpec.MAX_PASSAGE_WORDS = 20_000` and `offlineCampaignWordCount(1..10_000)` remain untouched. Added pure JVM tests for `MultiplayerSpec` and `30,000`-word `TextCleaner.cleanLevelPassage` trimming. Next: **Step 2B**.
- **2026-12-22 (Step 2B & Step 2C):** Implemented `HuntAdaptiveEngine` (`Relax / Auto / Intense` mood pills, hidden per-topic tier `0..11` with `BRONZE/SILVER/GOLD` badge tint, performance-based Coins with `3` free miss-tap slips & `D < E` floor `0`, `0c` custom text, `Save & Exit / Discard & Exit / Keep Playing` dialog, atomic `SavedHuntStore` capped at `5` local checkpoints + `Saved Games` section). Implemented `LevelStarRating` (pure-math `5★` rating, `max 1 Revealer/level` capped at `2★`, first-time-only `+1/+2 💎` over-performance bonus tracked in `masteryDiamondLevels`, `100w → 1,000w` Highlighter campaign-batch curve, non-buyable `400★` batch unlock gate across `NativeLevelsGrid`, `ShopScreen`, `VictoryDialog`, and `strings.xml`). Added pure JVM unit tests in `HuntAndLevelsStep2Test.kt`. Next: **Step 3** (`MultiplayerScoring.kt`).
- **2026-12-22 (Step 3):** Created `MultiplayerScoring.kt` (smooth tie-free `2k–30k` scoring, deterministic `points → accuracy → hints → speed` tie-breakers, 2v2 team sum & `DRAW`, free-duel winner Coins capped at `5/day`, and TvT pot/rake/refund calculation) and verified with `MultiplayerScoringTest.kt`. Noted user's requested Firebase project name (`TheWordHunt Project`) for Step 4. Next: **Step 4**.
- **2026-12-22 (Step 4):** Provisioned Firebase Firestore + Google Sign-In Auth via `ProvisionFirebase` (`project_id`: `gen-lang-client-0530616075`, named DB: `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`, SHA-1 `certificate_hash` verified in `app/google-services.json`). Uncommented Firebase BoM, Firestore, Auth, Credential Manager & GoogleId deps in `app/build.gradle.kts` (keeping all `signingConfigs` intact). Created `firebase-blueprint.json`, `firestore.rules`, single-database `firebase.json` (port `8085`), `*-debug.log` in `.gitignore`, and `firestore.test.js` (`7/7` emulator tests passed with zero CEL 1000-expression errors). Deployed rules via `DeployRules` and verified `compile_applet`. Next: **Step 5**.
- **2026-12-22 (Step 5):** Added `FirestoreErrorHandler` + `FirestoreDatabaseProvider` (named DB ID), `AuthRepository` (Jetpack Credential Manager Google Sign-In with `GetSignInWithGoogleOption` / `GetGoogleIdOption`, `Context?.findActivity()`, `NonCancellable` sign-out), pure-JVM `LevelBitsetCodec` (Base64 bitsets + 4-bit star packing for 10,000 levels), pure-JVM `CloudSyncMerger` (Level 700 fresh-install restore, union/max merge, offline conflict detection), `CloudSyncRepository` (`/users/{uid}` + atomic `@username` transaction in `/usernames/{name}`), `CloudSyncUiState`, DataStore dirty flags & snapshot restore in `PreferencesRepository`, and auto-sync + non-blocking silent sign-in in `LexiHuntViewModel` / `LexiHuntApp`. Verified `compile_applet` and all 6 pure JVM test suites (`CloudSyncAndBitsetTest` included) passed. Next: **Step 6**.
- **2026-12-22 (Step 6):** Updated the 3-tab dock to **`Hunt` / `Levels` / `Online`** (`nav_tab_online`), moved the full **Daily Edition** card + 3 stat tiles (`DAILY STREAK`, `SOLVED TOTAL`, `CLEARED`) cleanly into `HuntTabContent` while keeping Daily News untouched, and removed the obsolete roadmap placeholder card. Created `OnlineScreen.kt` with Claymorphism styling featuring Google Sign-In (restoring all progress across reinstalls/devices), sync status + `Sync Now` + `Sign Out`, conflict resolution (`This Device` vs `Use Cloud`), real-time `@username` picker/editor, live Firestore `/usernames` prefix friend search (`searchUsernames`, limit `<= 20`), and honest non-interactive `"Coming Next"` previews for `1v1 Free Duel` and `2v2 Coin-Stake TvT`. Verified `compile_applet`, auth-safety grep, and all 6 pure JVM test suites passed. Next: **Step 7**.
- **2026-12-22 (Step 7):** Created pure-Kotlin `MultiplayerPassageBuilder.kt` (`MultiplayerSourceType`, `MultiplayerClueSpec`, Firestore-ready `MultiplayerPassageSpec`, `PassageSegmentInput`, `BuiltMultiplayerPassage`, deterministic canonical-sort + seeded segment selection, `2k–30k` passage cleaning, LF-normalized SHA-256 `passageHash` verification, and locked `sharedClues` override). Extended `CdnPackManager.kt` with `loadMultiplayerSegments`, `hostPrepareMultiplayerPassage`, and `loadAndBuildMultiplayerPassage` (cache-first with network fallback and clear error messages for `TOPIC_PACK`, `NEWS_PACK`, and `LEVEL_BATCH`). Added `MultiplayerPassageBuilderTest.kt` covering determinism, `30,000`-word build & hash match, line-ending normalization, hash mismatch rejection, Firestore map round-trip, and `CdnPackManager` cache/missing-segment behavior. Next: **Step 8**.
- **2026-12-22 (Step 8):** Built live `1v1` Free Friend Duel (`PvP`) end-to-end: `MultiplayerModels.kt`, `MultiplayerRepository.kt` (matching `firestore.rules` 1:1 with `FieldValue.serverTimestamp()`, atomic invite-accept transaction, 6-char room code lookup, live snapshots, `10s` heartbeat / `90s` grace), `MultiplayerCoordinator.kt` (CDN passage pre-load + SHA-256 hash verification, synchronized `3-2-1` countdown barrier, live race HUD, anti-farm daily bonus cap via `PreferencesRepository.recordFreeDuelReward`), `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`, compact opponent progress + `"Reconnecting…"` overlay & forfeit dialog in `GameScreen.kt`, and real Create / Join by Code / Pending Invites / Invite buttons in `OnlineScreen.kt` (`2v2` TvT kept clearly marked `"Coming Next"`). Verified safety grep, `compile_applet`, and all 7 pure JVM unit test suites passed (`BUILD SUCCESSFUL`). Next: **Step 9**.
- **2026-12-22 (Step 9):** Built live `2v2` Coin-Stake `TvT` mode end-to-end: extended `MultiplayerModels.kt`, `PreferencesRepository.kt` (`creditCoins`), `MultiplayerRepository.kt` (`createTvTRoom`, 4-player `acceptInvite` updating all existing `memberUids`, host `swapPlayerTeam`, idempotent `/stakeLedger` transaction helpers), `MultiplayerCoordinator.kt` (balance gate, atomic `LOCK` / `REFUND` / `PAYOUT`, 2v2 countdown barrier, team forfeit/reconnect handling, `evaluateAndSettleTvT`), `LexiHuntViewModel.kt`, `MultiplayerLobbyScreen.kt` (Team A/B 2-player slots, host team-swap button, Team A/B invite slot selector, stake/pot/rake breakdown, `Locked ✓` badges, refund leave dialog), `GameScreen.kt` (`Team A X · Team B Y` + teammate status + reconnect badge + 2v2 forfeit dialog), `MultiplayerResultScreen.kt` (net coin delta pill, pot/rake summary, Team A vs Team B cards & 4-player groups), and `OnlineScreen.kt` (replaced `"Coming Next"` preview with live `50c / 100c / 200c` `LiveTvTCard` & stake/team labels on pending invites). Verified auth/safety grep (only `FirestoreErrorHandler.kt:26`), `compile_applet` succeeded, and all 7 pure JVM unit test suites passed (`BUILD SUCCESSFUL in 18s`). Next: **Step 10**.
- **2026-12-23 (Step 9 Bug Fixes):** Restored standard `R.string.default_web_client_id` lookup in `AuthRepository.kt` with `app/google-services.json` present (`gen-lang-client-0530616075`). Fixed Step 9 edge cases in `MultiplayerCoordinator.kt`, `MultiplayerRepository.kt` (`markPlayerStakeSettled`), `MultiplayerResultScreen.kt`, and `OnlineScreen.kt`: local `spendCoins()` before Firestore `LOCK` (with rollback on failure/duplicate), restart-safe refund/lock checks from Firestore `stakeLocked`/`stakeSettled` (+ `settlingStakeRoomIds` in-flight guard & refund check in `handlePlayersUpdate`), host stake locked *after* CDN passage build, disconnect auto-settle race/retry + stale `currentRoom` fix, losing-team `stakeSettled = true`, clean draw refund copy, and shared multiplayer error banner above both `1v1` and `2v2` cards. Verified auth-safety grep (0 matches), `compile_applet` succeeded, and all 7 pure JVM unit test suites passed (`BUILD SUCCESSFUL in 51s`). Next: **Step 10**.
- **2026-12-23 (Step 10 Complete — Full Verification & Release Readiness Notes):**
  - Leftover-reference `grep` returned **0 matches** for `GadgetCatalog|CollectibleGadget|upgradeShards|knockoutTicket|gadgetCharges|ShopVaultSections|MultiplayerEconomyModels` across `app/src/`; confirmed deleted files `MultiplayerEconomyModels.kt` and `ShopVaultSections.kt` do not exist.
  - Safety `grep` returned **0 matches** for `signInAnonymously`, `TODO(`, `FIXME`, and hardcoded `cdn.jsdelivr.net` / `raw.githubusercontent.com` URLs in `app/src/main/`.
  - Noted `app/google-services.json` is absent in this pulled workspace snapshot (no new Firebase project created; existing `firebase_applet_config.xml` DB ID `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef` & `firebase.json` preserved untouched). Updated `AuthRepository.kt` to look up `default_web_client_id` via `resources.getIdentifier(...)` so compilation & JVM tests succeed whether or not `app/google-services.json` is present while keeping Google Sign-In behavior identical when present.
  - Verified `compile_applet` succeeded and all **7** pure JVM unit test suites passed (**93/93** tests, 0 failures, 0 skipped): `CdnPackManagerTest` (14), `CloudSyncAndBitsetTest` (6), `ExampleUnitTest` (1), `HuntAndLevelsStep2Test` (7), `MultiplayerPassageBuilderTest` (6), `MultiplayerScoringTest` (6), `PuzzleEngineTest` (53).
  - Remaining manual release-readiness checks on **2 physical phones** (2 Google accounts): (1) ensure existing `app/google-services.json` (project `gen-lang-client-0530616075`) is included for Sign-In builds, (2) Reinstall/restore test, (3) `1v1` Free Duel (`10k` & `30k` CDN pre-load + identical clues + bonus Coins), (4) `2v2` Coin-Stake TvT (lock/payout/draw/cancel refunds), (5) Airplane mode `30s` reconnect vs `>90s` forfeit, and (6) add **release keystore SHA-1 / SHA-256** in Firebase Console before distributing signed release APKs.

