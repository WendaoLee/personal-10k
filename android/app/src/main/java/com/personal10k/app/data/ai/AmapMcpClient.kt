package com.personal10k.app.data.ai

import com.personal10k.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class AmapMcpTool(
    val rawName: String,
    val exposedName: String,
    val description: String,
    private val normalizedParametersJson: String
) {
    fun copyNormalizedParameters(): JSONObject = JSONObject(normalizedParametersJson)
}

data class AmapTestResult(
    val toolCount: Int,
    val sampleTools: List<String>
)

/**
 * Lightweight MCP Streamable HTTP client directly connecting to Amap's official hosted MCP endpoint:
 * https://mcp.amap.com/mcp?key=<amapApiKey>
 *
 * Implements: initialize -> notifications/initialized -> tools/list (cached per key) -> tools/call.
 * Never logs or exposes plaintext API keys or keyed URLs in exceptions/messages.
 */
object AmapMcpClient {
    const val TOOL_PREFIX = "amap_"
    private const val MCP_ENDPOINT = "https://mcp.amap.com/mcp"
    private const val DEFAULT_PROTOCOL_VERSION = "2025-03-26"
    private const val TOOLS_CACHE_TTL_MS = 30L * 60L * 1000L
    private const val MAX_TOOL_PAGES = 5
    private const val MAX_TOOL_OUTPUT_CHARS = 12_000
    private const val MAX_TOOL_NAME_LEN = 64
    private const val ACCEPT_HEADER = "application/json, text/event-stream"

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val keyParamRegex = Regex("""([?&]key=)[^&\s"']+""")
    private val unsafeNameRegex = Regex("""[^a-zA-Z0-9_-]""")
    private val requestIdGen = AtomicInteger(1)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private class SessionState(
        val sessionId: String?,
        val protocolVersion: String,
        val tools: List<AmapMcpTool>,
        val fetchedAtMs: Long
    )

    private class McpHttpException(
        val httpCode: Int,
        message: String
    ) : IOException(message)

    private class McpSessionExpiredException(message: String) : IOException(message)

    private val sessionCache = ConcurrentHashMap<String, SessionState>()
    private val keyMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(apiKey: String): Mutex =
        keyMutexes.getOrPut(apiKey) { Mutex() }

    fun hasCachedTools(apiKey: String): Boolean {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return false
        val state = sessionCache[clean] ?: return false
        return isFresh(state)
    }

    fun invalidateCache(apiKey: String? = null) {
        if (apiKey == null) {
            sessionCache.clear()
        } else {
            val clean = apiKey.trim()
            if (clean.isNotEmpty()) {
                sessionCache.remove(clean)
            }
        }
    }

