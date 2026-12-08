package com.personal10k.app.data.ai

import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.security.AiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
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

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant"
    val text: String,
    val reasoning: String? = null,
    val modelUsed: String? = null,
    val imagePreviews: List<EncodedImage> = emptyList(),
    val drafts: List<AiDraftEntry> = emptyList(),
    val isError: Boolean = false
)

data class AiChatResult(
    val replyText: String,
    val reasoningText: String?,
    val modelUsed: String,
    val drafts: List<AiDraftEntry>
)

class DeepSeekClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBase(raw: String): String {
        val t = raw.trim().trimEnd('/')
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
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

    suspend fun chat(
        config: AiConfig,
        useReasoner: Boolean,
        history: List<AiChatMessage>,
        userText: String,
        attachedImages: List<EncodedImage>,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>
    ): AiChatResult = withContext(Dispatchers.IO) {
        if (config.apiKey.isBlank()) {
            throw IOException("请先在设置中填写 DeepSeek API Key")
        }

        val hasImages = attachedImages.isNotEmpty()
        val model = when {
            hasImages -> config.visionModel.ifBlank { AiConfig.DEFAULT_VISION_MODEL }
            useReasoner -> config.reasonerModel.ifBlank { AiConfig.DEFAULT_REASONER_MODEL }
            else -> config.chatModel.ifBlank { AiConfig.DEFAULT_CHAT_MODEL }
        }

        val messages = JSONArray()
        messages.put(JSONObject().apply {
            put("role", "system")
            put("content", buildSystemPrompt(snapshot, accounts))
        })

        // Include recent clean text history (keep images out of old turns to save tokens & allow text-only models)
        for (msg in history.takeLast(10)) {
            if (msg.isError) continue
            val textBody = buildString {
                if (msg.role == "user" && msg.imagePreviews.isNotEmpty()) {
                    append("[附带 ${msg.imagePreviews.size} 张账单截图] ")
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

        // Current user turn (multimodal content array if images attached, else plain text)
        val effectivePrompt = userText.trim().ifEmpty {
            if (hasImages) "请识别图片中的全部账单交易，结合我的科目表提取准确的记账草稿。" else ""
        }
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

        val tools = buildToolsSchema()
        val proposedDrafts = mutableListOf<AiDraftEntry>()
        val reasoningBuilder = StringBuilder()
        var finalText = ""

        val url = "${normalizeBase(config.baseUrl)}/chat/completions"

        // Up to 4 agentic tool rounds purely on-device
        for (round in 0 until 4) {
            val reqBody = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("tools", tools)
                put("tool_choice", "auto")
                if (!model.contains("reasoner", ignoreCase = true)) {
                    put("temperature", 0.2)
                }
            }

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .post(reqBody.toString().toRequestBody(jsonMedia))
                .build()

            val respJson = client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException(extractApiError(raw, "DeepSeek 请求失败 (HTTP ${resp.code})"))
                }
                JSONObject(raw)
            }

            val choice = respJson.optJSONArray("choices")?.optJSONObject(0)
                ?: throw IOException("模型返回格式异常")
            val assistantMsg = choice.optJSONObject("message")
                ?: throw IOException("模型未返回 message")

            val reasoning = assistantMsg.optString("reasoning_content").orEmpty()
            if (reasoning.isNotBlank()) {
                if (reasoningBuilder.isNotEmpty()) reasoningBuilder.append("\n\n")
                reasoningBuilder.append(reasoning.trim())
            }
            val content = assistantMsg.optString("content").orEmpty()
            val toolCalls = assistantMsg.optJSONArray("tool_calls")

            if (toolCalls == null || toolCalls.length() == 0) {
                finalText = content.trim()
                break
            }

            // Append assistant message with tool_calls (preserving reasoning_content for reasoner within tool loop)
            val assistantRecord = JSONObject().apply {
                put("role", "assistant")
                put("content", if (content.isNotBlank()) content else JSONObject.NULL)
                if (reasoning.isNotBlank()) put("reasoning_content", reasoning)
                put("tool_calls", toolCalls)
            }
            messages.put(assistantRecord)

            for (i in 0 until toolCalls.length()) {
                val tc = toolCalls.optJSONObject(i) ?: continue
                val callId = tc.optString("id")
                val fn = tc.optJSONObject("function")
                val fnName = fn?.optString("name").orEmpty()
                val argsRaw = fn?.optString("arguments").orEmpty()
                val args = runCatching { JSONObject(argsRaw) }.getOrDefault(JSONObject())

                val toolResult = executeLocalTool(
                    name = fnName,
                    args = args,
                    snapshot = snapshot,
                    accounts = accounts,
                    syncedTxs = syncedTxs,
                    unsynced = unsynced,
                    outDrafts = proposedDrafts
                )
                messages.put(JSONObject().apply {
                    put("role", "tool")
                    put("tool_call_id", callId)
                    put("content", toolResult)
                })
            }
        }

        // Defensive fallback if model wrote a JSON block instead of calling propose_entries
        if (proposedDrafts.isEmpty() && finalText.contains("\"entries\"")) {
            extractFallbackDraftsFromText(finalText, snapshot, accounts, syncedTxs, unsynced, proposedDrafts)
        }

        if (finalText.isBlank() && proposedDrafts.isNotEmpty()) {
            finalText = "已识别并整理出 ${proposedDrafts.size} 笔记账草稿，请核对下方信息后确认入账。"
        }

        AiChatResult(
            replyText = finalText.ifBlank { "已完成处理。" },
            reasoningText = reasoningBuilder.toString().takeIf { it.isNotBlank() },
            modelUsed = model,
            drafts = proposedDrafts.toList()
        )
    }

