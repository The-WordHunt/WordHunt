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

- [ ] **Step 1 — Switch Firebase Config to `(default)` & Verify Google OAuth Plumbing**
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

- [ ] **Step 2 — Rewrite `firestore.rules`, `firebase-blueprint.json`, `firestore.indexes.json` & `firestore.test.js`**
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

- [ ] **Step 3 — Clean Cloud Sync & Profile Restore (`avatarId`, `displayName`, `rankTier`)**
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

- [ ] **Step 4 — Pure Kotlin Vs-Mode Round Engine & Anti-Farm Reward Rules**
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

- [ ] **Step 5 — Rewrite `MultiplayerModels.kt` & `MultiplayerRepository.kt` (Lean Transactions)**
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

- [ ] **Step 6 — Wire `MultiplayerCoordinator.kt` & Sticky Single-Clue `GameScreen` UI**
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

- [ ] **Step 7 — Redesign `OnlineScreen`, Profile Card, `MultiplayerLobbyScreen` & `MultiplayerResultScreen`**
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

- [ ] **Step 8 — Global Challenge (Daily) & Rank Badge Wiring *(Confirm Final Rules Before Coding)***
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

## Progress Log
- `2026-12-27`: Replaced previous completed Topics/RAM `plan.md` with this clean-slate **Firebase `(default)` Rebuild, Google OAuth & Online System Plan (Steps 1–9)** based on the design locked in `onlinetabdiscussion.md`. No code or Firebase config files modified yet.
