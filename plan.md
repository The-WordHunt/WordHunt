# WordHunt — Clue Format & Shop Economy Plan

> **Important Constraints (Preserve Across All Workspaces):**
> - Do **not** modify `applicationId`, `namespace`, `versionCode`, `versionName`, `isMinifyEnabled`, `signingConfigs`, or `debug.keystore`.
> - Do **not** remove existing Hunt coin rewards, `bonusBatchStars` unlocking logic, or news clustering / photo-credit cleanup code.
> - Keep `app_name` (`"The WordHunt"`) and `metadata.json` in sync.
> - Verify after each step with `compile_applet` and pure JVM unit tests:
>   `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"`
>   *(Do not run `ExampleRobolectricTest` in offline sandbox environments.)*

---

## Steps

- [x] **Step 1: Replace `"· starts with X"` with bracketed letter count `(N)` in clues**
  - **Files:**
    - `app/src/main/java/com/example/domain/engine/OfflineLexicon.kt`
      - Replace `startsWithHint(normalizedWord)` (`"· starts with $first"`) usage around line 456–477 with `($len)` (e.g., `"The quality of being near to the true value (8)"`).
      - **Keep** the quality improvement that prefers `DEFINITION` over raw non-curated single WordNet synonyms (e.g., `accuracy` must still prefer its definition rather than `"Similar to \"Truth\""`).
    - `app/src/main/java/com/example/data/remote/WordClueEnricher.kt`
      - Update lines ~685 and ~813 (and any `SYNONYM`, `ANTONYM`, `RHYME`, `DEFINITION` formatting) to append `"(${word.length})"` instead of `OfflineLexicon.startsWithHint(...)`.
      - Keep showing up to 2 close Datamuse synonyms when available.
    - `app/src/test/java/com/example/PuzzleEngineTest.kt`
      - Update assertions around lines 236–293 (`starts with E/F/C/A` and `clarivox` clue expectation) to expect `"(N)"` letter counts and assert `"starts with"` does **not** appear.
  - **Done when:** All clues use `(N)` bracketed letter counts, zero `"starts with"` clue strings remain in `app/src/`, and `PuzzleEngineTest` passes.

