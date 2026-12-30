# The WordHunt — Online Tab & Multiplayer Discussion Notes

> **Status:** Active design discussion (no Firestore/code changes made yet).  
> **Context:** App is currently tested via GitHub release APK with no other live users, so we are redesigning the Online & Multiplayer system and Firestore database cleanly from scratch while keeping the existing Firebase Project ID (`gen-lang-client-0530616075`).

---

## 1. Firebase Setup & Current File Inventory

### Current Firebase Project & IDs
- **Project ID:** `gen-lang-client-0530616075` *(unchanged)*
- **Project Number:** `250436442408`
- **Storage Bucket:** `gen-lang-client-0530616075.firebasestorage.app` *(optional, not needed when using bundled avatar illustrations)*
- **Android Package (`applicationId`):** `com.english.thewordhunt`
- **Android App ID (`mobilesdk_app_id`):** `1:250436442408:android:9b56fc13c233824b67581d`
- **Auth Provider:** Google Sign-In (`CredentialManager` using auto-generated `default_web_client_id` from Web OAuth Client `client_type: 3`)
- **SHA-1 / SHA-256:** Both Debug and Release keystore fingerprints must be registered under Android App in Firebase Console.

### New Firestore Database Choice
- **Database ID:** **`(default)`** *(Spark free plan creates `(default)` automatically; named databases require Blaze)*
- **Recommended Region (India + Western countries):** **`eur3` (Europe Multi-Region)** — balanced latency across Europe/UK (`~20–50ms`), US East (`~80–110ms`), US West (`~140–170ms`), and India (`~110–140ms`), plus multi-region reliability. *(Alternative single-region: `europe-west1` or `europe-west3`.)*
- **Note on Play Store Global Reach:** A single `(default)` database serves players worldwide (no country-specific DBs needed; separate DBs would break cross-country invites & global leaderboards).
- **Security Mode at Creation:** Start in **Production mode (locked)**; apply new strict `firestore.rules` once schema is finalized.

### Repository Firebase Files (6 files)
1. `app/google-services.json` *(restored in GitHub Actions via `GOOGLE_SERVICES_JSON` secret)*
2. `app/src/main/res/values/firebase_applet_config.xml` *(holds `firestore_database_id`)*
3. `firebase.json` *(maps database ID → `firestore.rules`, local emulator port `8085`)*
4. `firestore.rules` *(security rules)*
5. `firebase-blueprint.json` *(documentation blueprint)*
6. `firestore.test.js` *(local emulator rules tests)*
*(Optional 7th file later: `firestore.indexes.json` for leaderboard/compound queries.)*

### Checklist When Switching App to `(default)` (After Design Locks)
- [ ] Update `app/src/main/res/values/firebase_applet_config.xml` (`firestore_database_id` → `(default)`)
- [ ] Update `firebase.json` (`"database": "(default)"`)
- [ ] Update `FirestoreErrorHandler.kt` (`FirebaseFirestore.getInstance()` when `(default)`)
- [ ] Replace `firestore.rules`, `firebase-blueprint.json`, and `firestore.test.js` with the clean new schema (remove legacy dead fields: `pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*`, etc.)
- [ ] Verify Google Sign-In enabled + Debug/Release SHA-1 added in Firebase Console

---

## 2. Locked Phase 1 Online Decisions

### A. Modes Included (and Deferred)
- **Deferred (Not at Launch):** **Quick Duel / Random Matchmaking** — skipped because initial player count is small; avoids empty queues. Can be added later.
- **Included — 3 Core Pillars:**
  1. **Global Challenge** *(Daily solo async challenge — works even with 1 player)*
  2. **PvP (`1v1` Friend Duel)**
  3. **TvT (`2v2` Team vs Team)** *(to be discussed after 1v1 is locked)*

### B. Invite & Joining Flow (Kept Simple)
- **Locked:** **`@username` search + Invite + Room Code** only.
- **Rejected as extra complexity for Phase 1:** Share Links / WhatsApp Deep Links / QR Code / Club rooms.

