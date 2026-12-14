package com.personal10k.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.R
import com.personal10k.app.data.ai.HubHealthDto
import com.personal10k.app.data.ai.HubMemorySnapshotDto
import com.personal10k.app.data.ai.HubMessageDto
import com.personal10k.app.data.ai.HubNotificationHelper
import com.personal10k.app.data.ai.HubWikiBriefDto
import com.personal10k.app.ui.components.BigJingjingPetAvatar
import com.personal10k.app.ui.components.JingjingState
import com.personal10k.app.ui.components.MarkdownText
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val hubHubTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun friendlyHubSectionLabel(rawKey: String): String {
    val (prefix, key) = if (rawKey.contains("·")) {
        rawKey.substringBefore("·") to rawKey.substringAfter("·")
    } else "" to rawKey
    val mapped = when (key) {
        "self_cognition" -> "自我认知与观点"
        "persona" -> "人格与相处默契"
        "experiences" -> "经历与教训"
        "profile" -> "个人状态"
        "projects_and_focus" -> "核心项目"
        "devices_and_rules" -> "多端规则"
        "goals", "goals_and_risk" -> "目标与风险"
        "accounts_and_rules" -> "账户与口径"
        "income_and_career" -> "收入与职业"
        "milestones" -> "关键节点"
        else -> key
    }
    return if (prefix.isNotEmpty()) "$prefix · $mapped" else mapped
}