- [x] **Step 2: Extend economy models & DataStore persistence for Diamonds and 24-hour Daily Coins**
  - **Files:**
    - `app/src/main/java/com/example/domain/model/GameModels.kt`
      - In `HuntCoinEconomy`:
        - Keep `COINS_PER_STAR = 100`.
        - Add `COINS_PER_DIAMOND = 1_000` (`1 Diamond = 1,000 Coins`, reserved for future Multiplayer mode).
        - Add `DAILY_FREE_COINS = 500`.
        - Add `DAILY_CLAIM_COOLDOWN_MS = 24L * 60L * 60L * 1_000L` (86,400,000 ms).
        - Add helper `remainingDailyClaimCooldownMs(lastClaimMs: Long, nowMs: Long): Long` and `canClaimDailyCoins(lastClaimMs: Long, nowMs: Long): Boolean`.
      - In `ReadingPreferences`:
        - Add `val diamonds: Int = 0` and `val lastDailyCoinsClaimMs: Long = 0L` (defaults preserve backward compatibility).
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt`
      - Add DataStore keys:
        - `val DIAMONDS = intPreferencesKey("hunt_diamonds")`
        - `val LAST_DAILY_COINS_CLAIM_MS = longPreferencesKey("last_daily_coins_claim_ms")`
      - Map both into `ReadingPreferences`.
      - Add `data class PurchaseDiamondsOutcome(val success: Boolean, val diamondsPurchased: Int, val coinsRemaining: Int, val totalDiamonds: Int)` and `suspend fun purchaseDiamonds(diamondCount: Int): PurchaseDiamondsOutcome` (atomic `edit {}`, rejects invalid count or insufficient coins).
      - Add `data class DailyCoinsClaimOutcome(val success: Boolean, val coinsAwarded: Int, val totalCoins: Int, val remainingCooldownMs: Long)` and `suspend fun claimDailyFreeCoins(nowMs: Long = System.currentTimeMillis()): DailyCoinsClaimOutcome` (atomic `edit {}` checking exact 24-hour cooldown).
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
      - Keep `purchaseBonusStars(starCount)` and add `purchaseDiamonds(diamondCount)` + `claimDailyFreeCoins()` forwarding cleanly to `PreferencesRepository` and updating UI banner/toast feedback.
    - `app/src/test/java/com/example/PuzzleEngineTest.kt`
      - Add unit tests verifying `COINS_PER_DIAMOND = 1_000`, `DAILY_FREE_COINS = 500`, and 24-hour cooldown boundary checks (`now < last + 24h` blocked, `now >= last + 24h` allowed).
  - **Done when:** Economy math, Diamonds balance, and 24-hour claim cooldown are fully backed by DataStore and covered by JVM unit tests.

- [x] **Step 3: Remove Coins buy bar UI from the Levels tab**
  - **Files:**
    - `app/src/main/java/com/example/ui/screens/NativeLevelsGrid.kt`
      - Remove the coin balance & `+1 ★ (100)` purchase bar UI inside `LevelsHeaderBlock` (around lines 649–705) and clean up unused `showBuyStarBar` / `coins` / `onBuyStar` UI props if no longer referenced on the Levels header.
      - **Keep** the active batch star progress display (`${state.starsInBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} ★`) including bonus stars text so purchased stars from the Shop clearly count toward unlocking the next batch.
    - `app/src/main/java/com/example/ui/screens/HomeScreen.kt`
      - Update the call site to `NativeLevelsGrid` after removing the Levels-tab buy-star callback.
      - Keep the Hunt tab clean and keep the `bonusBatchStars` / `unlock` math untouched.
  - **Done when:** Levels tab shows level progress and stars cleanly with zero coin-buying buttons.

- [x] **Step 4: Add dedicated `Shop` screen & full-width `Shop` button in Hunt tab**
  - **Files:**
    - `app/src/main/java/com/example/ui/LexiHuntApp.kt`
      - Add `const val ROUTE_SHOP = "shop"`.
      - Wire `composable(ROUTE_SHOP)` rendering `ShopScreen(...)` with back navigation to `ROUTE_HOME`.
    - `app/src/main/java/com/example/ui/screens/HomeScreen.kt`
      - Below the Hunt tab cards, add a full-width tactile clay **`Shop`** button (`Modifier.fillMaxWidth().testTag("open_shop_button")`, min touch target `>= 48.dp`) that navigates to `ROUTE_SHOP`.
    - **Create** `app/src/main/java/com/example/ui/screens/ShopScreen.kt`
      - Follow existing M3 / Clay design system (`ClayCard`, `ClayButton`, `ClayBlue`, `ClayYellow`, `ClayGreen`, `ClayBorder`, `enableEdgeToEdge` / `WindowInsets` padding, `BackHandler` + top bar back button, `Modifier.testTag(...)` on all interactive controls, `48.dp` min touch targets).
      - **Section 1 — Top Balance Summary (3 clear stats):**
        - **Batch Stars:** `"${preferences.starsInActiveBatch}/${LevelSpec.BATCH_UNLOCK_STARS_THRESHOLD} ★"` (label showing current batch range, e.g., `Levels 1–100`).
        - **Coins:** `"${preferences.coins}"`.
        - **Diamonds:** `"${preferences.diamonds}"` (small subtitle noting Multiplayer use).
      - **Section 2 — Daily Free Reward Card (`+500 Coins` every 24h):**
        - Primary clay button: `Claim +500 Coins` (`testTag("shop_daily_claim_button")`).
        - When claimed within the last 24 hours: button disabled, displays live remaining countdown (`"Next claim in Xh Ym"` updated via a lightweight `LaunchedEffect` ticker while screen is open).
      - **Section 3 — Buy with Coins:**
        - **Stars packs** (using `HuntCoinEconomy.COINS_PER_STAR = 100`):
          - `+1 ★` for `100 Coins` (`testTag("shop_buy_star_1")`)
          - `+5 ★` for `500 Coins` (`testTag("shop_buy_star_5")`)
          - `+10 ★` for `1,000 Coins` (`testTag("shop_buy_star_10")`)
          - Disable gracefully when `coins < cost` or all campaign batches (`LevelSpec.MAX_CAMPAIGN_LEVEL`) are already unlocked.
          - Show feedback banner/snackbar when a purchase unlocks the next 100-level batch!
        - **Diamonds packs** (using `HuntCoinEconomy.COINS_PER_DIAMOND = 1_000`):
          - `+1 💎` for `1,000 Coins` (`testTag("shop_buy_diamond_1")`)
          - `+5 💎` for `5,000 Coins` (`testTag("shop_buy_diamond_5")`)
          - Disable gracefully when `coins < cost`.
      - **Section 4 — Real-Money Store (Future Play Billing — Placeholder Only):**
        - Clear `"Coming Soon"` badge & subtitle (no fake purchase success button / no dead-end purchase logic).
        - Preview pack rows/cards for **Coins**, **Stars**, and **Diamonds** marked disabled `"Coming Soon"` so Google Play Billing can be integrated later cleanly.
    - `app/src/main/res/values/strings.xml`
      - Add descriptive string resources for Shop labels, rates, countdown text, and Coming Soon copy.
  - **Done when:** Hunt tab has a full-width `Shop` button below the cards, tapping it opens `ShopScreen` showing `xyz/450 ★` + Coins + Diamonds + 24h `+500 Coins` claim + Coin-to-Star/Diamond purchases + disabled `"Coming Soon"` real-money store preview.

- [x] **Step 5: Build & test verification**
  - Run `compile_applet`.
  - Run pure JVM tests:
    `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"`
  - Confirm zero leftover `"starts with"` clue strings and zero coin-buying controls left on the Levels tab.
  - Report final summary cleanly without bumping release versions or touching signing configs.

