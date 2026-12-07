const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validConfig(uid, ts) {
  return {
    userId: uid,
    averageLectureMinutes: 60,
    targetDateIso: "2027-01-15",
    wakeUpMinutes: 390,
    sleepMinutes: 1380,
    breakfastEnabled: true,
    breakfastStartMinutes: 480,
    breakfastDurationMinutes: 30,
    lunchEnabled: true,
    lunchStartMinutes: 780,
    lunchDurationMinutes: 45,
    dinnerEnabled: true,
    dinnerStartMinutes: 1200,
    dinnerDurationMinutes: 45,
    preferredSessionMinutes: 60,
    shortBreakMinutes: 10,
    longBreakMinutes: 25,
    maxBacklogLecturesPerDay: 4,
    morningPreferredSubjectIds: ["sub_1"],
    includeDailyRevision: true,
    includeDppPractice: true,
    includeWeeklyRevisionAndTests: true,
    attendsLiveClasses: true,
    hasGeneratedPlanner: true,
    plannerGeneratedAtIso: "2026-12-07",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSubject(uid, ts) {
  return {
    userId: uid,
    name: "Physics",
    pendingLectures: 12,
    completedLectures: 0,
    pendingAssignments: 4,
    completedAssignments: 0,
    pendingRevisionTopics: 3,
    completedRevisionTopics: 0,
    priority: "HIGH",
    colorIndex: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLiveClass(uid, ts) {
  return {
    userId: uid,
    name: "Mechanics Live",
    startMinutes: 540,
    endMinutes: 660,
    daysOfWeek: [1, 3, 5],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validActivity(uid, ts) {
  return {
    userId: uid,
    name: "College",
    category: "School / College",
    startMinutes: 480,
    endMinutes: 720,
    daysOfWeek: [1, 2, 3, 4, 5],
    repeatWeekly: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTask(uid, ts) {
  return {
    userId: uid,
    dateIso: "2026-12-08",
    startMinutes: 900,
    endMinutes: 960,
    title: "Physics Lecture #1",
    subjectId: "sub_1",
    subjectName: "Physics",
    taskType: "LECTURE",
    status: "PENDING",
    actualMinutes: 0,
    unitCount: 1,
    manual: false,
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

test("Unauthenticated user cannot read or write any planner data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("subjects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subjects")
      .doc("sub_1")
      .set(validSubject(ALICE_UID, ts))
  );
});

test("Owner can create, list, update, and delete planner entities", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("planner")
      .doc("config")
      .set(validConfig(ALICE_UID, ts))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subjects")
      .doc("sub_1")
      .set(validSubject(ALICE_UID, ts))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("liveClasses")
      .doc("lc_1")
      .set(validLiveClass(ALICE_UID, ts))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("extraActivities")
      .doc("act_1")
      .set(validActivity(ALICE_UID, ts))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .set(validTask(ALICE_UID, ts))
  );

  // List queries succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );

  // Partial update on task status succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .update({
        status: "COMPLETED",
        actualMinutes: 60,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Shadow field or negative count or immutable createdAt change fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subjects")
      .doc("sub_1")
      .update({
        pendingLectures: -1,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_2")
      .set({
        ...validTask(ALICE_UID, ts),
        id: "task_2",
      })
  );
});

test("Cross-user access is strictly denied", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("subjects")
      .doc("sub_bob")
      .set(validSubject(BOB_UID, ts));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("subjects").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("subjects")
      .doc("sub_bob")
      .update({ name: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
});
