package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.EntrySyncStatus
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    unsynced: List<PendingEntryEntity>,
    syncedTxs: List<SyncedTxEntity>,
    masked: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onDeleteUnsynced: (String) -> Unit,
    onRetryRejected: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    var query by remember { mutableStateOf("") }
    var inspectedTx by remember { mutableStateOf<SyncedTxEntity?>(null) }
    var inspectedPending by remember { mutableStateOf<PendingEntryEntity?>(null) }

    val filteredSynced = remember(syncedTxs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) syncedTxs
        else syncedTxs.filter { tx ->
            tx.payee.lowercase().contains(q) ||
                tx.narration.lowercase().contains(q) ||
                tx.primaryName.lowercase().contains(q) ||
                tx.counterName.lowercase().contains(q) ||
                tx.date.contains(q)
        }
    }

    // Group synced ledger cleanly by date (preserving newest-first order)
    val groupedByDate = remember(filteredSynced) {
        filteredSynced.groupBy { it.date }.entries.toList()
    }

    // Apple Wallet Transaction Detail Sheet (Double-entry DR/CR breakdown!)
    inspectedTx?.let { tx ->
        ModalBottomSheet(
            onDismissRequest = { inspectedTx = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            val title = when {
                tx.payee.isNotBlank() && tx.narration.isNotBlank() -> "${tx.payee} · ${tx.narration}"
                tx.narration.isNotBlank() -> tx.narration
                else -> tx.payee.ifBlank { tx.primaryName }
            }
            val signedAmt = when (tx.direction) {
                "expense" -> -tx.amount
                else -> tx.amount
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = MoneyFmt.amount(signedAmt, masked = masked, signed = tx.direction in setOf("income", "expense", "oci")),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.0).sp,
                    fontFamily = FontFamily.Monospace,
                    color = when (tx.direction) {
                        "income" -> palette.positive
                        "expense" -> palette.ink
                        else -> palette.accent
                    }
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    Spacer(Modifier.height(2.dp))
                    Text("${tx.date} · ${tx.id}", style = MaterialTheme.typography.labelSmall, color = palette.ink3)
                }

                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Text("复式分录明细 (DR / CR)", style = MaterialTheme.typography.labelMedium, color = palette.ink2)
                    Spacer(Modifier.height(10.dp))
                    PostingLine("借方 DR", tx.primaryName, tx.primaryAccount, MoneyFmt.amount(tx.amount, masked), palette.accent)
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(10.dp))
                    PostingLine("贷方 CR", tx.counterName, tx.counterAccount, MoneyFmt.amount(-tx.amount, masked), palette.ink2)
                }
            }
        }
    }

    // Pending Draft Action Sheet (prevents accidental tap-to-delete!)
    inspectedPending?.let { item ->
        val isRejected = item.status == EntrySyncStatus.REJECTED
        ModalBottomSheet(
            onDismissRequest = { inspectedPending = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isRejected) "同步校验未通过" else "本机待同步记录",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isRejected) palette.negative else palette.ink
                )
                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Text(
                        text = if (item.payee.isNotBlank()) "${item.payee} · ${item.memo}" else item.memo,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${item.date} · ${MoneyFmt.amount(item.amount, masked)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.ink2
                    )
                    if (!item.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = palette.negative)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            inspectedPending = null
                            if (isRejected) onRetryRejected(item.clientId) else onSyncNow()
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (isRejected) "重试同步" else "立即上传")
                    }
                    OutlinedButton(
                        onClick = {
                            inspectedPending = null
                            onDeleteUnsynced(item.clientId)
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.negative)
                    ) {
                        Text("删除草稿")
                    }
                }
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onSyncNow,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // iOS Spotlight Search Pill
            item(key = "search_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (palette.isDark) palette.surface else palette.well.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("搜索商户、备注或科目", style = MaterialTheme.typography.bodyMedium, color = palette.ink3)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.ink, fontSize = 15.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Cancel,
                            contentDescription = "清空",
                            tint = palette.ink3,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { query = "" }
                        )
                    }
                }
            }

            // Local Unsynced Queue
            if (unsynced.isNotEmpty()) {
                item(key = "unsynced_section") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("待同步（${unsynced.size} 笔）", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = palette.ink2)
                        TextButton(onClick = onSyncNow, enabled = !isSyncing) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (isSyncing) "同步中" else "立即上传")
                        }
                    }
                    AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                        unsynced.forEachIndexed { idx, item ->
                            val isRejected = item.status == EntrySyncStatus.REJECTED
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { inspectedPending = item }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isRejected) palette.negative else palette.warn)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (item.payee.isNotBlank()) "${item.payee} · ${item.memo}" else item.memo,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isRejected) "校验失败 · 轻点处理" else "${item.date} · 待上传",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRejected) palette.negative else palette.ink3
                                    )
                                }
                                Text(
                                    text = MoneyFmt.amount(item.amount, masked),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isRejected) palette.negative else palette.warn
                                )
                            }
                            if (idx != unsynced.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 32.dp), thickness = 0.5.dp, color = palette.border)
                            }
                        }
                    }
                }
            }

            if (groupedByDate.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (syncedTxs.isEmpty()) "下拉刷新拉取服务器流水" else "没有找到匹配的交易",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ink3
                        )
                    }
                }
            } else {
                groupedByDate.forEach { (dateStr, dayList) ->
                    item(key = "day_$dateStr") {
                        AppleSectionHeader(
                            text = friendlyDateLabel(dateStr),
                            trailing = "${dayList.size} 笔"
                        )
                        AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                            dayList.forEachIndexed { idx, tx ->
                                WalletTxRow(
                                    tx = tx,
                                    masked = masked,
                                    onClick = { inspectedTx = tx }
                                )
                                if (idx != dayList.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 58.dp),
                                        thickness = 0.5.dp,
                                        color = palette.border
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_pad") { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun PostingLine(
    side: String,
    name: String,
    code: String,
    amt: String,
    sideColor: androidx.compose.ui.graphics.Color
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(side, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = sideColor)
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.ink)
            }
            Text(code, style = MaterialTheme.typography.labelSmall, color = palette.ink3)
        }
        Text(amt, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = palette.ink)
    }
}

