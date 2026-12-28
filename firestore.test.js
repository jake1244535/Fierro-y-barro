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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, now) {
  return {
    userId: uid,
    displayName: "Piloto Fierro",
    cash: 1200,
    equippedTruckId: "vulkan_4x4",
    unlockedTruckIds: ["vulkan_4x4"],
    equippedCargoId: "madera",
    unlockedCargoIds: ["madera"],
    engineLevel: 1,
    suspensionLevel: 1,
    tiresLevel: 1,
    brakesLevel: 1,
    chassisLevel: 1,
    strapsLevel: 1,
    railsLevel: 1,
    insuranceLevel: 1,
    totalRaces: 0,
    totalWins: 0,
    bestPayout: 0,
    bestTimeCanteraMs: 0,
    bestTimePantanoMs: 0,
    bestTimeRefineriaMs: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validRace(uid, now) {
  return {
    userId: uid,
    trackId: "cantera",
    truckId: "vulkan_4x4",
    cargoId: "madera",
    placement: 1,
    timeMs: 62500,
    cargoInitial: 6,
    cargoDelivered: 5,
    rollovers: 0,
    grossPayout: 2100,
    cargoLossPenalty: 250,
    netPayout: 1850,
    createdAt: now,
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

test("Unauthenticated user cannot read or write profiles or races", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, past)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("races").get());
});

test("Owner can create profile, upgrade truck/cargo, and save race history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );

  // Garage upgrade action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cash: 850,
      engineLevel: 2,
      updatedAt: updated,
    })
  );

  // Race completion stats action
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cash: 2700,
      totalRaces: 1,
      totalWins: 1,
      bestPayout: 1850,
      bestTimeCanteraMs: 62500,
      updatedAt: updated,
    })
  );

  // Save race record and list own races
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("races").doc("race_001").set(validRace(ALICE_UID, updated))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("races").orderBy("createdAt", "desc").limit(10).get()
  );
});

test("Cross-user isolation and negative validation checks", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfile(BOB_UID, past));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ cash: 99999, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("races").get());

  // Reject ghost field, invalid level, and future timestamp
  const badProfile = validProfile(ALICE_UID, past);
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({ ...badProfile, isAdmin: true }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({ ...badProfile, engineLevel: 99 }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({ ...badProfile, id: ALICE_UID }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({ ...badProfile, updatedAt: new Date(Date.now() + 60000) }));
});
