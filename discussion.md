# The WordHunt — Pure Economy, Cloud Sync & Friend Multiplayer Design

> **Status:** Locked (Step 1 complete — gadgets, upgrade shards, knockout tickets, and seasonal vault removed).
> **Blueprint:** See `plan.md` for the step-by-step implementation checklist.

---

## 1. Locked Product Decisions

1. **Pure 2-Currency Economy (No Gadgets, Shards, or Tickets)**
   - Removed the 15-item collectible gadget vault, charge caps, overflow recycling, Upgrade Shards, Knockout Tickets/pieces, 6-week seasonal vault preview, and economy stage banners.
   - **Coins** (soft currency): earned from Levels, Hunt, Daily Edition, 7-day check-in, and anti-farm-capped 1v1 friendly win bonuses; spent on doubling-cost hints, early batch unlocks, weekly Diamond exchange, and 2v2 TvT stakes.
   - **Diamonds** (rare currency): earned from Day-7 check-in (`+1 💎`), every 25 Pure Reads (`+2 💎`), full 100-level batch clears (`+5 💎`), and weekly Shop exchange (`1,000c → 1 💎`, max `1/week`); spent on `1 💎` Exact Word Reveal.
   - **Legacy DataStore safety:** Existing gadget/shard/ticket keys on disk are simply ignored so returning players retain all Coins, Diamonds, Levels, Pure Reads, and streaks.

2. **Friend Multiplayer (`2,000`–`30,000` words, `LV 0–10`)**
   - **1v1 Friend Duel (`PvP`):** Free (`0` stake) with a small daily-capped bonus Coins reward for the winner.
   - **2v2 Team vs Team (`TvT`):** Equal Coin stake per player (`50c` / `100c` / `200c`); winning team splits the net pot (with draw refund and close-loss safeguard options).
   - **Synchronized CDN Passage & Identical Clues:** All players load the exact same CDN passage (`BuildConfig.CDN_BASE_URL`), verify `wordCount` + SHA-256 hash, receive the identical clue list, and start together on a synchronized countdown.
   - **Tie-Free Levels-Style Scoring:** Smooth formula scaling by word count, difficulty (`LV 0–10`), accuracy, and hint discipline, with completion time as the final tie-breaker.

3. **Cloud Sync & `@username` Friend Invites**
   - **Firebase Auth (Google Sign-In via Jetpack Credential Manager) + Cloud Firestore** acts as the Single Source of Truth for both reinstall restore (e.g., Level 700 scenario) and live multiplayer rooms.
   - Unique lowercase `@username` (`a-z`, `0-9`, `_`, `3–20` chars) claimed via Firestore transaction.
   - Real-time friend invites with expiration and lobby room code fallback.

4. **3-Tab Structure & Offline Rules**
   - **Hunt:** Online once to sync CDN packs (then cached locally). Keeps **Daily Edition** and **Daily News Desk** intact.
   - **Levels:** 100% offline; syncs to cloud when back online.
   - **Online:** Always online (Google Sign-In, `@username`, Invites, 1v1 Free Duel, 2v2 Coin-Stake TvT, Match History).

5. **Out of Scope (Deferred)**
   - Ranked ladder / RP / Leagues / Seasonal Pass / Knockout Cups.
   - Removing Daily News Desk.
   - Any gameplay gadgets, buffs, or sabotage mechanics.
   - Real-money Play Billing checkout.

---

## 2. Locked `Hunt` Tab Design (Adaptive Progression, Performance Coins & Saved Games)

1. **No Raw `0–10` Slider — Hidden Adaptive Tier (`0..11`) + 3 Mood Pills:**
   - Default mode is **`Auto`**: each topic stores only `currentTier (0..11)`, `playCount`, and a small `recentArticleIds` anti-repeat queue (`O(1)` memory & parsing forever; freezes at `tier 11` with bounded passage length and seeded rotation).
   - **Adaptive adjustment on completed run / intentional Give Up** *(never on accidental OS kill or phone call)*:
     - `≥ 95%` accuracy & `0` assists → **`tier + 2`** (fast-track for pro readers, capped at `11`)
     - `≥ 85%` accuracy (low/0 assists) → **`tier + 1`** (capped at `11`)
     - `55–84%` accuracy (or heavy assists) → **same `tier`**
     - `< 50%` accuracy or intentional Give Up → **`tier - 1`** (floored at `0`)
   - **Player control without breaking the climb:** Compact 3-pill selector — **`Relax`** (easy range, lower Coins), **`Auto`** (hidden `0..11` climb — default), **`Intense`** (direct `tier 8..11`, higher Coins).
   - Level numbers stay hidden from players (use subtle Bronze/Silver/Gold mastery tint/badge instead).

2. **Resume vs Replay & Mid-Run `Saved Games`:**
   - **Between runs:** Saved hidden `tier` always persists (`Resume` difficulty) and serves a **fresh passage** every new play.
   - **Mid-run Exit Dialog:** Pressing Back/Exit during a `Hunt` run asks:
     - **`Save & Exit`** → saves run snapshot locally (passage ref/body, targets, found words, wrong taps, assists used, elapsed time, `tier`) and lists it in a **`Saved Games`** section at the **bottom of the `Hunt` tab** with **`Resume`** & **`Delete`** actions (recommend Room/file-backed storage, max `5` saved runs — do not bloat DataStore).
     - **`Discard & Exit`** → does not save; next play on that topic starts fresh.
     - **`Keep Playing`** → closes dialog and stays in run.

3. **Performance-Based Coins & Guardrails:**
   - Coins scale by **hidden `tier` + accuracy + assist discipline** (not flat payout).
   - **`3` Free Miss-Tap Slips** per run; from the **`4th` wrong tap**, deduct `-D` Coins (`D < E` strictly; wallet/pot floor `0`).
   - Optional **`Hot Streak Combo` (`×1 → ×1.5 → ×2 → ×3`)** on consecutive accurate hits (resets on wrong tap after slips).
   - **`LV 0–3`:** pure warm-up (`0` free assists). **`LV 4+`:** limited free assists (`Highlighter`, `Clue Helper`, optional rare `Revealer` at top tier); extra assists via capped voluntary **Rewarded Ads**.
   - `Custom Pasted Text` stays **`0c`** (anti-farm).

---

## 3. Locked `Levels` Tab Design (`400★` Gate, `100w → 1,000w` Curve & Mastery `💎`)
1. **Batch Unlock Gate:** **`400★`** per 100-level batch (out of `500★` max — non-buyable; players replay earlier levels to improve Stars).
2. **Assist Curve Across Batches (`1..100`):**
   - **`Highlighter`:** Gradual curve from **Batch 1 = `100` words** → **Batch 100 = `1,000` words**.
   - **`Clue Helper`** & **`Revealer`** stay constant across all batches (`max 1 Revealer/level` anti-skip guardrail).
3. **Relaxed `5★` Rating Criteria (No Timer Penalty in `Levels`):**
   - Start at **`5★`**, minimum floor **`1★`**.
   - **Accuracy:** `≥ 85%` → `0` cut · `70–84%` → `-1★` · `< 70%` → `-2★`.
   - **`Highlighter` / `Clue Helper`:** `0–1` used → `0` cut *(relaxed!)* · `2` used → `-1★` · `3+` used → `-2★`.
   - **`Revealer` used:** Capped at **`2★`** (prevents skipping reading for the `400★` batch unlock).
4. **Over-Performance Bonus (`5★` + `1–2 💎` for Multiplayer):**
   - **`0` assists + `≥ 95%` accuracy** → **`5★` + `+1 💎`** *(short/mid passages `< 10,000w`)*.
   - **`0` assists + `100%` accuracy** *(or `≥ 95%` on long `≥ 10,000w` passages)* → **`5★` + `+2 💎`**.
   - **Anti-Farm Guardrail:** Award each level's over-performance `💎` bonus **first time only** (tracked per level via compact bitset alongside completed/pure bitsets in DataStore + Firestore sync) so players cannot farm infinite Diamonds on `Level 1`.
5. **Non-Spendable `Stars` in Multiplayer:** Cumulative `Stars` are never spent — used strictly for batch unlocks, lobby mastery badge (`@username · ★`), and future prestige perks.

---

## 4. Additional Locked Cross-Tab Decisions (Pending Final Polish)
- **Daily 3-Tab Circuit Bonus:** **`1 Level + 1 Hunt + 1 Online = +100c`** *(confirmed — KEEP)*.
- **Day-1 Access:** All match lengths (`2k–30k`) and `2v2` Coin-Stake rooms open from Day 1 (no Level gate).
- **Online Tab Additions (Planned):**
  - Move **Daily Edition** into `Online` as **Daily Pure Challenge** (`0` assists, big reward).
  - Expand **Check-In** to **30-Day Streak** (mixed rewards: Coins, Reveals, Clue Helpers, Diamonds + big Day-30 gift) with **capped Rewarded Ad recovery** for missed days (e.g., `2–3` days/month).
- **Remaining Open Tuning Items:** Exact `LV 4–11` free assist cap in `Hunt` (`2H/1C/1R` vs `3H/2C/1R`), exact `1→2→4→8` doubling base cost if/when spendable assist tokens are finalized, and real **AdMob Rewarded Ad** phase scheduling.

---

## 5. Parked Ideas (Phase 2 — Do NOT Build Yet)
> *Note: For the finalized, implemented **Hunt** and **Levels** tabs specs (replacing earlier Section 2–3 drafts above), always treat `plan.md` as the current source of truth.*

- **`Clue-Locked Cascade` / `Falling Prose`:** Newspaper letterpress/word-block falling puzzle inspired by `SpellTower`/`Bookworm` with live Crossword clues & shared-seed duels. Parked so core Cloud Sync, `Hunt` upgrades, `Levels`, and `Online` Multiplayer ship cleanly first.

