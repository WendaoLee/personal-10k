package com.personal10k.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.personal10k.app.R
import com.personal10k.app.data.ai.AttachedDocument
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.ai.HubAttachmentDto
import com.personal10k.app.data.ai.HubConnectionState
import com.personal10k.app.data.ai.HubMessageDto
import com.personal10k.app.data.ai.HubNotificationHelper
import com.personal10k.app.data.ai.HubQueuedItemDto
import com.personal10k.app.data.ai.HubStepDto
import com.personal10k.app.data.ai.HubVisualCardDto
import com.personal10k.app.ui.components.BigJingjingPetAvatar
import com.personal10k.app.ui.components.ChatImageLightboxDialog
import com.personal10k.app.ui.components.HubAttachmentImageStrip
import com.personal10k.app.ui.components.JingjingState
import com.personal10k.app.ui.components.LegacyImageBadge
import com.personal10k.app.ui.components.MarkdownText
import com.personal10k.app.ui.theme.LocalP10kPalette
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hubTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
private val legacyImageTagRegex = Regex("^\\[附带\\s*(\\d+)\\s*张图片]\\s*")

private sealed class HubTimelineEntry(val key: String) {
    class Single(val msg: HubMessageDto) : HubTimelineEntry("msg_${msg.id}")
    class ActivityCluster(val items: List<HubMessageDto>) : HubTimelineEntry("cluster_${items.first().id}")
}

private fun isBackgroundActivityMsg(msg: HubMessageDto): Boolean {
    return msg.kind == "peer_dialogue" || msg.kind == "context_ingest" || msg.sourceLabel.contains("↔")
}

