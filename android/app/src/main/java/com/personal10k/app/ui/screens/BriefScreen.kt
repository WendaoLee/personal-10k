package com.personal10k.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.MobileStatementRowDto
import com.personal10k.app.ui.components.StringDiagramCard
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BriefScreen(
    snapshot: MobileSnapshotDto?,
    accounts: List<AccountCacheEntity>,
    plainTerm: Boolean,
    masked: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit
) {
    val palette = LocalP10kPalette.current
    var activeTab by remember { mutableStateOf("ALL") }

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onSyncNow,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        if (snapshot == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("暂无本地财报缓存", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "下拉刷新或轻点下方按钮同步后，即可离线浏览 5 节点 String Diagram 与完整 Form 10-K 报表。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink3
                )
                Spacer(Modifier.height(18.dp))
                Button(onClick = onSyncNow, enabled = !isSyncing, shape = RoundedCornerShape(14.dp)) {
                    Text(if (isSyncing) "同步中..." else "立即同步账本")
                }
            }
            return@PullToRefreshBox
        }

        val k = snapshot.kpis
        fun t(std: String, plain: String) = if (plainTerm) plain else std

        val cashAccounts = accounts.filter { it.row in setOf("A_CASH", "A_MMF") && abs(it.balance) >= 0.01 }
        val otherAssets = accounts.filter { it.root == "Assets" && it.row !in setOf("A_CASH", "A_MMF") && abs(it.balance) >= 0.01 }
        val liabAccounts = accounts.filter { it.root == "Liabilities" && abs(it.balance) >= 0.01 }

        val tabItems = listOf(
            "ALL" to "全览",
            "IS" to t("利润", "收支"),
            "CI" to t("综合", "盈亏"),
            "BS" to t("资产", "家底"),
            "NW" to t("权益", "净值"),
            "CF" to t("现金", "流水")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Compact Apple Wallet Hero Strip right above String Diagram
            item(key = "hero_compact") {
                AppleCard(cornerRadius = 22.dp, padding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t("股东权益 · 净资产", "当前净身家"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink2
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (snapshot.valid && snapshot.maxDiff == 0.0)
                                        palette.positive.copy(alpha = 0.14f)
                                    else palette.warn.copy(alpha = 0.16f)
                                )
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${snapshot.asOfDate} · ${if (snapshot.valid && snapshot.maxDiff == 0.0) "试算平衡" else "待核对"}",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.5.sp,
                                color = if (snapshot.valid && snapshot.maxDiff == 0.0) palette.positive else palette.warn
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = MoneyFmt.amount(k.totalEquity, masked),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.1).sp,
                        fontFamily = FontFamily.Monospace,
                        color = palette.ink
                    )

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiniStat(t("总资产", "总家底"), MoneyFmt.amount(k.totalAssets, masked), palette.ink)
                        MiniStat(t("总负债", "总欠款"), MoneyFmt.amount(k.totalLiab, masked), palette.negative)
                        MiniStat(
                            t("负债率", "欠款比"),
                            MoneyFmt.pct(k.debtRatio),
                            palette.ink2
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // L0 Interactive 5-Node String Diagram
            item(key = "string_diagram") {
                StringDiagramCard(
                    diagram = snapshot.diagram,
                    selectedNode = activeTab.takeIf { it != "ALL" },
                    plainTerm = plainTerm,
                    masked = masked,
                    onSelectNode = { node -> activeTab = node ?: "ALL" }
                )
            }

            // L0 -> L1 Dashed Stem
            item(key = "stem") {
                val stemColor = when (activeTab) {
                    "IS" -> palette.accent
                    "CI" -> palette.indigo
                    "NW" -> palette.purple
                    "CF" -> palette.teal
                    "BS" -> palette.positive
                    else -> palette.ink3.copy(alpha = 0.4f)
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.width(2.dp).height(20.dp)) {
                        drawLine(
                            color = stemColor,
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 1.6.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }
                }
            }

            // Synced Apple Segmented Bar
            item(key = "stmt_tabs") {
                AppleSegmentedBar(
                    items = tabItems,
                    selectedKey = activeTab,
                    onSelect = { activeTab = it }
                )
                Spacer(Modifier.height(12.dp))
            }

            // Smooth Animated L1 Detail View
            item(key = "l1_body") {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 18 }) togetherWith fadeOut()
                    },
                    label = "stmtContent"
                ) { tab ->
                    if (tab == "ALL") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BentoCard(
                                    modifier = Modifier.weight(1f),
                                    title = t("本月净结余", "本月攒下"),
                                    value = MoneyFmt.amount(k.mtdNetIncome, masked, signed = true),
                                    valueColor = if (k.mtdNetIncome >= 0) palette.positive else palette.negative,
                                    sub = "收 ${MoneyFmt.wan(k.mtdIncome, masked)} · 支 ${MoneyFmt.wan(k.mtdExpense, masked)}"
                                )
                                BentoCard(
                                    modifier = Modifier.weight(1f),
                                    title = t("流动净金融资产", "可动用净钱"),
                                    value = MoneyFmt.amount(k.liquidNetFinancial, masked),
                                    valueColor = palette.accent,
                                    sub = "流动比 ${k.currentRatio?.let { String.format(Locale.US, "%.2fx", it) } ?: "—"}"
                                )
                            }

                            if (cashAccounts.isNotEmpty()) {
                                Column {
                                    AppleSectionHeader(
                                        t("现金及现金等价物", "手头活钱明细"),
                                        trailing = MoneyFmt.amount(k.cashTotal, masked)
                                    )
                                    AccountGroupCard(total = k.cashTotal, items = cashAccounts, accentColor = palette.positive, masked = masked)
                                }
                            }
                            if (otherAssets.isNotEmpty()) {
                                Column {
                                    AppleSectionHeader(
                                        t("投资、应收与非流动资产", "股票、保单、押金与社保"),
                                        trailing = MoneyFmt.amount(k.totalAssets - k.cashTotal, masked)
                                    )
                                    AccountGroupCard(total = k.totalAssets - k.cashTotal, items = otherAssets, accentColor = palette.accent, masked = masked)
                                }
                            }
                            if (liabAccounts.isNotEmpty()) {
                                Column {
                                    AppleSectionHeader(
                                        t("负债明细", "信用卡、分期与借款"),
                                        trailing = MoneyFmt.amount(k.totalLiab, masked)
                                    )
                                    AccountGroupCard(total = k.totalLiab, items = liabAccounts, accentColor = palette.negative, masked = masked)
                                }
                            }
                        }
                    } else {
                        val (stmtTitle, stmtSub, rows) = when (tab) {
                            "IS" -> Triple(t("合并利润表", "收支损益表"), "${snapshot.diagram.periodLabel} · Statements of Operations", snapshot.statements.IS)
                            "CI" -> Triple(t("合并综合收益表", "含浮盈总盈亏表"), "${snapshot.diagram.periodLabel} · Comprehensive Income", snapshot.statements.CI)
                            "BS" -> Triple(t("合并资产负债表", "资产与欠款快照"), "截至 ${snapshot.asOfDate} · Balance Sheet", snapshot.statements.BS)
                            "NW" -> Triple(t("合并股东权益变动表", "净资产变动表"), "${snapshot.diagram.periodLabel} · Shareholders' Equity", snapshot.statements.NW)
                            else -> Triple(t("合并现金流量表", "现金进出流水表"), "${snapshot.diagram.periodLabel} · Cash Flows", snapshot.statements.CF)
                        }
                        StatementTableCard(
                            title = stmtTitle,
                            subtitle = stmtSub,
                            rows = rows,
                            plainTerm = plainTerm,
                            masked = masked
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun StatementTableCard(
    title: String,
    subtitle: String,
    rows: List<MobileStatementRowDto>,
    plainTerm: Boolean,
    masked: Boolean
) {
    val palette = LocalP10kPalette.current

    AppleCard(cornerRadius = 22.dp, padding = 18.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.ink3)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(thickness = 1.2.dp, color = palette.ink.copy(alpha = 0.72f))

        if (rows.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("下拉刷新即可同步最新 5 张表完整明细。", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
            return@AppleCard
        }

        var itemIdx = 0
        rows.forEach { row ->
            val label = if (plainTerm) row.labelPlain.ifBlank { row.labelStd } else row.labelStd
            when (row.kind) {
                "group" -> {
                    itemIdx = 0
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink2
                    )
                    Spacer(Modifier.height(4.dp))
                }
                "subtotal" -> {
                    itemIdx = 0
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked, withSymbol = true) } ?: "—",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink
                        )
                    }
                }
                "total" -> {
                    itemIdx = 0
                    HorizontalDivider(thickness = 0.8.dp, color = palette.ink.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = palette.ink)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked, withSymbol = true) } ?: "—",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent
                        )
                    }
                    HorizontalDivider(thickness = 1.4.dp, color = palette.ink.copy(alpha = 0.72f))
                }
                "pct" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
                        Text(
                            text = row.value?.let { MoneyFmt.pct(it) } ?: "—",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink2
                        )
                    }
                }
                else -> {
                    val zebra = itemIdx % 2 == 0
                    itemIdx++
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (zebra) palette.surfaceAlt else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked) } ?: "—",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = palette.ink
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    val palette = LocalP10kPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontSize = 11.5.sp, color = palette.ink3)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
private fun BentoCard(
    modifier: Modifier,
    title: String,
    value: String,
    valueColor: Color,
    sub: String
) {
    val palette = LocalP10kPalette.current
    AppleCard(modifier = modifier, cornerRadius = 18.dp, padding = 14.dp) {
        Text(title, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp, color = palette.ink2)
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            color = valueColor
        )
        Spacer(Modifier.height(4.dp))
        Text(sub, style = MaterialTheme.typography.labelSmall, fontSize = 10.5.sp, color = palette.ink3)
    }
}

@Composable
private fun AccountGroupCard(
    total: Double,
    items: List<AccountCacheEntity>,
    accentColor: Color,
    masked: Boolean
) {
    val palette = LocalP10kPalette.current
    val denom = abs(total).coerceAtLeast(1.0)
    val sorted = items.sortedByDescending { abs(it.balance) }

    AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
        sorted.forEachIndexed { idx, acc ->
            val ratio = (abs(acc.balance) / denom).toFloat().coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(acc.name, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, color = palette.ink)
                    Text(
                        text = MoneyFmt.amount(acc.balance, masked),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(palette.well)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(4.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accentColor.copy(alpha = 0.85f))
                    )
                }
            }
            if (idx != sorted.lastIndex) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
