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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import java.util.Locale
import kotlin.math.abs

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

    if (snapshot == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("暂无本地财报缓存", style = MaterialTheme.typography.titleMedium, color = palette.ink)
            Spacer(Modifier.height(8.dp))
            Text("联网同步一次后，即可离线查看完整的资产负债简报与科目余额。", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onSyncNow, enabled = !isSyncing) {
                Text(if (isSyncing) "同步中..." else "立即同步账本")
            }
        }
        return
    }

    val k = snapshot.kpis
    fun t(std: String, plain: String) = if (plainTerm) plain else std

    val cashAccounts = accounts.filter { it.row in setOf("A_CASH", "A_MMF") && abs(it.balance) >= 0.01 }
    val otherAssets = accounts.filter { it.root == "Assets" && it.row !in setOf("A_CASH", "A_MMF") && abs(it.balance) >= 0.01 }
    val liabAccounts = accounts.filter { it.root == "Liabilities" && abs(it.balance) >= 0.01 }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Net Worth Card
        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = t("股东权益（净资产）", "当前净身家"),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink2
                    )
                    Text(
                        text = "截至 ${snapshot.asOfDate} · ${if (snapshot.valid && snapshot.maxDiff == 0.0) "试算平衡" else "待核对"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.valid && snapshot.maxDiff == 0.0) palette.positive else palette.warn
                    )
                }

                Text(
                    text = MoneyFmt.amount(k.totalEquity, masked),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = palette.ink
                )

                HorizontalDivider(color = palette.border)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniStat(t("总资产", "总家底"), MoneyFmt.amount(k.totalAssets, masked), palette.ink)
                    MiniStat(t("总负债", "总欠款"), MoneyFmt.amount(k.totalLiab, masked), palette.negative)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniStat(
                        t("流动净金融资产", "可动用净钱"),
                        MoneyFmt.amount(k.liquidNetFinancial, masked),
                        palette.accent
                    )
                    MiniStat(
                        t("资产负债率 / 流动比", "负债率 / 短期覆盖"),
                        "${MoneyFmt.pct(k.debtRatio)} · ${k.currentRatio?.let { String.format(Locale.US, "%.2fx", it) } ?: "—"}",
                        palette.ink2
                    )
                }
            }
        }

        // MTD & Cash Summary Grid
        item(key = "flow_grid") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = t("本月收入 / 支出", "本月进账 / 花销"),
                    value = MoneyFmt.amount(k.mtdNetIncome, masked, signed = true),
                    valueColor = if (k.mtdNetIncome >= 0) palette.positive else palette.negative,
                    sub = "收 ${MoneyFmt.wan(k.mtdIncome, masked)} · 支 ${MoneyFmt.wan(k.mtdExpense, masked)}"
                )
                MetricCard(
                    modifier = Modifier.weight(1f),
                    title = t("现金及现金等价物", "手头活钱合计"),
                    value = MoneyFmt.amount(k.cashTotal, masked),
                    valueColor = palette.ink,
                    sub = "活期 ${MoneyFmt.wan(k.cashLiquid, masked)} · 货基 ${MoneyFmt.wan(k.cashEquiv, masked)}"
                )
            }
        }

        // Cash & Cash Equivalents Breakdown
        if (cashAccounts.isNotEmpty()) {
            item(key = "cash_list") {
                AccountGroupCard(
                    title = t("现金及现金等价物明细", "手头活钱明细"),
                    total = k.cashTotal,
                    items = cashAccounts,
                    accentColor = palette.positive,
                    masked = masked
                )
            }
        }

        // Other Assets Breakdown
        if (otherAssets.isNotEmpty()) {
            item(key = "other_assets") {
                AccountGroupCard(
                    title = t("投资、应收与长期资产", "股票、保单、押金与社保"),
                    total = k.totalAssets - k.cashTotal,
                    items = otherAssets,
                    accentColor = palette.accent,
                    masked = masked
                )
            }
        }

        // Liabilities Breakdown
        if (liabAccounts.isNotEmpty()) {
            item(key = "liab_list") {
                AccountGroupCard(
                    title = t("流动与非流动负债", "信用卡、分期与借款"),
                    total = k.totalLiab,
                    items = liabAccounts,
                    accentColor = palette.negative,
                    masked = masked
                )
            }
        }

        item(key = "spacer_end") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    val palette = LocalP10kPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier,
    title: String,
    value: String,
    valueColor: Color,
    sub: String
) {
    val palette = LocalP10kPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        Text(
            text = value,
            fontSize = 18.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
        Text(sub, style = MaterialTheme.typography.labelSmall, color = palette.ink3)
    }
}

@Composable
private fun AccountGroupCard(
    title: String,
    total: Double,
    items: List<AccountCacheEntity>,
    accentColor: Color,
    masked: Boolean
) {
    val palette = LocalP10kPalette.current
    val denom = abs(total).coerceAtLeast(1.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
            Text(
                text = MoneyFmt.amount(total, masked),
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
        }

        items.sortedByDescending { abs(it.balance) }.forEach { acc ->
            val ratio = (abs(acc.balance) / denom).toFloat().coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(acc.name, style = MaterialTheme.typography.bodySmall, color = palette.ink2)
                    Text(
                        text = MoneyFmt.amount(acc.balance, masked),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = palette.ink
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.well)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor.copy(alpha = 0.72f))
                    )
                }
            }
        }
    }
}
