import fs from "node:fs";
import { RULES_PATH, type CompiledLedger } from "./engine";

export interface CategoryConfig {
  defaultExpense: string;
  defaultIncome: string;
  paymentAliases: Record<string, string>;
  rules: Array<{ keywords: string[]; account: string }>;
  dedupeWindowDays: number;
}

export function loadRules(): CategoryConfig {
  const raw = fs.readFileSync(RULES_PATH, "utf8");
  return JSON.parse(raw) as CategoryConfig;
}

export function saveRules(cfg: CategoryConfig): void {
  fs.writeFileSync(RULES_PATH, JSON.stringify(cfg, null, 2) + "\n", "utf8");
}

export type SourceChannel = "wechat" | "alipay" | "cmb_credit" | "bank_generic" | "broker" | "unknown";

export interface DraftTransaction {
  tempId: string;
  fileName: string;
  channel: SourceChannel;
  date: string;
  payee: string;
  narration: string;
  direction: "expense" | "income" | "transfer" | "buy" | "sell";
  amount: number;         // positive amount in currency
  currency: string;
  payAccount: string;     // source cash / credit card account
  targetAccount: string;  // expense / income / asset account
  sourceId?: string;
  // Optional broker fields
  symbol?: string;
  qty?: number;
  unitPrice?: number;
  fee?: number;
  // Deduplication flags
  selected: boolean;
  duplicateKind: "none" | "exact_id" | "cross_ledger" | "cross_batch";
  duplicateReason?: string;
}

// Decode UTF-8 (with BOM) or fallback to GB18030 (common for Chinese bank/Alipay CSV exports)
export function decodeCsvBytes(bytes: Uint8Array): string {
  // Check UTF-8 BOM
  if (bytes.length >= 3 && bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf) {
    return new TextDecoder("utf-8").decode(bytes.subarray(3));
  }
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder("gb18030").decode(bytes);
  }
}

function parseCsvLine(line: string): string[] {
  const res: string[] = [];
  let cur = "";
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (inQuotes) {
      if (ch === "\"" && line[i + 1] === "\"") { cur += "\""; i++; }
      else if (ch === "\"") inQuotes = false;
      else cur += ch;
    } else {
      if (ch === "\"") inQuotes = true;
      else if (ch === ",") { res.push(cur.trim()); cur = ""; }
      else cur += ch;
    }
  }
  res.push(cur.trim());
  return res;
}

function cleanNum(s: string | undefined): number {
  if (!s) return 0;
  const cleaned = s.replace(/[¥￥$,，\s]/g, "");
  const n = Number(cleaned);
  return Number.isFinite(n) ? n : 0;
}

function normDate(s: string | undefined): string {
  if (!s) return "";
  const m = s.match(/(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})/);
  if (!m) return "";
  return `${m[1]}-${m[2].padStart(2, "0")}-${m[3].padStart(2, "0")}`;
}

function resolvePayAccount(rawPay: string, fallback: string, cfg: CategoryConfig, openAccounts: Record<string, unknown>): string {
  const t = (rawPay || "").trim();
  if (!t || t === "/") return fallback;
  const keys = Object.keys(cfg.paymentAliases).sort((a, b) => b.length - a.length);
  for (const k of keys) {
    if (t.includes(k)) {
      const target = cfg.paymentAliases[k];
      if (target in openAccounts) return target;
      if ((target.includes("YuEBao") || target.includes("WeChatMMF") || target.includes("ZhaoZhaoBao")) && "Assets:Cash:MoneyMarket" in openAccounts) {
        return "Assets:Cash:MoneyMarket";
      }
      if (target.startsWith("Liabilities:ShortTerm:") && "Liabilities:ShortTerm" in openAccounts) {
        return "Liabilities:ShortTerm";
      }
      return fallback;
    }
  }
  return fallback;
}

