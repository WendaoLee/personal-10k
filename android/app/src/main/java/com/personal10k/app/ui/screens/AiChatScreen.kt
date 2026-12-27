package com.personal10k.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MapsUgc
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.personal10k.app.R
import com.personal10k.app.data.ai.AiChatMessage
import com.personal10k.app.data.ai.AiDraftEntry
import com.personal10k.app.data.ai.AttachedDocument
import com.personal10k.app.data.ai.ConversationSearchHit
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.ai.TimelineSessionBlock
import com.personal10k.app.data.ai.UserMemoryBundle
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.AiSessionFactEntity
import com.personal10k.app.data.local.AiWikiPageEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.ui.AiScrollTarget
import com.personal10k.app.ui.components.ChatImageLightboxDialog
import com.personal10k.app.ui.components.JingjingPetAvatar
import com.personal10k.app.ui.components.JingjingState
import com.personal10k.app.ui.components.LocalChatImageStrip
import com.personal10k.app.ui.components.MarkdownText
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs

private sealed class ChatTimelineItem(val key: String, val sessionId: String) {
    class SessionDivider(
        sessionId: String,
        val label: String
    ) : ChatTimelineItem("div_$sessionId", sessionId)

    class UserMsg(
        sessionId: String,
        val msg: AiChatMessage
    ) : ChatTimelineItem("u_${sessionId}_${msg.id}", sessionId)

    class AssistantMsg(
        sessionId: String,
        val msg: AiChatMessage
    ) : ChatTimelineItem("a_${sessionId}_${msg.id}", sessionId)

    class AssistantDrafts(
        sessionId: String,
        val msg: AiChatMessage
    ) : ChatTimelineItem("d_${sessionId}_${msg.id}", sessionId)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    aiConfig: AiConfig,
    activeSessionId: String,
    sessions: List<AiSessionEntity>,
    pastTimelineBlocks: List<TimelineSessionBlock>,
    scrollTarget: AiScrollTarget?,
    searchHits: List<ConversationSearchHit>,
    userMemory: UserMemoryBundle,
    memorySnapshots: List<UserMemorySnapshotEntity>,
    facts: List<AiSessionFactEntity>,
    wikiPages: List<AiWikiPageEntity>,
    distillingSessionId: String?,
    isSyncingMemory: Boolean,
    messages: List<AiChatMessage>,
    pendingImages: List<EncodedImage>,
    pendingDocs: List<AttachedDocument>,
    isOcringDoc: Boolean,
    isSending: Boolean,
    celebrateNonce: Int,
    useReasoner: Boolean,
    webSearchEnabled: Boolean,
    isRecordingVoice: Boolean,
    isTranscribingVoice: Boolean,
    speakingMessageId: String?,
    loadingTtsMessageId: String?,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    masked: Boolean,
    onToggleReasoner: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onAttachUris: (List<Uri>) -> Unit,
    onRemovePendingImage: (String) -> Unit,
    onAttachDocument: (Uri) -> Unit,
    onRemovePendingDoc: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoiceAndSend: () -> Unit,
    onCancelVoice: () -> Unit,
    onToggleSpeak: (msgId: String, text: String) -> Unit,
    onSend: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRetryError: (String) -> Unit = {},
    onUpdateDraft: (msgId: String, updated: AiDraftEntry) -> Unit,
    onDismissDraft: (msgId: String, draftId: String) -> Unit,
    onCommitDraft: (msgId: String, draft: AiDraftEntry) -> Unit,
    onCommitAllDrafts: (msgId: String) -> Unit,
    onDraftCardRendered: (msgId: String, renderedCount: Int, committedCount: Int) -> Unit = { _, _, _ -> },
    onNewChat: () -> Unit,
    onJumpToMessage: (sessionId: String, messageId: String?) -> Unit,
    onClearScrollTarget: () -> Unit,
    onDistillSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSearchHistory: (String) -> Unit,
    onAddManualMemory: (sectionKey: String, text: String) -> Unit,
    onRemoveManualMemory: (sectionKey: String, entryText: String) -> Unit,
    onRollbackMemory: (Int) -> Unit,
    onAddManualFact: (kind: String, text: String) -> Unit,
    onDeleteFact: (id: String) -> Unit,
    onSaveWikiPage: (pageKey: String, type: String, title: String, summary: String, body: String) -> Unit,
    onDeleteWikiPage: (pageKey: String) -> Unit,
    onSyncMemoryNow: () -> Unit,
    onBuildExportText: suspend () -> String,
    onOpenMemoryScreen: () -> Unit = {},
    onSwitchToBig: () -> Unit = {},
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    // Minimalist soft neutral canvas + pure white floating controls & bubbles (unified with Big Jingjing)
    val chatBg = if (palette.isDark) Color(0xFF111318) else Color(0xFFEAECF0)
    val surfacePure = if (palette.isDark) Color(0xFF20242E) else Color.White
    val aiBubbleBg = if (palette.isDark) Color(0xFF1B1E26) else Color(0xFFF6F7F9)
    val softFill = surfacePure
    val hairline = if (palette.isDark) Color(0xFF2B303D) else Color(0xFFE3E6EC)
    val userBubbleBg = if (palette.isDark) Color(0xFF1E3759) else Color(0xFFC7DFF8)
    val userBubbleInk = palette.ink

