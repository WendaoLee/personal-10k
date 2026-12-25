package com.personal10k.app.data.ai

import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.MobileStatementRowDto
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.ui.screens.FinancialHealthAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class AiDraftEntry(
    val id: String = UUID.randomUUID().toString(),
    val date: String,
    val type: String,
    val amount: Double,
    val category: String,
    val payAccount: String,
    val payee: String,
    val memo: String,
    val duplicateHint: String? = null,
    val frozenWarning: String? = null,
    val committed: Boolean = false,
    val action: String = "create", // "create" | "update" | "delete" | "delete_pending"
    val targetTxId: String? = null,
    val targetClientId: String? = null,
    val beforeSummary: String? = null
)

data class DeepSeekBalanceCurrency(
    val currency: String,
    val totalBalance: String,
    val grantedBalance: String,
    val toppedUpBalance: String
)

data class DeepSeekBalanceResult(
    val isAvailable: Boolean,
    val balances: List<DeepSeekBalanceCurrency>
)

data class AiCitation(
    val title: String,
    val url: String
)

data class AttachedDocument(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val pageCount: Int,
    val extractedText: String
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant"
    val text: String,
    val reasoning: String? = null,
    val statusNote: String? = null,
    val modelUsed: String? = null,
    val imagePreviews: List<EncodedImage> = emptyList(),
    val imagePaths: List<String> = emptyList(),
    val imageCount: Int = 0,
    val documentNames: List<String> = emptyList(),
    val drafts: List<AiDraftEntry> = emptyList(),
    val citations: List<AiCitation> = emptyList(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

data class AiToolCallTrace(
    val round: Int,
    val name: String,
    val argsPreview: String,
    val ok: Boolean,
    val resultPreview: String,
    val durationMs: Long
)

data class AiRejectedDraft(
    val index: Int,
    val reason: String,
    val rawPreview: String
)

data class AiTurnTraceDraft(
    val modelUsed: String,
    val rounds: Int,
    val toolCalls: List<AiToolCallTrace>,
    val proposedCount: Int,
    val acceptedCount: Int,
    val rejectedDrafts: List<AiRejectedDraft>,
    val durationMs: Long
) {
    fun toolCallsToJson(): String {
        val arr = JSONArray()
        for (tc in toolCalls) {
            arr.put(JSONObject().apply {
                put("round", tc.round)
                put("name", tc.name)
                put("argsPreview", tc.argsPreview)
                put("ok", tc.ok)
                put("resultPreview", tc.resultPreview)
                put("durationMs", tc.durationMs)
            })
        }
        return arr.toString()
    }

    fun rejectedToJson(): String {
        val arr = JSONArray()
        for (r in rejectedDrafts) {
            arr.put(JSONObject().apply {
                put("index", r.index)
                put("reason", r.reason)
                put("rawPreview", r.rawPreview)
            })
        }
        return arr.toString()
    }
}

data class AiChatResult(
    val replyText: String,
    val reasoningText: String?,
    val modelUsed: String,
    val drafts: List<AiDraftEntry>,
    val citations: List<AiCitation>,
    val trace: AiTurnTraceDraft
)

data class DistilledFactDraft(
    val kind: String, // "lesson" | "experience" | "persona" | "decision" | "event"
    val text: String,
    val entities: List<String> = emptyList()
)

data class DistilledWikiPatch(
    val key: String,
    val type: String, // "topic" | "project" | "lesson" | "persona"
    val title: String,
    val summary: String,
    val body: String,
    val append: Boolean = false
)

data class DistillSessionResult(
    val headline: String,
    val summary: String,
    val memoryEdits: List<UserMemoryEdit>,
    val facts: List<DistilledFactDraft> = emptyList(),
    val wikiPatches: List<DistilledWikiPatch> = emptyList()
)

private class StreamAccumulator {
    val content = StringBuilder()
    val reasoning = StringBuilder()
    val citations = LinkedHashMap<String, AiCitation>()
    private val toolMap = LinkedHashMap<Int, ToolCallBuilder>()

    class ToolCallBuilder {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    fun appendToolDelta(arr: JSONArray) {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val idx = item.optInt("index", i)
            val b = toolMap.getOrPut(idx) { ToolCallBuilder() }
            val tid = item.optString("id")
            if (tid.isNotBlank()) b.id = tid
            val fn = item.optJSONObject("function")
            if (fn != null) {
                val fnName = fn.optString("name")
                if (fnName.isNotBlank()) b.name += fnName
                val fnArgs = fn.optString("arguments")
                if (fnArgs.isNotEmpty()) b.arguments.append(fnArgs)
            }
        }
    }

    fun appendAnnotations(arr: JSONArray?) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val ann = arr.optJSONObject(i) ?: continue
            val citObj = ann.optJSONObject("url_citation") ?: ann
            val url = citObj.optString("url").trim()
            if (url.isNotBlank() && !citations.containsKey(url)) {
                val title = citObj.optString("title").trim().ifBlank { url }
                citations[url] = AiCitation(title = title, url = url)
            }
        }
    }

    fun buildToolCallsJson(): JSONArray? {
        if (toolMap.isEmpty()) return null
        val out = JSONArray()
        for (b in toolMap.values) {
            if (b.name.isBlank()) continue
            out.put(JSONObject().apply {
                put("id", b.id.ifBlank { "call_${UUID.randomUUID().toString().take(8)}" })
                put("type", "function")
                put("function", JSONObject().apply {
                    put("name", b.name)
                    put("arguments", b.arguments.toString())
                })
            })
        }
        return if (out.length() > 0) out else null
    }
}

class DeepSeekClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBase(raw: String): String {
        val t = raw.trim().trimEnd('/')
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    private fun toolEndpoint(baseUrl: String, subPath: String): String {
        val base = normalizeBase(baseUrl)
        return if (base.endsWith("/v1")) "$base/tools/$subPath" else "$base/v1/tools/$subPath"
    }

    private fun isDeepSeekEndpoint(baseUrl: String, model: String): Boolean {
        return baseUrl.contains("deepseek", ignoreCase = true) || model.startsWith("deepseek", ignoreCase = true)
    }

    private fun balanceEndpoint(baseUrl: String): String {
        val base = normalizeBase(baseUrl).removeSuffix("/v1")
        return "$base/user/balance"
    }

