const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_relay_123";
const BOB_UID = "bob_relay_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write any user-scoped collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      title: "Hack",
      goal: "None",
      activeProviderId: "gemini",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("providers").get());
});

test("Owner can create, list, update, and delete projects with strict schema parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(
    projRef.set({
      userId: ALICE_UID,
      title: "Launch Plan",
      goal: "Research and draft launch checklist",
      activeProviderId: "gemini",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    projRef.update({
      title: "Launch Plan v2",
      activeProviderId: "claude",
      updatedAt: updated,
    })
  );

  // Reject extra field ("id")
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      title: "Bad",
      goal: "",
      activeProviderId: "gemini",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    projRef.update({
      title: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    projRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  await assertSucceeds(projRef.delete());
});

test("Owner can manage messages with optional relayRole omitted or valid", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const msgsRef = aliceDb
    .collection("users").doc(ALICE_UID)
    .collection("projects").doc("proj_1")
    .collection("messages");

  // Without relayRole
  await assertSucceeds(
    msgsRef.doc("msg_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      role: "USER",
      providerId: "gemini",
      providerName: "Gemini",
      content: "Summarize Kotlin flows",
      status: "DONE",
      orderIndex: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // With valid relayRole
  await assertSucceeds(
    msgsRef.doc("msg_2").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      role: "ASSISTANT",
      providerId: "claude",
      providerName: "Claude",
      relayRole: "PLANNER",
      content: "Here is the plan...",
      status: "STREAMING",
      orderIndex: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update reply status and content
  await assertSucceeds(
    msgsRef.doc("msg_2").update({
      content: "Final complete plan.",
      status: "DONE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid relayRole
  await assertFails(
    msgsRef.doc("msg_3").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      role: "ASSISTANT",
      providerId: "gemini",
      providerName: "Gemini",
      relayRole: "UNKNOWN_ROLE",
      content: "Oops",
      status: "DONE",
      orderIndex: 3,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(msgsRef.orderBy("orderIndex").get());
});

test("Owner can sync provider configs without API secrets; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const provRef = aliceDb.collection("users").doc(ALICE_UID).collection("providers").doc("gemini");

  await assertSucceeds(
    provRef.set({
      userId: ALICE_UID,
      name: "Gemini",
      url: "https://gemini.google.com/",
      accentKey: "gemini_blue",
      enabled: true,
      builtIn: true,
      desktopSite: false,
      priorityOrder: 2,
      connectionStatus: "CONNECTED",
      cooldownUntilEpochMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject shadow field like apiKey
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("providers").doc("custom_1").set({
      userId: ALICE_UID,
      name: "Custom",
      url: "https://example.com/",
      accentKey: "cyan",
      enabled: true,
      builtIn: false,
      desktopSite: false,
      priorityOrder: 12,
      connectionStatus: "NOT_SIGNED_IN",
      cooldownUntilEpochMs: 0,
      apiKey: "secret-should-fail",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or mutate Alice's provider or projects
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("providers").doc("gemini").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("providers").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("providers").doc("gemini").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