    var inputText by remember { mutableStateOf("") }
    var showAttachmentTray by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var liveReasoningOpen by remember { mutableStateOf(false) }
    var selectedMsgId by remember { mutableStateOf<String?>(null) }
    var isVoiceMode by remember { mutableStateOf(false) }
    var isCancellingVoice by remember { mutableStateOf(false) }
    var voiceElapsedSec by remember { mutableIntStateOf(0) }
    var isCelebrating by remember { mutableStateOf(false) }
    var editingDraftPair by remember { mutableStateOf<Pair<String, AiDraftEntry>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var lightboxPath by remember { mutableStateOf<String?>(null) }
    var lightboxBitmap by remember { mutableStateOf<Bitmap?>(null) }

    ChatImageLightboxDialog(
        filePath = lightboxPath,
        fallbackBitmap = lightboxBitmap,
        onDismiss = {
            lightboxPath = null
            lightboxBitmap = null
        }
    )

    LaunchedEffect(celebrateNonce) {
        if (celebrateNonce > 0) {
            isCelebrating = true
            delay(2600L)
            isCelebrating = false
        }
    }

    val hasPendingDrafts = remember(messages) {
        messages.lastOrNull()?.drafts?.any { !it.committed && it.frozenWarning == null } == true
    }
    val petState = when {
        !aiConfig.isConfigured -> JingjingState.BLOCKED
        isOcringDoc || isTranscribingVoice || distillingSessionId != null -> JingjingState.WORKING
        isSending && useReasoner -> JingjingState.THINKING
        isSending -> JingjingState.WORKING
        isRecordingVoice -> JingjingState.NEED_INPUT
        isCelebrating -> JingjingState.READY
        messages.lastOrNull()?.isError == true -> JingjingState.BLOCKED
        hasPendingDrafts -> JingjingState.NEED_INPUT
        else -> JingjingState.IDLE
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

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        showAttachmentTray = false
        if (uris.isNotEmpty()) onAttachUris(uris)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        showAttachmentTray = false
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) onAttachUris(listOf(uri))
    }

    fun launchCameraCapture() {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
    }