---

## Progress Log

- _2026-12-19:_ Initial `plan.md` created for clue format update (`starts with ...` → `(N)`), moving coins/stars economy out of Levels tab into a dedicated Hunt-tab Shop screen with Diamonds (`1 = 1,000 coins`), 24-hour `+500 coins` daily claim, and real-money `"Coming Soon"` store placeholder.
- _2026-12-19 (Step 1 Complete):_ Replaced `startsWithHint` (`"· starts with X"`) with `letterCountHint` (`"(N)"`) across `OfflineLexicon.kt` and `WordClueEnricher.kt` (preserving definition preference over loose synonyms and 2-synonym Datamuse clues), updated clue assertions in `PuzzleEngineTest.kt`, confirmed zero `"starts with"` / `startsWithHint` matches in `app/src/main/`, and verified `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"` passed. Ready for **Step 2**.
- _2026-12-19 (Step 2 Complete):_ Added `COINS_PER_DIAMOND = 1_000`, `DAILY_FREE_COINS = 500`, `DAILY_CLAIM_COOLDOWN_MS = 86_400_000L`, and cooldown helpers to `HuntCoinEconomy`; added `diamonds` and `lastDailyCoinsClaimMs` to `ReadingPreferences` and DataStore `PreferencesRepository` with atomic `purchaseDiamonds` and `claimDailyFreeCoins`; added `shopFeedbackMessage`, `purchaseBonusStars`, `purchaseDiamonds`, and `claimDailyFreeCoins` to `LexiHuntViewModel` (keeping `buyBonusStars` delegating cleanly); added `huntCoinEconomy_diamondsAndDailyClaimCooldownBoundaries` unit test. Verified `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"` passed. Ready for **Step 3**.
- _2026-12-19 (Step 3 Complete):_ Removed the coin balance and `+1 ★ (100)` buy bar (`buy_bonus_star_button`, `coins`, `onBuyBonusStars`, `showBuyStarBar`, and unused `MonetizationOn` import) from `NativeLevelsGrid.kt`, updated callers in `HomeScreen.kt` and `LexiHuntApp.kt`, and kept the active batch star progress indicator (`levels_batch_star_progress`) including bonus stars intact. Confirmed zero leftover coin-buy bar references across those files and verified `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"` passed. Ready for **Step 4**.
- _2026-12-19 (Step 4 Complete):_ Added `ROUTE_SHOP` and wired `ShopScreen` in `LexiHuntApp.kt`, added a full-width tactile clay `Shop` button (`open_shop_button`) below Hunt mode cards in `HomeScreen.kt`, created `ShopScreen.kt` (balance tiles for Batch Stars / Coins / Diamonds, 24h `+500 Coins` daily claim with live countdown ticker, `+1/+5/+10 ★` and `+1/+5 💎` coin packs with snackbar feedback, and disabled `"Coming Soon"` real-money store preview), and added Shop string resources to `strings.xml`. Verified `compile_applet` + `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"` passed. Ready for **Step 5**.
- _2026-12-19 (Step 5 Complete — Plan Finished):_ Final `compile_applet` and pure JVM unit tests (`PuzzleEngineTest`, `CdnPackManagerTest`, `ExampleUnitTest`) passed. Verified zero leftover `"starts with"`/`startsWithHint` clue strings in `app/src/main/`, zero coin-buying controls in `NativeLevelsGrid.kt`, and `applicationId` (`com.english.thewordhunt`), `namespace` (`com.example`), `versionCode` (`1`), `versionName` (`1.0`), `isMinifyEnabled` (`false`), and `app_name`/`metadata.json` (`The WordHunt`) remain intact and synced.
