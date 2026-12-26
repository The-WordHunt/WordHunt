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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function makeUserProfile(uid, overrides = {}) {
  const ts = nowPast(5000);
  return {
    uid,
    email: `${uid}@example.com`,
    username: `player_${uid.slice(0, 6)}`,
    displayName: "Word Hunter",
    schemaVersion: 1,
    journeyLevel: 700,
    completedCampaignLevelsBits: "AAAA",
    pureReadCampaignLevelsBits: "AAAA",
    masteryDiamondLevelsBits: "AAAA",
    campaignLevelStarsPacked: "AAAA",
    campaignLevelMasteryPacked: "AAAA",
    unlockedCampaignBatches: 7,
    huntTopicTiers: { history: 4, science: 2 },
    coins: 2450,
    diamonds: 12,
    streakDays: 9,
    totalSolved: 720,
    dailyFreeDuelRewardsCount: 1,
    ownedReadingThemes: ["warm_cream", "vintage_sepia"],
    activeReadingThemeId: "vintage_sepia",
    ownedReadingFonts: ["plus_jakarta_sans", "lora"],
    activeReadingFontId: "lora",
    monthlyCycleNumber: 2,
    monthlyCycleStartEpochDay: 20400,
    monthlyClaimedDays: [1, 2, 3],
    monthlyLastClaimEpochDay: 20402,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeRoom(hostUid, overrides = {}) {
  const ts = nowPast(5000);
  return {
    roomCode: "AB12CD",
    hostUid,
    mode: "PVP_1V1",
    status: "LOBBY",
    stakeCoins: 0,
    rakePercent: 0,
    memberUids: [hostUid],
    invitedUids: [BOB_UID],
    teamA: [hostUid],
    teamB: [],
    passage: {
      sourceType: "TOPIC_PACK",
      packId: "topic_history",
      segmentIds: ["hist_01", "hist_02"],
      targetWordCount: 10000,
      difficultyLevel: 5,
      displayMode: "MIXED",
      seed: 424242,
      sha256Hint: "abc123",
    },
    passageHash: "abc123",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeRoomPlayer(uid, memberUids, overrides = {}) {
  const ts = nowPast(5000);
  return {
    uid,
    memberUids,
    username: uid === ALICE_UID ? "alice_wh" : "bob_wh",
    displayName: uid === ALICE_UID ? "Alice" : "Bob",
    team: uid === ALICE_UID ? "A" : "B",
    ready: false,
    passageHashVerified: false,
    foundCount: 0,
    totalWords: 12,
    score: 0,
    accuracyPct: 100,
    hintsUsed: 0,
    elapsedSeconds: 0,
    finished: false,
    lastHeartbeatMs: Date.now() - 1000,
    disconnected: false,
    forfeited: false,
    stakeLocked: false,
    stakeSettled: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeInvite(fromUid, toUid, roomId, overrides = {}) {
  const ts = nowPast(5000);
  return {
    roomId,
    fromUid,
    fromUsername: "alice_wh",
    toUid,
    toUsername: "bob_wh",
    mode: "PVP_1V1",
    targetWordCount: 10000,
    difficultyLevel: 5,
    stakeCoins: 0,
    teamSlot: "B",
    status: "PENDING",
    expiresAtMs: Date.now() + 300000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(makeUserProfile(ALICE_UID)));
  await assertFails(db.collection("usernames").doc("alice_wh").get());
  await assertFails(db.collection("invites").where("toUid", "==", ALICE_UID).get());
  await assertFails(db.collection("roomCodes").doc("AB12CD").get());
  await assertFails(db.collection("rooms").doc("room_1").get());
  await assertFails(db.collection("stakeLedger").doc("room_1_alice_lock").get());
});

test("User profile: owner CRUD works, cross-user access & tampered fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(makeUserProfile(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user read/write blocked (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ coins: 99999 }));
  // List blocked
  await assertFails(aliceDb.collection("users").get());

  // Owner partial update succeeds (including cosmetics & 30-day calendar)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      journeyLevel: 701,
      coins: 2600,
      campaignLevelMasteryPacked: "BAQE",
      ownedReadingThemes: ["warm_cream", "vintage_sepia", "midnight_ink"],
      activeReadingThemeId: "midnight_ink",
      ownedReadingFonts: ["plus_jakarta_sans", "lora", "caveat"],
      activeReadingFontId: "caveat",
      monthlyCycleNumber: 2,
      monthlyCycleStartEpochDay: 20400,
      monthlyClaimedDays: [1, 2, 3, 4],
      monthlyLastClaimEpochDay: 20403,
      updatedAt: nowPast(1000),
    })
  );

  // Immutable createdAt, ghost field, future timestamp, negative coins blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: nowPast(500),
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: futureDate(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: -1,
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      campaignLevelMasteryPacked: "A".repeat(20001),
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      campaignLevelMasteryPacked: 12345,
      updatedAt: nowPast(500),
    })
  );
  // Cosmetics & monthly calendar invalid bounds/types blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      monthlyCycleNumber: 0,
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      monthlyClaimedDays: Array.from({ length: 31 }, (_, i) => i + 1),
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ownedReadingThemes: Array.from({ length: 33 }, (_, i) => `theme_${i}`),
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeReadingThemeId: 42,
      updatedAt: nowPast(500),
    })
  );
  // Delete disallowed
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Usernames: atomic claim, bounded search, duplicate steal blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_wh").set({
      uid: ALICE_UID,
      username: "alice_wh",
      displayName: "Alice",
      createdAt: nowPast(2000),
    })
  );

  // Signed-in lookup & bounded prefix query succeed
  await assertSucceeds(bobDb.collection("usernames").doc("alice_wh").get());
  await assertSucceeds(
    bobDb.collection("usernames").orderBy("username").startAt("ali").endAt("ali\uf8ff").limit(10).get()
  );

  // Unbounded list rejected
  await assertFails(bobDb.collection("usernames").get());

  // Invalid username regex / overwrite / delete by another user rejected
  await assertFails(
    bobDb.collection("usernames").doc("Bad-Name").set({
      uid: BOB_UID,
      username: "Bad-Name",
      displayName: "Bob",
      createdAt: nowPast(2000),
    })
  );
  await assertFails(
    bobDb.collection("usernames").doc("alice_wh").set({
      uid: BOB_UID,
      username: "alice_wh",
      displayName: "Fake",
      createdAt: nowPast(1000),
    })
  );
  await assertFails(bobDb.collection("usernames").doc("alice_wh").delete());
});

