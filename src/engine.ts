import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { buildTransactionSnippet, type StructuredTxInput } from "./txFormat";

export const PROJECT_ROOT = path.resolve(import.meta.dir, "..");
export const RULES_PATH = path.join(PROJECT_ROOT, "rules", "categories.json");
export const SAMPLES_DIR = path.join(PROJECT_ROOT, "samples");
const WASM_DIR = path.join(PROJECT_ROOT, "bin", "rustledger-wasm");

export type BookKey = "real" | "demo";

const bookLocks = new Map<BookKey, Promise<void>>();

/**
 * Serializes full read -> validate -> write critical sections per ledger book.
 */
export function withBookLock<T>(book: BookKey, fn: () => Promise<T>): Promise<T> {
  const prev = bookLocks.get(book) ?? Promise.resolve();
  const next = prev.then(fn, fn);
  const tail = next.then(
    () => undefined,
    () => undefined
  );
  bookLocks.set(book, tail);
  return next;
}

export function normalizeBook(raw?: string | null): BookKey {
  return raw === "demo" ? "demo" : "real";
}

export function getLedgerDir(book: BookKey = "real"): string {
  if (process.env.P10K_LEDGER_DIR) return process.env.P10K_LEDGER_DIR;
  const realDir = path.join(PROJECT_ROOT, "ledger");
  const demoDir = path.join(PROJECT_ROOT, "ledger-demo");
  if (book === "demo") {
    return fs.existsSync(path.join(demoDir, "main.beancount")) ? demoDir : realDir;
  }
  if (fs.existsSync(path.join(realDir, "main.beancount"))) return realDir;
  return fs.existsSync(path.join(demoDir, "main.beancount")) ? demoDir : realDir;
}

export function getNotesPath(book: BookKey = "real"): string {
  return path.join(getLedgerDir(book), "notes.json");
}

export function getPeriodsPath(book: BookKey = "real"): string {
  return path.join(getLedgerDir(book), "periods.json");
}

export interface ClosedPeriodRecord {
  id: string;
  label: string;
  prevDate: string;
  startDate: string;
  endDate: string;
  closedAt: string;
  balanceFile: string;
  assertionCount: number;
  endAssets: number;
  endLiab: number;
  endEquity: number;
  netIncome: number;
}

export interface PeriodsState {
  closedThrough: string | null;
  periods: ClosedPeriodRecord[];
}

export interface PeriodOption {
  key: string;
  label: string;
  prevDate: string;
  startDate: string;
  endDate: string;
  kind: "live" | "closed" | "fy" | "all";
  locked: boolean;
}

export function loadPeriodsState(book: BookKey = "real"): PeriodsState {
  const p = getPeriodsPath(book);
  if (!fs.existsSync(p)) return { closedThrough: null, periods: [] };
  try {
    const raw = JSON.parse(fs.readFileSync(p, "utf8")) as Partial<PeriodsState>;
    const periods = Array.isArray(raw.periods) ? raw.periods : [];
    const sorted = periods.slice().sort((a, b) => a.endDate.localeCompare(b.endDate));
    const closedThrough = typeof raw.closedThrough === "string" && /^\d{4}-\d{2}-\d{2}$/.test(raw.closedThrough)
      ? raw.closedThrough
      : (sorted.length > 0 ? sorted[sorted.length - 1].endDate : null);
    return { closedThrough, periods: sorted };
  } catch {
    return { closedThrough: null, periods: [] };
  }
}

function savePeriodsState(book: BookKey, state: PeriodsState) {
  const p = getPeriodsPath(book);
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, JSON.stringify(state, null, 2) + "\n", "utf8");
}

export function checkDateFrozen(date: string, book: BookKey = "real"): string | null {
  const state = loadPeriodsState(book);
  if (state.closedThrough && date <= state.closedThrough) {
    return `账期已冻结至 ${state.closedThrough}，无法变更该日期及之前的记录（请先撤销最近一次冻结）`;
  }
  return null;
}

function buildPeriodOptions(
  openingDate: string,
  lastTxDate: string,
  years: number[],
  isYearEndOpen: boolean,
  periodsState: PeriodsState
): PeriodOption[] {
  const todayIso = new Date().toISOString().slice(0, 10);
  const latestRef = [lastTxDate, todayIso].sort().pop()!;
  const opts: PeriodOption[] = [];

  // 1. LIVE real-time open period since last close (or since opening)
  const livePrev = periodsState.closedThrough ?? openingDate;
  const liveStart = addDays(livePrev, 1);
  const liveEnd = latestRef >= liveStart ? latestRef : liveStart;
  opts.push({
    key: "LIVE",
    label: periodsState.closedThrough ? `本期实时 (${liveStart.slice(5)}~)` : "本期实时",
    prevDate: livePrev,
    startDate: liveStart,
    endDate: liveEnd,
    kind: "live",
    locked: false
  });

  // 2. User-triggered frozen settlement periods (newest first)
  for (const cp of periodsState.periods.slice().reverse()) {
    opts.push({
      key: cp.id,
      label: cp.label,
      prevDate: cp.prevDate,
      startDate: cp.startDate,
      endDate: cp.endDate,
      kind: "closed",
      locked: true
    });
  }

  // 3. Fiscal year views (up to 3 years)
  for (const y of years) {
    const prevDate = (!isYearEndOpen && y === Number(openingDate.slice(0, 4)))
      ? openingDate
      : `${y - 1}-12-31`;
    const startDate = (!isYearEndOpen && y === Number(openingDate.slice(0, 4)))
      ? addDays(openingDate, 1)
      : `${y}-01-01`;
    const endDate = `${y}-12-31`;
    opts.push({
      key: `FY${y}`,
      label: (!isYearEndOpen && y === Number(openingDate.slice(0, 4))) ? `FY${y} (${startDate.slice(5)}~)` : `FY${y} 全年`,
      prevDate,
      startDate,
      endDate,
      kind: "fy",
      locked: Boolean(periodsState.closedThrough && endDate <= periodsState.closedThrough)
    });
  }

  // 4. All-time cumulative since opening
  const allStart = addDays(openingDate, 1);
  const allEnd = latestRef >= allStart ? latestRef : allStart;
  opts.push({
    key: "ALL",
    label: "建账至今",
    prevDate: openingDate,
    startDate: allStart,
    endDate: allEnd,
    kind: "all",
    locked: false
  });

  return opts;
}

function inferStructuredTxType(tx: NormalizedTx): string {
  if (tx.isOpening) return "opening";
  if (tx.isManualOci) {
    if (tx.postings.some((p) => p.account.startsWith("Assets:Invest:Insurance"))) return "mtm_ins";
    return "mtm_stock";
  }
  if (tx.postings.some((p) => p.account.startsWith("Expenses:"))) return "expense";
  if (tx.postings.some((p) => p.account.startsWith("Income:"))) return "income";
  const recvPos = tx.postings.find((p) => p.account === "Assets:Receivables:Company");
  if (recvPos) return recvPos.costCny > 0 ? "reimburse_pay" : "reimburse_get";
  if (tx.postings.some((p) => p.account.startsWith("Liabilities:") && p.costCny > 0)) return "debt_repay";
  return "transfer";
}

export function hasDemoBook(): boolean {
  return fs.existsSync(path.join(PROJECT_ROOT, "ledger-demo", "main.beancount"));
}

interface WasmPosting {
  account: string;
  units?: { number: string; currency: string };
  cost?: { number?: { kind: string; value: string } | string; currency?: string; date?: string };
  price?: { kind?: string; number?: string; currency?: string; amount?: { number: string; currency: string } };
  meta?: Record<string, unknown>;
}

interface WasmDirective {
  type: string;
  date: string;
  account?: string;
  currencies?: string[];
  flag?: string;
  payee?: string;
  narration?: string;
  postings?: WasmPosting[];
  currency?: string;
  amount?: { number: string; currency: string };
  meta?: Record<string, unknown>;
}

interface WasmModule {
  default: (arg: { module_or_path: Buffer | Uint8Array }) => Promise<unknown>;
  version: () => string;
  validateMultiFile: (
    files: Record<string, string>,
    entry: string
  ) => { valid: boolean; errors: Array<{ message: string; file?: string; line?: number; code?: string }> };
  parseMultiFile: (
    files: Record<string, string>,
    entry: string
  ) => { ledger: { directives: WasmDirective[] }; errors: Array<{ message: string; file?: string; line?: number }> };
  queryMultiFile: (
    files: Record<string, string>,
    entry: string,
    bql: string
  ) => { columns: string[]; rows: unknown[][]; errors: Array<{ message: string }> };
}

let wasmPromise: Promise<WasmModule> | null = null;

export async function getWasm(): Promise<WasmModule> {
  if (!wasmPromise) {
    wasmPromise = (async () => {
      const jsUrl = pathToFileURL(path.join(WASM_DIR, "rustledger_wasm.js")).href;
      const mod = (await import(jsUrl)) as WasmModule;
      const bytes = fs.readFileSync(path.join(WASM_DIR, "rustledger_wasm_bg.wasm"));
      await mod.default({ module_or_path: bytes });
      return mod;
    })();
  }
  return wasmPromise;
}

export function loadLedgerFiles(book: BookKey = "real"): Record<string, string> {
  const ledgerDir = getLedgerDir(book);
  const files: Record<string, string> = {};
  const walk = (dir: string) => {
    if (!fs.existsSync(dir)) return;
    for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, ent.name);
      if (ent.isDirectory()) walk(full);
      else if (ent.name.endsWith(".beancount")) {
        const rel = path.relative(ledgerDir, full).replace(/\\/g, "/");
        files[rel] = fs.readFileSync(full, "utf8");
      }
    }
  };
  walk(ledgerDir);
  return files;
}

export interface AccountInfo {
  account: string;
  name: string;
  row: string;
  root: "Assets" | "Liabilities" | "Equity" | "Income" | "Expenses";
  currencies: string[];
  normal: "D" | "C";
}

interface PricePoint { date: string; base: string; quote: string; price: number; }

export interface NormalizedPosting {
  account: string;
  row: string;
  units: number;
  currency: string;
  costCny: number;
  costUnit?: number;
  costCcy?: string;
}

export interface NormalizedTx {
  id: string;
  date: string;
  flag: string;
  payee: string;
  narration: string;
  sourceId?: string;
  clientId?: string;
  isOpening: boolean;
  isManualOci: boolean;
  postings: NormalizedPosting[];
  fxOciCny: number;
}

export interface HoldingSummary {
  account: string;
  name: string;
  commodity: string;
  qty: number;
  costNative: number;
  costCcy: string;
  priceNative: number;
  fxToCny: number;
  costCny: number;
  fairValueCny: number;
  unrealizedCny: number;
  roi: number;
}

const r2 = (n: number) => Math.round(n * 100) / 100;

function extractMetaString(meta: Record<string, unknown> | undefined, key: string): string | undefined {
  if (!meta || !(key in meta)) return undefined;
  const v = meta[key];
  if (typeof v === "string") return v;
  if (v && typeof v === "object" && "value" in v && typeof (v as { value: unknown }).value === "string") {
    return (v as { value: string }).value;
  }
  return undefined;
}

