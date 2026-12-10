package com.personal10k.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.R
import com.personal10k.app.data.ai.PersonalMemoItemDto
import com.personal10k.app.data.ai.PersonalMemoSnapshotDto
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val memoSyncFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@Composable
fun PersonalMemoScreen(
    snapshot: PersonalMemoSnapshotDto?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    var selectedTab by remember { mutableStateOf("memo") }
    var searchQuery by remember { mutableStateOf("") }
    var showClosed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val q = searchQuery.trim().lowercase()
    val filteredOpen = remember(snapshot, q) {
        snapshot?.openItems.orEmpty().filter {
            q.isEmpty() || it.text.lowercase().contains(q) || it.status.lowercase().contains(q)
        }
    }
    val filteredClosed = remember(snapshot, q) {
        snapshot?.closedItems.orEmpty().filter {
            q.isEmpty() || it.text.lowercase().contains(q)
        }
    }
    val filteredProjects = remember(snapshot, q) {
        snapshot?.projectTodos.orEmpty().mapNotNull { g ->
            val items = g.items.filter {
                q.isEmpty() || g.title.lowercase().contains(q) || it.text.lowercase().contains(q) || it.status.lowercase().contains(q)
            }
            if (items.isEmpty()) null else g.copy(items = items)
        }
    }
    val totalProjectTodos = remember(filteredProjects) { filteredProjects.sumOf { it.items.size } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // iOS Navigation Header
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
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.brand_avatar),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(28.dp).clip(CircleShape)
                )
                Text(
                    text = "个人备忘",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink
                )
            }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact Search Field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("搜索备忘录或项目待办…", fontSize = 14.sp, color = palette.ink3)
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
                        Icons.Rounded.Close,
                        contentDescription = "清空",
                        tint = palette.ink3,
                        modifier = Modifier.size(16.dp).clickable { searchQuery = "" }
                    )
                }
            }

            // Segmented Tabs: Memo vs Project Todos
            AppleSegmentedBar(
                items = listOf(
                    "memo" to "备忘录 (${filteredOpen.size})",
                    "projects" to "项目待办 ($totalProjectTodos)"
                ),
                selectedKey = selectedTab,
                onSelect = { selectedTab = it }
            )

            if (snapshot == null || !snapshot.available) {
                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Text(
                        text = if (isLoading) "正在加载个人备忘录…" else "暂无已同步的个人备忘录",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink3
                    )
                }
            } else if (selectedTab == "memo") {
                if (filteredOpen.isEmpty()) {
                    AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                        Text(
                            text = if (q.isNotEmpty()) "未找到匹配待办" else "暂无待办事项",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink3
                        )
                    }
                } else {
                    AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                        filteredOpen.forEachIndexed { idx, item ->
                            MemoTodoRow(item = item, done = false)
                            if (idx < filteredOpen.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 16.dp),
                                    thickness = 0.5.dp,
                                    color = palette.border
                                )
                            }
                        }
                    }
                }

                if (filteredClosed.isNotEmpty()) {
                    AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showClosed = !showClosed }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "已划掉 (${filteredClosed.size})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.ink2
                            )
                            Icon(
                                imageVector = if (showClosed) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = palette.ink3,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (showClosed) {
                            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                            filteredClosed.forEachIndexed { idx, item ->
                                MemoTodoRow(item = item, done = true)
                                if (idx < filteredClosed.lastIndex) {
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
            } else {
                if (filteredProjects.isEmpty()) {
                    AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                        Text(
                            text = if (q.isNotEmpty()) "未找到匹配项目待办" else "暂无项目待办",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink3
                        )
                    }
                } else {
                    filteredProjects.forEach { group ->
                        Column {
                            AppleSectionHeader("${group.title} (${group.items.size})")
                            AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                                group.items.forEachIndexed { idx, item ->
                                    MemoTodoRow(item = item, done = false)
                                    if (idx < group.items.lastIndex) {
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
            }

            if (snapshot != null && snapshot.syncedAt > 0L) {
                val syncTime = remember(snapshot.syncedAt) {
                    Instant.ofEpochMilli(snapshot.syncedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(memoSyncFmt)
                }
                Text(
                    text = "同步于 $syncTime",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ink3,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MemoTodoRow(item: PersonalMemoItemDto, done: Boolean) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (item.status.isNotBlank() && !done) {
            val isConfirm = item.status.startsWith("待确认")
            val badgeColor = if (isConfirm) palette.warn else palette.accent
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor.copy(alpha = 0.12f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = item.status,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor
                )
            }
        }
        Text(
            text = item.text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) palette.ink3 else palette.ink,
            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
            lineHeight = 21.sp
        )
    }
}