- **`WordHunt Admin Control Panel` (Separate Private Web/PWA or Admin APK — Post-v1.0):**
  - **Strict Separation:** Build as a standalone private mobile-friendly Web App / PWA (preferred) or separate private Admin APK — **never** include admin code or secrets inside the main Play Store `WordHunt` app.
  - **CDN Control (via GitHub Actions `workflow_dispatch`):** 1-tap buttons to trigger `wordhunt-cdn-data` workflows (`topics/`, `daily_edition`, `levels/` batch sync/reorder), purge jsDelivr cache, inspect workflow run logs/status, and toggle seasonal `events/active_event.json`.
  - **Database & Rules Control:** Automated 1-click `firestore.rules` deploy via GitHub Actions (`firebase deploy --only firestore:rules` using a GitHub Actions secret — eliminates manual Console paste), plus admin-only Google Sign-In (`firestore.rules` restricted to owner UID) to inspect/manage `@usernames`, active rooms, `stakeLedger`, and future remote-config flags (maintenance mode, event toggles).
  - **Security Rule:** Never hardcode GitHub PATs or Firebase Service Account keys inside any client app/APK.

- **`Live Seasonal Events Engine` (Diwali / Christmas / Festivals — No-APK-Update Live Ops):**
  - Reusable, hidden-by-default event slots baked once into a release APK: Event Banner/Popup, theme color override, `lottie-compose` `.json` animation player, built-in particle presets (`snow`, `sparkles`, `confetti`, `petals`), and `events/*.json.gz` pack loader.
  - **Google Play Compliant (Zero DCL):** Activate and auto-end events strictly via data/assets (`wordhunt-cdn-data/events/active_event.json` with `enabled`, `startUtc`, `endUtc`, `bannerUrl`, `lottieUrl`, `packUrl`, `primaryColor`, `effect`). Validate any currency/reward bonuses via Firebase Rules / Remote Config rather than raw client JSON.

- **`Google Play Games Services (PGS) v2` (Post-Play-Store-Release):**
  - Add `play-services-games-v2` after Google Play Console registration (App ID, debug + release SHA-1, OAuth link).
  - Provides automatic silent welcome-back banner, system-level top `"Achievement Unlocked"` toast banners, Play XP, and public Play Leaderboards — running **alongside** Firebase Google Sign-In + Firestore (which remains the single source of truth for multi-device sync, Coins/Diamonds, and Multiplayer).

- **`CDN News Cleanup` (Pending Online Tab Decision):**
  - Once Online Tab `Daily Edition` source is locked, remove unused 27 `news/news_*.json.gz` + `news/daily_deep_read.json.gz` (and their `manifest.json` `newsPacks[]` entries) from `wordhunt-cdn-data`, update/disable `sync-daily-news.yml`, and trim `tools/cdn_builder/sync_news_topics.py`. Keep `news/daily_edition.json.gz` intact until `PassageRepository.kt` & `MultiplayerModels.kt` stop referencing it.

---

## 6. Completed Steps Archive (Moved from `plan.md`)

### Part I — Clay Icons, Pinned Header & Hunt Tab
- [x] **Step 1 — Claymorphism Coin & Diamond Assets + Pinned Header Update (`res/drawable/`, `TactileComponents.kt`, `HomeScreen.kt`)**
  - Generate/author reusable Claymorphism Coin & Diamond vector/drawable icons (`ic_clay_coin`, `ic_clay_diamond` — warm tactile 3D clay aesthetic matching `ClayYellow` & `ClayBlue` theme palette).
  - Update `NewspaperMasthead`: remove top-right Shop button and replace with compact **Coins & Diamonds** balance pills using the new clay icons (accessible `contentDescription`, clean layout on `360dp` screens).
  - Add a **full-width Clay Shop card/button** at the top of the **Hunt Tab** right above the `LV 0–10` slider card (`testTag("open_shop_button")`).

- [x] **Step 2 — Hunt Rules, Quota & Reward Engine (`HuntDifficultyCatalog.kt`, `HuntAdaptiveEngine.kt`, `SavedHuntStore.kt`)**
  - Add pure-Kotlin `LV 0..10` helpers:
    - `freeAssistQuotaFor(level: Int): HuntAssistQuota(hints, clueHelpers, revealers)` (`1,1,0` → `5,4,2`; later updated to `1,0,0` at `LV 0` in Option A).
    - `coinRangeFor(level: Int): Pair<Int, Int>` (`20 + 8*lv`, `60 + 24*lv`).
    - `minCustomWordsFor(level: Int): Int` (`80 + 72*lv`, `80` at `LV 0` → `800` at `LV 10`).
    - `calculateHuntReward(...)` implementing the locked `50/50` weighted formula + `-30 pts` per Ad assist + `0c` for Custom Paragraph.
  - Raise `MAX_SAVED_HUNTS` from `5` to `10` (keep `SavedHuntStore` backward-compatible with existing files).
  - Decouple Hunt payouts from the old hidden adaptive tier & mood multiplier while preserving backward-compatible snapshot deserialization.

- [x] **Step 3 — Distinct `Clue Helper` Assist & Hunt Free-Assist Tracking (`GameModels.kt`, `SavedHuntStore.kt`, `LexiHuntViewModel.kt`, `PreferencesRepository.kt`)**
  - Track `huntAssistQuota`, `freeHintsUsed`, `freeClueHelpersUsed`, `freeRevealersUsed`, `adAssistsUsed`, and `clueHelperRevealedIds` in `GameUiState` and `SavedHuntSnapshot`.
  - Implement `onUseClueHelper(...)` (progressive clue boost for an unfound target word — works cleanly across Meaningful, Lorem Ipsum, Gibberish, Custom, and Levels modes).
  - Update `GameMode.HUNT` `onUseHint(...)`, `onUseClueHelper(...)`, and `onExactReveal(...)` to consume free quota at **`0c`**, stopping cleanly at `0` remaining (with hook point for future AdMob `adAssistsUsed`).
  - Pay Hunt Coins **only on `allDone == true`** (`0c` on discard/custom paragraph).

- [x] **Step 4 — Hunt Gameplay Assist Bar & Reward Breakdown UI (`GameScreen.kt`)**
  - Show 3 assist buttons in Hunt with remaining free counts (`Hint (X)`, `Clue (Y)`, `Reveal (Z)` — `"LV 5+"` when `quota.revealers == 0`), plus disabled **`Watch Ad (Soon)`** slot when count hits `0` (no fake click payout).
  - Render `Clue Helper` boost cleanly on the active target clue card.
  - Update Hunt `VictoryDialog` with clay coin icon + transparent breakdown (`Accuracy X/50`, `Assists Y/50`, optional `Ad Penalty`, `Range Worst–Best → +Net Coins`, or `Playground · 0 Coins`).

- [x] **Step 5 — Hunt Tab Home UI & Paste Text Dynamic Validation (`HomeScreen.kt`, `PasteTextScreen.kt`, `LexiHuntApp.kt`)**
  - Replace `Relax / Auto / Intense` card with manual **`LV 0–10` slider** showing selected `LV`, live free-assist chips (`H`, `C`, `R`), and live Coin range preview (`Worst–Best`).
  - Convert the 4 Hunt mode cards (`Meaningful Words`, `Lorem Ipsum`, `Gibberish`, `Topics`) from `2×2` grid into compact **full-width stacked cards** (`>=48.dp` touch targets).
  - Keep **Saved Games** section capped at `10` (`Saved Games (N/10)`) with `Resume` / `Delete`.
  - Enforce dynamic **`minCustomWordsFor(customLevel)`** (`80w → 800w`) in both inline Your Own Paragraph card, `PasteTextScreen`, and `LexiHuntViewModel.startCustomTextPassage(...)`.

### Part II — Levels Tab Redesign & Batch 1 Geography
- [x] **Step 6 — Batch Headings Catalog & Batch 1 `Geography` Corpus (`BatchCatalog.kt`, `app/src/main/assets/levels/`)**
  - Add batch heading metadata (`Batch 1 = "Geography"`, clean extensible naming for Batches `2..100`).
  - Rebuild Batch 1 (`app/src/main/assets/levels/level_0001.txt` + `level_0002..0100.txt.gz`, `~1,000w` each) with curated, vivid **Geography** articles (islands, rivers, deserts, mountains, volcanoes, reefs, canyons, famous landscapes) — strip coordinates, IPA, and population tables so prose stays engaging and clue-friendly.
  - Document corresponding `wordhunt-cdn-data` `levels_001_100` + `manifest.json` SHA-256 sync steps for the user's CDN repo.

- [x] **Step 7 — Levels `1★–4★` / `5★+` Mastery Engine & Personal Best (`LevelStarRating.kt`, `GameModels.kt`, `PreferencesRepository.kt`, `CloudSyncRepository.kt`)**
  - Add `LevelMasteryTier` enum: `NONE`, `BASE`, `SHARP`, `CLEAN`, `PERFECT` (ordered `0..4`).
  - Update `LevelStarRating.calculate(...)` to match the locked table (`1★–4★` Stars only; `5★ Base = 20c`, `Sharp = 30c + 1💎`, `Clean = 40c + 2💎`, `Perfect = 50c + 3💎`; `Revealer` caps at `2★`; no timer penalty; `400★` batch gate kept).
  - Implement Option A payout helper: award **full new sub-tier reward** only when `newTier.ordinal > savedBestTier.ordinal` (auto-locks lower tiers if jumped straight to `Perfect`!).
  - Track per-level `bestAccuracyPct`, `bestAssistsUsed`, and `highestMasteryTier` locally (+ backward-compatible migration for existing saved levels and compact sync field in `CloudSyncRepository`).

