import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import {
  PROJECT_ROOT,
  SAMPLES_DIR,
  buildFullReport,
  buildMobileSnapshot,
  compileLedger,
  drillByRows,
  getWasm,
  loadLedgerFiles,
  runBql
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
  console.log(`Mobile snapshot (${book}): accounts=${snap.accounts.length} recentTxs=${snap.recentTxs.length} equity=${snap.kpis.totalEquity.toFixed(2)}`);
  if (snap.accounts.length < 5 || !snap.valid || snap.maxDiff !== 0) {
    console.error(`FAILED mobile snapshot check for ${book}`);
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
console.log("\nALL VERIFICATION CHECKS PASSED.");