### C. Google Sign-In & Cloud Restore
- Signing in with Google automatically restores offline progress:
  - Campaign Levels, Stars, Mastery tiers
  - Coins & Diamonds
  - 30-day Monthly Calendar state
  - Reading Themes & Reading Fonts

### D. Player Profile (No Image Uploads)
- **Display Name**
- **`@username`** (unique lowercase handle)
- **PFP (Avatar):** Bundled **in-app clay illustrations** *(no Firebase Storage, no upload permissions, no moderation needed)*
- **Rank Badge** *(formula to be finalized)*

---

## 3. 1v1 Friend Duel — Sticky Single-Clue "Buzzer Duel" Design

### Core Match Flow (User Proposal)
1. **Before inviting:** Host selects the **difficulty level (`LV 0–10`)**.
2. **Invite:** Host searches friend by `@username` and sends invite (showing difficulty level).
3. **Accept / Decline:** Friend accepts or declines.
4. **Match Start:** On accept, both players receive the **exact same passage and clues** (loaded from CDN/local cache — `0` Firestore reads for passage text).
5. **Gameplay Screen:**
   - Normal game page layout with an **increasing `mm:ss` timer** (runs 100% locally using `startsAtMs`).
   - **Single Sticky Clue Header:** Instead of showing all clues at once, **one clue at a time** is pinned in the game header for both players simultaneously.
   - When a player finds the word, the opponent gets notified (without spoiling which word unless moving to next clue).
   - **Advancing:** After one player finds the word, **give the opponent a `5-second` extra grace window** *(user idea — see Section 4 below!)* before advancing to the next clue.
   - **Per-Clue Evaluation:** Accuracy, timing, assists, and other factors are evaluated **per clue/round** rather than relying solely on a single global final accuracy. Each player's end result depends on their per-clue performance (found vs missed, accuracy, speed, assists).
6. **Assists Economy (Diamond Sink):**
   - Starting/free assists match the **Hunt tab** count for that difficulty `LV`.
   - Extra assists cost **doubling Diamonds** instead of watching ads.
   - Hints stay **private** (visible only to the player who used them).

### Strengths of This Design
- True real-time head-to-head tension on the **exact same clue**.
- Clean, uncluttered mobile header (only 1 clue visible).
- Both players progress together (`Clue 1 → 2 → ... → N`) and finish together — zero dead waiting time.
- Strong comeback potential — one bad/missed clue does not ruin the entire match.
- Natural, non-annoying **Diamond Sink** aligned with the economy triangle (`Hunt = Coins`, `Levels = Diamonds`, `Online = Diamond Sink`).

---

## 4. Deep Dive: Spam-Tap vs Low-Accuracy vs `5-Second` Grace Window *(Open Discussion)*

### The Core Problem Raised by User
- *"Why add a harsh lockout freeze on spam-taps when low accuracy already lowers that player's points?"*
- *"Wait — what if a low-accuracy spam-tapper keeps advancing clue-by-clue while the careful player never even gets to find the word?"*

### Concrete Example of What Breaks Without Protection
- Without a grace window:
  - **Player A** spam-taps 30 random words on Clue #1 and hits the answer → gets low accuracy points (e.g. `15 pts`).
  - Clue #1 closes immediately → **Player B** (who was reading cleanly) gets **`0 pts`**.
  - Over 10 clues: Player A = `150 pts`, Player B = **`0 pts`**. Low accuracy alone didn't save Player B because Player A *denied* Player B the chance to answer!

### Why the User's `5-Second` Grace Window Solves This Beautifully
- When **Player A** finds the clue, a **`5-second` countdown** opens for **Player B** to also find the word before moving to the next clue:
  - If **Player B** finds it inside those `5s` with clean accuracy → Player B earns **full clean-find points** (e.g. `100 pts`), easily beating Player A's spam score (e.g. `25 pts`)!
  - Even without harsh lockout freezes, spam-tapping becomes **self-defeating**: Player A gets low points **and** tips off Player B that 5s remain to claim full points!
