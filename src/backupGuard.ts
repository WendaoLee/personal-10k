import fs from "node:fs";
import path from "node:path";
import { getWasm } from "./engine";

/**
 * Anti-ransomware & ledger integrity circuit breaker.
 * Validates a staged ledger directory (pulled from remote server) against Beancount/rustledger
 * rules AND compares against the current local ledger to reject catastrophic deletion or tampering.
 *
 * Usage:
 *   bun src/backupGuard.ts --staged <dir> [--current <dir>] [--allow-shrink]
 */

function parseArgs(argv: string[]) {
  const out: Record<string, string | boolean> = {};
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === "--allow-shrink") {
      out.allowShrink = true;
    } else if (a.startsWith("--") && i + 1 < argv.length) {
      out[a.slice(2)] = argv[++i];
    }
  }
  return out;
}

function loadBeancountTree(rootDir: string): Record<string, string> {
  const files: Record<string, string> = {};
  if (!fs.existsSync(rootDir)) return files;
  const walk = (dir: string) => {
    for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, ent.name);
      if (ent.isDirectory()) walk(full);
      else if (ent.name.endsWith(".beancount")) {
        const rel = path.relative(rootDir, full).replace(/\\/g, "/");
        files[rel] = fs.readFileSync(full, "utf8");
      }
    }
  };
  walk(rootDir);
  return files;
}

async function inspectDir(dir: string) {
  const wasm = await getWasm();
  const files = loadBeancountTree(dir);
  const fileNames = Object.keys(files).sort();
  if (!files["main.beancount"] || !files["accounts.beancount"] || !files["opening.beancount"]) {
    return {
      ok: false,
      reason: `缺少核心账本文件 (found=${fileNames.join(",") || "none"})`,
      fileCount: fileNames.length,
      txCount: 0,
      accountCount: 0,
      errors: [] as string[]
    };
  }

  // Reject binary / encrypted / null-byte garbage (classic ransomware indicator)
  for (const [name, content] of Object.entries(files)) {
    if (content.includes("\u0000")) {
      return {
        ok: false,
        reason: `文件 ${name} 含非法空字节，疑似损坏或被加密`,
        fileCount: fileNames.length,
        txCount: 0,
        accountCount: 0,
        errors: [] as string[]
      };
    }
  }

  const v = wasm.validateMultiFile(files, "main.beancount");
  const p = wasm.parseMultiFile(files, "main.beancount");
  const directives = p.ledger?.directives ?? [];
  const txCount = directives.filter((d) => d.type === "transaction").length;
  const accountCount = directives.filter((d) => d.type === "open").length;

  if (!v.valid || v.errors.length > 0) {
    return {
      ok: false,
      reason: `rustledger 试算校验失败 (${v.errors.length} 个错误)`,
      fileCount: fileNames.length,
      txCount,
      accountCount,
      errors: v.errors.slice(0, 5).map((e) => e.message)
    };
  }

  if (txCount < 1 || accountCount < 5) {
    return {
      ok: false,
      reason: `账本内容异常偏少 (txCount=${txCount}, accountCount=${accountCount})`,
      fileCount: fileNames.length,
      txCount,
      accountCount,
      errors: [] as string[]
    };
  }

  return { ok: true, reason: "OK", fileCount: fileNames.length, txCount, accountCount, errors: [] as string[] };
}

const args = parseArgs(process.argv.slice(2));
const stagedDir = String(args.staged || "");
const currentDir = String(args.current || "");
const allowShrink = Boolean(args.allowShrink);

if (!stagedDir) {
  console.error(JSON.stringify({ ok: false, reason: "Missing --staged <dir>" }));
  process.exit(2);
}

const staged = await inspectDir(stagedDir);
if (!staged.ok) {
  console.error(JSON.stringify({ ok: false, stage: "validate", ...staged }));
  process.exit(1);
}

let currentSummary: Awaited<ReturnType<typeof inspectDir>> | null = null;
if (currentDir && fs.existsSync(path.join(currentDir, "main.beancount"))) {
  currentSummary = await inspectDir(currentDir);
  if (currentSummary.ok && !allowShrink) {
    // Circuit breaker: refuse if remote mysteriously lost transactions or accounts compared to local
    if (staged.txCount < currentSummary.txCount) {
      console.error(
        JSON.stringify({
          ok: false,
          stage: "shrink_guard",
          reason: `熔断拦截：远端交易数 (${staged.txCount}) 少于本地现有 (${currentSummary.txCount})，疑似远端被篡改或误删。如确认需强制覆盖，请使用 -Force 参数。`,
          staged,
          current: currentSummary
        })
      );
      process.exit(1);
    }
    if (staged.accountCount < currentSummary.accountCount) {
      console.error(
        JSON.stringify({
          ok: false,
          stage: "shrink_guard",
          reason: `熔断拦截：远端科目数 (${staged.accountCount}) 少于本地现有 (${currentSummary.accountCount})`,
          staged,
          current: currentSummary
        })
      );
      process.exit(1);
    }
  }
}

console.log(
  JSON.stringify({
    ok: true,
    staged: { files: staged.fileCount, txs: staged.txCount, accounts: staged.accountCount },
    current: currentSummary ? { files: currentSummary.fileCount, txs: currentSummary.txCount, accounts: currentSummary.accountCount } : null
  })
);
