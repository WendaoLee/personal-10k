package com.personal10k.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.personal10k.app.R
import com.personal10k.app.data.ai.AiChatMessage
import com.personal10k.app.data.ai.AiDraftEntry
import com.personal10k.app.data.ai.AttachedDocument
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.local.AccountCacheEntity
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
    onUpdateDraft: (msgId: String, updated: AiDraftEntry) -> Unit,
    onCommitDraft: (msgId: String, draft: AiDraftEntry) -> Unit,
    onCommitAllDrafts: (msgId: String) -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showConfigSheet by remember { mutableStateOf(false) }
    var showAttachmentTray by remember { mutableStateOf(false) }
    var isVoiceMode by remember { mutableStateOf(false) }
    var isCancellingVoice by remember { mutableStateOf(false) }
    var voiceElapsedSec by remember { mutableIntStateOf(0) }
    var editingDraftPair by remember { mutableStateOf<Pair<String, AiDraftEntry>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Live recording timer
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
        if (success && uri != null) {
            onAttachUris(listOf(uri))
        }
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

    // Modern WeChat/Muse pattern: tapping mic toggles into Hold-to-Talk mode, NEVER starts recording immediately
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

    val lastMsg = messages.lastOrNull()
    val lastMsgLen = (lastMsg?.text?.length ?: 0) + (lastMsg?.reasoning?.length ?: 0)
    LaunchedEffect(messages.size, lastMsgLen) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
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

    val headerLiveStatus = when {
        isRecordingVoice -> if (isCancellingVoice) "松开取消录音" else "正在聆听..."
        isTranscribingVoice -> "正在转写语音..."
        isOcringDoc -> "正在识别文档..."
        isSending -> lastMsg?.statusNote ?: "思考中..."
        speakingMessageId != null -> "正在朗读..."
        !aiConfig.isConfigured -> "点击配置 API Key"
        else -> null
    }
    val isAgentBusy = isSending || isRecordingVoice || isTranscribingVoice || isOcringDoc || speakingMessageId != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // Muse-style Centered Avatar Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Left: Back
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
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

            // Center: Muse-style Jingjing Avatar Anchor (tap to open Agent / API config)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showConfigSheet = true }
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                JingjingAvatar(
                    size = 38.dp,
                    isActive = isAgentBusy,
                    showStatusDot = true,
                    isConfigured = aiConfig.isConfigured
                )
                Text(
                    text = "鲸鲸",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink
                )
                if (!headerLiveStatus.isNullOrBlank()) {
                    Text(
                        text = headerLiveStatus,
                        fontSize = 11.sp,
                        color = if (!aiConfig.isConfigured) palette.warn else palette.accent,
                        maxLines = 1
                    )
                }
            }

            // Right: New Chat & Config
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (messages.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .clickable(enabled = !isSending, onClick = onClearChat),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MapsUgc,
                            contentDescription = "新对话",
                            tint = palette.ink2,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (!aiConfig.isConfigured) palette.accentSoft else palette.surface)
                        .clickable { showConfigSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "模型与配置",
                        tint = if (!aiConfig.isConfigured) palette.accent else palette.ink2,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.border)

        // Chat Viewport + Floating Recording Overlay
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
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    JingjingAvatar(
                        size = 86.dp,
                        isActive = false,
                        showStatusDot = false,
                        isConfigured = aiConfig.isConfigured
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (aiConfig.isConfigured) "你好，我是鲸鲸" else "配置后唤醒鲸鲸",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(22.dp))

                    if (!aiConfig.isConfigured) {
                        Button(
                            onClick = { showConfigSheet = true },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("填写 DeepSeek API Key", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StarterChip(
                                icon = Icons.Rounded.PhotoLibrary,
                                text = "选账单截图自动识单记账"
                            ) {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            StarterChip(
                                icon = Icons.Rounded.MicNone,
                                text = "按住说话 · 语音口述记账"
                            ) {
                                if (!isVoiceMode) toggleVoiceMode()
                            }
                            StarterChip(
                                icon = Icons.Rounded.Description,
                                text = "导入 PDF 账单 / 保单 OCR 解析"
                            ) {
                                docPicker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                            }
                            StarterChip(
                                icon = Icons.Rounded.Language,
                                text = "梳理当前家底、负债与本月收支"
                            ) {
                                onSend("帮我用表格梳理一下当前资产负债结构和本月收支情况")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            UserBubble(msg)
                        } else {
                            AssistantBubble(
                                msg = msg,
                                accounts = accounts,
                                masked = masked,
                                isSpeaking = speakingMessageId == msg.id,
                                isLoadingTts = loadingTtsMessageId == msg.id,
                                onToggleSpeak = { onToggleSpeak(msg.id, msg.text) },
                                onOpenUrl = { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                onEditDraft = { draft -> editingDraftPair = msg.id to draft },
                                onCommitDraft = { draft -> onCommitDraft(msg.id, draft) },
                                onCommitAll = { onCommitAllDrafts(msg.id) }
                            )
                        }
                    }
                }
            }

            // Floating Hold-to-Talk Voice Recording / Transcribing HUD
            androidx.compose.animation.AnimatedVisibility(
                visible = isRecordingVoice || isTranscribingVoice,
                enter = fadeIn(tween(150)) + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(150)) + shrinkVertically(shrinkTowards = Alignment.Bottom),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                val hudBg = when {
                    isTranscribingVoice -> palette.accent
                    isCancellingVoice -> palette.negative
                    else -> palette.ink
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(hudBg.copy(alpha = 0.94f))
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isTranscribingVoice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Text(
                            text = "鲸鲸正在听写语音...",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        val min = voiceElapsedSec / 60
                        val sec = voiceElapsedSec % 60
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", min, sec),
                            style = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White
                        )
                        Text(
                            text = if (isCancellingVoice) "松开手指，取消发送" else "松开发送 · 上滑取消",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }

        // Modern Floating Rounded Composer Card (Muse / DeepSeek / WeChat Standard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(palette.surface)
                    .border(0.75.dp, palette.border, RoundedCornerShape(24.dp))
            ) {
                // Pending Attachments Preview Strip
                if (pendingImages.isNotEmpty() || pendingDocs.isNotEmpty() || isOcringDoc) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        pendingImages.forEach { img ->
                            Box(modifier = Modifier.size(60.dp)) {
                                Image(
                                    bitmap = img.preview.asImageBitmap(),
                                    contentDescription = "待识图截图",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(0.5.dp, palette.border, RoundedCornerShape(12.dp))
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.canvas)
                                    .border(0.5.dp, palette.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text("正在 OCR 解析...", fontSize = 12.sp, color = palette.accent)
                            }
                        }
                    }
                }

                // Main Input Row: [Voice/Keyboard Switch] [TextInput OR Hold-to-Talk Pill] [Send Button]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isVoiceMode) palette.accentSoft else palette.canvas)
                            .clickable(enabled = !isRecordingVoice && !isTranscribingVoice) {
                                toggleVoiceMode()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isVoiceMode) Icons.Rounded.Keyboard else Icons.Rounded.MicNone,
                            contentDescription = if (isVoiceMode) "切换键盘输入" else "切换按住说话",
                            tint = if (isVoiceMode) palette.accent else palette.ink2,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (isVoiceMode) {
                        val cancelThresholdPx = with(density) { 64.dp.toPx() }
                        val latestConfigured by rememberUpdatedState(aiConfig.isConfigured)
                        val latestSending by rememberUpdatedState(isSending || isTranscribingVoice)
                        val latestStart by rememberUpdatedState(onStartVoice)
                        val latestStopAndSend by rememberUpdatedState(onStopVoiceAndSend)
                        val latestCancel by rememberUpdatedState(onCancelVoice)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    when {
                                        isRecordingVoice && isCancellingVoice -> palette.negative.copy(alpha = 0.14f)
                                        isRecordingVoice -> palette.accentSoft
                                        else -> palette.canvas
                                    }
                                )
                                .border(
                                    width = if (isRecordingVoice) 1.dp else 0.5.dp,
                                    color = when {
                                        isRecordingVoice && isCancellingVoice -> palette.negative
                                        isRecordingVoice -> palette.accent
                                        else -> palette.border
                                    },
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (latestSending) return@awaitEachGesture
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

                                        var finishedNormally = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                finishedNormally = true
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
                                        if (finishedNormally && !cancelling) {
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
                                    isTranscribingVoice -> "正在识别语音..."
                                    isRecordingVoice && isCancellingVoice -> "松开取消发送"
                                    isRecordingVoice -> "松开 结束发送"
                                    else -> "按住 说话"
                                },
                                fontSize = 14.5.sp,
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
                                .weight(1f)
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = if (pendingImages.isNotEmpty() || pendingDocs.isNotEmpty()) {
                                        "补充说明（可选），直接发送"
                                    } else {
                                        "发消息、贴账单或问鲸鲸..."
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

                    val canSend = !isSending && !isTranscribingVoice && !isRecordingVoice &&
                        (inputText.isNotBlank() || pendingImages.isNotEmpty() || pendingDocs.isNotEmpty())

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) palette.accent else palette.canvas)
                            .clickable(enabled = canSend) {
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
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "发送",
                                tint = if (canSend) Color.White else palette.ink3,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Compact Sub-Toolbar Row: [Unified + Attachment] [深度思考] [联网搜索]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val plusRotation by animateFloatAsState(
                        targetValue = if (showAttachmentTray) 45f else 0f,
                        animationSpec = tween(180),
                        label = "plusRot"
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (showAttachmentTray) palette.accentSoft else palette.canvas)
                            .clickable(enabled = !isRecordingVoice) {
                                showAttachmentTray = !showAttachmentTray
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "添加附件",
                            tint = if (showAttachmentTray) palette.accent else palette.ink2,
                            modifier = Modifier
                                .size(19.dp)
                                .rotate(plusRotation)
                        )
                    }

                    ModeToggleChip(
                        icon = Icons.Rounded.Psychology,
                        label = "深度思考",
                        active = useReasoner,
                        onClick = onToggleReasoner
                    )

                    ModeToggleChip(
                        icon = Icons.Rounded.Language,
                        label = "联网搜索",
                        active = webSearchEnabled,
                        onClick = onToggleWebSearch
                    )
                }
            }

            // Unified Expandable Attachment Tray (Photos + Camera + PDF/DOCX OCR)
            AnimatedVisibility(
                visible = showAttachmentTray,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachmentTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "账单截图",
                        tint = palette.accent,
                        bg = palette.accentSoft,
                        modifier = Modifier.weight(1f)
                    ) {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    AttachmentTile(
                        icon = Icons.Rounded.PhotoCamera,
                        label = "拍摄小票",
                        tint = palette.positive,
                        bg = palette.positive.copy(alpha = 0.14f),
                        modifier = Modifier.weight(1f)
                    ) {
                        triggerCamera()
                    }
                    AttachmentTile(
                        icon = Icons.Rounded.Description,
                        label = "PDF / 文档",
                        tint = Color(0xFF7C3AED),
                        bg = Color(0xFF7C3AED).copy(alpha = 0.12f),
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
private fun JingjingAvatar(
    size: Dp,
    isActive: Boolean,
    showStatusDot: Boolean,
    isConfigured: Boolean
) {
    val palette = LocalP10kPalette.current
    val pulseAlpha = if (isActive) {
        val transition = rememberInfiniteTransition(label = "avatarPulse")
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "ringAlpha"
        ).value
    } else 0f

    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size + if (isActive) 6.dp else 4.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) palette.accent.copy(alpha = pulseAlpha * 0.25f)
                    else palette.accent.copy(alpha = 0.10f)
                )
                .then(
                    if (isActive) {
                        Modifier.border(1.5.dp, palette.accent.copy(alpha = pulseAlpha), CircleShape)
                    } else {
                        Modifier.border(0.75.dp, palette.border, CircleShape)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.avatar_jingjing),
                contentDescription = "鲸鲸头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
        if (showStatusDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(palette.canvas)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (isConfigured) palette.positive else palette.warn)
            )
        }
    }
}

