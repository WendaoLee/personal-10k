export interface StructuredTxInput {
  clientId?: string;
  date: string;
  type: string;
  payee?: string;
  memo?: string;
  amount: number;
  category?: string;
  payAccount?: string;
  symbol?: string;
  qty?: number;
  unitPrice?: number;
  currency?: string;
  fee?: number;
}

export function quoteBeancountString(s: string): string {
  return `"${String(s || "").replace(/\\/g, "\\\\").replace(/"/g, "'").replace(/[\r\n]+/g, " ").trim()}"`;
}

export function sanitizeAccountName(acc: string | undefined, fallback: string): string {
  const s = (acc || "").trim();
  if (/^(Assets|Liabilities|Equity|Income|Expenses)(:[A-Za-z0-9][A-Za-z0-9_-]*)+$/.test(s)) return s;
  return fallback;
}

export function buildTransactionSnippet(
  body: StructuredTxInput
): { ok: true; snippet: string } | { ok: false; error: string } {
  const date = (body.date || "").trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) {
    return { ok: false, error: "日期格式无效，应为 YYYY-MM-DD" };
  }

  const memo = (body.memo || "").trim() || "手动录入";
  const payee = (body.payee || "").trim();
  const rawAmt = Number(body.amount) || 0;
  const amt = Math.abs(rawAmt);
  const pay = sanitizeAccountName(body.payAccount, "Assets:Cash:CMB");
  const cat = sanitizeAccountName(body.category, "Expenses:Living:Food");
  const clientId = (body.clientId || "").trim().replace(/[^A-Za-z0-9._:-]/g, "");

  const head = payee
    ? `${date} * ${quoteBeancountString(payee)} ${quoteBeancountString(memo)}`
    : `${date} * ${quoteBeancountString(memo)}`;
  const metaLine = clientId ? `\n  client_id: ${quoteBeancountString(clientId)}` : "";

  if (body.type === "expense") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${cat.padEnd(36)} ${amt.toFixed(2)} CNY\n  ${pay.padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "income") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    const incCat = sanitizeAccountName(body.category, "Income:Salary");
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${pay.padEnd(36)} ${amt.toFixed(2)} CNY\n  ${incCat.padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "transfer" || body.type === "debt_repay") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    if (cat === pay) return { ok: false, error: "转出账户与转入/还款目标不能相同" };
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${cat.padEnd(36)} ${amt.toFixed(2)} CNY\n  ${pay.padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "reimburse_pay") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${"Assets:Receivables:Company".padEnd(36)} ${amt.toFixed(2)} CNY\n  ${pay.padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "reimburse_get") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${pay.padEnd(36)} ${amt.toFixed(2)} CNY\n  ${"Assets:Receivables:Company".padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "capex") {
    if (amt < 0.01) return { ok: false, error: "金额必须大于 0" };
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${"Assets:Fixed:Equipment".padEnd(36)} ${amt.toFixed(2)} CNY\n  ${pay.padEnd(36)} -${amt.toFixed(2)} CNY`
    };
  }
  if (body.type === "mtm_stock" || body.type === "mtm_ins") {
    if (Math.abs(rawAmt) < 0.01) return { ok: false, error: "重估变动额不能为 0" };
    const assetAcc =
      body.type === "mtm_stock"
        ? body.category && (body.category.startsWith("Assets:Broker:") || body.category.startsWith("Assets:Invest:"))
          ? sanitizeAccountName(body.category, "Assets:Broker:Stocks")
          : "Assets:Broker:Stocks"
        : body.category && body.category.startsWith("Assets:Invest:Insurance")
          ? sanitizeAccountName(body.category, "Assets:Invest:Insurance:WholeLife")
          : "Assets:Invest:Insurance:WholeLife";
    const s1 = rawAmt >= 0 ? rawAmt.toFixed(2) : `-${Math.abs(rawAmt).toFixed(2)}`;
    const s2 = rawAmt >= 0 ? `-${rawAmt.toFixed(2)}` : Math.abs(rawAmt).toFixed(2);
    return {
      ok: true,
      snippet: `${head}${metaLine}\n  ${assetAcc.padEnd(36)} ${s1} CNY\n  ${"Equity:OCI:Manual".padEnd(36)} ${s2} CNY`
    };
  }
  if (body.type === "buy") {
    const sym = (body.symbol || "CSI300").toUpperCase().replace(/[^A-Z0-9._-]/g, "");
    const qty = Math.abs(Number(body.qty) || 0);
    const px = Math.abs(Number(body.unitPrice) || 0);
    const ccy = (body.currency || "CNY").toUpperCase().replace(/[^A-Z]/g, "") || "CNY";
    const fee = Math.abs(Number(body.fee) || 0);
    if (!sym || qty <= 0 || px <= 0) return { ok: false, error: "请输入有效标的、数量与单价" };
    const target = `Assets:Broker:${sym}`;
    const total = qty * px + fee;
    return {
      ok: true,
      snippet:
        `${head}${metaLine}\n  ${target.padEnd(36)} ${qty} ${sym} {${px.toFixed(2)} ${ccy}}` +
        (fee > 0 ? `\n  ${"Expenses:OpEx:Fees".padEnd(36)} ${fee.toFixed(2)} ${ccy}` : "") +
        `\n  ${pay.padEnd(36)} -${total.toFixed(2)} ${ccy}`
    };
  }

  return { ok: false, error: `未知交易类型: ${body.type}` };
}
