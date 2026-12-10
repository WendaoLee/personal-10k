package com.personal10k.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Edit
import com.personal10k.app.data.ai.ConversationSearchHit
import com.personal10k.app.data.ai.UserMemoryBundle
import com.personal10k.app.data.ai.UserMemoryEngine
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.AiSessionFactEntity
import com.personal10k.app.data.local.AiWikiPageEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
import com.personal10k.app.ui.components.MarkdownText
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHistoryMemorySheet(
    activeSessionId: String,
    sessions: List<AiSessionEntity>,
    searchHits: List<ConversationSearchHit>,
    userMemory: UserMemoryBundle,
    snapshots: List<UserMemorySnapshotEntity>,
    facts: List<AiSessionFactEntity>,
    wikiPages: List<AiWikiPageEntity>,
    distillingSessionId: String?,
    isSyncing: Boolean,
    onSearch: (String) -> Unit,
    onNewChat: () -> Unit,
    onJumpToMessage: (sessionId: String, messageId: String?) -> Unit,
    onDistillSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onAddManualMemory: (sectionKey: String, text: String) -> Unit,
    onRemoveManualMemory: (sectionKey: String, entryText: String) -> Unit,
    onRollbackMemory: (Int) -> Unit,
    onAddManualFact: (kind: String, text: String) -> Unit,
    onDeleteFact: (id: String) -> Unit,
    onSaveWikiPage: (pageKey: String, type: String, title: String, summary: String, body: String) -> Unit,
    onDeleteWikiPage: (pageKey: String) -> Unit,
    onSyncNow: () -> Unit,
    onBuildExportText: suspend () -> String,
    onDismiss: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val sheetBg = palette.canvas
    val softFill = palette.surface
    val hairline = palette.border

    var selectedTab by remember { mutableStateOf("history") }
    var searchQuery by remember { mutableStateOf("") }
    var addDialogSectionKey by remember { mutableStateOf<String?>(null) }
    var addDialogText by remember { mutableStateOf("") }
    var showAddFactDialog by remember { mutableStateOf(false) }
    var addFactKind by remember { mutableStateOf("lesson") }
    var addFactText by remember { mutableStateOf("") }
    var viewingWikiPage by remember { mutableStateOf<AiWikiPageEntity?>(null) }
    var editingWikiPage by remember { mutableStateOf<AiWikiPageEntity?>(null) }
    var showNewWikiDialog by remember { mutableStateOf(false) }
    var showSnapshotsDialog by remember { mutableStateOf(false) }
    var exportCopied by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank()) {
            onSearch(searchQuery)
        }
    }

    // Add manual memory dialog
    addDialogSectionKey?.let { secKey ->
        val meta = UserMemoryEngine.SECTION_BY_KEY[secKey]
        AlertDialog(
            onDismissRequest = {
                addDialogSectionKey = null
                addDialogText = ""
            },
            title = { Text("新增记忆 · ${meta?.label ?: secKey}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = addDialogText,
                        onValueChange = { addDialogText = it },
                        placeholder = {
                            Text(
                                when (secKey) {
                                    "milestones" -> "2026-12-08 完成首次期初结账"
                                    "experiences" -> "2026-12-09 股票重估必须用最新市值减账面余额"
                                    "persona" -> "直接说结论，不要重复大段表格"
                                    else -> "输入长期有效的记忆条目"
                                }
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = addDialogText.isNotBlank(),
                    onClick = {
                        onAddManualMemory(secKey, addDialogText)
                        addDialogSectionKey = null
                        addDialogText = ""
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    addDialogSectionKey = null
                    addDialogText = ""
                }) { Text("取消") }
            }
        )
    }

    // Add manual atomic fact dialog
    if (showAddFactDialog) {
        val factKinds = listOf(
            "lesson" to "踩坑教训",
            "experience" to "共同经历",
            "persona" to "相处默契",
            "decision" to "口径决策",
            "event" to "财务事件"
        )
        AlertDialog(
            onDismissRequest = {
                showAddFactDialog = false
                addFactText = ""
            },
            title = { Text("记录经历 / 教训", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        factKinds.forEach { (k, label) ->
                            val selected = addFactKind == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) palette.accentSoft else softFill)
                                    .clickable { addFactKind = k }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) palette.accent else palette.ink2
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = addFactText,
                        onValueChange = { addFactText = it },
                        placeholder = { Text("例如：之前算错朝朝宝利息，以后按单日净值核对") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = addFactText.isNotBlank(),
                    onClick = {
                        onAddManualFact(addFactKind, addFactText)
                        showAddFactDialog = false
                        addFactText = ""
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddFactDialog = false
                    addFactText = ""
                }) { Text("取消") }
            }
        )
    }

    // Full-screen Wiki reader view (consistent with Settings / Big Jingjing full-screen reader)
    viewingWikiPage?.let { page ->
        BackHandler { viewingWikiPage = null }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(sheetBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewingWikiPage = null }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink
                    )
                }
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    editingWikiPage = page
                    viewingWikiPage = null
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑",
                        tint = palette.accent
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = hairline)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (page.summary.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(softFill)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = page.summary,
                            fontSize = 13.sp,
                            color = palette.ink2,
                            lineHeight = 19.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(softFill)
                        .padding(16.dp)
                ) {
                    MarkdownText(
                        markdown = page.body.ifBlank { "_暂无正文_" },
                        textColor = palette.ink,
                        selectable = true
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        return
    }

    // Create / Edit Wiki page dialog
    if (showNewWikiDialog || editingWikiPage != null) {
        val target = editingWikiPage
        var wType by remember(target?.pageKey, showNewWikiDialog) { mutableStateOf(target?.type ?: "topic") }
        var wTitle by remember(target?.pageKey, showNewWikiDialog) { mutableStateOf(target?.title ?: "") }
        var wSummary by remember(target?.pageKey, showNewWikiDialog) { mutableStateOf(target?.summary ?: "") }
        var wBody by remember(target?.pageKey, showNewWikiDialog) { mutableStateOf(target?.body ?: "") }
        val wikiTypes = listOf("topic" to "专题", "project" to "项目", "lesson" to "教训", "persona" to "默契")

        AlertDialog(
            onDismissRequest = {
                showNewWikiDialog = false
                editingWikiPage = null
            },
            title = { Text(if (target == null) "新建 Wiki" else "编辑 Wiki", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        wikiTypes.forEach { (k, label) ->
                            val selected = wType == k
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) palette.accentSoft else softFill)
                                    .clickable { wType = k }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) palette.accent else palette.ink2
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = wTitle,
                        onValueChange = { wTitle = it },
                        placeholder = { Text("标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = wSummary,
                        onValueChange = { wSummary = it },
                        placeholder = { Text("一句话摘要") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = wBody,
                        onValueChange = { wBody = it },
                        placeholder = { Text("Markdown 正文") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = wTitle.isNotBlank() || wBody.isNotBlank(),
                    onClick = {
                        onSaveWikiPage(target?.pageKey ?: "", wType, wTitle, wSummary, wBody)
                        showNewWikiDialog = false
                        editingWikiPage = null
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewWikiDialog = false
                    editingWikiPage = null
                }) { Text("取消") }
            }
        )
    }

    // Rollback snapshots dialog
    if (showSnapshotsDialog) {
        val fmt = remember { DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US) }
        AlertDialog(
            onDismissRequest = { showSnapshotsDialog = false },
            title = { Text("历史记忆版本（最近 30 次）", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                if (snapshots.isEmpty()) {
                    Text("暂无历史版本", fontSize = 14.sp, color = palette.ink2)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(snapshots, key = { it.version }) { snap ->
                            val timeStr = remember(snap.createdAt) {
                                Instant.ofEpochMilli(snap.createdAt)
                                    .atZone(ZoneId.systemDefault())
                                    .format(fmt)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(softFill)
                                    .clickable {
                                        onRollbackMemory(snap.version)
                                        showSnapshotsDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "v${snap.version} · $timeStr",
                                        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                        color = palette.ink
                                    )
                                    if (snap.reason.isNotBlank()) {
                                        Text(snap.reason, fontSize = 12.sp, color = palette.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text(
                                    text = if (snap.version == userMemory.version) "当前" else "恢复",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (snap.version == userMemory.version) palette.ink3 else palette.accent
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSnapshotsDialog = false }) { Text("关闭") }
            }
        )
    }

    // Full-screen iOS Settings-style page (replaces cramped half-screen ModalBottomSheet)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sheetBg)
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding()
    ) {
        // iOS Navigation Bar: Back | Title | Cloud Sync
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.ink
                )
            }
            Text(
                text = "鲸鲸记忆与对话",
                style = MaterialTheme.typography.titleLarge,
                color = palette.ink,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onSyncNow,
                enabled = !isSyncing
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "同步服务器",
                        tint = palette.ink2,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSegmentedBar(
                items = listOf(
                    "history" to "对话 (${sessions.size})",
                    "memory" to "记忆",
                    "wiki" to "Wiki (${wikiPages.size})"
                ),
                selectedKey = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedTab == "history") {
                // Local SQLite message-level Search Bar + compact New Topic pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(softFill)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text("搜索聊天记录，点击直达消息", fontSize = 13.5.sp, color = palette.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空搜索",
                                tint = palette.ink3,
                                modifier = Modifier
                                    .size(17.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .clickable {
                                onNewChat()
                                onDismiss()
                            }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                        Text("新话题", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                    }
                }

                if (searchQuery.isNotBlank()) {
                    if (searchHits.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("未找到与「$searchQuery」相关的消息", fontSize = 14.sp, color = palette.ink3)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(searchHits, key = { "${it.sessionId}_${it.matchedMessageId ?: it.matchedTurnIdx}" }) { hit ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(softFill)
                                        .clickable {
                                            onJumpToMessage(hit.sessionId, hit.matchedMessageId)
                                            onDismiss()
                                        }
                                        .padding(13.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val roleTag = when (hit.matchedRole) {
                                                "user" -> "你"
                                                "assistant" -> "鲸鲸"
                                                else -> null
                                            }
                                            if (roleTag != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (hit.matchedRole == "user") palette.accentSoft else palette.well)
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = roleTag,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (hit.matchedRole == "user") palette.accent else palette.ink2
                                                    )
                                                }
                                            }
                                            Text(
                                                text = hit.title,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = hit.sessionDate,
                                            style = TextStyle(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                            color = palette.ink3
                                        )
                                    }
                                    Text(
                                        text = hit.snippet,
                                        fontSize = 13.sp,
                                        color = palette.ink2,
                                        lineHeight = 18.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (sessions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("暂无对话", fontSize = 13.5.sp, color = palette.ink3)
                        }
                    } else {
                        val grouped = remember(sessions) { sessions.groupBy { it.sessionDate } }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            grouped.forEach { (date, list) ->
                                item(key = "hdr_$date") {
                                    Text(
                                        text = date,
                                        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                        color = palette.ink3,
                                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                    )
                                }
                                items(list, key = { it.id }) { sess ->
                                    val isCurrent = sess.id == activeSessionId
                                    val isDistilling = distillingSessionId == sess.id
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isCurrent) palette.accentSoft.copy(alpha = 0.55f) else softFill)
                                            .border(
                                                width = if (isCurrent) 0.75.dp else 0.5.dp,
                                                color = if (isCurrent) palette.accent.copy(alpha = 0.4f) else hairline,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .clickable {
                                                onJumpToMessage(sess.id, null)
                                                onDismiss()
                                            }
                                            .padding(horizontal = 13.dp, vertical = 11.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = sess.title,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isCurrent) {
                                                Spacer(Modifier.width(6.dp))
                                                Text("当前", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                                            }
                                        }

                                        if (sess.summary.isNotBlank()) {
                                            Text(
                                                text = sess.summary,
                                                fontSize = 12.5.sp,
                                                color = palette.ink2,
                                                lineHeight = 18.sp,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${sess.turnCount} 轮对话" + if (sess.memoryDistilledAt != null) " · 已提取记忆" else "",
                                                fontSize = 11.5.sp,
                                                color = palette.ink3
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable(enabled = distillingSessionId == null) {
                                                            onDistillSession(sess.id)
                                                        }
                                                        .padding(vertical = 2.dp, horizontal = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    if (isDistilling) {
                                                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = palette.accent)
                                                        Text("提取中", fontSize = 12.sp, color = palette.accent)
                                                    } else {
                                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                                                        Text(
                                                            text = if (sess.memoryDistilledAt != null) "更新记忆" else "提取记忆",
                                                            fontSize = 12.sp,
                                                            color = palette.accent,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "删除会话",
                                                    tint = palette.ink3,
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clickable { onDeleteSession(sess.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedTab == "memory") {
                // Tab 2: Core Memory (7 sections including persona & experiences) + Atomic Facts
                val cap = remember(userMemory) { UserMemoryEngine.measureCapacity(userMemory.sections, userMemory.version) }
                val totalEntries = remember(userMemory) { userMemory.sections.values.sumOf { it.size } }
                val progress = (cap.currentBytes.toFloat() / cap.targetBytes.toFloat()).coerceIn(0f, 1f)
                val pct = (progress * 100f).toInt()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(softFill)
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已记住 $totalEntries 条 · 容量 $pct%",
                            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                            color = palette.ink2
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showSnapshotsDialog = true }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                                Text("历史版本", fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.Medium)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        scope.launch {
                                            val exported = onBuildExportText()
                                            clipboard.setText(AnnotatedString(exported))
                                            exportCopied = true
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = palette.ink2, modifier = Modifier.size(13.dp))
                                Text(if (exportCopied) "已复制" else "复制备份", fontSize = 12.sp, color = palette.ink2)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = if (cap.needsCompact) palette.warn else palette.accent,
                        trackColor = hairline
                    )
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(UserMemoryEngine.SECTIONS, key = { it.key }) { sec ->
                        val entries = userMemory.sections[sec.key].orEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(softFill)
                                .border(0.5.dp, hairline, RoundedCornerShape(14.dp))
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${sec.label} (${entries.size}/${sec.limit})",
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = palette.ink
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = entries.size < sec.limit || sec.key == "milestones" || sec.key == "experiences") {
                                            addDialogSectionKey = sec.key
                                            addDialogText = ""
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "添加", tint = palette.accent, modifier = Modifier.size(14.dp))
                                    Text("添加", fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.Medium)
                                }
                            }

                            if (entries.isEmpty()) {
                                Text("暂无记录", fontSize = 12.5.sp, color = palette.ink3)
                            } else {
                                entries.forEachIndexed { i, e ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = e.text,
                                                fontSize = 13.5.sp,
                                                color = palette.ink,
                                                lineHeight = 19.sp
                                            )
                                            if (e.date.isNotBlank()) {
                                                Text(
                                                    text = e.date,
                                                    style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                                    color = palette.ink3
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "删除记忆",
                                            tint = palette.ink3,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(15.dp)
                                                .clickable { onRemoveManualMemory(sec.key, e.text) }
                                        )
                                    }
                                    if (i != entries.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = hairline)
                                    }
                                }
                            }
                        }
                    }

                    // Atomic Session Facts (`session_facts`) card
                    item(key = "facts_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(softFill)
                                .border(0.5.dp, hairline, RoundedCornerShape(14.dp))
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "经历与教训库 (${facts.size})",
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = palette.ink
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            addFactKind = "lesson"
                                            addFactText = ""
                                            showAddFactDialog = true
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "添加", tint = palette.accent, modifier = Modifier.size(14.dp))
                                    Text("添加", fontSize = 12.sp, color = palette.accent, fontWeight = FontWeight.Medium)
                                }
                            }

                            if (facts.isEmpty()) {
                                Text("暂无记录", fontSize = 12.5.sp, color = palette.ink3)
                            } else {
                                val shown = facts.take(40)
                                shown.forEachIndexed { idx, f ->
                                    val (kindLabel, kindColor) = when (f.factKind) {
                                        "lesson" -> "踩坑教训" to palette.negative
                                        "persona" -> "相处默契" to palette.accent
                                        "decision" -> "口径决策" to palette.positive
                                        "event" -> "财务事件" to palette.warn
                                        else -> "共同经历" to palette.ink2
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = kindLabel,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = kindColor
                                                )
                                                Text(
                                                    text = f.factDate,
                                                    style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                                    color = palette.ink3
                                                )
                                            }
                                            Text(
                                                text = f.text,
                                                fontSize = 13.5.sp,
                                                color = palette.ink,
                                                lineHeight = 19.sp
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "删除经历",
                                            tint = palette.ink3,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(15.dp)
                                                .clickable { onDeleteFact(f.id) }
                                        )
                                    }
                                    if (idx != shown.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = hairline)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Tab 3: Structured Wiki (`wiki/index.md` + typed Markdown pages)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${wikiPages.size} 篇专题",
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = palette.ink2
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accentSoft)
                            .clickable { showNewWikiDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                        Text("新建", fontSize = 12.5.sp, color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (wikiPages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无专题 Wiki", fontSize = 13.5.sp, color = palette.ink3)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(wikiPages, key = { it.pageKey }) { page ->
                            val (typeLabel, typeColor) = when (page.type) {
                                "lesson" -> "教训" to palette.negative
                                "project" -> "项目" to palette.positive
                                "persona" -> "默契" to palette.warn
                                else -> "专题" to palette.accent
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(softFill)
                                    .border(0.5.dp, hairline, RoundedCornerShape(14.dp))
                                    .clickable { viewingWikiPage = page }
                                    .padding(horizontal = 13.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(typeColor.copy(alpha = 0.13f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(typeLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = typeColor)
                                    }
                                    Text(
                                        text = page.title,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "编辑",
                                        tint = palette.ink3,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { editingWikiPage = page }
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = palette.ink3,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onDeleteWikiPage(page.pageKey) }
                                    )
                                }
                                if (page.summary.isNotBlank()) {
                                    Text(
                                        text = page.summary,
                                        fontSize = 12.5.sp,
                                        color = palette.ink2,
                                        lineHeight = 18.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