    fun triggerCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        showAttachmentTray = false
        if (uri != null) onAttachDocument(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isVoiceMode = true
            showAttachmentTray = false
        }
    }

    fun toggleVoiceMode() {
        if (isVoiceMode) {
            isVoiceMode = false
            return
        }
        if (!aiConfig.isConfigured) {
            onOpenAiSettings()
            return
        }
        showAttachmentTray = false
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            isVoiceMode = true
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var didInitialScroll by remember { mutableStateOf(false) }

    val timelineItems: List<ChatTimelineItem> = remember(pastTimelineBlocks, messages, activeSessionId, sessions) {
        val out = ArrayList<ChatTimelineItem>()
        for (block in pastTimelineBlocks) {
            if (block.messages.isEmpty()) continue
            val shortDate = block.session.sessionDate.removePrefix("${LocalDate.now().year}-")
            val dividerTitle = block.session.title.takeIf { it.isNotBlank() && it != "新对话" }
            val label = if (dividerTitle != null) "$shortDate · $dividerTitle" else shortDate
            out.add(ChatTimelineItem.SessionDivider(block.session.id, label))
            for (m in block.messages) {
                if (m.role == "user") {
                    out.add(ChatTimelineItem.UserMsg(block.session.id, m))
                } else {
                    out.add(ChatTimelineItem.AssistantMsg(block.session.id, m))
                    if (m.drafts.isNotEmpty()) {
                        out.add(ChatTimelineItem.AssistantDrafts(block.session.id, m))
                    }
                }
            }
        }
        if (messages.isNotEmpty()) {
            if (pastTimelineBlocks.isNotEmpty()) {
                val activeMeta = sessions.firstOrNull { it.id == activeSessionId }
                val datePart = (activeMeta?.sessionDate ?: LocalDate.now().toString()).removePrefix("${LocalDate.now().year}-")
                val activeTitle = activeMeta?.title?.takeIf { it.isNotBlank() && it != "新对话" }
                val label = if (activeTitle != null) "$datePart · $activeTitle" else "$datePart · 当前对话"
                out.add(ChatTimelineItem.SessionDivider(activeSessionId, label))
            }
            for (m in messages) {
                if (m.role == "user") {
                    out.add(ChatTimelineItem.UserMsg(activeSessionId, m))
                } else {
                    out.add(ChatTimelineItem.AssistantMsg(activeSessionId, m))
                    if (m.drafts.isNotEmpty()) {
                        out.add(ChatTimelineItem.AssistantDrafts(activeSessionId, m))
                    }
                }
            }
        } else if (pastTimelineBlocks.isNotEmpty()) {
            out.add(ChatTimelineItem.SessionDivider(activeSessionId, "新话题"))
        }
        out
    }

    val totalListItems = timelineItems.size

    // Track whether the user is near the bottom so streaming NEVER yanks them away when reading history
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

    // Initial jump to newest message on opening chat screen
    LaunchedEffect(totalListItems) {
        if (totalListItems > 0 && !didInitialScroll) {
            listState.scrollToItem(totalListItems - 1, 100_000)
            didInitialScroll = true
        }
    }

    // Jump to bottom ONLY when user is near bottom or just sent a new turn (never yank while reading history!)
    val lastMsgRole = messages.lastOrNull()?.role
    LaunchedEffect(messages.size, activeSessionId) {
        if (totalListItems > 0 && didInitialScroll && scrollTarget == null && (isNearBottom || isSending || lastMsgRole == "user")) {
            listState.scrollToItem(totalListItems - 1, 100_000)
        }
    }

    // Smoothly follow streaming tokens & newly arrived draft cards ONLY if user is near bottom
    val lastMsg = messages.lastOrNull()
    val streamSig = (lastMsg?.text?.length ?: 0) + (lastMsg?.reasoning?.length ?: 0) + ((lastMsg?.drafts?.size ?: 0) * 1000)
    LaunchedEffect(streamSig) {
        if (totalListItems > 0 && isNearBottom) {
            listState.scrollToItem(totalListItems - 1, 100_000)
        }
    }

    // Exact message or session jump + brief animated halo highlight
    LaunchedEffect(scrollTarget?.nonce, timelineItems.size) {
        val target = scrollTarget ?: return@LaunchedEffect
        if (timelineItems.isEmpty()) return@LaunchedEffect
        val idx = if (!target.messageId.isNullOrBlank()) {
            timelineItems.indexOfFirst { item ->
                when (item) {
                    is ChatTimelineItem.UserMsg -> item.msg.id == target.messageId
                    is ChatTimelineItem.AssistantMsg -> item.msg.id == target.messageId
                    else -> false
                }
            }
        } else {
            timelineItems.indexOfFirst { it.sessionId == target.sessionId }
        }
        if (idx >= 0) {
            listState.animateScrollToItem(index = idx, scrollOffset = 0)
            onClearScrollTarget()
            if (!target.messageId.isNullOrBlank()) {
                highlightedMessageId = target.messageId
                delay(1800L)
                if (highlightedMessageId == target.messageId) {
                    highlightedMessageId = null
                }
            }
        }
    }

    val accNameMap = remember(accounts) {
        accounts.associate {
            it.account to it.name.substringBefore("（").substringBefore("(").trim().ifEmpty { it.name }
        }
    }
    val accRowMap = remember(accounts) { accounts.associate { it.account to it.row } }

    editingDraftPair?.let { (msgId, draft) ->
        EditAiDraftSheet(
            draft = draft,
            accounts = accounts,
            accountOrder = accountOrder,
            onDismiss = { editingDraftPair = null },
            onSave = { updated ->
                onUpdateDraft(msgId, updated)
                editingDraftPair = null
            }
        )
    }

    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val floatBtnBg = surfacePure
    val floatBtnShadow = if (palette.isDark) 0.dp else 5.dp

    LaunchedEffect(isSending) {
        if (!isSending) liveReasoningOpen = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chatBg)
    ) {
        // Full-bleed Chat Viewport with borderless floating gradient header (Dot / Muse feel)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (timelineItems.isEmpty()) {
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
                    JingjingPetAvatar(
                        state = petState,
                        size = 116.dp,
                        interactive = true,
                        onTap = if (!aiConfig.isConfigured) onOpenAiSettings else null,
                        onLongClick = onSwitchToBig
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (aiConfig.isConfigured) "你好，我是鲸鲸" else "配置 DeepSeek 后开始",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(24.dp))

                    if (!aiConfig.isConfigured) {
                        Button(
                            onClick = onOpenAiSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text("填写 DeepSeek API Key", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StarterRow(
                                icon = Icons.Rounded.PhotoLibrary,
                                text = "账单截图记账",
                                fill = softFill
                            ) {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            StarterRow(
                                icon = Icons.Rounded.MicNone,
                                text = "语音口述记账",
                                fill = softFill
                            ) {
                                if (!isVoiceMode) toggleVoiceMode()
                            }
                            StarterRow(
                                icon = Icons.Rounded.Description,
                                text = "PDF 账单解析",
                                fill = softFill
                            ) {
                                docPicker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                            }
                            StarterRow(
                                icon = Icons.Rounded.Language,
                                text = "分析资产与收支",
                                fill = softFill
                            ) {
                                onSend("帮我梳理一下当前资产负债结构和本月收支情况")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = statusBarTopDp + 108.dp,
                        bottom = 18.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    itemsIndexed(timelineItems, key = { _, item -> item.key }) { _, item ->
                        when (item) {
                            is ChatTimelineItem.SessionDivider -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.label,
                                        fontSize = 12.sp,
                                        color = palette.ink3,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 260.dp)
                                    )
                                }
                            }
                            is ChatTimelineItem.UserMsg -> {
                                UserMessageRow(
                                    msg = item.msg,
                                    bubbleBg = userBubbleBg,
                                    bubbleInk = userBubbleInk,
                                    isHighlighted = highlightedMessageId == item.msg.id,
                                    onOpenImagePath = { path ->
                                        lightboxBitmap = null
                                        lightboxPath = path
                                    },
                                    onOpenImageBitmap = { bmp ->
                                        lightboxPath = null
                                        lightboxBitmap = bmp
                                    }
                                )
                            }
                            is ChatTimelineItem.AssistantMsg -> {
                                AssistantBodySection(
                                    msg = item.msg,
                                    aiBubbleBg = aiBubbleBg,
                                    surfacePure = surfacePure,
                                    hairline = hairline,
                                    softFill = softFill,
                                    isSpeaking = speakingMessageId == item.msg.id,
                                    isLoadingTts = loadingTtsMessageId == item.msg.id,
                                    isSending = isSending,
                                    isHighlighted = highlightedMessageId == item.msg.id,
                                    isSelected = selectedMsgId == item.msg.id,
                                    onToggleSelect = {
                                        selectedMsgId = if (selectedMsgId == item.msg.id) null else item.msg.id
                                    },
                                    onToggleSpeak = { onToggleSpeak(item.msg.id, item.msg.text) },
                                    onRetry = { onRetryError(item.msg.id) },
                                    onOpenUrl = { url ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                )
                            }
                            is ChatTimelineItem.AssistantDrafts -> {
                                DraftGroupCard(
                                    msgId = item.msg.id,
                                    drafts = item.msg.drafts,
                                    accNameMap = accNameMap,
                                    accRowMap = accRowMap,
                                    masked = masked,
                                    softFill = surfacePure,
                                    hairline = hairline,
                                    onEdit = { d -> editingDraftPair = item.msg.id to d },
                                    onDismiss = { d -> onDismissDraft(item.msg.id, d.id) },
                                    onCommit = { d -> onCommitDraft(item.msg.id, d) },
                                    onCommitAll = { onCommitAllDrafts(item.msg.id) },
                                    onRendered = onDraftCardRendered
                                )
                            }
                        }
                    }
                }
            }

            // Soft top vertical fade scrim — scrolled bubbles dissolve cleanly behind floating controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTopDp + 114.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to chatBg,
                            0.62f to chatBg.copy(alpha = 0.92f),
                            0.85f to chatBg.copy(alpha = 0.42f),
                            1.0f to Color.Transparent
                        )
                    )
            )

            // Floating 3-Slot Header: Back | Center Jingjing Avatar (tap=Memory, long-press=Switch) | Overflow (...)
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
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(44.dp)
                            .shadow(floatBtnShadow, CircleShape, spotColor = Color.Black.copy(alpha = 0.12f))
                            .clip(CircleShape)
                            .background(floatBtnBg)
                            .border(0.5.dp, hairline, CircleShape)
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

                    JingjingPetAvatar(
                        state = petState,
                        size = 62.dp,
                        interactive = true,
                        onTap = onOpenMemoryScreen,
                        onLongClick = onSwitchToBig,
                        modifier = Modifier.align(Alignment.Center)
                    )

                    Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .shadow(floatBtnShadow, CircleShape, spotColor = Color.Black.copy(alpha = 0.12f))
                                .clip(CircleShape)
                                .background(floatBtnBg)
                                .border(0.5.dp, hairline, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showOverflowMenu = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "更多",
                                tint = if (!aiConfig.isConfigured) palette.accent else palette.ink,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = surfacePure,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("开启新话题", fontSize = 14.sp, color = palette.ink) },
                                enabled = !isSending,
                                onClick = {
                                    showOverflowMenu = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNewChat()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("历史与记忆", fontSize = 14.sp, color = palette.ink) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenMemoryScreen()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("深度思考", fontSize = 14.sp, color = palette.ink)
                                        Text(
                                            text = if (useReasoner) "开" else "关",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (useReasoner) palette.accent else palette.ink3
                                        )
                                    }
                                },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleReasoner()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("联网搜索", fontSize = 14.sp, color = palette.ink)
                                        Text(
                                            text = if (webSearchEnabled) "开" else "关",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (webSearchEnabled) palette.accent else palette.ink3
                                        )
                                    }
                                },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleWebSearch()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("模型与语音设置", fontSize = 14.sp, color = palette.ink) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenAiSettings()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("切换到大鲸鲸", fontSize = 14.sp, color = palette.accent) },
                                onClick = {
                                    showOverflowMenu = false
                                    onSwitchToBig()
                                }
                            )
                        }
                    }
                }

                // Compact live status pill directly beneath avatar (hidden at rest)
                val streamingMsg = messages.lastOrNull()?.takeIf { it.role != "user" && it.isStreaming }
                val liveReasoningText = streamingMsg?.reasoning?.trim().orEmpty()
                val livePillLabel = when {
                    !aiConfig.isConfigured -> "配置 DeepSeek API Key"
                    isOcringDoc -> "正在识别文档…"
                    isTranscribingVoice -> "正在转换语音…"
                    distillingSessionId != null -> "正在整理记忆…"
                    isSending -> {
                        val note = streamingMsg?.statusNote?.removeSuffix("...")?.removeSuffix("…")?.trim().orEmpty()
                        when {
                            note.isNotBlank() -> note
                            liveReasoningText.isNotBlank() && streamingMsg?.text.isNullOrBlank() -> "正在深度思考"
                            !streamingMsg?.text.isNullOrBlank() -> "正在整理回复…"
                            useReasoner -> "正在深度思考"
                            else -> "正在思考…"
                        }
                    }
                    else -> null
                }
                AnimatedVisibility(
                    visible = livePillLabel != null,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(160))
                ) {
                    if (livePillLabel != null) {
                        val canExpand = isSending && liveReasoningText.isNotBlank()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .shadow(floatBtnShadow, RoundedCornerShape(999.dp), spotColor = Color.Black.copy(alpha = 0.12f))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(surfacePure)
                                    .border(0.5.dp, hairline, RoundedCornerShape(999.dp))
                                    .clickable(enabled = canExpand || !aiConfig.isConfigured) {
                                        if (!aiConfig.isConfigured) onOpenAiSettings()
                                        else liveReasoningOpen = !liveReasoningOpen
                                    }
                                    .padding(horizontal = 13.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent)
                                )
                                Text(
                                    text = livePillLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 220.dp)
                                )
                                if (canExpand) {
                                    Icon(
                                        imageVector = if (liveReasoningOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "展开思考过程",
                                        tint = palette.ink2,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (liveReasoningOpen && liveReasoningText.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp, start = 20.dp, end = 20.dp)
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .shadow(if (palette.isDark) 0.dp else 10.dp, RoundedCornerShape(16.dp), spotColor = Color.Black.copy(alpha = 0.14f))
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(surfacePure)
                                        .border(0.5.dp, hairline, RoundedCornerShape(16.dp))
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 14.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = liveReasoningText,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.5.sp,
                                        color = palette.ink2
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clean Floating Voice Waveform HUD (only while actively holding or transcribing)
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

        // Bottom Dock: Single Seamless Capsule (aligned to 16dp horizontal rail; Deep Think / Web Search live in top ... menu)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(chatBg)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Pending Attachments Strip (floats neatly above capsule only when needed)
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
                                contentDescription = "待识图截图",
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
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                            Text(
                                text = "${doc.fileName} (${doc.pageCount}页)",
                                fontSize = 12.sp,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除",
                                tint = palette.ink3,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onRemovePendingDoc(doc.id) }
                            )
                        }
                    }

                    if (isOcringDoc) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.8.dp, color = palette.accent)
                            Text("正在识别文档...", fontSize = 12.sp, color = palette.accent)
                        }
                    }
                }
            }

            // Single Seamless 50dp Floating Input Capsule (identical geometry in Text Mode & Voice Mode!)
            val canSend = !isSending && !isTranscribingVoice && !isRecordingVoice &&
                (inputText.isNotBlank() || pendingImages.isNotEmpty() || pendingDocs.isNotEmpty())
            val capsuleBg = when {
                isRecordingVoice && isCancellingVoice -> palette.negative.copy(alpha = 0.14f)
                isRecordingVoice -> palette.accentSoft
                else -> surfacePure
            }
            val plusRotation by animateFloatAsState(
                targetValue = if (showAttachmentTray) 45f else 0f,
                animationSpec = tween(180),
                label = "plusRot"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .shadow(if (palette.isDark) 0.dp else 4.dp, RoundedCornerShape(25.dp), spotColor = Color.Black.copy(alpha = 0.08f))
                    .clip(RoundedCornerShape(25.dp))
                    .background(capsuleBg)
                    .border(0.6.dp, hairline, RoundedCornerShape(25.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Left: Seamless Voice / Keyboard Switch (borderless, crisp)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isRecordingVoice && !isTranscribingVoice) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            toggleVoiceMode()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVoiceMode) Icons.Rounded.Keyboard else Icons.Rounded.MicNone,
                        contentDescription = if (isVoiceMode) "切换文字输入" else "切换按住说话",
                        tint = if (isVoiceMode) palette.accent else palette.ink2,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Center: Smoothly morphs between TextInput and Hold-to-Talk surface at EXACT same height
                AnimatedContent(
                    targetState = isVoiceMode,
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                    modifier = Modifier.weight(1f),
                    label = "composerCenter"
                ) { voice ->
                    if (voice) {
                        val cancelThresholdPx = with(density) { 64.dp.toPx() }
                        val latestConfigured by rememberUpdatedState(aiConfig.isConfigured)
                        val latestBusy by rememberUpdatedState(isSending || isTranscribingVoice)
                        val latestStart by rememberUpdatedState(onStartVoice)
                        val latestStopAndSend by rememberUpdatedState(onStopVoiceAndSend)
                        val latestCancel by rememberUpdatedState(onCancelVoice)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (latestBusy) return@awaitEachGesture
                                        if (!latestConfigured) {
                                            onOpenAiSettings()
                                            return@awaitEachGesture
                                        }
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@awaitEachGesture
                                        }

                                        val startY = down.position.y
                                        var cancelling = false
                                        isCancellingVoice = false
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestStart()

                                        var releasedNormally = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                releasedNormally = true
                                                break
                                            }
                                            val dy = change.position.y - startY
                                            val nowCancel = dy < -cancelThresholdPx
                                            if (nowCancel != cancelling) {
                                                cancelling = nowCancel
                                                isCancellingVoice = nowCancel
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            change.consume()
                                        }

                                        isCancellingVoice = false
                                        if (releasedNormally && !cancelling) {
                                            latestStopAndSend()
                                        } else {
                                            latestCancel()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    isTranscribingVoice -> "正在转为文字..."
                                    isRecordingVoice && isCancellingVoice -> "松开取消发送"
                                    isRecordingVoice -> "松开发送"
                                    else -> "按住说话"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isRecordingVoice && isCancellingVoice -> palette.negative
                                    isRecordingVoice -> palette.accent
                                    else -> palette.ink
                                }
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 7.dp)
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = if (pendingImages.isNotEmpty() || pendingDocs.isNotEmpty()) {
                                        "补充说明（可选），直接发送"
                                    } else {
                                        "问鲸鲸、记一笔或贴账单..."
                                    },
                                    fontSize = 15.sp,
                                    color = palette.ink3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = {
                                    inputText = it
                                    if (showAttachmentTray) showAttachmentTray = false
                                },
                                textStyle = TextStyle(color = palette.ink, fontSize = 15.sp, lineHeight = 21.sp),
                                cursorBrush = SolidColor(palette.accent),
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Right Controls: Cleanly shows only relevant actions (zero dead disabled arrows!)
                if (!isRecordingVoice && !isSending) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { showAttachmentTray = !showAttachmentTray },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "添加附件",
                            tint = if (showAttachmentTray) palette.accent else palette.ink2,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(plusRotation)
                        )
                    }
                }

                if (isSending) {
                    // Instant Stop Generation button
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.ink)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStopGeneration()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "停止生成",
                            tint = chatBg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (!isVoiceMode && canSend) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                if (!aiConfig.isConfigured) {
                                    onOpenAiSettings()
                                    return@clickable
                                }
                                showAttachmentTray = false
                                val toSend = inputText
                                inputText = ""
                                onSend(toSend)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "发送",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Unified Expandable Attachment Tray (Photos + Camera + PDF/DOCX OCR)
            AnimatedVisibility(
                visible = showAttachmentTray,
                enter = expandVertically(tween(170)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachmentTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "账单截图",
                        tint = palette.accent,
                        bg = softFill,
                        modifier = Modifier.weight(1f)
                    ) {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    AttachmentTile(
                        icon = Icons.Rounded.PhotoCamera,
                        label = "拍摄小票",
                        tint = palette.positive,
                        bg = softFill,
                        modifier = Modifier.weight(1f)
                    ) {
                        triggerCamera()
                    }
                    AttachmentTile(
                        icon = Icons.Rounded.Description,
                        label = "PDF / 文档",
                        tint = Color(0xFF7C3AED),
                        bg = softFill,
                        modifier = Modifier.weight(1f)
                    ) {
                        docPicker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingDotsIndicator(color: Color) {
    val infinite = rememberInfiniteTransition(label = "typingDots")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Restart),
        label = "dotPhase"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            val dist = kotlin.math.abs(phase - i).let { if (it > 1.5f) 3f - it else it }
            val alpha = (1f - (dist * 0.65f)).coerceIn(0.25f, 1f)
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
    }
}

@Composable
internal fun VoiceOverlayHud(
    isTranscribing: Boolean,
    isCancelling: Boolean,
    elapsedSec: Int
) {
    val palette = LocalP10kPalette.current
    val bg = when {
        isTranscribing -> palette.accent
        isCancelling -> palette.negative
        else -> if (palette.isDark) Color(0xFF26262C) else Color(0xFF1F242D)
    }

    val infinite = rememberInfiniteTransition(label = "voiceBars")
    val bar1 by infinite.animateFloat(0.35f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "b1")
    val bar2 by infinite.animateFloat(1f, 0.3f, infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "b2")
    val bar3 by infinite.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "b3")

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg.copy(alpha = 0.95f))
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isTranscribing) {
            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
            Text("正在转为文字...", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Color.White)
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(16.dp)
            ) {
                listOf(bar1, bar2, bar3, bar2).forEach { frac ->
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((16f * frac).dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                    )
                }
            }
            val min = elapsedSec / 60
            val sec = elapsedSec % 60
            Text(
                text = String.format(Locale.US, "%02d:%02d", min, sec),
                style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = Color.White
            )
            Text(
                text = if (isCancelling) "松开取消" else "松开发送 · 上滑取消",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun AttachmentTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ink,
            maxLines = 1
        )
    }
}