function inferRow(account: string): string {
  if (account.includes("MoneyMarket") || account.includes("ZhaoZhaoBao") || account.includes("WeChatMMF") || account.includes("YuEBao") || account.endsWith(":Repo")) return "A_MMF";
  if (account.startsWith("Assets:Cash") || account.startsWith("Assets:Broker:Cash")) return "A_CASH";
  if (account.startsWith("Assets:Invest:Insurance")) return "A_INSURANCE";
  if (account.startsWith("Assets:Invest:ShortTerm")) return "A_SHORT_INV";
  if (account.startsWith("Assets:Receivables")) return "A_RECV";
  if (account.startsWith("Assets:Broker") || account.startsWith("Assets:Invest")) return "A_EQUITY";
  if (account.startsWith("Assets:Retirement")) return "A_RETIRE";
  if (account.startsWith("Assets:Fixed:AccumDep")) return "A_ACCUM_DEP";
  if (account.startsWith("Assets:Fixed")) return "A_FIXED";
  if (account.startsWith("Liabilities:CreditCard")) return "L_CC";
  if (account.includes("EZhaoDai") || account.startsWith("Liabilities:ShortTermLoan")) return "L_SHORT_DEBT";
  if (account.startsWith("Liabilities:Mortgage")) return "L_MORTGAGE";
  if (account.startsWith("Liabilities")) return "L_PAYABLE";
  if (account.startsWith("Equity:Opening")) return "E_OPENING";
  if (account.startsWith("Equity:OCI")) return "E_OCI_MANUAL";
  if (account.startsWith("Equity")) return "E_ADJ";
  if (account.startsWith("Income:Salary")) return "R_SALARY";
  if (account.startsWith("Income:Bonus")) return "R_BONUS";
  if (account.startsWith("Income:Investment:Dividend")) return "R_DIVIDEND";
  if (account.startsWith("Income:Investment:Realized")) return "R_REALIZED";
  if (account.startsWith("Income")) return "R_SIDE";
  if (account.startsWith("Expenses:Living:Housing")) return "X_HOUSING";
  if (account.startsWith("Expenses:Living:Food")) return "X_FOOD";
  if (account.startsWith("Expenses:Living:Transport")) return "X_TRANSPORT";
  if (account.startsWith("Expenses:Living:Health")) return "X_HEALTH";
  if (account.startsWith("Expenses:OpEx:Growth")) return "X_GROWTH";
  if (account.startsWith("Expenses:OpEx:Travel")) return "X_TRAVEL";
  if (account.startsWith("Expenses:OpEx:Depreciation")) return "X_DEP";
  if (account.startsWith("Expenses:Interest")) return "X_INTEREST";
  if (account.startsWith("Expenses:Tax")) return "X_TAX";
  return "X_LIFESTYLE";
}

function buildPriceLookup(prices: PricePoint[]) {
  const byBase = new Map<string, PricePoint[]>();
  for (const p of prices) {
    const arr = byBase.get(p.base) ?? [];
    arr.push(p);
    byBase.set(p.base, arr);
  }
  for (const arr of byBase.values()) arr.sort((a, b) => a.date.localeCompare(b.date));

  const latestDirect = (base: string, asOf: string): { quote: string; price: number } | null => {
    const arr = byBase.get(base);
    if (!arr || arr.length === 0) return null;
    let found: PricePoint | null = null;
    for (const p of arr) {
      if (p.date <= asOf) found = p;
      else break;
    }
    if (!found) found = arr[0];
    return { quote: found.quote, price: found.price };
  };

  const toCny = (ccy: string, asOf: string, depth = 0): { priceNative: number; quote: string; fxToCny: number; priceCny: number } => {
    if (ccy === "CNY" || depth > 3) return { priceNative: 1, quote: "CNY", fxToCny: 1, priceCny: 1 };
    const d = latestDirect(ccy, asOf);
    if (!d) return { priceNative: 1, quote: "CNY", fxToCny: 1, priceCny: 1 };
    if (d.quote === "CNY") return { priceNative: d.price, quote: "CNY", fxToCny: 1, priceCny: d.price };
    const q = toCny(d.quote, asOf, depth + 1);
    return { priceNative: d.price, quote: d.quote, fxToCny: q.priceCny, priceCny: d.price * q.priceCny };
  };
  return { toCny, latestDirect };
}

function extractCostNumber(cost: WasmPosting["cost"]): number | undefined {
  if (!cost || cost.number === undefined) return undefined;
  if (typeof cost.number === "string") return Number(cost.number);
  if (typeof cost.number === "object" && cost.number.value !== undefined) return Number(cost.number.value);
  return undefined;
}

function extractInlinePrice(price: WasmPosting["price"], units: number): { total: number; currency: string } | null {
  if (!price) return null;
  const numStr = price.amount?.number ?? price.number;
  const ccy = price.amount?.currency ?? price.currency;
  if (!numStr || !ccy) return null;
  const val = Number(numStr);
  if (price.kind === "total" || price.kind === "total_price") {
    return { total: (units >= 0 ? 1 : -1) * Math.abs(val), currency: ccy };
  }
  return { total: units * val, currency: ccy };
}

function parseAccountMetaFromRaw(files: Record<string, string>): Map<string, { name?: string; row?: string }> {
  const map = new Map<string, { name?: string; row?: string }>();
  for (const content of Object.values(files)) {
    const lines = content.split(/\r?\n/);
    let curr: string | null = null;
    for (const line of lines) {
      const mOpen = line.match(/^\d{4}-\d{2}-\d{2}\s+open\s+([A-Z][A-Za-z0-9:_-]+)/);
      if (mOpen) {
        curr = mOpen[1];
        if (!map.has(curr)) map.set(curr, {});
        continue;
      }
      const mm = curr ? line.match(/^\s{2,}(name|row):\s*"([^"]*)"/) : null;
      if (curr && mm) {
        const entry = map.get(curr)!;
        if (mm[1] === "name") entry.name = mm[2];
        if (mm[1] === "row") entry.row = mm[2];
        continue;
      }
      if (line.trim() !== "" && !/^\s/.test(line)) curr = null;
    }
  }
  return map;
}

function parseSourceIdsFromRaw(files: Record<string, string>): Set<string> {
  const ids = new Set<string>();
  for (const content of Object.values(files)) {
    for (const m of content.matchAll(/^\s+source_id:\s*"([^"]+)"/gm)) ids.add(m[1]);
  }
  return ids;
}

function parseClientIdsFromRaw(files: Record<string, string>): Set<string> {
  const ids = new Set<string>();
  for (const content of Object.values(files)) {
    for (const m of content.matchAll(/^\s+client_id:\s*"([^"]+)"/gm)) ids.add(m[1]);
  }
  return ids;
}

export async function compileLedger(book: BookKey = "real") {
  const wasm = await getWasm();
  const files = loadLedgerFiles(book);
  const validation = wasm.validateMultiFile(files, "main.beancount");
  const parsed = wasm.parseMultiFile(files, "main.beancount");
  const directives = parsed.ledger?.directives ?? [];
  const rawMeta = parseAccountMetaFromRaw(files);
  const sourceIds = parseSourceIdsFromRaw(files);
  const clientIds = parseClientIdsFromRaw(files);

  const accounts: Record<string, AccountInfo> = {};
  const prices: PricePoint[] = [];
  const balances: Array<{ date: string; account: string; number: number; currency: string }> = [];

  for (const d of directives) {
    if (d.type === "open" && d.account) {
      const root = d.account.split(":")[0] as AccountInfo["root"];
      const rm = rawMeta.get(d.account);
      const name = extractMetaString(d.meta, "name") ?? rm?.name ?? d.account.split(":").slice(-1)[0];
      const row = extractMetaString(d.meta, "row") ?? rm?.row ?? inferRow(d.account);
      accounts[d.account] = {
        account: d.account, name, row, root,
        currencies: d.currencies ?? [],
        normal: root === "Assets" || root === "Expenses" ? (row === "A_ACCUM_DEP" ? "C" : "D") : "C"
      };
    } else if (d.type === "price" && d.currency && d.amount) {
      prices.push({ date: d.date, base: d.currency, quote: d.amount.currency, price: Number(d.amount.number) });
    } else if (d.type === "balance" && d.account && d.amount) {
      balances.push({ date: d.date, account: d.account, number: Number(d.amount.number), currency: d.amount.currency });
    }
  }

  const priceLookup = buildPriceLookup(prices);
  const txDirectives = directives.filter((d) => d.type === "transaction").sort((a, b) => a.date.localeCompare(b.date));

  const ccyPools = new Map<string, { qty: number; cny: number }>();
  const lotPools = new Map<string, Array<{ qty: number; costNativeUnit: number; costCcy: string; cnyPerUnit: number }>>();
  const txs: NormalizedTx[] = [];
  let seq = 1;

  for (const d of txDirectives) {
    const rawPosts = d.postings ?? [];
    const filled: NormalizedPosting[] = [];
    const missingIdx: number[] = [];
    let cnySum = 0;

    for (let i = 0; i < rawPosts.length; i++) {
      const p = rawPosts[i];
      const row = accounts[p.account]?.row ?? inferRow(p.account);
      if (!p.units) {
        missingIdx.push(i);
        filled.push({ account: p.account, row, units: 0, currency: "CNY", costCny: 0 });
        continue;
      }
      const units = Number(p.units.number);
      const ccy = p.units.currency;
      let costCny = 0;
      const costUnit = extractCostNumber(p.cost);
      const costCcy = p.cost?.currency;

      if (ccy === "CNY") {
        costCny = r2(units);
      } else if (costUnit !== undefined && costCcy) {
        if (costCcy === "CNY") {
          costCny = r2(units * costUnit);
        } else {
          const lotKey = `${p.account}|${ccy}`;
          if (units > 0) {
            const poolKey = rawPosts
              .filter((rp) => rp.units && rp.units.currency === costCcy && Number(rp.units.number) < 0)
              .map((rp) => `${rp.account}|${costCcy}`)[0];
            const pool = poolKey ? ccyPools.get(poolKey) : undefined;
            const fx = pool && pool.qty > 0.0001 ? pool.cny / pool.qty : priceLookup.toCny(costCcy, d.date).priceCny;
            costCny = r2(units * costUnit * fx);
            const arr = lotPools.get(lotKey) ?? [];
            arr.push({ qty: units, costNativeUnit: costUnit, costCcy, cnyPerUnit: costCny / units });
            lotPools.set(lotKey, arr);
          } else {
            let rem = -units;
            const arr = lotPools.get(lotKey) ?? [];
            let releasedCny = 0;
            for (const lot of arr) {
              if (rem <= 0) break;
              if (Math.abs(lot.costNativeUnit - costUnit) < 0.0001 && lot.qty > 0) {
                const take = Math.min(rem, lot.qty);
                releasedCny += take * lot.cnyPerUnit;
                lot.qty -= take;
                rem -= take;
              }
            }
            if (rem > 0) releasedCny += rem * costUnit * priceLookup.toCny(costCcy, d.date).priceCny;
            costCny = r2(-releasedCny);
          }
        }
      } else {
        const inlineP = extractInlinePrice(p.price, units);
        if (inlineP && inlineP.currency === "CNY") costCny = r2(inlineP.total);
        else if (inlineP) costCny = r2(inlineP.total * priceLookup.toCny(inlineP.currency, d.date).priceCny);
        else {
          const pk = `${p.account}|${ccy}`;
          const pool = ccyPools.get(pk);
          if (units < 0 && pool && pool.qty > 0.0001 && p.account.startsWith("Assets:")) {
            costCny = r2(units * (pool.cny / pool.qty));
          } else {
            costCny = r2(units * priceLookup.toCny(ccy, d.date).priceCny);
          }
        }
      }

      if (ccy !== "CNY" && costUnit === undefined && p.account.startsWith("Assets:")) {
        const pk = `${p.account}|${ccy}`;
        const cur = ccyPools.get(pk) ?? { qty: 0, cny: 0 };
        cur.qty += units;
        cur.cny = r2(cur.cny + costCny);
        if (Math.abs(cur.qty) < 0.0001) { cur.qty = 0; cur.cny = 0; }
        ccyPools.set(pk, cur);
      }

      cnySum = r2(cnySum + costCny);
      filled.push({ account: p.account, row, units, currency: ccy, costCny, costUnit, costCcy });
    }

    if (missingIdx.length === 1) {
      const idx = missingIdx[0];
      filled[idx].costCny = r2(-cnySum);
      filled[idx].units = r2(-cnySum);
      cnySum = 0;
    }

    const isOpening = filled.some((p) => p.row === "E_OPENING");
    const isManualOci = filled.some((p) => p.row === "E_OCI_MANUAL");
    txs.push({
      id: `TX-${String(seq++).padStart(4, "0")}`,
      date: d.date,
      flag: d.flag ?? "*",
      payee: d.payee ?? "",
      narration: d.narration ?? "",
      sourceId: extractMetaString(d.meta, "source_id"),
      clientId: extractMetaString(d.meta, "client_id"),
      isOpening,
      isManualOci,
      postings: filled,
      fxOciCny: r2(-cnySum)
    });
  }

  return { book, version: wasm.version(), files, validation, accounts, prices, balances, txs, sourceIds, clientIds, priceLookup };
}