@Composable
private fun ModeToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) palette.accentSoft else palette.canvas)
            .border(
                width = 0.5.dp,
                color = if (active) palette.accent.copy(alpha = 0.45f) else palette.border,
                shape = RoundedCornerShape(999.dp)
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) palette.accent else palette.ink2,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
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
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(0.5.dp, palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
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
private fun StarterChip(icon: ImageVector, text: String, onClick: () -> Unit) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .border(0.5.dp, palette.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
        }
        Text(text, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = palette.ink, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun UserBubble(msg: AiChatMessage) {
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
                            .size(96.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                            .background(palette.accentSoft)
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
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(palette.accent)
                    .padding(horizontal = 15.dp, vertical = 10.dp)
            ) {
                Text(msg.text, fontSize = 15.sp, color = Color.White, lineHeight = 21.5.sp)
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    msg: AiChatMessage,
    accounts: List<AccountCacheEntity>,
    masked: Boolean,
    isSpeaking: Boolean,
    isLoadingTts: Boolean,
    onToggleSpeak: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onEditDraft: (AiDraftEntry) -> Unit,
    onCommitDraft: (AiDraftEntry) -> Unit,
    onCommitAll: () -> Unit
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Muse-style Assistant Row Header with Jingjing Avatar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.avatar_jingjing),
                contentDescription = "鲸鲸",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .border(0.5.dp, palette.border, CircleShape)
            )
            Text(
                text = "鲸鲸",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink2
            )
            if (msg.isStreaming && !msg.statusNote.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.6.dp,
                        color = palette.accent
                    )
                    Text(
                        text = msg.statusNote,
                        fontSize = 11.5.sp,
                        color = palette.accent,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (!msg.reasoning.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceAlt)
                    .clickable { showReasoning = !showReasoning }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (msg.isStreaming && msg.text.isBlank()) "深度思考中..." else "思考过程",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.ink2
                    )
                    Icon(
                        imageVector = if (showReasoning) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = palette.ink2,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (showReasoning) {
                    Spacer(Modifier.height(6.dp))
                    Text(msg.reasoning, fontSize = 12.5.sp, color = palette.ink2, lineHeight = 18.sp)
                }
            }
        }

        // Main Editorial Markdown Card
        if (msg.text.isNotBlank() || msg.citations.isNotEmpty() || (msg.isStreaming && msg.reasoning.isNullOrBlank())) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (msg.isError) palette.negative.copy(alpha = 0.10f) else palette.surface)
                    .border(
                        width = 0.5.dp,
                        color = if (msg.isError) palette.negative.copy(alpha = 0.30f) else palette.border,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 15.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (msg.text.isNotBlank()) {
                    if (msg.isError) {
                        Text(
                            text = msg.text,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            color = palette.negative
                        )
                    } else {
                        MarkdownText(
                            markdown = msg.text,
                            textColor = palette.ink,
                            selectable = !msg.isStreaming,
                            onOpenUrl = onOpenUrl
                        )
                    }
                } else if (msg.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = palette.accent)
                        Text(
                            text = msg.statusNote ?: "正在生成...",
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
                                    .background(palette.canvas)
                                    .border(0.5.dp, palette.border, RoundedCornerShape(999.dp))
                                    .clickable { onOpenUrl(cit.url) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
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

                // Clean Action Footer (Copy + TTS Speak)
                if (!msg.isStreaming && !msg.isError && msg.text.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.canvas)
                                .clickable {
                                    clipboard.setText(AnnotatedString(msg.text))
                                    copiedJustNow = true
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedJustNow) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = "复制",
                                tint = if (copiedJustNow) palette.positive else palette.ink2,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (copiedJustNow) "已复制" else "复制",
                                fontSize = 11.5.sp,
                                color = if (copiedJustNow) palette.positive else palette.ink2
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isSpeaking) palette.accentSoft else palette.canvas)
                                .clickable(enabled = !isLoadingTts, onClick = onToggleSpeak)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isLoadingTts) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = palette.accent)
                                Text("合成中", fontSize = 11.5.sp, color = palette.accent)
                            } else {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.VolumeUp,
                                    contentDescription = if (isSpeaking) "停止朗读" else "语音朗读",
                                    tint = if (isSpeaking) palette.accent else palette.ink2,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isSpeaking) "停止" else "朗读",
                                    fontSize = 11.5.sp,
                                    color = if (isSpeaking) palette.accent else palette.ink2
                                )
                            }
                        }
                    }
                }
            }
        }

        if (msg.drafts.isNotEmpty()) {
            val accNameMap = remember(accounts) {
                accounts.associate {
                    it.account to it.name.substringBefore("（").substringBefore("(").trim().ifEmpty { it.name }
                }
            }
            val accRowMap = remember(accounts) { accounts.associate { it.account to it.row } }

            msg.drafts.forEach { d ->
                AiDraftCard(
                    draft = d,
                    catName = accNameMap[d.category] ?: d.category.substringAfterLast(':'),
                    payName = accNameMap[d.payAccount] ?: d.payAccount.substringAfterLast(':'),
                    payRow = accRowMap[d.payAccount].orEmpty(),
                    masked = masked,
                    onEdit = { onEditDraft(d) },
                    onCommit = { onCommitDraft(d) }
                )
            }

            val pendingCount = msg.drafts.count { !it.committed && it.frozenWarning == null }
            if (msg.drafts.size >= 2 && pendingCount >= 2) {
                Button(
                    onClick = onCommitAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("全部确认入账 ($pendingCount 笔)", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AiDraftCard(
    draft: AiDraftEntry,
    catName: String,
    payName: String,
    payRow: String,
    masked: Boolean,
    onEdit: () -> Unit,
    onCommit: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val typeLabel = when (draft.type) {
        "income" -> "收入"
        "transfer" -> "转账"
        "debt_repay" -> "还债"
        "reimburse_pay" -> "报销垫付"
        "reimburse_get" -> "报销回款"
        "mtm_stock" -> "股票重估"
        "mtm_ins" -> "保单重估"
        else -> "支出"
    }
    val signedAmt = if (draft.type == "expense") -abs(draft.amount) else draft.amount
    val amtColor = when (draft.type) {
        "income", "reimburse_get" -> palette.positive
        "expense" -> palette.ink
        else -> palette.accent
    }

    AppleCard(cornerRadius = 16.dp, padding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccountBadge(
                account = draft.payAccount.ifBlank { draft.category },
                name = payName.ifBlank { catName },
                row = payRow,
                size = 34.dp,
                cornerRadius = 9.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = listOf(draft.payee, draft.memo).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { typeLabel },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(draft.date, typeLabel, catName.takeIf { it.isNotBlank() }, payName.takeIf { it.isNotBlank() })
                        .filterNotNull()
                        .joinToString(" · "),
                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                    color = palette.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = MoneyFmt.amount(signedAmt, masked = masked, signed = draft.type in setOf("income", "expense", "mtm_stock", "mtm_ins")),
                style = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = amtColor
            )
        }

        if (draft.duplicateHint != null || draft.frozenWarning != null) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.frozenWarning?.let {
                    Text(it, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.negative)
                }
                draft.duplicateHint?.let {
                    Text(it, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.warn)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (draft.committed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.positive.copy(alpha = 0.12f))
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.positive, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("已确认入账", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = palette.positive)
                }
            } else {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("修改", fontSize = 13.5.sp)
                }
                Button(
                    onClick = onCommit,
                    enabled = draft.frozenWarning == null,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(40.dp),
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) {
                    Text("确认入账", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("本机 Keystore 加密存储，直连官方接口", fontSize = 12.sp, color = palette.ink3)
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("DeepSeek API Key") },
                placeholder = { Text("sk-...") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "显示或隐藏 Key"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("语音朗读音色 (TTS)", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.ink2)
                AppleSegmentedBar(
                    items = listOf(
                        "stella" to "女声 (Stella)",
                        "tide" to "男声 (Tide)"
                    ),
                    selectedKey = ttsVoice,
                    onSelect = { ttsVoice = it }
                )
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
                Text(if (mode == "CAT") "选择科目" else "选择账户", style = MaterialTheme.typography.titleMedium, color = palette.ink)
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
            Text("修改草稿", style = MaterialTheme.typography.titleMedium, color = palette.ink)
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
                        Text("科目", fontSize = 14.sp, color = palette.ink2)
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
                        Text("账户", fontSize = 14.sp, color = palette.ink2)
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