    /**
     * Performs a fresh initialize + notifications/initialized + tools/list handshake
     * to verify the Amap Web Service Key and inspect available MCP tools.
     */
    suspend fun testConnection(apiKey: String): AmapTestResult = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            throw IOException("请先填写高德地图 Web 服务 Key")
        }
        try {
            val state = mutexFor(clean).withLock {
                sessionCache.remove(clean)
                val fresh = initAndFetchTools(clean)
                sessionCache[clean] = fresh
                fresh
            }
            AmapTestResult(
                toolCount = state.tools.size,
                sampleTools = state.tools.map { it.rawName }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw IOException(friendlyError(e, clean))
        }
    }

    /**
     * Returns cached MCP tools for [apiKey], initializing the session if missing or expired.
     */
    suspend fun listTools(apiKey: String, forceRefresh: Boolean = false): List<AmapMcpTool> =
        withContext(Dispatchers.IO) {
            val clean = apiKey.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            if (!forceRefresh) {
                sessionCache[clean]?.takeIf { isFresh(it) }?.let { return@withContext it.tools }
            }
            try {
                val state = mutexFor(clean).withLock {
                    if (!forceRefresh) {
                        sessionCache[clean]?.takeIf { isFresh(it) }?.let { return@withLock it }
                    }
                    val fresh = initAndFetchTools(clean)
                    sessionCache[clean] = fresh
                    fresh
                }
                state.tools
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IOException(friendlyError(e, clean))
            }
        }

    /**
     * Invokes an Amap MCP tool by its raw tool name (without the `amap_` prefix).
     * Automatically re-initializes the session and retries once on 404/401 or expired session errors.
     */
    suspend fun callTool(
        apiKey: String,
        rawToolName: String,
        arguments: JSONObject
    ): String = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            return@withContext errorJson(rawToolName, "请先填写高德地图 Web 服务 Key")
        }
        val safeArgs = runCatching { JSONObject(arguments.toString()) }.getOrDefault(JSONObject())

        var attemptedReinit = false
        for (attempt in 0..1) {
            var usedSessionId: String? = null
            try {
                val state = ensureSession(clean)
                usedSessionId = state.sessionId
                val params = JSONObject().apply {
                    put("name", rawToolName)
                    put("arguments", safeArgs)
                }
                val respObj = sendJsonRpc(
                    apiKey = clean,
                    method = "tools/call",
                    params = params,
                    sessionId = state.sessionId,
                    protocolVersion = state.protocolVersion,
                    isNotification = false
                ) ?: throw IOException("高德地图 MCP 未返回有效响应")

                val rpcErr = respObj.optJSONObject("error")
                if (rpcErr != null) {
                    val errMsg = redact(rpcErr.safeString("message").ifBlank { "高德工具调用失败" }, clean)
                    if (!attemptedReinit && looksLikeSessionExpired(errMsg)) {
                        attemptedReinit = true
                        invalidateAndReinit(clean, usedSessionId)
                        continue
                    }
                    return@withContext errorJson(rawToolName, errMsg)
                }

                // Handle Amap non-JSON-RPC error envelope if returned with HTTP 200
                if (!respObj.has("result")) {
                    val fallbackErr = extractAmapEnvelopeError(respObj, clean)
                    if (fallbackErr != null) {
                        return@withContext errorJson(rawToolName, fallbackErr)
                    }
                    return@withContext errorJson(rawToolName, "高德工具响应格式异常")
                }

                val resultObj = respObj.optJSONObject("result")
                if (resultObj == null) {
                    val text = truncateOutput(respObj.opt("result")?.toString().orEmpty())
                    return@withContext JSONObject().apply {
                        put("ok", true)
                        put("tool", rawToolName)
                        put("content", redact(text, clean))
                    }.toString()
                }

                val isError = resultObj.optBoolean("isError", false)
                val extracted = extractResultContent(resultObj)
                val truncated = redact(truncateOutput(extracted), clean)
                return@withContext if (isError) {
                    errorJson(rawToolName, truncated.ifBlank { "高德工具返回错误" })
                } else {
                    JSONObject().apply {
                        put("ok", true)
                        put("tool", rawToolName)
                        put("content", truncated)
                    }.toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: McpHttpException) {
                if (!attemptedReinit && (e.httpCode == 404 || e.httpCode == 401)) {
                    attemptedReinit = true
                    runCatching { invalidateAndReinit(clean, usedSessionId) }
                        .onFailure { reinitErr ->
                            if (reinitErr is CancellationException) throw reinitErr
                            return@withContext errorJson(rawToolName, friendlyError(reinitErr, clean))
                        }
                    continue
                }
                return@withContext errorJson(rawToolName, friendlyError(e, clean))
            } catch (e: McpSessionExpiredException) {
                if (!attemptedReinit) {
                    attemptedReinit = true
                    runCatching { invalidateAndReinit(clean, usedSessionId) }
                        .onFailure { reinitErr ->
                            if (reinitErr is CancellationException) throw reinitErr
                            return@withContext errorJson(rawToolName, friendlyError(reinitErr, clean))
                        }
                    continue
                }
                return@withContext errorJson(rawToolName, friendlyError(e, clean))
            } catch (e: Exception) {
                return@withContext errorJson(rawToolName, friendlyError(e, clean))
            }
        }
        return@withContext errorJson(rawToolName, "高德工具调用失败")
    }

    private suspend fun ensureSession(cleanKey: String): SessionState {
        sessionCache[cleanKey]?.takeIf { isFresh(it) }?.let { return it }
        return mutexFor(cleanKey).withLock {
            sessionCache[cleanKey]?.takeIf { isFresh(it) }?.let { return@withLock it }
            val fresh = initAndFetchTools(cleanKey)
            sessionCache[cleanKey] = fresh
            fresh
        }
    }

    private suspend fun invalidateAndReinit(cleanKey: String, failedSessionId: String?): SessionState {
        return mutexFor(cleanKey).withLock {
            val current = sessionCache[cleanKey]
            if (current != null && current.sessionId != failedSessionId && isFresh(current)) {
                return@withLock current
            }
            sessionCache.remove(cleanKey)
            val fresh = initAndFetchTools(cleanKey)
            sessionCache[cleanKey] = fresh
            fresh
        }
    }

    private suspend fun initAndFetchTools(cleanKey: String): SessionState {
        val initParams = JSONObject().apply {
            put("protocolVersion", DEFAULT_PROTOCOL_VERSION)
            put("capabilities", JSONObject())
            put("clientInfo", JSONObject().apply {
                put("name", "personal-10k-android")
                put("version", BuildConfig.VERSION_NAME)
            })
        }
        val initExchange = sendJsonRpcWithMeta(
            apiKey = cleanKey,
            method = "initialize",
            params = initParams,
            sessionId = null,
            protocolVersion = null,
            isNotification = false
        )
        val initBody = initExchange.json ?: throw IOException("高德 MCP 初始化响应为空")
        initBody.optJSONObject("error")?.let { err ->
            throw IOException(redact(err.safeString("message").ifBlank { "高德 MCP 初始化失败" }, cleanKey))
        }
        if (!initBody.has("result")) {
            val envErr = extractAmapEnvelopeError(initBody, cleanKey)
            throw IOException(envErr ?: "高德 MCP 初始化响应异常")
        }
        val negotiatedVersion = initBody.optJSONObject("result")
            ?.safeString("protocolVersion")
            ?.ifBlank { DEFAULT_PROTOCOL_VERSION }
            ?: DEFAULT_PROTOCOL_VERSION
        val sessionId = initExchange.sessionId

        // Send notifications/initialized per MCP Streamable HTTP spec
        sendJsonRpcWithMeta(
            apiKey = cleanKey,
            method = "notifications/initialized",
            params = null,
            sessionId = sessionId,
            protocolVersion = negotiatedVersion,
            isNotification = true
        )

        val tools = fetchAllTools(cleanKey, sessionId, negotiatedVersion)
        return SessionState(
            sessionId = sessionId,
            protocolVersion = negotiatedVersion,
            tools = tools,
            fetchedAtMs = System.currentTimeMillis()
        )
    }

    private suspend fun fetchAllTools(
        cleanKey: String,
        sessionId: String?,
        protocolVersion: String
    ): List<AmapMcpTool> {
        val collected = mutableListOf<AmapMcpTool>()
        val usedNames = HashSet<String>()
        var cursor: String? = null

        for (page in 0 until MAX_TOOL_PAGES) {
            val params = JSONObject().apply {
                if (!cursor.isNullOrBlank()) put("cursor", cursor)
            }
            val resp = sendJsonRpc(
                apiKey = cleanKey,
                method = "tools/list",
                params = params,
                sessionId = sessionId,
                protocolVersion = protocolVersion,
                isNotification = false
            ) ?: throw IOException("高德 MCP 未返回工具列表")

            resp.optJSONObject("error")?.let { err ->
                throw IOException(redact(err.safeString("message").ifBlank { "读取高德工具列表失败" }, cleanKey))
            }
            val result = resp.optJSONObject("result")
                ?: throw IOException(extractAmapEnvelopeError(resp, cleanKey) ?: "高德工具列表格式异常")

            val arr = result.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val rawName = item.safeString("name")
                if (rawName.isEmpty()) continue
                val exposed = buildUniqueExposedName(rawName, usedNames)
                val desc = item.safeString("description").ifBlank { "高德地图工具：$rawName" }
                val normalized = normalizeParametersSchema(item.optJSONObject("inputSchema"))
                collected.add(
                    AmapMcpTool(
                        rawName = rawName,
                        exposedName = exposed,
                        description = desc,
                        normalizedParametersJson = normalized.toString()
                    )
                )
            }

            val next = result.safeString("nextCursor")
            if (next.isEmpty() || next == cursor) break
            cursor = next
        }
        return collected
    }

    private data class RpcExchange(
        val sessionId: String?,
        val json: JSONObject?
    )

    private suspend fun sendJsonRpc(
        apiKey: String,
        method: String,
        params: JSONObject?,
        sessionId: String?,
        protocolVersion: String?,
        isNotification: Boolean
    ): JSONObject? = sendJsonRpcWithMeta(
        apiKey = apiKey,
        method = method,
        params = params,
        sessionId = sessionId,
        protocolVersion = protocolVersion,
        isNotification = isNotification
    ).json

    private suspend fun sendJsonRpcWithMeta(
        apiKey: String,
        method: String,
        params: JSONObject?,
        sessionId: String?,
        protocolVersion: String?,
        isNotification: Boolean
    ): RpcExchange {
        val reqId = if (isNotification) null else requestIdGen.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            if (reqId != null) put("id", reqId)
            put("method", method)
            if (params != null) put("params", params)
        }

        val reqBuilder = Request.Builder()
            .url(buildEndpointUrl(apiKey))
            .header("Accept", ACCEPT_HEADER)
            .header("Content-Type", "application/json; charset=utf-8")
            .post(payload.toString().toRequestBody(jsonMedia))

        if (!sessionId.isNullOrBlank()) {
            reqBuilder.header("Mcp-Session-Id", sessionId)
        }
        if (!protocolVersion.isNullOrBlank()) {
            reqBuilder.header("MCP-Protocol-Version", protocolVersion)
        }

        val call = httpClient.newCall(reqBuilder.build())
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { resp ->
                val respSessionId = resp.header("Mcp-Session-Id")?.trim()?.takeIf { it.isNotEmpty() } ?: sessionId
                val contentType = resp.header("Content-Type").orEmpty()

                if (!resp.isSuccessful) {
                    val errRaw = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    val errHint = parseHttpErrorMessage(resp.code, errRaw, apiKey)
                    throw McpHttpException(resp.code, errHint)
                }

                if (isNotification || resp.code == 202 || resp.code == 204) {
                    return RpcExchange(sessionId = respSessionId, json = null)
                }

                val parsed = if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    val stream = resp.body?.byteStream() ?: return RpcExchange(respSessionId, null)
                    parseSseJsonRpc(stream, reqId)
                } else {
                    val raw = resp.body?.string().orEmpty().trim()
                    if (raw.isEmpty()) null else parseJsonRpcBody(raw, reqId)
                }

                if (parsed != null) {
                    val rpcErrMsg = parsed.optJSONObject("error")?.safeString("message").orEmpty()
                    if (rpcErrMsg.isNotEmpty() && looksLikeSessionExpired(rpcErrMsg)) {
                        throw McpSessionExpiredException(redact(rpcErrMsg, apiKey))
                    }
                }
                return RpcExchange(sessionId = respSessionId, json = parsed)
            }
        } finally {
            cancelHandle.dispose()
        }
    }

    private suspend fun parseSseJsonRpc(
        stream: java.io.InputStream,
        expectedId: Int?
    ): JSONObject? {
        val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
        val dataLines = mutableListOf<String>()
        var fallback: JSONObject? = null

        fun flushEvent(): JSONObject? {
            if (dataLines.isEmpty()) return null
            val payload = dataLines.joinToString("\n").trim()
            dataLines.clear()
            if (payload.isEmpty() || payload == "[DONE]") return null
            val candidate = parseJsonRpcBody(payload, expectedId) ?: return null
            if (expectedId != null && matchesId(candidate, expectedId)) {
                return candidate
            }
            if (fallback == null && (candidate.has("result") || candidate.has("error"))) {
                fallback = candidate
            }
            return null
        }

        while (true) {
            currentCoroutineContext().ensureActive()
            val line = reader.readLine() ?: break
            when {
                line.isEmpty() -> {
                    flushEvent()?.let { return it }
                }
                line.startsWith(":") -> continue
                line.startsWith("data:") -> {
                    val chunk = line.removePrefix("data:").let {
                        if (it.startsWith(" ")) it.substring(1) else it
                    }
                    if (chunk.trim() != "[DONE]") {
                        dataLines.add(chunk)
                    }
                }
            }
        }
        return flushEvent() ?: fallback
    }

    private fun parseJsonRpcBody(raw: String, expectedId: Int?): JSONObject? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                var firstMatch: JSONObject? = null
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (expectedId != null && matchesId(o, expectedId)) return@runCatching o
                    if (firstMatch == null && (o.has("result") || o.has("error"))) firstMatch = o
                }
                firstMatch
            } else {
                JSONObject(trimmed)
            }
        }.getOrNull()
    }

    private fun matchesId(obj: JSONObject, expectedId: Int): Boolean {
        if (!obj.has("id") || obj.isNull("id")) return false
        val raw = obj.opt("id")
        return when (raw) {
            is Number -> raw.toInt() == expectedId
            is String -> raw.trim() == expectedId.toString()
            else -> false
        }
    }

    private fun extractResultContent(resultObj: JSONObject): String {
        val contentArr = resultObj.optJSONArray("content")
        if (contentArr != null && contentArr.length() > 0) {
            val parts = mutableListOf<String>()
            for (i in 0 until contentArr.length()) {
                val item = contentArr.optJSONObject(i) ?: continue
                when (item.safeString("type")) {
                    "text", "" -> {
                        val txt = item.safeString("text")
                        if (txt.isNotEmpty()) parts.add(txt)
                    }
                    "resource" -> {
                        val res = item.optJSONObject("resource")
                        val txt = res?.safeString("text").orEmpty()
                        if (txt.isNotEmpty()) parts.add(txt)
                    }
                    else -> {
                        val fallbackText = item.safeString("text")
                        if (fallbackText.isNotEmpty()) parts.add(fallbackText)
                    }
                }
            }
            if (parts.isNotEmpty()) return parts.joinToString("\n")
        }
        val structured = resultObj.optJSONObject("structuredContent")
        if (structured != null) return structured.toString()
        return resultObj.toString()
    }

    private fun buildUniqueExposedName(rawName: String, used: MutableSet<String>): String {
        val cleaned = rawName.replace(unsafeNameRegex, "_").trim('_').ifEmpty { "tool" }
        val base = (TOOL_PREFIX + cleaned).take(MAX_TOOL_NAME_LEN)
        if (used.add(base)) return base
        var idx = 2
        while (idx < 100) {
            val suffix = "_$idx"
            val candidate = base.take(MAX_TOOL_NAME_LEN - suffix.length) + suffix
            if (used.add(candidate)) return candidate
            idx++
        }
        val fallback = (TOOL_PREFIX + "tool_" + used.size).take(MAX_TOOL_NAME_LEN)
        used.add(fallback)
        return fallback
    }

    private fun normalizeParametersSchema(raw: JSONObject?): JSONObject {
        val copy = if (raw != null) {
            runCatching { JSONObject(raw.toString()) }.getOrDefault(JSONObject())
        } else {
            JSONObject()
        }
        return normalizeSchemaNode(copy, isRoot = true)
    }

    private fun normalizeSchemaNode(node: JSONObject, isRoot: Boolean): JSONObject {
        node.remove("\$schema")
        node.remove("\$id")

        val declaredType = node.safeString("type")
        val shouldBeObject = isRoot || declaredType == "object" || node.has("properties")
        if (shouldBeObject) {
            node.put("type", "object")
            val propsRaw = node.optJSONObject("properties") ?: JSONObject()
            val propsClean = JSONObject()
            val keys = propsRaw.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val propObj = propsRaw.optJSONObject(key)
                if (propObj != null) {
                    propsClean.put(key, normalizeSchemaNode(propObj, isRoot = false))
                } else {
                    propsClean.put(key, JSONObject().put("type", "string"))
                }
            }
            node.put("properties", propsClean)

            val reqRaw = node.optJSONArray("required")
            if (reqRaw != null) {
                val reqClean = JSONArray()
                val seen = HashSet<String>()
                for (i in 0 until reqRaw.length()) {
                    val reqName = reqRaw.optString(i, "").trim()
                    if (reqName.isNotEmpty() && propsClean.has(reqName) && seen.add(reqName)) {
                        reqClean.put(reqName)
                    }
                }
                if (reqClean.length() > 0) {
                    node.put("required", reqClean)
                } else {
                    node.remove("required")
                }
            }
        } else if (declaredType == "array") {
            val itemsRaw = node.optJSONObject("items")
            node.put(
                "items",
                if (itemsRaw != null) normalizeSchemaNode(itemsRaw, isRoot = false)
                else JSONObject().put("type", "string")
            )
        } else if (declaredType.isEmpty() && !node.has("anyOf") && !node.has("oneOf") && !node.has("enum")) {
            node.put("type", "string")
        }
        return node
    }

    private fun buildEndpointUrl(cleanKey: String): String {
        val encoded = URLEncoder.encode(cleanKey, Charsets.UTF_8.name())
        return "$MCP_ENDPOINT?key=$encoded"
    }

    private fun isFresh(state: SessionState): Boolean =
        (System.currentTimeMillis() - state.fetchedAtMs) < TOOLS_CACHE_TTL_MS

    private fun truncateOutput(text: String): String {
        if (text.length <= MAX_TOOL_OUTPUT_CHARS) return text
        return text.take(MAX_TOOL_OUTPUT_CHARS) + "\n...(结果过长已截断，原始长度 ${text.length} 字符)"
    }

    private fun looksLikeSessionExpired(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("session") &&
            (lower.contains("not found") || lower.contains("expired") || lower.contains("invalid") || lower.contains("unknown"))
    }

    private fun extractAmapEnvelopeError(obj: JSONObject, cleanKey: String): String? {
        val infoCode = obj.safeString("infocode")
        val info = obj.safeString("info")
        if (infoCode == "10001" || info.equals("INVALID_USER_KEY", ignoreCase = true)) {
            return "高德 API Key 无效，请确认填的是「Web 服务」类型 Key"
        }
        if (infoCode == "10009" || info.equals("USERKEY_PLAT_NOMATCH", ignoreCase = true)) {
            return "高德 Key 类型不匹配，请在 lbs.amap.com 申请「Web 服务」类型 Key"
        }
        if (infoCode == "10003" || info.equals("DAILY_QUERY_OVER_LIMIT", ignoreCase = true)) {
            return "高德 API 今日调用配额已用完"
        }
        val nestedMsg = obj.optJSONObject("error")?.safeString("message").orEmpty()
        if (nestedMsg.isNotEmpty()) return redact(nestedMsg, cleanKey)
        if (info.isNotEmpty() && !info.equals("OK", ignoreCase = true)) return redact("高德服务返回：$info", cleanKey)
        return null
    }

    private fun parseHttpErrorMessage(code: Int, rawBody: String, cleanKey: String): String {
        val envelopeHint = runCatching {
            val obj = JSONObject(rawBody)
            extractAmapEnvelopeError(obj, cleanKey)
        }.getOrNull()
        if (!envelopeHint.isNullOrBlank()) return "$envelopeHint (HTTP $code)"

        return when (code) {
            401, 403 -> "高德 API Key 无效或无权访问 MCP 服务 (HTTP $code)"
            404 -> "高德 MCP 会话已失效或接口不存在 (HTTP 404)"
            429 -> "高德地图请求过于频繁或配额已用完 (HTTP 429)"
            in 500..599 -> "高德地图 MCP 服务暂时不可用 (HTTP $code)"
            else -> "高德地图 MCP 请求失败 (HTTP $code)"
        }
    }

    private fun friendlyError(e: Throwable, cleanKey: String): String {
        val msg = when (e) {
            is UnknownHostException -> "无法连接高德地图服务，请检查网络"
            is SocketTimeoutException -> "高德地图请求超时，请稍后重试"
            is McpHttpException -> e.message ?: "高德地图 MCP 请求失败 (HTTP ${e.httpCode})"
            else -> e.message?.takeIf { it.isNotBlank() } ?: "高德地图连接失败"
        }
        return redact(msg, cleanKey)
    }

    private fun redact(text: String, cleanKey: String): String {
        var out = text
        if (cleanKey.isNotEmpty()) {
            out = out.replace(cleanKey, "***")
            val encoded = runCatching { URLEncoder.encode(cleanKey, Charsets.UTF_8.name()) }.getOrNull()
            if (!encoded.isNullOrEmpty() && encoded != cleanKey) {
                out = out.replace(encoded, "***")
            }
        }
        return keyParamRegex.replace(out, "$1***")
    }

    private fun errorJson(rawToolName: String, message: String): String {
        return JSONObject().apply {
            put("ok", false)
            put("tool", rawToolName)
            put("error", message)
        }.toString()
    }

    private fun JSONObject.safeString(key: String): String {
        return if (has(key) && !isNull(key)) optString(key, "").trim() else ""
    }
}
