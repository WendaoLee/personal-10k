package com.personal10k.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.OpenInNew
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
import com.personal10k.app.data.ai.UserMemoryBundle
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
import com.personal10k.app.data.security.AiConfig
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    aiConfig: AiConfig,
    activeSessionId: String,
    sessions: List<AiSessionEntity>,
    searchHits: List<ConversationSearchHit>,
    userMemory: UserMemoryBundle,
    memorySnapshots: List<UserMemorySnapshotEntity>,
    distillingSessionId: String?,
    isSyncingMemory: Boolean,
    messages: List<AiChatMessage>,
    pendingImages: List<EncodedImage>,
    pendingDocs: List<AttachedDocument>,
    isOcringDoc: Boolean,
    isSending: Boolean,
    isTestingConfig: Boolean,
    configTestResult: String?,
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
    onSaveAiConfig: (AiConfig) -> Unit,
    onTestAiConfig: (AiConfig) -> Unit,
    onClearConfigTestResult: () -> Unit,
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
    onUpdateDraft: (msgId: String, updated: AiDraftEntry) -> Unit,
    onDismissDraft: (msgId: String, draftId: String) -> Unit,
    onCommitDraft: (msgId: String, draft: AiDraftEntry) -> Unit,
    onCommitAllDrafts: (msgId: String) -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (String) -> Unit,
    onDistillSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSearchHistory: (String) -> Unit,
    onAddManualMemory: (sectionKey: String, text: String) -> Unit,
    onRemoveManualMemory: (sectionKey: String, entryText: String) -> Unit,
    onRollbackMemory: (Int) -> Unit,
    onSyncMemoryNow: () -> Unit,
    onBuildExportText: suspend () -> String,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    // Pure clean flagship chat surface (zero gray-canvas-with-bordered-boxes clutter)
    val chatBg = if (palette.isDark) Color(0xFF0C0C0E) else Color.White
    val softFill = if (palette.isDark) Color(0xFF19191D) else Color(0xFFF3F4F6)
    val hairline = if (palette.isDark) Color(0xFF26262C) else Color(0xFFECEEF2)
    val userBubbleBg = if (palette.isDark) Color(0xFF1A2B44) else Color(0xFFEBF3FF)
    val userBubbleInk = if (palette.isDark) Color(0xFFEAF3FF) else Color(0xFF0F172A)

    var inputText by remember { mutableStateOf("") }
    var showConfigSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAttachmentTray by remember { mutableStateOf(false) }
    var isVoiceMode by remember { mutableStateOf(false) }
    var isCancellingVoice by remember { mutableStateOf(false) }
    var voiceElapsedSec by remember { mutableIntStateOf(0) }
    var editingDraftPair by remember { mutableStateOf<Pair<String, AiDraftEntry>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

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
            showConfigSheet = true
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

    val totalListItems: Int = remember(messages) {
        messages.fold(0) { acc, m -> acc + if (m.role != "user" && m.drafts.isNotEmpty()) 2 else 1 }
    }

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

    // Jump to bottom whenever a new message turn is added
    LaunchedEffect(messages.size) {
        if (totalListItems > 0) {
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

    val accNameMap = remember(accounts) {
        accounts.associate {
            it.account to it.name.substringBefore("（").substringBefore("(").trim().ifEmpty { it.name }
        }
    }
    val accRowMap = remember(accounts) { accounts.associate { it.account to it.row } }

    if (showHistorySheet) {
        AiHistoryMemorySheet(
            activeSessionId = activeSessionId,
            sessions = sessions,
            searchHits = searchHits,
            userMemory = userMemory,
            snapshots = memorySnapshots,
            distillingSessionId = distillingSessionId,
            isSyncing = isSyncingMemory,
            onSearch = onSearchHistory,
            onOpenSession = onOpenSession,
            onDistillSession = onDistillSession,
            onDeleteSession = onDeleteSession,
            onAddManualMemory = onAddManualMemory,
            onRemoveManualMemory = onRemoveManualMemory,
            onRollbackMemory = onRollbackMemory,
            onSyncNow = onSyncMemoryNow,
            onBuildExportText = onBuildExportText,
            onDismiss = { showHistorySheet = false }
        )
    }

    if (showConfigSheet) {
        AiConfigBottomSheet(
            initial = aiConfig,
            isTesting = isTestingConfig,
            testResult = configTestResult,
            onDismiss = {
                onClearConfigTestResult()
                showConfigSheet = false
            },
            onTest = onTestAiConfig,
            onSave = {
                onSaveAiConfig(it)
                onClearConfigTestResult()
                showConfigSheet = false
            }
        )
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chatBg)
    ) {
        // Ultra-Clean Minimalist Top Bar (no heavy icon circle borders)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(chatBg)
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = { showHistorySheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "历史对话与记忆",
                        tint = palette.ink2,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Center: Pure avatar-only anchor (tap to open API config)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .clickable { showConfigSheet = true }
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avatar_jingjing),
                    contentDescription = "鲸鲸头像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(
                            width = if (!aiConfig.isConfigured) 1.5.dp else 0.75.dp,
                            color = if (!aiConfig.isConfigured) palette.warn else hairline,
                            shape = CircleShape
                        )
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onNewChat,
                        enabled = !isSending
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MapsUgc,
                            contentDescription = "新对话",
                            tint = palette.ink2,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                IconButton(onClick = { showConfigSheet = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "配置",
                        tint = if (!aiConfig.isConfigured) palette.accent else palette.ink2,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = hairline)

        // Chat Viewport + Floating Voice Waveform Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avatar_jingjing),
                        contentDescription = "鲸鲸",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .border(0.75.dp, hairline, CircleShape)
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
                            onClick = { showConfigSheet = true },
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
                                text = "选账单截图，自动识别记账",
                                fill = softFill
                            ) {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            StarterRow(
                                icon = Icons.Rounded.MicNone,
                                text = "按住说话，口述一笔记账",
                                fill = softFill
                            ) {
                                if (!isVoiceMode) toggleVoiceMode()
                            }
                            StarterRow(
                                icon = Icons.Rounded.Description,
                                text = "导入 PDF 账单或保单解析",
                                fill = softFill
                            ) {
                                docPicker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                            }
                            StarterRow(
                                icon = Icons.Rounded.Language,
                                text = "梳理当前资产负债与本月收支",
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    messages.forEach { msg ->
                        if (msg.role == "user") {
                            item(key = "u_${msg.id}") {
                                UserMessageRow(
                                    msg = msg,
                                    bubbleBg = userBubbleBg,
                                    bubbleInk = userBubbleInk
                                )
                            }
                        } else {
                            item(key = "a_body_${msg.id}") {
                                AssistantBodySection(
                                    msg = msg,
                                    hairline = hairline,
                                    softFill = softFill,
                                    isSpeaking = speakingMessageId == msg.id,
                                    isLoadingTts = loadingTtsMessageId == msg.id,
                                    onToggleSpeak = { onToggleSpeak(msg.id, msg.text) },
                                    onOpenUrl = { url ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                )
                            }
                            if (msg.drafts.isNotEmpty()) {
                                item(key = "a_drafts_${msg.id}") {
                                    DraftGroupCard(
                                        drafts = msg.drafts,
                                        accNameMap = accNameMap,
                                        accRowMap = accRowMap,
                                        masked = masked,
                                        softFill = softFill,
                                        hairline = hairline,
                                        onEdit = { d -> editingDraftPair = msg.id to d },
                                        onDismiss = { d -> onDismissDraft(msg.id, d.id) },
                                        onCommit = { d -> onCommitDraft(msg.id, d) },
                                        onCommitAll = { onCommitAllDrafts(msg.id) }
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

        // Bottom Dock: Lightweight Mode Chips + Single Seamless 48dp Capsule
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

            // Ultra-Light Mode Pills Row (26dp tall, zero heavy borders, independent from Voice/Text capsule)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SlimModePill(
                    icon = Icons.Rounded.Psychology,
                    label = "深度思考",
                    active = useReasoner,
                    idleBg = softFill,
                    onClick = onToggleReasoner
                )
                SlimModePill(
                    icon = Icons.Rounded.Language,
                    label = "联网搜索",
                    active = webSearchEnabled,
                    idleBg = softFill,
                    onClick = onToggleWebSearch
                )
            }

            // Single Seamless 48dp Input Capsule (identical geometry in Text Mode & Voice Mode!)
            val canSend = !isSending && !isTranscribingVoice && !isRecordingVoice &&
                (inputText.isNotBlank() || pendingImages.isNotEmpty() || pendingDocs.isNotEmpty())
            val capsuleBg = when {
                isRecordingVoice && isCancellingVoice -> palette.negative.copy(alpha = 0.14f)
                isRecordingVoice -> palette.accentSoft
                else -> softFill
            }
            val plusRotation by animateFloatAsState(
                targetValue = if (showAttachmentTray) 45f else 0f,
                animationSpec = tween(180),
                label = "plusRot"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(capsuleBg)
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
                                            showConfigSheet = true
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
                                    showConfigSheet = true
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
private fun VoiceOverlayHud(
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
private fun SlimModePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    idleBg: Color,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) palette.accentSoft else idleBg)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) palette.accent else palette.ink2,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active) palette.accent else palette.ink2
        )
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
    bubbleInk: Color
) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (msg.imagePreviews.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                msg.imagePreviews.forEach { img ->
                    Image(
                        bitmap = img.preview.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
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
                    .widthIn(max = 296.dp)
                    .clip(RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp))
                    .background(bubbleBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(msg.text, fontSize = 15.sp, color = bubbleInk, lineHeight = 22.sp)
            }
        }
    }
}

@Composable
private fun AssistantBodySection(
    msg: AiChatMessage,
    hairline: Color,
    softFill: Color,
    isSpeaking: Boolean,
    isLoadingTts: Boolean,
    onToggleSpeak: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    val clipboard = LocalClipboardManager.current
    var showReasoning by remember(msg.id) { mutableStateOf(false) }
    var copiedJustNow by remember(msg.id) { mutableStateOf(false) }

    LaunchedEffect(copiedJustNow) {
        if (copiedJustNow) {
            delay(1500L)
            copiedJustNow = false
        }
    }

    // Flat editorial layout directly on clean canvas (ZERO box-inside-box borders)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.avatar_jingjing),
                contentDescription = "鲸鲸",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .border(0.5.dp, hairline, CircleShape)
            )
            Text(
                text = "鲸鲸",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink2
            )
        }

        if (!msg.reasoning.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showReasoning = !showReasoning }
                    .padding(vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (msg.isStreaming && msg.text.isBlank()) {
                        TypingDotsIndicator(color = palette.accent)
                    }
                    Text(
                        text = if (msg.isStreaming && msg.text.isBlank()) "正在深度思考" else "已深度思考",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (msg.isStreaming && msg.text.isBlank()) palette.accent else palette.ink3
                    )
                    Icon(
                        imageVector = if (showReasoning) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = palette.ink3,
                        modifier = Modifier.size(15.dp)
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
                            fontSize = 13.sp,
                            color = palette.ink3,
                            lineHeight = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (msg.text.isNotBlank()) {
            if (msg.isError) {
                Text(
                    text = msg.text,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    color = palette.negative,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.negative.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            } else {
                MarkdownText(
                    markdown = msg.text,
                    textColor = palette.ink,
                    selectable = !msg.isStreaming,
                    onOpenUrl = onOpenUrl
                )
            }
        } else if (msg.isStreaming && msg.reasoning.isNullOrBlank()) {
            // Single clean pulsing dots + status row (never duplicated in header or body!)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            ) {
                TypingDotsIndicator(color = palette.accent)
                Text(
                    text = (msg.statusNote ?: "思考中").removeSuffix("..."),
                    fontSize = 13.5.sp,
                    color = palette.ink2
                )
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

        // Quiet borderless utility actions (no clunky gray pill capsules)
        if (!msg.isStreaming && !msg.isError && msg.text.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(msg.text))
                            copiedJustNow = true
                        }
                        .padding(vertical = 3.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (copiedJustNow) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "复制",
                        tint = if (copiedJustNow) palette.positive else palette.ink3,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (copiedJustNow) "已复制" else "复制",
                        fontSize = 12.sp,
                        color = if (copiedJustNow) palette.positive else palette.ink3
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isLoadingTts, onClick = onToggleSpeak)
                        .padding(vertical = 3.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isLoadingTts) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = palette.accent)
                        Text("合成中", fontSize = 12.sp, color = palette.accent)
                    } else {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.VolumeUp,
                            contentDescription = if (isSpeaking) "停止朗读" else "语音朗读",
                            tint = if (isSpeaking) palette.accent else palette.ink3,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isSpeaking) "停止" else "朗读",
                            fontSize = 12.sp,
                            color = if (isSpeaking) palette.accent else palette.ink3
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftGroupCard(
    drafts: List<AiDraftEntry>,
    accNameMap: Map<String, String>,
    accRowMap: Map<String, String>,
    masked: Boolean,
    softFill: Color,
    hairline: Color,
    onEdit: (AiDraftEntry) -> Unit,
    onDismiss: (AiDraftEntry) -> Unit,
    onCommit: (AiDraftEntry) -> Unit,
    onCommitAll: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val pendingValidCount = drafts.count { !it.committed && it.frozenWarning == null }
    val committedCount = drafts.count { it.committed }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(softFill)
            .border(0.5.dp, hairline, RoundedCornerShape(16.dp))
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
                text = "待确认入账 · ${drafts.size} 笔",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink2
            )
            if (committedCount > 0) {
                Text(
                    text = "已入账 $committedCount/${drafts.size}",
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

            val signedAmt = if (d.type == "expense") -abs(d.amount) else d.amount
            val amtColor = when (d.type) {
                "income", "reimburse_get" -> palette.positive
                "expense" -> palette.ink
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
                        Text(
                            text = title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            lineHeight = 20.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            Text("已入账", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.positive)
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
                            val canCommit = d.frozenWarning == null
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (canCommit) palette.accentSoft else hairline)
                                    .clickable(enabled = canCommit) { onCommit(d) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "入账",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (canCommit) palette.accent else palette.ink3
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
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) {
                    Text("全部确认入账 ($pendingValidCount 笔)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigBottomSheet(
    initial: AiConfig,
    isTesting: Boolean,
    testResult: String?,
    onDismiss: () -> Unit,
    onTest: (AiConfig) -> Unit,
    onSave: (AiConfig) -> Unit
) {
    val palette = LocalP10kPalette.current
    var apiKey by remember(initial) { mutableStateOf(initial.apiKey) }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var visionModel by remember(initial) { mutableStateOf(initial.visionModel) }
    var chatModel by remember(initial) { mutableStateOf(initial.chatModel) }
    var reasonerModel by remember(initial) { mutableStateOf(initial.reasonerModel) }
    var ttsVoice by remember(initial) { mutableStateOf(initial.ttsVoice) }
    var showKey by remember { mutableStateOf(false) }
    var showAdvanced by remember {
        mutableStateOf(
            initial.baseUrl != AiConfig.DEFAULT_BASE_URL ||
                initial.visionModel != AiConfig.DEFAULT_VISION_MODEL ||
                initial.chatModel != AiConfig.DEFAULT_CHAT_MODEL ||
                initial.reasonerModel != AiConfig.DEFAULT_REASONER_MODEL
        )
    }

    fun currentCfg() = AiConfig(
        apiKey = apiKey.trim(),
        baseUrl = baseUrl.trim().ifBlank { AiConfig.DEFAULT_BASE_URL },
        visionModel = visionModel.trim().ifBlank { AiConfig.DEFAULT_VISION_MODEL },
        chatModel = chatModel.trim().ifBlank { AiConfig.DEFAULT_CHAT_MODEL },
        reasonerModel = reasonerModel.trim().ifBlank { AiConfig.DEFAULT_REASONER_MODEL },
        ttsVoice = ttsVoice.ifBlank { AiConfig.DEFAULT_TTS_VOICE }
    )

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.avatar_jingjing),
                    contentDescription = "鲸鲸",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(0.75.dp, palette.border, CircleShape)
                )
                Column {
                    Text("鲸鲸 · DeepSeek 配置", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    Text("密钥仅加密保存在本机，直接连接 DeepSeek", fontSize = 12.sp, color = palette.ink3)
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("DeepSeek API Key") },
                placeholder = { Text("输入以 sk- 开头的密钥") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "显示或隐藏密钥"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("朗读声音", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.ink2)
                AppleSegmentedBar(
                    items = listOf(
                        "stella" to "女声 · Stella",
                        "tide" to "男声 · Tide"
                    ),
                    selectedKey = ttsVoice,
                    onSelect = { ttsVoice = it }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "高级模型设置（默认官方，一般无需修改）",
                    fontSize = 12.5.sp,
                    color = palette.ink2
                )
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.ink3,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("接口地址") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = visionModel,
                            onValueChange = { visionModel = it },
                            label = { Text("识图模型") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = chatModel,
                            onValueChange = { chatModel = it },
                            label = { Text("快速对话模型") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    OutlinedTextField(
                        value = reasonerModel,
                        onValueChange = { reasonerModel = it },
                        label = { Text("深度思考模型") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            if (!testResult.isNullOrBlank()) {
                val ok = testResult.startsWith("连接成功")
                Text(
                    text = testResult,
                    fontSize = 13.sp,
                    color = if (ok) palette.positive else palette.negative
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onTest(currentCfg()) },
                    enabled = !isTesting && apiKey.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isTesting) "测试中..." else "测试连接")
                }
                Button(
                    onClick = { onSave(currentCfg()) },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("保存", fontWeight = FontWeight.SemiBold)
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
