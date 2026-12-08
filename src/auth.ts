import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { PROJECT_ROOT } from "./engine";

export interface PairedDevice {
  id: string;
  name: string;
  tokenHash: string;
  createdAt: string;
  lastSeenAt: string;
  revoked?: boolean;
}

interface AuthStore {
  signingSecret: string;
  devices: PairedDevice[];
}

interface PairingTicket {
  code: string;
  expiresAt: number;
}

const DATA_DIR = path.resolve(process.env.P10K_DATA_DIR || path.join(PROJECT_ROOT, "data"));
const AUTH_STORE_PATH = path.join(DATA_DIR, "auth.json");
const SESSION_COOKIE = "p10k_sess";
const SESSION_TTL_MS = 1000 * 60 * 60 * 24 * 30; // 30 days
const PAIRING_TTL_MS = 1000 * 60 * 5; // 5 minutes
const RATE_WINDOW_MS = 1000 * 60 * 15; // 15 minutes
const RATE_MAX_FAILS = 10;

const pairingTickets = new Map<string, PairingTicket>();
const rateFails = new Map<string, number[]>();

let storeLock: Promise<void> = Promise.resolve();
function withStoreLock<T>(fn: () => T): Promise<T> {
  const next = storeLock.then(() => fn());
  storeLock = next.then(
    () => undefined,
    () => undefined
  );
  return next;
}

function sha256Hex(input: string): string {
  return crypto.createHash("sha256").update(input, "utf8").digest("hex");
}

function safeEqual(a: string, b: string): boolean {
  const ba = Buffer.from(a, "utf8");
  const bb = Buffer.from(b, "utf8");
  if (ba.length !== bb.length) return false;
  return crypto.timingSafeEqual(ba, bb);
}

function getConfiguredPassword(): string {
  return (process.env.P10K_PASSWORD || "").trim();
}

export function isAuthEnabled(): boolean {
  return getConfiguredPassword().length > 0;
}

export function isLoopbackHost(host: string): boolean {
  return host === "127.0.0.1" || host === "localhost" || host === "::1";
}

function loadStore(): AuthStore {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  if (fs.existsSync(AUTH_STORE_PATH)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(AUTH_STORE_PATH, "utf8")) as Partial<AuthStore>;
      if (parsed.signingSecret && Array.isArray(parsed.devices)) {
        return { signingSecret: parsed.signingSecret, devices: parsed.devices };
      }
    } catch {
      // fall through to regenerate
    }
  }
  const fresh: AuthStore = {
    signingSecret: (process.env.P10K_SECRET || "").trim() || crypto.randomBytes(32).toString("hex"),
    devices: []
  };
  saveStore(fresh);
  return fresh;
}

