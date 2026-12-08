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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.EntrySyncStatus
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.MobilePostingDto
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.math.abs

private val ledgerPostingJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private data class ResolvedPostings(
    val postings: List<MobilePostingDto>,
    val isFromServer: Boolean
)

private fun parseServerPostings(rawJson: String): List<MobilePostingDto> {
    if (rawJson.isBlank() || rawJson == "[]") return emptyList()
    return runCatching { ledgerPostingJson.decodeFromString<List<MobilePostingDto>>(rawJson) }
        .getOrDefault(emptyList())
}

private fun resolvePostings(tx: SyncedTxEntity): ResolvedPostings {
    val parsed = parseServerPostings(tx.postingsJson)
    if (parsed.isNotEmpty()) return ResolvedPostings(parsed, isFromServer = true)

    // Legacy cache fallback before user pulls fresh snapshot from server
    if (tx.direction == "opening") {
        return ResolvedPostings(emptyList(), isFromServer = false)
    }
    val mag = abs(tx.amount)
    val drPrimary = when {
        tx.direction == "income" -> false
        tx.direction == "oci" && tx.amount < 0 -> false
        else -> true
    }
    val dr = if (drPrimary) {
        MobilePostingDto(account = tx.primaryAccount, name = tx.primaryName, amount = mag, side = "DR")
    } else {
        MobilePostingDto(account = tx.counterAccount, name = tx.counterName, amount = mag, side = "DR")
    }
    val cr = if (drPrimary) {
        MobilePostingDto(account = tx.counterAccount, name = tx.counterName, amount = mag, side = "CR")
    } else {
        MobilePostingDto(account = tx.primaryAccount, name = tx.primaryName, amount = mag, side = "CR")
    }
    return ResolvedPostings(listOf(dr, cr), isFromServer = false)
}

