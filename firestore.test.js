const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_study_01";
const BOB_UID = "bob_study_02";
const WEEK_KEY = "2026-W53";
const DATE_KEY = "2026-12-31";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(ms = 2000) {
  return new Date(Date.now() - ms);
}

function buildUserProfile(uid, friendCode = "ALICE123") {
  const ts = nowPast(5000);
  return {
    userId: uid,
    displayName: "Alice",
    friendCode,
    dailyGoalMinutes: 120,
    preferredMode: "STRICT",
    currentStreakDays: 0,
    longestStreakDays: 0,
    lastStudyDate: "",
    totalMinutes: 0,
    weeklyMinutes: 0,
    weeklySessions: 0,
    strictSessions: 0,
    xpPoints: 0,
    currentWeekKey: WEEK_KEY,
    createdAt: ts,
    updatedAt: ts,
  };
}

function buildLeaderboard(uid, friendCode = "ALICE123") {
  const ts = nowPast(5000);
  return {
    userId: uid,
    displayName: "Alice",
    friendCode,
    preferredMode: "STRICT",
    currentStreakDays: 3,
    longestStreakDays: 5,
    totalMinutes: 250,
    weeklyMinutes: 150,
    weeklySessions: 3,
    strictSessions: 2,
    xpPoints: 310,
    currentWeekKey: WEEK_KEY,
    visible: true,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(buildUserProfile(ALICE_UID)));
  await assertFails(unauth.collection("leaderboard").where("visible", "==", true).limit(50).get());
  await assertFails(unauth.collection("challenges").where("active", "==", true).limit(50).get());
  await assertFails(unauth.collection("friend_codes").doc("ALICE123").get());
});

test("User profile enforces ownership, schema, and immutable friendCode/createdAt", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set(buildUserProfile(ALICE_UID))
  );
  // Cannot list users
  await assertFails(alice.collection("users").get());
  // Bob cannot read or overwrite Alice's profile
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: nowPast(1000) })
  );
  // Owner partial update succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      dailyGoalMinutes: 180,
      preferredMode: "MODERATE",
      weeklyMinutes: 50,
      totalMinutes: 50,
      weeklySessions: 1,
      strictSessions: 1,
      xpPoints: 62,
      currentStreakDays: 1,
      longestStreakDays: 1,
      lastStudyDate: DATE_KEY,
      updatedAt: nowPast(1000),
    })
  );
  // Cannot mutate friendCode or createdAt or inject ghost field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      friendCode: "NEWCODE1",
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowPast(500),
    })
  );
  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Focus sessions subcollection enforces ownership and no @DocumentId field", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(3000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").set({
      userId: ALICE_UID,
      subject: "Calculus",
      mode: "STRICT",
      plannedMinutes: 50,
      actualMinutes: 50,
      completed: true,
      dateKey: DATE_KEY,
      weekKey: WEEK_KEY,
      xpEarned: 62,
      createdAt: ts,
    })
  );
  // Reject redundant id field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_2").set({
      id: "sess_2",
      userId: ALICE_UID,
      subject: "History",
      mode: "FLEXIBLE",
      plannedMinutes: 25,
      actualMinutes: 25,
      completed: true,
      dateKey: DATE_KEY,
      weekKey: WEEK_KEY,
      xpEarned: 21,
      createdAt: ts,
    })
  );
  // Owner can list unfiltered subcollection
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("sessions").get());
  // Bob cannot list or delete Alice's sessions
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").delete()
  );
  // Sessions cannot be edited once recorded
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").update({
      actualMinutes: 240,
    })
  );
  // Owner can delete own session
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").delete()
  );
});

