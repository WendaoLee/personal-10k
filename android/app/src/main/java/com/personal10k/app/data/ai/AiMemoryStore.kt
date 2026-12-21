package com.personal10k.app.data.ai

import com.personal10k.app.data.local.AiChunkEntity
import com.personal10k.app.data.local.AiMemoryDao
import com.personal10k.app.data.local.AiMessageEntity
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.AiSessionFactEntity
import com.personal10k.app.data.local.AiTurnTraceEntity
import com.personal10k.app.data.local.AiWikiPageEntity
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
    val score: Double,
    val matchedMessageId: String? = null,
    val matchedRole: String? = null
)

data class TimelineSessionBlock(
    val session: AiSessionEntity,
    val messages: List<AiChatMessage>
)

data class SessionCarryOver(
    val summaryBlock: String,
    val recentTailMessages: List<AiChatMessage>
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
    fun observeFacts(): Flow<List<AiSessionFactEntity>> = dao.observeFacts()
    fun observeWikiPages(): Flow<List<AiWikiPageEntity>> = dao.observeWikiPages()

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
                    if (d.action != "create") put("action", d.action)
                    if (d.targetTxId != null) put("targetTxId", d.targetTxId)
                    if (d.targetClientId != null) put("targetClientId", d.targetClientId)
                    if (d.beforeSummary != null) put("beforeSummary", d.beforeSummary)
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
                            committed = o.optBoolean("committed", false),
                            action = o.optString("action").takeIf { it.isNotBlank() && it != "null" } ?: "create",
                            targetTxId = o.optString("targetTxId").takeIf { it.isNotBlank() && it != "null" },
                            targetClientId = o.optString("targetClientId").takeIf { it.isNotBlank() && it != "null" },
                            beforeSummary = o.optString("beforeSummary").takeIf { it.isNotBlank() && it != "null" }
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
                imageCount = maxOf(m.imageCount, m.imagePaths.size, m.imagePreviews.size),
                imagePathsJson = stringsToJson(m.imagePaths),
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
                imagePaths = stringsFromJson(e.imagePathsJson),
                imageCount = e.imageCount,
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

    /**
     * Loads earlier sessions (oldest -> newest) for the continuous scrolling companion stream.
     * Excludes the currently active session (which lives in live ViewModel state for LLM context).
     */
    suspend fun loadPastTimelineBlocks(
        excludeSessionId: String,
        includeSessionId: String? = null,
        limitSessions: Int = 35
    ): List<TimelineSessionBlock> = withContext(Dispatchers.IO) {
        val allActive = dao.getActiveSessions().filter { it.id != excludeSessionId }
        val picked = LinkedHashMap<String, AiSessionEntity>()
        allActive.take(limitSessions).forEach { picked[it.id] = it }
        if (!includeSessionId.isNullOrBlank() && includeSessionId != excludeSessionId && !picked.containsKey(includeSessionId)) {
            allActive.firstOrNull { it.id == includeSessionId }?.let { picked[it.id] = it }
        }
        picked.values
            .sortedBy { it.createdAt }
            .mapNotNull { sess ->
                val msgs = loadSessionMessages(sess.id)
                if (msgs.isEmpty()) null else TimelineSessionBlock(session = sess, messages = msgs)
            }
    }

    /**
     * Loads a compact append-only carry-over bridge for a newly rolled-over session:
     * (1) summaries of the 3 most recent archived sessions, plus
     * (2) the last 3 exchanges (up to 6 clean messages) from the immediately preceding session.
     */
    suspend fun loadSessionCarryOver(
        excludeSessionId: String,
        maxSummaries: Int = 3,
        maxTailMessages: Int = 6
    ): SessionCarryOver = withContext(Dispatchers.IO) {
        val prior = dao.getActiveSessions()
            .filter { it.id != excludeSessionId }
            .sortedByDescending { it.updatedAt }
        if (prior.isEmpty()) return@withContext SessionCarryOver("", emptyList())

        val summaryLines = prior.take(maxSummaries).reversed().mapNotNull { s ->
            val desc = s.summary.ifBlank { s.title }.trim()
            if (desc.isEmpty()) null else "- [${s.sessionDate}] ${s.title}：$desc"
        }
        val latestPrev = prior.first()
        val tailMsgs = loadSessionMessages(latestPrev.id)
            .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() }
            .takeLast(maxTailMessages)

        val block = if (summaryLines.isNotEmpty()) {
            "【近期前序对话脉络（衔接参考，非当前对话开头重复内容）】\n${summaryLines.joinToString("\n")}"
        } else ""
        SessionCarryOver(summaryBlock = block, recentTailMessages = tailMsgs)
    }

    /**
     * Exact message-level search across all sessions (including current active session)
     * so tapping a hit scrolls directly to that specific message and highlights it.
     */
    suspend fun searchMessagesForJump(
        query: String,
        limit: Int = 40
    ): List<ConversationSearchHit> = withContext(Dispatchers.IO) {
        val qTrim = query.trim()
        if (qTrim.isEmpty()) return@withContext emptyList()
        val sessions = dao.getActiveSessions()
        if (sessions.isEmpty()) return@withContext emptyList()
        val qLower = qTrim.lowercase()
        val rawTokens = tokenizeLinger(qTrim).distinct().take(16)
        if (rawTokens.isEmpty()) return@withContext emptyList()

        val hits = mutableListOf<ConversationSearchHit>()
        for (sess in sessions) {
            val msgs = dao.getMessages(sess.id)
            var matchedInSess = 0
            // Scan newest messages first within each session
            for (m in msgs.asReversed()) {
                if (m.isError || m.text.isBlank()) continue
                val textLower = m.text.lowercase()
                var score = 0.0
                if (textLower.contains(qLower)) score += 6.0
                var tokenMatches = 0
                for (tok in rawTokens) {
                    if (tok.length >= 2 && textLower.contains(tok)) {
                        tokenMatches++
                        score += 1.5
                    } else if (tok.length == 1 && rawTokens.size == 1 && textLower.contains(tok)) {
                        tokenMatches++
                        score += 1.0
                    }
                }
                if (score <= 0.0) continue
                // Require reasonable coverage for multi-token queries unless exact substring hit
                if (!textLower.contains(qLower) && rawTokens.size >= 3 && tokenMatches < 2) continue

                hits.add(
                    ConversationSearchHit(
                        sessionId = sess.id,
                        title = sess.title,
                        summary = sess.summary,
                        sessionDate = sess.sessionDate,
                        turnCount = sess.turnCount,
                        matchedTurnIdx = m.seq,
                        snippet = buildCenteredSnippet(m.text, qTrim, rawTokens),
                        score = score + (m.createdAt.toDouble() / 1e14),
                        matchedMessageId = m.id,
                        matchedRole = m.role
                    )
                )
                matchedInSess++
                if (matchedInSess >= 4) break
            }
            if (hits.size >= limit * 2) break
        }
        hits.sortedByDescending { it.score }.take(limit)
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
        commitUserMemory(sections, reason = "恢复到版本 v$targetVersion")
    }

    // ===== Linger-aligned Atomic Session Facts (`session_facts`) =====

    suspend fun addFact(
        factKind: String,
        text: String,
        entities: List<String> = emptyList(),
        sourceId: String = "",
        factDate: String = LocalDate.now().toString()
    ): AiSessionFactEntity? = withContext(Dispatchers.IO) {
        val cleanText = text.replace(Regex("\\s+"), " ").trim().take(500)
        if (cleanText.isEmpty()) return@withContext null
        val cleanKind = factKind.trim().lowercase().ifBlank { "experience" }
        val existing = dao.getActiveFacts()
        if (existing.any { it.text.equals(cleanText, ignoreCase = true) }) {
            return@withContext null
        }
        // Bigram overlap dedup against recent 60 facts to prevent near-duplicate summaries
        val newBigrams = tokenizeLinger(cleanText).toSet()
        if (newBigrams.size >= 4) {
            val isNearDup = existing.take(60).any { prev ->
                val prevBigrams = tokenizeLinger(prev.text).toSet()
                if (prevBigrams.isEmpty()) false
                else {
                    val inter = newBigrams.intersect(prevBigrams).size
                    val minSize = minOf(newBigrams.size, prevBigrams.size).coerceAtLeast(1)
                    inter.toDouble() / minSize.toDouble() >= 0.72
                }
            }
            if (isNearDup) return@withContext null
        }
        val now = System.currentTimeMillis()
        val entitiesJson = stringsToJson(entities.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12))
        val tokens = encodeTokens(tokenizeLinger("$cleanKind $cleanText ${entities.joinToString(" ")}"))
        val entity = AiSessionFactEntity(
            id = "f_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}",
            sourceId = sourceId,
            factDate = factDate.ifBlank { LocalDate.now().toString() }.take(16),
            factKind = cleanKind,
            text = cleanText,
            entitiesJson = entitiesJson,
            textTokens = tokens,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            dirty = true
        )
        dao.upsertFact(entity)
        entity
    }

    suspend fun listFacts(limit: Int = 30): List<AiSessionFactEntity> = withContext(Dispatchers.IO) {
        dao.getActiveFacts().take(limit.coerceIn(1, 100))
    }

    suspend fun softDeleteFact(id: String) = withContext(Dispatchers.IO) {
        val existing = dao.getFact(id) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.upsertFact(existing.copy(deletedAt = now, updatedAt = now, dirty = true))
    }

    suspend fun searchFacts(
        query: String,
        kindFilter: String? = null,
        limit: Int = 8
    ): List<AiSessionFactEntity> = withContext(Dispatchers.IO) {
        val active = dao.getActiveFacts().filter {
            kindFilter.isNullOrBlank() || it.factKind.equals(kindFilter.trim(), ignoreCase = true)
        }
        if (active.isEmpty()) return@withContext emptyList()
        val qTrim = query.trim()
        if (qTrim.isEmpty()) return@withContext active.take(limit)

        val rawTokens = tokenizeLinger(qTrim).distinct().take(24)
        if (rawTokens.isEmpty()) return@withContext active.take(limit)
        val encodedQ = rawTokens.map { t -> "t_${TOKEN_CLEAN_REGEX.replace(t, "_")}" }.toSet()

        val df = HashMap<String, Int>()
        val tokenized = active.map { f ->
            val toks = if (f.textTokens.isBlank()) encodeTokens(tokenizeLinger("${f.factKind} ${f.text}")).split(' ')
            else f.textTokens.split(' ')
            val set = toks.toHashSet()
            for (qt in encodedQ) {
                if (qt in set) df[qt] = (df[qt] ?: 0) + 1
            }
            f to toks
        }
        val nDocs = active.size.toDouble()
        val avgLen = tokenized.map { it.second.size.coerceAtLeast(1) }.average().coerceAtLeast(1.0)
        val k1 = 1.2
        val b = 0.75

        tokenized.mapNotNull { (fact, toks) ->
            var score = 0.0
            val docLen = toks.size.coerceAtLeast(1).toDouble()
            for (qt in encodedQ) {
                val tf = toks.count { it == qt }.toDouble()
                if (tf <= 0.0) continue
                val nqi = (df[qt] ?: 0).toDouble()
                val idf = ln(((nDocs - nqi + 0.5) / (nqi + 0.5)) + 1.0)
                score += idf * ((tf * (k1 + 1.0)) / (tf + k1 * (1.0 - b + b * (docLen / avgLen))))
            }
            if (fact.text.contains(qTrim, ignoreCase = true)) score += 2.0
            if (fact.factKind == "lesson" || fact.factKind == "persona") score *= 1.25
            if (score > 0.0) fact to score else null
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    // ===== Linger-aligned Structured Wiki Pages (`ai_wiki_pages`) =====

    suspend fun listWikiPages(query: String = ""): List<AiWikiPageEntity> = withContext(Dispatchers.IO) {
        val active = dao.getActiveWikiPages()
        val q = query.trim().lowercase()
        if (q.isEmpty()) return@withContext active
        active.filter { p ->
            p.pageKey.lowercase().contains(q) ||
                p.title.lowercase().contains(q) ||
                p.aliasesJson.lowercase().contains(q)
        }
    }

    suspend fun getWikiPage(pageKey: String): AiWikiPageEntity? = withContext(Dispatchers.IO) {
        dao.getWikiPage(pageKey.trim())?.takeIf { it.deletedAt == null }
    }

    suspend fun upsertWikiPage(
        pageKey: String,
        type: String = "topic",
        title: String,
        summary: String,
        body: String,
        aliases: List<String> = emptyList(),
        appendMode: Boolean = false
    ): AiWikiPageEntity = withContext(Dispatchers.IO) {
        val cleanKey = pageKey.trim().lowercase()
            .replace(Regex("[^a-z0-9/_-]"), "-")
            .replace(Regex("/+"), "/")
            .trim('/')
            .ifBlank { "topics/note-${System.currentTimeMillis()}" }
            .take(100)
        val existing = dao.getWikiPage(cleanKey)?.takeIf { it.deletedAt == null }
        val cleanType = type.trim().lowercase().ifBlank { existing?.type ?: "topic" }.take(24)
        val cleanTitle = title.trim().ifBlank { existing?.title ?: cleanKey }.take(120)
        val cleanSummary = summary.trim().ifBlank { existing?.summary.orEmpty() }.take(500)
        val mergedBody = if (appendMode && existing != null && existing.body.isNotBlank()) {
            "${existing.body.trimEnd()}\n\n${body.trim()}"
        } else {
            body.trim()
        }.take(24_000)

        val mergedAliases = (stringsFromJson(existing?.aliasesJson ?: "[]") + aliases)
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)
        val aliasesJson = stringsToJson(mergedAliases)
        val hTok = encodeTokens(tokenizeLinger("$cleanTitle $aliasesJson $cleanSummary"))
        val bTok = encodeTokens(tokenizeLinger(mergedBody))
        val now = System.currentTimeMillis()
        val entity = AiWikiPageEntity(
            pageKey = cleanKey,
            type = cleanType,
            title = cleanTitle,
            aliasesJson = aliasesJson,
            summary = cleanSummary,
            body = mergedBody,
            headingTokens = hTok,
            bodyTokens = bTok,
            updatedAt = now,
            deletedAt = null,
            dirty = true
        )
        dao.upsertWikiPage(entity)
        entity
    }

    suspend fun softDeleteWikiPage(pageKey: String) = withContext(Dispatchers.IO) {
        val existing = dao.getWikiPage(pageKey) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.upsertWikiPage(existing.copy(deletedAt = now, updatedAt = now, dirty = true))
    }

    suspend fun searchWikiPages(query: String, limit: Int = 5): List<AiWikiPageEntity> = withContext(Dispatchers.IO) {
        val active = dao.getActiveWikiPages()
        if (active.isEmpty()) return@withContext emptyList()
        val qTrim = query.trim()
        if (qTrim.isEmpty()) return@withContext active.take(limit)

        val rawTokens = tokenizeLinger(qTrim).distinct().take(24)
        if (rawTokens.isEmpty()) return@withContext emptyList()
        val encodedQ = rawTokens.map { t -> "t_${TOKEN_CLEAN_REGEX.replace(t, "_")}" }.toSet()

        active.mapNotNull { p ->
            val hList = if (p.headingTokens.isBlank()) emptyList() else p.headingTokens.split(' ')
            val bList = if (p.bodyTokens.isBlank()) emptyList() else p.bodyTokens.split(' ')
            var score = 0.0
            for (qt in encodedQ) {
                score += hList.count { it == qt } * 3.0
                score += bList.count { it == qt } * 1.0
            }
            if (p.title.contains(qTrim, ignoreCase = true) || p.summary.contains(qTrim, ignoreCase = true)) {
                score += 4.0
            }
            if (score > 0.0) p to score else null
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /**
     * Linger-aligned unified memory search (`memory_search`): returns dual rankings
     * (`summaries`: Wiki pages + past conversations, `facts`: atomic session_facts).
     */
    suspend fun searchMemoryUnified(
        query: String,
        excludeSessionId: String? = null,
        limit: Int = 6
    ): JSONObject = withContext(Dispatchers.IO) {
        val wikiHits = searchWikiPages(query, limit = limit)
        val convHits = searchConversations(query, excludeSessionId = excludeSessionId, limit = limit)
        val factHits = searchFacts(query, limit = limit)

        val summariesArr = JSONArray()
        for (w in wikiHits) {
            summariesArr.put(JSONObject().apply {
                put("kind", "wiki")
                put("key", w.pageKey)
                put("type", w.type)
                put("title", w.title)
                put("summary", w.summary.ifBlank { w.body.take(180) })
            })
        }
        for (c in convHits) {
            summariesArr.put(JSONObject().apply {
                put("kind", "conversation")
                put("sessionId", c.sessionId)
                put("date", c.sessionDate)
                put("title", c.title)
                put("snippet", c.snippet)
            })
        }

        val factsArr = JSONArray()
        for (f in factHits) {
            factsArr.put(JSONObject().apply {
                put("id", f.id)
                put("date", f.factDate)
                put("kind", f.factKind)
                put("text", f.text)
            })
        }

        JSONObject().apply {
            put("summaries", summariesArr)
            put("facts", factsArr)
        }
    }

    /**
     * Builds compact auto-injected recall context for every user turn (<5ms local BM25, zero network):
     * - Recent lessons/mistakes (always included so Jingjing remembers past slip-ups)
     * - Query-matched facts from `ai_session_facts`
     * - Compact `wiki/index` catalog + top matched Wiki summaries
     */
    suspend fun buildAutoRecallBlock(
        userQuery: String,
        currentSessionId: String
    ): String = withContext(Dispatchers.IO) {
        val allFacts = dao.getActiveFacts()
        val allWiki = dao.getActiveWikiPages()
        if (allFacts.isEmpty() && allWiki.isEmpty()) return@withContext ""

        val recentLessons = allFacts.filter { it.factKind == "lesson" || it.factKind == "persona" }.take(5)
        val matchedFacts = if (userQuery.isNotBlank()) searchFacts(userQuery, limit = 5) else emptyList()
        val combinedFacts = (recentLessons + matchedFacts).distinctBy { it.id }.take(8)

        val matchedWiki = if (userQuery.isNotBlank()) searchWikiPages(userQuery, limit = 2) else emptyList()

        buildString {
            if (combinedFacts.isNotEmpty()) {
                appendLine("【自动召回的过往经历与教训】")
                for (f in combinedFacts) {
                    val tag = when (f.factKind) {
                        "lesson" -> "踩坑教训"
                        "persona" -> "默契"
                        "decision" -> "口径决策"
                        "event" -> "财务事件"
                        else -> "经历"
                    }
                    appendLine("- [${f.factDate} · $tag] ${f.text}")
                }
            }
            if (matchedWiki.isNotEmpty()) {
                appendLine("【相关主题 Wiki 摘要（需要细节可调用 wiki_read）】")
                for (w in matchedWiki) {
                    appendLine("- ${w.pageKey}（${w.title}）：${w.summary.ifBlank { w.body.take(140) }}")
                }
            }
            if (allWiki.isNotEmpty()) {
                val catalog = allWiki.take(20).joinToString("、") { "${it.title}(${it.pageKey})" }
                appendLine("【已有 Wiki 目录】$catalog")
            }
        }.trim()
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

        val dirtyFacts = dao.getDirtyFacts()
        if (dirtyFacts.isNotEmpty()) {
            val fArr = JSONArray()
            for (f in dirtyFacts) {
                fArr.put(JSONObject().apply {
                    put("id", f.id)
                    put("sourceId", f.sourceId)
                    put("factDate", f.factDate)
                    put("factKind", f.factKind)
                    put("text", f.text)
                    put("entitiesJson", f.entitiesJson)
                    put("createdAt", f.createdAt)
                    put("updatedAt", f.updatedAt)
                    if (f.deletedAt != null) put("deletedAt", f.deletedAt)
                })
            }
            root.put("facts", fArr)
        }

        val dirtyWiki = dao.getDirtyWikiPages()
        if (dirtyWiki.isNotEmpty()) {
            val wArr = JSONArray()
            for (w in dirtyWiki) {
                wArr.put(JSONObject().apply {
                    put("pageKey", w.pageKey)
                    put("type", w.type)
                    put("title", w.title)
                    put("aliasesJson", w.aliasesJson)
                    put("summary", w.summary)
                    put("body", w.body)
                    put("updatedAt", w.updatedAt)
                    if (w.deletedAt != null) put("deletedAt", w.deletedAt)
                })
            }
            root.put("wikiPages", wArr)
        }

        val dirtyTraces = dao.getDirtyTraces()
        if (dirtyTraces.isNotEmpty()) {
            val tArr = JSONArray()
            for (t in dirtyTraces) {
                tArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("sessionId", t.sessionId)
                    put("assistantMsgId", t.assistantMsgId)
                    put("userPromptPreview", t.userPromptPreview)
                    put("modelUsed", t.modelUsed)
                    put("rounds", t.rounds)
                    put("toolCallsJson", t.toolCallsJson)
                    put("proposedCount", t.proposedCount)
                    put("acceptedCount", t.acceptedCount)
                    put("rejectedDraftsJson", t.rejectedDraftsJson)
                    put("renderedDraftCount", t.renderedDraftCount)
                    put("renderStatus", t.renderStatus)
                    put("renderNote", t.renderNote)
                    put("errorMessage", t.errorMessage)
                    put("durationMs", t.durationMs)
                    put("createdAt", t.createdAt)
                    put("updatedAt", t.updatedAt)
                })
            }
            root.put("traces", tArr)
        }

        root
    }

    suspend fun saveTurnTrace(entity: AiTurnTraceEntity) = withContext(Dispatchers.IO) {
        dao.upsertTrace(entity)
    }

    suspend fun recordDraftRenderReceipt(
        assistantMsgId: String,
        renderedDraftCount: Int,
        committedCount: Int
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getTraceByMessageId(assistantMsgId) ?: return@withContext
        val status = when {
            renderedDraftCount <= 0 -> "empty"
            committedCount >= renderedDraftCount -> "committed"
            else -> "rendered"
        }
        val note = when (status) {
            "committed" -> "客户端已渲染 $renderedDraftCount 张草稿卡，已全部确认入账 ($committedCount/$renderedDraftCount)"
            "rendered" -> "客户端已成功渲染 $renderedDraftCount 张待确认入账卡片（已入账 $committedCount/$renderedDraftCount）"
            else -> "客户端草稿列表为空"
        }
        if (existing.renderedDraftCount == renderedDraftCount && existing.renderStatus == status && existing.renderNote == note) {
            return@withContext
        }
        dao.updateTraceRenderReceipt(
            msgId = assistantMsgId,
            renderedCount = renderedDraftCount,
            renderStatus = status,
            renderNote = note,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun readChatTracesJson(
        currentSessionId: String?,
        scope: String = "current_session",
        messageId: String = "",
        limit: Int = 6
    ): String = withContext(Dispatchers.IO) {
        val cap = limit.coerceIn(1, 20)
        val rows = when {
            messageId.isNotBlank() -> listOfNotNull(dao.getTraceByMessageId(messageId.trim()))
            scope == "all_sessions" || currentSessionId.isNullOrBlank() -> dao.getRecentTraces(cap)
            else -> dao.getTracesForSession(currentSessionId, cap)
        }
        val arr = JSONArray()
        for (r in rows) {
            val timeStr = Instant.ofEpochMilli(r.createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime()
                .toString()
                .replace('T', ' ')
                .take(19)
            val toolArr = runCatching { JSONArray(r.toolCallsJson) }.getOrDefault(JSONArray())
            val rejArr = runCatching { JSONArray(r.rejectedDraftsJson) }.getOrDefault(JSONArray())
            val msgEntity = dao.getMessages(r.sessionId).firstOrNull { it.id == r.assistantMsgId }
            val actualDraftsInDb = if (msgEntity != null) draftsFromJson(msgEntity.draftsJson).size else -1
            arr.put(JSONObject().apply {
                put("assistantMsgId", r.assistantMsgId)
                put("sessionId", r.sessionId)
                put("time", timeStr)
                put("userPrompt", r.userPromptPreview)
                put("modelUsed", r.modelUsed)
                put("rounds", r.rounds)
                put("toolCallCount", toolArr.length())
                put("toolCalls", toolArr)
                put("proposeEntries", JSONObject().apply {
                    put("submittedCount", r.proposedCount)
                    put("acceptedCount", r.acceptedCount)
                    put("rejectedReasons", rejArr)
                    put("savedDraftsInMessageDb", actualDraftsInDb)
                })
                put("clientRender", JSONObject().apply {
                    put("status", r.renderStatus)
                    put("renderedDraftCount", r.renderedDraftCount)
                    put("note", r.renderNote)
                })
                if (r.errorMessage.isNotBlank()) put("error", r.errorMessage)
                put("durationMs", r.durationMs)
            })
        }
        JSONObject().apply {
            put("ok", true)
            put("scope", if (messageId.isNotBlank()) "message" else scope)
            put("count", arr.length())
            put("traces", arr)
            if (arr.length() == 0) {
                put("note", "当前范围内尚无已记录的运行 Trace（升级前历史轮次未记录 Trace，仅新对话轮次有完整记录）")
            }
        }.toString()
    }

    suspend fun applySyncResponseJson(resp: JSONObject): Long = withContext(Dispatchers.IO) {
        val pushedDirty = dao.getDirtySessions().map { it.id }
        if (pushedDirty.isNotEmpty()) {
            dao.markSessionsClean(pushedDirty)
        }
        dao.markUserMemoryClean()
        val pushedFacts = dao.getDirtyFacts().map { it.id }
        if (pushedFacts.isNotEmpty()) {
            dao.markFactsClean(pushedFacts)
        }
        val pushedWiki = dao.getDirtyWikiPages().map { it.pageKey }
        if (pushedWiki.isNotEmpty()) {
            dao.markWikiPagesClean(pushedWiki)
        }
        val pushedTraces = dao.getDirtyTraces().map { it.id }
        if (pushedTraces.isNotEmpty()) {
            dao.markTracesClean(pushedTraces)
        }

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

            val existingPathsByMsgId = dao.getMessages(sid).associate { it.id to it.imagePathsJson }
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
                            imagePathsJson = existingPathsByMsgId[mid] ?: "[]",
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

        // Apply remote atomic facts newer than local
        val factsArr = resp.optJSONArray("facts") ?: JSONArray()
        for (i in 0 until factsArr.length()) {
            val fo = factsArr.optJSONObject(i) ?: continue
            val fid = fo.optString("id").trim()
            if (fid.isEmpty()) continue
            val remoteUpd = fo.optLong("updatedAt", 0L)
            val local = dao.getFact(fid)
            if (local != null && local.updatedAt >= remoteUpd) continue
            val deletedAt = if (fo.isNull("deletedAt")) null else fo.optLong("deletedAt").takeIf { it > 0L }
            val kind = fo.optString("factKind", "experience")
            val text = fo.optString("text", "")
            val entJson = fo.optString("entitiesJson", "[]")
            dao.upsertFact(
                AiSessionFactEntity(
                    id = fid,
                    sourceId = fo.optString("sourceId", ""),
                    factDate = fo.optString("factDate", LocalDate.now().toString()),
                    factKind = kind,
                    text = text,
                    entitiesJson = entJson,
                    textTokens = encodeTokens(tokenizeLinger("$kind $text $entJson")),
                    createdAt = fo.optLong("createdAt", remoteUpd),
                    updatedAt = remoteUpd,
                    deletedAt = deletedAt,
                    dirty = false
                )
            )
        }

        // Apply remote wiki pages newer than local
        val wikiArr = resp.optJSONArray("wikiPages") ?: JSONArray()
        for (i in 0 until wikiArr.length()) {
            val wo = wikiArr.optJSONObject(i) ?: continue
            val key = wo.optString("pageKey").trim()
            if (key.isEmpty()) continue
            val remoteUpd = wo.optLong("updatedAt", 0L)
            val local = dao.getWikiPage(key)
            if (local != null && local.updatedAt >= remoteUpd) continue
            val deletedAt = if (wo.isNull("deletedAt")) null else wo.optLong("deletedAt").takeIf { it > 0L }
            val title = wo.optString("title", key)
            val aliasesJson = wo.optString("aliasesJson", "[]")
            val summary = wo.optString("summary", "")
            val body = wo.optString("body", "")
            dao.upsertWikiPage(
                AiWikiPageEntity(
                    pageKey = key,
                    type = wo.optString("type", "topic"),
                    title = title,
                    aliasesJson = aliasesJson,
                    summary = summary,
                    body = body,
                    headingTokens = encodeTokens(tokenizeLinger("$title $aliasesJson $summary")),
                    bodyTokens = encodeTokens(tokenizeLinger(body)),
                    updatedAt = remoteUpd,
                    deletedAt = deletedAt,
                    dirty = false
                )
            )
        }

        // Apply remote traces newer than local
        val tracesArr = resp.optJSONArray("traces") ?: JSONArray()
        for (i in 0 until tracesArr.length()) {
            val to = tracesArr.optJSONObject(i) ?: continue
            val tid = to.optString("id").trim()
            if (tid.isEmpty()) continue
            val remoteUpd = to.optLong("updatedAt", 0L)
            val local = dao.getTrace(tid)
            if (local != null && local.updatedAt >= remoteUpd) continue
            dao.upsertTrace(
                AiTurnTraceEntity(
                    id = tid,
                    sessionId = to.optString("sessionId", ""),
                    assistantMsgId = to.optString("assistantMsgId", tid),
                    userPromptPreview = to.optString("userPromptPreview", ""),
                    modelUsed = to.optString("modelUsed", ""),
                    rounds = to.optInt("rounds", 1),
                    toolCallsJson = to.optString("toolCallsJson", "[]"),
                    proposedCount = to.optInt("proposedCount", 0),
                    acceptedCount = to.optInt("acceptedCount", 0),
                    rejectedDraftsJson = to.optString("rejectedDraftsJson", "[]"),
                    renderedDraftCount = to.optInt("renderedDraftCount", -1),
                    renderStatus = to.optString("renderStatus", "no_drafts"),
                    renderNote = to.optString("renderNote", ""),
                    errorMessage = to.optString("errorMessage", ""),
                    durationMs = to.optLong("durationMs", 0L),
                    createdAt = to.optLong("createdAt", remoteUpd),
                    updatedAt = remoteUpd,
                    dirty = false
                )
            )
        }

        resp.optLong("serverTime", System.currentTimeMillis())
    }

    /** Export local sessions + user memory + wiki + facts in `linger-wiki-memory-demo` compatible format. */
    suspend fun exportForLingerText(): String = withContext(Dispatchers.IO) {
        val mem = getUserMemoryBundle()
        val sessions = dao.getActiveSessions()
        val facts = dao.getActiveFacts()
        val wikiPages = dao.getActiveWikiPages()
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

        val factsArr = JSONArray()
        for (f in facts) {
            factsArr.put(JSONObject().apply {
                put("id", f.id)
                put("factDate", f.factDate)
                put("factKind", f.factKind)
                put("text", f.text)
            })
        }

        val wikiArr = JSONArray()
        for (w in wikiPages) {
            wikiArr.put(JSONObject().apply {
                put("pageKey", w.pageKey)
                put("type", w.type)
                put("title", w.title)
                put("summary", w.summary)
                put("body", w.body)
            })
        }

        JSONObject().apply {
            put("format", "linger-finance-memory-v2")
            put("exportedAt", Instant.now().toString())
            put("userMemoryMarkdown", UserMemoryEngine.renderMarkdown(mem.sections, mem.version))
            put("wikiPages", wikiArr)
            put("facts", factsArr)
            put("conversations", convArr)
        }.toString(2)
    }
}