export type CompiledLedger = Awaited<ReturnType<typeof compileLedger>>;

function addDays(iso: string, days: number): string {
  const dt = new Date(iso + "T00:00:00Z");
  dt.setUTCDate(dt.getUTCDate() + days);
  return dt.toISOString().slice(0, 10);
}

function balanceSheetAsOf(compiled: CompiledLedger, asOfDate: string) {
  const rowCost: Record<string, number> = {
    A_CASH: 0, A_MMF: 0, A_SHORT_INV: 0, A_RECV: 0,
    A_EQUITY: 0, A_INSURANCE: 0, A_RETIRE: 0, A_FIXED: 0, A_ACCUM_DEP: 0,
    L_CC: 0, L_PAYABLE: 0, L_SHORT_DEBT: 0, L_MORTGAGE: 0,
    E_OPENING: 0, E_OCI_MANUAL: 0, E_ADJ: 0
  };
  let retainedNi = 0;
  let cumFxOci = 0;

  const holdingsMap = new Map<string, { account: string; row: string; ccy: string; qty: number; costNative: number; costCcy: string; costCny: number }>();
  const accountCashCny = new Map<string, number>();

  for (const tx of compiled.txs) {
    if (tx.date > asOfDate) break;
    cumFxOci = r2(cumFxOci + tx.fxOciCny);
    for (const p of tx.postings) {
      const root = p.account.split(":")[0];
      if (root === "Assets") {
        if (p.row === "A_ACCUM_DEP") rowCost.A_ACCUM_DEP = r2(rowCost.A_ACCUM_DEP - p.costCny);
        else rowCost[p.row] = r2((rowCost[p.row] ?? 0) + p.costCny);

        if (p.currency === "CNY") {
          accountCashCny.set(p.account, r2((accountCashCny.get(p.account) ?? 0) + p.costCny));
        } else {
          const hk = `${p.account}|${p.currency}`;
          const cur = holdingsMap.get(hk) ?? {
            account: p.account, row: p.row, ccy: p.currency,
            qty: 0, costNative: 0, costCcy: p.costCcy ?? p.currency, costCny: 0
          };
          cur.qty += p.units;
          cur.costNative = r2(cur.costNative + (p.costUnit !== undefined ? p.units * p.costUnit : p.units));
          cur.costCny = r2(cur.costCny + p.costCny);
          holdingsMap.set(hk, cur);
        }
      } else if (root === "Liabilities") {
        rowCost[p.row] = r2((rowCost[p.row] ?? 0) - p.costCny);
        accountCashCny.set(p.account, r2((accountCashCny.get(p.account) ?? 0) - p.costCny));
      } else if (root === "Equity") {
        rowCost[p.row] = r2((rowCost[p.row] ?? 0) - p.costCny);
      } else if (root === "Income" || root === "Expenses") {
        retainedNi = r2(retainedNi - p.costCny);
      }
    }
  }

  let cashMtmDelta = 0;
  let equityMtmDelta = 0;
  const holdings: HoldingSummary[] = [];

  for (const h of holdingsMap.values()) {
    if (Math.abs(h.qty) < 0.0001) continue;
    const px = compiled.priceLookup.toCny(h.ccy, asOfDate);
    const fmvCny = r2(h.qty * px.priceCny);
    const unreal = r2(fmvCny - h.costCny);
    if (h.row === "A_CASH") cashMtmDelta = r2(cashMtmDelta + unreal);
    else equityMtmDelta = r2(equityMtmDelta + unreal);

    holdings.push({
      account: h.account,
      name: compiled.accounts[h.account]?.name ?? h.account,
      commodity: h.ccy,
      qty: Math.round(h.qty * 10000) / 10000,
      costNative: h.costNative,
      costCcy: h.costCcy,
      priceNative: px.priceNative,
      fxToCny: px.fxToCny,
      costCny: h.costCny,
      fairValueCny: fmvCny,
      unrealizedCny: unreal,
      roi: h.costCny > 0 ? unreal / h.costCny : 0
    });
  }

  const A_CASH_COST = rowCost.A_CASH;
  const A_CASH = r2(rowCost.A_CASH + cashMtmDelta);
  const A_MMF = rowCost.A_MMF;
  const A_SHORT_INV = rowCost.A_SHORT_INV;
  const A_RECV = rowCost.A_RECV;
  const A_EQUITY_COST = rowCost.A_EQUITY;
  const A_EQUITY_FV = equityMtmDelta;
  const EQUITY_INV_FMV = r2(A_EQUITY_COST + A_EQUITY_FV);
  const A_INSURANCE = rowCost.A_INSURANCE;
  const A_RETIRE = rowCost.A_RETIRE;
  const A_FIXED = rowCost.A_FIXED;
  const A_ACCUM_DEP = rowCost.A_ACCUM_DEP;

  const CASH_TOTAL = r2(A_CASH + A_MMF);
  const CURR_ASSETS = r2(CASH_TOTAL + A_SHORT_INV + A_RECV);
  const FIXED_NET = r2(A_FIXED - A_ACCUM_DEP);
  const NONCURR_ASSETS = r2(EQUITY_INV_FMV + A_INSURANCE + A_RETIRE + FIXED_NET);
  const TOTAL_ASSETS = r2(CURR_ASSETS + NONCURR_ASSETS);

  const L_CC = rowCost.L_CC;
  const L_PAYABLE = rowCost.L_PAYABLE;
  const L_SHORT_DEBT = rowCost.L_SHORT_DEBT;
  const L_MORTGAGE = rowCost.L_MORTGAGE;

  const addYear = (iso: string, delta: number) => `${Number(iso.slice(0, 4)) + delta}${iso.slice(4)}`;
  const nextEnd = addYear(asOfDate, 1);
  const prevStart = addYear(asOfDate, -1);
  let next12Prin = 0, trail12Prin = 0;
  for (const tx of compiled.txs) {
    for (const p of tx.postings) {
      if (p.row !== "L_MORTGAGE" || p.costCny <= 0) continue;
      if (tx.date > asOfDate && tx.date <= nextEnd) next12Prin = r2(next12Prin + p.costCny);
      if (tx.date > prevStart && tx.date <= asOfDate) trail12Prin = r2(trail12Prin + p.costCny);
    }
  }
  const L_MORT_CURR = L_MORTGAGE > 0 ? r2(Math.min(L_MORTGAGE, next12Prin > 0 ? next12Prin : trail12Prin)) : 0;
  const L_MORT_NONCURR = r2(L_MORTGAGE - L_MORT_CURR);

  const CURR_LIAB = r2(L_CC + L_PAYABLE + L_SHORT_DEBT + L_MORT_CURR);
  const TOTAL_LIAB = r2(CURR_LIAB + L_MORT_NONCURR);

  const E_OPENING = r2(rowCost.E_OPENING + rowCost.E_ADJ);
  const E_RETAINED = retainedNi;
  const E_OCI_UNREAL = r2(cashMtmDelta + equityMtmDelta + rowCost.E_OCI_MANUAL - cumFxOci);
  const TOTAL_EQUITY = r2(E_OPENING + E_RETAINED + E_OCI_UNREAL);
  const CHECK_DIFF = r2(TOTAL_ASSETS - (TOTAL_LIAB + TOTAL_EQUITY));

  const fixedItems = Object.entries(compiled.accounts)
    .filter(([, a]) => a.row === "A_FIXED" || a.row === "A_ACCUM_DEP")
    .map(([acc, a]) => ({ account: acc, name: a.name, row: a.row, balance: r2(accountCashCny.get(acc) ?? 0) }));

  // Complete non-zero CNY sub-account breakdown for Note disclosures
  const detailAccounts = Object.entries(compiled.accounts)
    .filter(([, a]) => a.root === "Assets" || a.root === "Liabilities")
    .map(([acc, a]) => {
      const bal = r2(accountCashCny.get(acc) ?? 0);
      return { account: acc, name: a.name, root: a.root, row: a.row, balance: bal };
    })
    .filter((x) => Math.abs(x.balance) >= 0.005);

  return {
    asOfDate,
    A_CASH, A_CASH_COST, A_MMF, CASH_TOTAL,
    A_SHORT_INV, A_RECV, CURR_ASSETS,
    A_EQUITY_COST, A_EQUITY_FV, EQUITY_INV_FMV,
    A_INSURANCE, A_RETIRE, A_FIXED, A_ACCUM_DEP, FIXED_NET, NONCURR_ASSETS,
    TOTAL_ASSETS,
    L_CC, L_PAYABLE, L_SHORT_DEBT, L_MORT_CURR, CURR_LIAB, L_MORT_NONCURR, L_MORTGAGE, TOTAL_LIAB,
    E_OPENING, E_RETAINED, E_OCI_UNREAL, TOTAL_EQUITY,
    CHECK_DIFF,
    cashMtmDelta,
    holdings,
    fixedItems,
    detailAccounts,
    accountBalances: Object.fromEntries(accountCashCny.entries())
  };
}

