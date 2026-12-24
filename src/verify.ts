import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import {
  PROJECT_ROOT,
  SAMPLES_DIR,
  buildFullReport,
  buildMobileSnapshot,
  closePeriod,
  compileLedger,
  deleteTransaction,
  drillByRows,
  getWasm,
  loadLedgerFiles,
  reopenLastPeriod,
  runBql,
  syncMobileEntries,
  updateTransaction
} from "./engine";
import { decodeCsvBytes, previewCsvImports, serializeDraftToBeancount } from "./importer";
import { generateQrSvg } from "./qr";
import { buildTransactionSnippet } from "./txFormat";

const hasRealBook = fs.existsSync(path.join(PROJECT_ROOT, "ledger", "main.beancount"));
const booksToTest: Array<"real" | "demo"> = hasRealBook ? ["real", "demo"] : ["demo"];

for (const book of booksToTest) {
  const r = await buildFullReport(book);
  console.log(`\n=== BOOK: ${book} (${r.engine}) ===`);
  console.log(`Opening=${r.openingDate} Files=${r.fileNames.length} Txs=${r.txCount} Valid=${r.validation.valid} Errors=${r.validation.errors.length} MaxDiff=${r.maxDiff}`);
  if (!r.validation.valid) {
    console.error(r.validation.errors);
    process.exit(1);
  }
  const b = r.bsLatest;
  console.log(`Latest BS (${b.asOfDate}): Assets=${b.TOTAL_ASSETS.toFixed(2)} (Curr=${b.CURR_ASSETS.toFixed(2)}, NonCurr=${b.NONCURR_ASSETS.toFixed(2)}) Liab=${b.TOTAL_LIAB.toFixed(2)} Equity=${b.TOTAL_EQUITY.toFixed(2)} Diff=${b.CHECK_DIFF.toFixed(2)}`);
  for (const col of r.annualFlows) {
    console.log(`  Flow ${col.title.padEnd(16)} Rev=${col.inc.totalOpRev.toFixed(2)} NI=${col.inc.netIncome.toFixed(2)} OCI=${col.inc.OCI_MTM.toFixed(2)} CF_Diff=${col.cf.diff.toFixed(2)} EQ_Diff=${col.eqDiff.toFixed(2)}`);
  }
  if (r.maxDiff !== 0) {
    console.error(`FAILED maxDiff for ${book}: ${r.maxDiff}`);
    process.exit(1);
  }

  const snap = await buildMobileSnapshot(book);
  console.log(`Mobile snapshot (${book}): accounts=${snap.accounts.length} recentTxs=${snap.recentTxs.length} equity=${snap.kpis.totalEquity.toFixed(2)} quasiLiquid=${snap.kpis.quasiLiquidCash.toFixed(2)} netQuasi=${snap.kpis.liquidNetFinancial.toFixed(2)} quickRatio=${snap.kpis.quickCashRatio}`);
  if (snap.accounts.length < 5 || !snap.valid || snap.maxDiff !== 0) {
    console.error(`FAILED mobile snapshot check for ${book}`);
    process.exit(1);
  }
  const expectedNetQuasi = Math.round((snap.kpis.cashTotal + snap.kpis.shortTermInv - snap.kpis.currLiab) * 100) / 100;
  if (Math.abs(snap.kpis.liquidNetFinancial - expectedNetQuasi) > 0.01) {
    console.error(`FAILED strict quasi-liquid net formula for ${book}: got=${snap.kpis.liquidNetFinancial} expected=${expectedNetQuasi}`);
    process.exit(1);
  }
  for (const tx of snap.recentTxs) {
    if (!tx.postings || tx.postings.length < 2) {
      console.error(`FAILED mobile snapshot postings missing for ${book} tx=${tx.id}`);
      process.exit(1);
    }
    const drSum = Math.round(tx.postings.filter((p) => p.side === "DR").reduce((s, p) => s + p.amount, 0) * 100) / 100;
    const crSum = Math.round(tx.postings.filter((p) => p.side === "CR").reduce((s, p) => s + p.amount, 0) * 100) / 100;
    if (Math.abs(drSum - crSum) > 0.05) {
      console.error(`FAILED mobile snapshot postings imbalance for ${book} tx=${tx.id}: DR=${drSum} CR=${crSum}`);
      process.exit(1);
    }
  }
}