- **Self-Balancing Rule Proposed by User — Mistake-to-Rival Bonus Time *(Locked Concept!)*:**
  - Instead of harsh freeze lockouts, **Player 1's wrong taps directly give Player 2 extra time** to make a clean find:
    - Clean find (`0` wrong taps) → **`5s`** grace window for rival.
    - Each wrong tap by first finder → **`+2s` bonus time** added to rival's window *(example cap: **`15s–20s`** max so rounds never stall)*.
    - Example: `0` mistakes = `5s` · `1` = `7s` · `2` = `9s` · `5+` = `15s` (capped).
  - **Psychology:** Every player naturally avoids random tapping because sloppy guesses literally help their rival win the clue cleanly *and* lower their own per-clue accuracy score.
  - **Zero extra Firestore cost:** `wrongTaps` is already sent inside the single round-claim write (`graceSeconds = min(20, 5 + wrongTaps * 2)`).
  - **Fun live UX:** First finder sees *"Found! Rival gets +Xs bonus time"*; rival sees *"Rival found! Ys left for a clean steal!"*.
  - **Harsh Lockout Freeze:** Not needed (optional tiny `0.4s` double-tap debounce only).
  - *(Edge case check: Bonus cap at `15s–20s` prevents trolling/stalling if someone taps 100 wrong words; if both spam, low accuracy shrinks both scores.)*

---

## 5. Firestore Read / Write Estimate (Spark Free Tier)

> **Spark Free Tier Quota:** `50,000` Reads/day · `20,000` Writes/day · `20,000` Deletes/day.

### Estimated Cost per `10`-Clue 1v1 Match
- **Pre-match (`@username` search + invite + accept + room create):** `~5–8` reads, `~4` writes
- **Passage & Clues:** **`0` Firestore reads** *(loaded from CDN/local cache using shared spec/seed)*
- **Increasing `mm:ss` Timer:** **`0` Firestore writes/sec** *(computed locally from `startsAtMs`)*
- **Per-Clue Gameplay (with `5s` grace window):**
  - Up to `2` round-claim writes per clue (Player A + Player B if within 5s) → max `20` writes total across 10 clues
  - Real-time snapshot delivery → max `~20–40` reads total
  - *(Idle heartbeat optional at `30s` intervals only)*
- **Match End & Cleanup:** `~3` writes, `~4` reads
- **Total per Full 10-Clue 1v1 Match:**
  - **~`25–30` Writes** → **`~650+` full matches/day FREE** on Spark!
  - **~`35–55` Reads** → **`~900+` full matches/day FREE** on Spark!

### Technical Guard: Simultaneous Find Race Condition
- Use a **Firestore Transaction** when claiming `firstFinderUid` for Round `i` so whoever hits the server first accurately wins the first-find stamp; the second player's write records their `graceFind` result within the 5-second window (`serverTimestamp` / `graceEndsAtMs`).

---

