# The WordHunt — Active Plan

**Status:** All previous steps (**Steps 1–24** + **Option A Interactive Clue Helper**) are complete; **Pure Read** has been completely removed (**Step 25**).  
**Active Part:** **Part VII — Audit Cleanup & Remaining Medium Fixes (Steps 25–28)**  
**Safety Constraints:** Keep existing Firebase project (`gen-lang-client-0530616075` / secret-injected `app/google-services.json`), `applicationId`, signing configs, and **Hunt `LV 0–10` Coin ranges (`20–60c` → `100–300c`)** untouched. Keep the Settings `+10,000c / +20💎` testing button enabled until pre-release cleanup.

---

## 1. Current Locked Specs Summary

### A. 3-Tab Economy Triangle
- **Hunt Tab:** **Main Coin Farm** (`LV 0–10`, `20–60c` → `100–300c`, unlimited — current code untouched).
- **Levels Tab:** **Main Diamond Farm** (Option B stepped `💎`) + modest Coins bonus (Option A gentle `√` curve).
- **Online Tab:** **Main Diamond Sink** *(rules & spend to be finalized in Online Tab discussion)* + modest bonus **Coins**.
- **Shop Page:** **2-Currency Hub (Coins & Diamonds only)** — `Day 1–30` rolling reward calendar + **`5 💎` / `10 💎` discounted Coin→Diamond bundles**.

### B. Global Header, Hunt & Clue Helper (Already Implemented)
- **Pinned Header (`NewspaperMasthead`):** Left **Settings** gear (`ROUTE_SETTINGS`), centered **app name**, right compact **Coins & Diamonds** clay pills (`ic_clay_coin`, `ic_clay_diamond`).
- **3-Tab Dock:** **`Hunt | Levels | Online`** — **`Levels` default** (first-ever launch opens **Level 1**).
- **Hunt `LV 0–10` Arc Dial:** Uncluttered rotating dial with `i` info pop-up (selected level only). Full-width stacked mode cards; Paste Text **`0c` playground** (`minWords = 80 + 72×LV`); **`10`** saved games.
- **Interactive Clue Helper (Option A):** **LV 0** has **`0`** Clue Helpers (`LV 1+`). Tapping **Clue** enters tap-to-solve mode for highlighted non-`DIRECT` clues (`Solved: WORD`); tapping a `DIRECT` or already-solved row shows the **"Pick a Non-Direct Clue"** info pop-up without charging.

### C. Levels Tab Scaling (Locked — To Implement in Part VI)
- **Batch Heading:** Shown on Levels tab & `BatchLevelsScreen`, and in `GameScreen` only on each batch's first level (`level % 100 == 1`). Batch 1 = **`Geography`**.
- **Back Dialog:** On unfinished run with `>= 1` word found → **Save & Exit / Don't Save / Keep Playing**. Silent auto-save on `ON_STOP` unless discarded.
- **Paid Assists (Coins Only, Independent Doubling):** `Hint` (`20 → 40 → 80 → ...`), `Clue Helper` (`40 → 80 → 160 → ...`), `Revealer` (`60 → 120 → 240 → ...`).
- **Mastery & Rewards (No Timer Penalty, `400★` Batch Gate, Option A PB Anti-Farm):**
  - `1★–4★`: Stars only (`Revealer` caps at `2★`).
  - **Coins Scaling — Option A (`1× → 3.6×` Gentle `√`, rounded to nearest `5c`):**
    - Formula: `mult = 1.0 + 0.02 * (batch - 1) + 0.65 * sqrt((words - 1000) / 19000)`
    - `B1 (~1k)`: `Base 20 · Sharp 30 · Clean 40 · Perfect 50`
    - `B10 (~1.02k)`: `25 · 35 · 50 · 60`
    - `B25 (~1.3k)`: `30 · 45 · 60 · 80`
    - `B50 (~3.38k)`: `45 · 65 · 90 · 110`
    - `B80 (~10.7k)`: `60 · 90 · 120 · 150`
    - `B100 (20k)`: `75 · 110 · 145 · 180`
  - **Diamonds Scaling — Option B (Generous Prestige Stepped Tiers; `Base = 0 💎`):**
    - `B1–B25`: `Sharp 1 · Clean 2 · Perfect 3 💎`
    - `B26–B50`: `Sharp 2 · Clean 3 · Perfect 4 💎`
    - `B51–B75`: `Sharp 2 · Clean 4 · Perfect 5 💎`
    - `B76–B100`: `Sharp 3 · Clean 5 · Perfect 7 💎`
  - **Sub-Tier Criteria:** `5★ Base` (`≥85%` & `0` assists, or `≥90%` & `≤1`), `5★ Sharp` (`≥90%` & `0`), `5★ Clean` (`≥95%` & `0`), `5★ Perfect` (`100%` & `0`, or `≥95%` on `≥10,000w`).