function incomeForPeriod(compiled: CompiledLedger, prevDate: string, startDate: string, endDate: string) {
  const row: Record<string, number> = {
    R_SALARY: 0, R_BONUS: 0, R_SIDE: 0, R_DIVIDEND: 0, R_REALIZED: 0,
    X_HOUSING: 0, X_FOOD: 0, X_TRANSPORT: 0, X_HEALTH: 0,
    X_GROWTH: 0, X_LIFESTYLE: 0, X_TRAVEL: 0, X_DEP: 0,
    X_INTEREST: 0, X_TAX: 0
  };
  for (const tx of compiled.txs) {
    if (tx.date < startDate || tx.date > endDate) continue;
    for (const p of tx.postings) {
      const root = p.account.split(":")[0];
      if (root === "Income") row[p.row] = r2((row[p.row] ?? 0) - p.costCny);
      else if (root === "Expenses") row[p.row] = r2((row[p.row] ?? 0) + p.costCny);
    }
  }
  const b0 = balanceSheetAsOf(compiled, prevDate);
  const b1 = balanceSheetAsOf(compiled, endDate);
  const OCI_MTM = r2(b1.E_OCI_UNREAL - b0.E_OCI_UNREAL);

  const totalOpRev = r2(row.R_SALARY + row.R_BONUS + row.R_SIDE);
  const totalEssential = r2(row.X_HOUSING + row.X_FOOD + row.X_TRANSPORT + row.X_HEALTH);
  const grossMargin = r2(totalOpRev - totalEssential);
  const totalDiscret = r2(row.X_GROWTH + row.X_LIFESTYLE + row.X_TRAVEL + row.X_DEP);
  const operatingInc = r2(grossMargin - totalDiscret);
  const finRev = r2(row.R_DIVIDEND + row.R_REALIZED);
  const otherIncNet = r2(finRev - row.X_INTEREST);
  const preTaxInc = r2(operatingInc + otherIncNet);
  const netIncome = r2(preTaxInc - row.X_TAX);
  const totalGrossIn = r2(totalOpRev + finRev);
  const totalOutflow = r2(totalEssential + totalDiscret + row.X_INTEREST + row.X_TAX);
  const compIncome = r2(netIncome + OCI_MTM);
  const disposable = r2(totalGrossIn - row.X_TAX);

  return {
    ...row,
    OCI_MTM, totalOpRev, totalEssential, grossMargin, totalDiscret, operatingInc,
    finRev, otherIncNet, preTaxInc, netIncome, totalGrossIn, totalOutflow, compIncome,
    savingsRate: disposable > 0 ? netIncome / disposable : null,
    grossMarginRate: totalOpRev > 0 ? grossMargin / totalOpRev : null,
    operatingMarginRate: totalOpRev > 0 ? operatingInc / totalOpRev : null,
    netMarginRate: totalOpRev > 0 ? netIncome / totalOpRev : null
  };
}

function cashFlowForPeriod(compiled: CompiledLedger, prevDate: string, startDate: string, endDate: string) {
  const b0 = balanceSheetAsOf(compiled, prevDate);
  const b1 = balanceSheetAsOf(compiled, endDate);
  const inc = incomeForPeriod(compiled, prevDate, startDate, endDate);

  let eqBuy = 0, eqSellProceeds = 0, mortBorrowed = 0, mortRepaid = 0;
  let manualOciEq = 0, manualOciIns = 0, manualOciOther = 0;
  let periodFxOci = 0;

  for (const tx of compiled.txs) {
    if (tx.date < startDate || tx.date > endDate) continue;
    periodFxOci = r2(periodFxOci + tx.fxOciCny);
    if (tx.isManualOci) {
      for (const p of tx.postings) {
        if (p.row === "A_EQUITY") manualOciEq = r2(manualOciEq + p.costCny);
        else if (p.row === "A_INSURANCE") manualOciIns = r2(manualOciIns + p.costCny);
        else if (p.row !== "E_OCI_MANUAL") manualOciOther = r2(manualOciOther + p.costCny);
      }
      continue;
    }
    let eqCostDelta = 0, gainDelta = 0;
    for (const p of tx.postings) {
      if (p.row === "A_EQUITY") eqCostDelta = r2(eqCostDelta + p.costCny);
      if (p.row === "R_REALIZED") gainDelta = r2(gainDelta - p.costCny);
      if (p.row === "L_MORTGAGE") {
        if (p.costCny > 0) mortRepaid = r2(mortRepaid + p.costCny);
        else mortBorrowed = r2(mortBorrowed - p.costCny);
      }
    }
    if (eqCostDelta > 0) eqBuy = r2(eqBuy + eqCostDelta);
    if (eqCostDelta < 0) eqSellProceeds = r2(eqSellProceeds + (-eqCostDelta) + gainDelta);
  }

  const dAccumDep = r2(b1.A_ACCUM_DEP - b0.A_ACCUM_DEP);
  const dRecv = r2(b1.A_RECV - b0.A_RECV);
  const dCC = r2(b1.L_CC - b0.L_CC);
  const dPay = r2(b1.L_PAYABLE - b0.L_PAYABLE);
  const cfo = r2(inc.netIncome + dAccumDep - inc.R_REALIZED - dRecv + dCC + dPay);

  const dShortInv = r2(b1.A_SHORT_INV - b0.A_SHORT_INV);
  const dInsuranceCash = r2((b1.A_INSURANCE - b0.A_INSURANCE) - manualOciIns);
  const dRetire = r2(b1.A_RETIRE - b0.A_RETIRE);
  const dFixed = r2(b1.A_FIXED - b0.A_FIXED);
  const eqNetExact = r2(-((b1.A_EQUITY_COST - b0.A_EQUITY_COST) - manualOciEq) + inc.R_REALIZED);
  const eqOther = r2(eqNetExact - (eqSellProceeds - eqBuy));
  const cfi = r2(-dShortInv - eqBuy + eqSellProceeds + eqOther - dInsuranceCash - dRetire - dFixed - manualOciOther);

  const dShortDebt = r2(b1.L_SHORT_DEBT - b0.L_SHORT_DEBT);
  const dOpen = r2(b1.E_OPENING - b0.E_OPENING);
  const cff = r2(mortBorrowed - mortRepaid + dShortDebt + dOpen);
  const fxEffect = r2((b1.cashMtmDelta - b0.cashMtmDelta) - periodFxOci);

  const netChange = r2(cfo + cfi + cff + fxEffect);
  const begCash = b0.CASH_TOTAL;
  const endCashCalc = r2(begCash + netChange);
  const endCashBS = b1.CASH_TOTAL;
  const diff = r2(endCashCalc - endCashBS);

  return {
    begCash, netIncome: inc.netIncome, dAccumDep, negRealized: r2(-inc.R_REALIZED),
    negRecv: r2(-dRecv), dCC, dPay, cfo,
    negShortInv: r2(-dShortInv), negEqBuy: r2(-eqBuy), eqSellProceeds,
    negInsurance: r2(-dInsuranceCash), negRetire: r2(-dRetire), negFixed: r2(-dFixed), cfi,
    mortBorrowed, negMortRepaid: r2(-mortRepaid), dShortDebt, cff,
    fxEffect, netChange, endCashCalc, endCashBS, diff,
    fcf: r2(cfo - dFixed)
  };
}

export async function buildFullReport(book: BookKey = "real", periodKey?: string) {
  const c = await compileLedger(book);
  const periodsState = loadPeriodsState(book);
  const openTx = c.txs.find((t) => t.isOpening) ?? c.txs[0];
  const openingDate = openTx?.date ?? "2026-12-07";
  const lastTxDate = c.txs[c.txs.length - 1]?.date ?? openingDate;
  const nonOpenTxs = c.txs.filter((t) => !t.isOpening);
  const maxYear = Math.max(Number(openingDate.slice(0, 4)), Number(lastTxDate.slice(0, 4)));

  // Determine active fiscal years (after opening snapshot if opening is Dec 31, otherwise including opening year)
  const isYearEndOpen = openingDate.endsWith("-12-31");
  const startFiscalYear = isYearEndOpen ? Number(openingDate.slice(0, 4)) + 1 : Number(openingDate.slice(0, 4));
  const years: number[] = [];
  for (let y = maxYear; y >= startFiscalYear && years.length < 3; y--) years.push(y);
  if (years.length === 0) years.push(maxYear);

  const periodOptions = buildPeriodOptions(openingDate, lastTxDate, years, isYearEndOpen, periodsState);
  const activePeriodOpt = (periodKey ? periodOptions.find((o) => o.key === periodKey) : null) ?? periodOptions[0];

  const annualFlows = years.map((y) => {
    const prevDate = (!isYearEndOpen && y === Number(openingDate.slice(0, 4)))
      ? openingDate
      : `${y - 1}-12-31`;
    const startDate = (!isYearEndOpen && y === Number(openingDate.slice(0, 4)))
      ? addDays(openingDate, 1)
      : `${y}-01-01`;
    const endDate = `${y}-12-31`;
    const b0 = balanceSheetAsOf(c, prevDate);
    const b1 = balanceSheetAsOf(c, endDate);
    const inc = incomeForPeriod(c, prevDate, startDate, endDate);
    const cf = cashFlowForPeriod(c, prevDate, startDate, endDate);
    const eqDiff = r2(b1.TOTAL_EQUITY - (b0.TOTAL_EQUITY + inc.netIncome + inc.OCI_MTM));
    const title = (!isYearEndOpen && y === Number(openingDate.slice(0, 4)))
      ? `FY${y} (${startDate.slice(5)}~)`
      : `FY${y}`;
    return { year: y, title, prevDate, startDate, endDate, b0, b1, inc, cf, eqDiff };
  });

  // Balance Sheet columns (strictly up to 2 snapshots per SEC 10-K)
  const latestEndDate = `${years[0]}-12-31`;
  const bsLatest = balanceSheetAsOf(c, latestEndDate);
  const bsCols = years.length >= 2
    ? [
        { title: `${years[0]}-12-31`, d: bsLatest },
        { title: `${years[1]}-12-31`, d: balanceSheetAsOf(c, `${years[1]}-12-31`) }
      ]
    : (nonOpenTxs.length > 0
        ? [
            { title: lastTxDate > openingDate ? lastTxDate : latestEndDate, d: bsLatest },
            { title: `${openingDate} 期初`, d: balanceSheetAsOf(c, openingDate) }
          ]
        : [{ title: `${openingDate} 期初`, d: bsLatest }]);

  // Quarterly columns (Q of lastTxDate, YoY if prior year exists)
  const qMonth = Number(lastTxDate.slice(5, 7)) || 12;
  const qNum = Math.ceil(qMonth / 3);
  const qBounds = [
    ["01-01", "03-31", "prev-12-31"],
    ["04-01", "06-30", "03-31"],
    ["07-01", "09-30", "06-30"],
    ["10-01", "12-31", "09-30"]
  ][qNum - 1];

  const makeQ = (y: number) => {
    let prev = qBounds[2] === "prev-12-31" ? `${y - 1}-12-31` : `${y}-${qBounds[2]}`;
    let start = `${y}-${qBounds[0]}`;
    const end = `${y}-${qBounds[1]}`;
    if (prev < openingDate && end >= openingDate) {
      prev = openingDate;
      start = addDays(openingDate, 1);
    }
    const b0 = balanceSheetAsOf(c, prev);
    const b1 = balanceSheetAsOf(c, end);
    const inc = incomeForPeriod(c, prev, start, end);
    const cf = cashFlowForPeriod(c, prev, start, end);
    const eqDiff = r2(b1.TOTAL_EQUITY - (b0.TOTAL_EQUITY + inc.netIncome + inc.OCI_MTM));
    return { title: `Q${qNum} ${y}`, b0, b1, inc, cf, eqDiff };
  };

  const quarterFlows = years.length >= 2 ? [makeQ(years[0]), makeQ(years[0] - 1)] : [makeQ(years[0])];

  const allDiffs = [
    ...annualFlows.flatMap((x) => [x.b0.CHECK_DIFF, x.b1.CHECK_DIFF, x.cf.diff, x.eqDiff]),
    ...quarterFlows.flatMap((x) => [x.b0.CHECK_DIFF, x.b1.CHECK_DIFF, x.cf.diff, x.eqDiff]),
    ...bsCols.map((x) => x.d.CHECK_DIFF)
  ];
  const maxDiff = r2(Math.max(0, ...allDiffs.map(Math.abs)));

  const latestPrices: Record<string, { date: string; quote: string; price: number }> = {};
  for (const p of c.prices) {
    const prev = latestPrices[p.base];
    if (!prev || p.date >= prev.date) latestPrices[p.base] = { date: p.date, quote: p.quote, price: p.price };
  }

  let offBalanceNotes: Array<{ id: string; category: string; item: string; amount: string; term: string; note: string }> = [];
  const np = getNotesPath(book);
  if (fs.existsSync(np)) {
    try { offBalanceNotes = JSON.parse(fs.readFileSync(np, "utf8")); } catch {}
  }

  // Feature flags so tables stay clean & hide empty optional rows (e.g. mortgage = 0 for renters)
  const anyBs = bsCols.map((x) => x.d);
  const features = {
    hasInsurance: anyBs.some((b) => Math.abs(b.A_INSURANCE) > 0.005),
    hasShortInv: anyBs.some((b) => Math.abs(b.A_SHORT_INV) > 0.005),
    hasFixed: anyBs.some((b) => Math.abs(b.A_FIXED) > 0.005 || Math.abs(b.A_ACCUM_DEP) > 0.005),
    hasShortDebt: anyBs.some((b) => Math.abs(b.L_SHORT_DEBT) > 0.005),
    hasMortgage: anyBs.some((b) => Math.abs(b.L_MORTGAGE) > 0.005),
    hasHoldings: bsLatest.holdings.length > 0
  };

  const selB0 = balanceSheetAsOf(c, activePeriodOpt.prevDate);
  const selB1 = balanceSheetAsOf(c, activePeriodOpt.endDate);
  const selInc = incomeForPeriod(c, activePeriodOpt.prevDate, activePeriodOpt.startDate, activePeriodOpt.endDate);
  const selCf = cashFlowForPeriod(c, activePeriodOpt.prevDate, activePeriodOpt.startDate, activePeriodOpt.endDate);
  const selEqDiff = r2(selB1.TOTAL_EQUITY - (selB0.TOTAL_EQUITY + selInc.netIncome + selInc.OCI_MTM));
  const selectedPeriodFlow = {
    key: activePeriodOpt.key,
    title: activePeriodOpt.label,
    prevDate: activePeriodOpt.prevDate,
    startDate: activePeriodOpt.startDate,
    endDate: activePeriodOpt.endDate,
    locked: activePeriodOpt.locked,
    b0: selB0,
    b1: selB1,
    inc: selInc,
    cf: selCf,
    eqDiff: selEqDiff
  };

  return {
    book,
    hasDemo: hasDemoBook(),
    openingDate,
    lastTxDate,
    isFreshStart: nonOpenTxs.length === 0,
    engine: `rustledger ${c.version}`,
    txCount: c.txs.length,
    validation: c.validation,
    maxDiff: r2(Math.max(maxDiff, Math.abs(selB0.CHECK_DIFF), Math.abs(selB1.CHECK_DIFF), Math.abs(selCf.diff), Math.abs(selEqDiff))),
    features,
    accounts: c.accounts,
    latestPrices,
    fileNames: Object.keys(c.files).sort(),
    balanceAssertions: c.balances.slice(-16),
    offBalanceNotes,
    periodsState,
    periodOptions,
    activePeriodKey: activePeriodOpt.key,
    selectedPeriodFlow,
    years,
    bsLatest,
    bsCols,
    annualFlows,
    quarterFlows,
    qLabel: `Q${qNum}`
  };
}