    private fun buildSystemPrompt(
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>
    ): String {
        val today = LocalDate.now().toString()
        val closedThrough = snapshot?.closedThrough ?: "尚未冻结"
        val accLines = accounts.joinToString("\n") { a ->
            "- ${a.account} | ${a.name} (${a.root}, 当前余额 ${String.format(Locale.US, "%.2f", a.balance)} CNY)"
        }
        return """
你是用户的个人 US GAAP / Form 10-K 复式财务助手。回答简洁、准确、说人话，绝不编造不存在的账本数据或科目代码。
当前日期：$today
账本冻结截止日：$closedThrough（任何 <= 冻结截止日的交易不可直接入账，需提醒用户先撤销冻结）

用户的真实科目表（生成草稿时必须严格从以下 account 代码中选取）：
$accLines

核心记账规则：
1. 日常消费 -> type="expense", category=Expenses:*, payAccount=支付账户(Assets:Cash:*/A_MMF/信用卡/美团月付)
2. 工资/奖金/分红/副业收入 -> type="income", category=Income:*, payAccount=收款账户(Assets:*)
3. 账户互转（如银行卡转朝朝宝/微信/支付宝/券商/逆回购）-> type="transfer", category=转入账户(Assets:*), payAccount=转出账户(Assets:*)
4. 偿还信用卡/美团月付/招行分期/e招贷 -> type="debt_repay", category=对应负债(Liabilities:*), payAccount=还款资金账户(Assets:*)
5. 替公司垫付报销 -> type="reimburse_pay", category="", payAccount=支付账户
6. 收到公司报销打款 -> type="reimburse_get", category="", payAccount=收款账户
7. 股票或保单市值重估(OCI) -> type="mtm_stock" 或 "mtm_ins", amount可正可负(浮盈为正/浮亏为负), category填对应资产科目, payAccount=""

工作方式：
- 当用户询问余额、消费统计、核对账单或查重时，先调用只读查询工具拿到真实数据再回答。
- 当用户发送支付/账单截图，或口述需要记账的交易时，务必调用 propose_entries 工具输出结构化草稿（长图多笔消费全部逐笔提取），然后用简洁中文说明核对要点。
- 截图里如果未写年份，默认按当前年份 ${today.substring(0, 4)} 推断；金额一律用数字（除 mtm_stock/mtm_ins 外均为正数）。
        """.trimIndent()
    }

    private fun buildToolsSchema(): JSONArray = JSONArray().apply {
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
                            put("amount", JSONObject().apply { put("type", "number"); put("description", "人民币金额，mtm_stock/mtm_ins 可为负") })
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

    private fun executeLocalTool(
        name: String,
        args: JSONObject,
        snapshot: MobileSnapshotDto?,
        accounts: List<AccountCacheEntity>,
        syncedTxs: List<SyncedTxEntity>,
        unsynced: List<PendingEntryEntity>,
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
            val rawAmt = o.optDouble("amount", 0.0)
            if (rawAmt.isNaN() || abs(rawAmt) < 0.01) continue
            val amount = if (type in setOf("mtm_stock", "mtm_ins")) rawAmt else abs(rawAmt)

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
            if (type !in setOf("mtm_stock", "mtm_ins") && pay.isBlank()) pay = defaultPay

            val payee = o.optString("payee").trim()
            val memo = o.optString("memo").trim().ifBlank { payee.ifBlank { "AI 识别记账" } }

            val dupSynced = syncedTxs.any { it.date == date && abs(abs(it.amount) - abs(amount)) < 0.01 }
            val dupPending = unsynced.any { it.date == date && abs(abs(it.amount) - abs(amount)) < 0.01 }
            val dupHint = if (dupSynced || dupPending) "账本当日已有同金额记录" else null
            val frozenWarn = if (!closedThrough.isNullOrBlank() && date <= closedThrough) {
                "日期位于已冻结账期 (<= $closedThrough)"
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
