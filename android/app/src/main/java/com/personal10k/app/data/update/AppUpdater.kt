package com.personal10k.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.Html
import androidx.core.content.FileProvider
import com.personal10k.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubWebLatestDto(
    @SerialName("tag_name") val tagName: String = ""
)

private data class AtomReleaseMeta(
    val title: String,
    val updated: String,
    val notes: String
)

data class AppReleaseInfo(
    val versionName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256Url: String?,
    val isNewer: Boolean
)

class AppUpdater {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Checks latest GitHub Release without hitting `api.github.com`'s strict 60 req/hr per-IP
     * unauthenticated rate limit (which frequently returns HTTP 403 on shared VPN/proxy IPs).
     * Primary path uses `github.com` web endpoints (`/releases/latest` + `/releases.atom` + asset HEAD);
     * falls back to REST API only if the release uses a non-standard APK asset filename.
     */
    suspend fun checkLatestRelease(currentVersion: String = BuildConfig.VERSION_NAME): AppReleaseInfo =
        withContext(Dispatchers.IO) {
            val webErr = runCatching {
                checkLatestReleaseViaWeb(currentVersion)
            }.fold(
                onSuccess = { info -> if (info != null) return@withContext info else null },
                onFailure = { it }
            )

            try {
                checkLatestReleaseViaApi(currentVersion)
            } catch (apiErr: Exception) {
                throw IllegalStateException(apiErr.message ?: webErr?.message ?: "GitHub 检查更新失败")
            }
        }

    private fun checkLatestReleaseViaWeb(currentVersion: String): AppReleaseInfo? {
        val ua = "Personal10K-Android/$currentVersion"
        val latestReq = Request.Builder()
            .url(LATEST_RELEASE_WEB)
            .header("Accept", "application/json")
            .header("User-Agent", ua)
            .get()
            .build()

        val tagName = client.newCall(latestReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub 检查更新失败 (HTTP ${resp.code})")
            }
            val finalPath = resp.request.url.encodedPath
            val fromRedirect = Regex("/releases/tag/([^/?#]+)").find(finalPath)?.groupValues?.getOrNull(1)
            val body = resp.body?.string().orEmpty().trim()
            val fromJson = if (body.startsWith("{")) {
                runCatching { json.decodeFromString<GitHubWebLatestDto>(body).tagName.trim() }.getOrNull()
            } else null
            (fromJson?.takeIf { it.isNotBlank() } ?: fromRedirect?.takeIf { it.isNotBlank() })
                ?: throw IllegalStateException("未解析到最新版本号")
        }

        val remoteVer = tagName.trim().removePrefix("v").removePrefix("V")
        val apkName = "personal-10k-v$remoteVer.apk"
        val apkUrl = "$REPO_WEB_BASE/releases/download/$tagName/$apkName"
        val sha256Url = "$REPO_WEB_BASE/releases/download/$tagName/$apkName.sha256"
        val htmlUrl = "$REPO_WEB_BASE/releases/tag/$tagName"

        val apkSizeBytes = probeContentLength(apkUrl, ua) ?: return null
        val meta = runCatching { fetchAtomReleaseMeta(tagName, ua) }.getOrNull()