## 6. Newly Locked 1v1 Decisions (Latest Turn)
- **Match Winner Rule:** **Direct Total Per-Clue Points** *(sum of each clue's points — clear live climb, rewards both finding clues and accuracy/speed)*.
- **Assists in 1v1:** **`Revealer` = OFF**. Only **Hint** and **Clue Helper** remain (free Hunt-level allowance + doubling **Diamonds** for extras).
- **Pre-Invite Options:** Host chooses **Difficulty (`LV 0–10`) + Topic** before sending invite.
- **Rewards Philosophy:** Separate Online reward pool offering higher **Coins & Diamonds** to attract players to the Online tab.
  - **CRITICAL Anti-Farm Guardrail (Friend-Invite Protection):** Without caps, one user with two accounts/phones could forfeit repeatedly to mint infinite Diamonds & Coins. Must add:
    1. Daily cap on rewarded friend duels (e.g. `3–5`/day; unlimited unrewarded matches after cap)
    2. Per-opponent daily reward cap (e.g. `1–2`/day vs the same friend)
    3. Minimum genuine-play check (no instant-forfeit payouts)
    4. Keep extra assists **Diamond-sinked** (or make bigger Diamond wins stake-backed) so total economy stays balanced.

## 7. TvT (Team vs Team) — Unified With PvP Rules *(Locked Direction)*
- **Same Core Engine:** Exact same sticky single-clue flow, `LV 0–10` + Topic pre-invite setup, `Revealer = OFF`, Hint & Clue Helper (`Hunt` free allowance + doubling **Diamonds**), **Mistake-to-Rival Bonus Time**, and **Total Per-Clue Points** winner rule as 1v1 PvP.
- **How Team Scoring Works (Clean & Parity-Safe):**
  - Each clue has **max 1 score lock per team** (not 1 per player, so no double-stacking).
  - Whichever member of **Team A** finds the clue first locks **Team A's score** for that clue and starts the **grace window** for **Team B** (all Team B members race to find it before the window closes).
  - Whichever member of **Team B** finds it first inside that window locks **Team B's score** for that clue.
- **Anti-Spam Guard for Teams *(Locked)*:** Every member on a team is a finder — **any member's find** scores for the whole team (max 1 lock/team/clue), and **any member's wrong tap** adds capped bonus time (`teamWrongTaps`) for the rival team!
- **Schema Bonus:** Modeling both PvP (`1v1`) and TvT (`2v2`+) with `teamA` / `teamB` arrays lets **one unified Firestore structure and rule set** power both modes!
- **TvT Firestore Read/Write Estimate (10 clues, 4 players):**
  - Still max **2 team-claim writes per clue** → **`~25–35` writes/match** (`~570+` free matches/day on Spark)
  - 4 listeners → **`~90–120` reads/match** (`~400+` free matches/day on Spark)

### Locked Vs-Mode Core Rules Summary (PvP & TvT)
- **Passage Format:** **Single shared paragraph** (chosen `LV 0–10` + Topic; `0` Firestore passage reads).
- **Clue Flow:** **1 sticky clue at a time** in the header; both teams race together across clues.
- **Timer & Wrong-Tap Rule:** Per-clue max timer + rival grace window both scale with rival `teamWrongTaps`, **with hard caps on both counted wrong taps AND timer duration** *(proposed concrete numbers to confirm: `5s` base grace + `2s`/wrong tap capped at `5` taps → max `15s` grace; `60s`–`90s` hard per-clue AFK cap)*.
- **Assists:** `Revealer` = **OFF**; Hint & Clue Helper = Hunt free allowance + doubling **Diamonds** for extras.
- **Winner:** **Direct Total Per-Clue Points (Sum)**.
- **Rewards:** Separate higher Online **Coins + Diamonds** pool *(protected by daily & per-opponent anti-farm caps + minimum play check)*.

## 8. Open Decisions Still To Discuss

### Minor Tuning Constants (PvP & TvT — Quick Confirm Later)
1. Exact **grace cap** & **counted wrong-taps cap** (e.g. `5s` base, `+2s/tap`, cap `5` taps / `15s` grace; per-clue hard cap `60s` or `90s`).
2. Exact **Diamond extra assist prices** (e.g. `1 → 2 → 4 → 8 💎`) and whether extra Diamond assists carry a per-clue score penalty.
3. Exact **Coin + Diamond reward table** & daily anti-farm caps (e.g. `3–5` rewarded wins/day, `1–2`/day per same friend).

### Next Pending Sections
- **Global Challenge (Daily):** Separate discussion (`1 try/day` vs Diamond retry, zero-assist vs assists allowed, leaderboard size & rewards).
- **Rank Badge Formula:** Campaign Stars vs Online Wins vs Global Challenge points (or combined).
- **Final Clean Firestore Schema + `firestore.rules` + `firebase-blueprint.json` + Switch to `(default)`.**

---

## 9. Rewarded Ads Security & Hardening Checklist

> **Current Stage:** Development / Testing using Google official test ad unit (`BuildConfig.ADMOB_TEST_MODE = true`). No `functions/` backend deployed yet.

### Summary of 6 Core Threats & Action Status

1. **Client-Side Callback Spoofing / Hooking (Frida, Xposed, Memory Patching)**
   - **Risk:** Rooted/modded device attacker can hook `onUserEarnedReward` or force local state to grant free hints/unlocks without watching an ad.
   - **Status:** ⏳ **Deferred to Play Store Launch**
   - **Planned Solution:** Add **AdMob Server-Side Verification (SSV)** with a Cloud Function endpoint (ECDSA signature verification) for sensitive/leaderboard rewards (Daily Challenge assists, streak recovery, coins/diamonds/cosmetic unlocks). Keep normal offline Hunt assists lightweight.

2. **APK Repacking / Patching**
   - **Risk:** Attacker decompiles/patches APK to skip ad-show or force reward grants to `true`.
   - **Status:** 🟡 **Partially Done**
   - **Done Now:** `isMinifyEnabled = true` (R8 code shrinking/obfuscation) is enabled for `release` builds in `app/build.gradle.kts`.
   - **Deferred to Play Store Launch:** Enable/verify `isShrinkResources = true` (after auditing dynamic resource lookups), maintain strict Play App Signing hygiene, and add **Play Integrity API** gating on sensitive economy/leaderboard actions (without blocking offline reading).

3. **Network / DNS / AdGuard Blocking + "Fail = Reward" Bug**
   - **Risk:** AdGuard, Private DNS, or adblockers block ads; granting a fallback reward in `onAdFailedToLoad` creates infinite free rewards.
   - **Status:** ✅ **Done**
   - **Implemented:** `RewardedAdManager.kt` never grants rewards on load/show failure; `AdBlockDiagnostics` + `AdIssueDialog` show a polite Retry popup (plus Private DNS / AdGuard hint and Network Settings shortcut).

4. **Intent / Activity / State Replay (Duplicate Rewards)**
   - **Risk:** Config changes, lifecycle races, or duplicate callbacks claim multiple rewards from a single ad view.
   - **Status:** ✅ **Client Done** · ⏳ **Server Idempotency Pending**
   - **Done Now:** `rewardedAd = null` immediately before `ad.show()`, `isShowing` guard, and atomic one-time `RewardShowCycleGuard` (`AtomicBoolean` ensuring at most one terminal outcome—reward, close, or failure—per ad cycle).
   - **Deferred to Play Store Launch:** Backend unique `transaction_id` / nonce idempotency check inside SSV Cloud Function.

5. **Fake / Emulator / Modified SDK Traffic**
   - **Risk:** Unauthorized clients hit backend/Firestore reward endpoints directly to forge claims.
   - **Status:** ⏳ **Deferred to Play Store Launch**
   - **Planned Solution:** Enable **Firebase App Check** (debug provider for testing, Play Integrity provider for release; dependencies are currently commented out in `app/build.gradle.kts`), tighten `firestore.rules` to block direct client self-writes on economy/unlock/ad-cap fields, and verify SSV signatures. *(Note: Daily Challenge `8/day` and Monthly Calendar `3/day, 15/cycle` caps are currently local DataStore and should move server-side for tamper resistance.)*

6. **Multi-Account / Claim-Spamming**
   - **Risk:** Rapid taps or multi-account abuse spam `claimReward` to inflate economy or bypass limits.
   - **Status:** ✅ **Client Cooldown & Caps Done** · ⏳ **Server Rate Limits Pending**
   - **Done Now:** Client-side `RewardCooldownTracker` (`3s` cooldown after each claimed reward), plus local caps (`8/day` on Daily Challenge, `3/day` & `15/cycle` on Monthly Calendar recovery).
   - **Deferred to Play Store Launch:** Server-enforced per-user/per-minute rate limits, server-timestamp cooldowns, and suspicious claim-spike logging/review.

