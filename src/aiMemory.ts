import fs from "node:fs";
import path from "node:path";
import { Database } from "bun:sqlite";
import { type BookKey, getLedgerDir } from "./engine";

export const FINANCE_MEMORY_SECTIONS = [
  { key: "persona", title: "Persona", label: "人格与相处默契", limit: 15 },
  { key: "experiences", title: "Experiences", label: "共同经历与踩坑教训", limit: 25 },
  { key: "profile", title: "Profile", label: "个人与家庭概况", limit: 12 },
  { key: "accounts_and_rules", title: "Accounts And Rules", label: "账户习惯与记账口径", limit: 20 },
  { key: "income_and_career", title: "Income And Career", label: "收入结构与职业背景", limit: 10 },
  { key: "goals_and_risk", title: "Goals And Risk", label: "理财目标与风险偏好", limit: 12 },
  { key: "milestones", title: "Milestones", label: "关键财务节点", limit: 20 }
] as const;

export type FinanceMemorySectionKey = (typeof FINANCE_MEMORY_SECTIONS)[number]["key"];

export interface UserMemoryEntry {
  text: string;
  date: string;
}

export type UserMemorySections = Record<FinanceMemorySectionKey, UserMemoryEntry[]>;

export interface AiSessionFactSyncDto {
  id: string;
  sourceId: string;
  factDate: string;
  factKind: string; // lesson | experience | persona | decision | event
  text: string;
  entitiesJson?: string;
  createdAt: number;
  updatedAt: number;
  deletedAt?: number | null;
}

export interface AiWikiPageSyncDto {
  pageKey: string; // e.g. persona/jingjing, lessons/bookkeeping-mistakes, topics/insurance
  type: string; // persona | lesson | topic | project
  title: string;
  aliasesJson?: string;
  summary: string;
  body: string;
  updatedAt: number;
  deletedAt?: number | null;
}

export interface AiTurnTraceSyncDto {
  id: string;
  sessionId: string;
  assistantMsgId: string;
  userPromptPreview: string;
  modelUsed: string;
  rounds: number;
  toolCallsJson: string;
  proposedCount: number;
  acceptedCount: number;
  rejectedDraftsJson: string;
  renderedDraftCount: number;
  renderStatus: string;
  renderNote: string;
  errorMessage: string;
  durationMs: number;
  createdAt: number;
  updatedAt: number;
}

export interface UserMemorySnapshotDto {
  version: number;
  reason: string;
  createdAt: number;
  sections: UserMemorySections;
}

export interface UserMemorySyncPayload {
  version: number;
  updatedAt: number;
  reason?: string;
  sections: Partial<Record<string, UserMemoryEntry[]>>;
}

export interface AiMessageSyncDto {
  id: string;
  seq: number;
  role: string;
  text: string;
  reasoning?: string | null;
  modelUsed?: string | null;
  docNamesJson?: string;
  imageCount?: number;
  draftsJson?: string;
  citationsJson?: string;
  isError?: boolean;
  createdAt: number;
}

export interface AiSessionSyncDto {
  id: string;
  title: string;
  summary: string;
  sessionDate: string;
  turnCount: number;
  memoryDistilledAt?: number | null;
  createdAt: number;
  updatedAt: number;
  deletedAt?: number | null;
  messages: AiMessageSyncDto[];
}

export interface AiMemorySyncRequest {
  since?: number;
  sessions?: AiSessionSyncDto[];
  userMemory?: UserMemorySyncPayload | null;
  facts?: AiSessionFactSyncDto[];
  wikiPages?: AiWikiPageSyncDto[];
  traces?: AiTurnTraceSyncDto[];
}

export interface AiMemorySyncResponse {
  ok: true;
  serverTime: number;
  sessions: AiSessionSyncDto[];
  userMemory: {
    version: number;
    updatedAt: number;
    sections: UserMemorySections;
    snapshots: UserMemorySnapshotDto[];
  };
  facts: AiSessionFactSyncDto[];
  wikiPages: AiWikiPageSyncDto[];
  traces: AiTurnTraceSyncDto[];
}

export function emptyFinanceMemorySections(): UserMemorySections {
  return {
    persona: [],
    experiences: [],
    profile: [],
    accounts_and_rules: [],
    income_and_career: [],
    goals_and_risk: [],
    milestones: []
  };
}

export function sanitizeMemorySections(raw: unknown): UserMemorySections {
  const out = emptyFinanceMemorySections();
  if (!raw || typeof raw !== "object") return out;
  const obj = raw as Record<string, unknown>;
  for (const sec of FINANCE_MEMORY_SECTIONS) {
    const arr = obj[sec.key];
    if (!Array.isArray(arr)) continue;
    const cleaned: UserMemoryEntry[] = [];
    for (const item of arr) {
      if (!item || typeof item !== "object") continue;
      const rec = item as Record<string, unknown>;
      const text = String(rec.text ?? "").replace(/\s+/g, " ").trim().slice(0, 220);
      const date = String(rec.date ?? "").trim().slice(0, 20);
      if (text) cleaned.push({ text, date });
      if (cleaned.length >= sec.limit) break;
    }
    out[sec.key] = cleaned;
  }
  return out;
}

