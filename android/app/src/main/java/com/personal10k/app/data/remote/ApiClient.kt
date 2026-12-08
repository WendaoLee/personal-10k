package com.personal10k.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class UnauthorizedException(message: String) : IOException(message)
class ApiException(message: String) : IOException(message)

class ApiClient {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val mediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return "https://$trimmed"
    }

    private fun extractError(bodyText: String, fallback: String): String {
        return runCatching {
            json.decodeFromString<ErrorPayload>(bodyText).error
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    suspend fun checkHealth(baseUrl: String): HealthResponse = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/health"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw ApiException(extractError(text, "服务器响应异常 (${resp.code})"))
            }
            json.decodeFromString(text)
        }
    }

    suspend fun loginWithPassword(
        baseUrl: String,
        password: String,
        deviceName: String
    ): PairResultResponse = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/auth/login"
        val payload = json.encodeToString(LoginDeviceRequest(password = password, deviceName = deviceName))
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 429) {
                throw ApiException(extractError(text, "密码错误或请求过于频繁"))
            }
            if (!resp.isSuccessful) {
                throw ApiException(extractError(text, "绑定失败 (${resp.code})"))
            }
            val parsed = json.decodeFromString<PairResultResponse>(text)
            if (!parsed.ok || parsed.token.isBlank()) {
                throw ApiException(parsed.error ?: "服务器未返回有效设备令牌")
            }
            parsed
        }
    }

    suspend fun redeemPairingCode(
        baseUrl: String,
        code: String,
        deviceName: String
    ): PairResultResponse = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/auth/pair/redeem"
        val payload = json.encodeToString(RedeemPairRequest(code = code, deviceName = deviceName))
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 429) {
                throw ApiException(extractError(text, "二维码已失效或已被使用"))
            }
            if (!resp.isSuccessful) {
                throw ApiException(extractError(text, "配对失败 (${resp.code})"))
            }
            val parsed = json.decodeFromString<PairResultResponse>(text)
            if (!parsed.ok || parsed.token.isBlank()) {
                throw ApiException(parsed.error ?: "配对未返回设备令牌")
            }
            parsed
        }
    }

    suspend fun sync(
        baseUrl: String,
        deviceToken: String,
        entries: List<SyncEntryDto>,
        period: String? = null,
        book: String = "real"
    ): SyncResponseDto = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/sync?book=$book"
        val payload = json.encodeToString(SyncRequestDto(entries = entries, period = period))
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) {
                throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            }
            if (!resp.isSuccessful) {
                throw ApiException(extractError(text, "同步失败 (${resp.code})"))
            }
            json.decodeFromString(text)
        }
    }

    suspend fun fetchSnapshot(
        baseUrl: String,
        deviceToken: String,
        period: String? = null,
        book: String = "real"
    ): MobileSnapshotDto = withContext(Dispatchers.IO) {
        val pq = if (!period.isNullOrBlank()) "&period=${java.net.URLEncoder.encode(period, "UTF-8")}" else ""
        val url = "${normalizeBaseUrl(baseUrl)}/api/mobile/snapshot?book=$book$pq"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "获取快照失败 (${resp.code})"))
            val parsed = json.decodeFromString<MutationResponseDto>(text)
            parsed.snapshot ?: throw ApiException(parsed.error ?: "服务器未返回账本快照")
        }
    }

    suspend fun closePeriod(
        baseUrl: String,
        deviceToken: String,
        endDate: String,
        label: String = "",
        book: String = "real"
    ): MobileSnapshotDto = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/periods/close?book=$book"
        val payload = json.encodeToString(ClosePeriodRequestDto(endDate = endDate, label = label))
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "结算冻结失败 (${resp.code})"))
            val parsed = json.decodeFromString<MutationResponseDto>(text)
            if (!parsed.ok || parsed.snapshot == null) throw ApiException(parsed.error ?: "结算冻结失败")
            parsed.snapshot
        }
    }

    suspend fun reopenLastPeriod(
        baseUrl: String,
        deviceToken: String,
        book: String = "real"
    ): MobileSnapshotDto = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/periods/reopen?book=$book"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post("{}".toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "撤销冻结失败 (${resp.code})"))
            val parsed = json.decodeFromString<MutationResponseDto>(text)
            if (!parsed.ok || parsed.snapshot == null) throw ApiException(parsed.error ?: "撤销冻结失败")
            parsed.snapshot
        }
    }

    suspend fun updateTransaction(
        baseUrl: String,
        deviceToken: String,
        request: UpdateTxRequestDto,
        book: String = "real"
    ): MobileSnapshotDto = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/tx/update?book=$book"
        val payload = json.encodeToString(request)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "修改流水失败 (${resp.code})"))
            val parsed = json.decodeFromString<MutationResponseDto>(text)
            if (!parsed.ok || parsed.snapshot == null) throw ApiException(parsed.error ?: "修改流水失败")
            parsed.snapshot
        }
    }

    suspend fun deleteTransaction(
        baseUrl: String,
        deviceToken: String,
        request: DeleteTxRequestDto,
        book: String = "real"
    ): MobileSnapshotDto = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/tx/delete?book=$book"
        val payload = json.encodeToString(request)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post(payload.toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "删除流水失败 (${resp.code})"))
            val parsed = json.decodeFromString<MutationResponseDto>(text)
            if (!parsed.ok || parsed.snapshot == null) throw ApiException(parsed.error ?: "删除流水失败")
            parsed.snapshot
        }
    }

    suspend fun syncAiMemory(
        baseUrl: String,
        deviceToken: String,
        payloadJson: org.json.JSONObject,
        book: String = "real"
    ): org.json.JSONObject = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/api/ai-memory/sync?book=$book"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $deviceToken")
            .post(payloadJson.toString().toRequestBody(mediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) throw UnauthorizedException(extractError(text, "设备凭证已失效或被吊销"))
            if (!resp.isSuccessful) throw ApiException(extractError(text, "AI 记忆同步失败 (${resp.code})"))
            org.json.JSONObject(text)
        }
    }
}
