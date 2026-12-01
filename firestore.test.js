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
const ADMIN_UID = "admin_789";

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

test("Unauthenticated users cannot read or write prompts, users, or wallpapers", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("prompts").where("status", "==", "published").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("wallpapers").get());
});

test("User profile isolation and credit/pro anti-escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      aiCredits: 5,
      proActive: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc("bob_spoof").set({
      userId: BOB_UID,
      displayName: "Bob",
      aiCredits: 999,
      proActive: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("User wallpaper records are scoped strictly to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallpapers").doc("wall_1").set({
      userId: ALICE_UID,
      title: "Aurora Ridge",
      prompt: "Emerald aurora over black dunes",
      category: "Landscapes",
      localFileName: "wall_1.jpg",
      width: 1080,
      height: 1920,
      upscaled: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("wallpapers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wallpapers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wallpapers").doc("wall_1").get());
});

test("Prompt lifecycle: user submits pending, cannot self-publish, admin approves", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "shazamanbutt786@gmail.com",
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "shazamanbutt786@gmail.com",
    email_verified: false,
  }).firestore();

  const created = new Date(Date.now() - 5000);

  // Alice cannot self-publish
  await assertFails(
    aliceDb.collection("prompts").doc("p_bad").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Self Publish Attempt",
      promptText: "Glowing neon obsidian glass ribbons in dark studio lighting",
      category: "Abstract",
      aspectRatio: "9:16",
      status: "published",
      officialAdmin: false,
      usageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice can submit pending prompt for admin approval
  await assertSucceeds(
    aliceDb.collection("prompts").doc("p_pending").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Midnight Prism",
      promptText: "Glowing neon obsidian glass prism ribbons in studio lighting",
      category: "Abstract",
      aspectRatio: "9:16",
      status: "pending",
      officialAdmin: false,
      usageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unverified spoofed admin email cannot approve
  await assertFails(
    spoofedAdminDb.collection("prompts").doc("p_pending").update({
      status: "published",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Real verified admin approves
  await assertSucceeds(
    adminDb.collection("prompts").doc("p_pending").update({
      status: "published",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Published prompts are readable via aligned query; unfiltered list fails for Bob
  await assertSucceeds(bobDb.collection("prompts").where("status", "==", "published").get());
  await assertFails(bobDb.collection("prompts").get());
});