const wasm = await getWasm();

// Verify real book manual OCI snapshot + salary + repo maturity stay strictly balanced (dry-run in memory)
if (hasRealBook) {
  const realFiles = loadLedgerFiles("real");
  realFiles["2026/2026-12.beancount"] += `
2026-12-08 * "公司" "12月实发工资"
  Assets:Cash:CMB                    15000.00 CNY
  Income:Salary                     -15000.00 CNY

2026-12-08 * "国债逆回购到期" "本金及利息回款"
  Assets:Broker:CashCNY              20001.20 CNY
  Assets:Broker:Repo                -20000.00 CNY
  Income:Investment:Dividend            -1.20 CNY

2026-12-31 * "股票市值重估" "月末浮盈 OCI"
  Assets:Broker:Stocks                1500.00 CNY
  Equity:OCI:Manual                  -1500.00 CNY
`;
  const dryReal = wasm.validateMultiFile(realFiles, "main.beancount");
  console.log(`\nReal book dry-run (salary + repo maturity + OCI): valid=${dryReal.valid} errors=${dryReal.errors.length}`);
  if (!dryReal.valid) { console.error(dryReal.errors); process.exit(1); }
}

// Verify sample CSV dedupe against demo book
const demoCompiled = await compileLedger("demo");
const sampleFiles = fs.readdirSync(SAMPLES_DIR).filter((n) => n.endsWith(".csv")).sort().map((n) => ({
  fileName: n, content: decodeCsvBytes(fs.readFileSync(path.join(SAMPLES_DIR, n)))
}));
const pv = previewCsvImports(sampleFiles, demoCompiled);
const exactDupes = pv.drafts.filter((d) => d.duplicateKind === "exact_id").length;
const crossDupes = pv.drafts.filter((d) => d.duplicateKind === "cross_batch").length;
console.log(`Demo CSV preview: total=${pv.drafts.length} exactDupes=${exactDupes} crossBatchDupes=${crossDupes}`);
if (exactDupes < 1 || crossDupes < 1) process.exit(1);

const snippet = pv.drafts.filter((d) => d.selected).map(serializeDraftToBeancount).join("\n\n");
const demoFiles = loadLedgerFiles("demo");
demoFiles["2026/2026-12.beancount"] += "\n\n" + snippet + "\n";
const dryDemo = wasm.validateMultiFile(demoFiles, "main.beancount");
if (!dryDemo.valid) { console.error(dryDemo.errors); process.exit(1); }

// Verify mobile tx formatter with client_id validates cleanly on demo book
const mobBuilt = buildTransactionSnippet({
  clientId: "test-uuid-001",
  date: "2026-12-15",
  type: "expense",
  payee: "瑞幸咖啡",
  memo: "拿铁",
  amount: 19.9,
  category: "Expenses:Living:Food",
  payAccount: "Assets:Cash:CMB"
});
if (!mobBuilt.ok || !mobBuilt.snippet.includes('client_id: "test-uuid-001"')) {
  console.error("FAILED mobile tx formatting:", mobBuilt);
  process.exit(1);
}
const demoMobFiles = loadLedgerFiles("demo");
demoMobFiles["2026/2026-12-mobile.beancount"] = `; mobile\n\n${mobBuilt.snippet}\n`;
demoMobFiles["main.beancount"] += '\ninclude "2026/2026-12-mobile.beancount"\n';
const dryMob = wasm.validateMultiFile(demoMobFiles, "main.beancount");
if (!dryMob.valid) {
  console.error("FAILED mobile dry-run:", dryMob.errors);
  process.exit(1);
}
console.log("Mobile txFormat + WASM dry-run: valid=true");