test("Invites: host creates, participant updates, outsider & terminal updates blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();

  await assertSucceeds(aliceDb.collection("rooms").doc("room_1").set(makeRoom(ALICE_UID)));

  // Valid 1v1 free invite succeeds
  await assertSucceeds(
    aliceDb.collection("invites").doc("inv_1").set(makeInvite(ALICE_UID, BOB_UID, "room_1"))
  );

  // Invalid stake for 1v1 fails
  await assertFails(
    aliceDb.collection("invites").doc("inv_bad").set(makeInvite(ALICE_UID, BOB_UID, "room_1", { stakeCoins: 100 }))
  );

  // Filtered participant queries succeed; outsider blocked
  await assertSucceeds(bobDb.collection("invites").where("toUid", "==", BOB_UID).get());
  await assertFails(carolDb.collection("invites").doc("inv_1").get());
  await assertFails(carolDb.collection("invites").where("toUid", "==", BOB_UID).get());

  // Recipient accepts
  await assertSucceeds(
    bobDb.collection("invites").doc("inv_1").update({
      status: "ACCEPTED",
      updatedAt: nowPast(500),
    })
  );

  // Terminal state locked: cannot revert back to PENDING
  await assertFails(
    bobDb.collection("invites").doc("inv_1").update({
      status: "PENDING",
      updatedAt: nowPast(200),
    })
  );
});

