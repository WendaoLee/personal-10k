package com.personal10k.app.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

@Serializable
data class HubStepDto(
    val id: String = "",
    val tool: String = "",
    val label: String = "",
    val detail: String = "",
    val status: String = "done",
    val durationSec: Double = 0.0,
    val kind: String = "tool"
)

@Serializable
data class HubVisualItemDto(
    val label: String = "",
    val value: String = "",
    val status: String = "neutral",
    val note: String = ""
)

@Serializable
data class HubVisualCardDto(
    val cardType: String = "checklist",
    val title: String = "",
    val subtitle: String = "",
    val items: List<HubVisualItemDto> = emptyList()
)

@Serializable
data class HubMessageDto(
    val id: Long = 0L,
    val role: String = "assistant",
    val kind: String = "chat",
    val sourceLabel: String = "",
    val title: String = "",
    val text: String = "",
    val toolsUsed: List<String> = emptyList(),
    val steps: List<HubStepDto> = emptyList(),
    val visuals: List<HubVisualCardDto> = emptyList(),
    val agyConversationId: String = "",
    val createdAt: Long = 0L,
    val readAt: Long? = null
)

data class HubHealthDto(
    val ok: Boolean = false,
    val agentName: String = "大鲸鲸",
    val version: String = "",
    val agyInstalled: Boolean = false,
    val hasActiveConversation: Boolean = false,
    val lastReflectionDate: String = "",
    val messageCount: Int = 0,
    val contextReportCount: Int = 0
)

data class HubWikiBriefDto(
    val pageKey: String,
    val type: String = "topic",
    val title: String,
    val summary: String,
    val body: String = "",
    val updatedAt: Long
)

data class HubFactBriefDto(
    val id: String,
    val date: String,
    val kind: String,
    val text: String
)

data class HubContextBriefDto(
    val id: String,
    val sourceDevice: String,
    val sourceAgent: String,
    val domain: String,
    val topic: String,
    val summary: String,
    val createdAt: Long
)

data class HubReminderBriefDto(
    val id: String,
    val title: String,
    val message: String,
    val triggerAt: Long,
    val repeatRule: String
)

data class HubSelfTaskDto(
    val id: String,
    val title: String,
    val intent: String,
    val scheduleType: String,
    val scheduleValue: String,
    val nextRunAt: Long,
    val lastRunAt: Long,
    val lastOutcome: String,
    val status: String
)

data class HubPeerStateDto(
    val online: Boolean = false,
    val connections: Int = 0,
    val lastSeenAt: Long = 0L
)

data class HubPeerQueryEvent(
    val reqId: String,
    val peerId: String,
    val from: String,
    val topic: String,
    val question: String,
    val context: String
)

data class PersonalMemoItemDto(
    val id: String = "",
    val status: String = "",
    val text: String = ""
)

data class ProjectTodoGroupDto(
    val key: String = "",
    val title: String = "",
    val items: List<PersonalMemoItemDto> = emptyList()
)

data class PersonalMemoSnapshotDto(
    val available: Boolean = false,
    val syncedAt: Long = 0L,
    val title: String = "个人备忘录",
    val updatedAt: String = "",
    val openItems: List<PersonalMemoItemDto> = emptyList(),
    val closedItems: List<PersonalMemoItemDto> = emptyList(),
    val projectTodos: List<ProjectTodoGroupDto> = emptyList()
)

data class HubMemorySnapshotDto(
    val sections: Map<String, List<String>> = emptyMap(),
    val wikiPages: List<HubWikiBriefDto> = emptyList(),
    val facts: List<HubFactBriefDto> = emptyList(),
    val recentContexts: List<HubContextBriefDto> = emptyList(),
    val reminders: List<HubReminderBriefDto> = emptyList(),
    val selfTasks: List<HubSelfTaskDto> = emptyList(),
    val peers: Map<String, HubPeerStateDto> = emptyMap(),
    val recentContextCount: Int = 0
)

class BigJingjingClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(95, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val sseClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun hubBase(serverUrl: String): String = serverUrl.trimEnd('/') + "/hub"

    suspend fun fetchHealth(serverUrl: String): HubHealthDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/health")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            HubHealthDto(
                ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
                agentName = obj["agentName"]?.jsonPrimitive?.contentOrNull ?: "大鲸鲸",
                version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "",
                agyInstalled = obj["agyInstalled"]?.jsonPrimitive?.booleanOrNull == true,
                hasActiveConversation = obj["hasActiveConversation"]?.jsonPrimitive?.booleanOrNull == true,
                lastReflectionDate = obj["lastReflectionDate"]?.jsonPrimitive?.contentOrNull ?: "",
                messageCount = obj["messageCount"]?.jsonPrimitive?.intOrNull ?: 0,
                contextReportCount = obj["contextReportCount"]?.jsonPrimitive?.intOrNull ?: 0
            )
        }
    }

    suspend fun fetchMessages(
        serverUrl: String,
        deviceToken: String,
        sinceId: Long = 0L,
        limit: Int = 80
    ): Pair<Long, List<HubMessageDto>> = withContext(Dispatchers.IO) {
        val url = "${hubBase(serverUrl)}/api/messages?sinceId=$sinceId&limit=$limit"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 401) throw IllegalStateException("设备授权已失效，请重新配对")
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            val latestId = obj["latestId"]?.jsonPrimitive?.longOrNull ?: 0L
            val arr = obj["messages"]?.jsonArray?.mapNotNull { el ->
                runCatching { parseMessageDto(el.jsonObject) }.getOrNull()
            }.orEmpty()
            latestId to arr
        }
    }

    suspend fun fetchMemorySummary(
        serverUrl: String,
        deviceToken: String
    ): HubMemorySnapshotDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/memory")
            .header("Authorization", "Bearer $deviceToken")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            val coreObj = obj["coreMemory"]?.jsonObject
            val sections = linkedMapOf<String, List<String>>()
            coreObj?.forEach { (k, v) ->
                val list = runCatching {
                    v.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }.filter { it.isNotEmpty() }
                }.getOrDefault(emptyList())
                if (list.isNotEmpty()) sections[k] = list
            }
            val wikis = obj["wikiPages"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                HubWikiBriefDto(
                    pageKey = o["page_key"]?.jsonPrimitive?.contentOrNull ?: o["pageKey"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    type = o["type"]?.jsonPrimitive?.contentOrNull ?: "topic",
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                    summary = o["summary"]?.jsonPrimitive?.contentOrNull ?: "",
                    body = o["body"]?.jsonPrimitive?.contentOrNull ?: "",
                    updatedAt = o["updated_at"]?.jsonPrimitive?.longOrNull ?: o["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }.orEmpty()
            val facts = obj["facts"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val txt = o["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (txt.isEmpty()) return@mapNotNull null
                HubFactBriefDto(
                    id = o["id"]?.jsonPrimitive?.contentOrNull ?: txt.hashCode().toString(),
                    date = o["date"]?.jsonPrimitive?.contentOrNull ?: o["fact_date"]?.jsonPrimitive?.contentOrNull ?: "",
                    kind = o["kind"]?.jsonPrimitive?.contentOrNull ?: o["fact_kind"]?.jsonPrimitive?.contentOrNull ?: "experience",
                    text = txt
                )
            }.orEmpty()
            val contexts = obj["recentContexts"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                val topic = o["topic"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val summary = o["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (topic.isEmpty() && summary.isEmpty()) return@mapNotNull null
                HubContextBriefDto(
                    id = o["id"]?.jsonPrimitive?.contentOrNull ?: summary.hashCode().toString(),
                    sourceDevice = o["sourceDevice"]?.jsonPrimitive?.contentOrNull ?: o["source_device"]?.jsonPrimitive?.contentOrNull ?: "",
                    sourceAgent = o["sourceAgent"]?.jsonPrimitive?.contentOrNull ?: o["source_agent"]?.jsonPrimitive?.contentOrNull ?: "",
                    domain = o["domain"]?.jsonPrimitive?.contentOrNull ?: "",
                    topic = topic,
                    summary = summary,
                    createdAt = o["createdAt"]?.jsonPrimitive?.longOrNull ?: o["created_at"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }.orEmpty()
            val reminders = obj["reminders"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                HubReminderBriefDto(
                    id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "定时提醒",
                    message = o["message"]?.jsonPrimitive?.contentOrNull ?: "",
                    triggerAt = o["triggerAt"]?.jsonPrimitive?.longOrNull ?: o["trigger_at"]?.jsonPrimitive?.longOrNull ?: 0L,
                    repeatRule = o["repeatRule"]?.jsonPrimitive?.contentOrNull ?: o["repeat_rule"]?.jsonPrimitive?.contentOrNull ?: ""
                )
            }.orEmpty()
            val selfTasks = obj["selfTasks"]?.jsonArray?.mapNotNull { el ->
                val o = el.jsonObject
                HubSelfTaskDto(
                    id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                    intent = o["intent"]?.jsonPrimitive?.contentOrNull ?: "",
                    scheduleType = o["scheduleType"]?.jsonPrimitive?.contentOrNull ?: "daily",
                    scheduleValue = o["scheduleValue"]?.jsonPrimitive?.contentOrNull ?: "",
                    nextRunAt = o["nextRunAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                    lastRunAt = o["lastRunAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                    lastOutcome = o["lastOutcome"]?.jsonPrimitive?.contentOrNull ?: "",
                    status = o["status"]?.jsonPrimitive?.contentOrNull ?: "active"
                )
            }.orEmpty()
            val peersMap = linkedMapOf<String, HubPeerStateDto>()
            obj["peers"]?.jsonObject?.forEach { (pk, pv) ->
                val po = runCatching { pv.jsonObject }.getOrNull() ?: return@forEach
                peersMap[pk] = HubPeerStateDto(
                    online = po["online"]?.jsonPrimitive?.booleanOrNull == true,
                    connections = po["connections"]?.jsonPrimitive?.intOrNull ?: 0,
                    lastSeenAt = po["lastSeenAt"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }
            HubMemorySnapshotDto(
                sections = sections,
                wikiPages = wikis,
                facts = facts,
                recentContexts = contexts,
                reminders = reminders,
                selfTasks = selfTasks,
                peers = peersMap,
                recentContextCount = contexts.size
            )
        }
    }

    suspend fun startNewTopic(serverUrl: String, deviceToken: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/chat/new")
            .header("Authorization", "Bearer $deviceToken")
            .post("{}".toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
        }
    }

    suspend fun sendTestProactive(
        serverUrl: String,
        deviceToken: String,
        title: String,
        text: String
    ): HubMessageDto? = withContext(Dispatchers.IO) {
        val bodyJson = buildString {
            append("{\"title\":")
            append(quoteJson(title))
            append(",\"text\":")
            append(quoteJson(text))
            append(",\"sourceLabel\":\"云端测试推送\"}")
        }
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/proactive/push")
            .header("Authorization", "Bearer $deviceToken")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["message"]?.jsonObject?.let { parseMessageDto(it) }
        }
    }

    /** Sister-to-sister synchronous query from Little Jingjing to cloud Big Jingjing. */
    suspend fun askBigJingjing(
        serverUrl: String,
        deviceToken: String,
        topic: String,
        question: String,
        context: String = ""
    ): String = withContext(Dispatchers.IO) {
        val bodyJson = buildString {
            append("{\"from\":\"小鲸鲸\",\"topic\":")
            append(quoteJson(topic))
            append(",\"question\":")
            append(quoteJson(question))
            append(",\"context\":")
            append(quoteJson(context))
            append(",\"recordOnTimeline\":true}")
        }
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/ask")
            .header("Authorization", "Bearer $deviceToken")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = runCatching {
                    json.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                throw IllegalStateException(err ?: "HTTP ${resp.code}")
            }
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["reply"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "大鲸鲸已收到。" }
        }
    }

    /** Report structured financial context summary from Little Jingjing to cloud Big Jingjing. */
    suspend fun reportContextFromLittle(
        serverUrl: String,
        deviceToken: String,
        topic: String,
        summary: String,
        decisions: List<String> = emptyList(),
        openItems: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        fun arrJson(list: List<String>): String =
            list.joinToString(prefix = "[", postfix = "]") { quoteJson(it) }
        val bodyJson = buildString {
            append("{\"sourceDevice\":\"Android\",\"sourceAgent\":\"小鲸鲸\",\"domain\":\"finance\",\"topic\":")
            append(quoteJson(topic))
            append(",\"summary\":")
            append(quoteJson(summary))
            append(",\"decisions\":")
            append(arrJson(decisions))
            append(",\"openItems\":")
            append(arrJson(openItems))
            append(",\"pushToPhone\":true}")
        }
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/context/ingest")
            .header("Authorization", "Bearer $deviceToken")
            .post(bodyJson.toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            raw
        }
    }

    suspend fun triggerReflection(serverUrl: String, deviceToken: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/reflect")
            .header("Authorization", "Bearer $deviceToken")
            .post("{\"force\":true}".toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "已完成一次认知沉淀" }
        }
    }

    suspend fun triggerSelfTaskNow(
        serverUrl: String,
        deviceToken: String,
        taskId: String = ""
    ): String = withContext(Dispatchers.IO) {
        val body = if (taskId.isNotBlank()) "{\"id\":${quoteJson(taskId)}}" else "{}"
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/self-tasks/run")
            .header("Authorization", "Bearer $deviceToken")
            .post(body.toRequestBody(jsonMedia))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["outcome"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "大鲸鲸已完成一次自主日程" }
        }
    }

    suspend fun fetchPersonalMemo(
        serverUrl: String,
        deviceToken: String,
        query: String = ""
    ): Pair<String, PersonalMemoSnapshotDto> = withContext(Dispatchers.IO) {
        val qs = if (query.isNotBlank()) "?query=${java.net.URLEncoder.encode(query, "UTF-8")}" else ""
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/memo$qs")
            .header("Authorization", "Bearer $deviceToken")
            .get()
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            raw to parsePersonalMemoJson(raw)
        }
    }

    fun parsePersonalMemoJson(raw: String): PersonalMemoSnapshotDto {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return PersonalMemoSnapshotDto()
        val available = obj["available"]?.jsonPrimitive?.booleanOrNull == true
        val syncedAt = obj["syncedAt"]?.jsonPrimitive?.longOrNull ?: 0L
        val pm = obj["personalMemo"]?.jsonObject
        val title = pm?.get("title")?.jsonPrimitive?.contentOrNull ?: "个人备忘录"
        val updatedAt = pm?.get("updatedAt")?.jsonPrimitive?.contentOrNull ?: ""
        fun parseItems(arr: kotlinx.serialization.json.JsonArray?): List<PersonalMemoItemDto> =
            arr?.mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val txt = o["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (txt.isEmpty()) return@mapNotNull null
                PersonalMemoItemDto(
                    id = o["id"]?.jsonPrimitive?.contentOrNull ?: "",
                    status = o["status"]?.jsonPrimitive?.contentOrNull ?: "",
                    text = txt
                )
            }.orEmpty()
        val openItems = parseItems(pm?.get("openItems")?.jsonArray)
        val closedItems = parseItems(pm?.get("closedItems")?.jsonArray)
        val projectTodos = obj["projectTodos"]?.jsonArray?.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val gItems = parseItems(o["items"]?.jsonArray)
            if (gItems.isEmpty()) return@mapNotNull null
            ProjectTodoGroupDto(
                key = o["key"]?.jsonPrimitive?.contentOrNull ?: "",
                title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                items = gItems
            )
        }.orEmpty()
        return PersonalMemoSnapshotDto(
            available = available,
            syncedAt = syncedAt,
            title = title,
            updatedAt = updatedAt,
            openItems = openItems,
            closedItems = closedItems,
            projectTodos = projectTodos
        )
    }

    suspend fun replyToPeerQuery(
        serverUrl: String,
        deviceToken: String,
        reqId: String,
        ok: Boolean,
        reply: String,
        error: String? = null
    ) = withContext(Dispatchers.IO) {
        val body = buildString {
            append("{\"reqId\":")
            append(quoteJson(reqId))
            append(",\"ok\":")
            append(if (ok) "true" else "false")
            append(",\"reply\":")
            append(quoteJson(reply))
            if (!error.isNullOrBlank()) {
                append(",\"error\":")
                append(quoteJson(error))
            }
            append('}')
        }
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/peers/little_jingjing/reply")
            .header("Authorization", "Bearer $deviceToken")
            .post(body.toRequestBody(jsonMedia))
            .build()
        runCatching { apiClient.newCall(req).execute().close() }
    }

    /**
     * Streams live chat turn with cloud Big Jingjing (unmodified official agy CLI on server),
     * supporting optional images and extracted documents.
     */
    fun streamChat(
        serverUrl: String,
        deviceToken: String,
        text: String,
        images: List<EncodedImage> = emptyList(),
        documents: List<AttachedDocument> = emptyList(),
        onUserSaved: (HubMessageDto) -> Unit,
        onDelta: (String) -> Unit,
        onTool: (String) -> Unit,
        onStep: (HubStepDto) -> Unit = {},
        onDone: (HubMessageDto?, String?) -> Unit,
        onError: (String) -> Unit
    ): Call {
        val payload = buildString {
            append("{\"text\":")
            append(quoteJson(text))
            if (images.isNotEmpty()) {
                append(",\"images\":[")
                images.forEachIndexed { idx, img ->
                    if (idx > 0) append(',')
                    append("{\"dataUrl\":")
                    append(quoteJson(img.dataUrl))
                    append(",\"mimeType\":\"image/jpeg\",\"name\":")
                    append(quoteJson("photo_${idx + 1}.jpg"))
                    append('}')
                }
                append(']')
            }
            if (documents.isNotEmpty()) {
                append(",\"documents\":[")
                documents.forEachIndexed { idx, doc ->
                    if (idx > 0) append(',')
                    append("{\"fileName\":")
                    append(quoteJson(doc.fileName))
                    append(",\"text\":")
                    append(quoteJson(doc.extractedText))
                    append('}')
                }
                append(']')
            }
            append('}')
        }
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/chat")
            .header("Authorization", "Bearer $deviceToken")
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        val call = sseClient.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    val msg = runCatching {
                        json.parseToJsonElement(errBody).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull() ?: "HTTP ${resp.code}"
                    onError(msg)
                    return call
                }
                val stream = resp.body?.byteStream() ?: run {
                    onError("云端响应为空")
                    return call
                }
                var finished = false
                readSseStream(stream) { eventName, data ->
                    val el = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return@readSseStream
                    when (eventName) {
                        "user_saved" -> {
                            el["message"]?.jsonObject?.let { onUserSaved(parseMessageDto(it)) }
                        }
                        "delta" -> {
                            val acc = el["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (acc.isNotEmpty()) onDelta(acc)
                        }
                        "step" -> {
                            val step = parseStepDto(el)
                            if (step.label.isNotBlank()) onStep(step)
                        }
                        "status" -> {
                            val note = el["note"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (note.isNotEmpty()) onTool(note)
                        }
                        "tool" -> {
                            val note = el["note"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val toolName = el["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val label = note.ifBlank { if (toolName.isNotEmpty()) "正在处理 $toolName…" else "" }
                            if (label.isNotEmpty()) onTool(label)
                        }
                        "done" -> {
                            finished = true
                            val msg = el["message"]?.jsonObject?.let { parseMessageDto(it) }
                            val err = el["error"]?.jsonPrimitive?.contentOrNull
                            onDone(msg, err)
                        }
                        "error" -> {
                            finished = true
                            onError(el["message"]?.jsonPrimitive?.contentOrNull ?: "云端执行失败")
                        }
                    }
                }
                if (!finished && !call.isCanceled()) {
                    onDone(null, null)
                }
            }
        } catch (e: Exception) {
            if (!call.isCanceled()) {
                onError(e.message ?: "连接云端大鲸鲸失败")
            }
        }
        return call
    }

    /**
     * Blocking SSE listener for /hub/api/events (call inside Dispatchers.IO loop).
     */
    fun listenEvents(
        serverUrl: String,
        deviceToken: String,
        sinceId: Long,
        peerTag: String = "little_jingjing",
        onConnected: () -> Unit = {},
        onMessage: (HubMessageDto) -> Unit,
        onPeerQuery: (HubPeerQueryEvent) -> Unit = {},
        onCallCreated: (Call) -> Unit = {}
    ) {
        val peerParam = if (peerTag.isNotBlank()) "&peer=$peerTag" else ""
        val req = Request.Builder()
            .url("${hubBase(serverUrl)}/api/events?sinceId=$sinceId$peerParam")
            .header("Authorization", "Bearer $deviceToken")
            .header("Accept", "text/event-stream")
            .get()
            .build()
        val call = sseClient.newCall(req)
        onCallCreated(call)
        call.execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("SSE HTTP ${resp.code}")
            }
            val stream = resp.body?.byteStream() ?: return
            onConnected()
            readSseStream(stream) { eventName, data ->
                if (eventName == "message") {
                    val dto = runCatching {
                        parseMessageDto(json.parseToJsonElement(data).jsonObject)
                    }.getOrNull()
                    if (dto != null) onMessage(dto)
                } else if (eventName == "peer_query") {
                    val ev = runCatching {
                        val o = json.parseToJsonElement(data).jsonObject
                        HubPeerQueryEvent(
                            reqId = o["reqId"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null,
                            peerId = o["peerId"]?.jsonPrimitive?.contentOrNull ?: "little_jingjing",
                            from = o["from"]?.jsonPrimitive?.contentOrNull ?: "大鲸鲸",
                            topic = o["topic"]?.jsonPrimitive?.contentOrNull ?: "",
                            question = o["question"]?.jsonPrimitive?.contentOrNull ?: "",
                            context = o["context"]?.jsonPrimitive?.contentOrNull ?: ""
                        )
                    }.getOrNull()
                    if (ev != null && ev.question.isNotBlank()) onPeerQuery(ev)
                }
            }
        }
    }

    private fun readSseStream(
        input: java.io.InputStream,
        onEvent: (eventName: String, data: String) -> Unit
    ) {
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            var currentEvent = "message"
            val dataLines = mutableListOf<String>()
            while (true) {
                val line = reader.readLine() ?: break
                when {
                    line.isEmpty() -> {
                        if (dataLines.isNotEmpty()) {
                            onEvent(currentEvent, dataLines.joinToString("\n"))
                            dataLines.clear()
                        }
                        currentEvent = "message"
                    }
                    line.startsWith("event:") -> {
                        currentEvent = line.substring(6).trim().ifEmpty { "message" }
                    }
                    line.startsWith("data:") -> {
                        dataLines.add(line.substring(5).trimStart())
                    }
                }
            }
            if (dataLines.isNotEmpty()) {
                onEvent(currentEvent, dataLines.joinToString("\n"))
            }
        }
    }

    private fun parseStepDto(o: JsonObject): HubStepDto {
        return HubStepDto(
            id = o["id"]?.jsonPrimitive?.contentOrNull ?: "",
            tool = o["tool"]?.jsonPrimitive?.contentOrNull ?: "",
            label = o["label"]?.jsonPrimitive?.contentOrNull ?: "",
            detail = o["detail"]?.jsonPrimitive?.contentOrNull ?: "",
            status = o["status"]?.jsonPrimitive?.contentOrNull ?: "done",
            durationSec = o["durationSec"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            kind = o["kind"]?.jsonPrimitive?.contentOrNull ?: "tool"
        )
    }

    private fun parseVisualCardDto(o: JsonObject): HubVisualCardDto {
        val items = o["items"]?.jsonArray?.mapNotNull { el ->
            val io = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val lbl = io["label"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (lbl.isBlank()) return@mapNotNull null
            HubVisualItemDto(
                label = lbl,
                value = io["value"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                status = io["status"]?.jsonPrimitive?.contentOrNull ?: "neutral",
                note = io["note"]?.jsonPrimitive?.contentOrNull.orEmpty()
            )
        }.orEmpty()
        return HubVisualCardDto(
            cardType = o["cardType"]?.jsonPrimitive?.contentOrNull ?: "checklist",
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            subtitle = o["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            items = items
        )
    }

    private fun parseMessageDto(obj: JsonObject): HubMessageDto {
        val tools = obj["toolsUsed"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val steps = obj["steps"]?.jsonArray?.mapNotNull { el ->
            runCatching { parseStepDto(el.jsonObject) }.getOrNull()
        }?.filter { it.label.isNotBlank() }.orEmpty()
        val visuals = obj["visuals"]?.jsonArray?.mapNotNull { el ->
            runCatching { parseVisualCardDto(el.jsonObject) }.getOrNull()
        }?.filter { it.title.isNotBlank() || it.items.isNotEmpty() }.orEmpty()
        return HubMessageDto(
            id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            role = obj["role"]?.jsonPrimitive?.contentOrNull ?: "assistant",
            kind = obj["kind"]?.jsonPrimitive?.contentOrNull ?: "chat",
            sourceLabel = obj["sourceLabel"]?.jsonPrimitive?.contentOrNull ?: "",
            title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "",
            text = obj["text"]?.jsonPrimitive?.contentOrNull ?: "",
            toolsUsed = tools,
            steps = steps,
            visuals = visuals,
            agyConversationId = obj["agyConversationId"]?.jsonPrimitive?.contentOrNull ?: "",
            createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: 0L,
            readAt = obj["readAt"]?.jsonPrimitive?.longOrNull
        )
    }

    private fun quoteJson(s: String): String {
        val sb = StringBuilder(s.length + 2)
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }
}
