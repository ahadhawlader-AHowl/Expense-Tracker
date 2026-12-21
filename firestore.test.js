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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set({
        userId: ALICE_UID,
        type: "exp",
        date: "2026-12-12",
        category: "Food",
        amount: 250.5,
        note: "Lunch",
        clientTs: 1700000000000,
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("Authenticated owner: valid settings, transactions, notes, and profile CRUD succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // 1. UserSettings create & partial update
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("main");

  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      openingBalance: 12000,
      currencySymbol: "৳",
      expenseCategories: ["Food", "Groceries", "Rent"],
      incomeCategories: ["Salary", "Freelance"],
      themeId: "light",
      customBgHex: "#F5F4EF",
      customAccHex: "#1F5F4A",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    settingsRef.update({
      currencySymbol: "$",
      themeId: "ocean",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 2. Transaction create & partial update
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_001");

  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      type: "exp",
      date: "2026-12-12",
      category: "Groceries",
      amount: 450.75,
      note: "Weekly vegetables",
      clientTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    txRef.update({
      category: "Fresh Market",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 3. Note create & update
  const noteRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("notes")
    .doc("note_001");

  await assertSucceeds(
    noteRef.set({
      userId: ALICE_UID,
      noteType: "list",
      title: "Grocery List",
      body: "",
      items: [{ text: "Tomatoes", done: false }],
      photos: [],
      sortOrderTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    noteRef.update({
      items: [{ text: "Tomatoes", done: true }],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 4. Profile create & update
  const profileRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("profile")
    .doc("main");

  await assertSucceeds(
    profileRef.set({
      userId: ALICE_UID,
      photoBase64: "",
      firstName: "Ahad",
      lastName: "Hawlader",
      dob: "1995-05-10",
      phones: ["+8801884554812"],
      addressLines: ["House 12", "Khilgaon", "Dhaka", "Dhaka", "1219, Bangladesh"],
      workLines: ["Studio", "Developer", "Mobile", "", ""],
      socials: ["https://example.com"],
      extras: [{ key: "Blood Group", value: "O+" }],
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    profileRef.update({
      firstName: "MD. Ahad",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 5000);
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .set({
        userId: ALICE_UID,
        type: "inc",
        date: "2026-12-01",
        category: "Salary",
        amount: 50000,
        note: "",
        clientTs: 1734000000000,
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_alice")
      .delete()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("profile").doc("main").get()
  );
});

test("Validation bounds reject @DocumentId field, negative amounts, bad dates, and immutable createdAt mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const txs = aliceDb.collection("users").doc(ALICE_UID).collection("transactions");

  // Reject extra `id` field
  await assertFails(
    txs.doc("tx_bad_id").set({
      id: "tx_bad_id",
      userId: ALICE_UID,
      type: "exp",
      date: "2026-12-12",
      category: "Food",
      amount: 100,
      note: "",
      clientTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject non-positive amount
  await assertFails(
    txs.doc("tx_zero").set({
      userId: ALICE_UID,
      type: "exp",
      date: "2026-12-12",
      category: "Food",
      amount: 0,
      note: "",
      clientTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject malformed date
  await assertFails(
    txs.doc("tx_bad_date").set({
      userId: ALICE_UID,
      type: "exp",
      date: "12-12-2026",
      category: "Food",
      amount: 50,
      note: "",
      clientTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Create valid, then attempt immutable createdAt change
  await assertSucceeds(
    txs.doc("tx_ok").set({
      userId: ALICE_UID,
      type: "exp",
      date: "2026-12-12",
      category: "Food",
      amount: 50,
      note: "",
      clientTs: 1734000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    txs.doc("tx_ok").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