// Verify pure-TS QR SVG generator across versions
for (const sample of [
  JSON.stringify({ v: 1, url: "https://ledger.example.com", code: "a".repeat(40) }),
  JSON.stringify({ v: 1, url: "https://very-long-subdomain.example.org:8443", code: "b".repeat(40) })
]) {
  const svg = generateQrSvg(sample);
  if (!svg.startsWith("<svg") || !svg.includes("<path d=\"M")) {
    console.error("FAILED QR SVG generation");
    process.exit(1);
  }
}
console.log("QR SVG generator check: OK");

// Verify HTML inline JS parses cleanly
const html = fs.readFileSync(path.join(PROJECT_ROOT, "public", "index.html"), "utf8");
const mJs = html.match(/<script>([\s\S]*?)<\/script>/);
if (!mJs) { console.error("Missing inline script in public/index.html"); process.exit(1); }
new Function(mJs[1]);
console.log("HTML inline JS syntax check: OK");

// Verify auth flow in isolated temp data dir
const tmpAuthDir = fs.mkdtempSync(path.join(os.tmpdir(), "p10k-auth-test-"));
process.env.P10K_DATA_DIR = tmpAuthDir;
process.env.P10K_PASSWORD = "test-strong-password-123";
const auth = await import("./auth");
try {
  if (!auth.isAuthEnabled() || !auth.verifyMasterPassword("test-strong-password-123") || auth.verifyMasterPassword("wrong")) {
    throw new Error("Master password verification failed");
  }
  const ticket = auth.createPairingTicket();
  const r1 = await auth.redeemPairingTicket(ticket.code, "Pixel Test");
  if (!r1.ok) throw new Error("First pairing redeem should succeed");
  const r2 = await auth.redeemPairingTicket(ticket.code, "Replay Attempt");
  if (r2.ok) throw new Error("Pairing ticket replay must be rejected");

  const reqWithTok = new Request("http://127.0.0.1/api/report", {
    headers: { Authorization: `Bearer ${r1.token}` }
  });
  const a1 = await auth.authenticateRequest(reqWithTok);
  if (!a1.authenticated || a1.via !== "device") throw new Error("Bearer device token auth failed");

  await auth.revokeDevice(r1.deviceId);
  const a2 = await auth.authenticateRequest(reqWithTok);
  if (a2.authenticated) throw new Error("Revoked device token must be rejected");
  console.log("Auth + single-use pairing + device revocation check: OK");
} finally {
  fs.rmSync(tmpAuthDir, { recursive: true, force: true });
}

const checkBook = hasRealBook ? "real" : "demo";
const drill = await drillByRows(["A_MMF"], checkBook);
const bql = await runBql("SELECT count(position) WHERE account ~ '^Assets'", checkBook);
console.log(`Drill A_MMF (${checkBook}): count=${drill.count}, drSum=${drill.drSum}`);
console.log(`BQL Assets rows (${checkBook}): ${JSON.stringify(bql.rows)}`);

