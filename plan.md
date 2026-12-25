# The WordHunt — Hunt & Levels Tabs Redesign Plan

**Status:** Drafted & locked for **Hunt Tab** + **Levels Tab** + **Header/Shop/Clay Icons**.  
**Next Discussion Pending:** **Online Tab** (Daily Edition rules & Multiplayer Diamond spend).  
**Safety Constraints:** Keep existing Firebase project (`gen-lang-client-0530616075` / secret-injected `app/google-services.json`), `applicationId`, signing configs, and `Shop` `1,000c = 1 💎` weekly exchange untouched.

---

## 1. Locked Decisions Summary

### A. Global Header, Shop & Clay Currency Icons
- **Pinned Header (`NewspaperMasthead` in `TactileComponents.kt`):**
  - Remove the **Shop** button from the top-right corner of the pinned header.
  - Display earned **Coins** and **Diamonds** compactly in the header corner (clean pills that fit comfortably even on `360dp`-wide phones).
- **Shop Entry Button:**
  - Move **Shop** into the **Hunt Tab** as a **full-width Clay button/card placed directly above the `LV 0–10` slider card**.
- **Claymorphism Currency Visuals:**
  - Create reusable **Claymorphism Coin & Diamond icons/illustrations** (custom vector/SVG drawables or generated clay icons matching the app's warm tactile Clay palette) and use them consistently in the pinned header, Shop card, Hunt slider/victory popup, and Levels victory popup.
- **3-Tab Dock Order:**
  - Keep existing order: **`Hunt | Levels | Online`** — with **`Levels` set as the default main tab** (except very first app launch, which opens **Level 1** directly).
- **Shop `1,000c = 1 💎` Weekly Exchange:** Kept as-is for now.

### B. Hunt Tab (Practice & Coin Generator)
- **Manual `LV 0–10` Slider:** Remove `Relax / Auto / Intense` 3-pill selector and hidden per-topic adaptive tier. Unlimited play at player's chosen `LV`.
- **Full-Width Stacked Mode Cards:** Replace the `2×2` grid with compact full-width cards for `Meaningful Words`, `Lorem Ipsum`, `Gibberish`, and `Topics` (50 Knowledge Topics). (`Daily News` already removed; `Daily Edition` will move to **Online Tab** during the Online discussion.)
- **Your Own Paragraph (Paste Text):** **`0c` playground only**, free assists follow selected `LV`, minimum word count scales linearly:
  - Formula: **`minWords = 80 + (72 × LV)`** → `LV 0 = 80w` → `LV 10 = 800w`.
- **Saved Games:** Cap raised from `5` to **recent `10` checkpoints** (`MAX_SAVED_HUNTS = 10`), keeping `Save & Exit` / `Discard & Exit` / `Keep Playing` dialog on Back.
- **Free Assists & Coin Bounds (Completion-Only, No Timer Penalty):**
  - Free assists cost **`0c`**. Beyond free quota: **Watch Ad** button slot *(disabled `"Ad Soon"` until real AdMob Rewarded Ads SDK is integrated — no fake dead-end payout)*.
  - `Worst Coins = 20 + (8 × LV)` (`20c` → `100c`) · `Best Coins = 60 + (24 × LV)` (`60c` → `300c`).

| LV | Words | Targets | Free Assists *(H · C · R)* | Worst Coins | Best Coins |
| :---: | :---: | :---: | :---: | :---: | :---: |
| **0** | 350 | 4 | **1 · 1 · 0** | 20 | 60 |
| **1** | 480 | 4 | **1 · 1 · 0** | 28 | 84 |
| **2** | 650 | 5 | **2 · 1 · 0** | 36 | 108 |
| **3** | 850 | 6 | **2 · 1 · 0** | 44 | 132 |
| **4** | 1,150 | 7 | **2 · 2 · 0** | 52 | 156 |
| **5** | 1,550 | 8 | **3 · 2 · 1** | 60 | 180 |
| **6** | 2,050 | 10 | **3 · 2 · 1** | 68 | 204 |
| **7** | 2,650 | 11 | **3 · 3 · 1** | 76 | 228 |
| **8** | 3,350 | 12 | **4 · 3 · 1** | 84 | 252 |
| **9** | 4,150 | 14 | **4 · 3 · 2** | 92 | 276 |
| **10** | 5,000 | 15 | **5 · 4 · 2** | 100 | 300 |

- **Weighted Coin Formula (`50%` Accuracy / `50%` Assist Discipline / `-30 pts` per Ad assist):**
  - `accuracyPts = clamp((accuracyPct - 50) / 50.0 * 50.0, 0.0, 50.0)`
  - Power weights: **`Hint = 1.0`**, **`Clue Helper = 1.5`**, **`Revealer = 2.5`** (normalized over available free quota so `LV 0–4` with `freeR = 0` work cleanly).
  - `assistPts = 50.0 * (1.0 - clamp(usedWeighted / maxWeighted, 0.0, 1.0))`
  - `score = clamp(accuracyPts + assistPts - adAssists * 30.0, 0.0, 100.0)`
  - `coins = round(worstCoins + (bestCoins - worstCoins) * (score / 100.0))` *(sanity check: `LV 0`, `100%` acc, `2` free assists used → **`40c`**)*.

### C. Levels Tab (Main Tab — Stars & Prestige Mastery)
- **Batch Heading:** Every batch has a heading name (`Batch 1 = Geography`). Shown **always** on the Levels tab, and inside gameplay (`GameScreen`) **only on the batch's first level** (`level % 100 == 1`, e.g., Level `1`, `101`, `201`...).
- **First-Time Launch Flow:** When `totalSolved == 0 && completedCampaignLevels.isEmpty()`, launch directly into **Level 1** (with `Geography` batch heading). Subsequent launches open the **Levels tab**. Level 1 completion smoothly continues to Level 2 → 3...
- **Back Navigation (Levels Gameplay):** Pressing Back shows a **Save & Exit / Don't Save (Discard) / Keep Playing** dialog (skip dialog if `0` words found) and navigates back to the **Levels tab**. OS lifecycle/background (`onPause`/`onDispose`) continues to silent auto-save so progress is never lost on phone calls or OS kill.
- **Paid Assists (Independent Uncapped Doubling, Coins Only, Exact Next Price Shown):**
  - **`Hint` (Highlighter):** `20c → 40c → 80c → 160c → ...`
  - **`Clue Helper`:** `40c → 80c → 160c → 320c → ...`
  - **`Revealer`:** `60c → 120c → 240c → 480c → ...` *(no `1 💎` cost, no `max 1` limit)*
- **Rating & Mastery Sub-Tier Rewards (Completion-Only, No Timer Penalty):**

| Rating | Criteria *(No Timer Penalty)* | Coins | Diamonds |
| :---: | :--- | :---: | :---: |
| **1★** | `<60%` acc OR `4+` assists | `0` | `0` |
| **2★** | `≥60%` acc & `≤3` assists *(ya `Revealer` used → cap `2★`)* | `0` | `0` |
| **3★** | `≥70%` acc & `≤2` assists | `0` | `0` |
| **4★** | `≥80%` acc & `≤1` assist | `0` | `0` |
| **5★ Base** | `≥85%` acc & `0` assists *(ya `≥90%` & `≤1` assist)* | **`20c`** | `0` |
| **5★ Sharp** | `≥90%` acc & `0` assists | **`30c`** | **`+1 💎`** |
| **5★ Clean** | `≥95%` acc & `0` assists | **`40c`** | **`+2 💎`** |
| **5★ Perfect** | **`100%` acc & `0` assists** *(ya `≥95%` & `0` on `≥10,000w`)* | **`50c`** | **`+3 💎`** |

- **Option A Sub-Tier Anti-Farm & Personal Best (PB) Rule:**
  - Personal Best compare order (no timer): `Stars` → `5★+ sub-tier` → `Accuracy %` → fewer `Assists`.
  - Replay **worse or equal**: Victory screen shows *this run's* score with **`"Best Kept"`** label, does **not** overwrite saved best, awards **`0c / 0 💎`**.
  - Replay **crosses a higher `5★+` sub-tier**: Updates PB and awards that **new tier's full reward** (`Base = 20c`, `Sharp = 30c + 1💎`, `Clean = 40c + 2💎`, `Perfect = 50c + 3💎`).
  - **Try 1 direct `5★ Perfect`**: Awards **`50c + 3 💎`** and auto-locks lower tiers (`Base/Sharp/Clean`) so players can never intentionally play worse later to farm them.
  - **`400★` batch unlock gate** preserved (`100` levels × `5★` = `500★` max).
  - **Diamonds** earned from Levels mastery are reserved for **Multiplayer** spend (to be finalized in the Online Tab discussion).

---

## 2. Step-by-Step Implementation Plan

### Part I — Clay Icons, Pinned Header & Hunt Tab
- [x] **Step 1 — Claymorphism Coin & Diamond Assets + Pinned Header Update (`res/drawable/`, `TactileComponents.kt`, `HomeScreen.kt`)**
  - Generate/author reusable Claymorphism Coin & Diamond vector/drawable icons (`ic_clay_coin`, `ic_clay_diamond` — warm tactile 3D clay aesthetic matching `ClayYellow` & `ClayBlue` theme palette).
  - Update `NewspaperMasthead`: remove top-right Shop button and replace with compact **Coins & Diamonds** balance pills using the new clay icons (accessible `contentDescription`, clean layout on `360dp` screens).
  - Add a **full-width Clay Shop card/button** at the top of the **Hunt Tab** right above the `LV 0–10` slider card (`testTag("open_shop_button")`).

- [x] **Step 2 — Hunt Rules, Quota & Reward Engine (`HuntDifficultyCatalog.kt`, `HuntAdaptiveEngine.kt`, `SavedHuntStore.kt`)**
  - Add pure-Kotlin `LV 0..10` helpers:
    - `freeAssistQuotaFor(level: Int): HuntAssistQuota(hints, clueHelpers, revealers)` (`1,1,0` → `5,4,2`).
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
  - Hunt tests: `LV 0..10` assist quotas, `20–60` → `100–300` Coin bounds, `50/50` weighted formula (including `LV 0`, `100%` acc, `2` assists → **`40c`**), `-30 pts` Ad penalty floor, `0c` Custom Paragraph, `minCustomWordsFor(0)=80` / `(10)=800`, `MAX_SAVED_HUNTS=10` eviction, legacy snapshot compat.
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
  - Keep the user's exact concept (**blue rounded clay box + letter tiles flying in from multiple directions + magnifying glass landing last**) compressed into a punchy, ultra-fast **`~1.18s` choreography** (feels instant, never drags):
    - **`0.00–0.16s`:** Blue `#2B6EDF` rounded clay container pops in (`0.84f → 1.0f` elastic spring).
    - **`0.10–0.62s`:** Plump clay tiles for **`THE / WORD / HUNT`** fly in simultaneously with tight `25–35ms` overlapping staggers from alternating directions (short `42–56dp` travel + fast overshoot spring so every word snaps cleanly into place).
    - **`0.56–0.84s`:** Upright magnifying glass swoops down-right onto its final icon position with a slight tilt settle, followed by a crisp diagonal lens shimmer sweep + 4–6 subtle sparkle dots.
    - **`0.68–0.92s`:** `"The WordHunt"` title fades & rises gently below the badge.
    - **`0.95–1.18s`:** Seamless smooth fade/scale-out straight into the live screen (plus `0ms` instant fallback if system animations are disabled).

- [x] **Step 14 — Victory Confetti Burst & Sequential Star Pop (`GameScreen.kt`, `RewardFx.kt`)**
  - Trigger `BurstConfetti` on `VictoryDialog` appear across **Levels**, **Hunt**, and **Daily** modes using the warm Clay palette (`ClayBlue`, `ClayYellow`, `ClayGreen`, coral accent).
  - Scale intensity meaningfully:
    - Normal clear / Hunt win → lively standard burst.
    - **`5★ Perfect` / `Batch Unlock`** → bigger golden-tinted double burst.
    - **`Best Kept` replay (`0c / 0💎`)** → subtle gentle puff only (no misleading big coin shower).
  - Animate `VictoryDialog` trophy with elastic pop-in and **sequential star pops** (`1★ → 2★ → ... → 5★`) instead of static text stars, plus mastery badge spring reveal.

- [x] **Step 15 — Coins & Diamonds Fly-to-HUD + Balance Count-Up (`TactileComponents.kt`, `BatchLevelsScreen.kt`, `GameScreen.kt`, `LexiHuntApp.kt`)**
  - Register live HUD anchor coordinates (`onGloballyPositioned` in root window coordinates) for the Coins & Diamonds pills inside `NewspaperMasthead` (and `BatchLevelsScreen` header).
  - When a reward is awarded (`coinsEarned > 0` or `diamondsEarned > 0`), spawn `5–8` curved bezier flying **`ic_clay_coin` / `ic_clay_diamond`** sprites flying from the Victory card straight to their matching header pill.
  - Pulse the destination pill (`1.0f → 1.14f → 1.0f`) on arrival and animate the displayed balance with a smooth integer count-up (`old → new`).
  - Include a subtle downward tick/pop helper for spending coins/diamonds (Levels paid assists & Shop exchange).

- [x] **Step 16 — Animation Bounds Check & Build Verification**
  - Add pure JVM unit tests covering `RewardFx` math/config helpers (bezier arc interpolation bounds, particle count caps, confetti intensity mapping, splash timeline ordering, count-up interpolation endpoints).
  - Run `compile_applet` + pure JVM unit tests and confirm zero regressions in tab/list scroll smoothness.

### Part V — Scroll & Rendering Performance Fixes
- [x] **Step 17 — Quick Wins (High Impact): Cached `ClayThemeBadgeIcon`, Remembered `NumberFormat` & Safe `ShopBalanceTile` Anchor (`TactileComponents.kt`, `RewardFx.kt`, `ShopScreen.kt`)**
  - Replace `ClayThemeBadgeIcon`'s `.shadow()` + `.clip()` + un-remembered radial gradient + per-draw `Canvas` allocations (`Path`/`Brush`/`Stroke`) with a single cached `drawWithCache` implementation (zero visual change, removes hardware RenderNode shadow churn on `Topics` and `Hunt`).
  - Add a reusable thread-local integer `NumberFormat` helper (`formatIntegerUs`) and use it in `formatCompactCurrency`, `ClayCurrencyPill`, and `ShopBalanceTile` so recompositions never allocate fresh `NumberFormat` instances.
  - Eliminate scroll-frame `positionInWindow()` math inside `ShopScreen`'s scrolling `ShopBalanceTile` by computing the `RewardFx` anchor lazily on demand right when `FlyCurrency` fires (while keeping exact landing coordinates & pill pulse intact), and isolate the 30s daily check-in cooldown ticker inside its own card composable so it never recomposes the whole `ShopScreen` `LazyColumn`.

- [x] **Step 18 — Smooth Scrolling & Tab Isolation: `beyondViewportPageCount = 1`, Lighter `LevelsBatchesList`, Isolated `HuntLevelArcDial` & `contentType` Coverage (`HomeScreen.kt`, `LevelsBatchesList.kt`, `OnlineScreen.kt`, `ShopScreen.kt`, `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`)**
  - Lower `HomeScreen`'s `HorizontalPager` `beyondViewportPageCount` from `2` to `1` and narrow state reads passed to each tab to reduce simultaneous offscreen composition & `preferences`-wide recomposition.
  - Add `rememberLazyListState()` to `LevelsBatchesList` and lighten `BatchCardItem` inner node/clip depth while preserving its exact clay styling.
  - Isolate `HuntLevelArcDial`'s preview level callback so dragging the dial does not recompose the full `HuntTabContent` `LazyColumn`.
  - Add missing `contentType` labels across `OnlineScreen`, `ShopScreen`, `MultiplayerLobbyScreen`, and `MultiplayerResultScreen` `LazyColumn` items.

- [x] **Step 19 — Uniform Scroll Feel & Background Word Count (`VerticalSpringBounce.kt`, `ShopScreen.kt`, `TopicsScreen.kt`, `SettingsScreen.kt`, `PasteTextScreen.kt`, `HomeScreen.kt`, `BatchLevelsScreen.kt`, `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`)**
  - Apply consistent `verticalSpringBounce()` + `LocalOverscrollConfiguration provides null` across secondary scrollable screens (`Shop`, `Topics`, `Settings`, `PasteText`, `BatchLevels`, `Multiplayer`) so every vertical list matches the Home tabs' spring feel.
  - Move `TextCleaner.countWords(body)` off the Main thread (debounced `Dispatchers.Default` coroutine) in both `PasteTextScreen` and `HomeScreen`'s inline custom paragraph editor so pasting up to 20,000 words never freezes the UI.

---

## 3. Next Discussion (Not Scheduled Here Yet)
- **Animations Phase 2 (Later):** Soft **SFX & Haptics** layer (+ Settings toggle), plus **Events / Gadgets / Gift Chest Claim / Streak Milestone** visual overlays built on top of `RewardFxHost`.
- **Online Tab:** Move **Daily Edition** here (`1 try/day`, no replay rule, sign-in requirement, Coin/Streak reward) + define real **Multiplayer Diamond spend** (so Diamonds earned from Levels `5★+` have an exciting, balanced sink).
- **Future:** Real Google Mobile Ads (AdMob) SDK + consent flow for Hunt `"Watch Ad"` extra assists.

---

## Progress Log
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
- **2026-12-23:** Completed **Step 11** — added `Step11VerificationTest` covering Levels `20/40/60` independent uncapped doubling costs, `BatchCatalog.isFirstLevelOfBatch` & `Geography` heading checks, full Batch 1 asset validation (`100` files, all `>= 900` words including Level 1 `Grand Canyon`), equal/worse PB replays with `0` reward & legacy mastery migration, and legacy v1 `SavedHuntSnapshot` defaults. All 8 pure JVM unit test suites (`ExampleUnitTest`, `HuntAndLevelsStep2Test`, `Step11VerificationTest`, `CloudSyncAndBitsetTest`, `CdnPackManagerTest`, `PuzzleEngineTest`, `MultiplayerPassageBuilderTest`, `MultiplayerScoringTest`) passed (`BUILD SUCCESSFUL`) and `compile_applet` succeeded.
- **2026-12-23:** Fixed 2 HIGH audit bugs — (1) persisted `clueHelperCount` & `clueHelperRevealedIds` in `SavedLevelSnapshot` / `UnfinishedLevelStore` (backward-compatible defaults) and wired them in `LexiHuntViewModel.resumeCampaignLevel` + `buildLevelSnapshot` so Levels resume preserves boost pills and independent `20/40/60` doubling prices; (2) encoded & wrote `campaignLevelMasteryPacked` in `CloudSyncRepository.buildUserProfilePayload`, added rule allowlist/size validation in `firestore.rules` + `firebase-blueprint.json` + `firestore.test.js` (prevents reinstall/multi-device `PERFECT` re-farming). Verified `firestore.test.js` (7/7 pass), all 8 pure JVM unit test suites green (with new regression tests in `CloudSyncAndBitsetTest` & `Step11VerificationTest`), and `compile_applet` passed.
- **2026-12-23:** Cleaned up MEDIUM audit items — removed dead/contradictory `MAX_REVEALERS_PER_LEVEL` from `LevelSpec` & `LevelStarRating` (updated `HuntAndLevelsStep2Test` to assert uncapped `480c` Revealer doubling), marked legacy `MIN_REWARD_COINS` / `MAX_REWARD_COINS` / `rewardForHuntDifficulty` as `@Deprecated` while preserving `DAILY` economy constants (`PAID_HINT_BASE_COINS`, `EXACT_REVEAL_DIAMOND_COST`), `FULL_BATCH_CLEAR_DIAMONDS`, and backward-compat tests, and removed the `LexiHuntViewModel` unnecessary safe-call warning. Verified all 8 pure JVM unit test suites green and `compile_applet` passed. (LOW item — Multiplayer Diamond sink & Daily Edition move — remains pending **Online Tab** design lock.)
- **2026-12-23:** Moved the **Daily Edition** card (`online_daily_edition_card`, `play_daily_button`) and the 3-tile stats row (`DAILY STREAK`, `SOLVED TOTAL`, `CLEARED` reusing `internal ClayStatTile`) from the **Hunt** tab (`HomeScreen.kt`) into the **Online** tab (`OnlineScreen.kt`), keeping all existing Daily rules/rewards intact pending Online Tab rule lock.
- **2026-12-24:** Fixed Online/Multiplayer server-side audit issues — (1) hardened `firestore.rules` (parameterized `isAllowedRoomUpdate` helper staying well under CEL's 1,000-expression cap, `roomCodes` create verifies backing room ownership via `existsAfter`/`getAfter`, `acceptInvite` preserves existing `teamA`/`teamB` and optionally removes self from `invitedUids`, invited decline can remove only self from `invitedUids`, non-host member updates restricted to `LOBBY/LOADING -> CANCELLED` and `IN_PROGRESS -> COMPLETED`, removed self-editable `team` from `players/{uid}`, enforced monotonic `stakeLocked`/`stakeSettled`); (2) fixed `MultiplayerRepository.kt` (`createRoomInternal` 3-attempt collision-safe transaction, transactional `sendInvite` cap check, `acceptInvite` & `expireOrDeclineInvite` releasing `invitedUids` slots safely, and `uid == requireUid()` guards in `markPlayerReady`/`updatePlayerProgress`); (3) fixed `MultiplayerModels.kt` pack ID `"levels_batch_001"` → `"levels_0001_0100"`. Verified `firestore.test.js` (8/8 pass, zero CEL limit errors), auth audit clean (0 matches), all 8 pure JVM unit test suites green, and `compile_applet` succeeded. (Manual publish of `firestore.rules` to `gen-lang-client-0530616075` DB `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef` still required once.)
- **2026-12-24:** Updated pinned header (`NewspaperMasthead`), added minimal `SettingsScreen` (`ROUTE_SETTINGS`), and replaced the Hunt `LV 0–10` slider card with the uncluttered `HuntLevelArcDialCard` matching the attached arc dial reference (color-blocked rotating wedges `0..10`, circular level badge, double downward chevron, teardrop pointer pin, drag/tap/haptics + accessibility semantics, and top-right `i` button opening `HuntLevelInfoDialog` with selected level stats, free assists, Coin range, `50/50` formula, and `LV 0–10` overview table). Verified `compile_applet` succeeded.
- **2026-12-24:** Simplified `HuntLevelInfoDialog` to show only the selected level's details (removed the `LV 0–10` comparison table and unused `hunt_info_table_kicker` string). Updated `TopicsScreen` by removing the search box and quick category pills, and switching topics from a 2x2 grid to clean full-width stacked row cards (`HuntTopicRowCard`). Verified `compile_applet` succeeded.
- **2026-12-24:** Redesigned the Claymorphism app icon inspired by the previous launcher icon (`W O R D / H U N T` plump clay tiles on `#2A6FDF` with magnifying glass framing `O`, zero blocked letters, tiny clay star & compass). Updated adaptive layers (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `img_launcher_fg.png`), all `mdpi..xxxhdpi` square & round PNG mipmaps, removed stale night-mode overrides (`drawable-night/img_launcher_fg.png`, `mipmap-night-*`), added rounded-squircle `img_splash_badge.png`, wired native splash screens across API 24–36 (`ic_splash_logo.xml`, `splash_background.xml`, light/night `themes.xml`), and added `ClaySplashOverlay` in `MainActivity.kt` for a seamless cold-start icon reveal.
- **2026-12-24:** Updated the Claymorphism app icon & splash badge to v2 per user feedback — all 3 words **`THE / WORD / HUNT`** visible across 3 crisp unobstructed rows, magnifying glass placed **upright** (lens on top framing `T`, handle pointing down-right at 5 o'clock with zero blocked letters), matched `ic_launcher_background.xml` to `#2B6EDF`, and regenerated `img_launcher_fg.png`, `img_splash_badge.png`, and all `mdpi..xxxhdpi` square & round PNG mipmaps with generous circular safe margins. Verified `compile_applet` succeeded.
- **2026-12-24:** Improved tab switching smoothness (`beyondViewportPageCount = 2`, cancelable `tween(280)` dock scroll job, `collectLatest` dock scrub, tuned `PagerDefaults.flingBehavior`, removed unused root subtitle recomputation, smooth non-bouncy dock pill & color fade) and extracted opened batch levels into dedicated full-page `BatchLevelsScreen` (`ROUTE_BATCH_LEVELS/{batchNumber}`) with slide-in/out page transitions, pinned top header aligning the Back arrow pixel-for-pixel with the Settings gear (`statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)`), Coins & Diamonds pills visible in the top-right corner, no duplicate scrolling back arrow in `NativeLevelsGrid`, and dockless bottom-centered `Play Level X` button.
- **2026-12-24:** Fixed Release APK tab switching lag, page scrolling jank, and adaptive launcher icon white edges — (1) converted `ic_launcher_background.xml` to an explicit `108dp` solid `#2B6EDF` `<vector>` and rebuilt `img_launcher_fg.png` as a full-bleed opaque `432×432` `108dp` foreground (zero white edges on OEM masks); (2) downscaled oversized JPGs (`img_clay_paste_note` `419 KB → 12 KB`, `img_clay_hero_daily` `552 KB → 15 KB`, `img_clay_victory_trophy` `413 KB → 24 KB`); (3) added single-pass `BatchCatalog.allUnlockStatuses(...)` (eliminating ~30,000 nested loop iterations on Levels tab); (4) cached geometry/paints/strings in `HuntLevelArcDial` (with `cardSurface`-keyed cap colors for theme switches) and added `.graphicsLayer {}`; (5) isolated `HorizontalPager` pages on GPU layers, replaced `AnimatedVisibility` on the floating `Play Level X` pill with swipe-driven `graphicsLayer` motion, split the 4 Hunt mode cards into keyed `LazyColumn` items, collapsed dual press animations in `ClayCard`/`ClayButton` into a single `pressProgress` float, and added `contentType` across `LevelsBatchesList`, `TopicsScreen`, and `HomeScreen`. Kept `isMinifyEnabled = false` intentionally for Firebase/Moshi safety.
- **2026-12-24:** Completed round-2 scroll smoothness & icon polish — (1) rebuilt `img_launcher_fg.png` (`296×296` feathered artwork on seamless `#2B6EDF` `432×432` canvas) and regenerated `mdpi..xxxhdpi` mipmaps so `THE / WORD / HUNT` tiles + upright magnifying glass fill the curved-square launcher mask cleanly with zero square seam or white border; (2) removed eager `OfflineLexicon.ensureCoreLoaded`/`ensureRhymeLoaded` from `LexiHuntViewModel.init {}` (now loaded lazily by `PassageRepository` only when starting a puzzle, eliminating startup 250k-entry HashMap GC pauses); (3) replaced 5 stacked modifiers + expensive GPU `.clip(shape)` stencil mask on `ClayCard` & `ClayButton` with a single unified `drawWithCache` `Modifier.claySurface(...)`; (4) marked `ReadingPreferences`, `PassageDocument`, `CampaignBatchInfo`, `BatchUnlockStatus`, `HuntTopic`, `SavedHuntSummary`, and `NewspaperDockItem` with `@Immutable` and scoped screen-specific `collectAsStateWithLifecycle()` calls inside their `NavHost` destinations; (5) added R8 keep rules to `proguard-rules.pro` (Moshi KSP adapters, Room, enums, Firebase/Credentials, line numbers) and enabled `isMinifyEnabled = true` for Release builds. Verified `:app:minifyReleaseWithR8`, `:app:testDebugUnitTest` (`Step11VerificationTest`, `HuntAndLevelsStep2Test`, `CloudSyncAndBitsetTest`, `ExampleUnitTest`), and `compile_applet` all passed.
- **2026-12-24:** Fixed dark-mode stale launcher icon & Option A tab fling blink — (1) copied full-bleed `img_launcher_fg.png` to `drawable/ic_wordhunt_fg_v2.png`, added solid `#2B6EDF` `drawable/ic_wordhunt_bg_v2.xml` (`108dp`), and pointed `mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` directly at `@drawable/ic_wordhunt_bg_v2` / `@drawable/ic_wordhunt_fg_v2` to bypass any stale `drawable-night/` files remaining on GitHub; (2) wrapped `HomeScreen`'s `HorizontalPager` in `CompositionLocalProvider(LocalOverscrollConfiguration provides null)` to eliminate Compose `1.7.0` top/bottom stretch-blink across `Hunt`, `Levels`, and `Online`, removed the redundant inner `graphicsLayer {}` wrapper inside `HorizontalPager`, aligned `.navigationBarsPadding()` + `bottom = 104.dp` padding on `Hunt` and `Online` `LazyColumn`s, and split `OnlineScreen`'s composite multiplayer block into individual keyed `LazyColumn` items with `contentType`. Verified `compile_applet` succeeded.
- **2026-12-24:** Added **Part IV — Animations & Reward FX Engine (Phase 1)** (Steps 12–16) to `plan.md` — pure Compose zero-dependency `RewardFxHost` / `RewardFxController` (with future hooks for Events/Gadgets/Claims), snappy **`~1.18s` Clay Tile Splash** (`#2B6EDF` box pop → `THE / WORD / HUNT` tiles flying in from alternating directions with tight overlapping staggers → upright magnifying glass swoop + shimmer → smooth fade-out), Victory Confetti + sequential Star Pop (`Best Kept` subtle only), and Coins/Diamonds curved Fly-to-HUD + pill pulse & balance count-up. Sound & Haptics deferred to Phase 2 per user request.
- **2026-12-24:** Completed **Step 12** — created centralized pure-Compose `RewardFxHost` & `RewardFxController` (`ui/components/RewardFx.kt`) with pre-allocated confetti (`96`) and flying currency (`24`) pools, pure-Kotlin `RewardFxMath` helpers, draw-phase-only frame ticking (0% CPU when idle, zero per-frame recomposition), typed `RewardFxEvent` (`BurstConfetti`, `FlyCurrency`, plus Phase 2 hooks `ClaimShowcase`, `BadgeUnlock`, `SpendTick`), HUD anchor registry & `graphicsLayer` pill pulse support, automatic `ANIMATOR_DURATION_SCALE == 0f` accessibility bypass, and root `RewardFxHost` wiring in `MainActivity.kt`. Verified with `compile_applet`.
- **2026-12-24:** Completed **Step 13** — rebuilt `ClaySplashOverlay.kt` with a snappy **`~1.18s`** draw-phase-only choreography matching the launcher icon: `#2B6EDF` rounded clay badge pops in (`0.00–0.16s`), all 11 color-matched plump **`THE / WORD / HUNT`** clay tiles fly in from alternating directions with `28ms` staggers (`0.10–0.62s`), upright coral-gold magnifying glass swoops precisely over the bottom-right **`T`** (`0.56–0.84s`) with clipped diagonal lens shimmer sweep + 5 sparkle dots (`0.69–0.92s`), `"The WordHunt"` fades/rises gently (`0.68–0.92s`), smooth fade/scale exit (`0.95–1.18s`), and instant `0ms` fallback when system animations are disabled. Exported pure-Kotlin `SplashTimeline` for Step 16 unit tests. Verified with `compile_applet`.
- **2026-12-25:** Completed **Step 14** — added pure-Kotlin `RewardFxMath.victoryConfettiConfig(...)` & star/badge timing constants in `RewardFx.kt`, upgraded `VictoryDialog` in `GameScreen.kt` to host a vivid dialog-window `RewardFxHost` confetti burst directly over the card (standard burst for normal clears/Hunt/Daily, golden double-burst for `5★ Perfect` / `Batch Unlock`, subtle puff only for `Best Kept` & Custom Playground), added elastic trophy pop-in, replaced static text stars with 5 sequential popping vector stars (`Icons.Rounded.Star` / `StarOutline` with elastic spring & tilt settle), and added a delayed spring reveal for the `5★+` mastery badge (with `0ms` fallback when system animations are disabled). Verified with `compile_applet`.
- **2026-12-25:** Completed **Step 15** — added pending HUD arrival & `BalanceCountUpRequest` coordination to `RewardFxController` (`RewardFx.kt`), wired live `rewardFxAnchor` registration, zero-recomposition `graphicsLayer` arrival/spend pulses (`1.0f → 1.14f → 1.0f` / `1.0f → 0.90f → 1.0f`), and smooth integer count-up (`old → new`) into `ClayCurrencyPill` (`TactileComponents.kt`), enabled anchors across `NewspaperMasthead` & `BatchLevelsScreen`, triggered Victory flying sprites inside `VictoryDialog` and queued root HUD arrivals consumed on return to `HomeScreen` / `BatchLevelsScreen` (zero sprites/pulses on `Best Kept` or Custom Playground), added `SpendTick` on successful `GameMode.LEVELS` paid assists, and wired `ShopBalanceTile` anchors, count-up, `SpendTick` & `FlyCurrency` for Shop daily claims and diamond exchange (keeping exact TalkBack values and `0ms` animation-disabled bypass). Verified with `compile_applet`.
- **2026-12-25:** Completed **Step 16** — added pure JVM unit test suite `RewardFxAndSplashTest` covering particle/sprite count caps, `victoryConfettiConfig` mapping across all outcomes, quadratic bezier endpoints & arc lift, easing curve clamping & overshoot, monotonic integer count-up/down endpoints, star pop vs. mastery badge timing order, and `SplashTimeline` phase ordering/clamping. All 9 pure JVM unit test suites (`RewardFxAndSplashTest`, `ExampleUnitTest`, `HuntAndLevelsStep2Test`, `Step11VerificationTest`, `CloudSyncAndBitsetTest`, `CdnPackManagerTest`, `PuzzleEngineTest`, `MultiplayerPassageBuilderTest`, `MultiplayerScoringTest`) passed (`BUILD SUCCESSFUL in 26s`) and `compile_applet` succeeded. Phase 1 Animations & Reward FX Engine (Steps 12–16) is complete with zero per-frame recomposition on scroll/tabs.
- **2026-12-25:** Added **Part V — Scroll & Rendering Performance Fixes** (Steps 17–19) to `plan.md` and completed **Step 17** — rewrote `ClayThemeBadgeIcon` in a single `drawWithCache` pass (removed hardware `.shadow()`, `.clip()`, un-remembered radial gradient, and per-draw `Canvas` `Path`/`Brush`/`Stroke` allocations), added cached thread-local `formatIntegerUs` reused across `formatCompactCurrency`, `ClayCurrencyPill` (with cached gradient, `CircleShape`, and `drawWithCache` lip), and `ShopBalanceTile`, added `RewardFxLazyAnchor` / `rewardFxLazyAnchor` to defer `positionInWindow()` matrix math until FX actually fires on click (eliminating scroll-frame anchor overhead in `ShopScreen`), and isolated the 30s daily check-in cooldown ticker inside `ShopDailyCheckInSection`. Verified `compile_applet` succeeded.
- **2026-12-25:** Completed **Step 18** — lowered `HomeScreen` `HorizontalPager` `beyondViewportPageCount` from `2` to `1`, narrowed state parameters for `HuntTabContent`, `LevelsBatchesList`, and `OnlineTabContent` so unrelated `ReadingPreferences` updates stop recomposing unaffected tabs (and removed dead unused reads in `HuntTabContent`), isolated `HuntLevelArcDial` `previewLevelState` inside `HuntCustomParagraphCard` so dragging the dial no longer recomposes the full `Hunt` `LazyColumn`, added `rememberLazyListState()` and lightened `BatchCardItem` in `LevelsBatchesList` (flat `Box` badge/arrow + single `drawWithCache` progress bar instead of nested clipped `Box`/`Surface` nodes), and added missing `contentType` labels across `HomeScreen`, `LevelsBatchesList`, `OnlineScreen`, `ShopScreen`, `MultiplayerLobbyScreen`, and `MultiplayerResultScreen`. Verified `compile_applet` succeeded.
- **2026-12-25:** Completed **Step 19** — added shared `NoOverscroll` wrapper, replaced deprecated `Modifier.composed` on `verticalSpringBounce()` with a `@Composable` modifier, and added `createSpringBounceEdgeEffectFactory` (GPU `translationY` rubber-band spring with zero glow/stretch, animation-scale aware) in `VerticalSpringBounce.kt`; applied uniform `NoOverscroll` + `verticalSpringBounce()` across `ShopScreen`, `TopicsScreen`, `SettingsScreen`, `PasteTextScreen`, `MultiplayerLobbyScreen`, `MultiplayerResultScreen`, and attached `createSpringBounceEdgeEffectFactory` to `NativeLevelsGrid` (`BatchLevelsScreen`); rewrote `TextCleaner.countWords` as a zero-allocation single-pass loop and moved live word counting in `PasteTextScreen` and `HomeScreen`'s inline custom paragraph editor to debounced (`90ms`) `Dispatchers.Default` coroutines. Verified `compile_applet` succeeded and all 106 pure JVM unit tests passed (only pre-existing template `ExampleRobolectricTest` failed). All planned steps (Steps 1–19) in `plan.md` are now complete.




