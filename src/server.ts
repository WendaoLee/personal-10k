import fs from "node:fs";
import path from "node:path";
import { exportAiMemoryForLinger, syncAiMemory, type AiMemorySyncRequest } from "./aiMemory";
import {
  authenticateRequest,
  checkRateLimit,
  clearAuthFailures,
  clearSessionCookieHeader,
  createPairingTicket,
  createSessionCookieHeader,
  getClientIp,
  inferPublicOrigin,
  isAuthEnabled,
  isLoopbackHost,
  listDevices,
  mintDeviceToken,
  recordAuthFailure,
  redeemPairingTicket,
  revokeDevice,
  verifyMasterPassword
} from "./auth";
import {
  PROJECT_ROOT,
  SAMPLES_DIR,
  appendToLedgerFile,
  buildFullReport,
  buildMobileSnapshot,
  checkDateFrozen,
  closePeriod,
  compileLedger,
  deleteTransaction,
  drillByRows,
  getNotesPath,
  getWasm,
  loadLedgerFiles,
  loadPeriodsState,
  monthFileForDate,
  normalizeBook,
  reopenLastPeriod,
  runBql,
  syncMobileEntries,
  updateTransaction,
  withBookLock,
  type MobileSyncEntry
} from "./engine";
import {
  decodeCsvBytes,
  loadRules,
  previewCsvImports,
  saveRules,
  serializeDraftToBeancount,
  type DraftTransaction
} from "./importer";
import { buildTransactionSnippet, type StructuredTxInput } from "./txFormat";
import { generateQrSvg } from "./qr";

const HOST = (process.env.HOST || "127.0.0.1").trim();
const PORT = Number(process.env.PORT || 4318);
const PUBLIC_DIR = path.join(PROJECT_ROOT, "public");
const APP_VERSION = "0.3.0";
const SYNC_SCRIPT_PATH = path.join(PROJECT_ROOT, "scripts", "sync-ledger.ps1");
const SYNC_CONFIG_PATH = path.join(PROJECT_ROOT, "backups", "sync.config.json");
const SYNC_LOG_PATH = path.join(PROJECT_ROOT, "backups", "sync.log");

let localSyncInFlight = false;

function readLocalSyncStatus(req?: Request): {
  enabled: boolean;
  remoteHost: string | null;
  lastSyncAt: string | null;
  lastPushAt: string | null;
  syncing: boolean;
} {
  const reqHostOk = !req || isLoopbackHost(new URL(req.url).hostname);
  if (!isLoopbackHost(HOST) || !reqHostOk || process.platform !== "win32") {
    return { enabled: false, remoteHost: null, lastSyncAt: null, lastPushAt: null, syncing: false };
  }
  if (!fs.existsSync(SYNC_SCRIPT_PATH) || !fs.existsSync(SYNC_CONFIG_PATH)) {
    return { enabled: false, remoteHost: null, lastSyncAt: null, lastPushAt: null, syncing: false };
  }
  try {
    const cfg = JSON.parse(fs.readFileSync(SYNC_CONFIG_PATH, "utf8")) as { remoteHost?: string };
    const remoteHost = (cfg.remoteHost || "").trim();
    if (!remoteHost) return { enabled: false, remoteHost: null, lastSyncAt: null, lastPushAt: null, syncing: false };

    let lastSyncAt: string | null = null;
    let lastPushAt: string | null = null;
    if (fs.existsSync(SYNC_LOG_PATH)) {
      const lines = fs.readFileSync(SYNC_LOG_PATH, "utf8").split(/\r?\n/).reverse();
      const pullHit = lines.find((l) => l.includes("Local ledger synchronized cleanly"));
      const pullM = pullHit?.match(/^\[([^\]]+)\]/);
      if (pullM) lastSyncAt = pullM[1];
      const pushHit = lines.find((l) => l.includes("Successfully pushed verified local ledger"));
      const pushM = pushHit?.match(/^\[([^\]]+)\]/);
      if (pushM) lastPushAt = pushM[1];
    }
    return { enabled: true, remoteHost, lastSyncAt, lastPushAt, syncing: localSyncInFlight };
  } catch {
    return { enabled: false, remoteHost: null, lastSyncAt: null, lastPushAt: null, syncing: false };
  }
}