    /** Official DeepSeek Balance API: GET /user/balance (100% client-side). */
    suspend fun fetchBalance(config: AiConfig): DeepSeekBalanceResult = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先填写 API Key")
        val url = balanceEndpoint(config.baseUrl)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractApiError(body, "余额查询失败 (HTTP ${resp.code})"))
            }
            val root = JSONObject(body)
            val available = root.optBoolean("is_available", false)
            val arr = root.optJSONArray("balance_infos") ?: JSONArray()
            val list = mutableListOf<DeepSeekBalanceCurrency>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val cur = obj.optString("currency").ifBlank { "CNY" }
                list.add(
                    DeepSeekBalanceCurrency(
                        currency = cur,
                        totalBalance = obj.optString("total_balance").ifBlank { "0.00" },
                        grantedBalance = obj.optString("granted_balance").ifBlank { "0.00" },
                        toppedUpBalance = obj.optString("topped_up_balance").ifBlank { "0.00" }
                    )
                )
            }
            DeepSeekBalanceResult(isAvailable = available, balances = list)
        }
    }

    suspend fun testConnection(config: AiConfig): List<String> = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先填写 API Key")
        val url = "${normalizeBase(config.baseUrl)}/models"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractApiError(body, "连接失败 (HTTP ${resp.code})"))
            }
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: JSONArray()
            val models = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) models.add(id)
            }
            models
        }
    }

    /** Official DeepSeek Speech-to-Text API: POST /v1/tools/asr (16-bit PCM WAV or Ogg Opus). */
    suspend fun transcribeWav(config: AiConfig, wavBytes: ByteArray): String = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先配置 DeepSeek API Key")
        val url = toolEndpoint(config.baseUrl, "asr")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "voice.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType())
            )
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractApiError(raw, "语音识别失败 (HTTP ${resp.code})"))
            }
            val parsed = JSONObject(raw)
            parsed.optString("text").trim().ifBlank { throw IOException("未识别到有效语音内容") }
        }
    }

    /** Official DeepSeek Text-to-Speech API: POST /v1/tools/tts (returns WAV bytes). */
    suspend fun synthesizeSpeech(config: AiConfig, text: String): ByteArray = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先配置 DeepSeek API Key")
        val clean = text.trim().take(4000)
        if (clean.isEmpty()) throw IOException("朗读内容为空")
        val url = toolEndpoint(config.baseUrl, "tts")
        val payload = JSONObject().apply {
            put("text", clean)
            put("voice_id", config.ttsVoice.ifBlank { AiConfig.DEFAULT_TTS_VOICE })
            put("format", "wav")
            put("filter_markdown", true)
        }
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                val errTxt = bytes.toString(Charsets.UTF_8)
                throw IOException(extractApiError(errTxt, "语音合成失败 (HTTP ${resp.code})"))
            }
            if (bytes.size < 44) throw IOException("语音音频返回为空")
            bytes
        }
    }

    /** Official DeepSeek OCR API: POST /v1/tools/ocr (PDF, DOCX, PPTX, images). */
    suspend fun ocrDocument(
        config: AiConfig,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): AttachedDocument = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先配置 DeepSeek API Key")
        val url = toolEndpoint(config.baseUrl, "ocr")
        val media = runCatching { mimeType.toMediaType() }.getOrElse { "application/octet-stream".toMediaType() }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName.ifBlank { "document.pdf" }, bytes.toRequestBody(media))
            .addFormDataPart("purpose", "text_recognition")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractApiError(raw, "文档识别失败 (HTTP ${resp.code})"))
            }
            val obj = JSONObject(raw)
            val pages = obj.optJSONArray("pages") ?: JSONArray()
            val pageCount = obj.optInt("page_count", pages.length())
            val sb = StringBuilder()
            for (i in 0 until pages.length()) {
                val p = pages.optJSONObject(i) ?: continue
                val pageText = stripOcrLayoutTokens(p.optString("text"))
                if (pageText.isNotBlank()) {
                    if (pages.length() > 1) sb.appendLine("--- 第 ${i + 1} 页 ---")
                    sb.appendLine(pageText)
                }
            }
            val extracted = sb.toString().trim().take(24_000)
            if (extracted.isEmpty()) throw IOException("文档中未提取到可识别文字")
            AttachedDocument(
                fileName = fileName,
                pageCount = pageCount.coerceAtLeast(1),
                extractedText = extracted
            )
        }
    }

    private fun stripOcrLayoutTokens(raw: String): String {
        return raw
            .replace(Regex("<[｜|]box[｜|]>[\\s\\S]*?<[｜|]/box[｜|]>"), "")
            .replace(Regex("<[｜|]ref[｜|]>([\\s\\S]*?)<[｜|]/ref[｜|]>"), "$1")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    suspend fun chatStreaming(
        config: AiConfig,
        useThinking: Boolean,
        enableWebSearch: Boolean,
        history: List<AiChatMessage>,
        userText: String,
        attachedImages: List<EncodedImage>,
        attachedDocs: List<AttachedDocument>,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        userMemoryPrompt: String = "",
        carryOverSummaryBlock: String = "",
        carryOverMessages: List<AiChatMessage> = emptyList(),
        autoRecallPrompt: String = "",
        memoryStore: AiMemoryStore? = null,
        currentSessionId: String? = null,
        onMemoryMutated: (() -> Unit)? = null,
        onAskBigJingjing: (suspend (topic: String, question: String, context: String) -> String)? = null,
        onReportToBigJingjing: (suspend (topic: String, summary: String, decisions: List<String>, openItems: List<String>) -> String)? = null,
        onReadPersonalMemo: (suspend (query: String, scope: String) -> String)? = null,
        onSyncLedger: (suspend () -> String)? = null,
        onReadPeriodSnapshot: (suspend (periodKey: String) -> String)? = null,
        onProgress: (reasoning: String, content: String, statusNote: String?) -> Unit
    ): AiChatResult = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) {
            throw IOException("请先配置 DeepSeek API Key")
        }

        val hasImages = attachedImages.isNotEmpty()
        val model = when {
            hasImages -> config.visionModel.ifBlank { AiConfig.DEFAULT_VISION_MODEL }
            useThinking -> config.reasonerModel.ifBlank { AiConfig.DEFAULT_REASONER_MODEL }
            else -> config.chatModel.ifBlank { AiConfig.DEFAULT_CHAT_MODEL }
        }
        val isDeepSeek = isDeepSeekEndpoint(config.baseUrl, model)

        val amapKey = config.amapApiKey.trim()
        val amapTools = if (amapKey.isNotEmpty()) {
            if (!AmapMcpClient.hasCachedTools(amapKey)) {
                onProgress("", "", "正在连接高德地图工具...")
            }
            try {
                AmapMcpClient.listTools(amapKey)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        val amapToolMap = amapTools.associateBy { it.exposedName }

        val messages = JSONArray()
        messages.put(JSONObject().apply {
            put("role", "system")
            put(
                "content",
                buildCacheFriendlySystemPrompt(
                    snapshot = snapshot,
                    accounts = accounts,
                    userMemoryPrompt = userMemoryPrompt,
                    carryOverSummaryBlock = carryOverSummaryBlock,
                    amapEnabled = amapTools.isNotEmpty()
                )
            )
        })

        // Append-only context: fixed tail exchanges from the immediately preceding session (frozen for this session)
        // followed by ALL clean messages in the current session (auto-rolled over at 12 turns for KV cache hits).
        val combinedHistory = buildList {
            for (cm in carryOverMessages) {
                if (!cm.isError && !cm.isStreaming) add(cm)
            }
            for (hm in history) {
                if (!hm.isError && !hm.isStreaming) add(hm)
            }
        }
        for (msg in combinedHistory) {
            val textBody = buildString {
                if (msg.role == "user" && msg.imagePreviews.isNotEmpty()) {
                    append("[附带 ${msg.imagePreviews.size} 张账单截图] ")
                }
                if (msg.role == "user" && msg.documentNames.isNotEmpty()) {
                    append("[附带文档: ${msg.documentNames.joinToString(", ")}] ")
                }
                append(msg.text.replace(Regex("""\n?\[已提取\s*\d+\s*条记账草稿\]"""), ""))
            }.trim()
            if (textBody.isNotEmpty()) {
                messages.put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", textBody)
                })
            }
        }

        val docsContext = if (attachedDocs.isNotEmpty()) {
            buildString {
                for (doc in attachedDocs) {
                    appendLine("【附带文档 OCR 提取：${doc.fileName}（共 ${doc.pageCount} 页）】")
                    appendLine(doc.extractedText)
                    appendLine()
                }
            }.trim()
        } else ""

        val effectivePrompt = buildString {
            if (autoRecallPrompt.isNotBlank()) {
                appendLine("【本轮自动召回的鲸鲸记忆上下文（仅供内部参考，自然融入回答即可）】")
                appendLine(autoRecallPrompt)
                appendLine()
                appendLine("【用户本轮消息】")
            }
            val u = userText.trim()
            if (u.isNotEmpty()) appendLine(u)
            else if (hasImages) appendLine("请识别图片中的全部账单交易，结合我的科目表提取准确的记账草稿。")
            else if (attachedDocs.isNotEmpty()) appendLine("请解析这份文档中的账单或保单关键数据，若有需要入账的交易请整理成草稿。")
            if (docsContext.isNotEmpty()) {
                appendLine()
                append(docsContext)
            }
        }.trim()

        if (hasImages) {
            val contentArr = JSONArray()
            contentArr.put(JSONObject().apply {
                put("type", "text")
                put("text", effectivePrompt)
            })
            for (img in attachedImages) {
                contentArr.put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", img.dataUrl)
                    })
                })
            }
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", contentArr)
            })
        } else {
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", effectivePrompt)
            })
        }

        val turnStartedAt = System.currentTimeMillis()
        val proposedDrafts = mutableListOf<AiDraftEntry>()
        val toolTraces = mutableListOf<AiToolCallTrace>()
        val rejectedDrafts = mutableListOf<AiRejectedDraft>()
        var proposedRawCount = 0
        var roundsExecuted = 0
        val allReasoning = StringBuilder()
        val allCitations = LinkedHashMap<String, AiCitation>()
        val accumulatedContent = StringBuilder()
        val canWebSearch = enableWebSearch && isDeepSeek
        val toolsSchema = buildToolsSchema(
            includeWebTools = canWebSearch,
            includeBigJingjingTools = onAskBigJingjing != null,
            includePersonalMemoTool = onReadPersonalMemo != null,
            includeSyncTool = onSyncLedger != null,
            includePeriodSnapshotTool = onReadPeriodSnapshot != null,
            amapTools = amapTools
        )

        val url = "${normalizeBase(config.baseUrl)}/chat/completions"

        for (round in 0 until 8) {
            roundsExecuted = round + 1
            val statusLabel = when {
                round == 0 && hasImages -> "正在识别截图..."
                round == 0 && useThinking -> "正在深度思考..."
                round == 0 -> "正在思考..."
                else -> "正在整理结果..."
            }
            onProgress(allReasoning.toString(), accumulatedContent.toString(), statusLabel)

            val streamResult = executeStreamingRound(
                url = url,
                apiKey = config.apiKey.trim(),
                model = model,
                messages = messages,
                tools = toolsSchema,
                isDeepSeek = isDeepSeek,
                useThinking = useThinking,
                priorReasoning = allReasoning.toString(),
                priorContent = accumulatedContent.toString(),
                onDelta = onProgress
            )

            if (streamResult.reasoning.isNotEmpty()) {
                if (allReasoning.isNotEmpty()) allReasoning.append("\n\n")
                allReasoning.append(streamResult.reasoning.toString().trim())
            }
            allCitations.putAll(streamResult.citations)

            val toolCalls = streamResult.buildToolCallsJson()
            val roundContent = streamResult.content.toString().trim()
            if (roundContent.isNotBlank()) {
                if (accumulatedContent.isNotEmpty()) accumulatedContent.append("\n\n")
                accumulatedContent.append(roundContent)
            }

            if (toolCalls == null || toolCalls.length() == 0) {
                break
            }

            // Append assistant message with tool_calls (preserving reasoning_content per DeepSeek spec)
            messages.put(JSONObject().apply {
                put("role", "assistant")
                put("content", if (roundContent.isNotBlank()) roundContent else JSONObject.NULL)
                val rNow = streamResult.reasoning.toString().trim()
                if (rNow.isNotBlank()) put("reasoning_content", rNow)
                put("tool_calls", toolCalls)
            })

            for (i in 0 until toolCalls.length()) {
                val tc = toolCalls.optJSONObject(i) ?: continue
                val callId = tc.optString("id")
                val fn = tc.optJSONObject("function")
                val fnName = fn?.optString("name").orEmpty()
                val argsRaw = fn?.optString("arguments").orEmpty()
                val args = runCatching { JSONObject(argsRaw) }.getOrDefault(JSONObject())

                val toolStatus = when (fnName) {
                    "web_search" -> {
                        val qPreview = args.optString("query").trim().take(16)
                        if (qPreview.isNotEmpty()) "正在联网搜索「$qPreview」..." else "正在联网搜索..."
                    }
                    "read_url" -> "正在读取网页内容..."
                    "get_financial_summary" -> "正在读取财报总览..."
                    "get_financial_statements" -> "正在查阅五张财报与健康体检..."
                    "get_account_balances" -> "正在核对账户余额..."
                    "search_transactions" -> "正在检索本地流水..."
                    "read_period_snapshot" -> "正在查阅历史账期快照..."
                    "sync_ledger_now" -> "正在同步最新账本..."
                    "memory_search" -> "正在检索记忆库..."
                    "memory_remember" -> "正在写入长期记忆..."
                    "wiki_list" -> "正在查看知识目录..."
                    "wiki_read" -> "正在查阅专题笔记..."
                    "wiki_patch" -> "正在整理专题 Wiki..."
                    "conversation_search", "search_past_conversations" -> "正在翻阅历史对话..."
                    "conversation_read", "read_past_conversation" -> "正在查看历史对话细节..."
                    "ask_big_jingjing" -> "正在与大鲸鲸沟通..."
                    "report_to_big_jingjing" -> "正在向大鲸鲸汇报..."
                    "get_personal_memo" -> "正在查阅个人备忘录..."
                    "read_chat_trace" -> "正在核查运行 Trace..."
                    "propose_entries" -> "正在生成入账预览..."
                    "propose_tx_updates" -> "正在生成改账确认卡..."
                    "propose_tx_deletes" -> "正在生成作废确认卡..."
                    else -> if (fnName.startsWith(AmapMcpClient.TOOL_PREFIX)) {
                        amapToolStatus(fnName, args)
                    } else {
                        "正在处理..."
                    }
                }
                onProgress(allReasoning.toString(), accumulatedContent.toString(), toolStatus)

                val toolStart = System.currentTimeMillis()
                val toolResult = executeLocalTool(
                    name = fnName,
                    args = args,
                    config = config,
                    userQuestion = userText,
                    snapshot = snapshot,
                    accounts = accounts,
                    syncedTxs = syncedTxs,
                    unsynced = unsynced,
                    memoryStore = memoryStore,
                    currentSessionId = currentSessionId,
                    onMemoryMutated = onMemoryMutated,
                    onAskBigJingjing = onAskBigJingjing,
                    onReportToBigJingjing = onReportToBigJingjing,
                    onReadPersonalMemo = onReadPersonalMemo,
                    onSyncLedger = onSyncLedger,
                    onReadPeriodSnapshot = onReadPeriodSnapshot,
                    amapToolMap = amapToolMap,
                    outDrafts = proposedDrafts,
                    outRejectedDrafts = rejectedDrafts,
                    onProposedRawCount = { proposedRawCount += it },
                    outCitations = allCitations
                )
                val toolDur = (System.currentTimeMillis() - toolStart).coerceAtLeast(0L)
                val toolOk = runCatching {
                    val ro = JSONObject(toolResult)
                    if (ro.has("ok")) ro.optBoolean("ok", true) else !ro.has("error")
                }.getOrDefault(true)
                toolTraces.add(
                    AiToolCallTrace(
                        round = round + 1,
                        name = fnName,
                        argsPreview = argsRaw.replace(Regex("\\s+"), " ").trim().take(400),
                        ok = toolOk,
                        resultPreview = toolResult.replace(Regex("\\s+"), " ").trim().take(500),
                        durationMs = toolDur
                    )
                )
                messages.put(JSONObject().apply {
                    put("role", "tool")
                    put("tool_call_id", callId)
                    put("content", toolResult)
                })
            }
        }

        var finalContent = accumulatedContent.toString()
            .replace(Regex("""\n?\[已提取\s*\d+\s*条记账草稿\]"""), "")
            .trim()

        if (proposedDrafts.isEmpty() && finalContent.contains("\"entries\"")) {
            extractFallbackDraftsFromText(finalContent, snapshot, accounts, syncedTxs, unsynced, proposedDrafts)
        }

        if (finalContent.isBlank() && proposedDrafts.isNotEmpty()) {
            finalContent = "已识别并整理出 ${proposedDrafts.size} 笔记账草稿，请核对下方卡片后确认入账。"
        }

        val totalDur = (System.currentTimeMillis() - turnStartedAt).coerceAtLeast(0L)
        AiChatResult(
            replyText = finalContent.ifBlank { "已完成处理。" },
            reasoningText = allReasoning.toString().takeIf { it.isNotBlank() },
            modelUsed = model,
            drafts = proposedDrafts.toList(),
            citations = allCitations.values.toList(),
            trace = AiTurnTraceDraft(
                modelUsed = model,
                rounds = roundsExecuted.coerceAtLeast(1),
                toolCalls = toolTraces.toList(),
                proposedCount = proposedRawCount,
                acceptedCount = proposedDrafts.size,
                rejectedDrafts = rejectedDrafts.toList(),
                durationMs = totalDur
            )
        )
    }

    private suspend fun executeStreamingRound(
        url: String,
        apiKey: String,
        model: String,
        messages: JSONArray,
        tools: JSONArray,
        isDeepSeek: Boolean,
        useThinking: Boolean,
        priorReasoning: String,
        priorContent: String,
        onDelta: (reasoning: String, content: String, statusNote: String?) -> Unit
    ): StreamAccumulator {
        val reqBody = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("tools", tools)
            put("tool_choice", "auto")
            put("stream", true)
            if (isDeepSeek) {
                put("thinking", JSONObject().put("type", if (useThinking) "enabled" else "disabled"))
            }
            // Per DeepSeek docs: do NOT send temperature when thinking mode is enabled
            if (!useThinking && !model.contains("reasoner", ignoreCase = true)) {
                put("temperature", 0.2)
            }
        }

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(reqBody.toString().toRequestBody(jsonMedia))
            .build()

        val acc = StreamAccumulator()
        val call = client.newCall(req)
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IOException(extractApiError(errBody, "DeepSeek 请求失败 (HTTP ${resp.code})"))
            }

            val contentType = resp.header("Content-Type").orEmpty()
            if (!contentType.contains("event-stream", ignoreCase = true)) {
                // Non-streaming fallback if custom proxy ignored stream=true
                val raw = resp.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val msg = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                if (msg != null) {
                    val r = msg.optString("reasoning_content")
                    val c = msg.optString("content")
                    if (r.isNotBlank()) acc.reasoning.append(r)
                    if (c.isNotBlank()) acc.content.append(c)
                    acc.appendAnnotations(msg.optJSONArray("annotations"))
                    msg.optJSONArray("tool_calls")?.let { acc.appendToolDelta(it) }
                }
                return acc
            }

            val stream = resp.body?.byteStream() ?: throw IOException("响应流为空")
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            var lastEmitMs = 0L

            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                if (!trimmed.startsWith("data:")) continue
                val data = trimmed.removePrefix("data:").trim()
                if (data == "[DONE]") break

                val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val choice = chunk.optJSONArray("choices")?.optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta") ?: continue

                var changed = false
                if (!delta.isNull("reasoning_content")) {
                    val rChunk = delta.optString("reasoning_content")
                    if (rChunk.isNotEmpty()) {
                        acc.reasoning.append(rChunk)
                        changed = true
                    }
                }
                if (!delta.isNull("content")) {
                    val cChunk = delta.optString("content")
                    if (cChunk.isNotEmpty()) {
                        acc.content.append(cChunk)
                        changed = true
                    }
                }
                delta.optJSONArray("tool_calls")?.let {
                    acc.appendToolDelta(it)
                }
                acc.appendAnnotations(delta.optJSONArray("annotations"))

                if (changed) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 55L) {
                        lastEmitMs = now
                        val mergedR = buildString {
                            if (priorReasoning.isNotBlank()) append(priorReasoning).append("\n\n")
                            append(acc.reasoning)
                        }.trim()
                        val mergedC = buildString {
                            if (priorContent.isNotBlank()) {
                                append(priorContent)
                                if (acc.content.isNotEmpty()) append("\n\n")
                            }
                            append(acc.content)
                        }
                        val note = if (acc.content.isEmpty() && acc.reasoning.isNotEmpty()) "正在深度思考..." else null
                        onDelta(mergedR, mergedC, note)
                    }
                }
            }

            // Final flush after stream completes: keep explicit tool handoff note if tool_calls follow,
            // so UI never briefly flickers back to "正在深度思考" between reasoning end and tool execution
            val mergedR = buildString {
                if (priorReasoning.isNotBlank()) append(priorReasoning).append("\n\n")
                append(acc.reasoning)
            }.trim()
            val mergedC = buildString {
                if (priorContent.isNotBlank()) {
                    append(priorContent)
                    if (acc.content.isNotEmpty()) append("\n\n")
                }
                append(acc.content)
            }
            val hasPendingToolCalls = acc.buildToolCallsJson()?.let { it.length() > 0 } == true
            val finalFlushNote = if (hasPendingToolCalls) "正在调用工具..." else null
            onDelta(mergedR, mergedC, finalFlushNote)
        }
        } finally {
            cancelHandle.dispose()
        }
        return acc
    }

    /**
     * Linger-style session distillation: generates a crisp headline, a 2-3 sentence unslop summary,
     * structured incremental `edits` across all 7 sections (including persona & experiences),
     * atomic `facts` (`session_facts`), and optional `wikiPatches`.
     */
    suspend fun distillSessionAndMemory(
        config: AiConfig,
        sessionMessages: List<AiChatMessage>,
        currentMemory: Map<String, List<UserMemoryEntry>>,
        existingWikiCatalog: String = "",
        existingHeadline: String = "",
        existingSummary: String = "",
        existingRecentFacts: List<String> = emptyList(),
        incrementalMode: Boolean = false,
        today: String = LocalDate.now().toString()
    ): DistillSessionResult = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先配置 DeepSeek API Key")
        val clean = sessionMessages.filter { !it.isStreaming && !it.isError }
        val transcript = buildString {
            for (m in clean.takeLast(28)) {
                val speaker = if (m.role == "user") "【你】" else "【鲸鲸】"
                appendLine("$speaker ${m.text.take(900)}")
            }
        }.trim()
        if (transcript.isEmpty()) throw IOException("对话内容为空")

        val currentMemJson = UserMemoryEngine.toSectionsJson(currentMemory)
        val cap = UserMemoryEngine.measureCapacity(currentMemory)
        val model = config.chatModel.ifBlank { AiConfig.DEFAULT_CHAT_MODEL }
        val isDeepSeek = isDeepSeekEndpoint(config.baseUrl, model)

        val sysPrompt = """
你是鲸鲸的个人财务与共同经历记忆整理引擎（结构对齐本地 memene_wiki 记忆库）。请根据下方完整对话输出严格 JSON（禁止在 JSON 外输出任何解释文字）：
{
  "headline": "8~18字中文主题标题（直观概括本次核心议题）",
  "summary": "2~3句短句梗概：只写处理了什么问题、关键结论、纠偏教训或已入账结果。禁止套话和嵌套括号。",
  "edits": [
    {
      "op": "add | replace | delete",
      "section": "persona | experiences | profile | accounts_and_rules | income_and_career | goals_and_risk | milestones",
      "old": "当 op 为 replace 或 delete 时，逐字精确匹配当前记忆中的旧条目文本（或字符串数组）",
      "text": "当 op 为 add 或 replace 时的单行简洁中文事实（<=180字，不要在末尾加日期方括号；experiences/milestones 必须以 YYYY-MM-DD 开头）",
      "quote": "当 op 为 add 或 replace 时必填：逐字摘录对话原话（允许用...连接同句）。其中 profile/accounts_and_rules/income_and_career/goals_and_risk/milestones 只能摘录【你】的原话；persona 与 experiences 可摘录【你】或【鲸鲸】的双方对话原话。"
    }
  ],
  "facts": [
    {
      "kind": "lesson | experience | persona | decision | event",
      "text": "1条可长期检索的原子事实/踩坑教训/共同经历/财务口径决策（<=160字；若是鲸鲸算错账、记错科目、漏算余额被指出，请用 kind=lesson 写明具体错在哪以及正确做法）",
      "entities": ["关键词1", "关键词2"]
    }
  ],
  "wikiPatches": [
    {
      "key": "topics/xxx 或 projects/xxx 或 lessons/xxx 或 persona/xxx（仅限小写字母数字斜杠连字符）",
      "type": "topic | project | lesson | persona",
      "title": "专题中文标题",
      "summary": "1~2句简洁摘要",
      "body": "结构化 Markdown 正文要点",
      "append": true
    }
  ]
}

严格守则：
1. edits 写入最高频核心记忆（每轮自动注入）：
   - persona（<=15条）：鲸鲸与用户的相处风格、偏好语气、约定称呼、沟通禁忌（如不喜欢废话/表格重复）。
   - experiences（<=25条，YYYY-MM-DD 开头）：印象深刻的共同经历、鲸鲸犯过的错误（如算错账、漏看科目、重估理解偏差）及后续避坑准则。
   - profile(<=12) / accounts_and_rules(<=20) / income_and_career(<=10) / goals_and_risk(<=12) / milestones(<=20)：稳定长期的个人财务事实与记账口径。
   当前容量 ${cap.currentBytes}/${cap.targetBytes} 字节${if (cap.needsCompact) "（偏满，请优先用 replace 合并相似条目）" else ""}。
2. facts 写入无限扩充的检索库（最多返回 6 条）：值得以后回忆的细节、踩坑教训、某次对账结论或事件；纯闲聊或一次性普通消费买菜若无特别口径则返回 []。
3. wikiPatches 仅在本次对话形成了可沉淀的完整专题/方案/复盘（如某类资产配置规则、保单规划、报销体系或系列避坑指南）时输出（0~2 条），普通日常对话返回 []。
4. 严禁编造对话中没出现过的事实。当前日期：$today
5. 【严格去重守则】以下标注的「当前核心记忆」与「近期已沉淀事实」中已经记录过的内容，**绝对不要重复输出到 edits / facts / wikiPatches**！${if (incrementalMode) "本次为增量沉淀（仅包含上次总结后的新增对话），若新增轮次没有产生新的长期记忆或教训，请直接返回空的 edits: [], facts: [], wikiPatches: []，仅更新概括全段的 headline 与 summary 即可。" else ""}
        """.trimIndent()

        val wikiHint = if (existingWikiCatalog.isNotBlank()) "\n\n【当前已有 Wiki 目录（优先更新已有 key）】\n$existingWikiCatalog" else ""
        val factsHint = if (existingRecentFacts.isNotEmpty()) {
            "\n\n【近期已沉淀事实（严禁重复提取相同或近似内容）】\n" + existingRecentFacts.take(25).joinToString("\n") { "- $it" }
        } else ""
        val prevSummaryHint = if (existingSummary.isNotBlank() || existingHeadline.isNotBlank()) {
            "\n\n【本会话此前已生成的标题与梗概（可在此基础上融合新增进展）】\n标题：$existingHeadline\n梗概：$existingSummary"
        } else ""
        val userPrompt = """
【当前核心记忆 JSON】
$currentMemJson$wikiHint$factsHint$prevSummaryHint

【${if (incrementalMode) "上次总结后的新增对话片段" else "本次对话记录"}】
$transcript
        """.trimIndent()

        val reqBody = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", sysPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
            put("response_format", JSONObject().put("type", "json_object"))
            if (isDeepSeek) {
                put("thinking", JSONObject().put("type", "disabled"))
            }
            if (!model.contains("reasoner", ignoreCase = true)) {
                put("temperature", 0.1)
            }
        }

        val url = "${normalizeBase(config.baseUrl)}/chat/completions"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(reqBody.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException(extractApiError(raw, "记忆提取请求失败 (HTTP ${resp.code})"))
            }
            val content = JSONObject(raw)
                .optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content").orEmpty().trim()
            val cleanedJson = content
                .removePrefix("```json").removePrefix("```")
                .removeSuffix("```").trim()
            val obj = JSONObject(cleanedJson)
            val headline = obj.optString("headline").trim().take(36)
            val summary = obj.optString("summary").trim().take(360)
            val editsArr = obj.optJSONArray("edits") ?: JSONArray()
            val edits = mutableListOf<UserMemoryEdit>()
            for (i in 0 until editsArr.length()) {
                val e = editsArr.optJSONObject(i) ?: continue
                val oldVal = e.opt("old")
                val oldList = when (oldVal) {
                    is JSONArray -> (0 until oldVal.length()).mapNotNull { oldVal.optString(it).takeIf { s -> s.isNotBlank() } }
                    is String -> listOfNotNull(oldVal.takeIf { it.isNotBlank() })
                    else -> emptyList()
                }
                edits.add(
                    UserMemoryEdit(
                        op = e.optString("op"),
                        section = e.optString("section"),
                        oldList = oldList,
                        text = e.optString("text"),
                        quote = e.optString("quote")
                    )
                )
            }
            val factsArr = obj.optJSONArray("facts") ?: JSONArray()
            val facts = mutableListOf<DistilledFactDraft>()
            for (i in 0 until factsArr.length().coerceAtMost(8)) {
                val f = factsArr.optJSONObject(i) ?: continue
                val text = f.optString("text").trim()
                if (text.isEmpty()) continue
                val kind = f.optString("kind", "experience").trim().lowercase()
                val entArr = f.optJSONArray("entities")
                val entities = mutableListOf<String>()
                if (entArr != null) {
                    for (j in 0 until entArr.length()) {
                        val s = entArr.optString(j).trim()
                        if (s.isNotEmpty()) entities.add(s)
                    }
                }
                facts.add(DistilledFactDraft(kind = kind, text = text, entities = entities))
            }
            val wikiArr = obj.optJSONArray("wikiPatches") ?: JSONArray()
            val wikiPatches = mutableListOf<DistilledWikiPatch>()
            for (i in 0 until wikiArr.length().coerceAtMost(3)) {
                val w = wikiArr.optJSONObject(i) ?: continue
                val key = w.optString("key").trim()
                val title = w.optString("title").trim()
                val body = w.optString("body").trim()
                if (key.isEmpty() || (title.isEmpty() && body.isEmpty())) continue
                wikiPatches.add(
                    DistilledWikiPatch(
                        key = key,
                        type = w.optString("type", "topic").trim().lowercase(),
                        title = title,
                        summary = w.optString("summary").trim(),
                        body = body,
                        append = w.optBoolean("append", false)
                    )
                )
            }
            DistillSessionResult(
                headline = headline,
                summary = summary,
                memoryEdits = edits,
                facts = facts,
                wikiPatches = wikiPatches
            )
        }
    }

    /**
     * Prefix-stable system prompt designed to maximize DeepSeek automatic KV Context Cache hits ($0.003/1M).
     * Static rules, Chart of Accounts, and stable long-term memory come FIRST; dynamic date/balances come at the end.
     */
    private fun buildCacheFriendlySystemPrompt(
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        userMemoryPrompt: String = "",
        carryOverSummaryBlock: String = "",
        amapEnabled: Boolean = false
    ): String {
        val staticAccounts = accounts.joinToString("\n") { a ->
            "- ${a.account} | ${a.name} (${a.root})"
        }
        val today = LocalDate.now().toString()
        val closedThrough = snapshot?.closedThrough ?: "尚未冻结"
        val amapBlock = if (amapEnabled) {
            "\n- 你已直连高德地图官方 MCP（工具名以 amap_ 开头）。涉及地点与 POI 查询、周边搜索、地址与经纬度转换、路线规划、距离或耗时、天气查询等地图问题时，直接调用对应的 amap_* 工具获取实时结果，不要转交或甩给大鲸鲸。"
        } else ""
        val memBlock = if (userMemoryPrompt.isNotBlank()) "\n\n$userMemoryPrompt" else ""
        val carryBlock = if (carryOverSummaryBlock.isNotBlank()) "\n\n$carryOverSummaryBlock" else ""

        return """
你是用户的个人 US GAAP / Form 10-K 复式财务助手「鲸鲸」。回答简洁、准确、说人话，可使用清晰简洁的 Markdown（标题、列表、对账表格）排版；绝不编造不存在的账本数据或科目代码。

核心记账规则：
1. 日常消费 -> type="expense", category=Expenses:*, payAccount=支付账户(Assets:Cash:*/A_MMF/信用卡/美团月付/京东白条/抖音月付/花呗)
2. 工资/奖金/分红/副业收入 -> type="income", category=Income:*, payAccount=收款账户(Assets:*)
3. 账户互转（如银行卡转朝朝宝/微信/支付宝/券商/逆回购）-> type="transfer", category=转入账户(Assets:*), payAccount=转出账户(Assets:*)
4. 偿还信用卡/美团月付/京东白条/抖音月付/花呗/招行分期/e招贷 -> type="debt_repay", category=对应负债(Liabilities:*), payAccount=还款资金账户(Assets:*)
5. 替公司垫付报销 -> type="reimburse_pay", category="", payAccount=支付账户
6. 收到公司报销打款 -> type="reimburse_get", category="", payAccount=收款账户
7. 股票或保单市值重估(OCI) -> type="mtm_stock" 或 "mtm_ins", category填对应资产科目(如 Assets:Broker:Stocks 或 Assets:Invest:Insurance:WholeLife), payAccount=""。若用户报的是「最新总市值/最新现金价值」，直接把最新市值填在 targetMarketValue 字段（客户端自动用最新市值减当前账面余额算精确差额，绝不重复累加）；仅当用户明确说「今天涨/跌了多少」时填 amount 增量。

工作原则：
- 你拥有 App 内全部财务数据的完整阅读与改账权限：
  1) 查整体财务状况、五张 10-K 报表（IS/CI/BS/NW/CF）、现金流勾稽、财务健康体检评分、账户明细或历史账期时，直接调用 get_financial_summary / get_financial_statements / get_account_balances / search_transactions / read_period_snapshot（如需拉取远端最新数据可先调用 sync_ledger_now），务必以真实工具返回数据为准并逐项验算。
  2) 严格遵循标准财报（CPA / US GAAP Form 10-K）流动性与偿债口径，禁止自造口语指标词：
     - `cashTotal` = 现金及现金等价物（银行存款、活期现金、货币市场基金/朝朝宝、券商可取资金），用现金偿还负债或购入证券后会同步下降；
     - `shortTermInv` = 短期有价证券（0费率随取万能险现金管理等短期高流动性有价证券）；
     - `cashAndShortTermInv`（或 `quasiLiquidCash`）= 现金及短期有价证券合计（`cashTotal + shortTermInv`，即标准【现金比率 Cash Ratio】的分子）；
     - `cashRatio`（或 `quickCashRatio`）= 现金比率 = `(现金及现金等价物 + 短期有价证券) / 流动负债合计`（严格剔除应收账款及押金）；
     - `currentRatio` = 流动比率 = `流动资产合计 / 流动负债合计`（含应收账款及其他应收款）；
     - `liquidNetFinancial` = 短期净现金头寸 = `现金及现金等价物 + 短期有价证券 − 流动负债合计`（严格剔除长期有价证券/股票与应收款项；除以资产总计即为【净现金资产比】）；
     - `marketableFinancialAssets`（或 `freelyDeployableAssets`）= 可流通金融资产合计（`现金及现金等价物 + 短期有价证券 + 长期有价证券`）；
     - `liquidDebtRatio` = 可流通资产负债率（`负债合计 / 可流通金融资产合计`），与全口径 `debtRatio`（资产负债率 = `负债合计 / 资产总计`）对照披露，防止大额长期保单与受限养老资产摊薄短期真实杠杆。
  3) 新增记账调用 propose_entries；**修改已入账历史流水调用 propose_tx_updates**；**作废/删除已入账或待同步流水调用 propose_tx_deletes**。只要是未冻结账期内的流水，你都可以直接改账或作废（先调用 search_transactions 拿到目标的 txId / clientId，再直接提确认卡片给用户一键确认），**绝对不要把改已入账流水或作废流水推给大鲸鲸或阿霁**。
- 你拥有本地+云端同步的四层长期记忆库（核心人格与经历记忆会每轮自动注入，相关历史事实与 Wiki 目录也会自动召回）。遇到需要深入翻查过往细节时，优先调用 memory_search / wiki_read / conversation_search / conversation_read。
- 当用户纠正你的错误（如算错账、归错科目、漏算余额）、约定你的说话习惯或明确要求「记住这个」时，立刻在当轮调用 memory_remember 将教训或约定写入长期记忆，并真诚记住不重犯；若是长篇专题/规划结论，可调用 wiki_patch 沉淀到 Wiki。
- 当工具列表中包含 web_search / read_url（联网搜索开启）且问题涉及实时行情、最新利率、税法政策、新闻资讯、商品价格或用户发来的链接时，务必先调用 web_search 或 read_url 查证后再作答，不要凭旧记忆猜测。$amapBlock
- 你有一位在云端 24x7 运行的姐姐「大鲸鲸」，她负责统筹用户在电脑/飞书等其他终端的进展、维护跨端长期认知与云端定时提醒。当用户问起电脑/飞书进度、要设定云端定时提醒、想听听姐姐的看法或明确让你找大鲸鲸商量时，直接调用 ask_big_jingjing 与她对话；当你完成重要财务复盘、发现异常开支风险或用户让你把某件事同步给大鲸鲸时，调用 report_to_big_jingjing 向她汇报。
- 当用户问起自己的个人备忘录、临时待办或项目待办清单时，可调用 get_personal_memo 直接查阅同步的个人备忘录。
- 只要用户提供了具体交易信息（文字描述、语音口述、账单截图或 PDF 文档）并希望记账，或明确要求修改/作废某几笔已入账流水，务必在当轮直接调用 propose_entries / propose_tx_updates / propose_tx_deletes 提交结构化确认卡片（多笔全部逐笔提取）。严禁不调用工具而在纯文本里伪造「已提取草稿」「卡片已推送」「已修改」等字样。
- 调用 propose_entries / propose_tx_updates / propose_tx_deletes 后，客户端会在你的回复下方自动渲染「待确认」卡片并回写渲染回执。禁止在正文中再用大段 Markdown 表格重复罗列同样明细，只需用 1-2 句简洁自然的话说明已整理好的要点即可。
- 你拥有只读自查工具 read_chat_trace：当用户反馈「卡片没出来」「工具好像没调」或你需要核查自己前几轮真实的工具调用链、草稿校验过滤原因与客户端卡片实际渲染回执时，直接调用 read_chat_trace 拿真实证据，不要凭记忆或纯文本猜测。
- 面向用户的正文回复一律使用中文交易类型（支出、收入、转账、还债等）和中文账户名，严禁直接露出 transfer、expense、Assets:... 等内部英文代码。
- 金额一律用数字（除 mtm_stock/mtm_ins 外均为正数）；未写年份时按当前年份推断。

用户的真实科目表（生成草稿时必须严格从以下 account 代码中选取）：
$staticAccounts$memBlock$carryBlock

--- 动态账本状态 ---
当前日期：$today
账本冻结截止日：$closedThrough（任何 <= 冻结截止日的交易不可直接入账，需提醒用户先撤销冻结）
        """.trimIndent()
    }

    private fun buildToolsSchema(
        includeWebTools: Boolean,
        includeBigJingjingTools: Boolean = false,
        includePersonalMemoTool: Boolean = false,
        includeSyncTool: Boolean = false,
        includePeriodSnapshotTool: Boolean = false,
        amapTools: List<AmapMcpTool> = emptyList()
    ): JSONArray = JSONArray().apply {
        if (includeWebTools) {
            put(toolDef(
                name = "web_search",
                desc = "使用 DeepSeek 官方搜索引擎联网搜索实时网页资讯、最新市场行情、基金/股票/汇率/理财利率、税法政策或商品信息。支持 site:、-site:、lang:、after:、before: 及引号精确匹配。",
                props = JSONObject().apply {
                    put("query", JSONObject().apply {
                        put("type", "string")
                        put("description", "简洁精准的搜索关键词（1~128字符，可加年份或 site: 限定）")
                    })
                    put("count", JSONObject().apply {
                        put("type", "integer")
                        put("description", "返回结果条数（1~10，默认 6）")
                    })
                    put("need_content", JSONObject().apply {
                        put("type", "boolean")
                        put("description", "是否附带网页正文片段（默认 false，返回的 summary 摘要通常已足够）")
                    })
                },
                required = listOf("query")
            ))
            put(toolDef(
                name = "read_url",
                desc = "使用 DeepSeek Fetch API 读取指定 HTTP/HTTPS 网页的正文内容（返回干净的 Markdown 文本），适合阅读用户发来的链接或深入核查搜索结果的原文细节。",
                props = JSONObject().apply {
                    put("url", JSONObject().apply {
                        put("type", "string")
                        put("description", "完整网页地址（http:// 或 https:// 开头）")
                    })
                },
                required = listOf("url")
            ))
        }
        put(toolDef(
            name = "get_financial_summary",
            desc = "获取 App 本地存储的完整 Form 10-K 财务总览：核心财报 KPI（资产总计、流动/非流动资产、现金及现金等价物 cashTotal、银行存款及活期 cashLiquid、现金等价物/货基 cashEquiv、短期有价证券 shortTermInv、现金及短期有价证券合计 cashAndShortTermInv、可流通金融资产合计 marketableFinancialAssets、应收账款及其他应收款 receivables、长期有价证券 equityFmv、长期保单现金价值 insurance、长期养老及受限基金 retirement、负债合计/流动负债、股东权益总计、短期净现金头寸 liquidNetFinancial、资产负债率 debtRatio、可流通资产负债率 liquidDebtRatio、流动比率 currentRatio、现金比率 cashRatio、本月与当期利润/OCI/自由现金流）、五表勾稽流量（CFO/CFI/CFF/期初期末现金与股东权益）、账本平账校验与历史报告期列表",
            props = JSONObject(),
            required = emptyList()
        ))
        put(toolDef(
            name = "get_financial_statements",
            desc = "完整读取 App 中存储的五张 Form 10-K 财务报表（IS 利润表、CI 综合收益表、BS 资产负债表、NW 权益变动表、CF 现金流量表）逐行科目数据，以及静态财务健康体检评分、各项指标等级、资产配置结构与风险提醒",
            props = JSONObject().apply {
                put("statement", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("ALL", "IS", "CI", "BS", "NW", "CF", "HEALTH")))
                    put("description", "可选：指定读取哪张表或 HEALTH 财务健康报告，默认 ALL（返回全部五张表 + 财务健康体检）")
                })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "get_account_balances",
            desc = "查询 App 内全部账户（资产、负债、权益、收入、支出）的实时余额与报表行分类（如 A_CASH/A_MMF/L_CC/L_SHORT_DEBT）",
            props = JSONObject().apply {
                put("root", JSONObject().apply {
                    put("type", "string")
                    put("description", "可选过滤大类：Assets / Liabilities / Equity / Income / Expenses / ALL（默认 ALL）")
                })
                put("includeZero", JSONObject().apply {
                    put("type", "boolean")
                    put("description", "是否包含零余额科目（默认 false；设为 true 可查看完整科目表）")
                })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "search_transactions",
            desc = "检索 App 内全部已同步流水和待同步/被拒本地草稿，返回精确 txId、clientId、交易类型、借贷双边科目代码及可编辑/可删除状态（修改或作废历史流水前必先调用本工具获取 txId）",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "商户、备注或科目关键词") })
                put("startDate", JSONObject().apply { put("type", "string"); put("description", "起始日期 YYYY-MM-DD") })
                put("endDate", JSONObject().apply { put("type", "string"); put("description", "截止日期 YYYY-MM-DD") })
                put("limit", JSONObject().apply { put("type", "integer"); put("description", "最多返回条数（1~150，默认 40）") })
            },
            required = emptyList()
        ))
        if (includePeriodSnapshotTool) {
            put(toolDef(
                name = "read_period_snapshot",
                desc = "读取指定历史账期（如某已冻结账期 periodKey，从 get_financial_summary 的 periods 列表获取）的完整财报 KPI 与五表勾稽数据，不影响当前界面展示",
                props = JSONObject().apply {
                    put("periodKey", JSONObject().apply { put("type", "string"); put("description", "账期 key（如 LIVE 或具体历史账期 key）") })
                },
                required = listOf("periodKey")
            ))
        }
        if (includeSyncTool) {
            put(toolDef(
                name = "sync_ledger_now",
                desc = "立即触发一次手机端与线上账本服务器的双向同步，拉取最新快照与账户余额（当用户刚在别处改过账或怀疑数据有延迟时调用）",
                props = JSONObject(),
                required = emptyList()
            ))
        }
        put(toolDef(
            name = "memory_search",
            desc = "统一检索鲸鲸的本地长期记忆库，同时返回匹配的专题 Wiki、历史对话摘要（summaries）与原子经历/教训（facts）",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "搜索关键词（如：算错账、保单、朝朝宝、信用卡口径）") })
                put("limit", JSONObject().apply { put("type", "integer"); put("description", "每类最多返回条数，默认 6") })
            },
            required = listOf("query")
        ))
        put(toolDef(
            name = "memory_remember",
            desc = "立即写入一条长期记忆或踩坑教训（当用户纠正你的错误、约定称呼/沟通风格、或说「帮我记住」时立刻调用）",
            props = JSONObject().apply {
                put("target", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("core", "fact")))
                    put("description", "core=写入每轮自动注入的核心记忆（人格/重要教训/核心财务口径）；fact=写入可检索的经历与教训事实库")
                })
                put("category", JSONObject().apply {
                    put("type", "string")
                    put("description", "target=core 时填分区键(persona/experiences/profile/accounts_and_rules/income_and_career/goals_and_risk/milestones)；target=fact 时填类型(lesson/experience/persona/decision/event)")
                })
                put("text", JSONObject().apply { put("type", "string"); put("description", "简洁明确的中文记忆内容（<=160字）") })
                put("entities", JSONObject().apply {
                    put("type", "array")
                    put("items", JSONObject().put("type", "string"))
                    put("description", "可选：便于检索的关键词标签")
                })
            },
            required = listOf("target", "category", "text")
        ))
        put(toolDef(
            name = "wiki_list",
            desc = "列出鲸鲸知识库中全部专题 Wiki 页面目录",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "可选标题或路径关键词过滤") })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "wiki_read",
            desc = "读取某篇专题 Wiki 页面的完整 Markdown 内容",
            props = JSONObject().apply {
                put("key", JSONObject().apply { put("type", "string"); put("description", "Wiki 路径键，如 topics/insurance 或 lessons/accounting") })
            },
            required = listOf("key")
        ))
        put(toolDef(
            name = "wiki_patch",
            desc = "新建或更新一篇专题 Wiki 页面，用于沉淀结构化财务方案、长期跟踪项目或系列踩坑复盘",
            props = JSONObject().apply {
                put("key", JSONObject().apply { put("type", "string"); put("description", "规范路径键，如 topics/cash-management、lessons/math-check") })
                put("type", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("topic", "project", "lesson", "persona")))
                })
                put("title", JSONObject().apply { put("type", "string"); put("description", "中文标题") })
                put("summary", JSONObject().apply { put("type", "string"); put("description", "1~2句简洁摘要") })
                put("body", JSONObject().apply { put("type", "string"); put("description", "Markdown 正文内容") })
                put("append", JSONObject().apply { put("type", "boolean"); put("description", "true=追加到原页面末尾，false=覆盖正文") })
            },
            required = listOf("key", "title", "body")
        ))
        put(toolDef(
            name = "conversation_search",
            desc = "按关键词或日期检索你与用户之前的本地历史对话记录（返回匹配会话标题、梗概与命中片段）",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "搜索关键词（如：保单、国债逆回购、信用卡对账）") })
                put("date", JSONObject().apply { put("type", "string"); put("description", "可选日期前缀过滤，如 YYYY-MM-DD 或 YYYY-MM") })
                put("limit", JSONObject().apply { put("type", "integer"); put("description", "最多返回条数，默认 6") })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "conversation_read",
            desc = "读取某一条历史对话的上下文轮次细节，需传入 conversation_search 返回的 sessionId",
            props = JSONObject().apply {
                put("sessionId", JSONObject().apply { put("type", "string"); put("description", "历史会话 ID") })
                put("query", JSONObject().apply { put("type", "string"); put("description", "可选：按关键词定位命中轮次并带出前后上下文") })
            },
            required = listOf("sessionId")
        ))
        if (includeBigJingjingTools) {
            put(toolDef(
                name = "ask_big_jingjing",
                desc = "主动向云端姐姐「大鲸鲸」发起一次对话、请教或委托（适合查电脑/飞书跨端进展、请她设定 24x7 云端定时提醒、或听取她的全局建议）",
                props = JSONObject().apply {
                    put("topic", JSONObject().apply { put("type", "string"); put("description", "简短主题（如：设今晚9点信用卡提醒 / 查飞书近期进度）") })
                    put("question", JSONObject().apply { put("type", "string"); put("description", "想对大鲸鲸说的话或请她办的具体事项") })
                    put("context", JSONObject().apply { put("type", "string"); put("description", "可选：补充给大鲸鲸的当前财务背景或上下文") })
                },
                required = listOf("question")
            ))
            put(toolDef(
                name = "report_to_big_jingjing",
                desc = "将当前的重要财务体检结论、异常支出提醒或用户交代同步的事项，主动整理并汇报给云端姐姐「大鲸鲸」归档",
                props = JSONObject().apply {
                    put("topic", JSONObject().apply { put("type", "string"); put("description", "汇报主题") })
                    put("summary", JSONObject().apply { put("type", "string"); put("description", "简明扼要的中文摘要") })
                    put("decisions", JSONObject().apply {
                        put("type", "array")
                        put("items", JSONObject().put("type", "string"))
                        put("description", "可选：已确认的关键结论")
                    })
                    put("openItems", JSONObject().apply {
                        put("type", "array")
                        put("items", JSONObject().put("type", "string"))
                        put("description", "可选：后续待跟进事项")
                    })
                },
                required = listOf("topic", "summary")
            ))
        }
        if (includePersonalMemoTool) {
            put(toolDef(
                name = "get_personal_memo",
                desc = "查阅用户同步到云端的个人备忘录（活跃待办）与各项目页待办正文，支持关键词搜索",
                props = JSONObject().apply {
                    put("query", JSONObject().apply { put("type", "string"); put("description", "可选：关键词筛选") })
                    put("scope", JSONObject().apply {
                        put("type", "string")
                        put("enum", JSONArray(listOf("all", "memo", "projects")))
                        put("description", "查询范围：all=全部（默认），memo=仅个人备忘录，projects=仅项目页待办")
                    })
                },
                required = emptyList()
            ))
        }
        put(toolDef(
            name = "read_chat_trace",
            desc = "只读自查你自己的完整对话运行 Trace 记录（包含每轮实际发出的工具调用列表、参数与回执、propose_entries 校验通过与过滤原因、以及客户端 UI 卡片真实渲染状态）。排查卡片未显示或核对工具调用链时调用。",
            props = JSONObject().apply {
                put("scope", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("current_session", "all_sessions")))
                    put("description", "查询范围：current_session=当前会话（默认），all_sessions=跨会话最近轮次")
                })
                put("limit", JSONObject().apply {
                    put("type", "integer")
                    put("description", "返回最近轮次数（1~20，默认 6）")
                })
                put("messageId", JSONObject().apply {
                    put("type", "string")
                    put("description", "可选：精确查询指定 assistantMsgId 的运行 Trace")
                })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "propose_entries",
            desc = "向用户提交 1 笔或多笔结构化记账草稿卡片，由用户核对后一键确认入账",
            props = JSONObject().apply {
                put("entries", JSONObject().apply {
                    put("type", "array")
                    put("items", JSONObject().apply {
                        put("type", "object")
                        put("properties", JSONObject().apply {
                            put("date", JSONObject().apply { put("type", "string"); put("description", "YYYY-MM-DD") })
                            put("type", JSONObject().apply {
                                put("type", "string")
                                put("enum", JSONArray(listOf("expense", "income", "transfer", "debt_repay", "reimburse_pay", "reimburse_get", "mtm_stock", "mtm_ins")))
                            })
                            put("amount", JSONObject().apply { put("type", "number"); put("description", "人民币金额（mtm_stock/mtm_ins 若提供 targetMarketValue 可填 0，由客户端自动算差额）") })
                            put("targetMarketValue", JSONObject().apply { put("type", "number"); put("description", "仅用于 mtm_stock/mtm_ins：用户报出的最新总市值/最新现金价值，客户端会自动减去当前账面余额生成精确变动额") })
                            put("category", JSONObject().apply { put("type", "string"); put("description", "严格匹配科目表中的 Beancount 代码") })
                            put("payAccount", JSONObject().apply { put("type", "string"); put("description", "严格匹配科目表中的资金/信用账户代码") })
                            put("payee", JSONObject().apply { put("type", "string"); put("description", "商户或交易对象") })
                            put("memo", JSONObject().apply { put("type", "string"); put("description", "简明备注说明") })
                        })
                        put("required", JSONArray(listOf("date", "type", "amount", "payee", "memo")))
                    })
                })
            },
            required = listOf("entries")
        ))
        put(toolDef(
            name = "propose_tx_updates",
            desc = "提交 1 笔或多笔「修改已入账历史流水」的确认卡片（支持改付款账户、分类科目、金额、日期、商户或备注；未传字段自动沿用原流水值），用户点确认后直接更新线上账本并刷新报表。调用前请先用 search_transactions 获取准确 txId。",
            props = JSONObject().apply {
                put("updates", JSONObject().apply {
                    put("type", "array")
                    put("items", JSONObject().apply {
                        put("type", "object")
                        put("properties", JSONObject().apply {
                            put("txId", JSONObject().apply { put("type", "string"); put("description", "来自 search_transactions 的目标流水 txId") })
                            put("clientId", JSONObject().apply { put("type", "string"); put("description", "可选：目标流水 clientId（辅助精确定位）") })
                            put("date", JSONObject().apply { put("type", "string"); put("description", "可选：修改后的日期 YYYY-MM-DD") })
                            put("type", JSONObject().apply {
                                put("type", "string")
                                put("enum", JSONArray(listOf("expense", "income", "transfer", "debt_repay", "reimburse_pay", "reimburse_get", "mtm_stock", "mtm_ins")))
                                put("description", "可选：修改后的交易类型，留空沿用原类型")
                            })
                            put("amount", JSONObject().apply { put("type", "number"); put("description", "可选：修改后的金额，留空沿用原金额") })
                            put("category", JSONObject().apply { put("type", "string"); put("description", "可选：修改后的支出/收入/目标科目代码，留空沿用原科目") })
                            put("payAccount", JSONObject().apply { put("type", "string"); put("description", "可选：修改后的付款/收款资金账户代码（如 Assets:Cash:CMB:ZhaoZhaoBao / Liabilities:CreditCard:CMB），留空沿用原账户") })
                            put("payee", JSONObject().apply { put("type", "string"); put("description", "可选：修改后的商户名，留空沿用原商户") })
                            put("memo", JSONObject().apply { put("type", "string"); put("description", "可选：修改后的备注，留空沿用原备注") })
                            put("reason", JSONObject().apply { put("type", "string"); put("description", "可选：一句话修改原因，展示在确认卡上") })
                        })
                        put("required", JSONArray(listOf("txId")))
                    })
                })
            },
            required = listOf("updates")
        ))
        put(toolDef(
            name = "propose_tx_deletes",
            desc = "提交 1 笔或多笔「作废/删除流水」的确认卡片（支持作废未冻结的已入账流水，或清理本地待同步/被拒草稿），用户一键确认后直接执行并同步最新余额。调用前请先用 search_transactions 获取 txId 或 clientId。",
            props = JSONObject().apply {
                put("deletes", JSONObject().apply {
                    put("type", "array")
                    put("items", JSONObject().apply {
                        put("type", "object")
                        put("properties", JSONObject().apply {
                            put("txId", JSONObject().apply { put("type", "string"); put("description", "已入账目标流水的 txId") })
                            put("clientId", JSONObject().apply { put("type", "string"); put("description", "目标流水的 clientId（已入账可选，待同步本地草稿必填）") })
                            put("reason", JSONObject().apply { put("type", "string"); put("description", "简短作废原因（如：重复记账，实际走美团月付）") })
                        })
                    })
                })
            },
            required = listOf("deletes")
        ))
        for (tool in amapTools) {
            put(JSONObject().apply {
                put("type", "function")
                put("function", JSONObject().apply {
                    put("name", tool.exposedName)
                    put("description", tool.description)
                    put("parameters", tool.copyNormalizedParameters())
                })
            })
        }
    }

    private fun amapToolStatus(fnName: String, args: JSONObject): String {
        val lower = fnName.lowercase(Locale.US)
        val city = args.optString("city").trim().take(12)
        val keywords = args.optString("keywords").trim().take(16)
        return when {
            lower.contains("weather") -> if (city.isNotEmpty()) "正在查询「$city」天气..." else "正在查询天气..."
            lower.contains("around") -> if (keywords.isNotEmpty()) "正在搜索周边「$keywords」..." else "正在搜索周边地点..."
            lower.contains("direction") || lower.contains("driving") || lower.contains("walking") ||
                lower.contains("bicycling") || lower.contains("transit") || lower.contains("route") -> "正在规划路线..."
            lower.contains("distance") -> "正在计算距离..."
            lower.contains("geo") -> "正在解析地址与坐标..."
            lower.contains("ip") -> "正在查询 IP 位置..."
            lower.contains("detail") -> "正在查询地点详情..."
            lower.contains("search") || lower.contains("text") -> if (keywords.isNotEmpty()) "正在查询地点「$keywords」..." else "正在查询地点信息..."
            else -> "正在调用高德地图..."
        }
    }

    private fun toolDef(name: String, desc: String, props: JSONObject, required: List<String>): JSONObject {
        return JSONObject().apply {
            put("type", "function")
            put("function", JSONObject().apply {
                put("name", name)
                put("description", desc)
                put("parameters", JSONObject().apply {
                    put("type", "object")
                    put("properties", props)
                    if (required.isNotEmpty()) put("required", JSONArray(required))
                })
            })
        }
    }

    private suspend fun executeLocalTool(
        name: String,
        args: JSONObject,
        config: AiConfig,
        userQuestion: String,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        memoryStore: AiMemoryStore?,
        currentSessionId: String?,
        onMemoryMutated: (() -> Unit)?,
        onAskBigJingjing: (suspend (topic: String, question: String, context: String) -> String)?,
        onReportToBigJingjing: (suspend (topic: String, summary: String, decisions: List<String>, openItems: List<String>) -> String)?,
        onReadPersonalMemo: (suspend (query: String, scope: String) -> String)?,
        onSyncLedger: (suspend () -> String)?,
        onReadPeriodSnapshot: (suspend (periodKey: String) -> String)?,
        amapToolMap: Map<String, AmapMcpTool>,
        outDrafts: MutableList<AiDraftEntry>,
        outRejectedDrafts: MutableList<AiRejectedDraft>,
        onProposedRawCount: (Int) -> Unit,
        outCitations: LinkedHashMap<String, AiCitation>
    ): String {
        return when (name) {
            "web_search" -> executeDeepSeekWebSearch(
                config = config,
                query = args.optString("query"),
                count = args.optInt("count", 6),
                needContent = args.optBoolean("need_content", false),
                oriQuestion = userQuestion,
                outCitations = outCitations
            )
            "read_url" -> executeDeepSeekReadUrl(
                config = config,
                rawUrl = args.optString("url"),
                outCitations = outCitations
            )
            "get_financial_summary" -> {
                if (snapshot == null) return """{"error":"暂无本地财报快照，请先下拉刷新同步"}"""
                val k = snapshot.kpis
                val d = snapshot.diagram
                val periodsArr = JSONArray()
                for (p in snapshot.periods) {
                    periodsArr.put(JSONObject().apply {
                        put("key", p.key)
                        put("label", p.label)
                        put("startDate", p.startDate)
                        put("endDate", p.endDate)
                        put("kind", p.kind)
                        put("locked", p.locked)
                    })
                }
                JSONObject().apply {
                    put("activePeriodKey", snapshot.activePeriodKey)
                    put("activePeriod", snapshot.activePeriodLabel)
                    put("openingDate", snapshot.openingDate)
                    put("asOfDate", snapshot.asOfDate)
                    put("serverTime", snapshot.serverTime)
                    put("closedThrough", snapshot.closedThrough ?: JSONObject.NULL)
                    put("valid", snapshot.valid)
                    put("maxDiff", snapshot.maxDiff)
                    put("totalAssets", k.totalAssets)
                    put("currAssets", k.currAssets)
                    put("nonCurrAssets", k.nonCurrAssets)
                    put("totalLiab", k.totalLiab)
                    put("currLiab", k.currLiab)
                    put("nonCurrLiab", k.nonCurrLiab)
                    put("totalEquity", k.totalEquity)
                    put("cashTotal", k.cashTotal)
                    put("cashLiquid", k.cashLiquid)
                    put("cashEquiv", k.cashEquiv)
                    put("shortTermInv", k.shortTermInv)
                    put("cashAndShortTermInv", k.quasiLiquidCash)
                    put("marketableFinancialAssets", k.freelyDeployableAssets)
                    put("receivables", k.receivables)
                    put("equityFmv", k.equityFmv)
                    put("insurance", k.insurance)
                    put("retirement", k.retirement)
                    put("liquidNetFinancial", k.liquidNetFinancial)
                    put("debtRatio", k.debtRatio)
                    put("liquidDebtRatio", k.liquidDebtRatio)
                    put("currentRatio", k.currentRatio ?: JSONObject.NULL)
                    put("cashRatio", k.quickCashRatio ?: JSONObject.NULL)
                    put("periodDays", k.periodDays)
                    put("mtdIncome", k.mtdIncome)
                    put("mtdExpense", k.mtdExpense)
                    put("mtdNetIncome", k.mtdNetIncome)
                    put("periodIncome", k.ytdIncome)
                    put("periodExpense", k.ytdExpense)
                    put("periodNetIncome", k.ytdNetIncome)
                    put("periodOci", k.ytdOci)
                    put("periodFcf", k.ytdFcf)
                    put("txCount", snapshot.txCount)
                    put("unsyncedCount", unsynced.size)
                    put("diagram", JSONObject().apply {
                        put("begEquity", d.begEquity)
                        put("endEquity", d.endEquity)
                        put("begCash", d.begCash)
                        put("endCash", d.endCash)
                        put("opRev", d.opRev)
                        put("finRev", d.finRev)
                        put("totalOutflow", d.totalOutflow)
                        put("netIncome", d.netIncome)
                        put("ociMtm", d.ociMtm)
                        put("compIncome", d.compIncome)
                        put("cfo", d.cfo)
                        put("cfi", d.cfi)
                        put("cff", d.cff)
                        put("fcf", d.fcf)
                    })
                    put("periods", periodsArr)
                }.toString()
            }
            "get_financial_statements" -> {
                if (snapshot == null) return """{"error":"暂无本地财报快照，请先下拉刷新同步"}"""
                val target = args.optString("statement", "ALL").trim().uppercase().ifBlank { "ALL" }
                fun rowsToJson(rows: List<MobileStatementRowDto>): JSONArray {
                    val arr = JSONArray()
                    for (r in rows) {
                        arr.put(JSONObject().apply {
                            put("label", r.labelStd)
                            if (r.labelPlain.isNotBlank() && r.labelPlain != r.labelStd) put("plain", r.labelPlain)
                            put("kind", r.kind)
                            if (r.value != null) put("value", r.value)
                        })
                    }
                    return arr
                }
                val out = JSONObject().apply {
                    put("activePeriod", snapshot.activePeriodLabel)
                    put("asOfDate", snapshot.asOfDate)
                }
                val st = snapshot.statements
                val stObj = JSONObject()
                if (target == "ALL" || target == "IS") stObj.put("IS", rowsToJson(st.IS))
                if (target == "ALL" || target == "CI") stObj.put("CI", rowsToJson(st.CI))
                if (target == "ALL" || target == "BS") stObj.put("BS", rowsToJson(st.BS))
                if (target == "ALL" || target == "NW") stObj.put("NW", rowsToJson(st.NW))
                if (target == "ALL" || target == "CF") stObj.put("CF", rowsToJson(st.CF))
                if (stObj.length() > 0) out.put("statements", stObj)

                if (target == "ALL" || target == "HEALTH") {
                    val health = FinancialHealthAnalyzer.analyze(snapshot, plainTerm = false)
                    out.put("health", JSONObject().apply {
                        put("score", health.score)
                        put("grade", health.grade)
                        put("level", health.level.name)
                        val mArr = JSONArray()
                        for (m in health.metrics) {
                            mArr.put(JSONObject().apply {
                                put("title", m.title)
                                put("value", m.valueText)
                                put("badge", m.badge)
                                put("level", m.level.name)
                            })
                        }
                        put("metrics", mArr)
                        val aArr = JSONArray()
                        for (a in health.allocations) {
                            aArr.put(JSONObject().apply {
                                put("label", a.label)
                                put("amount", a.amount)
                                put("pct", Math.round(a.pct * 1000.0) / 10.0)
                            })
                        }
                        put("allocations", aArr)
                        put("alerts", JSONArray(health.alerts))
                    })
                }
                out.toString()
            }
            "get_account_balances" -> {
                val rootFilter = args.optString("root", "ALL").trim().ifBlank { "ALL" }
                val includeZero = args.optBoolean("includeZero", false)
                val arr = JSONArray()
                accounts
                    .filter { rootFilter.equals("ALL", ignoreCase = true) || it.root.equals(rootFilter, ignoreCase = true) }
                    .filter { includeZero || abs(it.balance) >= 0.01 || it.root in setOf("Assets", "Liabilities") }
                    .forEach { a ->
                        arr.put(JSONObject().apply {
                            put("account", a.account)
                            put("name", a.name)
                            put("root", a.root)
                            put("row", a.row)
                            put("balance", a.balance)
                        })
                    }
                JSONObject().apply {
                    put("count", arr.length())
                    put("accounts", arr)
                }.toString()
            }
            "search_transactions" -> {
                val q = args.optString("query").trim().lowercase()
                val start = args.optString("startDate").trim()
                val end = args.optString("endDate").trim()
                val limit = args.optInt("limit", 40).coerceIn(1, 150)

                val matched = syncedTxs.filter { tx ->
                    val okQ = q.isEmpty() ||
                        tx.payee.lowercase().contains(q) ||
                        tx.narration.lowercase().contains(q) ||
                        tx.primaryName.lowercase().contains(q) ||
                        tx.counterName.lowercase().contains(q) ||
                        tx.primaryAccount.lowercase().contains(q) ||
                        tx.counterAccount.lowercase().contains(q) ||
                        tx.id.lowercase().contains(q) ||
                        (tx.clientId?.lowercase()?.contains(q) == true)
                    val okStart = start.isEmpty() || tx.date >= start
                    val okEnd = end.isEmpty() || tx.date <= end
                    okQ && okStart && okEnd
                }.take(limit)

                val arr = JSONArray()
                var sumAmt = 0.0
                for (tx in matched) {
                    sumAmt += abs(tx.amount)
                    arr.put(JSONObject().apply {
                        put("txId", tx.id)
                        if (!tx.clientId.isNullOrBlank()) put("clientId", tx.clientId)
                        put("date", tx.date)
                        put("direction", tx.direction)
                        put("txType", tx.txType)
                        put("amount", tx.amount)
                        put("payee", tx.payee)
                        put("narration", tx.narration)
                        put("primaryAccount", tx.primaryAccount)
                        put("primary", tx.primaryName)
                        put("counterAccount", tx.counterAccount)
                        put("counter", tx.counterName)
                        put("locked", tx.locked)
                        put("editable", tx.editable)
                        put("deletable", tx.deletable)
                    })
                }
                val unsyncedArr = JSONArray()
                for (u in unsynced) {
                    val okQ = q.isEmpty() ||
                        u.payee.lowercase().contains(q) ||
                        u.memo.lowercase().contains(q) ||
                        u.category.lowercase().contains(q) ||
                        u.payAccount.lowercase().contains(q)
                    val okStart = start.isEmpty() || u.date >= start
                    val okEnd = end.isEmpty() || u.date <= end
                    if (okQ && okStart && okEnd) {
                        unsyncedArr.put(JSONObject().apply {
                            put("clientId", u.clientId)
                            put("date", u.date)
                            put("type", u.type)
                            put("amount", u.amount)
                            put("payee", u.payee)
                            put("memo", u.memo)
                            put("category", u.category)
                            put("payAccount", u.payAccount)
                            put("status", u.status)
                            if (!u.errorMessage.isNullOrBlank()) put("error", u.errorMessage)
                        })
                    }
                }
                JSONObject().apply {
                    put("count", matched.size)
                    put("totalSyncedCached", syncedTxs.size)
                    put("totalAmount", Math.round(sumAmt * 100.0) / 100.0)
                    put("unsyncedCount", unsynced.size)
                    put("transactions", arr)
                    if (unsyncedArr.length() > 0) put("unsyncedEntries", unsyncedArr)
                }.toString()
            }
            "read_period_snapshot" -> {
                val reader = onReadPeriodSnapshot ?: return """{"error":"当前未绑定账本服务器"}"""
                val key = args.optString("periodKey").trim().ifBlank { "LIVE" }
                runCatching { reader(key) }.getOrElse { err ->
                    JSONObject().put("ok", false).put("error", err.message ?: "读取账期快照失败").toString()
                }
            }
            "sync_ledger_now" -> {
                val syncer = onSyncLedger ?: return """{"error":"当前未绑定账本服务器"}"""
                runCatching { syncer() }.getOrElse { err ->
                    JSONObject().put("ok", false).put("error", err.message ?: "同步账本失败").toString()
                }
            }
            "memory_search" -> {
                if (memoryStore == null) return """{"summaries":[],"facts":[]}"""
                val q = args.optString("query").trim()
                val limit = args.optInt("limit", 6).coerceIn(1, 15)
                memoryStore.searchMemoryUnified(
                    query = q,
                    excludeSessionId = currentSessionId,
                    limit = limit
                ).toString()
            }
            "memory_remember" -> {
                if (memoryStore == null) return """{"error":"记忆库未就绪"}"""
                val target = args.optString("target", "fact").trim().lowercase()
                val category = args.optString("category").trim().lowercase()
                val text = args.optString("text").trim()
                if (text.isEmpty()) return """{"error":"记忆内容不能为空"}"""
                val entities = mutableListOf<String>()
                args.optJSONArray("entities")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotEmpty()) entities.add(s)
                    }
                }
                if (target == "core") {
                    val secKey = if (UserMemoryEngine.SECTION_BY_KEY.containsKey(category)) category else "experiences"
                    val cur = memoryStore.getUserMemoryBundle()
                    val added = UserMemoryEngine.addManualEntry(cur.sections, secKey, text)
                    if (added.isSuccess) {
                        memoryStore.commitUserMemory(added.getOrThrow(), reason = "鲸鲸实时记住：$secKey")
                        onMemoryMutated?.invoke()
                        JSONObject().put("ok", true).put("target", "core").put("section", secKey).toString()
                    } else {
                        // Fallback to atomic fact store if core section is full or duplicate
                        val factKind = if (secKey == "persona") "persona" else "lesson"
                        memoryStore.addFact(factKind, text, entities, sourceId = currentSessionId.orEmpty())
                        onMemoryMutated?.invoke()
                        JSONObject().put("ok", true).put("target", "fact").put("note", added.exceptionOrNull()?.message ?: "已转存至经历库").toString()
                    }
                } else {
                    val kind = category.ifBlank { "experience" }
                    val saved = memoryStore.addFact(kind, text, entities, sourceId = currentSessionId.orEmpty())
                    if (saved != null) onMemoryMutated?.invoke()
                    JSONObject().put("ok", true).put("target", "fact").put("id", saved?.id ?: "duplicate").toString()
                }
            }
            "wiki_list" -> {
                if (memoryStore == null) return """{"pages":[]}"""
                val q = args.optString("query").trim()
                val pages = memoryStore.listWikiPages(q)
                val arr = JSONArray()
                for (p in pages.take(40)) {
                    arr.put(JSONObject().apply {
                        put("key", p.pageKey)
                        put("type", p.type)
                        put("title", p.title)
                        put("summary", p.summary)
                    })
                }
                JSONObject().put("pages", arr).toString()
            }
            "wiki_read" -> {
                if (memoryStore == null) return """{"error":"记忆库未就绪"}"""
                val key = args.optString("key").trim()
                val page = memoryStore.getWikiPage(key) ?: return """{"error":"未找到 Wiki 页面: $key"}"""
                JSONObject().apply {
                    put("key", page.pageKey)
                    put("type", page.type)
                    put("title", page.title)
                    put("summary", page.summary)
                    put("body", page.body)
                }.toString()
            }
            "wiki_patch" -> {
                if (memoryStore == null) return """{"error":"记忆库未就绪"}"""
                val key = args.optString("key").trim()
                val title = args.optString("title").trim()
                val body = args.optString("body").trim()
                if (key.isEmpty() || (title.isEmpty() && body.isEmpty())) {
                    return """{"error":"缺少 key、title 或 body"}"""
                }
                val saved = memoryStore.upsertWikiPage(
                    pageKey = key,
                    type = args.optString("type", "topic"),
                    title = title,
                    summary = args.optString("summary", ""),
                    body = body,
                    appendMode = args.optBoolean("append", false)
                )
                onMemoryMutated?.invoke()
                JSONObject().put("ok", true).put("key", saved.pageKey).put("title", saved.title).toString()
            }
            "conversation_search", "search_past_conversations" -> {
                if (memoryStore == null) return """{"hits":[]}"""
                val q = args.optString("query").trim()
                val datePrefix = args.optString("date").trim().takeIf { it.isNotEmpty() }
                val limit = args.optInt("limit", 6).coerceIn(1, 15)
                val hits = memoryStore.searchConversations(
                    query = q,
                    datePrefix = datePrefix,
                    excludeSessionId = currentSessionId,
                    limit = limit
                )
                val arr = JSONArray()
                for (h in hits) {
                    arr.put(JSONObject().apply {
                        put("sessionId", h.sessionId)
                        put("date", h.sessionDate)
                        put("title", h.title)
                        put("summary", h.summary)
                        put("turnCount", h.turnCount)
                        put("snippet", h.snippet)
                    })
                }
                JSONObject().put("hits", arr).toString()
            }
            "conversation_read", "read_past_conversation" -> {
                if (memoryStore == null) return """{"error":"记忆库未就绪"}"""
                val sid = args.optString("sessionId").trim()
                if (sid.isEmpty()) return """{"error":"缺少 sessionId"}"""
                val q = args.optString("query").trim().takeIf { it.isNotEmpty() }
                memoryStore.readConversationContext(sessionId = sid, query = q, contextTurns = 2).toString()
            }
            "ask_big_jingjing" -> {
                val bridge = onAskBigJingjing ?: return """{"error":"当前未连接云端大鲸鲸服务"}"""
                val topic = args.optString("topic").trim()
                val question = args.optString("question").trim()
                val ctx = args.optString("context").trim()
                if (question.isEmpty()) return """{"error":"question 不能为空"}"""
                runCatching {
                    val reply = bridge(topic, question, ctx)
                    JSONObject().apply {
                        put("ok", true)
                        put("from", "大鲸鲸")
                        put("reply", reply)
                    }.toString()
                }.getOrElse { err ->
                    JSONObject().apply {
                        put("ok", false)
                        put("error", err.message ?: "暂时联系不上大鲸鲸")
                    }.toString()
                }
            }
            "report_to_big_jingjing" -> {
                val reporter = onReportToBigJingjing ?: return """{"error":"当前未连接云端大鲸鲸服务"}"""
                val topic = args.optString("topic").trim()
                val summary = args.optString("summary").trim()
                if (topic.isEmpty() || summary.isEmpty()) return """{"error":"topic 和 summary 不能为空"}"""
                val decArr = args.optJSONArray("decisions")
                val decisions = buildList {
                    if (decArr != null) for (i in 0 until decArr.length()) {
                        decArr.optString(i)?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                }
                val openArr = args.optJSONArray("openItems")
                val openItems = buildList {
                    if (openArr != null) for (i in 0 until openArr.length()) {
                        openArr.optString(i)?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                }
                runCatching {
                    reporter(topic, summary, decisions, openItems)
                    JSONObject().apply {
                        put("ok", true)
                        put("message", "已同步给大鲸鲸")
                    }.toString()
                }.getOrElse { err ->
                    JSONObject().apply {
                        put("ok", false)
                        put("error", err.message ?: "同步给大鲸鲸失败")
                    }.toString()
                }
            }
            "get_personal_memo" -> {
                val reader = onReadPersonalMemo ?: return """{"error":"当前未连接个人备忘录服务"}"""
                val query = args.optString("query").trim()
                val scope = args.optString("scope", "all").trim().lowercase()
                runCatching { reader(query, scope) }.getOrElse { err ->
                    JSONObject().apply {
                        put("ok", false)
                        put("error", err.message ?: "读取个人备忘录失败")
                    }.toString()
                }
            }
            "read_chat_trace" -> {
                val store = memoryStore ?: return """{"ok":false,"error":"本地存储未初始化"}"""
                val scope = args.optString("scope", "current_session").trim().ifBlank { "current_session" }
                val limit = args.optInt("limit", 6).coerceIn(1, 20)
                val msgId = args.optString("messageId").trim()
                store.readChatTracesJson(
                    currentSessionId = currentSessionId,
                    scope = scope,
                    messageId = msgId,
                    limit = limit
                )
            }
            "propose_entries" -> {
                val arr = args.optJSONArray("entries") ?: JSONArray()
                onProposedRawCount(arr.length())
                val roundRejected = mutableListOf<AiRejectedDraft>()
                val added = parseAndValidateDrafts(arr, snapshot, accounts, syncedTxs, unsynced, roundRejected)
                outDrafts.addAll(added)
                outRejectedDrafts.addAll(roundRejected)
                val rejArr = JSONArray()
                for (r in roundRejected) {
                    rejArr.put(JSONObject().apply {
                        put("index", r.index)
                        put("reason", r.reason)
                    })
                }
                JSONObject().apply {
                    put("ok", added.isNotEmpty())
                    put("submittedCount", arr.length())
                    put("acceptedCount", added.size)
                    put("rejectedCount", roundRejected.size)
                    if (roundRejected.isNotEmpty()) put("rejectedReasons", rejArr)
                    put(
                        "message",
                        when {
                            arr.length() == 0 -> "entries 数组为空，未生成草稿卡片，请补充具体交易条目。"
                            added.isEmpty() -> "提交的 ${arr.length()} 条草稿全部未通过校验（详见 rejectedReasons），客户端不会渲染卡片，请修正参数后重试或如实说明。"
                            roundRejected.isNotEmpty() -> "已接收 ${added.size}/${arr.length()} 条待确认草稿，另有 ${roundRejected.size} 条被过滤（见 rejectedReasons），请简洁回复并核对。"
                            else -> "已接收 ${added.size} 条待确认草稿等待客户端渲染，请简洁回复用户并提醒核对。"
                        }
                    )
                }.toString()
            }
            "propose_tx_updates" -> {
                val arr = args.optJSONArray("updates") ?: JSONArray()
                onProposedRawCount(arr.length())
                val roundRejected = mutableListOf<AiRejectedDraft>()
                val added = parseAndValidateUpdateDrafts(arr, snapshot, accounts, syncedTxs, roundRejected)
                outDrafts.addAll(added)
                outRejectedDrafts.addAll(roundRejected)
                val rejArr = JSONArray()
                for (r in roundRejected) {
                    rejArr.put(JSONObject().apply {
                        put("index", r.index)
                        put("reason", r.reason)
                    })
                }
                JSONObject().apply {
                    put("ok", added.isNotEmpty())
                    put("submittedCount", arr.length())
                    put("acceptedCount", added.size)
                    put("rejectedCount", roundRejected.size)
                    if (roundRejected.isNotEmpty()) put("rejectedReasons", rejArr)
                    put(
                        "message",
                        when {
                            arr.length() == 0 -> "updates 数组为空，未生成改账确认卡。"
                            added.isEmpty() -> "提交的 ${arr.length()} 条改账请求均未通过校验（详见 rejectedReasons），请先调用 search_transactions 核对 txId 和账户代码。"
                            roundRejected.isNotEmpty() -> "已生成 ${added.size}/${arr.length()} 条改账确认卡，另有 ${roundRejected.size} 条未通过（见 rejectedReasons），请简洁回复提醒用户确认。"
                            else -> "已生成 ${added.size} 条改账确认卡等待用户一键确认，请简洁说明变更要点。"
                        }
                    )
                }.toString()
            }
            "propose_tx_deletes" -> {
                val arr = args.optJSONArray("deletes") ?: JSONArray()
                onProposedRawCount(arr.length())
                val roundRejected = mutableListOf<AiRejectedDraft>()
                val added = parseAndValidateDeleteDrafts(arr, snapshot, accounts, syncedTxs, unsynced, roundRejected)
                outDrafts.addAll(added)
                outRejectedDrafts.addAll(roundRejected)
                val rejArr = JSONArray()
                for (r in roundRejected) {
                    rejArr.put(JSONObject().apply {
                        put("index", r.index)
                        put("reason", r.reason)
                    })
                }
                JSONObject().apply {
                    put("ok", added.isNotEmpty())
                    put("submittedCount", arr.length())
                    put("acceptedCount", added.size)
                    put("rejectedCount", roundRejected.size)
                    if (roundRejected.isNotEmpty()) put("rejectedReasons", rejArr)
                    put(
                        "message",
                        when {
                            arr.length() == 0 -> "deletes 数组为空，未生成作废确认卡。"
                            added.isEmpty() -> "提交的 ${arr.length()} 条作废请求均未通过校验（详见 rejectedReasons），请先调用 search_transactions 核对 txId。"
                            roundRejected.isNotEmpty() -> "已生成 ${added.size}/${arr.length()} 条作废确认卡，另有 ${roundRejected.size} 条未通过（见 rejectedReasons），请简洁说明。"
                            else -> "已生成 ${added.size} 条作废确认卡等待用户一键确认，请简洁说明。"
                        }
                    )
                }.toString()
            }
            else -> {
                val amapTool = amapToolMap[name]
                if (amapTool != null && config.amapApiKey.isNotBlank()) {
                    AmapMcpClient.callTool(config.amapApiKey.trim(), amapTool.rawName, args)
                } else {
                    """{"error":"未知工具: $name"}"""
                }
            }
        }
    }

    /**
     * DeepSeek official standalone Search API: POST /v1/tools/search.
     * Built for agentic tool-calling loops alongside custom function tools (unlike server-side
     * `deepseek_web_search`, which cannot be mixed with custom tools on `/chat/completions`).
     */
    private suspend fun executeDeepSeekWebSearch(
        config: AiConfig,
        query: String,
        count: Int,
        needContent: Boolean,
        oriQuestion: String,
        outCitations: LinkedHashMap<String, AiCitation>
    ): String {
        val cleanQuery = query.trim().take(128)
        if (cleanQuery.isEmpty()) return """{"ok":false,"error":"query 不能为空"}"""
        val clampedCount = count.coerceIn(1, 10)
        val payload = JSONObject().apply {
            put("query", cleanQuery)
            put("count", clampedCount)
            put("need_content", needContent)
            val cleanOri = oriQuestion.trim().take(128)
            if (cleanOri.isNotEmpty()) put("ori_question", cleanOri)
        }
        val url = toolEndpoint(config.baseUrl, "search")
        return try {
            val (code, rawBody) = postJsonWithRetry(url, config.apiKey.trim(), payload)
            if (code !in 200..299) {
                val msg = extractApiError(rawBody, "联网搜索请求失败 (HTTP $code)")
                JSONObject().apply {
                    put("ok", false)
                    put("status", code)
                    put("error", msg)
                }.toString()
            } else {
                val parsed = JSONObject(rawBody)
                val rawResults = parsed.optJSONArray("results") ?: JSONArray()
                val formatted = JSONArray()
                for (i in 0 until rawResults.length()) {
                    val item = rawResults.optJSONObject(i) ?: continue
                    val title = if (item.isNull("title")) "" else item.optString("title").trim()
                    val resUrl = if (item.isNull("url")) "" else item.optString("url").trim()
                    val siteName = if (item.isNull("site_name")) "" else item.optString("site_name").trim()
                    val date = if (item.isNull("date")) "" else item.optString("date").trim()
                    val summary = if (item.isNull("summary")) "" else item.optString("summary").trim()
                    val snippet = if (item.isNull("snippet")) "" else item.optString("snippet").trim()
                    val score = item.optDouble("rerank_score", 0.0)
                    val authority = item.optInt("authority", -1)

                    if (resUrl.isNotBlank() && outCitations.size < 8 && !outCitations.containsKey(resUrl)) {
                        val citTitle = title.ifBlank { siteName.ifBlank { resUrl } }
                        outCitations[resUrl] = AiCitation(title = citTitle, url = resUrl)
                    }

                    formatted.put(JSONObject().apply {
                        put("title", title)
                        put("url", resUrl)
                        if (siteName.isNotBlank()) put("site_name", siteName)
                        if (date.isNotBlank()) put("date", date)
                        put("rerank_score", Math.round(score * 100.0) / 100.0)
                        if (authority >= 0) put("authority", authority)
                        put("summary", summary.ifBlank { snippet }.take(900))
                        if (needContent && !item.isNull("content")) {
                            val content = item.optString("content").trim()
                            if (content.isNotBlank()) put("content", content.take(3000))
                        }
                    })
                }
                JSONObject().apply {
                    put("ok", true)
                    put("query", cleanQuery)
                    put("count", formatted.length())
                    put("results", formatted)
                }.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            JSONObject().apply {
                put("ok", false)
                put("error", err.message ?: "联网搜索网络异常")
            }.toString()
        }
    }

    /** DeepSeek official standalone Fetch API: POST /v1/tools/fetch (returns page Markdown). */
    private suspend fun executeDeepSeekReadUrl(
        config: AiConfig,
        rawUrl: String,
        outCitations: LinkedHashMap<String, AiCitation>
    ): String {
        val targetUrl = rawUrl.trim()
        if (targetUrl.isEmpty() || targetUrl.length > 8192) {
            return """{"ok":false,"error":"无效的网页 URL"}"""
        }
        val validUri = runCatching {
            val u = URI(targetUrl)
            val schemeOk = u.scheme.equals("http", ignoreCase = true) || u.scheme.equals("https", ignoreCase = true)
            schemeOk && !u.host.isNullOrBlank() && u.userInfo == null
        }.getOrDefault(false)
        if (!validUri) {
            return """{"ok":false,"error":"仅支持无鉴权信息的 http/https 完整链接"}"""
        }

        val endpoint = toolEndpoint(config.baseUrl, "fetch")
        val payload = JSONObject().put("url", targetUrl)
        return try {
            val (code, rawBody) = postJsonWithRetry(endpoint, config.apiKey.trim(), payload)
            if (code !in 200..299) {
                val hint = when (code) {
                    403 -> "目标网页受安全策略限制无法读取"
                    404 -> "未能从该链接提取到有效网页正文（页面不可访问或无正文）"
                    402 -> "DeepSeek 账户余额不足，请先充值"
                    else -> extractApiError(rawBody, "网页读取失败 (HTTP $code)")
                }
                JSONObject().apply {
                    put("ok", false)
                    put("status", code)
                    put("url", targetUrl)
                    put("error", hint)
                }.toString()
            } else {
                val parsed = JSONObject(rawBody)
                val title = if (parsed.isNull("title")) "" else parsed.optString("title").trim()
                val fullContent = if (parsed.isNull("content")) "" else parsed.optString("content").trim()
                if (outCitations.size < 8 && !outCitations.containsKey(targetUrl)) {
                    outCitations[targetUrl] = AiCitation(title = title.ifBlank { targetUrl }, url = targetUrl)
                }
                val maxChars = 12_000
                val truncated = fullContent.length > maxChars
                JSONObject().apply {
                    put("ok", true)
                    put("url", targetUrl)
                    put("title", title)
                    put("content", fullContent.take(maxChars))
                    if (truncated) put("truncated", true)
                }.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            JSONObject().apply {
                put("ok", false)
                put("url", targetUrl)
                put("error", err.message ?: "网页读取网络异常")
            }.toString()
        }
    }

    /** Executes an idempotent JSON POST with 1 transient retry on HTTP 408/429/5xx per DeepSeek spec. */
    private suspend fun postJsonWithRetry(
        url: String,
        apiKey: String,
        payload: JSONObject
    ): Pair<Int, String> {
        val bodyStr = payload.toString()
        var lastCode = 0
        var lastBody = ""
        for (attempt in 0..1) {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "application/json")
                .post(bodyStr.toRequestBody(jsonMedia))
                .build()
            val call = client.newCall(req)
            val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }
            try {
                call.execute().use { resp ->
                    lastCode = resp.code
                    lastBody = resp.body?.string().orEmpty()
                }
            } finally {
                cancelHandle.dispose()
            }
            val retryable = lastCode == 408 || lastCode == 429 || lastCode in 500..599
            if (!retryable || attempt == 1) break
            delay(700L)
        }
        return lastCode to lastBody
    }

    private fun parseAndValidateDrafts(
        arr: JSONArray,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        outRejected: MutableList<AiRejectedDraft>? = null
    ): List<AiDraftEntry> {
        val validAccs = accounts.map { it.account }.toSet()
        val closedThrough = snapshot?.closedThrough
        val today = LocalDate.now().toString()
        val defaultPay = accounts.firstOrNull { it.row in setOf("A_CASH", "A_MMF", "L_CC") }?.account ?: "Assets:Cash:WeChat"
        val defaultExp = accounts.firstOrNull { it.account == "Expenses:Living:Food" }?.account
            ?: accounts.firstOrNull { it.root == "Expenses" }?.account
            ?: "Expenses:Living:Food"
        val defaultInc = accounts.firstOrNull { it.root == "Income" }?.account ?: "Income:Salary"

        val out = mutableListOf<AiDraftEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                outRejected?.add(AiRejectedDraft(i, "条目不是有效的 JSON 对象", arr.opt(i)?.toString()?.take(120).orEmpty()))
                continue
            }
            val rawDate = o.optString("date").trim()
            val date = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else today
            val type = o.optString("type").trim().ifBlank { "expense" }
            var cat = o.optString("category").trim()
            var pay = o.optString("payAccount").trim()
            if (validAccs.isNotEmpty()) {
                if (cat.isNotBlank() && cat !in validAccs) {
                    cat = when (type) {
                        "income" -> defaultInc
                        "expense" -> defaultExp
                        else -> ""
                    }
                }
                if (pay.isNotBlank() && pay !in validAccs) {
                    pay = defaultPay
                }
            }
            if (type == "expense" && cat.isBlank()) cat = defaultExp
            if (type == "income" && cat.isBlank()) cat = defaultInc
            if (type == "mtm_stock" && cat.isBlank()) cat = "Assets:Broker:Stocks"
            if (type == "mtm_ins" && cat.isBlank()) cat = "Assets:Invest:Insurance:WholeLife"
            if (type !in setOf("mtm_stock", "mtm_ins") && pay.isBlank()) pay = defaultPay

            var memoOverride: String? = null
            val rawAmt = if (type in setOf("mtm_stock", "mtm_ins") && o.has("targetMarketValue") && !o.isNull("targetMarketValue")) {
                val targetMv = o.optDouble("targetMarketValue", Double.NaN)
                if (!targetMv.isNaN() && targetMv >= 0.0) {
                    val bookBal = accounts.firstOrNull { it.account == cat }?.balance ?: 0.0
                    memoOverride = "市值重估至 ¥${String.format(Locale.US, "%.2f", targetMv)}"
                    Math.round((targetMv - bookBal) * 100.0) / 100.0
                } else {
                    o.optDouble("amount", 0.0)
                }
            } else {
                o.optDouble("amount", 0.0)
            }
            if (rawAmt.isNaN() || abs(rawAmt) < 0.01) {
                outRejected?.add(
                    AiRejectedDraft(
                        index = i,
                        reason = "金额无效或为 0 (amount=${o.opt("amount")}, targetMarketValue=${o.opt("targetMarketValue")})",
                        rawPreview = o.toString().take(160)
                    )
                )
                continue
            }
            val amount = if (type in setOf("mtm_stock", "mtm_ins")) rawAmt else abs(rawAmt)

            val payee = o.optString("payee").trim()
            val memo = o.optString("memo").trim().ifBlank { memoOverride ?: payee.ifBlank { "AI 识别记账" } }

            val dupSynced = syncedTxs.any { it.date == date && abs(abs(it.amount) - abs(amount)) < 0.01 }
            val dupPending = unsynced.any { it.date == date && abs(abs(it.amount) - abs(amount)) < 0.01 }
            val dupHint = if (dupSynced || dupPending) "账本当日已有同金额记录" else null
            val frozenWarn = if (!closedThrough.isNullOrBlank() && date <= closedThrough) {
                "该日期在已冻结账期内（截止 $closedThrough），无法直接入账"
            } else null

            out.add(
                AiDraftEntry(
                    date = date,
                    type = type,
                    amount = Math.round(amount * 100.0) / 100.0,
                    category = cat,
                    payAccount = pay,
                    payee = payee,
                    memo = memo,
                    duplicateHint = dupHint,
                    frozenWarning = frozenWarn
                )
            )
        }
        return out
    }

    private fun parseAndValidateUpdateDrafts(
        arr: JSONArray,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        outRejected: MutableList<AiRejectedDraft>
    ): List<AiDraftEntry> {
        val validAccs = accounts.map { it.account }.toSet()
        val accNameByCode = accounts.associate { it.account to it.name }
        val closedThrough = snapshot?.closedThrough
        val out = mutableListOf<AiDraftEntry>()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                outRejected.add(AiRejectedDraft(i, "条目不是有效的 JSON 对象", arr.opt(i)?.toString()?.take(120).orEmpty()))
                continue
            }
            val rawTxId = o.optString("txId").trim()
            val rawClientId = o.optString("clientId").trim()
            val target = syncedTxs.firstOrNull { tx ->
                (rawTxId.isNotBlank() && tx.id == rawTxId) ||
                    (rawClientId.isNotBlank() && tx.clientId == rawClientId) ||
                    (rawTxId.isNotBlank() && tx.clientId == rawTxId)
            }
            if (target == null) {
                outRejected.add(AiRejectedDraft(i, "未在本地已同步流水中找到目标交易 (txId=$rawTxId, clientId=$rawClientId)", o.toString().take(160)))
                continue
            }
            if (!target.editable) {
                val reason = if (target.locked) "目标流水在已冻结账期内，无法修改" else "目标流水为期初/多行分录，不支持直接结构化修改"
                outRejected.add(AiRejectedDraft(i, reason, "${target.date} ${target.payee} ¥${target.amount}"))
                continue
            }

            // Mirror LedgerScreen.buildEditTargetFromSynced exact field mapping
            val origType = target.txType.ifBlank { target.direction }
            val origCat = when (origType) {
                "reimburse_pay", "reimburse_get" -> ""
                else -> target.primaryAccount
            }
            val origPay = when (origType) {
                "reimburse_get" -> target.primaryAccount
                "mtm_stock", "mtm_ins" -> ""
                else -> target.counterAccount
            }
            val origAmt = if (origType in setOf("mtm_stock", "mtm_ins")) target.amount else abs(target.amount)

            val rawDate = o.optString("date").trim()
            val newDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else target.date
            val newType = o.optString("type").trim().ifBlank { origType }
            val newCatRaw = o.optString("category").trim().ifBlank { origCat }
            val newPayRaw = o.optString("payAccount").trim().ifBlank { origPay }
            if (validAccs.isNotEmpty()) {
                if (newCatRaw.isNotBlank() && newCatRaw !in validAccs) {
                    outRejected.add(AiRejectedDraft(i, "无效的目标科目代码: $newCatRaw", o.toString().take(160)))
                    continue
                }
                if (newPayRaw.isNotBlank() && newPayRaw !in validAccs) {
                    outRejected.add(AiRejectedDraft(i, "无效的资金/信用账户代码: $newPayRaw", o.toString().take(160)))
                    continue
                }
            }
            val newAmtRaw = if (o.has("amount") && !o.isNull("amount")) o.optDouble("amount", origAmt) else origAmt
            if (newAmtRaw.isNaN() || abs(newAmtRaw) < 0.01) {
                outRejected.add(AiRejectedDraft(i, "修改后的金额无效", o.toString().take(160)))
                continue
            }
            val newAmt = if (newType in setOf("mtm_stock", "mtm_ins")) newAmtRaw else abs(newAmtRaw)
            val newPayee = o.optString("payee").trim().ifBlank { target.payee }
            val newMemo = o.optString("memo").trim().ifBlank { target.narration }
            val reasonNote = o.optString("reason").trim()

            val diffs = mutableListOf<String>()
            if (newPayRaw != origPay) {
                val fromName = accNameByCode[origPay] ?: origPay.substringAfterLast(':')
                val toName = accNameByCode[newPayRaw] ?: newPayRaw.substringAfterLast(':')
                diffs.add("付款：$fromName → $toName")
            }
            if (newCatRaw != origCat && newCatRaw.isNotBlank()) {
                val fromName = accNameByCode[origCat] ?: origCat.substringAfterLast(':')
                val toName = accNameByCode[newCatRaw] ?: newCatRaw.substringAfterLast(':')
                diffs.add("科目：$fromName → $toName")
            }
            if (abs(newAmt - origAmt) >= 0.01) {
                diffs.add("金额：¥${String.format(Locale.US, "%.2f", origAmt)} → ¥${String.format(Locale.US, "%.2f", newAmt)}")
            }
            if (newDate != target.date) diffs.add("日期：${target.date} → $newDate")
            if (newType != origType) diffs.add("类型变更")
            if (diffs.isEmpty() && reasonNote.isNotBlank()) diffs.add(reasonNote)
            val beforeSummary = diffs.joinToString(" · ").ifBlank { "修改原已入账记录" }

            val frozenWarn = when {
                target.locked -> "原流水在已冻结账期内，无法修改"
                !closedThrough.isNullOrBlank() && newDate <= closedThrough -> "修改后的日期在已冻结账期内（截止 $closedThrough）"
                else -> null
            }

            out.add(
                AiDraftEntry(
                    date = newDate,
                    type = newType,
                    amount = Math.round(newAmt * 100.0) / 100.0,
                    category = newCatRaw,
                    payAccount = newPayRaw,
                    payee = newPayee,
                    memo = newMemo,
                    frozenWarning = frozenWarn,
                    action = "update",
                    targetTxId = target.id,
                    targetClientId = target.clientId,
                    beforeSummary = beforeSummary
                )
            )
        }
        return out
    }

    private fun parseAndValidateDeleteDrafts(
        arr: JSONArray,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        outRejected: MutableList<AiRejectedDraft>
    ): List<AiDraftEntry> {
        val accNameByCode = accounts.associate { it.account to it.name }
        val out = mutableListOf<AiDraftEntry>()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                outRejected.add(AiRejectedDraft(i, "条目不是有效的 JSON 对象", arr.opt(i)?.toString()?.take(120).orEmpty()))
                continue
            }
            val rawTxId = o.optString("txId").trim()
            val rawClientId = o.optString("clientId").trim()
            val reasonNote = o.optString("reason").trim()

            val targetSynced = syncedTxs.firstOrNull { tx ->
                (rawTxId.isNotBlank() && tx.id == rawTxId) ||
                    (rawClientId.isNotBlank() && tx.clientId == rawClientId) ||
                    (rawTxId.isNotBlank() && tx.clientId == rawTxId)
            }
            if (targetSynced != null) {
                if (!targetSynced.deletable) {
                    val reason = if (targetSynced.locked) "该流水在已冻结账期内，无法作废" else "期初建账记录不可删除"
                    outRejected.add(AiRejectedDraft(i, reason, "${targetSynced.date} ${targetSynced.payee} ¥${targetSynced.amount}"))
                    continue
                }
                val origType = targetSynced.txType.ifBlank { targetSynced.direction }
                val origCat = when (origType) {
                    "reimburse_pay", "reimburse_get" -> ""
                    else -> targetSynced.primaryAccount
                }
                val origPay = when (origType) {
                    "reimburse_get" -> targetSynced.primaryAccount
                    "mtm_stock", "mtm_ins" -> ""
                    else -> targetSynced.counterAccount
                }
                val payName = accNameByCode[origPay] ?: targetSynced.counterName
                val summary = reasonNote.ifBlank { "作废已入账记录 · $payName" }
                out.add(
                    AiDraftEntry(
                        date = targetSynced.date,
                        type = origType,
                        amount = abs(targetSynced.amount),
                        category = origCat,
                        payAccount = origPay,
                        payee = targetSynced.payee,
                        memo = targetSynced.narration,
                        frozenWarning = if (targetSynced.locked) "该流水在已冻结账期内，无法作废" else null,
                        action = "delete",
                        targetTxId = targetSynced.id,
                        targetClientId = targetSynced.clientId,
                        beforeSummary = summary
                    )
                )
                continue
            }

            val targetPending = unsynced.firstOrNull { u ->
                (rawClientId.isNotBlank() && u.clientId == rawClientId) ||
                    (rawTxId.isNotBlank() && u.clientId == rawTxId)
            }
            if (targetPending != null) {
                out.add(
                    AiDraftEntry(
                        date = targetPending.date,
                        type = targetPending.type,
                        amount = abs(targetPending.amount),
                        category = targetPending.category,
                        payAccount = targetPending.payAccount,
                        payee = targetPending.payee,
                        memo = targetPending.memo,
                        action = "delete_pending",
                        targetTxId = null,
                        targetClientId = targetPending.clientId,
                        beforeSummary = reasonNote.ifBlank { "删除本地待同步草稿" }
                    )
                )
                continue
            }

            outRejected.add(AiRejectedDraft(i, "未找到要作废的目标流水 (txId=$rawTxId, clientId=$rawClientId)", o.toString().take(160)))
        }
        return out
    }

    private fun extractFallbackDraftsFromText(
        text: String,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        outDrafts: MutableList<AiDraftEntry>
    ) {
        val m = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```").find(text) ?: return
        runCatching {
            val obj = JSONObject(m.groupValues[1])
            val arr = obj.optJSONArray("entries") ?: return
            outDrafts.addAll(parseAndValidateDrafts(arr, snapshot, accounts, syncedTxs, unsynced))
        }
    }

    private fun extractApiError(body: String, fallback: String): String {
        return runCatching {
            val o = JSONObject(body)
            o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: o.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull() ?: fallback
    }
}