test("RoomCodes: exact 6-char get works, orphan create & list scraping blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Orphan roomCode without matching room is rejected
  await assertFails(
    aliceDb.collection("roomCodes").doc("ZZ99YY").set({
      roomId: "room_missing",
      hostUid: ALICE_UID,
      roomCode: "ZZ99YY",
      mode: "PVP_1V1",
      status: "LOBBY",
      createdAt: nowPast(2000),
      updatedAt: nowPast(2000),
    })
  );

  // Atomic room + roomCode create succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("rooms").doc("room_1"), makeRoom(ALICE_UID));
  batch.set(aliceDb.collection("roomCodes").doc("AB12CD"), {
    roomId: "room_1",
    hostUid: ALICE_UID,
    roomCode: "AB12CD",
    mode: "PVP_1V1",
    status: "LOBBY",
    createdAt: nowPast(2000),
    updatedAt: nowPast(2000),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(bobDb.collection("roomCodes").doc("AB12CD").get());
  await assertFails(bobDb.collection("roomCodes").get());
  await assertFails(bobDb.collection("roomCodes").doc("AB12CD").update({ status: "CANCELLED", updatedAt: nowPast(500) }));
});

test("Rooms & players: atomic invite join, team integrity, state guards, telemetry isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();

  // Host creates room + own player doc atomically
  const hostBatch = aliceDb.batch();
  hostBatch.set(aliceDb.collection("rooms").doc("room_1"), makeRoom(ALICE_UID));
  hostBatch.set(
    aliceDb.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID),
    makeRoomPlayer(ALICE_UID, [ALICE_UID])
  );
  await assertSucceeds(hostBatch.commit());

  // Outsider Carol cannot read room or players
  await assertFails(carolDb.collection("rooms").doc("room_1").get());
  await assertFails(
    carolDb.collection("rooms").doc("room_1").update({
      memberUids: [ALICE_UID, CAROL_UID],
      teamB: [CAROL_UID],
      updatedAt: nowPast(500),
    })
  );

  // Joining Bob cannot evict Alice from teamA
  await assertFails(
    bobDb.collection("rooms").doc("room_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      teamA: [],
      teamB: [BOB_UID],
      updatedAt: nowPast(500),
    })
  );

  // Invited Bob joins atomically: updates room + clears self from invitedUids, syncs Alice's memberUids, creates Bob's player doc
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("rooms").doc("room_1"), {
    memberUids: [ALICE_UID, BOB_UID],
    invitedUids: [],
    teamB: [BOB_UID],
    updatedAt: nowPast(500),
  });
  joinBatch.update(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID),
    {
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: nowPast(500),
    }
  );
  joinBatch.set(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(BOB_UID),
    makeRoomPlayer(BOB_UID, [ALICE_UID, BOB_UID])
  );
  await assertSucceeds(joinBatch.commit());

  // Filtered member list query succeeds
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_1").collection("players").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Bob updates own score & ready & monotonic stakeLocked; cannot self-change team or revert stakeLocked
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(BOB_UID).update({
      ready: true,
      passageHashVerified: true,
      score: 1200,
      stakeLocked: true,
      updatedAt: nowPast(300),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(BOB_UID).update({
      team: "A",
      updatedAt: nowPast(290),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(BOB_UID).update({
      stakeLocked: false,
      updatedAt: nowPast(280),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID).update({
      score: 999,
      updatedAt: nowPast(300),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").collection("players").doc(ALICE_UID).update({
      updatedAt: nowPast(250),
    })
  );

  // Non-host Bob cannot set winnerTeam while still in LOBBY or force startsAtMs
  await assertFails(
    bobDb.collection("rooms").doc("room_1").update({
      winnerTeam: "B",
      status: "COMPLETED",
      updatedAt: nowPast(250),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").update({
      status: "COUNTDOWN",
      startsAtMs: Date.now(),
      updatedAt: nowPast(250),
    })
  );

  // Host transitions room to IN_PROGRESS; non-host Bob cannot CANCEL mid-match
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_1").update({
      status: "IN_PROGRESS",
      updatedAt: nowPast(240),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_1").update({
      status: "CANCELLED",
      updatedAt: nowPast(230),
    })
  );

  // Valid IN_PROGRESS -> COMPLETED settle works; terminal state locked afterwards
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_1").update({
      status: "COMPLETED",
      winnerTeam: "A",
      settledAtMs: Date.now() - 200,
      updatedAt: nowPast(200),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("room_1").update({
      status: "IN_PROGRESS",
      updatedAt: nowPast(100),
    })
  );
});

test("Invited user can decline and remove only self from room invitedUids", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_dec").set(
      makeRoom(ALICE_UID, { invitedUids: [BOB_UID, CAROL_UID] })
    )
  );
  // Bob cannot also kick Carol from invitedUids
  await assertFails(
    bobDb.collection("rooms").doc("room_dec").update({
      invitedUids: [],
      updatedAt: nowPast(400),
    })
  );
  // Bob can cleanly remove only himself
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_dec").update({
      invitedUids: [CAROL_UID],
      updatedAt: nowPast(350),
    })
  );
});

test("TvT 2v2 stake ledger: append-only, idempotent, owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_tvt").set(
      makeRoom(ALICE_UID, {
        mode: "TVT_2V2",
        stakeCoins: 100,
        rakePercent: 5,
      })
    )
  );

  // Invalid rake for 100c fails
  await assertFails(
    aliceDb.collection("rooms").doc("room_bad").set(
      makeRoom(ALICE_UID, {
        mode: "TVT_2V2",
        stakeCoins: 100,
        rakePercent: 0,
      })
    )
  );

  // Lock entry succeeds
  await assertSucceeds(
    aliceDb.collection("stakeLedger").doc("room_tvt_alice_lock").set({
      roomId: "room_tvt",
      uid: ALICE_UID,
      txType: "LOCK",
      amountCoins: 100,
      createdAt: nowPast(1000),
    })
  );

  // Owner read succeeds; cross-user, update, delete, and outsider write fail
  await assertSucceeds(aliceDb.collection("stakeLedger").where("uid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("stakeLedger").doc("room_tvt_alice_lock").get());
  await assertFails(
    aliceDb.collection("stakeLedger").doc("room_tvt_alice_lock").update({ amountCoins: 500 })
  );
  await assertFails(aliceDb.collection("stakeLedger").doc("room_tvt_alice_lock").delete());
  await assertFails(
    bobDb.collection("stakeLedger").doc("room_tvt_bob_lock").set({
      roomId: "room_tvt",
      uid: BOB_UID,
      txType: "LOCK",
      amountCoins: 100,
      createdAt: nowPast(1000),
    })
  );
});
