package com.personal10k.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.R
import com.personal10k.app.data.ai.HubHealthDto
import com.personal10k.app.data.ai.HubMemorySnapshotDto
import com.personal10k.app.data.ai.HubMessageDto
import com.personal10k.app.data.ai.HubNotificationHelper
import com.personal10k.app.ui.components.MarkdownText
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.LocalP10kPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hubTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BigJingjingChatScreen(
    messages: List<HubMessageDto>,
    streamingText: String,
    statusNote: String?,
    isSending: Boolean,
    isLoading: Boolean,
    health: HubHealthDto?,
    memorySnapshot: HubMemorySnapshotDto?,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onNewTopic: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMemory: () -> Unit,
    onSendTestPush: () -> Unit,
    onSwitchToLittle: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showHubSheet by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            HubNotificationHelper.ensureChannels(context)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !HubNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val safeSendTestPush: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !HubNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onSendTestPush()
    }

    val chatBg = if (palette.isDark) Color(0xFF0A0C12) else Color(0xFFF6F8FC)
    val hairline = palette.border.copy(alpha = if (palette.isDark) 0.55f else 0.72f)
    val userBubbleBg = if (palette.isDark) Color(0xFF1A2945) else Color(0xFFE7F0FF)
    val cardBg = if (palette.isDark) Color(0xFF141824) else Color.White
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val floatBtnBg = if (palette.isDark) Color(0xFF1B2030).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val floatBtnShadow = if (palette.isDark) 0.dp else 5.dp

    LaunchedEffect(messages.size, streamingText.length) {
        val total = messages.size + if (isSending || streamingText.isNotBlank()) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    if (showHubSheet) {
        LaunchedEffect(Unit) { onLoadMemory() }
        BigJingjingStatusSheet(
            health = health,
            memorySnapshot = memorySnapshot,
            onRefresh = onRefresh,
            onSendTestPush = safeSendTestPush,
            onSwitchToLittle = {
                showHubSheet = false
                onSwitchToLittle()
            },
            onDismiss = { showHubSheet = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chatBg)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !isSending) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = statusBarTopDp + 86.dp,
                            bottom = 32.dp
                        ),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avatar_big_jingjing),
                        contentDescription = "大鲸鲸",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(108.dp)
                            .clip(CircleShape)
                            .border(2.dp, palette.accent.copy(alpha = 0.35f), CircleShape)
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showHubSheet = true },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSwitchToLittle()
                                }
                            )
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "你好，我是大鲸鲸",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(22.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HubStarterButton("汇总最近各端同步的进展") { onSend("请汇总最近各端同步给你的进展和未完成事项") }
                        HubStarterButton("检查云端记忆与 Wiki") { onSend("请简述你当前记住的关键事项和最新 Wiki 摘要") }
                        HubStarterButton("测试一条手机主动推送") { safeSendTestPush() }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = statusBarTopDp + 86.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        HubMessageItem(
                            msg = msg,
                            userBubbleBg = userBubbleBg,
                            cardBg = cardBg,
                            hairline = hairline,
                            onCopy = { clipboard.setText(AnnotatedString(msg.text)) }
                        )
                    }
                    if (isSending || streamingText.isNotBlank()) {
                        item(key = "hub_streaming_row") {
                            HubStreamingCard(
                                text = streamingText,
                                statusNote = statusNote,
                                cardBg = cardBg,
                                hairline = hairline
                            )
                        }
                    }
                }
            }

            // Soft borderless top fade scrim (matches Little Jingjing floating rhythm)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTopDp + 94.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to chatBg,
                                0.56f to chatBg.copy(alpha = 0.88f),
                                0.82f to chatBg.copy(alpha = 0.36f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )

            // Borderless Floating Header: Back | Enlarged Big Jingjing Avatar (tap=status, long-press=switch) | New Topic
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                        .shadow(floatBtnShadow, CircleShape, spotColor = Color.Black.copy(alpha = 0.14f))
                        .clip(CircleShape)
                        .background(floatBtnBg)
                        .then(if (palette.isDark) Modifier.border(0.5.dp, hairline, CircleShape) else Modifier)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(66.dp)
                        .shadow(if (palette.isDark) 0.dp else 6.dp, CircleShape, spotColor = palette.accent.copy(alpha = 0.25f))
                        .clip(CircleShape)
                        .border(
                            width = if (isSending) 2.5.dp else 1.5.dp,
                            color = if (isSending) palette.accent else palette.accent.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showHubSheet = true },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSwitchToLittle()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avatar_big_jingjing),
                        contentDescription = "大鲸鲸",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp)
                        .shadow(floatBtnShadow, CircleShape, spotColor = Color.Black.copy(alpha = 0.14f))
                        .clip(CircleShape)
                        .background(floatBtnBg)
                        .then(if (palette.isDark) Modifier.border(0.5.dp, hairline, CircleShape) else Modifier)
                        .clickable(enabled = !isSending && !isLoading) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNewTopic()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "新话题",
                            tint = palette.ink2,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Bottom Capsule Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(chatBg)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(cardBg)
                    .border(0.75.dp, hairline, RoundedCornerShape(24.dp))
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp)
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "问大鲸鲸…",
                            color = palette.ink3,
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(
                            color = palette.ink,
                            fontSize = 15.sp,
                            lineHeight = 21.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                val canSend = inputText.isNotBlank() && !isSending
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isSending -> palette.ink
                                canSend -> palette.accent
                                else -> palette.well
                            }
                        )
                        .clickable(enabled = isSending || canSend) {
                            if (isSending) {
                                onStop()
                            } else {
                                val text = inputText.trim()
                                inputText = ""
                                onSend(text)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSending) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                        contentDescription = if (isSending) "停止" else "发送",
                        tint = if (isSending || canSend) Color.White else palette.ink3,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HubStarterButton(text: String, onClick: () -> Unit) {
    val palette = LocalP10kPalette.current
    val fill = if (palette.isDark) Color(0xFF161B29) else Color.White
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .border(0.5.dp, palette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ink
        )
    }
}