async function runLocalSyncScript(mode: "pull" | "push"): Promise<{
  ok: boolean;
  error?: string;
  remoteHost?: string;
  syncedAt?: string;
  pushedAt?: string;
  backupName?: string;
  txs?: number;
  accounts?: number;
  changed?: boolean;
}> {
  const status = readLocalSyncStatus();
  if (!status.enabled || !status.remoteHost) {
    return { ok: false, error: "仅支持在本地客户端模式下同步线上账本" };
  }
  if (localSyncInFlight) {
    return { ok: false, error: "正在同步中，请稍候" };
  }
  localSyncInFlight = true;
  try {
    return await withBookLock("real", async () => {
      const pwshExe = Bun.which("pwsh");
      const shellExe = pwshExe || "powershell";
      const childEnv: Record<string, string | undefined> = { ...process.env };
      if (!pwshExe) {
        delete childEnv.PSModulePath;
      }
      const proc = Bun.spawn(
        [shellExe, "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", SYNC_SCRIPT_PATH, "-Mode", mode],
        { cwd: PROJECT_ROOT, env: childEnv, stdout: "pipe", stderr: "pipe" }
      );
      const [stdout, stderr, exitCode] = await Promise.all([
        new Response(proc.stdout).text(),
        new Response(proc.stderr).text(),
        proc.exited
      ]);
      const combined = `${stdout}\n${stderr}`.trim();
      if (exitCode !== 0) {
        const errLines = combined.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
        const alertLine =
          errLines.find((l) => l.includes("[ALERT]") || l.includes("[ERROR]") || l.includes("失败") || l.includes("ERROR")) ||
          stderr.split(/\r?\n/).map((l) => l.trim()).find(Boolean);
        const errMsg = alertLine?.replace(/^\[[^\]]+\]\s*\[[^\]]+\]\s*/, "") || `同步失败 (exit=${exitCode})`;
        console.error(`[local-sync] ${mode} failed (exit=${exitCode}):\n${combined}`);
        return { ok: false, error: errMsg };
      }
      const nextStatus = readLocalSyncStatus();
      if (mode === "push") {
        const bakMatch = stdout.match(/remote backup:\s*([^\s)]+)/);
        return {
          ok: true,
          remoteHost: status.remoteHost!,
          pushedAt: nextStatus.lastPushAt || new Date().toISOString().slice(0, 19).replace("T", " "),
          backupName: bakMatch ? bakMatch[1] : undefined
        };
      }
      const statMatch = stdout.match(/txs=(\d+),\s*accounts=(\d+)/);
      const changed = stdout.includes("changed=True") || !stdout.includes("Remote verified unchanged");
      return {
        ok: true,
        remoteHost: status.remoteHost!,
        syncedAt: nextStatus.lastSyncAt || new Date().toISOString().slice(0, 19).replace("T", " "),
        txs: statMatch ? Number(statMatch[1]) : undefined,
        accounts: statMatch ? Number(statMatch[2]) : undefined,
        changed
      };
    });
  } finally {
    localSyncInFlight = false;
  }
}

if (process.env.P10K_REQUIRE_AUTH === "1" && !isAuthEnabled()) {
  console.error("[FATAL] P10K_REQUIRE_AUTH=1 is set, but P10K_PASSWORD is empty. Refusing to start unprotected.");
  process.exit(1);
}
if (!isLoopbackHost(HOST) && !isAuthEnabled()) {
  console.warn(`[WARN] Listening on ${HOST}:${PORT} without P10K_PASSWORD! Set P10K_PASSWORD before exposing externally.`);
}

function json(data: unknown, status = 200, extraHeaders?: Record<string, string>): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...(extraHeaders ?? {})
    }
  });
}

await getWasm();