private fun buildHubTimelineEntries(messages: List<HubMessageDto>): List<HubTimelineEntry> {
    if (messages.isEmpty()) return emptyList()
    val out = ArrayList<HubTimelineEntry>(messages.size)
    var i = 0
    while (i < messages.size) {
        val m = messages[i]
        if (isBackgroundActivityMsg(m)) {
            val group = mutableListOf(m)
            var j = i + 1
            while (j < messages.size && isBackgroundActivityMsg(messages[j])) {
                group.add(messages[j])
                j++
            }
            out.add(HubTimelineEntry.ActivityCluster(group))
            i = j
        } else {
            out.add(HubTimelineEntry.Single(m))
            i++
        }
    }
    return out
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BigJingjingChatScreen(
    messages: List<HubMessageDto>,
    streamingText: String,
    statusNote: String?,
    liveSteps: List<HubStepDto> = emptyList(),
    turnStartMs: Long = 0L,
    pendingImages: List<EncodedImage>,
    pendingDocs: List<AttachedDocument>,
    isOcringDoc: Boolean,
    isSending: Boolean,
    isLoading: Boolean,
    connectionState: HubConnectionState = HubConnectionState.ONLINE,
    connectionError: String? = null,
    unreadProactiveCount: Int = 0,
    hasMoreHistory: Boolean = false,
    isLoadingOlder: Boolean = false,
    scrollTargetId: Pair<Long, Long>? = null,
    queuedItems: List<HubQueuedItemDto> = emptyList(),
    isRecordingVoice: Boolean,
    isTranscribingVoice: Boolean,
    onAttachUris: (List<Uri>) -> Unit,
    onRemovePendingImage: (String) -> Unit,
    onAttachDocument: (Uri) -> Unit,
    onRemovePendingDoc: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoiceAndSend: () -> Unit,
    onCancelVoice: () -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onCancelQueued: (String) -> Unit = {},
    onInterruptQueued: (String) -> Unit = {},
    onRetryFailed: (Long) -> Unit = {},
    onDismissFailed: (Long) -> Unit = {},
    onRetryError: (Long) -> Unit = {},
    onDismissError: (Long) -> Unit = {},
    onReconnectNow: () -> Unit = {},
    onLoadOlder: () -> Unit = {},
    onClearScrollTarget: () -> Unit = {},
    onOpenProactiveInbox: () -> Unit = {},
    onMarkProactiveRead: (Long) -> Unit = {},
    onResolveAttachment: suspend (HubAttachmentDto) -> String? = { null },
    onNewTopic: () -> Unit,
    onSendTestPush: () -> Unit,
    onOpenUrl: (String) -> Unit = {},
    onOpenHubPage: () -> Unit,
    onSwitchToLittle: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var isVoiceMode by remember { mutableStateOf(false) }
    var isCancellingVoice by remember { mutableStateOf(false) }
    var voiceElapsedSec by remember { mutableIntStateOf(0) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var inspectedCluster by remember { mutableStateOf<List<HubMessageDto>?>(null) }
    var highlightedClusterMsgId by remember { mutableStateOf<Long?>(null) }
    var lightboxPath by remember { mutableStateOf<String?>(null) }

    ChatImageLightboxDialog(
        filePath = lightboxPath,
        onDismiss = { lightboxPath = null }
    )

    inspectedCluster?.let { clusterItems ->
        ModalBottomSheet(
            onDismissRequest = {
                inspectedCluster = null
                highlightedClusterMsgId = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            HubActivityClusterSheet(
                items = clusterItems,
                highlightedMsgId = highlightedClusterMsgId,
                onOpenUrl = onOpenUrl
            )
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) HubNotificationHelper.ensureChannels(context)
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) isVoiceMode = true
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) onAttachUris(uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val u = pendingCameraUri
        if (ok && u != null) onAttachUris(listOf(u))
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAttachDocument(uri)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !HubNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            voiceElapsedSec = 0
            while (true) {
                delay(1000L)
                voiceElapsedSec += 1
            }
        } else {
            voiceElapsedSec = 0
            isCancellingVoice = false
        }
    }

    fun toggleVoiceMode() {
        if (isVoiceMode) {
            isVoiceMode = false
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                isVoiceMode = true
            } else {
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "hub_camera").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val safeSendTestPush: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !HubNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onSendTestPush()
    }

    val latestIsSending by rememberUpdatedState(isSending)
    val latestIsTranscribing by rememberUpdatedState(isTranscribingVoice)
    val latestOnStartVoice by rememberUpdatedState(onStartVoice)
    val latestOnStopVoiceAndSend by rememberUpdatedState(onStopVoiceAndSend)
    val latestOnCancelVoice by rememberUpdatedState(onCancelVoice)
    val cancelThresholdPx = with(density) { 64.dp.toPx() }

    // Pure clean flagship chat canvas (identical clarity to Little Jingjing; zero cluttered grey-on-white card stack)
    val chatBg = if (palette.isDark) Color(0xFF0C0C0E) else Color.White
    val softFill = if (palette.isDark) Color(0xFF19191D) else Color(0xFFF3F4F6)
    val hairline = if (palette.isDark) Color(0xFF26262C) else Color(0xFFECEEF2)
    val userBubbleBg = if (palette.isDark) Color(0xFF1A2B44) else Color(0xFFEBF3FF)
    val cardBg = if (palette.isDark) Color(0xFF151821) else Color(0xFFF6F8FB)
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val floatBtnBg = if (palette.isDark) Color(0xFF1B2030).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)
    val floatBtnShadow = if (palette.isDark) 0.dp else 5.dp

    val timelineEntries = remember(messages) { buildHubTimelineEntries(messages) }
    var didInitialScroll by remember { mutableStateOf(false) }
    var highlightedMsgId by remember { mutableStateOf<Long?>(null) }
    var pendingAnchorKey by remember { mutableStateOf<String?>(null) }
    var pendingAnchorOffset by remember { mutableIntStateOf(0) }
    var prevOldestMsgId by remember { mutableStateOf(0L) }
    val isNearBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            if (total == 0) true
            else {
                val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible >= total - 2
            }
        }
    }
    val topHeaderOffset = if (hasMoreHistory) 1 else 0
    val totalListCount = topHeaderOffset + timelineEntries.size + if (isSending) 1 else 0

    // Preserve exact viewport anchor when older history pages are prepended at the top
    val curOldestMsgId = messages.firstOrNull { it.id > 0L }?.id ?: 0L
    LaunchedEffect(curOldestMsgId, timelineEntries.size) {
        val anchorKey = pendingAnchorKey
        if (anchorKey != null && curOldestMsgId > 0L && prevOldestMsgId > 0L && curOldestMsgId < prevOldestMsgId) {
            val idx = timelineEntries.indexOfFirst { it.key == anchorKey }
            if (idx >= 0) {
                listState.scrollToItem(topHeaderOffset + idx, pendingAnchorOffset)
            }
            pendingAnchorKey = null
        }
        if (curOldestMsgId > 0L) prevOldestMsgId = curOldestMsgId
    }

    LaunchedEffect(totalListCount) {
        if (totalListCount > 0 && !didInitialScroll && scrollTargetId == null) {
            listState.scrollToItem(totalListCount - 1, 100_000)
            didInitialScroll = true
        }
    }

    val latestRealId = messages.lastOrNull()?.id ?: 0L
    LaunchedEffect(latestRealId, streamingText.length, liveSteps.size, isSending) {
        if (totalListCount > 0 && didInitialScroll && pendingAnchorKey == null && isNearBottom && scrollTargetId == null) {
            listState.scrollToItem(totalListCount - 1, 100_000)
        }
    }

    LaunchedEffect(scrollTargetId, timelineEntries.size) {
        val target = scrollTargetId ?: return@LaunchedEffect
        val idx = timelineEntries.indexOfFirst { entry ->
            when (entry) {
                is HubTimelineEntry.Single -> entry.msg.id == target.first
                is HubTimelineEntry.ActivityCluster -> entry.items.any { it.id == target.first }
            }
        }
        if (idx >= 0) {
            didInitialScroll = true
            listState.animateScrollToItem(topHeaderOffset + idx)
            val matchedEntry = timelineEntries[idx]
            highlightedMsgId = target.first
            if (matchedEntry is HubTimelineEntry.ActivityCluster) {
                highlightedClusterMsgId = target.first
                inspectedCluster = matchedEntry.items
            }
            onClearScrollTarget()
            delay(1800L)
            if (highlightedMsgId == target.first) highlightedMsgId = null
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HubAttachRow(Icons.Rounded.PhotoLibrary, "从相册选择图片", cardBg) {
                    showAttachSheet = false
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                HubAttachRow(Icons.Rounded.PhotoCamera, "拍摄照片", cardBg) {
                    showAttachSheet = false
                    launchCamera()
                }
                HubAttachRow(Icons.Rounded.Description, "选择 PDF / Word 文档", cardBg) {
                    showAttachSheet = false
                    docPicker.launch(
                        arrayOf(
                            "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        )
                    )
                }
            }
        }
    }

    val bigJingjingState = when {
        isOcringDoc || isTranscribingVoice -> JingjingState.WORKING
        isSending && liveSteps.any { it.status == "running" } -> JingjingState.WORKING
        isSending && !statusNote.isNullOrBlank() && (
            statusNote.contains("查") || statusNote.contains("翻") || statusNote.contains("记") ||
                statusNote.contains("看") || statusNote.contains("联系") || statusNote.contains("找") ||
                statusNote.contains("处理") || statusNote.contains("调用")
            ) -> JingjingState.WORKING
        isSending -> JingjingState.THINKING
        isRecordingVoice -> JingjingState.NEED_INPUT
        else -> JingjingState.IDLE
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
                    BigJingjingPetAvatar(
                        state = bigJingjingState,
                        size = 124.dp,
                        interactive = true,
                        framed = true,
                        showActiveRing = isSending,
                        onTap = onOpenHubPage,
                        onLongClick = onSwitchToLittle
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
                        HubStarterButton("看看你的自我认知成长录") { onOpenHubPage() }
                        HubStarterButton("测试一条手机主动推送") { safeSendTestPush() }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = statusBarTopDp + 86.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (hasMoreHistory) {
                        item(key = "hub_load_older") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(softFill)
                                        .clickable(enabled = !isLoadingOlder) {
                                            val firstVisibleEntryIdx = (listState.firstVisibleItemIndex - topHeaderOffset).coerceAtLeast(0)
                                            pendingAnchorKey = timelineEntries.getOrNull(firstVisibleEntryIdx)?.key
                                            pendingAnchorOffset = listState.firstVisibleItemScrollOffset
                                            onLoadOlder()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isLoadingOlder) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 1.6.dp,
                                            color = palette.accent
                                        )
                                    }
                                    Text(
                                        text = if (isLoadingOlder) "加载中…" else "加载更早记录",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.ink2
                                    )
                                }
                            }
                        }
                    }
                    items(timelineEntries, key = { it.key }) { entry ->
                        when (entry) {
                            is HubTimelineEntry.ActivityCluster -> {
                                HubActivityClusterRow(
                                    items = entry.items,
                                    softFill = softFill,
                                    isHighlighted = entry.items.any { it.id == highlightedMsgId },
                                    onClick = { inspectedCluster = entry.items }
                                )
                            }
                            is HubTimelineEntry.Single -> {
                                val msg = entry.msg
                                HubMessageItem(
                                    msg = msg,
                                    userBubbleBg = userBubbleBg,
                                    cardBg = cardBg,
                                    softFill = softFill,
                                    hairline = hairline,
                                    isSending = isSending,
                                    isHighlighted = highlightedMsgId == msg.id,
                                    onCopy = { clipboard.setText(AnnotatedString(msg.text)) },
                                    onRetryFailed = onRetryFailed,
                                    onDismissFailed = onDismissFailed,
                                    onRetryError = onRetryError,
                                    onDismissError = onDismissError,
                                    onMarkProactiveRead = onMarkProactiveRead,
                                    onResolveAttachment = onResolveAttachment,
                                    onOpenImagePath = { lightboxPath = it },
                                    onOpenUrl = onOpenUrl
                                )
                            }
                        }
                    }
                    if (isSending) {
                        item(key = "hub_streaming_row") {
                            HubStreamingCard(
                                text = streamingText,
                                statusNote = statusNote,
                                liveSteps = liveSteps,
                                turnStartMs = turnStartMs,
                                softFill = softFill,
                                hairline = hairline,
                                onOpenUrl = onOpenUrl
                            )
                        }
                    }
                }
            }

            // Soft Muse top mist scrim so scrolling text melts cleanly behind circular medallion
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTopDp + 102.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to chatBg,
                                0.64f to chatBg.copy(alpha = 0.93f),
                                0.86f to chatBg.copy(alpha = 0.44f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )

            // Borderless Floating Header: Back | Enlarged Big Jingjing Avatar (tap=full-screen hub, long-press=switch) | New Topic
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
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

                    BigJingjingPetAvatar(
                        state = bigJingjingState,
                        size = 74.dp,
                        interactive = true,
                        framed = true,
                        showActiveRing = isSending,
                        onTap = onOpenHubPage,
                        onLongClick = onSwitchToLittle,
                        modifier = Modifier.align(Alignment.Center)
                    )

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

                // Self-evident status pill: clickable Retry whenever offline, reconnecting, or connection error;
                // otherwise compact unread proactive inbox shortcut when unread pushes exist
                val showConnIssue = connectionState != HubConnectionState.ONLINE || !connectionError.isNullOrBlank()
                AnimatedVisibility(
                    visible = showConnIssue || unreadProactiveCount > 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180))
                ) {
                    if (showConnIssue) {
                        val isOffline = connectionState == HubConnectionState.OFFLINE
                        val pillColor = if (isOffline || !connectionError.isNullOrBlank()) Color(0xFFEA580C) else palette.accent
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cardBg.copy(alpha = 0.96f))
                                .border(0.6.dp, pillColor.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
                                .clickable { onReconnectNow() }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (connectionState == HubConnectionState.RECONNECTING && connectionError.isNullOrBlank()) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(10.dp),
                                    strokeWidth = 1.4.dp,
                                    color = pillColor
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(pillColor)
                                )
                            }
                            Text(
                                text = when {
                                    isOffline -> "连接已断开"
                                    !connectionError.isNullOrBlank() -> "连接失败"
                                    else -> "重连云端…"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = pillColor
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(pillColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "重试",
                                    tint = pillColor,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "重试",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pillColor
                                )
                            }
                        }
                    } else if (unreadProactiveCount > 0) {
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cardBg.copy(alpha = 0.96f))
                                .border(0.6.dp, palette.teal.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
                                .clickable { onOpenProactiveInbox() }
                                .padding(horizontal = 11.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.teal)
                            )
                            Text(
                                text = "$unreadProactiveCount 条未读推送",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.teal
                            )
                        }
                    }
                }
            }

            // Reuse exact Little Jingjing floating voice waveform HUD
            androidx.compose.animation.AnimatedVisibility(
                visible = isRecordingVoice || isTranscribingVoice,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                VoiceOverlayHud(
                    isTranscribing = isTranscribingVoice,
                    isCancelling = isCancellingVoice,
                    elapsedSec = voiceElapsedSec
                )
            }
        }

        // Bottom Dock: Pending Attachments + Seamless Voice/Image/Text Capsule
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(chatBg)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Antigravity-style compact queued interjection bar (visible ONLY when queued items exist)
            if (queuedItems.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .border(0.6.dp, palette.accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    queuedItems.forEach { q ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                            Text(
                                text = q.text.replace("\n", " "),
                                fontSize = 12.5.sp,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!q.id.startsWith("local_")) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.accentSoft)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onInterruptQueued(q.id)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isSending) "立刻" else "发送",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "撤回插队",
                                tint = palette.ink3,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onCancelQueued(q.id) }
                            )
                        }
                    }
                }
            }

            if (pendingImages.isNotEmpty() || pendingDocs.isNotEmpty() || isOcringDoc) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pendingImages.forEach { img ->
                        Box(modifier = Modifier.size(56.dp)) {
                            Image(
                                bitmap = img.preview.asImageBitmap(),
                                contentDescription = "待发送图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(0.5.dp, hairline, RoundedCornerShape(10.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable { onRemovePendingImage(img.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除", tint = Color.White, modifier = Modifier.size(11.dp))
                            }
                        }
                    }

                    pendingDocs.forEach { doc ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(softFill)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                            Text(
                                text = doc.fileName,
                                fontSize = 12.sp,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp)
                            )
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "移除文档",
                                tint = palette.ink3,
                                modifier = Modifier.size(14.dp).clickable { onRemovePendingDoc(doc.id) }
                            )
                        }
                    }

                    if (isOcringDoc) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(softFill)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = palette.accent)
                            Text("解析文档中…", fontSize = 12.sp, color = palette.ink2)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(cardBg)
                    .border(0.75.dp, hairline, RoundedCornerShape(24.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isRecordingVoice) { showAttachSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "添加图片或文档",
                        tint = palette.ink2,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isRecordingVoice && !isTranscribingVoice) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            toggleVoiceMode()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVoiceMode) Icons.Rounded.Keyboard else Icons.Rounded.MicNone,
                        contentDescription = if (isVoiceMode) "切换键盘" else "切换语音",
                        tint = if (isVoiceMode) palette.accent else palette.ink2,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isVoiceMode) {
                    val holdBg = when {
                        isCancellingVoice -> palette.negative.copy(alpha = 0.14f)
                        isRecordingVoice -> palette.accentSoft
                        else -> softFill
                    }
                    val holdText = when {
                        isTranscribingVoice -> "正在识别语音…"
                        isCancellingVoice -> "松开取消"
                        isRecordingVoice -> "松开发送 · 上滑取消"
                        else -> "按住 说话"
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(holdBg)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (latestIsTranscribing) return@awaitEachGesture
                                    val startY = down.position.y
                                    var cancelled = false
                                    isCancellingVoice = false
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestOnStartVoice()

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (change == null || !change.pressed) {
                                            if (cancelled) latestOnCancelVoice()
                                            else latestOnStopVoiceAndSend()
                                            isCancellingVoice = false
                                            break
                                        }
                                        val nowCancelled = (startY - change.position.y) > cancelThresholdPx
                                        if (nowCancelled != cancelled) {
                                            cancelled = nowCancelled
                                            isCancellingVoice = nowCancelled
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = holdText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCancellingVoice) palette.negative else palette.ink
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = if (isSending) "插队补充给大鲸鲸…" else "问大鲸鲸…",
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
                }

                val hasContent = inputText.isNotBlank() || pendingImages.isNotEmpty() || pendingDocs.isNotEmpty()
                val canSend = hasContent && !isOcringDoc && !isTranscribingVoice
                if (isSending) {
                    Box(
                        modifier = Modifier
                            .size(if (canSend) 32.dp else 36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) softFill else palette.ink)
                            .clickable { onStop() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "停止",
                            tint = if (canSend) palette.ink2 else Color.White,
                            modifier = Modifier.size(if (canSend) 16.dp else 18.dp)
                        )
                    }
                }
                if ((!isVoiceMode || hasContent) && (!isSending || canSend)) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) palette.accent else palette.well)
                            .clickable(enabled = canSend) {
                                val text = inputText.trim()
                                inputText = ""
                                onSend(text)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = if (isSending) "插队发送" else "发送",
                            tint = if (canSend) Color.White else palette.ink3,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HubAttachRow(icon: ImageVector, label: String, bg: Color, onClick: () -> Unit) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(21.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.ink)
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
    softFill: Color,
    hairline: Color,
    isSending: Boolean = false,
    isHighlighted: Boolean = false,
    onCopy: () -> Unit,
    onRetryFailed: (Long) -> Unit = {},
    onDismissFailed: (Long) -> Unit = {},
    onRetryError: (Long) -> Unit = {},
    onDismissError: (Long) -> Unit = {},
    onMarkProactiveRead: (Long) -> Unit = {},
    onResolveAttachment: suspend (HubAttachmentDto) -> String? = { null },
    onOpenImagePath: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val timeLabel = remember(msg.createdAt) {
        if (msg.createdAt <= 0L) ""
        else Instant.ofEpochMilli(msg.createdAt).atZone(ZoneId.systemDefault()).format(hubTimeFmt)
    }

    val isVisualCardBlock = msg.kind == "visual_card" && msg.visuals.isNotEmpty()

    when {
        isVisualCardBlock -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                msg.visuals.forEach { card ->
                    HubVisualCardBlock(
                        card = card,
                        cardBg = cardBg,
                        hairline = hairline,
                        timeLabel = timeLabel,
                        standalone = true,
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }

        msg.kind == "error_local" -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BigJingjingPetAvatar(
                        state = JingjingState.BLOCKED,
                        size = 28.dp,
                        interactive = false,
                        allowSleep = false,
                        framed = true
                    )
                    Text("大鲸鲸", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.negative)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.negative.copy(alpha = 0.08f))
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = msg.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = palette.negative
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.negative.copy(alpha = if (isSending) 0.08f else 0.15f))
                                .clickable(enabled = !isSending) { onRetryError(msg.id) }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "重试",
                                tint = palette.negative.copy(alpha = if (isSending) 0.5f else 1f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "重试",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.negative.copy(alpha = if (isSending) 0.5f else 1f)
                            )
                        }
                        Text(
                            text = "关闭",
                            fontSize = 12.sp,
                            color = palette.ink2,
                            modifier = Modifier
                                .clickable { onDismissError(msg.id) }
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        msg.kind == "proactive" -> {
            val isUnread = msg.readAt == null
            val highlightFill by animateColorAsState(
                targetValue = when {
                    isHighlighted -> palette.teal.copy(alpha = 0.12f)
                    isUnread -> if (palette.isDark) Color(0xFF121E24) else Color(0xFFF0FAFC)
                    else -> cardBg
                },
                animationSpec = tween(300),
                label = "proactiveBg"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(highlightFill)
                    .then(
                        if (isUnread || isHighlighted) Modifier.border(
                            0.8.dp,
                            palette.teal.copy(alpha = if (isHighlighted) 0.7f else 0.35f),
                            RoundedCornerShape(16.dp)
                        ) else Modifier
                    )
                    .clickable(enabled = isUnread) { onMarkProactiveRead(msg.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isUnread) palette.teal else palette.teal.copy(alpha = 0.45f))
                        )
                        Text(
                            text = msg.title.ifBlank { msg.sourceLabel.ifBlank { "主动提醒" } },
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (timeLabel.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(timeLabel, fontSize = 11.5.sp, color = palette.ink2)
                    }
                }
                MarkdownText(markdown = msg.text, textColor = palette.ink, onOpenUrl = onOpenUrl)
            }
        }

        msg.role == "user" -> {
            val isSendingLocal = msg.kind == "sending_local"
            val isFailedLocal = msg.kind == "failed_local"
            val legacyMatch = remember(msg.text) { legacyImageTagRegex.find(msg.text) }
            val legacyImgCount = legacyMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val cleanText = remember(msg.text, msg.attachments.size, legacyImgCount) {
                val stripped = if (legacyMatch != null) msg.text.removeRange(legacyMatch.range).trim() else msg.text.trim()
                if ((msg.attachments.isNotEmpty() || legacyImgCount > 0) && stripped == "请查看我发来的图片") "" else stripped
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (msg.attachments.isNotEmpty()) {
                    HubAttachmentImageStrip(
                        attachments = msg.attachments,
                        resolvePath = onResolveAttachment,
                        onOpenPath = onOpenImagePath
                    )
                } else if (legacyImgCount > 0) {
                    LegacyImageBadge(count = legacyImgCount)
                }
                if (cleanText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 296.dp)
                            .clip(RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp))
                            .background(
                                if (isFailedLocal) userBubbleBg.copy(alpha = 0.65f)
                                else if (isSendingLocal) userBubbleBg.copy(alpha = 0.84f)
                                else userBubbleBg
                            )
                            .then(
                                if (isFailedLocal) Modifier.border(
                                    0.8.dp,
                                    palette.negative.copy(alpha = 0.45f),
                                    RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)
                                ) else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = cleanText,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = palette.ink
                        )
                    }
                }
                if (isSendingLocal) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.4.dp,
                            color = palette.ink2
                        )
                        Text(
                            text = msg.sourceLabel.ifBlank { "发送中…" },
                            fontSize = 11.5.sp,
                            color = palette.ink2
                        )
                    }
                } else if (isFailedLocal) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.negative.copy(alpha = 0.12f))
                                .clickable { onRetryFailed(msg.id) }
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "重试",
                                tint = palette.negative,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "重试",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.negative
                            )
                        }
                        Text(
                            text = "删除",
                            fontSize = 11.5.sp,
                            color = palette.ink2,
                            modifier = Modifier
                                .clickable { onDismissFailed(msg.id) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        else -> {
            // Flat editorial layout directly on pure canvas (zero outer card clutter!)
            var traceExpanded by remember(msg.id) { mutableStateOf(false) }
            var copiedJustNow by remember(msg.id) { mutableStateOf(false) }
            LaunchedEffect(copiedJustNow) {
                if (copiedJustNow) {
                    delay(1400L)
                    copiedJustNow = false
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BigJingjingPetAvatar(
                        state = JingjingState.IDLE,
                        size = 28.dp,
                        interactive = false,
                        allowSleep = false,
                        framed = true
                    )
                    Text("大鲸鲸", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink2)
                    if (timeLabel.isNotEmpty()) {
                        Text(timeLabel, fontSize = 11.5.sp, color = palette.ink3)
                    }
                }

                if (msg.steps.isNotEmpty()) {
                    val totalSec = remember(msg.steps) {
                        val sum = msg.steps.sumOf { it.durationSec }
                        if (sum >= 0.1) String.format(Locale.US, " · %.1fs", sum) else ""
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(softFill)
                            .clickable { traceExpanded = !traceExpanded }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "已核对 ${msg.steps.size} 步$totalSec",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink2
                        )
                        Icon(
                            imageVector = if (traceExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.ink2,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (traceExpanded) {
                        HubStepTimelineBox(steps = msg.steps, hairline = hairline)
                    }
                }

                MarkdownText(markdown = msg.text, textColor = palette.ink, onOpenUrl = onOpenUrl)

                if (msg.visuals.isNotEmpty()) {
                    msg.visuals.forEach { card ->
                        HubVisualCardBlock(
                            card = card,
                            cardBg = cardBg,
                            hairline = hairline,
                            timeLabel = "",
                            standalone = false,
                            onOpenUrl = onOpenUrl
                        )
                    }
                }

                Row(
                    modifier = Modifier.padding(top = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                onCopy()
                                copiedJustNow = true
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (copiedJustNow) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "复制",
                            tint = if (copiedJustNow) palette.positive else palette.ink3,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (copiedJustNow) "已复制" else "复制",
                            fontSize = 11.5.sp,
                            color = if (copiedJustNow) palette.positive else palette.ink3
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, high-contrast single-line strip collapsing consecutive background peer dialogues
 * and cross-device sync events so the main conversation stream stays calm and readable.
 */
@Composable
private fun HubActivityClusterRow(
    items: List<HubMessageDto>,
    softFill: Color,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val latest = items.lastOrNull() ?: return
    val timeLabel = remember(latest.createdAt) {
        if (latest.createdAt <= 0L) ""
        else Instant.ofEpochMilli(latest.createdAt).atZone(ZoneId.systemDefault()).format(hubTimeFmt)
    }
    val summaryLabel = remember(items) {
        if (items.size == 1) {
            val m = items[0]
            val src = m.sourceLabel.ifBlank { if (m.kind == "context_ingest") "跨端同步" else "跨端协作" }
            if (m.title.isNotBlank() && m.title != src) "$src · ${m.title}" else src
        } else {
            val partners = items.mapNotNull { m ->
                when {
                    m.sourceLabel.contains("阿霁") -> "阿霁"
                    m.sourceLabel.contains("小鲸鲸") -> "小鲸鲸"
                    m.kind == "context_ingest" -> "跨端同步"
                    else -> null
                }
            }.distinct()
            val who = if (partners.isNotEmpty()) partners.joinToString(" / ") else "跨端协作"
            "$who · ${items.size} 条记录"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isHighlighted) palette.accentSoft else softFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Forum,
            contentDescription = null,
            tint = palette.indigo,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = summaryLabel,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (timeLabel.isNotEmpty()) {
            Text(timeLabel, fontSize = 11.5.sp, color = palette.ink2)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "查看详情",
            tint = palette.ink2,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun HubActivityClusterSheet(
    items: List<HubMessageDto>,
    highlightedMsgId: Long? = null,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val surfaceBg = if (palette.isDark) Color(0xFF161922) else Color.White
    val bigBg = if (palette.isDark) Color(0xFF1C202B) else Color(0xFFF4F6FA)
    val peerBg = if (palette.isDark) palette.indigo.copy(alpha = 0.16f) else palette.indigo.copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (items.size == 1) items[0].title.ifBlank { items[0].sourceLabel.ifBlank { "跨端记录" } } else "跨端协作记录 (${items.size} 条)",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = palette.ink
        )
        items.forEach { msg ->
            val isTarget = highlightedMsgId != null && msg.id == highlightedMsgId
            val timeLabel = remember(msg.createdAt) {
                if (msg.createdAt <= 0L) ""
                else Instant.ofEpochMilli(msg.createdAt).atZone(ZoneId.systemDefault()).format(hubTimeFmt)
            }
            val isPeer = msg.kind == "peer_dialogue" || msg.sourceLabel.contains("↔")
            val turns = remember(msg.text, isPeer) {
                if (isPeer) parsePeerDialogueTurns(msg.text) else emptyList()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isTarget) palette.accentSoft.copy(alpha = 0.42f) else surfaceBg)
                    .then(
                        if (isTarget) Modifier.border(1.3.dp, palette.accent, RoundedCornerShape(16.dp))
                        else Modifier
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg.sourceLabel.ifBlank { "跨端记录" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.indigo
                    )
                    if (timeLabel.isNotEmpty()) {
                        Text(timeLabel, fontSize = 12.sp, color = palette.ink2)
                    }
                }
                if (msg.title.isNotBlank() && msg.title != msg.sourceLabel) {
                    Text(
                        text = msg.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
                if (isPeer && turns.isNotEmpty()) {
                    turns.forEach { turn ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (turn.isBigJingjing) bigBg else peerBg)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (turn.speaker.isNotBlank()) {
                                Text(
                                    text = turn.speaker,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (turn.isBigJingjing) palette.ink2 else palette.indigo
                                )
                            }
                            MarkdownText(markdown = turn.text, textColor = palette.ink, onOpenUrl = onOpenUrl)
                        }
                    }
                } else {
                    MarkdownText(markdown = msg.text, textColor = palette.ink, onOpenUrl = onOpenUrl)
                }
            }
        }
    }
}

private data class PeerDialogueTurn(
    val speaker: String,
    val text: String,
    val isBigJingjing: Boolean
)

private fun parsePeerDialogueTurns(rawText: String): List<PeerDialogueTurn> {
    val cleaned = rawText
        .replace(Regex("\r\n"), "\n")
        .replace(Regex("(?m)^\\s*-{3,}\\s*$"), "")
        .trim()
    if (cleaned.isEmpty()) return emptyList()

    val knownSpeakerRegex = Regex("(?m)^\\*\\*((?:大鲸鲸|小鲸鲸|阿霁)(?:[问答说])?)\\*\\*[：:]\\s*")
    val fallbackQaRegex = Regex("(?m)^\\*\\*([^*\\n]{1,12}[问答])\\*\\*[：:]\\s*")
    val matches = knownSpeakerRegex.findAll(cleaned).toList()
        .ifEmpty { fallbackQaRegex.findAll(cleaned).toList() }
    if (matches.isEmpty()) {
        return listOf(PeerDialogueTurn(speaker = "", text = cleaned, isBigJingjing = false))
    }

    val out = mutableListOf<PeerDialogueTurn>()
    for (i in matches.indices) {
        val m = matches[i]
        val rawHeader = m.groupValues[1].trim()
        val bodyStart = m.range.last + 1
        val bodyEnd = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
        val body = cleaned.substring(bodyStart, bodyEnd).trim()
        if (body.isEmpty()) continue
        val speaker = when {
            rawHeader.startsWith("大鲸鲸") -> "大鲸鲸"
            rawHeader.startsWith("小鲸鲸") -> "小鲸鲸"
            rawHeader.startsWith("阿霁") -> "阿霁"
            rawHeader.length > 2 && (rawHeader.endsWith("问") || rawHeader.endsWith("答") || rawHeader.endsWith("说")) ->
                rawHeader.dropLast(1)
            else -> rawHeader
        }
        out.add(
            PeerDialogueTurn(
                speaker = speaker,
                text = body,
                isBigJingjing = speaker == "大鲸鲸"
            )
        )
    }
    return out.ifEmpty { listOf(PeerDialogueTurn(speaker = "", text = cleaned, isBigJingjing = false)) }
}

/**
 * Live generation block:
 * - Default collapsed: shows ONLY the latest active step + live elapsed timer + expand chevron.
 * - Tap to expand: reveals the complete vertical step timeline with done/running states & durations.
 */
@Composable
private fun HubStreamingCard(
    text: String,
    statusNote: String?,
    liveSteps: List<HubStepDto>,
    turnStartMs: Long,
    softFill: Color,
    hairline: Color,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    var expanded by remember { mutableStateOf(false) }
    var elapsedSec by remember(turnStartMs) { mutableStateOf(0.0) }

    LaunchedEffect(turnStartMs) {
        if (turnStartMs <= 0L) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - turnStartMs).coerceAtLeast(0L)) / 1000.0
            delay(200L)
        }
    }

    val runningStep = liveSteps.lastOrNull { it.status == "running" }
    val latestStep = runningStep ?: liveSteps.lastOrNull()
    val isWorking = runningStep != null || (
        !statusNote.isNullOrBlank() && (
            statusNote.contains("查") || statusNote.contains("翻") || statusNote.contains("记") ||
                statusNote.contains("看") || statusNote.contains("联系") || statusNote.contains("找") ||
                statusNote.contains("处理") || statusNote.contains("调用")
            )
        )

    val liveLabel = when {
        runningStep != null -> buildString {
            append(runningStep.label)
            if (runningStep.detail.isNotBlank()) {
                append(" · ")
                append(runningStep.detail)
            }
        }
        !statusNote.isNullOrBlank() && (
            statusNote.startsWith("网络") ||
                statusNote.contains("重连") ||
                statusNote.contains("接回")
            ) -> statusNote
        text.isNotBlank() -> "正在整理回复…"
        latestStep != null -> buildString {
            append(latestStep.label)
            if (latestStep.detail.isNotBlank()) {
                append(" · ")
                append(latestStep.detail)
            }
        }
        else -> statusNote?.ifBlank { null } ?: "正在思考…"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BigJingjingPetAvatar(
                state = if (isWorking) JingjingState.WORKING else JingjingState.THINKING,
                size = 28.dp,
                interactive = false,
                allowSleep = false,
                framed = true,
                showActiveRing = true
            )
            Text("大鲸鲸", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink2)
            Spacer(Modifier.weight(1f))
            if (turnStartMs > 0L) {
                Text(
                    text = String.format(Locale.US, "%.1fs", elapsedSec),
                    fontSize = 12.sp,
                    color = palette.accent,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Single-line high-contrast live status strip (tap to expand steps when available)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(softFill)
                .then(if (liveSteps.isNotEmpty()) Modifier.clickable { expanded = !expanded } else Modifier)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 1.8.dp,
                color = palette.accent
            )
            Text(
                text = liveLabel,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (liveSteps.isNotEmpty()) {
                Text(
                    text = "${liveSteps.size}步",
                    fontSize = 11.5.sp,
                    color = palette.ink2
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = palette.ink2,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (expanded && liveSteps.isNotEmpty()) {
            HubStepTimelineBox(steps = liveSteps, hairline = hairline)
        }

        if (text.isNotBlank()) {
            MarkdownText(markdown = text, textColor = palette.ink, onOpenUrl = onOpenUrl)
        }
    }
}

@Composable
private fun HubStepTimelineBox(
    steps: List<HubStepDto>,
    hairline: Color
) {
    val palette = LocalP10kPalette.current
    val boxBg = if (palette.isDark) Color(0xFF141821) else Color(0xFFF7F9FC)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(boxBg)
            .border(0.5.dp, hairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEach { step ->
            val isDone = step.status == "done"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDone) palette.positive.copy(alpha = 0.14f) else palette.accentSoft
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDone) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = palette.positive,
                            modifier = Modifier.size(10.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = step.label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isDone) FontWeight.Normal else FontWeight.Medium,
                        color = if (isDone) palette.ink2 else palette.ink
                    )
                    if (step.detail.isNotBlank()) {
                        Text(
                            text = step.detail,
                            fontSize = 11.5.sp,
                            color = palette.ink3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (step.durationSec >= 0.1) {
                    Text(
                        text = String.format(Locale.US, "%.1fs", step.durationSec),
                        fontSize = 11.sp,
                        color = palette.ink3
                    )
                }
            }
        }
    }
}

/**
 * Native structured visual card block rendered for `hub_show_card` standalone messages
 * (`metrics`, `checklist`, `timeline`, `compare`) as well as automatic action/source cards
 * (`reminder`, `self_task`, `memory`, `sources`).
 */
@Composable
private fun HubVisualCardBlock(
    card: HubVisualCardDto,
    cardBg: Color,
    hairline: Color,
    timeLabel: String,
    standalone: Boolean,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val itemFill = if (palette.isDark) Color(0xFF1F2532) else Color.White

    fun statusColor(st: String): Color = when (st.lowercase()) {
        "done", "positive" -> palette.positive
        "urgent", "negative" -> palette.negative
        "pending" -> palette.accent
        else -> palette.ink2
    }

    if (card.cardType == "sources") {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                card.items.take(6).forEach { it ->
                    val targetUrl = it.value
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.accentSoft)
                            .clickable(enabled = targetUrl.startsWith("http")) { onOpenUrl(targetUrl) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = it.label,
                            fontSize = 11.5.sp,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 160.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (standalone) 16.dp else 12.dp))
            .background(cardBg)
            .border(0.6.dp, hairline, RoundedCornerShape(if (standalone) 16.dp else 12.dp))
            .padding(if (standalone) 14.dp else 11.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (card.cardType == "reminder" || card.cardType == "self_task") {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = card.title.ifBlank { "概览" },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (timeLabel.isNotEmpty()) {
                Text(timeLabel, fontSize = 12.sp, color = palette.ink2)
            } else if (card.subtitle.isNotBlank()) {
                Text(card.subtitle, fontSize = 12.sp, color = palette.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (standalone && card.subtitle.isNotBlank()) {
            Text(card.subtitle, fontSize = 13.sp, color = palette.ink2)
        }

        when (card.cardType) {
            "metrics" -> {
                val rows = card.items.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { m ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(itemFill)
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = m.label,
                                        fontSize = 11.5.sp,
                                        color = palette.ink2,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = m.value.ifBlank { "—" },
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (m.status == "neutral") palette.ink else statusColor(m.status),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (m.note.isNotBlank()) {
                                        Text(
                                            text = m.note,
                                            fontSize = 11.sp,
                                            color = palette.ink3,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            "timeline" -> {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    card.items.forEach { item ->
                        val c = statusColor(item.status)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (item.status == "neutral") palette.accent else c)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.label,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (item.value.isNotBlank()) {
                                        Text(
                                            text = item.value,
                                            fontSize = 11.5.sp,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                if (item.note.isNotBlank()) {
                                    Text(item.note, fontSize = 12.sp, color = palette.ink2, lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                }
            }

            "compare" -> {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    card.items.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = hairline, thickness = 0.5.dp)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = item.label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ink2,
                                modifier = Modifier.widthIn(min = 72.dp, max = 104.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (item.value.isNotBlank()) {
                                    Text(
                                        text = item.value,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (item.status == "neutral") palette.ink else statusColor(item.status)
                                    )
                                }
                                if (item.note.isNotBlank()) {
                                    Text(item.note, fontSize = 12.sp, color = palette.ink2, lineHeight = 17.sp)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // checklist / reminder / self_task / memory
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    card.items.forEach { item ->
                        val isDone = item.status == "done"
                        val accentCol = statusColor(item.status)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isDone) palette.positive.copy(alpha = 0.15f)
                                        else accentCol.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = palette.positive,
                                        modifier = Modifier.size(10.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accentCol)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.label,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isDone) palette.ink2 else palette.ink,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (item.value.isNotBlank()) {
                                        Text(
                                            text = item.value,
                                            fontSize = 12.5.sp,
                                            color = accentCol,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (item.note.isNotBlank()) {
                                    Text(item.note, fontSize = 13.sp, color = palette.ink2, lineHeight = 19.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
