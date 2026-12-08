package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // iOS Spotlight-style Search Pill
        item(key = "search_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (palette.isDark) palette.surface else palette.well.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("搜索商户、备注、科目或日期", style = MaterialTheme.typography.bodyMedium, color = palette.ink3)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.ink, fontSize = 14.5.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Local Unsynced Queue (Apple Inset Grouped Card)
        if (unsynced.isNotEmpty()) {
            item(key = "unsynced_card") {
                AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "本机待同步（${unsynced.size} 笔）",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.ink
                        )
                        TextButton(onClick = onSyncNow, enabled = !isSyncing) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (isSyncing) "同步中..." else "立即上传")
                        }
                    }

                    unsynced.forEachIndexed { idx, item ->
                        val isRejected = item.status == EntrySyncStatus.REJECTED
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                    text = "${item.date} · ${item.payAccount.substringAfterLast(':')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink3
                                )
                                if (isRejected && !item.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = "校验失败：${item.errorMessage}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.negative
                                    )
                                }
                            }

                            Text(
                                text = MoneyFmt.amount(item.amount, masked),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRejected) palette.negative else palette.warn,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )

                            if (isRejected) {
                                IconButton(
                                    onClick = { onRetryRejected(item.clientId) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "重试", tint = palette.accent, modifier = Modifier.size(17.dp))
                                }
                            }
                            IconButton(
                                onClick = { onDeleteUnsynced(item.clientId) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = palette.ink3, modifier = Modifier.size(17.dp))
                            }
                        }
                        if (idx != unsynced.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                        }
                    }
                }
            }
        }

        // Apple Wallet Grouped Transactions List
        if (filteredSynced.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (syncedTxs.isEmpty()) "尚未同步服务器流水，请点击右上角同步" else "没有匹配的交易流水",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink3
                    )
                }
            }
        } else {
            item(key = "wallet_list") {
                AppleSectionHeader("最近账本流水（${filteredSynced.size} 笔）")
                AppleCard(cornerRadius = 20.dp, padding = 0.dp) {
                    filteredSynced.forEachIndexed { idx, tx ->
                        WalletTxRow(tx = tx, masked = masked)
                        if (idx != filteredSynced.lastIndex) {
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

        item(key = "bottom_pad") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun WalletTxRow(tx: SyncedTxEntity, masked: Boolean) {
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
                text = "${tx.date} · ${tx.primaryName} ← ${tx.counterName}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.5.sp,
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

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