@Composable
fun BigJingjingHubScreen(
    health: HubHealthDto?,
    memorySnapshot: HubMemorySnapshotDto?,
    proactiveMessages: List<HubMessageDto> = emptyList(),
    unreadProactiveCount: Int = 0,
    isLoadingProactive: Boolean = false,
    realtimeBgEnabled: Boolean = false,
    initialTab: String = "proactive",
    isLoading: Boolean,
    isReflecting: Boolean,
    isRunningSelfTask: Boolean = false,
    onRefresh: () -> Unit,
    onLoadProactive: () -> Unit = {},
    onMarkProactiveRead: (Long) -> Unit = {},
    onMarkAllProactiveRead: () -> Unit = {},
    onJumpToProactiveInChat: (Long) -> Unit = {},
    onToggleRealtimeBg: (Boolean) -> Unit = {},
    onCancelReminder: (String) -> Unit = {},
    onTriggerReflect: () -> Unit,
    onRunSelfTask: (String) -> Unit = {},
    onSendTestPush: () -> Unit,
    onSwitchToLittle: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var proactiveFilter by remember { mutableStateOf("all") }
    var expandedProactiveIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var readingWiki by remember { mutableStateOf<HubWikiBriefDto?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            HubNotificationHelper.ensureChannels(context)
            onToggleRealtimeBg(true)
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
        onLoadProactive()
    }

    if (readingWiki != null) {
        val page = readingWiki!!
        BackHandler { readingWiki = null }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { readingWiki = null }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink
                    )
                }
                Text(
                    text = page.title.ifBlank { page.pageKey },
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 16.dp)
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (page.summary.isNotBlank()) {
                    AppleCard(cornerRadius = 16.dp, padding = 14.dp) {
                        Text(
                            text = page.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink2
                        )
                    }
                }
                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    MarkdownText(
                        markdown = page.body.ifBlank { page.summary.ifBlank { "暂无正文内容" } },
                        textColor = palette.ink
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // iOS-style Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = palette.ink
                )
            }
            Text(
                text = "大鲸鲸",
                style = MaterialTheme.typography.titleLarge,
                color = palette.ink,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefresh, enabled = !isLoading) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = palette.ink2)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile Card (matching Settings screen Apple ID card)
            AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BigJingjingPetAvatar(
                        state = if (health != null && !health.ok) JingjingState.BLOCKED else JingjingState.IDLE,
                        size = 64.dp,
                        interactive = true
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("大鲸鲸", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                        val statusText = when {
                            health == null -> "正在连接云端…"
                            health.ok && health.agyInstalled -> buildString {
                                append("云端在线")
                                if (health.lastReflectionDate.isNotBlank()) {
                                    append(" · 自省 ")
                                    append(health.lastReflectionDate)
                                }
                            }
                            else -> "云端异常"
                        }
                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                    }
                }
            }

            // Quick Actions Group (iOS Settings row style)
            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                HubSettingActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    tint = palette.indigo,
                    title = if (isReflecting) "正在静心自省…" else "立即自我认知沉淀",
                    trailing = if (isReflecting) null else health?.lastReflectionDate?.takeIf { it.isNotBlank() },
                    busy = isReflecting,
                    onClick = { if (!isReflecting) onTriggerReflect() }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = palette.border)
                HubSettingActionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = palette.accent,
                    title = "测试手机主动推送",
                    onClick = onSendTestPush
                )
                HorizontalDivider(modifier = Modifier.padding(start = 52.dp), thickness = 0.5.dp, color = palette.border)
                HubSettingActionRow(
                    icon = Icons.Rounded.SwapHoriz,
                    tint = palette.teal,
                    title = "切换回鲸鲸",
                    onClick = onSwitchToLittle
                )
            }

            // Segmented Tabs for Proactive / Memory / Wiki / Activity
            val proactiveTabLabel = if (unreadProactiveCount > 0) "推送 ($unreadProactiveCount)" else "推送"
            AppleSegmentedBar(
                items = listOf(
                    "proactive" to proactiveTabLabel,
                    "memory" to "记忆",
                    "wiki" to "Wiki",
                    "activity" to "动态"
                ),
                selectedKey = selectedTab,
                onSelect = { tab ->
                    selectedTab = tab
                    if (tab == "proactive") onLoadProactive()
                }
            )

            when (selectedTab) {
                "proactive" -> {
                    val hasNotifPerm = HubNotificationHelper.hasNotificationPermission(context)
                    AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !hasNotifPerm -> palette.negative
                                                realtimeBgEnabled -> palette.positive
                                                else -> palette.ink3
                                            }
                                        )
                                )
                                Text(
                                    text = if (hasNotifPerm) "后台实时通道" else "通知权限未开启",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.ink
                                )
                            }
                            Switch(
                                checked = realtimeBgEnabled && hasNotifPerm,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onToggleRealtimeBg(enable)
                                    }
                                }
                            )
                        }
                    }

                    val filtered = remember(proactiveMessages, proactiveFilter) {
                        if (proactiveFilter == "unread") proactiveMessages.filter { it.readAt == null }
                        else proactiveMessages
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("all" to "全部 (${proactiveMessages.size})", "unread" to "未读 ($unreadProactiveCount)").forEach { (key, label) ->
                                val active = proactiveFilter == key
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) palette.accent else palette.ink3,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (active) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
                                        .clickable { proactiveFilter = key }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (unreadProactiveCount > 0) {
                            Text(
                                text = "全部已读",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.teal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onMarkAllProactiveRead() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isLoadingProactive && filtered.isEmpty()) {
                        AppleCard(cornerRadius = 18.dp, padding = 20.dp) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Text("正在同步推送记录…", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                            }
                        }
                    } else if (filtered.isEmpty()) {
                        AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                            Text(
                                text = if (proactiveFilter == "unread") "暂无未读推送" else "暂无主动推送记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.ink3
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { item ->
                                val isUnread = item.readAt == null
                                val expanded = item.id in expandedProactiveIds
                                val timeStr = remember(item.createdAt) {
                                    if (item.createdAt <= 0L) ""
                                    else Instant.ofEpochMilli(item.createdAt)
                                        .atZone(ZoneId.systemDefault())
                                        .format(hubHubTimeFmt)
                                }
                                AppleCard(
                                    cornerRadius = 18.dp,
                                    padding = 0.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isUnread) Modifier.border(
                                                    0.8.dp,
                                                    palette.teal.copy(alpha = 0.45f),
                                                    RoundedCornerShape(18.dp)
                                                ) else Modifier
                                            )
                                            .clickable {
                                                expandedProactiveIds = if (expanded) {
                                                    expandedProactiveIds - item.id
                                                } else {
                                                    expandedProactiveIds + item.id
                                                }
                                                if (isUnread) onMarkProactiveRead(item.id)
                                            }
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                                if (isUnread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(palette.teal)
                                                    )
                                                }
                                                Text(
                                                    text = item.title.ifBlank { item.sourceLabel.ifBlank { "主动推送" } },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = palette.ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (timeStr.isNotEmpty()) {
                                                Text(timeStr, style = MaterialTheme.typography.labelSmall, color = palette.ink3)
                                            }
                                        }
                                        if (expanded) {
                                            MarkdownText(markdown = item.text, textColor = palette.ink)
                                        } else {
                                            Text(
                                                text = item.text.replace(Regex("[*#`>]"), "").replace("\n", " "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.ink2,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isUnread) {
                                                Text(
                                                    text = "标已读",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.ink3,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { onMarkProactiveRead(item.id) }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                            }
                                            Text(
                                                text = "在对话中定位",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.accent,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(palette.accent.copy(alpha = 0.11f))
                                                    .clickable { onJumpToProactiveInChat(item.id) }
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "memory" -> {
                    val sections = memorySnapshot?.sections.orEmpty()
                    if (sections.isEmpty()) {
                        AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                            Text("暂无云端记忆", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                        }
                    } else {
                        sections.forEach { (secKey, entries) ->
                            Column {
                                AppleSectionHeader(friendlyHubSectionLabel(secKey))
                                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                    entries.forEachIndexed { idx, item ->
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.ink,
                                            lineHeight = 21.sp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                        )
                                        if (idx < entries.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 16.dp),
                                                thickness = 0.5.dp,
                                                color = palette.border
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val facts = memorySnapshot?.facts.orEmpty()
                    if (facts.isNotEmpty()) {
                        Column {
                            AppleSectionHeader("经历与认知事实 (${facts.size})")
                            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                facts.forEachIndexed { idx, f ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = listOf(f.date, f.kind).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.ink3
                                        )
                                        Text(
                                            text = f.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.ink
                                        )
                                    }
                                    if (idx < facts.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 16.dp),
                                            thickness = 0.5.dp,
                                            color = palette.border
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                "wiki" -> {
                    val wikis = memorySnapshot?.wikiPages.orEmpty()
                    if (wikis.isEmpty()) {
                        AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                            Text("暂无专题 Wiki", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                        }
                    } else {
                        AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                            wikis.forEachIndexed { idx, w ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { readingWiki = w }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = w.title.ifBlank { w.pageKey },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (w.summary.isNotBlank()) {
                                            Text(
                                                text = w.summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.ink2,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = palette.ink3,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (idx < wikis.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 16.dp),
                                        thickness = 0.5.dp,
                                        color = palette.border
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Online status of peer companions (Aji / Little Jingjing)
                    val peers = memorySnapshot?.peers.orEmpty()
                    if (peers.isNotEmpty()) {
                        Column {
                            AppleSectionHeader("跨端搭档")
                            AppleCard(cornerRadius = 18.dp, padding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    listOf("aji" to "阿霁（本机）", "little_jingjing" to "小鲸鲸（手机）").forEach { (pid, label) ->
                                        val online = peers[pid]?.online == true
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (online) palette.positive.copy(alpha = 0.11f) else palette.well)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (online) palette.positive else palette.ink3)
                                            )
                                            Text(
                                                text = "$label · ${if (online) "在线" else "离线"}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (online) palette.positive else palette.ink2,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Big Jingjing's own autonomous self-tasks (free-will schedule)
                    val selfTasks = memorySnapshot?.selfTasks.orEmpty()
                    if (selfTasks.isNotEmpty()) {
                        Column {
                            AppleSectionHeader("大鲸鲸的自主日程 (${selfTasks.size})")
                            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                selfTasks.forEachIndexed { idx, t ->
                                    val scheduleLabel = when (t.scheduleType) {
                                        "daily" -> "每天 ${t.scheduleValue}"
                                        "interval_hours" -> "每 ${t.scheduleValue} 小时"
                                        else -> "单次"
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = t.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = palette.ink
                                                )
                                                Text(
                                                    text = "$scheduleLabel · ${if (t.status == "active") "启用" else t.status}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.accent
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRunSelfTask(t.id) },
                                                enabled = !isRunningSelfTask,
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                if (isRunningSelfTask) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                                } else {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "立即执行", tint = palette.accent, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                        Text(t.intent, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                                        if (t.lastOutcome.isNotBlank()) {
                                            Text(
                                                text = "上次心得：${t.lastOutcome}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.ink3,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (idx < selfTasks.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = palette.border)
                                    }
                                }
                            }
                        }
                    }

                    val reminders = memorySnapshot?.reminders.orEmpty()
                    if (reminders.isNotEmpty()) {
                        Column {
                            AppleSectionHeader("定时提醒 (${reminders.size})")
                            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                reminders.forEachIndexed { idx, r ->
                                    val timeStr = remember(r.triggerAt) {
                                        if (r.triggerAt <= 0L) ""
                                        else Instant.ofEpochMilli(r.triggerAt)
                                            .atZone(ZoneId.systemDefault())
                                            .format(hubHubTimeFmt)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(r.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = palette.ink)
                                                Text(
                                                    text = listOf(timeStr, r.repeatRule).filter { it.isNotBlank() }.joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.accent
                                                )
                                            }
                                            IconButton(
                                                onClick = { onCancelReminder(r.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "取消提醒",
                                                    tint = palette.ink3,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (r.message.isNotBlank()) {
                                            Text(r.message, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                                        }
                                    }
                                    if (idx < reminders.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = palette.border)
                                    }
                                }
                            }
                        }
                    }

                    val contexts = memorySnapshot?.recentContexts.orEmpty()
                    Column {
                        AppleSectionHeader("跨端上下文 (${contexts.size})")
                        if (contexts.isEmpty()) {
                            AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                                Text("暂无跨端同步记录", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                            }
                        } else {
                            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                contexts.forEachIndexed { idx, c ->
                                    val timeStr = remember(c.createdAt) {
                                        if (c.createdAt <= 0L) ""
                                        else Instant.ofEpochMilli(c.createdAt)
                                            .atZone(ZoneId.systemDefault())
                                            .format(hubHubTimeFmt)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = listOf(c.sourceDevice, c.sourceAgent).filter { it.isNotBlank() }.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.accent
                                            )
                                            if (timeStr.isNotEmpty()) {
                                                Text(timeStr, style = MaterialTheme.typography.labelSmall, color = palette.ink3)
                                            }
                                        }
                                        if (c.topic.isNotBlank()) {
                                            Text(c.topic, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = palette.ink)
                                        }
                                        Text(c.summary, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                                    }
                                    if (idx < contexts.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = palette.border)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HubSettingActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    trailing: String? = null,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = tint)
        } else {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.ink,
            modifier = Modifier.weight(1f)
        )
        if (!trailing.isNullOrBlank()) {
            Text(trailing, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(20.dp))
    }
}