test("App block rules allow CRUD for owner only and isolate cross-user access", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(4000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("app_rules").doc("rule_insta").set({
      userId: ALICE_UID,
      appName: "Instagram",
      packageName: "com.instagram.android",
      category: "Social",
      dailyLimitMinutes: 30,
      enabled: true,
      blockInStrict: true,
      blockInModerate: true,
      blockInFlexible: true,
      usedTodayMinutes: 12,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("app_rules").doc("rule_insta").update({
      dailyLimitMinutes: 20,
      enabled: false,
      updatedAt: nowPast(1000),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("app_rules").get()
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("app_rules").get()
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("app_rules").doc("rule_insta").delete()
  );
});

test("Leaderboard enforces visible==true list alignment, limit<=50, and owner writes", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    alice.collection("leaderboard").doc(ALICE_UID).set(buildLeaderboard(ALICE_UID))
  );
  // Global aligned query succeeds
  await assertSucceeds(
    bob.collection("leaderboard").where("visible", "==", true).limit(50).get()
  );
  // Unfiltered or oversized query fails
  await assertFails(bob.collection("leaderboard").get());
  await assertFails(
    bob.collection("leaderboard").where("visible", "==", true).limit(100).get()
  );
  // Bob cannot modify Alice's leaderboard row
  await assertFails(
    bob.collection("leaderboard").doc(ALICE_UID).update({
      weeklyMinutes: 9999,
      updatedAt: nowPast(500),
    })
  );
  // Single-doc get works for friends leaderboard
  await assertSucceeds(bob.collection("leaderboard").doc(ALICE_UID).get());
});

test("Friend code lookup prevents listing and enforces owner mapping", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    alice.collection("friend_codes").doc("ALICE123").set({
      userId: ALICE_UID,
      displayName: "Alice",
      friendCode: "ALICE123",
      createdAt: nowPast(2000),
    })
  );
  // Listing is blocked to prevent scraping
  await assertFails(bob.collection("friend_codes").get());
  // Exact lookup by code succeeds
  await assertSucceeds(bob.collection("friend_codes").doc("ALICE123").get());
  // Bob cannot hijack Alice's code
  await assertFails(
    bob.collection("friend_codes").doc("ALICE123").set({
      userId: BOB_UID,
      displayName: "Bob",
      friendCode: "ALICE123",
      createdAt: nowPast(1000),
    })
  );
});

test("Weekly challenges allow aligned listing, creator edit, and +/-1 participant join", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(4000);

  await assertSucceeds(
    alice.collection("challenges").doc("chal_1").set({
      creatorId: ALICE_UID,
      title: "20-Hour Study Week",
      description: "Log 1,200 focused minutes this week.",
      weekKey: WEEK_KEY,
      targetType: "MINUTES",
      targetValue: 1200,
      xpReward: 500,
      participantCount: 1,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Aligned list succeeds; unfiltered fails
  await assertSucceeds(
    bob.collection("challenges").where("active", "==", true).limit(50).get()
  );
  await assertFails(bob.collection("challenges").get());
  // Bob joins: participantCount + 1 allowed
  await assertSucceeds(
    bob.collection("challenges").doc("chal_1").update({
      participantCount: 2,
      updatedAt: nowPast(1000),
    })
  );
  // Bob cannot jump count by +10 or edit title
  await assertFails(
    bob.collection("challenges").doc("chal_1").update({
      participantCount: 12,
      updatedAt: nowPast(500),
    })
  );
  await assertFails(
    bob.collection("challenges").doc("chal_1").update({
      title: "Hijacked",
      updatedAt: nowPast(500),
    })
  );
  // Bob tracks own challenge progress
  await assertSucceeds(
    bob.collection("users").doc(BOB_UID).collection("challenge_progress").doc("chal_1").set({
      userId: BOB_UID,
      challengeId: "chal_1",
      title: "20-Hour Study Week",
      weekKey: WEEK_KEY,
      targetType: "MINUTES",
      targetValue: 1200,
      currentValue: 50,
      xpReward: 500,
      completed: false,
      joinedAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bob.collection("users").doc(BOB_UID).collection("challenge_progress").doc("chal_1").update({
      currentValue: 120,
      completed: false,
      updatedAt: nowPast(500),
    })
  );

  // Group challenge members subcollection: owner write, aligned list, cross-user denial
  await assertSucceeds(
    bob.collection("challenges").doc("chal_1").collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      challengeId: "chal_1",
      currentValue: 50,
      completed: false,
      joinedAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bob.collection("challenges").doc("chal_1").collection("members").doc(BOB_UID).update({
      currentValue: 120,
      completed: false,
      updatedAt: nowPast(500),
    })
  );
  // Alice can read aligned group standings
  await assertSucceeds(
    alice.collection("challenges").doc("chal_1").collection("members")
      .where("challengeId", "==", "chal_1").limit(50).get()
  );
  // Unfiltered member list fails
  await assertFails(
    alice.collection("challenges").doc("chal_1").collection("members").get()
  );
  // Alice cannot tamper with Bob's group challenge progress
  await assertFails(
    alice.collection("challenges").doc("chal_1").collection("members").doc(BOB_UID).update({
      currentValue: 0,
      updatedAt: nowPast(200),
    })
  );
});