function classifyAccount(text: string, isIncome: boolean, cfg: CategoryConfig): string {
  const low = text.toLowerCase();
  for (const rule of cfg.rules) {
    const ruleIsInc = rule.account.startsWith("Income:");
    if (isIncome !== ruleIsInc) continue;
    for (const kw of rule.keywords) {
      if (low.includes(kw.toLowerCase())) return rule.account;
    }
  }
  return isIncome ? cfg.defaultIncome : cfg.defaultExpense;
}

function dayDiff(d1: string, d2: string): number {
  const t1 = Date.parse(d1 + "T00:00:00Z");
  const t2 = Date.parse(d2 + "T00:00:00Z");
  if (!Number.isFinite(t1) || !Number.isFinite(t2)) return 999;
  return Math.abs(t1 - t2) / 86400000;
}

function parseSingleCsv(fileName: string, content: string, cfg: CategoryConfig, idOffset: number, openAccounts: Record<string, unknown>): { channel: SourceChannel; drafts: DraftTransaction[] } {
  const lines = content.split(/\r?\n/).map((l) => l.trimEnd()).filter((l) => l.trim().length > 0);
  const drafts: DraftTransaction[] = [];
  let seq = idOffset;

  const findHeader = (pred: (cols: string[]) => boolean): { idx: number; cols: string[] } | null => {
    for (let i = 0; i < Math.min(lines.length, 40); i++) {
      const cols = parseCsvLine(lines[i]);
      if (pred(cols)) return { idx: i, cols };
    }
    return null;
  };

  // 1. WeChat Pay
  const wxH = findHeader((c) => c.includes("交易时间") && c.includes("交易对方") && c.includes("金额(元)"));
  if (wxH) {
    const col = (name: string) => wxH.cols.findIndex((x) => x === name || x.includes(name));
    for (let i = wxH.idx + 1; i < lines.length; i++) {
      const c = parseCsvLine(lines[i]);
      const date = normDate(c[col("交易时间")]);
      if (!date) continue;
      const status = c[col("当前状态")] ?? "";
      if (/退款|已关闭|未支付/.test(status)) continue;
      const io = c[col("收/支")] ?? "";
      if (io !== "支出" && io !== "收入") continue;
      const payee = c[col("交易对方")] || "微信商户";
      const goods = c[col("商品")] && c[col("商品")] !== "/" ? c[col("商品")] : payee;
      const amt = Math.abs(cleanNum(c[col("金额(元)")]));
      if (amt <= 0) continue;
      const isInc = io === "收入";
      const payAccount = resolvePayAccount(c[col("支付方式")] ?? "", "Assets:Cash:WeChat", cfg, openAccounts);
      const targetAccount = classifyAccount(`${payee} ${goods}`, isInc, cfg);
      const sourceId = (c[col("交易单号")] ?? "").replace(/\t/g, "").trim() || undefined;
      drafts.push({
        tempId: `D-${seq++}`, fileName, channel: "wechat", date, payee, narration: goods,
        direction: isInc ? "income" : "expense", amount: amt, currency: "CNY",
        payAccount, targetAccount, sourceId, selected: true, duplicateKind: "none"
      });
    }
    return { channel: "wechat", drafts };
  }

  // 2. Alipay
  const aliH = findHeader((c) => c.includes("交易时间") && c.includes("交易对方") && c.includes("商品说明"));
  if (aliH) {
    const col = (name: string) => aliH.cols.findIndex((x) => x === name || x.includes(name));
    for (let i = aliH.idx + 1; i < lines.length; i++) {
      const c = parseCsvLine(lines[i]);
      const date = normDate(c[col("交易时间")]);
      if (!date) continue;
      const status = c[col("交易状态")] ?? "";
      if (/关闭|失败/.test(status)) continue;
      const io = c[col("收/支")] ?? "";
      if (io !== "支出" && io !== "收入") continue;
      const payee = c[col("交易对方")] || "支付宝商户";
      const goods = c[col("商品说明")] || payee;
      const amt = Math.abs(cleanNum(c[col("金额")]));
      if (amt <= 0) continue;
      const isInc = io === "收入";
      const payAccount = resolvePayAccount(c[col("收/付款方式")] ?? "", "Assets:Cash:Alipay", cfg, openAccounts);
      const targetAccount = classifyAccount(`${payee} ${goods} ${c[col("交易分类")] ?? ""}`, isInc, cfg);
      const sourceId = (c[col("交易订单号")] ?? "").replace(/\t/g, "").trim() || undefined;
      drafts.push({
        tempId: `D-${seq++}`, fileName, channel: "alipay", date, payee, narration: goods,
        direction: isInc ? "income" : "expense", amount: amt, currency: "CNY",
        payAccount, targetAccount, sourceId, selected: true, duplicateKind: "none"
      });
    }
    return { channel: "alipay", drafts };
  }

  // 3. Broker Trade Statement
  const brkH = findHeader((c) => c.includes("证券代码") && c.includes("买卖标志") && c.includes("成交数量"));
  if (brkH) {
    const col = (name: string) => brkH.cols.findIndex((x) => x.includes(name));
    for (let i = brkH.idx + 1; i < lines.length; i++) {
      const c = parseCsvLine(lines[i]);
      const date = normDate(c[col("成交日期")]);
      if (!date) continue;
      const symbol = (c[col("证券代码")] ?? "").toUpperCase().trim();
      const name = c[col("证券名称")] || symbol;
      const side = c[col("买卖标志")] ?? "";
      const isBuy = /买|申购|BUY/i.test(side);
      const qty = Math.abs(cleanNum(c[col("成交数量")]));
      const unitPrice = Math.abs(cleanNum(c[col("成交均价")]));
      const ccy = (c[col("币种")] || "CNY").toUpperCase();
      const fee = Math.abs(cleanNum(c[col("手续费")]));
      const cashAcc = (col("资金账户") >= 0 && c[col("资金账户")]) ? c[col("资金账户")] : (ccy === "USD" ? "Assets:Broker:CashUSD" : "Assets:Cash:CMB");
      if (!symbol || qty <= 0 || unitPrice <= 0) continue;
      const targetAccount = symbol === "CSI300" ? "Assets:Broker:CSI300" : (symbol === "QQQ" ? "Assets:Broker:QQQ" : `Assets:Broker:${symbol}`);
      drafts.push({
        tempId: `D-${seq++}`, fileName, channel: "broker", date,
        payee: "券商", narration: `${isBuy ? "买入" : "卖出"} ${name} (${qty} ${symbol})`,
        direction: isBuy ? "buy" : "sell",
        amount: Math.round((qty * unitPrice + (isBuy ? fee : -fee)) * 100) / 100,
        currency: ccy, payAccount: cashAcc, targetAccount,
        symbol, qty, unitPrice, fee, selected: true, duplicateKind: "none"
      });
    }
    return { channel: "broker", drafts };
  }

  // 4. CMB / Credit Card Statement
  const ccH = findHeader((c) => (c.includes("交易日") || c.includes("交易日期")) && c.includes("交易摘要") && c.includes("交易金额"));
  if (ccH) {
    const col = (name: string) => ccH.cols.findIndex((x) => x.includes(name));
    for (let i = ccH.idx + 1; i < lines.length; i++) {
      const c = parseCsvLine(lines[i]);
      const date = normDate(c[col("交易日")]);
      if (!date) continue;
      const memo = c[col("交易摘要")] || "信用卡消费";
      const rawAmt = cleanNum(c[col("交易金额")]);
      if (rawAmt === 0) continue;
      const isRepay = /还款|自动扣款/.test(memo) || rawAmt < 0;
      const amt = Math.abs(rawAmt);
      const targetAccount = isRepay ? "Assets:Cash:CMB" : classifyAccount(memo, false, cfg);
      drafts.push({
        tempId: `D-${seq++}`, fileName, channel: "cmb_credit", date,
        payee: memo.replace(/^(财付通|支付宝|微信)-/, ""), narration: memo,
        direction: isRepay ? "transfer" : "expense", amount: amt, currency: "CNY",
        payAccount: "Liabilities:CreditCard:CMB", targetAccount,
        selected: true, duplicateKind: "none"
      });
    }
    return { channel: "cmb_credit", drafts };
  }

  // 5. Generic Bank CSV (日期, 摘要, 金额/收入/支出)
  const genH = findHeader((c) => c.some((x) => /日期/.test(x)) && c.some((x) => /金额|支出/.test(x)));
  if (genH) {
    const iDate = genH.cols.findIndex((x) => /日期/.test(x));
    const iMemo = genH.cols.findIndex((x) => /摘要|说明|备注|对方/.test(x));
    const iAmt = genH.cols.findIndex((x) => /金额/.test(x));
    const iIn = genH.cols.findIndex((x) => /收入|贷方/.test(x));
    const iOut = genH.cols.findIndex((x) => /支出|借方/.test(x));
    for (let i = genH.idx + 1; i < lines.length; i++) {
      const c = parseCsvLine(lines[i]);
      const date = normDate(c[iDate]);
      if (!date) continue;
      const memo = (iMemo >= 0 ? c[iMemo] : "") || "银行流水";
      let signed = 0;
      if (iIn >= 0 && iOut >= 0) signed = Math.abs(cleanNum(c[iIn])) - Math.abs(cleanNum(c[iOut]));
      else if (iAmt >= 0) signed = cleanNum(c[iAmt]);
      if (signed === 0) continue;
      const isInc = signed > 0;
      drafts.push({
        tempId: `D-${seq++}`, fileName, channel: "bank_generic", date,
        payee: memo, narration: memo,
        direction: isInc ? "income" : "expense", amount: Math.abs(signed), currency: "CNY",
        payAccount: "Assets:Cash:CMB", targetAccount: classifyAccount(memo, isInc, cfg),
        selected: true, duplicateKind: "none"
      });
    }
    return { channel: "bank_generic", drafts };
  }

  return { channel: "unknown", drafts };
}

