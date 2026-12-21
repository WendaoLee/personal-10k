package com.personal10k.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.personal10k.app.data.ai.ChatImageStore
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.ai.HubAttachmentDto
import com.personal10k.app.ui.theme.LocalP10kPalette

/**
 * Renders local file image thumbnails (or in-memory EncodedImage fallbacks) for Little Jingjing messages.
 */
@Composable
fun LocalChatImageStrip(
    imagePaths: List<String>,
    fallbackPreviews: List<EncodedImage> = emptyList(),
    legacyCount: Int = 0,
    onOpenPath: (String) -> Unit,
    onOpenBitmap: (Bitmap) -> Unit
) {
    val palette = LocalP10kPalette.current
    val single = (imagePaths.size.coerceAtLeast(fallbackPreviews.size)) == 1
    when {
        imagePaths.isNotEmpty() -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                imagePaths.forEachIndexed { idx, path ->
                    val fallbackBmp = fallbackPreviews.getOrNull(idx)?.preview
                    LocalImageThumb(
                        filePath = path,
                        fallbackBitmap = fallbackBmp,
                        single = single,
                        onClick = { onOpenPath(path) }
                    )
                }
            }
        }
        fallbackPreviews.isNotEmpty() -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                fallbackPreviews.forEach { img ->
                    Image(
                        bitmap = img.preview.asImageBitmap(),
                        contentDescription = "已发图片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = if (single) 168.dp else 104.dp, height = if (single) 132.dp else 104.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(0.5.dp, palette.border, RoundedCornerShape(14.dp))
                            .clickable { onOpenBitmap(img.preview) }
                    )
                }
            }
        }
        legacyCount > 0 -> {
            LegacyImageBadge(count = legacyCount)
        }
    }
}

/**
 * Renders Big Jingjing cloud/cached image attachments lazily onto local disk and opens fullscreen on tap.
 */
@Composable
fun HubAttachmentImageStrip(
    attachments: List<HubAttachmentDto>,
    resolvePath: suspend (HubAttachmentDto) -> String?,
    onOpenPath: (String) -> Unit
) {
    val imageAtts = remember(attachments) { attachments.filter { it.kind == "image" || it.mimeType.startsWith("image/") } }
    if (imageAtts.isEmpty()) return
    val single = imageAtts.size == 1
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        imageAtts.forEach { att ->
            HubAttachmentThumb(
                att = att,
                single = single,
                resolvePath = resolvePath,
                onOpenPath = onOpenPath
            )
        }
    }
}

@Composable
fun LegacyImageBadge(count: Int) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (palette.isDark) Color(0xFF1C2230) else Color(0xFFEEF2F7))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = null,
            tint = palette.ink2,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "已发 $count 张图片",
            fontSize = 12.sp,
            color = palette.ink2
        )
    }
}

@Composable
private fun LocalImageThumb(
    filePath: String,
    fallbackBitmap: Bitmap?,
    single: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    var bmp by remember(filePath) { mutableStateOf(fallbackBitmap) }
    var failed by remember(filePath) { mutableStateOf(false) }

    LaunchedEffect(filePath) {
        val loaded = ChatImageStore.loadBitmap(filePath, maxDim = 420)
        if (loaded != null) {
            bmp = loaded
            failed = false
        } else if (bmp == null) {
            failed = true
        }
    }

    val boxW = if (single) 168.dp else 104.dp
    val boxH = if (single) 132.dp else 104.dp
    val placeholderBg = if (palette.isDark) Color(0xFF1A1E28) else Color(0xFFEEF2F7)

    Box(
        modifier = Modifier
            .size(width = boxW, height = boxH)
            .clip(RoundedCornerShape(14.dp))
            .background(placeholderBg)
            .border(0.5.dp, palette.border, RoundedCornerShape(14.dp))
            .clickable(enabled = bmp != null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        val cur = bmp
        when {
            cur != null && !cur.isRecycled -> {
                Image(
                    bitmap = cur.asImageBitmap(),
                    contentDescription = "历史图片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            failed -> {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = "图片已清理",
                    tint = palette.ink3,
                    modifier = Modifier.size(22.dp)
                )
            }
            else -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 1.8.dp,
                    color = palette.accent
                )
            }
        }
    }
}

@Composable
private fun HubAttachmentThumb(
    att: HubAttachmentDto,
    single: Boolean,
    resolvePath: suspend (HubAttachmentDto) -> String?,
    onOpenPath: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    var localPath by remember(att.fileName, att.localPath) { mutableStateOf(att.localPath.takeIf { it.isNotBlank() }) }
    var bmp by remember(att.fileName, att.localPath) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(att.fileName, att.localPath) { mutableStateOf(false) }

    LaunchedEffect(att.fileName, att.localPath) {
        val resolved = resolvePath(att)
        if (resolved != null) {
            localPath = resolved
            val loaded = ChatImageStore.loadBitmap(resolved, maxDim = 420)
            if (loaded != null) {
                bmp = loaded
                failed = false
            } else {
                failed = true
            }
        } else {
            failed = true
        }
    }

    val boxW = if (single) 168.dp else 104.dp
    val boxH = if (single) 132.dp else 104.dp
    val placeholderBg = if (palette.isDark) Color(0xFF1A1E28) else Color(0xFFEEF2F7)

    Box(
        modifier = Modifier
            .size(width = boxW, height = boxH)
            .clip(RoundedCornerShape(14.dp))
            .background(placeholderBg)
            .border(0.5.dp, palette.border, RoundedCornerShape(14.dp))
            .clickable(enabled = !localPath.isNullOrBlank() && bmp != null) {
                localPath?.let(onOpenPath)
            },
        contentAlignment = Alignment.Center
    ) {
        val cur = bmp
        when {
            cur != null && !cur.isRecycled -> {
                Image(
                    bitmap = cur.asImageBitmap(),
                    contentDescription = "历史图片",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            failed -> {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = "图片不可用",
                    tint = palette.ink3,
                    modifier = Modifier.size(22.dp)
                )
            }
            else -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 1.8.dp,
                    color = palette.accent
                )
            }
        }
    }
}

/**
 * Full-screen pinch-to-zoom lightbox viewer for inspecting historical images cleanly.
 */
@Composable
fun ChatImageLightboxDialog(
    filePath: String?,
    fallbackBitmap: Bitmap? = null,
    onDismiss: () -> Unit
) {
    if (filePath.isNullOrBlank() && fallbackBitmap == null) return

    var fullBmp by remember(filePath, fallbackBitmap) { mutableStateOf(fallbackBitmap) }
    var scale by remember(filePath, fallbackBitmap) { mutableFloatStateOf(1f) }
    var offset by remember(filePath, fallbackBitmap) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(filePath) {
        if (!filePath.isNullOrBlank()) {
            ChatImageStore.loadBitmap(filePath, maxDim = 1920)?.let { fullBmp = it }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (scale <= 1.05f) onDismiss() },
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.4f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1.02f) offset + pan else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val cur = fullBmp
            if (cur != null && !cur.isRecycled) {
                Image(
                    bitmap = cur.asImageBitmap(),
                    contentDescription = "大图预览",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } else {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.2.dp)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
