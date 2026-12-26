const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_archer_123";
const BOB_UID = "bob_archer_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCompetition(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    name: "Club championship",
    date: "2026-12-26",
    dist: 70,
    ends: 6,
    apE: 6,
    archers: [
      { name: "Alice", cat: "F" },
      { name: "Bob", cat: "M" },
    ],
    scoresMap: {
      "0": { "0": ["X", "10", "9"] },
      "1": { "0": ["8", "7"] },
    },
    ptsMap: {
      "0": { "0": [{ x: 1.5, y: -2.0, k: "X" }] },
    },
    activeEnd: 0,
    activeArcher: 0,
    status: "active",
    createdAt: now,
    updatedAt: now,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write competitions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("competitions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("competitions").doc("comp_1")
      .set(validCompetition(ALICE_UID))
  );
});

test("Owner can list empty subcollection, create, update score, finish, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("competitions");

  // Empty subcollection list must succeed
  await assertSucceeds(col.get());

  // Valid create (no @DocumentId `id` field)
  const docRef = col.doc("comp_1");
  await assertSucceeds(docRef.set(validCompetition(ALICE_UID)));

  // Valid partial score update
  await assertSucceeds(
    docRef.update({
      scoresMap: { "0": { "0": ["X", "10", "9", "9"] }, "1": { "0": ["8", "7"] } },
      ptsMap: { "0": { "0": [{ x: 1.5, y: -2.0, k: "X" }, { x: 14.0, y: 3.0, k: "9" }] } },
      activeArcher: 1,
      activeEnd: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    docRef.update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject renaming active competition via update
  await assertFails(
    docRef.update({
      name: "Hijacked name",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Valid finish transition
  await assertSucceeds(
    docRef.update({
      status: "finished",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: finished competition cannot be updated
  await assertFails(
    docRef.update({
      activeEnd: 1,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can delete finished competition
  await assertSucceeds(docRef.delete());
});

test("Rejects invalid payloads, @DocumentId id field, future timestamps, and bad IDs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("competitions");

  await assertFails(col.doc("comp_id_field").set(validCompetition(ALICE_UID, { id: "comp_id_field" })));
  await assertFails(col.doc("comp_bad_ape").set(validCompetition(ALICE_UID, { apE: 9 })));
  await assertFails(col.doc("comp_bad_ends").set(validCompetition(ALICE_UID, { ends: 99 })));
  await assertFails(col.doc("comp_future_ts").set(validCompetition(ALICE_UID, {
    createdAt: new Date(Date.now() + 60000),
    updatedAt: new Date(Date.now() + 60000),
  })));
  await assertFails(col.doc("comp_spoof_uid").set(validCompetition(BOB_UID)));
  await assertFails(col.doc("bad id!").set(validCompetition(ALICE_UID)));
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("competitions").doc("bob_comp")
      .set(validCompetition(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDoc = aliceDb.collection("users").doc(BOB_UID).collection("competitions").doc("bob_comp");
  await assertFails(bobDoc.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("competitions").get());
  await assertFails(bobDoc.update({ status: "finished", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobDoc.delete());
});

test("Owner can import finished competition directly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("competitions").doc("imp_01");
  await assertSucceeds(docRef.set(validCompetition(ALICE_UID, { status: "finished" })));
});
