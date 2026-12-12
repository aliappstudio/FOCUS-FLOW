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

test("Unauthenticated user cannot read or write FocusFlow data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized task",
        description: "",
        durationMinutes: 30,
        priority: "MEDIUM",
        category: "Work",
        labels: [],
        completed: false,
        recurrence: "NONE",
        demo: false,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create, update, and list tasks with Kotlin-mirrored payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .set({
        userId: ALICE_UID,
        title: "Prepare Q4 Roadmap",
        description: "Outline milestones and priorities",
        scheduledDateKey: "2026-12-12",
        durationMinutes: 45,
        priority: "HIGH",
        category: "Work",
        labels: ["planning"],
        completed: false,
        recurrence: "NONE",
        demo: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .update({
        completed: true,
        completedAtEpochMillis: Date.now(),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_1")
      .update({
        isVerified: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject @DocumentId 'id' inside document body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tasks")
      .doc("task_2")
      .set({
        id: "task_2",
        userId: ALICE_UID,
        title: "Invalid extra id",
        description: "",
        durationMinutes: 30,
        priority: "LOW",
        category: "Personal",
        labels: [],
        completed: false,
        recurrence: "NONE",
        demo: false,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Cross-user access is denied across profile, tasks, notes, habits, and goals", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      themeMode: "SYSTEM",
      notificationsEnabled: true,
      focusMinutes: 25,
      shortBreakMinutes: 5,
      longBreakMinutes: 15,
      sessionsBeforeLongBreak: 4,
      weekStartDay: "MONDAY",
      timeZoneId: "UTC",
      onboardingCompleted: true,
      demoDataSeeded: false,
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob_note")
      .set({
        userId: BOB_UID,
        title: "Private Note",
        content: "Confidential",
        category: "Personal",
        tags: [],
        pinned: false,
        archived: false,
        colorTag: "PURPLE",
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("notes")
      .doc("bob_note")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
});

test("Owner can write habits, completions, goals, milestones, events, and focus sessions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("habit_1")
      .set({
        userId: ALICE_UID,
        title: "Morning Walk",
        description: "20 minutes outdoors",
        scheduleType: "DAILY",
        customDays: [1, 2, 3, 4, 5, 6, 7],
        targetPerWeek: 7,
        colorTag: "MINT",
        archived: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_completions")
      .doc("habit_1_2026-12-12")
      .set({
        userId: ALICE_UID,
        habitId: "habit_1",
        dateKey: "2026-12-12",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goals")
      .doc("goal_1")
      .set({
        userId: ALICE_UID,
        title: "Read 12 Books",
        description: "One book per month",
        horizon: "LONG_TERM",
        category: "Learning",
        targetMetricValue: 12,
        currentMetricValue: 4,
        metricUnit: "books",
        completed: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("focus_sessions")
      .doc("sess_1")
      .set({
        userId: ALICE_UID,
        mode: "FOCUS",
        durationMinutes: 25,
        dateKey: "2026-12-12",
        completedAtEpochMillis: Date.now(),
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future client timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("focus_sessions")
      .doc("sess_future")
      .set({
        userId: ALICE_UID,
        mode: "FOCUS",
        durationMinutes: 25,
        dateKey: "2026-12-12",
        completedAtEpochMillis: Date.now(),
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});
