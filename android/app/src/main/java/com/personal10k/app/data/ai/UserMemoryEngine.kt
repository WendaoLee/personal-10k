package com.personal10k.app.data.ai

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.LocalDate

data class FinanceMemorySectionMeta(
    val key: String,
    val title: String,
    val label: String,
    val limit: Int
)

data class UserMemoryEntry(
    val text: String,
    val date: String
)

data class UserMemoryEdit(
    val op: String, // "add" | "replace" | "delete"
    val section: String,
    val oldList: List<String> = emptyList(),
    val text: String = "",
    val quote: String = ""
)

data class UserMemoryApplyResult(
    val sections: Map<String, List<UserMemoryEntry>>,
    val appliedCount: Int,
    val droppedReasons: List<String>
)

data class UserMemoryCapacityInfo(
    val currentBytes: Int,
    val targetBytes: Int,
    val maxBytes: Int,
    val needsCompact: Boolean
)

/**
 * Faithful Kotlin port of `linger-wiki-memory-demo/engine/user-memory-engine.mjs`,
 * specialized for Personal 10-K financial accounting & asset management memory.
 */
object UserMemoryEngine {
    val SECTIONS: List<FinanceMemorySectionMeta> = listOf(
        FinanceMemorySectionMeta("persona", "Persona", "人格与相处默契", 15),
        FinanceMemorySectionMeta("experiences", "Experiences", "共同经历与踩坑教训", 25),
        FinanceMemorySectionMeta("profile", "Profile", "个人与家庭概况", 12),
        FinanceMemorySectionMeta("accounts_and_rules", "Accounts And Rules", "账户习惯与记账口径", 20),
        FinanceMemorySectionMeta("income_and_career", "Income And Career", "收入结构与职业背景", 10),
        FinanceMemorySectionMeta("goals_and_risk", "Goals And Risk", "理财目标与风险偏好", 12),
        FinanceMemorySectionMeta("milestones", "Milestones", "关键财务节点", 20)
    )

    val SECTION_BY_KEY: Map<String, FinanceMemorySectionMeta> = SECTIONS.associateBy { it.key }
    private val DATED_SECTIONS = setOf("experiences", "milestones")
    private val BILATERAL_QUOTE_SECTIONS = setOf("persona", "experiences")

    const val TARGET_BYTES = 16_000
    const val MAX_BYTES = 24_000
    const val MAX_ENTRY_CHARS = 220
    const val MAX_QUOTE_CHARS = 320
    const val MAX_EDITS = 80

    private val BRACKET_DATE_SUFFIX = Regex("""\s*\[(\d{4}-\d{2}-\d{2})[^\]]*]\.?\s*$""")
    private val EVENT_DATE_PREFIX = Regex("""^\d{4}-(?:0[1-9]|1[0-2])(?:-(?:0[1-9]|[12]\d|3[01]))?(?=[\s:,.：–—-]|$)""")
    private val NON_ALNUM_UNICODE = Regex("""[^\p{L}\p{M}\p{N}]""")

    fun emptySections(): Map<String, List<UserMemoryEntry>> =
        SECTIONS.associate { it.key to emptyList() }

