package com.personal10k.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/**
 * Lightweight local disk + memory LRU cache for chat message images (both Little & Big Jingjing).
 * - Little Jingjing images live purely locally in `filesDir/chat_images/` (zero server storage bloat).
 * - Big Jingjing images are cached locally in `filesDir/hub_attachments/` upon send OR lazy download.
 */
object ChatImageStore {
    private const val DIR_LITTLE = "chat_images"
    private const val DIR_BIG = "hub_attachments"
    private const val MAX_FILES_PER_DIR = 400

    private val thumbCache = object : LruCache<String, Bitmap>(32) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }
    private val inFlightDownloads = ConcurrentHashMap<String, Boolean>()

    fun littleDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_LITTLE).apply { mkdirs() }

    fun hubDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_BIG).apply { mkdirs() }

    fun hubAttachmentFile(context: Context, fileName: String): File {
        val safe = fileName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(hubDir(context), safe)
    }

    private fun decodeDataUrlBytes(dataUrl: String): ByteArray? {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx < 0) return null
        val b64 = dataUrl.substring(commaIdx + 1).trim()
        if (b64.isEmpty()) return null
        return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
    }

    suspend fun saveLittleMessageImages(
        context: Context,
        messageId: String,
        images: List<EncodedImage>
    ): List<String> = withContext(Dispatchers.IO) {
        if (images.isEmpty()) return@withContext emptyList()
        val dir = littleDir(context)
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(36).ifBlank { "msg_${System.currentTimeMillis()}" }
        val outPaths = mutableListOf<String>()
        images.forEachIndexed { idx, img ->
            val bytes = decodeDataUrlBytes(img.dataUrl) ?: return@forEachIndexed
            val file = File(dir, "${safeId}_${idx}.jpg")
            runCatching {
                file.writeBytes(bytes)
                outPaths.add(file.absolutePath)
                thumbCache.put("${file.absolutePath}@360", img.preview)
            }
        }
        pruneOldFiles(dir)
        outPaths
    }

    suspend fun saveLocalHubTempImages(
        context: Context,
        localKey: String,
        images: List<EncodedImage>
    ): List<HubAttachmentDto> = withContext(Dispatchers.IO) {
        if (images.isEmpty()) return@withContext emptyList()
        val dir = hubDir(context)
        val safeKey = localKey.replace(Regex("[^a-zA-Z0-9_-]"), "").take(36)
        val out = mutableListOf<HubAttachmentDto>()
        images.forEachIndexed { idx, img ->
            val bytes = decodeDataUrlBytes(img.dataUrl) ?: return@forEachIndexed
            val fName = "local_${safeKey}_${idx}.jpg"
            val file = File(dir, fName)
            runCatching {
                file.writeBytes(bytes)
                thumbCache.put("${file.absolutePath}@360", img.preview)
                out.add(
                    HubAttachmentDto(
                        fileName = fName,
                        name = "photo_${idx + 1}.jpg",
                        mimeType = "image/jpeg",
                        bytes = bytes.size.toLong(),
                        kind = "image",
                        localPath = file.absolutePath
                    )
                )
            }
        }
        out
    }

    /**
     * When the server confirms `user_saved` with canonical server `fileName`s, copy our already-compressed
     * local bytes directly into the canonical cache file so we never re-download images we just uploaded.
     */
    suspend fun bindUploadedHubImages(
        context: Context,
        serverAttachments: List<HubAttachmentDto>,
        localImages: List<EncodedImage>
    ) = withContext(Dispatchers.IO) {
        if (serverAttachments.isEmpty() || localImages.isEmpty()) return@withContext
        val dir = hubDir(context)
        serverAttachments.forEachIndexed { idx, att ->
            val src = localImages.getOrNull(idx) ?: return@forEachIndexed
            if (att.fileName.isBlank()) return@forEachIndexed
            val target = hubAttachmentFile(context, att.fileName)
            if (!target.exists()) {
                val bytes = decodeDataUrlBytes(src.dataUrl) ?: return@forEachIndexed
                runCatching {
                    val tmp = File(dir, "${target.name}.tmp")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(target)) {
                        target.writeBytes(bytes)
                        tmp.delete()
                    }
                    thumbCache.put("${target.absolutePath}@360", src.preview)
                }
            }
        }
        pruneOldFiles(dir)
    }

    suspend fun ensureHubAttachmentPath(
        context: Context,
        att: HubAttachmentDto,
        serverUrl: String,
        deviceToken: String,
        hubClient: BigJingjingClient
    ): String? = withContext(Dispatchers.IO) {
        if (att.localPath.isNotBlank()) {
            val lf = File(att.localPath)
            if (lf.exists() && lf.length() > 0L) return@withContext lf.absolutePath
        }
        if (att.fileName.isBlank() || att.fileName.startsWith("local_")) return@withContext null
        val target = hubAttachmentFile(context, att.fileName)
        if (target.exists() && target.length() > 0L) {
            return@withContext target.absolutePath
        }
        if (serverUrl.isBlank() || deviceToken.isBlank()) return@withContext null
        val key = att.fileName
        if (inFlightDownloads.putIfAbsent(key, true) != null) {
            // Another coroutine is already downloading the same attachment; wait briefly
            for (i in 0..20) {
                kotlinx.coroutines.delay(120L)
                if (target.exists() && target.length() > 0L) return@withContext target.absolutePath
                if (!inFlightDownloads.containsKey(key)) break
            }
            return@withContext if (target.exists() && target.length() > 0L) target.absolutePath else null
        }
        try {
            val bytes = hubClient.downloadAttachmentBytes(serverUrl, deviceToken, att.fileName) ?: return@withContext null
            val dir = hubDir(context)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            pruneOldFiles(dir)
            target.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            inFlightDownloads.remove(key)
        }
    }

    suspend fun loadBitmap(filePath: String, maxDim: Int = 360): Bitmap? = withContext(Dispatchers.IO) {
        if (filePath.isBlank()) return@withContext null
        val cacheKey = "$filePath@$maxDim"
        if (maxDim <= 420) {
            thumbCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }
        }
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) return@withContext null
        val bmp = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return@runCatching null
            var sample = 1
            while (max(w / sample, h / sample) > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
        if (bmp != null && maxDim <= 420) {
            thumbCache.put(cacheKey, bmp)
        }
        bmp
    }

    private fun pruneOldFiles(dir: File) {
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            if (files.size <= MAX_FILES_PER_DIR) return
            files.sortedBy { it.lastModified() }
                .take(files.size - MAX_FILES_PER_DIR)
                .forEach { it.delete() }
        }
    }
}