export async function drillByRows(rows: string[], book: BookKey = "real") {
  const c = await compileLedger(book);
  const rowSet = new Set(rows);
  const hits: Array<{ date: string; payee: string; narration: string; net: number; counter: string }> = [];
  const drRows: Array<{ date: string; memo: string; account: string; amt: number }> = [];
  const crRows: Array<{ date: string; memo: string; account: string; amt: number }> = [];
  let drSum = 0, crSum = 0;

  for (const tx of c.txs) {
    let matched = false;
    let net = 0;
    const memo = tx.payee && tx.narration ? `${tx.payee} · ${tx.narration}` : (tx.narration || tx.payee);
    for (const p of tx.postings) {
      if (rowSet.has(p.row)) {
        matched = true;
        const normal = c.accounts[p.account]?.normal ?? (p.account.startsWith("Assets") || p.account.startsWith("Expenses") ? "D" : "C");
        net = r2(net + (normal === "D" ? p.costCny : -p.costCny));
        const accLabel = c.accounts[p.account]?.name ?? p.account;
        if (p.costCny > 0) {
          drRows.push({ date: tx.date, memo: `${memo} (${accLabel})`, account: accLabel, amt: p.costCny });
          drSum = r2(drSum + p.costCny);
        } else if (p.costCny < 0) {
          crRows.push({ date: tx.date, memo: `${memo} (${accLabel})`, account: accLabel, amt: -p.costCny });
          crSum = r2(crSum - p.costCny);
        }
      }
    }
    if (matched) {
      const counter = tx.postings
        .filter((p) => !rowSet.has(p.row))
        .map((p) => c.accounts[p.account]?.name ?? p.account)
        .slice(0, 2)
        .join(" / ");
      hits.push({ date: tx.date, payee: tx.payee, narration: tx.narration, net, counter });
    }
  }

  return {
    count: hits.length,
    drSum, crSum,
    drRows: drRows.reverse().slice(0, 80),
    crRows: crRows.reverse().slice(0, 80),
    hits: hits.reverse().slice(0, 120)
  };
}

export async function runBql(bql: string, book: BookKey = "real") {
  const wasm = await getWasm();
  return wasm.queryMultiFile(loadLedgerFiles(book), "main.beancount", bql);
}

export async function appendToLedgerFile(
  relFile: string,
  snippet: string,
  book: BookKey = "real",
  opts: { allowBalanceErrors?: boolean } = {}
): Promise<{ ok: boolean; file: string; errors: Array<{ message: string; line?: number; file?: string }> }> {
  const normalized = relFile.replace(/\\/g, "/");
  if (normalized.includes("..") || !normalized.endsWith(".beancount")) {
    return { ok: false, file: normalized, errors: [{ message: "非法目标文件路径" }] };
  }

  return withBookLock(book, async () => {
    const wasm = await getWasm();
    const ledgerDir = getLedgerDir(book);
    const files = loadLedgerFiles(book);
    const existing = files[normalized] ?? `; ${normalized}\n`;
    const nextContent = existing.trimEnd() + "\n\n" + snippet.trim() + "\n";
    files[normalized] = nextContent;

    let mainChanged = false;
    let nextMain = files["main.beancount"] ?? "";
    const incLine = `include "${normalized}"`;
    if (normalized !== "main.beancount" && !nextMain.includes(incLine)) {
      nextMain = nextMain.trimEnd() + `\n${incLine}\n`;
      files["main.beancount"] = nextMain;
      mainChanged = true;
    }

    const v = wasm.validateMultiFile(files, "main.beancount");
    const blocking = opts.allowBalanceErrors
      ? v.errors.filter((e) => !/balance/i.test(e.message))
      : v.errors;

    if (blocking.length > 0) return { ok: false, file: normalized, errors: blocking };

    const fullPath = path.join(ledgerDir, normalized);
    fs.mkdirSync(path.dirname(fullPath), { recursive: true });
    fs.writeFileSync(fullPath, nextContent, "utf8");
    if (mainChanged) fs.writeFileSync(path.join(ledgerDir, "main.beancount"), nextMain, "utf8");
    return { ok: true, file: normalized, errors: v.errors };
  });
}

export function monthFileForDate(date: string): string {
  const m = date.match(/^(\d{4})-(\d{2})-\d{2}$/);
  if (!m) return "2026/2026-12.beancount";
  return `${m[1]}/${m[1]}-${m[2]}.beancount`;
}

export function mobileMonthFileForDate(date: string): string {
  const m = date.match(/^(\d{4})-(\d{2})-\d{2}$/);
  if (!m) return "2026/2026-12-mobile.beancount";
  return `${m[1]}/${m[1]}-${m[2]}-mobile.beancount`;
}

export interface MobileSyncEntry extends StructuredTxInput {
  clientId: string;
}

export interface MobileStatementRow {
  labelStd: string;
  labelPlain: string;
  value: number | null;
  kind: "group" | "item" | "subtotal" | "total" | "pct";
}

export interface MobileDiagramDto {
  periodLabel: string;
  bsDate: string;
  begEquity: number;
  ociMtm: number;
  opRev: number;
  finRev: number;
  totalOutflow: number;
  netIncome: number;
  compIncome: number;
  begCash: number;
  endCash: number;
  nonCashDelta: number;
  endEquity: number;
  totalAssets: number;
  totalLiab: number;
  cfo: number;
  cfi: number;
  cff: number;
  fcf: number;
}

export interface MobileSnapshot {
  book: BookKey;
  serverTime: string;
  openingDate: string;
  asOfDate: string;
  isFreshStart: boolean;
  txCount: number;
  valid: boolean;
  maxDiff: number;
  closedThrough: string | null;
  activePeriodKey: string;
  activePeriodLabel: string;
  periods: PeriodOption[];
  diagram: MobileDiagramDto;
  statements: {
    IS: MobileStatementRow[];
    CI: MobileStatementRow[];
    BS: MobileStatementRow[];
    NW: MobileStatementRow[];
    CF: MobileStatementRow[];
  };
  kpis: {
    totalAssets: number;
    currAssets: number;
    nonCurrAssets: number;
    cashTotal: number;
    cashLiquid: number;
    cashEquiv: number;
    shortTermInv: number;
    quasiLiquidCash: number;
    freelyDeployableAssets: number;
    receivables: number;
    equityFmv: number;
    insurance: number;
    retirement: number;
    totalLiab: number;
    currLiab: number;
    nonCurrLiab: number;
    totalEquity: number;
    liquidNetFinancial: number;
    debtRatio: number;
    liquidDebtRatio: number;
    currentRatio: number | null;
    quickCashRatio: number | null;
    periodDays: number;
    mtdIncome: number;
    mtdExpense: number;
    mtdNetIncome: number;
    ytdIncome: number;
    ytdExpense: number;
    ytdNetIncome: number;
    ytdOci: number;
    ytdFcf: number;
  };
  accounts: Array<{
    account: string;
    name: string;
    root: AccountInfo["root"];
    row: string;
    balance: number;
  }>;
  recentTxs: Array<{
    id: string;
    clientId?: string;
    date: string;
    payee: string;
    narration: string;
    amount: number;
    direction: "expense" | "income" | "transfer" | "oci" | "opening";
    txType: string;
    locked: boolean;
    editable: boolean;
    deletable: boolean;
    primaryAccount: string;
    primaryName: string;
    counterAccount: string;
    counterName: string;
    postings: Array<{
      account: string;
      name: string;
      amount: number;
      side: "DR" | "CR";
      currency: string;
    }>;
  }>;
}

