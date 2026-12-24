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
