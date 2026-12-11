const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "drbilalsajidbhutta@gmail.com";
const ALICE_UID = "alice_isp_123";
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_isp_456";
const BOB_EMAIL = "bob@gmail.com";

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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function adminDb() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function aliceDb() {
  return testEnv
    .authenticatedContext(ALICE_UID, {
      email: ALICE_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function bobDb() {
  return testEnv
    .authenticatedContext(BOB_UID, {
      email: BOB_EMAIL,
      email_verified: true,
    })
    .firestore();
}

test("Email spoofing test: unverified admin email is rejected everywhere", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const ts = pastDate();

  await assertFails(spoofDb.collection("authorized_accounts").get());
  await assertFails(
    spoofDb.collection("authorized_accounts").doc(ALICE_EMAIL).set({
      email: ALICE_EMAIL,
      displayName: "Spoof",
      accessCode: "1234",
      active: true,
      notes: "",
      createdBy: "spoof_uid",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      businessName: "Spoof",
      supportPhone: "",
      currencySymbol: "Rs.",
      activeBillingMonth: "2026-12",
      receiptFooterNote: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Admin can create, list, update, and delete authorized accounts; non-admin cannot", async () => {
  const admin = adminDb();
  const alice = aliceDb();
  const bob = bobDb();
  const ts = pastDate(10000);

  // Admin creates Alice's authorized account
  await assertSucceeds(
    admin.collection("authorized_accounts").doc(ALICE_EMAIL).set({
      email: ALICE_EMAIL,
      displayName: "Alice Branch",
      accessCode: "7788",
      active: true,
      notes: "North sector",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can list all authorized accounts
  await assertSucceeds(admin.collection("authorized_accounts").get());

  // Alice can read ONLY her own authorized_accounts doc, cannot list or read Bob's
  await assertSucceeds(alice.collection("authorized_accounts").doc(ALICE_EMAIL).get());
  await assertFails(alice.collection("authorized_accounts").get());
  await assertFails(alice.collection("authorized_accounts").doc(BOB_EMAIL).get());

  // Non-admin cannot create, update, or delete authorized accounts
  await assertFails(
    alice.collection("authorized_accounts").doc(ALICE_EMAIL).update({
      active: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bob.collection("authorized_accounts").doc(BOB_EMAIL).set({
      email: BOB_EMAIL,
      displayName: "Self Approved",
      accessCode: "",
      active: true,
      notes: "",
      createdBy: BOB_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin toggles Alice active -> false and then deletes
  await assertSucceeds(
    admin.collection("authorized_accounts").doc(ALICE_EMAIL).update({
      active: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    admin.collection("authorized_accounts").doc(ALICE_EMAIL).delete()
  );
});

test("Approved operator can write ISP data; unapproved or revoked user is blocked", async () => {
  const admin = adminDb();
  const alice = aliceDb();
  const bob = bobDb();
  const ts = pastDate(15000);

  // Unapproved Alice & Bob cannot create profile or clients
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "Fly Eagle Net",
      supportPhone: "",
      currencySymbol: "Rs.",
      activeBillingMonth: "2026-12",
      receiptFooterNote: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bob.collection("users").doc(BOB_UID).collection("clients").doc("c1").set({
      userId: BOB_UID,
      fullName: "Bob Sub",
      phone: "",
      address: "",
      connectionId: "",
      packageName: "20 Mbps",
      monthlyFee: 2500,
      dueDay: 10,
      status: "ACTIVE",
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin approves Alice
  await assertSucceeds(
    admin.collection("authorized_accounts").doc(ALICE_EMAIL).set({
      email: ALICE_EMAIL,
      displayName: "Alice Operator",
      accessCode: "1234",
      active: true,
      notes: "",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Approved Alice can now create profile, clients, bills, and receipts
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "Fly Eagle Net",
      supportPhone: "+92 300 1112233",
      currencySymbol: "Rs.",
      activeBillingMonth: "2026-12",
      receiptFooterNote: "Thank you!",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const clientRef = alice
    .collection("users")
    .doc(ALICE_UID)
    .collection("clients")
    .doc("client_1");
  await assertSucceeds(
    clientRef.set({
      userId: ALICE_UID,
      fullName: "Ahmed Khan",
      phone: "03001234567",
      address: "Block C",
      connectionId: "FBR-1042",
      packageName: "30 Mbps Fiber",
      monthlyFee: 3000,
      dueDay: 10,
      status: "ACTIVE",
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const billRef = alice
    .collection("users")
    .doc(ALICE_UID)
    .collection("bills")
    .doc("2026-12_client_1");
  await assertSucceeds(
    billRef.set({
      userId: ALICE_UID,
      clientId: "client_1",
      clientName: "Ahmed Khan",
      clientPhone: "03001234567",
      connectionId: "FBR-1042",
      packageName: "30 Mbps Fiber",
      billingMonth: "2026-12",
      amountDue: 3000,
      amountPaid: 0,
      status: "UNPAID",
      receiptNumber: "",
      paymentMethod: "",
      paidDateLabel: "",
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Once Admin revokes/deletes Alice, Alice can no longer create clients
  await assertSucceeds(
    admin.collection("authorized_accounts").doc(ALICE_EMAIL).delete()
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("clients").doc("client_2").set({
      userId: ALICE_UID,
      fullName: "Blocked Write",
      phone: "",
      address: "",
      connectionId: "",
      packageName: "20 Mbps",
      monthlyFee: 2500,
      dueDay: 10,
      status: "ACTIVE",
      notes: "",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin can manage own ISP data directly without needing an authorized_accounts entry", async () => {
  const admin = adminDb();
  const ts = pastDate(10000);

  await assertSucceeds(
    admin.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      businessName: "Fly Eagle Net",
      supportPhone: "",
      currencySymbol: "Rs.",
      activeBillingMonth: "2026-12",
      receiptFooterNote: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    admin.collection("users").doc(ADMIN_UID).collection("clients").doc("c1").set({
      userId: ADMIN_UID,
      fullName: "Main Client",
      phone: "03000000000",
      address: "Main Road",
      connectionId: "FE-101",
      packageName: "50 Mbps",
      monthlyFee: 5000,
      dueDay: 5,
      status: "ACTIVE",
      notes: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