@Composable
private fun HubMessageItem(
    msg: HubMessageDto,
    userBubbleBg: Color,
    cardBg: Color,
    hairline: Color,
    onCopy: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val timeLabel = remember(msg.createdAt) {
        if (msg.createdAt <= 0L) ""
        else Instant.ofEpochMilli(msg.createdAt).atZone(ZoneId.systemDefault()).format(hubTimeFmt)
    }

    when {
        msg.kind == "context_ingest" -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(0.6.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = msg.sourceLabel.ifBlank { "跨端同步" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (timeLabel.isNotEmpty()) {
                        Text(timeLabel, fontSize = 11.sp, color = palette.ink3)
                    }
                }
                if (msg.title.isNotBlank()) {
                    Text(
                        text = msg.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
                MarkdownText(markdown = msg.text, textColor = palette.ink)
            }
        }

        msg.kind == "proactive" -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(0.6.dp, palette.teal.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.teal)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg.title.ifBlank { msg.sourceLabel.ifBlank { "主动提醒" } },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (timeLabel.isNotEmpty()) {
                            Text(timeLabel, fontSize = 11.sp, color = palette.ink3)
                        }
                    }
                    MarkdownText(markdown = msg.text, textColor = palette.ink)
                }
            }
        }

        msg.role == "user" -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 290.dp)
                        .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                        .background(userBubbleBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = msg.text,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = palette.ink
                    )
                }
            }
        }

        else -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avatar_big_jingjing),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(22.dp).clip(CircleShape)
                    )
                    Text("大鲸鲸", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.ink2)
                    if (timeLabel.isNotEmpty()) {
                        Text(timeLabel, fontSize = 11.sp, color = palette.ink3)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBg)
                        .border(0.5.dp, hairline, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarkdownText(markdown = msg.text, textColor = palette.ink)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onCopy)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", tint = palette.ink3, modifier = Modifier.size(13.dp))
                            Text("复制", fontSize = 11.sp, color = palette.ink3)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubStreamingCard(
    text: String,
    statusNote: String?,
    cardBg: Color,
    hairline: Color
) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.avatar_big_jingjing),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(22.dp).clip(CircleShape)
            )
            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.8.dp, color = palette.accent)
            Text(
                text = statusNote?.ifBlank { null } ?: "大鲸鲸正在处理…",
                fontSize = 12.sp,
                color = palette.accent
            )
        }
        if (text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardBg)
                    .border(0.5.dp, hairline, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                MarkdownText(markdown = text, textColor = palette.ink)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BigJingjingStatusSheet(
    health: HubHealthDto?,
    memorySnapshot: HubMemorySnapshotDto?,
    onRefresh: () -> Unit,
    onSendTestPush: () -> Unit,
    onSwitchToLittle: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalP10kPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avatar_big_jingjing),
                    contentDescription = "大鲸鲸",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp).clip(CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("大鲸鲸", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    val statusLine = when {
                        health == null -> "未连接云端"
                        health.ok && health.agyInstalled -> "云端在线 · 跨端记录 ${health.contextReportCount} 条"
                        else -> "云端服务异常"
                    }
                    Text(statusLine, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("刷新")
                }
                OutlinedButton(
                    onClick = onSendTestPush,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("测试推送")
                }
            }

            if (memorySnapshot != null && (memorySnapshot.sections.isNotEmpty() || memorySnapshot.wikiPages.isNotEmpty())) {
                AppleCard(cornerRadius = 16.dp, padding = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("云端记忆", style = MaterialTheme.typography.titleSmall, color = palette.ink)
                        memorySnapshot.sections.entries.take(5).forEach { (sec, items) ->
                            Text(
                                text = "$sec · ${items.take(2).joinToString("；")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.ink2,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (memorySnapshot.wikiPages.isNotEmpty()) {
                            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                            Text(
                                text = "Wiki 页面 (${memorySnapshot.wikiPages.size})：" +
                                    memorySnapshot.wikiPages.take(4).joinToString("、") { it.title },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.ink2
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSwitchToLittle,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("切换回鲸鲸", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