        return AppReleaseInfo(
            versionName = remoteVer,
            title = meta?.title?.takeIf { it.isNotBlank() } ?: "个人财报 10-K v$remoteVer",
            notes = meta?.notes.orEmpty(),
            htmlUrl = htmlUrl,
            publishedAt = meta?.updated.orEmpty(),
            apkName = apkName,
            apkUrl = apkUrl,
            apkSizeBytes = apkSizeBytes,
            sha256Url = sha256Url,
            isNewer = compareSemVer(remoteVer, currentVersion) > 0
        )
    }

    /** Returns APK byte size on HTTP 2xx, or null if asset does not exist (404). */
    private fun probeContentLength(url: String, ua: String): Long? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .head()
            .build()
        return client.newCall(req).execute().use { resp ->
            when {
                resp.isSuccessful -> resp.header("Content-Length")?.toLongOrNull() ?: 0L
                resp.code == 404 -> null
                else -> 0L
            }
        }
    }

    private fun fetchAtomReleaseMeta(tagName: String, ua: String): AtomReleaseMeta? {
        val req = Request.Builder()
            .url(RELEASES_ATOM_WEB)
            .header("Accept", "application/atom+xml, application/xml, text/xml")
            .header("User-Agent", ua)
            .get()
            .build()
        val xml = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string().orEmpty()
        }
        val entryRegex = Regex("<entry>([\\s\\S]*?)</entry>")
        val tagToken = "/releases/tag/$tagName"
        val idToken = "/$tagName</id>"
        val matchedEntry = entryRegex.findAll(xml)
            .map { it.groupValues[1] }
            .firstOrNull { it.contains(tagToken) || it.contains(idToken) }
            ?: return null

        val rawTitle = extractXmlTag(matchedEntry, "title")
        val rawUpdated = extractXmlTag(matchedEntry, "updated")
        val rawContent = extractXmlTag(matchedEntry, "content")

        val title = decodeXmlEntities(rawTitle).trim()
        val notesHtml = decodeXmlEntities(rawContent)
        val notes = htmlReleaseNotesToPlainText(notesHtml)
        return AtomReleaseMeta(title = title, updated = rawUpdated.trim(), notes = notes)
    }

    private fun extractXmlTag(block: String, tag: String): String {
        val m = Regex("<$tag(?:\\s[^>]*)?>([\\s\\S]*?)</$tag>").find(block)
        return m?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun decodeXmlEntities(raw: String): String {
        return raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    private fun htmlReleaseNotesToPlainText(html: String): String {
        if (html.isBlank()) return ""
        val preformatted = html
            .replace(Regex("</?ul[^>]*>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<li[^>]*>\\s*(?:<p[^>]*>)?", RegexOption.IGNORE_CASE), "<br>• ")
            .replace(Regex("</p>\\s*</li>", RegexOption.IGNORE_CASE), "<br>")
            .replace(Regex("</li>", RegexOption.IGNORE_CASE), "<br>")
            .replace(Regex("<h[1-6][^>]*>", RegexOption.IGNORE_CASE), "<br>")
            .replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "<br>")
        val plain = Html.fromHtml(preformatted, Html.FROM_HTML_MODE_COMPACT).toString()
        return plain
            .lines()
            .map { it.trim() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun checkLatestReleaseViaApi(currentVersion: String): AppReleaseInfo {
        val req = Request.Builder()
            .url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Personal10K-Android/$currentVersion")
            .get()
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val hint = if (resp.code == 403 || resp.code == 429) {
                    "GitHub API 请求受限 (HTTP ${resp.code})，请稍后重试或切换网络节点"
                } else {
                    "GitHub 检查更新失败 (HTTP ${resp.code})"
                }
                throw IllegalStateException(hint)
            }
            val text = resp.body?.string().orEmpty()
            val dto = json.decodeFromString<GitHubReleaseDto>(text)
            val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                ?: throw IllegalStateException("最新版本尚未上传 APK 安装包")
            val shaAsset = dto.assets.firstOrNull { it.name.endsWith(".sha256", ignoreCase = true) }
            val remoteVer = dto.tagName.trim().removePrefix("v").removePrefix("V")

            AppReleaseInfo(
                versionName = remoteVer,
                title = dto.name.ifBlank { "v$remoteVer" },
                notes = dto.body.trim(),
                htmlUrl = dto.htmlUrl,
                publishedAt = dto.publishedAt,
                apkName = apkAsset.name,
                apkUrl = apkAsset.downloadUrl,
                apkSizeBytes = apkAsset.size,
                sha256Url = shaAsset?.downloadUrl,
                isNewer = compareSemVer(remoteVer, currentVersion) > 0
            )
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean up older cached APKs
        updatesDir.listFiles()?.forEach { f ->
            if (f.name != release.apkName) f.delete()
        }

        // 1. Fetch expected SHA-256 if published alongside APK
        val expectedSha = release.sha256Url?.let { shaUrl ->
            val req = Request.Builder().url(shaUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    resp.body?.string()?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.lowercase()
                } else null
            }
        }

        // 2. Stream APK to temp file while hashing SHA-256 on the fly
        val targetFile = File(updatesDir, release.apkName)
        val tempFile = File(updatesDir, "${release.apkName}.part")
        val req = Request.Builder()
            .url(release.apkUrl)
            .header("User-Agent", "Personal10K-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        val digest = MessageDigest.getInstance("SHA-256")
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("下载安装包失败 (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("响应体为空")
            val total = if (body.contentLength() > 0) body.contentLength() else release.apkSizeBytes
            var downloaded = 0L
            var lastEmit = 0L

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 80 || downloaded == total) {
                            onProgress(downloaded, total)
                            lastEmit = now
                        }
                    }
                    output.flush()
                }
            }
        }

        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (!expectedSha.isNullOrBlank() && actualSha != expectedSha) {
            tempFile.delete()
            throw SecurityException("APK SHA-256 校验失败，已中止安装")
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        targetFile
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return false
        }

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    companion object {
        private const val REPO_WEB_BASE = "https://github.com/WendaoLee/personal-10k"
        private const val LATEST_RELEASE_WEB = "$REPO_WEB_BASE/releases/latest"
        private const val RELEASES_ATOM_WEB = "$REPO_WEB_BASE/releases.atom"
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/WendaoLee/personal-10k/releases/latest"

        fun compareSemVer(a: String, b: String): Int {
            val pa = a.removePrefix("v").removePrefix("V").substringBefore("-").split(".")
                .map { it.toIntOrNull() ?: 0 }
            val pb = b.removePrefix("v").removePrefix("V").substringBefore("-").split(".")
                .map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(pa.size, pb.size)
            for (i in 0 until maxLen) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
