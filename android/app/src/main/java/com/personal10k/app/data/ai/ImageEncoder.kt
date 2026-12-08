package com.personal10k.app.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class EncodedImage(
    val id: String,
    val dataUrl: String,
    val preview: Bitmap,
    val sizeKb: Int
)

object ImageEncoder {
    private const val MAX_DIM = 1440
    private const val PREVIEW_DIM = 220

    suspend fun encodeUri(context: Context, uri: Uri, id: String): EncodedImage = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        // 1. Probe dimensions first to avoid OOM on tall payment screenshots
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) {
            throw IllegalArgumentException("无法读取所选图片")
        }

        var sample = 1
        while (max(rawW / sample, rawH / sample) > MAX_DIM * 2) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: throw IllegalArgumentException("图片解码失败")

        val longest = max(decoded.width, decoded.height)
        val scaled = if (longest > MAX_DIM) {
            val ratio = MAX_DIM.toFloat() / longest.toFloat()
            val nw = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
            val nh = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, nw, nh, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val bytes = out.toByteArray()
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

        val pLongest = max(scaled.width, scaled.height)
        val preview = if (pLongest > PREVIEW_DIM) {
            val pRatio = PREVIEW_DIM.toFloat() / pLongest.toFloat()
            Bitmap.createScaledBitmap(
                scaled,
                (scaled.width * pRatio).roundToInt().coerceAtLeast(1),
                (scaled.height * pRatio).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            scaled.copy(Bitmap.Config.RGB_565, false)
        }
        if (scaled !== preview) scaled.recycle()

        EncodedImage(
            id = id,
            dataUrl = "data:image/jpeg;base64,$b64",
            preview = preview,
            sizeKb = (bytes.size / 1024).coerceAtLeast(1)
        )
    }
}
