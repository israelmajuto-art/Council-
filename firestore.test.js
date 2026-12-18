const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";
const ADMIN_UID = "admin_user_0";
const ADMIN_EMAIL = "israellusuka@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validNewUserDoc(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    username: `user_${uid}`,
    email: `${uid}@example.com`,
    accountStatus: "active",
    preferredLanguage: "sw",
    balance: 4,
    initialGrantClaimed: true,
    totalDiscussions: 0,
    totalEarned: 4,
    totalSpent: 0,
    totalVoucherCredits: 0,
    totalAdCredits: 0,
    totalPurchasedCredits: 0,
    lastLoginAt: now,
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

test("Unauthenticated users cannot read or write any protected collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("vouchers").get());
  await assertFails(unauthDb.collection("announcements").get());
  await assertFails(unauthDb.collection("admin_audit_logs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validNewUserDoc(ALICE_UID)));
});

test("New user registration awards exactly 4 initial credits and rejects tampered balances", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Tampered initial credits (e.g., 50) must be rejected
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set(validNewUserDoc(ALICE_UID, { balance: 50, totalEarned: 50 })));

  // Exact 4 initial credits succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validNewUserDoc(ALICE_UID)));
});

test("Cross-user isolation: Alice cannot read Bob's profile, discussions, or transactions", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validNewUserDoc(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("discussions").doc("disc_bob").set({
      userId: BOB_UID,
      title: "Siri ya Bob",
      originalTopic: "Mada binafsi ya Bob",
      inputMode: "text",
      language: "sw",
      complexityLevel: "moderate",
      creditCost: 4,
      creditsRefunded: false,
      currentStage: 1,
      stageLabel: "Uelewa",
      status: "running",
      saved: false,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("discussions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").get());
});

test("Email spoofing test: unverified admin email is rejected; verified admin succeeds", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("users").get());
  await assertFails(spoofDb.collection("vouchers").doc("LUSUKA-TEST-1111").set({
    code: "LUSUKA-TEST-1111",
    creditsValue: 20,
    maxRedemptions: 1,
    currentRedemptions: 0,
    active: true,
    createdBy: "spoof_uid",
    createdAt: new Date(Date.now() - 1000),
  }));

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("vouchers").doc("LUSUKA-TEST-1111").set({
    code: "LUSUKA-TEST-1111",
    creditsValue: 20,
    maxRedemptions: 1,
    currentRedemptions: 0,
    active: true,
    createdBy: ADMIN_UID,
    createdAt: new Date(Date.now() - 1000),
  }));
});

test("Atomic voucher redemption succeeds once and blocks duplicate or fabricated credit claims", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validNewUserDoc(ALICE_UID));
    await db.collection("vouchers").doc("LUSUKA-8K92-XP45").set({
      code: "LUSUKA-8K92-XP45",
      creditsValue: 20,
      maxRedemptions: 1,
      currentRedemptions: 0,
      active: true,
      createdBy: ADMIN_UID,
      createdAt: new Date(Date.now() - 5000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Normal user cannot list vouchers
  await assertFails(aliceDb.collection("vouchers").get());

  // Fabricated credit boost without voucher fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balance: 24,
      totalEarned: 24,
      totalVoucherCredits: 20,
      lastVoucherCode: "FAKE-CODE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Atomic batch: redemption receipt + voucher counter + user credit balance
  const batch = aliceDb.batch();
  const now = new Date(Date.now() - 1000);
  batch.set(aliceDb.collection("vouchers").doc("LUSUKA-8K92-XP45").collection("redemptions").doc(ALICE_UID), {
    userId: ALICE_UID,
    username: `user_${ALICE_UID}`,
    code: "LUSUKA-8K92-XP45",
    creditsAwarded: 20,
    redeemedAt: now,
  });
  batch.update(aliceDb.collection("vouchers").doc("LUSUKA-8K92-XP45"), {
    currentRedemptions: 1,
    active: false,
  });
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    balance: 24,
    totalEarned: 24,
    totalVoucherCredits: 20,
    lastVoucherCode: "LUSUKA-8K92-XP45",
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Second redemption attempt by Alice must fail
  const dupBatch = aliceDb.batch();
  dupBatch.set(aliceDb.collection("vouchers").doc("LUSUKA-8K92-XP45").collection("redemptions").doc(ALICE_UID), {
    userId: ALICE_UID,
    username: `user_${ALICE_UID}`,
    code: "LUSUKA-8K92-XP45",
    creditsAwarded: 20,
    redeemedAt: now,
  });
  await assertFails(dupBatch.commit());
});

test("Atomic discussion debit and system failure refund succeed cleanly", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validNewUserDoc(ALICE_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Debit 4 credits + create discussion
  const debitBatch = aliceDb.batch();
  debitBatch.set(aliceDb.collection("users").doc(ALICE_UID).collection("discussions").doc("disc_1"), {
    userId: ALICE_UID,
    title: "AI Tanzania",
    originalTopic: "Je, AI inaweza kusaidia kilimo Tanzania?",
    inputMode: "text",
    language: "sw",
    complexityLevel: "moderate",
    creditCost: 4,
    creditsRefunded: false,
    currentStage: 1,
    stageLabel: "Uelewa wa mada",
    status: "running",
    saved: false,
    createdAt: now,
    updatedAt: now,
  });
  debitBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    balance: 0,
    totalSpent: 4,
    totalDiscussions: 1,
    lastDiscussionId: "disc_1",
    updatedAt: now,
  });
  await assertSucceeds(debitBatch.commit());

  // Refund on failure
  const refundBatch = aliceDb.batch();
  refundBatch.update(aliceDb.collection("users").doc(ALICE_UID).collection("discussions").doc("disc_1"), {
    status: "refunded",
    creditsRefunded: true,
    updatedAt: now,
  });
  refundBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    balance: 4,
    totalSpent: 0,
    lastDiscussionId: "disc_1",
    updatedAt: now,
  });
  await assertSucceeds(refundBatch.commit());
});

test("Audit logs and transactions are immutable", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);
  await assertSucceeds(adminDb.collection("admin_audit_logs").doc("log_1").set({
    adminUserId: ADMIN_UID,
    adminEmail: ADMIN_EMAIL,
    targetUserId: ALICE_UID,
    action: "ADD_CREDITS",
    reason: "Support compensation",
    delta: 5,
    createdAt: now,
  }));
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").update({ reason: "Tampered" }));
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").delete());
});