- [x] **Step 8 — Levels Paid Assists (`20 / 40 / 60` Uncapped Doubling) (`LexiHuntViewModel.kt`, `GameScreen.kt`)**
  - In `GameMode.LEVELS`, wire independent uncapped doubling in **Coins only**:
    - `Hint`: `20 * 2^hintCount` (`20 → 40 → 80 → ...`)
    - `Clue Helper`: `40 * 2^clueHelperCount` (`40 → 80 → 160 → ...`)
    - `Revealer`: `60 * 2^revealerCount` (`60 → 120 → 240 → ...` — remove old `1 💎` cost & `max 1` limit!)
  - Show exact next Coin price directly on each assist button (with clay coin icon) and keep `Clue Helper` & `Revealer` cleanly disabled/messaged when Coins are insufficient.
  - Update Levels `VictoryDialog` to display: Stars, `5★+` sub-tier badge, clay coin/diamond rewards earned, OR `"Best Kept: X★ (Y%)"` with `0` reward on worse/equal replays.

- [x] **Step 9 — Default Levels Tab, First-Launch Level 1 & Batch Heading Display (`HomeScreen.kt`, `NativeLevelsGrid.kt`, `GameScreen.kt`, `LexiHuntApp.kt`)**
  - Keep dock order **`Hunt | Levels | Online`**, set default `initialPage = 1` (**Levels**).
  - On very first launch (`totalSolved == 0 && completedCampaignLevels.isEmpty()`), navigate straight into **Level 1** (showing the `Geography` batch heading). Guard against re-triggering on configuration change/rotation!
  - Display the Batch heading prominently in `NativeLevelsGrid` / Levels tab header, and in `GameScreen` **only when `level % 100 == 1`** (first level of any batch).