private fun resolvePendingPostings(item: PendingEntryEntity): List<MobilePostingDto> {
    val mag = abs(item.amount)
    val (drAcc, crAcc) = when (item.type) {
        "income" -> item.payAccount to item.category
        "reimburse_pay" -> "Assets:Receivables:Company" to item.payAccount
        "reimburse_get" -> item.payAccount to "Assets:Receivables:Company"
        "mtm_stock", "mtm_ins" -> {
            val asset = if (item.type == "mtm_stock") "Assets:Broker:Stocks"
            else item.category.ifBlank { "Assets:Invest:Insurance:WholeLife" }
            if (item.amount >= 0) asset to "Equity:OCI:Manual" else "Equity:OCI:Manual" to asset
        }
        else -> item.category to item.payAccount
    }
    return listOf(
        MobilePostingDto(account = drAcc, name = drAcc.substringAfterLast(':'), amount = mag, side = "DR"),
        MobilePostingDto(account = crAcc, name = crAcc.substringAfterLast(':'), amount = mag, side = "CR")
    )
}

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
                tx.postingsJson.lowercase().contains(q) ||
                tx.date.contains(q)
        }
    }

    val groupedByDate = remember(filteredSynced) {
        filteredSynced.groupBy { it.date }.entries.toList()
    }

    // Apple Wallet Transaction Detail Sheet (Full Double-Entry DR/CR Breakdown)
    inspectedTx?.let { tx ->
        val resolved = remember(tx.id, tx.postingsJson) { resolvePostings(tx) }
        val drList = remember(resolved) { resolved.postings.filter { it.side == "DR" } }
        val crList = remember(resolved) { resolved.postings.filter { it.side == "CR" } }
        val drSum = remember(drList) { drList.sumOf { it.amount } }
        val crSum = remember(crList) { crList.sumOf { it.amount } }
        val isBalanced = resolved.postings.isNotEmpty() && abs(drSum - crSum) <= 0.05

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
            val heroAmount = when (tx.direction) {
                "expense" -> -abs(tx.amount)
                "opening" -> if (drSum > 0.0) drSum else tx.amount
                else -> tx.amount
            }
            val directionLabel = when (tx.direction) {
                "income" -> "收入入账"
                "expense" -> "日常支出"
                "oci" -> "市值重估 OCI"
                "opening" -> "期初建账"
                else -> "内部划转"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.well)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (resolved.postings.isNotEmpty()) {
                            "$directionLabel · 共 ${resolved.postings.size} 条分录"
                        } else {
                            directionLabel
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = palette.ink2
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (tx.direction == "opening") {
                        Text(
                            text = "资产/借贷总发生额",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.ink3
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        text = MoneyFmt.amount(
                            heroAmount,
                            masked = masked,
                            signed = tx.direction in setOf("income", "expense", "oci")
                        ),
                        style = TextStyle(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.8).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = when (tx.direction) {
                            "income" -> palette.positive
                            "expense" -> palette.ink
                            "oci" -> if (heroAmount >= 0) palette.positive else palette.negative
                            else -> palette.accent
                        }
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    Spacer(Modifier.height(2.dp))
                    Text("${tx.date} · ${tx.id}", style = MaterialTheme.typography.labelSmall, color = palette.ink3)
                }

                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Text(
                        text = "复式分录明细 (借 DR / 贷 CR)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink2
                    )
                    Spacer(Modifier.height(12.dp))

                    if (resolved.postings.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "当前为旧版缓存数据，下拉刷新流水或轻点下方按钮即可拉取全部借贷分录明细。",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.ink2
                            )
                            Button(
                                onClick = {
                                    inspectedTx = null
                                    onSyncNow()
                                },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("立即同步刷新分录")
                            }
                        }
                    } else {
                        PostingSideHeader(
                            badge = "借方 DR",
                            count = drList.size,
                            subtotal = MoneyFmt.amount(drSum, masked),
                            badgeColor = palette.accent,
                            badgeBg = palette.accentSoft
                        )
                        Spacer(Modifier.height(8.dp))
                        drList.forEachIndexed { idx, p ->
                            PostingEntryRow(
                                name = p.name.ifBlank { p.account },
                                account = p.account,
                                amountText = MoneyFmt.amount(p.amount, masked),
                                amountColor = palette.ink
                            )
                            if (idx != drList.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    thickness = 0.5.dp,
                                    color = palette.border
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(thickness = 0.8.dp, color = palette.border)
                        Spacer(Modifier.height(14.dp))

                        PostingSideHeader(
                            badge = "贷方 CR",
                            count = crList.size,
                            subtotal = MoneyFmt.amount(crSum, masked),
                            badgeColor = palette.ink2,
                            badgeBg = palette.well
                        )
                        Spacer(Modifier.height(8.dp))
                        crList.forEachIndexed { idx, p ->
                            PostingEntryRow(
                                name = p.name.ifBlank { p.account },
                                account = p.account,
                                amountText = MoneyFmt.amount(p.amount, masked),
                                amountColor = palette.ink
                            )
                            if (idx != crList.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    thickness = 0.5.dp,
                                    color = palette.border
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isBalanced) palette.positive else palette.warn,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isBalanced) "试算平衡 · 借贷相等" else "差额待核对",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isBalanced) palette.positive else palette.warn
                                )
                            }
                            Text(
                                text = "差额 ${MoneyFmt.amount(abs(drSum - crSum), masked)}",
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.ink3
                            )
                        }
                    }
                }
            }
        }
    }

    // Pending Draft Action Sheet (includes accurate DR/CR preview)
    inspectedPending?.let { item ->
        val isRejected = item.status == EntrySyncStatus.REJECTED
        val previewPostings = remember(item.clientId, item.type, item.amount, item.category, item.payAccount) {
            resolvePendingPostings(item)
        }
        ModalBottomSheet(
            onDismissRequest = { inspectedPending = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                        style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                        color = palette.ink2
                    )
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(10.dp))
                    previewPostings.forEachIndexed { idx, p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (p.side == "DR") "借方 DR · ${p.name}" else "贷方 CR · ${p.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (p.side == "DR") palette.accent else palette.ink2
                                )
                                Text(
                                    text = p.account,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink3
                                )
                            }
                            Text(
                                text = MoneyFmt.amount(p.amount, masked),
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = palette.ink
                            )
                        }
                        if (idx != previewPostings.lastIndex) {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (!item.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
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
                        Text(
                            "待同步（${unsynced.size} 笔）",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink2
                        )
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
                                    style = TextStyle(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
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
private fun PostingSideHeader(
    badge: String,
    count: Int,
    subtotal: String,
    badgeColor: Color,
    badgeBg: Color
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }
            Text(
                text = "$count 项",
                style = MaterialTheme.typography.labelSmall,
                color = palette.ink3
            )
        }
        Text(
            text = "小计 $subtotal",
            style = TextStyle(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = badgeColor
        )
    }
}

@Composable
private fun PostingEntryRow(
    name: String,
    account: String,
    amountText: String,
    amountColor: Color
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AccountBadge(
            account = account,
            name = name,
            size = 28.dp,
            cornerRadius = 8.dp
        )
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = account,
                style = MaterialTheme.typography.labelSmall,
                color = palette.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = amountText,
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = amountColor
        )
    }
}

@Composable
private fun WalletTxRow(
    tx: SyncedTxEntity,
    masked: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val parsedPostings = remember(tx.id, tx.postingsJson) { parseServerPostings(tx.postingsJson) }
    val title = when {
        tx.payee.isNotBlank() && tx.narration.isNotBlank() -> "${tx.payee} · ${tx.narration}"
        tx.narration.isNotBlank() -> tx.narration
        else -> tx.payee.ifBlank { tx.primaryName }
    }

    val subtitle = remember(tx, parsedPostings) {
        when {
            parsedPostings.size > 2 -> {
                val drCount = parsedPostings.count { it.side == "DR" }
                val crCount = parsedPostings.count { it.side == "CR" }
                "复合分录 · 借 ${drCount} 项 / 贷 ${crCount} 项"
            }
            tx.direction == "opening" -> "期初建账 · 轻点查看分录明细"
            tx.direction == "income" -> "${tx.primaryName} → ${tx.counterName}"
            tx.direction == "oci" -> "${tx.primaryName} · 市值重估"
            else -> "${tx.counterName} → ${tx.primaryName}"
        }
    }

    val (icon, iconTint, amtColor, signedVal) = when (tx.direction) {
        "income" -> Quad(Icons.Rounded.ArrowDownward, palette.positive, palette.positive, abs(tx.amount))
        "expense" -> Quad(Icons.Rounded.ArrowUpward, palette.negative, palette.ink, -abs(tx.amount))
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
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.sp,
                color = palette.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = MoneyFmt.amount(signedVal, masked = masked, signed = tx.direction in setOf("income", "expense", "oci")),
            style = TextStyle(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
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