    fun parseSectionsJson(rawJson: String?): Map<String, List<UserMemoryEntry>> {
        val out = LinkedHashMap<String, List<UserMemoryEntry>>()
        SECTIONS.forEach { out[it.key] = emptyList() }
        if (rawJson.isNullOrBlank()) return out
        runCatching {
            val root = JSONObject(rawJson)
            for (sec in SECTIONS) {
                val arr = root.optJSONArray(sec.key) ?: continue
                val list = mutableListOf<UserMemoryEntry>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val text = item.optString("text").replace(Regex("\\s+"), " ").trim().take(MAX_ENTRY_CHARS)
                    val date = item.optString("date").trim().take(20)
                    if (text.isNotEmpty()) {
                        list.add(UserMemoryEntry(text = text, date = date))
                    }
                    if (list.size >= sec.limit) break
                }
                out[sec.key] = list
            }
        }
        return out
    }

    fun toSectionsJson(sections: Map<String, List<UserMemoryEntry>>): String {
        val root = JSONObject()
        for (sec in SECTIONS) {
            val arr = JSONArray()
            for (e in sections[sec.key].orEmpty().take(sec.limit)) {
                arr.put(JSONObject().apply {
                    put("text", e.text.trim())
                    put("date", e.date.trim())
                })
            }
            root.put(sec.key, arr)
        }
        return root.toString()
    }

    fun renderMarkdown(sections: Map<String, List<UserMemoryEntry>>, version: Int): String {
        val body = SECTIONS.joinToString("\n\n") { sec ->
            val list = sections[sec.key].orEmpty()
            val lines = if (list.isNotEmpty()) {
                list.joinToString("\n") { e ->
                    if (e.date.isNotBlank()) "- ${e.text} [${e.date}]." else "- ${e.text}."
                }
            } else {
                "_暂无记录_"
            }
            "## ${sec.title} (${sec.label})\n\n$lines"
        }
        return buildString {
            appendLine("---")
            appendLine("""okf_version: "0.2"""")
            appendLine("""type: "personal_finance_user_memory"""")
            appendLine("""status: "stable"""")
            appendLine("version: $version")
            appendLine("---")
            appendLine()
            appendLine("# Personal Finance Memory (鲸鲸长期记忆)")
            appendLine()
            appendLine(body)
        }
    }

    fun renderCompactPromptBlock(sections: Map<String, List<UserMemoryEntry>>): String {
        val hasAny = SECTIONS.any { sections[it.key].orEmpty().isNotEmpty() }
        if (!hasAny) return ""
        return buildString {
            appendLine("鲸鲸的常驻核心记忆（含人格默契、过往经历/踩坑教训与用户财务档案；回答、互动与算账时务必牢记并避免重犯历史错误，具体金额以当前真实账本为准）：")
            for (sec in SECTIONS) {
                val list = sections[sec.key].orEmpty()
                if (list.isEmpty()) continue
                appendLine("【${sec.label}】")
                for (e in list) {
                    val d = if (e.date.isNotBlank()) " [${e.date}]" else ""
                    appendLine("- ${e.text}$d")
                }
            }
        }.trim()
    }

    fun measureCapacity(sections: Map<String, List<UserMemoryEntry>>, version: Int = 0): UserMemoryCapacityInfo {
        val bytes = renderMarkdown(sections, version).toByteArray(Charsets.UTF_8).size
        val overSection = SECTIONS.any { sections[it.key].orEmpty().size > it.limit }
        return UserMemoryCapacityInfo(
            currentBytes = bytes,
            targetBytes = TARGET_BYTES,
            maxBytes = MAX_BYTES,
            needsCompact = bytes > TARGET_BYTES || overSection
        )
    }

    private fun normalizeForQuote(text: String): String {
        val nfkc = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
        return NON_ALNUM_UNICODE.replace(nfkc, "")
    }

    /**
     * Deterministic quote verifier: checks whether `quote` appears in human user's own utterances,
     * ignoring case, spacing, and punctuation; `...` or `…` may join ordered pieces.
     */
    fun quotedIn(quote: String, userSpokenContent: String): Boolean {
        val raw = quote.trim()
        if (raw.isEmpty() || raw.length > MAX_QUOTE_CHARS) return false
        val pieces = raw.split(Regex("""\.{3}|…"""))
            .map { normalizeForQuote(it) }
            .filter { it.isNotEmpty() }
        if (pieces.joinToString("").length < 4) return false
        val haystack = normalizeForQuote(userSpokenContent)
        var from = 0
        for (piece in pieces) {
            val at = haystack.indexOf(piece, startIndex = from)
            if (at < 0) return false
            from = at + piece.length
        }
        return true
    }

    private fun normalizeComparable(text: String): String {
        return BRACKET_DATE_SUFFIX.replace(text, "")
            .replace(Regex("[.。]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractEventDate(entry: UserMemoryEntry): String {
        return EVENT_DATE_PREFIX.find(entry.text.trim())?.value ?: "0000-00-00"
    }

    private fun findExact(
        sections: Map<String, MutableList<UserMemoryEntry>>,
        hintSection: String,
        oldRaw: String
    ): Pair<String, Int>? {
        val target = normalizeComparable(oldRaw)
        if (target.isEmpty()) return null
        val directIdx = sections[hintSection].orEmpty().indexOfFirst { normalizeComparable(it.text) == target }
        if (directIdx >= 0) return hintSection to directIdx

        val matches = mutableListOf<Pair<String, Int>>()
        for (sec in SECTIONS) {
            val idx = sections[sec.key].orEmpty().indexOfFirst { normalizeComparable(it.text) == target }
            if (idx >= 0) matches.add(sec.key to idx)
        }
        return if (matches.size == 1) matches[0] else null
    }

    fun applyEdits(
        current: Map<String, List<UserMemoryEntry>>,
        edits: List<UserMemoryEdit>,
        today: String = LocalDate.now().toString(),
        userSpokenContent: String,
        fullTranscript: String = userSpokenContent,
        requireQuote: Boolean = true
    ): UserMemoryApplyResult {
        val next = LinkedHashMap<String, MutableList<UserMemoryEntry>>()
        for (sec in SECTIONS) {
            next[sec.key] = current[sec.key].orEmpty().toMutableList()
        }

        var applied = 0
        val dropped = mutableListOf<String>()

        for ((idx, edit) in edits.take(MAX_EDITS).withIndex()) {
            val op = edit.op.trim().lowercase()
            val secMeta = SECTION_BY_KEY[edit.section.trim()]
            if (secMeta == null) {
                dropped.add("#$idx: 无效分区 ${edit.section}")
                continue
            }

            if (requireQuote && (op == "add" || op == "replace")) {
                val corpus = if (secMeta.key in BILATERAL_QUOTE_SECTIONS) fullTranscript else userSpokenContent
                if (!quotedIn(edit.quote, corpus)) {
                    dropped.add("#$idx: 原话引用未通过 quotedIn 核验")
                    continue
                }
            }

            var cleanText = BRACKET_DATE_SUFFIX.replace(edit.text, "")
                .replace(Regex("[\\r\\n]+"), " ")
                .replace(Regex("\\s+"), " ")
                .replace(Regex("[.。]+$"), "")
                .trim()
            if (secMeta.key == "experiences" && cleanText.isNotEmpty() && !EVENT_DATE_PREFIX.containsMatchIn(cleanText)) {
                cleanText = "$today $cleanText"
            }

            when (op) {
                "add" -> {
                    if (cleanText.isEmpty() || cleanText.length > MAX_ENTRY_CHARS) {
                        dropped.add("#$idx: 条目为空或超长")
                        continue
                    }
                    if (secMeta.key == "milestones" && !EVENT_DATE_PREFIX.containsMatchIn(cleanText)) {
                        dropped.add("#$idx: milestones 条目必须以 ISO 日期开头")
                        continue
                    }
                    val list = next[secMeta.key]!!
                    val dup = list.any { normalizeComparable(it.text) == normalizeComparable(cleanText) }
                    if (dup) {
                        dropped.add("#$idx: 条目已存在")
                        continue
                    }
                    if (secMeta.key !in DATED_SECTIONS && list.size >= secMeta.limit) {
                        dropped.add("#$idx: 分区 ${secMeta.key} 已达上限 (${secMeta.limit})")
                        continue
                    }
                    list.add(UserMemoryEntry(text = cleanText, date = today))
                    if (secMeta.key in DATED_SECTIONS) {
                        pruneOldestMilestones(list, secMeta.limit)
                    }
                    if (measureCapacity(next).currentBytes > MAX_BYTES) {
                        list.removeAt(list.lastIndex)
                        dropped.add("#$idx: 超出 ${MAX_BYTES} 字节总容量上限")
                        continue
                    }
                    applied++
                }

                "replace" -> {
                    if (cleanText.isEmpty() || cleanText.length > MAX_ENTRY_CHARS || edit.oldList.isEmpty()) {
                        dropped.add("#$idx: replace 参数不完整")
                        continue
                    }
                    if (secMeta.key == "milestones" && !EVENT_DATE_PREFIX.containsMatchIn(cleanText)) {
                        dropped.add("#$idx: milestones 条目必须以 ISO 日期开头")
                        continue
                    }
                    val located = edit.oldList.mapNotNull { findExact(next, secMeta.key, it) }
                    if (located.size != edit.oldList.size) {
                        dropped.add("#$idx: old 原文未精确匹配")
                        continue
                    }
                    // Remove matched old entries from back to front per section
                    located.groupBy({ it.first }, { it.second }).forEach { (secKey, indices) ->
                        indices.distinct().sortedDescending().forEach { pos ->
                            next[secKey]?.removeAt(pos)
                        }
                    }
                    val targetList = next[secMeta.key]!!
                    targetList.add(UserMemoryEntry(text = cleanText, date = today))
                    if (secMeta.key in DATED_SECTIONS) {
                        pruneOldestMilestones(targetList, secMeta.limit)
                    }
                    applied++
                }

                "delete" -> {
                    if (edit.oldList.isEmpty()) {
                        dropped.add("#$idx: delete 缺少 old")
                        continue
                    }
                    val located = edit.oldList.mapNotNull { findExact(next, secMeta.key, it) }
                    if (located.isEmpty()) {
                        dropped.add("#$idx: delete 未匹配到旧条目")
                        continue
                    }
                    located.groupBy({ it.first }, { it.second }).forEach { (secKey, indices) ->
                        indices.distinct().sortedDescending().forEach { pos ->
                            next[secKey]?.removeAt(pos)
                        }
                    }
                    applied++
                }

                else -> dropped.add("#$idx: 未知操作 $op")
            }
        }

        return UserMemoryApplyResult(
            sections = next.mapValues { it.value.toList() },
            appliedCount = applied,
            droppedReasons = dropped
        )
    }

    fun addManualEntry(
        current: Map<String, List<UserMemoryEntry>>,
        sectionKey: String,
        rawText: String,
        today: String = LocalDate.now().toString()
    ): Result<Map<String, List<UserMemoryEntry>>> {
        val sec = SECTION_BY_KEY[sectionKey] ?: return Result.failure(IllegalArgumentException("未知分区"))
        var clean = rawText.replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_ENTRY_CHARS)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("内容不能为空"))
        if (sec.key in DATED_SECTIONS && !EVENT_DATE_PREFIX.containsMatchIn(clean)) {
            clean = "$today $clean"
        }
        val res = applyEdits(
            current = current,
            edits = listOf(UserMemoryEdit(op = "add", section = sectionKey, text = clean)),
            today = today,
            userSpokenContent = "",
            requireQuote = false
        )
        return if (res.appliedCount > 0) Result.success(res.sections)
        else Result.failure(IllegalArgumentException(res.droppedReasons.firstOrNull() ?: "添加失败（可能重复或超限）"))
    }

    fun removeManualEntry(
        current: Map<String, List<UserMemoryEntry>>,
        sectionKey: String,
        entryText: String
    ): Map<String, List<UserMemoryEntry>> {
        return applyEdits(
            current = current,
            edits = listOf(UserMemoryEdit(op = "delete", section = sectionKey, oldList = listOf(entryText))),
            userSpokenContent = "",
            requireQuote = false
        ).sections
    }

    private fun pruneOldestMilestones(list: MutableList<UserMemoryEntry>, limit: Int) {
        while (list.size > limit) {
            var oldestIdx = 0
            for (i in 1 until list.size) {
                if (extractEventDate(list[i]) < extractEventDate(list[oldestIdx])) {
                    oldestIdx = i
                }
            }
            list.removeAt(oldestIdx)
        }
    }
}
