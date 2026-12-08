package com.personal10k.app.data.ai

import com.personal10k.app.data.local.AiChunkEntity
import com.personal10k.app.data.local.AiMemoryDao
import com.personal10k.app.data.local.AiMessageEntity
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
import com.personal10k.app.data.local.UserMemoryStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ln

data class ConversationSearchHit(
    val sessionId: String,
    val title: String,
    val summary: String,
    val sessionDate: String,
    val turnCount: Int,
    val matchedTurnIdx: Int,
    val snippet: String,
    val score: Double
)

data class UserMemoryBundle(
    val version: Int,
    val updatedAt: Long,
    val sections: Map<String, List<UserMemoryEntry>>,
    val dirty: Boolean
)

/**
 * Local SQLite3 AI conversation & financial memory store modeled on `linger-wiki-memory-demo`:
 * - Zero-embedding CJK bigram + English/number tokenizer (`tokenizeLinger`)
 * - Okapi BM25 ranking with 3x heading/title+summary boost and centered snippets
 * - Full Room persistence + Linger `conversation_ingest` compatible JSON/Markdown export
 */
class AiMemoryStore(private val dao: AiMemoryDao) {

    fun observeSessions(): Flow<List<AiSessionEntity>> = dao.observeSessions()
    fun observeUserMemory(): Flow<UserMemoryStateEntity?> = dao.observeUserMemory()
    fun observeMemorySnapshots(): Flow<List<UserMemorySnapshotEntity>> = dao.observeMemorySnapshots()

