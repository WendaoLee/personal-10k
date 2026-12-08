package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal10k.app.data.local.EntrySyncStatus
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Local Unsynced Queue Card
        if (unsynced.isNotEmpty()) {
            item(key = "unsynced_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.warn.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "本机待同步队列（${unsynced.size} 笔）",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.ink
                        )
                        TextButton(onClick = onSyncNow, enabled = !isSyncing) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (isSyncing) "同步中..." else "立即上传")
                        }
                    }

                    unsynced.forEach { item ->
                        val isRejected = item.status == EntrySyncStatus.REJECTED
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (item.payee.isNotBlank()) "${item.payee} · ${item.memo}" else item.memo,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${item.date} · ${item.type} · ${item.payAccount.substringAfterLast(':')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isRejected && !item.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = "校验未通过：${item.errorMessage}",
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
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "重试", tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { onDeleteUnsynced(item.clientId) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = palette.ink3, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Search Bar
        item(key = "search_bar") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索商户、备注、账户或日期") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
        }

        if (filteredSynced.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (syncedTxs.isEmpty()) "尚未同步服务器流水，下拉或点击右上角同步" else "没有匹配的流水记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink3
                    )
                }
            }
        } else {
            items(filteredSynced, key = { it.id }) { tx ->
                SyncedTxRow(tx = tx, masked = masked)
            }
        }

        item(key = "bottom_pad") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SyncedTxRow(tx: SyncedTxEntity, masked: Boolean) {
    val palette = LocalP10kPalette.current
    val title = when {
        tx.payee.isNotBlank() && tx.narration.isNotBlank() -> "${tx.payee} · ${tx.narration}"
        tx.narration.isNotBlank() -> tx.narration
        else -> tx.payee.ifBlank { tx.primaryName }
    }

    val (amtColor, signedVal) = when (tx.direction) {
        "income" -> palette.positive to tx.amount
        "expense" -> palette.ink to -tx.amount
        "oci" -> (if (tx.amount >= 0) palette.positive else palette.negative) to tx.amount
        else -> palette.accent to tx.amount
    }

    val tagLabel = when (tx.direction) {
        "income" -> "收入"
        "expense" -> "支出"
        "oci" -> "OCI"
        "opening" -> "期初"
        else -> "划转"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(13.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.well)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(tagLabel, style = MaterialTheme.typography.labelSmall, color = palette.ink2)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${tx.date} · ${tx.primaryName} ← ${tx.counterName}",
                style = MaterialTheme.typography.bodySmall,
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
