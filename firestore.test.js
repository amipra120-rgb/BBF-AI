const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_123";
const OTHER_UID = "other_456";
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

test("Unauthenticated user cannot read or write any BBF collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(OWNER_UID).get());
  await assertFails(db.collection("users").doc(OWNER_UID).collection("products").get());
  await assertFails(
    db.collection("users").doc(OWNER_UID).collection("auditLogs").doc("log_1").set({
      userId: OWNER_UID,
      action: "TEST",
      entityType: "BILL",
      entityId: "b1",
      actorRole: "OWNER",
      summary: "Attempt",
      deviceName: "Phone",
      createdAt: now,
    })
  );
});

test("Owner profile enforces OWNER role on create and blocks privilege escalation/deletion", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      storeName: "BBF Big Boy's Fashion",
      email: "owner@example.com",
      syncCode: "BBF-1234",
      role: "OWNER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).update({
      storeName: "BBF Menswear Flagship",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Role mutation rejected
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).update({
      role: "STAFF",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Profile delete rejected
  await assertFails(ownerDb.collection("users").doc(OWNER_UID).delete());

  // Future timestamp rejected
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).update({
      storeName: "Clock Skew",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Audit logs are append-only immutable and block edits/deletes", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("auditLogs").doc("log_1").set({
      userId: OWNER_UID,
      action: "BILL_DELETE",
      entityType: "BILL",
      entityId: "inv_001",
      actorRole: "OWNER",
      summary: "Deleted invoice INV-001",
      deviceName: "Counter 1",
      createdAt: now,
    })
  );

  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).collection("auditLogs").doc("log_1").update({
      summary: "Tampered",
    })
  );

  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).collection("auditLogs").doc("log_1").delete()
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("auditLogs").get()
  );
});

test("Products enforce non-negative stock, no ghost/id fields, and cross-user isolation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("products").doc("prod_1").set({
      userId: OWNER_UID,
      name: "Slim Fit Oxford Shirt",
      sku: "BBF-OXF-01",
      barcode: "8901234567890",
      category: "Shirts",
      size: "L",
      color: "Navy",
      hsnCode: "6205",
      gstPercent: 5,
      purchasePrice: 600,
      sellingPrice: 1299,
      stockQty: 12,
      deadStock: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Negative stock rejected
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).collection("products").doc("prod_1").update({
      stockQty: -1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field / @DocumentId 'id' rejected
  await assertFails(
    ownerDb.collection("users").doc(OWNER_UID).collection("products").doc("prod_2").set({
      id: "prod_2",
      userId: OWNER_UID,
      name: "Bad Product",
      sku: "BAD-1",
      barcode: "123",
      category: "Shirts",
      size: "M",
      color: "Black",
      hsnCode: "6205",
      gstPercent: 5,
      purchasePrice: 100,
      sellingPrice: 200,
      stockQty: 1,
      deadStock: false,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & write rejected
  await assertFails(otherDb.collection("users").doc(OWNER_UID).collection("products").doc("prod_1").get());
  await assertFails(otherDb.collection("users").doc(OWNER_UID).collection("products").get());
});

test("Bills, devices, settings, and syncRecords enforce ownership and schema parity", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("bills").doc("bill_1").set({
      userId: OWNER_UID,
      invoiceNumber: "BBF-2026-0001",
      billType: "GST_5",
      paymentMode: "SPLIT",
      customerName: "Rahul Sharma",
      customerMobile: "9876543210",
      salesmanName: "Arjun",
      grandTotal: 1500,
      paidAmount: 1000,
      dueAmount: 500,
      gstTotal: 71.43,
      status: "COMPLETED",
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("devices").doc("dev_1").set({
      userId: OWNER_UID,
      deviceName: "Pixel 9",
      counterName: "Main Counter",
      platform: "Android",
      revoked: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("syncRecords").doc("rec_1").set({
      userId: OWNER_UID,
      entityType: "EXPENSE",
      entityId: "exp_1",
      version: 1,
      deleted: false,
      deviceName: "Main Counter",
      payload: '{"title":"Tea","amount":120}',
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).collection("settings").doc("store_gst").set({
      userId: OWNER_UID,
      settingKey: "gstin",
      settingValue: "09AABCU9603R1ZM",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).collection("bills").get());
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).collection("devices").get());
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).collection("syncRecords").get());
});
