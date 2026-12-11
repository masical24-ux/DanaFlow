const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user: denied read and write across all user paths", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("categories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("savings_goals").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("savings_entries").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recurring_transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      dateEpochMillis: 1700000000000,
      dateFormatted: "01/12/2026",
      type: "INCOME",
      categoryId: "cat_1",
      categoryName: "Penjualan",
      description: "Test",
      amount: 100000,
      paymentMethod: "QRIS",
      syncStatus: "PENDING",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: profile create and partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "ahmadfaisal",
      displayName: "Ahmad Faisal",
      email: "ahmad@example.com",
      initialBalance: 1500000,
      sheetName: "Transaksi",
      autoSyncEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "faisal_pro",
      initialBalance: 2000000,
      spreadsheetId: "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
      appsScriptUrl: "https://script.google.com/macros/s/abc/exec",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      initialBalance: -5000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: transaction with sourceIncomeId succeeds and rejects invalid/ghost/future fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const txRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1");
  const expRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_exp_1");

  // Valid income create (no @DocumentId `id` field)
  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      dateEpochMillis: 1733040000000,
      dateFormatted: "01/12/2026",
      type: "INCOME",
      categoryId: "cat_penjualan",
      categoryName: "Penjualan",
      description: "Penjualan Paket Pro",
      amount: 2500000,
      paymentMethod: "Transfer",
      notes: "Lunas via BCA",
      syncStatus: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid expense funded from income
  await assertSucceeds(
    expRef.set({
      userId: ALICE_UID,
      dateEpochMillis: 1733126400000,
      dateFormatted: "02/12/2026",
      type: "EXPENSE",
      categoryId: "exp_belanja",
      categoryName: "Belanja",
      description: "Beli Bahan",
      amount: 500000,
      paymentMethod: "QRIS",
      sourceIncomeId: "tx_1",
      sourceIncomeLabel: "Penjualan Paket Pro (01/12/2026)",
      syncStatus: "LOCAL_ONLY",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Partial update succeeds
  await assertSucceeds(
    expRef.update({
      amount: 650000,
      sourceIncomeId: "",
      sourceIncomeLabel: "",
      syncStatus: "SYNCED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost `id` field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_2").set({
      id: "tx_2",
      userId: ALICE_UID,
      dateEpochMillis: 1733040000000,
      dateFormatted: "01/12/2026",
      type: "EXPENSE",
      categoryId: "cat_belanja",
      categoryName: "Belanja",
      description: "ATK",
      amount: 50000,
      paymentMethod: "Cash",
      syncStatus: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject negative/zero amount
  await assertFails(
    txRef.update({
      amount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    txRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    txRef.update({
      amount: 3000000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Delete succeeds
  await assertSucceeds(txRef.delete());
});

test("Authenticated owner: category CRUD succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const catRef = aliceDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_custom_1");

  await assertSucceeds(
    catRef.set({
      userId: ALICE_UID,
      name: "Investasi",
      type: "INCOME",
      iconKey: "trending_up",
      colorHex: "#10B981",
      defaultCategory: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    catRef.update({
      name: "Dividen Investasi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(catRef.delete());
});

test("Authenticated owner: savings_goals & savings_entries CRUD and relational checks succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const goalRef = aliceDb.collection("users").doc(ALICE_UID).collection("savings_goals").doc("goal_1");
  const entryRef = aliceDb.collection("users").doc(ALICE_UID).collection("savings_entries").doc("entry_1");
  const orphanEntryRef = aliceDb.collection("users").doc(ALICE_UID).collection("savings_entries").doc("entry_orphan");

  await assertSucceeds(
    goalRef.set({
      userId: ALICE_UID,
      title: "Dana Darurat",
      targetAmount: 10000000,
      currentAmount: 2000000,
      deadlineEpochMillis: 1796000000000,
      deadlineFormatted: "30/11/2026",
      iconKey: "savings",
      colorHex: "#0284C7",
      notes: "Target akhir tahun",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Entry referencing existing goal succeeds
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      goalId: "goal_1",
      goalTitle: "Dana Darurat",
      entryType: "DEPOSIT",
      amount: 500000,
      dateEpochMillis: 1765000000000,
      dateFormatted: "06/12/2025",
      note: "Setoran gajian",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Orphan entry referencing non-existent goal fails
  await assertFails(
    orphanEntryRef.set({
      userId: ALICE_UID,
      goalId: "missing_goal",
      goalTitle: "Missing",
      entryType: "DEPOSIT",
      amount: 100000,
      dateEpochMillis: 1765000000000,
      dateFormatted: "06/12/2025",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update savings goal amount succeeds
  await assertSucceeds(
    goalRef.update({
      currentAmount: 2500000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative currentAmount fails
  await assertFails(
    goalRef.update({
      currentAmount: -100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savings_goals").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savings_entries").get());
  await assertSucceeds(entryRef.delete());
  await assertSucceeds(goalRef.delete());
});

test("Authenticated owner: recurring_transactions CRUD succeeds and rejects invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const recRef = aliceDb.collection("users").doc(ALICE_UID).collection("recurring_transactions").doc("rec_1");

  await assertSucceeds(
    recRef.set({
      userId: ALICE_UID,
      title: "Tagihan Listrik & Internet",
      templateKind: "UTILITY",
      type: "EXPENSE",
      categoryId: "exp_tagihan",
      categoryName: "Tagihan",
      amount: 450000,
      paymentMethod: "Transfer",
      frequency: "MONTHLY",
      nextDueEpochMillis: 1767200000000,
      nextDueFormatted: "01/01/2026",
      autoCreateEnabled: true,
      reminderEnabled: true,
      active: true,
      notes: "PLN + IndiHome",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    recRef.update({
      nextDueEpochMillis: 1769878400000,
      nextDueFormatted: "01/02/2026",
      lastExecutedEpochMillis: 1767200000000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    recRef.update({
      frequency: "CENTURY",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recurring_transactions").get());
  await assertSucceeds(recRef.delete());
});

test("Authenticated owner: wallets, wallet_transfers, and monthly_closures CRUD succeed and reject invalid ops", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const wCash = aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("wallet_cash");
  const wBank = aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("wallet_bank");
  const transferRef = aliceDb.collection("users").doc(ALICE_UID).collection("wallet_transfers").doc("tr_1");
  const closureRef = aliceDb.collection("users").doc(ALICE_UID).collection("monthly_closures").doc("2026-12");

  await assertSucceeds(
    wCash.set({
      userId: ALICE_UID,
      name: "Dompet Tunai",
      walletType: "CASH",
      initialBalance: 500000,
      iconKey: "payments",
      colorHex: "#059669",
      defaultWallet: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    wBank.set({
      userId: ALICE_UID,
      name: "Rekening BCA",
      walletType: "BANK",
      initialBalance: 2000000,
      iconKey: "account_balance",
      colorHex: "#0284C7",
      defaultWallet: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    transferRef.set({
      userId: ALICE_UID,
      fromWalletId: "wallet_bank",
      fromWalletName: "Rekening BCA",
      toWalletId: "wallet_cash",
      toWalletName: "Dompet Tunai",
      amount: 300000,
      dateEpochMillis: 1733900000000,
      dateFormatted: "11/12/2026",
      note: "Tarik tunai ATM",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Same wallet transfer must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet_transfers").doc("tr_same").set({
      userId: ALICE_UID,
      fromWalletId: "wallet_cash",
      fromWalletName: "Dompet Tunai",
      toWalletId: "wallet_cash",
      toWalletName: "Dompet Tunai",
      amount: 100000,
      dateEpochMillis: 1733900000000,
      dateFormatted: "11/12/2026",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Missing wallet transfer must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet_transfers").doc("tr_missing").set({
      userId: ALICE_UID,
      fromWalletId: "wallet_cash",
      fromWalletName: "Dompet Tunai",
      toWalletId: "wallet_ghost",
      toWalletName: "Ghost",
      amount: 100000,
      dateEpochMillis: 1733900000000,
      dateFormatted: "11/12/2026",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Monthly closure lock create and unlock update
  await assertSucceeds(
    closureRef.set({
      userId: ALICE_UID,
      monthKey: "2026-12",
      periodLabel: "Desember 2026",
      locked: true,
      totalIncomeSnapshot: 5000000,
      totalExpenseSnapshot: 2000000,
      endingBalanceSnapshot: 3000000,
      closedAtEpochMillis: 1733900000000,
      closedByName: "Ahmad Faisal",
      note: "Tutup buku Desember",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    closureRef.update({
      locked: false,
      note: "Dibuka kembali untuk koreksi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mismatched monthKey format must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("monthly_closures").doc("bad_key").set({
      userId: ALICE_UID,
      monthKey: "bad_key",
      periodLabel: "Invalid",
      locked: true,
      totalIncomeSnapshot: 0,
      totalExpenseSnapshot: 0,
      endingBalanceSnapshot: 0,
      closedAtEpochMillis: 1733900000000,
      closedByName: "Alice",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("wallets").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("wallet_transfers").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("monthly_closures").get());
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = new Date(Date.now() - 10000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      autoSyncEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").set({
      userId: BOB_UID,
      dateEpochMillis: 1733040000000,
      dateFormatted: "01/12/2026",
      type: "INCOME",
      categoryId: "cat_gaji",
      categoryName: "Gaji",
      description: "Gaji Bulanan",
      amount: 10000000,
      paymentMethod: "Transfer",
      syncStatus: "SYNCED",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("savings_goals").doc("bob_goal").set({
      userId: BOB_UID,
      title: "Liburan",
      targetAmount: 5000000,
      currentAmount: 1000000,
      deadlineEpochMillis: 1796000000000,
      deadlineFormatted: "30/11/2026",
      iconKey: "savings",
      colorHex: "#0284C7",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("recurring_transactions").doc("bob_rec").set({
      userId: BOB_UID,
      title: "Sewa Ruko",
      templateKind: "RENT",
      type: "EXPENSE",
      categoryId: "exp_operasional",
      categoryName: "Operasional",
      amount: 2000000,
      paymentMethod: "Transfer",
      frequency: "MONTHLY",
      nextDueEpochMillis: 1767200000000,
      nextDueFormatted: "01/01/2026",
      autoCreateEnabled: true,
      reminderEnabled: true,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("wallets").doc("bob_wallet").set({
      userId: BOB_UID,
      name: "Bob Cash",
      walletType: "CASH",
      initialBalance: 100000,
      iconKey: "payments",
      colorHex: "#059669",
      defaultWallet: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).collection("monthly_closures").doc("2026-11").set({
      userId: BOB_UID,
      monthKey: "2026-11",
      periodLabel: "November 2026",
      locked: true,
      totalIncomeSnapshot: 10000000,
      totalExpenseSnapshot: 2000000,
      endingBalanceSnapshot: 8000000,
      closedAtEpochMillis: 1733040000000,
      closedByName: "Bob",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("savings_goals").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("savings_entries").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("recurring_transactions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("wallets").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("wallet_transfers").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("monthly_closures").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").update({
      description: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("transactions").doc("bob_tx").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("savings_goals").doc("bob_goal").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("recurring_transactions").doc("bob_rec").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("wallets").doc("bob_wallet").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("monthly_closures").doc("2026-11").delete()
  );
});
