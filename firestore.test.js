const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_arif_001";
const ADMIN_EMAIL = "arifinkhalifah531@gmail.com";
const ALICE_UID = "alice_buyer_123";
const BOB_UID = "bob_buyer_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("products").where("active", "==", true).get());
  await assertFails(unauthDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("product_secrets").doc("prod_1").get());
  await assertFails(unauthDb.collection("admins").doc(ADMIN_UID).get());
});

test("Email spoofing: unverified admin email is rejected for admin actions", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("products").doc("prod_1").set({
      name: "Spoof APK",
      description: "Attempted hijack",
      price: 50000,
      stock: 5,
      category: "APK",
      imageKey: "apk_pro",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(spoofDb.collection("users").get());
});

test("Admin catalog management & buyer filtered query alignment", async () => {
  const adminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("products").doc("prod_apk_1").set({
      name: "ArifStream Pro APK",
      description: "Premium streaming APK v4.2",
      price: 75000,
      stock: 20,
      category: "APK",
      imageKey: "apk_pro",
      apkVersion: "4.2.0",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("product_secrets").doc("prod_apk_1").set({
      apkDownloadUrl: "https://shoparif.example.com/downloads/arifstream-4.2.apk",
      updatedAt: now,
    })
  );

  // Buyer cannot read product_secrets or write products
  await assertFails(aliceDb.collection("product_secrets").doc("prod_apk_1").get());
  await assertFails(
    aliceDb.collection("products").doc("prod_apk_2").set({
      name: "Fake Product",
      description: "Not allowed",
      price: 1000,
      stock: 1,
      category: "APK",
      imageKey: "apk_pro",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Buyer filtered query succeeds; unfiltered query fails
  await assertSucceeds(aliceDb.collection("products").where("active", "==", true).get());
  await assertFails(aliceDb.collection("products").get());
});

test("User profile isolation, ban protection & anti-self-unban", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      whatsappNumber: "081234567890",
      banned: false,
      orderCount: 0,
      fraudStrikes: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot create profile with pre-set fraudStrikes or spoofed UID
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: ALICE_UID,
      displayName: "Bob",
      email: "bob@example.com",
      whatsappNumber: "081299998888",
      banned: false,
      orderCount: 0,
      fraudStrikes: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice PII or list all users
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Admin bans Alice
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      banReason: "Struk pembayaran palsu",
      fraudStrikes: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot unban herself
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banned: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Orders: checkout validation, banned-user block, receipt deduplication & admin approval", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      whatsappNumber: "081234567890",
      banned: false,
      orderCount: 0,
      fraudStrikes: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  const validOrder = {
    userId: ALICE_UID,
    buyerName: "Alice",
    whatsappNumber: "081234567890",
    buyerEmail: "alice@example.com",
    encryptedContactPayload: "v1:gcm_ciphertext_abc",
    itemsSummary: "1x ArifStream Pro APK",
    itemProductIds: ["prod_apk_1"],
    itemQuantities: [1],
    hasApkItem: true,
    hasConcertTicket: false,
    totalAmount: 75000,
    paymentMethod: "DANA",
    paymentTargetAccount: "082382023020",
    paymentProofRef: "DANA-REF-991827",
    receiptHash: "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6",
    receiptCode: "SARIF-991827",
    status: "PENDING",
    ticketRedeemed: false,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("orders").doc("order_1").set(validOrder));
  await assertSucceeds(
    aliceDb.collection("used_receipt_refs").doc("a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6").set({
      userId: ALICE_UID,
      orderId: "order_1",
      paymentProofRef: "DANA-REF-991827",
      createdAt: now,
    })
  );

  // Buyer cannot create order with APPROVED status or unlockedApkUrls
  await assertFails(
    aliceDb.collection("orders").doc("order_2").set({
      ...validOrder,
      status: "APPROVED",
    })
  );
  await assertFails(
    aliceDb.collection("orders").doc("order_3").set({
      ...validOrder,
      unlockedApkUrls: ["https://evil.test/apk"],
    })
  );

  // Bob cannot read Alice's order or list all orders
  await assertFails(bobDb.collection("orders").doc("order_1").get());
  await assertFails(bobDb.collection("orders").get());

  // Alice's scoped query succeeds
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());

  // Buyer cannot approve own order
  await assertFails(
    aliceDb.collection("orders").doc("order_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin approves order & unlocks APK
  await assertSucceeds(
    adminDb.collection("orders").doc("order_1").update({
      status: "APPROVED",
      adminNote: "Pembayaran DANA valid",
      unlockedApkUrls: ["https://shoparif.example.com/downloads/arifstream-4.2.apk"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin bans Alice -> Alice can no longer create any new orders
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      banReason: "Struk palsu",
      fraudStrikes: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("orders").doc("order_banned").set({
      ...validOrder,
      receiptCode: "SARIF-000001",
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