@Composable
private fun WalletTxRow(
    tx: SyncedTxEntity,
    masked: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val title = when {
        tx.payee.isNotBlank() && tx.narration.isNotBlank() -> "${tx.payee} · ${tx.narration}"
        tx.narration.isNotBlank() -> tx.narration
        else -> tx.payee.ifBlank { tx.primaryName }
    }

    val (icon, iconTint, amtColor, signedVal) = when (tx.direction) {
        "income" -> Quad(Icons.Rounded.ArrowDownward, palette.positive, palette.positive, tx.amount)
        "expense" -> Quad(Icons.Rounded.ArrowUpward, palette.negative, palette.ink, -tx.amount)
        "oci" -> Quad(Icons.Rounded.TrendingUp, palette.indigo, if (tx.amount >= 0) palette.positive else palette.negative, tx.amount)
        "opening" -> Quad(Icons.Rounded.Flag, palette.teal, palette.ink2, tx.amount)
        else -> Quad(Icons.Rounded.SwapHoriz, palette.accent, palette.accent, tx.amount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${tx.primaryName} ← ${tx.counterName}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.sp,
                color = palette.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = MoneyFmt.amount(signedVal, masked = masked, signed = tx.direction in setOf("income", "expense", "oci")),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = amtColor
        )
    }
}

private fun friendlyDateLabel(iso: String): String {
    val parsed = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val today = LocalDate.now()
    return when (parsed) {
        today -> "今天 · ${parsed.monthValue}月${parsed.dayOfMonth}日"
        today.minusDays(1) -> "昨天 · ${parsed.monthValue}月${parsed.dayOfMonth}日"
        else -> "${parsed.year}年${parsed.monthValue}月${parsed.dayOfMonth}日"
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
