const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_profitearn_01";
const BOB_UID = "bob_profitearn_02";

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

test("Unauthenticated users cannot read or write any ProfitEarn collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_verdicts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("copilot_threads").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("item_1")
      .set({
        userId: ALICE_UID,
        symbolOrId: "TCS.NS",
        name: "TCS",
        itemType: "STOCK",
        subtitle: "IT Services",
        verdictOrChange: "-2.1%",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Watchlist: owner create, list, partial update, delete succeed; invalid & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const watchRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watchlist")
    .doc("ipo_lg_india");

  await assertSucceeds(
    watchRef.set({
      userId: ALICE_UID,
      symbolOrId: "ipo_lg_india",
      name: "LG Electronics India IPO",
      itemType: "IPO",
      subtitle: "Consumer Durables • Mainboard",
      verdictOrChange: "STRONG APPLY",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin observeWatchlist()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    watchRef.update({
      verdictOrChange: "APPLY FOR LISTING GAINS ONLY",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    watchRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId 'id' leakage on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("item_bad")
      .set({
        id: "item_bad",
        userId: ALICE_UID,
        symbolOrId: "INFY.NS",
        name: "Infosys",
        itemType: "STOCK",
        subtitle: "IT",
        verdictOrChange: "-1.5%",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("item_future")
      .set({
        userId: ALICE_UID,
        symbolOrId: "INFY.NS",
        name: "Infosys",
        itemType: "STOCK",
        subtitle: "IT",
        verdictOrChange: "-1.5%",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Cross-user isolation
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchlist")
      .doc("ipo_lg_india")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  await assertSucceeds(watchRef.delete());
});

test("Saved IPO Verdicts: owner create, partial update, score bounds, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const verdictRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("saved_verdicts")
    .doc("verdict_ntpc_green");

  await assertSucceeds(
    verdictRef.set({
      userId: ALICE_UID,
      ipoName: "NTPC Green Energy IPO",
      overallVerdict: "STRONG APPLY",
      score: 84,
      listingGainVerdict: "Yes",
      listingGainRange: "₹128 - ₹142 (+18% to +31%)",
      longTermVerdict: "Yes",
      summary: "Strong renewable capacity pipeline backed by sovereign parent.",
      lotsPlanned: 2,
      estimatedProfitText: "₹6,800 - ₹10,200",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    verdictRef.update({
      lotsPlanned: 3,
      estimatedProfitText: "₹10,200 - ₹15,300",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject score > 100
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_verdicts")
      .doc("verdict_invalid")
      .set({
        userId: ALICE_UID,
        ipoName: "Bad Score IPO",
        overallVerdict: "STRONG APPLY",
        score: 150,
        listingGainVerdict: "Yes",
        listingGainRange: "+20%",
        longTermVerdict: "Yes",
        summary: "Invalid score test",
        lotsPlanned: 1,
        estimatedProfitText: "₹5,000",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_verdicts")
      .doc("verdict_ntpc_green")
      .get()
  );
});

test("Copilot Threads & Messages: parent-gate creation, immutable messages, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const threadRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("copilot_threads")
    .doc("thread_morning_1");

  // Message write fails before parent thread exists
  await assertFails(
    threadRef.collection("messages").doc("msg_orphan").set({
      userId: ALICE_UID,
      role: "user",
      content: "Orphan message",
      workflowType: "chat",
      createdAt: created,
    })
  );

  // Create thread
  await assertSucceeds(
    threadRef.set({
      userId: ALICE_UID,
      title: "60-Second Morning Brief",
      contextLabel: "IPO Hub",
      modelUsed: "openrouter/free",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create message after thread exists
  const msgRef = threadRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "user",
      content: "Give me the 60-Second Morning Market & IPO Brief.",
      workflowType: "morning_brief",
      createdAt: new Date(Date.now() - 2000),
    })
  );

  // Messages are immutable (update must fail)
  await assertFails(
    msgRef.update({
      content: "Tampered message",
    })
  );

  // List messages succeeds for owner, fails for Bob
  await assertSucceeds(threadRef.collection("messages").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("copilot_threads")
      .doc("thread_morning_1")
      .collection("messages")
      .get()
  );
});