// Channel richness priority: keep WeChat/Alipay over raw bank/credit card when duplicates collide
const CHANNEL_PRIORITY: Record<SourceChannel, number> = {
  broker: 5, wechat: 4, alipay: 4, bank_generic: 2, cmb_credit: 1, unknown: 0
};

export function previewCsvImports(
  inputs: Array<{ fileName: string; content: string }>,
  compiled: CompiledLedger
): { files: Array<{ fileName: string; channel: SourceChannel; count: number }>; drafts: DraftTransaction[] } {
  const cfg = loadRules();
  const fileStats: Array<{ fileName: string; channel: SourceChannel; count: number }> = [];
  const allDrafts: DraftTransaction[] = [];

  for (const inp of inputs) {
    const parsed = parseSingleCsv(inp.fileName, inp.content, cfg, allDrafts.length + 1, compiled.accounts);
    fileStats.push({ fileName: inp.fileName, channel: parsed.channel, count: parsed.drafts.length });
    allDrafts.push(...parsed.drafts);
  }

  // Sort higher-priority channels first so cross-batch dedupe keeps richer merchant info
  const ordered = [...allDrafts].sort((a, b) => CHANNEL_PRIORITY[b.channel] - CHANNEL_PRIORITY[a.channel]);
  const seenKeys: DraftTransaction[] = [];

  for (const d of ordered) {
    // 1. Exact source_id against existing ledger
    if (d.sourceId && compiled.sourceIds.has(d.sourceId)) {
      d.duplicateKind = "exact_id";
      d.duplicateReason = `单号已入账 (${d.sourceId})`;
      d.selected = false;
      continue;
    }

    // 2. Cross-channel fuzzy match against existing ledger
    const ledgerHit = compiled.txs.find((tx) => {
      if (dayDiff(tx.date, d.date) > cfg.dedupeWindowDays) return false;
      return tx.postings.some(
        (p) => p.account === d.payAccount && Math.abs(Math.abs(p.costCny) - d.amount) < 0.02
      );
    });
    if (ledgerHit) {
      d.duplicateKind = "cross_ledger";
      d.duplicateReason = `账本已有 ${ledgerHit.date} ${ledgerHit.payee || ledgerHit.narration}`;
      d.selected = false;
      continue;
    }

    // 3. Cross-channel match within the same uploaded batch
    const batchHit = seenKeys.find((prev) =>
      prev.channel !== d.channel &&
      prev.payAccount === d.payAccount &&
      Math.abs(prev.amount - d.amount) < 0.02 &&
      dayDiff(prev.date, d.date) <= cfg.dedupeWindowDays
    );
    if (batchHit) {
      d.duplicateKind = "cross_batch";
      d.duplicateReason = `与同批 ${batchHit.fileName} (${batchHit.payee}) 重复`;
      d.selected = false;
      continue;
    }

    seenKeys.push(d);
  }

  // Return sorted by date desc
  allDrafts.sort((a, b) => b.date.localeCompare(a.date) || a.tempId.localeCompare(b.tempId));
  return { files: fileStats, drafts: allDrafts };
}

