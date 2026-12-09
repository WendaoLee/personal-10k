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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.R
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.local.EntrySyncStatus
import com.personal10k.app.data.local.PendingEntryEntity
import com.personal10k.app.data.local.SyncedTxEntity
import com.personal10k.app.data.remote.MobilePostingDto
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import com.personal10k.app.ui.theme.PlusJakartaSans
import com.personal10k.app.ui.theme.SolarIcon
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs

private val ledgerPostingJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private data class ResolvedPostings(
    val postings: List<MobilePostingDto>,
    val isFromServer: Boolean
)

private data class EditTarget(
    val isSynced: Boolean,
    val syncedId: String = "",
    val clientId: String? = null,
    val pendingEntity: PendingEntryEntity? = null,
    val type: String,
    val date: String,
    val amount: Double,
    val category: String,
    val payAccount: String,
    val payee: String,
    val memo: String
)

private fun parseServerPostings(rawJson: String): List<MobilePostingDto> {
    if (rawJson.isBlank() || rawJson == "[]") return emptyList()
    return runCatching { ledgerPostingJson.decodeFromString<List<MobilePostingDto>>(rawJson) }
        .getOrDefault(emptyList())
}

private fun resolvePostings(tx: SyncedTxEntity): ResolvedPostings {
    val parsed = parseServerPostings(tx.postingsJson)
    if (parsed.isNotEmpty()) return ResolvedPostings(parsed, isFromServer = true)
    if (tx.direction == "opening") return ResolvedPostings(emptyList(), isFromServer = false)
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

private fun buildEditTargetFromSynced(tx: SyncedTxEntity): EditTarget {
    val type = tx.txType.ifBlank { tx.direction }
    val cat = when (type) {
        "reimburse_pay", "reimburse_get" -> ""
        else -> tx.primaryAccount
    }
    val pay = when (type) {
        "reimburse_get" -> tx.primaryAccount
        "mtm_stock", "mtm_ins" -> ""
        else -> tx.counterAccount
    }
    val amt = if (type in setOf("mtm_stock", "mtm_ins")) tx.amount else abs(tx.amount)
    return EditTarget(
        isSynced = true,
        syncedId = tx.id,
        clientId = tx.clientId,
        type = type,
        date = tx.date,
        amount = amt,
        category = cat,
        payAccount = pay,
        payee = tx.payee,
        memo = tx.narration
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    unsynced: List<PendingEntryEntity>,
    syncedTxs: List<SyncedTxEntity>,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    plainTerm: Boolean,
    masked: Boolean,
    isSyncing: Boolean,
    isMutating: Boolean,
    onSyncNow: () -> Unit,
    onUpdateSyncedTx: (
        id: String,
        clientId: String?,
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onDeleteSyncedTx: (id: String, clientId: String?, onSuccess: () -> Unit) -> Unit,
    onUpdatePending: (PendingEntryEntity, onSuccess: () -> Unit) -> Unit,
    onDeleteUnsynced: (String) -> Unit,
    onRetryRejected: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    var query by remember { mutableStateOf("") }
    var inspectedTx by remember { mutableStateOf<SyncedTxEntity?>(null) }
    var inspectedPending by remember { mutableStateOf<PendingEntryEntity?>(null) }
    var editTarget by remember { mutableStateOf<EditTarget?>(null) }
    var deleteConfirmTx by remember { mutableStateOf<SyncedTxEntity?>(null) }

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

    // Confirm Delete Synced Transaction
    deleteConfirmTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTx = null },
            title = { Text("确认删除这笔流水？") },
            text = { Text("${tx.date} · ${tx.narration.ifBlank { tx.payee.ifBlank { tx.primaryName } }}（${MoneyFmt.amount(abs(tx.amount), masked)}）将被永久移除并重算报表。") },
            confirmButton = {
                TextButton(
                    enabled = !isMutating,
                    onClick = {
                        val target = tx
                        deleteConfirmTx = null
                        onDeleteSyncedTx(target.id, target.clientId) {
                            inspectedTx = null
                        }
                    }
                ) { Text("确认删除", color = palette.negative) }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmTx = null }) { Text("取消") } }
        )
    }

    // Edit Sheet (handles both synced server transactions and local pending drafts)
    editTarget?.let { target ->
        EditTransactionSheet(
            target = target,
            accounts = accounts,
            accountOrder = accountOrder,
            plainTerm = plainTerm,
            isSaving = isMutating,
            onDismiss = { editTarget = null },
            onSave = { newDate, newAmt, newCat, newPay, newPayee, newMemo ->
                if (target.isSynced) {
                    onUpdateSyncedTx(
                        target.syncedId,
                        target.clientId,
                        newDate,
                        target.type,
                        newPayee,
                        newMemo,
                        newAmt,
                        newCat,
                        newPay
                    ) {
                        editTarget = null
                        inspectedTx = null
                    }
                } else {
                    val base = target.pendingEntity ?: return@EditTransactionSheet
                    onUpdatePending(
                        base.copy(
                            date = newDate,
                            amount = newAmt,
                            category = newCat,
                            payAccount = newPay,
                            payee = newPayee,
                            memo = newMemo
                        )
                    ) {
                        editTarget = null
                        inspectedPending = null
                    }
                }
            }
        )
    }

    // Apple Wallet Transaction Detail Sheet (Full Double-Entry DR/CR Breakdown + Edit/Delete)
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
                "oci" -> if (plainTerm) "市值更新" else "市值重估 (OCI)"
                "opening" -> "期初建账"
                else -> if (plainTerm) "账户互转" else "内部划转"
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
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
                    if (tx.locked) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(12.dp))
                            Text("已冻结", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = palette.accent)
                        }
                    }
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

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                    Spacer(Modifier.height(2.dp))
                    Text(tx.date, style = TextStyle(fontSize = 12.5.sp, fontFeatureSettings = "tnum"), color = palette.ink2)
                }

                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Text(
                        text = if (plainTerm) "记账明细（资金去向与来源）" else "复式分录明细 (借 DR / 贷 CR)",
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
                                text = "下拉刷新流水即可拉取全部借贷分录明细。",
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
                            badge = if (plainTerm) "借方 · 去向/增加" else "借方 DR",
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
                            badge = if (plainTerm) "贷方 · 来源/减少" else "贷方 CR",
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

                        if (!isBalanced) {
                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                            Spacer(Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.warn,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "差额 ${MoneyFmt.amount(abs(drSum - crSum), masked)}",
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = palette.warn
                                )
                            }
                        }
                    }
                }

                if (!tx.locked && (tx.editable || tx.deletable)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (tx.editable) {
                            Button(
                                onClick = { editTarget = buildEditTargetFromSynced(tx) },
                                enabled = !isMutating,
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("编辑流水", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (tx.deletable) {
                            OutlinedButton(
                                onClick = { deleteConfirmTx = tx },
                                enabled = !isMutating,
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.negative)
                            ) {
                                Text("删除")
                            }
                        }
                    }
                }
            }
        }
    }

    // Pending Draft Action Sheet (Edit + Upload/Retry + Delete)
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
                    text = if (isRejected) "上传校验未通过" else "待同步到服务器",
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
                            Text(
                                text = if (p.side == "DR") "借方 DR · ${p.name}" else "贷方 CR · ${p.name}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (p.side == "DR") palette.accent else palette.ink2,
                                modifier = Modifier.weight(1f)
                            )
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            editTarget = EditTarget(
                                isSynced = false,
                                clientId = item.clientId,
                                pendingEntity = item,
                                type = item.type,
                                date = item.date,
                                amount = item.amount,
                                category = item.category,
                                payAccount = item.payAccount,
                                payee = item.payee,
                                memo = item.memo
                            )
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("编辑")
                    }
                    Button(
                        onClick = {
                            inspectedPending = null
                            if (isRejected) onRetryRejected(item.clientId) else onSyncNow()
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (isRejected) "重试" else "上传")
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
                        Text("删除")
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
                                        text = if (isRejected) "校验失败 · 轻点修改" else "${item.date} · 待上传",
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
                        AppleSectionHeader(text = friendlyDateLabel(dateStr))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTransactionSheet(
    target: EditTarget,
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    plainTerm: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        date: String,
        amount: Double,
        category: String,
        payAccount: String,
        payee: String,
        memo: String
    ) -> Unit
) {
    val palette = LocalP10kPalette.current
    val needsCategory = target.type !in setOf("reimburse_pay", "reimburse_get", "mtm_stock", "mtm_ins")
    val needsPay = target.type !in setOf("mtm_stock", "mtm_ins")
    val allowNeg = target.type in setOf("mtm_stock", "mtm_ins")
    val catRoleLabel = when (target.type) {
        "income" -> "收入类型"
        "transfer" -> "转入账户"
        "debt_repay" -> "还款负债"
        else -> if (plainTerm) "消费分类" else "费用科目"
    }
    val payRoleLabel = when (target.type) {
        "income", "reimburse_get" -> "收款账户"
        "transfer" -> "转出账户"
        "debt_repay" -> "付款账户"
        else -> "支付账户"
    }

    var date by remember(target) { mutableStateOf(runCatching { LocalDate.parse(target.date) }.getOrDefault(LocalDate.now())) }
    var amtText by remember(target) { mutableStateOf(String.format(Locale.US, "%.2f", target.amount)) }
    var category by remember(target) { mutableStateOf(target.category) }
    var payAccount by remember(target) { mutableStateOf(target.payAccount) }
    var payee by remember(target) { mutableStateOf(target.payee) }
    var memo by remember(target) { mutableStateOf(target.memo) }

    var showDatePicker by remember { mutableStateOf(false) }
    var pickerMode by remember { mutableStateOf<String?>(null) } // "CAT" | "PAY"

    fun sortByOrder(list: List<AccountCacheEntity>): List<AccountCacheEntity> {
        if (accountOrder.isEmpty()) return list
        val rank = accountOrder.withIndex().associate { it.value to it.index }
        return list.sortedWith(compareBy<AccountCacheEntity> { rank[it.account] ?: Int.MAX_VALUE })
    }

    val catOptions = remember(accounts, target.type, accountOrder) {
        val list = when (target.type) {
            "expense" -> accounts.filter { it.root == "Expenses" && it.row != "X_DEP" }
            "income" -> accounts.filter { it.root == "Income" }
            "debt_repay" -> sortByOrder(accounts.filter { it.root == "Liabilities" })
            "transfer" -> sortByOrder(accounts.filter { it.root == "Assets" && it.row != "A_ACCUM_DEP" })
            else -> emptyList()
        }
        list
    }
    val payOptions = remember(accounts, target.type, accountOrder) {
        val list = when (target.type) {
            "expense", "reimburse_pay" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE") }
            "income", "reimburse_get", "debt_repay", "transfer" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "A_SHORT_INV", "A_EQUITY") }
            else -> emptyList()
        }
        sortByOrder(list)
    }

    fun cleanAccName(accCode: String): String {
        val found = accounts.firstOrNull { it.account == accCode }?.name ?: accCode
        return found.substringBefore("（").substringBefore("(").trim().ifEmpty { found }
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
                Text(
                    text = if (mode == "CAT") "选择$catRoleLabel" else "选择$payRoleLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                    modifier = Modifier.padding(start = 6.dp)
                )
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
                                Text(
                                    text = cleanAccName(acc.account),
                                    fontSize = 15.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) palette.accent else palette.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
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
            Text("修改流水", style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.padding(start = 4.dp))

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
                    Text(
                        text = date.toString(),
                        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                        color = palette.ink,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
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
                        AccountBadge(account = category, name = cleanAccName(category), size = 28.dp, cornerRadius = 8.dp)
                        Text(catRoleLabel, fontSize = 14.sp, color = palette.ink2)
                        Text(
                            text = cleanAccName(category),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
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
                        AccountBadge(account = payAccount, name = cleanAccName(payAccount), size = 28.dp, cornerRadius = 8.dp)
                        Text(payRoleLabel, fontSize = 14.sp, color = palette.ink2)
                        Text(
                            text = cleanAccName(payAccount),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.ink3, modifier = Modifier.size(18.dp))
                    }
                }
            }

            OutlinedTextField(
                value = payee,
                onValueChange = { payee = it },
                label = { Text("商户 / 交易对象") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it },
                label = { Text("备注说明") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Button(
                onClick = {
                    val v = parsedAmt ?: return@Button
                    val normalized = if (allowNeg) v else abs(v)
                    onSave(date.toString(), normalized, category, payAccount, payee, memo)
                },
                enabled = validAmt && !isSaving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (isSaving) "保存中..." else "保存修改", fontWeight = FontWeight.SemiBold)
            }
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeBg)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = "$badge ($count)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
        Text(
            text = subtotal,
            style = TextStyle(
                fontSize = 13.sp,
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
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = palette.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 6.dp)
        )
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
                "借 ${drCount} 项 · 贷 ${crCount} 项"
            }
            tx.direction == "opening" -> "期初建账"
            tx.direction == "income" -> "${tx.primaryName} → ${tx.counterName}"
            tx.direction == "oci" -> tx.primaryName
            else -> "${tx.counterName} → ${tx.primaryName}"
        }
    }

    val (iconRes, iconTint, amtColor, signedVal) = when {
        tx.direction == "opening" -> Quad(R.drawable.ic_solar_flow_opening, palette.teal, palette.ink2, tx.amount)
        tx.txType == "debt_repay" -> Quad(R.drawable.ic_solar_flow_debt, palette.warn, palette.ink, abs(tx.amount))
        tx.txType == "reimburse_pay" || tx.txType == "reimburse_get" ->
            Quad(R.drawable.ic_solar_flow_reimburse, Color(0xFF0D9488), if (tx.txType == "reimburse_get") palette.positive else palette.ink, abs(tx.amount))
        tx.direction == "oci" && tx.amount >= 0 -> Quad(R.drawable.ic_solar_flow_oci_up, palette.indigo, palette.positive, tx.amount)
        tx.direction == "oci" -> Quad(R.drawable.ic_solar_flow_oci_down, palette.indigo, palette.negative, tx.amount)
        tx.direction == "income" -> Quad(R.drawable.ic_solar_flow_in, palette.positive, palette.positive, abs(tx.amount))
        tx.direction == "expense" -> Quad(R.drawable.ic_solar_flow_out, palette.negative, palette.ink, -abs(tx.amount))
        else -> Quad(R.drawable.ic_solar_flow_transfer, palette.accent, palette.accent, tx.amount)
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
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            SolarIcon(iconRes = iconRes, tint = iconTint, size = 30.dp)
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tx.locked) {
                    Icon(Icons.Rounded.Lock, contentDescription = "已冻结", tint = palette.ink3, modifier = Modifier.size(13.dp))
                }
            }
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
                fontFamily = PlusJakartaSans,
                fontSize = 14.sp,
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