export async function buildMobileSnapshot(book: BookKey = "real", periodKey?: string): Promise<MobileSnapshot> {
  const report = await buildFullReport(book, periodKey);
  const compiled = await compileLedger(book);
  const closedThrough = report.periodsState.closedThrough;
  const selFlow = report.selectedPeriodFlow;
  const bs = selFlow.b1;

  // Current month (based on active period end or today)
  const todayIso = new Date().toISOString().slice(0, 10);
  const refDate = selFlow.endDate <= todayIso ? selFlow.endDate : (report.lastTxDate >= todayIso ? report.lastTxDate : todayIso);
  const curMonth = refDate.slice(0, 7);
  let mtdIncome = 0;
  let mtdExpense = 0;
  for (const tx of compiled.txs) {
    if (!tx.date.startsWith(curMonth) || tx.isOpening) continue;
    for (const p of tx.postings) {
      if (p.account.startsWith("Income:")) mtdIncome = r2(mtdIncome - p.costCny);
      else if (p.account.startsWith("Expenses:")) mtdExpense = r2(mtdExpense + p.costCny);
    }
  }

  const accounts = Object.values(compiled.accounts).map((a) => ({
    account: a.account,
    name: a.name,
    root: a.root,
    row: a.row,
    balance: r2(bs.accountBalances[a.account] ?? 0)
  }));

  const recentTxs = compiled.txs
    .slice()
    .reverse()
    .slice(0, 150)
    .map((tx) => {
      let direction: "expense" | "income" | "transfer" | "oci" | "opening" = "transfer";
      if (tx.isOpening) direction = "opening";
      else if (tx.isManualOci) direction = "oci";
      else if (tx.postings.some((p) => p.account.startsWith("Expenses:"))) direction = "expense";
      else if (tx.postings.some((p) => p.account.startsWith("Income:"))) direction = "income";

      const expPost = tx.postings.find((p) => p.account.startsWith("Expenses:"));
      const incPost = tx.postings.find((p) => p.account.startsWith("Income:"));
      const posPost = tx.postings.find((p) => p.costCny > 0) ?? tx.postings[0];
      const negPost = tx.postings.find((p) => p.costCny < 0) ?? tx.postings[tx.postings.length - 1];

      let primary = posPost;
      let counter = negPost;
      let amount = r2(tx.postings.filter((p) => p.costCny > 0).reduce((s, p) => s + p.costCny, 0));

      if (direction === "expense" && expPost) {
        primary = expPost;
        counter = negPost;
        amount = r2(Math.abs(expPost.costCny));
      } else if (direction === "income" && incPost) {
        primary = incPost;
        counter = posPost;
        amount = r2(Math.abs(incPost.costCny));
      } else if (direction === "oci") {
        const assetPost = tx.postings.find((p) => p.account.startsWith("Assets:")) ?? posPost;
        primary = assetPost;
        counter = tx.postings.find((p) => p.account.startsWith("Equity:")) ?? negPost;
        amount = r2(assetPost?.costCny ?? 0);
      }

      const pAcc = primary?.account ?? "";
      const cAcc = counter?.account ?? "";
      const postings = tx.postings
        .filter((p) => Math.abs(p.costCny) > 0.0001 || Math.abs(p.units) > 0.0001)
        .map((p) => ({
          account: p.account,
          name: compiled.accounts[p.account]?.name ?? p.account,
          amount: r2(Math.abs(p.costCny)),
          side: (p.costCny >= 0 ? "DR" : "CR") as "DR" | "CR",
          currency: p.currency
        }));

      const txType = inferStructuredTxType(tx);
      const locked = Boolean(closedThrough && tx.date <= closedThrough);
      const deletable = !tx.isOpening && !locked;
      const editable = deletable && postings.length === 2 && postings.every((p) => p.currency === "CNY");

      return {
        id: tx.id,
        clientId: tx.clientId,
        date: tx.date,
        payee: tx.payee,
        narration: tx.narration,
        amount,
        direction,
        txType,
        locked,
        editable,
        deletable,
        primaryAccount: pAcc,
        primaryName: compiled.accounts[pAcc]?.name ?? pAcc,
        counterAccount: cAcc,
        counterName: compiled.accounts[cAcc]?.name ?? cAcc,
        postings
      };
    });

  const quasiLiquidCash = r2(bs.CASH_TOTAL + bs.A_SHORT_INV);
  const freelyDeployableAssets = r2(quasiLiquidCash + bs.EQUITY_INV_FMV);
  // Strict risk-free net quasi-liquid cash: excludes volatile equity holdings and illiquid deposit/reimbursement receivables
  const liquidNetFinancial = r2(quasiLiquidCash - bs.CURR_LIAB);
  const debtRatio = bs.TOTAL_ASSETS > 0 ? Math.round((bs.TOTAL_LIAB / bs.TOTAL_ASSETS) * 10000) / 10000 : 0;
  const liquidDebtRatio = freelyDeployableAssets > 0
    ? Math.round((bs.TOTAL_LIAB / freelyDeployableAssets) * 10000) / 10000
    : (bs.TOTAL_LIAB > 0 ? 1 : 0);
  const currentRatio = bs.CURR_LIAB > 0 ? r2(bs.CURR_ASSETS / bs.CURR_LIAB) : null;
  const quickCashRatio = bs.CURR_LIAB > 0 ? r2(quasiLiquidCash / bs.CURR_LIAB) : null;
  const periodDays = Math.max(
    1,
    Math.round((Date.parse(selFlow.endDate + "T00:00:00Z") - Date.parse(selFlow.startDate + "T00:00:00Z")) / 86_400_000) + 1
  );

  const inc = selFlow.inc;
  const cf = selFlow.cf;
  const b0 = selFlow.b0;
  const b1 = selFlow.b1;
  const feat = report.features;

  const diagram: MobileDiagramDto = {
    periodLabel: selFlow.title,
    bsDate: b1.asOfDate,
    begEquity: b0.TOTAL_EQUITY,
    ociMtm: inc.OCI_MTM,
    opRev: inc.totalOpRev,
    finRev: inc.finRev,
    totalOutflow: inc.totalOutflow,
    netIncome: inc.netIncome,
    compIncome: inc.compIncome,
    begCash: cf.begCash,
    endCash: b1.CASH_TOTAL,
    nonCashDelta: r2(cf.cfi + cf.cff),
    endEquity: b1.TOTAL_EQUITY,
    totalAssets: b1.TOTAL_ASSETS,
    totalLiab: b1.TOTAL_LIAB,
    cfo: cf.cfo,
    cfi: cf.cfi,
    cff: cf.cff,
    fcf: cf.fcf
  };

  const rowG = (std: string, plain: string): MobileStatementRow => ({ labelStd: std, labelPlain: plain, value: null, kind: "group" });
  const rowI = (std: string, plain: string, value: number): MobileStatementRow => ({ labelStd: std, labelPlain: plain, value, kind: "item" });
  const rowS = (std: string, plain: string, value: number): MobileStatementRow => ({ labelStd: std, labelPlain: plain, value, kind: "subtotal" });
  const rowT = (std: string, plain: string, value: number): MobileStatementRow => ({ labelStd: std, labelPlain: plain, value, kind: "total" });
  const rowP = (std: string, plain: string, value: number | null): MobileStatementRow => ({ labelStd: std, labelPlain: plain, value, kind: "pct" });

  const statements = {
    IS: [
      rowG("营业收入", "工作收入"),
      rowI("主营薪酬收入", "工资", inc?.R_SALARY ?? 0),
      rowI("绩效及奖金收入", "年终奖与绩效", inc?.R_BONUS ?? 0),
      rowI("其他业务收入", "副业与其他收入", inc?.R_SIDE ?? 0),
      rowS("营业收入合计", "工作收入合计", inc?.totalOpRev ?? 0),
      rowG("营业成本", "刚性生活费"),
      rowI("居住及公用事业成本", "房租水电与话费", inc?.X_HOUSING ?? 0),
      rowI("基础补给成本", "吃饭买菜与外卖", inc?.X_FOOD ?? 0),
      rowI("通勤及物流成本", "交通与通勤", inc?.X_TRANSPORT ?? 0),
      rowI("健康及保障成本", "医疗与消费险", inc?.X_HEALTH ?? 0),
      rowS("毛利润", "扣完刚需还剩", inc?.grossMargin ?? 0),
      rowG("营业费用", "弹性与成长消费"),
      rowI("研发费用", "学习与 AI/软件订阅", inc?.X_GROWTH ?? 0),
      rowI("一般及管理费用", "购物社交与娱乐", inc?.X_LIFESTYLE ?? 0),
      rowI("差旅费用", "旅行与度假", inc?.X_TRAVEL ?? 0),
      ...(feat.hasFixed ? [rowI("折旧与摊销", "设备折旧", inc?.X_DEP ?? 0)] : []),
      rowS("营业利润", "日常收支结余", inc?.operatingInc ?? 0),
      rowG("其他收支与税费", "理财收益与税息"),
      rowI("利息及股息收入", "理财利息与分红", inc?.R_DIVIDEND ?? 0),
      rowI("投资处置净收益", "卖出落袋盈亏", inc?.R_REALIZED ?? 0),
      rowI("利息费用", "贷款与分期利息", -(inc?.X_INTEREST ?? 0)),
      rowI("所得税费用", "个税与补税", -(inc?.X_TAX ?? 0)),
      rowT("净利润", "本期净攒下", inc?.netIncome ?? 0),
      rowP("净利率 / 储蓄率", "攒钱比例", inc?.savingsRate ?? null)
    ],
    CI: [
      rowG("综合收益构成", "总变富拆解"),
      rowI("净利润", "纯储蓄结余", inc?.netIncome ?? 0),
      rowI("其他综合收益 (OCI)", "股票/保单未卖出浮盈亏", inc?.OCI_MTM ?? 0),
      rowT("综合收益总额", "本期总变富", inc?.compIncome ?? 0)
    ],
    BS: [
      rowG("流动资产", "随时可动用的钱"),
      rowI("银行存款及活期现金", "活期银行卡与零钱", bs.A_CASH),
      rowI("现金等价物", "朝朝宝/逆回购/货基", bs.A_MMF),
      rowS("现金及现金等价物合计", "手头活钱合计", bs.CASH_TOTAL),
      ...(feat.hasShortInv ? [rowI("短期有价证券", "短债与短期理财", bs.A_SHORT_INV)] : []),
      rowI("应收账款及其他应收款", "租房押金与待报销", bs.A_RECV),
      rowS("流动资产合计", "流动资产合计", bs.CURR_ASSETS),
      rowG("非流动资产", "中长期资产"),
      rowI("长期有价证券", "股票与指数基金", bs.EQUITY_INV_FMV),
      ...(feat.hasInsurance ? [rowI("长期保单现金价值", "终身寿险现金价值", bs.A_INSURANCE)] : []),
      rowI("长期养老及受限基金", "公积金/医保/社保", bs.A_RETIRE),
      ...(feat.hasFixed ? [rowI("固定资产净值", "大额设备净值", bs.FIXED_NET)] : []),
      rowS("非流动资产合计", "中长期资产合计", bs.NONCURR_ASSETS),
      rowT("资产总计", "总家底", bs.TOTAL_ASSETS),
      rowG("流动负债", "一年内要还的欠款"),
      rowI("信用卡应付账款", "信用卡待还", bs.L_CC),
      rowI("应付账款及消费分期", "月付及账单分期", bs.L_PAYABLE),
      ...(feat.hasShortDebt ? [rowI("短期借款", "e招贷等短期借款", bs.L_SHORT_DEBT)] : []),
      ...(feat.hasMortgage ? [rowI("一年内到期长期借款", "一年内还贷本金", bs.L_MORT_CURR)] : []),
      rowS("流动负债合计", "短期欠款合计", bs.CURR_LIAB),
      ...(feat.hasMortgage ? [rowI("长期借款", "一年后到期贷款", bs.L_MORT_NONCURR)] : []),
      rowS("负债合计", "总欠款", bs.TOTAL_LIAB),
      rowT("股东权益总计", "当前净身家", bs.TOTAL_EQUITY)
    ],
    NW: [
      rowG("股东权益变动", "净身家变化来源"),
      rowI("期初股东权益", "期初净身家", b0.TOTAL_EQUITY),
      rowI("加：本期净利润", "加：日常攒下", inc?.netIncome ?? 0),
      rowI("加：其他综合收益 (OCI)", "加：未卖出浮盈亏", inc?.OCI_MTM ?? 0),
      rowT("期末股东权益", "期末净身家", b1.TOTAL_EQUITY),
      rowG("期末权益结构", "净身家构成"),
      rowI("实收资本（期初冻结）", "建账初始底子", b1.E_OPENING),
      rowI("未分配利润", "建账后累计攒下", b1.E_RETAINED),
      rowI("累计其他综合收益", "累计未卖出浮盈", b1.E_OCI_UNREAL)
    ],
    CF: [
      rowG("经营活动现金流", "日常赚钱与花钱"),
      rowI("净利润", "本期净攒下", cf?.netIncome ?? 0),
      rowI("营运资本变动（应收/信用）", "报销/信用卡时间差", r2((cf?.negRecv ?? 0) + (cf?.dCC ?? 0) + (cf?.dPay ?? 0))),
      rowS("经营活动现金流量净额 (CFO)", "日常现金净流入", cf?.cfo ?? 0),
      rowG("投资活动现金流", "买资产与理财"),
      rowI("权益证券净投资", "买卖股票/基金", r2((cf?.negEqBuy ?? 0) + (cf?.eqSellProceeds ?? 0))),
      ...(feat.hasInsurance ? [rowI("保单现金流净额", "缴费/退保现金流", cf?.negInsurance ?? 0)] : []),
      rowI("养老受限及其他投资", "公积金/理财变动", r2((cf?.negShortInv ?? 0) + (cf?.negRetire ?? 0) + (cf?.negFixed ?? 0))),
      rowS("投资活动现金流量净额 (CFI)", "投资现金净额", cf?.cfi ?? 0),
      rowG("筹资活动现金流", "借钱与还贷"),
      rowS("筹资活动现金流量净额 (CFF)", "借还款现金净额", cf?.cff ?? 0),
      rowG("现金余额勾稽", "手头活钱核对"),
      rowI("期初现金及等价物", "期初手头活钱", cf?.begCash ?? bs.CASH_TOTAL),
      rowI("本期现金净增加额", "本期活钱增减", cf?.netChange ?? 0),
      rowT("期末现金及等价物", "期末手头活钱", cf?.endCashBS ?? bs.CASH_TOTAL),
      rowS("自由现金流 (FCF = CFO - CapEx)", "可自由支配现金流", cf?.fcf ?? 0)
    ]
  };

  return {
    book,
    serverTime: new Date().toISOString(),
    openingDate: report.openingDate,
    asOfDate: bs.asOfDate,
    isFreshStart: report.isFreshStart,
    txCount: report.txCount,
    valid: report.validation.valid,
    maxDiff: report.maxDiff,
    closedThrough,
    activePeriodKey: report.activePeriodKey,
    activePeriodLabel: selFlow.title,
    periods: report.periodOptions,
    diagram,
    statements,
    kpis: {
      totalAssets: bs.TOTAL_ASSETS,
      currAssets: bs.CURR_ASSETS,
      nonCurrAssets: bs.NONCURR_ASSETS,
      cashTotal: bs.CASH_TOTAL,
      cashLiquid: bs.A_CASH,
      cashEquiv: bs.A_MMF,
      shortTermInv: bs.A_SHORT_INV,
      quasiLiquidCash,
      freelyDeployableAssets,
      receivables: bs.A_RECV,
      equityFmv: bs.EQUITY_INV_FMV,
      insurance: bs.A_INSURANCE,
      retirement: bs.A_RETIRE,
      totalLiab: bs.TOTAL_LIAB,
      currLiab: bs.CURR_LIAB,
      nonCurrLiab: bs.L_MORT_NONCURR,
      totalEquity: bs.TOTAL_EQUITY,
      liquidNetFinancial,
      debtRatio,
      liquidDebtRatio,
      currentRatio,
      quickCashRatio,
      periodDays,
      mtdIncome,
      mtdExpense,
      mtdNetIncome: r2(mtdIncome - mtdExpense),
      ytdIncome: inc.totalGrossIn,
      ytdExpense: inc.totalOutflow,
      ytdNetIncome: inc.netIncome,
      ytdOci: inc.OCI_MTM,
      ytdFcf: cf.fcf
    },
    accounts,
    recentTxs
  };
}