const server = Bun.serve({
  hostname: HOST,
  port: PORT,
  idleTimeout: 120,
  async fetch(req) {
    const url = new URL(req.url);
    const pathname = url.pathname;
    const book = normalizeBook(url.searchParams.get("book"));

    try {
      // Static HTML shell (the UI checks /api/auth/status and prompts login when auth is enabled)
      if (req.method === "GET" && (pathname === "/" || pathname === "/index.html")) {
        const html = fs.readFileSync(path.join(PUBLIC_DIR, "index.html"), "utf8");
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
      }

      // Public health check for server reachability probes
      if (req.method === "GET" && pathname === "/api/health") {
        return json({ ok: true, version: APP_VERSION, authEnabled: isAuthEnabled() });
      }

      // Auth status probe
      if (req.method === "GET" && pathname === "/api/auth/status") {
        const auth = await authenticateRequest(req);
        return json({
          authEnabled: isAuthEnabled(),
          authenticated: auth.authenticated,
          via: auth.via,
          deviceId: auth.device?.id ?? null,
          deviceName: auth.device?.name ?? null
        });
      }

      // Password login (Web session cookie OR Android direct device pairing)
      if (req.method === "POST" && pathname === "/api/auth/login") {
        const ip = getClientIp(req);
        const rl = checkRateLimit(ip);
        if (!rl.allowed) {
          return json({ ok: false, error: `登录尝试过于频繁，请 ${rl.retryAfterSec} 秒后再试` }, 429);
        }
        const body = (await req.json().catch(() => ({}))) as {
          password?: string;
          mode?: "web" | "device";
          deviceName?: string;
        };
        if (!verifyMasterPassword(body.password || "")) {
          recordAuthFailure(ip);
          return json({ ok: false, error: "密码错误" }, 401);
        }
        clearAuthFailures(ip);

        if (body.mode === "device") {
          const minted = await mintDeviceToken(body.deviceName || "Android Device");
          return json({ ok: true, ...minted, version: APP_VERSION });
        }
        return json(
          { ok: true, authEnabled: isAuthEnabled() },
          200,
          { "Set-Cookie": createSessionCookieHeader(req) }
        );
      }

      // Redeem one-time QR pairing code (unauthenticated, rate-limited, single-use)
      if (req.method === "POST" && pathname === "/api/auth/pair/redeem") {
        const ip = getClientIp(req);
        const rl = checkRateLimit(ip);
        if (!rl.allowed) {
          return json({ ok: false, error: `尝试过于频繁，请 ${rl.retryAfterSec} 秒后再试` }, 429);
        }
        const body = (await req.json().catch(() => ({}))) as { code?: string; deviceName?: string };
        const res = await redeemPairingTicket(body.code || "", body.deviceName || "Android Device");
        if (!res.ok) {
          recordAuthFailure(ip);
          return json({ ok: false, error: res.error }, 401);
        }
        clearAuthFailures(ip);
        return json({ ok: true, deviceId: res.deviceId, token: res.token, name: res.name, version: APP_VERSION });
      }

      if (req.method === "POST" && pathname === "/api/auth/logout") {
        return json({ ok: true }, 200, { "Set-Cookie": clearSessionCookieHeader() });
      }

      // --- Authentication Gate for all remaining /api/* routes ---
      if (pathname.startsWith("/api/")) {
        const auth = await authenticateRequest(req);
        if (!auth.authenticated) {
          return json({ ok: false, error: "未登录或凭证已失效", code: "UNAUTHORIZED" }, 401);
        }
      }

      // Pairing QR & device management (authenticated)
      if (req.method === "POST" && pathname === "/api/auth/pair") {
        const ticket = createPairingTicket();
        const origin = inferPublicOrigin(req);
        const qrPayload = JSON.stringify({ v: 1, url: origin, code: ticket.code });
        const qrSvg = generateQrSvg(qrPayload);
        return json({ ok: true, url: origin, code: ticket.code, expiresAt: ticket.expiresAt, ttlSec: ticket.ttlSec, qrPayload, qrSvg });
      }

      if (req.method === "GET" && pathname === "/api/auth/devices") {
        return json({ ok: true, devices: listDevices() });
      }

      if (req.method === "POST" && pathname === "/api/auth/devices/revoke") {
        const body = (await req.json()) as { id?: string };
        if (!body.id) return json({ ok: false, error: "缺少设备 ID" }, 400);
        const ok = await revokeDevice(body.id);
        return json({ ok, devices: listDevices() }, ok ? 200 : 404);
      }

      // Mobile snapshot, idempotent sync, period closing & transaction edit/delete endpoints
      if (req.method === "GET" && pathname === "/api/mobile/snapshot") {
        const period = url.searchParams.get("period") || undefined;
        return json({ ok: true, snapshot: await buildMobileSnapshot(book, period) });
      }

      if (req.method === "POST" && pathname === "/api/sync") {
        const body = (await req.json().catch(() => ({}))) as { entries?: MobileSyncEntry[]; period?: string };
        const entries = Array.isArray(body.entries) ? body.entries : [];
        if (entries.length > 500) {
          return json({ ok: false, error: "单次同步最多 500 笔记录" }, 400);
        }
        const res = await syncMobileEntries(entries, book, body.period);
        return json({ ok: true, ...res });
      }

      if (req.method === "POST" && pathname === "/api/ai-memory/sync") {
        const body = (await req.json().catch(() => ({}))) as AiMemorySyncRequest;
        const res = syncAiMemory(body, book);
        return json(res);
      }

      if (req.method === "GET" && pathname === "/api/ai-memory/export") {
        return json(exportAiMemoryForLinger(book));
      }

      if (req.method === "GET" && pathname === "/api/periods") {
        return json({ ok: true, ...loadPeriodsState(book) });
      }

      if (req.method === "POST" && pathname === "/api/periods/close") {
        const body = (await req.json().catch(() => ({}))) as { endDate?: string; label?: string };
        const res = await closePeriod({ endDate: body.endDate || "", label: body.label }, book);
        return json(res, res.ok ? 200 : 400);
      }

      if (req.method === "POST" && pathname === "/api/periods/reopen") {
        const res = await reopenLastPeriod(book);
        return json(res, res.ok ? 200 : 400);
      }

      if (req.method === "POST" && pathname === "/api/tx/update") {
        const body = (await req.json().catch(() => ({}))) as StructuredTxInput & {
          id?: string;
          clientId?: string;
          period?: string;
        };
        if (!body.id && !body.clientId) return json({ ok: false, error: "缺少流水 ID" }, 400);
        const res = await updateTransaction(
          {
            id: body.id || "",
            clientId: body.clientId,
            periodKey: body.period,
            entry: {
              date: body.date,
              type: body.type,
              payee: body.payee,
              memo: body.memo,
              amount: body.amount,
              category: body.category,
              payAccount: body.payAccount
            }
          },
          book
        );
        return json(res, res.ok ? 200 : 400);
      }

      if (req.method === "POST" && pathname === "/api/tx/delete") {
        const body = (await req.json().catch(() => ({}))) as { id?: string; clientId?: string; period?: string };
        if (!body.id && !body.clientId) return json({ ok: false, error: "缺少流水 ID" }, 400);
        const res = await deleteTransaction({ id: body.id || "", clientId: body.clientId, periodKey: body.period }, book);
        return json(res, res.ok ? 200 : 400);
      }

      if (req.method === "GET" && pathname === "/api/local-sync/status") {
        return json({ ok: true, ...readLocalSyncStatus(req) });
      }

      if (req.method === "POST" && pathname === "/api/local-sync/pull") {
        const st = readLocalSyncStatus(req);
        if (!st.enabled) {
          return json({ ok: false, error: "仅支持在本地客户端模式下同步线上账本" }, 403);
        }
        if (st.syncing) {
          return json({ ok: false, error: "正在同步中，请稍候" }, 409);
        }
        const res = await runLocalSyncScript("pull");
        return json(res, res.ok ? 200 : 500);
      }

      if (req.method === "POST" && pathname === "/api/local-sync/push") {
        const st = readLocalSyncStatus(req);
        if (!st.enabled) {
          return json({ ok: false, error: "仅支持在本地客户端模式下推送账本" }, 403);
        }
        if (st.syncing) {
          return json({ ok: false, error: "正在同步中，请稍候" }, 409);
        }
        const body = (await req.json().catch(() => ({}))) as { confirm?: boolean };
        if (body.confirm !== true) {
          return json({ ok: false, error: "请先勾选二次确认后再推送覆盖线上账本" }, 400);
        }
        const res = await runLocalSyncScript("push");
        return json(res, res.ok ? 200 : 500);
      }

      // Desktop 10-K report & ledger APIs
      if (req.method === "GET" && pathname === "/api/report") {
        const period = url.searchParams.get("period") || undefined;
        return json(await buildFullReport(book, period));
      }

      if (req.method === "GET" && pathname === "/api/drill") {
        const rows = (url.searchParams.get("rows") || "").split(",").map((s) => s.trim()).filter(Boolean);
        return json(await drillByRows(rows, book));
      }

      if (req.method === "GET" && pathname === "/api/ledger") {
        const year = url.searchParams.get("year") || "ALL";
        const acc = url.searchParams.get("account") || "ALL";
        const q = (url.searchParams.get("q") || "").trim().toLowerCase();
        const c = await compileLedger(book);
        const items = c.txs
          .filter((tx) => {
            if (year !== "ALL" && !tx.date.startsWith(year)) return false;
            if (acc !== "ALL" && !tx.postings.some((p) => p.account === acc)) return false;
            if (q && !`${tx.payee} ${tx.narration}`.toLowerCase().includes(q)) return false;
            return true;
          })
          .reverse()
          .slice(0, 200)
          .map((tx) => ({
            id: tx.id,
            date: tx.date,
            payee: tx.payee,
            narration: tx.narration,
            sourceId: tx.sourceId,
            amount: Math.round(tx.postings.filter((p) => p.costCny > 0).reduce((s, p) => s + p.costCny, 0) * 100) / 100
          }));
        return json({ total: c.txs.length, items });
      }

      if (req.method === "POST" && pathname === "/api/transactions") {
        const body = (await req.json()) as StructuredTxInput;
        const freezeErr = checkDateFrozen(body.date, book);
        if (freezeErr) return json({ ok: false, error: freezeErr }, 409);
        const built = buildTransactionSnippet(body);
        if (!built.ok) return json({ ok: false, error: built.error }, 400);
        const res = await appendToLedgerFile(monthFileForDate(body.date), built.snippet, book);
        if (!res.ok) return json({ ok: false, errors: res.errors }, 422);
        return json({ ok: true, file: res.file, snippet: built.snippet });
      }

      if (req.method === "POST" && pathname === "/api/import/preview") {
        const inputs: Array<{ fileName: string; content: string }> = [];
        const ct = req.headers.get("content-type") || "";
        if (ct.includes("multipart/form-data")) {
          const fd = await req.formData();
          for (const [, val] of fd.entries()) {
            if (val instanceof File) {
              inputs.push({ fileName: val.name, content: decodeCsvBytes(new Uint8Array(await val.arrayBuffer())) });
            }
          }
        } else {
          const body = (await req.json()) as { files?: Array<{ fileName: string; content: string }>; useSamples?: boolean };
          if (body.useSamples) {
            for (const name of fs.readdirSync(SAMPLES_DIR).sort()) {
              if (!name.endsWith(".csv")) continue;
              inputs.push({ fileName: name, content: decodeCsvBytes(fs.readFileSync(path.join(SAMPLES_DIR, name))) });
            }
          } else if (Array.isArray(body.files)) inputs.push(...body.files);
        }
        return json(previewCsvImports(inputs, await compileLedger(book)));
      }

      if (req.method === "POST" && pathname === "/api/import/commit") {
        const body = (await req.json()) as { drafts: DraftTransaction[] };
        const chosen = (body.drafts || []).filter((d) => d.selected);
        if (chosen.length === 0) return json({ ok: false, error: "未勾选任何记录" }, 400);
        for (const d of chosen) {
          const freezeErr = checkDateFrozen(d.date, book);
          if (freezeErr) return json({ ok: false, error: `导入记录 ${d.date} 被拦截：${freezeErr}` }, 409);
        }

        const byFile = new Map<string, DraftTransaction[]>();
        for (const d of chosen) {
          const mf = monthFileForDate(d.date);
          const arr = byFile.get(mf) ?? [];
          arr.push(d);
          byFile.set(mf, arr);
        }

        const written: Array<{ file: string; count: number }> = [];
        for (const [file, list] of byFile.entries()) {
          list.sort((a, b) => a.date.localeCompare(b.date));
          const snippet = `; 导入批次 (${new Date().toISOString().slice(0, 10)}, ${list.length} 笔)\n` +
            list.map(serializeDraftToBeancount).join("\n\n");
          const res = await appendToLedgerFile(file, snippet, book);
          if (!res.ok) return json({ ok: false, file, errors: res.errors }, 422);
          written.push({ file: res.file, count: list.length });
        }
        return json({ ok: true, count: chosen.length, written });
      }

      if (req.method === "POST" && pathname === "/api/reconcile") {
        const body = (await req.json()) as
          | { kind: "balance"; date: string; account: string; amount: number; currency?: string; commit?: boolean }
          | { kind: "price"; date: string; commodity: string; price: number; quote: string };

        if (body.kind === "price") {
          const line = `${body.date} price ${body.commodity.toUpperCase()} ${Number(body.price).toFixed(4).replace(/\.?0+$/, (m) => (m.startsWith(".") ? ".00" : ""))} ${body.quote.toUpperCase()}`;
          const res = await appendToLedgerFile("prices.beancount", line, book);
          return json(res, res.ok ? 200 : 422);
        }

        const ccy = (body.currency || "CNY").toUpperCase();
        const wasm = await getWasm();
        const files = loadLedgerFiles(book);
        const rel = monthFileForDate(body.date);
        const line = `${body.date} balance ${body.account.padEnd(32)} ${Number(body.amount).toFixed(2)} ${ccy}`;
        const testFiles = { ...files, [rel]: (files[rel] ?? "") + "\n" + line + "\n" };
        const check = wasm.validateMultiFile(testFiles, "main.beancount");
        const balErrs = check.errors.filter((e) => e.message.toLowerCase().includes("balance") || e.message.includes(body.account));

        if (!body.commit) return json({ ok: balErrs.length === 0, line, errors: balErrs });
        const res = await appendToLedgerFile(rel, line, book, { allowBalanceErrors: false });
        return json({ ...res, line }, res.ok ? 200 : 422);
      }

      if (req.method === "GET" && pathname === "/api/rules") return json(loadRules());
      if (req.method === "POST" && pathname === "/api/rules") {
        const body = (await req.json()) as { keyword: string; account: string };
        const kw = (body.keyword || "").trim();
        if (!kw || !body.account) return json({ ok: false, error: "参数不完整" }, 400);
        const cfg = loadRules();
        const existing = cfg.rules.find((r) => r.account === body.account);
        if (existing) { if (!existing.keywords.includes(kw)) existing.keywords.unshift(kw); }
        else cfg.rules.push({ keywords: [kw], account: body.account });
        saveRules(cfg);
        return json({ ok: true, rules: cfg });
      }

      if (req.method === "POST" && pathname === "/api/notes") {
        const body = (await req.json()) as { action?: string; id?: string; category?: string; item?: string; amount?: string; term?: string; note?: string };
        return await withBookLock(book, async () => {
          const np = getNotesPath(book);
          const list = fs.existsSync(np) ? JSON.parse(fs.readFileSync(np, "utf8")) : [];
          if (body.action === "delete" && body.id) {
            const next = list.filter((x: { id: string }) => x.id !== body.id);
            fs.writeFileSync(np, JSON.stringify(next, null, 2) + "\n", "utf8");
            return json({ ok: true, notes: next });
          }
          const item = (body.item || "").trim();
          if (!item) return json({ ok: false, error: "项目名称不能为空" }, 400);
          list.push({
            id: `NOTE-${Date.now().toString().slice(-5)}`,
            category: (body.category || "表外事项").trim(),
            item,
            amount: (body.amount || "—").trim(),
            term: (body.term || "—").trim(),
            note: (body.note || "").trim()
          });
          fs.writeFileSync(np, JSON.stringify(list, null, 2) + "\n", "utf8");
          return json({ ok: true, notes: list });
        });
      }

      if (req.method === "GET" && pathname === "/api/files") {
        const name = url.searchParams.get("name");
        const files = loadLedgerFiles(book);
        if (name) {
          if (!(name in files)) return json({ error: "Not found" }, 404);
          return json({ name, content: files[name] });
        }
        return json({ files: Object.keys(files).sort() });
      }

      if (req.method === "POST" && pathname === "/api/bql") {
        const body = (await req.json()) as { query: string };
        return json(await runBql(body.query || "BALANCES", book));
      }

      return json({ error: "Not found" }, 404);
    } catch (err) {
      return json({ ok: false, error: err instanceof Error ? err.message : String(err) }, 500);
    }
  }
});

console.log(`personal-10k listening on http://${HOST}:${server.port} (auth=${isAuthEnabled() ? "ON" : "OFF"})`);