@Composable
private fun StarterRow(icon: ImageVector, text: String, fill: Color, onClick: () -> Unit) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 14.5.sp, color = palette.ink, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun UserMessageRow(
    msg: AiChatMessage,
    bubbleBg: Color,
    bubbleInk: Color,
    isHighlighted: Boolean = false,
    onOpenImagePath: (String) -> Unit = {},
    onOpenImageBitmap: (Bitmap) -> Unit = {}
) {
    val palette = LocalP10kPalette.current
    val highlightBg by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(360),
        label = "userMsgHighlight"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(highlightBg)
            .padding(vertical = if (isHighlighted) 4.dp else 0.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (msg.imagePaths.isNotEmpty() || msg.imagePreviews.isNotEmpty() || msg.imageCount > 0) {
            LocalChatImageStrip(
                imagePaths = msg.imagePaths,
                fallbackPreviews = msg.imagePreviews,
                legacyCount = msg.imageCount,
                onOpenPath = onOpenImagePath,
                onOpenBitmap = onOpenImageBitmap
            )
        }
        if (msg.documentNames.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                msg.documentNames.forEach { name ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(bubbleBg)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                        Text(name, fontSize = 12.sp, color = palette.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (msg.text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.82f)
                    .wrapContentWidth(Alignment.End)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bubbleBg)
                    .padding(horizontal = 15.dp, vertical = 11.dp)
            ) {
                Text(msg.text, fontSize = 15.5.sp, color = bubbleInk, lineHeight = 23.sp)
            }
        }
    }
}