export async function syncMobileEntries(
  entries: MobileSyncEntry[],
  book: BookKey = "real",
  periodKey?: string
): Promise<{
  syncedIds: string[];
  duplicateIds: string[];
  rejected: Array<{ clientId: string; error: string }>;
  snapshot: MobileSnapshot;
}> {
  return withBookLock(book, async () => {
    const wasm = await getWasm();
    const ledgerDir = getLedgerDir(book);
    const files = loadLedgerFiles(book);
    const existingClientIds = parseClientIdsFromRaw(files);
    const periodsState = loadPeriodsState(book);

    const syncedIds: string[] = [];
    const duplicateIds: string[] = [];
    const rejected: Array<{ clientId: string; error: string }> = [];
    const seenInBatch = new Set<string>();
    const touchedFiles = new Set<string>();
    let mainChanged = false;

    for (const raw of entries) {
      const cid = (raw.clientId || "").trim();
      if (!cid) {
        rejected.push({ clientId: "", error: "缺少 clientId" });
        continue;
      }
      if (existingClientIds.has(cid) || seenInBatch.has(cid)) {
        duplicateIds.push(cid);
        continue;
      }
      if (periodsState.closedThrough && raw.date <= periodsState.closedThrough) {
        rejected.push({ clientId: cid, error: `账期已冻结至 ${periodsState.closedThrough}，请修改日期或先撤销冻结` });
        continue;
      }

      const built = buildTransactionSnippet({ ...raw, clientId: cid });
      if (!built.ok) {
        rejected.push({ clientId: cid, error: built.error });
        continue;
      }

      const rel = mobileMonthFileForDate(raw.date);
      const prevFileContent = files[rel];
      const prevMainContent = files["main.beancount"] ?? "";

      const nextContent = (prevFileContent ?? `; ${rel} (Mobile synced entries)\n`).trimEnd() + "\n\n" + built.snippet + "\n";
      files[rel] = nextContent;

      let localMainChanged = false;
      const incLine = `include "${rel}"`;
      if (!prevMainContent.includes(incLine)) {
        files["main.beancount"] = prevMainContent.trimEnd() + `\n${incLine}\n`;
        localMainChanged = true;
      }

      const v = wasm.validateMultiFile(files, "main.beancount");
      if (v.errors.length > 0) {
        // Roll back only this invalid entry so valid entries in the same sync batch still succeed
        if (prevFileContent === undefined) delete files[rel];
        else files[rel] = prevFileContent;
        if (localMainChanged) files["main.beancount"] = prevMainContent;
        rejected.push({ clientId: cid, error: v.errors.map((e) => e.message).join("; ") });
        continue;
      }

      seenInBatch.add(cid);
      existingClientIds.add(cid);
      syncedIds.push(cid);
      touchedFiles.add(rel);
      if (localMainChanged) mainChanged = true;
    }

    for (const rel of touchedFiles) {
      const fullPath = path.join(ledgerDir, rel);
      fs.mkdirSync(path.dirname(fullPath), { recursive: true });
      fs.writeFileSync(fullPath, files[rel], "utf8");
    }
    if (mainChanged) {
      fs.writeFileSync(path.join(ledgerDir, "main.beancount"), files["main.beancount"], "utf8");
    }

    const snapshot = await buildMobileSnapshot(book, periodKey);
    return { syncedIds, duplicateIds, rejected, snapshot };
  });
}

function formatAssertNum(qty: number, ccy: string): string {
  const clean = Math.abs(qty) < 0.00005 ? 0 : qty;
  if (ccy === "CNY" || ccy === "USD" || ccy === "HKD") return clean.toFixed(2);
  return clean.toFixed(4).replace(/\.?0+$/, (m) => (m.startsWith(".") ? "" : m));
}

export async function closePeriod(
  input: { endDate: string; label?: string },
  book: BookKey = "real"
): Promise<{ ok: true; period: ClosedPeriodRecord; periodsState: PeriodsState; snapshot: MobileSnapshot } | { ok: false; error: string }> {
  const endDate = (input.endDate || "").trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(endDate)) {
    return { ok: false, error: "结算截止日期格式须为 YYYY-MM-DD" };
  }

  return withBookLock(book, async () => {
    const wasm = await getWasm();
    const compiled = await compileLedger(book);
    if (!compiled.validation.valid) {
      return { ok: false, error: "当前账本存在校验错误，请先修复后再结算冻结" };
    }

    const openTx = compiled.txs.find((t) => t.isOpening) ?? compiled.txs[0];
    const openingDate = openTx?.date ?? "2026-12-07";
    const state = loadPeriodsState(book);
    const prevDate = state.closedThrough ?? openingDate;

    if (endDate <= prevDate) {
      return { ok: false, error: `结算截止日必须晚于上次基准日（${prevDate}）` };
    }

    const startDate = addDays(prevDate, 1);
    const assertDate = addDays(endDate, 1);
    const b1 = balanceSheetAsOf(compiled, endDate);
    const inc = incomeForPeriod(compiled, prevDate, startDate, endDate);

    // Compute exact native per-(account, currency) ending balances as of endDate for Assets & Liabilities
    const nativeBal = new Map<string, number>();
    for (const tx of compiled.txs) {
      if (tx.date > endDate) continue;
      for (const p of tx.postings) {
        if (!p.account.startsWith("Assets:") && !p.account.startsWith("Liabilities:")) continue;
        const key = `${p.account}|${p.currency}`;
        nativeBal.set(key, (nativeBal.get(key) ?? 0) + p.units);
      }
    }

    const assertionLines: string[] = [];
    for (const [key, qty] of [...nativeBal.entries()].sort((a, b) => a[0].localeCompare(b[0]))) {
      const [acc, ccy] = key.split("|");
      const numStr = formatAssertNum(qty, ccy);
      assertionLines.push(`${assertDate} balance ${acc.padEnd(36)} ${numStr} ${ccy}`);
    }

    const relFile = `reconcile/close-${endDate}.beancount`;
    const label = (input.label || "").trim() || `${endDate.slice(0, 7)} 结算 (${startDate.slice(5)}~${endDate.slice(5)})`;
    const fileContent = [
      `; 报告期结算冻结快照：${label}`,
      `; 覆盖区间：${startDate} ~ ${endDate}（次日 ${assertDate} 期初余额锚点）`,
      `; 期末资产=${b1.TOTAL_ASSETS.toFixed(2)} 负债=${b1.TOTAL_LIAB.toFixed(2)} 净资产=${b1.TOTAL_EQUITY.toFixed(2)}`,
      "",
      ...assertionLines,
      ""
    ].join("\n");

    const files = loadLedgerFiles(book);
    files[relFile] = fileContent;
    const prevMain = files["main.beancount"] ?? "";
    const incLine = `include "${relFile}"`;
    const nextMain = prevMain.includes(incLine) ? prevMain : `${prevMain.trimEnd()}\n${incLine}\n`;
    files["main.beancount"] = nextMain;

    const check = wasm.validateMultiFile(files, "main.beancount");
    if (!check.valid || check.errors.length > 0) {
      return {
        ok: false,
        error: `余额快照断言校验未通过：${check.errors.slice(0, 3).map((e) => e.message).join("; ")}`
      };
    }

    const ledgerDir = getLedgerDir(book);
    const fullBalPath = path.join(ledgerDir, relFile);
    fs.mkdirSync(path.dirname(fullBalPath), { recursive: true });
    fs.writeFileSync(fullBalPath, fileContent, "utf8");
    fs.writeFileSync(path.join(ledgerDir, "main.beancount"), nextMain, "utf8");

    const record: ClosedPeriodRecord = {
      id: `P-${endDate}`,
      label,
      prevDate,
      startDate,
      endDate,
      closedAt: new Date().toISOString(),
      balanceFile: relFile,
      assertionCount: assertionLines.length,
      endAssets: b1.TOTAL_ASSETS,
      endLiab: b1.TOTAL_LIAB,
      endEquity: b1.TOTAL_EQUITY,
      netIncome: inc.netIncome
    };
    const nextState: PeriodsState = {
      closedThrough: endDate,
      periods: [...state.periods.filter((p) => p.id !== record.id), record].sort((a, b) => a.endDate.localeCompare(b.endDate))
    };
    savePeriodsState(book, nextState);

    const snapshot = await buildMobileSnapshot(book, record.id);
    return { ok: true, period: record, periodsState: nextState, snapshot };
  });
}

