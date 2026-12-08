package com.personal10k.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.ai.AiChatMessage
import com.personal10k.app.data.ai.AiDraftEntry
import com.personal10k.app.data.ai.EncodedImage
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.security.AiConfig
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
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
    isSending: Boolean,
    isTestingConfig: Boolean,
    configTestResult: String?,
    useReasoner: Boolean,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    masked: Boolean,
    onToggleReasoner: () -> Unit,
    onSaveAiConfig: (AiConfig) -> Unit,
    onTestAiConfig: (AiConfig) -> Unit,
    onClearConfigTestResult: () -> Unit,
    onAttachUris: (List<Uri>) -> Unit,
    onRemovePendingImage: (String) -> Unit,
    onSend: (String) -> Unit,
    onUpdateDraft: (msgId: String, updated: AiDraftEntry) -> Unit,
    onCommitDraft: (msgId: String, draft: AiDraftEntry) -> Unit,
    onCommitAllDrafts: (msgId: String) -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var showConfigSheet by remember { mutableStateOf(false) }
    var editingDraftPair by remember { mutableStateOf<Pair<String, AiDraftEntry>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) onAttachUris(uris)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // Clean Apple Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = palette.ink, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = "AI 记账助手",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Toggle DeepSeek Reasoner (R1) vs Standard Chat
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (useReasoner) palette.accentSoft else palette.surface)
                        .clickable(onClick = onToggleReasoner)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = if (useReasoner) palette.accent else palette.ink2,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (useReasoner) "深度思考" else "标准",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (useReasoner) palette.accent else palette.ink2
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (!aiConfig.isConfigured) palette.accentSoft else palette.surface)
                        .clickable { showConfigSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = "配置 API Key",
                        tint = if (!aiConfig.isConfigured) palette.accent else palette.ink2,
                        modifier = Modifier.size(17.dp)
                    )
                }

                if (messages.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .clickable(onClick = onClearChat),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "清空会话",
                            tint = palette.ink2,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.border)

        // Chat Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (aiConfig.isConfigured) "发账单截图或直接对话理账" else "请先配置 DeepSeek API Key",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(18.dp))

                    if (!aiConfig.isConfigured) {
                        Button(
                            onClick = { showConfigSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text("立即配置 API Key", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StarterChip("选择支付/账单截图自动记账") {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            StarterChip("帮我梳理当前资产负债与本月收支") {
                                onSend("帮我梳理一下当前资产负债结构和本月收支情况")
                            }
                            StarterChip("帮我查一下最近流水有没有重复") {
                                onSend("帮我检查最近流水里有没有重复记录或异常金额")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.role == "user") {
                            UserBubble(msg)
                        } else {
                            AssistantBubble(
                                msg = msg,
                                accounts = accounts,
                                masked = masked,
                                onEditDraft = { draft -> editingDraftPair = msg.id to draft },
                                onCommitDraft = { draft -> onCommitDraft(msg.id, draft) },
                                onCommitAll = { onCommitAllDrafts(msg.id) }
                            )
                        }
                    }
                    if (isSending) {
                        item(key = "thinking_row") {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.surface)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text("正在分析账单...", fontSize = 14.sp, color = palette.ink2)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Composer Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .imePadding()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = palette.border)

            if (pendingImages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pendingImages.forEach { img ->
                        Box(modifier = Modifier.size(66.dp)) {
                            Image(
                                bitmap = img.preview.asImageBitmap(),
                                contentDescription = "待识图截图",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(0.5.dp, palette.border, RoundedCornerShape(10.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .clickable { onRemovePendingImage(img.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除", tint = Color.White, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.canvas)
                        .clickable {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = "选择截图",
                        tint = palette.accent,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.canvas)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = if (pendingImages.isNotEmpty()) "补充说明（可选），直接发送识图" else "输入账单问题或贴入消费描述",
                            fontSize = 14.5.sp,
                            color = palette.ink3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(color = palette.ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val canSend = !isSending && (inputText.isNotBlank() || pendingImages.isNotEmpty())
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (canSend) palette.accent else palette.well)
                        .clickable(enabled = canSend) {
                            if (!aiConfig.isConfigured) {
                                showConfigSheet = true
                                return@clickable
                            }
                            val toSend = inputText
                            inputText = ""
                            onSend(toSend)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "发送",
                        tint = if (canSend) Color.White else palette.ink3,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StarterChip(text: String, onClick: () -> Unit) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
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
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        }
        if (msg.text.isNotBlank()) {
            Box(
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                    .background(palette.accent)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(msg.text, fontSize = 14.5.sp, color = Color.White, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    msg: AiChatMessage,
    accounts: List<AccountCacheEntity>,
    masked: Boolean,
    onEditDraft: (AiDraftEntry) -> Unit,
    onCommitDraft: (AiDraftEntry) -> Unit,
    onCommitAll: () -> Unit
) {
    val palette = LocalP10kPalette.current
    var showReasoning by remember(msg.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                    Text("思考过程", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = palette.ink2)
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
                .background(if (msg.isError) palette.negative.copy(alpha = 0.10f) else palette.surface)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = msg.text,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                color = if (msg.isError) palette.negative else palette.ink
            )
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
                    modifier = Modifier.fillMaxWidth().height(46.dp),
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
                    modifier = Modifier.weight(1f).height(40.dp),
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
                    modifier = Modifier.weight(1.3f).height(40.dp),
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
    var showKey by remember { mutableStateOf(false) }

    fun currentCfg() = AiConfig(
        apiKey = apiKey.trim(),
        baseUrl = baseUrl.trim().ifBlank { AiConfig.DEFAULT_BASE_URL },
        visionModel = visionModel.trim().ifBlank { AiConfig.DEFAULT_VISION_MODEL },
        chatModel = chatModel.trim().ifBlank { AiConfig.DEFAULT_CHAT_MODEL },
        reasonerModel = reasonerModel.trim().ifBlank { AiConfig.DEFAULT_REASONER_MODEL }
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
            Text("DeepSeek API 配置", style = MaterialTheme.typography.titleMedium, color = palette.ink)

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
                    label = { Text("对话模型") },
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
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isTesting) "测试中..." else "测试连接")
                }
                Button(
                    onClick = { onSave(currentCfg()) },
                    modifier = Modifier.weight(1f).height(46.dp),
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
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }.padding(horizontal = 14.dp, vertical = 13.dp),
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
                        modifier = Modifier.fillMaxWidth().clickable { pickerMode = "CAT" }.padding(horizontal = 14.dp, vertical = 12.dp),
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
                        modifier = Modifier.fillMaxWidth().clickable { pickerMode = "PAY" }.padding(horizontal = 14.dp, vertical = 12.dp),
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
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("应用修改", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
