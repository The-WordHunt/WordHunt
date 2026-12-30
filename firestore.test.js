const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CAROL_UID = "carol_uid_003";
const DAVE_UID = "dave_uid_004";
const OUTSIDER_UID = "outsider_uid_999";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function dbFor(uid) {
  return testEnv.authenticatedContext(uid).firestore();
}

function unauthDb() {
  return testEnv.unauthenticatedContext().firestore();
}

function makeUserProfile(uid, overrides = {}) {
  const ts = nowPast(5000);
  return {
    uid,
    email: `${uid}@example.com`,
    username: `player_${uid.slice(0, 6)}`,
    displayName: "Word Hunter",
    avatarId: "avatar_owl",
    rankTier: "Reader",
    onlinePoints: 120,
    wins: 4,
    losses: 1,
    draws: 1,
    schemaVersion: 2,
    journeyLevel: 700,
    completedCampaignLevelsBits: "AAAA",
    masteryDiamondLevelsBits: "AAAA",
    campaignLevelStarsPacked: "AAAA",
    campaignLevelMasteryPacked: "AAAA",
    campaignLevelAttemptsJson: "{}",
    unlockedCampaignBatches: 7,
    huntTopicTiers: { history: 4, science: 2 },
    coins: 2450,
    diamonds: 12,
    streakDays: 9,
    lastPlayedEpochDay: 20402,
    totalSolved: 720,
    ownedReadingThemes: ["warm_cream", "vintage_sepia"],
    activeReadingThemeId: "vintage_sepia",
    ownedReadingFonts: ["plus_jakarta_sans", "literata"],
    activeReadingFontId: "literata",
    monthlyCycleNumber: 2,
    monthlyCycleStartEpochDay: 20400,
    monthlyClaimedDays: [1, 2, 3],
    monthlyLastClaimEpochDay: 20402,
    dailySolvedDate: "2026-12-27",
    dailyStreak: 3,
    dailyBestAccuracyPct: 95,
    dailyBestSeconds: 48,
    onlineRewardDate: "2026-12-27",
    onlineRewardWinsToday: 2,
    onlineRewardOpponentsToday: { [BOB_UID]: 1 },
    lastDeviceId: "device_test_01",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeUsernameEntry(uid, username, overrides = {}) {
  return {
    uid,
    username,
    displayName: "Word Hunter",
    avatarId: "avatar_owl",
    rankTier: "Reader",
    createdAt: nowPast(4000),
    ...overrides,
  };
}

function makeRoom(roomId, hostUid, overrides = {}) {
  const ts = nowPast(5000);
  return {
    roomCode: "AB12CD",
    hostUid,
    mode: "PVP_1V1",
    status: "LOBBY",
    difficultyLevel: 4,
    topicId: "history",
    memberUids: [hostUid],
    invitedUids: [],
    teamA: [hostUid],
    teamB: [],
    passage: {
      sourceType: "CDN_TOPIC",
      packId: "history_pack_1",
      segmentIds: ["seg_01", "seg_02"],
      targetWordCount: 120,
      difficultyLevel: 4,
      displayMode: "CLEAN",
      seed: 424242,
      sha256Hint: "abc123",
      sharedClues: ["clue_1", "clue_2", "clue_3"],
    },
    passageHash: "sha256_deadbeef",
    totalRounds: 5,
    currentRoundIndex: 0,
    roundStartedAtMs: 0,
    roundGraceEndsAtMs: 0,
    roundFirstTeam: null,
    teamAPoints: 0,
    teamBPoints: 0,
    rounds: {},
    winnerTeam: null,
    startsAtMs: 0,
    endedAtMs: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeRoomCode(roomId, hostUid, roomCode = "AB12CD", overrides = {}) {
  const ts = nowPast(5000);
  return {
    roomId,
    hostUid,
    roomCode,
    mode: "PVP_1V1",
    status: "LOBBY",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeRoomPlayer(uid, memberUids, team, overrides = {}) {
  const ts = nowPast(4000);
  return {
    uid,
    memberUids,
    username: `player_${uid.slice(0, 6)}`,
    displayName: "Player",
    avatarId: "avatar_owl",
    team,
    ready: false,
    passageHashVerified: false,
    totalPoints: 0,
    roundsWon: 0,
    totalFound: 0,
    totalMistakes: 0,
    hintsUsed: 0,
    clueHelpersUsed: 0,
    lastHeartbeatMs: Date.now() - 1000,
    disconnected: false,
    forfeited: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeInvite(roomId, fromUid, toUid, overrides = {}) {
  const ts = nowPast(4000);
  return {
    roomId,
    fromUid,
    fromUsername: "alice_hunter",
    fromAvatarId: "avatar_owl",
    toUid,
    toUsername: "bob_hunter",
    mode: "PVP_1V1",
    difficultyLevel: 4,
    topicId: "history",
    teamSlot: "B",
    status: "PENDING",
    expiresAtMs: Date.now() + 300000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeRoundEntry(roundIndex, overrides = {}) {
  return {
    roundIndex,
    teamALocked: false,
    teamAFinderUid: null,
    teamAPoints: 0,
    teamAWrongTaps: 0,
    teamAAssistsUsed: 0,
    teamAElapsedMs: 0,
    teamAClaimedAtMs: null,
    teamBLocked: false,
    teamBFinderUid: null,
    teamBPoints: 0,
    teamBWrongTaps: 0,
    teamBAssistsUsed: 0,
    teamBElapsedMs: 0,
    teamBClaimedAtMs: null,
    graceSecondsGranted: 0,
    rivalTeamWithGrace: null,
    closed: false,
    ...overrides,
  };
}

function makeDailyEntry(uid, overrides = {}) {
  return {
    uid,
    username: `player_${uid.slice(0, 6)}`,
    displayName: "Word Hunter",
    avatarId: "avatar_fox",
    rankTier: "Sleuth",
    score: 1420,
    accuracyPct: 96,
    hintsUsed: 1,
    elapsedSeconds: 54,
    submittedAt: nowPast(2000),
    ...overrides,
  };
}

async function seedRoom(roomId, hostUid, roomOverrides = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`rooms/${roomId}`).set(makeRoom(roomId, hostUid, roomOverrides));
  });
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: emulatorHost,
      port: emulatorPort,
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

// ============================================================
// 0. Unauthenticated Baseline & Removed Legacy Collections
// ============================================================
test("unauthenticated users are denied across all collections", async () => {
  const db = unauthDb();
  await assertFails(db.doc(`users/${ALICE_UID}`).get());
  await assertFails(db.doc("usernames/alice_hunter").get());
  await assertFails(db.doc("invites/inv_1").get());
  await assertFails(db.doc("roomCodes/AB12CD").get());
  await assertFails(db.doc("rooms/room_1").get());
  await assertFails(db.doc(`rooms/room_1/players/${ALICE_UID}`).get());
  await assertFails(db.doc("rooms/room_1/rounds/0").get());
  await assertFails(db.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).get());
});

test("legacy stakeLedger collection is completely denied", async () => {
  const db = dbFor(ALICE_UID);
  await assertFails(
    db.doc("stakeLedger/tx_1").set({
      roomId: "room_1",
      uid: ALICE_UID,
      txType: "LOCK",
      amountCoins: 100,
      createdAt: nowPast(),
    })
  );
  await assertFails(db.doc("stakeLedger/tx_1").get());
});

// ============================================================
// 1. /users/{uid}
// ============================================================
test("users: owner CRUD, no list, no delete, cross-user denied", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).get());

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}`).update({
      coins: 2600,
      wins: 5,
      avatarId: "avatar_fox",
      rankTier: "Sleuth",
      onlineRewardWinsToday: 3,
      onlineRewardOpponentsToday: { [BOB_UID]: 2 },
      updatedAt: nowPast(500),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).update({ coins: 99999, updatedAt: nowPast(500) }));

  // List always denied; cross-user delete denied; owner delete allowed
  await assertFails(aliceDb.collection("users").limit(10).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).delete());
});

test("users: rejects legacy dead fields, ghost fields, future timestamps, and out-of-range values", async () => {
  const aliceDb = dbFor(ALICE_UID);

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { pureReadCount: 10 }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { checkInStreakDay: 3 }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { weeklyDiamondConversionsUsed: 1 }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { updatedAt: futureDate() }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { coins: -5 }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { displayName: "A".repeat(25) }))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID, { onlineRewardWinsToday: 25 }))
  );

  // Immutable uid / createdAt check
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}`).set(makeUserProfile(ALICE_UID)));
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({ uid: BOB_UID, updatedAt: nowPast(500) })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}`).update({ createdAt: nowPast(100), updatedAt: nowPast(500) })
  );
});

// ============================================================
// 2. /usernames/{normalizedUsername}
// ============================================================
test("usernames: atomic claim, bounded search, uniqueness, owner-only delete", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);

  await assertSucceeds(
    aliceDb.doc("usernames/alice_hunter").set(makeUsernameEntry(ALICE_UID, "alice_hunter"))
  );

  // Duplicate steal denied
  await assertFails(
    bobDb.doc("usernames/alice_hunter").set(makeUsernameEntry(BOB_UID, "alice_hunter"))
  );

  // Update always denied
  await assertFails(
    aliceDb.doc("usernames/alice_hunter").update({ displayName: "New Name" })
  );

  // Bounded list allowed, unbounded list denied
  await assertSucceeds(bobDb.collection("usernames").limit(10).get());
  await assertFails(bobDb.collection("usernames").get());
  await assertFails(bobDb.collection("usernames").limit(50).get());

  // Non-owner delete denied; owner delete allowed
  await assertFails(bobDb.doc("usernames/alice_hunter").delete());
  await assertSucceeds(aliceDb.doc("usernames/alice_hunter").delete());

  // Invalid avatarId or uppercase handle denied
  await assertFails(
    aliceDb.doc("usernames/Alice").set(makeUsernameEntry(ALICE_UID, "Alice"))
  );
  await assertFails(
    aliceDb.doc("usernames/alice_ok").set(makeUsernameEntry(ALICE_UID, "alice_ok", { avatarId: "BAD-ICON!" }))
  );
});

// ============================================================
// 3. /invites/{inviteId}
// ============================================================
test("invites: participant privacy, lifecycle lock, rejects legacy stakeCoins", async () => {
  await seedRoom("room_inv_1", ALICE_UID);
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const carolDb = dbFor(CAROL_UID);

  // Legacy stakeCoins rejected
  await assertFails(
    aliceDb.doc("invites/inv_bad").set(makeInvite("room_inv_1", ALICE_UID, BOB_UID, { stakeCoins: 100 }))
  );

  // Non-host cannot send invite for Alice's room
  await assertFails(
    carolDb.doc("invites/inv_spoof").set(makeInvite("room_inv_1", CAROL_UID, BOB_UID))
  );

  // Host creates invite with difficultyLevel + topicId + fromAvatarId + custom settings
  await assertSucceeds(
    aliceDb.doc("invites/inv_1").set(
      makeInvite("room_inv_1", ALICE_UID, BOB_UID, {
        wordCount: 5000,
        clueCount: 10,
        clueTypes: ["SYNONYM", "CONTEXT"],
      })
    )
  );

  // Invalid custom settings rejected on invite
  await assertFails(
    aliceDb.doc("invites/inv_bad_wc").set(makeInvite("room_inv_1", ALICE_UID, BOB_UID, { wordCount: 50 }))
  );
  await assertFails(
    aliceDb.doc("invites/inv_bad_cc").set(makeInvite("room_inv_1", ALICE_UID, BOB_UID, { clueCount: 99 }))
  );
  await assertFails(
    aliceDb.doc("invites/inv_bad_ct").set(makeInvite("room_inv_1", ALICE_UID, BOB_UID, { clueTypes: [] }))
  );

  // Outsider denied get
  await assertFails(carolDb.doc("invites/inv_1").get());

  // Participant bounded queries succeed; unbounded or > 100 denied
  await assertSucceeds(bobDb.collection("invites").where("toUid", "==", BOB_UID).limit(25).get());
  await assertSucceeds(aliceDb.collection("invites").where("fromUid", "==", ALICE_UID).limit(100).get());
  await assertFails(bobDb.collection("invites").where("toUid", "==", BOB_UID).get());
  await assertFails(aliceDb.collection("invites").where("fromUid", "==", ALICE_UID).limit(101).get());

  // Sender cannot accept on recipient's behalf
  await assertFails(
    aliceDb.doc("invites/inv_1").update({ status: "ACCEPTED", updatedAt: nowPast(500) })
  );

  // Recipient accepts
  await assertSucceeds(
    bobDb.doc("invites/inv_1").update({ status: "ACCEPTED", updatedAt: nowPast(500) })
  );

  // Terminal lock prevents reverting ACCEPTED -> DECLINED; outsider cannot delete ACCEPTED, participant can
  await assertFails(
    bobDb.doc("invites/inv_1").update({ status: "DECLINED", updatedAt: nowPast(200) })
  );
  await assertFails(carolDb.doc("invites/inv_1").delete());
  await assertSucceeds(bobDb.doc("invites/inv_1").delete());

  // Declined invite can be deleted by participant
  await assertSucceeds(
    aliceDb.doc("invites/inv_2").set(makeInvite("room_inv_1", ALICE_UID, BOB_UID))
  );
  await assertSucceeds(
    bobDb.doc("invites/inv_2").update({ status: "DECLINED", updatedAt: nowPast(200) })
  );
  await assertSucceeds(bobDb.doc("invites/inv_2").delete());
});

// ============================================================
// 4. /roomCodes/{roomCode}
// ============================================================
test("roomCodes: exact 6-char get, atomic batch create, no list, terminal lock", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);

  // Orphan roomCode without matching room denied
  await assertFails(
    aliceDb.doc("roomCodes/ZZ99XX").set(makeRoomCode("missing_room", ALICE_UID, "ZZ99XX"))
  );

  // Atomic batch create of room + roomCode succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc("rooms/room_code_1"), makeRoom("room_code_1", ALICE_UID, { roomCode: "ZZ99XX" }));
  batch.set(aliceDb.doc("roomCodes/ZZ99XX"), makeRoomCode("room_code_1", ALICE_UID, "ZZ99XX"));
  await assertSucceeds(batch.commit());

  // Signed-in exact get succeeds; list scraping denied
  await assertSucceeds(bobDb.doc("roomCodes/ZZ99XX").get());
  await assertFails(bobDb.collection("roomCodes").limit(5).get());

  // Non-host update/delete denied
  await assertFails(bobDb.doc("roomCodes/ZZ99XX").update({ status: "CANCELLED", updatedAt: nowPast(200) }));
  await assertFails(bobDb.doc("roomCodes/ZZ99XX").delete());

  // Host transitions to COMPLETED, then terminal lock blocks further updates
  await assertSucceeds(
    aliceDb.doc("roomCodes/ZZ99XX").update({ status: "COMPLETED", updatedAt: nowPast(200) })
  );
  await assertFails(
    aliceDb.doc("roomCodes/ZZ99XX").update({ status: "LOBBY", updatedAt: nowPast(100) })
  );
});

// ============================================================
// 5. /rooms/{roomId} & /rooms/{roomId}/players/{uid}
// ============================================================
test("rooms & players: atomic join, decline, team swap, member query, outsider denial, legacy fields rejected", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);
  const outsiderDb = dbFor(OUTSIDER_UID);

  // Legacy stakeCoins / rakePercent rejected on room create
  await assertFails(
    aliceDb.doc("rooms/room_bad").set(makeRoom("room_bad", ALICE_UID, { stakeCoins: 50, rakePercent: 5 }))
  );

  // Invalid custom settings rejected on room create
  await assertFails(
    aliceDb.doc("rooms/room_bad_wc").set(makeRoom("room_bad_wc", ALICE_UID, { wordCount: 50000 }))
  );
  await assertFails(
    aliceDb.doc("rooms/room_bad_cc").set(makeRoom("room_bad_cc", ALICE_UID, { clueCount: 0 }))
  );
  await assertFails(
    aliceDb.doc("rooms/room_bad_ct").set(makeRoom("room_bad_ct", ALICE_UID, { clueTypes: [] }))
  );

  // Host creates room + self player doc atomically with custom settings
  const hostBatch = aliceDb.batch();
  hostBatch.set(
    aliceDb.doc("rooms/room_pvp_1"),
    makeRoom("room_pvp_1", ALICE_UID, {
      invitedUids: [BOB_UID, CAROL_UID],
      wordCount: 5000,
      clueCount: 10,
      clueTypes: ["SYNONYM", "CONTEXT"],
    })
  );
  hostBatch.set(
    aliceDb.doc(`rooms/room_pvp_1/players/${ALICE_UID}`),
    makeRoomPlayer(ALICE_UID, [ALICE_UID], "A")
  );
  await assertSucceeds(hostBatch.commit());

  // Custom settings are immutable after room creation
  await assertFails(
    aliceDb.doc("rooms/room_pvp_1").update({ wordCount: 10000, updatedAt: nowPast(400) })
  );
  await assertFails(
    aliceDb.doc("rooms/room_pvp_1").update({ clueCount: 20, updatedAt: nowPast(400) })
  );
  await assertFails(
    aliceDb.doc("rooms/room_pvp_1").update({ clueTypes: ["MIXED"], updatedAt: nowPast(400) })
  );

  // Outsider denied get/list
  await assertFails(outsiderDb.doc("rooms/room_pvp_1").get());
  await assertFails(outsiderDb.doc(`rooms/room_pvp_1/players/${ALICE_UID}`).get());
  await assertFails(outsiderDb.collection("rooms/room_pvp_1/players").get());

  // Invited player Carol declines -> removes only self
  await assertSucceeds(
    dbFor(CAROL_UID).doc("rooms/room_pvp_1").update({
      invitedUids: [BOB_UID],
      updatedAt: nowPast(500),
    })
  );

  // Bob joins atomically: updates room, updates Alice's memberUids, creates Bob's player doc
  const bobBatch = bobDb.batch();
  bobBatch.update(bobDb.doc("rooms/room_pvp_1"), {
    memberUids: [ALICE_UID, BOB_UID],
    invitedUids: [],
    teamB: [BOB_UID],
    updatedAt: nowPast(400),
  });
  bobBatch.update(bobDb.doc(`rooms/room_pvp_1/players/${ALICE_UID}`), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: nowPast(400),
  });
  bobBatch.set(
    bobDb.doc(`rooms/room_pvp_1/players/${BOB_UID}`),
    makeRoomPlayer(BOB_UID, [ALICE_UID, BOB_UID], "B")
  );
  await assertSucceeds(bobBatch.commit());

  // Member list queries succeed (bounded <= 20 on rooms; no get() in list!)
  await assertSucceeds(
    bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).limit(10).get()
  );
  await assertFails(
    bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).limit(21).get()
  );
  await assertSucceeds(
    bobDb.collection("rooms/room_pvp_1/players").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Self telemetry update succeeds; cross-player telemetry denied
  await assertSucceeds(
    bobDb.doc(`rooms/room_pvp_1/players/${BOB_UID}`).update({
      ready: true,
      passageHashVerified: true,
      totalPoints: 250,
      roundsWon: 2,
      totalFound: 2,
      totalMistakes: 1,
      hintsUsed: 1,
      clueHelpersUsed: 0,
      updatedAt: nowPast(200),
    })
  );
  await assertFails(
    bobDb.doc(`rooms/room_pvp_1/players/${ALICE_UID}`).update({ totalPoints: 0, updatedAt: nowPast(200) })
  );

  // Legacy stakeLocked rejected on player
  await assertFails(
    bobDb.doc(`rooms/room_pvp_1/players/${BOB_UID}`).update({ stakeLocked: true, updatedAt: nowPast(200) })
  );

  // Host LOBBY team swap allowed; Bob self team swap denied
  await assertFails(
    bobDb.doc(`rooms/room_pvp_1/players/${BOB_UID}`).update({ team: "A", updatedAt: nowPast(200) })
  );
  await assertSucceeds(
    aliceDb.doc(`rooms/room_pvp_1/players/${BOB_UID}`).update({ team: "A", updatedAt: nowPast(200) })
  );
});

test("rooms: IN_PROGRESS round sync allowed by member and COMPLETED terminal lock enforced", async () => {
  await seedRoom("room_sync_1", ALICE_UID, {
    status: "IN_PROGRESS",
    memberUids: [ALICE_UID, BOB_UID],
    teamA: [ALICE_UID],
    teamB: [BOB_UID],
  });
  const bobDb = dbFor(BOB_UID);

  // Non-host member can sync round progress during IN_PROGRESS
  await assertSucceeds(
    bobDb.doc("rooms/room_sync_1").update({
      currentRoundIndex: 1,
      roundFirstTeam: "B",
      roundGraceEndsAtMs: Date.now() + 7000,
      teamBPoints: 180,
      updatedAt: nowPast(300),
    })
  );

  // Member finalizes match -> COMPLETED
  await assertSucceeds(
    bobDb.doc("rooms/room_sync_1").update({
      status: "COMPLETED",
      winnerTeam: "B",
      endedAtMs: Date.now() - 100,
      updatedAt: nowPast(100),
    })
  );

  // Terminal lock prevents edits once COMPLETED
  await assertFails(
    dbFor(ALICE_UID).doc("rooms/room_sync_1").update({
      status: "IN_PROGRESS",
      updatedAt: nowPast(50),
    })
  );
});

test("rooms & players: host-only delete after COMPLETED/CANCELLED (no rounds subcollection)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc("rooms/room_active").set(
      makeRoom("room_active", ALICE_UID, {
        status: "IN_PROGRESS",
        memberUids: [ALICE_UID, BOB_UID],
        teamA: [ALICE_UID],
        teamB: [BOB_UID],
      })
    );
    await db.doc(`rooms/room_active/players/${ALICE_UID}`).set(
      makeRoomPlayer(ALICE_UID, [ALICE_UID, BOB_UID], "A")
    );

    await db.doc("rooms/room_done").set(
      makeRoom("room_done", ALICE_UID, {
        roomCode: "DD44FF",
        status: "COMPLETED",
        winnerTeam: "A",
        memberUids: [ALICE_UID, BOB_UID],
        teamA: [ALICE_UID],
        teamB: [BOB_UID],
        rounds: { "0": makeRoundEntry(0, { closed: true }) },
      })
    );
    await db.doc("roomCodes/DD44FF").set(
      makeRoomCode("room_done", ALICE_UID, "DD44FF", { status: "COMPLETED" })
    );
    await db.doc(`rooms/room_done/players/${ALICE_UID}`).set(
      makeRoomPlayer(ALICE_UID, [ALICE_UID, BOB_UID], "A")
    );
    await db.doc(`rooms/room_done/players/${BOB_UID}`).set(
      makeRoomPlayer(BOB_UID, [ALICE_UID, BOB_UID], "B")
    );
  });

  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);

  // Active (IN_PROGRESS) room cannot be deleted even by host
  await assertFails(aliceDb.doc(`rooms/room_active/players/${ALICE_UID}`).delete());
  await assertFails(aliceDb.doc("rooms/room_active").delete());

  // Non-host (Bob) cannot delete COMPLETED room or players
  await assertFails(bobDb.doc(`rooms/room_done/players/${BOB_UID}`).delete());
  await assertFails(bobDb.doc("rooms/room_done").delete());

  // Host (Alice) deletes player docs, then parent room (including embedded rounds map) + roomCode
  await assertSucceeds(aliceDb.doc(`rooms/room_done/players/${ALICE_UID}`).delete());
  await assertSucceeds(aliceDb.doc(`rooms/room_done/players/${BOB_UID}`).delete());
  await assertSucceeds(aliceDb.doc("rooms/room_done").delete());
  await assertSucceeds(aliceDb.doc("roomCodes/DD44FF").delete());
});

// ============================================================
// 6. rooms/{roomId}.rounds map (write-once per team; subcollection denied)
// ============================================================
test("rooms.rounds map: enforces write-once-per-team, cross-team guard, grace bounds, key lock, and subcollection removal", async () => {
  await seedRoom("room_tvt_1", ALICE_UID, {
    mode: "TVT_2V2",
    status: "IN_PROGRESS",
    currentRoundIndex: 0,
    totalRounds: 3,
    memberUids: [ALICE_UID, CAROL_UID, BOB_UID, DAVE_UID],
    teamA: [ALICE_UID, CAROL_UID],
    teamB: [BOB_UID, DAVE_UID],
  });

  const aliceDb = dbFor(ALICE_UID);
  const carolDb = dbFor(CAROL_UID); // Alice's teammate on Team A
  const bobDb = dbFor(BOB_UID);
  const outsiderDb = dbFor(OUTSIDER_UID);

  // Legacy rounds subcollection is completely denied even for room members
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1/rounds/0").set(makeRoundEntry(0))
  );
  await assertFails(aliceDb.doc("rooms/room_tvt_1/rounds/0").get());

  // Cannot create room with pre-populated rounds map
  await assertFails(
    aliceDb.doc("rooms/room_prefill").set(
      makeRoom("room_prefill", ALICE_UID, {
        rounds: { "0": makeRoundEntry(0) },
      })
    )
  );

  // Grace seconds > 15 rejected
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.0": makeRoundEntry(0, {
        teamALocked: true,
        teamAFinderUid: ALICE_UID,
        teamAPoints: 150,
        teamAWrongTaps: 8,
        teamAAssistsUsed: 0,
        teamAElapsedMs: 12000,
        teamAClaimedAtMs: Date.now() - 1000,
        graceSecondsGranted: 16,
        rivalTeamWithGrace: "B",
      }),
      updatedAt: nowPast(200),
    })
  );

  // Cross-team lock rejected (Alice on Team A cannot lock Team B)
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.0": makeRoundEntry(0, {
        teamBLocked: true,
        teamBFinderUid: ALICE_UID,
        teamBPoints: 150,
        teamBClaimedAtMs: Date.now() - 1000,
        graceSecondsGranted: 5,
        rivalTeamWithGrace: "A",
      }),
      updatedAt: nowPast(200),
    })
  );

  // Wrong round key (not currentRoundIndex) rejected
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.1": makeRoundEntry(1, {
        teamALocked: true,
        teamAFinderUid: ALICE_UID,
        teamAPoints: 150,
        teamAClaimedAtMs: Date.now() - 1000,
        graceSecondsGranted: 5,
        rivalTeamWithGrace: "B",
      }),
      updatedAt: nowPast(200),
    })
  );

  // Modifying > 1 round key in a single update rejected
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.0": makeRoundEntry(0, { closed: true }),
      "rounds.1": makeRoundEntry(1, { closed: true }),
      updatedAt: nowPast(200),
    })
  );

  // Outsider denied reading room
  await assertFails(outsiderDb.doc("rooms/room_tvt_1").get());

  // Team A (Alice) locks Round 0 first with 9s grace window
  const aliceClaimTs = Date.now() - 1500;
  const aliceRound0 = makeRoundEntry(0, {
    teamALocked: true,
    teamAFinderUid: ALICE_UID,
    teamAPoints: 180,
    teamAWrongTaps: 2,
    teamAAssistsUsed: 0,
    teamAElapsedMs: 14200,
    teamAClaimedAtMs: aliceClaimTs,
    graceSecondsGranted: 9,
    rivalTeamWithGrace: "B",
  });
  await assertSucceeds(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.0": aliceRound0,
      teamAPoints: 180,
      roundFirstTeam: "A",
      roundGraceEndsAtMs: aliceClaimTs + 9000,
      updatedAt: nowPast(200),
    })
  );

  // Team A cannot overwrite its locked slot (neither Alice nor teammate Carol!)
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      "rounds.0": { ...aliceRound0, teamAPoints: 500 },
      updatedAt: nowPast(200),
    })
  );
  await assertFails(
    carolDb.doc("rooms/room_tvt_1").update({
      "rounds.0": { ...aliceRound0, teamAFinderUid: CAROL_UID },
      updatedAt: nowPast(200),
    })
  );

  // Team B cannot tamper with graceSecondsGranted when locking second
  const bobRound0 = {
    ...aliceRound0,
    teamBLocked: true,
    teamBFinderUid: BOB_UID,
    teamBPoints: 140,
    teamBWrongTaps: 1,
    teamBAssistsUsed: 1,
    teamBElapsedMs: 19500,
    teamBClaimedAtMs: Date.now() - 500,
    closed: true,
  };
  await assertFails(
    bobDb.doc("rooms/room_tvt_1").update({
      "rounds.0": { ...bobRound0, graceSecondsGranted: 15 },
      updatedAt: nowPast(200),
    })
  );

  // Team B (Bob) locks second, closes round 0, and advances currentRoundIndex -> 1 atomically
  await assertSucceeds(
    bobDb.doc("rooms/room_tvt_1").update({
      "rounds.0": bobRound0,
      teamBPoints: 140,
      currentRoundIndex: 1,
      roundFirstTeam: null,
      roundGraceEndsAtMs: 0,
      roundStartedAtMs: Date.now() - 400,
      updatedAt: nowPast(200),
    })
  );

  // AFK expiry close allowed on untouched round 1
  await assertSucceeds(
    bobDb.doc("rooms/room_tvt_1").update({
      "rounds.1": makeRoundEntry(1, { closed: true }),
      currentRoundIndex: 2,
      roundFirstTeam: null,
      roundGraceEndsAtMs: 0,
      roundStartedAtMs: Date.now() - 300,
      updatedAt: nowPast(150),
    })
  );

  // Cannot reopen or mutate closed round 0 (even by overwriting key 0 back to open)
  await assertFails(
    bobDb.doc("rooms/room_tvt_1").update({
      "rounds.0": { ...bobRound0, closed: false },
      updatedAt: nowPast(100),
    })
  );

  // Cannot delete a round entry from rounds map
  await assertFails(
    aliceDb.doc("rooms/room_tvt_1").update({
      rounds: { "1": makeRoundEntry(1, { closed: true }) },
      updatedAt: nowPast(100),
    })
  );
});

// ============================================================
// 7. /dailyChallenges/{utcDateKey}/entries/{uid}
// ============================================================
test("dailyChallenges: valid create, bounded leaderboard query, invalid date/spoof/future/dup denied", async () => {
  const aliceDb = dbFor(ALICE_UID);
  const bobDb = dbFor(BOB_UID);

  // Invalid date key denied
  await assertFails(
    aliceDb.doc(`dailyChallenges/20261227/entries/${ALICE_UID}`).set(makeDailyEntry(ALICE_UID))
  );

  // Cross-user spoof denied
  await assertFails(
    aliceDb.doc(`dailyChallenges/2026-12-27/entries/${BOB_UID}`).set(makeDailyEntry(BOB_UID))
  );

  // Future submittedAt denied
  await assertFails(
    aliceDb
      .doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`)
      .set(makeDailyEntry(ALICE_UID, { submittedAt: futureDate() }))
  );

  // Out-of-bounds accuracy denied
  await assertFails(
    aliceDb
      .doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`)
      .set(makeDailyEntry(ALICE_UID, { accuracyPct: 105 }))
  );

  // Valid submissions by Alice and Bob
  await assertSucceeds(
    aliceDb.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).set(makeDailyEntry(ALICE_UID))
  );
  await assertSucceeds(
    bobDb
      .doc(`dailyChallenges/2026-12-27/entries/${BOB_UID}`)
      .set(makeDailyEntry(BOB_UID, { score: 1580, accuracyPct: 100 }))
  );

  // Bounded Top 50 leaderboard query succeeds; unbounded or > 100 denied
  await assertSucceeds(
    aliceDb
      .collection("dailyChallenges/2026-12-27/entries")
      .orderBy("score", "desc")
      .orderBy("accuracyPct", "desc")
      .orderBy("elapsedSeconds", "asc")
      .limit(50)
      .get()
  );
  await assertFails(aliceDb.collection("dailyChallenges/2026-12-27/entries").get());
  await assertFails(aliceDb.collection("dailyChallenges/2026-12-27/entries").limit(150).get());

  // Duplicate overwrite / update / cross-user delete denied; owner delete allowed
  await assertFails(
    aliceDb.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).set(makeDailyEntry(ALICE_UID, { score: 9999 }))
  );
  await assertFails(
    aliceDb.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).update({ score: 9999 })
  );
  await assertFails(bobDb.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).delete());
  await assertSucceeds(aliceDb.doc(`dailyChallenges/2026-12-27/entries/${ALICE_UID}`).delete());
});