export async function reopenLastPeriod(
  book: BookKey = "real"
): Promise<{ ok: true; reopened: ClosedPeriodRecord; periodsState: PeriodsState; snapshot: MobileSnapshot } | { ok: false; error: string }> {
  return withBookLock(book, async () => {
    const state = loadPeriodsState(book);
    if (state.periods.length === 0) {
      return { ok: false, error: "当前没有可撤销的已冻结账期" };
    }
    const last = state.periods[state.periods.length - 1];
    const ledgerDir = getLedgerDir(book);
    const files = loadLedgerFiles(book);

    const incLine = `include "${last.balanceFile}"`;
    const prevMain = files["main.beancount"] ?? "";
    const nextMain = prevMain
      .split(/\r?\n/)
      .filter((ln) => ln.trim() !== incLine)
      .join("\n")
      .trimEnd() + "\n";

    delete files[last.balanceFile];
    files["main.beancount"] = nextMain;

    const wasm = await getWasm();
    const check = wasm.validateMultiFile(files, "main.beancount");
    if (!check.valid || check.errors.length > 0) {
      return { ok: false, error: `反结账校验失败：${check.errors.map((e) => e.message).join("; ")}` };
    }

    const fullBalPath = path.join(ledgerDir, last.balanceFile);
    if (fs.existsSync(fullBalPath)) fs.unlinkSync(fullBalPath);
    fs.writeFileSync(path.join(ledgerDir, "main.beancount"), nextMain, "utf8");

    const remaining = state.periods.slice(0, -1);
    const nextState: PeriodsState = {
      closedThrough: remaining.length > 0 ? remaining[remaining.length - 1].endDate : null,
      periods: remaining
    };
    savePeriodsState(book, nextState);

    const snapshot = await buildMobileSnapshot(book, "LIVE");
    return { ok: true, reopened: last, periodsState: nextState, snapshot };
  });
}

interface RawTxBlock {
  file: string;
  startLine: number;
  endLine: number;
  date: string;
  payee: string;
  narration: string;
  clientId?: string;
  sourceId?: string;
  accounts: string[];
}

function scanRawTransactionBlocks(files: Record<string, string>): RawTxBlock[] {
  const blocks: RawTxBlock[] = [];
  for (const file of Object.keys(files).sort()) {
    const lines = files[file].split(/\r?\n/);
    let i = 0;
    while (i < lines.length) {
      const m = lines[i].match(/^(\d{4}-\d{2}-\d{2})\s+([*!])\s*(.*)$/);
      if (!m) {
        i++;
        continue;
      }
      const date = m[1];
      const rest = m[3];
      const quotes = [...rest.matchAll(/"((?:[^"\\]|\\.)*)"/g)].map((q) =>
        q[1].replace(/\\"/g, '"').replace(/\\\\/g, "\\")
      );
      const payee = quotes.length >= 2 ? quotes[0] : "";
      const narration = quotes.length >= 2 ? quotes[1] : (quotes[0] ?? "");

      const startLine = i;
      let endLine = i;
      let clientId: string | undefined;
      let sourceId: string | undefined;
      const accounts: string[] = [];

      i++;
      while (i < lines.length) {
        const ln = lines[i];
        if (/^\s+\S/.test(ln)) {
          endLine = i;
          const mCid = ln.match(/^\s+client_id:\s*"([^"]+)"/);
          if (mCid) clientId = mCid[1];
          const mSid = ln.match(/^\s+source_id:\s*"([^"]+)"/);
          if (mSid) sourceId = mSid[1];
          const mAcc = ln.match(/^\s+((?:Assets|Liabilities|Equity|Income|Expenses):[A-Za-z0-9:_-]+)/);
          if (mAcc) accounts.push(mAcc[1]);
          i++;
        } else {
          break;
        }
      }
      blocks.push({ file, startLine, endLine, date, payee, narration, clientId, sourceId, accounts });
    }
  }
  return blocks;
}

function locateRawTxBlock(files: Record<string, string>, compiled: CompiledLedger, targetTx: NormalizedTx): RawTxBlock | null {
  const blocks = scanRawTransactionBlocks(files);
  if (targetTx.clientId) {
    const exact = blocks.find((b) => b.clientId === targetTx.clientId);
    if (exact) return exact;
  }
  if (targetTx.sourceId) {
    const exact = blocks.find((b) => b.sourceId === targetTx.sourceId);
    if (exact) return exact;
  }
  const sigOf = (date: string, payee: string, narration: string, accs: string[]) =>
    `${date}|${payee}|${narration}|${accs.join(",")}`;
  const targetSig = sigOf(targetTx.date, targetTx.payee, targetTx.narration, targetTx.postings.map((p) => p.account));
  const sameInCompiled = compiled.txs.filter(
    (t) => sigOf(t.date, t.payee, t.narration, t.postings.map((p) => p.account)) === targetSig
  );
  const occurrenceIdx = Math.max(0, sameInCompiled.findIndex((t) => t.id === targetTx.id));
  const candidates = blocks.filter((b) => sigOf(b.date, b.payee, b.narration, b.accounts) === targetSig);
  return candidates[occurrenceIdx] ?? candidates[0] ?? null;
}

function removeLinesClean(content: string, startLine: number, endLine: number): string {
  const lines = content.split(/\r?\n/);
  lines.splice(startLine, endLine - startLine + 1);
  // Collapse triple+ consecutive blank lines cleanly
  return lines.join("\n").replace(/\n{3,}/g, "\n\n").trimEnd() + "\n";
}

function replaceLinesClean(content: string, startLine: number, endLine: number, replacement: string): string {
  const lines = content.split(/\r?\n/);
  const repLines = replacement.trim().split(/\r?\n/);
  lines.splice(startLine, endLine - startLine + 1, ...repLines);
  return lines.join("\n").replace(/\n{3,}/g, "\n\n").trimEnd() + "\n";
}

export async function updateTransaction(
  input: { id: string; clientId?: string; entry: StructuredTxInput; periodKey?: string },
  book: BookKey = "real"
): Promise<{ ok: true; snapshot: MobileSnapshot } | { ok: false; error: string }> {
  return withBookLock(book, async () => {
    const wasm = await getWasm();
    const compiled = await compileLedger(book);
    const target = (input.clientId ? compiled.txs.find((t) => t.clientId === input.clientId) : null)
      ?? compiled.txs.find((t) => t.id === input.id);
    if (!target) return { ok: false, error: "未找到对应流水记录，请刷新后重试" };
    if (target.isOpening) return { ok: false, error: "期初建账快照不可在流水页直接修改" };

    const origFreeze = checkDateFrozen(target.date, book);
    if (origFreeze) return { ok: false, error: origFreeze };
    const newFreeze = checkDateFrozen(input.entry.date, book);
    if (newFreeze) return { ok: false, error: newFreeze };

    const files = loadLedgerFiles(book);
    const block = locateRawTxBlock(files, compiled, target);
    if (!block) return { ok: false, error: "无法定位账本源文件对应分录块" };

    const built = buildTransactionSnippet({
      ...input.entry,
      clientId: block.clientId ?? target.clientId
    });
    if (!built.ok) return { ok: false, error: built.error };

    // Preserve source_id metadata if the edited transaction originally came from CSV import
    let finalSnippet = built.snippet;
    if (block.sourceId && !finalSnippet.includes("source_id:")) {
      const sLines = finalSnippet.split("\n");
      sLines.splice(1, 0, `  source_id: "${block.sourceId}"`);
      finalSnippet = sLines.join("\n");
    }

    const isMobileFile = block.file.endsWith("-mobile.beancount");
    const destFile = isMobileFile ? mobileMonthFileForDate(input.entry.date) : monthFileForDate(input.entry.date);
    const touchedFiles = new Set<string>([block.file]);
    let mainChanged = false;

    if (destFile === block.file) {
      files[block.file] = replaceLinesClean(files[block.file], block.startLine, block.endLine, finalSnippet);
    } else {
      files[block.file] = removeLinesClean(files[block.file], block.startLine, block.endLine);
      files[destFile] = (files[destFile] ?? `; ${destFile}\n`).trimEnd() + "\n\n" + finalSnippet + "\n";
      touchedFiles.add(destFile);
      const incLine = `include "${destFile}"`;
      const curMain = files["main.beancount"] ?? "";
      if (!curMain.includes(incLine)) {
        files["main.beancount"] = curMain.trimEnd() + `\n${incLine}\n`;
        mainChanged = true;
      }
    }

    const check = wasm.validateMultiFile(files, "main.beancount");
    if (!check.valid || check.errors.length > 0) {
      return { ok: false, error: `修改校验失败：${check.errors.slice(0, 3).map((e) => e.message).join("; ")}` };
    }

    const ledgerDir = getLedgerDir(book);
    for (const rel of touchedFiles) {
      const fullPath = path.join(ledgerDir, rel);
      fs.mkdirSync(path.dirname(fullPath), { recursive: true });
      fs.writeFileSync(fullPath, files[rel], "utf8");
    }
    if (mainChanged) {
      fs.writeFileSync(path.join(ledgerDir, "main.beancount"), files["main.beancount"], "utf8");
    }

    const snapshot = await buildMobileSnapshot(book, input.periodKey);
    return { ok: true, snapshot };
  });
}

export async function deleteTransaction(
  input: { id: string; clientId?: string; periodKey?: string },
  book: BookKey = "real"
): Promise<{ ok: true; snapshot: MobileSnapshot } | { ok: false; error: string }> {
  return withBookLock(book, async () => {
    const wasm = await getWasm();
    const compiled = await compileLedger(book);
    const target = (input.clientId ? compiled.txs.find((t) => t.clientId === input.clientId) : null)
      ?? compiled.txs.find((t) => t.id === input.id);
    if (!target) return { ok: false, error: "未找到对应流水记录，请刷新后重试" };
    if (target.isOpening) return { ok: false, error: "期初建账快照不可删除" };

    const freezeErr = checkDateFrozen(target.date, book);
    if (freezeErr) return { ok: false, error: freezeErr };

    const files = loadLedgerFiles(book);
    const block = locateRawTxBlock(files, compiled, target);
    if (!block) return { ok: false, error: "无法定位账本源文件对应分录块" };

    files[block.file] = removeLinesClean(files[block.file], block.startLine, block.endLine);

    const check = wasm.validateMultiFile(files, "main.beancount");
    if (!check.valid || check.errors.length > 0) {
      return { ok: false, error: `删除校验失败：${check.errors.slice(0, 3).map((e) => e.message).join("; ")}` };
    }

    const ledgerDir = getLedgerDir(book);
    fs.writeFileSync(path.join(ledgerDir, block.file), files[block.file], "utf8");

    const snapshot = await buildMobileSnapshot(book, input.periodKey);
    return { ok: true, snapshot };
  });
}