export function renderFinanceMemoryMarkdown(sections: UserMemorySections, version: number): string {
  const body = FINANCE_MEMORY_SECTIONS.map((sec) => {
    const list = sections[sec.key] || [];
    const lines = list.length
      ? list.map((e) => (e.date ? `- ${e.text} [${e.date}].` : `- ${e.text}.`)).join("\n")
      : "_暂无记录_";
    return `## ${sec.title} (${sec.label})\n\n${lines}`;
  }).join("\n\n");

  return [
    "---",
    'okf_version: "0.2"',
    'type: "personal_finance_user_memory"',
    'status: "stable"',
    `version: ${version}`,
    "---",
    "",
    "# Personal Finance Memory (鲸鲸长期记忆)",
    "",
    body,
    ""
  ].join("\n");
}

// Linger's zero-embedding tokenizer: English/numeric words + CJK bigrams with `t_` FTS5-safe prefix.
export function tokenizeLinger(input: string): string[] {
  const text = String(input ?? "").toLowerCase();
  const tokens: string[] = [];
  for (const m of text.matchAll(/[a-z0-9][a-z0-9._-]*/gu)) {
    tokens.push(m[0]);
  }
  for (const m of text.matchAll(/[\u4e00-\u9fff]+/gu)) {
    const run = m[0];
    if (run.length === 1) {
      tokens.push(run);
    } else {
      for (let i = 0; i < run.length - 1; i++) {
        tokens.push(run.slice(i, i + 2));
      }
    }
  }
  return tokens;
}

function encodeFtsTokens(tokens: string[]): string {
  return tokens.map((t) => `t_${t.replace(/[^a-z0-9\u4e00-\u9fff]/gu, "_")}`).join(" ");
}

const dbCache = new Map<string, Database>();