- [x] **Step 10 — Levels Back Save / Don't Save Dialog (`GameScreen.kt`, `LexiHuntApp.kt`, `LexiHuntViewModel.kt`)**
  - On explicit Back press/arrow during an unfinished `GameMode.LEVELS` run:
    - If `0` words found → exit directly to **Levels tab** without dialog.
    - If `>= 1` word found → show **Save & Exit** (primary) | **Don't Save** (discards unfinished snapshot) | **Keep Playing** dialog, returning to **Levels tab**.
  - Keep silent auto-save on OS lifecycle/background (`ON_STOP` / phone call / process death) so accidental interruptions never lose progress (suppress silent save only when user explicitly tapped **Don't Save**!).

### Part III — Verification
- [x] **Step 11 — Pure JVM Unit Tests & Build Check**
  - Hunt tests: `LV 0..10` assist quotas, `20–60` → `100–300` Coin bounds, `50/50` weighted formula, `-30 pts` Ad penalty floor, `0c` Custom Paragraph, `minCustomWordsFor(0)=80` / `(10)=800`, `MAX_SAVED_HUNTS=10` eviction, legacy snapshot compat.
  - Levels tests: `1★–4★` Stars-only rules, `Revealer` `2★` cap, `5★ Base/Sharp/Clean/Perfect` Option A (direct `Perfect` → `50c + 3💎` & lower tiers locked; `Base → Sharp` → `30c + 1💎`), PB worse/equal replay kept with `0` reward, `20/40/60` independent uncapped doubling math, `level % 100 == 1` batch heading flag, Batch 1 Geography asset validation (`100` files, `>= 900w` Level 1).
  - Run `compile_applet` + all pure JVM unit test suites (no Robolectric offline).

### Part IV — Animations & Reward FX Engine (Phase 1)
> **Scope Locked:** Pure Jetpack Compose `Canvas` + `Animatable` / `graphicsLayer` (zero extra heavy libraries, R8-safe, 0% CPU when idle, respects system `ANIMATOR_DURATION_SCALE`).  
> **Deferred:** Sound effects (SFX) & Haptics tuning (will be discussed/configured later).  
> **Future-Ready Hooks:** Controller supports reusable event triggers (`BurstConfetti`, `FlyCurrency`, `ClaimShowcase`, `BadgeUnlock`) so future Events, Gadgets, Daily Claims, and Milestones plug in with a single call.

- [x] **Step 12 — Centralized `RewardFxHost` & `RewardFxController` (`ui/components/RewardFx.kt`, `MainActivity.kt` / `LexiHuntApp.kt`)**
  - Create a lightweight, state-free-when-idle `RewardFxController` (via `CompositionLocalProvider`) and root `RewardFxHost` overlay above `Scaffold`.
  - Pre-allocate particle/coin data structures and keep animation ticking strictly in the `drawScope` / `graphicsLayer` phase (zero per-frame recomposition).
  - Define typed `RewardFxEvent` sealed hierarchy covering Phase 1 (`BurstConfetti`, `FlyCurrency`) plus ready hooks for future Phase 2 (`ClaimShowcase`, `BadgeUnlock`, `SpendTick`).
  - Automatically bypass/fast-forward animations when Android system animation scale is `0f` (accessibility safe).

- [x] **Step 13 — Snappy Clay Tile Splash Animation (`~1.18s`) (`ClaySplashOverlay.kt`)**
  - Keep the user's exact concept (**blue rounded clay box + letter tiles flying in from multiple directions + magnifying glass landing last**) compressed into a punchy, ultra-fast **`~1.18s` choreography**.

- [x] **Step 14 — Victory Confetti Burst & Sequential Star Pop (`GameScreen.kt`, `RewardFx.kt`)**
  - Trigger `BurstConfetti` on `VictoryDialog` appear across **Levels**, **Hunt**, and **Daily** modes using the warm Clay palette (`ClayBlue`, `ClayYellow`, `ClayGreen`, coral accent).
  - Scale intensity meaningfully (normal burst / golden double-burst for `5★ Perfect` or `Batch Unlock` / subtle puff for `Best Kept` & Custom Playground).
  - Animate `VictoryDialog` trophy with elastic pop-in and **sequential star pops** (`1★ → 2★ → ... → 5★`), plus mastery badge spring reveal.

- [x] **Step 15 — Coins & Diamonds Fly-to-HUD + Balance Count-Up (`TactileComponents.kt`, `BatchLevelsScreen.kt`, `GameScreen.kt`, `LexiHuntApp.kt`)**
  - Register live HUD anchor coordinates for Coins & Diamonds pills inside `NewspaperMasthead` (and `BatchLevelsScreen` header).
  - Spawn `5–8` curved bezier flying **`ic_clay_coin` / `ic_clay_diamond`** sprites on reward, pulse destination pill (`1.0f → 1.14f → 1.0f`), animate integer count-up (`old → new`), and add spend tick/pop helper.

- [x] **Step 16 — Animation Bounds Check & Build Verification**
  - Pure JVM unit tests (`RewardFxAndSplashTest`) covering `RewardFx` math/config helpers and `SplashTimeline` phase ordering/clamping.
  - Run `compile_applet` + pure JVM unit tests.

### Part V — Scroll & Rendering Performance Fixes
- [x] **Step 17 — Quick Wins (High Impact): Cached `ClayThemeBadgeIcon`, Remembered `NumberFormat` & Safe `ShopBalanceTile` Anchor (`TactileComponents.kt`, `RewardFx.kt`, `ShopScreen.kt`)**
  - Rewrite `ClayThemeBadgeIcon` in a single cached `drawWithCache` pass.
  - Add thread-local `formatIntegerUs` reused across `formatCompactCurrency`, `ClayCurrencyPill`, and `ShopBalanceTile`.
  - Defer `ShopBalanceTile` `positionInWindow()` anchor math via `RewardFxLazyAnchor`, and isolate the 30s daily check-in cooldown ticker inside `ShopDailyCheckInSection`.

- [x] **Step 18 — Smooth Scrolling & Tab Isolation: `beyondViewportPageCount = 1`, Lighter `LevelsBatchesList`, Isolated `HuntLevelArcDial` & `contentType` Coverage (`HomeScreen.kt`, `LevelsBatchesList.kt`, `OnlineScreen.kt`, `ShopScreen.kt`, `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`)**
  - Lower `HomeScreen` `HorizontalPager` `beyondViewportPageCount` from `2` to `1` and narrow state reads per tab.
  - Add `rememberLazyListState()` to `LevelsBatchesList` and lighten `BatchCardItem` inner node/clip depth.
  - Isolate `HuntLevelArcDial` preview level callback inside `HuntCustomParagraphCard`.
  - Add missing `contentType` labels across `OnlineScreen`, `ShopScreen`, `MultiplayerLobbyScreen`, and `MultiplayerResultScreen`.

- [x] **Step 19 — Uniform Scroll Feel & Background Word Count (`VerticalSpringBounce.kt`, `ShopScreen.kt`, `TopicsScreen.kt`, `SettingsScreen.kt`, `PasteTextScreen.kt`, `HomeScreen.kt`, `NativeLevelsGrid.kt`, `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`)**
  - Apply consistent `NoOverscroll` + `verticalSpringBounce()` / `createSpringBounceEdgeEffectFactory` across secondary scrollable screens.
  - Rewrite `TextCleaner.countWords` as a zero-allocation loop and run live word counting on debounced `Dispatchers.Default` coroutines in `PasteTextScreen` and `HomeScreen`'s inline custom paragraph editor.

---

## 7. Progress Log Archive
- **2026-12-23:** Updated `plan.md` to include the full locked specs for **Pinned Header / Shop Card / Claymorphism Coin & Diamond Icons**, **Hunt Tab** (`LV 0–10` slider, full-width cards, locked assist/coin table, `50/50` formula, `80w→800w` custom paragraph, `10` saved games), and **Levels Tab** (`Geography` Batch 1, batch heading on first level only, first-launch Level 1, Back Save/Discard → Levels tab, `20/40/60` uncapped doubling assists, `1★–4★` Stars-only, `5★` Base/Sharp/Clean/Perfect Option A rewards, PB only moves up, `Hunt | Levels | Online` dock with Levels default). Pending: **Online Tab** (Daily Edition & Multiplayer Diamond spend) discussion before coding.
- **2026-12-23:** Completed **Step 1** — added `ic_clay_coin.xml` & `ic_clay_diamond.xml` vector drawables, reusable `ClayCoinIcon`/`ClayDiamondIcon`/`ClayCurrencyPill` helpers, updated `NewspaperMasthead` to show compact Coins & Diamonds corner pills, and moved the full-width Clay Shop card to the top of the Hunt tab.
- **2026-12-23:** Completed **Step 2** — added pure-Kotlin `LV 0..10` `freeAssistQuotaFor`, `coinRangeFor`, `minCustomWordsFor`, and locked `50/50` weighted `calculateHuntReward` in `HuntDifficultyCatalog`, decoupled `HuntAdaptiveEngine` from mood multipliers & slip penalties while preserving backward compatibility, raised `MAX_SAVED_HUNTS` to `10`, and added backward-compatible v2 assist-tracking fields in `SavedHuntStore`.
- **2026-12-23:** Completed **Step 3** — created pure-Kotlin `ClueHelperEngine` (working across Meaningful, Topics, Lorem Ipsum, Gibberish, Custom, and Levels), added Hunt quota/free-assist tracking fields to `GameUiState` & `SavedHuntSnapshot` round-trip, implemented `onUseClueHelper(...)`, wired `0c` free Hunt quotas for Hint / Clue Helper / Revealer, and switched Hunt completion payout to the locked `50/50` formula paid only on `allDone`.
- **2026-12-23:** Completed **Step 4** — added the Hunt 3-assist bar (`Hint (X)`, `Clue (Y)`, `Reveal (Z)` / `LV 5+`) with a disabled `Watch Ad (Soon)` slot when any unlocked assist hits `0`, rendered `Clue Helper` boost pills directly on target rows, and updated Hunt `VictoryDialog` with `ClayCoinIcon` + transparent `50/50` reward breakdown (or `Playground · 0 Coins`).
- **2026-12-23:** Completed **Step 5** — replaced `Relax / Auto / Intense` with the manual `LV 0–10` slider card (live `H / C / R` free-assist chips and `Worst–Best` Coin range preview), converted the 4 Hunt modes into compact full-width stacked cards, kept `Saved Games (N/10)`, and enforced dynamic `80w → 800w` custom paragraph minimums across the inline editor, `PasteTextScreen`, and `LexiHuntViewModel`.
- **2026-12-23:** Completed **Step 6** — added pure-Kotlin `BatchCatalog` (`Batch 1 = "Geography"` + extensible headings for Batches `2..100` and `isFirstLevelOfBatch`), rebuilt all 100 bundled Batch 1 assets (`level_0001.txt` = `Grand Canyon` + `level_0002..0100.txt.gz`, `1,072–1,140w` each, `307.5 KB` total, zero IPA/coordinates/table noise), aligned `fetch_levels_corpus.py`, and documented `wordhunt-cdn-data` `levels_0001_0100.json.gz` + `manifest.json` SHA-256 sync steps.
- **2026-12-23:** Completed **Step 7** — added `LevelMasteryTier` (`NONE / BASE / SHARP / CLEAN / PERFECT`), updated `LevelStarRating.calculate` to the locked `1★–4★` / `5★+` table (`Base 20c`, `Sharp 30c+1💎`, `Clean 40c+2💎`, `Perfect 50c+3💎`, `Revealer` capped at `2★`, `400★` batch gate preserved), added Option A payout + Personal Best comparator, persisted `masteryTier` / `bestAccuracy` / `bestAssists` with backward-compatible legacy migration, added `LevelBitsetCodec` mastery tier packing + `CloudSyncMerger` max-merge + safe `CloudSyncRepository` decode (without altering deployed `firestore.rules` write keys), and verified `HuntAndLevelsStep2Test` + `CloudSyncAndBitsetTest` green.
- **2026-12-23:** Completed **Step 8** — wired independent uncapped Coins-only doubling for Campaign Levels assists (`Hint 20→40→80`, `Clue Helper 40→80→160`, `Revealer 60→120→240`, old `1 💎` / `max 1` limit removed), added `LevelsPaidAssistTile` controls displaying exact live Coin prices and disabled insufficient-coin states, and updated Levels `VictoryDialog` with Stars, `5★+` sub-tier badge, clay Coin/Diamond reward banner, and `"Best Kept: X★ (Y%)"` `0 c · 0 💎` state.
- **2026-12-23:** Completed **Step 9** — kept dock order `Hunt | Levels | Online` with **Levels** as default tab (`initialPage = 1` and `BackHandler` returning to Levels), added a DataStore-gated & rotation-safe one-shot first-launch redirect straight into **Level 1** (`totalSolved == 0 && completedCampaignLevels.isEmpty()`), and displayed the Batch heading (`Batch 1 · Geography`, etc.) prominently in the Levels tab masthead/hero card and inside `GameScreen` + intro popup only on each batch's first level (`level % 100 == 1`). Verified with `compile_applet`.
- **2026-12-23:** Completed **Step 10** — added the `GameMode.LEVELS` explicit Back exit dialog (**Save & Exit** primary, **Don't Save** discarding snapshot, **Keep Playing**) shown only when `>= 1` word is found (exiting directly to Levels tab on `0` words found), added `ON_STOP` silent auto-save observer alongside `onDispose`, and guarded silent auto-save with `suppressAutoSaveForActiveLevel` so tapping **Don't Save** never re-saves on dispose. Verified with `compile_applet`.
- **2026-12-23:** Completed **Step 11** — added `Step11VerificationTest` covering Levels `20/40/60` independent uncapped doubling costs, `BatchCatalog.isFirstLevelOfBatch` & `Geography` heading checks, full Batch 1 asset validation (`100` files, all `>= 900` words including Level 1 `Grand Canyon`), equal/worse PB replays with `0` reward & legacy mastery migration, and legacy v1 `SavedHuntSnapshot` defaults. All 8 pure JVM unit test suites passed (`BUILD SUCCESSFUL`) and `compile_applet` succeeded.
- **2026-12-23:** Fixed 2 HIGH audit bugs — (1) persisted `clueHelperCount` & `clueHelperRevealedIds` in `SavedLevelSnapshot` / `UnfinishedLevelStore` (backward-compatible defaults) and wired them in `LexiHuntViewModel.resumeCampaignLevel` + `buildLevelSnapshot`; (2) encoded & wrote `campaignLevelMasteryPacked` in `CloudSyncRepository.buildUserProfilePayload`, added rule allowlist/size validation in `firestore.rules` + `firebase-blueprint.json` + `firestore.test.js`. Verified `firestore.test.js` (7/7 pass), all 8 pure JVM unit test suites green, and `compile_applet` passed.
- **2026-12-23:** Cleaned up MEDIUM audit items — removed dead/contradictory `MAX_REVEALERS_PER_LEVEL` from `LevelSpec` & `LevelStarRating`, marked legacy `MIN_REWARD_COINS` / `MAX_REWARD_COINS` / `rewardForHuntDifficulty` as `@Deprecated` while preserving `DAILY` economy constants, and removed the `LexiHuntViewModel` unnecessary safe-call warning. Verified all 8 pure JVM unit test suites green and `compile_applet` passed.
- **2026-12-23:** Moved the **Daily Edition** card and the 3-tile stats row from the **Hunt** tab (`HomeScreen.kt`) into the **Online** tab (`OnlineScreen.kt`), keeping all existing Daily rules/rewards intact pending Online Tab rule lock.
- **2026-12-24:** Fixed Online/Multiplayer server-side audit issues — hardened `firestore.rules` (parameterized `isAllowedRoomUpdate` helper, `roomCodes` create ownership verification, safe `acceptInvite`/`decline`, non-host restrictions, monotonic `stakeLocked`/`stakeSettled`), fixed `MultiplayerRepository.kt` (3-attempt collision-safe transaction, transactional `sendInvite` cap check, safe `invitedUids` cleanup, `uid == requireUid()` guards), and fixed `MultiplayerModels.kt` pack ID `"levels_batch_001"` → `"levels_0001_0100"`. Verified `firestore.test.js` (8/8 pass), auth audit clean, all 8 pure JVM unit test suites green, and `compile_applet` succeeded. (Manual publish of `firestore.rules` to `gen-lang-client-0530616075` DB `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef` still required once.)
- **2026-12-24:** Updated pinned header (`NewspaperMasthead`), added minimal `SettingsScreen` (`ROUTE_SETTINGS`), and replaced the Hunt `LV 0–10` slider card with the uncluttered `HuntLevelArcDialCard` matching the attached arc dial reference + top-right `i` button opening `HuntLevelInfoDialog`. Verified `compile_applet` succeeded.
- **2026-12-24:** Simplified `HuntLevelInfoDialog` to show only the selected level's details. Updated `TopicsScreen` by removing the search box and quick category pills, and switching topics from a 2x2 grid to full-width stacked row cards (`HuntTopicRowCard`). Verified `compile_applet` succeeded.
- **2026-12-24:** Redesigned the Claymorphism app icon (`THE / WORD / HUNT` tiles + magnifying glass), updated adaptive layers & mipmaps, added rounded-squircle `img_splash_badge.png`, wired native splash screens across API 24–36, and added `ClaySplashOverlay` in `MainActivity.kt`.
- **2026-12-24:** Updated the Claymorphism app icon & splash badge to v2 — all 3 words **`THE / WORD / HUNT`** visible across 3 crisp unobstructed rows with upright magnifying glass, matched `ic_launcher_background.xml` to `#2B6EDF`, and regenerated `img_launcher_fg.png`, `img_splash_badge.png`, and all `mdpi..xxxhdpi` mipmaps. Verified `compile_applet` succeeded.
- **2026-12-24:** Improved tab switching smoothness and extracted opened batch levels into dedicated full-page `BatchLevelsScreen` (`ROUTE_BATCH_LEVELS/{batchNumber}`) with aligned pinned top header, Coins & Diamonds pills, and dockless bottom-centered `Play Level X` button.
- **2026-12-24:** Fixed Release APK tab switching lag, page scrolling jank, and adaptive launcher icon white edges (`ic_launcher_background.xml` `108dp`, downscaled oversized JPGs, single-pass `BatchCatalog.allUnlockStatuses`, cached `HuntLevelArcDial` geometry/paints, GPU layer isolation, keyed Hunt mode items, unified `pressProgress` animation, `contentType` coverage).
- **2026-12-24:** Completed round-2 scroll smoothness & icon polish (seamless `#2B6EDF` `img_launcher_fg.png`, lazy `OfflineLexicon` loading, unified `Modifier.claySurface(...)`, `@Immutable` annotations + scoped state collectors, R8 keep rules + `isMinifyEnabled = true`). Verified `:app:minifyReleaseWithR8`, `:app:testDebugUnitTest`, and `compile_applet`.
- **2026-12-24:** Fixed dark-mode stale launcher icon (`ic_wordhunt_fg_v2.png` / `ic_wordhunt_bg_v2.xml`) and Option A tab fling blink (`LocalOverscrollConfiguration provides null` on `HomeScreen`'s `HorizontalPager`, aligned bottom padding, split `OnlineScreen` items with `contentType`). Verified `compile_applet`.
- **2026-12-24:** Added **Part IV — Animations & Reward FX Engine (Phase 1)** (Steps 12–16) to `plan.md`.
- **2026-12-24:** Completed **Step 12** — created centralized pure-Compose `RewardFxHost` & `RewardFxController` (`ui/components/RewardFx.kt`) with pre-allocated pools, draw-phase-only frame ticking, typed `RewardFxEvent`, HUD anchor registry, `ANIMATOR_DURATION_SCALE == 0f` bypass, and root `RewardFxHost` wiring in `MainActivity.kt`. Verified `compile_applet`.
- **2026-12-24:** Completed **Step 13** — rebuilt `ClaySplashOverlay.kt` with snappy `~1.18s` draw-phase-only choreography matching the launcher icon + `SplashTimeline` for unit tests. Verified `compile_applet`.
- **2026-12-25:** Completed **Step 14** — upgraded `VictoryDialog` in `GameScreen.kt` with dialog-window `RewardFxHost` confetti burst, elastic trophy pop-in, 5 sequential popping vector stars, and mastery badge spring reveal. Verified `compile_applet`.
- **2026-12-25:** Completed **Step 15** — added pending HUD arrival & `BalanceCountUpRequest` coordination, live `rewardFxAnchor` registration & pill pulse/count-up across `ClayCurrencyPill`, `NewspaperMasthead`, `BatchLevelsScreen`, and `ShopBalanceTile`, Victory flying sprites, and `SpendTick` FX on paid assists/Shop exchange. Verified `compile_applet`.
- **2026-12-25:** Completed **Step 16** — added pure JVM unit test suite `RewardFxAndSplashTest`; all 9 pure JVM unit test suites passed and `compile_applet` succeeded.
- **2026-12-25:** Added **Part V — Scroll & Rendering Performance Fixes** (Steps 17–19) and completed **Step 17** — cached `ClayThemeBadgeIcon` (`drawWithCache`), thread-local `formatIntegerUs`, `RewardFxLazyAnchor` for `ShopBalanceTile`, and isolated 30s check-in cooldown ticker inside `ShopDailyCheckInSection`. Verified `compile_applet`.
- **2026-12-25:** Completed **Step 18** — lowered `HomeScreen` `HorizontalPager` `beyondViewportPageCount` from `2` to `1`, narrowed state parameters across all 3 tabs, isolated `HuntLevelArcDial` preview state inside `HuntCustomParagraphCard`, added `rememberLazyListState()` and lightened `BatchCardItem` in `LevelsBatchesList`, and completed `contentType` coverage across scrollable lists. Verified `compile_applet`.
- **2026-12-25:** Completed **Step 19** — added shared `NoOverscroll` wrapper, replaced deprecated `Modifier.composed` on `verticalSpringBounce()`, added `createSpringBounceEdgeEffectFactory`, applied uniform spring bounce across all secondary scrollable screens & `NativeLevelsGrid`, rewrote `TextCleaner.countWords` as a zero-allocation loop, and moved live word counting to debounced (`90ms`) `Dispatchers.Default` coroutines. Verified `compile_applet` and all 106 pure JVM unit tests passed (only pre-existing template `ExampleRobolectricTest` failed).
- **2026-12-25:** Implemented **Option A Interactive Clue Helper** — set Hunt **LV 0** free Clue Helper quota to `0` (`LV 1+` lock badge, muted pill in `HuntLevelInfoDialog`, and excluded from LV 0 `Watch Ad` slot), added `ClueHelperEngine.isEligibleTarget` & `buildSolvedClueText`, added `LexiHuntViewModel.onUseClueHelperForTarget` rejecting `DIRECT` / already-solved / found words, wired interactive **tap-to-solve Clue Helper selection mode** in `GameScreen`'s `GameSettingsGearDialog` (`TAP` badge, dimmed non-eligible rows, cancelable without spending quota/coins, `Solved: WORD` chip across Hunt & Levels), and updated `HuntAndLevelsStep2Test`. Verified `compile_applet` and `HuntAndLevelsStep2Test` + `Step11VerificationTest` passed (`BUILD SUCCESSFUL`).
- **2026-12-25:** Added clay **"Pick a Non-Direct Clue"** info pop-up in `GameScreen` (`GameSettingsGearDialog`) when a player taps a `DIRECT` word or an already-solved clue during Clue Helper selection mode (keeping selection mode active after dismissing, `48.dp` touch target enforced). Verified `compile_applet` succeeded.

---

## 8. Offline Features & Logic Audit (2026-12-25 — Pending Fix Decisions)

> **Status:** Updated 2026-12-26 — All actionable audit items are now resolved: **#1** intentionally kept for testing until pre-release, **#2** eliminated by removing Pure Read (**Step 25**), **#3** Hunt/Daily `+2 💎` case eliminated by removing Pure Read, **#4** synced (**Step 26**), **#5** cleaned up (**Step 27**), **#6/#7/#9** fixed (**Step 28**). **#8** (UTC day boundaries) remains informational.

### High Severity
1. ~~**Release build exposes Test Currency button (`SettingsScreen.kt:312`, `LexiHuntApp.kt:448`)**~~ *(Intentionally retained for testing; listed in `plan.md` pre-release removal checklist.)*
   - Settings `+10,000 Coins / +20 💎` boost button has no `BuildConfig.DEBUG` guard — remove before final release.
2. ~~**Pure Read `+2 💎` infinite replay & Custom Text farm**~~ *(Resolved 2026-12-26 — Pure Read feature completely removed in **Step 25**.)*
3. ~~**Hunt/Daily Pure Read `+2 💎` HUD arrival animation gets dropped (`GameScreen.kt:2267`, `LexiHuntViewModel.kt:1535, 1621`)**~~ *(Resolved for Hunt/Daily 2026-12-26 — neither mode awards diamonds now that Pure Read is removed; Campaign Levels sets `coinsEarned` and `diamondsEarned` in the same `_gameState.update`.)*

### Medium Severity
4. ~~**Cosmetics & 30-Day Monthly Calendar missing from Cloud Sync (`CloudSyncMerger.kt:10`, `PreferencesRepository.kt:357–445, 1450–1523`)**~~ *(Resolved 2026-12-26 — Synced across `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `CloudSyncMerger`, `CloudSyncRepository`, `PreferencesRepository`, and `LexiHuntViewModel` in **Step 26**; publish updated `firestore.rules` once.)*
5. ~~**Legacy `1 💎/week` exchange cap bypassed by `DiamondBundle` (`GameModels.kt:299`, `PreferencesRepository.kt:510, 584`)**~~ *(Resolved 2026-12-26 — Confirmed `DiamondBundle` packs are uncapped; removed dead legacy `purchaseDiamonds()`, `PurchaseDiamondsOutcome`, `MAX_WEEKLY_DIAMOND_CONVERSIONS`, `isoWeekKey()`, and `weeklyDiamondConversionsRemaining()` in **Step 27**, while keeping optional legacy schema fields for backward compatibility.)*
6. ~~**Hunt mode has no background auto-save (`LexiHuntViewModel.kt:935, 1987`)**~~ *(Resolved 2026-12-26 — Extended `saveActiveUnfinishedLevelIfNeeded()` for `GameMode.HUNT` with single-slot `activeSavedHuntId` reuse, meaningful-progress guard, `suppressAutoSaveForActiveHunt` on Discard/Give Up, and save call after Hunt `onExactReveal` in **Step 28**.)*

### Low Severity / Minor Issues
7. ~~**Monthly Calendar doesn't auto-unlock at midnight while screen stays open (`ShopMonthlyCalendarCard.kt:100`)**~~ *(Resolved 2026-12-26 — Added UTC epoch-day 30s ticker in `ShopScreen` so `monthlyCalendarState` recomputes across `00:00 UTC` in **Step 28**.)*
8. **UTC day boundaries instead of local midnight (`GameModels.kt:411`, `PreferencesRepository.kt:1597`)**
   - General streak and 30-day calendar reset at `00:00 UTC` (`5:30 AM IST` for Indian players). UTC is intentional in comments, noted here for UX clarity.
9. ~~**Dead / unused code & doc drift**~~ *(Resolved 2026-12-26 — Removed unused `ClueHelperEngine.buildBoostHint()` and updated `RewardFx.triggerPendingHudArrival` KDoc to match `BurstCurrency`; `LV 0` `1·0·0` quota is already noted in `plan.md` Section 1.B.)*

### Verified Clean
- `LevelStarRating` (Option A/B scaling, `2★` Revealer cap, `20/40/60` doubling), `SavedLevelSnapshot`/`SavedHuntSnapshot` v1/v2 backward compat, `NativePaperReader` theme+font+`sizeScale` rendering, atomic cosmetic buy/equip logic, and `80w → 800w` custom paragraph minimum validation.

---

## 9. Archived Completed Steps (Parts VI & VII — Steps 20–28)

### Part VI — Economy Scaling & 30-Day Shop Redesign
- [x] **Step 20 — Levels Scaled Mastery Engine & Dead Code Cleanup (`LevelStarRating.kt`, `GameModels.kt`, `PreferencesRepository.kt`, `LexiHuntViewModel.kt`, `PuzzleEngineTest.kt`)**
  - Add pure-Kotlin batch + word-count scaling helpers in `LevelStarRating.kt`:
    - **Option A Coins** (`1.0 + 0.02*(batch-1) + 0.65*sqrt((words-1000)/19000)`, rounded to nearest `5c`).
    - **Option B Diamonds** (`B1–25: 1/2/3`, `B26–50: 2/3/4`, `B51–75: 2/4/5`, `B76–100: 3/5/7`).
  - Pass `batchNumber` / `fullWordCount` into `LevelStarRating.calculate(...)` and `evaluateMasteryPayout(...)` so `VictoryDialog`, `PreferencesRepository`, and `CloudSync` credit scaled Coins & Diamonds atomically while keeping Option A PB anti-farm intact.
  - Remove dead `HuntCoinEconomy.rewardForCampaignWordCount(...)` from `GameModels.kt` (update `rewardForCompletedSession`'s `GameMode.LEVELS` branch and remove obsolete assertions in `PuzzleEngineTest.kt`).

- [x] **Step 21 — 30-Day Rolling Calendar & Bundle Economy Models (`GameModels.kt`, `PreferencesRepository.kt`)**
  - Add `MonthlyCheckInSpec` / `HuntCoinEconomy` constants & pure helpers for:
    - `Day 1–30` rolling cycle (`100c/day`, `Day 7: +100c`, `Day 14: +1💎`, `Day 21: +200c`, `Day 30: +500c + 3💎`), `installEpochDay` / cycle start tracking, claimed & missed day sets, and cycle rollover after Day 30.
    - Unlimited player-choice missed-day recovery slot state (`missedDays`, zero recovery cap; real claim gated behind AdMob callback hook).
    - Discounted bundle definitions (`5 💎 = 5,000c`, `10 💎 = 9,000c`) + atomic `buyDiamondBundle(...)` in `PreferencesRepository`.
  - Preserve backward compatibility with existing DataStore keys (Coins, Diamonds, Levels, Streaks stay intact on upgrade).

- [x] **Step 22 — ViewModel & Reward FX Wiring (`LexiHuntViewModel.kt`, `ShopScreen.kt`, `GameScreen.kt`)**
  - Replace weekly `1,000c = 1 💎` handler & 7-day check-in actions in `LexiHuntViewModel` with `claimMonthlyCalendarDay(...)`, `onMissedDayAdRecovery(...)` (safe `"Watch Ad (Soon)"` message until AdMob SDK), and `purchaseDiamondBundle(bundle)`.
  - Ensure `GameScreen`'s Levels `VictoryDialog` shows the exact scaled Coins & Diamonds earned (and `Best Kept` shows `0c · 0💎`).
  - Keep Shop `RewardFx` fly-to-HUD coins/diamonds, pill pulse, and `SpendTick` animations working cleanly.

- [x] **Step 23 — Shop Page UI Redesign (`ShopScreen.kt`, `res/values/strings.xml`)**
  - Show **only 2 currency balance tiles** (**Coins** & **Diamonds**) at the top — remove the 3rd `Pure Reads` tile.
  - Replace the 7-day check-in card with a clean, tactile Clay **`Day 1–30` Monthly Reward Calendar** grid (`>=48.dp` accessible cells, visual states for **Claimed / Today / Missed (Ad Soon) / Upcoming / Bonus Days 7, 14, 21, 30**, plus `Day 30` grand prize progress bar).
  - Replace the `1,000c = 1 💎` stepper with 2 crisp **`5 💎 = 5,000c`** & **`10 💎 = 9,000c (Save 10%)`** bundle cards (uniform `NoOverscroll` + `verticalSpringBounce()` preserved).

- [x] **Step 24 — Unit Tests & Build Verification**
  - Add pure JVM unit tests covering:
    - Levels Option A Coin curve (`B1`, `B10`, `B25`, `B50`, `B80`, `B100` rounding) & Option B stepped Diamond brackets (`B1–25`, `B26–50`, `B51–75`, `B76–100`) + Option A PB anti-farm.
    - 30-day rolling calendar math (Day 1–30 rewards, Day 7/14/21/30 bonuses, missed-day detection with no cap, Day 30 → Cycle 2 rollover).
    - Shop `5 💎 = 5,000c` & `10 💎 = 9,000c` bundle validation & insufficient-coin guards.
  - Verify `compile_applet` + all pure JVM unit test suites pass cleanly.

### Part VII — Audit Cleanup & Remaining Medium Fixes
- [x] **Step 25 — Completely Remove Pure Read Feature**
  - Removed Pure Read constants, `isPureRead()`, `+2 💎` per 25 milestone, `pureReadCampaignLevels` / `pureReadCount` active state & sync encoding, `PureReadMilestoneStrip`, `PURE READ` Victory badge, `PURE` level grid state, `Pure` batch labels, and `shop_*pure_read*` strings.
  - Preserved Daily Edition's `≥90%` accuracy coin bonus via `LevelSpec.HIGH_ACCURACY_BONUS_THRESHOLD = 90`, legacy `4★` fallback for pre-star cleared levels, and optional cloud schema compatibility (`firestore.rules` untouched).
  - Eliminates **Audit #2** (Pure Read infinite replay/`CUSTOM` farm) and the Hunt/Daily `+2 💎` dropped HUD arrival case of **Audit #3**.

- [x] **Step 26 — Cloud Sync for Cosmetics & 30-Day Monthly Calendar (Audit #4)**
  - Synced `ownedReadingThemes`, `ownedReadingFonts`, active reading cosmetic IDs, and Monthly Calendar fields (`monthlyCycleNumber`, `monthlyCycleStartEpochDay`, `monthlyClaimedDays`, `monthlyLastClaimEpochDay`) in `CloudSyncMerger`, `CloudSyncRepository`, `PreferencesRepository` (`applyCloudSnapshot` + `markCloudDirty` on equip), `LexiHuntViewModel` (background cloud push on buy/equip), `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, and `CloudSyncAndBitsetTest`.

- [x] **Step 27 — Clean Up Legacy `1 💎/week` Exchange Cap (Audit #5)**
  - Removed dead legacy `purchaseDiamonds()`, `PurchaseDiamondsOutcome`, `MAX_WEEKLY_DIAMOND_CONVERSIONS`, `isoWeekKey()`, and `weeklyDiamondConversionsRemaining()` while keeping `DiamondBundle` packs **uncapped**, preserving `COINS_PER_DIAMOND = 1_000` (for Shop discount reference), and retaining optional `weeklyDiamondConversionsUsed`/`diamondConversionWeekKey` fields strictly for backward-compatible DataStore/Firestore schema reads.

- [x] **Step 28 — Hunt Background Auto-Save & Minor Polish (Audit #6 + Low #7/#9)**
  - Extended `saveActiveUnfinishedLevelIfNeeded()` to safely auto-save active `GameMode.HUNT` runs on `ON_STOP` and after `onExactReveal` (reusing a single `activeSavedHuntId` slot per run, requiring meaningful progress so peeking doesn't clutter the 10-slot history, and suppressing re-save on explicit Discard/Give Up via `suppressAutoSaveForActiveHunt`).
  - Added UTC epoch-day 30s ticker in `ShopScreen` so `ShopMonthlyCalendarCard` auto-unlocks when crossing `00:00 UTC` while open.
  - Removed unused `ClueHelperEngine.buildBoostHint()` (plus private helpers & obsolete test assertions) and aligned stale `RewardFx.triggerPendingHudArrival` KDoc with its `BurstCurrency` behavior.

---

## 10. Current Locked Specs Snapshot (Archived from `plan.md`, 2026-12-26)

- **Safety Constraints:** Keep existing Firebase project (`gen-lang-client-0530616075` / secret-injected `app/google-services.json`), `applicationId`, signing configs, and **Hunt `LV 0–10` Coin ranges (`20–60c` → `100–300c`)** untouched. Keep the Settings `+10,000c / +20💎` testing button enabled until pre-release cleanup.
- **3-Tab Economy Triangle:**
  - **Hunt Tab:** Main Coin Farm (`LV 0–10`, `20–60c` → `100–300c`, unlimited).
  - **Levels Tab:** Main Diamond Farm (Option B stepped `💎`) + modest Coins bonus (Option A gentle `√` curve, `400★` batch gate, PB anti-farm).
  - **Online Tab:** Main Diamond Sink *(rules & spend to be finalized)* + modest bonus Coins.
  - **Shop Page:** 2-Currency Hub (Coins & Diamonds only) — `Day 1–30` rolling reward calendar (`100c/day`, `Day 7: +100c`, `Day 14: +1💎`, `Day 21: +200c`, `Day 30: +500c + 3💎`, uncapped Ad recovery slot) + uncapped Coin→Diamond bundles (`5 💎 = 5,000c`, `10 💎 = 9,000c`).
- **Reading Styles & Offline Dictionary:** All **14 reading themes** and **14 reading fonts** are free-anytime inside `SettingsScreen` (live-preview draft pickers), removed from `ShopScreen`. `WORD_SWARM` (Meaningful Words) starts instantaneously offline using bundled WordNet + cached CDN words, with a resumable `OfflineDictionaryCard` downloader in `SettingsScreen`.
- **Global UI Notes:** Pinned `NewspaperMasthead` header, `Hunt | Levels | Online` dock (`Levels` default, first launch opens Level 1), `BlockingLoadingOverlay` with full touch/scroll blocking and cancel `X` button across `HomeScreen`, `TopicsScreen`, and `GameScreen`.

---

## 11. Progress Log Archive (2026-12-25 to 2026-12-26)
- **2026-12-25:** Archived completed **Steps 1–19** and prior chronological log entries into **`discussion.md`** (Sections 6 & 7).
- **2026-12-25:** Updated `plan.md` with **Part VI — Economy Scaling & 30-Day Shop Redesign (Steps 20–24)**: locked 3-tab economy triangle (Hunt = Coins untouched, Levels = Option A Coins + Option B Diamonds scaling, Online = Diamond sink + bonus Coins, Shop = 2 currencies only + `Day 1–30` rolling calendar from install day with `100c/day`, Day `7/14/21/30` bonuses, uncapped player-choice Ad recovery, and `5 💎 = 5,000c` / `10 💎 = 9,000c` discounted bundles) + removal of dead `rewardForCampaignWordCount()`.
- **2026-12-25:** Completed **Step 20** — added Option A Coin curve (`nearest 5c`) and Option B stepped Diamond brackets to `LevelStarRating`, wired `batchNumber` and `fullWordCount` through `LexiHuntViewModel` and `PreferencesRepository.recordCampaignSolved` (preserving Option A PB anti-farm), removed dead `HuntCoinEconomy.rewardForCampaignWordCount()`, and verified `compile_applet` + unit tests pass.
- **2026-12-25:** Completed **Step 21** — added `MonthlyCheckInSpec`, `MonthlyCalendarState`, `CalendarDayState`, `DiamondBundle` (`5💎 = 5,000c`, `10💎 = 9,000c`), backward-compatible DataStore keys, and atomic `ensureMonthlyCycleInitialized`, `claimMonthlyCalendarDay`, `claimMissedCalendarDay` (gated behind `adVerified`), and `buyDiamondBundle` methods in `PreferencesRepository`. Verified `compile_applet` passes.
- **2026-12-25:** Completed **Step 22** — replaced weekly diamond exchange and 7-day check-in handlers in `LexiHuntViewModel`, `LexiHuntApp`, and `ShopScreen` with `claimMonthlyCalendarDay`, `onMissedDayAdRecovery` (safe `"Watch Ad (Soon)"`), and `purchaseDiamondBundle`; gated `RewardFx` fly/spend animations strictly on confirmed outcomes; prevented duplicate mastery line in Levels `VictoryDialog`. Verified `compile_applet` passes.
- **2026-12-25:** Completed **Step 23** — redesigned `ShopScreen` with 2-currency Coins & Diamonds clay balance tiles (+ compact Pure Read milestone strip), extracted tactile `ShopMonthlyCalendarCard` with accessible `Day 1–30` grid, `Cycle N · Day X/30` badge, Day 30 grand prize progress bar, UTC reset countdown, and missed-day Ad recovery slots, and replaced the legacy weekly rate card with 2 crisp `5 💎 = 5,000c` / `10 💎 = 9,000c (Save 10%)` bundle cards using dark-mode-safe clay tokens. Verified `compile_applet` passes.
- **2026-12-25:** Completed **Step 24** — added `EconomyScalingAndShopTest` (Levels Option A Coin curve, Option B Diamond brackets, Option A PB anti-farm, 30-day rolling calendar math/milestones/uncapped missed days/clock-cheat guard/rollover, and Diamond bundles) and `ShopRepositoryGuardTest` (atomic bundle insufficient-coin guards, daily lock, and `adVerified` recovery gate), updated stale `app_name` assertion in `ExampleRobolectricTest`, and verified all unit/Robolectric tests (`:app:testDebugUnitTest`, 117/117) and `compile_applet` pass cleanly.
- **2026-12-26:** Completed **Step 25** — completely removed the Pure Read feature across domain, data, cloud sync mapping, ViewModel, UI (`ShopScreen`, `GameScreen`, `HomeScreen`, `LevelsBatchesList`, `BatchLevelsScreen`, `NativeLevelsGrid`), `strings.xml`, and unit tests (`PuzzleEngineTest`, `Step11VerificationTest`, `CloudSyncAndBitsetTest`), while preserving Daily's `≥90%` accuracy bonus (`HIGH_ACCURACY_BONUS_THRESHOLD`), legacy `4★` fallback, and optional Firestore schema fields; updated `plan.md` with **Part VII (Steps 25–28)** and kept the Settings testing currency boost button until pre-release cleanup.
- **2026-12-26:** Completed **Step 26** — added cloud sync for reading cosmetics (`ownedReadingThemes`, `activeReadingThemeId`, `ownedReadingFonts`, `activeReadingFontId`) and the 30-day rolling monthly calendar (`monthlyCycleNumber`, `monthlyCycleStartEpochDay`, `monthlyClaimedDays`, `monthlyLastClaimEpochDay`) across `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `CloudSyncMerger`, `CloudSyncRepository`, `PreferencesRepository` (with `markCloudDirty` on equip changes & legacy-safe calendar restore), `LexiHuntViewModel` (background push on cosmetic buy/equip), and `CloudSyncAndBitsetTest`. Verified `:app:testDebugUnitTest` and `compile_applet` passed. (`node` not on `PATH` and Firestore emulator stopped, so `firestore.test.js` was not executed here; manual publish of updated `firestore.rules` still pending.)
- **2026-12-26:** Completed **Step 27** — kept `DiamondBundle` packs uncapped (per user decision) and removed dead legacy `1 💎/week` exchange code (`purchaseDiamonds`, `PurchaseDiamondsOutcome`, `MAX_WEEKLY_DIAMOND_CONVERSIONS`, `isoWeekKey`, `weeklyDiamondConversionsRemaining`, and unused `Calendar`/`Locale`/`TimeZone` imports in `GameModels.kt`), preserved `COINS_PER_DIAMOND = 1_000` for Shop discount reference plus legacy `weeklyDiamondConversionsUsed`/`diamondConversionWeekKey` fields for backward compatibility, and updated `PuzzleEngineTest` (`pureEconomy_uncappedDiamondBundlesAndCoreRules`).
- **2026-12-26:** Completed **Step 28** — added background `ON_STOP` & post-`onExactReveal` auto-save for `GameMode.HUNT` (extracting `buildHuntSnapshot`, reusing one `activeSavedHuntId` slot per run, requiring meaningful progress, and suppressing re-save after `discardActiveHuntAndExit`), added UTC midnight epoch-day auto-refresh in `ShopScreen` for `ShopMonthlyCalendarCard`, removed dead `ClueHelperEngine.buildBoostHint()` (+ updated `HuntAndLevelsStep2Test`), and aligned stale `RewardFx.triggerPendingHudArrival` KDoc. **Part VII (Steps 25–28) is now complete!**
- **2026-12-26:** Fixed 3 UI bugs — (1) fixed invisible `Storefront` icon on the bright yellow Shop button badge in Dark Mode (`HomeScreen.kt` now uses `LightClayPalette.onYellowContainer` instead of `OnClayYellowContainer`); (2) fixed unreadable white-on-light-ink `Snackbar` text in Dark Mode (`ShopScreen.kt` & `SettingsScreen.kt` now use `contentColor = ClayCanvas` against `containerColor = ClayInk`); (3) added auto-dismiss timer (`3.2s–5.5s` scaled by message length, `OK` button still dismisses immediately) to `GameScreen.kt`'s top `statusBanner`. Verified `compile_applet` succeeded.
- **2026-12-26:** Removed buyable Reading Cosmetics from `ShopScreen` (deleted `ShopCosmeticsCard.kt`), moved free-anytime **Reading Theme** and **Reading Font** buttons + live-preview picker dialogs (`ReadingStylePickers.kt`) into `SettingsScreen`, unlocked all reading themes/fonts (`coinCost = 0`) while keeping DataStore/Firestore sync backward-compatible (`CloudSyncMerger`, `PreferencesRepository`), installed 7 unique Google Fonts via `font-util` (`Lexend`, `Atkinson Hyperlegible`, `Literata`, `Cormorant Garamond`, `JetBrains Mono`, `Space Mono`, `Patrick Hand` -> **14 total fonts**), and added 8 unique light/dark-adaptive paper themes (`Parchment Gold`, `Peach Linen`, `Rose Quartz`, `Matcha Leaf`, `Broadsheet`, `Solarized Sand`, `Espresso`, `Pure OLED` -> **14 total themes**). Updated `EconomyScalingAndShopTest` and verified `compile_applet` + `./gradlew :app:testDebugUnitTest` passed.
- **2026-12-26:** Fixed duplicate Coins/Diamonds `BurstCurrency` animation when returning from `VictoryDialog` to `HomeScreen` (Hunt/Daily) or `BatchLevelsScreen` (Levels) — `RewardFxController.triggerPendingHudArrival()` now runs only the smooth HUD pill integer count-up and subtle upward `triggerPillPulse()`, leaving the burst animation strictly once inside `VictoryDialog`. Verified `compile_applet` succeeded.
- **2026-12-26:** Fixed `VictoryDialog` dim backdrop not covering the full screen in edge-to-edge mode (`GameScreen.kt`) — set `decorFitsSystemWindows = false`, forced the dialog window to `MATCH_PARENT` with `FLAG_DIM_BEHIND` cleared (`dimAmount = 0f`), enabled display cutout edge-to-edge layout (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` on API 30+, `SHORT_EDGES` on API 28–29), raised overlay dim slightly (`0.48f`), and kept the inner card safely padded via `safeDrawingPadding()`. Verified `compile_applet` succeeded.
- **2026-12-26:** Removed the batch heading pill (`game_batch_heading_pill`) and intro dialog badge (`intro_batch_heading_badge`) shown on the first level of every batch (`BatchCatalog.isFirstLevelOfBatch`) in `GameScreen.kt`, along with the unused `BatchCatalog` import. Verified `compile_applet` succeeded.
- **2026-12-26:** Tightened `saveActiveUnfinishedLevelIfNeeded()` for `GameMode.LEVELS` (`LexiHuntViewModel.kt`) so unfinished levels only auto-save when at least one word is found or an assist is used (`hintsUsed`, `clueHelperCount`, `revealerCount`, `shrinkCount`), removing the `mistakes > 0` and `_elapsedSeconds >= 5` triggers. Verified `compile_applet` succeeded.
- **2026-12-26:** Updated the prey words/settings pop-up action button (`GameSettingsGearDialog` in `GameScreen.kt`) to show `"Next Level"` in `GameMode.LEVELS` (disabled if already at `visibleCampaignLevelEnd`), `"Replay Daily"` in `GameMode.DAILY`, and `"Next Passage"` in `GameMode.HUNT`; updated `LexiHuntViewModel.loadNextPassage()` so `PlayKind.LEVELS` saves unfinished progress (if eligible) and opens `activeCampaignLevel + 1` whenever it is within `visibleCampaignLevelEnd`. Verified `compile_applet` succeeded.
- **2026-12-26:** Fixed 3 issues in `ReadingThemePickerDialog` & `ReadingFontPickerDialog` (`ReadingStylePickers.kt`, `strings.xml`) — (1) explicitly added spaces around the highlighted preview word in Kotlin so AAPT2 whitespace stripping cannot merge `"spots hidden words"`, and moved `FontOptionRow`'s sample text to `settings_reading_font_sample`; (2) wrapped each `LazyColumn` inside a bounded `clip(RoundedCornerShape(14.dp)).clipToBounds()` `Box` (`weight(1f, fill = false)`, `heightIn(max = 360.dp)`) so `verticalSpringBounce()` never overlaps the header, live preview, or Done button; (3) added local `draftTheme`/`draftFont` state so selections only preview live and persist/apply when the user taps **Done**. Verified `compile_applet` succeeded.
- **2026-12-26:** Removed static clutter sentences from `GameSettingsGearDialog` (`GameScreen.kt`): `"CLAY TOOLS & ACTIONS"` header label (pills aligned right), `"Coins-only doubling..."` and `"Each assist doubles..."` in Levels, static assist-discipline / solved-clue / LV 1+ notes in Hunt, and `"Daily rule..."` / `"Hints use Coins..."` in Daily. Preserved actionable/error prompts (`clueHelperSelectMode`, active hint, insufficient coins). Verified `compile_applet` succeeded.
- **2026-12-26:** Upgraded **Meaningful Words (`WORD_SWARM`)** to pull the full dictionary vocabulary from the CDN data repo & fix repetition (`CdnPackManager.kt`, `WordSwarmGenerator.kt`, `PuzzleGenerator.kt`, `PassageRepository.kt`, `LexiHuntViewModel.kt`, `NativePaperReader.kt`) — (1) hid the reading-page heading for `WORD_SWARM` inside `NativePaperReader`; (2) added `CdnPackManager.ensureAllDictionaryWordsLoaded()` to download/SHA-256-verify all `manifest.dictionaryPacks` (`dict_*.json.gz`, concurrency 3) once on tap with live loading progress, stream only clean `^[a-z]{3,16}$` keys via `JsonReader.skipValue()` into `cdn_packs/word_swarm/cdn_words_cache.txt` for instant offline reuse; (3) added `WordSwarmGenerator.setCdnWords()`, O(slice) random sampling, per-play `randomSeed` shuffling across bands & rarity pools, persisted attempt counter (`mode_WORD_SWARM_global`), rolling 80-word prey cooldown, and lowered `WORD_SWARM` `lexiconBonus` (`14 → 4`) + seeded tie-breaking in `PuzzleGenerator`. Verified `compile_applet` and `:app:testDebugUnitTest --tests com.example.PuzzleEngineTest` passed.
- **2026-12-26:** Made **Meaningful Words (`WORD_SWARM`)** instant-start using full bundled WordNet + cached CDN words, and added the **Offline Dictionary** downloader card with live progress bar to `SettingsScreen` (`CdnModels.kt`, `CdnPackManager.kt`, `WordSwarmGenerator.kt`, `PassageRepository.kt`, `LexiHuntViewModel.kt`, `LexiHuntApp.kt`, `SettingsScreen.kt`, `strings.xml`) — (1) removed the `7,500`-word cap in `WordSwarmGenerator.buildFullPool()` (`sampleWordNetSingleWords(limit = 70_000)`) so all clean words inside bundled `wordnet_lexicon.bin` work offline with 0 extra APK size; (2) switched `PassageRepository`'s `WORD_SWARM` branch from blocking `ensureAllDictionaryWordsLoaded()` to instant local `loadCachedWordlistOnly()`; (3) added `OfflineDictStatus`, `getOfflineDictStatus()`, sequential 1-by-1 resumable `downloadAllDictionaryPacks()` (most common letters first, `NonCancellable` partial cache rebuild in `finally`), and `LexiHuntViewModel` `startOfflineDictionaryDownload()` / `cancelOfflineDictionaryDownload()` (using `isOnline()`); (4) added clay `OfflineDictionaryCard` in `SettingsScreen` above the retained Test Currency Boost card with pack badge (`X/26`), MB readout, animated `LinearProgressIndicator`, and `Download` / `Resume (X/26)` / `Cancel` / `Downloaded` button (`>=48.dp`). Verified `compile_applet` succeeded.
- **2026-12-26:** Added shared `BlockingLoadingOverlay` (`ui/components/BlockingLoadingOverlay.kt`) replacing the pass-through loading boxes in `HomeScreen`, `TopicsScreen`, and `GameScreen` — consumes all pointer/scroll events so the background stays inert while loading, adds a `48.dp` `X` cancel button + Android Back handling, and wires token-guarded coroutine cancellation (`launchSessionLoad` / `cancelPendingLoad`) across all 7 session launch paths in `LexiHuntViewModel`. Verified `compile_applet` succeeded.

---

## 12. Upcoming Discussions & Pre-Release Checklist (Moved from `plan.md`)
- **Pre-Release Removal (KEEP FOR NOW):** Settings `+10,000 Coins / +20 💎` one-click testing boost button (`SettingsScreen.kt`, `LexiHuntApp.kt`) — intentionally retained for app testing; remove before final release.
- **Animations Phase 2:** Soft **SFX & Haptics** layer (+ Settings toggle), plus **Events / Gadgets / Gift Chest Claim / Streak Milestone** overlays built on `RewardFxHost`.
- **Online Tab:** Finalize **Daily Edition** rules (`1 try/day`, no replay, sign-in, Coin/Streak reward) + real **Multiplayer Diamond spend** sink + modest online **Coin** bonuses.
- **Settings Screen:** Decide full settings options & layout.
- **Future:** Real **AdMob Rewarded Ads** SDK + consent flow (powers Hunt extra assists + Shop missed-day calendar recovery).
- **Manual One-Time Action:** Publish hardened `firestore.rules` to `gen-lang-client-0530616075` DB `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`.
- **Archive Note (2026-12-26):** `plan.md` was removed after archiving all completed steps, progress log entries, specs snapshot, and upcoming sessions here. Create a fresh `plan.md` whenever we lock the next feature batch from this section.

---

## 13. Parked Discussion — RAM Optimization Fixes (2026-12-27)

> **Status:** Saved for later discussion (do **not** implement yet).

### Context / Measured Baseline
- Asset disk → uncompressed raw text sizes verified on disk:
  - `wordnet_lexicon.bin`: `1.76 MB` gz → `5.20 MB` raw (`68,810` lines) → estimated **~18–25 MB** ART heap in `ConcurrentHashMap<String, String>`.
  - `word_freq.bin`: `312 KB` gz → `0.61 MB` raw (`80,000` lines) → estimated **~8–12 MB** ART heap in `ConcurrentHashMap<String, Int>` (boxed `Int` overhead).
  - `cmudict_rhyme.bin`: `302.5 KB` gz → `0.77 MB` raw (`9,049` buckets, `wordToRhymeBuckets` init cap `92,000`) → estimated **~12–18 MB** ART heap.
  - `CdnPackManager` LRU caches: already bounded (`3` feed packs, `2` dict buckets, `1` level batch).
  - `WordSwarmGenerator`: holds both `cdnWords` and `cachedFullPool` copies in RAM during gameplay.
  - `WordClueEnricher.meaningCache`: unbounded `ConcurrentHashMap`.
  - No `onTrimMemory()` / `onLowMemory()` handler exists anywhere in `app/src/main/`.

### Fix Tier 1 — Quick, Zero-Risk Fixes *(No feature or gameplay change)*
1. **Bound `WordClueEnricher.meaningCache`:** Replace unbounded `ConcurrentHashMap` with a synchronized LRU `LinkedHashMap` capped at **`150–200` entries** (other words remain in Room cache / `OfflineLexicon`).
2. **Drop duplicate `cdnWords` copy in `WordSwarmGenerator`:** After `cachedFullPool` is built, retain only a tiny signature (`size + first/mid/last`) for change detection and release the raw `cdnWords` list reference (saves ~5–10 MB when Word Swarm is active).
3. **Add `onTrimMemory()` hook:** Add `clearMemoryCaches()` helpers on `CdnPackManager`, `WordClueEnricher`, and `WordSwarmGenerator`, and invoke them from `MainActivity.onTrimMemory(level)` on `TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_BACKGROUND` / `TRIM_MEMORY_RUNNING_LOW`. All backing files stay safe on disk/Room and reload transparently when needed.
4. **Optional tighter LRU caps:** Consider `parsedDictCache` `2 → 1` bucket and/or `parsedFeedPackCache` `3 → 2` packs (keeping `3` is smoother for quick topic switching once `onTrimMemory()` clears them in background).

### Fix Tier 2 — Deep Fix *(Largest RAM gain: ~30–45 MB)*
1. **Compact `OfflineLexicon.freqRankMap`:** Replace `ConcurrentHashMap<String, Int>` (`80k` boxed `Int`s) with a sorted `Array<String>` + parallel `IntArray` (binary search) to cut frequency lookup memory by ~3–4×.
2. **Long-term indexed storage:** Move WordNet (`68.8k`), frequency (`80k`), and rhyme (`9k` buckets) lookups out of permanent RAM `ConcurrentHashMap`s into an **indexed pre-populated SQLite DB** (or offset-indexed binary file) queried on demand, keeping only active screen words in RAM (**~35–50 MB saved**).

