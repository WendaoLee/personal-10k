package com.personal10k.app.data.ai

import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.security.AiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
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
    val committed: Boolean = false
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
    val documentNames: List<String> = emptyList(),
    val drafts: List<AiDraftEntry> = emptyList(),
    val citations: List<AiCitation> = emptyList(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

data class AiChatResult(
    val replyText: String,
    val reasoningText: String?,
    val modelUsed: String,
    val drafts: List<AiDraftEntry>,
    val citations: List<AiCitation>
)

data class DistillSessionResult(
    val headline: String,
    val summary: String,
    val memoryEdits: List<UserMemoryEdit>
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
        memoryStore: AiMemoryStore? = null,
        currentSessionId: String? = null,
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

        val messages = JSONArray()
        messages.put(JSONObject().apply {
            put("role", "system")
            put("content", buildCacheFriendlySystemPrompt(snapshot, accounts, userMemoryPrompt))
        })

        // Include recent clean text history (keep images out of old turns to save tokens & allow text-only Pro models)
        for (msg in history.takeLast(10)) {
            if (msg.isError || msg.isStreaming) continue
            val textBody = buildString {
                if (msg.role == "user" && msg.imagePreviews.isNotEmpty()) {
                    append("[附带 ${msg.imagePreviews.size} 张账单截图] ")
                }
                if (msg.role == "user" && msg.documentNames.isNotEmpty()) {
                    append("[附带文档: ${msg.documentNames.joinToString(", ")}] ")
                }
                append(msg.text)
                if (msg.role == "assistant" && msg.drafts.isNotEmpty()) {
                    append("\n[已提取 ${msg.drafts.size} 条记账草稿]")
                }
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

        val proposedDrafts = mutableListOf<AiDraftEntry>()
        val allReasoning = StringBuilder()
        val allCitations = LinkedHashMap<String, AiCitation>()
        var finalContent = ""
        var useServerWebTools = enableWebSearch && isDeepSeek

        val url = "${normalizeBase(config.baseUrl)}/chat/completions"

        for (round in 0 until 4) {
            val statusLabel = when {
                round == 0 && hasImages -> "正在识别截图..."
                round == 0 && useServerWebTools -> "正在分析（可联网）..."
                round == 0 && useThinking -> "正在深度思考..."
                round == 0 -> "正在思考..."
                else -> "正在整理结果..."
            }
            onProgress(allReasoning.toString(), finalContent, statusLabel)

            val streamResult = try {
                executeStreamingRound(
                    url = url,
                    apiKey = config.apiKey.trim(),
                    model = model,
                    messages = messages,
                    tools = buildToolsSchema(includeServerWebTools = useServerWebTools),
                    isDeepSeek = isDeepSeek,
                    useThinking = useThinking,
                    priorReasoning = allReasoning.toString(),
                    onDelta = onProgress
                )
            } catch (e: IOException) {
                // Graceful fallback if endpoint rejects mixing built-in web search with function tools
                if (useServerWebTools && (e.message?.contains("400") == true || e.message?.contains("tool", ignoreCase = true) == true)) {
                    useServerWebTools = false
                    executeStreamingRound(
                        url = url,
                        apiKey = config.apiKey.trim(),
                        model = model,
                        messages = messages,
                        tools = buildToolsSchema(includeServerWebTools = false),
                        isDeepSeek = isDeepSeek,
                        useThinking = useThinking,
                        priorReasoning = allReasoning.toString(),
                        onDelta = onProgress
                    )
                } else {
                    throw e
                }
            }

            if (streamResult.reasoning.isNotEmpty()) {
                if (allReasoning.isNotEmpty()) allReasoning.append("\n\n")
                allReasoning.append(streamResult.reasoning.toString().trim())
            }
            allCitations.putAll(streamResult.citations)

            val toolCalls = streamResult.buildToolCallsJson()
            val roundContent = streamResult.content.toString().trim()

            if (toolCalls == null || toolCalls.length() == 0) {
                finalContent = roundContent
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
                    "get_financial_summary" -> "正在读取财报摘要..."
                    "get_account_balances" -> "正在核对账户余额..."
                    "search_transactions" -> "正在检索本地流水..."
                    "search_past_conversations" -> "正在翻阅历史对话..."
                    "read_past_conversation" -> "正在查看历史对话细节..."
                    "propose_entries" -> "正在生成入账预览..."
                    else -> "正在处理..."
                }
                onProgress(allReasoning.toString(), roundContent, toolStatus)

                val toolResult = executeLocalTool(
                    name = fnName,
                    args = args,
                    snapshot = snapshot,
                    accounts = accounts,
                    syncedTxs = syncedTxs,
                    unsynced = unsynced,
                    memoryStore = memoryStore,
                    currentSessionId = currentSessionId,
                    outDrafts = proposedDrafts
                )
                messages.put(JSONObject().apply {
                    put("role", "tool")
                    put("tool_call_id", callId)
                    put("content", toolResult)
                })
            }
        }

        if (proposedDrafts.isEmpty() && finalContent.contains("\"entries\"")) {
            extractFallbackDraftsFromText(finalContent, snapshot, accounts, syncedTxs, unsynced, proposedDrafts)
        }

        if (finalContent.isBlank() && proposedDrafts.isNotEmpty()) {
            finalContent = "已识别并整理出 ${proposedDrafts.size} 笔记账草稿，请核对下方卡片后确认入账。"
        }

        AiChatResult(
            replyText = finalContent.ifBlank { "已完成处理。" },
            reasoningText = allReasoning.toString().takeIf { it.isNotBlank() },
            modelUsed = model,
            drafts = proposedDrafts.toList(),
            citations = allCitations.values.toList()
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
                        val note = if (acc.content.isEmpty() && acc.reasoning.isNotEmpty()) "正在深度思考..." else null
                        onDelta(mergedR, acc.content.toString(), note)
                    }
                }
            }

            // Final flush after stream completes
            val mergedR = buildString {
                if (priorReasoning.isNotBlank()) append(priorReasoning).append("\n\n")
                append(acc.reasoning)
            }.trim()
            onDelta(mergedR, acc.content.toString(), null)
        }
        } finally {
            cancelHandle.dispose()
        }
        return acc
    }

    /**
     * Linger-style session distillation: generates a crisp headline, a 2-3 sentence unslop summary,
     * and structured incremental `userMemoryUpdate` edits with verbatim user quotes (`quotedIn`).
     */
    suspend fun distillSessionAndMemory(
        config: AiConfig,
        sessionMessages: List<AiChatMessage>,
        currentMemory: Map<String, List<UserMemoryEntry>>,
        today: String = LocalDate.now().toString()
    ): DistillSessionResult = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) throw IOException("请先配置 DeepSeek API Key")
        val clean = sessionMessages.filter { !it.isStreaming && !it.isError }
        val transcript = buildString {
            for (m in clean.takeLast(24)) {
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
你是个人财务记忆整理引擎，请根据下方一次完整对话输出严格 JSON（不要加 Markdown 代码块以外的多余文字）：
{
  "headline": "8~18字中文主题标题（直观概括本次核心财务议题）",
  "summary": "2~3句短句梗概：只写处理了什么财务问题、最终结论或已入账/待办结果。禁止套话、禁止嵌套括号和斜杠缩写。",
  "edits": [
    {
      "op": "add | replace | delete",
      "section": "profile | accounts_and_rules | income_and_career | goals_and_risk | milestones",
      "old": "当 op 为 replace 或 delete 时，必须逐字精确匹配当前记忆中的旧条目文本（或字符串数组）",
      "text": "当 op 为 add 或 replace 时的单行简洁中文事实（<=120字，不要在末尾写日期方括号；若为 milestones 必须以 YYYY-MM-DD 开头）",
      "quote": "当 op 为 add 或 replace 时必填：逐字摘录对话中【你】本人说过的原话片段（允许用...连接同句片段），严禁引用【鲸鲸】的回复！"
    }
  ]
}

严格守则：
1. 只沉淀稳定、长期有价值的个人财务事实、账户归类口径、收支结构、理财目标或重大财务节点；一次性买菜/咖啡/临时查余额绝对不要写入 edits（此时 edits 返回 []）。
2. 当前记忆分区上限：profile<=6, accounts_and_rules<=8, income_and_career<=5, goals_and_risk<=6, milestones<=8。当前容量 ${cap.currentBytes}/${cap.targetBytes} 字节${if (cap.needsCompact) "（偏满，请优先用 replace 合并冗余条目）" else ""}。
3. 严禁编造用户没亲口说过的话；所有 quote 必须能直接在【你】的发言中精确找到。
4. 当前日期：$today
        """.trimIndent()

        val userPrompt = """
【当前用户长期财务记忆 JSON】
$currentMemJson

【本次对话记录】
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
            DistillSessionResult(headline = headline, summary = summary, memoryEdits = edits)
        }
    }

    /**
     * Prefix-stable system prompt designed to maximize DeepSeek automatic KV Context Cache hits ($0.003/1M).
     * Static rules, Chart of Accounts, and stable long-term memory come FIRST; dynamic date/balances come at the end.
     */
    private fun buildCacheFriendlySystemPrompt(
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        userMemoryPrompt: String = ""
    ): String {
        val staticAccounts = accounts.joinToString("\n") { a ->
            "- ${a.account} | ${a.name} (${a.root})"
        }
        val today = LocalDate.now().toString()
        val closedThrough = snapshot?.closedThrough ?: "尚未冻结"
        val memBlock = if (userMemoryPrompt.isNotBlank()) "\n\n$userMemoryPrompt" else ""

        return """
你是用户的个人 US GAAP / Form 10-K 复式财务助手「鲸鲸」。回答简洁、准确、说人话，可使用清晰简洁的 Markdown（标题、列表、对账表格）排版；绝不编造不存在的账本数据或科目代码。

核心记账规则：
1. 日常消费 -> type="expense", category=Expenses:*, payAccount=支付账户(Assets:Cash:*/A_MMF/信用卡/美团月付)
2. 工资/奖金/分红/副业收入 -> type="income", category=Income:*, payAccount=收款账户(Assets:*)
3. 账户互转（如银行卡转朝朝宝/微信/支付宝/券商/逆回购）-> type="transfer", category=转入账户(Assets:*), payAccount=转出账户(Assets:*)
4. 偿还信用卡/美团月付/招行分期/e招贷 -> type="debt_repay", category=对应负债(Liabilities:*), payAccount=还款资金账户(Assets:*)
5. 替公司垫付报销 -> type="reimburse_pay", category="", payAccount=支付账户
6. 收到公司报销打款 -> type="reimburse_get", category="", payAccount=收款账户
7. 股票或保单市值重估(OCI) -> type="mtm_stock" 或 "mtm_ins", category填对应资产科目(如 Assets:Broker:Stocks 或 Assets:Invest:Insurance:WholeLife), payAccount=""。若用户报的是「最新总市值/最新现金价值」，直接把最新市值填在 targetMarketValue 字段（客户端自动用最新市值减当前账面余额算精确差额，绝不重复累加）；仅当用户明确说「今天涨/跌了多少」时填 amount 增量。

工作原则：
- 询问余额、消费统计、核对账单或查重时，先调用本地查询工具拿到真实数据再回答。
- 询问以前聊过的财务决策、保单结论或历史对账记录时，先调用 search_past_conversations 和 read_past_conversation 查阅本地历史记忆。
- 询问实时市场行情、最新税法、理财产品利率或链接内容时，可调用联网搜索/网页读取工具查证。
- 只要用户提供了具体交易信息（文字描述、语音口述、账单截图或 PDF 文档）并希望记账，务必在首轮直接调用 propose_entries 工具提交结构化草稿（多笔账单全部逐笔提取）。
- 调用 propose_entries 后，客户端会在你的回复下方自动渲染「待确认入账」卡片。禁止在正文中再用大段 Markdown 表格重复罗列同样明细，只需用 1-2 句简洁自然的话说明已整理好的要点即可。
- 面向用户的正文回复一律使用中文交易类型（支出、收入、转账、还债等）和中文账户名，严禁直接露出 transfer、expense、Assets:... 等内部英文代码。
- 金额一律用数字（除 mtm_stock/mtm_ins 外均为正数）；未写年份时按当前年份推断。

用户的真实科目表（生成草稿时必须严格从以下 account 代码中选取）：
$staticAccounts$memBlock

--- 动态账本状态 ---
当前日期：$today
账本冻结截止日：$closedThrough（任何 <= 冻结截止日的交易不可直接入账，需提醒用户先撤销冻结）
        """.trimIndent()
    }

    private fun buildToolsSchema(includeServerWebTools: Boolean): JSONArray = JSONArray().apply {
        if (includeServerWebTools) {
            put(JSONObject().apply {
                put("type", "deepseek_web_search")
                put("name", "deepseek_web_search")
            })
            put(JSONObject().apply {
                put("type", "deepseek_read_url")
                put("name", "deepseek_read_url")
            })
        }
        put(toolDef(
            name = "get_financial_summary",
            desc = "获取用户当前账本的核心财务摘要（总资产、总负债、净资产、流动净钱、本月/本期收支与冻结截止日）",
            props = JSONObject(),
            required = emptyList()
        ))
        put(toolDef(
            name = "get_account_balances",
            desc = "查询用户各资产、负债科目的当前实时余额",
            props = JSONObject().apply {
                put("root", JSONObject().apply {
                    put("type", "string")
                    put("description", "可选过滤大类：Assets / Liabilities / ALL")
                })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "search_transactions",
            desc = "检索用户近期已同步和待同步流水，用于对账、统计分类支出或查重",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "商户、备注或科目关键词") })
                put("startDate", JSONObject().apply { put("type", "string"); put("description", "起始日期 YYYY-MM-DD") })
                put("endDate", JSONObject().apply { put("type", "string"); put("description", "截止日期 YYYY-MM-DD") })
                put("limit", JSONObject().apply { put("type", "integer"); put("description", "最多返回条数，默认 30") })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "search_past_conversations",
            desc = "按关键词或日期检索你与用户之前的本地历史对话记录（返回匹配会话标题、梗概与命中片段）",
            props = JSONObject().apply {
                put("query", JSONObject().apply { put("type", "string"); put("description", "搜索关键词（如：保单、国债逆回购、信用卡对账）") })
                put("date", JSONObject().apply { put("type", "string"); put("description", "可选日期前缀过滤，如 YYYY-MM-DD 或 YYYY-MM") })
                put("limit", JSONObject().apply { put("type", "integer"); put("description", "最多返回条数，默认 6") })
            },
            required = emptyList()
        ))
        put(toolDef(
            name = "read_past_conversation",
            desc = "读取某一条历史对话的上下文轮次细节，需传入 search_past_conversations 返回的 sessionId",
            props = JSONObject().apply {
                put("sessionId", JSONObject().apply { put("type", "string"); put("description", "历史会话 ID") })
                put("query", JSONObject().apply { put("type", "string"); put("description", "可选：按关键词定位命中轮次并带出前后上下文") })
            },
            required = listOf("sessionId")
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
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
        memoryStore: AiMemoryStore?,
        currentSessionId: String?,
        outDrafts: MutableList<AiDraftEntry>
    ): String {
        return when (name) {
            "get_financial_summary" -> {
                if (snapshot == null) return """{"error":"暂无本地财报快照，请先下拉刷新同步"}"""
                val k = snapshot.kpis
                JSONObject().apply {
                    put("activePeriod", snapshot.activePeriodLabel)
                    put("asOfDate", snapshot.asOfDate)
                    put("closedThrough", snapshot.closedThrough ?: JSONObject.NULL)
                    put("totalAssets", k.totalAssets)
                    put("totalLiab", k.totalLiab)
                    put("totalEquity", k.totalEquity)
                    put("cashTotal", k.cashTotal)
                    put("liquidNetFinancial", k.liquidNetFinancial)
                    put("debtRatio", k.debtRatio)
                    put("mtdIncome", k.mtdIncome)
                    put("mtdExpense", k.mtdExpense)
                    put("mtdNetIncome", k.mtdNetIncome)
                    put("periodIncome", k.ytdIncome)
                    put("periodExpense", k.ytdExpense)
                    put("periodNetIncome", k.ytdNetIncome)
                    put("periodOci", k.ytdOci)
                    put("txCount", snapshot.txCount)
                }.toString()
            }
            "get_account_balances" -> {
                val rootFilter = args.optString("root", "ALL")
                val arr = JSONArray()
                accounts
                    .filter { rootFilter.equals("ALL", ignoreCase = true) || it.root.equals(rootFilter, ignoreCase = true) }
                    .filter { abs(it.balance) >= 0.01 || it.root in setOf("Assets", "Liabilities") }
                    .forEach { a ->
                        arr.put(JSONObject().apply {
                            put("account", a.account)
                            put("name", a.name)
                            put("root", a.root)
                            put("balance", a.balance)
                        })
                    }
                JSONObject().put("accounts", arr).toString()
            }
            "search_transactions" -> {
                val q = args.optString("query").trim().lowercase()
                val start = args.optString("startDate").trim()
                val end = args.optString("endDate").trim()
                val limit = args.optInt("limit", 30).coerceIn(1, 60)

                val matched = syncedTxs.filter { tx ->
                    val okQ = q.isEmpty() ||
                        tx.payee.lowercase().contains(q) ||
                        tx.narration.lowercase().contains(q) ||
                        tx.primaryName.lowercase().contains(q) ||
                        tx.counterName.lowercase().contains(q) ||
                        tx.primaryAccount.lowercase().contains(q) ||
                        tx.counterAccount.lowercase().contains(q)
                    val okStart = start.isEmpty() || tx.date >= start
                    val okEnd = end.isEmpty() || tx.date <= end
                    okQ && okStart && okEnd
                }.take(limit)

                val arr = JSONArray()
                var sumAmt = 0.0
                for (tx in matched) {
                    sumAmt += abs(tx.amount)
                    arr.put(JSONObject().apply {
                        put("date", tx.date)
                        put("direction", tx.direction)
                        put("amount", tx.amount)
                        put("payee", tx.payee)
                        put("narration", tx.narration)
                        put("primary", tx.primaryName)
                        put("counter", tx.counterName)
                        put("locked", tx.locked)
                    })
                }
                JSONObject().apply {
                    put("count", matched.size)
                    put("totalAmount", Math.round(sumAmt * 100.0) / 100.0)
                    put("unsyncedCount", unsynced.size)
                    put("transactions", arr)
                }.toString()
            }
            "search_past_conversations" -> {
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
            "read_past_conversation" -> {
                if (memoryStore == null) return """{"error":"记忆库未就绪"}"""
                val sid = args.optString("sessionId").trim()
                if (sid.isEmpty()) return """{"error":"缺少 sessionId"}"""
                val q = args.optString("query").trim().takeIf { it.isNotEmpty() }
                memoryStore.readConversationContext(sessionId = sid, query = q, contextTurns = 2).toString()
            }
            "propose_entries" -> {
                val arr = args.optJSONArray("entries") ?: JSONArray()
                val added = parseAndValidateDrafts(arr, snapshot, accounts, syncedTxs, unsynced)
                outDrafts.addAll(added)
                JSONObject().apply {
                    put("ok", true)
                    put("acceptedCount", added.size)
                    put("message", "已向界面展示 ${added.size} 条待确认草稿，请简洁回复用户并提醒核对。")
                }.toString()
            }
            else -> """{"error":"未知工具: $name"}"""
        }
    }

    private fun parseAndValidateDrafts(
        arr: JSONArray,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>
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
            val o = arr.optJSONObject(i) ?: continue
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
            if (rawAmt.isNaN() || abs(rawAmt) < 0.01) continue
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