function memoryDirForBook(book: BookKey): string {
  const dir = path.join(getLedgerDir(book), "ai-memory");
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function getAiMemoryDb(book: BookKey): Database {
  const dir = memoryDirForBook(book);
  const dbPath = path.join(dir, "memory.sqlite");
  const existing = dbCache.get(dbPath);
  if (existing) return existing;

  const db = new Database(dbPath, { create: true });
  db.exec("PRAGMA busy_timeout = 8000;");
  db.exec("PRAGMA journal_mode = WAL;");
  db.exec("PRAGMA foreign_keys = ON;");

  db.exec(`
    CREATE TABLE IF NOT EXISTS ai_sessions (
      id TEXT PRIMARY KEY,
      title TEXT NOT NULL,
      summary TEXT NOT NULL DEFAULT '',
      session_date TEXT NOT NULL,
      turn_count INTEGER NOT NULL DEFAULT 0,
      memory_distilled_at INTEGER,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL,
      deleted_at INTEGER
    );

    CREATE INDEX IF NOT EXISTS idx_ai_sessions_updated ON ai_sessions(updated_at);

    CREATE TABLE IF NOT EXISTS ai_messages (
      id TEXT PRIMARY KEY,
      session_id TEXT NOT NULL,
      seq INTEGER NOT NULL,
      role TEXT NOT NULL,
      text TEXT NOT NULL,
      reasoning TEXT,
      model_used TEXT,
      doc_names_json TEXT NOT NULL DEFAULT '[]',
      image_count INTEGER NOT NULL DEFAULT 0,
      drafts_json TEXT NOT NULL DEFAULT '[]',
      citations_json TEXT NOT NULL DEFAULT '[]',
      is_error INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL,
      FOREIGN KEY (session_id) REFERENCES ai_sessions(id) ON DELETE CASCADE
    );

    CREATE INDEX IF NOT EXISTS idx_ai_messages_session_seq ON ai_messages(session_id, seq);

    CREATE TABLE IF NOT EXISTS ai_chunks (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      session_id TEXT NOT NULL,
      turn_idx INTEGER NOT NULL,
      heading TEXT NOT NULL,
      body TEXT NOT NULL,
      heading_tokens TEXT NOT NULL,
      body_tokens TEXT NOT NULL,
      FOREIGN KEY (session_id) REFERENCES ai_sessions(id) ON DELETE CASCADE
    );

    CREATE VIRTUAL TABLE IF NOT EXISTS ai_chunks_fts USING fts5(
      heading_tokens,
      body_tokens,
      content='ai_chunks',
      content_rowid='id',
      tokenize='unicode61'
    );

    CREATE TRIGGER IF NOT EXISTS ai_chunks_ai AFTER INSERT ON ai_chunks BEGIN
      INSERT INTO ai_chunks_fts(rowid, heading_tokens, body_tokens)
      VALUES (new.id, new.heading_tokens, new.body_tokens);
    END;

    CREATE TRIGGER IF NOT EXISTS ai_chunks_ad AFTER DELETE ON ai_chunks BEGIN
      INSERT INTO ai_chunks_fts(ai_chunks_fts, rowid, heading_tokens, body_tokens)
      VALUES ('delete', old.id, old.heading_tokens, old.body_tokens);
    END;

    CREATE TABLE IF NOT EXISTS user_memory_state (
      id INTEGER PRIMARY KEY CHECK (id = 1),
      version INTEGER NOT NULL DEFAULT 0,
      sections_json TEXT NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS user_memory_snapshots (
      version INTEGER PRIMARY KEY,
      sections_json TEXT NOT NULL,
      reason TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS ai_session_facts (
      id TEXT PRIMARY KEY,
      source_id TEXT NOT NULL DEFAULT '',
      fact_date TEXT NOT NULL,
      fact_kind TEXT NOT NULL DEFAULT 'experience',
      text TEXT NOT NULL,
      entities_json TEXT NOT NULL DEFAULT '[]',
      text_tokens TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL,
      deleted_at INTEGER
    );

    CREATE INDEX IF NOT EXISTS idx_ai_facts_updated ON ai_session_facts(updated_at);
    CREATE INDEX IF NOT EXISTS idx_ai_facts_kind ON ai_session_facts(fact_kind);

    CREATE TABLE IF NOT EXISTS ai_wiki_pages (
      page_key TEXT PRIMARY KEY,
      type TEXT NOT NULL DEFAULT 'topic',
      title TEXT NOT NULL,
      aliases_json TEXT NOT NULL DEFAULT '[]',
      summary TEXT NOT NULL DEFAULT '',
      body TEXT NOT NULL DEFAULT '',
      heading_tokens TEXT NOT NULL DEFAULT '',
      body_tokens TEXT NOT NULL DEFAULT '',
      updated_at INTEGER NOT NULL,
      deleted_at INTEGER
    );

    CREATE INDEX IF NOT EXISTS idx_ai_wiki_updated ON ai_wiki_pages(updated_at);

    CREATE TABLE IF NOT EXISTS ai_turn_traces (
      id TEXT PRIMARY KEY,
      session_id TEXT NOT NULL,
      assistant_msg_id TEXT NOT NULL,
      user_prompt_preview TEXT NOT NULL DEFAULT '',
      model_used TEXT NOT NULL DEFAULT '',
      rounds INTEGER NOT NULL DEFAULT 1,
      tool_calls_json TEXT NOT NULL DEFAULT '[]',
      proposed_count INTEGER NOT NULL DEFAULT 0,
      accepted_count INTEGER NOT NULL DEFAULT 0,
      rejected_drafts_json TEXT NOT NULL DEFAULT '[]',
      rendered_draft_count INTEGER NOT NULL DEFAULT -1,
      render_status TEXT NOT NULL DEFAULT 'no_drafts',
      render_note TEXT NOT NULL DEFAULT '',
      error_message TEXT NOT NULL DEFAULT '',
      duration_ms INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_ai_traces_session ON ai_turn_traces(session_id, created_at DESC);
    CREATE INDEX IF NOT EXISTS idx_ai_traces_updated ON ai_turn_traces(updated_at DESC);
  `);

  dbCache.set(dbPath, db);
  return db;
}

function writeUserMemoryMarkdownFile(book: BookKey, sections: UserMemorySections, version: number): void {
  try {
    const md = renderFinanceMemoryMarkdown(sections, version);
    const rootDir = memoryDirForBook(book);
    // Keep legacy user-memory.md AND Linger-aligned memory/me/memory.md
    for (const target of [
      path.join(rootDir, "user-memory.md"),
      path.join(rootDir, "memory", "me", "memory.md")
    ]) {
      fs.mkdirSync(path.dirname(target), { recursive: true });
      const tmp = `${target}.tmp`;
      fs.writeFileSync(tmp, md, "utf8");
      fs.renameSync(tmp, target);
    }
  } catch {
    // Non-fatal: SQLite remains source of truth
  }
}

function writeWikiMarkdownFiles(book: BookKey, pages: AiWikiPageSyncDto[]): void {
  try {
    const wikiRoot = path.join(memoryDirForBook(book), "wiki");
    fs.mkdirSync(wikiRoot, { recursive: true });
    const active = pages.filter((p) => !p.deletedAt);

    for (const p of pages) {
      const safeRel = p.pageKey.replace(/[^a-zA-Z0-9/_-]/g, "_").replace(/^\/+/, "").replace(/\.\.+/g, "_");
      if (!safeRel) continue;
      const mdPath = path.join(wikiRoot, `${safeRel}.md`);
      if (p.deletedAt) {
        if (fs.existsSync(mdPath)) fs.unlinkSync(mdPath);
        continue;
      }
      fs.mkdirSync(path.dirname(mdPath), { recursive: true });
      const frontmatter = [
        "---",
        'okf_version: "0.2"',
        `type: "${p.type}"`,
        `title: "${p.title.replace(/"/g, '\\"')}"`,
        `updated: "${new Date(p.updatedAt).toISOString().slice(0, 10)}"`,
        "---",
        "",
        `# ${p.title}`,
        "",
        p.summary ? `> ${p.summary}\n` : "",
        p.body || "",
        ""
      ].join("\n");
      const tmp = `${mdPath}.tmp`;
      fs.writeFileSync(tmp, frontmatter, "utf8");
      fs.renameSync(tmp, mdPath);
    }

    const indexLines = [
      "---",
      'okf_version: "0.2"',
      'type: "index"',
      "---",
      "",
      "# Jingjing Personal Finance Wiki",
      "",
      ...active.map((p) => `- [${p.title}](${p.pageKey}.md) (${p.type})`),
      ""
    ].join("\n");
    const idxPath = path.join(wikiRoot, "index.md");
    fs.writeFileSync(`${idxPath}.tmp`, indexLines, "utf8");
    fs.renameSync(`${idxPath}.tmp`, idxPath);
  } catch {
    // Non-fatal
  }
}

function rebuildSessionChunks(db: Database, session: AiSessionSyncDto): void {
  db.prepare("DELETE FROM ai_chunks WHERE session_id = ?").run(session.id);
  if (session.deletedAt) return;

  const ins = db.prepare(
    "INSERT INTO ai_chunks (session_id, turn_idx, heading, body, heading_tokens, body_tokens) VALUES (?, ?, ?, ?, ?, ?)"
  );

  const headerText = [session.title, session.summary].filter(Boolean).join(" ");
  if (headerText.trim()) {
    const hTok = encodeFtsTokens(tokenizeLinger(headerText));
    ins.run(session.id, 0, session.title, session.summary, hTok, hTok);
  }

  let turnIdx = 1;
  const sorted = [...session.messages].sort((a, b) => a.seq - b.seq);
  let i = 0;
  while (i < sorted.length) {
    const m = sorted[i];
    if (m.role === "user") {
      const next = sorted[i + 1];
      const hasReply = next && next.role === "assistant" && !next.isError;
      const body = hasReply ? `【你】${m.text}\n\n【AI】${next.text}` : `【你】${m.text}`;
      const heading = `${session.title} · 第 ${turnIdx} 轮`;
      ins.run(
        session.id,
        turnIdx,
        heading,
        body,
        encodeFtsTokens(tokenizeLinger(heading)),
        encodeFtsTokens(tokenizeLinger(body))
      );
      turnIdx++;
      i += hasReply ? 2 : 1;
    } else {
      if (!m.isError && m.text.trim()) {
        const heading = `${session.title} · 第 ${turnIdx} 轮`;
        const body = `【AI】${m.text}`;
        ins.run(
          session.id,
          turnIdx,
          heading,
          body,
          encodeFtsTokens(tokenizeLinger(heading)),
          encodeFtsTokens(tokenizeLinger(body))
        );
        turnIdx++;
      }
      i++;
    }
  }
}

function loadUserMemoryState(db: Database): {
  version: number;
  updatedAt: number;
  sections: UserMemorySections;
  snapshots: UserMemorySnapshotDto[];
} {
  const row = db
    .prepare("SELECT version, sections_json, updated_at FROM user_memory_state WHERE id = 1")
    .get() as { version: number; sections_json: string; updated_at: number } | null;

  let version = 0;
  let updatedAt = 0;
  let sections = emptyFinanceMemorySections();

  if (row) {
    version = row.version;
    updatedAt = row.updated_at;
    try {
      sections = sanitizeMemorySections(JSON.parse(row.sections_json));
    } catch {
      sections = emptyFinanceMemorySections();
    }
  }

  const snapRows = db
    .prepare("SELECT version, sections_json, reason, created_at FROM user_memory_snapshots ORDER BY version DESC LIMIT 30")
    .all() as { version: number; sections_json: string; reason: string; created_at: number }[];

  const snapshots: UserMemorySnapshotDto[] = snapRows.map((s) => {
    let parsed = emptyFinanceMemorySections();
    try {
      parsed = sanitizeMemorySections(JSON.parse(s.sections_json));
    } catch {}
    return {
      version: s.version,
      reason: s.reason || "",
      createdAt: s.created_at,
      sections: parsed
    };
  });

  return { version, updatedAt, sections, snapshots };
}

function loadSessionsSince(db: Database, sinceMs: number): AiSessionSyncDto[] {
  const rows = db
    .prepare(
      `SELECT id, title, summary, session_date, turn_count, memory_distilled_at, created_at, updated_at, deleted_at
       FROM ai_sessions
       WHERE updated_at > ?
       ORDER BY updated_at DESC
       LIMIT 200`
    )
    .all(sinceMs) as {
    id: string;
    title: string;
    summary: string;
    session_date: string;
    turn_count: number;
    memory_distilled_at: number | null;
    created_at: number;
    updated_at: number;
    deleted_at: number | null;
  }[];

  const msgStmt = db.prepare(
    `SELECT id, seq, role, text, reasoning, model_used, doc_names_json, image_count, drafts_json, citations_json, is_error, created_at
     FROM ai_messages
     WHERE session_id = ?
     ORDER BY seq ASC`
  );

  return rows.map((r) => {
    const msgs = r.deleted_at
      ? []
      : (msgStmt.all(r.id) as {
          id: string;
          seq: number;
          role: string;
          text: string;
          reasoning: string | null;
          model_used: string | null;
          doc_names_json: string;
          image_count: number;
          drafts_json: string;
          citations_json: string;
          is_error: number;
          created_at: number;
        }[]).map((m) => ({
          id: m.id,
          seq: m.seq,
          role: m.role,
          text: m.text,
          reasoning: m.reasoning,
          modelUsed: m.model_used,
          docNamesJson: m.doc_names_json,
          imageCount: m.image_count,
          draftsJson: m.drafts_json,
          citationsJson: m.citations_json,
          isError: m.is_error === 1,
          createdAt: m.created_at
        }));

    return {
      id: r.id,
      title: r.title,
      summary: r.summary,
      sessionDate: r.session_date,
      turnCount: r.turn_count,
      memoryDistilledAt: r.memory_distilled_at,
      createdAt: r.created_at,
      updatedAt: r.updated_at,
      deletedAt: r.deleted_at,
      messages: msgs
    };
  });
}

function loadFactsSince(db: Database, sinceMs: number): AiSessionFactSyncDto[] {
  const rows = db
    .prepare(
      `SELECT id, source_id, fact_date, fact_kind, text, entities_json, created_at, updated_at, deleted_at
       FROM ai_session_facts
       WHERE updated_at > ?
       ORDER BY fact_date DESC, updated_at DESC
       LIMIT 1000`
    )
    .all(sinceMs) as {
    id: string;
    source_id: string;
    fact_date: string;
    fact_kind: string;
    text: string;
    entities_json: string;
    created_at: number;
    updated_at: number;
    deleted_at: number | null;
  }[];

  return rows.map((r) => ({
    id: r.id,
    sourceId: r.source_id,
    factDate: r.fact_date,
    factKind: r.fact_kind,
    text: r.text,
    entitiesJson: r.entities_json,
    createdAt: r.created_at,
    updatedAt: r.updated_at,
    deletedAt: r.deleted_at
  }));
}

function loadWikiPagesSince(db: Database, sinceMs: number): AiWikiPageSyncDto[] {
  const rows = db
    .prepare(
      `SELECT page_key, type, title, aliases_json, summary, body, updated_at, deleted_at
       FROM ai_wiki_pages
       WHERE updated_at > ?
       ORDER BY updated_at DESC
       LIMIT 300`
    )
    .all(sinceMs) as {
    page_key: string;
    type: string;
    title: string;
    aliases_json: string;
    summary: string;
    body: string;
    updated_at: number;
    deleted_at: number | null;
  }[];

  return rows.map((r) => ({
    pageKey: r.page_key,
    type: r.type,
    title: r.title,
    aliasesJson: r.aliases_json,
    summary: r.summary,
    body: r.body,
    updatedAt: r.updated_at,
    deletedAt: r.deleted_at
  }));
}

function loadTracesSince(db: Database, sinceMs: number): AiTurnTraceSyncDto[] {
  const rows = db
    .prepare(
      `SELECT id, session_id, assistant_msg_id, user_prompt_preview, model_used, rounds,
              tool_calls_json, proposed_count, accepted_count, rejected_drafts_json,
              rendered_draft_count, render_status, render_note, error_message, duration_ms,
              created_at, updated_at
       FROM ai_turn_traces
       WHERE updated_at > ?
       ORDER BY created_at DESC
       LIMIT 200`
    )
    .all(sinceMs) as Array<{
    id: string;
    session_id: string;
    assistant_msg_id: string;
    user_prompt_preview: string;
    model_used: string;
    rounds: number;
    tool_calls_json: string;
    proposed_count: number;
    accepted_count: number;
    rejected_drafts_json: string;
    rendered_draft_count: number;
    render_status: string;
    render_note: string;
    error_message: string;
    duration_ms: number;
    created_at: number;
    updated_at: number;
  }>;

  return rows.map((r) => ({
    id: r.id,
    sessionId: r.session_id,
    assistantMsgId: r.assistant_msg_id,
    userPromptPreview: r.user_prompt_preview,
    modelUsed: r.model_used,
    rounds: r.rounds,
    toolCallsJson: r.tool_calls_json,
    proposedCount: r.proposed_count,
    acceptedCount: r.accepted_count,
    rejectedDraftsJson: r.rejected_drafts_json,
    renderedDraftCount: r.rendered_draft_count,
    renderStatus: r.render_status,
    renderNote: r.render_note,
    errorMessage: r.error_message,
    durationMs: r.duration_ms,
    createdAt: r.created_at,
    updatedAt: r.updated_at
  }));
}

export function syncAiMemory(req: AiMemorySyncRequest, book: BookKey = "real"): AiMemorySyncResponse {
  const db = getAiMemoryDb(book);
  const serverTime = Date.now();
  const since = typeof req.since === "number" && Number.isFinite(req.since) && req.since > 0 ? req.since : 0;

  let wroteMemoryVersion: { sections: UserMemorySections; version: number } | null = null;
  let touchedWiki = false;

  const tx = db.transaction(() => {
    // 1. Merge incoming sessions (last-write-wins by updatedAt)
    const incomingSessions = Array.isArray(req.sessions) ? req.sessions.slice(0, 100) : [];
    const getExisting = db.prepare("SELECT updated_at FROM ai_sessions WHERE id = ?");
    const upsertSession = db.prepare(`
      INSERT INTO ai_sessions (id, title, summary, session_date, turn_count, memory_distilled_at, created_at, updated_at, deleted_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        title = excluded.title,
        summary = excluded.summary,
        session_date = excluded.session_date,
        turn_count = excluded.turn_count,
        memory_distilled_at = excluded.memory_distilled_at,
        updated_at = excluded.updated_at,
        deleted_at = excluded.deleted_at
    `);
    const deleteMsgs = db.prepare("DELETE FROM ai_messages WHERE session_id = ?");
    const insertMsg = db.prepare(`
      INSERT INTO ai_messages
        (id, session_id, seq, role, text, reasoning, model_used, doc_names_json, image_count, drafts_json, citations_json, is_error, created_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    `);

    for (const s of incomingSessions) {
      if (!s || typeof s.id !== "string" || !s.id.trim()) continue;
      const incomingUpdatedAt = Number(s.updatedAt) || serverTime;
      const existing = getExisting.get(s.id) as { updated_at: number } | null;
      if (existing && existing.updated_at >= incomingUpdatedAt) {
        continue;
      }

      const deletedAt = s.deletedAt ? Number(s.deletedAt) : null;
      const cleanSession: AiSessionSyncDto = {
        id: s.id.trim().slice(0, 80),
        title: String(s.title || "未命名对话").slice(0, 120),
        summary: String(s.summary || "").slice(0, 600),
        sessionDate: String(s.sessionDate || new Date().toISOString().slice(0, 10)).slice(0, 16),
        turnCount: Number(s.turnCount) || 0,
        memoryDistilledAt: s.memoryDistilledAt ? Number(s.memoryDistilledAt) : null,
        createdAt: Number(s.createdAt) || incomingUpdatedAt,
        updatedAt: incomingUpdatedAt,
        deletedAt,
        messages: deletedAt ? [] : (Array.isArray(s.messages) ? s.messages.slice(0, 300) : [])
      };

      upsertSession.run(
        cleanSession.id,
        cleanSession.title,
        cleanSession.summary,
        cleanSession.sessionDate,
        cleanSession.turnCount,
        cleanSession.memoryDistilledAt ?? null,
        cleanSession.createdAt,
        cleanSession.updatedAt,
        cleanSession.deletedAt ?? null
      );

      deleteMsgs.run(cleanSession.id);
      if (!cleanSession.deletedAt) {
        for (const m of cleanSession.messages) {
          if (!m || !m.id) continue;
          insertMsg.run(
            String(m.id).slice(0, 80),
            cleanSession.id,
            Number(m.seq) || 0,
            String(m.role || "user").slice(0, 20),
            String(m.text || "").slice(0, 40_000),
            m.reasoning ? String(m.reasoning).slice(0, 40_000) : null,
            m.modelUsed ? String(m.modelUsed).slice(0, 64) : null,
            String(m.docNamesJson || "[]").slice(0, 4_000),
            Number(m.imageCount) || 0,
            String(m.draftsJson || "[]").slice(0, 32_000),
            String(m.citationsJson || "[]").slice(0, 16_000),
            m.isError ? 1 : 0,
            Number(m.createdAt) || incomingUpdatedAt
          );
        }
      }

      rebuildSessionChunks(db, cleanSession);
    }

    // 2. Merge incoming user memory (higher version or newer updatedAt wins)
    if (req.userMemory && typeof req.userMemory === "object") {
      const incoming = req.userMemory;
      const inVer = Number(incoming.version) || 0;
      const inUpd = Number(incoming.updatedAt) || 0;
      const current = db
        .prepare("SELECT version, updated_at FROM user_memory_state WHERE id = 1")
        .get() as { version: number; updated_at: number } | null;

      const shouldAccept =
        inVer > 0 &&
        (!current || inVer > current.version || (inVer === current.version && inUpd > current.updated_at));

      if (shouldAccept) {
        const cleanSections = sanitizeMemorySections(incoming.sections);
        const sectionsJson = JSON.stringify(cleanSections);
        const effectiveUpdated = inUpd || serverTime;
        db.prepare(`
          INSERT INTO user_memory_state (id, version, sections_json, updated_at)
          VALUES (1, ?, ?, ?)
          ON CONFLICT(id) DO UPDATE SET
            version = excluded.version,
            sections_json = excluded.sections_json,
            updated_at = excluded.updated_at
        `).run(inVer, sectionsJson, effectiveUpdated);

        db.prepare(`
          INSERT OR REPLACE INTO user_memory_snapshots (version, sections_json, reason, created_at)
          VALUES (?, ?, ?, ?)
        `).run(inVer, sectionsJson, String(incoming.reason || "客户端同步").slice(0, 160), effectiveUpdated);

        db.prepare(`
          DELETE FROM user_memory_snapshots
          WHERE version NOT IN (
            SELECT version FROM user_memory_snapshots ORDER BY version DESC LIMIT 30
          )
        `).run();

        wroteMemoryVersion = { sections: cleanSections, version: inVer };
      }
    }

    // 3. Merge incoming atomic session_facts (Linger-style long-term event/lesson store)
    const incomingFacts = Array.isArray(req.facts) ? req.facts.slice(0, 500) : [];
    const getFact = db.prepare("SELECT updated_at FROM ai_session_facts WHERE id = ?");
    const upsertFact = db.prepare(`
      INSERT INTO ai_session_facts (id, source_id, fact_date, fact_kind, text, entities_json, text_tokens, created_at, updated_at, deleted_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        source_id = excluded.source_id,
        fact_date = excluded.fact_date,
        fact_kind = excluded.fact_kind,
        text = excluded.text,
        entities_json = excluded.entities_json,
        text_tokens = excluded.text_tokens,
        updated_at = excluded.updated_at,
        deleted_at = excluded.deleted_at
    `);
    for (const f of incomingFacts) {
      if (!f || typeof f.id !== "string" || !f.id.trim()) continue;
      const inUpd = Number(f.updatedAt) || serverTime;
      const existing = getFact.get(f.id) as { updated_at: number } | null;
      if (existing && existing.updated_at >= inUpd) continue;
      const cleanText = String(f.text || "").replace(/\s+/g, " ").trim().slice(0, 600);
      const entitiesJson = String(f.entitiesJson || "[]").slice(0, 2000);
      const tokens = encodeFtsTokens(tokenizeLinger(`${f.factKind || ""} ${cleanText} ${entitiesJson}`));
      upsertFact.run(
        f.id.trim().slice(0, 80),
        String(f.sourceId || "").slice(0, 80),
        String(f.factDate || new Date().toISOString().slice(0, 10)).slice(0, 16),
        String(f.factKind || "experience").slice(0, 32),
        cleanText,
        entitiesJson,
        tokens,
        Number(f.createdAt) || inUpd,
        inUpd,
        f.deletedAt ? Number(f.deletedAt) : null
      );
    }

    // 4. Merge incoming wiki pages (Linger-style structured topic/project/lesson wiki)
    const incomingWiki = Array.isArray(req.wikiPages) ? req.wikiPages.slice(0, 200) : [];
    const getWiki = db.prepare("SELECT updated_at FROM ai_wiki_pages WHERE page_key = ?");
    const upsertWiki = db.prepare(`
      INSERT INTO ai_wiki_pages (page_key, type, title, aliases_json, summary, body, heading_tokens, body_tokens, updated_at, deleted_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(page_key) DO UPDATE SET
        type = excluded.type,
        title = excluded.title,
        aliases_json = excluded.aliases_json,
        summary = excluded.summary,
        body = excluded.body,
        heading_tokens = excluded.heading_tokens,
        body_tokens = excluded.body_tokens,
        updated_at = excluded.updated_at,
        deleted_at = excluded.deleted_at
    `);
    for (const w of incomingWiki) {
      if (!w || typeof w.pageKey !== "string" || !w.pageKey.trim()) continue;
      const inUpd = Number(w.updatedAt) || serverTime;
      const existing = getWiki.get(w.pageKey) as { updated_at: number } | null;
      if (existing && existing.updated_at >= inUpd) continue;
      const title = String(w.title || w.pageKey).trim().slice(0, 120);
      const aliasesJson = String(w.aliasesJson || "[]").slice(0, 2000);
      const summary = String(w.summary || "").trim().slice(0, 600);
      const body = String(w.body || "").slice(0, 30_000);
      const hTok = encodeFtsTokens(tokenizeLinger(`${title} ${aliasesJson} ${summary}`));
      const bTok = encodeFtsTokens(tokenizeLinger(body));
      upsertWiki.run(
        w.pageKey.trim().slice(0, 100),
        String(w.type || "topic").slice(0, 24),
        title,
        aliasesJson,
        summary,
        body,
        hTok,
        bTok,
        inUpd,
        w.deletedAt ? Number(w.deletedAt) : null
      );
      touchedWiki = true;
    }

    // 5. Merge incoming turn execution traces (tool calls + client draft render receipts)
    const incomingTraces = Array.isArray(req.traces) ? req.traces.slice(0, 200) : [];
    const getTrace = db.prepare("SELECT updated_at FROM ai_turn_traces WHERE id = ?");
    const upsertTrace = db.prepare(`
      INSERT INTO ai_turn_traces (
        id, session_id, assistant_msg_id, user_prompt_preview, model_used, rounds,
        tool_calls_json, proposed_count, accepted_count, rejected_drafts_json,
        rendered_draft_count, render_status, render_note, error_message, duration_ms,
        created_at, updated_at
      )
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO UPDATE SET
        session_id = excluded.session_id,
        assistant_msg_id = excluded.assistant_msg_id,
        user_prompt_preview = excluded.user_prompt_preview,
        model_used = excluded.model_used,
        rounds = excluded.rounds,
        tool_calls_json = excluded.tool_calls_json,
        proposed_count = excluded.proposed_count,
        accepted_count = excluded.accepted_count,
        rejected_drafts_json = excluded.rejected_drafts_json,
        rendered_draft_count = excluded.rendered_draft_count,
        render_status = excluded.render_status,
        render_note = excluded.render_note,
        error_message = excluded.error_message,
        duration_ms = excluded.duration_ms,
        updated_at = excluded.updated_at
    `);
    for (const tr of incomingTraces) {
      if (!tr || typeof tr.id !== "string" || !tr.id.trim()) continue;
      const inUpd = Number(tr.updatedAt) || serverTime;
      const existing = getTrace.get(tr.id) as { updated_at: number } | null;
      if (existing && existing.updated_at >= inUpd) continue;
      upsertTrace.run(
        tr.id.trim().slice(0, 80),
        String(tr.sessionId || "").trim().slice(0, 80),
        String(tr.assistantMsgId || tr.id).trim().slice(0, 80),
        String(tr.userPromptPreview || "").slice(0, 300),
        String(tr.modelUsed || "").slice(0, 80),
        Math.max(1, Number(tr.rounds || 1)),
        String(tr.toolCallsJson || "[]").slice(0, 20_000),
        Math.max(0, Number(tr.proposedCount || 0)),
        Math.max(0, Number(tr.acceptedCount || 0)),
        String(tr.rejectedDraftsJson || "[]").slice(0, 4000),
        Number.isFinite(Number(tr.renderedDraftCount)) ? Number(tr.renderedDraftCount) : -1,
        String(tr.renderStatus || "no_drafts").slice(0, 32),
        String(tr.renderNote || "").slice(0, 300),
        String(tr.errorMessage || "").slice(0, 500),
        Math.max(0, Number(tr.durationMs || 0)),
        Number(tr.createdAt) || inUpd,
        inUpd
      );
    }
  });

  tx();

  if (wroteMemoryVersion) {
    writeUserMemoryMarkdownFile(book, wroteMemoryVersion.sections, wroteMemoryVersion.version);
  }
  if (touchedWiki) {
    writeWikiMarkdownFiles(book, loadWikiPagesSince(db, 0));
  }

  return {
    ok: true,
    serverTime,
    sessions: loadSessionsSince(db, since),
    userMemory: loadUserMemoryState(db),
    facts: loadFactsSince(db, since),
    wikiPages: loadWikiPagesSince(db, since),
    traces: loadTracesSince(db, since)
  };
}

export function exportAiMemoryForLinger(book: BookKey = "real") {
  const db = getAiMemoryDb(book);
  const sessions = loadSessionsSince(db, 0).filter((s) => !s.deletedAt);
  const userMemory = loadUserMemoryState(db);
  const facts = loadFactsSince(db, 0).filter((f) => !f.deletedAt);
  const wikiPages = loadWikiPagesSince(db, 0).filter((w) => !w.deletedAt);

  // Format compatible with `memene_wiki` / `linger-wiki-memory-demo` `conversation_ingest`
  const conversations = sessions.map((s) => {
    const turns: { user: string; assistant: string; time?: string }[] = [];
    const msgs = [...s.messages].sort((a, b) => a.seq - b.seq);
    let i = 0;
    while (i < msgs.length) {
      const m = msgs[i];
      if (m.role === "user") {
        const next = msgs[i + 1];
        const hasReply = next && next.role === "assistant" && !next.isError;
        turns.push({
          user: m.text,
          assistant: hasReply ? next.text : "",
          time: new Date(m.createdAt).toISOString().slice(11, 16)
        });
        i += hasReply ? 2 : 1;
      } else {
        i++;
      }
    }
    return {
      sessionId: `personal10k_${s.id}`,
      source: "external",
      date: s.sessionDate,
      title: s.title,
      summary: s.summary,
      turns
    };
  });

  return {
    ok: true,
    exportedAt: new Date().toISOString(),
    format: "linger-finance-memory-v2",
    userMemoryMarkdown: renderFinanceMemoryMarkdown(userMemory.sections, userMemory.version),
    userMemory,
    wikiPages,
    facts,
    conversations
  };
}