// Verify isolated period close (mandatory balance assertions), freeze enforcement, tx update/delete, and reopen
const tmpLedgerDir = fs.mkdtempSync(path.join(os.tmpdir(), "p10k-period-test-"));
try {
  fs.cpSync(path.join(PROJECT_ROOT, hasRealBook ? "ledger" : "ledger-demo"), tmpLedgerDir, { recursive: true });
  process.env.P10K_LEDGER_DIR = tmpLedgerDir;

  // 1. Sync a fresh entry
  const s1 = await syncMobileEntries([
    {
      clientId: "cid-edit-test-1",
      date: "2026-12-10",
      type: "expense",
      payee: "测试咖啡",
      memo: "美式",
      amount: 28.5,
      category: "Expenses:Living:Food",
      payAccount: hasRealBook ? "Assets:Cash:CMB:ZhaoZhaoBao" : "Assets:Cash:CMB"
    }
  ]);
  if (s1.syncedIds.length !== 1) throw new Error("Sync failed in period test");

  // 2. Edit that entry (amount + date + memo)
  const targetTx = s1.snapshot.recentTxs.find((t) => t.clientId === "cid-edit-test-1");
  if (!targetTx || !targetTx.editable) throw new Error("Synced tx should be editable");
  const u1 = await updateTransaction({
    id: targetTx.id,
    clientId: targetTx.clientId,
    entry: {
      date: "2026-12-12",
      type: "expense",
      payee: "测试咖啡",
      memo: "拿铁(改)",
      amount: 35.0,
      category: "Expenses:Living:Food",
      payAccount: hasRealBook ? "Assets:Cash:CMB:ZhaoZhaoBao" : "Assets:Cash:CMB"
    }
  });
  if (!u1.ok) throw new Error("Update failed: " + u1.error);
  const editedTx = u1.snapshot.recentTxs.find((t) => t.clientId === "cid-edit-test-1");
  if (!editedTx || editedTx.amount !== 35 || editedTx.date !== "2026-12-12") {
    throw new Error("Edited tx fields mismatch");
  }

  // 3. Freeze period through 2026-12-31 (mandatory balance assertions)
  const closed = await closePeriod({ endDate: "2026-12-31", label: "2026年12月结" });
  if (!closed.ok) throw new Error("closePeriod failed: " + closed.error);
  if (closed.period.assertionCount < 3) throw new Error("Expected balance assertions written");
  if (!fs.existsSync(path.join(tmpLedgerDir, closed.period.balanceFile))) throw new Error("Balance file missing");

  // 4. Verify frozen period rejects edits, deletes, and backdated syncs
  const blockedEdit = await updateTransaction({
    id: editedTx.id,
    clientId: editedTx.clientId,
    entry: {
      date: "2026-12-12",
      type: "expense",
      payee: "测试咖啡",
      memo: "非法篡改",
      amount: 99.0,
      category: "Expenses:Living:Food",
      payAccount: hasRealBook ? "Assets:Cash:CMB:ZhaoZhaoBao" : "Assets:Cash:CMB"
    }
  });
  if (blockedEdit.ok) throw new Error("Frozen period edit MUST be rejected");

  const blockedDel = await deleteTransaction({ id: editedTx.id, clientId: editedTx.clientId });
  if (blockedDel.ok) throw new Error("Frozen period delete MUST be rejected");

  const blockedSync = await syncMobileEntries([
    {
      clientId: "cid-frozen-backdate",
      date: "2026-12-20",
      type: "expense",
      payee: "回溯",
      memo: "冻结拦截",
      amount: 10,
      category: "Expenses:Living:Food",
      payAccount: hasRealBook ? "Assets:Cash:CMB:ZhaoZhaoBao" : "Assets:Cash:CMB"
    }
  ]);
  if (blockedSync.rejected.length !== 1) throw new Error("Frozen period sync MUST be rejected");

  // 5. Verify period view snapshot balances for both LIVE and closed period
  const snapClosed = await buildMobileSnapshot("real", closed.period.id);
  const snapLive = await buildMobileSnapshot("real", "LIVE");
  if (snapClosed.maxDiff !== 0 || snapLive.maxDiff !== 0) {
    throw new Error(`Period snapshot imbalance: closed=${snapClosed.maxDiff} live=${snapLive.maxDiff}`);
  }

  // 6. Reopen last period -> deletes balance file and unlocks editing/deleting
  const reopened = await reopenLastPeriod();
  if (!reopened.ok) throw new Error("reopenLastPeriod failed: " + reopened.error);
  if (fs.existsSync(path.join(tmpLedgerDir, closed.period.balanceFile))) {
    throw new Error("Balance assertion file should be removed on reopen");
  }
  const delOk = await deleteTransaction({ id: editedTx.id, clientId: editedTx.clientId });
  if (!delOk.ok) throw new Error("Delete after reopen failed: " + delOk.error);

  console.log(`Period close (${closed.period.assertionCount} balance assertions) + freeze guard + tx edit/delete + reopen check: OK`);
} finally {
  delete process.env.P10K_LEDGER_DIR;
  fs.rmSync(tmpLedgerDir, { recursive: true, force: true });
}

console.log("\nALL VERIFICATION CHECKS PASSED.");