    companion object {
        private val LATIN_NUM_REGEX = Regex("""[a-z0-9][a-z0-9._-]*""")
        private val CJK_RUN_REGEX = Regex("""[\u4e00-\u9fff]+""")
        private val TOKEN_CLEAN_REGEX = Regex("""[^a-z0-9\u4e00-\u9fff]""")

        fun tokenizeLinger(input: String): List<String> {
            val text = input.lowercase()
            val tokens = mutableListOf<String>()
            for (m in LATIN_NUM_REGEX.findAll(text)) {
                tokens.add(m.value)
            }
            for (m in CJK_RUN_REGEX.findAll(text)) {
                val run = m.value
                if (run.length == 1) {
                    tokens.add(run)
                } else {
                    for (i in 0 until run.length - 1) {
                        tokens.add(run.substring(i, i + 2))
                    }
                }
            }
            return tokens
        }

        fun encodeTokens(tokens: List<String>): String {
            return tokens.joinToString(" ") { t -> "t_${TOKEN_CLEAN_REGEX.replace(t, "_")}" }
        }

        fun buildCenteredSnippet(body: String, query: String, tokens: List<String>, maxLen: Int = 180): String {
            val text = body.replace(Regex("\\s+"), " ").trim()
            if (text.length <= maxLen) return text
            val lower = text.lowercase()
            val qLower = query.trim().lowercase()
            var pos = if (qLower.isNotEmpty()) lower.indexOf(qLower) else -1
            if (pos < 0) {
                for (t in tokens) {
                    val idx = lower.indexOf(t)
                    if (idx >= 0) {
                        pos = idx
                        break
                    }
                }
            }
            if (pos < 0) return "${text.take(maxLen)}…"
            val start = (pos - (maxLen * 0.35).toInt()).coerceAtLeast(0)
            val end = (start + maxLen).coerceAtMost(text.length)
            return "${if (start > 0) "…" else ""}${text.substring(start, end)}${if (end < text.length) "…" else ""}"
        }

        fun draftsToJson(drafts: List<AiDraftEntry>): String {
            val arr = JSONArray()
            for (d in drafts) {
                arr.put(JSONObject().apply {
                    put("id", d.id)
                    put("date", d.date)
                    put("type", d.type)
                    put("amount", d.amount)
                    put("category", d.category)
                    put("payAccount", d.payAccount)
                    put("payee", d.payee)
                    put("memo", d.memo)
                    if (d.duplicateHint != null) put("duplicateHint", d.duplicateHint)
                    if (d.frozenWarning != null) put("frozenWarning", d.frozenWarning)
                    put("committed", d.committed)
                })
            }
            return arr.toString()
        }

        fun draftsFromJson(raw: String): List<AiDraftEntry> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            val out = mutableListOf<AiDraftEntry>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    out.add(
                        AiDraftEntry(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            date = o.optString("date"),
                            type = o.optString("type", "expense"),
                            amount = o.optDouble("amount", 0.0),
                            category = o.optString("category"),
                            payAccount = o.optString("payAccount"),
                            payee = o.optString("payee"),
                            memo = o.optString("memo"),
                            duplicateHint = o.optString("duplicateHint").takeIf { it.isNotBlank() && it != "null" },
                            frozenWarning = o.optString("frozenWarning").takeIf { it.isNotBlank() && it != "null" },
                            committed = o.optBoolean("committed", false)
                        )
                    )
                }
            }
            return out
        }

        fun citationsToJson(citations: List<AiCitation>): String {
            val arr = JSONArray()
            for (c in citations) {
                arr.put(JSONObject().apply {
                    put("title", c.title)
                    put("url", c.url)
                })
            }
            return arr.toString()
        }

        fun citationsFromJson(raw: String): List<AiCitation> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            val out = mutableListOf<AiCitation>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url").trim()
                    if (url.isNotEmpty()) {
                        out.add(AiCitation(title = o.optString("title", url), url = url))
                    }
                }
            }
            return out
        }

        fun stringsToJson(items: List<String>): String = JSONArray(items).toString()

        fun stringsFromJson(raw: String): List<String> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            val out = mutableListOf<String>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) out.add(s)
                }
            }
            return out
        }

        fun buildChunksForSession(
            sessionId: String,
            title: String,
            summary: String,
            messages: List<AiMessageEntity>
        ): List<AiChunkEntity> {
            val chunks = mutableListOf<AiChunkEntity>()
            val headerText = listOf(title, summary).filter { it.isNotBlank() }.joinToString(" ")
            if (headerText.isNotBlank()) {
                val hTok = encodeTokens(tokenizeLinger(headerText))
                chunks.add(
                    AiChunkEntity(
                        sessionId = sessionId,
                        turnIdx = 0,
                        heading = title,
                        body = summary,
                        headingTokens = hTok,
                        bodyTokens = hTok
                    )
                )
            }
            val sorted = messages.sortedBy { it.seq }
            var turnIdx = 1
            var i = 0
            while (i < sorted.size) {
                val m = sorted[i]
                if (m.role == "user") {
                    val next = sorted.getOrNull(i + 1)
                    val hasReply = next != null && next.role == "assistant" && !next.isError
                    val body = if (hasReply) "【你】${m.text}\n\n【AI】${next!!.text}" else "【你】${m.text}"
                    val heading = "$title · 第 $turnIdx 轮"
                    chunks.add(
                        AiChunkEntity(
                            sessionId = sessionId,
                            turnIdx = turnIdx,
                            heading = heading,
                            body = body,
                            headingTokens = encodeTokens(tokenizeLinger(heading)),
                            bodyTokens = encodeTokens(tokenizeLinger(body))
                        )
                    )
                    turnIdx++
                    i += if (hasReply) 2 else 1
                } else {
                    if (!m.isError && m.text.isNotBlank()) {
                        val heading = "$title · 第 $turnIdx 轮"
                        val body = "【AI】${m.text}"
                        chunks.add(
                            AiChunkEntity(
                                sessionId = sessionId,
                                turnIdx = turnIdx,
                                heading = heading,
                                body = body,
                                headingTokens = encodeTokens(tokenizeLinger(heading)),
                                bodyTokens = encodeTokens(tokenizeLinger(body))
                            )
                        )
                        turnIdx++
                    }
                    i++
                }
            }
            return chunks
        }
    }

    suspend fun saveActiveSession(
        sessionId: String,
        messages: List<AiChatMessage>,
        overrideTitle: String? = null,
        overrideSummary: String? = null,
        distilledAt: Long? = null
    ) = withContext(Dispatchers.IO) {
        val cleanMsgs = messages.filterNot { it.isStreaming }
        if (cleanMsgs.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        val existing = dao.getSession(sessionId)

        val fallbackTitle = cleanMsgs.firstOrNull { it.role == "user" }?.text
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(28)
            ?.ifBlank { "新对话" } ?: "新对话"

        val title = overrideTitle?.takeIf { it.isNotBlank() }
            ?: existing?.title?.takeIf { it.isNotBlank() && it != "新对话" }
            ?: fallbackTitle
        val summary = overrideSummary ?: existing?.summary.orEmpty()
        val sessionDate = existing?.sessionDate ?: LocalDate.now().toString()
        val createdAt = existing?.createdAt ?: now
        val turnCount = cleanMsgs.count { it.role == "user" }
        val finalDistilled = distilledAt ?: existing?.memoryDistilledAt

        val entities = cleanMsgs.mapIndexed { idx, m ->
            AiMessageEntity(
                id = m.id,
                sessionId = sessionId,
                seq = idx,
                role = m.role,
                text = m.text,
                reasoning = m.reasoning,
                modelUsed = m.modelUsed,
                docNamesJson = stringsToJson(m.documentNames),
                imageCount = m.imagePreviews.size,
                draftsJson = draftsToJson(m.drafts),
                citationsJson = citationsToJson(m.citations),
                isError = m.isError,
                createdAt = createdAt + idx * 10L
            )
        }

        val session = AiSessionEntity(
            id = sessionId,
            title = title,
            summary = summary,
            sessionDate = sessionDate,
            turnCount = turnCount,
            memoryDistilledAt = finalDistilled,
            createdAt = createdAt,
            updatedAt = now,
            deletedAt = null,
            dirty = true
        )

        val chunks = buildChunksForSession(sessionId, title, summary, entities)
        dao.replaceSessionWithMessagesAndChunks(session, entities, chunks)
    }

    suspend fun loadSessionMessages(sessionId: String): List<AiChatMessage> = withContext(Dispatchers.IO) {
        dao.getMessages(sessionId).map { e ->
            AiChatMessage(
                id = e.id,
                role = e.role,
                text = e.text,
                reasoning = e.reasoning,
                modelUsed = e.modelUsed,
                documentNames = stringsFromJson(e.docNamesJson),
                drafts = draftsFromJson(e.draftsJson),
                citations = citationsFromJson(e.citationsJson),
                isStreaming = false,
                isError = e.isError
            )
        }
    }

    suspend fun getLatestActiveSession(): AiSessionEntity? = withContext(Dispatchers.IO) {
        dao.getActiveSessions().firstOrNull()
    }

    suspend fun getSession(sessionId: String): AiSessionEntity? = withContext(Dispatchers.IO) {
        dao.getSession(sessionId)
    }

    suspend fun softDeleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getSession(sessionId) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.replaceSessionWithMessagesAndChunks(
            session = existing.copy(deletedAt = now, updatedAt = now, dirty = true),
            messages = emptyList(),
            chunks = emptyList()
        )
    }

    /**
     * Linger-style Okapi BM25 search across all stored local sessions & turns
     * with 3x heading/summary boost and centered snippets.
     */
    suspend fun searchConversations(
        query: String,
        datePrefix: String? = null,
        excludeSessionId: String? = null,
        limit: Int = 10
    ): List<ConversationSearchHit> = withContext(Dispatchers.IO) {
        val sessions = dao.getActiveSessions()
            .filter { s ->
                (excludeSessionId == null || s.id != excludeSessionId) &&
                    (datePrefix.isNullOrBlank() || s.sessionDate.startsWith(datePrefix.trim()))
            }
        if (sessions.isEmpty()) return@withContext emptyList()
        val sessionMap = sessions.associateBy { it.id }

        val qTrim = query.trim()
        if (qTrim.isEmpty()) {
            return@withContext sessions.take(limit).map { s ->
                ConversationSearchHit(
                    sessionId = s.id,
                    title = s.title,
                    summary = s.summary,
                    sessionDate = s.sessionDate,
                    turnCount = s.turnCount,
                    matchedTurnIdx = 0,
                    snippet = s.summary.ifBlank { s.title },
                    score = 1.0
                )
            }
        }

        val rawTokens = tokenizeLinger(qTrim).distinct().take(24)
        if (rawTokens.isEmpty()) return@withContext emptyList()
        val encodedQ = rawTokens.map { t -> "t_${TOKEN_CLEAN_REGEX.replace(t, "_")}" }.toSet()

        val allChunks = dao.getAllChunks().filter { it.sessionId in sessionMap }
        if (allChunks.isEmpty()) return@withContext emptyList()

        // Compute document frequencies across chunks for BM25
        val df = HashMap<String, Int>()
        val chunkTokenLists = allChunks.map { c ->
            val hList = if (c.headingTokens.isBlank()) emptyList() else c.headingTokens.split(' ')
            val bList = if (c.bodyTokens.isBlank()) emptyList() else c.bodyTokens.split(' ')
            val present = HashSet<String>(hList.size + bList.size)
            present.addAll(hList)
            present.addAll(bList)
            for (qt in encodedQ) {
                if (qt in present) df[qt] = (df[qt] ?: 0) + 1
            }
            Triple(c, hList, bList)
        }

        val nDocs = allChunks.size.toDouble()
        val avgLen = chunkTokenLists.map { (it.second.size + it.third.size).coerceAtLeast(1) }.average().coerceAtLeast(1.0)
        val k1 = 1.2
        val b = 0.75

        val bestPerSession = LinkedHashMap<String, ConversationSearchHit>()

        for ((chunk, hList, bList) in chunkTokenLists) {
            var score = 0.0
            val docLen = (hList.size + bList.size).coerceAtLeast(1).toDouble()
            for (qt in encodedQ) {
                val hFreq = hList.count { it == qt }
                val bFreq = bList.count { it == qt }
                val tf = (hFreq * 3.0) + bFreq.toDouble() // 3x title/summary/heading boost like Linger
                if (tf <= 0.0) continue
                val nqi = (df[qt] ?: 0).toDouble()
                val idf = ln(((nDocs - nqi + 0.5) / (nqi + 0.5)) + 1.0)
                score += idf * ((tf * (k1 + 1.0)) / (tf + k1 * (1.0 - b + b * (docLen / avgLen))))
            }
            if (score <= 0.0) continue

            val sess = sessionMap[chunk.sessionId] ?: continue
            val existing = bestPerSession[chunk.sessionId]
            if (existing == null || score > existing.score) {
                val snippetSource = chunk.body.ifBlank { sess.summary.ifBlank { sess.title } }
                bestPerSession[chunk.sessionId] = ConversationSearchHit(
                    sessionId = sess.id,
                    title = sess.title,
                    summary = sess.summary,
                    sessionDate = sess.sessionDate,
                    turnCount = sess.turnCount,
                    matchedTurnIdx = chunk.turnIdx,
                    snippet = buildCenteredSnippet(snippetSource, qTrim, rawTokens),
                    score = score
                )
            }
        }

        bestPerSession.values.sortedByDescending { it.score }.take(limit)
    }

    /**
     * Linger-style `conversation_read`: reads full turns or locates query-matching turn + surrounding context.
     */
    suspend fun readConversationContext(
        sessionId: String,
        query: String? = null,
        contextTurns: Int = 2
    ): JSONObject = withContext(Dispatchers.IO) {
        val session = dao.getSession(sessionId)
            ?: return@withContext JSONObject().put("error", "未找到指定会话")
        val chunks = dao.getChunksForSession(sessionId).filter { it.turnIdx > 0 }
        val qTrim = query?.trim().orEmpty()

        val selected = if (qTrim.isNotEmpty() && chunks.size > 5) {
            val tokens = tokenizeLinger(qTrim)
            val hitIdx = chunks.indexOfFirst { c ->
                val lower = c.body.lowercase()
                lower.contains(qTrim.lowercase()) || tokens.any { lower.contains(it) }
            }.takeIf { it >= 0 } ?: 0
            val from = (hitIdx - contextTurns).coerceAtLeast(0)
            val to = (hitIdx + contextTurns).coerceAtMost(chunks.lastIndex)
            chunks.subList(from, to + 1)
        } else {
            chunks.take(12)
        }

        val arr = JSONArray()
        for (c in selected) {
            arr.put(JSONObject().apply {
                put("turn", c.turnIdx)
                put("content", c.body.take(1800))
            })
        }
        JSONObject().apply {
            put("sessionId", session.id)
            put("title", session.title)
            put("summary", session.summary)
            put("date", session.sessionDate)
            put("turnCount", session.turnCount)
            put("turns", arr)
        }
    }

    // ===== User Memory State & Snapshots =====

    suspend fun getUserMemoryBundle(): UserMemoryBundle = withContext(Dispatchers.IO) {
        val state = dao.getUserMemory()
        if (state == null) {
            UserMemoryBundle(0, 0L, UserMemoryEngine.emptySections(), dirty = false)
        } else {
            UserMemoryBundle(
                version = state.version,
                updatedAt = state.updatedAt,
                sections = UserMemoryEngine.parseSectionsJson(state.sectionsJson),
                dirty = state.dirty
            )
        }
    }

    suspend fun commitUserMemory(
        sections: Map<String, List<UserMemoryEntry>>,
        reason: String
    ): UserMemoryBundle = withContext(Dispatchers.IO) {
        val cur = dao.getUserMemory()
        val nextVer = (cur?.version ?: 0) + 1
        val now = System.currentTimeMillis()
        val json = UserMemoryEngine.toSectionsJson(sections)
        dao.saveUserMemory(
            UserMemoryStateEntity(
                id = 1,
                version = nextVer,
                sectionsJson = json,
                updatedAt = now,
                dirty = true
            )
        )
        dao.insertMemorySnapshot(
            UserMemorySnapshotEntity(
                version = nextVer,
                sectionsJson = json,
                reason = reason.take(160),
                createdAt = now
            )
        )
        dao.pruneMemorySnapshots()
        UserMemoryBundle(nextVer, now, sections, dirty = true)
    }

    suspend fun rollbackUserMemory(targetVersion: Int): UserMemoryBundle? = withContext(Dispatchers.IO) {
        val snap = dao.getMemorySnapshot(targetVersion) ?: return@withContext null
        val sections = UserMemoryEngine.parseSectionsJson(snap.sectionsJson)
        commitUserMemory(sections, reason = "回滚到版本 v$targetVersion")
    }

    // ===== Server Sync Helpers =====

    suspend fun buildSyncRequestJson(sinceMs: Long): JSONObject = withContext(Dispatchers.IO) {
        val dirtySessions = dao.getDirtySessions()
        val sessArr = JSONArray()
        for (s in dirtySessions) {
            val msgs = if (s.deletedAt != null) emptyList() else dao.getMessages(s.id)
            val mArr = JSONArray()
            for (m in msgs) {
                mArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("seq", m.seq)
                    put("role", m.role)
                    put("text", m.text)
                    if (m.reasoning != null) put("reasoning", m.reasoning)
                    if (m.modelUsed != null) put("modelUsed", m.modelUsed)
                    put("docNamesJson", m.docNamesJson)
                    put("imageCount", m.imageCount)
                    put("draftsJson", m.draftsJson)
                    put("citationsJson", m.citationsJson)
                    put("isError", m.isError)
                    put("createdAt", m.createdAt)
                })
            }
            sessArr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("summary", s.summary)
                put("sessionDate", s.sessionDate)
                put("turnCount", s.turnCount)
                if (s.memoryDistilledAt != null) put("memoryDistilledAt", s.memoryDistilledAt)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)
                if (s.deletedAt != null) put("deletedAt", s.deletedAt)
                put("messages", mArr)
            })
        }

        val root = JSONObject().apply {
            put("since", sinceMs)
            put("sessions", sessArr)
        }

        val mem = dao.getUserMemory()
        if (mem != null && mem.dirty && mem.version > 0) {
            val lastSnap = dao.getMemorySnapshot(mem.version)
            root.put("userMemory", JSONObject().apply {
                put("version", mem.version)
                put("updatedAt", mem.updatedAt)
                put("reason", lastSnap?.reason ?: "手机端同步")
                put("sections", JSONObject(mem.sectionsJson))
            })
        }

        root
    }

    suspend fun applySyncResponseJson(resp: JSONObject): Long = withContext(Dispatchers.IO) {
        val pushedDirty = dao.getDirtySessions().map { it.id }
        if (pushedDirty.isNotEmpty()) {
            dao.markSessionsClean(pushedDirty)
        }
        dao.markUserMemoryClean()

        // Apply remote sessions newer than local
        val sessionsArr = resp.optJSONArray("sessions") ?: JSONArray()
        for (i in 0 until sessionsArr.length()) {
            val sObj = sessionsArr.optJSONObject(i) ?: continue
            val sid = sObj.optString("id").trim()
            if (sid.isEmpty()) continue
            val remoteUpdated = sObj.optLong("updatedAt", 0L)
            val local = dao.getSession(sid)
            if (local != null && local.updatedAt >= remoteUpdated) continue

            val deletedAt = if (sObj.isNull("deletedAt")) null else sObj.optLong("deletedAt").takeIf { it > 0L }
            val distilledAt = if (sObj.isNull("memoryDistilledAt")) null else sObj.optLong("memoryDistilledAt").takeIf { it > 0L }

            val sessionEntity = AiSessionEntity(
                id = sid,
                title = sObj.optString("title", "未命名对话"),
                summary = sObj.optString("summary", ""),
                sessionDate = sObj.optString("sessionDate", LocalDate.now().toString()),
                turnCount = sObj.optInt("turnCount", 0),
                memoryDistilledAt = distilledAt,
                createdAt = sObj.optLong("createdAt", remoteUpdated),
                updatedAt = remoteUpdated,
                deletedAt = deletedAt,
                dirty = false
            )

            val msgsArr = sObj.optJSONArray("messages") ?: JSONArray()
            val msgEntities = mutableListOf<AiMessageEntity>()
            if (deletedAt == null) {
                for (j in 0 until msgsArr.length()) {
                    val mObj = msgsArr.optJSONObject(j) ?: continue
                    val mid = mObj.optString("id").trim()
                    if (mid.isEmpty()) continue
                    msgEntities.add(
                        AiMessageEntity(
                            id = mid,
                            sessionId = sid,
                            seq = mObj.optInt("seq", j),
                            role = mObj.optString("role", "user"),
                            text = mObj.optString("text", ""),
                            reasoning = if (mObj.isNull("reasoning")) null else mObj.optString("reasoning"),
                            modelUsed = if (mObj.isNull("modelUsed")) null else mObj.optString("modelUsed"),
                            docNamesJson = mObj.optString("docNamesJson", "[]"),
                            imageCount = mObj.optInt("imageCount", 0),
                            draftsJson = mObj.optString("draftsJson", "[]"),
                            citationsJson = mObj.optString("citationsJson", "[]"),
                            isError = mObj.optBoolean("isError", false),
                            createdAt = mObj.optLong("createdAt", remoteUpdated)
                        )
                    )
                }
            }

            val chunks = if (deletedAt == null) {
                buildChunksForSession(sid, sessionEntity.title, sessionEntity.summary, msgEntities)
            } else emptyList()

            dao.replaceSessionWithMessagesAndChunks(sessionEntity, msgEntities, chunks)
        }

        // Apply remote user memory if newer
        val memObj = resp.optJSONObject("userMemory")
        if (memObj != null) {
            val remoteVer = memObj.optInt("version", 0)
            val remoteUpd = memObj.optLong("updatedAt", 0L)
            val localMem = dao.getUserMemory()
            val shouldAccept = remoteVer > 0 && (
                localMem == null ||
                    remoteVer > localMem.version ||
                    (remoteVer == localMem.version && remoteUpd > localMem.updatedAt)
                )
            if (shouldAccept) {
                val secObj = memObj.optJSONObject("sections")?.toString() ?: "{}"
                val normalized = UserMemoryEngine.toSectionsJson(UserMemoryEngine.parseSectionsJson(secObj))
                dao.saveUserMemory(
                    UserMemoryStateEntity(
                        id = 1,
                        version = remoteVer,
                        sectionsJson = normalized,
                        updatedAt = remoteUpd,
                        dirty = false
                    )
                )
            }
            val snapsArr = memObj.optJSONArray("snapshots") ?: JSONArray()
            for (k in 0 until snapsArr.length()) {
                val sn = snapsArr.optJSONObject(k) ?: continue
                val v = sn.optInt("version", 0)
                if (v <= 0) continue
                val sJson = sn.optJSONObject("sections")?.toString() ?: "{}"
                dao.insertMemorySnapshot(
                    UserMemorySnapshotEntity(
                        version = v,
                        sectionsJson = UserMemoryEngine.toSectionsJson(UserMemoryEngine.parseSectionsJson(sJson)),
                        reason = sn.optString("reason", ""),
                        createdAt = sn.optLong("createdAt", remoteUpd)
                    )
                )
            }
            dao.pruneMemorySnapshots()
        }

        resp.optLong("serverTime", System.currentTimeMillis())
    }

    /** Export local sessions + user memory in `linger-wiki-memory-demo` / `memene_wiki` compatible format. */
    suspend fun exportForLingerText(): String = withContext(Dispatchers.IO) {
        val mem = getUserMemoryBundle()
        val sessions = dao.getActiveSessions()
        val convArr = JSONArray()
        for (s in sessions) {
            val msgs = dao.getMessages(s.id).sortedBy { it.seq }
            val turns = JSONArray()
            var i = 0
            while (i < msgs.size) {
                val m = msgs[i]
                if (m.role == "user") {
                    val next = msgs.getOrNull(i + 1)
                    val hasReply = next != null && next.role == "assistant" && !next.isError
                    val timeStr = Instant.ofEpochMilli(m.createdAt)
                        .atZone(ZoneId.systemDefault())
                        .toLocalTime()
                        .toString()
                        .take(5)
                    turns.put(JSONObject().apply {
                        put("user", m.text)
                        put("assistant", if (hasReply) next!!.text else "")
                        put("time", timeStr)
                    })
                    i += if (hasReply) 2 else 1
                } else {
                    i++
                }
            }
            convArr.put(JSONObject().apply {
                put("sessionId", "personal10k_${s.id}")
                put("source", "external")
                put("date", s.sessionDate)
                put("title", s.title)
                put("summary", s.summary)
                put("turns", turns)
            })
        }

        JSONObject().apply {
            put("format", "linger-finance-memory-v1")
            put("exportedAt", Instant.now().toString())
            put("userMemoryMarkdown", UserMemoryEngine.renderMarkdown(mem.sections, mem.version))
            put("conversations", convArr)
        }.toString(2)
    }
}
