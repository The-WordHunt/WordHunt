# The WordHunt — Clean Firebase `(default)` Rebuild, Google OAuth & Online System Plan

> **Purpose:** Step-by-step execution plan for another workspace to cleanly **rewrite the Firebase layer on the new `(default)` Firestore database** (same Project ID `gen-lang-client-0530616075`) and implement the redesigned **Google OAuth Profile, Cloud Restore, Unified PvP/TvT Sticky Single-Clue Buzzer Duel, and Online Tab**.  
> **Reference Notes:** Read **`onlinetabdiscussion.md`** alongside this file for full design reasoning, Spark read/write estimates, and anti-farm notes.  
> **Previously Completed Baseline (Do NOT Revert):** Topics CDN cache-first loading & stitching (`TopicsPackLoadingTest.kt`), Tier 1 RAM optimization + `freqRankMap` compaction (`RamOptimizationTest.kt`), 30-day Monthly Calendar, Levels scaling, Reading Themes/Fonts pickers, and Settings Offline Dictionary downloader are all already completed and passing.

---

## Mandatory Safety & Compatibility Rules
- **Keep unchanged:**
  - Firebase **Project ID:** `gen-lang-client-0530616075` (Project Number `250436442408`)
  - **`applicationId`:** `com.english.thewordhunt` · **`namespace`:** `com.example`
  - `signingConfigs`, `debug.keystore` / `debug.keystore.base64`, `.github/workflows/*.yml` (`GOOGLE_SERVICES_JSON` secret restore)
  - `Hunt LV 0–10` Coin ranges (`20–60c` → `100–300c`)
  - Settings `+10,000 Coins · +20 Diamonds` testing boost button (retain until pre-release cleanup)
  - Existing **local DataStore keys** & offline gameplay progress formats (users who haven't signed in keep their local progress cleanly)
- **New Database Target:**
  - Firestore Database ID: **`(default)`** *(replaces old `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`)*
  - Region: **`eur3`** (Europe Multi-Region — balanced for India + Europe + US)
  - Firebase Plan: **Spark (Free)** (`50k` reads/day, `20k` writes/day) — design all listeners/writes lean, no Cloud Functions assumed.
- **No live users yet:** Old Firestore collections & legacy dead fields (`pureReadCampaignLevelsBits`, `pureReadCount`, `checkInStreakDay`, `weeklyDiamondConversionsUsed`, `diamondConversionWeekKey`) are **removed completely** in the rewrite.
- **Do NOT bump release version numbers** during intermediate steps.
- **Never commit/hardcode raw API keys or service-account JSON.**

---

## Target Clean Firestore Schema (`(default)`)

> Single unified model powers **both `PvP (1v1)` and `TvT (2v2+)`** via `teamA` / `teamB` arrays. No Firebase Storage needed (avatars are bundled in-app illustrations).

1. **`users/{uid}`** *(private, owner read/write only — `list: false`, `delete: false`)*
   - Identity & Profile: `uid`, `email`, `username` (`@handle`), `displayName` (1–24 chars), `avatarId` (in-app illustration key, e.g. `avatar_owl`), `rankTier` / `onlinePoints`, `wins`, `losses`, `draws`, `schemaVersion`
   - Offline Restore State: `journeyLevel`, `completedCampaignLevelsBits`, `masteryDiamondLevelsBits`, `campaignLevelStarsPacked`, `campaignLevelMasteryPacked`, `campaignLevelAttemptsJson`, `unlockedCampaignBatches`, `huntTopicTiers`, `coins`, `diamonds`, `streakDays`, `lastPlayedEpochDay`, `totalSolved`
   - Reading Cosmetics & 30-Day Calendar: `ownedReadingThemes`, `activeReadingThemeId`, `ownedReadingFonts`, `activeReadingFontId`, `monthlyCycleNumber`, `monthlyCycleStartEpochDay`, `monthlyClaimedDays`, `monthlyLastClaimEpochDay`
   - Daily / Online Anti-Farm Tracking: `dailySolvedDate`, `dailyStreak`, `dailyBestAccuracyPct`, `dailyBestSeconds`, `onlineRewardDate`, `onlineRewardWinsToday`, `onlineRewardOpponentsToday` (map of `opponentUid -> count`, small bounded size)
   - Meta: `lastDeviceId`, `createdAt`, `updatedAt`
2. **`usernames/{normalizedUsername}`** *(signed-in read, atomic create, owner delete, `update: false`)*
   - `uid`, `username`, `displayName`, `avatarId`, `rankTier`, `createdAt`
3. **`invites/{inviteId}`** *(only `fromUid` or `toUid` read/update)*
   - `roomId`, `fromUid`, `fromUsername`, `fromAvatarId`, `toUid`, `toUsername`, `mode` (`PVP_1V1` | `TVT_2V2`), `difficultyLevel` (`0..10`), `topicId`, `teamSlot` (`A` | `B`), `status` (`PENDING` | `ACCEPTED` | `DECLINED` | `EXPIRED` | `CANCELLED`), `expiresAtMs`, `createdAt`, `updatedAt`
4. **`roomCodes/{roomCode}`** *(exact 6-char `get` only, `list: false`)*
   - `roomId`, `hostUid`, `roomCode`, `mode`, `status`, `createdAt`, `updatedAt`
5. **`rooms/{roomId}`** *(only `memberUids` or `invitedUids`)*
   - Unified PvP/TvT header: `roomCode`, `hostUid`, `mode` (`PVP_1V1` | `TVT_2V2`), `status` (`LOBBY` | `LOADING` | `COUNTDOWN` | `IN_PROGRESS` | `COMPLETED` | `CANCELLED`), `difficultyLevel` (`0..10`), `topicId`, `memberUids`, `invitedUids`, `teamA`, `teamB`
   - Passage & Round Sync: `passage` (compact CDN spec: `sourceType`, `packId`, `segmentIds`, `targetWordCount`, `difficultyLevel`, `displayMode`, `seed`, `sha256Hint`, `sharedClues`), `passageHash`, `totalRounds`, `currentRoundIndex`, `roundStartedAtMs`, `roundGraceEndsAtMs`, `roundFirstTeam` (`A` | `B` | null), `teamAPoints`, `teamBPoints`, `winnerTeam` (`A` | `B` | `DRAW` | null), `startsAtMs`, `endedAtMs`, `createdAt`, `updatedAt`
6. **`rooms/{roomId}/players/{uid}`** *(denormalized `memberUids` for non-`get()` list rules)*
   - `uid`, `memberUids`, `username`, `displayName`, `avatarId`, `team` (`A` | `B`), `ready`, `passageHashVerified`, `totalPoints`, `roundsWon`, `totalFound`, `totalMistakes`, `hintsUsed`, `clueHelpersUsed`, `lastHeartbeatMs`, `disconnected`, `forfeited`, `createdAt`, `updatedAt`
7. **`rooms/{roomId}/rounds/{roundIndex}`** *(one lean doc per clue, written max 1× per team via transaction)*
   - `roundIndex`, `memberUids`, `teamALocked`, `teamAFinderUid`, `teamAPoints`, `teamAWrongTaps`, `teamAAssistsUsed`, `teamAElapsedMs`, `teamAClaimedAtMs`, `teamBLocked`, `teamBFinderUid`, `teamBPoints`, `teamBWrongTaps`, `teamBAssistsUsed`, `teamBElapsedMs`, `teamBClaimedAtMs`, `graceSecondsGranted`, `rivalTeamWithGrace`, `closed`
8. **`dailyChallenges/{utcDateKey}/entries/{uid}`** *(for Global Challenge — finalize rules in Step 8)*
   - `uid`, `username`, `displayName`, `avatarId`, `rankTier`, `score`, `accuracyPct`, `hintsUsed`, `elapsedSeconds`, `submittedAt`

---

## Locked Vs-Mode Rules (PvP `1v1` & TvT `2v2`)
- **No random Quick Duel matchmaking** in Phase 1 (revisit once player base grows).
- **Invite flow kept simple:** `@username` search + Invite + 6-char Room Code *(no Share Links/QR/Clubs)*.
- **Pre-invite setup:** Host picks **`LV 0–10` + `Topic`** before inviting; friend sees both on the invite card before Accept/Decline.
- **Passage format:** **Single shared paragraph** loaded from CDN/local cache (`0` Firestore text reads; SHA-256 verified).
- **Sticky single-clue header:** Only **1 clue at a time** is pinned in the header; both teams race together `Clue 1 → 2 → ... → N`.
- **Mistake-to-Rival Bonus Time (Self-balancing anti-spam):**
  - When Team A locks a clue first, Team B gets a **grace window** that grows with Team A's wrong taps on that clue (`teamWrongTaps`), **capped on both counted wrong taps and total duration**.
  - Default tuning constants (keep centralized in one config object for easy adjustment):
    - `BASE_GRACE_SECONDS = 5`
    - `BONUS_SECONDS_PER_WRONG_TAP = 2`
    - `MAX_COUNTED_WRONG_TAPS = 5` *(→ max grace window `15s`)*
    - `MAX_ROUND_SECONDS = 60` (LV 0–5) / `90` (LV 6–10) *(hard AFK/stuck auto-advance cap)*
  - In **TvT**, every member is a finder: any member's find scores for the whole team (**max 1 lock per team per clue**), and any member's wrong tap counts into `teamWrongTaps` for the rival team's grace time.
- **Assists (`Diamond Sink`):** **`Revealer` = OFF**. Only **Hint** and **Clue Helper** are enabled — starting free allowance equals Hunt tab for that `LV`, extras cost **doubling Diamonds** (`1 → 2 → 4 → 8 💎` default; keep configurable). Hints remain private to the player who used them.
- **Winner & Score:** **Direct Total Per-Clue Points (Sum)** (`basePts × accuracyFactor + cleanFirstBonus - extraAssistPenalty`).
- **Rewards & Anti-Farm:** Separate higher Online **Coins + Diamonds** reward pool, protected by:
  - Daily rewarded-win cap (e.g. `5` wins/day; unlimited unrewarded matches after)
  - Per-opponent daily reward cap (e.g. `2` wins/day vs same friend)
  - Minimum genuine-play check (no instant-forfeit payouts)
- **Timer (`mm:ss`):** Increasing `mm:ss` computed locally from `room.startsAtMs` (`0` Firestore writes/sec). Heartbeat kept light (`25–30s` idle only).

---

## Stepwise Implementation Plan

- [x] **Step 1 — Switch Firebase Config to `(default)` & Verify Google OAuth Plumbing**
  - **Files:**
    - `app/src/main/res/values/firebase_applet_config.xml`
    - `firebase.json`
    - `app/src/main/java/com/example/data/remote/firebase/FirestoreErrorHandler.kt`
    - `app/src/main/java/com/example/data/remote/firebase/AuthRepository.kt` *(verify only; keep `CredentialManager` `GetSignInWithGoogleOption` + `default_web_client_id`)*
  - **Changes:**
    - Set `firestore_database_id` to `(default)` in `firebase_applet_config.xml` and `"database": "(default)"` in `firebase.json`.
    - Update `FirestoreDatabaseProvider.get(context)` so `(default)` uses `FirebaseFirestore.getInstance()` cleanly (falling back to named `getInstance(dbId)` only if non-default).
    - Verify `AuthRepository` handles missing `default_web_client_id`, `DEVELOPER_ERROR` (SHA-1 mismatch), network offline, and cancel cleanly with clear user-facing errors.
    - **Prerequisite check note:** Confirm user has enabled **Google Sign-In** in Firebase Console (`gen-lang-client-0530616075`) and added both **Debug & Release SHA-1/SHA-256** fingerprints for `com.english.thewordhunt`.
  - **Acceptance:** App builds and targets `(default)` DB; Google Sign-In code path is clean with zero hardcoded keys.

- [x] **Step 2 — Rewrite `firestore.rules`, `firebase-blueprint.json`, `firestore.indexes.json` & `firestore.test.js`**
  - **Files:**
    - `firestore.rules`
    - `firebase-blueprint.json`
    - `firebase.json` *(wire `indexes` if created)*
    - `firestore.indexes.json` *(new — optional if using compound leaderboard queries)*
    - `firestore.test.js`
  - **Changes:**
    - Rewrite `firestore.rules` from scratch matching the **Target Clean Firestore Schema** above:
      - Drop all legacy dead fields (`pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*`, old `stakeCoins`/`rakePercent`/`stakeLedger` complexity).
      - Add strict validators for `users/{uid}` (including `avatarId`, `rankTier`, `wins`/`losses`/`draws`, `onlineReward*`), `usernames`, `invites` (with `difficultyLevel`, `topicId`), `roomCodes`, `rooms` (with `currentRoundIndex`, `totalRounds`, `teamAPoints`, `teamBPoints`), `rooms/{id}/players`, `rooms/{id}/rounds/{roundIndex}` (write-once-per-team transaction guard!), and `dailyChallenges/{utcDateKey}/entries/{uid}`.
      - Keep default-deny catch-all, `isSignedIn()`, `request.auth.uid` ownership checks, timestamp bounds, and lean CEL expression counts well under the 1,000 limit.
    - Update `firebase-blueprint.json` and rewrite `firestore.test.js` covering: owner-only user read/write, username atomic claim uniqueness, invite privacy, room code exact-get only, round write-once-per-team enforcement, non-member denial, and daily challenge entry validation.
  - **Acceptance:** Clean rules pass all emulator tests (if emulator/node available) and stay syntactically valid for deployment via `firebase deploy --only firestore:rules` (or `deploy_firebase` tool).

- [x] **Step 3 — Clean Cloud Sync & Profile Restore (`avatarId`, `displayName`, `rankTier`)**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/firebase/CloudSyncRepository.kt`
    - `app/src/main/java/com/example/domain/engine/CloudSyncMerger.kt`
    - `app/src/main/java/com/example/domain/model/GameModels.kt`
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt`
    - `app/src/main/java/com/example/ui/CloudSyncUiState.kt`
    - `app/src/test/java/com/example/CloudSyncAndBitsetTest.kt`
  - **Changes:**
    - Add bundled **in-app avatar catalog** (e.g. `AvatarCatalog` with 6–10 crisp vector/clay illustration IDs — generate art via `generate_image` or clean vector drawables if new assets are desired; zero Storage uploads).
    - Add `avatarId`, `displayName`, `rankTier`, `wins`, `losses`, `draws`, `onlineRewardDate`, `onlineRewardWinsToday`, `onlineRewardOpponentsToday` to local preferences (backward-compatible defaults) and `CloudSyncRepository` / `CloudSyncMerger`.
    - Remove dead writes of `pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*` from `CloudSyncRepository`.
    - Ensure Google Sign-In restores Levels, Stars, Mastery, Coins, Diamonds, 30-day Monthly Calendar, Reading Themes/Fonts, `@username`, `displayName`, `avatarId`, and Rank stats cleanly (preserving conflict prompt when offline local vs cloud diverge).
  - **Acceptance:** `CloudSyncAndBitsetTest` passes with new profile fields + backward compatibility for existing DataStore entries.

- [x] **Step 4 — Pure Kotlin Vs-Mode Round Engine & Anti-Farm Reward Rules**
  - **Files:**
    - `app/src/main/java/com/example/domain/engine/MultiplayerScoring.kt`
    - `app/src/main/java/com/example/domain/engine/MultiplayerPassageBuilder.kt`
    - `app/src/main/java/com/example/domain/model/GameModels.kt` *(centralize `VsModeConstants`)*
    - `app/src/test/java/com/example/MultiplayerScoringTest.kt`
    - `app/src/test/java/com/example/MultiplayerPassageBuilderTest.kt`
  - **Changes:**
    - Replace legacy single-race coin-stake scoring with the **per-clue sticky buzzer engine**:
      - `graceSecondsFor(teamWrongTaps)` → `(5 + teamWrongTaps.coerceAtMost(5) * 2).coerceAtMost(15)` (configurable constants).
      - `maxRoundSecondsFor(difficultyLevel)` → `60s` (`LV 0–5`) / `90s` (`LV 6–10`) hard AFK cap.
      - Per-clue points formula: `basePoints × accuracyFactor + cleanFirstBonus - extraAssistPenalty` (no `Revealer`).
      - Team parity aggregator: `max 1 lock per team per clue`, winner = higher **Total Per-Clue Points (Sum)** (tie-break: higher accuracy → fewer assists → lower total find time → `DRAW`).
      - Diamond extra-assist doubling cost helper (`1 → 2 → 4 → 8 💎`, Hunt free allowance first).
      - Anti-farm reward evaluator: higher Online Coins + Diamonds bonus gated by daily rewarded-win cap, per-opponent daily cap, and minimum genuine-play threshold.
    - Ensure `MultiplayerPassageBuilder` supports Topic + `LV 0–10` single shared paragraph selection with deterministic clue ordering (`Clue 1..N`) and SHA-256 hash verification.
  - **Acceptance:** Comprehensive unit tests verify grace-time math/caps, spam-tap beats prevention, team parity (no double-stacking), `Revealer` blocked, Diamond doubling, and anti-farm caps.

- [x] **Step 5 — Rewrite `MultiplayerModels.kt` & `MultiplayerRepository.kt` (Lean Transactions)**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerModels.kt`
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerRepository.kt`
  - **Changes:**
    - Update models to match the unified `teamA` / `teamB` + `rounds/{roundIndex}` schema (`difficultyLevel`, `topicId`, `avatarId`, `teamWrongTaps`, `graceSecondsGranted`, `totalPoints`).
    - Implement **atomic Firestore transactions** for:
      - `createRoom(mode, difficultyLevel, topicId)` + collision-safe 6-char `roomCodes/{code}`
      - `sendInvite(toUid, roomId, difficultyLevel, topicId, teamSlot)` / `acceptInvite` / `declineInvite`
      - `claimRoundFind(roomId, roundIndex, team, finderUid, wrongTaps, assistsUsed, elapsedMs)` — writes **once per team**; first team sets `roundFirstTeam` + `roundGraceEndsAtMs` using `min(maxGrace, baseGrace + teamWrongTaps * perWrongTap)`; second team records steal inside the window and advances `currentRoundIndex`!
      - `advanceExpiredRound(roomId, roundIndex)` — clean idempotent transition when grace window or AFK max timer expires.
      - `finalizeMatchIfReady(roomId)` — marks `COMPLETED`, computes `winnerTeam` from total per-clue sums.
    - Remove legacy `stakeLedger` / `stakeCoins` / `rakePercent` flows.
    - Keep reads/writes ultra-lean: timer runs locally from `startsAtMs`/`roundStartedAtMs`, idle heartbeat every `30s` only.
  - **Acceptance:** Compiles cleanly; handles simultaneous-find race conditions cleanly via transactions.

- [x] **Step 6 — Wire `MultiplayerCoordinator.kt` & Sticky Single-Clue `GameScreen` UI**
  - **Files:**
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt`
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
    - `app/src/main/java/com/example/ui/screens/GameScreen.kt`
  - **Changes:**
    - Drive active Vs-mode matches with a **single sticky clue pinned in the game header** (hiding multi-clue list clutter while in `PVP_1V1`/`TVT_2V2`).
    - Show **increasing `mm:ss` timer** + compact live team scores (`Team A / You` vs `Team B / Rival`) + **grace countdown banner** (*"Found! Rival gets +Xs bonus"* / *"Rival found! Ys left for a clean steal!"*).
    - Wire **`Revealer` = OFF** (hidden/disabled in Vs mode) and **Hint / Clue Helper** using Hunt free allowance → **doubling Diamonds** deduction (private to the player).
    - Track per-clue `wrongTaps`, `assistsUsed`, and `elapsedMs`; submit `claimRoundFind` on correct word tap; handle local timeout -> `advanceExpiredRound`.
    - Deduct Diamonds atomically via `PreferencesRepository` and push updated profile/rewards to cloud on match completion (enforcing anti-farm caps before awarding Coins + Diamonds).
  - **Acceptance:** Full playable end-to-end 1v1 and 2v2 sticky-clue flow with smooth animations and clean dark-mode-safe clay styling.

- [x] **Step 7 — Redesign `OnlineScreen`, Profile Card, `MultiplayerLobbyScreen` & `MultiplayerResultScreen`**
  - **Files:**
    - `app/src/main/java/com/example/ui/screens/OnlineScreen.kt`
    - `app/src/main/java/com/example/ui/screens/MultiplayerLobbyScreen.kt`
    - `app/src/main/java/com/example/ui/screens/MultiplayerResultScreen.kt`
    - `app/src/main/res/values/strings.xml`
  - **Changes:**
    - **Online Tab Profile Card:** Display **in-app illustration PFP** (with picker dialog), editable **Display Name**, **`@username`** claim/edit, **Rank Badge**, Win/Loss/Draw chip, and Cloud Sync pill.
    - **Host Pre-Invite Setup Card:** Select **`LV 0–10` + `Topic`** before creating room or sending `@username` invite; show chosen `LV` + `Topic` inside pending invite cards.
    - **Lobby Screen:** Unified `1v1` / `2v2` slot layout showing avatars, Rank Badges, team swap (host), 6-char room code, Ready state, and SHA-256 passage prep status.
    - **Result Screen:** Per-clue round breakdown table (who locked first, accuracy, bonus time given, points per clue), Total Score comparison, Coins + Diamonds earned (or daily cap notice), and **Rematch** button.
    - Keep `>=48.dp` touch targets, `testTag`s, `NoOverscroll` + `verticalSpringBounce()`, and dark-mode-safe clay tokens.
  - **Acceptance:** Polished, uncluttered Online Tab focused cleanly on **Profile, Global Challenge, PvP (`1v1`), and TvT (`2v2`)** (no Quick Duel clutter).

- [x] **Step 8 — Global Challenge (Daily) & Rank Badge Wiring *(Confirm Final Rules Before Coding)***
  - **Files:**
    - `app/src/main/java/com/example/data/remote/firebase/CloudSyncRepository.kt` (or new `DailyChallengeRepository.kt`)
    - `app/src/main/java/com/example/ui/screens/OnlineScreen.kt`
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
  - **Changes (confirm exact user preference first if still open):**
    - Sync today's UTC **Global Challenge** run to `dailyChallenges/{utcDateKey}/entries/{uid}`.
    - Show **Global Top 50 Leaderboard** + player's own rank (avatar, `@username`, Rank Badge, accuracy, time).
    - Compute & display **Rank Badge** (e.g. `Novice → Reader → Sleuth → Scholar → Grandmaster`) from agreed formula (Campaign Stars + Online Wins/Global points).
  - **Acceptance:** Global Challenge works cleanly even with 1 player and enforces selected try/assist rules.

- [ ] **Step 9 — Full Test Suite, Rules Deployment & Release Build Verification**
  - **Verification:**
    - Run `./gradlew :app:testDebugUnitTest` (all pure JVM + Robolectric suites green)
    - Run `compile_applet`
    - Run `firestore.test.js` against local Firestore emulator (if available)
    - Deploy `firestore.rules` (and `firestore.indexes.json` if added) to **`gen-lang-client-0530616075` / `(default)`** database.
    - Smoke-test Google Sign-In, cloud restore on fresh install, 1v1 sticky-clue duel (clean find + spam bonus-time + Diamond extra assist + `Revealer` hidden), 2v2 team lock/wrong-tap parity, and Global Challenge leaderboard.
    - Update `GOOGLE_SERVICES_JSON` GitHub secret only if `app/google-services.json` was changed.

---

## Firebase Cost, Quota & Security Hardening Plan (Audit Fixes)

> **Scope:** Stepwise fixes for the concrete quota/bill/abuse gaps found during the codebase & `firestore.rules` audit (Steps 10–19).  
> **Deferred:** **Cloud Functions** (e.g., server-side TTL cleanup, triggers, and anti-abuse functions) are **explicitly postponed** until later.

- [x] **Step 10 — Zombie Listener Cleanup (`ON_STOP` & Terminal Room States)**
  - **Files:**
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt`
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
    - `app/src/main/java/com/example/ui/LexiHuntApp.kt`
  - **Changes:**
    - Add `onAppBackgrounded()` / `onAppForegrounded()` on `MultiplayerCoordinator` and invoke them from `LexiHuntApp.kt`'s lifecycle observer (`ON_STOP` / `ON_RESUME`):
      - On `ON_STOP`: cancel `invitesJob` and pause active room listeners (`roomJob`, `playersJob`, `roundsJob`) + `matchTickerJob` (keeping `activeRoom` / `_resultSummary` metadata in memory so resume works cleanly).
      - On `ON_RESUME`: re-attach `invitesJob` if signed in, and re-attach room listeners only if an active non-terminal room (`LOBBY`, `LOADING`, `COUNTDOWN`, `IN_PROGRESS`) is still open.
    - In `handleRoomUpdate`: when a room transitions to `COMPLETED` (after `evaluateCompletedMatch` produces `_resultSummary`) or `CANCELLED`, immediately cancel `roomJob`, `playersJob`, and `roundsJob` instead of keeping them open while the user sits on the Result/Cancelled screen (keep `activeRoom` metadata in memory for `Rematch` / `exitResultsToOnline` host cleanup).
    - Keep `CloudSyncRepository.observeUserProfile` unused or remove dead helper so no accidental unbounded profile listener is attached later.
  - **Acceptance:** Zero active Firestore snapshot listeners while the app is backgrounded (`ON_STOP`) or sitting on Result/Cancelled screens; `compile_applet` and unit tests pass.

- [x] **Step 11 — Bound `invites` & `rooms` Queries (Client `.limit()` + `firestore.rules` Caps)**
  - **Files:**
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerRepository.kt`
    - `app/src/main/java/com/example/data/remote/firebase/CloudSyncRepository.kt`
    - `firestore.rules`
    - `firestore.test.js`
  - **Changes:**
    - In `MultiplayerRepository.observePendingInvites`: add `.limit(25)` to prevent invite-spam read spikes.
    - In `CloudSyncRepository.deleteUserCloudData`: bound `fromUid` and `toUid` invite cleanup queries with `.limit(100)` (looping in bounded chunks if needed) so account deletion never runs an unbounded read.
    - In `firestore.rules`:
      - On `match /invites/{inviteId}` `allow list`: require `request.query.limit != null && request.query.limit <= 100`.
      - On `match /rooms/{roomId}` `allow list`: require `request.query.limit != null && request.query.limit <= 20`.
    - Confirm every client `list` query sends an explicit `.limit(...)` <= its matching rule cap.
    - Update `firestore.test.js` to assert unbounded `invites` / `rooms` list queries are denied and bounded queries pass.
  - **Acceptance:** `firestore.test.js` passes against local Firestore emulator; `compile_applet` green. Reminder: copy-paste & publish updated `firestore.rules` in Firebase Console afterward.

- [ ] **Step 12 — Enable Firebase App Check (Play Integrity + Debug Provider) *(Deferred until Play Store launch)***
  - **Files:**
    - `gradle/libs.versions.toml`
    - `app/build.gradle.kts`
    - `app/src/main/java/com/example/MainActivity.kt` (or `Application` class)
  - **Changes:**
    - Enable `firebase-appcheck-playintegrity` (release) and `firebase-appcheck-debug` (debug build type only, via `debugImplementation` / `BuildConfig.DEBUG` guard).
    - Initialize `Firebase.appCheck.installAppCheckProviderFactory(...)` before any Firestore/Auth calls at app startup.
    - Never hardcode debug tokens in source control (use `.env` / AI Studio Secrets panel if local debug attestation is needed).
    - Manual Firebase Console rollout: enable **App Check → Play Integrity** for `com.english.thewordhunt` (`gen-lang-client-0530616075`), link Play Console, monitor verification metrics first, and turn on **Firestore Enforcement** only after confirming Release APK traffic passes cleanly.
  - **Acceptance:** Release APK passes Play Integrity App Check verification; modded APKs/scripts are blocked once Enforcement is toggled ON in Firebase Console.

- [ ] **Step 13 — Hardening Verification & Rules Publish *(Automated Checks Green; Manual Rules Publish & Smoke Test Pending)***
  - **Verification:**
    - Run `compile_applet`, `./gradlew :app:testDebugUnitTest`, and `firestore.test.js` against the local Firestore emulator.
    - Publish updated `firestore.rules` on **`gen-lang-client-0530616075` / `(default)`**.
    - Smoke-test background/resume during active duel & invite wait, Result screen listener detach, invite `.limit()` cap *(App Check deferred with Step 12 until Play Store launch)*.

- [x] **Step 14 — Daily Leaderboard Lazy Load, Top 20 Default & Local Cache**
  - **Files:**
    - `app/src/main/java/com/example/ui/screens/OnlineScreen.kt` (`LaunchedEffect` around line `225–229`)
    - `app/src/main/java/com/example/ui/screens/GlobalChallengeComponents.kt`
    - `app/src/main/java/com/example/data/remote/firebase/DailyChallengeRepository.kt`
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt`
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt`
  - **Changes:**
    - Remove eager `onRefreshGlobalLeaderboard()` on Online tab open (currently fetches Top 50 = `50` reads even when the player only opens 1v1/2v2).
    - Fetch leaderboard lazily **only when the user opens/expands the Leaderboard card** or taps Refresh.
    - Default query limit to **Top 20** (`.limit(20)`), with an optional **"Show Top 50"** button to load the rest on demand.
    - Cache leaderboard JSON + `dateKey` + `fetchedAtMs` locally in DataStore for **15–30 minutes** so tab switches and app restarts cost `0` extra Firestore reads. *(Future Blaze bonus: 1 aggregated summary doc = 1 read per user.)*
  - **Acceptance:** Opening Online tab triggers `0` leaderboard reads; expanding Leaderboard fetches at most `20` reads and serves cached results within the TTL window.

- [x] **Step 15 — Stop Per-Clue `updatePlayerStats` Writes in 1v1 & 2v2**
  - **Files:**
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt` (around line `631` per-clue write vs line `676` final/forfeit write)
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerRepository.kt`
  - **Changes:**
    - Remove the per-clue `repository.updatePlayerStats(...)` write after every found clue (in a 10-clue match, this alone adds `20` extra writes + `40` listener reads in 1v1 / `80` in 2v2).
    - Keep live team scores flowing solely from `rooms` and `rounds` updates during active play.
    - Send `updatePlayerStats(...)` **once at match end or forfeit** only (with final `totalPoints`, `roundsWon`, `totalFound`, `totalMistakes`, `hintsUsed`, `clueHelpersUsed`).
  - **Acceptance:** 10-clue 1v1/2v2 matches save ~35–40% of live player-doc writes/reads with live scores and final Result screen stats remaining identical.

- [x] **Step 16 — Smart Idle-Only Heartbeat (`30s` → `60s`)**
  - **Files:**
    - `app/src/main/java/com/example/domain/model/GameModels.kt` (`VsModeConstants.IDLE_HEARTBEAT_INTERVAL_MS`)
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerModels.kt` (`HEARTBEAT_INTERVAL_MS`)
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt` (ticker around line `1007`)
  - **Changes:**
    - Raise `VsModeConstants.IDLE_HEARTBEAT_INTERVAL_MS` from `30_000L` to **`60_000L`**.
    - Track `lastActivityWriteMs` (updated on every clue claim / player action write) and send a heartbeat **only when the player has been idle for `>= 60s`**.
    - Update matching stale/disconnect thresholds proportionally so active players are never falsely marked disconnected.
  - **Acceptance:** Active 1v1/2v2 players generate ~`0` heartbeat writes during normal play; idle disconnect detection still works reliably.

- [x] **Step 17 — Auto-Sync Debounce (`1.2s` → `15s`) & Skip Redundant Pre-Push Cloud Read**
  - **Files:**
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt` (debounce around line `462` + `syncCloudNow`)
    - `app/src/main/java/com/example/data/remote/firebase/CloudSyncRepository.kt`
  - **Changes:**
    - Increase the auto-sync observer debounce from `1_200L` to **`15_000L`** (`ON_STOP` immediate flush and reconnect flush stay intact so edits are never lost).
    - For an already-linked same-device session (not fresh login, not conflict, not manual `force = true`), skip the redundant `fetchCloudProfile()` pre-read before `pushCloudProfile()` and write directly (`set(..., SetOptions.merge())` / `update()`).
    - Keep full `fetchCloudProfile()` + `CloudSyncMerger.merge()` on initial sign-in, account switch, manual **Sync Now**, or conflict recovery.
  - **Acceptance:** Multiple Hints/Coins spends inside a single puzzle coalesce into `1` write with `0` extra pre-push reads; fresh-install/account-switch restore and conflict detection remain intact.

- [x] **Step 18 — Gate `cleanupStaleHostedRooms` Behind a Local Flag**
  - **Files:**
    - `app/src/main/java/com/example/data/local/PreferencesRepository.kt`
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt` (sign-in trigger around line `202`)
    - `app/src/main/java/com/example/ui/LexiHuntViewModel.kt` (trigger around line `753`)
  - **Changes:**
    - Add a local DataStore boolean `hasMaybeStaleHostedRoom` (default `false`).
    - Set it to `true` when the user creates/hosts a multiplayer room; clear it back to `false` once cleanup confirms no stale hosted rooms remain.
    - Gate `cleanupStaleHostedRooms(...)` on sign-in so users who never hosted a room incur **`0` room list queries**.
  - **Acceptance:** Signing in on accounts that have not hosted a room performs `0` `cleanupStaleHostedRooms` queries; hosts still clean up finished/stale rooms cleanly.

- [x] **Step 19 — Migrate `rounds` Subcollection → Compact Map Inside `rooms/{roomId}` + `firestore.rules` Update *(Schema Change)***
  - **Files:**
    - `firestore.rules`
    - `firestore.test.js`
    - `firebase-blueprint.json`
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerModels.kt`
    - `app/src/main/java/com/example/data/remote/firebase/MultiplayerRepository.kt`
    - `app/src/main/java/com/example/ui/MultiplayerCoordinator.kt`
    - `app/src/test/java/com/example/MultiplayerRoundTransitionTest.kt`
  - **Changes:**
    - Fold per-clue `rooms/{roomId}/rounds/{roundIndex}` subcollection docs into a compact bounded `rounds` map field directly inside `rooms/{roomId}` (keyed by `"0".."N"` string indices, storing only the compact lock/points/wrongTaps/assists/grace fields per team).
    - Update `claimRoundFind`, `advanceExpiredRound`, `finalizeMatchIfReady`, and `deleteFinishedRoom` to read/update/delete `rooms/{roomId}` directly — eliminating the extra `roundsJob` snapshot listener and cutting finished-room deletes by ~65% (`10`+ round docs gone).
    - Update `firestore.rules` to enforce strict **per-team write-once transaction guards**, bounded map size (`<= 30` clues / `<= 60` safety cap), cross-team `teamA`/`teamB` membership checks, grace-window cap (`0..15s`), and terminal lock on `rooms/{roomId}.rounds` (staying well under the 1,000 CEL expression limit).
    - Update `firebase-blueprint.json`, `MultiplayerRoundTransitionTest.kt`, and `firestore.test.js` covering write-once-per-team, rival-field preservation, non-member denial, and finished-room deletion.
    - **Manual step after code + rules pass:** Copy-paste & publish updated **`firestore.rules`** in Firebase Console (`gen-lang-client-0530616075` / `(default)`).
  - **Acceptance:** `firestore.test.js` passes against the local Firestore emulator with zero CEL warnings; `compile_applet` and `./gradlew :app:testDebugUnitTest` pass; 10-clue 1v1/2v2 matches run with `0` `rounds` subcollection reads/writes/deletes.

### Expected Combined Impact (Steps 14–19)
- **Normal DAU:** ~`70` reads / ~`6` writes → **~`5–15` reads / ~`1–2` writes** (~80% drop)
- **10-clue 1v1 / 2v2 match:** ~`140` reads / ~`55` writes → **~`70–85` reads / ~`25–30` writes** (~45% drop, plus ~65% fewer deletes after Step 19)

---

## Progress Log
- `2026-12-27`: Replaced previous completed Topics/RAM `plan.md` with this clean-slate **Firebase `(default)` Rebuild, Google OAuth & Online System Plan (Steps 1–9)** based on the design locked in `onlinetabdiscussion.md`. No code or Firebase config files modified yet.
- `2026-12-27`: **Completed Step 1** — Switched `firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml` and `database` in `firebase.json` to `(default)`. Updated `FirestoreDatabaseProvider.get(context)` in `FirestoreErrorHandler.kt` to call `FirebaseFirestore.getInstance()` for `(default)`/blank IDs (keeping named fallback otherwise). Added `AuthRepository.mapAuthError` for `NoCredentialException`, `GetCredentialProviderConfigurationException`, offline/network errors, `DEVELOPER_ERROR`/SHA-1 mismatch, and invalid credentials; kept `CredentialManager` + `GetSignInWithGoogleOption` + `default_web_client_id` lookup intact with zero prohibited auth fallbacks. Verified `app/google-services.json` targets `gen-lang-client-0530616075` / `com.english.thewordhunt` (Web OAuth client present; **1** Android SHA-1 currently listed — add Release/Play App Signing SHA-1 in Firebase Console if separate). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed.
- `2026-12-27`: **Completed Step 2** — Rewrote `firestore.rules` and `firebase-blueprint.json` from scratch for the clean 8-collection `(default)` schema (`users`, `usernames`, `invites`, `roomCodes`, `rooms`, `rooms/{roomId}/players`, `rooms/{roomId}/rounds`, `dailyChallenges/{utcDateKey}/entries`), dropping legacy dead fields (`pureRead*`, `checkInStreakDay`, `weeklyDiamondConversions*`, `dailyFreeDuelRewards*`, `photoUrl`) and removing `stakeLedger`/`stakeCoins`/`rakePercent`. Added write-once-per-team transaction guard + cross-team `teamA`/`teamB` membership check + grace-window cap (`0..15s`) + terminal lock on `rounds/{roundIndex}`, bounded `list` rules on `usernames` (`<= 20`) and `dailyChallenges` entries (`<= 100`), and flattened CEL validators to stay well under the 1,000-expression limit. Added `firestore.indexes.json` and wired it into `firebase.json` (port `8085`, database `(default)`). Rewrote `firestore.test.js` and verified `11/11` tests pass with zero 1,000-expression warnings against the local Firestore emulator (`NODE_PATH=/usr/local/lib/node_modules firebase emulators:exec --project demo-no-project --only firestore ...`). Live rules deployment deferred to Step 9 after Kotlin repositories are migrated.
- `2026-12-27`: **Completed Step 3** — Added 8 bundled clay-style vector avatar drawables (`ic_avatar_owl`, `ic_avatar_fox`, `ic_avatar_cat`, `ic_avatar_bear`, `ic_avatar_rabbit`, `ic_avatar_bird`, `ic_avatar_turtle`, `ic_avatar_panda`), `AvatarDrawables.kt`, and `AvatarCatalog` in `GameModels.kt`. Upgraded `ReadingPreferences`, `PreferencesRepository`, `CloudSyncMerger` (schema v2), `CloudSyncRepository`, `CloudSyncUiState`, and `LexiHuntViewModel` with backward-compatible `displayName`, `avatarId`, `rankTier`, `onlinePoints`, `wins`, `losses`, `draws`, and `onlineReward*` anti-farm tracking; removed dead legacy Firestore payload fields (`photoUrl`, `lastDailyCoinsClaimMs`, `checkInStreakDay`, `weeklyDiamondConversions*`, `dailyFreeDuelRewards*`); clamped `displayName` (`<= 24`), `rankTier` (`<= 32`), `onlineRewardWinsToday` (`<= 20`), and `onlineRewardOpponentsToday` (`<= 50`) to match `firestore.rules`. Updated `claimUsername` to write all 6 required `/usernames/{normalized}` fields and fixed `readingPreferences.value` lookup in `LexiHuntViewModel`. Expanded `CloudSyncAndBitsetTest.kt`; verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed.
- `2026-12-27`: **Completed Step 4** — Centralized locked Vs-Mode constants in `VsModeConstants` (`GameModels.kt`: `5s` base grace + `2s/wrongTap` capped at `5` taps / `15s` max, `60s` LV 0–5 / `90s` LV 6–10 hard AFK cap, `Revealer = OFF`, doubling extra Diamond costs, `5` daily / `2` per-opponent win caps, `2` rounds / `15s` genuine-play threshold, separate Coins + Diamonds pool, `MAX_PASSAGE_SEGMENT_IDS = 50` matching `firestore.rules`). Added sticky single-clue buzzer engine in `MultiplayerScoring.kt` (`graceSecondsFor`, `maxRoundSecondsFor`, `clueAccuracyFactorFor`, `calculateRoundScoreBreakdown`, `resolveRoundOutcome`, `aggregateVsTeam`, `resolveVsMatchOutcome`, `isAssistAllowedInVsMode`, `extraAssistDiamondCost`, `quoteVsAssist`, `evaluateOnlineMatchReward`), keeping legacy stake helpers temporarily intact (deprecated) so Steps 5–6 callers still compile. Aligned `MultiplayerPassageBuilder.MAX_SEGMENT_IDS` to `50`, allowed `targetWordCount` down to `1` in `MultiplayerPassageSpec`, and added `buildFromSingleParagraph` for deterministic Topic + `LV 0–10` single-paragraph builds with SHA-256 verification. Added full unit tests in `MultiplayerScoringTest.kt` and `MultiplayerPassageBuilderTest.kt`; verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed.
- `2026-12-27`: **Completed Step 5** — Rewrote `MultiplayerModels.kt` and `MultiplayerRepository.kt` for the unified `(default)` `teamA`/`teamB` + `rounds/{roundIndex}` schema matching `firestore.rules` 1:1 (removed all `stakeLedger` writes, added `difficultyLevel`, `topicId`, `avatarId`, `fromAvatarId`, `totalRounds`, `currentRoundIndex`, `roundStartedAtMs`, `roundGraceEndsAtMs`, `roundFirstTeam`, `teamAPoints`, `teamBPoints`, `totalPoints`, `roundsWon`, `totalFound`, `totalMistakes`, `clueHelpersUsed`, and `MultiplayerRoundDoc`/`RoundClaimResult`). Implemented atomic Firestore transactions: `createRoom` (collision-safe 6-char `roomCodes`), `sendInvite`/`acceptInvite`, `claimRoundFind` (write-once-per-team, capped grace time, preserves rival fields), `advanceExpiredRound` (idempotent grace/AFK expiry), `finalizeMatchIfReady`, `observeRoomRounds`, and `updatePlayerStats`; set idle heartbeat to `30s`. Kept minimal deprecated compatibility shims/fields so Steps 6–7 files compile cleanly until migrated. Added pure-JVM `MultiplayerRoundTransitionTest.kt` (`computeRoundClaimTransition` & `winnerTeamFromPoints`); verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed.
- `2026-12-27`: **Completed Step 6** — Added atomic `getOnlineRewardState` / `recordOnlineMatchOutcome` (`OnlineRewardSnapshot`) in `PreferencesRepository.kt` backed by schema v2 DataStore keys (date rollover reset, bounded 50-opponent map, Coins + Diamonds + W/L/D + `online_points`, `markCloudDirty`). Rewrote `MultiplayerCoordinator.kt` for unified `PVP_1V1`/`TVT_2V2` sticky single-clue matches: removed all `stakeLedger`/stake-locking flows, observed `rooms/{id}/rounds`, tracked per-clue `wrongTaps`/`assistsUsed`/`extraPaidAssistsUsed`/`elapsedMs`, added local `500ms` ticker driving increasing `mm:ss` elapsed timer + grace countdown + idempotent `advanceExpiredRound` + `30s` idle heartbeat, wired `submitCurrentClueFind` (`claimRoundFind` + `updatePlayerStats`), `quoteNextAssist`/`recordAssistUsed`, and anti-farm `evaluateOnlineMatchReward` on completion. Updated `LexiHuntViewModel.kt` (`mpActiveRoomRounds`, `mpQuoteNextAssist`, `currentOnlineProfile` with `displayName`/`avatarId`, active-clue-only taps, Hunt-free-then-doubling-Diamonds Hint & Clue Helper, `Revealer` blocked in Vs mode, removed legacy `pushLocalProgress` calls). Created `app/src/main/java/com/example/ui/components/VsModeStickyClueBar.kt`, added `useExternalTopHeader` in `NativePaperReader.kt`, updated `GameScreen.kt` (sticky header above reader with increasing `mm:ss` timer, team scores, animated grace banner, private Hint/Clue Helper chips, single-clue settings dialog without `Revealer`, cleaned 2v2 forfeit copy), and wired quotes in `LexiHuntApp.kt`. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed.
- `2026-12-27`: **Completed Step 7** — Redesigned `OnlineScreen.kt`, `MultiplayerLobbyScreen.kt`, `MultiplayerResultScreen.kt`, and `strings.xml` for the clean stake-free sticky single-clue Vs system, removing all legacy `stakeCoins`/`rakePercent`/`stakeLocked`/`tvtPayout`/`2k–30k` UI text. Added `updateOnlineProfile(displayName, avatarId)` in `LexiHuntViewModel.kt` (persisting via `PreferencesRepository` and scheduling background cloud push) and wired `mpRoomConfig`, `onUpdateMpRoomConfig`, `onUpdateOnlineProfile`, and profile fields (`displayName`, `avatarId`, `rankTier`, `wins`/`losses`/`draws`) through `HomeScreen.kt` and `LexiHuntApp.kt`. `OnlineScreen.kt` now features the bundled-avatar Profile Card with `OnlineProfileEditorDialog` (8-avatar picker + Display Name edit), Rank Badge & W/L/D chip, `HostPreInviteSetupCard` (`LV 0–10` + `Topic` before creating/inviting), avatars/topics inside `PendingInvitesCard` and `FriendSearchCard`, and uncluttered free `1v1` PvP / `2v2` TvT cards. `MultiplayerLobbyScreen.kt` shows bundled avatars, unified `1v1`/`2v2` slots with host team swap, 6-char room code copy, `LV 0–10` + `Topic` config, and SHA-256 verification status. `MultiplayerResultScreen.kt` shows bundled avatars, Coins + Diamonds reward pill (or daily cap notice), and the clue-by-clue round breakdown table (`1st` lock, Team A/B pts + wrong taps, grace seconds granted). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest` both passed cleanly.
- `2026-12-27`: **Completed Step 8** — Built UTC-synced Global Challenge (`GlobalChallengeEngine.kt`, `GlobalChallengeSpec`) enforcing one shared 20,000-word passage per UTC day (`yyyy-MM-dd` UTC), Hunt LV 4 clue types (`DIRECT`, `BLANKS`, `JUMBLED`, `SYNONYM`, `CONTEXT`), 30 clues, Hunt LV 10 free assists (`5 Hints · 4 Clue Helpers · 2 Revealers`, 11 total), honest `"+5 Assists · Watch Ad (Soon)"` notice once all 11 free assists are exhausted, and strict attempt gating (`1st Free`, `2nd 5 💎`, `3rd 10 💎`, locked until `00:00 UTC` afterward). Added `RankBadgeEngine` (`Novice → Reader → Sleuth → Scholar → Grandmaster`) with live progress bar inside the Online profile card, `DailyChallengeRepository.kt` (immutable first-completion write to `dailyChallenges/{utcDateKey}/entries/{uid}` + Top 50 query matching `firestore.rules` & `firestore.indexes.json` 1:1), atomic DataStore attempt/completion helpers in `PreferencesRepository.kt`, deterministic 20,000-word loader in `CdnPackManager.kt` + `PassageRepository.kt` (preserving `daily_<date>_<id>`, `PassageSource.NEWS`, and `"Daily Edition ·"` CDN contracts), exit warning + LV 10 assist tiles in `GameScreen.kt`, and Global Challenge card + retry Diamond confirmation dialog + `GlobalLeaderboardCard` (`GlobalChallengeComponents.kt`) wired through `LexiHuntViewModel.kt`, `LexiHuntApp.kt`, `HomeScreen.kt`, and `OnlineScreen.kt`. Added `GlobalChallengeEngineTest.kt`; verified `compile_applet` and full `./gradlew :app:testDebugUnitTest` (`151/151` green).
- `2026-12-27`: **Step 9 (Automated Checks Complete; Manual Deploy & Smoke Test Pending)** — Verified auth hygiene (`0` matches for `signInAnonymously|signInWithEmailAndPassword|.apps.googleusercontent.com` in `app/src/main/`), `compile_applet` green, `:app:assembleDebug` green, `:app:compileReleaseKotlin` green (0 errors; 18 non-fatal warnings), `./gradlew :app:testDebugUnitTest` green (`16` suites, `151/151` passed, `0` failures/errors/skipped), and `firestore.test.js` green against the local Firestore emulator (`11/11` passed, exit code 0). Automated `rpc_action DeployRules` returned `Requested entity was not found.` (live `(default)` DB is not provisioned through `fax` in this container); `app/google-services.json` is not present on disk in this container (CI restores via `GOOGLE_SERVICES_JSON`). Remaining manual items to close Step 9: run `firebase deploy --project gen-lang-client-0530616075 --only firestore:rules,firestore:indexes`, confirm `app/google-services.json` / `GOOGLE_SERVICES_JSON` secret has valid Debug & Release SHA-1/SHA-256 fingerprints, and smoke-test Google Sign-In, cloud restore, 1v1/2v2 sticky-clue duels, and Global Challenge on device.
- `2026-12-27`: **Step 9 update** — User added Release SHA-1/SHA-256 in Firebase Console (skipping Debug SHA intentionally for Release-only sign-in testing) and confirmed all 4 composite indexes are now **Enabled (green)** on `(default)`. Remaining: confirm `firestore.rules` published + `GOOGLE_SERVICES_JSON` secret updated, then run Release APK on-device smoke tests.
- `2026-12-27`: **UI Polish (Online Tab)** — Switched top-left masthead icon to a Profile icon (showing player's avatar when signed in) on the Online tab, wired to a dedicated `ProfileScreen` (`ROUTE_PROFILE`) hosting Sign-In, Cloud Sync/Conflict, Profile & Avatar editor, `@username` picker, Rank progress, and reader stats. Renamed the Online tab's **Global Challenge** card to **Daily Challenge**, removed inline clutter (scrolling spec chips, attempt pills, 3-tile stats row), and moved all rules/specs/attempt trackers into an **`i` info dialog** (`DailyChallengeInfoDialog`). Verified `compile_applet` green.
- `2026-12-27`: **Daily Challenge Encyclopedic CDN Pack (Option 2)** — Added dedicated zero-news `daily/daily_encyclopedia.json.gz` under `manifest.dailyPacks` (`build_cdn_packs.py`, `sync_news_topics.py --build-daily`, and `sync-daily-news.yml` with `daily/` commit + jsDelivr purge) rotating evergreen encyclopedic Wikipedia Featured Article (`tfa` only) + `KNOWLEDGE_TOPICS` articles per UTC day while preserving legacy `newsPacks` (`29`) and `topicPacks` (`50`). Added optional `dailyPacks` to `CdnManifest`, `getOrFetchDailyEncyclopedia()` (`PassageSource.WIKIPEDIA`) to `CdnPackManager.kt`, and updated `PassageRepository.fetchDailyChallenge()` to load `daily_encyclopedia` first, then fall back deterministically to evergreen `topics/` packs (never `news/daily_edition.json.gz`), then offline curated/procedural passages. Updated `test_build_cdn_packs.py` and `PuzzleEngineTest.kt`; verified `compile_applet`, `./gradlew :app:testDebugUnitTest`, and `python3 -m unittest tools/cdn_builder/test_build_cdn_packs.py` (`12/12`) green. Note: sync the updated `sync-daily-news.yml` into the CDN data repo to publish `daily/daily_encyclopedia.json.gz` live (until then, the app safely serves evergreen `topics/` packs).
- `2026-12-28`: **Daily Challenge Local Midnight (`00:00`) Unlock** — Switched Daily Challenge date key, attempt/retry reset, streak rollover, passage rotation, and leaderboard date key from UTC to the player's local timezone (`localDateKey`, DST-safe `yesterdayLocalDateKey`, and `secondsUntilNextLocalMidnight` in `GlobalChallengeEngine.kt`; wired via `LexiHuntViewModel.kt`, live 60s midnight-wakeup ticker in `OnlineScreen.kt`, and updated copy across `GameScreen.kt`, `GlobalChallengeComponents.kt`, `PreferencesRepository.kt`, `CdnPackManager.kt`, and `PassageRepository.kt`). Updated `sync_news_topics.py` (`build_daily_encyclopedia_pack`) to pre-publish `today + next 2 days` (`UTC-12..UTC+14` coverage) while skipping Wikipedia `tfa` on future dates. Added `localMidnight_resetsAtPlayerTimezoneMidnight` in `GlobalChallengeEngineTest.kt` and future-date assertions in `test_build_cdn_packs.py`; verified `compile_applet`, `./gradlew :app:testDebugUnitTest`, and `python3 -m unittest tools/cdn_builder/test_build_cdn_packs.py` (`12/12`) green.
- `2026-12-28`: **Automatic Reinstall Coin/Diamond Merge on Login** — Added local `CLOUD_LAST_SYNCED_UID` DataStore tracking (`PreferencesRepository.kt`, `LexiHuntViewModel.kt`) and updated `CloudSyncMerger.merge()` so unlinked reinstall sessions (`lastSyncedUid == "" && lastSyncedMs == 0L`) automatically add offline-earned Coins (excluding `WELCOME_BONUS_COINS = 100`) and Diamonds onto the cloud balance (`123,456 + 100 = 123,556`, clamped to `firestore.rules` bounds `100_000_000` / `10_000_000`) with zero conflict prompt (`hasSubstantialConflict = false`). Same-linked/upgraded installs (`lastSyncedMs > 0L`) never double-add, and switching accounts never leaks balances across UIDs. Updated `CloudSyncAndBitsetTest.kt` (`cloudSyncMerger_reinstallAutoAddsOfflineEarnedCoinsWithoutConflict`); verified `compile_applet` and `CloudSyncAndBitsetTest` green.
- `2026-12-28`: **Automatic Cloud Sync (All Mutations)** — Added reactive `cloudDirtyVersion` Flow and monotonic `LOCAL_UPDATED_AT_MS` bump in `markCloudDirty` (`PreferencesRepository.kt`) covering all 21 cloud-synced mutations (including in-game Hint/Clue Helper/Revealer coin & diamond spends, Vs-mode spends, shop, themes/fonts, check-in, campaign, Daily Challenge, W/L/D, and profile). Preserved `CLOUD_SYNC_DIRTY` during pending uploads (`applyCloudSnapshot(..., preserveDirty = shouldPush)` returning applied timestamp) and guarded `markCloudSynced(..., expectedLocalUpdatedAtMs = ...)` so failed or concurrent uploads never drop dirty edits. Wired `1.2s` debounced observer, `ConnectivityManager.NetworkCallback` reconnect flush, concurrent-edit retry loop (max 3 passes, 0 reads/writes when clean), silent offline auto-sync, and `ON_RESUME` / `ON_STOP` lifecycle hooks (`LexiHuntViewModel.kt`, `LexiHuntApp.kt`). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.CloudSyncAndBitsetTest` green.
- `2026-12-28`: **Firestore Rules — Completed Room & Accepted Invite Cleanup** — Updated `firestore.rules` (ready to copy-paste into Firebase Console) to allow participant deletion of `ACCEPTED` invites and host-only deletion of `COMPLETED`/`CANCELLED` `rooms`, `players`, and `rounds` (with `exists(...)` parent guard). Updated `firestore.test.js` (`ACCEPTED` invite delete + new `rooms, players & rounds: host-only delete after COMPLETED/CANCELLED` test); verified `12/12` emulator rules tests passing. No app Kotlin code changed yet.
- `2026-12-28`: **Automatic Finished Room Cleanup (App Side)** — Added `deleteFinishedRoom` and `cleanupStaleHostedRooms` (reusing the enabled `(memberUids CONTAINS, status ASC, updatedAt DESC)` index, 2-min grace period for rival Result screens) in `MultiplayerRepository.kt` to delete `players`/`rounds` first (aborting if subcollection reads fail so no orphans remain), cancel+delete matching `invites`, and then delete `rooms/{roomId}` + `roomCodes/{code}` silently. Wired background auto-cleanup triggers in `MultiplayerCoordinator.kt` on host cancel (`leaveOrCancelRoom`), Result screen exit (`exitResultsToOnline`), Rematch (`requestRematch`), and once on sign-in (`onAuthChanged`). Verified `compile_applet` green.
- `2026-12-28`: **Locked Decision (Deferred)** — **Option A: Cloud-Only Account Delete** locked for later implementation (delete Firebase Auth + `users/{uid}` + `usernames/{handle}` + `invites` + hosted finished `rooms`/`roomCodes` + recent `dailyChallenges` entries, while keeping local offline progress intact on device; requires enabling owner delete on `users` & `dailyChallenges` in `firestore.rules` + Play Console web deletion URL). No code/rules changed yet.
- `2026-12-28`: **In-App Cloud-Only Account Deletion (SettingsScreen)** — Enabled owner-only `delete` on `users/{uid}` and `dailyChallenges/{utcDateKey}/entries/{uid}` in `firestore.rules` (updated `firestore.test.js`, `12/12` passing). Added `clearCloudSyncLink()` (`PreferencesRepository.kt`, preserving all local offline progress), `needsRecentLogin()` / `reauthenticateWithGoogle()` / `deleteCurrentUser()` (`AuthRepository.kt`), `deleteUserCloudData()` (`CloudSyncRepository.kt`: invites, past 31 days + known Daily Challenge entries, `@username`, `users/{uid}`), and `isDeletingAccount` / `deleteAccountAndCloudData()` with pre-delete re-auth and auto-sync race guard (`LexiHuntViewModel.kt`). Added the **Delete Cloud Account** card + confirmation dialog exclusively on `SettingsScreen.kt` (shown when signed in; `ProfileScreen.kt` untouched), wired in `LexiHuntApp.kt` with strings in `strings.xml`. Verified `compile_applet` and `firestore.test.js` (`12/12`) green. Play Store web deletion page deferred.
- `2026-12-28`: **UI Fixes (Gear Popup & Masthead Profile Icon)** — In `GameScreen.kt`, hid the **Replay Daily / Next Passage** button inside the Daily Challenge settings gear popup (collapsing the enclosing `Row` when empty), pinned the popup header (`title` + close button), and added `.clip(RoundedCornerShape(28.dp))` + `.clipToBounds()` on the scrollable body so clue cards clip cleanly inside the popup across Hunt, Levels, Daily, and Online. In `TactileComponents.kt` (`NewspaperMasthead`), moved `HeaderBackButton` outside `Crossfade` so only the inner icon/avatar crossfades and the 3D bottom lip no longer blinks when switching to the Online tab. Verified `compile_applet` green.
- `2026-12-28`: **Mandatory `@username` Setup, `Claim @` Removal & `PERMISSION_DENIED` Fix** — Completely removed the `"Claim @"` button and fallback logic from `FriendSearchCard` in `OnlineScreen.kt` (hiding the action button when `!hasUsername`, replacing `"Claim @username First"` copy in 1v1/2v2 cards with `"Set up @username First"`, and updating `online_username_claim_button` to `"OK"`). Added non-dismissible `MandatoryUsernameSetupDialog` (`OnlineScreen.kt`, mounted globally in `LexiHuntApp.kt`) triggered only when `CloudSyncUiState.Synced.needsUsernameSetup` is confirmed `true` after Firestore sync returns a blank username (with live DB check on **OK**: `"@name is already taken. Try another."` if taken, otherwise reserves handle and dismisses; includes `"Sign out"` escape button). Fixed `CloudSyncRepository.claimUsername` to read `prevRef` inside the transaction before deleting it only when it exists and belongs to `uid` (preventing `PERMISSION_DENIED` on missing/mismatched legacy handles). Fixed `CloudSyncMerger.merge` (`isSwitchingAccount`) and `LexiHuntViewModel.signOutGoogle` to stop leaking previous account usernames and wait for cloud sync on online login so existing users automatically see their `@username` with zero flicker. Added `cloudSyncMerger_accountSwitchDoesNotLeakUsernameAndRestoresExistingHandle` in `CloudSyncAndBitsetTest.kt`. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.CloudSyncAndBitsetTest` green.
- `2026-12-28`: **Firebase Cost/Quota/Security Audit Added to Plan (Steps 10–13)** — Audited codebase & `firestore.rules` for trigger loops, zombie listeners, unbounded queries, heavy per-move writes, and App Check. Confirmed no Cloud Functions / trigger loops and safe CDN + `30s` heartbeat writes. Added stepwise `[ ]` remediation plan: Step 10 (`ON_STOP` & terminal room listener cleanup), Step 11 (`.limit()` + `firestore.rules` caps on `invites` & `rooms`), Step 12 (Firebase App Check with Play Integrity + debug provider), and Step 13 (verification & rules publish). Cloud Functions explicitly deferred. No app code or rules modified in this turn.
- `2026-12-28`: **Per-DAU & 1v1/2v2 Read/Write/Delete Optimization Steps Added (Steps 14–19)** — Added `[ ]` next steps to `plan.md`: Step 14 (Daily Leaderboard lazy load + Top 20 default + DataStore cache), Step 15 (remove per-clue `updatePlayerStats` write, send only at match end/forfeit), Step 16 (smart idle-only heartbeat `30s` → `60s`), Step 17 (auto-sync debounce `1.2s` → `15s` + skip redundant pre-push `fetchCloudProfile` on linked sessions), Step 18 (local `hasMaybeStaleHostedRoom` gate for `cleanupStaleHostedRooms`), and Step 19 (migrate `rounds` subcollection into a compact `rounds` map on `rooms/{roomId}` with matching `firestore.rules`, `firestore.test.js`, and manual Console publish reminder). Plan file only — no app code or `firestore.rules` changed yet.
- `2026-12-28`: **Completed Step 10 (Skipped Step 9 per user request)** — Added `onAppBackgrounded()` / `onAppForegrounded()` (plus `startInvitesListener`, `startRoomSnapshotListeners`, `cancelRoomSnapshotJobs`, `isNonTerminalRoomStatus`, and `isAppInForeground` guard) to `MultiplayerCoordinator.kt`, wired through `LexiHuntViewModel.kt` and `LexiHuntApp.kt` (`ON_STOP` pauses `invitesJob`, `roomJob`, `playersJob`, `roundsJob`, and `matchTickerJob` while preserving room/result metadata; `ON_RESUME` re-attaches `invitesJob` and only non-terminal rooms). Detached `roomJob`, `playersJob`, and `roundsJob` immediately on `CANCELLED` and on `COMPLETED` right after `_resultSummary` is produced (keeping `activeRoom` metadata for `Rematch` / `exitResultsToOnline` host cleanup). Removed dead unused `CloudSyncRepository.observeUserProfile(uid)` helper and its unused Flow imports. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 11** — Added `.limit(25)` to `MultiplayerRepository.observePendingInvites`, `.limit(100)` to `MultiplayerRepository.deleteFinishedRoom` invite cleanup query, `.limit(maxPerStatus.coerceIn(1L, 20L))` to `MultiplayerRepository.cleanupStaleHostedRooms`, and bounded `.limit(100)` chunked loop (`deleteInvitesInChunks`, max 10 chunks per direction) in `CloudSyncRepository.deleteUserCloudData`. Updated `firestore.rules` to enforce `request.query.limit != null && request.query.limit <= 100` on `/invites` `allow list` and `<= 20` on `/rooms` `allow list`. Updated `firestore.test.js` with bounded/unbounded/over-cap assertions for both `invites` and `rooms`. Verified `compile_applet` and `firestore.test.js` against the local Firestore emulator. Reminder: copy-paste & publish updated `firestore.rules` in Firebase Console.
- `2026-12-28`: **Completed Step 12 (Code Complete; Console Play Integrity Rollout Pending)** — Added `firebase-appcheck-playintegrity` to `gradle/libs.versions.toml` and wired `releaseImplementation(libs.firebase.appcheck.playintegrity)` + `debugImplementation(libs.firebase.appcheck.debug)` in `app/build.gradle.kts` (zero debug App Check code in Release APK). Added build-type-isolated `configureAppCheck(context, intent)` in `app/src/debug/java/com/example/data/remote/firebase/AppCheckInitializer.kt` (optional `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra persisted via synchronous `.commit()`, never hardcoded) and `app/src/release/java/com/example/data/remote/firebase/AppCheckInitializer.kt` (`PlayIntegrityAppCheckProviderFactory`), invoked in `MainActivity.onCreate()` immediately after `super.onCreate(savedInstanceState)` before `setContent`/ViewModels. Verified `compile_applet`, `:app:compileReleaseKotlin`, and `:app:testDebugUnitTest`. Manual rollout remaining: register `com.english.thewordhunt` under **Firebase Console → App Check → Play Integrity**, link Play Console, monitor metrics first, and turn on **Firestore Enforcement** only after Release APK traffic verifies cleanly.
- `2026-12-28`: **Rolled Back Step 12 (Deferred until Play Store launch)** — Reverted App Check dependencies/config (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `MainActivity.kt`) and deleted `src/debug` & `src/release` `AppCheckInitializer.kt` files per user request so GitHub sideloaded Release APK testing continues cleanly without Play Integrity until Play Store upload. Verified `compile_applet` and `:app:compileReleaseKotlin`.
- `2026-12-28`: **Step 13 (Automated Checks Green; Manual Rules Publish & Smoke Test Pending)** — Verified auth hygiene (`0` matches for `signInAnonymously|signInWithEmailAndPassword|.apps.googleusercontent.com` in `app/src/main/`), `compile_applet` green, `:app:testDebugUnitTest` green, and `firestore.test.js` green against the local Firestore emulator (`12/12` passed). Remaining manual items: copy-paste & publish updated `firestore.rules` on **`gen-lang-client-0530616075` / `(default)`**, then smoke-test background/resume during active duel & invite wait, Result screen listener detach, and invite `.limit()` cap on device (App Check deferred with Step 12 until Play Store launch).
- `2026-12-28`: **Completed Step 14** — Removed eager leaderboard fetch on Online tab open (`OnlineScreen.kt`), made `GlobalLeaderboardCard` (`GlobalChallengeComponents.kt`) collapsible (default collapsed, lazy-loads only on expand), lowered default query limit from `50` to **`20`** (`GlobalChallengeSpec.LEADERBOARD_DEFAULT_LIMIT` + optional **"Show Top 50"** button), skipped extra `ownSnap` doc read when `snapshot.size() < safeLimit` (`DailyChallengeRepository.kt`), and added a 20-minute local DataStore cache (`PreferencesRepository.kt`, JSON codec in `DailyChallengeRepository.kt`, cleared on sign-out/account deletion/new score submit in `LexiHuntViewModel.kt`). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 15** — Removed the per-clue `repository.updatePlayerStats(...)` write inside `MultiplayerCoordinator.submitCurrentClueFind()` so live scores flow solely from `rooms` and `rounds` during active 1v1/2v2 play. Added `statsFlushedRoomIds` + `flushFinalPlayerStatsIfNeeded(...)` so each player writes `updatePlayerStats(...)` **exactly once** at match end (`claim.matchCompleted` / `COMPLETED` transition) or forfeit. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 16** — Raised `VsModeConstants.IDLE_HEARTBEAT_INTERVAL_MS` `30s` → **`60s`**, `RECONNECT_BANNER_THRESHOLD_MS` `45s` → **`75s`**, and `RECONNECT_GRACE_MS` `90s` → **`120s`**. Updated `MultiplayerCoordinator` to track `lastActivityWriteMs` (seeded on match start, refreshed on every clue claim and heartbeat) so heartbeats fire **only when idle `>= 60s`**, and added `lastActiveMsForPlayer()` using `max(lastHeartbeatMs, latest round claim timestamp)` so active players are never falsely flagged disconnected or forfeited. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 17** — Increased auto-sync debounce in `LexiHuntViewModel.kt` from `1_200L` to **`15_000L`** (while keeping immediate `ON_STOP` and reconnect flushes). Added `sessionVerifiedCloudUid` tracking so verified same-device auto-syncs (`force = false`, linked `lastSyncedUid`/`lastSyncedMs`, not conflicted) skip the redundant `fetchCloudProfile()` pre-read and call `pushCloudProfile(isNewDoc = false)` directly, falling back to a full fetch on `NOT_FOUND` (via `CloudSyncRepository.isNotFoundError`). Full `fetchCloudProfile()` + `CloudSyncMerger.merge()` stays intact for sign-in, account switch, manual Sync Now (`force = true`), and conflict resolution. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 18** — Added local-only DataStore flag `has_maybe_stale_hosted_room` (default `false`, never marks cloud dirty) in `PreferencesRepository.kt`. Added `StaleRoomCleanupOutcome` + `cleanupStaleHostedRoomsWithOutcome` in `MultiplayerRepository.kt` (tracking query failures, capped-page hits, young skipped rooms, and delete failures). Updated `MultiplayerCoordinator.kt` to set the flag `true` on `create1v1Room`/`create2v2Room` success, gate sign-in `cleanupStaleHostedRoomsWithOutcome` behind the flag (`0` room list queries for non-hosts), and clear it only when `!hasRemainingOrErrors` (also cleared on account deletion in `LexiHuntViewModel.kt`). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest`.
- `2026-12-28`: **Completed Step 19** — Migrated `rooms/{roomId}/rounds/{roundIndex}` subcollection into a compact bounded 18-key `rounds` map field directly inside `rooms/{roomId}` (`MultiplayerModels.kt`, `MultiplayerRepository.kt`, `MultiplayerCoordinator.kt`, `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`). Removed `roundsJob` listener, `observeRoomRounds`, and `rounds` subcollection reads/writes/deletes; added `toCompactMap()`/`fromCompactMap()` round-trip test in `MultiplayerRoundTransitionTest.kt`. Removed legacy `/rounds/{roundIndex}` rule (now default-denied) and streamlined `firestore.rules` (`isValidRoomMutable`, `isValidTeamASlot`/`isValidTeamBSlot`, `isValidRoundCreate`/`isValidRoundMutate`, short-circuited host branch when `'rounds' in affected`) to keep full write-once-per-team, cross-team, grace (`0..15s`), key-lock, and immutable-closed protections with zero CEL 1,000-expression hits. Verified `compile_applet`, `./gradlew :app:testDebugUnitTest`, and `firestore.test.js` (`12/12` passed, exit `0`, zero `1000 expressions` warnings). **Manual step remaining:** copy-paste & publish updated **`firestore.rules`** in Firebase Console (`gen-lang-client-0530616075` / `(default)`).
- `2026-12-29`: **Deferred Account Creation & Full-Screen Username Setup Page** — Added `CloudSyncUiState.NeedsUsernameSetup`, local zero-read `CloudSyncMerger.suggestUsernames(...)`, `AuthRepository.abandonPendingAccount(context, deleteAuthUser)`, and full-snapshot `initialSnapshot` support inside `CloudSyncRepository.claimUsername(...)` (no `firestore.rules` changes required). Updated `LexiHuntViewModel.kt` so selecting a new Google account never creates `users/{uid}` in Firestore, never starts `MultiplayerCoordinator` listeners, and never triggers auto-sync until a unique `@username` is claimed; cancelling or tapping **Change Account** deletes the pending Auth record when no `users/{uid}` doc exists and clears Credential Manager state before reopening the account chooser. Replaced `MandatoryUsernameSetupDialog` (`OnlineScreen.kt`) with a dedicated full-screen `UsernameSetupScreen.kt` (`ROUTE_USERNAME_SETUP` in `LexiHuntApp.kt`) featuring the selected Google account card, a **Change Account** button directly above the username input, smart **Suggested usernames** chips with **Shuffle**, and a **Create Account** CTA. Updated `ProfileScreen.kt`, `strings.xml`, and added `suggestUsernames_returnsValidUniqueAndShuffledHandles` in `CloudSyncAndBitsetTest.kt`. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.CloudSyncAndBitsetTest` green.
- `2026-12-29`: **Neutral Cat Placeholder & 20 Profession Cat Avatars** — Generated a straightened front-facing neutral cat mascot (`img_avatar_neutral.jpg`) from the user-provided mascot image and 20 matching profession avatars (Doctor, Chef, Astronaut, Pilot, Scientist, Teacher, Artist, Musician, Firefighter, Officer, Explorer, Engineer, Baker, Gardener, Coder, Athlete, Magician, Photo, Sailor, Sleuth) optimized to 384×384 stripped JPEGs (`520 KB` total) in `app/src/main/res/drawable/`. Enabled `libs.coil.compose` in `app/build.gradle.kts`, updated `AvatarCatalog.DEFAULT_ID` to `"avatar_cat_neutral"` and `AvatarCatalog.ALL` to 21 entries (preserving the 8 legacy animal IDs in a backward-compatible fallback map for existing Firestore docs and tests), added shared `AvatarArtwork(...)` (`coil.compose.AsyncImage` with `LocalInspectionMode` guard) in `AvatarDrawables.kt`, switched masthead corner profile icon (`TactileComponents.kt`), `OnlineAvatarBadge`, `ResultAvatarBadge`, and `MultiplayerLobbyScreen` avatars to `AvatarArtwork`, and upgraded `OnlineProfileEditorDialog` (`OnlineScreen.kt`) to a scrollable 4-column `LazyVerticalGrid` with labels. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.CloudSyncAndBitsetTest` green.
- `2026-12-29`: **Daily Challenge Card Cleanup (`OnlineScreen.kt`)** — Removed duplicate `SectionKicker` heading so `"Daily Challenge"` appears only once, centered across the card (with the reset/score subtitle centered underneath), removed the calendar illustration image (`img_clay_hero_daily_1796890320233`), cleaned the CTA label from `"Play Now (Free)"` to `"Play Now"`, and removed the diamond count from the retry button (`"Retry #N"` instead of `"Retry #N (X 💎)"`; confirmation dialog unchanged). Removed now-unused `Image` and `painterResource` imports from `OnlineScreen.kt`.
- `2026-12-29`: **Daily Challenge Rules, Option B Scoring, 500–2,000 Coins, Outlined `i` Icon & Per-Assist Ad Buttons** — Switched Daily Challenge `i` button and dialog icon (`OnlineScreen.kt`) to `Icons.Outlined.Info` (`22.dp`, `ClayMutedInk`, `48.dp` target) matching `HuntLevelArcDial`. Updated `GlobalChallengeSpec` / `GlobalChallengeEngine` (`GlobalChallengeEngine.kt`) to **Direct clues only** (`CLUE_DIFFICULTY_LEVEL = 0`, 20,000 words, 30 clues), **15 Hints · 0 Clue Helpers · 5 Revealers**, **`AD_BONUS_ASSISTS = 1`** per ad, Option B scoring (`55k` Accuracy + `30k` Assists with `-1k`/Hint and `-3k`/Revealer and **zero separate ad penalty** + `15k` Time over 60m par), and smooth linear **`500–2,000 Coins`** reward (0 Diamonds). Wired completion score/coins in `LexiHuntViewModel.kt`, updated `GameScreen.kt` to hide Clue Helper in Daily mode, convert exhausted Hint/Revealer tiles directly into **`Ad +1 Hint` / `Ad +1 Reveal`** (`Watch Ad · Soon`), and show the Coins-only victory banner. Updated `GlobalChallengeEngineTest.kt` and `DailyChallengeInfoDialog` rules text.
- `2026-12-30`: **Crisp Clay Press-Release Fix (`TactileComponents.kt` & Expandable Cards)** — Replaced sluggish underdamped `DampingRatioMediumBouncy + StiffnessMedium` springs on `ClayCard`, `ClayButton`, `HeaderBackButton`, and `ClayDialogPill` with shared `ClayPressDownSpec` (`60ms` `FastOutSlowInEasing`) and `ClayPressReleaseSpec` (`DampingRatioNoBouncy`, `StiffnessHigh`) so buttons snap cleanly back up without lingering/wobbling. Removed per-press `shadowBlurRadius`/`shadowOffsetY` `drawWithCache` rebuilds on `HeaderBackButton` (moved vertical press shift to `graphicsLayer`). Upgraded `AnimatedVisibility` on **Settings → Download Dictionary** (`SettingsScreen.kt`), **Hunt → Play Your Own Paragraph** (`HomeScreen.kt`), and **Online → Daily Top 20** (`GlobalChallengeComponents.kt`) to crisp `tween` expand/collapse transitions (`180ms` in / `140ms` out).
- `2026-12-30`: **Difficulty Selector → 3D Printing-Press Odometer Roller (`HuntLevelArcDial.kt`)** — Replaced the semicircular arc speedometer with a compact horizontal 3D cylindrical odometer drum using the exact 11-level `HuntLevelDialPalette` colors (`LV 0` calm green → `LV 5` amber gold → `LV 10` royal plum). Features foreshortened perspective tiles with cylindrical depth shading & top gloss, raised center viewfinder frame with top/bottom mechanical notches, left/right housing edge vignettes, synced `LV X · Label` badge pill, crisp non-bouncy detent snap (`dampingRatio = 0.86f`), tap-to-jump inverse cylinder projection, haptics on each tick, and a clickable 11-segment color detent rail underneath. Preserved `HuntLevelArcDialCard` signature, all `testTag`s, accessibility semantics, and `HuntLevelInfoDialog`.
- `2026-12-30`: **Scottish Fold Cat Vector Placeholder & 55 Profession Avatars** — Built an accurate sitting **Scottish Fold cat** `VectorDrawable` (`ic_avatar_cat_neutral.xml`, matched to `1798622073188_e20f6fee.png`) as the default profile placeholder and generated **55 circular pastel-background profession bust `VectorDrawable` XMLs** (`120×120`, clipped with crisp `#181614` ink ring, `0.88x` inner breathing room, **no magnifying glass**) built on the same Scottish Fold cat base—including all 10 showcase avatars from `1798628260236_1516a4e9.png` (`Consultant`, `Doctor`, `Gamer`, `Chef`, `Professor`, `Scientist`, `Civil Eng`, `Illustrator`, `Astronaut`, `Support`) plus all 45 additional requested professions (`335.5 KB` total across 64 XMLs incl. 8 preserved legacy animals). Deleted all 21 old yellow-background `img_avatar_*.jpg` files (`520 KB` removed). Updated `AvatarCatalog.ALL` (`GameModels.kt`, 56 unique IDs/labels), `AvatarDrawables.kt` (direct instant `painterResource()`, removed Coil dependency), `OnlineAvatarBadge` framing (`OnlineScreen.kt`), and commented out unused `libs.coil.compose` in `app/build.gradle.kts`. Visually QA'd all 56 rendered vectors via contact sheets. Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.CloudSyncAndBitsetTest` green.
- `2026-12-30`: **Default Profile Icon → Circular Sky-Blue Bust (`ic_avatar_cat_neutral.xml`)** — Saved the full-body sitting Scottish Fold cat vector as `app/src/main/res/drawable/ic_mascot_cat_fullbody.xml` for future animations, and replaced `ic_avatar_cat_neutral.xml` with an accurate circular pastel sky-blue (`#D7E6F9`) bust vector matching `1798630177736_84844c19.png` (folded ears, dot eyes, cream nose, `:3` smile, chin crease, 3 whiskers/side, double-puff shoulders, crisp `#141210` outer ring). Updated `avatar_cat_neutral` colors (`bgTintHex = 0xFFD7E6F9L`, `accentHex = 0xFF3E5F8AL`) in `GameModels.kt`. Visually verified preview and `compile_applet` green.
- `2026-12-30`: **Delete Account Google Re-Auth Notice & Mismatch Guard** — Added `needsRecentLogin` banner (`delete_account_reauth_notice`, amber clay card with `Icons.Rounded.VerifiedUser`) on `DeleteAccountScreen.kt` directly above the 5s hold instruction whenever `authRepository.needsRecentLogin()` is `true`, explicitly telling the player to select their signed-in email in the Google chooser after holding for 5s. Exposed `needsRecentLoginForAccountDelete()` on `LexiHuntViewModel.kt`, wired in `LexiHuntApp.kt`, added localized strings in `strings.xml`, and added an exact email match check in `AuthRepository.reauthenticateWithGoogle()` so picking a different account returns a clear localized error naming the expected email. Verified `compile_applet` green.
- `2026-12-30`: **Create Room Redesign (1v1 & 2v2) — 12 Word Chips, Detent Clue Slider, Symmetrical Clue Types & All 50 Hunt Topics** — Updated `VsModeConstants` (`GameModels.kt`: `DEFAULT_TOPIC_ID = "surprise_mix"`, `MIN_CUSTOM_WORDS = 500`, `DEFAULT_CUSTOM_WORDS = 2_000`, `MIN_CUSTOM_CLUES = 4`, `MAX_CUSTOM_CLUES = 30`, 12 word presets `500..15_000`, `formatWordCountChipLabel` for `"500"`–`"5000"` and `"6k"`–`"15k"`). Rebuilt `MultiplayerPackCatalog` (`MultiplayerModels.kt`) directly from all 50 `HuntTopicsCatalog.all` topics (`category`, `colorSlot`, `categories`, `legacyFallback`, `findById`). Updated `CdnPackManager.kt` (`loadMultiplayerSegments`) to reuse `resolveTopicDescriptor` so both `<id>` and `topic_<id>` resolve cleanly, and `MultiplayerCoordinator.kt` to use `findById` plus deterministic seed-based `surprise_mix` pack selection so all players load the exact same CDN pack and SHA-256 hash. Rewrote `CreateMultiplayerRoomScreen.kt` with a symmetrical **4×3** word count chip grid, a tactile Clay detent slider (`4..30` clues, milestone dots/labels, haptics, tier badge, accessibility semantics, and flanking `48.dp` `±1` steppers), a symmetrical **2×4** clue types grid (8 chips), and a searchable, category-filterable **50-topic** 2-column grid rendered directly inside the single outer `LazyColumn`. Confirmed `firestore.rules` required **zero edits** (`wordCount` `200..30000`, `clueCount`/`totalRounds` `1..60`, `clueTypes` `1..8`, `topicId` `1..64` chars). Verified `compile_applet` and `./gradlew :app:testDebugUnitTest --tests com.example.MultiplayerPassageBuilderTest --tests com.example.MultiplayerScoringTest --tests com.example.MultiplayerRoundTransitionTest` green.
- `2026-12-30`: **Create Room Header Overlap & Inline Create Button Fix (`CreateMultiplayerRoomScreen.kt`)** — Wrapped `NoOverscroll`/`LazyColumn` (which uses `verticalSpringBounce()` `graphicsLayer { translationY }`) in a `.weight(1f).fillMaxWidth().clipToBounds()` `Box` and gave the top bar an explicit `.background(ClayCanvas)` so scrolled/bouncing cards never draw over the header. Removed the detached floating white footer `Surface` and moved the `Create 1v1 Room` / `Create 2v2 Room` `ClayButton` directly inside the `LazyColumn` as its final inline item (`bottom = 24.dp` padding). Verified `compile_applet` green.