function qStr(s: string): string {
  return `"${String(s || "").replace(/\\/g, "\\\\").replace(/"/g, "'")}"`;
}

export function serializeDraftToBeancount(d: DraftTransaction): string {
  const lines: string[] = [];
  lines.push(`${d.date} * ${qStr(d.payee)} ${qStr(d.narration)}`);
  if (d.sourceId) lines.push(`  source_id: ${qStr(d.sourceId)}`);

  if (d.direction === "buy" && d.symbol && d.qty && d.unitPrice) {
    const fee = d.fee ?? 0;
    const total = d.qty * d.unitPrice + fee;
    lines.push(`  ${d.targetAccount.padEnd(32)} ${d.qty} ${d.symbol} {${d.unitPrice.toFixed(2)} ${d.currency}}`);
    if (fee > 0) lines.push(`  ${"Expenses:OpEx:Fees".padEnd(32)} ${fee.toFixed(2)} ${d.currency}`);
    lines.push(`  ${d.payAccount.padEnd(32)} -${total.toFixed(2)} ${d.currency}`);
  } else if (d.direction === "sell" && d.symbol && d.qty && d.unitPrice) {
    const fee = d.fee ?? 0;
    const net = d.qty * d.unitPrice - fee;
    lines.push(`  ${d.targetAccount.padEnd(32)} -${d.qty} ${d.symbol} {}`);
    lines.push(`  ${d.payAccount.padEnd(32)} ${net.toFixed(2)} ${d.currency}`);
    if (fee > 0) lines.push(`  ${"Expenses:OpEx:Fees".padEnd(32)} ${fee.toFixed(2)} ${d.currency}`);
    lines.push(`  Income:Investment:Realized`);
  } else if (d.direction === "income") {
    lines.push(`  ${d.payAccount.padEnd(32)} ${d.amount.toFixed(2)} ${d.currency}`);
    lines.push(`  ${d.targetAccount.padEnd(32)} -${d.amount.toFixed(2)} ${d.currency}`);
  } else if (d.direction === "transfer") {
    lines.push(`  ${d.payAccount.padEnd(32)} ${d.amount.toFixed(2)} ${d.currency}`);
    lines.push(`  ${d.targetAccount.padEnd(32)} -${d.amount.toFixed(2)} ${d.currency}`);
  } else {
    lines.push(`  ${d.targetAccount.padEnd(32)} ${d.amount.toFixed(2)} ${d.currency}`);
    lines.push(`  ${d.payAccount.padEnd(32)} -${d.amount.toFixed(2)} ${d.currency}`);
  }
  return lines.join("\n");
}