### D. Shop Page Redesign (Locked — To Implement in Part VI)
- **Top Balances:** **2 currencies only** — **Coins** & **Diamonds** clay tiles *(Pure Read feature & milestone strip completely removed)*.
- **30-Day Rolling Reward Calendar (`Day 1 → Day 30` from Install Day):**
  - Replaces the 7-day weekly check-in (no weekly/weekend rewards).
  - **Daily Base Reward:** **`100c / day`** (1 real calendar day per claim).
  - **Mini-Milestones:** `Day 7`: `+100c` bonus (`200c` total) · `Day 14`: `+1 💎` bonus · `Day 21`: `+200c` bonus (`300c` total).
  - **Day 30 Grand Reward (30-day streak complete):** **`+500c + 3 💎`** *(then loops cleanly into Cycle 2: `Day 1–30`)*.
  - **Missed-Day Ad Recovery:** **No recovery cap** — player's choice to watch a Rewarded Ad to claim any missed day (`"Watch Ad (Soon)"` disabled slot until real AdMob SDK is integrated; zero fake free payout).
  - **Clock-Cheat Guard:** Track `lastClaimEpochDay` safely; prepare monotonic/server-time hook for online sync.
- **Discounted Diamond Bundles (Coins → Diamonds):**
  - **`5 💎` Bundle:** **`5,000c`**
  - **`10 💎` Bundle:** **`9,000c`** *(`10%` discount vs `10,000c`)*
  - Replaces the old `1,000c = 1 💎` single-exchange stepper (removes weekly `1/week` cap bottleneck for bundles).

---

## 2. Active / Pending Steps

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
  - Preserve backward compatibility with existing DataStore keys (Coins, Diamonds, Levels, Streaks, Pure Reads stay intact on upgrade).

- [x] **Step 22 — ViewModel & Reward FX Wiring (`LexiHuntViewModel.kt`, `ShopScreen.kt`, `GameScreen.kt`)**
  - Replace weekly `1,000c = 1 💎` handler & 7-day check-in actions in `LexiHuntViewModel` with `claimMonthlyCalendarDay(...)`, `onMissedDayAdRecovery(...)` (safe `"Watch Ad (Soon)"` message until AdMob SDK), and `purchaseDiamondBundle(bundle)`.
  - Ensure `GameScreen`'s Levels `VictoryDialog` shows the exact scaled Coins & Diamonds earned (and `Best Kept` shows `0c · 0💎`).
  - Keep Shop `RewardFx` fly-to-HUD coins/diamonds, pill pulse, and `SpendTick` animations working cleanly.

- [x] **Step 23 — Shop Page UI Redesign (`ShopScreen.kt`, `res/values/strings.xml`)**
  - Show **only 2 currency balance tiles** (**Coins** & **Diamonds**) at the top — remove the 3rd `Pure Reads` tile (keep a compact `Pure Read` milestone strip below if needed).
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

## 3. Next Discussion & Pre-Release Checklist (Not Scheduled Yet)
- **Pre-Release Removal (KEEP FOR NOW):** Settings `+10,000 Coins / +20 💎` one-click testing boost button (`SettingsScreen.kt`, `LexiHuntApp.kt`) — intentionally retained for app testing; remove before final release.
- **Animations Phase 2:** Soft **SFX & Haptics** layer (+ Settings toggle), plus **Events / Gadgets / Gift Chest Claim / Streak Milestone** overlays built on `RewardFxHost`.
- **Online Tab:** Finalize **Daily Edition** rules (`1 try/day`, no replay, sign-in, Coin/Streak reward) + real **Multiplayer Diamond spend** sink + modest online **Coin** bonuses.
- **Settings Screen:** Decide full settings options & layout.
- **Future:** Real **AdMob Rewarded Ads** SDK + consent flow (powers Hunt extra assists + Shop missed-day calendar recovery).
- **Manual One-Time Action:** Publish hardened `firestore.rules` to `gen-lang-client-0530616075` DB `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`.

---

## Progress Log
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

