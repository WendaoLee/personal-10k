package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.personal10k.app.data.ai.ConversationSearchHit
import com.personal10k.app.data.ai.UserMemoryBundle
import com.personal10k.app.data.ai.UserMemoryEngine
import com.personal10k.app.data.local.AiSessionEntity
import com.personal10k.app.data.local.UserMemorySnapshotEntity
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
    distillingSessionId: String?,
    isSyncing: Boolean,
    onSearch: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onDistillSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onAddManualMemory: (sectionKey: String, text: String) -> Unit,
    onRemoveManualMemory: (sectionKey: String, entryText: String) -> Unit,
    onRollbackMemory: (Int) -> Unit,
    onSyncNow: () -> Unit,
    onBuildExportText: suspend () -> String,
    onDismiss: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val sheetBg = if (palette.isDark) Color(0xFF0E0E11) else Color.White
    val softFill = if (palette.isDark) Color(0xFF1A1A1F) else Color(0xFFF3F4F6)
    val hairline = if (palette.isDark) Color(0xFF26262C) else Color(0xFFECEEF2)

    var selectedTab by remember { mutableStateOf("history") }
    var searchQuery by remember { mutableStateOf("") }
    var addDialogSectionKey by remember { mutableStateOf<String?>(null) }
    var addDialogText by remember { mutableStateOf("") }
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
                                if (secKey == "milestones") "例如：2026-12-08 完成首次期初结账与资产盘点"
                                else "输入稳定有效的个人财务偏好或归类口径"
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 660.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Top Row: Segmented Tabs + Cloud Sync Trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppleSegmentedBar(
                    items = listOf(
                        "history" to "对话历史 (${sessions.size})",
                        "memory" to "财务记忆"
                    ),
                    selectedKey = selectedTab,
                    onSelect = { selectedTab = it },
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
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (selectedTab == "history") {
                // Local SQLite Linger CJK-bigram Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                            Text("搜索历史对话、保单、对账记录...", fontSize = 14.sp, color = palette.ink3, maxLines = 1)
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

                if (searchQuery.isNotBlank()) {
                    if (searchHits.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("未找到与「$searchQuery」相关的历史对话", fontSize = 14.sp, color = palette.ink3)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(searchHits, key = { it.sessionId }) { hit ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(softFill)
                                        .clickable {
                                            onOpenSession(hit.sessionId)
                                            onDismiss()
                                        }
                                        .padding(13.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hit.title,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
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
                            Text("暂无历史对话，聊天后会自动保存并同步到服务器", fontSize = 13.5.sp, color = palette.ink3)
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
                                                onOpenSession(sess.id)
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
            } else {
                // Tab 2: Finance-Specialized User Memory (5 sections + capacity + snapshots + export)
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
                                        .clickable(enabled = entries.size < sec.limit || sec.key == "milestones") {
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
                }
            }
        }
    }
}