function saveStore(store: AuthStore): void {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  const tmp = `${AUTH_STORE_PATH}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(store, null, 2) + "\n", { encoding: "utf8", mode: 0o600 });
  fs.renameSync(tmp, AUTH_STORE_PATH);
}

function getSigningSecret(): string {
  const envSecret = (process.env.P10K_SECRET || "").trim();
  if (envSecret) return envSecret;
  return loadStore().signingSecret;
}

export function getClientIp(req: Request): string {
  const fwd = req.headers.get("x-forwarded-for");
  if (fwd) return fwd.split(",")[0].trim();
  const realIp = req.headers.get("x-real-ip");
  if (realIp) return realIp.trim();
  return "local";
}

export function checkRateLimit(ip: string): { allowed: boolean; retryAfterSec?: number } {
  const now = Date.now();
  const recent = (rateFails.get(ip) ?? []).filter((ts) => now - ts < RATE_WINDOW_MS);
  if (recent.length === 0) rateFails.delete(ip);
  else rateFails.set(ip, recent);
  if (recent.length >= RATE_MAX_FAILS) {
    const oldest = recent[0];
    return { allowed: false, retryAfterSec: Math.max(1, Math.ceil((RATE_WINDOW_MS - (now - oldest)) / 1000)) };
  }
  return { allowed: true };
}

export function recordAuthFailure(ip: string): void {
  const now = Date.now();
  const recent = (rateFails.get(ip) ?? []).filter((ts) => now - ts < RATE_WINDOW_MS);
  recent.push(now);
  rateFails.set(ip, recent);
}

export function clearAuthFailures(ip: string): void {
  rateFails.delete(ip);
}

export function verifyMasterPassword(candidate: string): boolean {
  const expected = getConfiguredPassword();
  if (!expected) return true;
  return safeEqual(sha256Hex(candidate || ""), sha256Hex(expected));
}

function parseCookies(req: Request): Record<string, string> {
  const out: Record<string, string> = {};
  const raw = req.headers.get("cookie") || "";
  for (const part of raw.split(";")) {
    const idx = part.indexOf("=");
    if (idx <= 0) continue;
    out[part.slice(0, idx).trim()] = decodeURIComponent(part.slice(idx + 1).trim());
  }
  return out;
}

export function createSessionCookieHeader(req: Request): string {
  const exp = Date.now() + SESSION_TTL_MS;
  const nonce = crypto.randomBytes(12).toString("hex");
  const payload = `${exp}.${nonce}`;
  const sig = crypto.createHmac("sha256", getSigningSecret()).update(payload).digest("hex");
  const val = `${payload}.${sig}`;
  const proto = req.headers.get("x-forwarded-proto") || new URL(req.url).protocol.replace(":", "");
  const secure = proto === "https" ? "; Secure" : "";
  return `${SESSION_COOKIE}=${encodeURIComponent(val)}; HttpOnly; SameSite=Lax; Path=/; Max-Age=${Math.floor(SESSION_TTL_MS / 1000)}${secure}`;
}

export function clearSessionCookieHeader(): string {
  return `${SESSION_COOKIE}=; HttpOnly; SameSite=Lax; Path=/; Max-Age=0`;
}

function verifySessionCookie(req: Request): boolean {
  const cookies = parseCookies(req);
  const raw = cookies[SESSION_COOKIE];
  if (!raw) return false;
  const parts = raw.split(".");
  if (parts.length !== 3) return false;
  const [expStr, nonce, sig] = parts;
  const exp = Number(expStr);
  if (!Number.isFinite(exp) || Date.now() > exp) return false;
  const expected = crypto.createHmac("sha256", getSigningSecret()).update(`${expStr}.${nonce}`).digest("hex");
  return safeEqual(sig, expected);
}

export async function mintDeviceToken(deviceName: string): Promise<{ deviceId: string; token: string; name: string }> {
  const cleanName = (deviceName || "Android Device").trim().slice(0, 60) || "Android Device";
  const deviceId = `dev_${crypto.randomBytes(6).toString("hex")}`;
  const token = `p10k_${crypto.randomBytes(32).toString("hex")}`;
  const tokenHash = sha256Hex(token);
  const now = new Date().toISOString();

  await withStoreLock(() => {
    const store = loadStore();
    store.devices.push({
      id: deviceId,
      name: cleanName,
      tokenHash,
      createdAt: now,
      lastSeenAt: now
    });
    saveStore(store);
  });

  return { deviceId, token, name: cleanName };
}

async function verifyBearerDeviceToken(token: string): Promise<PairedDevice | null> {
  if (!token) return null;
  const hash = sha256Hex(token);
  let matched: PairedDevice | null = null;
  await withStoreLock(() => {
    const store = loadStore();
    const dev = store.devices.find((d) => !d.revoked && safeEqual(d.tokenHash, hash));
    if (dev) {
      const now = new Date().toISOString();
      // Update lastSeenAt at most once per minute to avoid excessive disk writes
      if (Date.now() - Date.parse(dev.lastSeenAt || "1970-01-01") > 60_000) {
        dev.lastSeenAt = now;
        saveStore(store);
      }
      matched = { ...dev };
    }
  });
  return matched;
}

export async function authenticateRequest(req: Request): Promise<{
  authenticated: boolean;
  via: "open" | "cookie" | "device" | "none";
  device?: PairedDevice;
}> {
  const authHeader = req.headers.get("authorization") || "";
  if (authHeader.toLowerCase().startsWith("bearer ")) {
    const token = authHeader.slice(7).trim();
    const dev = await verifyBearerDeviceToken(token);
    if (dev) return { authenticated: true, via: "device", device: dev };
    if (isAuthEnabled()) return { authenticated: false, via: "none" };
  }

  if (!isAuthEnabled()) {
    return { authenticated: true, via: "open" };
  }

  if (verifySessionCookie(req)) {
    return { authenticated: true, via: "cookie" };
  }

  return { authenticated: false, via: "none" };
}

export function createPairingTicket(): { code: string; expiresAt: string; ttlSec: number } {
  const now = Date.now();
  for (const [k, v] of pairingTickets.entries()) {
    if (v.expiresAt <= now) pairingTickets.delete(k);
  }
  const code = crypto.randomBytes(20).toString("hex");
  const expiresAt = now + PAIRING_TTL_MS;
  pairingTickets.set(code, { code, expiresAt });
  return { code, expiresAt: new Date(expiresAt).toISOString(), ttlSec: Math.floor(PAIRING_TTL_MS / 1000) };
}

export async function redeemPairingTicket(
  code: string,
  deviceName: string
): Promise<{ ok: true; deviceId: string; token: string; name: string } | { ok: false; error: string }> {
  const clean = (code || "").trim();
  const ticket = pairingTickets.get(clean);
  if (!ticket) return { ok: false, error: "配对码无效或已被使用" };
  pairingTickets.delete(clean); // single-use: burn immediately
  if (Date.now() > ticket.expiresAt) return { ok: false, error: "配对码已过期，请在网页端刷新二维码" };
  const minted = await mintDeviceToken(deviceName);
  return { ok: true, ...minted };
}

export function listDevices(): Array<{ id: string; name: string; createdAt: string; lastSeenAt: string; revoked: boolean }> {
  const store = loadStore();
  return store.devices
    .map((d) => ({
      id: d.id,
      name: d.name,
      createdAt: d.createdAt,
      lastSeenAt: d.lastSeenAt,
      revoked: Boolean(d.revoked)
    }))
    .reverse();
}

export async function revokeDevice(deviceId: string): Promise<boolean> {
  let found = false;
  await withStoreLock(() => {
    const store = loadStore();
    const dev = store.devices.find((d) => d.id === deviceId);
    if (dev) {
      dev.revoked = true;
      saveStore(store);
      found = true;
    }
  });
  return found;
}

export function inferPublicOrigin(req: Request): string {
  const explicit = (process.env.P10K_PUBLIC_URL || "").trim().replace(/\/+$/, "");
  if (explicit) return explicit;
  const proto = req.headers.get("x-forwarded-proto") || new URL(req.url).protocol.replace(":", "");
  const host = req.headers.get("x-forwarded-host") || req.headers.get("host") || new URL(req.url).host;
  return `${proto}://${host}`;
}