@Composable
private fun AssistantBodySection(
    msg: AiChatMessage,
    aiBubbleBg: Color,
    surfacePure: Color,
    hairline: Color,
    softFill: Color,
    isSpeaking: Boolean,
    isLoadingTts: Boolean,
    isSending: Boolean = false,
    isHighlighted: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onToggleSpeak: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val clipboard = LocalClipboardManager.current
    var showReasoning by remember(msg.id) { mutableStateOf(false) }
    var copiedJustNow by remember(msg.id) { mutableStateOf(false) }
    val bubbleFill by animateColorAsState(
        targetValue = if (isHighlighted) palette.accent.copy(alpha = 0.16f) else aiBubbleBg,
        animationSpec = tween(360),
        label = "assistantMsgHighlight"
    )

    LaunchedEffect(copiedJustNow) {
        if (copiedJustNow) {
            delay(1500L)
            copiedJustNow = false
        }
    }

    val hasWideContent = remember(msg.text) {
        msg.text.contains("```") || msg.text.contains("\n|")
    }
    val bubbleFraction = if (hasWideContent) 0.90f else 0.84f

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(bubbleFraction)
                .wrapContentWidth(Alignment.Start)
                .clip(RoundedCornerShape(22.dp))
                .background(if (msg.isError && msg.text.isNotBlank() && !msg.text.contains("\n\n[中断原因] ")) palette.negative.copy(alpha = 0.09f) else bubbleFill)
                .clickable(enabled = !msg.isStreaming && !msg.isError && msg.text.isNotBlank()) { onToggleSelect() }
                .padding(horizontal = 15.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (!msg.reasoning.isNullOrBlank() && !msg.isStreaming) {
                Column(
                    modifier = Modifier
                        .clickable { showReasoning = !showReasoning }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "已深度思考",
                            fontSize = 12.sp,
                            color = palette.ink3
                        )
                        Icon(
                            imageVector = if (showReasoning) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = palette.ink3,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (showReasoning) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(top = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(hairline)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = msg.reasoning,
                                fontSize = 12.5.sp,
                                color = palette.ink3,
                                lineHeight = 18.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (msg.text.isNotBlank()) {
                if (msg.isError) {
                    val errSep = "\n\n[中断原因] "
                    val hasPartialMarkdown = msg.text.contains(errSep)
                    val partialBody = if (hasPartialMarkdown) msg.text.substringBefore(errSep).trim() else ""
                    val errorDetail = if (hasPartialMarkdown) msg.text.substringAfter(errSep).trim() else msg.text
                    if (partialBody.isNotBlank()) {
                        MarkdownText(
                            markdown = partialBody,
                            textColor = palette.ink,
                            selectable = true,
                            onOpenUrl = onOpenUrl
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.negative.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorDetail,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = palette.negative
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.negative.copy(alpha = if (isSending) 0.08f else 0.14f))
                                .clickable(enabled = !isSending) { onRetry() }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                    }
                } else {
                    MarkdownText(
                        markdown = msg.text,
                        textColor = palette.ink,
                        selectable = !msg.isStreaming,
                        onOpenUrl = onOpenUrl
                    )
                }
            } else if (msg.isStreaming) {
                Box(modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)) {
                    TypingDotsIndicator(color = palette.ink3)
                }
            }

            if (msg.citations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    msg.citations.take(6).forEach { cit ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(softFill)
                                .clickable { onOpenUrl(cit.url) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = cit.title,
                                fontSize = 11.5.sp,
                                color = palette.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp)
                            )
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = palette.accent, modifier = Modifier.size(11.dp))
                        }
                    }
                }
            }
        }

        // Quiet floating action pill shown on tap (or automatically while speaking/synthesizing TTS)
        if (!msg.isStreaming && !msg.isError && msg.text.isNotBlank() && (isSelected || isSpeaking || isLoadingTts || copiedJustNow)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .padding(top = 5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(surfacePure)
                    .border(0.5.dp, hairline, RoundedCornerShape(999.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(msg.text))
                            copiedJustNow = true
                        }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (copiedJustNow) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "复制",
                        tint = if (copiedJustNow) palette.positive else palette.ink2,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (copiedJustNow) "已复制" else "复制",
                        fontSize = 12.sp,
                        color = if (copiedJustNow) palette.positive else palette.ink2
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isLoadingTts, onClick = onToggleSpeak)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoadingTts) {
                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = palette.accent)
                        Text("合成中", fontSize = 12.sp, color = palette.accent)
                    } else {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.VolumeUp,
                            contentDescription = if (isSpeaking) "停止朗读" else "语音朗读",
                            tint = if (isSpeaking) palette.accent else palette.ink2,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isSpeaking) "停止" else "朗读",
                            fontSize = 12.sp,
                            color = if (isSpeaking) palette.accent else palette.ink2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftGroupCard(
    msgId: String,
    drafts: List<AiDraftEntry>,
    accNameMap: Map<String, String>,
    accRowMap: Map<String, String>,
    masked: Boolean,
    softFill: Color,
    hairline: Color,
    onEdit: (AiDraftEntry) -> Unit,
    onDismiss: (AiDraftEntry) -> Unit,
    onCommit: (AiDraftEntry) -> Unit,
    onCommitAll: () -> Unit,
    onRendered: (msgId: String, renderedCount: Int, committedCount: Int) -> Unit
) {
    val palette = LocalP10kPalette.current
    val pendingValidCount = drafts.count { !it.committed && it.frozenWarning == null }
    val committedCount = drafts.count { it.committed }

    LaunchedEffect(msgId, drafts.size, committedCount) {
        onRendered(msgId, drafts.size, committedCount)
    }

    val actionsSet = drafts.map { it.action }.toSet()
    val groupTitle = when {
        actionsSet == setOf("update") -> "待确认修改 · ${drafts.size} 笔"
        actionsSet.all { it == "delete" || it == "delete_pending" } -> "待确认作废 · ${drafts.size} 笔"
        actionsSet == setOf("create") -> "待确认入账 · ${drafts.size} 笔"
        else -> "待确认变更 · ${drafts.size} 笔"
    }
    val doneSummary = when {
        actionsSet == setOf("update") -> "已修改 $committedCount/${drafts.size}"
        actionsSet.all { it == "delete" || it == "delete_pending" } -> "已作废 $committedCount/${drafts.size}"
        actionsSet == setOf("create") -> "已入账 $committedCount/${drafts.size}"
        else -> "已完成 $committedCount/${drafts.size}"
    }
    val batchCtaText = when {
        actionsSet == setOf("update") -> "全部确认修改 ($pendingValidCount 笔)"
        actionsSet.all { it == "delete" || it == "delete_pending" } -> "全部确认作废 ($pendingValidCount 笔)"
        actionsSet == setOf("create") -> "全部确认入账 ($pendingValidCount 笔)"
        else -> "全部确认执行 ($pendingValidCount 笔)"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth(0.90f)
            .clip(RoundedCornerShape(20.dp))
            .background(softFill)
            .border(0.5.dp, hairline, RoundedCornerShape(20.dp))
    ) {
        // Group Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = groupTitle,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink2
            )
            if (committedCount > 0) {
                Text(
                    text = doneSummary,
                    fontSize = 12.sp,
                    color = palette.positive,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = hairline)

        drafts.forEachIndexed { idx, d ->
            val catName = accNameMap[d.category] ?: d.category.substringAfterLast(':')
            val payName = accNameMap[d.payAccount] ?: d.payAccount.substringAfterLast(':')
            val payRow = accRowMap[d.payAccount].orEmpty()

            val flowSummary = when (d.type) {
                "transfer" -> "转账 · $payName → $catName"
                "debt_repay" -> "还债 · $payName → $catName"
                "income" -> "收入 · $catName → $payName"
                "reimburse_pay" -> "报销垫付 · $payName"
                "reimburse_get" -> "报销回款 → $payName"
                "mtm_stock" -> "股票市值重估 · $catName"
                "mtm_ins" -> "保单市值重估 · $catName"
                else -> "支出 · $catName · $payName"
            }

            val isUpdate = d.action == "update"
            val isDelete = d.action == "delete" || d.action == "delete_pending"
            val signedAmt = if (d.type == "expense") -abs(d.amount) else d.amount
            val amtColor = when {
                isDelete -> palette.negative
                d.type in setOf("income", "reimburse_get") -> palette.positive
                d.type == "expense" -> palette.ink
                else -> palette.accent
            }
            val title = listOf(d.payee, d.memo)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" · ")
                .ifBlank { flowSummary }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row 1: Icon + Untruncated Title + Crisp tnum Amount
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AccountBadge(
                        account = d.payAccount.ifBlank { d.category },
                        name = payName.ifBlank { catName },
                        row = payRow,
                        size = 30.dp,
                        cornerRadius = 8.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isUpdate || isDelete) {
                                val tagColor = if (isDelete) palette.negative else palette.warn
                                Text(
                                    text = if (isDelete) "作废" else "修改",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tagColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(tagColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Text(
                                text = title,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ink,
                                lineHeight = 20.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!d.beforeSummary.isNullOrBlank()) {
                            Text(
                                text = d.beforeSummary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isDelete) palette.negative else palette.warn,
                                lineHeight = 17.sp
                            )
                        }
                        // Complete untruncated account flow (wraps cleanly, NEVER chops account names!)
                        Text(
                            text = flowSummary,
                            fontSize = 13.sp,
                            color = palette.ink2,
                            lineHeight = 18.sp
                        )
                    }
                    Text(
                        text = MoneyFmt.amount(
                            signedAmt,
                            masked = masked,
                            signed = d.type in setOf("income", "expense", "mtm_stock", "mtm_ins")
                        ),
                        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = amtColor
                    )
                }

                // Row 2: Date + Warning + Quiet Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = d.date,
                            style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                            color = palette.ink3
                        )
                        d.frozenWarning?.let {
                            Text(it, fontSize = 11.5.sp, color = palette.negative, fontWeight = FontWeight.Medium)
                        }
                        d.duplicateHint?.let {
                            Text(it, fontSize = 11.5.sp, color = palette.warn, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (d.committed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.positive, modifier = Modifier.size(15.dp))
                            Text(
                                text = when {
                                    isUpdate -> "已修改"
                                    isDelete -> "已作废"
                                    else -> "已入账"
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.positive
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "忽略",
                                fontSize = 12.5.sp,
                                color = palette.ink3,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onDismiss(d) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                            if (!isDelete) {
                                Text(
                                    text = "编辑",
                                    fontSize = 12.5.sp,
                                    color = palette.ink2,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onEdit(d) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            val canCommit = d.frozenWarning == null
                            val ctaBg = when {
                                !canCommit -> hairline
                                isDelete -> palette.negative.copy(alpha = 0.14f)
                                else -> palette.accentSoft
                            }
                            val ctaFg = when {
                                !canCommit -> palette.ink3
                                isDelete -> palette.negative
                                else -> palette.accent
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ctaBg)
                                    .clickable(enabled = canCommit) { onCommit(d) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = when {
                                        isUpdate -> "确认修改"
                                        isDelete -> "确认作废"
                                        else -> "入账"
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ctaFg
                                )
                            }
                        }
                    }
                }
            }

            if (idx != drafts.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    thickness = 0.5.dp,
                    color = hairline
                )
            }
        }

        // Single calm batch CTA when 2+ uncommitted valid drafts remain
        if (pendingValidCount >= 2) {
            HorizontalDivider(thickness = 0.5.dp, color = hairline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Button(
                    onClick = onCommitAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (actionsSet.all { it == "delete" || it == "delete_pending" }) palette.negative else palette.accent
                    )
                ) {
                    Text(batchCtaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditAiDraftSheet(
    draft: AiDraftEntry,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    onDismiss: () -> Unit,
    onSave: (AiDraftEntry) -> Unit
) {
    val palette = LocalP10kPalette.current
    val needsCategory = draft.type !in setOf("reimburse_pay", "reimburse_get", "mtm_stock", "mtm_ins")
    val needsPay = draft.type !in setOf("mtm_stock", "mtm_ins")
    val allowNeg = draft.type in setOf("mtm_stock", "mtm_ins")
    val catRoleLabel = when (draft.type) {
        "income" -> "收入类型"
        "transfer" -> "转入账户"
        "debt_repay" -> "还款负债"
        else -> "消费分类"
    }
    val payRoleLabel = when (draft.type) {
        "income", "reimburse_get" -> "收款账户"
        "transfer" -> "转出账户"
        "debt_repay" -> "付款账户"
        else -> "支付账户"
    }

    var date by remember(draft) { mutableStateOf(runCatching { LocalDate.parse(draft.date) }.getOrDefault(LocalDate.now())) }
    var amtText by remember(draft) { mutableStateOf(String.format(Locale.US, "%.2f", draft.amount)) }
    var category by remember(draft) { mutableStateOf(draft.category) }
    var payAccount by remember(draft) { mutableStateOf(draft.payAccount) }
    var payee by remember(draft) { mutableStateOf(draft.payee) }
    var memo by remember(draft) { mutableStateOf(draft.memo) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pickerMode by remember { mutableStateOf<String?>(null) }

    fun sortByOrder(list: List<AccountCacheEntity>): List<AccountCacheEntity> {
        if (accountOrder.isEmpty()) return list
        val rank = accountOrder.withIndex().associate { it.value to it.index }
        return list.sortedWith(compareBy<AccountCacheEntity> { rank[it.account] ?: Int.MAX_VALUE })
    }

    val catOptions = remember(accounts, draft.type, accountOrder) {
        when (draft.type) {
            "expense" -> accounts.filter { it.root == "Expenses" && it.row != "X_DEP" }
            "income" -> accounts.filter { it.root == "Income" }
            "debt_repay" -> sortByOrder(accounts.filter { it.root == "Liabilities" })
            "transfer" -> sortByOrder(accounts.filter { it.root == "Assets" && it.row != "A_ACCUM_DEP" })
            else -> emptyList()
        }
    }
    val payOptions = remember(accounts, draft.type, accountOrder) {
        val list = when (draft.type) {
            "expense", "reimburse_pay" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE") }
            "income", "reimburse_get", "debt_repay", "transfer" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "A_SHORT_INV", "A_EQUITY") }
            else -> emptyList()
        }
        sortByOrder(list)
    }

    fun cleanAcc(code: String): String {
        val raw = accounts.firstOrNull { it.account == code }?.name ?: code
        return raw.substringBefore("（").substringBefore("(").trim().ifEmpty { raw }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("完成") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } }
        ) {
            DatePicker(state = pickerState)
        }
    }

    pickerMode?.let { mode ->
        val list = if (mode == "CAT") catOptions else payOptions
        val current = if (mode == "CAT") category else payAccount
        ModalBottomSheet(
            onDismissRequest = { pickerMode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(if (mode == "CAT") "选择$catRoleLabel" else "选择$payRoleLabel", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        itemsIndexed(list, key = { _, it -> it.account }) { idx, acc ->
                            val active = acc.account == current
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (active) palette.accentSoft.copy(alpha = 0.55f) else Color.Transparent)
                                    .clickable {
                                        if (mode == "CAT") category = acc.account else payAccount = acc.account
                                        pickerMode = null
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AccountBadge(account = acc.account, name = acc.name, row = acc.row, size = 32.dp, cornerRadius = 9.dp)
                                Text(cleanAcc(acc.account), fontSize = 15.sp, color = if (active) palette.accent else palette.ink, modifier = Modifier.weight(1f))
                                if (active) Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                            if (idx != list.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = palette.border)
                            }
                        }
                    }
                }
            }
        }
    }

    val parsedAmt = amtText.trim().toDoubleOrNull()
    val validAmt = parsedAmt != null && abs(parsedAmt) >= 0.01 && (allowNeg || parsedAmt > 0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("编辑待入账记录", style = MaterialTheme.typography.titleMedium, color = palette.ink)
            OutlinedTextField(
                value = amtText,
                onValueChange = { amtText = it },
                label = { Text("金额 (CNY)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            AppleCard(cornerRadius = 16.dp, padding = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Text("日期", fontSize = 14.sp, color = palette.ink2)
                    Text(date.toString(), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = palette.ink, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                }
                if (needsCategory && catOptions.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(start = 14.dp), thickness = 0.5.dp, color = palette.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickerMode = "CAT" }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccountBadge(account = category, name = cleanAcc(category), size = 28.dp, cornerRadius = 8.dp)
                        Text(catRoleLabel, fontSize = 14.sp, color = palette.ink2)
                        Text(cleanAcc(category), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                    }
                }
                if (needsPay && payOptions.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(start = 14.dp), thickness = 0.5.dp, color = palette.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickerMode = "PAY" }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccountBadge(account = payAccount, name = cleanAcc(payAccount), size = 28.dp, cornerRadius = 8.dp)
                        Text(payRoleLabel, fontSize = 14.sp, color = palette.ink2)
                        Text(cleanAcc(payAccount), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                    }
                }
            }
            OutlinedTextField(value = payee, onValueChange = { payee = it }, label = { Text("商户 / 交易对象") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            OutlinedTextField(value = memo, onValueChange = { memo = it }, label = { Text("备注说明") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            Button(
                onClick = {
                    val v = parsedAmt ?: return@Button
                    onSave(
                        draft.copy(
                            date = date.toString(),
                            amount = if (allowNeg) v else abs(v),
                            category = category,
                            payAccount = payAccount,
                            payee = payee.trim(),
                            memo = memo.trim().ifBlank { draft.memo }
                        )
                    )
                },
                enabled = validAmt,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("应用修改", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
